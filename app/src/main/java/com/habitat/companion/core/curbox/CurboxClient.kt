package com.habitat.companion.core.curbox

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.DeadObjectException
import android.os.IBinder
import android.os.RemoteException
import com.habitat.companion.core.diag.HabitatDiag
import com.habitat.companion.core.sync.ActiveFocusSyncState
import com.habitat.companion.core.sync.LocalCurboxGroupMap
import com.habitat.companion.core.sync.LockdownSyncState
import com.habitat.companion.core.sync.SyncFocusState
import com.habitat.companion.core.sync.SyncLockdownMode
import com.habitat.companion.core.sync.SyncMergeEngine
import com.habitat.companion.ui.state.CurboxPingResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import neth.iecal.curbox.api.ICurboxApi
import neth.iecal.curbox.api.ICurboxListener
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Ground-up Curbox AIDL v7 client backed by [CurboxStateMachine].
 *
 * Strictly adheres to `CURBOX_API.md`:
 * - Discovers installations via `queryIntentServices(Intent(ACTION_BIND), 0)`
 * - Uses the SAME selected installation for binding, permission request, and unlock plugin caller check
 * - Launches `REQUEST_PERMISSION` for result via `ActivityResultContracts.StartActivityForResult`
 * - Deduplicates `onForeground()` probes via `Mutex`-guarded single-flight FSM
 * - Cancels pending bind-timeout jobs immediately on `ON_STOP` / background transitions
 * - NEVER resets or unbinds a live `CONNECTED_UNGRANTED` binder as "stale"
 * - Keeps Curbox focus groups read-only (never calls `SAVE_FOCUS_GROUP` / `DELETE_FOCUS_GROUP`)
 */
class CurboxClient(
    private val context: Context,
    private val ioScope: CoroutineScope,
    private val onConnectedAndGranted: suspend () -> Unit = {},
) {
    val fsm = CurboxStateMachine()
    val fsmSnapshotFlow: StateFlow<CurboxFsmSnapshot> = fsm.snapshot

    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _candidates = MutableStateFlow<List<CurboxInstallCandidate>>(emptyList())
    val candidatesFlow: StateFlow<List<CurboxInstallCandidate>> = _candidates.asStateFlow()

    private val _capabilityMatrix = MutableStateFlow<CurboxCapabilityMatrix>(CurboxCapabilityMatrix.UNKNOWN)
    val capabilityMatrixFlow: StateFlow<CurboxCapabilityMatrix> = _capabilityMatrix.asStateFlow()

    private val _focusGroups = MutableStateFlow<List<FocusGroup>>(emptyList())
    val focusGroupsFlow: StateFlow<List<FocusGroup>> = _focusGroups.asStateFlow()

    private val _blockGroups = MutableStateFlow<List<BlockGroup>>(emptyList())
    val blockGroupsFlow: StateFlow<List<BlockGroup>> = _blockGroups.asStateFlow()

    private val _grayscaleGroups = MutableStateFlow<List<ToggledGroup>>(emptyList())
    val grayscaleGroupsFlow: StateFlow<List<ToggledGroup>> = _grayscaleGroups.asStateFlow()

    private val _keywordGroups = MutableStateFlow<List<ToggledGroup>>(emptyList())
    val keywordGroupsFlow: StateFlow<List<ToggledGroup>> = _keywordGroups.asStateFlow()

    private val _uiHiderScripts = MutableStateFlow<List<UiHiderScript>>(emptyList())
    val uiHiderScriptsFlow: StateFlow<List<UiHiderScript>> = _uiHiderScripts.asStateFlow()

    private val _globalToggles = MutableStateFlow(GlobalToggles())
    val globalTogglesFlow: StateFlow<GlobalToggles> = _globalToggles.asStateFlow()

    private val _unlockConditions = MutableStateFlow<List<UnlockConditionEntry>>(emptyList())
    val unlockConditionsFlow: StateFlow<List<UnlockConditionEntry>> = _unlockConditions.asStateFlow()

    private val _focusActive = MutableStateFlow<FocusActive?>(null)
    val focusActiveFlow: StateFlow<FocusActive?> = _focusActive.asStateFlow()

    private val _screenTimeToday = MutableStateFlow(0)
    val screenTimeTodayFlow: StateFlow<Int> = _screenTimeToday.asStateFlow()

    private val _reelsToday = MutableStateFlow(0)
    val reelsTodayFlow: StateFlow<Int> = _reelsToday.asStateFlow()

    private val _lastPingResult = MutableStateFlow<CurboxPingResult?>(null)
    val lastPingResultFlow: StateFlow<CurboxPingResult?> = _lastPingResult.asStateFlow()

    private val _listenerActive = MutableStateFlow(false)
    val listenerActiveFlow: StateFlow<Boolean> = _listenerActive.asStateFlow()

    private val _livePushEvent = MutableStateFlow<Pair<Long, String>?>(null)
    val livePushEventFlow: StateFlow<Pair<Long, String>?> = _livePushEvent.asStateFlow()

    private val _envInfo = MutableStateFlow(EnvironmentInfo())
    val envInfoFlow: StateFlow<EnvironmentInfo> = _envInfo.asStateFlow()

    private val apiRef = AtomicReference<ICurboxApi?>(null)
    private val isBound = AtomicBoolean(false)
    private val connection = CurboxServiceConnection()
    private val listener = CurboxListenerStub()

    @Volatile private var listenerRegistered = false
    @Volatile private var isForeground = true
    @Volatile private var bindTimeoutJob: Job? = null
    @Volatile private var pushDebounceJob: Job? = null
    @Volatile private var reconnectJob: Job? = null
    @Volatile private var cachedEnvAtMs = 0L
    private val reconnectAttempts = AtomicInteger(0)
    private val waiterLock = Any()
    private val bindWaiters = mutableListOf<CompletableDeferred<Boolean>>()

    data class CurboxInstallCandidate(
        val packageName: String,
        val serviceName: String,
        val label: String,
        val versionName: String?,
    )

    data class EnvironmentInfo(
        val curboxInstalled: Boolean = false,
        val curboxPackage: String? = null,
        val curboxVersionName: String? = null,
        val bindServiceFound: Boolean = false,
        val bindServiceComponent: String? = null,
    )

    data class FocusGroup(
        val id: String,
        val name: String,
        val appsCount: Int,
        val websitesCount: Int,
        val blockMode: String,
        val exitable: Boolean,
        val autoTurnOnDnd: Boolean,
    )

    data class BlockGroup(
        val id: String,
        val name: String,
        val isActive: Boolean,
        val appsCount: Int,
    )

    data class ToggledGroup(
        val id: String,
        val name: String,
        val isActive: Boolean,
        val subtitle: String,
    )

    data class UiHiderScript(
        val id: String,
        val label: String,
        val packageName: String,
        val isEnabled: Boolean,
    )

    data class UnlockConditionEntry(
        val packageName: String,
        val id: String,
        val label: String,
        val activityName: String,
    )

    data class GlobalToggles(
        val keywordBlocker: Boolean? = null,
        val reelBlocker: Boolean? = null,
        val reelCounter: Boolean? = null,
        val uiHider: Boolean? = null,
        val focusPhase: String = "",
        val rawJson: String = "{}",
    )

    data class FocusActive(
        val active: Boolean,
        val groupName: String,
        val remainingMinutes: Int,
        val groupId: String,
        val endsAtMs: Long,
        val phase: String,
        val pomodoroFocusMinutes: Int,
        val pomodoroBreakMinutes: Int,
        val pomodoroRounds: Int,
        val pomodoroCompleted: Int,
    )

    private inner class CurboxServiceConnection : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            cancelBindTimeout()
            isBound.set(true)
            val api = ICurboxApi.Stub.asInterface(service)
            apiRef.set(api)
            listenerRegistered = false
            HabitatDiag.log("CURBOX", "onServiceConnected(${name.flattenToShortString()})")
            ioScope.launch {
                completeHandshake(api, name.packageName)
            }
        }

        override fun onServiceDisconnected(name: ComponentName) {
            cancelBindTimeout()
            apiRef.set(null)
            listenerRegistered = false
            _listenerActive.value = false
            // Existing binding remains registered in Android and may reconnect automatically.
            HabitatDiag.log("CURBOX", "onServiceDisconnected(${name.flattenToShortString()})")
            ioScope.launch {
                fsm.onDisconnected()
                completeWaiters(false)
            }
        }

        override fun onBindingDied(name: ComponentName) {
            cancelBindTimeout()
            apiRef.set(null)
            listenerRegistered = false
            _listenerActive.value = false
            safeUnbind()
            HabitatDiag.log("CURBOX", "onBindingDied(${name.flattenToShortString()})")
            ioScope.launch {
                fsm.onDisconnected("Curbox binding died — retrying")
                completeWaiters(false)
                scheduleBackoffReconnect("binding_died")
            }
        }

        override fun onNullBinding(name: ComponentName) {
            cancelBindTimeout()
            apiRef.set(null)
            listenerRegistered = false
            _listenerActive.value = false
            safeUnbind()
            val msg = "Curbox returned null binding — enable Curbox API in Curbox settings"
            HabitatDiag.log("CURBOX", msg)
            ioScope.launch {
                fsm.onError(msg)
                completeWaiters(false)
            }
        }
    }

    private inner class CurboxListenerStub : ICurboxListener.Stub() {
        override fun onChanged(what: String?) {
            val label = what?.takeIf { it.isNotBlank() } ?: CurboxContract.EVENT_FOCUS
            HabitatDiag.log("CURBOX_PUSH", "onChanged($label)")
            _livePushEvent.value = System.currentTimeMillis() to label
            pushDebounceJob?.cancel()
            pushDebounceJob = ioScope.launch {
                delay(PUSH_DEBOUNCE_MS)
                val api = apiRef.get() ?: return@launch
                val granted = runCatching { api.isGranted() }.getOrDefault(false)
                if (!granted) {
                    fsm.onGrantRevoked()
                    _listenerActive.value = false
                    listenerRegistered = false
                    HabitatDiag.log("CURBOX_PUSH", "Grant revoked during onChanged($label)")
                    return@launch
                }
                refreshAllInternal(api, _capabilityMatrix.value)
            }
        }
    }

    private suspend fun completeHandshake(api: ICurboxApi, packageName: String) {
        try {
            val version = api.apiVersion()
            val granted = api.isGranted()
            val resolvedMatrix = CurboxCapabilityMatrix.forVersion(version)
            _capabilityMatrix.value = resolvedMatrix
            val appVer = _envInfo.value.curboxVersionName
            saveSelectedPackage(packageName)
            fsm.onHandshakeCompleted(
                packageName = packageName,
                apiVersion = version,
                granted = granted,
                appVersionName = appVer,
            )
            HabitatDiag.log(
                "CURBOX",
                "Handshake OK pkg=$packageName v=${appVer ?: "?"} api=v$version granted=$granted",
            )
            if (granted) {
                reconnectAttempts.set(0)
                reconnectJob?.cancel()
                reconnectJob = null
                registerListenerIfSupported(api, resolvedMatrix)
                refreshAllInternal(api, resolvedMatrix)
                completeWaiters(true)
                onConnectedAndGranted()
            } else {
                _listenerActive.value = false
                listenerRegistered = false
                completeWaiters(false)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: DeadObjectException) {
            apiRef.set(null)
            listenerRegistered = false
            _listenerActive.value = false
            fsm.onError("Curbox binder died during handshake")
            HabitatDiag.log("CURBOX", "Handshake DeadObjectException: ${e.message}")
            completeWaiters(false)
        } catch (e: RemoteException) {
            apiRef.set(null)
            listenerRegistered = false
            _listenerActive.value = false
            fsm.onError("Curbox IPC error: ${e.message ?: "RemoteException"}")
            HabitatDiag.log("CURBOX", "Handshake RemoteException: ${e.message}")
            completeWaiters(false)
        } catch (e: SecurityException) {
            apiRef.set(null)
            listenerRegistered = false
            _listenerActive.value = false
            fsm.onError("SecurityException: ${e.message ?: "denied"}")
            HabitatDiag.log("CURBOX", "Handshake SecurityException: ${e.message}")
            completeWaiters(false)
        }
    }

    private fun registerListenerIfSupported(api: ICurboxApi, matrix: CurboxCapabilityMatrix) {
        if (!matrix.supportsListeners || listenerRegistered) return
        try {
            api.addListener(listener)
            listenerRegistered = true
            _listenerActive.value = true
            HabitatDiag.log("CURBOX", "Registered ICurboxListener (v6+)")
        } catch (e: RemoteException) {
            listenerRegistered = false
            _listenerActive.value = false
            HabitatDiag.log("CURBOX", "addListener failed: ${e.message}")
        }
    }

    fun getSelectedPackage(): String? =
        fsm.snapshot.value.selectedPackage
            ?: prefs.getString(KEY_SELECTED_PACKAGE, null)?.takeIf { it.isNotBlank() }

    private fun saveSelectedPackage(packageName: String) {
        prefs.edit().putString(KEY_SELECTED_PACKAGE, packageName).apply()
    }

    fun selectInstallation(packageName: String) {
        if (packageName.isBlank()) return
        saveSelectedPackage(packageName)
        HabitatDiag.log("CURBOX", "Selected installation: $packageName")
        ioScope.launch {
            disconnectInternal()
            probeAndBind(force = true, preferredPackage = packageName)
        }
    }

    fun onForeground() {
        isForeground = true
        cachedEnvAtMs = 0L
        ioScope.launch {
            val current = fsm.snapshot.value
            val api = apiRef.get()
            if (current.hasLiveBinder && api != null) {
                // Re-check grant status on a live binder WITHOUT resetting or unbinding it.
                recheckGrantOnLiveBinder(api)
                return@launch
            }
            probeAndBind(force = false)
        }
    }

    fun onBackground() {
        isForeground = false
        cancelBindTimeout()
        reconnectJob?.cancel()
        reconnectJob = null
        pushDebounceJob?.cancel()
        pushDebounceJob = null
        ioScope.launch {
            fsm.onBackground()
        }
    }

    fun connect() {
        ioScope.launch {
            probeAndBind(force = false)
        }
    }

    /** Explicit user-triggered Re-check: re-reads grant on live binder, or binds if disconnected. */
    fun recheck() {
        cachedEnvAtMs = 0L
        reconnectAttempts.set(0)
        reconnectJob?.cancel()
        reconnectJob = null
        ioScope.launch {
            val api = apiRef.get()
            if (api != null && fsm.snapshot.value.hasLiveBinder) {
                recheckGrantOnLiveBinder(api)
            } else {
                probeAndBind(force = true)
            }
        }
    }

    fun invalidateEnvironmentCache() {
        cachedEnvAtMs = 0L
    }

    private suspend fun recheckGrantOnLiveBinder(api: ICurboxApi) {
        try {
            val version = api.apiVersion()
            val granted = api.isGranted()
            val resolvedMatrix = CurboxCapabilityMatrix.forVersion(version)
            _capabilityMatrix.value = resolvedMatrix
            fsm.onPermissionResultRechecked(granted = granted, apiVersion = version)
            HabitatDiag.log("CURBOX", "Rechecked live binder api=v$version granted=$granted")
            if (granted) {
                registerListenerIfSupported(api, resolvedMatrix)
                refreshAllInternal(api, resolvedMatrix)
                onConnectedAndGranted()
            } else {
                _listenerActive.value = false
                listenerRegistered = false
            }
        } catch (e: DeadObjectException) {
            HabitatDiag.log("CURBOX", "Live binder died during recheck: ${e.message}")
            disconnectInternal()
            probeAndBind(force = true)
        } catch (e: RemoteException) {
            HabitatDiag.log("CURBOX", "Recheck RemoteException: ${e.message}")
            fsm.onError("IPC error while rechecking Curbox: ${e.message ?: "RemoteException"}")
        }
    }

    /**
     * Builds the exact `REQUEST_PERMISSION` [Intent] for `ActivityResultContracts.StartActivityForResult`.
     *
     * Intentionally omits `FLAG_ACTIVITY_NEW_TASK` so Android delivers the caller's package identity
     * (`callingPackage`) to Curbox and returns the permission result reliably to the launching Activity.
     *
     * @return Resolve-verified intent targeting the selected Curbox package, or `null` if unavailable.
     */
    fun buildPermissionIntent(): Intent? {
        val pkg = getSelectedPackage() ?: return null
        val intent = Intent(CurboxContract.ACTION_REQUEST_PERMISSION).setPackage(pkg)
        return if (intent.resolveActivity(context.packageManager) != null) intent else null
    }

    fun markPermissionRequestStarted() {
        ioScope.launch { fsm.onPermissionRequestStarted() }
    }

    /** Called strictly from the Activity Result callback after `REQUEST_PERMISSION` finishes. */
    fun onPermissionActivityResult(resultOk: Boolean) {
        ioScope.launch {
            HabitatDiag.log("CURBOX", "REQUEST_PERMISSION resultOk=$resultOk")
            val api = apiRef.get()
            if (api != null) {
                // Per CURBOX_API.md: always recheck api.isGranted() on a worker thread.
                recheckGrantOnLiveBinder(api)
            } else if (resultOk) {
                probeAndBind(force = true)
            } else {
                fsm.onPermissionFlowCancelled()
            }
        }
    }

    fun buildOpenCurboxIntent(): Intent? {
        val pm = context.packageManager
        val pkg = getSelectedPackage()
        if (pkg != null) {
            pm.getLaunchIntentForPackage(pkg)?.let { return it }
        }
        return pm.getLaunchIntentForPackage(CurboxContract.PKG_CURBOX_RELEASE)
            ?: pm.getLaunchIntentForPackage(CurboxContract.PKG_CURBOX_DEBUG)
    }

    fun inspectEnvironment(forceRefresh: Boolean = false): EnvironmentInfo {
        val now = System.currentTimeMillis()
        if (!forceRefresh && cachedEnvAtMs > 0L && now - cachedEnvAtMs < ENV_CACHE_TTL_MS) {
            return _envInfo.value
        }
        val pm = context.packageManager
        val resolveList = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentServices(Intent(CurboxContract.ACTION_BIND), PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentServices(Intent(CurboxContract.ACTION_BIND), 0)
            }.distinctBy { it.serviceInfo.packageName }
        } catch (e: Exception) {
            HabitatDiag.log("CURBOX", "queryIntentServices failed: ${e.javaClass.simpleName}: ${e.message}")
            emptyList()
        }

        val discovered = resolveList.map { ri ->
            val pkg = ri.serviceInfo.packageName
            CurboxInstallCandidate(
                packageName = pkg,
                serviceName = ri.serviceInfo.name,
                label = ri.loadLabel(pm).toString(),
                versionName = getInstalledVersionName(pm, pkg),
            )
        }
        _candidates.value = discovered

        val savedPkg = prefs.getString(KEY_SELECTED_PACKAGE, null)
        val chosen = discovered.firstOrNull { it.packageName == savedPkg }
            ?: discovered.firstOrNull { it.packageName == CurboxContract.PKG_CURBOX_RELEASE }
            ?: discovered.firstOrNull { it.packageName == CurboxContract.PKG_CURBOX_DEBUG }
            ?: discovered.firstOrNull()

        val fallbackInstalledPkg = chosen?.packageName
            ?: listOf(CurboxContract.PKG_CURBOX_RELEASE, CurboxContract.PKG_CURBOX_DEBUG)
                .firstOrNull { getInstalledVersionName(pm, it) != null }
        val ver = fallbackInstalledPkg?.let { getInstalledVersionName(pm, it) }

        val info = EnvironmentInfo(
            curboxInstalled = fallbackInstalledPkg != null,
            curboxPackage = fallbackInstalledPkg,
            curboxVersionName = ver,
            bindServiceFound = chosen != null,
            bindServiceComponent = chosen?.let { "${it.packageName}/${it.serviceName}" },
        )
        _envInfo.value = info
        cachedEnvAtMs = now
        return info
    }

    private fun getInstalledVersionName(pm: PackageManager, pkg: String): String? = try {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, 0)
        }
        info.versionName ?: "installed"
    } catch (_: PackageManager.NameNotFoundException) {
        null
    } catch (e: Exception) {
        HabitatDiag.log("CURBOX", "getPackageInfo($pkg) error: ${e.message}")
        null
    }

    private suspend fun probeAndBind(
        force: Boolean,
        preferredPackage: String? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        val env = inspectEnvironment(forceRefresh = force)
        val candidate = if (preferredPackage != null) {
            _candidates.value.firstOrNull { it.packageName == preferredPackage }
        } else {
            val saved = prefs.getString(KEY_SELECTED_PACKAGE, null)
            _candidates.value.firstOrNull { it.packageName == saved }
                ?: _candidates.value.firstOrNull { it.packageName == CurboxContract.PKG_CURBOX_RELEASE }
                ?: _candidates.value.firstOrNull()
        }

        val decision = fsm.requestForegroundBind(
            installedPackage = candidate?.packageName ?: env.curboxPackage,
            appVersionName = candidate?.versionName ?: env.curboxVersionName,
            bindServiceAvailable = candidate != null,
            force = force,
        )

        when (decision) {
            is CurboxBindDecision.Skip -> {
                HabitatDiag.log("CURBOX", "Bind skipped: ${decision.reason}")
                if (fsm.snapshot.value.isReady) {
                    completeWaiters(true)
                    true
                } else {
                    false
                }
            }
            is CurboxBindDecision.StartBind -> {
                if (force) {
                    disconnectBinderOnly()
                }
                val target = candidate ?: return@withContext false
                saveSelectedPackage(target.packageName)
                val intent = Intent(CurboxContract.ACTION_BIND).setPackage(target.packageName)
                val accepted = try {
                    context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
                } catch (e: SecurityException) {
                    fsm.onError("SecurityException binding ${target.packageName}: ${e.message}")
                    completeWaiters(false)
                    false
                } catch (e: Exception) {
                    fsm.onError("bindService failed: ${e.javaClass.simpleName}: ${e.message}")
                    completeWaiters(false)
                    false
                }
                if (!accepted) {
                    fsm.onError("bindService() returned false for ${target.packageName}")
                    completeWaiters(false)
                    return@withContext false
                }
                isBound.set(true)
                HabitatDiag.log("CURBOX", "bindService accepted pkg=${target.packageName} attempt=${decision.attemptId}")
                startBindTimeout(decision.attemptId)
                true
            }
        }
    }

    private fun startBindTimeout(attemptId: Long) {
        cancelBindTimeout()
        if (!isForeground) return
        bindTimeoutJob = ioScope.launch {
            delay(CurboxStateMachine.BIND_TIMEOUT_MS)
            if (!isForeground) return@launch
            val timedOut = fsm.onBindTimeout(attemptId)
            if (timedOut) {
                HabitatDiag.log("CURBOX", "Bind timeout (${CurboxStateMachine.BIND_TIMEOUT_MS}ms) attempt=$attemptId")
                safeUnbind()
                completeWaiters(false)
            }
        }
    }

    private fun cancelBindTimeout() {
        bindTimeoutJob?.cancel()
        bindTimeoutJob = null
    }

    private fun scheduleBackoffReconnect(reason: String) {
        if (!isForeground || reconnectJob?.isActive == true) return
        val attempt = reconnectAttempts.incrementAndGet()
        val delayMs = CurboxStateMachine.computeBackoffDelayMs(attempt)
        HabitatDiag.log("CURBOX", "Backoff reconnect #$attempt in ${delayMs}ms ($reason)")
        reconnectJob = ioScope.launch {
            delay(delayMs)
            reconnectJob = null
            if (isForeground && apiRef.get() == null) {
                probeAndBind(force = true)
            }
        }
    }

    suspend fun ensureConnected(timeoutMs: Long = CurboxStateMachine.BIND_TIMEOUT_MS): Boolean =
        withContext(Dispatchers.IO) {
            val existing = apiRef.get()
            if (existing != null && runCatching { existing.isGranted() }.getOrDefault(false)) {
                return@withContext true
            }
            val deferred = CompletableDeferred<Boolean>()
            synchronized(waiterLock) { bindWaiters.add(deferred) }
            try {
                val started = probeAndBind(force = false)
                if (!started) return@withContext false
                withTimeoutOrNull(timeoutMs) { deferred.await() } ?: false
            } finally {
                synchronized(waiterLock) { bindWaiters.remove(deferred) }
            }
        }

    private fun completeWaiters(result: Boolean) {
        val list: List<CompletableDeferred<Boolean>>
        synchronized(waiterLock) {
            list = bindWaiters.toList()
            bindWaiters.clear()
        }
        for (w in list) w.complete(result)
    }

    private fun disconnectBinderOnly() {
        cancelBindTimeout()
        val oldApi = apiRef.getAndSet(null)
        if (oldApi != null && listenerRegistered) {
            runCatching { oldApi.removeListener(listener) }
        }
        listenerRegistered = false
        _listenerActive.value = false
        safeUnbind()
    }

    private suspend fun disconnectInternal() {
        reconnectJob?.cancel()
        reconnectJob = null
        pushDebounceJob?.cancel()
        pushDebounceJob = null
        disconnectBinderOnly()
        fsm.onDisconnected()
        completeWaiters(false)
    }

    fun disconnect() {
        ioScope.launch { disconnectInternal() }
    }

    private fun safeUnbind() {
        if (isBound.getAndSet(false)) {
            try {
                context.unbindService(connection)
            } catch (e: IllegalArgumentException) {
                HabitatDiag.log("CURBOX", "unbindService ignored: ${e.message}")
            } catch (e: Exception) {
                HabitatDiag.log("CURBOX", "unbindService error: ${e.message}")
            }
        }
    }

    fun isConnectedAndGranted(): Boolean = fsm.snapshot.value.isReady

    fun refresh() {
        ioScope.launch {
            val api = apiRef.get() ?: return@launch
            if (runCatching { api.isGranted() }.getOrDefault(false)) {
                refreshAllInternal(api, _capabilityMatrix.value)
            } else {
                fsm.onGrantRevoked()
            }
        }
    }

    // --- Verified Commands (exact CURBOX_API.md names & Bundle types) ---

    fun executeRaw(command: String, args: Bundle = Bundle()): CurboxActionResult {
        if (command in CurboxContract.READ_ONLY_DENYLIST) {
            HabitatDiag.log("CURBOX_CMD", "Blocked read-only denylist command: $command")
            return CurboxActionResult.Rejected(command, "READ_ONLY", "Habitat keeps Curbox focus groups read-only")
        }
        val api = apiRef.get() ?: return CurboxActionResult.Unbound
        val code = try {
            api.execute(command, args) ?: CurboxContract.RESULT_FAILED
        } catch (e: DeadObjectException) {
            HabitatDiag.log("CURBOX_CMD", "$command -> DeadObjectException: ${e.message}")
            return CurboxActionResult.Rejected(command, "DEAD_OBJECT", "Curbox binder died")
        } catch (e: RemoteException) {
            HabitatDiag.log("CURBOX_CMD", "$command -> RemoteException: ${e.message}")
            return CurboxActionResult.Rejected(command, "REMOTE_EXCEPTION", e.message ?: "IPC failure")
        }
        HabitatDiag.log("CURBOX_CMD", "$command -> $code")
        return when (code) {
            CurboxContract.RESULT_OK -> CurboxActionResult.Verified(command, CurboxContract.RESULT_OK)
            CurboxContract.RESULT_DENIED -> {
                ioScope.launch { fsm.onGrantRevoked() }
                CurboxActionResult.Rejected(command, code, "Permission denied in Curbox API settings")
            }
            CurboxContract.RESULT_UNKNOWN_COMMAND ->
                CurboxActionResult.Rejected(command, code, "Command not supported by this Curbox version")
            else ->
                CurboxActionResult.Rejected(command, code, "Curbox could not apply $command")
        }
    }

    suspend fun startFocusVerified(targetGroupId: String, minutes: Int): CurboxActionResult =
        withContext(Dispatchers.IO) {
            val res = executeRaw(
                CurboxContract.CMD_START_FOCUS,
                Bundle().apply {
                    putString(CurboxContract.ARG_TARGET, targetGroupId)
                    putInt(CurboxContract.ARG_MINUTES, minutes.coerceAtLeast(1))
                },
            )
            if (!res.isSuccess) return@withContext res
            val api = apiRef.get() ?: return@withContext CurboxActionResult.Unbound
            refreshAllInternal(api, _capabilityMatrix.value)
            if (_focusActive.value?.active == true) {
                CurboxActionResult.Verified(CurboxContract.CMD_START_FOCUS, "Focus started (${minutes}m)")
            } else {
                CurboxActionResult.StateUnchanged(CurboxContract.CMD_START_FOCUS, "active=true", "active=false")
            }
        }

    suspend fun stopFocusVerified(): CurboxActionResult = withContext(Dispatchers.IO) {
        val res = executeRaw(CurboxContract.CMD_STOP_FOCUS)
        if (!res.isSuccess) return@withContext res
        val api = apiRef.get() ?: return@withContext CurboxActionResult.Unbound
        refreshAllInternal(api, _capabilityMatrix.value)
        if (_focusActive.value?.active != true) {
            CurboxActionResult.Verified(CurboxContract.CMD_STOP_FOCUS, "Active focus session stopped")
        } else {
            CurboxActionResult.StateUnchanged(CurboxContract.CMD_STOP_FOCUS, "active=false", "active=true")
        }
    }

    private suspend fun setToggleVerified(
        command: String,
        args: Bundle,
        expected: Boolean,
        readBack: () -> Boolean?,
    ): CurboxActionResult = withContext(Dispatchers.IO) {
        val res = executeRaw(command, args)
        if (!res.isSuccess) return@withContext res
        val api = apiRef.get() ?: return@withContext CurboxActionResult.Unbound
        refreshAllInternal(api, _capabilityMatrix.value)
        val actual = readBack()
        when {
            actual == expected -> CurboxActionResult.Verified(command, if (expected) "enabled" else "paused")
            actual == null -> CurboxActionResult.Verified(command, "OK (no read-back in Curbox API)")
            else -> CurboxActionResult.StateUnchanged(command, "state=$expected", "state=$actual")
        }
    }

    private fun targetBundle(enable: Boolean, targetId: String? = null): Bundle = Bundle().apply {
        targetId?.let { putString(CurboxContract.ARG_TARGET, it) }
        putBoolean(CurboxContract.ARG_ENABLE, enable)
    }

    suspend fun setBlockGroupVerified(groupId: String, enable: Boolean): CurboxActionResult =
        setToggleVerified(CurboxContract.CMD_SET_APP_BLOCKER_GROUP, targetBundle(enable, groupId), enable) {
            _blockGroups.value.firstOrNull { it.id == groupId }?.isActive
        }

    suspend fun setGrayscaleGroupVerified(groupId: String, enable: Boolean): CurboxActionResult =
        setToggleVerified(CurboxContract.CMD_SET_GRAYSCALE_GROUP, targetBundle(enable, groupId), enable) {
            _grayscaleGroups.value.firstOrNull { it.id == groupId }?.isActive
        }

    suspend fun setKeywordGroupVerified(groupId: String, enable: Boolean): CurboxActionResult =
        setToggleVerified(CurboxContract.CMD_SET_KEYWORD_GROUP, targetBundle(enable, groupId), enable) {
            _keywordGroups.value.firstOrNull { it.id == groupId }?.isActive
        }

    suspend fun setReelBlockerVerified(enable: Boolean): CurboxActionResult =
        setToggleVerified(CurboxContract.CMD_SET_REEL_BLOCKER, targetBundle(enable), enable) {
            _globalToggles.value.reelBlocker
        }

    suspend fun setReelCounterVerified(enable: Boolean): CurboxActionResult =
        setToggleVerified(CurboxContract.CMD_SET_REEL_COUNTER, targetBundle(enable), enable) {
            _globalToggles.value.reelCounter
        }

    suspend fun setUiHiderVerified(enable: Boolean): CurboxActionResult =
        setToggleVerified(CurboxContract.CMD_SET_UI_HIDER, targetBundle(enable), enable) {
            _globalToggles.value.uiHider
        }

    suspend fun setDndVerified(enable: Boolean): CurboxActionResult =
        setToggleVerified(CurboxContract.CMD_SET_DND, targetBundle(enable), enable) { null }

    /** Registers Habitat's optional Camera Proof unlock requirement (requires API v3+). */
    suspend fun registerHabitatUnlockCondition(): CurboxActionResult = withContext(Dispatchers.IO) {
        val ver = fsm.snapshot.value.apiVersion
        if (ver < CurboxContract.MIN_UNLOCK_CONDITION_API_VERSION) {
            return@withContext CurboxActionResult.Rejected(
                CurboxContract.CMD_REGISTER_UNLOCK_CONDITION,
                "VERSION",
                "Requires Curbox API v3+ (current v$ver)",
            )
        }
        val res = executeRaw(
            CurboxContract.CMD_REGISTER_UNLOCK_CONDITION,
            Bundle().apply {
                putString(CurboxContract.ARG_ID, CurboxContract.HABITAT_CONDITION_ID)
                putString(CurboxContract.ARG_LABEL, CurboxContract.HABITAT_CONDITION_LABEL)
                putString(CurboxContract.ARG_ACTIVITY, CurboxContract.HABITAT_CONDITION_ACTIVITY)
            },
        )
        if (res.isSuccess) refresh()
        res
    }

    /** Removes Habitat's optional Camera Proof unlock requirement (idempotent no-op if absent). */
    suspend fun removeHabitatUnlockCondition(): CurboxActionResult = withContext(Dispatchers.IO) {
        val res = executeRaw(
            CurboxContract.CMD_REMOVE_UNLOCK_CONDITION,
            Bundle().apply {
                putString(CurboxContract.ARG_ID, CurboxContract.HABITAT_CONDITION_ID)
            },
        )
        if (res.isSuccess) refresh()
        res
    }

    /** Applies a synced Focus Session's logical lock tier using read-only group mapping. */
    suspend fun applyLogicalTierLock(
        session: ActiveFocusSyncState,
        localMap: LocalCurboxGroupMap,
    ): List<CurboxActionResult> = withContext(Dispatchers.IO) {
        val target = SyncMergeEngine.resolveLocalCurboxTarget(session, localMap) ?: return@withContext emptyList()
        val api = apiRef.get() ?: return@withContext listOf(CurboxActionResult.Unbound)
        if (!runCatching { api.isGranted() }.getOrDefault(false)) {
            return@withContext listOf(
                CurboxActionResult.Rejected("LOCK_SYNC", CurboxContract.RESULT_DENIED, "Curbox permission needed"),
            )
        }
        val results = mutableListOf<CurboxActionResult>()
        val enable = session.state == SyncFocusState.ACTIVE
        val remainingMins = ((session.remainingMsAt(System.currentTimeMillis()) + 59_999L) / 60_000L)
            .toInt()
            .coerceAtLeast(1)

        if (target.focusGroupId.isNotBlank()) {
            results.add(
                if (enable) startFocusVerified(target.focusGroupId, remainingMins) else stopFocusVerified(),
            )
        }
        if (target.appBlockerGroupId.isNotBlank()) {
            results.add(setBlockGroupVerified(target.appBlockerGroupId, enable))
        }
        if (target.grayscaleGroupId.isNotBlank()) {
            results.add(setGrayscaleGroupVerified(target.grayscaleGroupId, enable))
        }
        if (target.keywordGroupId.isNotBlank()) {
            results.add(setKeywordGroupVerified(target.keywordGroupId, enable))
        }
        results
    }

    /**
     * Reconciles local Curbox distraction groups against a wall-clock [LockdownSyncState].
     * Uses Tier 1 / Tier 2 mappings when configured, falling back gracefully to a single mapped
     * group if only one group exists on this device.
     */
    suspend fun applyLockdownState(
        lockdown: LockdownSyncState,
        localMap: LocalCurboxGroupMap,
        nowMs: Long = System.currentTimeMillis(),
    ): List<CurboxActionResult> = withContext(Dispatchers.IO) {
        val targets = buildList {
            localMap.resolveTierTargets(lockdown.activeTier)?.let { add(it) }
            if (lockdown.mode == SyncLockdownMode.LOCKED || lockdown.isExpiredAt(nowMs)) {
                addAll(localMap.allLockdownTargets())
            }
        }.distinct()
        if (targets.isEmpty()) return@withContext emptyList()
        val api = apiRef.get() ?: return@withContext listOf(CurboxActionResult.Unbound)
        if (!runCatching { api.isGranted() }.getOrDefault(false)) {
            return@withContext listOf(
                CurboxActionResult.Rejected("LOCKDOWN_RECONCILE", CurboxContract.RESULT_DENIED, "Curbox permission needed"),
            )
        }
        val shouldLock = !lockdown.isBumTimeActiveAt(nowMs)
        val results = mutableListOf<CurboxActionResult>()
        val seenBlock = mutableSetOf<String>()
        val seenGray = mutableSetOf<String>()
        val seenKeyword = mutableSetOf<String>()
        for (target in targets) {
            if (target.appBlockerGroupId.isNotBlank() && seenBlock.add(target.appBlockerGroupId)) {
                results.add(setBlockGroupVerified(target.appBlockerGroupId, enable = shouldLock))
            }
            if (target.grayscaleGroupId.isNotBlank() && seenGray.add(target.grayscaleGroupId)) {
                results.add(setGrayscaleGroupVerified(target.grayscaleGroupId, enable = shouldLock))
            }
            if (target.keywordGroupId.isNotBlank() && seenKeyword.add(target.keywordGroupId)) {
                results.add(setKeywordGroupVerified(target.keywordGroupId, enable = shouldLock))
            }
        }
        results
    }

    suspend fun queryRaw(stateKey: String): String = withContext(Dispatchers.IO) {
        val api = apiRef.get() ?: return@withContext "UNBOUND"
        try {
            api.query(stateKey) ?: "null"
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            "ERROR: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    suspend fun listRaw(kindKey: String): String = withContext(Dispatchers.IO) {
        val api = apiRef.get() ?: return@withContext "UNBOUND"
        try {
            api.list(kindKey) ?: "null"
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            "ERROR: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    suspend fun runDiagnosticPing(): CurboxPingResult = withContext(Dispatchers.IO) {
        val ts = LocalTime.now().format(PING_TIME_FMT)
        val env = inspectEnvironment(forceRefresh = true)
        val api = apiRef.get()
        if (api == null) {
            val details = "api=UNBOUND\ncurbox=${env.curboxPackage ?: "MISSING"} v=${env.curboxVersionName ?: "-"}\nservice=${env.bindServiceComponent ?: "NOT_FOUND"}"
            val res = CurboxPingResult(ts, false, "Curbox offline / unbound", details)
            _lastPingResult.value = res
            return@withContext res
        }
        val lines = mutableListOf<String>()
        var apiVer = 0
        var granted = false
        var ok = true
        try {
            apiVer = api.apiVersion()
            lines.add("apiVersion() -> $apiVer")
        } catch (t: Throwable) {
            ok = false
            lines.add("apiVersion() -> ${t.javaClass.simpleName}: ${t.message}")
        }
        try {
            granted = api.isGranted()
            lines.add("isGranted() -> $granted")
        } catch (t: Throwable) {
            ok = false
            lines.add("isGranted() -> ${t.javaClass.simpleName}: ${t.message}")
        }
        if (granted) {
            fsm.onHandshakeCompleted(getSelectedPackage() ?: env.curboxPackage.orEmpty(), apiVer, true, env.curboxVersionName)
            runCatching { api.list(CurboxContract.LIST_STATUS) }
                .onSuccess { lines.add("list(STATUS) -> ${it?.take(220) ?: "null"}") }
                .onFailure { ok = false; lines.add("list(STATUS) -> ${it.javaClass.simpleName}: ${it.message}") }
            runCatching { api.query(CurboxContract.QUERY_FOCUS_ACTIVE) }
                .onSuccess { lines.add("query(FOCUS_ACTIVE) -> ${it?.take(180) ?: "null"}") }
                .onFailure { ok = false; lines.add("query(FOCUS_ACTIVE) -> ${it.javaClass.simpleName}: ${it.message}") }
            runCatching { api.query(CurboxContract.QUERY_SCREENTIME_TODAY) }
                .onSuccess { lines.add("query(SCREENTIME_TODAY) -> ${it?.take(120) ?: "null"}") }
                .onFailure { ok = false; lines.add("query(SCREENTIME_TODAY) -> ${it.javaClass.simpleName}: ${it.message}") }
        } else {
            ok = false
            fsm.onHandshakeCompleted(getSelectedPackage() ?: env.curboxPackage.orEmpty(), apiVer, false, env.curboxVersionName)
            lines.add("isGranted()=false — tap Request Approval to run Curbox REQUEST_PERMISSION flow.")
        }
        val summary = when {
            !granted -> "Connected (API v$apiVer) · Tap Request Approval"
            ok -> "Ping OK · API v$apiVer ready"
            else -> "Partial error · API v$apiVer"
        }
        val result = CurboxPingResult(ts, ok && granted, summary, lines.joinToString("\n"))
        _lastPingResult.value = result
        result
    }

    private inline fun refreshSafely(label: String, block: () -> Unit) {
        try {
            block()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            HabitatDiag.log("CURBOX_REFRESH", "$label failed: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    private fun refreshAllInternal(api: ICurboxApi, activeMatrix: CurboxCapabilityMatrix) {
        refreshSafely(CurboxContract.LIST_STATUS) {
            val raw = api.list(CurboxContract.LIST_STATUS)
            if (!raw.isNullOrBlank()) {
                val o = JSONObject(raw)
                _globalToggles.value = GlobalToggles(
                    keywordBlocker = o.optBooleanOrNull("keywordBlocker"),
                    reelBlocker = o.optBooleanOrNull("reelBlocker"),
                    reelCounter = o.optBooleanOrNull("reelCounter"),
                    uiHider = o.optBooleanOrNull("uiHider"),
                    focusPhase = o.optString("focusPhase"),
                    rawJson = raw,
                )
            }
        }
        refreshSafely(CurboxContract.LIST_FOCUS_GROUPS) {
            val raw = api.list(CurboxContract.LIST_FOCUS_GROUPS)
            if (!raw.isNullOrBlank()) {
                val arr = JSONArray(raw)
                _focusGroups.value = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    FocusGroup(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        appsCount = o.optInt("apps", 0),
                        websitesCount = o.optInt("websites", 0),
                        blockMode = o.optString("blockMode"),
                        exitable = o.optBoolean("exitable", true),
                        autoTurnOnDnd = o.optBoolean("autoTurnOnDnd", false),
                    )
                }
            }
        }
        refreshSafely(CurboxContract.LIST_APP_BLOCKER_GROUPS) {
            val raw = api.list(CurboxContract.LIST_APP_BLOCKER_GROUPS)
            if (!raw.isNullOrBlank()) {
                val arr = JSONArray(raw)
                _blockGroups.value = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    BlockGroup(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        isActive = o.optBoolean("isActive", false),
                        appsCount = o.optInt("apps", 0),
                    )
                }
            }
        }
        refreshSafely(CurboxContract.LIST_GRAYSCALE_GROUPS) {
            val raw = api.list(CurboxContract.LIST_GRAYSCALE_GROUPS)
            _grayscaleGroups.value = if (raw.isNullOrBlank()) emptyList() else parseToggled(raw) { o ->
                ToggledGroup(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    isActive = o.optBoolean("isActive", false),
                    subtitle = "${o.optInt("apps", 0)} apps",
                )
            }
        }
        refreshSafely(CurboxContract.LIST_KEYWORD_GROUPS) {
            val raw = api.list(CurboxContract.LIST_KEYWORD_GROUPS)
            _keywordGroups.value = if (raw.isNullOrBlank()) emptyList() else parseToggled(raw) { o ->
                ToggledGroup(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    isActive = o.optBoolean("isActive", false),
                    subtitle = "${o.optInt("keywords", 0)} keywords",
                )
            }
        }
        refreshSafely(CurboxContract.LIST_UI_HIDER_SCRIPTS) {
            val raw = api.list(CurboxContract.LIST_UI_HIDER_SCRIPTS)
            val parsed = if (raw.isNullOrBlank()) emptyList() else parseToggled(raw) { o ->
                UiHiderScript(
                    id = o.optString("id"),
                    label = o.optString("label"),
                    packageName = o.optString("packageName"),
                    isEnabled = o.optBoolean("isEnabled", false),
                )
            }
            _uiHiderScripts.value = parsed
            _capabilityMatrix.value = _capabilityMatrix.value.copy(uiHiderToggleAvailable = parsed.isNotEmpty())
        }
        if (activeMatrix.supportsUnlockConditionsRead) {
            refreshSafely(CurboxContract.LIST_UNLOCK_CONDITIONS) {
                val raw = api.list(CurboxContract.LIST_UNLOCK_CONDITIONS)
                _unlockConditions.value = if (raw.isNullOrBlank()) emptyList() else parseToggled(raw) { o ->
                    UnlockConditionEntry(
                        packageName = o.optString("packageName"),
                        id = o.optString("id"),
                        label = o.optString("label"),
                        activityName = o.optString("activityName"),
                    )
                }
            }
        }
        refreshSafely(CurboxContract.QUERY_FOCUS_ACTIVE) {
            val raw = api.query(CurboxContract.QUERY_FOCUS_ACTIVE)
            if (!raw.isNullOrBlank()) {
                val fa = JSONObject(raw)
                _focusActive.value = FocusActive(
                    active = fa.optString("active") == "true",
                    groupName = fa.optString("focus_group"),
                    remainingMinutes = fa.optString("focus_remaining").toIntOrNull() ?: 0,
                    groupId = if (activeMatrix.supportsFocusEndsAt) fa.optString("focus_group_id") else "",
                    endsAtMs = if (activeMatrix.supportsFocusEndsAt) fa.optString("focus_ends_at").toLongOrNull() ?: 0L else 0L,
                    phase = if (activeMatrix.supportsPomodoro) fa.optString("focus_phase") else "",
                    pomodoroFocusMinutes = if (activeMatrix.supportsPomodoro) fa.optString("pomodoro_focus_minutes").toIntOrNull() ?: 0 else 0,
                    pomodoroBreakMinutes = if (activeMatrix.supportsPomodoro) fa.optString("pomodoro_break_minutes").toIntOrNull() ?: 0 else 0,
                    pomodoroRounds = if (activeMatrix.supportsPomodoro) fa.optString("pomodoro_rounds").toIntOrNull() ?: 0 else 0,
                    pomodoroCompleted = if (activeMatrix.supportsPomodoro) fa.optString("pomodoro_completed").toIntOrNull() ?: 0 else 0,
                )
            }
        }
        refreshSafely(CurboxContract.QUERY_SCREENTIME_TODAY) {
            val raw = api.query(CurboxContract.QUERY_SCREENTIME_TODAY)
            if (!raw.isNullOrBlank()) {
                _screenTimeToday.value = JSONObject(raw).optString("screentime").toIntOrNull() ?: 0
            }
        }
        refreshSafely(CurboxContract.QUERY_REELS_TODAY) {
            val raw = api.query(CurboxContract.QUERY_REELS_TODAY)
            if (!raw.isNullOrBlank()) {
                _reelsToday.value = JSONObject(raw).optString("reels").toIntOrNull() ?: 0
            }
        }
    }

    private fun JSONObject.optBooleanOrNull(key: String): Boolean? =
        if (has(key) && !isNull(key)) optBoolean(key, false) else null

    private inline fun <T> parseToggled(json: String, mapItem: (JSONObject) -> T): List<T> {
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            mapItem(o)
        }
    }

    companion object {
        const val PREFS_NAME = "habitat_curbox_fsm_prefs"
        const val KEY_SELECTED_PACKAGE = "selected_curbox_package"
        private const val PUSH_DEBOUNCE_MS = 250L
        private const val ENV_CACHE_TTL_MS = 30_000L
        private val PING_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

        /** Read saved Curbox package for strict caller verification inside [CurboxUnlockConditionActivity]. */
        fun readSavedCurboxPackage(context: Context): String? =
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_SELECTED_PACKAGE, null)
                ?.takeIf { it.isNotBlank() }
    }
}

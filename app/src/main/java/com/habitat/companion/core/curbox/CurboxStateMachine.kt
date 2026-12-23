package com.habitat.companion.core.curbox

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Strict Finite State Machine for the Curbox AIDL Binder connection.
 *
 * Key guarantees:
 * - Single-flight transitions protected by a [Mutex] (zero duplicate concurrent probes).
 * - A live [CurboxFsmState.CONNECTED_UNGRANTED] binder is NEVER reset or unbound as "stale".
 * - Foreground probe deduplication ignores calls while binding, awaiting permission, or live.
 * - Background (`ON_STOP`) transitions signal pending bind-timeout cancellation without dropping a live binder.
 */
enum class CurboxFsmState {
    NOT_INSTALLED,
    DISCONNECTED,
    BINDING,
    CONNECTED_UNGRANTED,
    REQUESTING_PERMISSION,
    READY,
    ERROR,
}

data class CurboxFsmSnapshot(
    val state: CurboxFsmState = CurboxFsmState.DISCONNECTED,
    val selectedPackage: String? = null,
    val appVersionName: String? = null,
    val apiVersion: Int = 0,
    val bindAttemptId: Long = 0L,
    val errorMessage: String? = null,
    val flavorNotice: String? = null,
    val shouldCancelBindTimeout: Boolean = false,
) {
    val hasLiveBinder: Boolean
        get() = state == CurboxFsmState.CONNECTED_UNGRANTED ||
            state == CurboxFsmState.REQUESTING_PERMISSION ||
            state == CurboxFsmState.READY

    val isReady: Boolean
        get() = state == CurboxFsmState.READY
}

sealed interface CurboxBindDecision {
    data class StartBind(val attemptId: Long, val packageName: String) : CurboxBindDecision
    data class Skip(val reason: String) : CurboxBindDecision
}

class CurboxStateMachine(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val foregroundCooldownMs: Long = DEFAULT_FOREGROUND_COOLDOWN_MS,
) {
    private val mutex = Mutex()
    private val _snapshot = MutableStateFlow(CurboxFsmSnapshot())
    val snapshot: StateFlow<CurboxFsmSnapshot> = _snapshot.asStateFlow()

    private var lastForegroundProbeMs: Long = 0L
    private var nextAttemptId: Long = 0L

    /**
     * Decides whether a foreground probe should initiate a new bind.
     * Single-flight: skips if already `BINDING`, `CONNECTED_UNGRANTED`, `REQUESTING_PERMISSION`,
     * `READY`, or within [foregroundCooldownMs] of the last probe.
     */
    suspend fun requestForegroundBind(
        installedPackage: String?,
        appVersionName: String?,
        bindServiceAvailable: Boolean,
        force: Boolean = false,
    ): CurboxBindDecision = mutex.withLock {
        val current = _snapshot.value
        val notice = CurboxContract.flavorNotice(appVersionName)

        if (installedPackage == null || !bindServiceAvailable) {
            val nextState = if (installedPackage == null) CurboxFsmState.NOT_INSTALLED else CurboxFsmState.ERROR
            val err = if (installedPackage == null) {
                "Curbox is not installed"
            } else {
                val ver = appVersionName?.let { " v$it" }.orEmpty()
                "Curbox$ver exposes no ${CurboxContract.ACTION_BIND} service"
            }
            _snapshot.value = current.copy(
                state = nextState,
                selectedPackage = installedPackage,
                appVersionName = appVersionName,
                errorMessage = err,
                flavorNotice = notice,
                shouldCancelBindTimeout = true,
            )
            return@withLock CurboxBindDecision.Skip(err)
        }

        if (!force) {
            // NEVER reset/unbind a live CONNECTED_UNGRANTED binder as "stale"!
            when (current.state) {
                CurboxFsmState.BINDING -> return@withLock CurboxBindDecision.Skip("already_binding")
                CurboxFsmState.CONNECTED_UNGRANTED -> return@withLock CurboxBindDecision.Skip("connected_ungranted_live")
                CurboxFsmState.REQUESTING_PERMISSION -> return@withLock CurboxBindDecision.Skip("requesting_permission")
                CurboxFsmState.READY -> return@withLock CurboxBindDecision.Skip("already_ready")
                else -> Unit
            }
            val now = clockMs()
            if (lastForegroundProbeMs > 0L && now - lastForegroundProbeMs < foregroundCooldownMs) {
                return@withLock CurboxBindDecision.Skip("foreground_cooldown")
            }
            lastForegroundProbeMs = now
        } else {
            lastForegroundProbeMs = clockMs()
        }

        val attemptId = ++nextAttemptId
        _snapshot.value = CurboxFsmSnapshot(
            state = CurboxFsmState.BINDING,
            selectedPackage = installedPackage,
            appVersionName = appVersionName,
            apiVersion = 0,
            bindAttemptId = attemptId,
            errorMessage = null,
            flavorNotice = notice,
            shouldCancelBindTimeout = false,
        )
        CurboxBindDecision.StartBind(attemptId = attemptId, packageName = installedPackage)
    }

    suspend fun onHandshakeCompleted(
        packageName: String,
        apiVersion: Int,
        granted: Boolean,
        appVersionName: String? = _snapshot.value.appVersionName,
    ) = mutex.withLock {
        val current = _snapshot.value
        val nextState = if (granted) CurboxFsmState.READY else CurboxFsmState.CONNECTED_UNGRANTED
        _snapshot.value = current.copy(
            state = nextState,
            selectedPackage = packageName,
            appVersionName = appVersionName,
            apiVersion = apiVersion,
            errorMessage = null,
            flavorNotice = CurboxContract.flavorNotice(appVersionName),
            shouldCancelBindTimeout = true,
        )
    }

    suspend fun onPermissionRequestStarted(): Boolean = mutex.withLock {
        val current = _snapshot.value
        if (current.state != CurboxFsmState.CONNECTED_UNGRANTED &&
            current.state != CurboxFsmState.READY
        ) {
            return@withLock false
        }
        _snapshot.value = current.copy(
            state = CurboxFsmState.REQUESTING_PERMISSION,
            errorMessage = null,
            shouldCancelBindTimeout = true,
        )
        true
    }

    suspend fun onPermissionResultRechecked(granted: Boolean, apiVersion: Int) = mutex.withLock {
        val current = _snapshot.value
        val next = if (granted) CurboxFsmState.READY else CurboxFsmState.CONNECTED_UNGRANTED
        _snapshot.value = current.copy(
            state = next,
            apiVersion = if (apiVersion > 0) apiVersion else current.apiVersion,
            errorMessage = null,
            shouldCancelBindTimeout = true,
        )
    }

    suspend fun onPermissionFlowCancelled() = mutex.withLock {
        val current = _snapshot.value
        if (current.state == CurboxFsmState.REQUESTING_PERMISSION) {
            _snapshot.value = current.copy(
                state = CurboxFsmState.CONNECTED_UNGRANTED,
                errorMessage = null,
            )
        }
    }

    suspend fun onBindTimeout(attemptId: Long): Boolean = mutex.withLock {
        val current = _snapshot.value
        if (current.state == CurboxFsmState.BINDING && current.bindAttemptId == attemptId) {
            _snapshot.value = current.copy(
                state = CurboxFsmState.ERROR,
                errorMessage = "Bind timed out waiting for Curbox service — tap Re-check or open Curbox API Settings",
                shouldCancelBindTimeout = true,
            )
            true
        } else {
            false
        }
    }

    /**
     * Called on `ON_STOP` / app backgrounding.
     * Cancels pending bind-timeout jobs while leaving any live binder untouched.
     */
    suspend fun onBackground() = mutex.withLock {
        val current = _snapshot.value
        if (current.state == CurboxFsmState.BINDING) {
            _snapshot.value = current.copy(shouldCancelBindTimeout = true)
        }
    }

    suspend fun onDisconnected(reason: String? = null) = mutex.withLock {
        val current = _snapshot.value
        _snapshot.value = current.copy(
            state = if (reason.isNullOrBlank()) CurboxFsmState.DISCONNECTED else CurboxFsmState.ERROR,
            apiVersion = 0,
            errorMessage = reason,
            shouldCancelBindTimeout = true,
        )
    }

    suspend fun onError(message: String) = mutex.withLock {
        val current = _snapshot.value
        _snapshot.value = current.copy(
            state = CurboxFsmState.ERROR,
            errorMessage = message,
            shouldCancelBindTimeout = true,
        )
    }

    suspend fun onGrantRevoked() = mutex.withLock {
        val current = _snapshot.value
        if (current.hasLiveBinder) {
            _snapshot.value = current.copy(
                state = CurboxFsmState.CONNECTED_UNGRANTED,
                errorMessage = null,
            )
        }
    }

    companion object {
        const val DEFAULT_FOREGROUND_COOLDOWN_MS = 2_500L
        const val BIND_TIMEOUT_MS = 5_000L
        const val MAX_BACKOFF_DELAY_MS = 30_000L

        /** Pure capped exponential backoff schedule: 1s, 2s, 4s, 8s, 16s, 30s max. */
        fun computeBackoffDelayMs(attempt: Int): Long {
            val safeShift = (attempt - 1).coerceIn(0, 5)
            return minOf(MAX_BACKOFF_DELAY_MS, 1_000L shl safeShift)
        }
    }
}

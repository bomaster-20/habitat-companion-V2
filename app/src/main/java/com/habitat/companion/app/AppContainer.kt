package com.habitat.companion.app

import android.app.Application
import com.habitat.companion.feature.anki.AnkiRepository
import com.habitat.companion.feature.tasks.calendar.SafeCalendarRepository
import com.habitat.companion.core.curbox.CurboxClient
import com.habitat.companion.core.curbox.CurboxContract
import com.habitat.companion.core.curbox.CurboxFsmState
import com.habitat.companion.feature.lockdown.TimeBankStore
import com.habitat.companion.core.shizuku.ShizukuManager
import com.habitat.companion.core.curbox.CurboxActionResult
import com.habitat.companion.core.diag.HabitatDiag
import com.habitat.companion.core.curbox.PassAlarmScheduler
import com.habitat.companion.core.curbox.PassReconciler
import com.habitat.companion.core.curbox.SystemApiHub
import com.habitat.companion.feature.tasks.AgendaRepository
import com.habitat.companion.core.database.AppearanceStore
import com.habitat.companion.core.database.AppPreferences
import com.habitat.companion.feature.proofs.GeminiProofVerifier
import com.habitat.companion.feature.tasks.GoogleTasksClient
import com.habitat.companion.core.database.HabitatTasksDatabase
import com.habitat.companion.core.database.LedgerDatabase
import com.habitat.companion.core.database.SyncedAppearanceMapper
import com.habitat.companion.core.sync.ActiveFocusSyncState
import com.habitat.companion.core.sync.DriveAppDataTransport
import com.habitat.companion.core.sync.LanSyncEngine
import com.habitat.companion.core.sync.LockdownSyncState
import com.habitat.companion.core.sync.PairingVaultSessionManager
import com.habitat.companion.core.sync.SafFolderTransport
import com.habitat.companion.core.sync.SyncCoordinator
import com.habitat.companion.core.sync.SyncMergeEngine
import com.habitat.companion.core.sync.SyncFocusState
import com.habitat.companion.core.sync.SyncPrefsStore
import com.habitat.companion.core.runtime.FocusSessionForegroundService
import com.habitat.companion.core.runtime.HabitatRuntimeCoordinator
import com.habitat.companion.ui.state.ActivePass
import com.habitat.companion.feature.settings.AndroidAppIconSwitcher
import com.habitat.companion.feature.tasks.CalendarRepository
import com.habitat.companion.ui.state.CameraXProofCaptureRepository
import com.habitat.companion.ui.state.CurboxBridge
import com.habitat.companion.ui.state.CurboxConnectionState as UiCurboxConnectionState
import com.habitat.companion.ui.state.CurboxTarget as UiCurboxTarget
import com.habitat.companion.ui.state.DeltaTone
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.LedgerDeltas
import com.habitat.companion.ui.state.LedgerEvent as UiLedgerEvent
import com.habitat.companion.ui.state.LedgerEventType as UiLedgerEventType
import com.habitat.companion.ui.state.LedgerOrigin as UiLedgerOrigin
import com.habitat.companion.ui.state.JsonlLedgerSyncRepository
import com.habitat.companion.ui.state.LedgerRepository
import com.habitat.companion.ui.state.LedgerSyncRepository
import com.habitat.companion.ui.state.PassType as UiPassType
import com.habitat.companion.ui.state.ProofCaptureRepository
import com.habitat.companion.ui.state.RealCurboxBridge
import com.habitat.companion.ui.state.SqliteLedgerRepository
import com.habitat.companion.ui.state.SyncStatus as UiSyncStatus
import com.habitat.companion.ui.state.TargetCategory
import com.habitat.companion.ui.state.TargetStatus
import com.habitat.companion.ui.state.UiHiderScript as UiHiderScriptModel
import com.habitat.companion.ledger.CurboxTargetSnapshot
import com.habitat.companion.ledger.EconomyConfig
import com.habitat.companion.ledger.FocusStakeState
import com.habitat.companion.ledger.LedgerEvent
import com.habitat.companion.ledger.LedgerFolder
import com.habitat.companion.ledger.OwnedPass
import com.habitat.companion.ledger.PassTarget
import com.habitat.companion.ledger.PassTargetKind
import com.habitat.companion.ledger.RpgEngine
import com.habitat.companion.ledger.partitionPassTargets
import com.habitat.companion.plugin.EarnContext
import com.habitat.companion.plugin.EarnOutcome
import com.habitat.companion.plugin.EarnProvider
import com.habitat.companion.plugin.PluginDescriptor
import com.habitat.companion.plugin.PluginRegistry
import com.habitat.companion.plugin.RuleTrigger
import com.habitat.companion.plugin.UnlockContext
import com.habitat.companion.plugin.UnlockGate
import com.habitat.companion.plugin.UnlockResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Process entry point owning the single lazy [AppContainer] instance and triggering
 * asynchronous runtime initialization on app startup.
 */
class HabitatCompanionApp : Application() {

    val appContainer: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        appContainer.initialize()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        com.habitat.companion.feature.rpg.EngravingBitmapCache.trimMemory(level)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        com.habitat.companion.feature.rpg.EngravingBitmapCache.clearAll()
    }
}

/**
 * Pure two-phase pass transaction helper — testable in JUnit without Android.
 * Typed multi-reducer edition: any mix of Focus stop, group pauses and global toggles,
 * with strict Prepare -> Execute -> Verify -> Commit OR Rollback semantics and a
 * snapshot-first rule: a target already Off is skipped entirely, never executed, and
 * never recorded as `actuallyDisabled`.
 */
object PassTransactionEngine {
    data class Outcome(
        val committed: Boolean,
        val message: String,
        val stoppedFocus: Boolean = false,
        val disabledTargets: List<PassTarget> = emptyList(),
        val failure: CurboxActionResult? = null
    )

    suspend fun executeAndVerify(
        focusCurrentlyActive: Boolean,
        targets: List<PassTarget>,
        executeStopFocus: suspend () -> CurboxActionResult,
        executeDisable: suspend (PassTarget) -> CurboxActionResult,
        rollbackEnable: suspend (PassTarget) -> Unit = {}
    ): Outcome {
        val focusTargets = targets.filter { it.kind == PassTargetKind.FOCUS }
        val didStopFocus = focusTargets.isNotEmpty() && focusCurrentlyActive
        if (didStopFocus) {
            val stopResult = executeStopFocus()
            if (!stopResult.isSuccess) {
                return Outcome(
                    committed = false,
                    message = stopResult.toUserMessage(),
                    failure = stopResult
                )
            }
        }

        val disabled = mutableListOf<PassTarget>()
        for (target in targets.distinctBy { it.stableKey }.filter { it.kind != PassTargetKind.FOCUS }) {
            val res = executeDisable(target)
            if (!res.isSuccess) {
                // Roll back every target already disabled earlier in THIS transaction
                for (prev in disabled) {
                    rollbackEnable(prev)
                }
                return Outcome(
                    committed = false,
                    message = res.toUserMessage(),
                    failure = res
                )
            }
            disabled.add(target)
        }

        return Outcome(
            committed = true,
            message = buildString {
                if (didStopFocus) append("Focus stopped")
                if (didStopFocus && disabled.isNotEmpty()) append(" • ")
                if (disabled.isNotEmpty()) {
                    append("Paused ${disabled.size} reducer${if (disabled.size == 1) "" else "s"}")
                }
                if (!didStopFocus && disabled.isEmpty()) append("Pass activated (no Curbox targets selected)")
            },
            stoppedFocus = didStopFocus,
            disabledTargets = disabled
        )
    }
}

/**
 * Application-scoped dependency container assembling persistence (SQLite ledger/tasks, DataStore),
 * external bridges (Curbox IPC, Shizuku, AnkiDroid, Calendar, Google Tasks), AI proof verification,
 * cross-device sync, and the shared [HabitatViewModel] factory wiring without a DI framework.
 */
class AppContainer(private val app: HabitatCompanionApp) {

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val ledgerDatabase: LedgerDatabase by lazy { LedgerDatabase.getInstance(app) }
    val tasksDatabase: HabitatTasksDatabase by lazy { HabitatTasksDatabase.getInstance(app) }
    val googleTasksClient: GoogleTasksClient by lazy { GoogleTasksClient(app) }
    val geminiProofVerifier: GeminiProofVerifier by lazy { GeminiProofVerifier(app) }
    val ankiRepository: AnkiRepository by lazy { AnkiRepository(app) }
    val settingsChangeDelayStore: com.habitat.companion.feature.lockdown.SettingsChangeDelayStore by lazy {
        com.habitat.companion.feature.lockdown.SettingsChangeDelayStore(app)
    }
    val endOfUnitBlockStore: com.habitat.companion.feature.proofs.EndOfUnitBlockStore by lazy {
        com.habitat.companion.feature.proofs.EndOfUnitBlockStore(app)
    }
    val timeBankStore: TimeBankStore by lazy {
        TimeBankStore(
            context = app,
            onEventRecorded = { entry ->
                ioScope.launch {
                    syncCoordinator.enqueueTimeBankEntry(timeBankStore.toSyncedEntry(entry, deviceId))
                }
            },
            onWindowChanged = { window ->
                handleLocalLockdownWindowChanged(window)
            },
        )
    }
    val agendaRepository: AgendaRepository by lazy {
        AgendaRepository(
            context = app,
            onCalendarContentChanged = {
                habitatViewModel.refreshCalendarFromDevice()
                habitatViewModel.refreshUnifiedTasks()
            },
        )
    }
    val systemApiHub: SystemApiHub by lazy {
        SystemApiHub(
            onRequestConnect = { curboxClient.connect() },
            onRequestForceReconnect = { curboxClient.recheck() },
            onRequestTestPing = { habitatViewModel.runCurboxTestPing() },
        )
    }
    val syncPrefsStore: SyncPrefsStore by lazy { SyncPrefsStore(app) }
    val driveAppDataTransport: DriveAppDataTransport by lazy { DriveAppDataTransport(app, syncPrefsStore) }
    val safFolderTransport: SafFolderTransport by lazy { SafFolderTransport(app, syncPrefsStore) }
    val pairingVaultManager: PairingVaultSessionManager by lazy { PairingVaultSessionManager() }

    @Volatile
    private var suppressedRemoteAppearanceFingerprint: Int? = null

    val lanSyncEngine: LanSyncEngine by lazy {
        LanSyncEngine(
            context = app,
            ioScope = ioScope,
            prefsStore = syncPrefsStore,
            onBuildOutboundEnvelope = { syncCoordinator.buildLanSyncEnvelope() },
            onReceiveRemoteEnvelope = { env -> syncCoordinator.mergeLanEnvelope(env) },
        )
    }

    val syncCoordinator: SyncCoordinator by lazy {
        SyncCoordinator(
            context = app,
            tasksDb = tasksDatabase,
            prefsStore = syncPrefsStore,
            driveTransport = driveAppDataTransport,
            safTransport = safFolderTransport,
            onRemoteFocusUpdated = { remoteFocus ->
                handleRemoteFocusSessionUpdated(remoteFocus)
            },
            onRemoteTimeBankMerged = { mergedEntries ->
                val domainEntries = mergedEntries.mapNotNull { timeBankStore.toDomainEntry(it) }
                timeBankStore.mergeRemoteEvents(domainEntries)
            },
            onRemoteLockdownUpdated = { remoteLockdown ->
                handleRemoteLockdownStateUpdated(remoteLockdown)
            },
            onRemoteAppearanceUpdated = { remoteAppearance ->
                val currentPersisted = appearanceStore.load()
                val nextPersisted = SyncedAppearanceMapper.applyToPersisted(remoteAppearance, currentPersisted)
                val fingerprint = SyncedAppearanceMapper.contentFingerprint(remoteAppearance)
                suppressedRemoteAppearanceFingerprint = fingerprint
                appearanceStore.save(nextPersisted)
                styleStore.applySyncedStyle(
                    styleMode = SyncedAppearanceMapper.resolveStyleMode(remoteAppearance.styleMode),
                    ambientDustParticlesEnabled = remoteAppearance.ambientDustParticlesEnabled,
                    engravedSerifEnabled = remoteAppearance.engravedSerifEnabled,
                    cornerFiligreeEnabled = remoteAppearance.cornerFiligreeEnabled,
                    ambientParallaxEnabled = remoteAppearance.ambientParallaxEnabled,
                    hapticsEnabled = remoteAppearance.hapticsEnabled,
                    challengesAndBossesEnabled = remoteAppearance.challengesAndBossesEnabled,
                )
                withContext(Dispatchers.Main) {
                    habitatViewModel.applyRemotePersistedAppearance(nextPersisted)
                }
            },
            capPolicyProvider = {
                val rules = timeBankStore.rules.value
                SyncMergeEngine.SyncCategoryCapPolicy(
                    capsByCategory = com.habitat.companion.feature.lockdown.EarnCategory.entries
                        .associate { it.name to rules.capForCategory(it) },
                    timezoneId = rules.timezoneId,
                    rolloverHour = rules.rolloverHour,
                )
            },
            localTimeBankSnapshotProvider = {
                timeBankStore.events.value.map { timeBankStore.toSyncedEntry(it, deviceId) }
            },
            onTasksChanged = {
                habitatViewModel.refreshUnifiedTasks()
            },
        )
    }
    val runtimeCoordinator: HabitatRuntimeCoordinator by lazy {
        HabitatRuntimeCoordinator(
            context = app,
            ioScope = ioScope,
            syncCoordinator = syncCoordinator,
            onForegroundResume = {
                curboxClient.onForeground()
                systemApiHub.onAppForeground()
                shizukuManager.refresh()
                agendaRepository.registerCalendarObserver()
                habitatViewModel.syncCalendarAccessState(agendaRepository.calendarAccessState.value)
                syncCoordinator.refreshStatus()
                lanSyncEngine.startIfOnWifi()
                ioScope.launch {
                    ankiRepository.refresh()
                    timeBankStore.expireWindowIfElapsed()
                }
            },
            onBackgroundPause = {
                curboxClient.onBackground()
                systemApiHub.onAppBackground()
                agendaRepository.unregisterCalendarObserver()
                lanSyncEngine.stop()
            },
        )
    }
    val preferences: AppPreferences by lazy { AppPreferences(app) }
    val appearanceStore: AppearanceStore by lazy { AppearanceStore(app) }
    val styleStore: com.habitat.companion.core.database.HabitatStyleStore by lazy {
        com.habitat.companion.core.database.HabitatStyleStore(app)
    }
    val layoutOrderStore: com.habitat.companion.feature.settings.LayoutOrderStore by lazy {
        com.habitat.companion.feature.settings.LayoutOrderStore(app)
    }
    val prettyJson: Json by lazy { Json { prettyPrint = true } }
    val appIconSwitcher: AndroidAppIconSwitcher by lazy { AndroidAppIconSwitcher(app) }
    val shizukuManager: ShizukuManager by lazy { ShizukuManager(app) }
    val curboxClient: CurboxClient by lazy {
        CurboxClient(
            context = app,
            ioScope = ioScope,
            onConnectedAndGranted = {
                pushCurboxSnapshotToUi()
            },
        )
    }

    // Real Slice-2 SQLite ledger + Curbox IPC + Slice-3A local .jsonl export/import + 3B Calendar + 3C CameraX
    val ledgerRepository: LedgerRepository by lazy {
        SqliteLedgerRepository(ledgerDatabase, deviceIdProvider = { deviceId })
    }
    val curboxBridge: CurboxBridge by lazy { RealCurboxBridge(curboxClient, this, app) }
    val calendarRepository: CalendarRepository by lazy { SafeCalendarRepository(app, agendaRepository.observerController) }
    val proofCaptureRepository: ProofCaptureRepository by lazy { CameraXProofCaptureRepository(app) }
    val ledgerSyncRepository: LedgerSyncRepository by lazy {
        JsonlLedgerSyncRepository(
            context = app,
            db = ledgerDatabase,
            onImportCommitted = {
                rebuildFolderFromDb()
                syncLedgerAndPassesToUi()
            },
        )
    }

    val habitatViewModel: HabitatViewModel by lazy {
        HabitatViewModel(
            viewModelScope = scope,
            appearanceStore = appearanceStore,
            appIconSwitcher = appIconSwitcher,
            curboxBridge = curboxBridge,
            calendarRepository = calendarRepository,
            proofCaptureRepository = proofCaptureRepository,
            ledgerSyncRepository = ledgerSyncRepository,
            ledgerRepository = ledgerRepository,
            tasksDatabase = tasksDatabase,
            googleTasksClient = googleTasksClient,
            agendaRepository = agendaRepository,
            geminiProofVerifier = geminiProofVerifier,
            ankiRepository = ankiRepository,
            timeBankStore = timeBankStore,
        ).also { vm ->
            vm.localDeviceIdProvider = { deviceId }
        }
    }

    private val _ledgerFolder = MutableStateFlow(LedgerFolder())
    val ledgerFolderFlow: StateFlow<LedgerFolder> = _ledgerFolder.asStateFlow()

    // Single reactive source of truth ordered strictly DESC
    val ledgerEventsDescFlow: StateFlow<List<LedgerEvent>>
        get() = ledgerDatabase.eventsDescFlow

    private val seenEventIds = mutableSetOf<String>()
    @Volatile
    private var deviceId: String = "local"

    val pluginRegistry: PluginRegistry by lazy { PluginRegistryImpl(this) }

    val earnProviders: List<EarnProvider> by lazy {
        listOf(FocusRewardsProvider(), EatTheFrogProvider())
    }

    val unlockGates: List<UnlockGate> by lazy {
        listOf(PassEscalationDelayGate(this), PhotoProofGate(this), DeveloperSandboxGate(this))
    }

    val ruleTriggers: List<RuleTrigger> = emptyList()

    fun initialize() {
        ioScope.launch {
            deviceId = preferences.getOrCreateDeviceId()
            // Idempotent DB v1 legacy cleanup: zero-delta noise rows only, never user history
            val removed = ledgerDatabase.deleteLegacyZeroDeltaNoise()
            if (removed > 0) {
                HabitatDiag.log("LEDGER", "Legacy cleanup removed $removed zero-delta DEBT_PAID_DOWN noise rows")
            }
            rebuildFolderFromDb()
            syncLedgerAndPassesToUi()
            habitatViewModel.refreshCalendarFromDevice()
            habitatViewModel.refreshUnifiedTasks()
            ankiRepository.refresh()
            settingsChangeDelayStore.refreshClock()
            com.habitat.companion.feature.tasks.ScheduleImportEngine.reapStaleTempFiles(app.cacheDir)
            timeBankStore.reconcileMidnightRollover()
            timeBankStore.expireWindowIfElapsed()
            // Re-arm active pass & midnight rollover alarms & reconcile any passes that expired while process was dead
            PassReconciler.reconcileExpiredPasses(app, this@AppContainer)
            preferences.economyConfigFlow.collect { cfg ->
                _ledgerFolder.value = _ledgerFolder.value.copy(economyConfig = cfg)
                syncLedgerAndPassesToUi()
            }
        }
        // Observe live SQLite ledger events & push into UI state
        ioScope.launch {
            ledgerEventsDescFlow.collect {
                syncLedgerAndPassesToUi()
            }
        }
        // Observe live Curbox IPC flows with a single coalesced collector
        ioScope.launch {
            merge(
                curboxClient.fsmSnapshotFlow,
                curboxClient.envInfoFlow,
                curboxClient.candidatesFlow,
                curboxClient.blockGroupsFlow,
                curboxClient.grayscaleGroupsFlow,
                curboxClient.keywordGroupsFlow,
                curboxClient.focusGroupsFlow,
                curboxClient.uiHiderScriptsFlow,
                curboxClient.unlockConditionsFlow,
                curboxClient.globalTogglesFlow,
                curboxClient.screenTimeTodayFlow,
                curboxClient.reelsTodayFlow,
                curboxClient.lastPingResultFlow,
                curboxClient.listenerActiveFlow,
            ).conflate().collect {
                pushCurboxSnapshotToUi()
            }
        }
        ioScope.launch {
            shizukuManager.snapshot.collect { sz ->
                systemApiHub.updateShizuku(sz)
                habitatViewModel.syncShizukuState(sz)
            }
        }
        ioScope.launch {
            agendaRepository.calendarAccessState.collect { access ->
                habitatViewModel.syncCalendarAccessState(access)
            }
        }
        ioScope.launch {
            curboxClient.livePushEventFlow.collect { push ->
                if (push != null) {
                    systemApiHub.recordPushEvent(push.second)
                }
            }
        }
        ioScope.launch {
            HabitatDiag.linesFlow.collect { lines ->
                habitatViewModel.syncDiagLogs(lines)
            }
        }
        // Observe local theme & style changes for Lamport LWW cross-device sync (loop-guarded)
        ioScope.launch {
            var lastFingerprint: Int? = null
            kotlinx.coroutines.flow.combine(
                appearanceStore.appearanceFlow,
                styleStore.state,
            ) { persisted, style ->
                SyncedAppearanceMapper.toSyncedState(persisted, style)
            }.collect { synced ->
                val fp = SyncedAppearanceMapper.contentFingerprint(synced)
                if (lastFingerprint == null) {
                    lastFingerprint = fp
                    if (syncPrefsStore.getSyncedAppearanceState() == null) {
                        syncPrefsStore.setSyncedAppearanceState(synced)
                    }
                    return@collect
                }
                if (fp == suppressedRemoteAppearanceFingerprint) {
                    suppressedRemoteAppearanceFingerprint = null
                    lastFingerprint = fp
                    return@collect
                }
                if (fp != lastFingerprint) {
                    lastFingerprint = fp
                    if (syncPrefsStore.getCategoryToggles().appearancePrefs) {
                        syncCoordinator.enqueueAppearanceDelta(synced)
                    }
                }
            }
        }
        habitatViewModel.syncGeminiUiState()
        // Start independent official Shizuku-API 13.1.5 listener & probe
        shizukuManager.start()
        // Start unified lifecycle + connectivity + WorkManager coordinator (gates Calendar observer on ON_START/ON_STOP + READ_CALENDAR)
        runtimeCoordinator.start()
        // Connect Curbox API v7 IPC (degrades gracefully if Curbox is not installed)
        systemApiHub.onAppForeground()
    }

    /** Applies a remote Focus Session update automatically via local Curbox group map + FGS. */
    private suspend fun handleRemoteFocusSessionUpdated(session: ActiveFocusSyncState) {
        val now = System.currentTimeMillis()
        if (session.isExpiredAt(now)) {
            handleFocusSessionExpired(session)
            return
        }
        FocusSessionForegroundService.startOrUpdateSafely(app, session, fromBackground = true)
        val localMap = syncPrefsStore.getLocalCurboxGroupMap()
        val results = curboxClient.applyLogicalTierLock(session, localMap)
        if (results.isNotEmpty()) {
            val summary = results.joinToString("; ") { it.toUserMessage() }
            HabitatDiag.log("SYNC_LOCK", "Applied tier=${session.logicalLockTier} state=${session.state}: $summary")
        }
    }

    @Volatile
    private var lastArmedWindowAlarmId: String? = null

    /** Handles a local Bum Time / Emergency Override window transition: alarm + sync + Curbox IPC. */
    private fun handleLocalLockdownWindowChanged(window: com.habitat.companion.feature.lockdown.ActiveBumWindow?) {
        val lockdownState = timeBankStore.toLockdownSyncState(window)
        if (window != null) {
            val alarmId = window.alarmId()
            lastArmedWindowAlarmId = alarmId
            PassAlarmScheduler.schedulePassExpiry(app, alarmId, window.endsAtMs)
        } else {
            lastArmedWindowAlarmId?.let { prev ->
                PassAlarmScheduler.cancelPassExpiry(app, prev)
            }
            lastArmedWindowAlarmId = null
        }
        ioScope.launch {
            syncCoordinator.enqueueLockdownStateDelta(lockdownState)
            val localMap = syncPrefsStore.getLocalCurboxGroupMap()
            val results = curboxClient.applyLockdownState(lockdownState, localMap)
            if (results.isNotEmpty()) {
                val summary = results.joinToString("; ") { it.toUserMessage() }
                HabitatDiag.log("LOCKDOWN", "Applied local mode=${lockdownState.mode} emergency=${lockdownState.isEmergencyOverride}: $summary")
            }
        }
    }

    /** Handles a remote wall-clock [LockdownSyncState] merge immediately via local Curbox reconciliation. */
    private suspend fun handleRemoteLockdownStateUpdated(lockdown: LockdownSyncState) {
        val now = System.currentTimeMillis()
        val window = timeBankStore.fromLockdownSyncState(lockdown, now)
        timeBankStore.applyRemoteBumWindow(window)
        if (window != null) {
            val alarmId = window.alarmId()
            lastArmedWindowAlarmId = alarmId
            PassAlarmScheduler.schedulePassExpiry(app, alarmId, window.endsAtMs)
        } else {
            lastArmedWindowAlarmId?.let { prev -> PassAlarmScheduler.cancelPassExpiry(app, prev) }
            lastArmedWindowAlarmId = null
            if (lockdown.sessionId.isNotBlank()) {
                val prefix = if (lockdown.isEmergencyOverride) "emg_window_" else "bum_window_"
                PassAlarmScheduler.cancelPassExpiry(app, "$prefix${lockdown.sessionId}")
            }
        }
        val localMap = syncPrefsStore.getLocalCurboxGroupMap()
        val results = curboxClient.applyLockdownState(lockdown, localMap, now)
        if (results.isNotEmpty()) {
            val summary = results.joinToString("; ") { it.toUserMessage() }
            HabitatDiag.log("SYNC_LOCK", "Applied remote lockdown mode=${lockdown.mode} tier=${lockdown.activeTier}: $summary")
        }
    }

    fun handleNotificationStopFocus() {
        ioScope.launch {
            val current = syncPrefsStore.getActiveFocusSyncState() ?: return@launch
            val stopped = current.copy(state = SyncFocusState.CANCELLED, endsAtEpochMs = 0L)
            syncCoordinator.enqueueFocusSessionDelta(stopped)
            curboxClient.applyLogicalTierLock(stopped, syncPrefsStore.getLocalCurboxGroupMap())
            withContext(Dispatchers.Main) {
                habitatViewModel.forfeitActiveFocus()
            }
        }
    }

    fun handleNotificationTogglePauseFocus() {
        ioScope.launch {
            val current = syncPrefsStore.getActiveFocusSyncState() ?: return@launch
            val now = System.currentTimeMillis()
            val updated = when (current.state) {
                SyncFocusState.ACTIVE -> current.copy(
                    state = SyncFocusState.PAUSED,
                    pausedRemainingMs = current.remainingMsAt(now),
                )
                SyncFocusState.PAUSED -> current.copy(
                    state = SyncFocusState.ACTIVE,
                    endsAtEpochMs = now + current.pausedRemainingMs.coerceAtLeast(1_000L),
                )
                else -> return@launch
            }
            syncCoordinator.enqueueFocusSessionDelta(updated)
            FocusSessionForegroundService.startOrUpdateSafely(app, updated, fromBackground = false)
            curboxClient.applyLogicalTierLock(updated, syncPrefsStore.getLocalCurboxGroupMap())
            withContext(Dispatchers.Main) {
                habitatViewModel.togglePauseFocus()
            }
        }
    }

    fun handleFocusSessionExpired(session: ActiveFocusSyncState) {
        ioScope.launch {
            val completed = session.copy(state = SyncFocusState.COMPLETED, pausedRemainingMs = 0L)
            syncCoordinator.enqueueFocusSessionDelta(completed)
            curboxClient.applyLogicalTierLock(completed, syncPrefsStore.getLocalCurboxGroupMap())
            FocusSessionForegroundService.stopSafely(app)
        }
    }

    private fun syncLedgerAndPassesToUi() {
        val folder = _ledgerFolder.value
        val nowMs = System.currentTimeMillis()
        val uiPasses = folder.ownedPasses
            .filter { it.isCurrentlyRunning(nowMs) }
            .mapNotNull { pass ->
                val uiType = when (pass.type) {
                    OwnedPass.PassType.DAY_PASS -> UiPassType.DAY
                    OwnedPass.PassType.LEISURE_PASS_1H -> UiPassType.HOUR
                    else -> return@mapNotNull null
                }
                val expiry = pass.expiresAtMs ?: return@mapNotNull null
                val minsLeft = ((expiry - nowMs + 59_999L) / 60_000L).coerceAtLeast(1L)
                ActivePass(
                    type = uiType,
                    pausedCount = pass.heldTargets.size,
                    untilLabel = "${minsLeft}m left",
                )
            }
        val ledgerEvents = ledgerEventsDescFlow.value
        val uiEvents = ledgerEvents.mapIndexed { idx, ev ->
            val summary = RpgEngine.formatEventSummary(ev)
            val uiType = when {
                ev.typeName.contains("STAKE") -> UiLedgerEventType.STAKE
                ev.typeName.contains("SHOP") || ev.typeName.contains("PASS") -> UiLedgerEventType.SHOP
                ev.typeName.contains("SYNC") -> UiLedgerEventType.SYNC
                else -> UiLedgerEventType.GOLD
            }
            val uiOrigin = when (ev.origin) {
                LedgerEvent.ORIGIN_SANDBOX -> UiLedgerOrigin.SANDBOX
                LedgerEvent.ORIGIN_SYSTEM -> UiLedgerOrigin.SYSTEM
                else -> UiLedgerOrigin.USER
            }
            UiLedgerEvent(
                id = ev.id,
                timestampLabel = summary.deltaText ?: "",
                timestampMs = ev.timestampMs,
                type = ev.typeName,
                title = summary.title,
                origin = uiOrigin,
                schemaVersion = ev.schemaVersion,
                note = ev.metaJson.takeIf { it != "{}" },
                isUnknownFuture = summary.isUnknownFuture,
                deltas = LedgerDeltas(
                    gold = ev.goldDelta,
                    xp = ev.xpDelta,
                    hp = ev.hpDelta,
                    debtMinutes = ev.debtMinutesDelta,
                ),
                eventId = ev.id,
                deviceId = ev.deviceId,
                lamportSeq = (ledgerEvents.size - idx).toLong().coerceAtLeast(1L),
                eventType = uiType,
                goldDelta = ev.goldDelta,
                payloadSummary = summary.title,
                syncStatus = UiSyncStatus.LOCAL_ONLY,
            )
        }
        habitatViewModel.syncFromLedger(
            gold = folder.gold,
            level = folder.level,
            xp = folder.xpInLevel,
            xpToNextLevel = folder.xpForNextLevel,
            hp = folder.hp,
            streakDays = folder.streakDays,
            debtMinutes = folder.debtMinutes,
            events = uiEvents,
            activePasses = uiPasses,
        )
    }

    private fun pushCurboxSnapshotToUi() {
        val snap = curboxClient.fsmSnapshotFlow.value
        val mappedConn = when (snap.state) {
            CurboxFsmState.READY ->
                if (snap.apiVersion >= 7) UiCurboxConnectionState.CONNECTED_V7 else UiCurboxConnectionState.DISCONNECTED
            CurboxFsmState.CONNECTED_UNGRANTED,
            CurboxFsmState.REQUESTING_PERMISSION -> UiCurboxConnectionState.PERMISSION_NEEDED
            else -> UiCurboxConnectionState.DISCONNECTED
        }
        val targets = buildList {
            curboxClient.focusGroupsFlow.value.forEach { g ->
                add(UiCurboxTarget(id = g.id, name = g.name, category = TargetCategory.FOCUS, status = TargetStatus.ENABLED))
            }
            curboxClient.blockGroupsFlow.value.forEach { g ->
                add(
                    UiCurboxTarget(
                        id = g.id,
                        name = g.name,
                        category = TargetCategory.APP_BLOCKER,
                        status = if (g.isActive) TargetStatus.ENABLED else TargetStatus.OFF,
                    )
                )
            }
            curboxClient.grayscaleGroupsFlow.value.forEach { g ->
                add(
                    UiCurboxTarget(
                        id = g.id,
                        name = g.name,
                        category = TargetCategory.GRAYSCALE,
                        status = if (g.isActive) TargetStatus.ENABLED else TargetStatus.OFF,
                    )
                )
            }
            curboxClient.keywordGroupsFlow.value.forEach { g ->
                add(
                    UiCurboxTarget(
                        id = g.id,
                        name = g.name,
                        category = TargetCategory.KEYWORDS,
                        status = if (g.isActive) TargetStatus.ENABLED else TargetStatus.OFF,
                    )
                )
            }
        }
        val scripts = curboxClient.uiHiderScriptsFlow.value.map { s ->
            UiHiderScriptModel(id = s.id, name = s.label, targetApp = s.packageName, active = s.isEnabled)
        }
        val focusGroupNames = curboxClient.focusGroupsFlow.value.map { it.name }
        val env = curboxClient.envInfoFlow.value
        val sz = shizukuManager.snapshot.value
        val compatShizuku = when (sz.status) {
            com.habitat.companion.core.shizuku.ShizukuStatus.READY -> com.habitat.companion.ui.state.CurboxShizukuState.ACTIVE_IN_CURBOX
            com.habitat.companion.core.shizuku.ShizukuStatus.NEEDS_PERMISSION,
            com.habitat.companion.core.shizuku.ShizukuStatus.DENIED_OPEN_SHIZUKU -> com.habitat.companion.ui.state.CurboxShizukuState.NOT_GRANTED_IN_CURBOX
            else -> com.habitat.companion.ui.state.CurboxShizukuState.UNKNOWN_OFFLINE
        }
        val isBinding = snap.state == CurboxFsmState.BINDING
        val focusActive = curboxClient.focusActiveFlow.value
        val focusSummary = when {
            !snap.isReady -> ""
            focusActive?.active == true ->
                "${focusActive.groupName.ifBlank { "Active" }} · ${focusActive.remainingMinutes}m left"
            else -> "Idle"
        }
        val lockedGroups = curboxClient.blockGroupsFlow.value.filter { it.isActive }
        val lockedSummary = if (snap.isReady) {
            if (lockedGroups.isEmpty()) "None active" else "${lockedGroups.size} active: ${lockedGroups.joinToString(", ") { it.name }}"
        } else {
            ""
        }
        val unlockRegistered = curboxClient.unlockConditionsFlow.value.any {
            it.packageName == app.packageName && it.id == CurboxContract.HABITAT_CONDITION_ID
        }
        val flavorNotice = CurboxContract.flavorNotice(env.curboxVersionName)
        systemApiHub.updateFromClient(
            connectionState = mappedConn,
            apiVersion = snap.apiVersion,
            isBinding = isBinding,
            shizukuAppInstalled = sz.packageInstalled,
            shizukuState = compatShizuku,
            listenerActive = curboxClient.listenerActiveFlow.value,
            lastPingResult = curboxClient.lastPingResultFlow.value,
            errorMessage = snap.errorMessage,
            statusDetail = when (snap.state) {
                CurboxFsmState.READY -> "${snap.selectedPackage ?: env.curboxPackage.orEmpty()} · API v${snap.apiVersion}"
                CurboxFsmState.CONNECTED_UNGRANTED -> "${snap.selectedPackage ?: env.curboxPackage.orEmpty()} · API v${snap.apiVersion} · Approval needed"
                CurboxFsmState.REQUESTING_PERMISSION -> "Awaiting Curbox approval…"
                CurboxFsmState.BINDING -> "Binding ${snap.selectedPackage ?: env.curboxPackage.orEmpty()}…"
                CurboxFsmState.NOT_INSTALLED -> "Curbox not installed"
                CurboxFsmState.ERROR -> snap.errorMessage ?: "IPC error"
                CurboxFsmState.DISCONNECTED -> snap.errorMessage ?: "Disconnected"
            },
            curboxInstalled = env.curboxInstalled,
            curboxVersionName = env.curboxVersionName,
            bindServiceFound = env.bindServiceFound,
            focusSummary = focusSummary,
            lockedGroupsSummary = lockedSummary,
            fsmState = snap.state,
            selectedPackage = snap.selectedPackage ?: env.curboxPackage,
            flavorNotice = flavorNotice,
            candidates = curboxClient.candidatesFlow.value,
            unlockConditionRegistered = unlockRegistered,
        )
        habitatViewModel.syncFromCurbox(
            connectionState = mappedConn,
            accessibilityOff = false,
            focusGroupNames = focusGroupNames,
            targets = targets,
            uiHiderScripts = scripts,
            screenTimeMinutes = curboxClient.screenTimeTodayFlow.value,
            reelsShortsCount = curboxClient.reelsTodayFlow.value,
            shizukuState = compatShizuku,
            shizukuAppInstalled = sz.packageInstalled,
            lastPingResult = curboxClient.lastPingResultFlow.value,
        )
    }

    /**
     * Snapshot-before-disable: live state of every reducer target, read from the
     * client's verified read-back flows right before a pass transaction.
     */
    fun buildTargetSnapshot(nowMs: Long = System.currentTimeMillis()): CurboxTargetSnapshot {
        val client = curboxClient
        return CurboxTargetSnapshot(
            connected = client.isConnectedAndGranted(),
            focusActive = client.focusActiveFlow.value?.active == true,
            activeAppGroupIds = client.blockGroupsFlow.value.filter { it.isActive }.map { it.id }.toSet(),
            activeGrayscaleIds = client.grayscaleGroupsFlow.value.filter { it.isActive }.map { it.id }.toSet(),
            activeKeywordIds = client.keywordGroupsFlow.value.filter { it.isActive }.map { it.id }.toSet(),
            reelBlockerOn = client.globalTogglesFlow.value.reelBlocker,
            reelCounterOn = client.globalTogglesFlow.value.reelCounter,
            uiHiderOn = client.globalTogglesFlow.value.uiHider,
            uiHiderScripts = client.uiHiderScriptsFlow.value.map {
                CurboxTargetSnapshot.UiHiderScript(it.id, it.label, it.packageName, it.isEnabled)
            }
        )
    }

    /** Overlap-aware partition (toExecute / toHold / skipped) right before a pass transaction. */
    fun partitionPassTargets(
        targets: List<PassTarget>,
        nowMs: Long = System.currentTimeMillis()
    ): com.habitat.companion.ledger.PassTargetPartition =
        com.habitat.companion.ledger.partitionPassTargets(
            targets, buildTargetSnapshot(nowMs), _ledgerFolder.value, nowMs
        )

    private suspend fun dispatchDisable(target: PassTarget): CurboxActionResult = when (target.kind) {
        PassTargetKind.FOCUS -> curboxClient.stopFocusVerified()
        PassTargetKind.APP_BLOCKER_GROUP -> curboxClient.setBlockGroupVerified(target.id, enable = false)
        PassTargetKind.GRAYSCALE_GROUP -> curboxClient.setGrayscaleGroupVerified(target.id, enable = false)
        PassTargetKind.KEYWORD_GROUP -> curboxClient.setKeywordGroupVerified(target.id, enable = false)
        PassTargetKind.REEL_BLOCKER -> curboxClient.setReelBlockerVerified(enable = false)
        PassTargetKind.REEL_COUNTER -> curboxClient.setReelCounterVerified(enable = false)
        PassTargetKind.DND -> curboxClient.setDndVerified(enable = false)
        PassTargetKind.UI_HIDER -> curboxClient.setUiHiderVerified(enable = false)
    }

    private suspend fun dispatchEnable(target: PassTarget): CurboxActionResult = when (target.kind) {
        PassTargetKind.FOCUS -> CurboxActionResult.Verified("FOCUS", "left untouched (never auto-restart)")
        PassTargetKind.APP_BLOCKER_GROUP -> curboxClient.setBlockGroupVerified(target.id, enable = true)
        PassTargetKind.GRAYSCALE_GROUP -> curboxClient.setGrayscaleGroupVerified(target.id, enable = true)
        PassTargetKind.KEYWORD_GROUP -> curboxClient.setKeywordGroupVerified(target.id, enable = true)
        PassTargetKind.REEL_BLOCKER -> curboxClient.setReelBlockerVerified(enable = true)
        PassTargetKind.REEL_COUNTER -> curboxClient.setReelCounterVerified(enable = true)
        PassTargetKind.DND -> curboxClient.setDndVerified(enable = true)
        PassTargetKind.UI_HIDER -> curboxClient.setUiHiderVerified(enable = true)
    }

    fun onResumeReconcile() {
        curboxClient.onForeground()
        systemApiHub.onAppForeground()
        shizukuManager.refresh()
        settingsChangeDelayStore.refreshClock()
        agendaRepository.observerController.refreshPermissionState()
        habitatViewModel.syncCalendarAccessState(agendaRepository.calendarAccessState.value)
        ioScope.launch {
            PassReconciler.reconcileExpiredPasses(app, this@AppContainer)
        }
    }

    private fun rebuildFolderFromDb() {
        val asc = ledgerDatabase.getAllEventsAsc()
        ledgerDatabase.refreshSnapshot()
        val cfg = _ledgerFolder.value.economyConfig
        synchronized(seenEventIds) {
            seenEventIds.clear()
            var folder = LedgerFolder(economyConfig = cfg)
            for (event in asc) {
                val prevSkipped = folder.skippedFutureEventsCount
                folder = RpgEngine.foldIdempotent(folder, event, seenEventIds, nowMs = event.timestampMs)
                if (folder.skippedFutureEventsCount > prevSkipped) {
                    HabitatDiag.log("LEDGER", "Preserved unknown/future event type=${event.typeName} v${event.schemaVersion}")
                }
            }
            _ledgerFolder.value = RpgEngine.applyDailyPassResetIfNeeded(folder, System.currentTimeMillis())
        }
    }

    /**
     * Appends an event with repository-level no-op suppression and atomic refresh.
     */
    fun applyEvent(event: LedgerEvent): Boolean {
        val currentFolder = _ledgerFolder.value
        if (!RpgEngine.shouldPersistEvent(currentFolder, event)) {
            HabitatDiag.log("LEDGER", "Suppressed no-op event type=${event.typeName} meta=${event.metaJson}")
            return false
        }
        val stamped = if (event.deviceId == "local") event.copy(deviceId = deviceId) else event
        ioScope.launch {
            val inserted = ledgerDatabase.insert(stamped)
            if (inserted == -1L) return@launch
            synchronized(seenEventIds) {
                val folded = RpgEngine.foldIdempotent(_ledgerFolder.value, stamped, seenEventIds, nowMs = stamped.timestampMs)
                _ledgerFolder.value = RpgEngine.applyDailyPassResetIfNeeded(folded, System.currentTimeMillis())
            }
        }
        return true
    }

    fun clearSandbox() {
        ioScope.launch {
            val removed = ledgerDatabase.deleteSandboxEvents()
            rebuildFolderFromDb()
            HabitatDiag.log("SANDBOX", "Cleared $removed SANDBOX events (user history untouched)")
        }
    }

    fun clearLedger() {
        ioScope.launch {
            ledgerDatabase.clearAllEvents()
            synchronized(seenEventIds) {
                seenEventIds.clear()
                _ledgerFolder.value = LedgerFolder(economyConfig = _ledgerFolder.value.economyConfig)
            }
            HabitatDiag.log("LEDGER", "Cleared all ledger events")
        }
    }

    /**
     * Two-Phase Transactional Pass Purchase + Immediate Optional Activation:
     * 1. Prepare (check gold; snapshot-before-disable filters already-Off / already-paused targets)
     * 2. Execute on Curbox (STOP_FOCUS + typed reducer disables with read-back verification)
     * 3. Re-query Curbox to verify every actual state change
     * 4. Commit purchase + PASS_ACTIVATED ONLY if verified; otherwise rollback with zero Gold lost.
     * Only the targets the pass actually switched off are recorded in the schema-v2 meta.
     */
    suspend fun purchaseAndActivatePass(
        passType: OwnedPass.PassType,
        price: Int,
        reason: String,
        targets: List<PassTarget>,
        activateImmediately: Boolean
    ): PassTransactionEngine.Outcome = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val folder = _ledgerFolder.value
        if (folder.gold < price) {
            return@withContext PassTransactionEngine.Outcome(
                committed = false,
                message = "Insufficient Gold (need ${price}g, have ${folder.gold}g)"
            )
        }

        val purchaseEventType = when (passType) {
            OwnedPass.PassType.DAY_PASS -> LedgerEvent.EventType.SHOP_PURCHASE_DAY_PASS
            OwnedPass.PassType.LEISURE_PASS_1H -> LedgerEvent.EventType.SHOP_PURCHASE_LEISURE_PASS
            else -> return@withContext PassTransactionEngine.Outcome(false, "Not a timed pass")
        }

        val passId = RpgEngine.newEventId()
        val escapedReason = reason.replace("\"", "\\\"")

        if (!activateImmediately) {
            val purchaseEvent = LedgerEvent(
                type = purchaseEventType,
                goldDelta = -price,
                timestampMs = nowMs,
                metaJson = """{"price":$price,"passId":"$passId","reason":"$escapedReason"}"""
            )
            applyEvent(purchaseEvent)
            return@withContext PassTransactionEngine.Outcome(
                committed = true,
                message = "${passType.displayName} added to inventory (-${price}g)"
            )
        }

        val partition = partitionPassTargets(targets, nowMs)
        if (partition.toHold.isNotEmpty()) {
            HabitatDiag.log(
                "PASS",
                "Overlap-extension: ${partition.toHold.map { it.stableKey }} already paused by an earlier pass; held by this ${passType.displayName} until it expires"
            )
        }
        val focusActive = curboxClient.focusActiveFlow.value?.active == true
        val tx = PassTransactionEngine.executeAndVerify(
            focusCurrentlyActive = focusActive,
            targets = partition.toExecute,
            executeStopFocus = { curboxClient.stopFocusVerified() },
            executeDisable = { target -> dispatchDisable(target) },
            rollbackEnable = { target -> dispatchEnable(target) }
        )

        if (!tx.committed) {
            HabitatDiag.log("PASS", "Rolled back ${passType.displayName}: ${tx.message}")
            return@withContext tx
        }

        val expiresAtMs = when (passType) {
            OwnedPass.PassType.DAY_PASS -> RpgEngine.nextDayResetEpochMs(nowMs, folder.effectiveDayResetHour)
            OwnedPass.PassType.LEISURE_PASS_1H -> nowMs + 60 * 60_000L
            else -> nowMs
        }

        // Targets this pass actually switched off PLUS targets an earlier active pass
        // already had paused (overlap-extension): both stay held until THIS pass expires.
        val heldTargets = (tx.disabledTargets + partition.toHold).distinctBy { it.stableKey }

        val purchaseEvent = LedgerEvent(
            type = purchaseEventType,
            goldDelta = -price,
            timestampMs = nowMs,
            metaJson = """{"price":$price,"passId":"$passId","reason":"$escapedReason"}"""
        )
        val activateMeta = RpgEngine.buildPassActivatedMetaJson(
            passType = passType,
            targetGroupIds = heldTargets.filter { it.kind == PassTargetKind.APP_BLOCKER_GROUP }.map { it.id },
            stoppedFocus = tx.stoppedFocus,
            activatedAtMs = nowMs,
            expiresAtMs = expiresAtMs,
            passId = passId,
            targets = heldTargets
        )
        val activateEvent = LedgerEvent(
            type = LedgerEvent.EventType.PASS_ACTIVATED,
            timestampMs = nowMs + 1L,
            metaJson = activateMeta
        )

        // Commit atomically in DB before refreshing snapshot
        ledgerDatabase.insert(purchaseEvent.copy(deviceId = deviceId))
        ledgerDatabase.insert(activateEvent.copy(deviceId = deviceId))
        rebuildFolderFromDb()

        if (tx.disabledTargets.isNotEmpty()) {
            PassAlarmScheduler.schedulePassExpiry(app, passId, expiresAtMs)
        }
        HabitatDiag.log("PASS", "Committed ${passType.displayName} (-${price}g) targets=${tx.disabledTargets.map { it.stableKey }} stoppedFocus=${tx.stoppedFocus}")
        tx
    }

    suspend fun activateOwnedPass(
        pass: OwnedPass,
        targets: List<PassTarget>
    ): PassTransactionEngine.Outcome = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val folder = _ledgerFolder.value
        val partition = partitionPassTargets(targets, nowMs)
        val focusActive = curboxClient.focusActiveFlow.value?.active == true
        val tx = PassTransactionEngine.executeAndVerify(
            focusCurrentlyActive = focusActive,
            targets = partition.toExecute,
            executeStopFocus = { curboxClient.stopFocusVerified() },
            executeDisable = { target -> dispatchDisable(target) },
            rollbackEnable = { target -> dispatchEnable(target) }
        )
        if (!tx.committed) {
            HabitatDiag.log("PASS", "Activation failed pass=${pass.id}: ${tx.message}")
            return@withContext tx
        }
        val heldTargets = (tx.disabledTargets + partition.toHold).distinctBy { it.stableKey }
        val expiresAtMs = when (pass.type) {
            OwnedPass.PassType.DAY_PASS -> RpgEngine.nextDayResetEpochMs(nowMs, folder.effectiveDayResetHour)
            OwnedPass.PassType.LEISURE_PASS_1H -> nowMs + 60 * 60_000L
            else -> return@withContext PassTransactionEngine.Outcome(false, "Pass cannot be activated")
        }
        val meta = RpgEngine.buildPassActivatedMetaJson(
            passType = pass.type,
            targetGroupIds = heldTargets.filter { it.kind == PassTargetKind.APP_BLOCKER_GROUP }.map { it.id },
            stoppedFocus = tx.stoppedFocus,
            activatedAtMs = nowMs,
            expiresAtMs = expiresAtMs,
            passId = pass.id,
            targets = heldTargets
        )
        applyEvent(
            LedgerEvent(
                type = LedgerEvent.EventType.PASS_ACTIVATED,
                timestampMs = nowMs,
                metaJson = meta
            )
        )
        if (heldTargets.isNotEmpty()) {
            PassAlarmScheduler.schedulePassExpiry(app, pass.id, expiresAtMs)
        }
        tx
    }

    fun exportLedgerJson(): String {
        val events = ledgerDatabase.getAllEventsAsc()
        val envelope = RpgEngine.buildExportEnvelope(events)
        return prettyJson.encodeToString(envelope)
    }

    fun updateEconomyConfig(updater: suspend (AppPreferences) -> Unit) {
        ioScope.launch { updater(preferences) }
    }

    /**
     * Runs every registered [UnlockGate]; returns the FIRST denial or null when allowed.
     * Eat-the-Frog completion is routed through this hook so Slice 2's CameraX Photo
     * Proof gate plugs in without touching the card or the completion flow again.
     */
    suspend fun runUnlockGates(context: UnlockContext): UnlockResult? {
        for (gate in unlockGates) {
            val result = gate.checkUnlock(context)
            if (!result.allowed) return result
        }
        return null
    }

    /**
     * Eat the Frog completion: pays base reward + Boss/Golden multipliers through
     * [RpgEngine.computeFocusReward], rolls Mystery Loot ONCE at creation time and
     * records the computed deltas in meta so the fold and the Ledger History pills
     * never drift. Once-per-logical-day is enforced by the caller via `folder`.
     */
    suspend fun completeFrogTask(
        taskTitle: String,
        isBoss: Boolean,
        isGoldenBounty: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): LedgerEvent {
        val folder = _ledgerFolder.value
        val cfg = folder.economyConfig
        val dayKey = RpgEngine.logicalDayKey(nowMs, cfg.effectiveDayResetHour)
        val reward = RpgEngine.computeFocusReward(
            folder = folder,
            baseMinutes = cfg.eatTheFrogBaseMinutes,
            isDailyBoss = isBoss,
            isGoldenBounty = isGoldenBounty,
            nowMs = nowMs,
            // Mystery loot (20%) is decided ONCE here and persisted — refolds never re-roll it
            random = kotlin.random.Random(nowMs)
        )
        val meta = buildString {
            append("\"minutes\":${cfg.eatTheFrogBaseMinutes}")
            append(",\"isBoss\":$isBoss")
            append(",\"isGoldenBounty\":$isGoldenBounty")
            append(",\"goldEarned\":${reward.goldEarned}")
            append(",\"xpEarned\":${reward.xpEarned}")
            append(",\"task\":\"${taskTitle.replace("\"", "'")}\"")
            append(",\"date\":\"$dayKey\"")
        }
        val event = LedgerEvent(
            type = LedgerEvent.EventType.EAT_THE_FROG_COMPLETED,
            timestampMs = nowMs,
            metaJson = "{$meta}"
        )
        applyEvent(event)
        // Mystery loot is decided once, here, and persisted — refolding never re-rolls it.
        reward.mysteryLoot?.let { loot ->
            applyEvent(
                LedgerEvent(
                    type = LedgerEvent.EventType.MYSTERY_LOOT_CLAIMED,
                    timestampMs = nowMs + 1L,
                    metaJson = """{"lootType":"${loot.name}","source":"eat_the_frog"}"""
                )
            )
        }
        return event
    }

    /** Escrow deduction right after a verified START_FOCUS (fold validates tier + gold). */
    suspend fun placeFocusStake(tierGold: Int, endsAtMs: Long) {
        if (tierGold <= 0) return
        applyEvent(
            LedgerEvent(
                type = LedgerEvent.EventType.FOCUS_STAKE_PLACED,
                metaJson = """{"stakeGold":$tierGold}"""
            )
        )
        preferences.setActiveStake(FocusStakeState(stakeGold = tierGold, endsAtMs = endsAtMs))
    }

    /** Early stop: escrow is forfeited (fold drops stake from escrow, no gold back). */
    suspend fun forfeitFocusStake() {
        val stake = activeStakeOrNull()
        if (!stake.isPlaced) return
        preferences.setActiveStake(FocusStakeState())
        applyEvent(
            LedgerEvent(
                type = LedgerEvent.EventType.FOCUS_STAKE_FORFEITED,
                metaJson = """{"stakeGold":${stake.stakeGold}}"""
            )
        )
        HabitatDiag.log("STAKE", "Forfeited ${stake.stakeGold}g stake (early stop)")
    }

    /** Natural completion: escrow returned + 50% bonus (fold guards double-credit via escrow). */
    suspend fun settleFocusStakeOnNaturalEnd(nowMs: Long = System.currentTimeMillis()) {
        val stake = activeStakeOrNull()
        if (!stake.isPlaced) return
        val won = RpgEngine.resolveFocusStakeOnStop(stake.endsAtMs, nowMs)
        preferences.setActiveStake(FocusStakeState())
        if (won) {
            applyEvent(
                LedgerEvent(
                    type = LedgerEvent.EventType.FOCUS_STAKE_WON,
                    metaJson = """{"stakeGold":${stake.stakeGold}}"""
                )
            )
            HabitatDiag.log("STAKE", "Won ${stake.stakeGold}g stake (+50% bonus)")
        } else {
            applyEvent(
                LedgerEvent(
                    type = LedgerEvent.EventType.FOCUS_STAKE_FORFEITED,
                    metaJson = """{"stakeGold":${stake.stakeGold}}"""
                )
            )
            HabitatDiag.log("STAKE", "Forfeited ${stake.stakeGold}g stake (stopped before planned end)")
        }
    }

    private suspend fun activeStakeOrNull(): FocusStakeState =
        preferences.activeStakeFlow.firstOrNull() ?: FocusStakeState()
}

class PluginRegistryImpl(private val container: AppContainer) : PluginRegistry {

    private val _plugins = MutableStateFlow<List<PluginDescriptor>>(emptyList())
    override val pluginsFlow = _plugins.asStateFlow()

    override suspend fun register(descriptor: PluginDescriptor) {
        val current = _plugins.value
        if (current.none { it.id == descriptor.id }) {
            val next = current + descriptor
            _plugins.value = next
            container.preferences.savePluginDescriptors(next)
        }
    }

    override suspend fun unregister(pluginId: String) {
        val next = _plugins.value.filter { it.id != pluginId }
        _plugins.value = next
        container.preferences.savePluginDescriptors(next)
    }

    override suspend fun setEnabled(pluginId: String, enabled: Boolean) {
        val next = _plugins.value.map { p ->
            if (p.id == pluginId) p.copy(isEnabled = enabled) else p
        }
        _plugins.value = next
        container.preferences.savePluginDescriptors(next)
    }

    override suspend fun getConfig(pluginId: String): String =
        container.preferences.getPluginConfig(pluginId)

    override suspend fun setConfig(pluginId: String, configJson: String) {
        container.preferences.setPluginConfig(pluginId, configJson)
    }

    init {
        container.ioScope.launch {
            val saved = container.preferences.loadAllPluginDescriptors().associateBy { it.id }
            val builtIns = listOf(
                PluginDescriptor("focus_rewards", "Focus Rewards", "Base focus rewards (2 XP/min, streak mult, coin boost)", isEnabled = true, status = PluginDescriptor.PluginStatus.ACTIVE, iconKey = "timer"),
                PluginDescriptor("eat_the_frog", "Eat the Frog", "Daily Boss +50%, Golden Bounty 2x, configurable swap fee", isEnabled = true, status = PluginDescriptor.PluginStatus.ACTIVE, iconKey = "flame"),
                PluginDescriptor("pass_escalation_delay", "Pass Escalation & Delay", "Escalating same-day pass prices + 60s confirm delay", isEnabled = true, status = PluginDescriptor.PluginStatus.ACTIVE, iconKey = "shield"),
                PluginDescriptor("focus_stakes", "Focus Stakes", "Fixed tiers (10g/25g/50g) with +50% win bonus", isEnabled = true, status = PluginDescriptor.PluginStatus.ACTIVE, iconKey = "stake"),
                PluginDescriptor("developer_sandbox", "Developer Sandbox", "Isolated SANDBOX test triggers (one-tap clean wipe)", isEnabled = false, status = PluginDescriptor.PluginStatus.DISABLED, iconKey = "bug"),
                PluginDescriptor("photo_proof", "CameraX Photo Proof", "Verify completions with camera proof", isEnabled = false, status = PluginDescriptor.PluginStatus.PLANNED_SLICE_2, iconKey = "camera"),
                PluginDescriptor("mcq_sprint", "MCQ & Sprint Logger", "Quiz sprints with timed questions", isEnabled = false, status = PluginDescriptor.PluginStatus.PLANNED_SLICE_2, iconKey = "quiz"),
                PluginDescriptor("anki_bounties", "AnkiDroid Bounties", "Earn rewards for Anki reviews", isEnabled = false, status = PluginDescriptor.PluginStatus.PLANNED_SLICE_2, iconKey = "cards"),
                PluginDescriptor("calendar_auto_focus", "Calendar Auto-Focus", "Auto-start focus from Calendar events", isEnabled = false, status = PluginDescriptor.PluginStatus.PLANNED_SLICE_3, iconKey = "calendar"),
                PluginDescriptor("syncthing_sync", "Syncthing-Fork Ledger Sync", "Cross-device append-only ledger sync", isEnabled = false, status = PluginDescriptor.PluginStatus.PLANNED_SLICE_3, iconKey = "sync"),
                PluginDescriptor("home_widget", "Home Widget & Quick Tile", "Glance widget and Quick Settings tile", isEnabled = false, status = PluginDescriptor.PluginStatus.PLANNED_SLICE_3, iconKey = "widget")
            ).map { desc ->
                saved[desc.id]?.let { old ->
                    desc.copy(isEnabled = if (desc.isPlanned) false else old.isEnabled)
                } ?: desc
            }
            _plugins.value = builtIns
            container.preferences.savePluginDescriptors(builtIns)
        }
    }
}

class FocusRewardsProvider : EarnProvider {
    override val descriptor = PluginDescriptor(
        id = "focus_rewards",
        name = "Focus Rewards",
        summary = "Base focus rewards (2 XP/min, streak mult, coin boost)",
        isEnabled = true,
        status = PluginDescriptor.PluginStatus.ACTIVE,
        iconKey = "timer"
    )
    override val earnDescription = "Completed focus sessions grant Gold/XP based on minutes, streak, and active coin boost"

    override suspend fun onEarnOpportunity(context: EarnContext): EarnOutcome {
        if (context.actionType != EarnContext.EarnActionType.FOCUS_SESSION_COMPLETED) return EarnOutcome()
        val streakMult = RpgEngine.streakMultiplier(context.currentStreakDays)
        val boostMult = context.activeCoinBoost?.multiplier ?: 1.0
        val earnedGold = (context.baseMinutes * streakMult * boostMult).toInt().coerceAtLeast(5)
        return EarnOutcome(
            goldDelta = earnedGold,
            xpDelta = (context.baseMinutes * 2 * streakMult).toInt(),
            metaJson = """{"source":"focus","streakMult":$streakMult,"boostMult":$boostMult}"""
        )
    }
}

class EatTheFrogProvider : EarnProvider {
    override val descriptor = PluginDescriptor(
        id = "eat_the_frog",
        name = "Eat the Frog",
        summary = "Daily Boss +50%, Golden Bounty 2x, configurable swap fee",
        isEnabled = true,
        status = PluginDescriptor.PluginStatus.ACTIVE,
        iconKey = "flame"
    )
    override val earnDescription = "Daily Boss grants +50% minutes; Golden Bounty grants 2x Gold/XP"

    override suspend fun onEarnOpportunity(context: EarnContext): EarnOutcome {
        if (context.actionType != EarnContext.EarnActionType.EAT_THE_FROG_COMPLETED) return EarnOutcome()
        val bossMult = if (context.isDailyBoss) 1.5 else 1.0
        val goldenMult = if (context.isGoldenBounty) 2.0 else 1.0
        val boostMult = context.activeCoinBoost?.multiplier ?: 1.0
        val earnedGold = (context.baseMinutes * bossMult * goldenMult * boostMult).toInt().coerceAtLeast(5)
        return EarnOutcome(
            goldDelta = earnedGold,
            xpDelta = (context.baseMinutes * 2 * bossMult * goldenMult).toInt(),
            metaJson = """{"source":"eat_the_frog","bossMult":$bossMult,"goldenMult":$goldenMult,"boostMult":$boostMult}"""
        )
    }
}

class PassEscalationDelayGate(private val container: AppContainer) : UnlockGate {
    override val descriptor = PluginDescriptor(
        id = "pass_escalation_delay",
        name = "Pass Escalation & Delay",
        summary = "Escalating same-day pass prices + 60s confirm delay",
        isEnabled = true,
        status = PluginDescriptor.PluginStatus.ACTIVE,
        iconKey = "shield"
    )
    override val gateDescription = "Pass prices escalate along configured curve; confirm delay with reason input"

    override suspend fun checkUnlock(context: UnlockContext): UnlockResult {
        val folder = container.ledgerFolderFlow.value
        val cfg: EconomyConfig = folder.economyConfig
        val escalatedPrice = RpgEngine.computeEscalatedPrice(
            basePrice = context.costGold,
            passesUsedToday = folder.passesUsedToday,
            curve = cfg.passEscalationCurve,
            escalationEnabled = cfg.passEscalationEnabled
        )
        if (context.currentGold < escalatedPrice) {
            return UnlockResult.deny("Insufficient Gold (need ${escalatedPrice}g, have ${context.currentGold}g)")
        }
        if (context.confirmDelaySeconds > 0 && context.userProvidedReason.isNullOrBlank()) {
            return UnlockResult.deny(
                reason = "Confirm purchase? Price: ${escalatedPrice}g",
                requiredDelayMs = context.confirmDelaySeconds * 1000L,
                showReasonInput = true
            )
        }
        return UnlockResult.allow()
    }
}

/**
 * Slice 2 CameraX Photo Proof hook for Eat-the-Frog completion. The `photo_proof` plugin is
 * PLANNED_SLICE_2 (toggle blocked until wired), so this never denies today — but the completion
 * flow already routes through this gate, so Slice 2 only flips the check, never the card.
 */
class PhotoProofGate(private val container: AppContainer) : UnlockGate {
    override val descriptor = PluginDescriptor(
        id = "photo_proof",
        name = "CameraX Photo Proof",
        summary = "Verify completions with camera proof",
        isEnabled = false,
        status = PluginDescriptor.PluginStatus.PLANNED_SLICE_2,
        iconKey = "camera"
    )
    override val gateDescription = "When Photo Proof is enabled, completions require a verified camera snapshot"

    override suspend fun checkUnlock(context: UnlockContext): UnlockResult {
        if (context.actionType == UnlockContext.UnlockActionType.EAT_THE_FROG_COMPLETE) {
            val photoProofEnabled = container.pluginRegistry.pluginsFlow.value
                .firstOrNull { it.id == "photo_proof" }?.isEnabled == true
            if (photoProofEnabled) {
                return UnlockResult.deny("Photo proof required before completing the Frog (Slice 2)")
            }
        }
        return UnlockResult.allow()
    }
}

class DeveloperSandboxGate(private val container: AppContainer) : UnlockGate {
    override val descriptor = PluginDescriptor(
        id = "developer_sandbox",
        name = "Developer Sandbox",
        summary = "Isolated SANDBOX test triggers (one-tap clean wipe)",
        isEnabled = false,
        status = PluginDescriptor.PluginStatus.DISABLED,
        iconKey = "bug"
    )
    override val gateDescription = "Sandbox actions require explicit enable in Plugins tab"

    override suspend fun checkUnlock(context: UnlockContext): UnlockResult {
        if (context.actionType == UnlockContext.UnlockActionType.DEVELOPER_SANDBOX_ACTION) {
            val enabled = container.pluginRegistry.pluginsFlow.value
                .firstOrNull { it.id == "developer_sandbox" }?.isEnabled == true
            if (!enabled) {
                return UnlockResult.deny("Developer Sandbox is disabled. Enable it in Plugins tab.")
            }
        }
        return UnlockResult.allow()
    }
}

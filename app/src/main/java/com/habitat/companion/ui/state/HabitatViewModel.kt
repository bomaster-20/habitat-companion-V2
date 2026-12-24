package com.habitat.companion.ui.state

import android.net.Uri
import com.habitat.companion.feature.proofs.camera.CameraProofSessionController
import com.habitat.companion.feature.proofs.camera.ProofFinalizeResult
import com.habitat.companion.core.diag.HabitatDiag
import com.habitat.companion.feature.tasks.AgendaRepository
import com.habitat.companion.core.database.AppearanceStore
import com.habitat.companion.feature.proofs.GeminiProofVerifier
import com.habitat.companion.feature.tasks.GoogleTasksClient
import com.habitat.companion.core.database.HabitatTasksDatabase
import com.habitat.companion.core.database.applyTo
import com.habitat.companion.core.database.toPersistedAppearance
import com.habitat.companion.feature.tasks.AgendaController
import com.habitat.companion.feature.settings.AppearanceOnboardingController
import com.habitat.companion.feature.rpg.ProgressionEconomyController
import com.habitat.companion.feature.proofs.ProofVerificationController
import com.habitat.companion.feature.settings.SystemApiController
import com.habitat.companion.core.theme.AccentIntensity
import com.habitat.companion.core.theme.AppThemeRandomizer
import com.habitat.companion.core.theme.BossThemeProfiles
import com.habitat.companion.core.theme.CardOpacityPreset
import com.habitat.companion.core.theme.CustomHexPalette
import com.habitat.companion.core.theme.DensityPreset
import com.habitat.companion.core.theme.DockStyle
import com.habitat.companion.core.theme.DotMatrixIntensity
import com.habitat.companion.core.theme.DotMatrixPalettePreset
import com.habitat.companion.core.theme.DotMatrixPattern
import com.habitat.companion.core.theme.DotMatrixRipplePattern
import com.habitat.companion.core.theme.FocusLauncherMode
import com.habitat.companion.core.theme.FocusPhase
import com.habitat.companion.core.theme.HapticsLevel
import com.habitat.companion.core.theme.HeroTopStat
import com.habitat.companion.core.theme.MotionPreset
import com.habitat.companion.core.theme.PreviewViewport
import com.habitat.companion.core.theme.RandomizerLocks
import com.habitat.companion.core.theme.ShapeProfile
import com.habitat.companion.core.theme.SurfaceStyle
import com.habitat.companion.core.theme.ThemePolarity
import com.habitat.companion.core.theme.ThemePreset
import com.habitat.companion.core.theme.ThemeRollSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlin.random.Random
import com.habitat.companion.feature.tasks.calendar.evaluateCalendarAccessState
import com.habitat.companion.feature.proofs.ProofGalleryItem
import com.habitat.companion.feature.rpg.BossGenerator
import com.habitat.companion.feature.rpg.RiteCatalog
import com.habitat.companion.feature.rpg.RiteId
import com.habitat.companion.feature.settings.AndroidAppIconSwitcher
import com.habitat.companion.feature.settings.AppIconSwitcher
import com.habitat.companion.feature.settings.IconApplyResult
import com.habitat.companion.feature.tasks.AgendaFilterMode
import com.habitat.companion.feature.tasks.AgendaViewMode
import com.habitat.companion.feature.tasks.AndroidCalendarRepository
import com.habitat.companion.feature.tasks.CalendarChannel
import com.habitat.companion.feature.tasks.CalendarEventItem
import com.habitat.companion.feature.tasks.CalendarLinkStatus
import com.habitat.companion.feature.tasks.CalendarRepository
import com.habitat.companion.feature.tasks.CalendarRole
import com.habitat.companion.feature.tasks.CalendarSnapshot
import com.habitat.companion.feature.tasks.CalendarWeekLoad
import com.habitat.companion.feature.tasks.GoogleTasksConnectionStatus
import com.habitat.companion.feature.tasks.GoogleTasksSyncState
import com.habitat.companion.feature.tasks.NoOpCalendarRepository
import com.habitat.companion.feature.tasks.PersistedCalendarPrefs
import com.habitat.companion.feature.tasks.ProofTargetOption
import com.habitat.companion.feature.tasks.ProofVerificationState
import com.habitat.companion.feature.tasks.TaskFocusPreset
import com.habitat.companion.feature.tasks.TaskItemSource
import com.habitat.companion.feature.tasks.UnifiedTaskItem
import com.habitat.companion.feature.tasks.UnifiedTaskStatus

/** Transient UI feedback emitted after manual `.jsonl` export/import or sync transport operations. */
data class SyncFileFeedback(
    val message: String,
    val isError: Boolean = false,
    val checksum: String? = null,
    val isBusy: Boolean = false,
)

/**
 * Central state holder coordinating focus timers, Time Bank/ledger progression, Agenda/Tasks/Anki,
 * AI proof verification, Curbox/Shizuku bridges, sync transport state, and appearance preferences.
 */
class HabitatViewModel(
    private val viewModelScope: CoroutineScope,
    private val appearanceStore: AppearanceStore? = null,
    private val appIconSwitcher: AppIconSwitcher? = null,
    private val curboxBridge: CurboxBridge = NoOpCurboxBridge,
    private val calendarRepository: CalendarRepository = NoOpCalendarRepository,
    private val proofCaptureRepository: ProofCaptureRepository = NoOpProofCaptureRepository,
    private val ledgerSyncRepository: LedgerSyncRepository = NoOpLedgerSyncRepository,
    private val ledgerRepository: LedgerRepository? = null,
    private val tasksDatabase: HabitatTasksDatabase? = null,
    private val googleTasksClient: GoogleTasksClient? = null,
    private val agendaRepository: AgendaRepository? = null,
    private val geminiProofVerifier: GeminiProofVerifier? = null,
    val ankiRepository: com.habitat.companion.feature.anki.AnkiRepository? = null,
    val timeBankStore: com.habitat.companion.feature.lockdown.TimeBankStore? = null,
) {
    private val _uiState = MutableStateFlow(HabitatUiState())
    val uiState: StateFlow<HabitatUiState> = _uiState.asStateFlow()

    private val _ledgerSha256 = MutableStateFlow("")
    val ledgerSha256: StateFlow<String> = _ledgerSha256.asStateFlow()

    private val _syncFileFeedback = MutableStateFlow<SyncFileFeedback?>(null)
    val syncFileFeedback: StateFlow<SyncFileFeedback?> = _syncFileFeedback.asStateFlow()

    val cameraProofSession = CameraProofSessionController(
        diagLogger = { msg ->
            HabitatDiag.log("CAMERA_FSM", msg)
            _uiState.update { state -> state.copy(diagLogs = prependDiag(state.diagLogs, "[CAM] $msg")) }
        },
    )

    val systemApiController = SystemApiController(
        scope = viewModelScope,
        curboxBridge = curboxBridge,
        onStatusUpdated = { snap ->
            _uiState.update { current ->
                current.copy(
                    connectionState = snap.connectionState,
                    shizukuGranted = snap.shizukuGranted,
                    shizukuState = snap.shizukuState,
                    shizukuAppInstalled = snap.shizukuAppInstalled,
                    lastCurboxPing = snap.lastPingResult ?: current.lastCurboxPing,
                    activeCurboxProfile = snap.activeProfile,
                )
            }
        },
        onPingRecorded = { res ->
            _uiState.update { state ->
                state.copy(
                    lastCurboxPing = res,
                    diagLogs = prependDiag(state.diagLogs, "[PING] ${res.summary}"),
                )
            }
        },
        onDiagLine = { line ->
            _uiState.update { state -> state.copy(diagLogs = prependDiag(state.diagLogs, line)) }
        },
        onSnackbar = { msg -> emitSnackbar(msg) },
    )

    var localDeviceIdProvider: () -> String = { "" }

    val agendaController = AgendaController(
        scope = viewModelScope,
        calendarRepository = calendarRepository,
        tasksDatabase = tasksDatabase,
        googleTasksClient = googleTasksClient,
        agendaRepository = agendaRepository,
        calendarWriterProvider = {
            (calendarRepository as? com.habitat.companion.feature.tasks.calendar.SafeCalendarRepository)?.writer
        },
        localDeviceIdProvider = { localDeviceIdProvider() },
    )

    val proofController = ProofVerificationController(
        proofCaptureRepository = proofCaptureRepository,
        tasksDatabase = tasksDatabase,
        geminiProofVerifier = geminiProofVerifier,
    )

    val appearanceController = AppearanceOnboardingController(
        scope = viewModelScope,
        appearanceStore = appearanceStore,
        appIconSwitcher = appIconSwitcher,
        onApplyPersisted = { persisted ->
            _uiState.update { current -> persisted.applyTo(current) }
        },
        stateFlowProvider = { _uiState },
    )

    val isHydrated: StateFlow<Boolean> = appearanceController.isHydrated

    val curboxStatus: StateFlow<CurboxStatusSnapshot> = systemApiController.statusFlow

    private var timerJob: Job? = null
    private var cooldownJob: Job? = null
    private var dayPassCheckJob: Job? = null
    private val retryAllMutex = Mutex()
    private val passPurchaseMutex = Mutex()
    private val skillTreeLock = Any()
    private var normalSnapshot: HabitatUiState? = null
    private var nextEventIndex = 7
    private var nextLamport = 7L
    private var nextSnackId = 1L
    private var nextBurstId = 1L
    private var frogQueueIndex = 0
    private var bountyRotation = 0
    private var tabletSimIndex = 1

    init {
        appearanceController.startHydration()
    }

    fun markStylePrefsReady() = appearanceController.markStylePrefsReady()

    fun markOnboardingPrefsReady() = appearanceController.markOnboardingPrefsReady()

    /** Real SLICE_1 launcher icon swap via AndroidAppIconSwitcher + DataStore persistence. */
    fun applyAppIcon(variant: BrandIconVariant, applyOnBackground: Boolean = false): IconApplyResult {
        _uiState.update { it.copy(selectedIconVariant = variant) }
        return appearanceController.applyAppIcon(variant, applyOnBackground)
    }

    /** Applies a remote LWW appearance update received via Cross-Device Sync to live UI state. */
    fun applyRemotePersistedAppearance(persisted: com.habitat.companion.core.database.PersistedAppearanceState) {
        _uiState.update { current -> persisted.applyTo(current) }
    }

    /** Push real SQLite ledger stats & active passes into UI snapshot. */
    fun syncFromLedger(
        gold: Int,
        level: Int,
        xp: Int,
        xpToNextLevel: Int,
        hp: Int,
        streakDays: Int,
        debtMinutes: Int,
        events: List<LedgerEvent> = _uiState.value.ledger,
        activePasses: List<ActivePass> = _uiState.value.activePasses,
    ) {
        _uiState.update { current ->
            current.copy(
                gold = gold,
                level = level,
                xp = xp,
                xpToNextLevel = xpToNextLevel,
                hp = hp,
                streakDays = streakDays,
                debtMinutes = debtMinutes,
                ledger = events,
                activePasses = activePasses,
            )
        }
        refreshLedgerChecksum()
    }

    /** Push live Curbox IPC read-back into UI snapshot (safe degraded state when unbound). */
    fun syncFromCurbox(
        connectionState: CurboxConnectionState,
        accessibilityOff: Boolean,
        focusGroupNames: List<String>,
        targets: List<CurboxTarget>,
        uiHiderScripts: List<UiHiderScript>,
        screenTimeMinutes: Int,
        reelsShortsCount: Int,
        shizukuState: CurboxShizukuState = _uiState.value.shizukuState,
        shizukuAppInstalled: Boolean = _uiState.value.shizukuAppInstalled,
        lastPingResult: CurboxPingResult? = _uiState.value.lastCurboxPing,
    ) {
        _uiState.update { current ->
            current.copy(
                connectionState = connectionState,
                accessibilityOff = accessibilityOff,
                focusGroups = focusGroupNames.ifEmpty { current.focusGroups },
                targets = targets,
                uiHiderScripts = uiHiderScripts,
                screenTimeMinutes = screenTimeMinutes,
                reelsShortsCount = reelsShortsCount,
                shizukuState = shizukuState,
                shizukuGranted = shizukuState == CurboxShizukuState.ACTIVE_IN_CURBOX,
                shizukuAppInstalled = shizukuAppInstalled,
                lastCurboxPing = lastPingResult ?: current.lastCurboxPing,
            )
        }
    }

    fun syncShizukuState(snapshot: com.habitat.companion.core.shizuku.ShizukuSnapshot) {
        val compat = when (snapshot.status) {
            com.habitat.companion.core.shizuku.ShizukuStatus.READY -> CurboxShizukuState.ACTIVE_IN_CURBOX
            com.habitat.companion.core.shizuku.ShizukuStatus.NEEDS_PERMISSION,
            com.habitat.companion.core.shizuku.ShizukuStatus.DENIED_OPEN_SHIZUKU -> CurboxShizukuState.NOT_GRANTED_IN_CURBOX
            else -> CurboxShizukuState.UNKNOWN_OFFLINE
        }
        _uiState.update { current ->
            current.copy(
                shizukuSnapshot = snapshot,
                shizukuAppInstalled = snapshot.packageInstalled,
                shizukuGranted = snapshot.isReady,
                shizukuState = compat,
            )
        }
    }

    fun syncCalendarAccessState(accessState: com.habitat.companion.feature.tasks.calendar.CalendarAccessState) {
        val writeGranted = agendaController.hasCalendarWritePermission()
        _uiState.update { current ->
            current.copy(
                calendarAccessState = accessState,
                calendarWriteAccessState = if (writeGranted) {
                    com.habitat.companion.feature.tasks.calendar.CalendarAccessState.GRANTED
                } else {
                    current.calendarWriteAccessState
                },
            )
        }
    }

    fun runCurboxTestPing() = systemApiController.runTestPing()

    fun syncDiagLogs(lines: List<String>) {
        if (lines.isEmpty()) return
        _uiState.update { current -> current.copy(diagLogs = lines) }
    }

    // --- Responsive Viewport, Brand Icon, Accessibility & Preview Edge-State Switcher ---

    fun setPreviewViewport(viewport: PreviewViewport) {
        _uiState.update { it.copy(previewViewport = viewport) }
    }

    fun setBrandIconVariant(variant: BrandIconVariant) {
        _uiState.update { it.copy(selectedIconVariant = variant) }
        emitSnackbar("Icon preview: ${variant.label}")
    }

    fun setReduceMotion(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                accessibility = state.accessibility.copy(reduceMotion = enabled),
                motionPreset = if (enabled) MotionPreset.REDUCED else MotionPreset.VIBRANT_JIGGLE,
            )
        }
    }

    fun setHighContrast(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                accessibility = state.accessibility.copy(highContrast = enabled),
                cardOpacityOverride = if (enabled) 0.94f else null,
            )
        }
    }

    fun setPreviewStateMode(mode: PreviewStateMode) {
        if (mode == _uiState.value.previewStateMode) return
        if (_uiState.value.previewStateMode == PreviewStateMode.NORMAL) {
            normalSnapshot = _uiState.value
        }
        val base = normalSnapshot ?: _uiState.value
        _uiState.update { current ->
            when (mode) {
                PreviewStateMode.NORMAL -> base.copy(
                    previewStateMode = PreviewStateMode.NORMAL,
                    previewViewport = current.previewViewport,
                    focusPillConfig = current.focusPillConfig,
                    accessibility = current.accessibility,
                    selectedIconVariant = current.selectedIconVariant,
                )
                PreviewStateMode.DAY1_EMPTY -> {
                    val emptyHistory = base.heatmapHistory.map { it.copy(minutes = 0, sprints = 0, goldEarned = 0) }
                    val day1Encounter = BossGenerator.generate(
                        slotIndex = current.bossSlotIndex,
                        level = 1,
                        recent14DayAvgMinutes = 0,
                        difficulty = current.bossDifficulty,
                    )
                    base.copy(
                        previewStateMode = PreviewStateMode.DAY1_EMPTY,
                        previewViewport = current.previewViewport,
                        gold = 0,
                        burnedGold = 0,
                        level = 1,
                        xp = 0,
                        xpToNextLevel = 150,
                        streakDays = 0,
                        comboStep = 0,
                        todayFocusMinutes = 0,
                        lifetimeFocusMinutes = 0,
                        stakeWins = 0,
                        stakeAttempts = 0,
                        activeFocus = null,
                        focusState = FocusState.IDLE,
                        contribution30d = List(30) { 0f },
                        heatmapHistory = emptyHistory,
                        ledger = emptyList(),
                        proofStamps = emptyList(),
                        bossSlotIndex = current.bossSlotIndex,
                        bossDifficulty = current.bossDifficulty,
                        weeklyBoss = WeeklyBoss(
                            name = if (current.themeTone == ThemeTone.ABYSSAL_ARCHIVE) {
                                day1Encounter.catalogEntry.abyssalTitle
                            } else {
                                day1Encounter.catalogEntry.standardTitle
                            },
                            maxHp = day1Encounter.maxHp,
                            currentHp = day1Encounter.maxHp,
                            bonusChestGold = day1Encounter.bonusChestGold,
                            chestClaimed = false,
                            seed = day1Encounter.seed,
                            difficulty = day1Encounter.difficulty,
                            relicPointsDrop = day1Encounter.relicPointsDrop,
                            scalingFormulaText = day1Encounter.scalingFormulaText,
                        ),
                        bossSeals = day1Encounter.seals,
                        defeatedBossIds = emptySet(),
                    )
                }
                PreviewStateMode.CURBOX_UNBOUND -> base.copy(
                    previewStateMode = PreviewStateMode.CURBOX_UNBOUND,
                    previewViewport = current.previewViewport,
                    connectionState = CurboxConnectionState.DISCONNECTED,
                    shizukuGranted = true,
                )
                PreviewStateMode.SHIZUKU_REVOKED -> base.copy(
                    previewStateMode = PreviewStateMode.SHIZUKU_REVOKED,
                    previewViewport = current.previewViewport,
                    connectionState = CurboxConnectionState.PERMISSION_NEEDED,
                    shizukuGranted = false,
                )
                PreviewStateMode.INSUFFICIENT_GOLD -> base.copy(
                    previewStateMode = PreviewStateMode.INSUFFICIENT_GOLD,
                    previewViewport = current.previewViewport,
                    gold = 12,
                    selectedStake = 0,
                    highStakesEscrowArmed = false,
                )
            }
        }
        emitSnackbar("Preview mode: ${mode.label}")
    }

    // --- Focus Pill Instrument Config & Cosmetics ---

    fun setFocusPillLayout(layout: PillLayout) {
        _uiState.update { it.copy(focusPillConfig = it.focusPillConfig.copy(layout = layout)) }
    }

    fun setFocusPillDotDensity(density: DotDensity) {
        _uiState.update { it.copy(focusPillConfig = it.focusPillConfig.copy(dotDensity = density)) }
    }

    fun setFocusPillWatchStyle(style: WatchStyle) {
        _uiState.update { it.copy(focusPillConfig = it.focusPillConfig.copy(watchStyle = style)) }
    }

    fun setFocusPillShowSeconds(show: Boolean) {
        _uiState.update { it.copy(focusPillConfig = it.focusPillConfig.copy(showSeconds = show)) }
    }

    fun setDotArtMode(mode: DotArtMode) {
        _uiState.update { it.copy(focusPillConfig = it.focusPillConfig.copy(dotArtMode = mode)) }
    }

    fun setFocusArtworkId(artworkId: FocusArtworkId) {
        _uiState.update { it.copy(focusPillConfig = it.focusPillConfig.copy(focusArtworkId = artworkId)) }
    }

    fun setHomeSpotlightMode(mode: HomeSpotlightMode) {
        _uiState.update { it.copy(homeSpotlightMode = mode) }
    }

    fun setFrameSourceMode(mode: FrameSourceMode) {
        _uiState.update { it.copy(frameSourceMode = mode) }
    }

    // --- Theme Tone (Opt-In Standard vs Abyssal Archive) ---

    fun setThemeTone(tone: ThemeTone, applyMatchingPalette: Boolean = true) {
        _uiState.update { state ->
            val targetPalette = when (tone) {
                ThemeTone.STANDARD -> DotMatrixPalettePreset.NOTHING_MONO
                ThemeTone.ABYSSAL_ARCHIVE -> DotMatrixPalettePreset.ABYSSAL_BONE
            }
            val nextPreset = if (applyMatchingPalette) ThemePreset.INK else state.themePreset
            val nextPalette = if (applyMatchingPalette) targetPalette else state.equippedPalette
            val activeBossEntry = BossCatalog.byIndex(state.bossSlotIndex)
            state.copy(
                themeTone = tone,
                themePreset = nextPreset,
                equippedPalette = nextPalette,
                unlockedPalettes = state.unlockedPalettes + targetPalette,
                focusPillConfig = state.focusPillConfig.copy(palette = nextPalette),
                weeklyBoss = state.weeklyBoss.copy(
                    name = if (tone == ThemeTone.ABYSSAL_ARCHIVE) activeBossEntry.abyssalTitle else activeBossEntry.standardTitle,
                ),
                diagLogs = prependDiag(state.diagLogs, "[TONE] tone=${tone.name} palette=${nextPalette.id}"),
            )
        }
        emitSnackbar(if (tone == ThemeTone.ABYSSAL_ARCHIVE) "Abyssal Archive tone enabled" else "Standard tone enabled")
    }

    // --- Customizable Navigation (Bottom Bar & Rail) ---

    fun applyNavPreset(preset: NavPreset) {
        _uiState.update { state ->
            val next = state.navigationConfig.copy(activeTabs = preset.tabs).sanitized()
            state.copy(
                navigationConfig = next,
                diagLogs = prependDiag(state.diagLogs, "[NAV] preset=${preset.label}"),
            )
        }
        emitSnackbar("Tabs set to ${preset.label}")
    }

    fun toggleNavTab(tabId: HabitatTabId) {
        if (tabId.isPinned) return
        _uiState.update { state ->
            val current = state.navigationConfig.sanitized()
            val list = current.activeTabs.toMutableList()
            if (tabId in list) {
                if (list.size <= NavigationConfig.MIN_TABS) return@update state
                list.remove(tabId)
            } else {
                if (list.size >= NavigationConfig.MAX_TABS) return@update state
                // Always insert right before SETTINGS (pinned last)
                list.add((list.size - 1).coerceAtLeast(1), tabId)
            }
            state.copy(navigationConfig = current.copy(activeTabs = list).sanitized())
        }
    }

    fun moveNavTab(tabId: HabitatTabId, delta: Int) {
        if (tabId.isPinned) return
        _uiState.update { state ->
            val current = state.navigationConfig.sanitized()
            val middle = current.middleTabs.toMutableList()
            val idx = middle.indexOf(tabId)
            if (idx < 0) return@update state
            val targetIdx = (idx + delta).coerceIn(0, middle.lastIndex)
            if (targetIdx == idx) return@update state
            val moved = middle.removeAt(idx)
            middle.add(targetIdx, moved)
            val rebuilt = listOf(HabitatTabId.FOCUS) + middle + listOf(HabitatTabId.SETTINGS)
            state.copy(navigationConfig = current.copy(activeTabs = rebuilt).sanitized())
        }
    }

    fun setShowTabLabels(show: Boolean) {
        _uiState.update { it.copy(navigationConfig = it.navigationConfig.copy(showTabLabels = show)) }
    }

    fun setBarStyle(style: BarStyle) {
        _uiState.update { it.copy(navigationConfig = it.navigationConfig.copy(compactBarStyle = style)) }
    }

    fun setSettingsCategory(category: SettingsCategory) {
        _uiState.update { it.copy(settingsCategory = category) }
    }

    // --- Boss, Seals, Bestiary, Skill Tree, Urge-Parry & Daily Modifiers ---

    fun setShowBossSheet(show: Boolean) {
        _uiState.update { it.copy(showBossSheet = show) }
    }

    fun setShowTreeSheet(show: Boolean) {
        _uiState.update { it.copy(showTreeSheet = show) }
    }

    fun selectBoss(slotIndex: Int) {
        _uiState.update { state ->
            buildUpdatedBossState(state, slotIndex = slotIndex, difficulty = state.bossDifficulty)
        }
    }

    fun cycleBossPreview(delta: Int) {
        _uiState.update { state ->
            val nextIdx = BossCatalog.byIndex(state.bossSlotIndex + delta).index
            buildUpdatedBossState(state, slotIndex = nextIdx, difficulty = state.bossDifficulty)
        }
    }

    fun setBossDifficulty(difficulty: BossDifficulty) {
        _uiState.update { state ->
            if (state.bossDifficulty == difficulty) state
            else buildUpdatedBossState(state, slotIndex = state.bossSlotIndex, difficulty = difficulty)
        }
        emitSnackbar("Encounter difficulty: ${difficulty.label}")
    }

    private fun buildUpdatedBossState(
        state: HabitatUiState,
        slotIndex: Int,
        difficulty: BossDifficulty,
    ): HabitatUiState {
        val entry = BossCatalog.byIndex(slotIndex)
        val defeated = entry.id in state.defeatedBossIds
        val avg = BossGenerator.computeRecent14DayAvgMinutes(state.heatmapHistory)
        val enc = BossGenerator.generate(
            slotIndex = entry.index,
            level = state.level,
            recent14DayAvgMinutes = avg,
            difficulty = difficulty,
            alreadyDefeated = defeated,
            scheduledWeeklyStudyMinutes = state.calendarSnapshot.scheduledWeeklyStudyMinutes,
        )
        val syncedPalette = if (state.themeSourceMode == ThemeSourceMode.FOLLOW_WEEKLY_BOSS) {
            BossThemeProfiles.forBoss(entry.bossId).toCustomHexPalette()
        } else {
            state.customPalette
        }
        return state.copy(
            bossSlotIndex = entry.index,
            bossDifficulty = difficulty,
            customPalette = syncedPalette,
            weeklyBoss = WeeklyBoss(
                name = if (state.themeTone == ThemeTone.ABYSSAL_ARCHIVE) entry.abyssalTitle else entry.standardTitle,
                maxHp = enc.maxHp,
                currentHp = if (defeated) 0 else enc.maxHp,
                bonusChestGold = enc.bonusChestGold,
                chestClaimed = defeated,
                lastHitTimestamp = state.weeklyBoss.lastHitTimestamp,
                seed = enc.seed,
                difficulty = difficulty,
                relicPointsDrop = enc.relicPointsDrop,
                scalingFormulaText = enc.scalingFormulaText,
                weaknessRiteId = enc.weaknessRiteId,
                audioProfile = enc.audioProfile,
                tier = enc.tier,
            ),
            bossSeals = enc.seals,
        )
    }

    private fun unit(state: HabitatUiState = _uiState.value): String =
        if (state.themeTone == ThemeTone.ABYSSAL_ARCHIVE) "s" else "g"

    private fun currencyName(state: HabitatUiState = _uiState.value): String =
        if (state.themeTone == ThemeTone.ABYSSAL_ARCHIVE) "Shards" else "Gold"

    fun resetBossCyclePreview() {
        _uiState.update { state ->
            val nextIdx = BossCatalog.byIndex(state.bossSlotIndex + 1).index
            val nextEntry = BossCatalog.byIndex(nextIdx)
            val avg = BossGenerator.computeRecent14DayAvgMinutes(state.heatmapHistory)
            val enc = BossGenerator.generate(
                slotIndex = nextEntry.index,
                level = state.level,
                recent14DayAvgMinutes = avg,
                difficulty = state.bossDifficulty,
                alreadyDefeated = false,
            )
            val evt = newEvent(
                type = "BOSS_CYCLE_RESET",
                title = "New Weekly Cycle: ${if (state.themeTone == ThemeTone.ABYSSAL_ARCHIVE) nextEntry.abyssalTitle else nextEntry.standardTitle}",
                origin = LedgerOrigin.USER,
                eventType = LedgerEventType.GOLD,
                note = "Weekly cycle reset preview",
            )
            state.copy(
                bossSlotIndex = nextEntry.index,
                weeklyBoss = WeeklyBoss(
                    name = if (state.themeTone == ThemeTone.ABYSSAL_ARCHIVE) nextEntry.abyssalTitle else nextEntry.standardTitle,
                    maxHp = enc.maxHp,
                    currentHp = enc.maxHp,
                    bonusChestGold = enc.bonusChestGold,
                    chestClaimed = false,
                    lastHitTimestamp = 0L,
                    seed = enc.seed,
                    difficulty = state.bossDifficulty,
                    relicPointsDrop = enc.relicPointsDrop,
                    scalingFormulaText = enc.scalingFormulaText,
                ),
                bossSeals = enc.seals,
                defeatedBossIds = state.defeatedBossIds - nextEntry.id,
                ledger = listOf(evt) + state.ledger,
            )
        }
        emitSnackbar(
            if (_uiState.value.themeTone == ThemeTone.ABYSSAL_ARCHIVE) {
                "Weekly Leviathan cycle rotated"
            } else {
                "Weekly Challenge cycle rotated"
            },
        )
    }

    fun breakBossSeal(sealId: String) {
        var crackSummary = "Seal cracked"
        _uiState.update { state ->
            val target = state.bossSeals.firstOrNull { it.id == sealId } ?: return@update state
            if (target.broken) return@update state
            val entry = BossCatalog.byIndex(state.bossSlotIndex)
            val totalDmg = target.damageOnBreak + state.skillBonuses.sealCritBonus
            val updatedSeals = state.bossSeals.map { if (it.id == sealId) it.copy(broken = true) else it }
            val nextHp = (state.weeklyBoss.currentHp - totalDmg).coerceAtLeast(0)
            val nextDefeated = if (nextHp == 0) state.defeatedBossIds + entry.id else state.defeatedBossIds
            val xpReward = (target.rewardXp * state.skillBonuses.xpMult).roundToInt()
            val (lvl, xp, max) = applyXp(state.level, state.xp + xpReward, state.xpToNextLevel)
            val gainedPt = (lvl - state.level).coerceAtLeast(0)
            val evt = newEvent(
                type = "BOSS_SEAL_CRACKED",
                title = "Seal Cracked: ${if (state.themeTone == ThemeTone.ABYSSAL_ARCHIVE) target.abyssalLabel else target.standardLabel}",
                origin = LedgerOrigin.USER,
                eventType = LedgerEventType.GOLD,
                note = if (state.themeTone == ThemeTone.ABYSSAL_ARCHIVE) "-$totalDmg Leviathan HP" else "-$totalDmg Challenge HP",
                deltas = LedgerDeltas(gold = target.rewardGold, xp = xpReward, hp = -totalDmg),
            )
            crackSummary = "Seal cracked · -$totalDmg HP · +${target.rewardGold}${unit(state)}"
            state.copy(
                gold = state.gold + target.rewardGold,
                level = lvl,
                xp = xp,
                xpToNextLevel = max,
                skillPoints = state.skillPoints + gainedPt,
                bossSeals = updatedSeals,
                weeklyBoss = state.weeklyBoss.copy(currentHp = nextHp, lastHitTimestamp = System.currentTimeMillis()),
                defeatedBossIds = nextDefeated,
                ledger = listOf(evt) + state.ledger,
            )
        }
        emitSnackbar(crackSummary)
    }

    fun recordUrgeParry() {
        _uiState.update { state ->
            val xpBonus = 4 + state.skillBonuses.parryXpBonus
            val (lvl, xp, max) = applyXp(state.level, state.xp + xpBonus, state.xpToNextLevel)
            val gainedPt = (lvl - state.level).coerceAtLeast(0)
            val evt = newEvent(
                type = "URGE_PARRY",
                title = if (state.themeTone == ThemeTone.ABYSSAL_ARCHIVE) "Urge Parried" else "Temptation Blocked",
                origin = LedgerOrigin.USER,
                eventType = LedgerEventType.GOLD,
                note = "+$xpBonus XP",
                deltas = LedgerDeltas(xp = xpBonus),
            )
            state.copy(
                urgeParryCount = state.urgeParryCount + 1,
                urgeParryToday = state.urgeParryToday + 1,
                level = lvl,
                xp = xp,
                xpToNextLevel = max,
                skillPoints = state.skillPoints + gainedPt,
                ledger = listOf(evt) + state.ledger,
            )
        }
        emitSnackbar("Blocked! +1 logged")
    }

    fun unlockSkillNode(nodeId: String) {
        val (outcome, tone) = synchronized(skillTreeLock) {
            val current = _uiState.value
            val result = ProgressionEconomyController.attemptUnlockNode(
                nodes = current.skillTreeNodes,
                availablePoints = current.skillPoints,
                nodeId = nodeId,
            )
            if (result is ProgressionEconomyController.SkillTreeUnlockOutcome.Unlocked) {
                _uiState.update { state ->
                    state.copy(
                        skillPoints = result.remainingPoints,
                        skillTreeNodes = result.updatedNodes,
                    )
                }
            }
            result to current.themeTone
        }
        when (outcome) {
            is ProgressionEconomyController.SkillTreeUnlockOutcome.Unlocked -> {
                val label = if (tone == ThemeTone.ABYSSAL_ARCHIVE) {
                    outcome.node.abyssalName
                } else {
                    outcome.node.standardName
                }
                emitSnackbar("Attuned $label")
            }
            is ProgressionEconomyController.SkillTreeUnlockOutcome.MissingPrerequisites ->
                emitSnackbar("Attune connected parent node(s) first")
            is ProgressionEconomyController.SkillTreeUnlockOutcome.InsufficientPoints ->
                emitSnackbar("Need ${outcome.required} pts")
            is ProgressionEconomyController.SkillTreeUnlockOutcome.AlreadyUnlocked,
            ProgressionEconomyController.SkillTreeUnlockOutcome.NotFound,
            -> Unit
        }
    }

    fun resetSkillTree() {
        val refunded = synchronized(skillTreeLock) {
            var refundAmount = 0
            _uiState.update { state ->
                refundAmount = ProgressionEconomyController.refundedSkillPoints(state.skillTreeNodes)
                state.copy(
                    skillPoints = state.skillPoints + refundAmount,
                    skillTreeNodes = state.skillTreeNodes.map {
                        if (it.id == "r_core") it.copy(unlocked = true) else it.copy(unlocked = false)
                    },
                )
            }
            refundAmount
        }
        emitSnackbar(
            if (refunded > 0) "Aspect tree reset · +$refunded pt refunded"
            else "Aspect tree reset · core retained",
        )
    }

    fun toggleChallengeMode() {
        _uiState.update { state ->
            val next = !state.challengeModeActive
            state.copy(challengeModeActive = next)
        }
    }

    fun resetMockData() {
        stopTicker()
        cooldownJob?.cancel()
        normalSnapshot = null
        nextEventIndex = 7
        nextLamport = 7L
        _uiState.value = HabitatUiState()
        emitSnackbar("Mock state reset to defaults")
    }

    // --- Consolidated Pixel Frame & CustomizeSheet Controls ---

    fun openCustomizeSheet(tab: CustomizeTab = CustomizeTab.MATRIX) {
        _uiState.update { it.copy(showFocusPillCustomizer = true, customizeTab = tab) }
    }

    fun closeCustomizeSheet() {
        _uiState.update { it.copy(showFocusPillCustomizer = false) }
    }

    fun setCustomizeTab(tab: CustomizeTab) {
        _uiState.update { it.copy(customizeTab = tab) }
    }

    fun setBorderWidthDp(widthDp: Float) {
        _uiState.update { it.copy(frameConfig = it.frameConfig.copy(borderWidthDp = widthDp.coerceIn(0f, 3f))) }
    }

    fun setCornerStyle(style: CornerStyle) {
        _uiState.update { it.copy(frameConfig = it.frameConfig.copy(cornerStyle = style)) }
    }

    fun setBorderScope(scope: BorderScope) {
        _uiState.update { it.copy(frameConfig = it.frameConfig.copy(borderScope = scope)) }
    }

    fun setSocketOutline(enabled: Boolean) {
        _uiState.update { it.copy(frameConfig = it.frameConfig.copy(socketOutline = enabled)) }
    }

    fun setBorderContrast(contrast: BorderContrast) {
        _uiState.update { it.copy(frameConfig = it.frameConfig.copy(borderContrast = contrast)) }
    }

    fun resetAppearanceToDefaults() {
        _uiState.update {
            val palette = if (it.themeTone == ThemeTone.ABYSSAL_ARCHIVE) {
                DotMatrixPalettePreset.ABYSSAL_BONE
            } else {
                DotMatrixPalettePreset.NOTHING_MONO
            }
            it.copy(
                homeSpotlightMode = HomeSpotlightMode.BALANCED,
                frameSourceMode = FrameSourceMode.FOLLOW_THEME,
                focusPillConfig = FocusPillConfig(palette = palette),
                frameConfig = FrameConfig(),
                equippedPalette = palette,
                selectedIconVariant = BrandIconVariant.H_MATRIX_NODE,
                accessibility = AccessibilityConfig(),
                motionPreset = MotionPreset.VIBRANT_JIGGLE,
                cardOpacityOverride = null,
            )
        }
        emitSnackbar("Appearance reset to defaults")
    }

    fun unlockOrEquipFace(face: MatrixFace) {
        val current = _uiState.value
        if (face in current.unlockedFaces) {
            _uiState.update { it.copy(focusPillConfig = it.focusPillConfig.copy(face = face)) }
            return
        }
        if (face.costGold <= 0 || current.gold < face.costGold) {
            emitSnackbar("Need ${face.costGold}${unit(current)} for ${face.label}")
            return
        }
        if (!passPurchaseMutex.tryLock()) return
        try {
            var unlocked = false
            _uiState.update { state ->
                if (face in state.unlockedFaces || state.gold < face.costGold) return@update state
                unlocked = true
                val evt = newEvent(
                    type = "COSMETIC_FACE", title = "Unlocked ${face.label} Face",
                    origin = LedgerOrigin.USER, eventType = LedgerEventType.SHOP,
                    deltas = LedgerDeltas(gold = -face.costGold),
                )
                state.copy(
                    gold = state.gold - face.costGold,
                    unlockedFaces = state.unlockedFaces + face,
                    focusPillConfig = state.focusPillConfig.copy(face = face),
                    ledger = listOf(evt) + state.ledger,
                )
            }
            if (unlocked) emitSnackbar("Unlocked & equipped ${face.label}")
        } finally {
            passPurchaseMutex.unlock()
        }
    }

    fun unlockOrEquipDotShape(shape: DotShape) {
        val current = _uiState.value
        if (shape in current.unlockedDotShapes) {
            _uiState.update { it.copy(focusPillConfig = it.focusPillConfig.copy(dotShape = shape)) }
            return
        }
        if (shape.costGold <= 0 || current.gold < shape.costGold) {
            emitSnackbar("Need ${shape.costGold}${unit(current)} for ${shape.label} Dots")
            return
        }
        if (!passPurchaseMutex.tryLock()) return
        try {
            var unlocked = false
            _uiState.update { state ->
                if (shape in state.unlockedDotShapes || state.gold < shape.costGold) return@update state
                unlocked = true
                val evt = newEvent(
                    type = "COSMETIC_SHAPE", title = "Unlocked ${shape.label} Shape",
                    origin = LedgerOrigin.USER, eventType = LedgerEventType.SHOP,
                    deltas = LedgerDeltas(gold = -shape.costGold),
                )
                state.copy(
                    gold = state.gold - shape.costGold,
                    unlockedDotShapes = state.unlockedDotShapes + shape,
                    focusPillConfig = state.focusPillConfig.copy(dotShape = shape),
                    ledger = listOf(evt) + state.ledger,
                )
            }
            if (unlocked) emitSnackbar("Unlocked & equipped ${shape.label} dots")
        } finally {
            passPurchaseMutex.unlock()
        }
    }

    fun unlockOrEquipPalette(palette: DotMatrixPalettePreset) {
        val current = _uiState.value
        if (palette in current.unlockedPalettes) {
            _uiState.update {
                it.copy(
                    equippedPalette = palette,
                    focusPillConfig = it.focusPillConfig.copy(palette = palette),
                )
            }
            emitSnackbar("Equipped ${palette.label}")
            return
        }
        if (palette.costGold <= 0 || current.gold < palette.costGold) {
            emitSnackbar("Need ${palette.costGold}${unit(current)} for ${palette.label}")
            return
        }
        if (!passPurchaseMutex.tryLock()) return
        try {
            var unlocked = false
            _uiState.update { state ->
                if (palette in state.unlockedPalettes || state.gold < palette.costGold) return@update state
                unlocked = true
                val evt = newEvent(
                    type = "COSMETIC_PALETTE", title = "Unlocked ${palette.label}",
                    origin = LedgerOrigin.USER, eventType = LedgerEventType.SHOP,
                    deltas = LedgerDeltas(gold = -palette.costGold),
                )
                state.copy(
                    gold = state.gold - palette.costGold,
                    unlockedPalettes = state.unlockedPalettes + palette,
                    equippedPalette = palette,
                    focusPillConfig = state.focusPillConfig.copy(palette = palette),
                    ledger = listOf(evt) + state.ledger,
                )
            }
            if (unlocked) emitSnackbar("Unlocked & equipped ${palette.label}")
        } finally {
            passPurchaseMutex.unlock()
        }
    }

    fun unlockOrEquipRipple(pattern: DotMatrixRipplePattern) {
        val current = _uiState.value
        if (pattern in current.unlockedRipples) {
            _uiState.update { it.copy(equippedRipple = pattern) }
            emitSnackbar("Equipped ${pattern.label}")
            return
        }
        if (pattern.costGold <= 0 || current.gold < pattern.costGold) {
            emitSnackbar("Need ${pattern.costGold}${unit(current)} for ${pattern.label}")
            return
        }
        if (!passPurchaseMutex.tryLock()) return
        try {
            var unlocked = false
            _uiState.update { state ->
                if (pattern in state.unlockedRipples || state.gold < pattern.costGold) return@update state
                unlocked = true
                val evt = newEvent(
                    type = "COSMETIC_RIPPLE", title = "Unlocked ${pattern.label}",
                    origin = LedgerOrigin.USER, eventType = LedgerEventType.SHOP,
                    deltas = LedgerDeltas(gold = -pattern.costGold),
                )
                state.copy(
                    gold = state.gold - pattern.costGold,
                    unlockedRipples = state.unlockedRipples + pattern,
                    equippedRipple = pattern,
                    ledger = listOf(evt) + state.ledger,
                )
            }
            if (unlocked) emitSnackbar("Unlocked & equipped ${pattern.label}")
        } finally {
            passPurchaseMutex.unlock()
        }
    }

    // --- Distraction Parking Lot ---

    fun addParkedThought(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val item = ParkedThought(
            id = "pt_${nextEventIndex}_${System.currentTimeMillis() % 1000}",
            text = trimmed,
            timeLabel = "During focus",
        )
        _uiState.update { it.copy(parkedThoughts = it.parkedThoughts + item, showParkThoughtSheet = false) }
        emitSnackbar("Thought parked — back to focus")
    }

    fun toggleParkedThought(id: String) {
        _uiState.update { state ->
            state.copy(
                parkedThoughts = state.parkedThoughts.map { if (it.id == id) it.copy(checked = !it.checked) else it },
                pendingReceipt = state.pendingReceipt?.let { r ->
                    r.copy(parkedThoughts = r.parkedThoughts.map { if (it.id == id) it.copy(checked = !it.checked) else it })
                },
            )
        }
    }

    // --- Theme, Feel & Layout Customization ---

    fun selectTheme(preset: ThemePreset) {
        _uiState.update { state ->
            state.copy(
                themePreset = preset,
                diagLogs = prependDiag(state.diagLogs, "[THEME] preset=${preset.id}"),
            )
        }
    }

    fun selectPolarity(polarity: ThemePolarity) {
        _uiState.update { state ->
            state.copy(
                polarity = polarity,
                diagLogs = prependDiag(state.diagLogs, "[THEME] polarity=${polarity.label.lowercase()}"),
            )
        }
    }

    fun setAmoledInk(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                amoledInk = enabled,
                diagLogs = prependDiag(state.diagLogs, "[THEME] amoled=$enabled"),
            )
        }
    }

    fun setCardOpacityOverride(opacity: Float?) {
        _uiState.update { state -> state.copy(cardOpacityOverride = opacity?.coerceIn(0.68f, 1.0f)) }
    }

    fun applyCardOpacityPreset(preset: CardOpacityPreset, isDark: Boolean, isAmoled: Boolean) {
        val alpha = when {
            isDark && isAmoled -> preset.amoledAlpha
            isDark -> preset.darkAlpha
            else -> preset.lightAlpha
        }
        setCardOpacityOverride(alpha)
    }

    fun setMotionPreset(preset: MotionPreset) {
        _uiState.update { state ->
            state.copy(
                motionPreset = preset,
                accessibility = state.accessibility.copy(reduceMotion = preset == MotionPreset.REDUCED),
                diagLogs = prependDiag(state.diagLogs, "[FEEL] motion=${preset.name}"),
            )
        }
    }

    fun setButtonJiggleTiltEnabled(enabled: Boolean) { _uiState.update { it.copy(buttonJiggleTiltEnabled = enabled) } }
    fun setShapeProfile(profile: ShapeProfile) { _uiState.update { it.copy(shapeProfile = profile) } }
    fun setSurfaceStyle(style: SurfaceStyle) { _uiState.update { it.copy(surfaceStyle = style) } }
    fun setAccentIntensity(intensity: AccentIntensity) { _uiState.update { it.copy(accentIntensity = intensity) } }
    fun setHapticsLevel(level: HapticsLevel) { _uiState.update { it.copy(hapticsLevel = level) } }
    fun setDensityPreset(density: DensityPreset) { _uiState.update { it.copy(densityPreset = density) } }
    fun setDockStyle(style: DockStyle) { _uiState.update { it.copy(dockStyle = style) } }
    fun setHeroTopStat(stat: HeroTopStat) { _uiState.update { it.copy(heroTopStat = stat) } }
    fun setDotMatrixPattern(pattern: DotMatrixPattern) { _uiState.update { it.copy(dotMatrixPattern = pattern) } }
    fun setDotMatrixIntensity(intensity: DotMatrixIntensity) { _uiState.update { it.copy(dotMatrixIntensity = intensity) } }
    fun setTouchRipplesEnabled(enabled: Boolean) { _uiState.update { it.copy(touchRipplesEnabled = enabled) } }
    fun setAmbientDriftEnabled(enabled: Boolean) { _uiState.update { it.copy(ambientDriftEnabled = enabled) } }
    fun setShowStatusBento(show: Boolean) { _uiState.update { it.copy(showStatusBento = show) } }
    fun setShowActiveSignals(show: Boolean) { _uiState.update { it.copy(showActiveSignals = show) } }
    fun setShowEatTheFrog(show: Boolean) { _uiState.update { it.copy(showEatTheFrog = show) } }
    fun setShowStakeStrip(show: Boolean) { _uiState.update { it.copy(showStakeStrip = show) } }
    fun setDefaultFocusLauncher(mode: FocusLauncherMode) { _uiState.update { it.copy(defaultFocusLauncher = mode) } }
    fun setRequireTaskToEndFocus(required: Boolean) { _uiState.update { it.copy(requireTaskToEndFocus = required) } }
    fun setFocusPhase(phase: FocusPhase) { _uiState.update { it.copy(focusPhase = phase) } }

    fun updateQuickDurationSlot(index: Int, minutes: Int) {
        val clamped = minutes.coerceIn(1, 240)
        _uiState.update { state ->
            val mutable = state.quickDurationPresets.toMutableList()
            if (index in mutable.indices) mutable[index] = clamped
            state.copy(quickDurationPresets = mutable.distinct().sorted())
        }
    }

    fun addQuickDurationPreset(minutes: Int) {
        val clamped = minutes.coerceIn(1, 240)
        _uiState.update { state ->
            if (clamped in state.quickDurationPresets || state.quickDurationPresets.size >= 7) state
            else state.copy(quickDurationPresets = (state.quickDurationPresets + clamped).sorted())
        }
    }

    fun removeQuickDurationPreset(minutes: Int) {
        _uiState.update { state ->
            if (state.quickDurationPresets.size <= 2) state
            else state.copy(quickDurationPresets = state.quickDurationPresets - minutes)
        }
    }

    fun resetQuickDurationPresets() { _uiState.update { it.copy(quickDurationPresets = listOf(15, 25, 45, 60, 90)) } }
    fun setResetHour(hour: Int) { _uiState.update { it.copy(resetHour = hour.coerceIn(0, 6)) } }
    fun setPassConfirmDelaySec(seconds: Int) { _uiState.update { it.copy(passConfirmDelaySec = seconds.coerceIn(0, 120)) } }
    fun setFastPreviewDelay(enabled: Boolean) { _uiState.update { it.copy(fastPreviewDelay = enabled) } }
    fun setFrogSwapFee(fee: Int) { _uiState.update { it.copy(frogSwapFee = fee.coerceIn(0, 50)) } }
    fun setEscalationMode(mode: EscalationMode) { _uiState.update { it.copy(escalationMode = mode) } }
    fun setCoinBoostAppliesToXp(enabled: Boolean) { _uiState.update { it.copy(coinBoostAppliesToXp = enabled) } }

    // --- Phase 6 Expressive Motion, Home Art & Consolidated Theme Picker ---

    fun setBumTimeShowArt(showArt: Boolean) {
        _uiState.update { it.copy(bumTimeShowArt = showArt) }
    }

    /** Selects whether the Home `Bum Time` card uses calm archival engravings or the weekly boss plate. */
    fun setHomeCardArtSource(source: HomeCardArtSource) {
        _uiState.update { it.copy(homeCardArtSource = source) }
    }

    /** Cycles through the 11 archival Focus engraving plates without requiring Boss mode. */
    fun cycleHomeFocusArtwork() {
        val plates = FocusArtworkId.archivalPlates
        _uiState.update { state ->
            val currentIdx = plates.indexOf(state.focusPillConfig.focusArtworkId)
            val next = plates[(currentIdx + 1) % plates.size]
            state.copy(
                homeCardArtSource = HomeCardArtSource.ARCHIVAL_FOCUS_ART,
                focusPillConfig = state.focusPillConfig.copy(focusArtworkId = next),
            )
        }
    }

    fun setShowBossCardOnHome(show: Boolean) {
        _uiState.update { it.copy(showBossCardOnHome = show) }
    }

    fun setMotionCalibration(calibration: com.habitat.companion.core.theme.MotionCalibration) {
        _uiState.update { state ->
            val preset = when (calibration) {
                com.habitat.companion.core.theme.MotionCalibration.CALM -> MotionPreset.SNAPPY
                com.habitat.companion.core.theme.MotionCalibration.EXPRESSIVE -> MotionPreset.BOUNCY
                com.habitat.companion.core.theme.MotionCalibration.MAXIMUM -> MotionPreset.VIBRANT_JIGGLE
            }
            state.copy(
                motionCalibration = calibration.name,
                motionPreset = preset,
                accessibility = state.accessibility.copy(reduceMotion = false),
                diagLogs = prependDiag(state.diagLogs, "[FEEL] calibration=${calibration.name}"),
            )
        }
    }

    fun setBounceIntensity(value: Float) {
        _uiState.update { it.copy(bounceIntensity = value.coerceIn(0f, 1f)) }
    }

    fun setShapeMorphAmount(value: Float) {
        _uiState.update { it.copy(shapeMorphAmount = value.coerceIn(0f, 1f)) }
    }

    fun setColorVibrancy(value: Float) {
        _uiState.update { it.copy(colorVibrancy = value.coerceIn(0f, 1f)) }
    }

    fun setCornerRoundness(value: Float) {
        _uiState.update { it.copy(cornerRoundness = value.coerceIn(0f, 1f)) }
    }

    // --- Phase 8 Deep Customization, Chrome, Physics & Per-Device Display ---

    fun setThemeDisplayMode(mode: com.habitat.companion.core.theme.ThemeDisplayMode) {
        _uiState.update { state ->
            when (mode) {
                com.habitat.companion.core.theme.ThemeDisplayMode.AUTO ->
                    state.copy(themeDisplayMode = mode.name, polarity = ThemePolarity.AUTO, amoledInk = false)
                com.habitat.companion.core.theme.ThemeDisplayMode.PAPER_LIGHT ->
                    state.copy(themeDisplayMode = mode.name, polarity = ThemePolarity.LIGHT, amoledInk = false)
                com.habitat.companion.core.theme.ThemeDisplayMode.DARK_SLATE ->
                    state.copy(themeDisplayMode = mode.name, polarity = ThemePolarity.DARK, amoledInk = false)
                com.habitat.companion.core.theme.ThemeDisplayMode.PURE_BLACK_AMOLED ->
                    state.copy(themeDisplayMode = mode.name, polarity = ThemePolarity.DARK, amoledInk = true)
            }
        }
    }

    fun setPaletteStyleMode(mode: com.habitat.companion.core.theme.PaletteStyleMode) {
        _uiState.update { it.copy(paletteStyleMode = mode.name) }
    }

    fun setColorsFromArtwork(enabled: Boolean) {
        _uiState.update { it.copy(colorsFromArtwork = enabled) }
    }

    fun setMaterialYouEnabled(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                materialYouEnabled = enabled,
                themePreset = if (enabled) ThemePreset.WALLPAPER else state.themePreset,
            )
        }
    }

    fun setSeedHexOverride(rawHex: String?) {
        val cleaned = rawHex?.trim()?.removePrefix("#")?.uppercase()
        if (cleaned.isNullOrEmpty()) {
            _uiState.update { it.copy(seedHexOverride = null) }
            return
        }
        val parsed = com.habitat.companion.core.theme.parseHexColorOrNull(cleaned) ?: return
        val hex = "#%06X".format(parsed.value.toLong() and 0xFFFFFFL)
        _uiState.update { it.copy(seedHexOverride = hex) }
    }

    fun setTypographyPairing(pairing: com.habitat.companion.core.theme.TypographyPairing) {
        _uiState.update { it.copy(typographyPairing = pairing.name) }
    }

    fun setCustomFont(path: String?, displayName: String?) {
        _uiState.update { it.copy(customFontPath = path, customFontDisplayName = displayName) }
    }

    fun setBossArtColorMode(mode: com.habitat.companion.core.theme.BossArtColorMode) {
        _uiState.update { it.copy(bossArtColorMode = mode.name) }
    }

    fun setActionsAtBottom(enabled: Boolean) {
        _uiState.update { it.copy(actionsAtBottom = enabled) }
    }

    fun setNavigationChromeStyle(style: com.habitat.companion.core.theme.NavigationChromeStyle) {
        _uiState.update { it.copy(navigationChromeStyle = style.name) }
    }

    fun setFloatingLiveFocusBarEnabled(enabled: Boolean) {
        _uiState.update { it.copy(floatingLiveFocusBarEnabled = enabled) }
    }

    fun setLiveFocusCookieShape(enabled: Boolean) {
        _uiState.update { it.copy(liveFocusCookieShape = enabled) }
    }

    fun setLiveFocusRotateActive(enabled: Boolean) {
        _uiState.update { it.copy(liveFocusRotateActive = enabled) }
    }

    fun setLiveFocusProgressRing(enabled: Boolean) {
        _uiState.update { it.copy(liveFocusProgressRing = enabled) }
    }

    fun setImmersiveHeroEnabled(enabled: Boolean) {
        _uiState.update { it.copy(immersiveHeroEnabled = enabled) }
    }

    fun setHomeArtOpacity(opacity: Float) {
        _uiState.update { it.copy(homeArtOpacity = opacity.coerceIn(0.15f, 0.75f)) }
    }

    fun setCornerShapeFamily(family: com.habitat.companion.core.theme.CornerShapeFamily) {
        _uiState.update { it.copy(cornerShapeFamily = family.name) }
    }

    fun setGroupedStackGap(gap: com.habitat.companion.core.theme.GroupedStackGap) {
        _uiState.update { it.copy(groupedStackGap = gap.name) }
    }

    fun setSurfaceContrast(contrast: com.habitat.companion.core.theme.SurfaceContrastStyle) {
        _uiState.update { it.copy(surfaceContrast = contrast.name) }
    }

    fun setMonochromeControls(enabled: Boolean) {
        _uiState.update { it.copy(monochromeControls = enabled) }
    }

    fun setSliderStyle(style: com.habitat.companion.core.theme.SliderVisualStyle) {
        _uiState.update { it.copy(sliderStyle = style.name) }
    }

    fun setSliderThicknessDp(thickness: Float) {
        _uiState.update { it.copy(sliderThicknessDp = com.habitat.companion.core.theme.clampSliderThicknessDp(thickness)) }
    }

    fun setParticleBurstMode(mode: com.habitat.companion.core.theme.ParticleBurstMode) {
        _uiState.update { it.copy(particleBurstMode = mode.name) }
    }

    fun setTransitionStyle(style: com.habitat.companion.core.theme.TransitionStyle) {
        _uiState.update { it.copy(transitionStyle = style.name) }
    }

    fun setMagneticPullDepth(value: Float) {
        _uiState.update { it.copy(magneticPullDepth = value.coerceIn(0f, 1f)) }
    }

    fun setSpringBounceDamping(value: Float) {
        _uiState.update { it.copy(springBounceDamping = value.coerceIn(0.28f, 0.95f)) }
    }

    fun setTransitionSpeed(value: Float) {
        _uiState.update { it.copy(transitionSpeed = value.coerceIn(0.6f, 1.8f)) }
    }

    fun setHapticStrength(strength: com.habitat.companion.core.theme.HapticStrength) {
        _uiState.update { it.copy(hapticStrength = strength.name) }
    }

    fun setBossIdleAmplitude(value: Float) {
        _uiState.update { it.copy(bossIdleAmplitude = value.coerceIn(0f, 1f)) }
    }

    fun setBossHitReactionIntensity(value: Float) {
        _uiState.update { it.copy(bossHitReactionIntensity = value.coerceIn(0f, 1f)) }
    }

    fun setArtAnimationsEnabled(enabled: Boolean) {
        _uiState.update { it.copy(artAnimationsEnabled = enabled) }
    }

    fun setLandscapeScaling(enabled: Boolean) {
        _uiState.update { it.copy(landscapeScaling = enabled) }
    }

    /** Single clean entry point for updating any Phase 10 Gestures & Motion preference. */
    fun updateGesturesMotion(transform: (GesturesMotionPrefs) -> GesturesMotionPrefs) {
        _uiState.update { state -> state.copy(gesturesMotion = transform(state.gesturesMotion)) }
    }

    fun resetGesturesAndMotion() {
        _uiState.update { state -> state.copy(gesturesMotion = GesturesMotionPrefs()) }
    }

    fun resetMotionTuningToPreset() {
        _uiState.update { state ->
            val cal = com.habitat.companion.core.theme.MotionCalibration.fromName(state.motionCalibration)
            state.copy(
                bounceIntensity = when (cal) {
                    com.habitat.companion.core.theme.MotionCalibration.CALM -> 0.40f
                    com.habitat.companion.core.theme.MotionCalibration.EXPRESSIVE -> 0.72f
                    com.habitat.companion.core.theme.MotionCalibration.MAXIMUM -> 0.96f
                },
                shapeMorphAmount = when (cal) {
                    com.habitat.companion.core.theme.MotionCalibration.CALM -> 0.35f
                    com.habitat.companion.core.theme.MotionCalibration.EXPRESSIVE -> 0.72f
                    com.habitat.companion.core.theme.MotionCalibration.MAXIMUM -> 1.0f
                },
                magneticPullDepth = 0.68f,
                springBounceDamping = cal.dampingRatio,
                transitionSpeed = 1.0f,
                bossIdleAmplitude = 0.75f,
                bossHitReactionIntensity = 0.85f,
            )
        }
    }

    fun setThemeLockPolarity(locked: Boolean) {
        _uiState.update { it.copy(themeLockPolarity = locked) }
    }

    fun applyThemeCatalogItem(
        item: com.habitat.companion.core.theme.ThemeCatalogItem,
        recordUndo: Boolean = true,
    ) {
        _uiState.update { state ->
            val undoNext = if (recordUndo) {
                (listOf(
                    com.habitat.companion.core.theme.ThemeUndoSnapshot(
                        preset = state.themePreset,
                        polarity = state.polarity,
                        amoledInk = state.amoledInk,
                    ),
                ) + state.themeUndoStack).take(12)
            } else {
                state.themeUndoStack
            }
            val nextPolarity = if (state.themeLockPolarity && state.polarity != ThemePolarity.AUTO) {
                state.polarity
            } else {
                item.preferredPolarity
            }
            state.copy(
                themePreset = item.preset,
                polarity = nextPolarity,
                amoledInk = if (nextPolarity == ThemePolarity.LIGHT) false else item.amoledInk,
                customPalette = null,
                themeUndoStack = undoNext,
                diagLogs = prependDiag(state.diagLogs, "[THEME] catalog=${item.id}"),
            )
        }
    }

    fun rerollThemeCatalog() {
        val current = _uiState.value
        val activeItem = com.habitat.companion.core.theme.ThemeCatalog.findActive(
            preset = current.themePreset,
            polarity = current.polarity,
            amoledInk = current.amoledInk,
        )
        val picked = com.habitat.companion.core.theme.ThemeCatalog.reroll(
            currentId = activeItem.id,
            lockPolarity = current.themeLockPolarity,
            currentPolarity = current.polarity,
        )
        applyThemeCatalogItem(picked, recordUndo = true)
    }

    fun undoThemeCatalogRoll() {
        _uiState.update { state ->
            val snap = state.themeUndoStack.firstOrNull() ?: return@update state
            state.copy(
                themePreset = snap.preset,
                polarity = snap.polarity,
                amoledInk = snap.amoledInk,
                customPalette = null,
                themeUndoStack = state.themeUndoStack.drop(1),
                diagLogs = prependDiag(state.diagLogs, "[THEME] undo=${snap.preset.id}"),
            )
        }
    }


    // --- Sheet & Overlay Visibility ---

    fun setShowAppearanceSheet(show: Boolean) { _uiState.update { it.copy(showAppearanceSheet = show) } }
    fun setShowLedgerSheet(show: Boolean) { _uiState.update { it.copy(showLedgerSheet = show) } }
    fun setShowTaskGateSheet(show: Boolean) { _uiState.update { it.copy(showTaskGateSheet = show) } }
    fun setShowCameraProofSheet(show: Boolean) { _uiState.update { it.copy(showCameraProofSheet = show) } }
    fun setShowProfileSheet(show: Boolean) { _uiState.update { it.copy(showProfileSheet = show) } }
    fun setShowSyncSheet(show: Boolean) { _uiState.update { it.copy(showSyncSheet = show) } }
    fun setShowFocusPillCustomizer(show: Boolean) { _uiState.update { it.copy(showFocusPillCustomizer = show) } }
    fun setShowDeskClock(show: Boolean) { _uiState.update { it.copy(showDeskClock = show) } }
    fun setShowForfeitDialog(show: Boolean) { _uiState.update { it.copy(showForfeitDialog = show) } }
    fun setShowParkThoughtSheet(show: Boolean) { _uiState.update { it.copy(showParkThoughtSheet = show) } }
    fun setShowOnboardingPreview(show: Boolean) { _uiState.update { it.copy(showOnboardingPreview = show) } }
    fun setShowSystemSurfacesSheet(show: Boolean) { _uiState.update { it.copy(showSystemSurfacesSheet = show) } }

    fun clearRewardBurst() {
        _uiState.update { state ->
            state.copy(rewardBurstEvent = null, showReceiptDialog = state.pendingReceipt != null)
        }
    }

    fun dismissReceiptDialog() { _uiState.update { it.copy(showReceiptDialog = false, pendingReceipt = null) } }

    fun openPassConfirm(type: PassType) {
        val state = _uiState.value
        val cost = state.effectiveCostFor(type)
        if (cost <= 0 || state.gold < cost) {
            emitSnackbar("Need ${cost}${unit(state)} for ${type.label} (you have ${state.gold}${unit(state)})")
            return
        }
        _uiState.update { it.copy(pendingPassSheet = type) }
        if (type == PassType.DAY) {
            refreshDayPassCrossCheck()
        }
    }

    fun refreshDayPassCrossCheck() {
        dayPassCheckJob?.cancel()
        val nowMs = System.currentTimeMillis()
        val current = _uiState.value
        val calGate = com.habitat.companion.feature.lockdown.VacationPassCrossCheckEngine.evaluateCalendarGate(
            calendarSnapshot = current.calendarSnapshot,
            nowMs = nowMs,
        )
        val taskGate = com.habitat.companion.feature.lockdown.VacationPassCrossCheckEngine.evaluateTasksGate(
            tasks = current.unifiedTasksSnapshot.items,
            nowMs = nowMs,
        )
        _uiState.update {
            it.copy(
                dayPassCrossCheck = com.habitat.companion.feature.lockdown.VacationPassCheckResult(
                    checkedAtMs = nowMs,
                    isChecking = true,
                    allowed = false,
                    calendarGate = calGate,
                    tasksGate = taskGate,
                    geminiGate = com.habitat.companion.feature.lockdown.CrossCheckGateResult(
                        name = "Gemini Risk",
                        status = com.habitat.companion.feature.lockdown.CrossCheckGateStatus.CHECKING,
                        detail = "Running live Gemini schedule risk check…",
                    ),
                    headline = "Checking Calendar, Tasks & Gemini risk…",
                ),
            )
        }
        dayPassCheckJob = viewModelScope.launch {
            val result = com.habitat.companion.feature.lockdown.VacationPassCrossCheckEngine.verify(
                state = _uiState.value,
                verifier = geminiProofVerifier,
                nowMs = System.currentTimeMillis(),
            )
            _uiState.update { it.copy(dayPassCrossCheck = result) }
        }
    }

    fun dismissPassConfirm() {
        dayPassCheckJob?.cancel()
        _uiState.update { it.copy(pendingPassSheet = null) }
    }
    fun clearSnackbar() { _uiState.update { it.copy(snackbar = null) } }

    fun emitSnackbar(text: String, actionLabel: String? = null, isUndoCancelFocus: Boolean = false) {
        _uiState.update {
            it.copy(
                snackbar = SnackbarMessage(
                    id = nextSnackId++,
                    text = text,
                    actionLabel = actionLabel,
                    isUndoCancelFocus = isUndoCancelFocus,
                ),
            )
        }
    }

    private fun triggerBurst(title: String, goldDelta: Int, xpDelta: Int, isGolden: Boolean = false) {
        _uiState.update {
            it.copy(
                rewardBurstEvent = RewardBurstEvent(
                    id = nextBurstId++,
                    title = title,
                    goldDelta = goldDelta,
                    xpDelta = xpDelta,
                    isGolden = isGolden,
                ),
            )
        }
    }

    // --- Focus Loadouts, Timer State Machine & Hold-to-Forfeit ---

    fun selectLoadout(loadoutId: String) {
        _uiState.update { state ->
            val loadout = state.loadouts.firstOrNull { it.id == loadoutId } ?: return@update state
            state.copy(
                selectedLoadoutId = loadout.id,
                selectedDurationMinutes = loadout.durationMinutes,
                activeCurboxProfile = loadout.curboxProfile,
                highStakesEscrowArmed = loadout.highStakesRecommended || state.highStakesEscrowArmed,
                lastLoadoutSwitchKey = System.currentTimeMillis(),
                focusState = if (state.activeFocus == null) {
                    if (loadout.highStakesRecommended) FocusState.ARMED else FocusState.IDLE
                } else state.focusState,
            )
        }
    }

    fun selectFocusGroup(group: String) { _uiState.update { it.copy(selectedFocusGroup = group) } }
    fun selectDuration(minutes: Int) { _uiState.update { it.copy(selectedDurationMinutes = minutes.coerceIn(1, 240)) } }

    fun selectStake(stake: Int) {
        _uiState.update { state -> if (stake > state.gold) state else state.copy(selectedStake = stake) }
    }

    fun toggleStakeEscrow() {
        _uiState.update { state ->
            val next = !state.highStakesEscrowArmed
            val stake = if (next && state.selectedStake < 50 && state.gold >= 50) 50 else state.selectedStake
            state.copy(
                highStakesEscrowArmed = next,
                selectedStake = stake,
                focusState = if (state.activeFocus == null) {
                    if (next) FocusState.ARMED else FocusState.IDLE
                } else state.focusState,
            )
        }
        val latest = _uiState.value
        val stakeLabel = if (latest.themeTone == ThemeTone.ABYSSAL_ARCHIVE) "Escrow" else "Stake"
        emitSnackbar(
            if (latest.highStakesEscrowArmed) {
                "$stakeLabel armed — failure forfeits ${currencyName(latest).lowercase()}"
            } else {
                "$stakeLabel disarmed"
            },
        )
    }

    fun startFocus() {
        val current = _uiState.value
        if (current.activeFocus != null) return
        val loadout = current.selectedLoadout
        val mode = current.defaultFocusLauncher
        val rawStake = if (current.plugins.focusStakes && current.showStakeStrip) current.selectedStake else 0
        val effectiveStake = if (current.highStakesEscrowArmed) maxOf(rawStake, 50).coerceAtMost(current.gold) else rawStake.coerceAtMost(current.gold)
        val totalSeconds = current.selectedDurationMinutes * 60
        val isHigh = effectiveStake >= 50 || current.highStakesEscrowArmed

        val session = FocusSession(
            groupName = current.selectedFocusGroup,
            loadoutLabel = loadout.label,
            totalSeconds = totalSeconds,
            remainingSeconds = totalSeconds,
            stake = effectiveStake,
            glyph = loadout.glyph,
            paused = false,
            launcherMode = mode,
        )
        _uiState.update { state ->
            state.copy(
                gold = state.gold - effectiveStake,
                activeFocus = session,
                parkedThoughts = emptyList(),
                focusState = if (isHigh) FocusState.HIGH_STAKES else FocusState.ACTIVE,
                focusPhase = FocusPhase.FOCUS,
                curboxFocusSyncActive = mode == FocusLauncherMode.CURBOX_FOCUS,
                lastCancelledFocus = null,
                diagLogs = prependDiag(state.diagLogs, "[FOCUS] start loadout='${loadout.label}' dur=${current.selectedDurationMinutes}m stake=${effectiveStake}g"),
            )
        }
        startTicker()
    }

    fun togglePauseFocus() {
        val session = _uiState.value.activeFocus ?: return
        val nextPaused = !session.paused
        if (nextPaused) stopTicker() else startTicker()
        _uiState.update { state ->
            val isHigh = session.stake >= 50 || state.highStakesEscrowArmed
            state.copy(
                activeFocus = session.copy(paused = nextPaused),
                focusState = when {
                    nextPaused -> FocusState.PAUSED
                    isHigh -> FocusState.HIGH_STAKES
                    else -> FocusState.ACTIVE
                },
            )
        }
    }

    /** High-friction hold-to-forfeit completion (logs STAKE_FORFEITED / SESSION_ABORTED). */
    fun forfeitActiveFocus() {
        val session = _uiState.value.activeFocus ?: return
        stopTicker()
        val forfeit = session.stake
        _uiState.update { state ->
            val evt = newEvent(
                type = if (forfeit > 0) "STAKE_FORFEITED" else "SESSION_ABORTED",
                title = if (forfeit > 0) "Forfeited (${forfeit}${unit(state)})" else "Session Aborted",
                origin = LedgerOrigin.USER,
                eventType = if (forfeit > 0) LedgerEventType.STAKE else LedgerEventType.GOLD,
                note = "${session.loadoutLabel} · combo reset ${state.comboMultiplier}× → 1.0×",
                deltas = LedgerDeltas(stakeGold = -forfeit),
            )
            state.copy(
                activeFocus = null,
                showForfeitDialog = false,
                showDeskClock = false,
                focusState = FocusState.BROKEN,
                curboxFocusSyncActive = false,
                lastCancelledFocus = session,
                burnedGold = state.burnedGold + forfeit,
                comboStep = 0,
                stakeAttempts = if (forfeit > 0) state.stakeAttempts + 1 else state.stakeAttempts,
                breakGlassCooldownSec = 30,
                ledger = listOf(evt) + state.ledger,
                diagLogs = prependDiag(state.diagLogs, "[FORFEIT] forfeited=${forfeit}${unit(state)} combo_reset=1.0x"),
            )
        }
        startCooldownTicker()
        val post = _uiState.value
        emitSnackbar(
            text = if (forfeit > 0) {
                if (post.themeTone == ThemeTone.ABYSSAL_ARCHIVE) "Forfeited · ${forfeit}s burned to ash" else "Forfeited · ${forfeit}g lost"
            } else {
                "Session aborted"
            },
            actionLabel = "Undo",
            isUndoCancelFocus = true,
        )
    }

    fun endFocusSession() = forfeitActiveFocus()

    fun undoCancelFocus() {
        val cancelled = _uiState.value.lastCancelledFocus ?: return
        _uiState.update { state ->
            val isHigh = cancelled.stake >= 50 || state.highStakesEscrowArmed
            val restoredLedger = state.ledger.dropWhile { it.type == "STAKE_FORFEITED" || it.type == "SESSION_ABORTED" }.ifEmpty { state.ledger }
            state.copy(
                activeFocus = cancelled.copy(paused = false),
                focusState = if (isHigh) FocusState.HIGH_STAKES else FocusState.ACTIVE,
                curboxFocusSyncActive = cancelled.launcherMode == FocusLauncherMode.CURBOX_FOCUS,
                lastCancelledFocus = null,
                burnedGold = (state.burnedGold - cancelled.stake).coerceAtLeast(0),
                ledger = restoredLedger,
            )
        }
        startTicker()
    }

    fun requestCompleteFocus() {
        val current = _uiState.value
        if (current.activeFocus == null) return
        if (current.requireTaskToEndFocus) {
            _uiState.update { it.copy(showTaskGateSheet = true) }
        } else {
            simulateCompleteFocus()
        }
    }

    fun completeFocusFromGate(method: String) {
        _uiState.update { it.copy(showTaskGateSheet = false, showCameraProofSheet = false) }
        simulateCompleteFocus(gateMethod = method)
    }

    // --- Slice 3C: Real CameraX Proof Capture Helpers ---

    val hasCameraPermission: Boolean
        get() = proofCaptureRepository.hasCameraPermission()

    val isCameraHardwareAvailable: Boolean
        get() = proofController.isCameraHardwareAvailable

    fun createProofOutputFile(): File? = proofController.createProofOutputFile()

    suspend fun finalizeCapturedProofFile(file: File): ProofCaptureOutcome =
        proofController.finalizeCapturedProofFile(file)

    suspend fun finalizeCapturedPhotoStrict(file: File): ProofFinalizeResult =
        proofController.finalizeCapturedPhotoStrict(file)

    fun discardProofFile(filePath: String) {
        viewModelScope.launch {
            proofController.deleteProofFile(filePath)
        }
    }

    fun openCameraProofForTask(targetId: String? = null) {
        _uiState.update {
            it.copy(
                cameraProofTargetId = targetId,
                showCameraProofSheet = true,
            )
        }
    }

    fun buildProofTargetOptions(state: HabitatUiState): List<ProofTargetOption> =
        proofController.buildProofTargetOptions(state, unit(state))

    fun submitPhotoProof(result: ProofCaptureResult, targetId: String? = null) {
        val shortHash = result.sha256.take(10)
        val kb = (result.byteSize / 1024L).coerceAtLeast(1L)
        val snapshot = _uiState.value
        val resolvedTargetId = targetId?.takeIf { it.isNotBlank() } ?: snapshot.cameraProofTargetId
        val targetOption = resolvedTargetId?.let { id ->
            buildProofTargetOptions(snapshot).firstOrNull { it.id == id }
        }
        val effectiveTargetId = targetOption?.id ?: resolvedTargetId ?: "general_${result.sha256.take(16)}"
        val effectiveKind = targetOption?.kind ?: "GENERAL"
        val effectiveTitle = targetOption?.title ?: "Photo Proof"
        val stampLabel = if (targetOption != null) {
            "${targetOption.title.take(22)} · $shortHash…"
        } else {
            "SHA-256 $shortHash… (${kb}KB)"
        }

        viewModelScope.launch {
            val newlyClaimed = try {
                withContext(Dispatchers.IO) {
                    tasksDatabase?.recordProofAndClaimOnce(
                        targetId = effectiveTargetId,
                        targetKind = effectiveKind,
                        targetTitle = effectiveTitle,
                        filePath = result.filePath,
                        sha256 = result.sha256,
                        byteSize = result.byteSize,
                    ) ?: (effectiveTargetId !in _uiState.value.verifiedProofTargetIds)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _uiState.update { state ->
                    state.copy(
                        diagLogs = prependDiag(state.diagLogs, "[PROOF] DB error: ${t.message ?: t.javaClass.simpleName}"),
                    )
                }
                false
            }

            _uiState.update { state ->
                val stamp = ProofStamp(
                    id = "ps_${nextEventIndex++}",
                    label = stampLabel,
                    timeLabel = "Just now",
                    verified = true,
                )
                state.copy(
                    proofStamps = (listOf(stamp) + state.proofStamps).take(8),
                    verifiedProofTargetIds = state.verifiedProofTargetIds + effectiveTargetId,
                    cameraProofTargetId = null,
                    diagLogs = prependDiag(
                        state.diagLogs,
                        "[PROOF] target=$effectiveTargetId claimed=$newlyClaimed sha256=${result.sha256.take(12)} bytes=${result.byteSize}",
                    ),
                )
            }

            // Refresh SQLite task list so proof hash & status show immediately
            refreshUnifiedTasks()

            // Patch linked Google Task if applicable
            if (targetOption != null) {
                val linkedTask = _uiState.value.unifiedTasksSnapshot.items.firstOrNull { it.id == targetOption.id }
                if (linkedTask != null && linkedTask.source == TaskItemSource.GOOGLE_TASK && linkedTask.externalId.isNotBlank()) {
                    val token = googleTasksClient?.getCachedToken()
                    if (!token.isNullOrBlank()) {
                        withContext(Dispatchers.IO) {
                            googleTasksClient?.patchTaskStatus(token, linkedTask.listId, linkedTask.externalId, completed = true)
                        }
                    }
                }
            }

            val hasActiveFocus = _uiState.value.activeFocus != null
            when {
                hasActiveFocus -> {
                    completeFocusFromGate("Photo Proof ($shortHash…)")
                }
                !newlyClaimed -> {
                    _uiState.update { it.copy(showCameraProofSheet = false) }
                    emitSnackbar("Already rewarded — proof updated")
                }
                targetOption?.kind == "FROG" && !_uiState.value.frog.completedToday -> {
                    _uiState.update { it.copy(showCameraProofSheet = false) }
                    completeFrog()
                }
                else -> {
                    val goldAward = targetOption?.rewardGold ?: 10
                    val xpAward = targetOption?.rewardXp ?: 20
                    _uiState.update { state ->
                        val (lvl, xp, max) = applyXp(state.level, state.xp + xpAward, state.xpToNextLevel)
                        val evt = newEvent(
                            type = "PROOF_STAMP",
                            title = "Verified: $effectiveTitle",
                            origin = LedgerOrigin.USER,
                            eventType = LedgerEventType.PROOF,
                            note = "SHA-256 $shortHash… (${kb}KB)",
                            deltas = LedgerDeltas(gold = goldAward, xp = xpAward),
                        )
                        state.copy(
                            gold = state.gold + goldAward,
                            level = lvl,
                            xp = xp,
                            xpToNextLevel = max,
                            showCameraProofSheet = false,
                            ledger = listOf(evt) + state.ledger,
                        )
                    }
                    emitSnackbar("Proof verified for $effectiveTitle (+${goldAward}${unit()})")
                }
            }
        }
    }

    fun simulateCompleteFocus(gateMethod: String? = null) {
        val current = _uiState.value
        val session = current.activeFocus ?: return
        stopTicker()

        val reward = ProgressionEconomyController.computeFocusRewards(current, session)
        val minutes = reward.minutes
        val comboMult = reward.comboMult
        val totalGoldEarned = reward.totalGoldEarned
        val stakeReturn = reward.stakeReturn
        val earnedXp = reward.earnedXp
        val debtCleared = reward.debtCleared
        val newLevel = reward.xpResult.level
        val newXp = reward.xpResult.xp
        val newXpMax = reward.xpResult.xpToNextLevel
        val gainedSkillPoints = reward.xpResult.gainedLevels
        val nextTodayMinutes = current.todayFocusMinutes + minutes
        val activeBossEntry = ProgressionEconomyController.currentBossEntry(current.bossSlotIndex)
        val riteWeaknessMatched = reward.riteWeaknessMatched
        val bossDamage = reward.bossDamage
        val updatedBoss = current.weeklyBoss.copy(
            currentHp = reward.bossHpAfter,
            lastHitTimestamp = System.currentTimeMillis(),
        )
        val updatedSeals = reward.updatedSeals
        val newlyBrokenSeals = reward.newlyBrokenSeals
        val nextDefeated = if (updatedBoss.currentHp == 0) current.defeatedBossIds + activeBossEntry.id else current.defeatedBossIds
        val newBounties = current.bounties.map { b ->
            if (b.id == "b_blocks" && !b.claimed) b.copy(progress = (b.progress + 1).coerceAtMost(b.target)) else b
        }

        val evt = newEvent(
            type = "FOCUS_COMPLETE",
            title = "Focus Complete ${minutes}m",
            origin = LedgerOrigin.USER,
            eventType = if (session.stake > 0) LedgerEventType.STAKE else LedgerEventType.GOLD,
            note = buildString {
                append("${session.loadoutLabel} · ${comboMult}×")
                if (current.dailyBoostAvailable) append(" · +15% Boost")
                if (current.challengeModeActive) append(" · Challenge +25%")
                if (riteWeaknessMatched) append(" · Rite +25% DMG")
                if (gateMethod != null) append(" · Gate: $gateMethod")
                if (current.parkedThoughts.isNotEmpty()) append(" · ${current.parkedThoughts.size} parked")
            },
            deltas = LedgerDeltas(minutes = minutes, gold = totalGoldEarned, xp = earnedXp, debtMinutes = -debtCleared, stakeGold = session.stake),
        )
        timeBankStore?.let { store ->
            val earnedBum = com.habitat.companion.feature.lockdown.TimeBankEngine.computeFocusEarnMinutes(
                focusDurationMinutes = minutes,
                rules = store.rules.value,
            )
            if (earnedBum > 0) {
                store.recordCappedEarnEvent(
                    eventId = "focus_${evt.id}",
                    kind = com.habitat.companion.feature.lockdown.TimeBankEventKind.FOCUS_EARNED,
                    category = com.habitat.companion.feature.lockdown.EarnCategory.FOCUS,
                    requestedMinutes = earnedBum,
                    goldDelta = totalGoldEarned,
                    xpDelta = earnedXp,
                    label = "${minutes}m Focus complete",
                    sourceRef = evt.id,
                    timestampMs = System.currentTimeMillis(),
                )
            }
        }
        val extraBossEvents = buildList {
            if (newlyBrokenSeals > 0) {
                add(
                    newEvent(
                        type = "BOSS_SEAL_BROKEN",
                        title = "Seal Broken (${newlyBrokenSeals}×)",
                        origin = LedgerOrigin.USER,
                        eventType = LedgerEventType.BOSS,
                        note = "${updatedBoss.name} · -$bossDamage HP",
                    ),
                )
            }
            if (current.weeklyBoss.currentHp > 0 && updatedBoss.currentHp == 0) {
                add(
                    newEvent(
                        type = "BOSS_SLAIN",
                        title = "${updatedBoss.name} Defeated",
                        origin = LedgerOrigin.USER,
                        eventType = LedgerEventType.BOSS,
                        note = "Weekly reward unlocked",
                    ),
                )
            }
        }

        val stakeWord = if (current.themeTone == ThemeTone.ABYSSAL_ARCHIVE) "Escrow" else "Stake"
        val receipt = SessionReceipt(
            eventId = evt.eventId,
            durationMinutes = minutes,
            loadoutLabel = session.loadoutLabel,
            comboMultiplier = comboMult,
            stakeOutcome = if (session.stake > 0) "WON (+${stakeReturn}${unit(current)})" else "No $stakeWord",
            bossDamage = bossDamage,
            goldDelta = totalGoldEarned,
            xpDelta = earnedXp,
            timestampLabel = "Just now",
            parkedThoughts = current.parkedThoughts,
        )

        _uiState.update { state ->
            val updatedUsage = state.usageMinutes7d.toMutableList()
            if (updatedUsage.isNotEmpty()) updatedUsage[updatedUsage.lastIndex] = updatedUsage.last() + minutes
            val hadMinutesToday = state.heatmapHistory.lastOrNull { it.isToday }?.minutes ?: 0
            val updatedHeatmap = state.heatmapHistory.map { cell ->
                if (cell.isToday) {
                    cell.copy(
                        minutes = cell.minutes + minutes,
                        sprints = cell.sprints + 1,
                        goldEarned = cell.goldEarned + totalGoldEarned,
                    )
                } else cell
            }
            val nextStreak = if (hadMinutesToday == 0) state.streakDays + 1 else state.streakDays
            val nextResonance = state.branchResonance.toMutableMap().apply {
                val resGain = (minutes / 180f).coerceIn(0.05f, 0.25f)
                val targetBranch = when {
                    state.activeRiteId == RiteId.RITE_IGNITION -> "DEPTH"
                    state.activeRiteId == RiteId.RITE_THE_WARD -> "VEIL"
                    state.activeRiteId == RiteId.RITE_BLOOD_OATH -> "REAPER"
                    state.activeRiteId == RiteId.RITE_OF_THE_TRENCH -> "CRAFT"
                    else -> if (session.stake > 0) "REAPER" else "DEPTH"
                }
                put(targetBranch, ((get(targetBranch) ?: 0f) + resGain).coerceIn(0f, 1f))
            }
            state.copy(
                gold = state.gold + totalGoldEarned,
                level = newLevel, xp = newXp, xpToNextLevel = newXpMax,
                skillPoints = state.skillPoints + gainedSkillPoints,
                streakDays = nextStreak,
                comboStep = (state.comboStep + 1).coerceAtMost(3),
                todayFocusMinutes = nextTodayMinutes,
                lifetimeFocusMinutes = state.lifetimeFocusMinutes + minutes,
                stakeWins = if (session.stake > 0) state.stakeWins + 1 else state.stakeWins,
                stakeAttempts = if (session.stake > 0) state.stakeAttempts + 1 else state.stakeAttempts,
                debtMinutes = (state.debtMinutes - debtCleared).coerceAtLeast(0),
                dailyBoostAvailable = false,
                usageMinutes7d = updatedUsage,
                heatmapHistory = updatedHeatmap,
                activeFocus = null,
                showDeskClock = false,
                focusState = FocusState.COMPLETE,
                curboxFocusSyncActive = false,
                lastCancelledFocus = null,
                weeklyBoss = updatedBoss,
                bossSeals = updatedSeals,
                defeatedBossIds = nextDefeated,
                bounties = newBounties,
                branchResonance = nextResonance,
                pendingReceipt = receipt,
                ledger = extraBossEvents + listOf(evt) + state.ledger,
            )
        }
        triggerBurst(
            title = if (session.stake > 0) "$stakeWord Won!" else "Focus Complete!",
            goldDelta = totalGoldEarned,
            xpDelta = earnedXp,
            isGolden = session.stake > 0,
        )
    }

    private fun startTicker() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val session = _uiState.value.activeFocus ?: break
                if (session.paused) break
                if (session.remainingSeconds <= 1) {
                    simulateCompleteFocus()
                    break
                } else {
                    _uiState.update { state ->
                        val active = state.activeFocus ?: return@update state
                        state.copy(activeFocus = active.copy(remainingSeconds = active.remainingSeconds - 1))
                    }
                }
            }
        }
    }

    private fun stopTicker() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun startCooldownTicker() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            while (_uiState.value.breakGlassCooldownSec > 0) {
                delay(1000L)
                _uiState.update { it.copy(breakGlassCooldownSec = (it.breakGlassCooldownSec - 1).coerceAtLeast(0)) }
            }
        }
    }

    // --- RPG Command Deck ---

    fun toggleBossFrog() { _uiState.update { state -> state.copy(frog = state.frog.copy(isBoss = !state.frog.isBoss)) } }

    fun setSampleFrog() {
        frogQueueIndex = (frogQueueIndex + 1) % SampleFrogQueue.size
        _uiState.update { state -> state.copy(frog = FrogQuest(SampleFrogQueue[frogQueueIndex]), frogHpFraction = 1f) }
    }

    /** Assigns an Agenda task or Calendar event directly as today's Frog priority win. */
    fun setFrogTitle(title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        _uiState.update { state ->
            state.copy(frog = FrogQuest(clean), frogHpFraction = 1f)
        }
        emitSnackbar("Set as today's Frog: $clean")
    }

    fun swapFrog() {
        val current = _uiState.value
        val fee = current.frogSwapFee
        if (current.gold < fee) { emitSnackbar("Need ${fee}${unit(current)} to swap Frog"); return }
        frogQueueIndex = (frogQueueIndex + 1) % SampleFrogQueue.size
        val nextTitle = SampleFrogQueue[frogQueueIndex]
        _uiState.update { state ->
            val evt = newEvent("FROG_SWAP", "Swap Frog Task", LedgerOrigin.USER, LedgerEventType.GOLD, "→ $nextTitle", LedgerDeltas(gold = -fee))
            state.copy(gold = state.gold - fee, frog = FrogQuest(nextTitle), frogHpFraction = 1f, ledger = listOf(evt) + state.ledger)
        }
        emitSnackbar("Swapped Frog (-${fee}${unit(current)})")
    }

    fun completeFrog() {
        val current = _uiState.value
        if (current.frog.completedToday || current.frog.title == null) return
        val baseGold = 30 + if (current.frog.isBoss) 15 else 0
        val hasMystery = Random.nextFloat() < 0.25f
        val totalGold = baseGold + (if (current.streakDays % 2 == 1) 15 else 0) + (if (hasMystery) 20 else 0)
        val totalXp = if (current.frog.isBoss) 90 else 60
        val summary = "+${totalGold}${unit(current)} · +${totalXp} XP${if (hasMystery) " · Mystery Loot!" else ""}"
        val (lvl, xp, max) = applyXp(current.level, current.xp + totalXp, current.xpToNextLevel)

        _uiState.update { state ->
            val evt = newEvent("FROG_COMPLETE", "Eat the Frog Complete", LedgerOrigin.USER, LedgerEventType.GOLD, summary, LedgerDeltas(gold = totalGold, xp = totalXp))
            state.copy(
                gold = state.gold + totalGold, level = lvl, xp = xp, xpToNextLevel = max,
                frogHpFraction = 0f, frog = state.frog.copy(completedToday = true, lastRewardSummary = summary),
                bounties = state.bounties.map { if (it.id == "b_frog") it.copy(progress = 1) else it },
                ledger = listOf(evt) + state.ledger,
            )
        }
        triggerBurst(if (hasMystery) "Mystery Loot!" else "Frog Complete!", totalGold, totalXp, isGolden = true)
    }

    fun claimBounty(bountyId: String) {
        val bounty = _uiState.value.bounties.firstOrNull { it.id == bountyId } ?: return
        if (bounty.claimed || bounty.progress < bounty.target) return
        var burstXp = bounty.rewardXp
        _uiState.update { state ->
            val scaledXp = (bounty.rewardXp * state.skillBonuses.xpMult).roundToInt()
            burstXp = scaledXp
            val (lvl, xp, max) = applyXp(state.level, state.xp + scaledXp, state.xpToNextLevel)
            val evt = newEvent("BOUNTY_CLAIM", "Bounty: ${bounty.title}", LedgerOrigin.USER, LedgerEventType.GOLD, deltas = LedgerDeltas(gold = bounty.rewardGold, xp = scaledXp))
            state.copy(
                gold = state.gold + bounty.rewardGold, level = lvl, xp = xp, xpToNextLevel = max,
                bounties = state.bounties.map { if (it.id == bountyId) it.copy(claimed = true) else it },
                ledger = listOf(evt) + state.ledger,
            )
        }
        triggerBurst(bounty.title, bounty.rewardGold, burstXp, isGolden = bounty.isFlagship)
    }

    fun rerollBounties() {
        val cost = 20
        val current = _uiState.value
        val hasScroll = (current.inventory.firstOrNull { it.id == "bounty_reroll" }?.quantity ?: 0) > 0
        if (!hasScroll && current.gold < cost) { emitSnackbar("Need ${cost}${unit(current)} or a Bounty Reroll Scroll"); return }
        bountyRotation = (bountyRotation + 1) % BountyPool.size
        val b1 = BountyPool[bountyRotation]
        val b2 = BountyPool[(bountyRotation + 1) % BountyPool.size]
        _uiState.update { state ->
            val nextInv = if (hasScroll) decrementInventory(state.inventory, "bounty_reroll") else state.inventory
            val evt = newEvent("BOUNTY_REROLL", "Bounty Reroll", LedgerOrigin.USER, LedgerEventType.SHOP, if (hasScroll) "Used Scroll" else "-${cost}${unit(state)}", LedgerDeltas(gold = if (hasScroll) 0 else -cost))
            state.copy(
                gold = if (hasScroll) state.gold else state.gold - cost,
                inventory = nextInv,
                bounties = listOfNotNull(state.bounties.firstOrNull(), b1, b2),
                ledger = listOf(evt) + state.ledger,
            )
        }
        emitSnackbar(if (_uiState.value.themeTone == ThemeTone.ABYSSAL_ARCHIVE) "Rotating contracts refreshed" else "Rotating quests refreshed")
    }

    fun claimBossChest() {
        val current = _uiState.value
        val boss = current.weeklyBoss
        if (!boss.defeated || boss.chestClaimed) return
        _uiState.update { state ->
            val entry = BossCatalog.byIndex(state.bossSlotIndex)
            val xpDrop = (boss.maxHp * 0.22f).roundToInt().coerceAtLeast(100)
            val evt = newEvent(
                "BOSS_CHEST",
                "Challenge Victory: ${if (state.themeTone == ThemeTone.ABYSSAL_ARCHIVE) entry.abyssalTitle else entry.standardTitle}",
                LedgerOrigin.USER,
                LedgerEventType.GOLD,
                deltas = LedgerDeltas(gold = boss.bonusChestGold, xp = xpDrop),
            )
            val (lvl, xp, max) = applyXp(state.level, state.xp + xpDrop, state.xpToNextLevel)
            val gainedPt = (lvl - state.level).coerceAtLeast(0)
            state.copy(
                gold = state.gold + boss.bonusChestGold,
                level = lvl,
                xp = xp,
                xpToNextLevel = max,
                skillPoints = state.skillPoints + gainedPt + boss.relicPointsDrop,
                defeatedBossIds = state.defeatedBossIds + entry.id,
                weeklyBoss = state.weeklyBoss.copy(chestClaimed = true),
                ledger = listOf(evt) + state.ledger,
            )
        }
        timeBankStore?.let { store ->
            val bonusMin = store.rules.value.bossDefeatMinutes
            if (bonusMin > 0) {
                val entry = BossCatalog.byIndex(current.bossSlotIndex)
                store.recordEvent(
                    com.habitat.companion.feature.lockdown.TimeBankEntry(
                        eventId = "boss_${entry.id}_${System.currentTimeMillis() / 86_400_000L}",
                        kind = com.habitat.companion.feature.lockdown.TimeBankEventKind.BOSS_DEFEATED,
                        deltaMinutes = bonusMin,
                        goldDelta = boss.bonusChestGold,
                        xpDelta = (boss.maxHp * 0.22f).roundToInt().coerceAtLeast(100),
                        label = "Defeated ${boss.name}",
                        sourceRef = entry.id,
                        timestampMs = System.currentTimeMillis(),
                    ),
                )
            }
        }
        triggerBurst(
            title = if (current.themeTone == ThemeTone.ABYSSAL_ARCHIVE) "Leviathan Banished!" else "Challenge Cleared!",
            goldDelta = boss.bonusChestGold,
            xpDelta = (boss.maxHp * 0.22f).roundToInt().coerceAtLeast(100),
            isGolden = true,
        )
    }

    // --- Bum Time & AnkiDroid Lockdown Actions ---

    fun spendBumTime(minutes: Int, usePiggyBank: Boolean = false): Boolean {
        val store = timeBankStore ?: return false
        val origin = localDeviceIdProvider().ifBlank { "local" }
        val window = store.spendAndStartBumWindow(
            minutes = minutes,
            originDeviceId = origin,
            usePiggyBank = usePiggyBank,
        )
        if (window == null) {
            val msg = if (usePiggyBank) {
                "Weekend Piggy Bank requires an active weekend day and >= ${minutes}m saved."
            } else {
                "Not enough Today Bum Time banked (need ${minutes}m)."
            }
            emitSnackbar(msg)
            return false
        }
        val sourceName = if (usePiggyBank) "Weekend Piggy Bank" else "Bum Time"
        val evt = newEvent(
            type = "BUM_TIME_START",
            title = "Unlocked ${minutes}m $sourceName",
            origin = LedgerOrigin.USER,
            eventType = LedgerEventType.SHOP,
            deltas = LedgerDeltas(minutes = -minutes),
        )
        _uiState.update { state -> state.copy(ledger = listOf(evt) + state.ledger) }
        emitSnackbar("Unlocked ${minutes}m $sourceName. Auto re-locks when timer hits 0:00.")
        return true
    }

    fun reLockEarly(): Int {
        val store = timeBankStore ?: return 0
        val refunded = store.endBumWindowEarly()
        val msg = if (refunded > 0) {
            "Re-locked early · +${refunded}m refunded to Bum Time."
        } else {
            "Re-locked early."
        }
        emitSnackbar(msg)
        return refunded
    }

    /** Triggers the cooldown-gated 5m Emergency Override with immutable audit entry & penalty. */
    fun triggerEmergencyOverride(): Boolean {
        val store = timeBankStore ?: return false
        val now = System.currentTimeMillis()
        val rules = store.rules.value
        val cooldownMs = com.habitat.companion.feature.lockdown.TimeBankEngine
            .computeEmergencyOverrideCooldownRemainingMs(store.lastEmergencyOverrideAtMs.value, now, rules)
        if (cooldownMs > 0L) {
            val minsLeft = ((cooldownMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            emitSnackbar("Emergency Override cooling down (${minsLeft}m left).")
            return false
        }
        val origin = localDeviceIdProvider().ifBlank { "local" }
        val window = store.startEmergencyOverride(nowMs = now, originDeviceId = origin) ?: return false
        val goldPenalty = rules.emergencyOverridePenaltyGold.coerceAtLeast(0)
        val evt = newEvent(
            type = "EMERGENCY_OVERRIDE",
            title = "Emergency Override (${window.grantedMinutes}m)",
            origin = LedgerOrigin.USER,
            eventType = LedgerEventType.SHOP,
            note = "Penalty: -${rules.emergencyOverridePenaltyMinutes}m" +
                if (goldPenalty > 0) ", -${goldPenalty}${unit()}" else "",
            deltas = LedgerDeltas(gold = -goldPenalty, minutes = -rules.emergencyOverridePenaltyMinutes),
        )
        _uiState.update { state ->
            state.copy(
                gold = (state.gold - goldPenalty).coerceAtLeast(0),
                ledger = listOf(evt) + state.ledger,
            )
        }
        emitSnackbar("Emergency Override active (${window.grantedMinutes}m). Auto re-locks at 0:00.")
        return true
    }

    /** Updates an item inside the persistent Curbox Essentials Allowlist checklist. */
    fun toggleEssentialAllowlistItem(itemId: String, enabled: Boolean) {
        timeBankStore?.toggleEssentialItem(itemId, enabled)
    }

    fun exchangeGoldForBumTime(minutes: Int): Boolean {
        val store = timeBankStore ?: return false
        val current = _uiState.value
        val cost = com.habitat.companion.feature.lockdown.TimeBankEngine.computeGoldBumCost(
            minutes = minutes,
            fatigueMultiplier = current.escalationMultiplierFor(PassType.HOUR),
            rules = store.rules.value,
        )
        if (current.gold < cost) {
            emitSnackbar("Need $cost${unit()} to exchange for ${minutes}m Bum Time.")
            return false
        }
        val now = System.currentTimeMillis()
        val entry = com.habitat.companion.feature.lockdown.TimeBankEntry(
            eventId = "gold_bum_${now}_$minutes",
            kind = com.habitat.companion.feature.lockdown.TimeBankEventKind.SHOP_PURCHASED,
            deltaMinutes = minutes,
            goldDelta = -cost,
            label = "Exchanged $cost${unit()} for ${minutes}m",
            timestampMs = now,
        )
        store.recordEvent(entry)
        val evt = newEvent(
            type = "GOLD_TO_BUM",
            title = "Bought ${minutes}m Bum Time",
            origin = LedgerOrigin.USER,
            eventType = LedgerEventType.SHOP,
            deltas = LedgerDeltas(gold = -cost, minutes = minutes),
        )
        _uiState.update { state ->
            state.copy(
                gold = (state.gold - cost).coerceAtLeast(0),
                ledger = listOf(evt) + state.ledger,
            )
        }
        emitSnackbar("Added +${minutes}m Bum Time for $cost${unit()}.")
        return true
    }

    fun refreshAnki() {
        val repo = ankiRepository ?: return
        viewModelScope.launch { repo.refresh() }
    }

    fun verifyAnkiAndClaim(onResult: ((com.habitat.companion.feature.anki.AnkiVerificationSnapshot) -> Unit)? = null) {
        val repo = ankiRepository ?: return
        viewModelScope.launch {
            val snap = repo.verifyAndSnapshot()
            if (snap.verified) {
                val store = timeBankStore
                val appended = store?.recordEvent(
                    com.habitat.companion.feature.lockdown.TimeBankEntry(
                        eventId = snap.eventId,
                        kind = com.habitat.companion.feature.lockdown.TimeBankEventKind.ANKI_EARNED,
                        deltaMinutes = snap.earnedBumMinutes,
                        goldDelta = snap.earnedGold,
                        xpDelta = snap.earnedXp,
                        label = "Anki verified: ${snap.trackedDeckNames.take(2).joinToString(", ")}",
                        sourceRef = snap.logicalDayKey,
                        timestampMs = snap.timestampMs,
                    ),
                ) ?: false
                if (appended) {
                    _uiState.update { state ->
                        val (lvl, xp, max) = applyXp(state.level, state.xp + snap.earnedXp, state.xpToNextLevel)
                        val evt = newEvent(
                            type = "ANKI_VERIFIED",
                            title = "AnkiDroid Verified",
                            origin = LedgerOrigin.USER,
                            eventType = LedgerEventType.GOLD,
                            note = snap.reason,
                            deltas = LedgerDeltas(gold = snap.earnedGold, xp = snap.earnedXp, minutes = snap.earnedBumMinutes),
                        )
                        state.copy(
                            gold = state.gold + snap.earnedGold,
                            level = lvl,
                            xp = xp,
                            xpToNextLevel = max,
                            skillPoints = state.skillPoints + (lvl - state.level).coerceAtLeast(0),
                            ledger = listOf(evt) + state.ledger,
                        )
                    }
                    emitSnackbar("Anki verified! +${snap.earnedBumMinutes}m Bum Time · +${snap.earnedGold}${unit()}")
                } else {
                    emitSnackbar("Anki verified — today's reward was already claimed.")
                }
            } else {
                emitSnackbar(snap.reason)
            }
            onResult?.invoke(snap)
        }
    }

    /**
     * Runs read-only two-stage AnkiDroid verification claiming Stage 1 (`anki_daily_<date>`, +15m)
     * and Stage 2 (`anki_clear_<date>`, +10m extra) independently through the ANKI daily cap.
     */
    fun verifyAnkiTwoStageAndClaim(
        onResult: ((com.habitat.companion.feature.anki.AnkiTwoStageSnapshot) -> Unit)? = null,
    ) {
        val repo = ankiRepository ?: return
        val store = timeBankStore ?: return
        viewModelScope.launch {
            val snap = repo.verifyTwoStage()
            var totalMinted = 0
            var totalGold = 0
            var totalXp = 0
            var anyCapped = false
            listOf(snap.stage1, snap.stage2).forEach { stage ->
                if (!stage.met) return@forEach
                val (appended, minted, capped) = store.recordCappedEarnEvent(
                    eventId = stage.eventId,
                    kind = com.habitat.companion.feature.lockdown.TimeBankEventKind.ANKI_EARNED,
                    category = com.habitat.companion.feature.lockdown.EarnCategory.ANKI,
                    requestedMinutes = stage.rewardMinutes,
                    goldDelta = snap.goldPerStage,
                    xpDelta = snap.xpPerStage,
                    label = "${stage.title}: ${snap.trackedDeckNames.take(2).joinToString(", ")}",
                    sourceRef = snap.logicalDayKey,
                    timestampMs = snap.timestampMs,
                )
                if (appended) {
                    totalMinted += minted
                    totalGold += snap.goldPerStage
                    totalXp += snap.xpPerStage
                    if (capped) anyCapped = true
                }
            }
            if (totalGold > 0 || totalXp > 0 || totalMinted > 0) {
                _uiState.update { state ->
                    val (lvl, xp, max) = applyXp(state.level, state.xp + totalXp, state.xpToNextLevel)
                    val evt = newEvent(
                        type = "ANKI_TWO_STAGE",
                        title = "AnkiDroid Two-Stage Verified",
                        origin = LedgerOrigin.USER,
                        eventType = LedgerEventType.GOLD,
                        note = "S1=${snap.stage1.met} S2=${snap.stage2.met} (+${totalMinted}m)",
                        deltas = LedgerDeltas(gold = totalGold, xp = totalXp, minutes = totalMinted),
                    )
                    state.copy(
                        gold = state.gold + totalGold,
                        level = lvl,
                        xp = xp,
                        xpToNextLevel = max,
                        skillPoints = state.skillPoints + (lvl - state.level).coerceAtLeast(0),
                        ledger = listOf(evt) + state.ledger,
                    )
                }
                val capNote = if (anyCapped) " (daily cap applied)" else ""
                emitSnackbar("Anki claimed +${totalMinted}m · +$totalGold${unit()}$capNote")
            } else if (snap.stage1.met || snap.stage2.met) {
                emitSnackbar("Reached Anki stages were already claimed for ${snap.logicalDayKey}.")
            } else {
                emitSnackbar(snap.stage1.reason)
            }
            onResult?.invoke(snap)
        }
    }

    /**
     * Batch-commits reviewed Gemini Schedule Import rows as persisted `[CAT:...]`-tagged tasks
     * (and optional CalendarContract writes when [writeToCalendar] is true and permitted).
     */
    fun commitImportedSchedule(
        items: List<com.habitat.companion.feature.tasks.ImportedScheduleItem>,
        writeToCalendar: Boolean,
    ) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            var added = 0
            val snap = _uiState.value.calendarSnapshot
            val writableChannel = if (writeToCalendar && agendaController.hasCalendarWritePermission()) {
                snap.channels.firstOrNull { it.stableKey == snap.defaultWriteCalendarKey && it.isWritable }
                    ?: snap.channels.firstOrNull { it.enabled && it.isWritable }
            } else {
                null
            }
            for (item in items) {
                val parsedDate = runCatching { java.time.LocalDate.parse(item.date) }.getOrNull()
                val role = when (item.category) {
                    com.habitat.companion.feature.tasks.ScheduleImportCategory.STUDY ->
                        com.habitat.companion.feature.tasks.CalendarRole.DEEP_STUDY
                    else -> com.habitat.companion.feature.tasks.CalendarRole.MANDATORY_CLASS
                }
                agendaController.createLocalOrRemoteTask(
                    title = item.title.trim(),
                    notes = com.habitat.companion.feature.tasks.ScheduleImportEngine.tagNotesWithCategory(
                        item.notes,
                        item.category,
                    ),
                    dueLabel = item.date,
                    dueMs = null,
                    dueDate = parsedDate,
                    localTimeOfDay = item.startTime,
                    durationMinutes = item.durationMinutes,
                    role = role,
                    proofRequired = false,
                    includedInHabitat = true,
                    pushToGoogle = false,
                    targetListId = null,
                    targetListTitle = null,
                    showOnCalendar = writeToCalendar && writableChannel != null && parsedDate != null,
                    targetCalendar = writableChannel,
                    writeCalendarEnabled = writeToCalendar && writableChannel != null,
                )
                added++
            }
            refreshUnifiedTasks()
            emitSnackbar("Imported $added schedule item(s) with Category Cap tags.")
        }
    }

    fun toggleRecoveryMode() {
        _uiState.update { state ->
            val next = !state.recoveryModeActive
            val evt = newEvent("RECOVERY_TOGGLE", if (next) "Recovery Mode On" else "Recovery Mode Off", LedgerOrigin.USER, LedgerEventType.CURBOX)
            state.copy(recoveryModeActive = next, ledger = listOf(evt) + state.ledger)
        }
    }

    // --- Shop Consumables & Upgrades ---

    fun buyStreakFreeze() = purchaseConsumable("streak_freeze", "Streak Freeze", 60)
    fun buyBountyRerollScroll() = purchaseConsumable("bounty_reroll", "Bounty Reroll", 35)

    private fun purchaseConsumable(id: String, label: String, cost: Int) {
        if (cost <= 0) return
        if (!passPurchaseMutex.tryLock()) return
        try {
            val current = _uiState.value
            if (current.gold < cost) { emitSnackbar("Need ${cost}${unit(current)} for $label"); return }
            var purchased = false
            _uiState.update { state ->
                if (state.gold < cost) return@update state
                purchased = true
                val evt = newEvent("SHOP_BUY", label, LedgerOrigin.USER, LedgerEventType.SHOP, deltas = LedgerDeltas(gold = -cost))
                state.copy(gold = state.gold - cost, inventory = incrementInventory(state.inventory, id, label), ledger = listOf(evt) + state.ledger)
            }
            if (purchased) {
                emitSnackbar("Purchased $label (-${cost}${unit(current)})")
            }
        } finally {
            passPurchaseMutex.unlock()
        }
    }

    fun buyHpPotion() {
        val cost = 30
        if (!passPurchaseMutex.tryLock()) return
        try {
            val current = _uiState.value
            if (current.hp >= current.maxHp) { emitSnackbar("HP is already full"); return }
            if (current.gold < cost) { emitSnackbar("Need ${cost}${unit(current)} for HP Potion"); return }
            var restored = 0
            _uiState.update { state ->
                if (state.gold < cost || state.hp >= state.maxHp) return@update state
                restored = (state.maxHp - state.hp).coerceAtMost(50)
                val evt = newEvent("HP_POTION", "HP Potion", LedgerOrigin.USER, LedgerEventType.SHOP, deltas = LedgerDeltas(gold = -cost, hp = restored))
                state.copy(gold = state.gold - cost, hp = (state.hp + restored).coerceAtMost(state.maxHp), ledger = listOf(evt) + state.ledger)
            }
            if (restored > 0) {
                emitSnackbar("Restored +${restored} HP (-${cost}${unit(current)})")
            }
        } finally {
            passPurchaseMutex.unlock()
        }
    }

    fun buyCoinBoost(multiplier: Double, cost: Int) {
        if (cost <= 0) return
        if (!passPurchaseMutex.tryLock()) return
        try {
            val current = _uiState.value
            val curName = currencyName(current)
            if (current.activeBoost != null) { emitSnackbar("A $curName Elixir is already active"); return }
            if (current.gold < cost) { emitSnackbar("Need ${cost}${unit(current)} for Elixir"); return }
            var activated = false
            _uiState.update { state ->
                if (state.activeBoost != null || state.gold < cost) return@update state
                activated = true
                val evt = newEvent("COIN_BOOST", "${if (multiplier == 2.0) "2.0×" else "1.5×"} $curName Elixir (2h)", LedgerOrigin.USER, LedgerEventType.SHOP, deltas = LedgerDeltas(gold = -cost))
                state.copy(gold = state.gold - cost, activeBoost = CoinBoost(multiplier, 120), ledger = listOf(evt) + state.ledger)
            }
            if (activated) {
                emitSnackbar("Activated $curName Elixir!")
            }
        } finally {
            passPurchaseMutex.unlock()
        }
    }

    fun buyPermanentUpgrade(upgradeId: String) {
        if (!passPurchaseMutex.tryLock()) return
        try {
            val current = _uiState.value
            val upgrade = current.permanentUpgrades.firstOrNull { it.id == upgradeId } ?: return
            if (upgrade.maxed) { emitSnackbar("${upgrade.title} is maxed"); return }
            val cost = upgrade.nextCost
            if (cost <= 0 || current.gold < cost) { emitSnackbar("Need ${cost}${unit(current)} for ${upgrade.title}"); return }
            var upgraded = false
            _uiState.update { state ->
                val latest = state.permanentUpgrades.firstOrNull { it.id == upgradeId } ?: return@update state
                val latestCost = latest.nextCost
                if (latest.maxed || latestCost <= 0 || state.gold < latestCost) return@update state
                upgraded = true
                val evt = newEvent("UPGRADE_BUY", "${latest.title} Lv.${latest.level + 1}", LedgerOrigin.USER, LedgerEventType.SHOP, deltas = LedgerDeltas(gold = -latestCost))
                state.copy(
                    gold = state.gold - latestCost,
                    permanentUpgrades = state.permanentUpgrades.map { if (it.id == upgradeId) it.copy(level = it.level + 1) else it },
                    ledger = listOf(evt) + state.ledger,
                )
            }
            if (upgraded) {
                emitSnackbar("Upgraded ${upgrade.title}")
            }
        } finally {
            passPurchaseMutex.unlock()
        }
    }

    fun confirmPassPurchase(type: PassType, selectedTargetIds: Set<String>, stopFocus: Boolean, reason: String) {
        if (!passPurchaseMutex.tryLock()) return
        try {
            val current = _uiState.value
            if (current.isPassPurchaseInFlight) return
            val effectiveStopFocus = stopFocus && current.activeFocus != null
            if (selectedTargetIds.isEmpty() && !effectiveStopFocus) {
                emitSnackbar("Select at least one target or enable Stop Focus")
                return
            }
            val cost = current.effectiveCostFor(type)
            if (cost <= 0 || current.gold < cost) {
                emitSnackbar("Insufficient ${currencyName(current)} (${current.gold}${unit(current)} / ${cost}${unit(current)})")
                return
            }
            if (type == PassType.DAY && !current.dayPassCrossCheck.allowed) {
                emitSnackbar(current.dayPassCrossCheck.headline)
                return
            }
            var committedCost = 0
            var untilLabel = if (type == PassType.DAY) current.resetHourLabel else "05:35"
            _uiState.update { state ->
                val recheckedCost = state.effectiveCostFor(type)
                if (recheckedCost <= 0 || state.gold < recheckedCost) return@update state
                if (type == PassType.DAY && !state.dayPassCrossCheck.allowed) return@update state
                committedCost = recheckedCost
                val updatedTargets = state.targets.map { target ->
                    if (target.id in selectedTargetIds && target.status != TargetStatus.OFF) {
                        target.copy(status = TargetStatus.PAUSED, pausedByPass = type, heldByPasses = target.heldByPasses + type, pausedUntilLabel = untilLabel)
                    } else target
                }
                val pausedCount = updatedTargets.count { it.status == TargetStatus.PAUSED }
                val updatedPasses = if (type == PassType.DAY) listOf(ActivePass(PassType.DAY, pausedCount, untilLabel))
                else state.activePasses.filterNot { it.type == PassType.HOUR } + ActivePass(PassType.HOUR, pausedCount, untilLabel)

                val evt = newEvent(
                    if (type == PassType.DAY) "DAY_PASS" else "HOUR_PASS",
                    type.label,
                    LedgerOrigin.USER,
                    LedgerEventType.SHOP,
                    reason.trim().ifBlank { "Paused ${selectedTargetIds.size} targets" },
                    LedgerDeltas(gold = -recheckedCost),
                )
                state.copy(
                    gold = state.gold - recheckedCost,
                    activeFocus = if (effectiveStopFocus) null else state.activeFocus,
                    focusState = if (effectiveStopFocus) FocusState.IDLE else state.focusState,
                    curboxFocusSyncActive = if (effectiveStopFocus) false else state.curboxFocusSyncActive,
                    dayPassUsesToday = if (type == PassType.DAY) state.dayPassUsesToday + 1 else state.dayPassUsesToday,
                    hourPassUsesToday = if (type == PassType.HOUR) state.hourPassUsesToday + 1 else state.hourPassUsesToday,
                    targets = updatedTargets,
                    activePasses = updatedPasses,
                    pendingPassSheet = null,
                    isPassPurchaseInFlight = false,
                    ledger = listOf(evt) + state.ledger,
                )
            }
            if (committedCost > 0) {
                if (effectiveStopFocus) stopTicker()
                emitSnackbar("${type.label} active until $untilLabel (-${committedCost}${unit(current)})")
            }
        } finally {
            passPurchaseMutex.unlock()
        }
    }

    // --- Plugins & Proof Gates ---

    fun togglePlugin(key: String, value: Boolean) {
        _uiState.update { state ->
            val p = state.plugins
            val next = when (key) {
                "focus_rewards" -> p.copy(focusRewards = value)
                "eat_the_frog" -> p.copy(eatTheFrog = value)
                "pass_escalation" -> p.copy(passEscalation = value)
                "focus_stakes" -> p.copy(focusStakes = value)
                "dev_sandbox" -> p.copy(developerSandbox = value)
                "photo_proof" -> p.copy(photoProofGate = value)
                "movement_bounty" -> p.copy(movementBounty = value)
                else -> p
            }
            state.copy(plugins = next)
        }
    }

    fun addProofStamp(label: String = "Desk Verify") {
        _uiState.update { state ->
            val stamp = ProofStamp("ps_${nextEventIndex++}", label, "Just now", true)
            val evt = newEvent("PROOF_STAMP", "Photo Proof: $label", LedgerOrigin.USER, LedgerEventType.PROOF, deltas = LedgerDeltas(gold = 10, xp = 20))
            val (lvl, xp, max) = applyXp(state.level, state.xp + 20, state.xpToNextLevel)
            state.copy(gold = state.gold + 10, level = lvl, xp = xp, xpToNextLevel = max, proofStamps = (listOf(stamp) + state.proofStamps).take(8), ledger = listOf(evt) + state.ledger)
        }
        emitSnackbar("Proof stamp verified (+10${unit()})")
    }

    fun addMcqCount(delta: Int = 10) { _uiState.update { it.copy(mcqCount = (it.mcqCount + delta).coerceAtLeast(0)) } }
    fun addAnkiCardsCount(delta: Int = 25) { _uiState.update { it.copy(ankiCardsCount = (it.ankiCardsCount + delta).coerceAtLeast(0)) } }

    fun claimPendingBounty() {
        val bounty = _uiState.value.pendingBountyGold
        if (bounty <= 0) return
        _uiState.update { state ->
            val evt = newEvent("STUDY_BOUNTY", "Study-Deck Bounty", LedgerOrigin.USER, LedgerEventType.GOLD, "${state.mcqCount} MCQs · ${state.ankiCardsCount} cards", LedgerDeltas(gold = bounty, xp = bounty * 2))
            val (lvl, xp, max) = applyXp(state.level, state.xp + bounty * 2, state.xpToNextLevel)
            state.copy(gold = state.gold + bounty, level = lvl, xp = xp, xpToNextLevel = max, mcqCount = 0, ankiCardsCount = 0, ledger = listOf(evt) + state.ledger)
        }
        triggerBurst("Study Bounty!", bounty, bounty * 2, isGolden = true)
    }

    fun claimMovementBounty() {
        if (_uiState.value.movementBountyClaimed) return
        _uiState.update { state ->
            val evt = newEvent("MOVEMENT_BOUNTY", "Movement Reset Bounty", LedgerOrigin.USER, LedgerEventType.GOLD, "${state.movementSteps} steps", LedgerDeltas(gold = 25, xp = 40))
            val (lvl, xp, max) = applyXp(state.level, state.xp + 40, state.xpToNextLevel)
            state.copy(gold = state.gold + 25, level = lvl, xp = xp, xpToNextLevel = max, movementBountyClaimed = true, ledger = listOf(evt) + state.ledger)
        }
        emitSnackbar("Movement reset claimed (+25${unit()})")
    }

    fun toggleScheduleBlock(id: String) {
        _uiState.update { state -> state.copy(schedules = state.schedules.map { if (it.id == id) it.copy(enabled = !it.enabled) else it }) }
    }

    fun toggleCalendarAutoFocus(enabled: Boolean) { _uiState.update { it.copy(calendarAutoFocusEnabled = enabled) } }
    fun selectUsageDay(index: Int) {
        _uiState.update { state ->
            if (state.usageMinutes7d.isEmpty()) state
            else state.copy(selectedUsageDay = index.coerceIn(0, state.usageMinutes7d.lastIndex))
        }
    }

    // --- Curbox Control Room & Sync ---

    fun setActiveCurboxProfile(profile: CurboxProfile) {
        val msg = curboxBridge.setProfile(profile)
        _uiState.update { state ->
            val evt = newEvent("CURBOX_PROFILE", "Profile → ${profile.label}", LedgerOrigin.USER, LedgerEventType.CURBOX, msg)
            state.copy(activeCurboxProfile = profile, ledger = listOf(evt) + state.ledger)
        }
        emitSnackbar(msg)
    }

    fun triggerBreakGlass() {
        if (_uiState.value.breakGlassCooldownSec > 0) return
        val msg = curboxBridge.triggerBreakGlass()
        _uiState.update { state ->
            val evt = newEvent("BREAK_GLASS", "Break-Glass Override Requested", LedgerOrigin.USER, LedgerEventType.CURBOX, msg)
            state.copy(breakGlassCooldownSec = 30, ledger = listOf(evt) + state.ledger)
        }
        startCooldownTicker()
        emitSnackbar(msg)
    }

    fun setLedgerFilter(type: LedgerEventType?) { _uiState.update { it.copy(ledgerFilter = type) } }

    fun setSyncTransportMode(mode: SyncTransportMode) {
        _uiState.update { state ->
            state.copy(syncTransportMode = mode, syncUiState = SyncUiState.READY)
        }
    }

    fun simulateIncomingTabletEvent(): Int {
        val seq = tabletSimIndex++
        val externalId = "hp10-sim-$seq"
        if (_uiState.value.ledger.any { it.eventId == externalId }) return 0
        val goldGain = 25 + (seq % 3) * 10
        val xpGain = 50
        _uiState.update { state ->
            val evt = LedgerEvent(
                id = "evt_%03d".format(nextEventIndex++),
                eventId = externalId, deviceId = "honorpad10",
                lamportSeq = maxOf(nextLamport++, state.ledger.maxOfOrNull { it.lamportSeq }?.plus(1L) ?: 1L),
                timestampLabel = "Just now · Tab", timestampMs = System.currentTimeMillis(),
                type = "TABLET_ANKI_SYNC", title = "Honor Pad 10 · Anki Batch",
                origin = LedgerOrigin.SYSTEM, eventType = LedgerEventType.SYNC,
                note = "Deduplicated peer delta ($externalId)",
                deltas = LedgerDeltas(gold = goldGain, xp = xpGain),
                goldDelta = goldGain, payloadSummary = "Peer event from Honor Pad 10 PaperMatte",
                syncStatus = SyncStatus.SYNCED,
            )
            val (lvl, xp, max) = applyXp(state.level, state.xp + xpGain, state.xpToNextLevel)
            state.copy(gold = state.gold + goldGain, level = lvl, xp = xp, xpToNextLevel = max, lastSyncedLabel = "Just now", syncUiState = SyncUiState.READY, ledger = listOf(evt) + state.ledger)
        }
        emitSnackbar("Merged Honor Pad 10 event (+${goldGain}${unit()})")
        return goldGain
    }

    fun refreshLedgerChecksum() {
        if (!ledgerSyncRepository.isConfigured) return
        viewModelScope.launch {
            val digest = withContext(Dispatchers.IO) {
                runCatching { ledgerSyncRepository.computeLedgerChecksum() }.getOrDefault("")
            }
            if (digest.isNotEmpty()) {
                _ledgerSha256.value = digest
            }
        }
    }

    fun exportLedgerToUri(uri: Uri) {
        viewModelScope.launch {
            _syncFileFeedback.value = SyncFileFeedback(
                message = "Exporting .jsonl ledger…",
                isBusy = true,
            )
            when (val result = ledgerSyncRepository.exportToUri(uri)) {
                is LedgerExportResult.Success -> {
                    _ledgerSha256.value = result.sha256
                    val shortHash = result.sha256.take(12)
                    val msg = "Exported ${result.eventCount} event(s) · SHA-256 $shortHash…"
                    _syncFileFeedback.value = SyncFileFeedback(
                        message = msg,
                        isError = false,
                        checksum = result.sha256,
                    )
                    _uiState.update { state ->
                        state.copy(
                            lastSyncedLabel = "Exported",
                            syncUiState = SyncUiState.READY,
                            diagLogs = prependDiag(state.diagLogs, "[SYNC] export count=${result.eventCount} sha256=$shortHash"),
                        )
                    }
                    emitSnackbar(msg)
                }
                is LedgerExportResult.Failure -> {
                    _syncFileFeedback.value = SyncFileFeedback(
                        message = "Export failed: ${result.message}",
                        isError = true,
                    )
                    _uiState.update { state ->
                        state.copy(diagLogs = prependDiag(state.diagLogs, "[SYNC] export FAILED: ${result.message}"))
                    }
                    emitSnackbar("Export failed: ${result.message}")
                }
            }
        }
    }

    fun importLedgerFromUri(uri: Uri) {
        viewModelScope.launch {
            _syncFileFeedback.value = SyncFileFeedback(
                message = "Verifying & importing .jsonl ledger…",
                isBusy = true,
            )
            when (val result = ledgerSyncRepository.importFromUri(uri)) {
                is LedgerImportResult.Success -> {
                    val liveHash = withContext(Dispatchers.IO) {
                        runCatching { ledgerSyncRepository.computeLedgerChecksum() }.getOrDefault(result.sha256)
                    }
                    _ledgerSha256.value = liveHash
                    val verificationLabel = if (result.checksumVerified) "SHA-256 verified" else "no header checksum"
                    val msg = "Imported ${result.insertedCount} new · ${result.duplicateCount} duplicate(s) skipped · $verificationLabel"
                    _syncFileFeedback.value = SyncFileFeedback(
                        message = msg,
                        isError = false,
                        checksum = result.sha256,
                    )
                    _uiState.update { state ->
                        state.copy(
                            lastSyncedLabel = "Imported",
                            syncUiState = SyncUiState.READY,
                            diagLogs = prependDiag(
                                state.diagLogs,
                                "[SYNC] import +${result.insertedCount} dup=${result.duplicateCount} verified=${result.checksumVerified}",
                            ),
                        )
                    }
                    emitSnackbar(msg)
                }
                is LedgerImportResult.Failure -> {
                    _syncFileFeedback.value = SyncFileFeedback(
                        message = "Import rejected: ${result.message}",
                        isError = true,
                    )
                    _uiState.update { state ->
                        state.copy(diagLogs = prependDiag(state.diagLogs, "[SYNC] import REJECTED: ${result.message}"))
                    }
                    emitSnackbar("Import rejected: ${result.message}")
                }
            }
        }
    }

    fun exportLedgerStub() {
        val msg = ledgerSyncRepository.exportJsonlStub(_ledgerSha256.value.ifEmpty { _uiState.value.ledgerChecksumShort })
        emitSnackbar(msg)
    }

    // --- Sandbox Helpers ---

    fun sandboxSeedDemoSignals() {
        _uiState.update { state ->
            val evt = newEvent("SANDBOX_SEED_SIGNALS", "Sandbox: Seed Pass + Boost + Debt", LedgerOrigin.SANDBOX, LedgerEventType.SHOP, deltas = LedgerDeltas(debtMinutes = 15))
            state.copy(debtMinutes = 15, activeBoost = CoinBoost(1.5, 102), activePasses = listOf(ActivePass(PassType.HOUR, 4, "09:30")), hourPassUsesToday = state.hourPassUsesToday.coerceAtLeast(1), ledger = listOf(evt) + state.ledger)
        }
        emitSnackbar("Sandbox: Seeded signals")
    }

    fun sandboxAddGold(amount: Int) {
        _uiState.update { state ->
            val evt = newEvent("SANDBOX_GOLD", "Sandbox: +${amount}${unit(state)}", LedgerOrigin.SANDBOX, LedgerEventType.GOLD, deltas = LedgerDeltas(gold = amount))
            state.copy(gold = state.gold + amount, ledger = listOf(evt) + state.ledger)
        }
        emitSnackbar("Sandbox: +${amount}${unit()}")
    }

    fun sandboxSetGoldZero() { _uiState.update { it.copy(gold = 0, selectedStake = 0) } }
    fun sandboxAdd25mFocus() { _uiState.update { it.copy(gold = it.gold + 25, todayFocusMinutes = it.todayFocusMinutes + 25) } }
    fun sandboxClearDebt() { _uiState.update { it.copy(debtMinutes = 0) } }
    fun sandboxSetHp(value: Int) { _uiState.update { it.copy(hp = value.coerceIn(0, it.maxHp)) } }
    fun sandboxSetStreak(days: Int) { _uiState.update { it.copy(streakDays = days) } }
    fun sandboxResetFrog() { _uiState.update { it.copy(frog = FrogQuest(SampleFrogQueue.first()), frogHpFraction = 1f) } }
    fun sandboxExpirePasses() { _uiState.update { it.copy(activePasses = emptyList(), activeBoost = null) } }

    fun clearSandboxRows() {
        val count = _uiState.value.sandboxRowCount
        val dbRemoved = runCatching { ledgerRepository?.clearSandbox() ?: 0 }.getOrDefault(0)
        if (count == 0 && dbRemoved == 0) {
            emitSnackbar("No sandbox events to remove (break-glass logs protected)")
            return
        }
        _uiState.update { state -> state.copy(ledger = state.ledger.filterNot { it.origin == LedgerOrigin.SANDBOX }) }
        refreshLedgerChecksum()
        emitSnackbar("Removed ${maxOf(count, dbRemoved)} sandbox events (break-glass logs kept)")
    }

    fun setConnectionState(next: CurboxConnectionState) { _uiState.update { it.copy(connectionState = next) } }

    fun reconnectCurbox() {
        val msg = curboxBridge.reconnect()
        _uiState.update { state ->
            state.copy(
                connectionState = curboxBridge.status.connectionState,
                shizukuGranted = curboxBridge.status.shizukuGranted,
                accessibilityOff = false,
                previewStateMode = PreviewStateMode.NORMAL,
            )
        }
        emitSnackbar(msg)
    }

    fun toggleAccessibilityOff(off: Boolean) { _uiState.update { it.copy(accessibilityOff = off) } }
    fun setStoreFlavor(flavor: CurboxFlavor) { _uiState.update { it.copy(storeFlavor = flavor) } }

    fun toggleTargetPassAssignment(targetId: String, type: PassType) {
        _uiState.update { state ->
            state.copy(
                targets = state.targets.map { t ->
                    if (t.id != targetId) t
                    else if (type == PassType.HOUR) t.copy(includeInHourPass = !t.includeInHourPass)
                    else t.copy(includeInDayPass = !t.includeInDayPass)
                },
            )
        }
    }

    // --- Internal Helpers ---

    private fun incrementInventory(list: List<InventoryGroup>, id: String, label: String): List<InventoryGroup> =
        ProgressionEconomyController.incrementInventory(list, id, label)

    private fun decrementInventory(list: List<InventoryGroup>, id: String): List<InventoryGroup> =
        ProgressionEconomyController.decrementInventory(list, id)

    private fun applyXp(level: Int, totalXp: Int, xpMax: Int): Triple<Int, Int, Int> {
        val r = ProgressionEconomyController.applyXp(level, totalXp, xpMax)
        return Triple(r.level, r.xp, r.xpToNextLevel)
    }

    private fun newEvent(
        type: String,
        title: String,
        origin: LedgerOrigin,
        eventType: LedgerEventType = LedgerEventType.GOLD,
        note: String? = null,
        deltas: LedgerDeltas = LedgerDeltas(),
    ): LedgerEvent {
        val idx = nextEventIndex++
        val seq = nextLamport++
        val now = System.currentTimeMillis()
        val shortId = "s21-${UUID.randomUUID().toString().take(4)}-$idx"
        return LedgerEvent(
            id = "evt_%03d".format(idx), timestampLabel = "Just now", timestampMs = now,
            type = type, title = title, origin = origin, note = note, deltas = deltas,
            eventId = shortId, deviceId = "s21fe", lamportSeq = seq, timestampUtc = formatUtc(now),
            eventType = eventType, goldDelta = deltas.gold, payloadSummary = note ?: title,
            syncStatus = SyncStatus.QUEUED,
        )
    }

    private fun prependDiag(logs: List<String>, line: String): List<String> {
        val ts = VM_CLOCK_FMT.format(LocalTime.now())
        HabitatDiag.log("VM", line)
        val cap = (logs.size + 1).coerceAtMost(24)
        val out = ArrayList<String>(cap)
        out.add("$ts $line")
        val copyCount = cap - 1
        for (i in 0 until copyCount) out.add(logs[i])
        return out
    }

    // --- Themes, Randomizer, Rites, Calendar, Audio & Command Palette ---

    fun setThemeSourceMode(mode: ThemeSourceMode) {
        _uiState.update { state ->
            when (mode) {
                ThemeSourceMode.FOLLOW_WEEKLY_BOSS -> {
                    val entry = BossCatalog.byIndex(state.bossSlotIndex)
                    val profile = BossThemeProfiles.forBoss(entry.bossId)
                    state.copy(
                        themeSourceMode = mode,
                        customPalette = profile.toCustomHexPalette(),
                        themeTone = profile.themeTone,
                        focusPillConfig = state.focusPillConfig.copy(dotShape = profile.dotShape),
                        diagLogs = prependDiag(state.diagLogs, "[THEME] source=FOLLOW_WEEKLY_BOSS (${profile.themeName})"),
                    )
                }
                ThemeSourceMode.AUTO_RANDOM_WEEKLY -> {
                    val seed = AppThemeRandomizer.weeklySeedCode(2026, 51)
                    val rolled = AppThemeRandomizer.roll(
                        seedCode = seed,
                        allowLightThemes = state.allowLightThemes,
                        locks = state.randomizerLocks,
                        currentTone = state.themeTone,
                        currentCorner = state.frameConfig.cornerStyle,
                        currentBorderWidth = state.frameConfig.borderWidthDp,
                        currentDotShape = state.focusPillConfig.dotShape,
                        currentArtMode = state.focusPillConfig.dotArtMode,
                        currentArtwork = state.focusPillConfig.focusArtworkId,
                    )
                    state.copy(
                        themeSourceMode = mode,
                        customPalette = rolled.customPalette,
                        themeTone = rolled.tone,
                        polarity = if (rolled.isLight) ThemePolarity.LIGHT else ThemePolarity.DARK,
                        frameConfig = state.frameConfig.copy(
                            cornerStyle = rolled.cornerStyle,
                            borderWidthDp = rolled.borderWidthDp,
                        ),
                        focusPillConfig = state.focusPillConfig.copy(
                            dotShape = rolled.dotShape,
                            dotArtMode = rolled.dotArtMode,
                            focusArtworkId = rolled.focusArtworkId,
                        ),
                        lastSeedCode = rolled.seedCode,
                        randomizerHistory = (listOf(rolled) + state.randomizerHistory).take(5),
                        diagLogs = prependDiag(state.diagLogs, "[THEME] source=AUTO_RANDOM_WEEKLY ($seed)"),
                    )
                }
                ThemeSourceMode.MANUAL -> state.copy(
                    themeSourceMode = mode,
                    diagLogs = prependDiag(state.diagLogs, "[THEME] source=MANUAL"),
                )
            }
        }
        emitSnackbar("Theme source: ${mode.label}")
    }

    fun applyBossTheme(bossId: BossId) {
        val profile = BossThemeProfiles.forBoss(bossId)
        _uiState.update { state ->
            state.copy(
                themeSourceMode = ThemeSourceMode.MANUAL,
                customPalette = profile.toCustomHexPalette(),
                themeTone = profile.themeTone,
                polarity = if (profile.isLight) ThemePolarity.LIGHT else ThemePolarity.DARK,
                frameConfig = state.frameConfig.copy(
                    cornerStyle = profile.cornerStyle,
                    borderWidthDp = profile.borderWidthDp,
                ),
                focusPillConfig = state.focusPillConfig.copy(
                    dotShape = profile.dotShape,
                    dotArtMode = profile.artRenderMode,
                    focusArtworkId = profile.focusArtworkId,
                ),
                replayArtTriggerKey = System.currentTimeMillis(),
                diagLogs = prependDiag(state.diagLogs, "[THEME] bossTheme=${profile.themeName}"),
            )
        }
        emitSnackbar("Wearing theme: ${profile.themeName}")
    }

    fun clearCustomPalette() {
        _uiState.update { state ->
            state.copy(
                customPalette = null,
                themeSourceMode = ThemeSourceMode.MANUAL,
                diagLogs = prependDiag(state.diagLogs, "[THEME] customPalette=cleared"),
            )
        }
        emitSnackbar("Restored preset theme colors")
    }

    fun scheduleNextWeekBossTheme(slotIndex: Int) {
        val entry = BossCatalog.byIndex(slotIndex)
        _uiState.update { it.copy(scheduledNextWeekBossIndex = entry.index) }
        emitSnackbar("Scheduled next week: ${entry.standardTitle}")
    }

    fun setAllowLightThemes(allow: Boolean) {
        _uiState.update { it.copy(allowLightThemes = allow) }
    }

    fun toggleRandomizerLock(lockKey: String) {
        _uiState.update { state ->
            val l = state.randomizerLocks
            val next = when (lockKey) {
                "tone" -> l.copy(lockTone = !l.lockTone)
                "palette" -> l.copy(lockPalette = !l.lockPalette)
                "frame" -> l.copy(lockFrame = !l.lockFrame)
                "dotArt" -> l.copy(lockDotArt = !l.lockDotArt)
                "artwork" -> l.copy(lockArtwork = !l.lockArtwork)
                else -> l
            }
            state.copy(randomizerLocks = next)
        }
    }

    fun rollRandomTheme(seedCode: String? = null): ThemeRollSnapshot {
        val state = _uiState.value
        val snapshot = AppThemeRandomizer.roll(
            seedCode = seedCode,
            allowLightThemes = state.allowLightThemes,
            locks = state.randomizerLocks,
            currentTone = state.themeTone,
            currentCorner = state.frameConfig.cornerStyle,
            currentBorderWidth = state.frameConfig.borderWidthDp,
            currentDotShape = state.focusPillConfig.dotShape,
            currentArtMode = state.focusPillConfig.dotArtMode,
            currentArtwork = state.focusPillConfig.focusArtworkId,
        )
        val ratio = snapshot.customPalette.contrastRatio
        _uiState.update { s ->
            s.copy(
                themeSourceMode = ThemeSourceMode.MANUAL,
                customPalette = if (s.randomizerLocks.lockPalette && s.customPalette != null) s.customPalette else snapshot.customPalette,
                themeTone = snapshot.tone,
                polarity = if (snapshot.isLight) ThemePolarity.LIGHT else ThemePolarity.DARK,
                frameConfig = s.frameConfig.copy(
                    cornerStyle = snapshot.cornerStyle,
                    borderWidthDp = snapshot.borderWidthDp,
                ),
                focusPillConfig = s.focusPillConfig.copy(
                    dotShape = snapshot.dotShape,
                    dotArtMode = snapshot.dotArtMode,
                    focusArtworkId = snapshot.focusArtworkId,
                ),
                lastSeedCode = snapshot.seedCode,
                randomizerHistory = (listOf(snapshot) + s.randomizerHistory).take(5),
                replayArtTriggerKey = System.currentTimeMillis(),
                diagLogs = prependDiag(s.diagLogs, "[RANDOMIZER] rolled ${snapshot.seedCode} WCAG=${"%.1f".format(ratio)}:1"),
            )
        }
        emitSnackbar("Rolled ${snapshot.seedCode} (${"%.1f".format(ratio)}:1)")
        return snapshot
    }

    fun undoRandomTheme() {
        _uiState.update { state ->
            val history = state.randomizerHistory
            if (history.size < 2) return@update state
            val prev = history[1]
            state.copy(
                customPalette = prev.customPalette,
                themeTone = prev.tone,
                polarity = if (prev.isLight) ThemePolarity.LIGHT else ThemePolarity.DARK,
                frameConfig = state.frameConfig.copy(
                    cornerStyle = prev.cornerStyle,
                    borderWidthDp = prev.borderWidthDp,
                ),
                focusPillConfig = state.focusPillConfig.copy(
                    dotShape = prev.dotShape,
                    dotArtMode = prev.dotArtMode,
                    focusArtworkId = prev.focusArtworkId,
                ),
                lastSeedCode = prev.seedCode,
                randomizerHistory = history.drop(1),
            )
        }
        emitSnackbar("Reverted to previous theme roll")
    }

    fun exportCurrentThemeCode(): String {
        val s = _uiState.value
        val activePal = s.customPalette ?: BossThemeProfiles.forBoss(BossCatalog.byIndex(s.bossSlotIndex).bossId).toCustomHexPalette()
        return AppThemeRandomizer.exportThemeCode(
            snapshot = ThemeRollSnapshot(
                seedCode = s.lastSeedCode,
                customPalette = activePal,
                tone = s.themeTone,
                cornerStyle = s.frameConfig.cornerStyle,
                borderWidthDp = s.frameConfig.borderWidthDp,
                dotShape = s.focusPillConfig.dotShape,
                dotArtMode = s.focusPillConfig.dotArtMode,
                focusArtworkId = s.focusPillConfig.focusArtworkId,
                isLight = activePal.isLight,
            ),
        )
    }

    fun importThemeCodeJson(raw: String): Result<Unit> {
        val parsed = AppThemeRandomizer.importThemeCode(raw)
        return parsed.map { snap ->
            _uiState.update { s ->
                s.copy(
                    themeSourceMode = ThemeSourceMode.MANUAL,
                    customPalette = snap.customPalette,
                    themeTone = snap.tone,
                    polarity = if (snap.isLight) ThemePolarity.LIGHT else ThemePolarity.DARK,
                    frameConfig = s.frameConfig.copy(
                        cornerStyle = snap.cornerStyle,
                        borderWidthDp = snap.borderWidthDp,
                    ),
                    focusPillConfig = s.focusPillConfig.copy(
                        dotShape = snap.dotShape,
                        dotArtMode = snap.dotArtMode,
                        focusArtworkId = snap.focusArtworkId,
                    ),
                    lastSeedCode = snap.seedCode,
                    randomizerHistory = (listOf(snap) + s.randomizerHistory).take(5),
                    replayArtTriggerKey = System.currentTimeMillis(),
                )
            }
            emitSnackbar("Imported theme ${snap.seedCode}")
        }.onFailure { err ->
            emitSnackbar("Import rejected: ${err.message ?: "invalid code"}")
        }
    }

    fun armRite(riteId: RiteId) {
        val targetProfile = if (riteId.requiresStrict) CurboxProfile.STRICT else CurboxProfile.STUDY
        _uiState.update { state ->
            val evt = newEvent(
                type = "RITE_ARMED",
                title = "Armed ${RiteCatalog.displayName(riteId, state.themeTone)}",
                origin = LedgerOrigin.USER,
                eventType = LedgerEventType.BOSS,
                note = "${riteId.durationMinutes}m · ${targetProfile.label}",
            )
            state.copy(
                activeRiteId = riteId,
                selectedDurationMinutes = riteId.durationMinutes,
                activeCurboxProfile = targetProfile,
                challengeModeActive = riteId.autoFlaw || state.challengeModeActive,
                selectedStake = if (riteId.autoStake > 0) maxOf(state.selectedStake, riteId.autoStake) else state.selectedStake,
                highStakesEscrowArmed = (riteId.autoStake > 0) || state.highStakesEscrowArmed,
                lastCreakPulse = CreakPulseEvent(System.currentTimeMillis(), 0.85f),
                ledger = listOf(evt) + state.ledger,
            )
        }
        emitSnackbar("Armed ${RiteCatalog.displayName(riteId, _uiState.value.themeTone)}")
    }

    fun clearActiveRite() {
        _uiState.update { it.copy(activeRiteId = null) }
    }

    fun setBestiaryFilter(filter: BestiaryFilter) {
        _uiState.update { it.copy(bestiaryFilter = filter) }
    }

    fun triggerReplayArtAnimation() {
        _uiState.update { it.copy(replayArtTriggerKey = System.currentTimeMillis()) }
    }

    fun recordCreakPulse(pulse: CreakPulseEvent) {
        _uiState.update { it.copy(lastCreakPulse = pulse) }
    }

    fun setUiDensity(density: UiDensity) {
        _uiState.update { it.copy(uiDensity = density) }
    }

    fun setNavBarPosition(position: NavBarPosition) {
        _uiState.update { state ->
            state.copy(navigationConfig = state.navigationConfig.copy(navBarPosition = position))
        }
    }

    fun setBreathingEnabled(enabled: Boolean) {
        _uiState.update { it.copy(breathingEnabled = enabled) }
    }

    fun setBossAudioEnabled(enabled: Boolean) {
        _uiState.update { it.copy(bossAudioEnabled = enabled) }
    }

    fun toggleBossAudioMuted() {
        _uiState.update { it.copy(bossAudioMuted = !it.bossAudioMuted) }
    }

    fun setBossAudioGain(gain: Float) {
        _uiState.update { it.copy(bossAudioGain = gain.coerceIn(0.0f, 0.32f)) }
    }

    fun setMonochromeSettingsIcons(enabled: Boolean) {
        _uiState.update { it.copy(monochromeSettingsIcons = enabled) }
    }

    fun setShowCommandPalette(show: Boolean) {
        _uiState.update { it.copy(showCommandPalette = show) }
    }

    // --- Calendar Integration (Slice 3B: Real Read-Only CalendarContract) ---

    fun hasCalendarReadPermission(): Boolean = agendaController.hasCalendarReadPermission()

    fun hasCalendarWritePermission(): Boolean = agendaController.hasCalendarWritePermission()

    fun refreshCalendarFromDevice() {
        viewModelScope.launch {
            val loaded = agendaController.loadCalendarSnapshot()
            val mergedEntries = AgendaRepository.mergeAgendaEntries(
                tasks = _uiState.value.unifiedTasksSnapshot.items,
                calendarEvents = loaded.agenda.filter { ev ->
                    val ch = loaded.channels.firstOrNull { it.id == ev.calendarId }
                    ev.role != CalendarRole.IGNORE &&
                        (ch?.enabled != false) &&
                        !(loaded.filterHideHolidays && ch?.isHoliday == true)
                },
            )
            agendaController.publishAgenda(_uiState.value.unifiedTasksSnapshot.items, loaded)
            _uiState.update { state ->
                val updated = state.copy(
                    resetHour = loaded.automation.dayRolloverHour,
                    calendarAutoFocusEnabled = loaded.automation.autoArmUpNext,
                    calendarSnapshot = loaded,
                    calendarWriteAccessState = if (loaded.hasWritePermission) {
                        com.habitat.companion.feature.tasks.calendar.CalendarAccessState.GRANTED
                    } else {
                        state.calendarWriteAccessState
                    },
                    agendaEntries = mergedEntries,
                )
                buildUpdatedBossState(updated, state.bossSlotIndex, state.bossDifficulty)
            }
        }
    }

    fun onCalendarPermissionResult(granted: Boolean, shouldShowRationale: Boolean = false) {
        val repo = agendaRepository
        repo?.observerController?.onPermissionResult(
            granted = granted,
            shouldShowRationale = shouldShowRationale,
        )
        val accessState = repo?.observerController?.accessState?.value
            ?: when {
                granted -> com.habitat.companion.feature.tasks.calendar.CalendarAccessState.GRANTED
                shouldShowRationale -> com.habitat.companion.feature.tasks.calendar.CalendarAccessState.NEEDS_PERMISSION
                else -> com.habitat.companion.feature.tasks.calendar.CalendarAccessState.PERMANENTLY_DENIED
            }
        _uiState.update { state ->
            state.copy(
                calendarAccessState = accessState,
                calendarSnapshot = if (granted) {
                    state.calendarSnapshot
                } else {
                    state.calendarSnapshot.copy(
                        status = CalendarLinkStatus.PERMISSION_NEEDED,
                        statusMessage = if (accessState == com.habitat.companion.feature.tasks.calendar.CalendarAccessState.PERMANENTLY_DENIED) {
                            "Calendar permission permanently denied. Open App Settings to allow read-only access."
                        } else {
                            "Calendar permission denied. Grant access anytime to sync device calendars."
                        },
                    )
                },
            )
        }
        if (granted) {
            refreshCalendarFromDevice()
            emitSnackbar("Calendar access granted · synced read-only")
        } else {
            emitSnackbar(
                if (accessState == com.habitat.companion.feature.tasks.calendar.CalendarAccessState.PERMANENTLY_DENIED) {
                    "Calendar denied · open App Settings"
                } else {
                    "Calendar permission denied"
                },
            )
        }
    }

    fun onCalendarDualPermissionResult(
        readGranted: Boolean,
        readShouldShowRationale: Boolean,
        writeGranted: Boolean,
        writeShouldShowRationale: Boolean,
    ) {
        val writeState = evaluateCalendarAccessState(
            permissionGranted = writeGranted,
            hasRequestedBefore = true,
            shouldShowRationale = writeShouldShowRationale,
        )
        _uiState.update { it.copy(calendarWriteAccessState = writeState) }
        onCalendarPermissionResult(granted = readGranted, shouldShowRationale = readShouldShowRationale)
    }

    fun toggleCalendarChannelEnabled(channelId: String) {
        val current = _uiState.value.calendarSnapshot
        val nextChannels = current.channels.map {
            if (it.id == channelId) it.copy(enabled = !it.enabled) else it
        }
        val prefs = agendaController.buildPrefsFromSnapshot(current, nextChannels, hasExplicitSelection = true)
        viewModelScope.launch {
            agendaController.saveCalendarPrefs(prefs)
            refreshCalendarFromDevice()
        }
    }

    fun toggleCalendarFilter(key: String, value: Boolean) {
        var prefsToSave: PersistedCalendarPrefs? = null
        var needsReload = false
        _uiState.update { state ->
            val snap = state.calendarSnapshot
            val nextSnap = when (key) {
                "withEventsOnly" -> snap.copy(filterWithEventsOnly = value)
                "hideHolidays" -> { needsReload = true; snap.copy(filterHideHolidays = value) }
                "hideAllDay" -> { needsReload = true; snap.copy(filterHideAllDay = value) }
                "hideDeclined" -> { needsReload = true; snap.copy(filterHideDeclined = value) }
                "showHidden" -> snap.copy(showHiddenCalendars = value)
                "writeTasksToCalendar" -> snap.copy(writeTasksToCalendar = value)
                "hideAccountEmails" -> snap.copy(hideAccountEmails = value)
                else -> snap
            }
            prefsToSave = agendaController.buildPrefsFromSnapshot(nextSnap)
            state.copy(calendarSnapshot = nextSnap)
        }
        prefsToSave?.let { prefs ->
            viewModelScope.launch {
                agendaController.saveCalendarPrefs(prefs)
                if (needsReload) refreshCalendarFromDevice()
            }
        }
    }

    fun setCalendarSyncWindowDays(days: Int) {
        val safeDays = days.let { if (it in AndroidCalendarRepository.ALLOWED_SYNC_WINDOWS) it else 14 }
        var prefsToSave: PersistedCalendarPrefs? = null
        _uiState.update { state ->
            val nextSnap = state.calendarSnapshot.copy(syncWindowDays = safeDays)
            prefsToSave = agendaController.buildPrefsFromSnapshot(nextSnap)
            state.copy(calendarSnapshot = nextSnap)
        }
        prefsToSave?.let { prefs ->
            viewModelScope.launch {
                agendaController.saveCalendarPrefs(prefs)
                refreshCalendarFromDevice()
            }
        }
    }

    fun setDefaultWriteCalendarKey(stableKey: String) {
        var prefsToSave: PersistedCalendarPrefs? = null
        _uiState.update { state ->
            val nextSnap = state.calendarSnapshot.copy(defaultWriteCalendarKey = stableKey)
            prefsToSave = agendaController.buildPrefsFromSnapshot(nextSnap)
            state.copy(calendarSnapshot = nextSnap)
        }
        prefsToSave?.let { prefs ->
            viewModelScope.launch { agendaController.saveCalendarPrefs(prefs) }
        }
    }

    fun setCalendarCompletionBehavior(behavior: com.habitat.companion.feature.tasks.calendar.CalendarCompletionBehavior) {
        var prefsToSave: PersistedCalendarPrefs? = null
        _uiState.update { state ->
            val nextSnap = state.calendarSnapshot.copy(completionBehavior = behavior)
            prefsToSave = agendaController.buildPrefsFromSnapshot(nextSnap)
            state.copy(calendarSnapshot = nextSnap)
        }
        prefsToSave?.let { prefs ->
            viewModelScope.launch { agendaController.saveCalendarPrefs(prefs) }
        }
    }

    fun setCalendarStatus(status: CalendarLinkStatus) {
        _uiState.update { state ->
            state.copy(calendarSnapshot = state.calendarSnapshot.copy(status = status))
        }
    }

    fun setCalendarWeekLoad(load: CalendarWeekLoad) {
        _uiState.update { state ->
            val snap = calendarRepository.loadSnapshot(load).copy(
                automation = state.calendarSnapshot.automation,
                bonusStudyMinutes = 0,
            )
            val updatedState = state.copy(calendarSnapshot = snap)
            buildUpdatedBossState(updatedState, state.bossSlotIndex, state.bossDifficulty)
        }
        emitSnackbar("Calendar load: ${load.label}")
    }

    fun setCalendarChannelRole(channelId: String, role: CalendarRole) {
        var prefsToSave: PersistedCalendarPrefs? = null
        var nextSnapForPublish: CalendarSnapshot? = null
        _uiState.update { state ->
            val snap = state.calendarSnapshot
            val nextChannels = snap.channels.map {
                if (it.id == channelId) it.copy(role = role) else it
            }
            val nextEvents = snap.agenda.map {
                if (it.calendarId == channelId) it.copy(role = role) else it
            }
            val nextWeeklyMinutes = if (snap.status == CalendarLinkStatus.LINKED) {
                nextEvents
                    .filter { it.role == CalendarRole.DEEP_STUDY || it.role == CalendarRole.MANDATORY_CLASS }
                    .sumOf { it.durationMinutes }
            } else {
                snap.measuredWeeklyStudyMinutes
            }
            val updatedSnap = snap.copy(
                channels = nextChannels,
                agenda = nextEvents,
                measuredWeeklyStudyMinutes = nextWeeklyMinutes,
            )
            nextSnapForPublish = updatedSnap
            prefsToSave = agendaController.buildPrefsFromSnapshot(updatedSnap, nextChannels, hasExplicitSelection = true)
            buildUpdatedBossState(state.copy(calendarSnapshot = updatedSnap), state.bossSlotIndex, state.bossDifficulty)
        }
        nextSnapForPublish?.let { agendaController.publishAgenda(_uiState.value.unifiedTasksSnapshot.items, it) }
        prefsToSave?.let { prefs ->
            viewModelScope.launch { agendaController.saveCalendarPrefs(prefs) }
        }
    }

    fun setCalendarRolloverHour(hour: Int) {
        val clamped = hour.coerceIn(0, 6)
        var prefsToSave: PersistedCalendarPrefs? = null
        _uiState.update { state ->
            val snap = state.calendarSnapshot
            val updatedSnap = snap.copy(automation = snap.automation.copy(dayRolloverHour = clamped))
            prefsToSave = agendaController.buildPrefsFromSnapshot(updatedSnap)
            state.copy(resetHour = clamped, calendarSnapshot = updatedSnap)
        }
        prefsToSave?.let { prefs ->
            viewModelScope.launch { agendaController.saveCalendarPrefs(prefs) }
        }
    }

    fun toggleCalendarAutomation(key: String, value: Boolean) {
        var prefsToSave: PersistedCalendarPrefs? = null
        _uiState.update { state ->
            val snap = state.calendarSnapshot
            val cfg = snap.automation
            val nextCfg = when (key) {
                "autoFocus" -> cfg.copy(autoArmUpNext = value)
                "scale" -> cfg.copy(scaleBossWithSchedule = value)
                "gap" -> cfg.copy(suggestFreeGapSprints = value)
                else -> cfg
            }
            val updatedSnap = snap.copy(automation = nextCfg)
            prefsToSave = agendaController.buildPrefsFromSnapshot(updatedSnap)
            state.copy(
                calendarAutoFocusEnabled = if (key == "autoFocus") value else state.calendarAutoFocusEnabled,
                calendarSnapshot = updatedSnap,
            )
        }
        prefsToSave?.let { prefs ->
            viewModelScope.launch { agendaController.saveCalendarPrefs(prefs) }
        }
    }

    fun addMockStudyBlock(title: String, minutes: Int) {
        val cleanTitle = title.trim().ifEmpty { "Deep Study Sprint" }
        val cleanMin = minutes.coerceIn(15, 180)
        _uiState.update { state ->
            val newEvt = CalendarEventItem(
                id = "cal_custom_${System.currentTimeMillis()}",
                title = cleanTitle,
                calendarId = "cal_core",
                timeLabel = "Added · ${cleanMin}m",
                durationMinutes = cleanMin,
                role = CalendarRole.DEEP_STUDY,
            )
            val snap = state.calendarSnapshot
            val evt = newEvent(
                type = "CALENDAR_BLOCK_ADDED",
                title = "Calendar: $cleanTitle",
                origin = LedgerOrigin.USER,
                eventType = LedgerEventType.CALENDAR,
                note = "${cleanMin}m study block scheduled",
            )
            state.copy(
                calendarSnapshot = snap.copy(
                    agenda = listOf(newEvt) + snap.agenda,
                    bonusStudyMinutes = snap.bonusStudyMinutes + cleanMin,
                ),
                ledger = listOf(evt) + state.ledger,
            )
        }
        emitSnackbar("Added ${cleanMin}m block: $cleanTitle")
    }

    fun armCalendarEvent(event: CalendarEventItem) {
        val clamped = event.durationMinutes.coerceIn(15, 120)
        _uiState.update { state ->
            val evt = newEvent(
                type = "CALENDAR_ARMED",
                title = "Armed: ${event.title}",
                origin = LedgerOrigin.USER,
                eventType = LedgerEventType.CALENDAR,
                note = "${clamped}m from ${event.timeLabel}",
            )
            state.copy(
                selectedDurationMinutes = clamped,
                activeCurboxProfile = CurboxProfile.STUDY,
                ledger = listOf(evt) + state.ledger,
            )
        }
        emitSnackbar("Armed ${clamped}m focus for ${event.title}")
    }

    // --- Unified Agenda & Google Tasks REST API v1 ---

    fun refreshUnifiedTasks() {
        val db = tasksDatabase ?: return
        viewModelScope.launch {
            val (tasks, proofIds) = withContext(Dispatchers.IO) {
                db.getAllTasks() to db.getAllProofRecords().keys
            }
            val gc = googleTasksClient
            val calSnap = _uiState.value.calendarSnapshot
            val activeEvents = calSnap.agenda.filter { ev ->
                val ch = calSnap.channels.firstOrNull { it.id == ev.calendarId }
                ev.role != CalendarRole.IGNORE &&
                    (ch?.enabled != false) &&
                    !(calSnap.filterHideHolidays && ch?.isHoliday == true)
            }
            val merged = AgendaRepository.mergeAgendaEntries(tasks, activeEvents)
            agendaRepository?.publishSnapshot(tasks, activeEvents)
            _uiState.update { state ->
                val currentGoogle = state.unifiedTasksSnapshot.googleState
                val hydratedGoogle = if (gc != null && !currentGoogle.connected && gc.isMarkedConnected()) {
                    currentGoogle.copy(
                        connected = true,
                        accountLabel = gc.getSavedAccountLabel().ifBlank { "Google Account" },
                        lastSyncedEpochMs = gc.getLastSyncedEpochMs(),
                        status = GoogleTasksConnectionStatus.CONNECTED,
                        statusMessage = "Connected · Tap Sync Now to refresh",
                    )
                } else {
                    currentGoogle
                }
                state.copy(
                    unifiedTasksSnapshot = state.unifiedTasksSnapshot.copy(
                        items = tasks,
                        googleState = hydratedGoogle,
                    ),
                    agendaEntries = merged,
                    verifiedProofTargetIds = state.verifiedProofTargetIds + proofIds,
                )
            }
        }
    }

    fun setShowSystemApiSheet(show: Boolean) {
        _uiState.update { it.copy(showSystemApiSheet = show) }
    }

    fun setShowProofGallerySheet(show: Boolean) {
        _uiState.update { it.copy(showProofGallerySheet = show) }
    }

    suspend fun loadProofGalleryItems(
        currentTasks: List<UnifiedTaskItem>,
    ): List<ProofGalleryItem> = proofController.loadProofGalleryItems(currentTasks)

    fun setShowAgendaScreen(show: Boolean) {
        _uiState.update { it.copy(showAgendaScreen = show) }
        if (show) {
            refreshCalendarFromDevice()
            refreshUnifiedTasks()
        }
    }

    fun setAgendaViewMode(mode: AgendaViewMode) {
        _uiState.update { state ->
            state.copy(
                unifiedTasksSnapshot = state.unifiedTasksSnapshot.copy(viewMode = mode),
            )
        }
    }

    fun setAgendaFilterMode(mode: AgendaFilterMode) {
        _uiState.update { state ->
            state.copy(
                unifiedTasksSnapshot = state.unifiedTasksSnapshot.copy(filterMode = mode),
            )
        }
    }

    // --- Gemini AI Proof Verification & Android Keystore Key Vault ---

    fun syncGeminiUiState() {
        if (geminiProofVerifier == null) return
        _uiState.update {
            it.copy(
                geminiKeyConfigured = proofController.hasApiKey(),
                geminiKeyMasked = proofController.maskedApiKey(),
                geminiSelectedModel = proofController.selectedModelId(),
                requireGeminiAiVerification = proofController.isAiVerificationRequired(),
            )
        }
    }

    fun saveGeminiApiKey(rawKey: String) {
        if (geminiProofVerifier == null) return
        val ok = proofController.saveApiKey(rawKey)
        syncGeminiUiState()
        _uiState.update {
            it.copy(
                geminiStatusMessage = if (ok) {
                    if (proofController.hasApiKey()) "API key saved in Android Keystore (AES-GCM)." else "API key cleared."
                } else {
                    "Failed to encrypt API key in Android Keystore."
                },
            )
        }
        if (ok && proofController.hasApiKey()) {
            refreshGeminiModels()
        }
    }

    fun clearGeminiApiKey() {
        proofController.clearApiKey()
        syncGeminiUiState()
        _uiState.update {
            it.copy(
                geminiAvailableModels = emptyList(),
                geminiStatusMessage = "Gemini API key cleared.",
            )
        }
    }

    fun selectGeminiModel(modelId: String) {
        proofController.saveSelectedModelId(modelId)
        syncGeminiUiState()
    }

    fun setRequireGeminiAiVerification(required: Boolean) {
        proofController.setAiVerificationRequired(required)
        syncGeminiUiState()
    }

    fun testGeminiApiKey() {
        if (geminiProofVerifier == null) return
        _uiState.update { it.copy(geminiStatusMessage = "Testing Gemini API key…") }
        viewModelScope.launch {
            when (val res = proofController.testKey()) {
                is GeminiProofVerifier.TestKeyResult.Ok -> {
                    _uiState.update {
                        it.copy(
                            geminiStatusMessage = "Key OK · HTTP ${res.httpStatus} · ${res.latencyMs}ms · ${res.modelCount} vision model(s)",
                        )
                    }
                }
                is GeminiProofVerifier.TestKeyResult.Error -> {
                    val codeLabel = if (res.httpStatus > 0) "HTTP ${res.httpStatus}" else "Network"
                    _uiState.update {
                        it.copy(
                            geminiStatusMessage = "Key test failed ($codeLabel · ${res.latencyMs}ms): ${res.message}",
                        )
                    }
                }
            }
        }
    }

    fun refreshGeminiModels() {
        if (geminiProofVerifier == null) return
        _uiState.update { it.copy(geminiStatusMessage = "Fetching available Gemini models…") }
        viewModelScope.launch {
            when (val res = proofController.fetchModels()) {
                is GeminiProofVerifier.ModelsResult.Ok -> {
                    val ids = res.models.map { it.id }
                    val current = proofController.selectedModelId()
                    if (current !in ids && ids.isNotEmpty()) {
                        proofController.saveSelectedModelId(ids.first())
                    }
                    _uiState.update {
                        it.copy(
                            geminiAvailableModels = ids,
                            geminiSelectedModel = proofController.selectedModelId(),
                            geminiStatusMessage = "Loaded ${ids.size} vision-capable model(s).",
                        )
                    }
                }
                is GeminiProofVerifier.ModelsResult.Error -> {
                    _uiState.update { it.copy(geminiStatusMessage = res.message) }
                }
            }
        }
    }

    suspend fun runGeminiVerification(
        imageFile: File,
        taskTitle: String,
        challengePrompt: String,
        modelIdOverride: String? = null,
    ): GeminiProofVerifier.Verdict {
        val requirePose = timeBankStore?.rules?.value?.requireProofPoseCheck ?: true
        val effectivePrompt = if (requirePose) {
            challengePrompt
        } else {
            "Confirm genuine study/work progress in frame (hand pose optional)."
        }
        return proofController.verifyProofImage(
            imageFile = imageFile,
            taskTitle = taskTitle,
            challengePrompt = effectivePrompt,
            modelIdOverride = modelIdOverride,
            requireChallengePose = requirePose,
        )
    }

    fun savePendingAiProof(
        result: ProofCaptureResult,
        targetId: String?,
        challengePrompt: String,
        reason: String,
    ) {
        val snapshot = _uiState.value
        val resolvedId = targetId?.takeIf { it.isNotBlank() } ?: snapshot.cameraProofTargetId
            ?: "general_${result.sha256.take(16)}"
        val option = buildProofTargetOptions(snapshot).firstOrNull { it.id == resolvedId }
        viewModelScope.launch {
            proofController.recordOutcome(
                targetId = resolvedId,
                targetKind = option?.kind ?: "GENERAL",
                targetTitle = option?.title ?: "Photo Proof",
                filePath = result.filePath,
                sha256 = result.sha256,
                byteSize = result.byteSize,
                verificationState = ProofVerificationState.PENDING_AI,
                challengePrompt = challengePrompt,
                aiReason = reason,
                aiConfidence = 0f,
                claimReward = false,
            )
            refreshUnifiedTasks()
            _uiState.update {
                it.copy(
                    showCameraProofSheet = false,
                    cameraProofTargetId = null,
                    diagLogs = prependDiag(it.diagLogs, "[AI_PROOF] Saved PENDING_AI target=$resolvedId"),
                )
            }
            emitSnackbar("Saved as Pending AI Check (no reward claimed yet)")
        }
    }

    fun recordRejectedAiProof(
        result: ProofCaptureResult,
        targetId: String?,
        challengePrompt: String,
        verdict: GeminiProofVerifier.Verdict.Rejected,
    ) {
        val snapshot = _uiState.value
        val resolvedId = targetId?.takeIf { it.isNotBlank() } ?: snapshot.cameraProofTargetId
            ?: "general_${result.sha256.take(16)}"
        val option = buildProofTargetOptions(snapshot).firstOrNull { it.id == resolvedId }
        viewModelScope.launch {
            // Zero reward is strictly enforced on REJECTED outcomes.
            proofController.recordOutcome(
                targetId = resolvedId,
                targetKind = option?.kind ?: "GENERAL",
                targetTitle = option?.title ?: "Photo Proof",
                filePath = result.filePath,
                sha256 = result.sha256,
                byteSize = result.byteSize,
                verificationState = ProofVerificationState.REJECTED,
                challengePrompt = challengePrompt,
                aiReason = verdict.reason,
                aiConfidence = verdict.confidence,
                claimReward = false,
                proofVerdictJson = verdict.rawJson,
            )
            refreshUnifiedTasks()
            _uiState.update {
                it.copy(
                    diagLogs = prependDiag(
                        it.diagLogs,
                        "[AI_PROOF] REJECTED target=$resolvedId conf=${"%.2f".format(verdict.confidence)} reason=${verdict.reason.take(60)}",
                    ),
                )
            }
        }
    }

    fun recordVerifiedAiProofAndSubmit(
        result: ProofCaptureResult,
        targetId: String?,
        challengePrompt: String,
        verdict: GeminiProofVerifier.Verdict.Verified,
        autoClose: Boolean = true,
        onRewardResolved: ((String) -> Unit)? = null,
        requestedBonusMinutesOverride: Int? = null,
        categoryOverride: com.habitat.companion.feature.lockdown.EarnCategory? = null,
    ) {
        val snapshot = _uiState.value
        val resolvedId = targetId?.takeIf { it.isNotBlank() } ?: snapshot.cameraProofTargetId
            ?: "general_${result.sha256.take(16)}"
        val option = buildProofTargetOptions(snapshot).firstOrNull { it.id == resolvedId }
        val matchedTask = snapshot.unifiedTasksSnapshot.items.firstOrNull { it.id == resolvedId }
        val resolvedCategory = categoryOverride
            ?: matchedTask?.earnCategory
            ?: com.habitat.companion.feature.lockdown.EarnCategory.TASK
        viewModelScope.launch {
            val newlyClaimed = proofController.recordOutcome(
                targetId = resolvedId,
                targetKind = option?.kind ?: if (categoryOverride != null) "END_OF_UNIT" else "GENERAL",
                targetTitle = option?.title ?: matchedTask?.title ?: "Photo Proof",
                filePath = result.filePath,
                sha256 = result.sha256,
                byteSize = result.byteSize,
                verificationState = ProofVerificationState.AI_VERIFIED,
                challengePrompt = challengePrompt,
                aiReason = verdict.reason,
                aiConfidence = verdict.confidence,
                claimReward = true,
                proofVerdictJson = verdict.rawJson,
            )
            refreshUnifiedTasks()
            _uiState.update {
                it.copy(
                    verifiedProofTargetIds = it.verifiedProofTargetIds + resolvedId,
                    showCameraProofSheet = if (autoClose) false else it.showCameraProofSheet,
                    cameraProofTargetId = if (autoClose) null else it.cameraProofTargetId,
                    diagLogs = prependDiag(
                        it.diagLogs,
                        "[AI_PROOF] AI_VERIFIED target=$resolvedId conf=${"%.2f".format(verdict.confidence)} claimed=$newlyClaimed",
                    ),
                )
            }
            if (newlyClaimed) {
                val rewardGold = option?.rewardGold ?: 12
                val rewardXp = option?.rewardXp ?: 25
                val requestedBum = requestedBonusMinutesOverride
                    ?: (timeBankStore?.rules?.value?.aiProofBonusMinutes ?: 0)
                val earnRes = if (requestedBum > 0 && timeBankStore != null) {
                    timeBankStore.recordCappedEarnEvent(
                        eventId = "proof_${result.sha256.take(24)}",
                        kind = com.habitat.companion.feature.lockdown.TimeBankEventKind.AI_PROOF_EARNED,
                        category = resolvedCategory,
                        requestedMinutes = requestedBum,
                        goldDelta = rewardGold,
                        xpDelta = rewardXp,
                        label = "AI Proof: ${option?.title ?: matchedTask?.title ?: "Task"}",
                        sourceRef = result.sha256,
                        timestampMs = System.currentTimeMillis(),
                    )
                } else {
                    Triple(false, 0, false)
                }
                val mintedBum = earnRes.second
                val capped = earnRes.third
                val msg = when {
                    mintedBum > 0 -> "+${mintedBum}m Bum · +$rewardGold${unit()} · +$rewardXp XP!"
                    capped -> "Daily ${resolvedCategory.label} cap reached · +$rewardGold${unit()} · +$rewardXp XP!"
                    else -> "+$rewardGold${unit()} · +$rewardXp XP earned!"
                }
                _uiState.update { state ->
                    val (lvl, xp, max) = applyXp(state.level, state.xp + rewardXp, state.xpToNextLevel)
                    val evt = newEvent(
                        type = "AI_PROOF_VERIFIED",
                        title = "AI Verified: ${option?.title ?: "Photo Proof"}",
                        origin = LedgerOrigin.USER,
                        eventType = LedgerEventType.PROOF,
                        note = verdict.reason.take(80),
                        deltas = LedgerDeltas(gold = rewardGold, xp = rewardXp),
                    )
                    state.copy(
                        gold = state.gold + rewardGold,
                        level = lvl,
                        xp = xp,
                        xpToNextLevel = max,
                        ledger = listOf(evt) + state.ledger,
                    )
                }
                onRewardResolved?.invoke(msg)
                emitSnackbar("AI Verified! +$rewardGold${unit()}")
            } else {
                val msg = "Verified (reward already claimed)"
                onRewardResolved?.invoke(msg)
                emitSnackbar("AI Verified (reward already claimed)")
            }
        }
    }

    fun retryAiVerificationForTask(taskId: String) {
        val db = tasksDatabase ?: return
        val verifier = geminiProofVerifier
        if (verifier == null || !verifier.hasApiKey()) {
            emitSnackbar("Add a Gemini API key in Photo Proof to retry AI check")
            openCameraProofForTask(taskId)
            return
        }
        viewModelScope.launch {
            val task = withContext(Dispatchers.IO) { db.getTaskById(taskId) } ?: return@launch
            val path = task.proofPath
            if (path.isNullOrBlank()) {
                openCameraProofForTask(taskId)
                return@launch
            }
            emitSnackbar("Retrying AI verification…")
            when (
                val verdict = verifier.verifyProofImage(
                    imageFile = File(path),
                    taskTitle = task.title,
                    challengePrompt = task.proofChallengePrompt.ifBlank { "Show clear evidence of completed task." },
                )
            ) {
                is GeminiProofVerifier.Verdict.Verified -> {
                    val result = ProofCaptureResult(
                        sha256 = task.proofSha256.orEmpty(),
                        filePath = path,
                        byteSize = File(path).length(),
                        capturedAtMs = System.currentTimeMillis(),
                    )
                    recordVerifiedAiProofAndSubmit(result, task.id, task.proofChallengePrompt, verdict)
                }
                is GeminiProofVerifier.Verdict.Rejected -> {
                    proofController.recordOutcome(
                        targetId = task.id,
                        targetKind = task.source.name,
                        targetTitle = task.title,
                        filePath = path,
                        sha256 = task.proofSha256.orEmpty(),
                        byteSize = File(path).length(),
                        verificationState = ProofVerificationState.REJECTED,
                        challengePrompt = task.proofChallengePrompt,
                        aiReason = verdict.reason,
                        aiConfidence = verdict.confidence,
                        claimReward = false,
                    )
                    refreshUnifiedTasks()
                    emitSnackbar("AI Rejected: ${verdict.reason.take(64)}")
                }
                is GeminiProofVerifier.Verdict.RetryableError -> {
                    emitSnackbar(verdict.message.take(80))
                }
            }
        }
    }

    fun retryAllPendingAiProofs(onComplete: () -> Unit = {}) {
        val db = tasksDatabase ?: run {
            onComplete()
            return
        }
        val verifier = geminiProofVerifier
        if (verifier == null || !verifier.hasApiKey()) {
            emitSnackbar("Add a Gemini API key in Photo Proof to retry pending checks")
            onComplete()
            return
        }
        if (!retryAllMutex.tryLock()) {
            emitSnackbar("Retry All already running…")
            onComplete()
            return
        }
        viewModelScope.launch {
            try {
                val pendingTasks = withContext(Dispatchers.IO) {
                    db.getAllTasks().filter { task ->
                        task.proofVerificationState == ProofVerificationState.PENDING_AI &&
                            !task.proofPath.isNullOrBlank()
                    }
                }
                if (pendingTasks.isEmpty()) {
                    emitSnackbar("No pending AI photo proofs to retry")
                    return@launch
                }
                emitSnackbar("Retrying ${pendingTasks.size} pending AI proof(s)…")
                val newlyVerifiedIds = mutableSetOf<String>()
                var verifiedCount = 0
                var rejectedCount = 0
                var deferredCount = 0
                var haltedHttpStatus = 0
                var earnedGold = 0
                var earnedXp = 0
                val claimedEvents = mutableListOf<LedgerEvent>()
                val snapshot = _uiState.value
                val optionsById = buildProofTargetOptions(snapshot).associateBy { it.id }

                for ((index, task) in pendingTasks.withIndex()) {
                    if (index > 0) {
                        delay(450L)
                    }
                    val path = task.proofPath ?: continue
                    val file = File(path)
                    if (!file.exists()) {
                        deferredCount++
                        continue
                    }
                    val challenge = task.proofChallengePrompt.ifBlank {
                        "Show clear evidence of completed task."
                    }
                    when (
                        val verdict = verifier.verifyProofImage(
                            imageFile = file,
                            taskTitle = task.title,
                            challengePrompt = challenge,
                        )
                    ) {
                        is GeminiProofVerifier.Verdict.Verified -> {
                            val newlyClaimed = proofController.recordOutcome(
                                targetId = task.id,
                                targetKind = task.source.name,
                                targetTitle = task.title,
                                filePath = path,
                                sha256 = task.proofSha256.orEmpty(),
                                byteSize = file.length(),
                                verificationState = ProofVerificationState.AI_VERIFIED,
                                challengePrompt = challenge,
                                aiReason = verdict.reason,
                                aiConfidence = verdict.confidence,
                                claimReward = true,
                            )
                            newlyVerifiedIds.add(task.id)
                            verifiedCount++
                            if (newlyClaimed) {
                                val option = optionsById[task.id]
                                val rewardGold = option?.rewardGold ?: 12
                                val rewardXp = option?.rewardXp ?: 25
                                earnedGold += rewardGold
                                earnedXp += rewardXp
                                claimedEvents.add(
                                    newEvent(
                                        type = "AI_PROOF_VERIFIED",
                                        title = "AI Verified: ${option?.title ?: task.title}",
                                        origin = LedgerOrigin.USER,
                                        eventType = LedgerEventType.PROOF,
                                        note = verdict.reason.take(80),
                                        deltas = LedgerDeltas(gold = rewardGold, xp = rewardXp),
                                    ),
                                )
                            }
                        }
                        is GeminiProofVerifier.Verdict.Rejected -> {
                            proofController.recordOutcome(
                                targetId = task.id,
                                targetKind = task.source.name,
                                targetTitle = task.title,
                                filePath = path,
                                sha256 = task.proofSha256.orEmpty(),
                                byteSize = file.length(),
                                verificationState = ProofVerificationState.REJECTED,
                                challengePrompt = challenge,
                                aiReason = verdict.reason,
                                aiConfidence = verdict.confidence,
                                claimReward = false,
                            )
                            rejectedCount++
                        }
                        is GeminiProofVerifier.Verdict.RetryableError -> {
                            if (verdict.httpStatus == 401 || verdict.httpStatus == 403 || verdict.httpStatus == 429) {
                                haltedHttpStatus = verdict.httpStatus
                                deferredCount += (pendingTasks.size - index)
                                break
                            }
                            deferredCount++
                        }
                    }
                }

                if (newlyVerifiedIds.isNotEmpty() || earnedGold > 0 || earnedXp > 0) {
                    _uiState.update { state ->
                        val (lvl, xp, max) = applyXp(state.level, state.xp + earnedXp, state.xpToNextLevel)
                        state.copy(
                            gold = state.gold + earnedGold,
                            level = lvl,
                            xp = xp,
                            xpToNextLevel = max,
                            ledger = if (claimedEvents.isNotEmpty()) claimedEvents + state.ledger else state.ledger,
                            verifiedProofTargetIds = state.verifiedProofTargetIds + newlyVerifiedIds,
                            diagLogs = prependDiag(
                                state.diagLogs,
                                "[AI_PROOF] BATCH_RETRY total=${pendingTasks.size} verified=$verifiedCount rejected=$rejectedCount deferred=$deferredCount halted=$haltedHttpStatus",
                            ),
                        )
                    }
                }
                refreshUnifiedTasks()
                if (haltedHttpStatus != 0) {
                    emitSnackbar(
                        "Paused: HTTP $haltedHttpStatus (remaining kept pending)",
                    )
                } else {
                    emitSnackbar(
                        "Retried ${pendingTasks.size}: $verifiedCount verified, $rejectedCount rejected, $deferredCount deferred",
                    )
                }
            } finally {
                retryAllMutex.unlock()
                onComplete()
            }
        }
    }

    fun toggleTaskProofRequired(taskId: String, required: Boolean) {
        val db = tasksDatabase ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val existing = db.getTaskById(taskId) ?: return@withContext
                db.upsertTask(existing.copy(proofRequired = required))
            }
            refreshUnifiedTasks()
        }
    }

    fun requestGoogleTasksAuth(
        activity: android.app.Activity,
        onOutcome: (GoogleTasksClient.AuthOutcome) -> Unit,
    ) {
        val gc = googleTasksClient
        if (gc == null) {
            onOutcome(GoogleTasksClient.AuthOutcome.SetupNeeded("Google Tasks client not initialized."))
            return
        }
        gc.requestAuthorization(activity, onOutcome)
    }

    fun handleGoogleAuthResultIntent(
        activity: android.app.Activity,
        data: android.content.Intent?,
        onOutcome: (GoogleTasksClient.AuthOutcome) -> Unit,
    ) {
        val gc = googleTasksClient ?: return
        try {
            val result = com.google.android.gms.auth.api.identity.Identity
                .getAuthorizationClient(activity)
                .getAuthorizationResultFromIntent(data)
            gc.handleAuthorizationResult(result, onOutcome)
        } catch (t: Throwable) {
            onOutcome(GoogleTasksClient.AuthOutcome.Failed("Authorization canceled or failed: ${t.message ?: t.javaClass.simpleName}"))
        }
    }

    fun handleGoogleAuthAuthorized(accessToken: String, accountLabel: String) {
        googleTasksClient?.saveCachedToken(accessToken)
        googleTasksClient?.saveAccountConnected(true, accountLabel)
        _uiState.update { state ->
            state.copy(
                unifiedTasksSnapshot = state.unifiedTasksSnapshot.copy(
                    googleState = state.unifiedTasksSnapshot.googleState.copy(
                        connected = true,
                        accountLabel = accountLabel,
                        needsOAuthSetup = false,
                        status = GoogleTasksConnectionStatus.CONNECTED,
                        errorDetail = "",
                        statusMessage = "Connected as $accountLabel · syncing…",
                    ),
                ),
            )
        }
        syncGoogleTasksNow(tokenOverride = accessToken)
    }

    fun setGoogleAuthStatus(
        message: String,
        needsSetup: Boolean = false,
        status: GoogleTasksConnectionStatus? = null,
    ) {
        val resolvedStatus = status ?: when {
            needsSetup -> GoogleTasksConnectionStatus.OAUTH_SETUP_NEEDED
            message.contains("offline", ignoreCase = true) -> GoogleTasksConnectionStatus.OFFLINE
            message.contains("expired", ignoreCase = true) -> GoogleTasksConnectionStatus.TOKEN_EXPIRED
            else -> GoogleTasksConnectionStatus.NOT_CONNECTED
        }
        _uiState.update { state ->
            state.copy(
                unifiedTasksSnapshot = state.unifiedTasksSnapshot.copy(
                    googleState = state.unifiedTasksSnapshot.googleState.copy(
                        isSyncing = false,
                        needsOAuthSetup = needsSetup,
                        status = resolvedStatus,
                        errorDetail = if (needsSetup || resolvedStatus == GoogleTasksConnectionStatus.TOKEN_EXPIRED) message else "",
                        statusMessage = message,
                    ),
                ),
            )
        }
    }

    /**
     * Non-destructive disconnect for Google Tasks ONLY.
     * NEVER calls `AuthorizationClient.revokeAccess()`, keeping `drive.appdata` sync alive.
     */
    fun disconnectGoogleTasks() {
        googleTasksClient?.clearAuth()
        _uiState.update { state ->
            state.copy(
                unifiedTasksSnapshot = state.unifiedTasksSnapshot.copy(
                    googleState = GoogleTasksSyncState(
                        connected = false,
                        status = GoogleTasksConnectionStatus.NOT_CONNECTED,
                        statusMessage = "Disconnected — local tasks remain available offline.",
                    ),
                ),
            )
        }
        emitSnackbar("Google Tasks disconnected (Drive sync untouched)")
    }

    fun syncGoogleTasksNow(tokenOverride: String? = null, forceFullSync: Boolean = false) {
        val gc = googleTasksClient ?: return
        val db = tasksDatabase ?: return
        val token = tokenOverride ?: gc.getCachedToken()
        if (token.isNullOrBlank()) {
            setGoogleAuthStatus(
                message = "Token expired — tap Connect Google Tasks to sign in again.",
                status = if (gc.isMarkedConnected()) {
                    GoogleTasksConnectionStatus.TOKEN_EXPIRED
                } else {
                    GoogleTasksConnectionStatus.NOT_CONNECTED
                },
            )
            return
        }
        _uiState.update { state ->
            state.copy(
                unifiedTasksSnapshot = state.unifiedTasksSnapshot.copy(
                    googleState = state.unifiedTasksSnapshot.googleState.copy(
                        isSyncing = true,
                        statusMessage = "Syncing Google Task lists…",
                    ),
                ),
            )
        }
        viewModelScope.launch {
            try {
                val listsRes = GoogleTasksClient.executeWithSingleAuthRetry(
                    initialToken = token,
                    call = { tk -> gc.fetchTaskLists(tk) },
                    clearAndRefresh = { stale -> gc.clearAndRefreshTokenSilently(stale) },
                )
                when (listsRes) {
                    is GoogleTasksClient.ApiResult.Error -> {
                        val nextStatus = when {
                            listsRes.isOffline -> GoogleTasksConnectionStatus.OFFLINE
                            listsRes.isAuthExpired -> GoogleTasksConnectionStatus.TOKEN_EXPIRED
                            else -> GoogleTasksConnectionStatus.CONNECTED
                        }
                        if (listsRes.isAuthExpired) gc.saveCachedToken(null)
                        _uiState.update { state ->
                            state.copy(
                                unifiedTasksSnapshot = state.unifiedTasksSnapshot.copy(
                                    googleState = state.unifiedTasksSnapshot.googleState.copy(
                                        isSyncing = false,
                                        status = nextStatus,
                                        errorDetail = listsRes.message,
                                        statusMessage = listsRes.message,
                                    ),
                                ),
                            )
                        }
                        emitSnackbar(listsRes.message)
                    }
                    is GoogleTasksClient.ApiResult.Ok -> {
                        val lists = listsRes.data
                        val selectedLists = lists.filter { it.selected }
                        val allLive = mutableListOf<UnifiedTaskItem>()
                        val allDeletedIds = linkedSetOf<String>()
                        var firstError: GoogleTasksClient.ApiResult.Error? = null
                        val activeToken = gc.getCachedToken() ?: token
                        for (list in selectedLists) {
                            val batchRes = GoogleTasksClient.executeWithSingleAuthRetry(
                                initialToken = activeToken,
                                call = { tk -> gc.fetchTasksBatchForList(tk, list.id, list.title, forceFullSync = forceFullSync) },
                                clearAndRefresh = { stale -> gc.clearAndRefreshTokenSilently(stale) },
                            )
                            when (batchRes) {
                                is GoogleTasksClient.ApiResult.Ok -> {
                                    allLive.addAll(batchRes.data.liveItems)
                                    allDeletedIds.addAll(batchRes.data.deletedTaskIds)
                                }
                                is GoogleTasksClient.ApiResult.Error -> {
                                    if (firstError == null) firstError = batchRes
                                }
                            }
                        }
                        withContext(Dispatchers.IO) {
                            db.mergeGoogleTasks(allLive)
                            if (allDeletedIds.isNotEmpty()) {
                                db.softDeleteTasksByIds(allDeletedIds)
                            }
                        }
                        val nowEpoch = System.currentTimeMillis()
                        if (firstError == null) gc.saveLastSyncedEpochMs(nowEpoch)
                        val stamp = formatTimeNow()
                        _uiState.update { state ->
                            state.copy(
                                unifiedTasksSnapshot = state.unifiedTasksSnapshot.copy(
                                    googleState = state.unifiedTasksSnapshot.googleState.copy(
                                        connected = true,
                                        isSyncing = false,
                                        needsOAuthSetup = false,
                                        status = when {
                                            firstError?.isOffline == true -> GoogleTasksConnectionStatus.OFFLINE
                                            firstError?.isAuthExpired == true -> GoogleTasksConnectionStatus.TOKEN_EXPIRED
                                            else -> GoogleTasksConnectionStatus.CONNECTED
                                        },
                                        lastSyncedLabel = stamp,
                                        lastSyncedEpochMs = if (firstError == null) nowEpoch else state.unifiedTasksSnapshot.googleState.lastSyncedEpochMs,
                                        taskLists = lists,
                                        errorDetail = firstError?.message.orEmpty(),
                                        statusMessage = firstError?.message
                                            ?: "Synced ${allLive.size} task(s) from ${selectedLists.size}/${lists.size} list(s)",
                                    ),
                                ),
                            )
                        }
                        refreshUnifiedTasks()
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                setGoogleAuthStatus("Sync error: ${t.message ?: t.javaClass.simpleName}")
            }
        }
    }

    fun toggleGoogleTaskListSelection(listId: String) {
        val gc = googleTasksClient ?: return
        var selectedIds: Set<String> = emptySet()
        _uiState.update { state ->
            val currentLists = state.unifiedTasksSnapshot.googleState.taskLists
            val nextLists = currentLists.map {
                if (it.id == listId) it.copy(selected = !it.selected) else it
            }
            selectedIds = nextLists.filter { it.selected }.map { it.id }.toSet()
            state.copy(
                unifiedTasksSnapshot = state.unifiedTasksSnapshot.copy(
                    googleState = state.unifiedTasksSnapshot.googleState.copy(taskLists = nextLists),
                ),
            )
        }
        gc.saveSelectedListIds(selectedIds)
        if (!gc.getCachedToken().isNullOrBlank()) {
            syncGoogleTasksNow()
        }
    }

    fun createUnifiedTask(
        title: String,
        notes: String = "",
        pushToGoogle: Boolean = true,
        proofRequired: Boolean = false,
        dueLabel: String = "",
        dueMs: Long? = null,
        durationMinutes: Int = TaskFocusPreset.MCQ_SPRINT.defaultMinutes,
        role: CalendarRole = CalendarRole.DEEP_STUDY,
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        val currentGoogle = _uiState.value.unifiedTasksSnapshot.googleState
        val targetList = currentGoogle.taskLists.firstOrNull { it.selected }
            ?: currentGoogle.taskLists.firstOrNull()
        viewModelScope.launch {
            val (_, remoteNote) = agendaController.createLocalOrRemoteTask(
                title = cleanTitle,
                notes = notes,
                dueLabel = dueLabel,
                dueMs = dueMs,
                durationMinutes = durationMinutes,
                role = role,
                proofRequired = proofRequired,
                pushToGoogle = pushToGoogle,
                targetListId = targetList?.id,
                targetListTitle = targetList?.title,
            )
            refreshUnifiedTasks()
            emitSnackbar("Added task: $cleanTitle$remoteNote")
        }
    }

    fun createAgendaTask(
        title: String,
        notes: String = "",
        dueDate: java.time.LocalDate? = null,
        localTimeOfDay: String = "",
        durationMinutes: Int = TaskFocusPreset.MCQ_SPRINT.defaultMinutes,
        role: CalendarRole = CalendarRole.DEEP_STUDY,
        proofRequired: Boolean = false,
        includedInHabitat: Boolean = true,
        pushToGoogle: Boolean = false,
        targetListId: String? = null,
        targetListTitle: String? = null,
        showOnCalendar: Boolean = false,
        targetCalendar: CalendarChannel? = null,
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        val calSnap = _uiState.value.calendarSnapshot
        val resolvedTargetCal = targetCalendar ?: calSnap.resolvedDefaultWriteChannel
        viewModelScope.launch {
            val (_, remoteNote) = agendaController.createLocalOrRemoteTask(
                title = cleanTitle,
                notes = notes,
                dueLabel = "",
                dueMs = null,
                dueDate = dueDate,
                localTimeOfDay = localTimeOfDay,
                durationMinutes = durationMinutes,
                role = role,
                proofRequired = proofRequired,
                includedInHabitat = includedInHabitat,
                pushToGoogle = pushToGoogle,
                targetListId = targetListId,
                targetListTitle = targetListTitle,
                showOnCalendar = showOnCalendar,
                targetCalendar = resolvedTargetCal,
                writeCalendarEnabled = calSnap.writeTasksToCalendar,
            )
            refreshUnifiedTasks()
            emitSnackbar("Added: $cleanTitle$remoteNote")
        }
    }

    fun updateAgendaTask(
        existing: UnifiedTaskItem,
        title: String,
        notes: String,
        dueDate: java.time.LocalDate?,
        localTimeOfDay: String,
        durationMinutes: Int,
        role: CalendarRole,
        proofRequired: Boolean,
        includedInHabitat: Boolean,
        showOnCalendar: Boolean,
        targetCalendar: CalendarChannel? = null,
    ) {
        val calSnap = _uiState.value.calendarSnapshot
        val resolvedCal = targetCalendar
            ?: calSnap.channels.firstOrNull { it.stableKey == existing.linkedCalendarKey }
            ?: calSnap.resolvedDefaultWriteChannel
        viewModelScope.launch {
            val syncErr = agendaController.updateTaskDetails(
                existing = existing,
                title = title,
                notes = notes,
                dueDate = dueDate,
                localTimeOfDay = localTimeOfDay,
                durationMinutes = durationMinutes,
                role = role,
                proofRequired = proofRequired,
                includedInHabitat = includedInHabitat,
                showOnCalendar = showOnCalendar,
                targetCalendar = resolvedCal,
                writeCalendarEnabled = calSnap.writeTasksToCalendar,
            )
            refreshUnifiedTasks()
            emitSnackbar(if (syncErr == null) "Updated: $title" else "Saved locally ($syncErr)")
        }
    }

    fun moveTaskToTomorrow(item: UnifiedTaskItem) {
        val tomorrow = java.time.LocalDate.now(java.time.ZoneId.systemDefault()).plusDays(1)
        val role = CalendarRole.entries.firstOrNull { it.name == item.assignedRole } ?: CalendarRole.PERSONAL
        updateAgendaTask(
            existing = item,
            title = item.title,
            notes = item.notes,
            dueDate = tomorrow,
            localTimeOfDay = item.localTimeOfDay,
            durationMinutes = item.durationMinutes,
            role = role,
            proofRequired = item.proofRequired,
            includedInHabitat = item.includedInHabitat,
            showOnCalendar = item.showOnCalendar,
        )
    }

    fun toggleTaskProofRequired(item: UnifiedTaskItem) {
        viewModelScope.launch {
            val current = agendaController.loadTaskById(item.id) ?: item
            agendaController.upsertTask(current.copy(proofRequired = !current.proofRequired))
            refreshUnifiedTasks()
        }
    }

    fun deleteAgendaTask(item: UnifiedTaskItem) {
        viewModelScope.launch {
            val err = agendaController.softDeleteTask(item)
            refreshUnifiedTasks()
            emitSnackbar(if (err == null) "Deleted: ${item.title}" else "Deleted locally (${err.take(36)})")
        }
    }

    fun undoTaskCompletionOrSkip(item: UnifiedTaskItem) {
        viewModelScope.launch {
            val current = agendaController.loadTaskById(item.id) ?: item
            agendaController.upsertTask(current.copy(status = UnifiedTaskStatus.OPEN))
            agendaController.patchGoogleTaskCompletion(current, completed = false)
            refreshUnifiedTasks()
            emitSnackbar("Restored: ${item.title}")
        }
    }

    fun bulkUpdateAgendaTasks(
        taskIds: Set<String>,
        transform: (UnifiedTaskItem) -> UnifiedTaskItem,
        message: String,
    ) {
        if (taskIds.isEmpty()) return
        viewModelScope.launch {
            agendaController.bulkUpdateTasks(taskIds, transform)
            refreshUnifiedTasks()
            emitSnackbar(message)
        }
    }

    fun toggleUnifiedTaskIncluded(taskId: String, included: Boolean) {
        viewModelScope.launch {
            val existing = agendaController.loadTaskById(taskId) ?: return@launch
            agendaController.upsertTask(existing.copy(includedInHabitat = included))
            refreshUnifiedTasks()
        }
    }

    fun updateUnifiedTaskPreset(taskId: String, preset: TaskFocusPreset, customMinutes: Int? = null) {
        val minutes = (customMinutes ?: preset.defaultMinutes).coerceIn(5, 240)
        viewModelScope.launch {
            val existing = agendaController.loadTaskById(taskId) ?: return@launch
            agendaController.upsertTask(existing.copy(focusPreset = preset, durationMinutes = minutes))
            refreshUnifiedTasks()
        }
    }

    fun armUnifiedTask(item: UnifiedTaskItem) {
        val clamped = item.durationMinutes.coerceIn(5, 240)
        _uiState.update { state ->
            val evt = newEvent(
                type = "TASK_ARMED",
                title = "Armed: ${item.title}",
                origin = LedgerOrigin.USER,
                eventType = LedgerEventType.GOLD,
                note = "${clamped}m · ${item.focusPreset.label}",
            )
            state.copy(
                selectedDurationMinutes = clamped,
                activeCurboxProfile = CurboxProfile.STUDY,
                cameraProofTargetId = item.id,
                ledger = listOf(evt) + state.ledger,
            )
        }
        emitSnackbar("Armed ${clamped}m (${item.focusPreset.label}) for ${item.title}")
    }

    fun completeUnifiedTask(item: UnifiedTaskItem) {
        if (tasksDatabase == null) return
        viewModelScope.launch {
            val current = agendaController.loadTaskById(item.id) ?: item
            // Strict Proof-Gated Done: cannot claim +12g without AI_VERIFIED on proof-required tasks
            if (!AgendaRepository.canCompleteTaskForReward(current)) {
                emitSnackbar("AI proof required — verify photo before claiming +12${unit()}")
                openCameraProofForTask(current.id)
                return@launch
            }
            val firstClaim = !current.rewardClaimed
            agendaController.upsertTask(
                current.copy(status = UnifiedTaskStatus.COMPLETED, rewardClaimed = true),
            )
            agendaController.applyCalendarCompletionBehavior(
                item = current,
                behavior = _uiState.value.calendarSnapshot.completionBehavior,
                calendarSnapshot = _uiState.value.calendarSnapshot,
            )
            val syncErr = agendaController.patchGoogleTaskCompletion(item, completed = true)
            if (syncErr != null) {
                emitSnackbar("Done locally (Google sync: ${syncErr.take(36)})")
            }
            if (firstClaim) {
                _uiState.update { state ->
                    val (lvl, xp, max) = applyXp(state.level, state.xp + 25, state.xpToNextLevel)
                    val evt = newEvent(
                        type = "TASK_DONE",
                        title = "Completed: ${item.title}",
                        origin = LedgerOrigin.USER,
                        eventType = LedgerEventType.GOLD,
                        note = item.source.label,
                        deltas = LedgerDeltas(gold = 12, xp = 25),
                    )
                    state.copy(
                        gold = state.gold + 12,
                        level = lvl,
                        xp = xp,
                        xpToNextLevel = max,
                        ledger = listOf(evt) + state.ledger,
                    )
                }
                emitSnackbar("Completed ${item.title} (+12${unit()})")
            } else {
                emitSnackbar("Marked done: ${item.title}")
            }
            refreshUnifiedTasks()
        }
    }

    fun skipUnifiedTask(item: UnifiedTaskItem) {
        if (tasksDatabase == null) return
        viewModelScope.launch {
            val current = agendaController.loadTaskById(item.id) ?: item
            agendaController.upsertTask(current.copy(status = UnifiedTaskStatus.SKIPPED))
            refreshUnifiedTasks()
            emitSnackbar("Skipped: ${item.title}")
        }
    }

    /** Defers a task's due timestamp by +1 day (used by configurable swipe-left gesture & single-tap action). */
    fun deferUnifiedTaskOneDay(item: UnifiedTaskItem) {
        if (tasksDatabase == null) return
        viewModelScope.launch {
            val current = agendaController.loadTaskById(item.id) ?: item
            val baseMs = current.dueMs ?: System.currentTimeMillis()
            val nextMs = baseMs + 86_400_000L
            val nextLabel = java.time.Instant.ofEpochMilli(nextMs)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDate()
                .format(java.time.format.DateTimeFormatter.ofPattern("MMM d"))
            agendaController.upsertTask(current.copy(dueMs = nextMs, dueLabel = nextLabel))
            refreshUnifiedTasks()
            emitSnackbar("Deferred +1 day: ${current.title}")
        }
    }

    /** Stores last removed task for safe Undo restore (WCAG 2.5.2 slip-safe reversible gesture). */
    private var lastDeletedTaskBackup: UnifiedTaskItem? = null

    fun deleteUnifiedTaskWithUndo(item: UnifiedTaskItem) {
        if (tasksDatabase == null) return
        viewModelScope.launch {
            val current = agendaController.loadTaskById(item.id) ?: item
            lastDeletedTaskBackup = current
            agendaController.upsertTask(current.copy(status = UnifiedTaskStatus.SKIPPED))
            refreshUnifiedTasks()
            emitSnackbar("Removed: ${current.title} (tap Undo in Tasks)")
        }
    }

    fun restoreLastDeletedTask() {
        val backup = lastDeletedTaskBackup ?: return
        if (tasksDatabase == null) return
        viewModelScope.launch {
            agendaController.upsertTask(backup.copy(status = UnifiedTaskStatus.OPEN))
            lastDeletedTaskBackup = null
            refreshUnifiedTasks()
            emitSnackbar("Restored: ${backup.title}")
        }
    }

    /** Local-only overlay marking a Calendar event Attended/Done in Habitat (NEVER mutates phone calendar). */
    fun markCalendarEventAttended(event: CalendarEventItem) {
        if (tasksDatabase == null) return
        val taskId = "calev_${event.id}"
        viewModelScope.launch {
            val existing = agendaController.loadTaskById(taskId)
            val next = (existing ?: eventToOverlayTask(event, taskId)).copy(
                status = UnifiedTaskStatus.COMPLETED,
                includedInHabitat = false,
            )
            agendaController.upsertTask(next)
            refreshUnifiedTasks()
            emitSnackbar("Marked attended: ${event.title}")
        }
    }

    /** Local-only overlay skipping a Calendar event today (NEVER mutates phone calendar). */
    fun skipCalendarEventToday(event: CalendarEventItem) {
        if (tasksDatabase == null) return
        val taskId = "calev_${event.id}"
        viewModelScope.launch {
            val existing = agendaController.loadTaskById(taskId)
            val next = (existing ?: eventToOverlayTask(event, taskId)).copy(
                status = UnifiedTaskStatus.SKIPPED,
                includedInHabitat = false,
            )
            agendaController.upsertTask(next)
            refreshUnifiedTasks()
            emitSnackbar("Skipped today: ${event.title}")
        }
    }

    fun pinCalendarEventAsTask(event: CalendarEventItem) {
        if (tasksDatabase == null) return
        val taskId = "calev_${event.id}"
        viewModelScope.launch {
            val existing = agendaController.loadTaskById(taskId)
            val isNowIncluded = if (existing != null) {
                val toggled = !existing.includedInHabitat
                agendaController.upsertTask(existing.copy(includedInHabitat = toggled, status = UnifiedTaskStatus.OPEN))
                toggled
            } else {
                agendaController.upsertTask(eventToOverlayTask(event, taskId).copy(includedInHabitat = true))
                true
            }
            refreshUnifiedTasks()
            emitSnackbar(if (isNowIncluded) "Pinned to Focus: ${event.title}" else "Unpinned: ${event.title}")
        }
    }

    private fun eventToOverlayTask(event: CalendarEventItem, taskId: String): UnifiedTaskItem = UnifiedTaskItem(
        id = taskId,
        source = TaskItemSource.CALENDAR_EVENT,
        externalId = event.id,
        listId = event.calendarId,
        listTitle = event.calendarName,
        title = event.title,
        notes = event.description,
        dueLabel = event.timeLabel,
        dueMs = event.startMs.takeIf { it > 0L },
        durationMinutes = event.durationMinutes.coerceIn(5, 240),
        focusPreset = agendaController.defaultPresetForMinutes(event.durationMinutes),
        assignedRole = event.role.name,
        includedInHabitat = true,
        status = UnifiedTaskStatus.OPEN,
    )

    private fun formatTimeNow(): String = VM_TIME_FMT.format(LocalTime.now())

    fun onCleared() {
        stopTicker()
        cooldownJob?.cancel()
    }

    private companion object {
        val VM_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault())
        val VM_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    }
}

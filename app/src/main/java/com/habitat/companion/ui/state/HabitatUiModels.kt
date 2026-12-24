package com.habitat.companion.ui.state

import androidx.compose.runtime.Immutable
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.random.Random
import com.habitat.companion.feature.rpg.BossGenerator
import com.habitat.companion.feature.rpg.GeneratedEncounter
import com.habitat.companion.feature.rpg.RiteCatalog
import com.habitat.companion.feature.rpg.RiteId
import com.habitat.companion.feature.tasks.CalendarSnapshot
import com.habitat.companion.feature.tasks.CalendarWeekLoad
import com.habitat.companion.feature.tasks.NoOpCalendarRepository
import com.habitat.companion.feature.tasks.UnifiedTasksSnapshot

// --- Core Focus & Domain Enums (Tab IDs live in HabitatContracts.kt as HabitatTabId) ---

/** Lifecycle states of an active focus session driving timer UI, stakes, and Curbox lock orchestration. */
enum class FocusState(val label: String) {
    IDLE("Ready"),
    ARMED("Locking In"),
    ACTIVE("Focusing"),
    PAUSED("Paused"),
    HIGH_STAKES("High Stakes"),
    COMPLETE("Complete"),
    BROKEN("Broken"),
}

enum class FocusGlyph(val label: String) {
    SHIELD("Shield"),
    FLAME("Flame"),
    SPRINT("Sprint"),
    LOCK("Lock"),
}

enum class CurboxProfile(val id: String, val label: String, val summary: String, val glyph: FocusGlyph) {
    LIGHT("light", "Light", "Social soft-cap · Calls & banking open", FocusGlyph.SHIELD),
    STUDY("study", "Study", "Lecture & MCQ apps allowed · Reels blocked", FocusGlyph.SPRINT),
    STRICT("strict", "Strict", "Hard lock · Only Study + Banking exempt", FocusGlyph.LOCK),
    SLEEP("sleep", "Sleep", "Evening grayscale + bedtime curtain", FocusGlyph.FLAME),
}

enum class EscalationMode(val label: String) {
    PER_TYPE("Per Pass Type"),
    SHARED_POOL("Shared Pool"),
}

enum class PassType(val id: String, val label: String, val baseCost: Int) {
    DAY("day_pass", "Day Pass", 150),
    HOUR("hour_pass", "1-Hour Pass", 40),
}

enum class CurboxConnectionState(val label: String) {
    CONNECTED_V7("Connected · API v7"),
    PERMISSION_NEEDED("Permission Needed"),
    DISCONNECTED("Disconnected"),
}

enum class CurboxFlavor(val label: String) {
    GITHUB("GitHub"),
    PLAY_STORE("Play Store"),
}

enum class TargetCategory(val label: String) {
    FOCUS("Focus Groups"),
    APP_BLOCKER("App Blocker Groups"),
    GRAYSCALE("Grayscale Groups"),
    KEYWORDS("Keyword Groups"),
    GLOBAL("Global Controls"),
}

enum class TargetStatus { ENABLED, PAUSED, OFF }

enum class LedgerOrigin { USER, SANDBOX, SYSTEM }

enum class DeltaTone { POSITIVE, WARNING, DANGER, NEUTRAL }

enum class LedgerEventType(val label: String) {
    GOLD("Gold"),
    STAKE("Stake"),
    SHOP("Shop"),
    CURBOX("Curbox"),
    PROOF("Proof"),
    SYNC("Sync"),
    BOSS("Boss"),
    CALENDAR("Calendar"),
}

enum class SyncStatus(val label: String) {
    LOCAL_ONLY("Local"),
    QUEUED("Queued"),
    SYNCED("Synced"),
}

enum class SyncUiState(val label: String) {
    STANDALONE("Standalone"),
    READY("Ready"),
    SYNCING("Syncing"),
    CONFLICT_REVIEW("Conflict"),
    OFFLINE("Offline"),
}

enum class SyncTransportMode(val label: String, val subtitle: String) {
    MANUAL_FILE("Manual File", "Export / Import signed .jsonl snapshot"),
    WATCHED_FOLDER_SYNCTHING("Syncthing Folder", "Watch shared folder for peer deltas"),
    LAN_PEER_PLANNED("LAN Peer", "Instant encrypted Wi-Fi sync (NsdManager + AES-GCM)"),
}

enum class PluginStatus(val label: String) {
    ACTIVE("Active"),
    NEEDS_SETUP("Needs Setup"),
    STUB("Stub"),
}

// --- Immutable Domain Models ---

@Immutable
data class FocusLoadout(
    val id: String,
    val label: String,
    val durationMinutes: Int,
    val breakMinutes: Int,
    val glyph: FocusGlyph,
    val curboxProfile: CurboxProfile,
    val highStakesRecommended: Boolean = false,
)

@Immutable
data class DailyBounty(
    val id: String,
    val title: String,
    val subtitle: String,
    val rewardGold: Int,
    val rewardXp: Int,
    val progress: Int,
    val target: Int,
    val isFlagship: Boolean = false,
    val claimed: Boolean = false,
)

@Immutable
data class WeeklyBoss(
    val name: String = "Singularity",
    val maxHp: Int = 900,
    val currentHp: Int = 620,
    val bonusChestGold: Int = 180,
    val chestClaimed: Boolean = false,
    val lastHitTimestamp: Long = 0L,
    val seed: Long = 0L,
    val difficulty: BossDifficulty = BossDifficulty.STANDARD,
    val relicPointsDrop: Int = 1,
    val scalingFormulaText: String = "",
    val weaknessRiteId: RiteId = RiteId.RITE_IGNITION,
    val audioProfile: BossAudioProfile = BossAudioProfile.COSMIC_MONOLITH,
    val tier: EnemyTier = EnemyTier.WEEKLY_BOSS,
) {
    val hpFraction: Float
        get() = if (maxHp <= 0) 0f else (currentHp.toFloat() / maxHp.toFloat()).coerceIn(0f, 1f)
    val defeated: Boolean get() = currentHp <= 0
}

@Immutable
data class PermanentUpgrade(
    val id: String,
    val title: String,
    val description: String,
    val level: Int,
    val maxLevel: Int,
    val baseCost: Int,
) {
    val nextCost: Int get() = baseCost + level * 45
    val maxed: Boolean get() = level >= maxLevel
}

@Immutable
data class ProofStamp(
    val id: String,
    val label: String,
    val timeLabel: String,
    val verified: Boolean,
)

@Immutable
data class ScheduleBlock(
    val id: String,
    val label: String,
    val windowLabel: String,
    val profile: CurboxProfile,
    val enabled: Boolean,
)

@Immutable
data class PairedDevice(
    val id: String,
    val name: String,
    val roleLabel: String,
    val lastSeenLabel: String,
    val online: Boolean,
)

@Immutable
data class SessionReceipt(
    val eventId: String,
    val durationMinutes: Int,
    val loadoutLabel: String,
    val comboMultiplier: Double,
    val stakeOutcome: String,
    val bossDamage: Int,
    val goldDelta: Int,
    val xpDelta: Int,
    val timestampLabel: String,
    val parkedThoughts: List<ParkedThought> = emptyList(),
)

@Immutable
data class GesturesMotionPrefs(
    val swipeMainTabsEnabled: Boolean = true,
    val swipeSubTabsEnabled: Boolean = true,
    val tabTransitionStyle: String = "ELASTIC_SLIDE",
    val tabIndicatorStyle: String = "RUBBER_BAND_PILL",
    val tabSwitchSpeed: String = "BALANCED",
    val animateTabOnTap: Boolean = true,
    val wrapAroundTabs: Boolean = false,
    val buttonPhysicsProfile: String = "MAGNETIC_VIBRANT",
    val touchPointRimGlowEnabled: Boolean = true,
    val neighborMagneticRippleEnabled: Boolean = true,
    val lockedShakeEnabled: Boolean = true,
    val homePullDownAction: String = "QUICK_COMMAND",
    val topStripSwipeAction: String = "QUICK_COMMAND",
    val tabDoubleTapAction: String = "SCROLL_TOP_OR_RESET",
    val tabLongPressAction: String = "QUICK_ACTION",
    val bossStageVerticalSwipeEnabled: Boolean = true,
    val taskSwipeRightAction: String = "COMPLETE",
    val taskSwipeLeftAction: String = "DEFER_ONE_DAY",
    val showGestureHints: Boolean = true,
    val swipeResistance: Float = 1.0f,
    val springSnappiness: String = "BALANCED",
    val parallaxDepth: Float = 0.55f,
    val tiltIntensity: Float = 0.70f,
    val buttonPressDepth: Float = 0.94f,
    val reboundBounce: Float = 0.65f,
    val magneticPullDp: Float = 4.0f,
    val vibranceRimGlow: Float = 0.85f,
    // STRICTLY PER-DEVICE (never synced!)
    val edgeGuardDp: Int = 28,
)

@Immutable
data class FocusSession(
    val groupName: String,
    val loadoutLabel: String,
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val stake: Int,
    val glyph: FocusGlyph = FocusGlyph.SHIELD,
    val paused: Boolean = false,
    val launcherMode: FocusLauncherMode = FocusLauncherMode.LOCAL_TIMER,
) {
    val progress: Float
        get() = if (totalSeconds > 0) {
            (totalSeconds - remainingSeconds).toFloat() / totalSeconds.toFloat()
        } else {
            0f
        }
}

@Immutable
data class CoinBoost(
    val multiplier: Double,
    val remainingMinutes: Int,
) {
    val formattedRemaining: String
        get() {
            val h = remainingMinutes / 60
            val m = remainingMinutes % 60
            return if (h > 0) "${h}h ${m}m" else "${m}m"
        }

    fun shortLabel(appliesToXp: Boolean): String {
        val scope = if (appliesToXp) "Gold + XP" else "Gold only"
        val mult = if (multiplier == 2.0) "2.0×" else "1.5×"
        return "$mult · $formattedRemaining · $scope"
    }
}

@Immutable
data class ActivePass(
    val type: PassType,
    val pausedCount: Int,
    val untilLabel: String,
)

@Immutable
data class FrogQuest(
    val title: String?,
    val isBoss: Boolean = false,
    val completedToday: Boolean = false,
    val lastRewardSummary: String? = null,
)

@Immutable
data class RewardBurstEvent(
    val id: Long,
    val title: String,
    val goldDelta: Int,
    val xpDelta: Int,
    val isGolden: Boolean = false,
)

@Immutable
data class CurboxTarget(
    val id: String,
    val name: String,
    val category: TargetCategory,
    val status: TargetStatus,
    val pausedByPass: PassType? = null,
    val heldByPasses: Set<PassType> = emptySet(),
    val pausedUntilLabel: String? = null,
    val includeInHourPass: Boolean = true,
    val includeInDayPass: Boolean = true,
    val isOptional: Boolean = false,
    val note: String? = null,
    val isUiHiderGlobal: Boolean = false,
)

@Immutable
data class UiHiderScript(
    val id: String,
    val name: String,
    val targetApp: String,
    val active: Boolean,
)

@Immutable
data class LedgerDeltas(
    val minutes: Int = 0,
    val gold: Int = 0,
    val xp: Int = 0,
    val hp: Int = 0,
    val debtMinutes: Int = 0,
    val stakeGold: Int = 0,
) {
    fun nonZeroPills(): List<Pair<String, DeltaTone>> = buildList {
        if (minutes != 0) add((if (minutes > 0) "+${minutes}m" else "${minutes}m") to DeltaTone.NEUTRAL)
        if (gold != 0) add((if (gold > 0) "+${gold}g" else "${gold}g") to if (gold > 0) DeltaTone.POSITIVE else DeltaTone.WARNING)
        if (xp != 0) add((if (xp > 0) "+${xp} XP" else "${xp} XP") to DeltaTone.POSITIVE)
        if (hp != 0) add((if (hp > 0) "+${hp} HP" else "${hp} HP") to if (hp > 0) DeltaTone.POSITIVE else DeltaTone.DANGER)
        if (debtMinutes != 0) add((if (debtMinutes > 0) "+${debtMinutes}m debt" else "${debtMinutes}m debt") to if (debtMinutes < 0) DeltaTone.POSITIVE else DeltaTone.WARNING)
        if (stakeGold != 0) add((if (stakeGold > 0) "+${stakeGold}g stake" else "${stakeGold}g stake") to if (stakeGold > 0) DeltaTone.POSITIVE else DeltaTone.DANGER)
    }
}

@Immutable
data class LedgerEvent(
    val id: String,
    val timestampLabel: String,
    val timestampMs: Long,
    val type: String,
    val title: String,
    val origin: LedgerOrigin,
    val schemaVersion: Int = 2,
    val note: String? = null,
    val isUnknownFuture: Boolean = false,
    val deltas: LedgerDeltas = LedgerDeltas(),
    val eventId: String = id,
    val deviceId: String = "s21fe",
    val lamportSeq: Long = 1L,
    val timestampUtc: String = formatUtc(timestampMs),
    val eventType: LedgerEventType = LedgerEventType.GOLD,
    val goldDelta: Int = deltas.gold,
    val payloadSummary: String = note ?: title,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
) {
    fun toPrettyJson(): String {
        val noteField = if (!note.isNullOrBlank()) ",\n  \"note\": \"${escapeJson(note)}\"" else ""
        val futureField = if (isUnknownFuture) ",\n  \"preservedPayload\": {\"deck\": \"Neuro\", \"cards\": 48}" else ""
        return """
            |{
            |  "eventId": "$eventId",
            |  "deviceId": "$deviceId",
            |  "lamportSeq": $lamportSeq,
            |  "timestampUtc": "$timestampUtc",
            |  "category": "${eventType.name}",
            |  "type": "$type",
            |  "syncStatus": "${syncStatus.name}",
            |  "goldDelta": $goldDelta,
            |  "payloadSummary": "${escapeJson(payloadSummary)}"$noteField$futureField
            |}
        """.trimMargin()
    }
}

@Immutable
data class SnackbarMessage(
    val id: Long,
    val text: String,
    val actionLabel: String? = null,
    val isUndoCancelFocus: Boolean = false,
)

@Immutable
data class PluginToggleState(
    val focusRewards: Boolean = true,
    val eatTheFrog: Boolean = true,
    val passEscalation: Boolean = true,
    val focusStakes: Boolean = true,
    val developerSandbox: Boolean = false,
    val photoProofGate: Boolean = true,
    val movementBounty: Boolean = true,
)

@Immutable
data class InventoryGroup(
    val id: String,
    val label: String,
    val quantity: Int,
)

@Immutable
data class HabitatUiState(
    // Responsive Preview Viewport & Edge-State Mode
    val previewViewport: PreviewViewport = PreviewViewport.AUTO,
    val previewStateMode: PreviewStateMode = PreviewStateMode.NORMAL,
    val selectedIconVariant: BrandIconVariant = BrandIconVariant.H_MATRIX_NODE,
    val accessibility: AccessibilityConfig = AccessibilityConfig(),

    // Theme Tone, Preset & Polarity
    val themeSourceMode: ThemeSourceMode = ThemeSourceMode.MANUAL,
    val themeTone: ThemeTone = ThemeTone.STANDARD,
    val themePreset: ThemePreset = ThemePreset.PAPER,
    val polarity: ThemePolarity = ThemePolarity.LIGHT,
    val amoledInk: Boolean = false,
    val cardOpacityOverride: Float? = null,
    val customPalette: CustomHexPalette? = null,
    val allowLightThemes: Boolean = true,
    val randomizerLocks: RandomizerLocks = RandomizerLocks(),
    val randomizerHistory: List<ThemeRollSnapshot> = emptyList(),
    val lastSeedCode: String = "#0E14",
    val scheduledNextWeekBossIndex: Int? = null,

    // Customizable Bottom Bar & Rail Navigation
    val navigationConfig: NavigationConfig = NavigationConfig(),
    val settingsCategory: SettingsCategory = SettingsCategory.CURBOX,

    // Live Feel & Layout Customization
    val motionPreset: MotionPreset = MotionPreset.SNAPPY,
    val buttonJiggleTiltEnabled: Boolean = false,
    val shapeProfile: ShapeProfile = ShapeProfile.SOFT,
    val surfaceStyle: SurfaceStyle = SurfaceStyle.TONAL,
    val accentIntensity: AccentIntensity = AccentIntensity.SUBTLE,
    val hapticsLevel: HapticsLevel = HapticsLevel.SUBTLE,
    val densityPreset: DensityPreset = DensityPreset.COMFORTABLE,
    val uiDensity: UiDensity = UiDensity.REGULAR,
    val dockStyle: DockStyle = DockStyle.FLOATING_PILL,
    val heroTopStat: HeroTopStat = HeroTopStat.GOLD,
    val dotMatrixPattern: DotMatrixPattern = DotMatrixPattern.OFF,
    val dotMatrixIntensity: DotMatrixIntensity = DotMatrixIntensity.SUBTLE,
    val touchRipplesEnabled: Boolean = false,
    val ambientDriftEnabled: Boolean = false,
    val breathingEnabled: Boolean = false,
    val bossAudioEnabled: Boolean = false,
    val bossAudioMuted: Boolean = true,
    val bossAudioGain: Float = 0.22f,
    val monochromeSettingsIcons: Boolean = false,
    val replayArtTriggerKey: Long = 0L,
    val lastCreakPulse: CreakPulseEvent? = null,
    // Phase 6 expressive physics & truth-locked Home/Preview toggles
    val bumTimeShowArt: Boolean = true,
    val homeCardArtSource: HomeCardArtSource = HomeCardArtSource.ARCHIVAL_FOCUS_ART,
    val showBossCardOnHome: Boolean = false,
    val motionCalibration: String = "EXPRESSIVE",
    val bounceIntensity: Float = 0.72f,
    val shapeMorphAmount: Float = 0.72f,
    val colorVibrancy: Float = 0.70f,
    val cornerRoundness: Float = 0.65f,
    // Phase 8 Metrolist-grade appearance, chrome, particles & physics
    val themeDisplayMode: String = "AUTO",
    val paletteStyleMode: String = "EXPRESSIVE",
    val colorsFromArtwork: Boolean = false,
    val materialYouEnabled: Boolean = false,
    val seedHexOverride: String? = null,
    val typographyPairing: String = "EDITORIAL_MIXED",
    val bossArtColorMode: String = "FOLLOW_APP_THEME",
    val actionsAtBottom: Boolean = false,
    val navigationChromeStyle: String = "FLOATING_PILL",
    val floatingLiveFocusBarEnabled: Boolean = true,
    val liveFocusCookieShape: Boolean = true,
    val liveFocusRotateActive: Boolean = true,
    val liveFocusProgressRing: Boolean = true,
    val immersiveHeroEnabled: Boolean = false,
    val homeArtOpacity: Float = 0.50f,
    val cornerShapeFamily: String = "SQUIRCLE",
    val groupedStackGap: String = "TIGHT_2DP",
    val surfaceContrast: String = "OUTLINED_INK",
    val monochromeControls: Boolean = false,
    val sliderStyle: String = "STANDARD",
    val sliderThicknessDp: Float = 4f,
    val particleBurstMode: String = "SUBTLE",
    val transitionStyle: String = "TELEPORT_MORPH",
    val magneticPullDepth: Float = 0.68f,
    val springBounceDamping: Float = 0.48f,
    val transitionSpeed: Float = 1.0f,
    val hapticStrength: String = "CRISP",
    val bossIdleAmplitude: Float = 0.75f,
    val bossHitReactionIntensity: Float = 0.85f,
    val artAnimationsEnabled: Boolean = true,
    // Phase 10 grouped gestures, transitions & 120Hz button physics (avoids JVM 255-arg constructor limit)
    val gesturesMotion: GesturesMotionPrefs = GesturesMotionPrefs(),
    val landscapeScaling: Boolean = false,
    val customFontPath: String? = null,
    val customFontDisplayName: String? = null,
    val themeUndoStack: List<com.habitat.companion.core.theme.ThemeUndoSnapshot> = emptyList(),
    val themeLockPolarity: Boolean = false,

    // Rites, Branch Resonance, Bestiary & Calendar (PREVIEW_ONLY mock snapshot)
    val activeRiteId: RiteId? = null,
    val unlockedRiteIds: Set<RiteId> = setOf(RiteId.RITE_IGNITION, RiteId.RITE_STILL_VIGIL),
    val branchResonance: Map<String, Float> = mapOf(
        "DEPTH" to 0.42f,
        "VEIL" to 0.28f,
        "REAPER" to 0.36f,
        "CRAFT" to 0.22f,
    ),
    val calendarSnapshot: CalendarSnapshot = NoOpCalendarRepository.loadSnapshot(CalendarWeekLoad.NORMAL),
    val bestiaryFilter: BestiaryFilter = BestiaryFilter.ALL,

    // Focus Pill Instrument Config, Pixel Frame & Unlocked Add-Ons
    val homeSpotlightMode: HomeSpotlightMode = HomeSpotlightMode.FOCUS_FIRST,
    val frameSourceMode: FrameSourceMode = FrameSourceMode.FOLLOW_THEME,
    val focusPillConfig: FocusPillConfig = FocusPillConfig(),
    val frameConfig: FrameConfig = FrameConfig(),
    val customizeTab: CustomizeTab = CustomizeTab.BOSS_THEMES,
    val unlockedFaces: Set<MatrixFace> = setOf(MatrixFace.HOURGLASS_SAND, MatrixFace.PIXEL_RING, MatrixFace.STATE_GLYPH),
    val unlockedDotShapes: Set<DotShape> = setOf(DotShape.PIXEL_SQUARE, DotShape.CIRCLE),
    val equippedPalette: DotMatrixPalettePreset = DotMatrixPalettePreset.NOTHING_MONO,
    val unlockedPalettes: Set<DotMatrixPalettePreset> = setOf(
        DotMatrixPalettePreset.NOTHING_MONO,
        DotMatrixPalettePreset.ABYSSAL_BONE,
        DotMatrixPalettePreset.SAKURA_INK,
        DotMatrixPalettePreset.ABYSSAL_ROSE,
        DotMatrixPalettePreset.NEON_BLOSSOM,
        DotMatrixPalettePreset.MILKSHAKE_PASTEL,
    ),
    val equippedRipple: DotMatrixRipplePattern = DotMatrixRipplePattern.CLASSIC_WAVE,
    val unlockedRipples: Set<DotMatrixRipplePattern> = setOf(DotMatrixRipplePattern.CLASSIC_WAVE),
    val lastLoadoutSwitchKey: Long = 0L,

    // Home visibility toggles
    val showStatusBento: Boolean = true,
    val showActiveSignals: Boolean = true,
    val showEatTheFrog: Boolean = true,
    val showStakeStrip: Boolean = true,

    // Focus launcher & state machine
    val defaultFocusLauncher: FocusLauncherMode = FocusLauncherMode.LOCAL_TIMER,
    val requireTaskToEndFocus: Boolean = true,
    val quickDurationPresets: List<Int> = listOf(15, 25, 45, 60, 90),
    val focusPhase: FocusPhase = FocusPhase.FOCUS,
    val focusState: FocusState = FocusState.IDLE,
    val loadouts: List<FocusLoadout> = defaultLoadouts(),
    val selectedLoadoutId: String = "mcq_sprint",

    // Economy, RPG Stats & Vitals
    val gold: Int = 0,
    val burnedGold: Int = 0,
    val level: Int = 1,
    val xp: Int = 0,
    val xpToNextLevel: Int = 360,
    val hp: Int = 100,
    val maxHp: Int = 100,
    val streakDays: Int = 0,
    val comboStep: Int = 0,
    val todayFocusMinutes: Int = 0,
    val lifetimeFocusMinutes: Int = 0,
    val stakeWins: Int = 0,
    val stakeAttempts: Int = 0,
    val debtMinutes: Int = 0,
    val recoveryModeActive: Boolean = false,
    val highStakesEscrowArmed: Boolean = false,
    val contribution30d: List<Float> = defaultContribution30d(),
    val heatmapHistory: List<HeatmapDayCell> = defaultHeatmapHistory(),

    // Appearance & Economy settings
    val resetHour: Int = 4,
    val passConfirmDelaySec: Int = 60,
    val fastPreviewDelay: Boolean = true,
    val frogSwapFee: Int = 15,
    val escalationMode: EscalationMode = EscalationMode.PER_TYPE,
    val coinBoostAppliesToXp: Boolean = false,

    // Pass usage counters
    val dayPassUsesToday: Int = 0,
    val hourPassUsesToday: Int = 0,

    // Focus Hero & Distraction Parking Lot
    val focusGroups: List<String> = listOf("no social", "Deep Study", "Exam Block"),
    val selectedFocusGroup: String = "no social",
    val selectedDurationMinutes: Int = 25,
    val stakeOptions: List<Int> = listOf(0, 10, 25, 50, 100),
    val selectedStake: Int = 25,
    val activeFocus: FocusSession? = null,
    val lastCancelledFocus: FocusSession? = null,
    val curboxFocusSyncActive: Boolean = false,
    val parkedThoughts: List<ParkedThought> = emptyList(),

    // Active Boost, Passes & Inventory
    val activeBoost: CoinBoost? = null,
    val activePasses: List<ActivePass> = emptyList(),
    val inventory: List<InventoryGroup> = listOf(
        InventoryGroup("streak_freeze", "Streak Freeze", 2),
        InventoryGroup("bounty_reroll", "Bounty Reroll", 1),
        InventoryGroup("day_pass", "Day Pass", 1),
    ),

    // RPG Deck: Eat the Frog, 3-Slot Bounties, Weekly Boss + Seals + Bestiary, Skill Tree, Modifiers
    val frog: FrogQuest = FrogQuest(
        title = null,
        isBoss = false,
        completedToday = false,
    ),
    val frogHpFraction: Float = 1f,
    val bounties: List<DailyBounty> = defaultDailyBounties(),
    val bossSlotIndex: Int = 0,
    val bossDifficulty: BossDifficulty = BossDifficulty.STANDARD,
    val weeklyBoss: WeeklyBoss = defaultWeeklyBoss(),
    val bossSeals: List<BossSeal> = defaultBossSeals(),
    val defeatedBossIds: Set<String> = emptySet(),
    val skillTreeNodes: List<SkillTreeNode> = defaultSkillTreeNodes(),
    val skillPoints: Int = 0,
    val urgeParryCount: Int = 0,
    val urgeParryToday: Int = 0,
    val dailyBoostAvailable: Boolean = true,
    val challengeModeActive: Boolean = false,
    val permanentUpgrades: List<PermanentUpgrade> = defaultPermanentUpgrades(),

    // Plugins & Auto-Triggers
    val plugins: PluginToggleState = PluginToggleState(),
    val mcqCount: Int = 0,
    val ankiCardsCount: Int = 0,
    val movementSteps: Int = 0,
    val movementBountyClaimed: Boolean = false,
    val calendarAutoFocusEnabled: Boolean = false,
    val proofStamps: List<ProofStamp> = defaultProofStamps(),
    val schedules: List<ScheduleBlock> = defaultSchedules(),

    // Curbox IPC bridge & Profile Switcher
    val connectionState: CurboxConnectionState = CurboxConnectionState.DISCONNECTED,
    val shizukuGranted: Boolean = false,
    val shizukuState: CurboxShizukuState = CurboxShizukuState.UNKNOWN_OFFLINE,
    val shizukuSnapshot: com.habitat.companion.core.shizuku.ShizukuSnapshot = com.habitat.companion.core.shizuku.ShizukuSnapshot(),
    val shizukuAppInstalled: Boolean = false,
    val calendarAccessState: com.habitat.companion.feature.tasks.calendar.CalendarAccessState = com.habitat.companion.feature.tasks.calendar.CalendarAccessState.NEEDS_PERMISSION,
    val calendarWriteAccessState: com.habitat.companion.feature.tasks.calendar.CalendarAccessState = com.habitat.companion.feature.tasks.calendar.CalendarAccessState.NEEDS_PERMISSION,
    val agendaEntries: List<com.habitat.companion.feature.tasks.AgendaEntry> = emptyList(),
    val lastCurboxPing: CurboxPingResult? = null,
    val activeCurboxProfile: CurboxProfile = CurboxProfile.STUDY,
    val breakGlassCooldownSec: Int = 0,
    val accessibilityOff: Boolean = false,
    val storeFlavor: CurboxFlavor = CurboxFlavor.GITHUB,
    val screenTimeMinutes: Int = 0,
    val reelsShortsCount: Int = 0,
    val usageMinutes7d: List<Int> = listOf(0, 0, 0, 0, 0, 0, 0),
    val selectedUsageDay: Int = 6,
    val targets: List<CurboxTarget> = defaultCurboxTargets(),
    val uiHiderScripts: List<UiHiderScript> = defaultUiHiderScripts(),
    val diagLogs: List<String> = defaultDiagLogs(),

    // Unified Google Tasks + Calendar pinned items & idempotent proof records
    val unifiedTasksSnapshot: UnifiedTasksSnapshot = UnifiedTasksSnapshot(),
    val verifiedProofTargetIds: Set<String> = emptySet(),
    val cameraProofTargetId: String? = null,

    // Append-Only Ledger & Cross-Device Sync Mock
    val ledger: List<LedgerEvent> = defaultLedgerEvents(),
    val ledgerFilter: LedgerEventType? = null,
    val syncUiState: SyncUiState = SyncUiState.STANDALONE,
    val syncTransportMode: SyncTransportMode = SyncTransportMode.WATCHED_FOLDER_SYNCTHING,
    val pairedDevices: List<PairedDevice> = defaultPairedDevices(),
    val lastSyncedLabel: String = "Offline",

    // Sheets, overlays & snackbar
    val pendingPassSheet: PassType? = null,
    val dayPassCrossCheck: com.habitat.companion.feature.lockdown.VacationPassCheckResult =
        com.habitat.companion.feature.lockdown.VacationPassCheckResult(),
    val isPassPurchaseInFlight: Boolean = false,
    val showAppearanceSheet: Boolean = false,
    val showLedgerSheet: Boolean = false,
    val showTaskGateSheet: Boolean = false,
    val showCameraProofSheet: Boolean = false,
    val showProofGallerySheet: Boolean = false,
    val showProfileSheet: Boolean = false,
    val showSyncSheet: Boolean = false,
    val showFocusPillCustomizer: Boolean = false,
    val showDeskClock: Boolean = false,
    val showForfeitDialog: Boolean = false,
    val showParkThoughtSheet: Boolean = false,
    val showOnboardingPreview: Boolean = false,
    val showSystemSurfacesSheet: Boolean = false,
    val showBossSheet: Boolean = false,
    val showTreeSheet: Boolean = false,
    val showCommandPalette: Boolean = false,
    val showSystemApiSheet: Boolean = false,
    val showAgendaScreen: Boolean = false,
    val geminiKeyConfigured: Boolean = false,
    val geminiKeyMasked: String = "Not set",
    val geminiSelectedModel: String = "gemini-2.5-flash",
    val geminiAvailableModels: List<String> = emptyList(),
    val geminiStatusMessage: String = "",
    val requireGeminiAiVerification: Boolean = true,
    val rewardBurstEvent: RewardBurstEvent? = null,
    val pendingReceipt: SessionReceipt? = null,
    val showReceiptDialog: Boolean = false,
    val snackbar: SnackbarMessage? = null,
) {
    val resetHourLabel: String get() = "%02d:00".format(resetHour)
    val sandboxRowCount: Int get() = ledger.count { it.origin == LedgerOrigin.SANDBOX }
    val pendingSyncCount: Int get() = ledger.count { it.syncStatus != SyncStatus.SYNCED }
    val boostScopeLabel: String get() = if (coinBoostAppliesToXp) "Gold + XP" else "Gold only"
    val pendingBountyGold: Int get() = (mcqCount / 10) * 6 + (ankiCardsCount / 25) * 8

    val selectedLoadout: FocusLoadout
        get() = loadouts.firstOrNull { it.id == selectedLoadoutId } ?: loadouts.first()

    val comboMultiplier: Double
        get() = when (comboStep.coerceIn(0, 3)) {
            0 -> 1.0
            1 -> 1.25
            2 -> 1.5
            else -> 2.0
        }

    val rankTitle: String
        get() = when {
            level >= 10 -> "Architect"
            level >= 6 -> "Warden"
            level >= 3 -> "Tactician"
            else -> "Initiate"
        }

    val stakeWinRatePercent: Int
        get() = if (stakeAttempts == 0) 0 else ((stakeWins * 100f) / stakeAttempts).roundToInt()

    val lifetimeFocusHours: String
        get() = "%.1fh".format(lifetimeFocusMinutes / 60f)

    val hasActiveSignals: Boolean
        get() = recoveryModeActive || debtMinutes > 0 || activeBoost != null || activePasses.isNotEmpty() || highStakesEscrowArmed

    val effectiveReduceMotion: Boolean
        get() = accessibility.reduceMotion || motionPreset == MotionPreset.REDUCED

    // Source-compatible read-only delegates into gesturesMotion (keeps JVM constructor < 255 args)
    val swipeMainTabsEnabled: Boolean get() = gesturesMotion.swipeMainTabsEnabled
    val swipeSubTabsEnabled: Boolean get() = gesturesMotion.swipeSubTabsEnabled
    val tabTransitionStyle: String get() = gesturesMotion.tabTransitionStyle
    val tabIndicatorStyle: String get() = gesturesMotion.tabIndicatorStyle
    val tabSwitchSpeed: String get() = gesturesMotion.tabSwitchSpeed
    val animateTabOnTap: Boolean get() = gesturesMotion.animateTabOnTap
    val wrapAroundTabs: Boolean get() = gesturesMotion.wrapAroundTabs
    val buttonPhysicsProfile: String get() = gesturesMotion.buttonPhysicsProfile
    val touchPointRimGlowEnabled: Boolean get() = gesturesMotion.touchPointRimGlowEnabled
    val neighborMagneticRippleEnabled: Boolean get() = gesturesMotion.neighborMagneticRippleEnabled
    val lockedShakeEnabled: Boolean get() = gesturesMotion.lockedShakeEnabled
    val homePullDownAction: String get() = gesturesMotion.homePullDownAction
    val topStripSwipeAction: String get() = gesturesMotion.topStripSwipeAction
    val tabDoubleTapAction: String get() = gesturesMotion.tabDoubleTapAction
    val tabLongPressAction: String get() = gesturesMotion.tabLongPressAction
    val bossStageVerticalSwipeEnabled: Boolean get() = gesturesMotion.bossStageVerticalSwipeEnabled
    val taskSwipeRightAction: String get() = gesturesMotion.taskSwipeRightAction
    val taskSwipeLeftAction: String get() = gesturesMotion.taskSwipeLeftAction
    val showGestureHints: Boolean get() = gesturesMotion.showGestureHints
    val swipeResistance: Float get() = gesturesMotion.swipeResistance
    val springSnappiness: String get() = gesturesMotion.springSnappiness
    val parallaxDepth: Float get() = gesturesMotion.parallaxDepth
    val tiltIntensity: Float get() = gesturesMotion.tiltIntensity
    val buttonPressDepth: Float get() = gesturesMotion.buttonPressDepth
    val reboundBounce: Float get() = gesturesMotion.reboundBounce
    val magneticPullDp: Float get() = gesturesMotion.magneticPullDp
    val vibranceRimGlow: Float get() = gesturesMotion.vibranceRimGlow
    val edgeGuardDp: Int get() = gesturesMotion.edgeGuardDp

    val motionTuning: com.habitat.companion.core.theme.HabitatMotionTuning
        get() = com.habitat.companion.core.theme.HabitatMotionTuning(
            calibration = com.habitat.companion.core.theme.MotionCalibration.fromName(motionCalibration),
            bounceIntensity = bounceIntensity.coerceIn(0f, 1f),
            shapeMorphAmount = shapeMorphAmount.coerceIn(0f, 1f),
            colorVibrancy = colorVibrancy.coerceIn(0f, 1f),
            cornerRoundness = cornerRoundness.coerceIn(0f, 1f),
            reduceMotion = effectiveReduceMotion,
            magneticPullDepth = magneticPullDepth.coerceIn(0f, 1f),
            springBounceDamping = springBounceDamping.coerceIn(0.28f, 0.95f),
            transitionSpeed = transitionSpeed.coerceIn(0.6f, 1.8f),
            hapticStrength = com.habitat.companion.core.theme.HapticStrength.fromName(hapticStrength),
            cornerShapeFamily = com.habitat.companion.core.theme.CornerShapeFamily.fromName(cornerShapeFamily),
            groupedStackGap = com.habitat.companion.core.theme.GroupedStackGap.fromName(groupedStackGap),
            surfaceContrast = com.habitat.companion.core.theme.SurfaceContrastStyle.fromName(surfaceContrast),
            sliderStyle = com.habitat.companion.core.theme.SliderVisualStyle.fromName(sliderStyle),
            sliderThicknessDp = com.habitat.companion.core.theme.clampSliderThicknessDp(sliderThicknessDp),
            particleBurstMode = com.habitat.companion.core.theme.ParticleBurstMode.fromName(particleBurstMode),
            transitionStyle = com.habitat.companion.core.theme.TransitionStyle.fromName(transitionStyle),
            paletteStyleMode = com.habitat.companion.core.theme.PaletteStyleMode.fromName(paletteStyleMode),
            bossArtColorMode = com.habitat.companion.core.theme.BossArtColorMode.fromName(bossArtColorMode),
            bossIdleAmplitude = bossIdleAmplitude.coerceIn(0f, 1f),
            bossHitReactionIntensity = bossHitReactionIntensity.coerceIn(0f, 1f),
            artAnimationsEnabled = artAnimationsEnabled,
            monochromeControls = monochromeControls,
            swipeMainTabsEnabled = swipeMainTabsEnabled,
            swipeSubTabsEnabled = swipeSubTabsEnabled,
            tabTransitionStyle = com.habitat.companion.core.theme.TabTransitionStyle.fromName(tabTransitionStyle),
            tabIndicatorStyle = com.habitat.companion.core.theme.TabIndicatorStyle.fromName(tabIndicatorStyle),
            tabSwitchSpeed = com.habitat.companion.core.theme.TabSwitchSpeed.fromName(tabSwitchSpeed),
            animateTabOnTap = animateTabOnTap,
            wrapAroundTabs = wrapAroundTabs,
            buttonPhysicsProfile = com.habitat.companion.core.theme.ButtonPhysicsProfile.fromName(buttonPhysicsProfile),
            touchPointRimGlowEnabled = touchPointRimGlowEnabled,
            neighborMagneticRippleEnabled = neighborMagneticRippleEnabled,
            lockedShakeEnabled = lockedShakeEnabled,
            homePullDownAction = com.habitat.companion.core.theme.HomePullDownAction.fromName(homePullDownAction),
            topStripSwipeAction = com.habitat.companion.core.theme.TopStripSwipeAction.fromName(topStripSwipeAction),
            tabDoubleTapAction = com.habitat.companion.core.theme.TabDoubleTapAction.fromName(tabDoubleTapAction),
            tabLongPressAction = com.habitat.companion.core.theme.TabLongPressAction.fromName(tabLongPressAction),
            bossStageVerticalSwipeEnabled = bossStageVerticalSwipeEnabled,
            taskSwipeRightAction = com.habitat.companion.core.theme.TaskSwipeRightAction.fromName(taskSwipeRightAction),
            taskSwipeLeftAction = com.habitat.companion.core.theme.TaskSwipeLeftAction.fromName(taskSwipeLeftAction),
            showGestureHints = showGestureHints,
            swipeResistance = swipeResistance.coerceIn(0.7f, 1.4f),
            springSnappiness = com.habitat.companion.core.theme.SpringSnappiness.fromName(springSnappiness),
            parallaxDepth = parallaxDepth.coerceIn(0f, 1f),
            tiltIntensity = tiltIntensity.coerceIn(0f, 1f),
            buttonPressDepth = buttonPressDepth.coerceIn(0.88f, 0.98f),
            reboundBounce = reboundBounce.coerceIn(0f, 1f),
            magneticPullDp = magneticPullDp.coerceIn(0f, 6f),
            vibranceRimGlow = vibranceRimGlow.coerceIn(0f, 1f),
            edgeGuardDp = edgeGuardDp.coerceIn(16, 40),
        )

    val curboxStatusSnapshot: CurboxStatusSnapshot
        get() = CurboxStatusSnapshot(
            connectionState = connectionState,
            shizukuGranted = shizukuGranted,
            apiVersion = 7,
            activeProfile = activeCurboxProfile,
        )

    val enabledPluginCount: Int
        get() {
            var count = 0
            if (plugins.focusRewards) count++
            if (plugins.eatTheFrog) count++
            if (plugins.passEscalation) count++
            if (plugins.focusStakes) count++
            if (plugins.photoProofGate) count++
            if (plugins.movementBounty) count++
            if (calendarAutoFocusEnabled) count++
            return count
        }

    val totalPluginCount: Int get() = 7

    val filteredLedger: List<LedgerEvent>
        get() = if (ledgerFilter == null) ledger else ledger.filter { it.eventType == ledgerFilter }

    val ledgerChecksumShort: String
        get() {
            var hash = 0
            for (i in ledger.indices) {
                val ev = ledger[i]
                hash = 31 * hash + ev.eventId.hashCode()
                hash = 31 * hash + (ev.lamportSeq xor (ev.lamportSeq ushr 32)).toInt()
            }
            return Integer.toHexString(hash).uppercase().take(8)
        }

    val skillBonuses: SkillBonusSummary
        get() = SkillTreeCatalog.computeBonuses(skillTreeNodes)

    val currentBossPhase: BossPhase
        get() = BossGenerator.computePhase(weeklyBoss.currentHp, weeklyBoss.maxHp, weeklyBoss.defeated)

    val bossWeaknessMatched: Boolean
        get() = activeRiteId != null && activeRiteId == weeklyBoss.weaknessRiteId

    val projectedBossDamage: Int
        get() = BossGenerator.projectFocusBossDamage(
            durationMinutes = selectedDurationMinutes,
            comboStep = comboStep,
            brokenSeals = bossSeals.count { it.broken },
            challengeMode = challengeModeActive,
            isHighStakes = highStakesEscrowArmed || selectedStake >= 50,
            bossDamageMult = skillBonuses.bossDamageMult,
            riteWeaknessMatched = bossWeaknessMatched,
        )

    val unlockedTreeSynergyCount: Int
        get() = skillTreeNodes.count { it.unlocked && RiteCatalog.synergyRiteForNode(it.id) != null }

    val appearanceConfig: AppearanceConfig
        get() = AppearanceConfig(
            themeSourceMode = themeSourceMode,
            tone = themeTone,
            polarity = polarity,
            preset = themePreset,
            amoledInk = amoledInk,
            motionPreset = motionPreset,
            shapeProfile = shapeProfile,
            surfaceStyle = surfaceStyle,
            accentIntensity = accentIntensity,
            densityPreset = densityPreset,
            uiDensity = uiDensity,
            dotMatrixPattern = dotMatrixPattern,
            dotMatrixIntensity = dotMatrixIntensity,
            homeSpotlightMode = homeSpotlightMode,
            frameSourceMode = frameSourceMode,
            frameConfig = frameConfig,
            pillConfig = focusPillConfig,
            accessibility = accessibility,
            breathingEnabled = breathingEnabled,
            bossAudioEnabled = bossAudioEnabled && !bossAudioMuted,
            bossAudioGain = bossAudioGain,
            monochromeSettingsIcons = monochromeSettingsIcons,
        )

    /** Shop Fatigue Escalation Heat Meter: 1.0x -> 1.5x -> 2.5x */
    fun escalationMultiplierFor(type: PassType): Double {
        if (!plugins.passEscalation) return 1.0
        val rawCount = when (escalationMode) {
            EscalationMode.PER_TYPE -> if (type == PassType.DAY) dayPassUsesToday else hourPassUsesToday
            EscalationMode.SHARED_POOL -> dayPassUsesToday + hourPassUsesToday
        }
        val effectiveCount = if (skillBonuses.freeDailyPassReroll) (rawCount - 1).coerceAtLeast(0) else rawCount
        return when (effectiveCount.coerceAtMost(2)) {
            0 -> 1.0
            1 -> 1.5
            else -> 2.5
        }
    }

    fun effectiveCostFor(type: PassType): Int =
        (type.baseCost * escalationMultiplierFor(type) * (1f - skillBonuses.passDiscountRate)).roundToInt().coerceAtLeast(1)

    fun buildLedgerExportJson(): String {
        val nowMs = System.currentTimeMillis()
        val eventsJson = ledger.joinToString(separator = ",\n") { event ->
            event.toPrettyJson().prependIndent("    ")
        }
        return """
            |{
            |  "format": "habitat-ledger-jsonl",
            |  "schemaVersion": 2,
            |  "checksum": "$ledgerChecksumShort",
            |  "exportedAtUtc": "${formatUtc(nowMs)}",
            |  "events": [
            |$eventsJson
            |  ]
            |}
        """.trimMargin()
    }
}

// --- Slice-1 Clean Catalog Defaults (zero fake user history) ---

internal val SampleFrogQueue = listOf(
    "Set today's priority task",
)

internal val BountyPool = emptyList<DailyBounty>()

internal fun defaultLoadouts(): List<FocusLoadout> = listOf(
    FocusLoadout("warm_up", "Warm-Up", 15, 3, FocusGlyph.FLAME, CurboxProfile.LIGHT),
    FocusLoadout("mcq_sprint", "MCQ Sprint", 25, 5, FocusGlyph.SPRINT, CurboxProfile.STUDY),
    FocusLoadout("deep_block", "Deep Block", 50, 10, FocusGlyph.SHIELD, CurboxProfile.STUDY),
    FocusLoadout("exam_lock", "Strict Exam", 60, 0, FocusGlyph.LOCK, CurboxProfile.STRICT, highStakesRecommended = true),
)

internal fun defaultDailyBounties(): List<DailyBounty> = emptyList()

internal fun defaultPermanentUpgrades(): List<PermanentUpgrade> = listOf(
    PermanentUpgrade("vault_cap", "Vault Cap", "Raise maximum escrowed stake ceiling (+50g/lvl)", 0, 5, 90),
    PermanentUpgrade("loadout_slots", "Loadout Slots", "Unlock extra custom focus presets", 0, 4, 110),
    PermanentUpgrade("vault_interest", "Vault Interest", "+2% bonus gold return on won stakes", 0, 4, 130),
)

internal fun defaultProofStamps(): List<ProofStamp> = emptyList()

internal fun defaultSchedules(): List<ScheduleBlock> = emptyList()

internal fun defaultPairedDevices(): List<PairedDevice> = emptyList()

internal fun defaultContribution30d(): List<Float> = List(30) { 0f }

internal fun defaultHeatmapHistory(): List<HeatmapDayCell> {
    val months = listOf("Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val totalDays = 24 * 7
    return (0 until totalDays).map { i ->
        val weekIdx = i / 7
        val dow = i % 7
        val monthIdx = (weekIdx * months.size) / 24
        val dayNum = ((i * 1) % 28) + 1
        val month = months.getOrNull(monthIdx) ?: "Dec"
        HeatmapDayCell(
            id = "hm_$i",
            dateLabel = "${dayNames.getOrNull(dow) ?: "Day"}, $month $dayNum",
            monthLabel = month,
            dayOfWeekIndex = dow,
            minutes = 0,
            sprints = 0,
            goldEarned = 0,
            isToday = i == totalDays - 1,
        )
    }
}

internal fun defaultCurboxTargets(): List<CurboxTarget> = emptyList()

internal fun defaultUiHiderScripts(): List<UiHiderScript> = emptyList()

internal fun defaultDiagLogs(): List<String> = listOf(
    "[SLICE_1] Offline mode active · ICurboxApi v7 & Shizuku deferred",
    "[SAFE] Exempt: InstaPay Egypt, Banking, Phone, Emergency",
)

internal fun defaultLedgerEvents(): List<LedgerEvent> = emptyList()

internal fun defaultInitialEncounter(): GeneratedEncounter {
    val avg = BossGenerator.computeRecent14DayAvgMinutes(defaultHeatmapHistory())
    return BossGenerator.generate(
        slotIndex = 0,
        level = 1,
        recent14DayAvgMinutes = avg,
        difficulty = BossDifficulty.STANDARD,
    )
}

internal fun defaultWeeklyBoss(): WeeklyBoss {
    val enc = defaultInitialEncounter()
    return WeeklyBoss(
        name = enc.catalogEntry.standardTitle,
        maxHp = enc.maxHp,
        currentHp = enc.maxHp,
        bonusChestGold = enc.bonusChestGold,
        chestClaimed = false,
        lastHitTimestamp = 0L,
        seed = enc.seed,
        difficulty = enc.difficulty,
        relicPointsDrop = enc.relicPointsDrop,
        scalingFormulaText = enc.scalingFormulaText,
        weaknessRiteId = enc.weaknessRiteId,
        audioProfile = enc.audioProfile,
        tier = enc.tier,
    )
}

internal fun defaultBossSeals(): List<BossSeal> =
    defaultInitialEncounter().seals

internal fun defaultSkillTreeNodes(): List<SkillTreeNode> =
    SkillTreeCatalog.defaultRadialNodes()

private val UTC_ISO_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC)

internal fun formatUtc(ms: Long): String =
    UTC_ISO_FORMATTER.format(Instant.ofEpochMilli(ms))

internal fun escapeJson(value: String): String =
    value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ")

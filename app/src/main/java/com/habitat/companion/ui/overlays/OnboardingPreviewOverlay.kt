package com.habitat.companion.ui.overlays

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.habitat.companion.data.LocalHabitatStyle
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.HabitatTokens
import com.habitat.companion.ui.screens.AspectViewMode
import com.habitat.companion.ui.screens.BossCategoryTab
import com.habitat.companion.ui.screens.CustomizationHubSection
import com.habitat.companion.ui.screens.SettingsInnerTab
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.theme.HabitatMono
import com.habitat.companion.ui.theme.HabitatTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Dedicated SharedPreferences for first-launch walkthrough completion state.
 * Kept separate from AppearanceStore.kt per strict module boundaries.
 */
object OnboardingPrefs {
    private const val PREFS_NAME = "habitat_onboarding_prefs"
    private const val KEY_COMPLETED = "walkthrough_completed"

    fun isCompleted(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_COMPLETED, false)

    fun markCompleted(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_COMPLETED, true)
            .apply()
    }
}

enum class WalkthroughTarget {
    FOCUS,
    SHOP,
    PLUGINS,
    BOSS,
    TREE,
    LEDGER,
    SETTINGS,
    CUSTOMIZATION,
    READY,
}

data class WalkthroughStep(
    val routeTarget: WalkthroughTarget,
    val targetId: String?,
    val pill: String,
    val title: String,
    val body: String,
    val icon: ImageVector,
    val settingsTab: SettingsInnerTab? = null,
    val bossTab: BossCategoryTab? = null,
    val aspectMode: AspectViewMode? = null,
    val customHubSection: CustomizationHubSection? = null,
    val expandAtmosphericSection: Boolean? = null,
    val scrollAnchor: String? = null,
    val fallbackTargetId: String? = null,
    val showSafetyPills: Boolean = false,
)

private val WALKTHROUGH_STEPS = listOf(
    // 1–3: Home / Focus
    WalkthroughStep(
        routeTarget = WalkthroughTarget.FOCUS,
        targetId = "home_focus_hero",
        scrollAnchor = "TOP",
        pill = "Focus",
        title = "Your Focus Stage",
        body = "Your live session timer, multiplier, and loadout anchor right here without clutter.",
        icon = Icons.Rounded.CenterFocusStrong,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.FOCUS,
        targetId = "home_start_button",
        fallbackTargetId = "home_focus_hero",
        scrollAnchor = "TOP",
        pill = "Focus",
        title = "Start & Stake",
        body = "Tap Start to begin a Curbox-backed focus block, or arm Stake for bonus rewards.",
        icon = Icons.Rounded.CenterFocusStrong,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.FOCUS,
        targetId = "home_boss_card",
        scrollAnchor = "home_boss_card",
        pill = "Focus",
        title = "Weekly Boss Progress",
        body = "Every finished focus block damages this week's boss and cracks its seals.",
        icon = Icons.Rounded.Shield,
    ),
    // 4–7: Boss Encounter (live category tab switching)
    WalkthroughStep(
        routeTarget = WalkthroughTarget.BOSS,
        bossTab = BossCategoryTab.ACTIVE,
        targetId = "boss_category_tabs",
        fallbackTargetId = "boss_category_tabs",
        scrollAnchor = "TOP",
        pill = "Boss",
        title = "Active Boss Encounter",
        body = "Inspect the live weekly boss, seal progress, and encounter controls inside Active.",
        icon = Icons.Rounded.Shield,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.BOSS,
        bossTab = BossCategoryTab.ACTIVE,
        targetId = "boss_stage",
        scrollAnchor = "TOP",
        pill = "Boss",
        title = "Clean Artwork Stage",
        body = "Artwork stays centered and unobstructed; stats, HP, and controls sit neatly below.",
        icon = Icons.Rounded.Shield,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.BOSS,
        bossTab = BossCategoryTab.SLAIN,
        targetId = "boss_category_tabs",
        scrollAnchor = "TOP",
        pill = "Boss · Slain",
        title = "Real Slain Trophy Archive",
        body = "Defeated bosses archive here automatically — empty until you actually slay one.",
        icon = Icons.Rounded.Shield,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.BOSS,
        bossTab = BossCategoryTab.UPCOMING,
        targetId = "boss_category_tabs",
        scrollAnchor = "TOP",
        pill = "Boss · Upcoming",
        title = "Upcoming Roster",
        body = "Swipe through upcoming weekly encounters and preview their artwork and HP scaling.",
        icon = Icons.Rounded.Shield,
    ),
    // 8–10: Aspect Tree (live Tree -> List -> Tree switch)
    WalkthroughStep(
        routeTarget = WalkthroughTarget.TREE,
        aspectMode = AspectViewMode.TREE,
        targetId = "aspect_branch_chips",
        scrollAnchor = "TOP",
        pill = "Aspect · Tree",
        title = "Spatial Aspect Map",
        body = "Tap Core, Depth, Veil, Reaper, or Craft to glide smoothly across the skill tree.",
        icon = Icons.Rounded.AccountTree,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.TREE,
        aspectMode = AspectViewMode.TREE,
        targetId = "aspect_zoom_controls",
        scrollAnchor = "TOP",
        pill = "Aspect · Tree",
        title = "Zoom & Fit Controls",
        body = "Pinch-zoom or use these buttons to zoom, fit all nodes, or re-center on Core.",
        icon = Icons.Rounded.AccountTree,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.TREE,
        aspectMode = AspectViewMode.LIST,
        targetId = "aspect_mode_toggle",
        scrollAnchor = "TOP",
        pill = "Aspect · List",
        title = "Accessible List Mode",
        body = "Swap to List view anytime for compact scrolling and larger touch targets.",
        icon = Icons.Rounded.AccountTree,
    ),
    // 11–13: Shop, Plugins & Ledger (live route switches)
    WalkthroughStep(
        routeTarget = WalkthroughTarget.SHOP,
        targetId = "nav_tab_shop",
        fallbackTargetId = "shop_main_shelf",
        scrollAnchor = "TOP",
        pill = "Shop",
        title = "Consumables & Vault",
        body = "Stock up on passes and boosts; owned cosmetics are equipped inside Settings → Customization.",
        icon = Icons.Rounded.Storefront,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.PLUGINS,
        targetId = "nav_tab_plugins",
        fallbackTargetId = "plugins_main_card",
        scrollAnchor = "TOP",
        pill = "Plugins",
        title = "Proof Gates & Hooks",
        body = "Toggle optional gates and automation hooks cleanly without cluttering Home.",
        icon = Icons.Rounded.Extension,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.LEDGER,
        targetId = "ledger_main_card",
        scrollAnchor = "TOP",
        pill = "Ledger",
        title = "Append-Only History",
        body = "Every reward, pass, aspect unlock, and break-glass audit stays transparently logged.",
        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
    ),
    // 14–19: Settings -> General (live tab switch + scroll into view)
    WalkthroughStep(
        routeTarget = WalkthroughTarget.SETTINGS,
        settingsTab = SettingsInnerTab.GENERAL,
        targetId = "settings_tab_general",
        scrollAnchor = "TOP",
        pill = "Settings",
        title = "General Tab",
        body = "Focus protection, permissions, backups, and walkthrough replay live under General.",
        icon = Icons.Rounded.Settings,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.SETTINGS,
        settingsTab = SettingsInnerTab.GENERAL,
        targetId = "settings_curbox_card",
        scrollAnchor = "settings_curbox_card",
        pill = "Settings",
        title = "Live Curbox Status",
        body = "Monitor real AIDL connection health, pick your preferred profile, and reconnect in one tap.",
        icon = Icons.Rounded.Settings,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.SETTINGS,
        settingsTab = SettingsInnerTab.GENERAL,
        targetId = "settings_calendar_card",
        scrollAnchor = "settings_calendar_card",
        pill = "Settings",
        title = "Optional Calendar Sync",
        body = "Grant read-only calendar access anytime to surface upcoming study blocks.",
        icon = Icons.Rounded.CalendarMonth,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.SETTINGS,
        settingsTab = SettingsInnerTab.GENERAL,
        targetId = "settings_camera_row",
        scrollAnchor = "settings_camera_row",
        pill = "Settings",
        title = "Local Camera Proof",
        body = "CameraX proof capture stays strictly on-device and asks permission only when opened.",
        icon = Icons.Rounded.CameraAlt,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.SETTINGS,
        settingsTab = SettingsInnerTab.GENERAL,
        targetId = "settings_backup_row",
        scrollAnchor = "settings_backup_row",
        pill = "Settings",
        title = "SHA-256 .jsonl Backup",
        body = "Export and restore your ledger using Android's document picker — no storage permissions needed.",
        icon = Icons.Rounded.CloudSync,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.SETTINGS,
        settingsTab = SettingsInnerTab.GENERAL,
        targetId = "settings_diagnostics_row",
        fallbackTargetId = "settings_replay_walkthrough",
        scrollAnchor = "settings_diagnostics_row",
        pill = "Settings",
        title = "Diagnostics Console",
        body = "Inspect the in-app ring-buffer event log to verify Curbox events and debug connectivity cleanly.",
        icon = Icons.Rounded.Terminal,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.SETTINGS,
        settingsTab = SettingsInnerTab.GENERAL,
        targetId = "settings_replay_walkthrough",
        scrollAnchor = "settings_replay_walkthrough",
        pill = "Settings",
        title = "Replay Anytime",
        body = "Launch this guided spotlight walkthrough again whenever you want a refresher.",
        icon = Icons.Rounded.Explore,
    ),
    // 20–26: Settings -> Customization (live hub sections + temporary Atmospheric expand)
    WalkthroughStep(
        routeTarget = WalkthroughTarget.CUSTOMIZATION,
        settingsTab = SettingsInnerTab.CUSTOMIZATION,
        customHubSection = CustomizationHubSection.THEME,
        expandAtmosphericSection = false,
        targetId = "settings_tab_customization",
        scrollAnchor = "TOP",
        pill = "Customization",
        title = "Customization Lives Here",
        body = "All themes, artwork, launcher icons, and effects stay neatly inside Settings — zero floating buttons.",
        icon = Icons.Rounded.Palette,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.CUSTOMIZATION,
        settingsTab = SettingsInnerTab.CUSTOMIZATION,
        customHubSection = CustomizationHubSection.THEME,
        expandAtmosphericSection = false,
        targetId = "settings_live_preview",
        scrollAnchor = "TOP",
        pill = "Customization",
        title = "Live Theme Preview",
        body = "Preview primary tint, typography, and your mini Focus pill before returning to Home.",
        icon = Icons.Rounded.Palette,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.CUSTOMIZATION,
        settingsTab = SettingsInnerTab.CUSTOMIZATION,
        customHubSection = CustomizationHubSection.THEME,
        expandAtmosphericSection = false,
        targetId = "settings_style_mode",
        scrollAnchor = "settings_style_mode",
        pill = "Customization",
        title = "Normal (Soft) or Abyssal",
        body = "Stay in calm Normal (Soft) mode, or switch to Abyssal for engraved serif and atmospheric effects.",
        icon = Icons.Rounded.Palette,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.CUSTOMIZATION,
        settingsTab = SettingsInnerTab.CUSTOMIZATION,
        customHubSection = CustomizationHubSection.THEME,
        expandAtmosphericSection = false,
        targetId = "settings_feel_haptics",
        fallbackTargetId = "settings_style_mode",
        scrollAnchor = "settings_feel_haptics",
        pill = "Feel",
        title = "Haptics & Reduce Motion",
        body = "Toggle subtle tactile ticks and calm motion globally — turning Haptics off silences every in-app tick.",
        icon = Icons.Rounded.Vibration,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.CUSTOMIZATION,
        settingsTab = SettingsInnerTab.CUSTOMIZATION,
        customHubSection = CustomizationHubSection.THEME,
        expandAtmosphericSection = false,
        targetId = "settings_soft_presets",
        scrollAnchor = "settings_soft_presets",
        pill = "Customization",
        title = "Soft & Neutral Presets",
        body = "Paper, Sage, Sky, and Wallpaper keep the app clean and readable in Light, Dark, or AMOLED.",
        icon = Icons.Rounded.Palette,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.CUSTOMIZATION,
        settingsTab = SettingsInnerTab.CUSTOMIZATION,
        customHubSection = CustomizationHubSection.THEME,
        expandAtmosphericSection = true,
        targetId = "settings_atmospheric_section",
        scrollAnchor = "settings_atmospheric_section",
        pill = "Customization",
        title = "Atmospheric Presets & Effects",
        body = "Extra presets, dust particles, serif headers, and parallax stay tucked inside this expandable drawer.",
        icon = Icons.Rounded.Palette,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.CUSTOMIZATION,
        settingsTab = SettingsInnerTab.CUSTOMIZATION,
        customHubSection = CustomizationHubSection.ARTWORK,
        expandAtmosphericSection = false,
        targetId = "settings_focus_artwork",
        scrollAnchor = "settings_focus_artwork",
        pill = "Artwork",
        title = "Focus Stage Artwork",
        body = "Pick the artwork displayed on your Focus stage and customize dot-matrix patterns right below.",
        icon = Icons.Rounded.Palette,
    ),
    WalkthroughStep(
        routeTarget = WalkthroughTarget.CUSTOMIZATION,
        settingsTab = SettingsInnerTab.CUSTOMIZATION,
        customHubSection = CustomizationHubSection.IDENTITY,
        expandAtmosphericSection = false,
        targetId = "settings_app_icon",
        scrollAnchor = "settings_app_icon",
        pill = "Identity",
        title = "9 Adaptive App Icons",
        body = "Preview Squircle, Circle, Rounded, or Monochrome masks and switch launcher icons safely.",
        icon = Icons.Rounded.Palette,
    ),
    // 29: Final Safety Reminder (returns cleanly to Home)
    WalkthroughStep(
        routeTarget = WalkthroughTarget.READY,
        targetId = null,
        scrollAnchor = "TOP",
        pill = "Safety",
        title = "Critical Apps Stay Exempt",
        body = "InstaPay Egypt, Banking, Phone, and Emergency apps always remain reachable during active locks. Use Back to step through screens, back up via .jsonl anytime, and replay this tour from Settings → General.",
        icon = Icons.Rounded.VerifiedUser,
        showSafetyPills = true,
    ),
)

/**
 * Single persistent 3-layer morphing spotlight walkthrough:
 * 1) Full-screen dark scrim with BlendMode.Clear animated rounded cutout.
 * 2) Sibling crisp white morphing border drawn strictly OUTSIDE the Clear layer.
 * 3) Compact floating pop-up with integrated triangular caret tracking the animated border.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingPreviewOverlay(
    state: HabitatUiState,
    @Suppress("UNUSED_PARAMETER") viewModel: HabitatViewModel,
    onApplyStep: (WalkthroughStep) -> Unit,
    onScrollToAnchor: suspend (WalkthroughTarget, String?) -> Unit,
    onFinish: () -> Unit,
    onSkip: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val style = LocalHabitatStyle.current
    val tourController = LocalSpotlightTourController.current
    val density = LocalDensity.current
    val reduceMotion = state.effectiveReduceMotion

    var stepIndex by remember { mutableIntStateOf(0) }
    val step = WALKTHROUGH_STEPS[stepIndex]
    val isFirst = stepIndex == 0
    val isLast = stepIndex == WALKTHROUGH_STEPS.lastIndex

    // Track active cutout and which step finished settling so stale targets never linger across steps
    var activeTargetSpec by remember { mutableStateOf<WalkthroughTargetSpec?>(null) }
    var hasSpotlight by remember { mutableStateOf(false) }
    var settledStepIndex by remember { mutableIntStateOf(-1) }

    DisposableEffect(tourController) {
        tourController?.active = true
        onDispose {
            tourController?.active = false
        }
    }

    LaunchedEffect(stepIndex) {
        settledStepIndex = -1
        // 1. Switch route, inner tab/mode/hub section/accordion, and dismiss stray overlays immediately
        onApplyStep(step)

        val primaryId = step.targetId
        val fallbackId = step.fallbackTargetId
        if ((primaryId == null && fallbackId == null) || tourController == null) {
            activeTargetSpec = null
            hasSpotlight = false
            settledStepIndex = stepIndex
            return@LaunchedEffect
        }

        // 2. Allow composition, pager snap & in-window preview screen to attach
        repeat(3) { withFrameNanos { } }

        // 3. Scroll target into view deterministically with timeout so bringIntoView can never deadlock
        withTimeoutOrNull(850L) {
            onScrollToAnchor(step.routeTarget, step.scrollAnchor)
        }
        repeat(2) { withFrameNanos { } }

        // 4. Poll until bounds are non-empty and stabilized across 2 consecutive frames
        var prevBounds: Rect? = null
        var bestSpec: WalkthroughTargetSpec? = null
        for (attempt in 0..29) {
            withFrameNanos { }
            val candidate = primaryId?.let { tourController.specFor(it) }
                ?: fallbackId?.let { tourController.specFor(it) }
            if (candidate != null &&
                candidate.bounds.width > 4f &&
                candidate.bounds.height > 4f &&
                candidate.bounds.left.isFinite() &&
                candidate.bounds.top.isFinite() &&
                candidate.bounds.right.isFinite() &&
                candidate.bounds.bottom.isFinite()
            ) {
                bestSpec = candidate
                val prev = prevBounds
                if (prev != null &&
                    abs(prev.left - candidate.bounds.left) < 1.5f &&
                    abs(prev.top - candidate.bounds.top) < 1.5f &&
                    abs(prev.right - candidate.bounds.right) < 1.5f &&
                    abs(prev.bottom - candidate.bounds.bottom) < 1.5f
                ) {
                    break
                }
                prevBounds = candidate.bounds
            }
        }
        if (bestSpec != null) {
            activeTargetSpec = bestSpec
            hasSpotlight = true
        } else {
            // Never keep a stale cutout from the previous step if this step's target is absent
            activeTargetSpec = null
            hasSpotlight = false
        }
        settledStepIndex = stepIndex
    }

    // Keep tracking live layout shifts strictly for the active settled step
    val liveSpec = step.targetId?.let { tourController?.specFor(it) }
        ?: step.fallbackTargetId?.let { tourController?.specFor(it) }
    LaunchedEffect(liveSpec, settledStepIndex) {
        if (settledStepIndex == stepIndex &&
            (step.targetId != null || step.fallbackTargetId != null) &&
            liveSpec != null &&
            liveSpec.bounds.width > 4f &&
            liveSpec.bounds.height > 4f &&
            liveSpec.bounds.left.isFinite() &&
            liveSpec.bounds.top.isFinite() &&
            liveSpec.bounds.right.isFinite() &&
            liveSpec.bounds.bottom.isFinite()
        ) {
            activeTargetSpec = liveSpec
            hasSpotlight = true
        }
    }

    BackHandler {
        if (stepIndex > 0) {
            stepIndex -= 1
        } else {
            onSkip()
        }
    }

    val morphSpecRect = if (reduceMotion) snap() else tween<Rect>(durationMillis = 360, easing = FastOutSlowInEasing)
    val morphSpecDp = if (reduceMotion) snap() else tween<androidx.compose.ui.unit.Dp>(durationMillis = 360, easing = FastOutSlowInEasing)

    val padPx = with(density) { (activeTargetSpec?.padding ?: 6.dp).toPx() }
    val rawBounds = activeTargetSpec?.bounds ?: Rect(0f, 0f, 1f, 1f)
    val paddedTargetRect = Rect(
        left = (rawBounds.left - padPx).coerceAtLeast(0f),
        top = (rawBounds.top - padPx).coerceAtLeast(0f),
        right = rawBounds.right + padPx,
        bottom = rawBounds.bottom + padPx,
    )

    val animatedRect by animateRectAsState(
        targetValue = paddedTargetRect,
        animationSpec = morphSpecRect,
        label = "spotlightCutoutRect",
    )
    val animatedCorner by animateDpAsState(
        targetValue = activeTargetSpec?.cornerRadius ?: 14.dp,
        animationSpec = morphSpecDp,
        label = "spotlightCutoutCorner",
    )

    // Subtle breathing alpha pulse strictly for the white border (disabled under reduceMotion)
    val borderAlpha = if (reduceMotion) {
        0.95f
    } else {
        val infinite = rememberInfiniteTransition(label = "spotlightBorderPulse")
        infinite.animateFloat(
            initialValue = 0.86f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "borderPulseAlpha",
        ).value
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()

    val safeTopPx = with(density) { maxOf(statusTop, cutoutTop).toPx() + 12.dp.toPx() }
    val safeBottomPx = with(density) { maxOf(navBottom, imeBottom).toPx() + 14.dp.toPx() }
    val horizontalMarginPx = with(density) { 16.dp.toPx() }
    val caretHeightPx = with(density) { 10.dp.toPx() }
    val caretHalfWidthPx = with(density) { 9.dp.toPx() }
    val gapPx = with(density) { 8.dp.toPx() }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                tourController?.rootOffset = coords.positionInRoot()
            },
    ) {
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val cornerPx = with(density) { animatedCorner.toPx() }
        val clampedRect = Rect(
            left = animatedRect.left.coerceIn(0f, containerWidthPx),
            top = animatedRect.top.coerceIn(0f, containerHeightPx),
            right = animatedRect.right.coerceIn(0f, containerWidthPx),
            bottom = animatedRect.bottom.coerceIn(0f, containerHeightPx),
        )

        // LAYER 1: Dark scrim with BlendMode.Clear rounded cutout (offscreen compositing)
        // Tap-blocking lives strictly on this sibling below Layer 3 so popup buttons are never intercepted.
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                    }
                }
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.68f))
            if (hasSpotlight && clampedRect.width > 4f && clampedRect.height > 4f) {
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(clampedRect.left, clampedRect.top),
                    size = Size(clampedRect.width, clampedRect.height),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    blendMode = BlendMode.Clear,
                )
            }
        }

        // LAYER 2: Crisp white morphing border strictly OUTSIDE the Clear layer
        if (hasSpotlight && clampedRect.width > 4f && clampedRect.height > 4f) {
            val haloColor = MaterialTheme.colorScheme.primary
            val borderStrokePx = with(density) { 2.dp.toPx() }
            val outerHaloStrokePx = with(density) { 7.dp.toPx() }
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (style.isAbyssal) {
                    drawRoundRect(
                        color = haloColor.copy(alpha = 0.24f),
                        topLeft = Offset(clampedRect.left, clampedRect.top),
                        size = Size(clampedRect.width, clampedRect.height),
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        style = Stroke(width = outerHaloStrokePx),
                    )
                }
                drawRoundRect(
                    color = Color.White.copy(alpha = borderAlpha),
                    topLeft = Offset(clampedRect.left, clampedRect.top),
                    size = Size(clampedRect.width, clampedRect.height),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    style = Stroke(width = borderStrokePx),
                )
            }
        }

        // LAYER 3: Compact floating pop-up with integrated tracking triangular caret
        var cardSize by remember { mutableStateOf(IntSize.Zero) }
        val cardMaxWidthPx = with(density) { 320.dp.toPx() }.coerceAtMost(containerWidthPx - horizontalMarginPx * 2f)
        val effectiveCardWidthPx = if (cardSize.width > 0) cardSize.width.toFloat() else cardMaxWidthPx
        val effectiveCardHeightPx = if (cardSize.height > 0) cardSize.height.toFloat() else with(density) { 210.dp.toPx() }

        val placeBelow = if (!hasSpotlight) {
            true
        } else {
            val spaceBelow = containerHeightPx - safeBottomPx - clampedRect.bottom
            val spaceAbove = clampedRect.top - safeTopPx
            if (clampedRect.center.y < containerHeightPx * 0.48f) {
                spaceBelow >= effectiveCardHeightPx * 0.65f || spaceBelow >= spaceAbove
            } else {
                spaceAbove < effectiveCardHeightPx * 0.65f && spaceBelow > spaceAbove
            }
        }

        val desiredX = if (hasSpotlight) {
            clampedRect.center.x - effectiveCardWidthPx * 0.5f
        } else {
            (containerWidthPx - effectiveCardWidthPx) * 0.5f
        }
        val popupX = desiredX.coerceIn(
            horizontalMarginPx,
            (containerWidthPx - horizontalMarginPx - effectiveCardWidthPx).coerceAtLeast(horizontalMarginPx),
        )

        val popupY = if (!hasSpotlight) {
            ((containerHeightPx - effectiveCardHeightPx) * 0.5f)
                .coerceIn(safeTopPx, (containerHeightPx - safeBottomPx - effectiveCardHeightPx).coerceAtLeast(safeTopPx))
        } else if (placeBelow) {
            (clampedRect.bottom + gapPx + caretHeightPx)
                .coerceIn(safeTopPx, (containerHeightPx - safeBottomPx - effectiveCardHeightPx).coerceAtLeast(safeTopPx))
        } else {
            (clampedRect.top - gapPx - caretHeightPx - effectiveCardHeightPx)
                .coerceIn(safeTopPx, (containerHeightPx - safeBottomPx - effectiveCardHeightPx).coerceAtLeast(safeTopPx))
        }

        val caretInsetPx = with(density) { 22.dp.toPx() }
        val caretXInCard = (clampedRect.center.x - popupX)
            .coerceIn(caretInsetPx, (effectiveCardWidthPx - caretInsetPx).coerceAtLeast(caretInsetPx))

        val cardBg = semantics.cardElevated.copy(alpha = 0.99f)
        val cardBorderColor = if (style.isAbyssal) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.35f)
        val cardShape = RoundedCornerShape(18.dp)

        // Draw integrated triangular caret pointing to the spotlight border
        if (hasSpotlight && clampedRect.width > 4f && clampedRect.height > 4f) {
            val tipX = popupX + caretXInCard
            val caretPath = remember { Path() }
            Canvas(modifier = Modifier.fillMaxSize()) {
                caretPath.reset()
                if (placeBelow) {
                    val baseY = popupY + 1.5f
                    val tipY = (popupY - caretHeightPx).coerceAtLeast(clampedRect.bottom + 2f)
                    caretPath.moveTo(tipX - caretHalfWidthPx, baseY)
                    caretPath.lineTo(tipX, tipY)
                    caretPath.lineTo(tipX + caretHalfWidthPx, baseY)
                    caretPath.close()
                } else {
                    val baseY = popupY + effectiveCardHeightPx - 1.5f
                    val tipY = (popupY + effectiveCardHeightPx + caretHeightPx).coerceAtMost(clampedRect.top - 2f)
                    caretPath.moveTo(tipX - caretHalfWidthPx, baseY)
                    caretPath.lineTo(tipX, tipY)
                    caretPath.lineTo(tipX + caretHalfWidthPx, baseY)
                    caretPath.close()
                }
                drawPath(caretPath, color = cardBg)
            }
        }

        // Compact floating coachmark card
        Box(
            modifier = Modifier
                .offset { IntOffset(popupX.roundToInt(), popupY.roundToInt()) }
                .widthIn(max = 320.dp)
                .heightIn(max = maxHeight * 0.46f)
                .onSizeChanged { cardSize = it }
                .shadow(18.dp, cardShape)
                .clip(cardShape)
                .background(cardBg, cardShape)
                .border(BorderStroke(1.dp, cardBorderColor), cardShape)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("walkthrough_guide_card"),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Header: X / N · Pill · Skip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "${stepIndex + 1} / ${WALKTHROUGH_STEPS.size} · ${step.pill}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = onSkip,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("walkthrough_skip_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = "Skip",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                        )
                    }
                }

                // Animated step copy (scrollable for 1.3x fontScale)
                AnimatedContent(
                    targetState = step,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
                    label = "walkthroughStepContent",
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                ) { currentStep ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = currentStep.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = currentStep.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = currentStep.body,
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
                        )
                        if (currentStep.showSafetyPills) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf("InstaPay Egypt", "Banking", "Phone", "Emergency").forEach { exempt ->
                                    WalkthroughStatusPill(
                                        icon = Icons.Rounded.VerifiedUser,
                                        label = exempt,
                                        positive = true,
                                    )
                                }
                            }
                        }
                    }
                }

                // Navigation buttons (>= 48dp touch target)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HabitatPillButton(
                        onClick = { if (!isFirst) stepIndex -= 1 },
                        enabled = !isFirst,
                        containerColor = semantics.cardHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        minHeight = HabitatTokens.minTouchTarget,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("walkthrough_back_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text("Back", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    HabitatPillButton(
                        onClick = {
                            if (isLast) onFinish() else stepIndex += 1
                        },
                        minHeight = HabitatTokens.minTouchTarget,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1.35f)
                            .testTag("walkthrough_next_button"),
                    ) {
                        Text(
                            text = if (isLast) "Done" else "Next",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = if (isLast) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WalkthroughStatusPill(
    icon: ImageVector,
    label: String,
    positive: Boolean,
) {
    val semantics = HabitatTheme.colors
    val fg = if (positive) semantics.positive else semantics.mutedCaption
    val bg = if (positive) semantics.positiveContainer.copy(alpha = 0.65f) else semantics.cardHighest
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(0.75.dp, fg.copy(alpha = 0.35f), CircleShape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HabitatMono,
                fontWeight = FontWeight.SemiBold,
            ),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

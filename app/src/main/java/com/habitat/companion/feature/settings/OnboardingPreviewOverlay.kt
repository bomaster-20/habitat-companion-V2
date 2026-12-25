package com.habitat.companion.feature.settings

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Local SharedPreferences marker for first-run walkthrough completion.
 * Stored strictly locally (never uploaded).
 */
object OnboardingPrefs {
    private const val PREFS = "habitat_onboarding_prefs"
    private const val KEY_COMPLETED = "onboarding_completed_v2"

    fun isCompleted(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_COMPLETED, false)

    fun markCompleted(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_COMPLETED, true).apply()
    }

    fun reset(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_COMPLETED, false).apply()
    }
}

/**
 * Available guided tours: one calm 8-step Quick Start Tour plus 3 optional short mini-tours.
 */
enum class WalkthroughTourId(
    val title: String,
    val subtitle: String,
) {
    QUICK_START(
        title = "Quick Start Tour",
        subtitle = "8 quick stops across your lock bar, Home card, and main tabs.",
    ),
    CURBOX_SETUP(
        title = "Curbox Setup Tour",
        subtitle = "Find the health strip and 6-step Curbox permission wizard.",
    ),
    CUSTOMIZE_FEEL_ART(
        title = "Customize Feel & Art",
        subtitle = "Preview changes live, swap Home artwork, and tune motion feel.",
    ),
    BOSSES_SKILL_TREE(
        title = "Bosses & Skill Tree",
        subtitle = "Toggle optional weekly bosses and explore the 17-node tree.",
    ),
}

/** Single self-healing step inside a [WalkthroughTourId]. */
@Immutable
data class WalkthroughStep(
    val id: String,
    val route: TourRoute,
    val target: WalkthroughTarget,
    val title: String,
    val body: String,
    val optional: Boolean = false,
)

/**
 * Authoritative catalog of all 4 guided tours.
 * Every step uses a compile-time safe [WalkthroughTarget] enum entry.
 */
object WalkthroughCatalog {
    const val ANCHOR_WAIT_TIMEOUT_MS = 1_200L

    fun stepsFor(tourId: WalkthroughTourId): List<WalkthroughStep> = when (tourId) {
        WalkthroughTourId.QUICK_START -> listOf(
            WalkthroughStep(
                id = "qs_top_strip",
                route = TourRoute.HOME,
                target = WalkthroughTarget.TOP_STATUS_STRIP,
                title = "Live Lock Status Strip",
                body = "Always shows whether distractions are LOCKED or counting down, plus your Bum Time balance and Curbox status.",
            ),
            WalkthroughStep(
                id = "qs_time_bank",
                route = TourRoute.HOME,
                target = WalkthroughTarget.HOME_TIME_BANK_HERO,
                title = "Bum Time Bank",
                body = "Focus and verified tasks earn minutes here. Tap Use Bum Time to unlock distracting apps intentionally.",
            ),
            WalkthroughStep(
                id = "qs_piggy_actions",
                route = TourRoute.HOME,
                target = WalkthroughTarget.HOME_PIGGY_AND_ACTIONS,
                title = "Quick Earn & Actions",
                body = "Launch a focus sprint, check your next task, or jump right into AnkiDroid reviews from one calm row.",
            ),
            WalkthroughStep(
                id = "qs_daily_rituals",
                route = TourRoute.HOME,
                target = WalkthroughTarget.HOME_DAILY_RITUALS,
                title = "Daily Frog & Rituals",
                body = "Pin one flagship task for the day so your biggest priority stays front and center.",
                optional = true,
            ),
            WalkthroughStep(
                id = "qs_tab_tasks",
                route = TourRoute.TASKS,
                target = WalkthroughTarget.NAV_TAB_TASKS,
                title = "Tasks & Study",
                body = "Manage today's tasks, AnkiDroid decks, Calendar agenda, and End-of-Unit blocks.",
            ),
            WalkthroughStep(
                id = "qs_tab_shop",
                route = TourRoute.SHOP,
                target = WalkthroughTarget.NAV_TAB_SHOP,
                title = "Shop & Rewards",
                body = "Trade earned credits for streaks shields, boosts, and optional cosmetics.",
            ),
            WalkthroughStep(
                id = "qs_tab_more",
                route = TourRoute.MORE,
                target = WalkthroughTarget.NAV_TAB_MORE,
                title = "More & Logs",
                body = "Inspect your Time Bank ledger, verified photo proofs, and optional Bosses or Skill Tree.",
            ),
            WalkthroughStep(
                id = "qs_tab_settings",
                route = TourRoute.SETTINGS_HUB,
                target = WalkthroughTarget.NAV_TAB_SETTINGS,
                title = "Calm Settings Hub",
                body = "Search any setting, check live health chips, customize artwork, or replay any tour here anytime.",
            ),
        )

        WalkthroughTourId.CURBOX_SETUP -> listOf(
            WalkthroughStep(
                id = "cb_health_chip",
                route = TourRoute.SETTINGS_HUB,
                target = WalkthroughTarget.CURBOX_HEALTH_CHIP,
                title = "Live Health Strip",
                body = "Green means ready; amber means a permission or sync step needs attention. Tap any chip to jump straight there.",
            ),
            WalkthroughStep(
                id = "cb_lock_card",
                route = TourRoute.SETTINGS_LOCK_CURBOX,
                target = WalkthroughTarget.SETTINGS_LOCK_CARD,
                title = "6-Step Curbox Setup",
                body = "Follow the guided steps to enable 'Allow other apps', map your local group IDs, and test a safe 10s lock.",
            ),
            WalkthroughStep(
                id = "cb_top_strip",
                route = TourRoute.HOME,
                target = WalkthroughTarget.TOP_STATUS_STRIP,
                title = "Verify Live Status",
                body = "Once connected, your top bar reflects real-time Curbox enforcement and active Bum Time windows.",
            ),
        )

        WalkthroughTourId.CUSTOMIZE_FEEL_ART -> listOf(
            WalkthroughStep(
                id = "cf_open_card",
                route = TourRoute.SETTINGS_HUB,
                target = WalkthroughTarget.SETTINGS_APPEARANCE_CARD,
                title = "Appearance & Feel",
                body = "Colors, Home card artwork, tactile motion, Abyssal mode, and launcher icons all live in one calm studio.",
            ),
            WalkthroughStep(
                id = "cf_live_preview",
                route = TourRoute.SETTINGS_APPEARANCE,
                target = WalkthroughTarget.APPEARANCE_PREVIEW_BANNER,
                title = "Truth-Locked Live Preview",
                body = "Renders the exact same Home card composable. Collapse or expand it anytime while tweaking settings.",
            ),
            WalkthroughStep(
                id = "cf_art_card",
                route = TourRoute.SETTINGS_APPEARANCE,
                target = WalkthroughTarget.APPEARANCE_ART_CARD,
                title = "Independent Card Artwork",
                body = "Toggle With Art or Clean and cycle through 11 calm archival engravings — even when Boss mode is off.",
            ),
            WalkthroughStep(
                id = "cf_motion_card",
                route = TourRoute.SETTINGS_APPEARANCE,
                target = WalkthroughTarget.APPEARANCE_MOTION_CARD,
                title = "Motion & Feel Presets",
                body = "Pick Calm, Expressive, or Maximum spring feel, or expand Advanced to fine-tune individual sliders.",
            ),
        )

        WalkthroughTourId.BOSSES_SKILL_TREE -> listOf(
            WalkthroughStep(
                id = "bt_modes_card",
                route = TourRoute.SETTINGS_APPEARANCE,
                target = WalkthroughTarget.APPEARANCE_MODES_CARD,
                title = "Optional RPG Toggle",
                body = "Turn Challenges & 52 Weekly Bosses on or off anytime. Turning it off never deletes progress or disables card art.",
            ),
            WalkthroughStep(
                id = "bt_more_boss",
                route = TourRoute.MORE,
                target = WalkthroughTarget.MORE_BOSS_OR_RESTORE,
                title = "Weekly Boss / Restore Card",
                body = "View the active boss when enabled, or restore Challenges & Bosses in one tap when hidden.",
                optional = true,
            ),
            WalkthroughStep(
                id = "bt_skill_tree",
                route = TourRoute.MORE,
                target = WalkthroughTarget.MORE_SKILL_TREE_ENTRY,
                title = "17-Node Skill Tree",
                body = "Spend earned points on branch synergies that boost focus rewards and weekly boss progress.",
                optional = true,
            ),
        )
    }
}

/**
 * Pure, immutable state machine for self-healing walkthrough navigation.
 * Tested directly on the JVM (no Compose or Android runtime required).
 */
data class WalkthroughStateMachine(
    val tourId: WalkthroughTourId = WalkthroughTourId.QUICK_START,
    val steps: List<WalkthroughStep> = WalkthroughCatalog.stepsFor(WalkthroughTourId.QUICK_START),
    val currentIndex: Int = 0,
    val skippedStepIds: Set<String> = emptySet(),
    val finished: Boolean = false,
) {
    val currentStep: WalkthroughStep?
        get() = steps.getOrNull(currentIndex)

    val displayStepNumber: Int
        get() = (currentIndex + 1).coerceIn(1, steps.size.coerceAtLeast(1))

    val totalSteps: Int
        get() = steps.size

    val isLastStep: Boolean
        get() = currentIndex >= steps.lastIndex

    fun next(): WalkthroughStateMachine {
        if (steps.isEmpty() || currentIndex >= steps.lastIndex) {
            return copy(finished = true)
        }
        return copy(currentIndex = currentIndex + 1)
    }

    fun back(): WalkthroughStateMachine {
        if (currentIndex <= 0) return this
        return copy(currentIndex = currentIndex - 1)
    }

    fun skipTour(): WalkthroughStateMachine = copy(finished = true)

    /**
     * Auto-skips the current step if its anchor fails to attach within the bounded timeout.
     * Always terminates cleanly at `finished = true` when the final step is skipped.
     */
    fun autoSkipCurrentMissing(): WalkthroughStateMachine {
        val current = currentStep ?: return copy(finished = true)
        val updatedSkipped = skippedStepIds + current.id
        return if (currentIndex >= steps.lastIndex) {
            copy(skippedStepIds = updatedSkipped, finished = true)
        } else {
            copy(currentIndex = currentIndex + 1, skippedStepIds = updatedSkipped)
        }
    }

    companion object {
        fun start(tourId: WalkthroughTourId): WalkthroughStateMachine = WalkthroughStateMachine(
            tourId = tourId,
            steps = WalkthroughCatalog.stepsFor(tourId),
            currentIndex = 0,
            skippedStepIds = emptySet(),
            finished = false,
        )
    }
}

/**
 * Self-healing, morphing spotlight walkthrough overlay.
 * - Automatically navigates to each step's [TourRoute] before measuring.
 * - Waits up to [WalkthroughCatalog.ANCHOR_WAIT_TIMEOUT_MS] (1,200ms) for the anchor;
 *   if absent/hidden, gracefully shows centered fallback or auto-skips optional missing steps.
 * - Strictly clamps card placement inside `safeDrawingPadding()` so controls are never clipped.
 * - Unconditional [BackHandler] lets Android Back dismiss cleanly at any moment.
 */
@Composable
fun OnboardingPreviewOverlay(
    tourId: WalkthroughTourId = WalkthroughTourId.QUICK_START,
    onNavigateRoute: (TourRoute) -> Unit,
    onFinish: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val controller = LocalSpotlightTourController.current
    val semantics = HabitatTheme.colors
    val density = LocalDensity.current
    var machine by remember(tourId) { mutableStateOf(WalkthroughStateMachine.start(tourId)) }
    var activeRect by remember { mutableStateOf<Rect?>(null) }
    var activeCornerPx by remember { mutableFloatStateOf(with(density) { 14.dp.toPx() }) }

    // Unconditional system Back closes the tour cleanly
    BackHandler {
        onSkip()
    }

    // Activate controller registry only while overlay is mounted
    DisposableEffect(controller) {
        controller?.active = true
        onDispose {
            controller?.active = false
            controller?.clear()
        }
    }

    val step = machine.currentStep
    LaunchedEffect(machine.finished) {
        if (machine.finished) {
            onFinish()
        }
    }

    LaunchedEffect(step?.id) {
        val current = step ?: return@LaunchedEffect
        activeRect = null
        onNavigateRoute(current.route)
        val found = if (controller != null) {
            withTimeoutOrNull(WalkthroughCatalog.ANCHOR_WAIT_TIMEOUT_MS) {
                var spec: WalkthroughTargetSpec? = null
                while (spec == null) {
                    spec = controller.specFor(current.target)
                    if (spec == null) delay(40L)
                }
                spec
            }
        } else {
            null
        }
        if (found != null) {
            val padPx = with(density) { found.padding.toPx() }
            activeRect = Rect(
                left = found.bounds.left - padPx,
                top = found.bounds.top - padPx,
                right = found.bounds.right + padPx,
                bottom = found.bounds.bottom + padPx,
            )
            activeCornerPx = with(density) { found.cornerRadius.toPx() }
        } else if (current.optional) {
            // Optional hidden target (e.g. Bosses OFF) — skip smoothly without stalling
            machine = machine.autoSkipCurrentMissing()
        } else {
            // Non-optional target offscreen or mid-transition — render centered card cleanly
            activeRect = null
        }
    }

    if (step == null || machine.finished) return

    val targetRect = activeRect
    val animLeft by animateFloatAsState(
        targetValue = targetRect?.left ?: 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "spotLeft",
    )
    val animTop by animateFloatAsState(
        targetValue = targetRect?.top ?: 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "spotTop",
    )
    val animW by animateFloatAsState(
        targetValue = targetRect?.width ?: 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "spotW",
    )
    val animH by animateFloatAsState(
        targetValue = targetRect?.height ?: 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "spotH",
    )

    val accent = MaterialTheme.colorScheme.primary

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .zIndex(90f)
            .pointerInput(Unit) { detectTapGestures { /* absorb background taps during tour */ } }
            .testTag("walkthrough_overlay"),
    ) {
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val placeCardAtTop = targetRect != null && targetRect.center.y > containerHeightPx * 0.52f

        // Smooth scrim + rounded cutout
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.62f))
            if (targetRect != null && animW > 4f && animH > 4f) {
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(animLeft, animTop),
                    size = Size(animW, animH),
                    cornerRadius = CornerRadius(activeCornerPx, activeCornerPx),
                    blendMode = BlendMode.Clear,
                )
                drawRoundRect(
                    color = accent.copy(alpha = 0.90f),
                    topLeft = Offset(animLeft, animTop),
                    size = Size(animW, animH),
                    cornerRadius = CornerRadius(activeCornerPx, activeCornerPx),
                    style = Stroke(width = 3.dp.toPx()),
                )
            }
        }

        // Clamped tooltip card strictly inside safeDrawingPadding()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = when {
                targetRect == null -> Alignment.Center
                placeCardAtTop -> Alignment.TopCenter
                else -> Alignment.BottomCenter
            },
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = semantics.cardElevated,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                tonalElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .testTag("walkthrough_card"),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Step ${machine.displayStepNumber} of ${machine.totalSteps}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = accent,
                        )
                        TextButton(
                            onClick = onSkip,
                            modifier = Modifier.height(48.dp).testTag("walkthrough_skip"),
                        ) {
                            Text("Skip Tour")
                        }
                    }

                    Text(
                        text = step.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = step.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { machine = machine.back() },
                            enabled = machine.currentIndex > 0,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("walkthrough_back"),
                        ) {
                            Text("Back")
                        }
                        Button(
                            onClick = { machine = machine.next() },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("walkthrough_next"),
                        ) {
                            Text(if (machine.isLastStep) "Finish" else "Next")
                        }
                    }
                }
            }
        }
    }
}

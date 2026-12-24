package com.habitat.companion.feature.settings

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.ui.state.HabitatTabId
import kotlinx.coroutines.delay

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

/**
 * Self-healing typed spotlight walkthrough overlay powered by [WalkthroughStateMachine].
 * - Switches tabs/Settings categories automatically per step.
 * - Uses bounded 1,200ms anchor wait timeout and auto-skips hidden/missing targets (never traps!).
 * - Never renders an orphan cutout at `(0, 0)`.
 * - Clamps strictly inside `WindowInsets.safeDrawing` for punch-hole phones & Honor Pad 10.
 */
@Composable
fun OnboardingPreviewOverlay(
    tourKind: WalkthroughTourKind = WalkthroughTourKind.QUICK_START,
    bossesEnabled: Boolean,
    availableTabs: Set<HabitatTabId>,
    reduceMotion: Boolean,
    onNavigateToStep: (WalkthroughStepDef) -> Unit,
    onFinish: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val controller = LocalSpotlightTourController.current
    val semantics = HabitatTheme.colors
    val density = LocalDensity.current

    val machine = remember(tourKind) { WalkthroughStateMachine(tourKind) }
    var activeStep by remember(tourKind) {
        mutableStateOf(machine.start(bossesEnabled = bossesEnabled, availableTabs = availableTabs))
    }
    var stepRevision by remember(tourKind) { mutableIntStateOf(0) }
    var activeSpec by remember { mutableStateOf<WalkthroughTargetSpec?>(null) }

    // Activate typed anchor registration while overlay is mounted
    DisposableEffect(controller) {
        controller?.active = true
        onDispose {
            controller?.active = false
            controller?.clear()
        }
    }

    // Back always dismisses immediately — zero soft-lock possible
    BackHandler {
        machine.skipAll()
        onSkip()
    }

    // If initial start found zero valid steps, finish cleanly
    LaunchedEffect(activeStep, stepRevision) {
        val step = activeStep
        if (step == null) {
            onFinish()
            return@LaunchedEffect
        }
        onNavigateToStep(step)
        activeSpec = null

        // Bounded 1,200ms wait polling for the typed target rect to attach
        val pollMs = 60L
        val maxAttempts = (WalkthroughStateMachine.ANCHOR_TIMEOUT_MS / pollMs).toInt().coerceAtLeast(1)
        var found: WalkthroughTargetSpec? = null
        repeat(maxAttempts) {
            val candidate = controller?.specFor(step.target)
            if (candidate != null && candidate.bounds.width > 4f && candidate.bounds.height > 4f) {
                found = candidate
                return@repeat
            }
            delay(pollMs)
        }
        if (found != null) {
            activeSpec = found
        } else {
            // Gracefully auto-skip unmounted/hidden targets instead of showing an orphan spotlight
            val nextStep = machine.onTargetMissingOrTimeout(
                bossesEnabled = bossesEnabled,
                availableTabs = availableTabs,
            )
            if (nextStep == null) {
                onFinish()
            } else {
                activeStep = nextStep
                stepRevision += 1
            }
        }
    }

    // Live-follow anchor bounds as user rotates or scrolls settles
    val liveSpec = activeStep?.let { controller?.specFor(it.target) } ?: activeSpec
    val padPx = with(density) { (liveSpec?.padding ?: 6.dp).toPx() }
    val targetRect = remember(liveSpec, padPx) {
        liveSpec?.bounds?.inflate(padPx)
    }
    val safeTargetRect = targetRect ?: Rect.Zero
    val animatedRect by animateRectAsState(
        targetValue = safeTargetRect,
        animationSpec = if (reduceMotion || targetRect == null) snap() else spring(dampingRatio = 0.85f, stiffness = 360f),
        label = "spotlight_rect",
    )

    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val scrimColor = Color.Black.copy(alpha = 0.68f)
    val accent = MaterialTheme.colorScheme.primary

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onLayoutRectChanged(throttleMillis = 32L, debounceMillis = 32L) { bounds ->
                val root = bounds.boundsInRoot
                controller?.rootOffset = Offset(root.left.toFloat(), root.top.toFloat())
            }
            .pointerInput(Unit) {
                // Consume background taps while keeping overlay buttons & Skip responsive
                detectTapGestures { }
            }
            .testTag("walkthrough_overlay"),
    ) {
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val drawCutout = targetRect != null && animatedRect.width > 4f && animatedRect.height > 4f

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
        ) {
            drawRect(color = scrimColor)
            if (drawCutout) {
                val cornerPx = (liveSpec?.cornerRadius ?: 16.dp).toPx()
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(animatedRect.left, animatedRect.top),
                    size = Size(animatedRect.width, animatedRect.height),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    blendMode = BlendMode.Clear,
                )
                drawRoundRect(
                    color = accent.copy(alpha = 0.92f),
                    topLeft = Offset(animatedRect.left, animatedRect.top),
                    size = Size(animatedRect.width, animatedRect.height),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }

        val step = activeStep
        if (step != null) {
            val placeAbove = drawCutout && animatedRect.center.y > containerHeightPx * 0.56f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(safeInsets)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                contentAlignment = if (placeAbove) Alignment.TopCenter else Alignment.BottomCenter,
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = semantics.sheetContainer,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 460.dp)
                        .testTag("walkthrough_callout_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${tourKind.title.uppercase()} · STEP ${machine.stepNumber} OF ${machine.totalSteps}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = HabitatMono,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = accent,
                            )
                            IconButton(
                                onClick = {
                                    machine.skipAll()
                                    onSkip()
                                },
                                modifier = Modifier.testTag("walkthrough_close_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Skip Tour",
                                    tint = semantics.mutedCaption,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        AnimatedContent(
                            targetState = step,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "walkthrough_step_text",
                        ) { current ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = current.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = current.body,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = {
                                    machine.skipAll()
                                    onSkip()
                                },
                                modifier = Modifier.height(48.dp).testTag("walkthrough_skip_button"),
                            ) {
                                Text("Skip Tour")
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (machine.currentIndex > 0) {
                                    OutlinedButton(
                                        onClick = {
                                            val prev = machine.back()
                                            if (prev != null) {
                                                activeStep = prev
                                                stepRevision += 1
                                            }
                                        },
                                        modifier = Modifier.height(48.dp).testTag("walkthrough_back_button"),
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Back")
                                    }
                                }
                                Button(
                                    onClick = {
                                        val next = machine.next(
                                            bossesEnabled = bossesEnabled,
                                            availableTabs = availableTabs,
                                        )
                                        if (next == null) {
                                            onFinish()
                                        } else {
                                            activeStep = next
                                            stepRevision += 1
                                        }
                                    },
                                    modifier = Modifier.height(48.dp).testTag("walkthrough_next_button"),
                                ) {
                                    Text(if (machine.isLastStep) "Done" else "Next")
                                    if (!machine.isLastStep) {
                                        Spacer(Modifier.width(4.dp))
                                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

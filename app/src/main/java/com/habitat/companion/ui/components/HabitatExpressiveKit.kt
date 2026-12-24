package com.habitat.companion.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.habitat.companion.core.theme.BurstKinematics
import com.habitat.companion.core.theme.HabitatHaptics
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.HapticStrength
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.ParticleBurstMode
import com.habitat.companion.core.theme.SurfaceContrastStyle
import com.habitat.companion.core.theme.burstKinematicsFor
import com.habitat.companion.core.theme.clampSliderThicknessDp
import com.habitat.companion.core.theme.cookieScallopShape
import com.habitat.companion.core.theme.metrolistGroupShape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ─────────────────────────────────────────────────────────────────────────────
// 1. PURE-JVM BOUNDED PARTICLE BURST POOL (Zero heap churn per tap!)
// ─────────────────────────────────────────────────────────────────────────────

/** Context-specific micro-reaction style for [HabitatBurstEffect]. */
enum class BurstKind {
    /** Theme reroll / artwork swap: liquid dots scatter outward and coalesce back. */
    REROLL_COALESCE,
    /** Task complete / Anki claim / Shop purchase: crisp radial celebration burst. */
    CELEBRATE,
    /** Boss strike / poke / defeat: directional impact sparks + shockwave ring. */
    BOSS_IMPACT,
    /** Start Focus / Use Bum Time / Unlock Aspect: magnetic implode-then-bloom pulse. */
    BLOOM_PULSE,
}

/** Single pre-allocated particle slot inside [BurstParticlePool]. */
class BurstParticle {
    var active: Boolean = false
    var originX: Float = 0f
    var originY: Float = 0f
    var angle: Float = 0f
    var speed: Float = 0f
    var baseRadius: Float = 4f
    var age: Float = 0f
    var duration: Float = 0.55f
    var colorArgb: Long = 0L
    var swirl: Float = 0f
    var isShard: Boolean = false
    var coalesceBack: Boolean = false
}

/**
 * Pure-JVM bounded particle pool (`MAX_PARTICLES = 24`) with zero dynamic growth and
 * zero allocations during animation frames. Unit-tested directly in `Phase8UnifiedOverhaulTest`.
 */
class BurstParticlePool(val maxParticles: Int = MAX_PARTICLES) {
    val slots: Array<BurstParticle> = Array(maxParticles.coerceIn(4, 32)) { BurstParticle() }
    var activeRingAge: Float = 1f
    var ringDuration: Float = 0.42f
    var ringOriginX: Float = 0f
    var ringOriginY: Float = 0f
    var ringColorArgb: Long = 0L
    var ringMaxRadius: Float = 120f
    private var cursor: Int = 0
    private var seq: Int = 1

    /** Returns count of currently active particles. */
    fun activeCount(): Int = slots.count { it.active }

    /** Emits a bounded burst using pre-allocated slots (overwrites oldest if saturated). */
    fun emit(
        originX: Float,
        originY: Float,
        colorArgb: Long,
        kind: BurstKind,
        mode: ParticleBurstMode,
        kinematics: BurstKinematics,
    ) {
        if (mode == ParticleBurstMode.OFF) {
            clear()
            return
        }
        val count = when (mode) {
            ParticleBurstMode.SUBTLE -> 10
            ParticleBurstMode.VIBRANT -> 18
            ParticleBurstMode.OFF -> 0
        }.coerceAtMost(slots.size)

        val baseSpeed = when (kind) {
            BurstKind.REROLL_COALESCE -> 150f
            BurstKind.CELEBRATE -> 195f
            BurstKind.BOSS_IMPACT -> 260f
            BurstKind.BLOOM_PULSE -> 135f
        } * kinematics.velocityScale

        for (i in 0 until count) {
            val slot = slots[cursor]
            cursor = (cursor + 1) % slots.size
            seq++
            val hashA = ((seq * 1103515245 + 12345) ushr 16 and 0x7FFF) / 32767f
            val baseAngle = (i.toFloat() / count.toFloat()) * (2f * PI.toFloat()) + (hashA - 0.5f) * 0.45f
            slot.active = true
            slot.originX = originX
            slot.originY = originY
            slot.angle = baseAngle
            slot.speed = baseSpeed * (0.62f + hashA * 0.72f)
            slot.baseRadius = (3.4f + hashA * 4.2f) * kinematics.particleScale
            slot.age = 0f
            slot.duration = if (kind == BurstKind.REROLL_COALESCE) 0.62f else 0.48f + hashA * 0.14f
            slot.colorArgb = colorArgb
            slot.swirl = kinematics.swirlFactor * (if (i % 2 == 0) 1f else -1f)
            slot.isShard = (kind == BurstKind.BOSS_IMPACT && i % 3 == 0)
            slot.coalesceBack = (kind == BurstKind.REROLL_COALESCE)
        }

        ringOriginX = originX
        ringOriginY = originY
        ringColorArgb = colorArgb
        ringMaxRadius = (if (kind == BurstKind.BOSS_IMPACT) 150f else 110f) * kinematics.ringExpansion
        activeRingAge = 0f
    }

    /** Advances all active slots by [dtSeconds]; returns true if anything remains animating. */
    fun step(dtSeconds: Float): Boolean {
        val dt = dtSeconds.coerceIn(0f, 0.05f)
        var anyActive = false
        for (p in slots) {
            if (!p.active) continue
            p.age += dt
            if (p.age >= p.duration) {
                p.active = false
            } else {
                anyActive = true
            }
        }
        if (activeRingAge < 1f) {
            activeRingAge = (activeRingAge + dt / ringDuration).coerceAtMost(1f)
            if (activeRingAge < 1f) anyActive = true
        }
        return anyActive
    }

    /** Immediately clears all particles (used on `Reduce Motion` or lifecycle pause). */
    fun clear() {
        for (p in slots) p.active = false
        activeRingAge = 1f
    }

    companion object {
        const val MAX_PARTICLES = 24
    }
}

/** Root-level trigger handle provided via [LocalBurstController]. */
@Stable
class HabitatBurstController(
    val pool: BurstParticlePool = BurstParticlePool(),
) {
    internal var triggerTick by mutableLongStateOf(0L)

    fun fire(
        rootPosition: Offset,
        color: Color,
        kind: BurstKind,
        mode: ParticleBurstMode,
        kinematics: BurstKinematics,
        reduceMotion: Boolean,
    ) {
        if (reduceMotion || mode == ParticleBurstMode.OFF) {
            pool.clear()
            return
        }
        pool.emit(
            originX = rootPosition.x,
            originY = rootPosition.y,
            colorArgb = color.value.toLong(),
            kind = kind,
            mode = mode,
            kinematics = kinematics,
        )
        triggerTick++
    }
}

val LocalBurstController = staticCompositionLocalOf { HabitatBurstController() }

/**
 * Full-screen non-blocking GPU Canvas overlay rendering liquid-dot bursts and shockwave rings.
 * Pauses frame ticks completely when idle (`pool.activeCount() == 0`) or `Lifecycle < RESUMED`.
 */
@Composable
fun HabitatBurstOverlay(
    controller: HabitatBurstController,
    modifier: Modifier = Modifier,
) {
    val tuning = LocalHabitatMotionTuning.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var frameCounter by remember { mutableLongStateOf(0L) }
    var rootTopLeft by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(controller.triggerTick, tuning.reduceMotion, tuning.particleBurstMode, lifecycleOwner) {
        if (tuning.reduceMotion || tuning.particleBurstMode == ParticleBurstMode.OFF) {
            controller.pool.clear()
            frameCounter++
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNs = 0L
            while (controller.pool.activeCount() > 0 || controller.pool.activeRingAge < 1f) {
                val keepRunning = withFrameNanos { ns ->
                    val dt = if (lastNs == 0L) 0.016f else ((ns - lastNs) / 1_000_000_000f)
                    lastNs = ns
                    controller.pool.step(dt)
                }
                frameCounter++
                if (!keepRunning) break
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords -> rootTopLeft = coords.positionInRoot() },
    ) {
        // Read frameCounter strictly inside Draw phase so bursts NEVER recompose the tree
        @Suppress("UNUSED_VARIABLE")
        val tick = frameCounter
        val pool = controller.pool
        if (pool.activeRingAge < 1f) {
            val t = pool.activeRingAge
            val eased = 1f - (1f - t) * (1f - t)
            val alpha = (1f - t) * 0.45f
            if (alpha > 0.01f) {
                drawCircle(
                    color = Color(pool.ringColorArgb.toULong()).copy(alpha = alpha),
                    radius = (pool.ringMaxRadius * eased).coerceAtLeast(4f),
                    center = Offset(pool.ringOriginX - rootTopLeft.x, pool.ringOriginY - rootTopLeft.y),
                    style = Stroke(width = (3.dp.toPx() * (1f - t * 0.6f)).coerceAtLeast(1f)),
                )
            }
        }
        for (p in pool.slots) {
            if (!p.active) continue
            val u = (p.age / p.duration).coerceIn(0f, 1f)
            val travel = if (p.coalesceBack) {
                // Burst outward first half, magnetically coalesce back second half
                sin(u * PI.toFloat()) * p.speed * 0.46f
            } else {
                val ease = 1f - (1f - u) * (1f - u) * (1f - u)
                ease * p.speed * 0.56f
            }
            val a = p.angle + p.swirl * u * 1.4f
            val px = p.originX - rootTopLeft.x + cos(a) * travel
            val py = p.originY - rootTopLeft.y + sin(a) * travel
            val fade = if (p.coalesceBack) (1f - u * 0.55f) else (1f - u)
            val radius = (p.baseRadius * (if (p.coalesceBack) 0.7f + 0.5f * sin(u * PI.toFloat()) else (1f - u * 0.45f))).coerceAtLeast(1.2f)
            val color = Color(p.colorArgb.toULong()).copy(alpha = fade.coerceIn(0f, 1f) * 0.90f)
            if (p.isShard) {
                val tailX = px - cos(a) * radius * 2.2f
                val tailY = py - sin(a) * radius * 2.2f
                drawLine(color = color, start = Offset(tailX, tailY), end = Offset(px, py), strokeWidth = radius * 0.85f, cap = StrokeCap.Round)
            } else {
                drawCircle(color = color, radius = radius, center = Offset(px, py))
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. METROLIST GROUPED STACKS, FLOOD ROWS & EXPRESSIVE M3 1.5.0 SWITCH
// ─────────────────────────────────────────────────────────────────────────────

/** Container card positioned inside a [HabitatGroupedStack] with outer/inner corner rhythm. */
@Composable
fun HabitatGroupedCard(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val tuning = LocalHabitatMotionTuning.current
    val semantics = HabitatTheme.colors
    val shape = remember(index, count, tuning.cardCornerDp, tuning.innerGroupCornerDp, tuning.cornerShapeFamily) {
        metrolistGroupShape(
            index = index,
            count = count,
            outerCorner = tuning.cardCornerDp,
            innerCorner = tuning.innerGroupCornerDp,
            family = tuning.cornerShapeFamily,
        )
    }
    val baseBg = containerColor ?: when (tuning.surfaceContrast) {
        SurfaceContrastStyle.FLAT -> semantics.card
        SurfaceContrastStyle.SUBTLE_ELEVATION -> semantics.cardElevated
        SurfaceContrastStyle.OUTLINED_INK -> semantics.cardElevated
    }
    val targetBg = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f + tuning.colorVibrancy * 0.16f)
    } else {
        baseBg
    }
    val animatedBg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(if (tuning.reduceMotion) 0 else 180),
        label = "grouped_card_bg",
    )
    val border = when {
        selected -> BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
        tuning.surfaceContrast == SurfaceContrastStyle.OUTLINED_INK -> BorderStroke(0.75.dp, semantics.subtleBorder)
        else -> null
    }
    val tonal = if (tuning.surfaceContrast == SurfaceContrastStyle.SUBTLE_ELEVATION) 2.dp else 0.dp

    Surface(
        shape = shape,
        color = animatedBg,
        border = border,
        tonalElevation = tonal,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(shape)
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                },
            ),
    ) {
        content()
    }
}

/**
 * Full-row accent color flood selector (Metrolist signature): tapping floods the whole row
 * smoothly with accent tint rather than drawing tiny isolated radio circles.
 */
@Composable
fun HabitatFloodRow(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
    count: Int = 1,
    content: @Composable () -> Unit,
) {
    HabitatGroupedCard(
        index = index,
        count = count,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
    ) {
        content()
    }
}

/**
 * Expressive M3 `1.5.0` Switch with thick thumb and morphing embedded `✓` / `✕` icon.
 */
@Composable
fun HabitatExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val tuning = LocalHabitatMotionTuning.current
    val haptics = LocalHapticFeedback.current
    Switch(
        checked = checked,
        onCheckedChange = { next ->
            if (tuning.hapticStrength != HapticStrength.OFF) {
                HabitatHaptics.tick(haptics, strong = false, reduceMotion = tuning.reduceMotion)
            }
            onCheckedChange(next)
        },
        enabled = enabled,
        modifier = modifier,
        thumbContent = {
            AnimatedContent(
                targetState = checked,
                transitionSpec = {
                    (fadeIn(tween(110)) + scaleIn(initialScale = 0.7f)) togetherWith
                        (fadeOut(tween(90)) + scaleOut(targetScale = 0.7f))
                },
                label = "switch_thumb_icon",
            ) { on ->
                Icon(
                    imageVector = if (on) Icons.Rounded.Check else Icons.Rounded.Close,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            }
        },
        colors = SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            checkedIconColor = MaterialTheme.colorScheme.primary,
            uncheckedIconColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        ),
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// 3. CONNECTED MORPHING BUTTON GROUP, MORPH PRIMARY & EXPANDING PILL
// ─────────────────────────────────────────────────────────────────────────────

/** Descriptor for one button inside [HabitatConnectedButtonGroup]. */
@Immutable
data class ConnectedGroupAction(
    val label: String,
    val icon: ImageVector,
    val enabled: Boolean = true,
    val isPrimary: Boolean = false,
    val testTag: String? = null,
    val weight: Float = if (isPrimary) 1.45f else 1f,
    val burstKind: BurstKind? = null,
    val onClick: () -> Unit,
)

/**
 * Metrolist-grade **Connected Morphing Button Group**: wide rounded-rect primary pill flanked
 * by squircle secondary buttons. Pressing one magnetically squishes & morphs its corners while
 * neighboring buttons subtly yield apart via coupled spring physics (GPU `graphicsLayer`).
 */
@Composable
fun HabitatConnectedButtonGroup(
    actions: List<ConnectedGroupAction>,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    val tuning = LocalHabitatMotionTuning.current
    val burstController = LocalBurstController.current
    val haptics = LocalHapticFeedback.current
    var pressedIndex by remember { mutableStateOf<Int?>(null) }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.forEachIndexed { idx, action ->
            val isPressed = pressedIndex == idx
            val interaction = remember { MutableInteractionSource() }
            val down by interaction.collectIsPressedAsState()
            LaunchedEffect(down) {
                if (down) pressedIndex = idx else if (pressedIndex == idx) pressedIndex = null
            }

            val neighborShiftPx by animateFloatAsState(
                targetValue = when {
                    tuning.reduceMotion || pressedIndex == null || pressedIndex == idx -> 0f
                    idx < (pressedIndex ?: 0) -> -4f * tuning.magneticPullDepth
                    else -> 4f * tuning.magneticPullDepth
                },
                animationSpec = tuning.floatSpring(),
                label = "connected_yield_$idx",
            )
            val cornerTarget by animateDpAsState(
                targetValue = when {
                    isPressed -> 24.dp
                    action.isPrimary -> 22.dp
                    else -> 12.dp
                },
                animationSpec = tuning.dpSpring(),
                label = "connected_corner_$idx",
            )
            val innerCorner by animateDpAsState(
                targetValue = if (isPressed) 14.dp else 6.dp,
                animationSpec = tuning.dpSpring(),
                label = "connected_inner_$idx",
            )
            val shape = metrolistGroupShape(
                index = idx,
                count = actions.size,
                outerCorner = cornerTarget,
                innerCorner = innerCorner,
            )
            val scale by animateFloatAsState(
                targetValue = if (isPressed && !tuning.reduceMotion) 0.94f else 1f,
                animationSpec = tuning.floatSpring(),
                label = "connected_scale_$idx",
            )
            var centerRoot by remember { mutableStateOf(Offset.Zero) }
            val container = if (action.isPrimary) {
                if (action.enabled) accentColor else accentColor.copy(alpha = 0.28f)
            } else {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (action.enabled) 0.95f else 0.45f)
            }
            val fg = if (action.isPrimary) {
                MaterialTheme.colorScheme.onPrimary.copy(alpha = if (action.enabled) 1f else 0.65f)
            } else {
                MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = if (action.enabled) 1f else 0.55f)
            }

            val secondaryBurstColor = MaterialTheme.colorScheme.secondary
            Surface(
                shape = shape,
                color = container,
                modifier = Modifier
                    .weight(action.weight)
                    .height(50.dp)
                    .onGloballyPositioned { coords ->
                        val p = coords.positionInRoot()
                        centerRoot = Offset(p.x + coords.size.width * 0.5f, p.y + coords.size.height * 0.5f)
                    }
                    .graphicsLayer {
                        translationX = neighborShiftPx
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(shape)
                    .clickable(
                        enabled = action.enabled,
                        interactionSource = interaction,
                        indication = ripple(bounded = true),
                        onClick = {
                            if (tuning.hapticStrength != HapticStrength.OFF) {
                                HabitatHaptics.tick(haptics, strong = action.isPrimary, reduceMotion = tuning.reduceMotion)
                            }
                            if (action.burstKind != null) {
                                burstController.fire(
                                    rootPosition = centerRoot,
                                    color = if (action.isPrimary) accentColor else secondaryBurstColor,
                                    kind = action.burstKind,
                                    mode = tuning.particleBurstMode,
                                    kinematics = burstKinematicsFor(tuning.paletteStyleMode),
                                    reduceMotion = tuning.reduceMotion,
                                )
                            }
                            action.onClick()
                        },
                    )
                    .let { if (action.testTag != null) it.testTag(action.testTag) else it },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(action.icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Primary CTA that morphs smoothly between a rounded-rect pill and a scalloped badge
 * while [processing] or [active] is true — zero generic spinning rings.
 */
@Composable
fun HabitatMorphPrimaryButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    burstKind: BurstKind? = BurstKind.BLOOM_PULSE,
) {
    val tuning = LocalHabitatMotionTuning.current
    val burstController = LocalBurstController.current
    var centerRoot by remember { mutableStateOf(Offset.Zero) }
    val shape = if (active && tuning.shapeMorphAmount > 0.05f) {
        cookieScallopShape(lobes = 12, depth = 0.045f)
    } else {
        RoundedCornerShape(if (active) 14.dp else 24.dp)
    }
    Surface(
        shape = shape,
        color = if (enabled) accentColor else accentColor.copy(alpha = 0.30f),
        modifier = modifier
            .height(50.dp)
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                centerRoot = Offset(p.x + coords.size.width * 0.5f, p.y + coords.size.height * 0.5f)
            }
            .clip(shape)
            .clickable(enabled = enabled) {
                if (burstKind != null) {
                    burstController.fire(
                        rootPosition = centerRoot,
                        color = accentColor,
                        kind = burstKind,
                        mode = tuning.particleBurstMode,
                        kinematics = burstKinematicsFor(tuning.paletteStyleMode),
                        reduceMotion = tuning.reduceMotion,
                    )
                }
                onClick()
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Circular icon button that smoothly widens into a rounded-rect countdown pill displaying
 * live `MM:SS` text while [expandedText] is non-null (active Focus, Override, Change Delay, Test Lock).
 */
@Composable
fun HabitatExpandingPill(
    icon: ImageVector,
    contentDescription: String,
    expandedText: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    val tuning = LocalHabitatMotionTuning.current
    val expanded = !expandedText.isNullOrBlank()
    val corner by animateDpAsState(
        targetValue = if (expanded) 16.dp else 24.dp,
        animationSpec = tuning.dpSpring(),
        label = "expanding_pill_corner",
    )
    val bg by animateColorAsState(
        targetValue = if (expanded) accentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = tween(160),
        label = "expanding_pill_bg",
    )
    Surface(
        shape = RoundedCornerShape(corner),
        color = bg,
        border = BorderStroke(0.75.dp, if (expanded) accentColor.copy(alpha = 0.5f) else HabitatTheme.colors.subtleBorder),
        modifier = modifier
            .height(48.dp)
            .widthIn(min = 48.dp)
            .clip(RoundedCornerShape(corner))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (expanded) 12.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (expanded) accentColor else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
            if (expanded) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = expandedText.orEmpty(),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = HabitatMono,
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold,
                    ),
                    color = accentColor,
                    maxLines = 1,
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 4. STANDARD / WAVY PROGRESS BAR, DOTTED THICK SLIDER & CURBOX TICK RULER
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Dual-mode **Standard | Wavy** progress bar driven globally by `LocalHabitatMotionTuning.sliderStyle`.
 * Sinusoidal wave pauses cleanly when `Lifecycle < RESUMED`, `reduceMotion` is ON, or progress is 0/1.
 */
@Composable
fun HabitatProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = color.copy(alpha = 0.16f),
    heightDp: Dp? = null,
    allowWavy: Boolean = false,
) {
    val tuning = LocalHabitatMotionTuning.current
    val clamped = progress.coerceIn(0f, 1f)
    val effectiveHeight = heightDp ?: (tuning.effectiveSliderThicknessDp + 2.dp).coerceIn(4.dp, 10.dp)
    val wavy = allowWavy && tuning.useWavyProgress && !tuning.reduceMotion && clamped > 0.01f && clamped < 0.999f

    val phase = if (wavy) {
        val inf = rememberInfiniteTransition(label = "wavy_progress")
        val v by inf.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI.toFloat()),
            animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
            label = "wave_phase",
        )
        v
    } else {
        0f
    }

    val strokePx = remember { mutableStateOf(Path()) }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(if (wavy) effectiveHeight + 4.dp else effectiveHeight),
    ) {
        val midY = size.height * 0.5f
        val thickness = effectiveHeight.toPx().coerceAtLeast(3f)
        val activeEnd = (size.width * clamped).coerceIn(0f, size.width)
        // Inactive track
        drawLine(
            color = trackColor,
            start = Offset(activeEnd, midY),
            end = Offset(size.width, midY),
            strokeWidth = (thickness * 0.72f).coerceAtLeast(2f),
            cap = StrokeCap.Round,
        )
        if (activeEnd <= 1f) return@Canvas
        if (!wavy) {
            drawLine(
                color = color,
                start = Offset(0f, midY),
                end = Offset(activeEnd, midY),
                strokeWidth = thickness,
                cap = StrokeCap.Round,
            )
        } else {
            val path = strokePx.value
            path.reset()
            val amp = (thickness * 0.42f).coerceIn(1.5f, 4.2f)
            val wavelength = 28.dp.toPx().coerceAtLeast(18f)
            val step = 6f
            var x = 0f
            while (x <= activeEnd) {
                val y = midY + sin((x / wavelength) * (2f * PI.toFloat()) - phase) * amp
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += step
            }
            val endY = midY + sin((activeEnd / wavelength) * (2f * PI.toFloat()) - phase) * amp
            path.lineTo(activeEnd, endY)
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = thickness * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

/**
 * Metrolist-inspired **Dotted Thick Slider** (`2..8dp` track) with crisp dotted track marks,
 * vertical-bar thumb handle, and optional `↺` reset button.
 */
@Composable
fun HabitatDottedSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    modifier: Modifier = Modifier,
    defaultValue: Float? = null,
    steps: Int = 6,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    thicknessOverrideDp: Float? = null,
) {
    val tuning = LocalHabitatMotionTuning.current
    val haptics = LocalHapticFeedback.current
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.001f)
    val frac = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val trackThick = clampSliderThicknessDp(thicknessOverrideDp ?: tuning.sliderThicknessDp).dp

    fun updateFromX(x: Float, width: Float) {
        val ratio = (x / width.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val raw = valueRange.start + ratio * span
        onValueChange(raw.coerceIn(valueRange.start, valueRange.endInclusive))
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .pointerInput(valueRange) {
                    detectTapGestures { offset ->
                        updateFromX(offset.x, size.width.toFloat())
                        if (tuning.hapticStrength != HapticStrength.OFF) {
                            HabitatHaptics.tick(haptics, strong = false, reduceMotion = tuning.reduceMotion)
                        }
                    }
                }
                .pointerInput(valueRange) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        updateFromX(change.position.x, size.width.toFloat())
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val midY = size.height * 0.5f
                val padX = 10.dp.toPx()
                val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                val thickPx = trackThick.toPx()
                val thumbX = padX + usableW * frac
                val thumbGap = 8.dp.toPx()

                // Inactive track
                drawLine(
                    color = accentColor.copy(alpha = 0.20f),
                    start = Offset((thumbX + thumbGap).coerceAtMost(size.width - padX), midY),
                    end = Offset(size.width - padX, midY),
                    strokeWidth = (thickPx * 0.85f).coerceAtLeast(2f),
                    cap = StrokeCap.Round,
                )
                // Active filled track
                if (thumbX - thumbGap > padX) {
                    drawLine(
                        color = accentColor,
                        start = Offset(padX, midY),
                        end = Offset(thumbX - thumbGap, midY),
                        strokeWidth = thickPx,
                        cap = StrokeCap.Round,
                    )
                }
                // Dotted step notches
                val tickCount = steps.coerceIn(2, 16)
                for (i in 0..tickCount) {
                    val tx = padX + (i.toFloat() / tickCount.toFloat()) * usableW
                    if (kotlin.math.abs(tx - thumbX) < thumbGap) continue
                    val dotColor = if (tx < thumbX) Color.White.copy(alpha = 0.45f) else accentColor.copy(alpha = 0.45f)
                    drawCircle(color = dotColor, radius = (thickPx * 0.26f).coerceIn(1.2f, 2.5f), center = Offset(tx, midY))
                }
                // Vertical-bar thumb handle
                val barW = (4.dp.toPx()).coerceAtLeast(3f)
                val barH = (22.dp.toPx()).coerceAtLeast(16f)
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(thumbX - barW * 0.5f, midY - barH * 0.5f),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f),
                )
            }
        }
        if (defaultValue != null) {
            IconButton(
                onClick = { onValueChange(defaultValue) },
                enabled = kotlin.math.abs(value - defaultValue) > span * 0.01f,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Reset to default",
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Labeled [HabitatDottedSlider] overload showing title, live monospace readout, optional
 * reset action, and accessible `testTag`.
 */
@Composable
fun HabitatDottedSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    valueLabel: String,
    onValueChange: (Float) -> Unit,
    onReset: (() -> Unit)? = null,
    testTag: String? = null,
    modifier: Modifier = Modifier,
    steps: Int = 6,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    thicknessOverrideDp: Float? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().let { if (testTag != null) it.testTag(testTag) else it },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = HabitatMono,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = accentColor,
                maxLines = 1,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            HabitatDottedSlider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                modifier = Modifier.weight(1f),
                defaultValue = null,
                steps = steps,
                accentColor = accentColor,
                thicknessOverrideDp = thicknessOverrideDp,
            )
            if (onReset != null) {
                IconButton(onClick = onReset) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Reset $label",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/** Option item for [HabitatDropdownRow]. */
@Immutable
data class HabitatDropdownOption<T>(
    val value: T,
    val label: String,
    val subtitle: String? = null,
    val icon: ImageVector? = null,
)

/**
 * Clean single-line M3 dropdown selector row eliminating wall-of-chips clutter across Settings.
 * Minimum 48dp touch target, current selection pill + chevron, and crisp checkmarked menu.
 */
@Composable
fun <T> HabitatDropdownRow(
    title: String,
    options: List<HabitatDropdownOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    trailingHeader: (@Composable () -> Unit)? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    testTag: String? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedOption = remember(options, selected) {
        options.firstOrNull { it.value == selected } ?: options.firstOrNull()
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .let { if (testTag != null) it.testTag(testTag) else it },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (subtitle != null) 60.dp else 52.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { expanded = true }
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    trailingHeader?.invoke()
                }
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accentColor.copy(alpha = 0.12f),
                border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.28f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    selectedOption?.icon?.let { optIcon ->
                        Icon(
                            imageVector = optIcon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Text(
                        text = selectedOption?.label ?: "Select",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Change $title",
                        tint = accentColor,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = 210.dp),
        ) {
            options.forEach { option ->
                val isSelected = option.value == selected
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                ),
                                color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface,
                            )
                            if (option.subtitle != null) {
                                Text(
                                    text = option.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    leadingIcon = option.icon?.let { ic ->
                        {
                            Icon(
                                imageVector = ic,
                                contentDescription = null,
                                tint = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = accentColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else null,
                    onClick = {
                        expanded = false
                        onSelect(option.value)
                    },
                )
            }
        }
    }
}

/** Pure-JVM focus duration clamping utility (`5..180` mins). */
fun clampFocusDurationMinutes(minutes: Int, minMinutes: Int = 5, maxMinutes: Int = 180): Int {
    val lo = minMinutes.coerceAtLeast(1)
    val hi = maxMinutes.coerceAtLeast(lo)
    return minutes.coerceIn(lo, hi)
}

/** Pure-JVM helper returning the nearest preset minute value. */
fun snapToDurationPreset(minutes: Int, presets: List<Int>): Int {
    if (presets.isEmpty()) return clampFocusDurationMinutes(minutes)
    return presets.minByOrNull { kotlin.math.abs(it - minutes) } ?: clampFocusDurationMinutes(minutes)
}

/**
 * Curbox-grade **Precision Horizontal Tick-Ruler Scrubber** for selecting focus sprint minutes:
 * - Giant centered tabular numeral (`25` `mins`) with rolling digit morph; tap to type exact minutes!
 * - Smooth 120Hz `LazyRow` + `rememberSnapFlingBehavior` inertia wheel (`1m` razor ticks, `5m` medium, `15m` tall + labels)
 * - Left/right edge fade masks, bold center accent needle, crisp detent haptics
 * - Compact preset pills (`15 | 25 | 45 | 60 | 90`)
 */
@Composable
fun CurboxTickRuler(
    selectedMinutes: Int,
    onSelectMinutes: (Int) -> Unit,
    modifier: Modifier = Modifier,
    presets: List<Int> = listOf(15, 25, 45, 60, 90),
    accentColor: Color = MaterialTheme.colorScheme.primary,
    minMinutes: Int = 5,
    maxMinutes: Int = 120,
) {
    val tuning = LocalHabitatMotionTuning.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val safeMin = minMinutes.coerceAtLeast(1)
    val safeMax = maxMinutes.coerceAtLeast(safeMin + 5)
    val count = safeMax - safeMin + 1
    val clampedSel = clampFocusDurationMinutes(selectedMinutes, safeMin, safeMax)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (clampedSel - safeMin).coerceIn(0, count - 1))
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val tickStepDp = 12.dp
    val density = LocalDensity.current
    var showDirectInput by remember { mutableStateOf(false) }
    var directInputText by remember { mutableStateOf(clampedSel.toString()) }
    var lastEmitted by remember { mutableIntStateOf(clampedSel) }

    // Sync wheel if external caller (e.g. preset chip or dialog) updates selectedMinutes
    LaunchedEffect(clampedSel) {
        val targetIdx = (clampedSel - safeMin).coerceIn(0, count - 1)
        if (!listState.isScrollInProgress && listState.firstVisibleItemIndex != targetIdx) {
            lastEmitted = clampedSel
            if (tuning.reduceMotion) {
                listState.scrollToItem(targetIdx)
            } else {
                listState.animateScrollToItem(targetIdx)
            }
        }
    }

    // Read center tick during smooth fling/scroll with crisp haptic detents
    LaunchedEffect(listState, safeMin, safeMax) {
        snapshotFlow {
            val stepPx = with(density) { tickStepDp.toPx() }.coerceAtLeast(1f)
            val idx = listState.firstVisibleItemIndex +
                if (listState.firstVisibleItemScrollOffset > stepPx * 0.5f) 1 else 0
            (safeMin + idx).coerceIn(safeMin, safeMax)
        }
            .distinctUntilChanged()
            .collect { minutes ->
                if (listState.isScrollInProgress && minutes != lastEmitted) {
                    lastEmitted = minutes
                    if (tuning.hapticStrength != HapticStrength.OFF) {
                        HabitatHaptics.tick(haptics, strong = (minutes % 15 == 0), reduceMotion = tuning.reduceMotion)
                    }
                    onSelectMinutes(minutes)
                }
            }
    }

    val liveMinutes by remember(clampedSel) {
        derivedStateOf {
            if (listState.isScrollInProgress) lastEmitted else clampedSel
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Giant centered tappable tabular readout
        Surface(
            color = Color.Transparent,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(14.dp))
                .clickable {
                    directInputText = liveMinutes.toString()
                    showDirectInput = true
                }
                .testTag("focus_duration_readout"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AnimatedContent(
                    targetState = liveMinutes,
                    transitionSpec = {
                        (fadeIn(tween(90)) + scaleIn(initialScale = 0.92f)) togetherWith
                            (fadeOut(tween(70)) + scaleOut(targetScale = 1.06f))
                    },
                    label = "focus_ruler_numeral",
                ) { mins ->
                    Text(
                        text = "$mins",
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontFamily = HabitatMono,
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.Light,
                            fontSize = 44.sp,
                            lineHeight = 46.sp,
                            letterSpacing = (-1.5).sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
                Text(
                    text = "mins",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HabitatMono,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = accentColor,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }

        // Precision Horizontal Tick-Ruler Scrubber with edge fade mask & bold center needle
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center,
        ) {
            val sidePad = (maxWidth - tickStepDp) * 0.5f
            LazyRow(
                state = listState,
                flingBehavior = flingBehavior,
                contentPadding = PaddingValues(horizontal = sidePad),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        // Smooth left/right edge fade masks so ticks float cleanly into negative space
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0f to Color.Transparent,
                                0.14f to Color.Black,
                                0.86f to Color.Black,
                                1f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(count = count, key = { idx -> safeMin + idx }) { idx ->
                    val mins = safeMin + idx
                    val isQuarter = mins % 15 == 0
                    val isFive = mins % 5 == 0
                    val tickHeight = when {
                        isQuarter -> 24.dp
                        isFive -> 15.dp
                        else -> 8.dp
                    }
                    val tickColor = when {
                        mins == liveMinutes -> accentColor
                        isQuarter -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                        isFive -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f)
                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f)
                    }
                    Column(
                        modifier = Modifier
                            .width(tickStepDp)
                            .height(56.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(if (isQuarter) 1.8.dp else if (isFive) 1.3.dp else 0.9.dp)
                                .height(tickHeight)
                                .clip(RoundedCornerShape(2.dp))
                                .background(tickColor),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (isQuarter) "$mins" else "",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontSize = 9.sp,
                                fontFeatureSettings = "tnum",
                                fontWeight = if (mins == liveMinutes) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (mins == liveMinutes) accentColor else HabitatTheme.colors.mutedCaption,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Visible,
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }

            // Bold center accent needle
            Column(
                modifier = Modifier.height(54.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top,
            ) {
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accentColor),
                )
            }
        }

        // Compact quick-jump preset pills (min 48dp touch target!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            presets.forEach { preset ->
                val isSel = preset == liveMinutes
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSel) accentColor.copy(alpha = 0.16f) else Color.Transparent,
                    border = BorderStroke(
                        width = if (isSel) 1.dp else 0.75.dp,
                        color = if (isSel) accentColor.copy(alpha = 0.55f) else HabitatTheme.colors.subtleBorder,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val clamped = clampFocusDurationMinutes(preset, safeMin, safeMax)
                            lastEmitted = clamped
                            if (tuning.hapticStrength != HapticStrength.OFF) {
                                HabitatHaptics.tick(haptics, strong = false, reduceMotion = tuning.reduceMotion)
                            }
                            onSelectMinutes(clamped)
                            scope.launch {
                                val targetIdx = (clamped - safeMin).coerceIn(0, count - 1)
                                if (tuning.reduceMotion) listState.scrollToItem(targetIdx)
                                else listState.animateScrollToItem(targetIdx)
                            }
                        }
                        .testTag("focus_preset_$preset"),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${preset}m",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = HabitatMono,
                                fontFeatureSettings = "tnum",
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (isSel) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    if (showDirectInput) {
        AlertDialog(
            onDismissRequest = { showDirectInput = false },
            title = { Text("Focus Duration") },
            text = {
                OutlinedTextField(
                    value = directInputText,
                    onValueChange = { raw -> directInputText = raw.filter { it.isDigit() }.take(3) },
                    label = { Text("Minutes ($safeMin–$safeMax)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = directInputText.toIntOrNull()
                        if (parsed != null) {
                            val clamped = clampFocusDurationMinutes(parsed, safeMin, safeMax)
                            lastEmitted = clamped
                            onSelectMinutes(clamped)
                            scope.launch {
                                listState.animateScrollToItem((clamped - safeMin).coerceIn(0, count - 1))
                            }
                        }
                        showDirectInput = false
                    },
                ) {
                    Text("Set")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDirectInput = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}


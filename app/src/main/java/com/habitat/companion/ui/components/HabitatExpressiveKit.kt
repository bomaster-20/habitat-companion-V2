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
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.DisposableEffect
import com.habitat.companion.core.theme.BurstKinematics
import com.habitat.companion.core.theme.ButtonPhysicsRole
import com.habitat.companion.core.theme.HabitatConnectedGroupScope
import com.habitat.companion.core.theme.HabitatHaptics
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.HapticStrength
import com.habitat.companion.core.theme.LocalChildGestureLock
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.ParticleBurstMode
import com.habitat.companion.core.theme.SurfaceContrastStyle
import com.habitat.companion.core.theme.burstKinematicsFor
import com.habitat.companion.core.theme.clampSliderThicknessDp
import com.habitat.companion.core.theme.cookieScallopShape
import com.habitat.companion.core.theme.habitatButtonPhysics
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

    LaunchedEffect(controller.triggerTick, tuning.effectiveReduceMotion, tuning.particleBurstMode, lifecycleOwner) {
        if (tuning.effectiveReduceMotion || tuning.particleBurstMode == ParticleBurstMode.OFF) {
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
        animationSpec = tween(if (tuning.effectiveReduceMotion) 0 else 180),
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
                HabitatHaptics.tick(haptics, strong = false, reduceMotion = tuning.effectiveReduceMotion)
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

    HabitatConnectedGroupScope(itemCount = actions.size) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            actions.forEachIndexed { idx, action ->
                val isPressed = pressedIndex == idx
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
                val isLightSurf = !HabitatTheme.feel.isDark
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
                        .clip(shape)
                        .habitatButtonPhysics(
                            role = if (action.isPrimary) ButtonPhysicsRole.PRIMARY_CTA else ButtonPhysicsRole.CONNECTED_GROUP,
                            enabled = action.enabled,
                            groupIndex = idx,
                            rimColor = if (action.isPrimary) accentColor else secondaryBurstColor,
                            isLightSurface = isLightSurf,
                            onClick = {
                                if (tuning.hapticStrength != HapticStrength.OFF) {
                                    HabitatHaptics.tick(haptics, strong = action.isPrimary, reduceMotion = tuning.effectiveReduceMotion)
                                }
                                if (action.burstKind != null) {
                                    burstController.fire(
                                        rootPosition = centerRoot,
                                        color = if (action.isPrimary) accentColor else secondaryBurstColor,
                                        kind = action.burstKind,
                                        mode = tuning.particleBurstMode,
                                        kinematics = burstKinematicsFor(tuning.paletteStyleMode),
                                        reduceMotion = tuning.effectiveReduceMotion,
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
            .habitatButtonPhysics(
                role = ButtonPhysicsRole.PRIMARY_CTA,
                enabled = enabled,
                rimColor = accentColor,
                isLightSurface = !HabitatTheme.feel.isDark,
                onClick = {
                    if (burstKind != null) {
                        burstController.fire(
                            rootPosition = centerRoot,
                            color = accentColor,
                            kind = burstKind,
                            mode = tuning.particleBurstMode,
                            kinematics = burstKinematicsFor(tuning.paletteStyleMode),
                            reduceMotion = tuning.effectiveReduceMotion,
                        )
                    }
                    onClick()
                },
            ),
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
    val wavy = allowWavy && tuning.useWavyProgress && !tuning.effectiveReduceMotion && clamped > 0.01f && clamped < 0.999f

    val phaseState = if (wavy) {
        val inf = rememberInfiniteTransition(label = "wavy_progress")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI.toFloat()),
            animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
            label = "wave_phase",
        )
    } else {
        null
    }

    val wavePath = remember { Path() }
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(if (wavy) effectiveHeight + 4.dp else effectiveHeight)
            .drawWithCache {
                val midY = size.height * 0.5f
                val thickness = effectiveHeight.toPx().coerceAtLeast(3f)
                val inactiveWidth = (thickness * 0.72f).coerceAtLeast(2f)
                val activeEnd = (size.width * clamped).coerceIn(0f, size.width)
                val amp = (thickness * 0.42f).coerceIn(1.5f, 4.2f)
                val wavelength = 28.dp.toPx().coerceAtLeast(18f)
                val waveStroke = Stroke(width = thickness * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                onDrawBehind {
                    drawLine(
                        color = trackColor,
                        start = Offset(activeEnd, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = inactiveWidth,
                        cap = StrokeCap.Round,
                    )
                    if (activeEnd <= 1f) return@onDrawBehind
                    if (!wavy) {
                        drawLine(
                            color = color,
                            start = Offset(0f, midY),
                            end = Offset(activeEnd, midY),
                            strokeWidth = thickness,
                            cap = StrokeCap.Round,
                        )
                        return@onDrawBehind
                    }
                    val phase = phaseState?.value ?: 0f
                    wavePath.reset()
                    val step = 6f
                    val twoPiOverWave = (2f * PI.toFloat()) / wavelength
                    var x = 0f
                    while (x <= activeEnd) {
                        val y = midY + sin(x * twoPiOverWave - phase) * amp
                        if (x == 0f) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                        x += step
                    }
                    val endY = midY + sin(activeEnd * twoPiOverWave - phase) * amp
                    wavePath.lineTo(activeEnd, endY)
                    drawPath(path = wavePath, color = color, style = waveStroke)
                }
            },
    )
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
                            HabitatHaptics.tick(haptics, strong = false, reduceMotion = tuning.effectiveReduceMotion)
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
 * Curbox-grade **Precision Horizontal Tick-Ruler** for selecting focus sprint minutes (`5–240 min`):
 * - Bold centered tabular numeral (`25` `min`) well clear of ticks; tap to type exact minutes.
 * - Direct horizontal-drag & tap lane driven by a 120Hz `Animatable` with crisp `5m` detent haptics.
 * - `drawWithCache` evenly spaced ticks with labels `15, 30, 60, 90, 120, 180`, filled accent segment,
 *   edge fades, and a capsule thumb.
 * - Single compact preset row (`15m | 25m | 45m | 60m | 90m`).
 */
@Composable
fun CurboxTickRuler(
    selectedMinutes: Int,
    onSelectMinutes: (Int) -> Unit,
    modifier: Modifier = Modifier,
    presets: List<Int> = listOf(15, 25, 45, 60, 90),
    accentColor: Color = MaterialTheme.colorScheme.primary,
    minMinutes: Int = 5,
    maxMinutes: Int = 240,
) {
    val tuning = LocalHabitatMotionTuning.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val safeMin = minMinutes.coerceAtLeast(1)
    val safeMax = maxMinutes.coerceAtLeast(safeMin + 5)
    val span = (safeMax - safeMin).toFloat().coerceAtLeast(1f)
    val clampedSel = clampFocusDurationMinutes(selectedMinutes, safeMin, safeMax)

    val animatedMinutes = remember { Animatable(clampedSel.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var showDirectInput by remember { mutableStateOf(false) }
    var directInputText by remember { mutableStateOf(clampedSel.toString()) }
    var lastDetentFive by remember { mutableIntStateOf((clampedSel / 5) * 5) }

    val onSurface = MaterialTheme.colorScheme.onSurface
    val trackBg = MaterialTheme.colorScheme.surfaceContainerLow
    val mutedColor = HabitatTheme.colors.mutedCaption
    val subtleBorder = HabitatTheme.colors.subtleBorder

    // Keep Animatable aligned when external callers (preset chip / direct entry) update selectedMinutes
    LaunchedEffect(clampedSel) {
        if (!isDragging && kotlin.math.abs(animatedMinutes.value - clampedSel) > 0.25f) {
            if (tuning.effectiveReduceMotion) {
                animatedMinutes.snapTo(clampedSel.toFloat())
            } else {
                animatedMinutes.animateTo(
                    targetValue = clampedSel.toFloat(),
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                )
            }
            lastDetentFive = (clampedSel / 5) * 5
        }
    }

    val liveMinutes by remember {
        derivedStateOf {
            clampFocusDurationMinutes(kotlin.math.round(animatedMinutes.value).toInt(), safeMin, safeMax)
        }
    }

    val labeledStops = remember(safeMin, safeMax) {
        listOf(15, 30, 60, 90, 120, 180).filter { it in safeMin..safeMax }
    }

    fun emitDetentIfCrossed(targetMin: Int) {
        val roundedFive = (targetMin / 5) * 5
        if (roundedFive != lastDetentFive) {
            lastDetentFive = roundedFive
            if (tuning.hapticStrength != HapticStrength.OFF) {
                HabitatHaptics.tick(
                    haptics = haptics,
                    strong = (roundedFive % 30 == 0),
                    reduceMotion = tuning.effectiveReduceMotion,
                )
            }
        }
    }

    fun snapAndCommit(targetFloat: Float) {
        val raw = clampFocusDurationMinutes(kotlin.math.round(targetFloat).toInt(), safeMin, safeMax)
        val snapped = if (raw <= 15) raw else ((kotlin.math.round(raw / 5f).toInt()) * 5).coerceIn(safeMin, safeMax)
        emitDetentIfCrossed(snapped)
        onSelectMinutes(snapped)
        scope.launch {
            if (tuning.effectiveReduceMotion) {
                animatedMinutes.snapTo(snapped.toFloat())
            } else {
                animatedMinutes.animateTo(
                    targetValue = snapped.toFloat(),
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f),
                )
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Bold centered tappable tabular numeral readout — completely clear of ticks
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
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AnimatedContent(
                    targetState = liveMinutes,
                    transitionSpec = {
                        (fadeIn(tween(80)) + scaleIn(initialScale = 0.94f)) togetherWith
                            (fadeOut(tween(60)) + scaleOut(targetScale = 1.04f))
                    },
                    label = "focus_ruler_numeral",
                ) { mins ->
                    Text(
                        text = "$mins",
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontFamily = HabitatMono,
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 46.sp,
                            lineHeight = 48.sp,
                            letterSpacing = (-1.5).sp,
                        ),
                        color = onSurface,
                        maxLines = 1,
                    )
                }
                Text(
                    text = "min",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = HabitatMono,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = accentColor,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }

        // Precision horizontal-drag lane (locks parent pager + excludes system back edge strictly on this 64dp lane)
        val childGestureLock = LocalChildGestureLock.current
        DisposableEffect(childGestureLock) {
            onDispose {
                if (isDragging) childGestureLock.release()
            }
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .systemGestureExclusion()
                .clip(RoundedCornerShape(18.dp))
                .background(trackBg.copy(alpha = 0.78f))
                .pointerInput(safeMin, safeMax) {
                    detectTapGestures { offset ->
                        val pad = 18.dp.toPx()
                        val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                        val frac = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                        snapAndCommit(safeMin + frac * span)
                    }
                }
                .pointerInput(safeMin, safeMax) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            if (!isDragging) {
                                childGestureLock.acquire()
                            }
                            isDragging = true
                            val pad = 18.dp.toPx()
                            val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                            val frac = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                            val target = safeMin + frac * span
                            scope.launch { animatedMinutes.snapTo(target) }
                            val rounded = clampFocusDurationMinutes(kotlin.math.round(target).toInt(), safeMin, safeMax)
                            emitDetentIfCrossed(rounded)
                            onSelectMinutes(rounded)
                        },
                        onDragEnd = {
                            if (isDragging) childGestureLock.release()
                            isDragging = false
                            snapAndCommit(animatedMinutes.value)
                        },
                        onDragCancel = {
                            if (isDragging) childGestureLock.release()
                            isDragging = false
                            snapAndCommit(animatedMinutes.value)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val pad = 18.dp.toPx()
                            val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                            val frac = ((change.position.x - pad) / usable).coerceIn(0f, 1f)
                            val target = safeMin + frac * span
                            scope.launch { animatedMinutes.snapTo(target) }
                            val rounded = clampFocusDurationMinutes(kotlin.math.round(target).toInt(), safeMin, safeMax)
                            emitDetentIfCrossed(rounded)
                            onSelectMinutes(rounded)
                        },
                    )
                }
                .testTag("focus_duration_ruler_lane"),
        ) {
            val horizontalPad = 18.dp
            val laneWidth = maxWidth - horizontalPad * 2
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val padPx = horizontalPad.toPx()
                        val usableW = (size.width - padPx * 2f).coerceAtLeast(1f)
                        val trackY = size.height * 0.44f
                        val minorStep = 5
                        val majorTicks = buildList {
                            var m = safeMin
                            while (m <= safeMax) {
                                add(m)
                                m += minorStep
                            }
                            if (lastOrNull() != safeMax) add(safeMax)
                        }
                        onDrawBehind {
                            val currentVal = animatedMinutes.value.coerceIn(safeMin.toFloat(), safeMax.toFloat())
                            val thumbFrac = (currentVal - safeMin) / span
                            val thumbX = padPx + thumbFrac * usableW

                            // Base hairline rail
                            drawLine(
                                color = onSurface.copy(alpha = 0.14f),
                                start = Offset(padPx, trackY),
                                end = Offset(padPx + usableW, trackY),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )

                            // Filled accent segment from min to thumb
                            drawLine(
                                color = accentColor,
                                start = Offset(padPx, trackY),
                                end = Offset(thumbX, trackY),
                                strokeWidth = 3.5.dp.toPx(),
                                cap = StrokeCap.Round,
                            )

                            // Evenly spaced ticks with edge fade attenuation
                            majorTicks.forEach { m ->
                                val f = ((m - safeMin) / span).coerceIn(0f, 1f)
                                val x = padPx + f * usableW
                                val edgeFade = (minOf(f, 1f - f) / 0.08f).coerceIn(0.32f, 1f)
                                val isMajor = m in labeledStops
                                val isQuarter = m % 15 == 0
                                val h = when {
                                    isMajor -> 20.dp.toPx()
                                    isQuarter -> 14.dp.toPx()
                                    else -> 8.dp.toPx()
                                }
                                val col = if (m <= currentVal) {
                                    accentColor.copy(alpha = (if (isMajor) 0.90f else 0.58f) * edgeFade)
                                } else {
                                    onSurface.copy(alpha = (if (isMajor) 0.48f else 0.22f) * edgeFade)
                                }
                                drawLine(
                                    color = col,
                                    start = Offset(x, trackY - h * 0.5f),
                                    end = Offset(x, trackY + h * 0.5f),
                                    strokeWidth = (if (isMajor) 2.dp else 1.1.dp).toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }

                            // Crisp capsule accent thumb
                            val thumbW = 10.dp.toPx()
                            val thumbH = 28.dp.toPx()
                            drawRoundRect(
                                color = accentColor,
                                topLeft = Offset(thumbX - thumbW * 0.5f, trackY - thumbH * 0.5f),
                                size = androidx.compose.ui.geometry.Size(thumbW, thumbH),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(thumbW * 0.5f, thumbW * 0.5f),
                            )
                            drawRoundRect(
                                color = onSurface.copy(alpha = 0.22f),
                                topLeft = Offset(thumbX - 1.dp.toPx(), trackY - 7.dp.toPx()),
                                size = androidx.compose.ui.geometry.Size(2.dp.toPx(), 14.dp.toPx()),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx(), 1.dp.toPx()),
                            )
                        }
                    },
            )

            // Labeled stops neatly beneath the rail (15, 30, 60, 90, 120, 180)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = horizontalPad, vertical = 4.dp),
            ) {
                labeledStops.forEach { stop ->
                    val frac = ((stop - safeMin) / span).coerceIn(0f, 1f)
                    val offsetDp = (laneWidth * frac - 12.dp).coerceIn(0.dp, (laneWidth - 24.dp).coerceAtLeast(0.dp))
                    Text(
                        text = "$stop",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HabitatMono,
                            fontSize = 9.sp,
                            fontFeatureSettings = "tnum",
                            fontWeight = if (kotlin.math.abs(liveMinutes - stop) <= 3) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (kotlin.math.abs(liveMinutes - stop) <= 3) accentColor else mutedColor,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = offsetDp),
                    )
                }
            }
        }

        // Single clean quick-jump preset row (48dp touch target)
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
                        color = if (isSel) accentColor.copy(alpha = 0.55f) else subtleBorder,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val clamped = clampFocusDurationMinutes(preset, safeMin, safeMax)
                            emitDetentIfCrossed(clamped)
                            onSelectMinutes(clamped)
                            scope.launch {
                                if (tuning.effectiveReduceMotion) animatedMinutes.snapTo(clamped.toFloat())
                                else animatedMinutes.animateTo(
                                    clamped.toFloat(),
                                    spring(dampingRatio = 0.84f, stiffness = 420f),
                                )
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
                            onSelectMinutes(clamped)
                            scope.launch { animatedMinutes.animateTo(clamped.toFloat()) }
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


package com.habitat.companion.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.ui.state.PointCloudSlot
import com.habitat.companion.ui.state.ThemeTone
import com.habitat.companion.ui.theme.DotMatrixPalettePreset
import com.habitat.companion.ui.theme.HabitatTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

@Immutable
private data class StippleShockwave(
    val normX: Float,
    val normY: Float,
    val startNanos: Long,
)

private val VoidDarkBg = Color(0xFF040507)
private val VoidLightBg = Color(0xFF0E1014)

/**
 * Curbox-grade high-density interactive Stipple Point Cloud renderer (~2,400–2,800 pinpoint dots).
 * Uses batched drawPoints(PointMode.Points) across 3×4 pre-allocated reusable Offset buckets
 * (zero per-frame heap allocations, max ~12 drawPoints calls instead of 2,500 drawCircle calls).
 * Supports tap shockwave displacement, smooth particle-to-particle morph, BossPhase escalation,
 * and ThemeTone-specific particle drift.
 */
@Composable
fun StipplePointCloudCanvas(
    slot: PointCloudSlot,
    palette: DotMatrixPalettePreset,
    progress: Float = 1f,
    brokenSeals: Int = 0,
    bossPhase: BossPhase = BossPhase.DORMANT,
    isDark: Boolean = true,
    accentColor: Color? = null,
    backgroundColor: Color? = null,
    highContrast: Boolean = false,
    reduceMotion: Boolean = false,
    breathingEnabled: Boolean = true,
    focusActive: Boolean = false,
    focusPaused: Boolean = false,
    replayTriggerKey: Long = 0L,
    particleBudget: Int = 2500,
    onCreakPulse: ((Float) -> Unit)? = null,
    onTapPulse: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val visual = HabitatTheme.visual
    val targetCloud = remember(slot, particleBudget) {
        PointCloudProvider.getOrGenerate(slot = slot, targetCount = particleBudget)
    }

    var previousCloud by remember { mutableStateOf(targetCloud) }
    var activeTargetCloud by remember { mutableStateOf(targetCloud) }
    val morphAnim = remember { Animatable(1f) }
    val assembleAnim = remember { Animatable(1f) }

    LaunchedEffect(targetCloud, reduceMotion) {
        if (targetCloud != activeTargetCloud) {
            previousCloud = activeTargetCloud
            activeTargetCloud = targetCloud
            morphAnim.snapTo(0f)
            morphAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = if (reduceMotion) 240 else if (visual.glacialMotion) 700 else 560,
                    easing = FastOutSlowInEasing,
                ),
            )
        }
    }

    LaunchedEffect(replayTriggerKey, reduceMotion) {
        if (replayTriggerKey > 0L) {
            assembleAnim.snapTo(0f)
            assembleAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = if (reduceMotion) 250 else 1400,
                    easing = FastOutSlowInEasing,
                ),
            )
        }
    }

    val shockwaves = remember { mutableStateListOf<StippleShockwave>() }
    var frameNanos by remember { mutableLongStateOf(0L) }
    var lastCreakCycle by remember { mutableLongStateOf(-1L) }

    // Pre-allocated creak dust offsets (zero per-frame allocations)
    val creakDustAngles = remember { FloatArray(10) { i -> (i * 0.6283185f) + 0.35f } }
    val creakDustRadii = remember { FloatArray(10) { i -> 0.04f + (i % 4) * 0.028f } }

    val isAbyssal = visual.tone == ThemeTone.ABYSSAL_ARCHIVE
    val creakPeriodSec = when (bossPhase) {
        BossPhase.ENRAGED -> 3.6f
        BossPhase.WOUNDED -> 5.5f
        else -> 7.5f
    }

    LaunchedEffect(reduceMotion, creakPeriodSec, breathingEnabled) {
        if (reduceMotion) {
            frameNanos = System.nanoTime()
            return@LaunchedEffect
        }
        while (true) {
            val nanos = withFrameNanos { it }
            frameNanos = nanos
            if (shockwaves.isNotEmpty()) {
                shockwaves.removeAll { (nanos - it.startNanos) / 1_000_000_000f > 1.25f }
            }
            if (breathingEnabled) {
                val sec = nanos / 1_000_000_000f
                val cycle = (sec / creakPeriodSec).toLong()
                val frac = (sec % creakPeriodSec) / creakPeriodSec
                if (frac in 0.72f..0.82f && cycle != lastCreakCycle) {
                    lastCreakCycle = cycle
                    if (shockwaves.size >= 3) shockwaves.removeAt(0)
                    shockwaves.add(StippleShockwave(0.50f, 0.50f, nanos))
                    onCreakPulse?.invoke(if (bossPhase == BossPhase.ENRAGED) 1f else 0.72f)
                }
            }
        }
    }

    // Pre-allocated zero-GC bucket lists: 3 tone layers x 4 alpha levels = 12 batch calls max
    val buckets = remember {
        Array(3) { Array(4) { ArrayList<Offset>(640) } }
    }
    val rippleBucket = remember { ArrayList<Offset>(256) }
    val dustBucket = remember { ArrayList<Offset>(16) }

    val voidBg = backgroundColor ?: if (isDark) VoidDarkBg else VoidLightBg
    val baseTone = palette.baseDark
    val crestTone = when {
        bossPhase == BossPhase.ENRAGED -> visual.crimsonGlowColor
        accentColor != null -> accentColor
        else -> palette.crestDark
    }

    val midTone = remember(baseTone, crestTone) { lerp(baseTone, crestTone, 0.22f) }
    val hotTone = remember(baseTone, crestTone) { lerp(baseTone, crestTone, 0.72f) }

    val layerStrokeMult = floatArrayOf(0.85f, 1.15f, 1.55f)
    val alphaLevels = floatArrayOf(0.24f, 0.48f, 0.74f, 0.96f)

    val breathPeriodSec = when {
        focusPaused -> 9.0f
        bossPhase == BossPhase.ENRAGED -> 2.6f
        focusActive -> 4.2f
        isAbyssal -> 6.5f
        else -> 5.0f
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(voidBg)
            .pointerInput(onTapPulse) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val now = if (frameNanos > 0L) frameNanos else System.nanoTime()
                    if (shockwaves.size >= 3) shockwaves.removeAt(0)
                    shockwaves.add(
                        StippleShockwave(
                            normX = (down.position.x / w).coerceIn(0f, 1f),
                            normY = (down.position.y / h).coerceIn(0f, 1f),
                            startNanos = now,
                        ),
                    )
                    onTapPulse?.invoke()
                }
            },
    ) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val w = size.width
        val h = size.height
        val minDim = minOf(w, h)
        val drawScale = minDim * 0.94f
        val offsetX = (w - drawScale) * 0.5f
        val offsetY = (h - drawScale) * 0.5f

        val tMorph = morphAnim.value.coerceIn(0f, 1f)
        val tAssemble = assembleAnim.value.coerceIn(0f, 1f)
        val isMorphing = tMorph < 0.999f && previousCloud.count > 0
        val isAssembling = tAssemble < 0.999f
        val timeSec = frameNanos / 1_000_000_000f
        val baseStrokePx = 1.45.dp.toPx()

        // 3-layer breathing scalars (static if reduceMotion or !breathingEnabled)
        val animateBreath = breathingEnabled && !reduceMotion
        val breathPhase = if (animateBreath) (timeSec / breathPeriodSec) * 2f * PI.toFloat() else 0f
        val breathSwell = if (animateBreath) 1f + 0.022f * (0.5f + 0.5f * sin(breathPhase)) else 1f
        val rimTide = if (animateBreath) 0.86f + 0.14f * sin(breathPhase - 0.9f) else 1f
        val pausedDim = if (focusPaused && animateBreath) 0.65f else 1f

        // 3-phase ARTICULATED_CREAK scalar
        val creakFrac = if (animateBreath) ((timeSec % creakPeriodSec) / creakPeriodSec) else 0f
        val creakTremor: Float
        val creakSnapOffset: Float
        val creakDustAge: Float
        when {
            !animateBreath -> {
                creakTremor = 0f
                creakSnapOffset = 0f
                creakDustAge = -1f
            }
            creakFrac < 0.72f -> {
                val ramp = (creakFrac / 0.72f)
                creakTremor = ramp * ramp * 0.0045f
                creakSnapOffset = 0f
                creakDustAge = -1f
            }
            creakFrac <= 0.82f -> {
                val snapT = (creakFrac - 0.72f) / 0.10f
                creakTremor = 0.003f
                creakSnapOffset = sin(snapT * PI.toFloat()) * 0.026f
                creakDustAge = snapT
            }
            else -> {
                val settleT = (creakFrac - 0.82f) / 0.18f
                creakTremor = 0f
                creakSnapOffset = (1f - settleT) * sin(settleT * PI.toFloat() * 2.5f) * 0.010f
                creakDustAge = -1f
            }
        }

        val hpFrac = progress.coerceIn(0f, 1f)
        val baseScatter = ((1f - hpFrac) * 0.42f + (brokenSeals / 4f) * 0.34f).coerceIn(0f, 0.68f)
        val damageScatter = if (bossPhase == BossPhase.SLAIN) 0.92f else baseScatter
        val enragedTremor = if (bossPhase == BossPhase.ENRAGED && !reduceMotion) 0.0055f else 0f
        val contrastLift = if (highContrast) 0.16f else 0f

        for (l in 0..2) {
            for (ab in 0..3) {
                buckets[l][ab].clear()
            }
        }
        rippleBucket.clear()
        dustBucket.clear()

        val curr = activeTargetCloud
        val prev = previousCloud
        val currCount = curr.count
        val prevCount = prev.count
        val motionArr = curr.motionGroup

        for (i in 0 until currCount) {
            var nx = curr.x[i]
            var ny = curr.y[i]
            var dotAlpha = curr.alpha[i] * pausedDim
            val layer = curr.layer[i].toInt().coerceIn(0, 2)
            val mGroup = if (i < motionArr.size) motionArr[i].toInt().coerceIn(0, 7) else layer

            // Layer 1 breathing swell around center
            if (animateBreath) {
                nx = 0.5f + (nx - 0.5f) * breathSwell
                ny = 0.5f + (ny - 0.5f) * breathSwell
                if (layer == 2) dotAlpha *= rimTide
            }

            // Morph transition
            if (isMorphing && !reduceMotion) {
                val pIdx = (i * prevCount) / currCount
                val px = prev.x[pIdx]
                val py = prev.y[pIdx]
                val swirl = sin(tMorph * PI.toFloat()) * 0.045f * (if (i % 2 == 0) 1f else -1f)
                val dx = nx - px
                val dy = ny - py
                nx = px + dx * tMorph - dy * swirl
                ny = py + dy * tMorph + dx * swirl
                dotAlpha = prev.alpha[pIdx] + (dotAlpha - prev.alpha[pIdx]) * tMorph
            } else if (isMorphing && reduceMotion) {
                dotAlpha *= tMorph
            }

            // Replay Assemble magnetic scatter-to-target (1.4s)
            if (isAssembling) {
                if (reduceMotion) {
                    dotAlpha *= tAssemble
                } else {
                    val inv = 1f - tAssemble
                    val spread = inv * inv * 0.44f
                    val ang = (i * 2.39996f) + inv * 2.2f
                    nx += cos(ang) * spread
                    ny += sin(ang) * spread
                    dotAlpha *= (0.25f + tAssemble * 0.75f)
                }
            }

            // 8 per-part kinematics
            if (!reduceMotion && breathingEnabled) {
                val phase = timeSec * (if (isAbyssal) 0.85f else 1.25f) + (i and 63) * 0.11f
                when (mGroup) {
                    0 -> { // CORE
                        nx += cos(phase * 0.8f) * 0.0014f
                        ny += sin(phase * 0.8f) * 0.0014f
                    }
                    1 -> { // SWAY_LIMB
                        val weight = (ny - 0.25f).coerceIn(0f, 1f)
                        nx += sin(timeSec * 1.6f + ny * 6f) * 0.009f * weight
                    }
                    2 -> { // ORBIT_RING
                        val ox = nx - 0.5f
                        val oy = ny - 0.5f
                        val ang = sin(timeSec * 0.45f) * 0.045f
                        val ca = cos(ang)
                        val sa = sin(ang)
                        nx = 0.5f + ox * ca - oy * sa
                        ny = 0.5f + ox * sa + oy * ca
                    }
                    3 -> { // WING_FLAP
                        val distX = nx - 0.5f
                        ny += sin(timeSec * 2.6f) * 0.018f * (distX * distX * 6f).coerceIn(0f, 1f)
                    }
                    4 -> { // RISE_MOTE
                        dotAlpha *= 0.62f + 0.38f * sin(phase * 1.4f)
                        ny = (ny - (timeSec * 0.018f + (i and 31) * 0.03f) % 0.08f).coerceIn(0.01f, 0.99f)
                    }
                    5 -> { // PULSE_FOCUS
                        dotAlpha *= 0.72f + 0.28f * sin(timeSec * 3.1f + (i and 15) * 0.2f)
                    }
                    6 -> { // MIST_SLIDE
                        nx += sin(timeSec * 0.7f + ny * 5f) * 0.012f
                    }
                    7 -> { // ARTICULATED_CREAK (3-phase strain -> snap hitch -> settle)
                        if (creakTremor > 0f) {
                            nx += sin(timeSec * 38f + i) * creakTremor
                        }
                        if (creakSnapOffset != 0f) {
                            nx += (if (nx >= 0.5f) 1f else -1f) * creakSnapOffset * 0.65f
                            ny += creakSnapOffset * 0.45f
                        }
                    }
                }
                if (enragedTremor > 0f && layer >= 1 && (i % 3 == 0)) {
                    nx += sin(timeSec * 24f + i) * enragedTremor
                    ny += cos(timeSec * 21f + i) * enragedTremor
                }
            }

            // Fracture / Slain ember disperse
            if (damageScatter > 0.05f && ((i % 7 == 0) || bossPhase == BossPhase.SLAIN) && layer >= 1) {
                val ox = nx - 0.5f
                val oy = ny - 0.5f
                nx += ox * damageScatter * 0.28f
                ny += oy * damageScatter * 0.28f
                dotAlpha *= (1f - damageScatter * 0.48f)
            }

            var rippleHighlight = 0f
            for (si in shockwaves.indices) {
                val wave = shockwaves[si]
                val age = (frameNanos - wave.startNanos) / 1_000_000_000f
                if (age < 0f || age > 1.25f) continue
                val front = age * 0.85f
                val dx = nx - wave.normX
                val dy = ny - wave.normY
                val dist = hypot(dx, dy).coerceAtLeast(0.0001f)
                val diff = dist - front
                val envelope = (1f - age / 1.25f).let { it * it }
                val band = exp(-(diff * diff) / 0.0045f) * envelope
                if (band > 0.01f) {
                    val push = 0.045f * band
                    nx += (dx / dist) * push
                    ny += (dy / dist) * push
                    if (band > rippleHighlight) rippleHighlight = band
                }
            }

            val cx = offsetX + nx * drawScale
            val cy = offsetY + ny * drawScale
            if (cx < -4f || cx > w + 4f || cy < -4f || cy > h + 4f) continue

            val pt = Offset(cx, cy)
            if (rippleHighlight > 0.35f) {
                rippleBucket.add(pt)
            } else {
                val finalAlpha = (dotAlpha + contrastLift + rippleHighlight * 0.42f).coerceIn(0.05f, 1f)
                val alphaBucket = when {
                    finalAlpha < 0.35f -> 0
                    finalAlpha < 0.60f -> 1
                    finalAlpha < 0.85f -> 2
                    else -> 3
                }
                buckets[layer][alphaBucket].add(pt)
            }
        }

        // Spawn 8-10 fading dust/bone specks during the snap-hitch phase of ARTICULATED_CREAK
        if (creakDustAge in 0f..1f) {
            for (di in creakDustAngles.indices) {
                val a = creakDustAngles[di]
                val rad = creakDustRadii[di] + creakDustAge * 0.24f
                val dx = offsetX + (0.5f + cos(a) * rad) * drawScale
                val dy = offsetY + (0.5f + sin(a) * rad + creakDustAge * 0.06f) * drawScale
                dustBucket.add(Offset(dx, dy))
            }
        }

        // Batched drawPoints calls (<= 14 calls for ~2,500 particles)
        for (l in 0..2) {
            val layerColor = when (l) {
                0 -> baseTone
                1 -> midTone
                else -> hotTone
            }
            val strokeW = baseStrokePx * layerStrokeMult[l]
            for (ab in 0..3) {
                val list = buckets[l][ab]
                if (list.isNotEmpty()) {
                    drawPoints(
                        points = list,
                        pointMode = PointMode.Points,
                        color = layerColor.copy(alpha = (alphaLevels[ab] + contrastLift * 0.5f).coerceIn(0.1f, 1f)),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        if (rippleBucket.isNotEmpty()) {
            drawPoints(
                points = rippleBucket,
                pointMode = PointMode.Points,
                color = crestTone.copy(alpha = 0.98f),
                strokeWidth = baseStrokePx * 2.0f,
                cap = StrokeCap.Round,
            )
        }

        if (dustBucket.isNotEmpty()) {
            val dustAlpha = ((1f - creakDustAge.coerceIn(0f, 1f)) * 0.85f).coerceIn(0f, 1f)
            drawPoints(
                points = dustBucket,
                pointMode = PointMode.Points,
                color = hotTone.copy(alpha = dustAlpha),
                strokeWidth = baseStrokePx * 1.9f,
                cap = StrokeCap.Round,
            )
        }
    }
}

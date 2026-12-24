package com.habitat.companion.feature.rpg

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as UiCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.habitat.companion.core.theme.HabitatHaptics
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.burstKinematicsFor
import com.habitat.companion.ui.components.BurstKind
import com.habitat.companion.ui.components.LocalBurstController
import com.habitat.companion.ui.state.BossArchetype
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.PointCloudSlot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Five independent GPU-animated layers composing a Curbox-grade living engraving rig. */
enum class BossRigLayerType {
    BACK_FRAME,
    BODY_ANCHOR,
    ARTICULATED_LEFT,
    ARTICULATED_RIGHT,
    ACCENT_CORE,
}

/** Normalized layer transform evaluated purely in `graphicsLayer` (zero recomposition!). */
@Immutable
data class RigLayerPose(
    val txNorm: Float = 0f,
    val tyNorm: Float = 0f,
    val rotDeg: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val alpha: Float = 1f,
    val pivotX: Float = 0.5f,
    val pivotY: Float = 0.5f,
) {
    /** Verifies every transform component is finite and safely bounded. */
    fun isFiniteAndBounded(): Boolean =
        txNorm.isFinite() && tyNorm.isFinite() && rotDeg.isFinite() &&
            scaleX.isFinite() && scaleY.isFinite() && alpha.isFinite() &&
            abs(txNorm) <= 0.25f && abs(tyNorm) <= 0.25f && abs(rotDeg) <= 360f &&
            scaleX in 0.70f..1.35f && scaleY in 0.70f..1.35f && alpha in 0f..1f
}

/** Complete multi-layer rig blueprint for any boss or Focus plate. */
@Immutable
data class BossRigProfile(
    val assetKey: String,
    val archetype: BossArchetype,
    val motif: EngravingMotif,
    val isFocusArtwork: Boolean,
    val layers: List<BossRigLayerType>,
    val leftPivot: Pair<Float, Float>,
    val rightPivot: Pair<Float, Float>,
    val bodyPivot: Pair<Float, Float>,
)

/** Action reaction snapshot computed by [BossActionAnimator]. */
@Immutable
data class RigActionState(
    val progress: Float = 1f, // 0 = impact start, 1 = fully settled
    val recoilX: Float = 0f,
    val recoilY: Float = 0f,
    val limbSplayDeg: Float = 0f,
    val scalePulse: Float = 1f,
    val rimFlashAlpha: Float = 0f,
    val shockwaveProgress: Float = 1f,
) {
    val isActive: Boolean get() = progress < 0.999f
}

/** Pure-JVM finite-bounded math engine powering idle rig motion & hit reactions. */
object BossRigMath {

    private const val TWO_PI = (2.0 * PI).toFloat()

    /** Resolves an explicit 5-layer [BossRigProfile] for any of the 52 bosses or 11 Focus plates. */
    fun resolveProfile(spec: EngravingSpec): BossRigProfile {
        val (lp, rp, bp) = when (spec.archetype) {
            BossArchetype.MON -> Triple(0.32f to 0.78f, 0.68f to 0.78f, 0.50f to 0.94f)
            BossArchetype.HRN -> Triple(0.36f to 0.44f, 0.64f to 0.44f, 0.50f to 0.72f)
            BossArchetype.SRP -> Triple(0.42f to 0.46f, 0.58f to 0.46f, 0.50f to 0.54f)
            BossArchetype.WYM -> Triple(0.34f to 0.54f, 0.66f to 0.54f, 0.50f to 0.52f)
            BossArchetype.AUT -> Triple(0.50f to 0.50f, 0.50f to 0.50f, 0.50f to 0.50f)
            BossArchetype.LNT -> Triple(0.44f to 0.16f, 0.56f to 0.16f, 0.50f to 0.08f)
            BossArchetype.SNT -> Triple(0.34f to 0.48f, 0.66f to 0.48f, 0.50f to 0.76f)
            BossArchetype.SOV -> Triple(0.36f to 0.42f, 0.64f to 0.42f, 0.50f to 0.50f)
        }
        return BossRigProfile(
            assetKey = spec.assetKey,
            archetype = spec.archetype,
            motif = spec.motif,
            isFocusArtwork = spec.isFocusArtwork,
            layers = BossRigLayerType.entries,
            leftPivot = lp,
            rightPivot = rp,
            bodyPivot = bp,
        )
    }

    /** Evaluates one layer's bounded idle pose for [archetype] at [timeSec]. */
    fun evaluateIdlePose(
        archetype: BossArchetype,
        layer: BossRigLayerType,
        timeSec: Float,
        amplitude: Float,
        reduceMotion: Boolean,
        profile: BossRigProfile,
    ): RigLayerPose {
        val amp = if (reduceMotion) 0f else amplitude.coerceIn(0f, 1f)
        if (amp <= 0.001f) return RigLayerPose()
        val t = if (timeSec.isFinite()) timeSec % 120f else 0f
        val s1 = sin(t * 1.35f)
        val s2 = sin(t * 2.15f + 0.8f)
        val sFast = sin(t * 3.1f)
        val slowAngle = ((t * 5.2f * amp) % 360f)

        return when (archetype) {
            BossArchetype.MON -> when (layer) {
                BossRigLayerType.BACK_FRAME -> RigLayerPose(rotDeg = -slowAngle * 0.5f)
                BossRigLayerType.BODY_ANCHOR -> RigLayerPose(rotDeg = s1 * 1.8f * amp, scaleY = 1f + s2 * 0.015f * amp, pivotX = profile.bodyPivot.first, pivotY = profile.bodyPivot.second)
                BossRigLayerType.ARTICULATED_LEFT -> RigLayerPose(rotDeg = s1 * 3.2f * amp, tyNorm = s2 * 0.006f * amp, pivotX = profile.leftPivot.first, pivotY = profile.leftPivot.second)
                BossRigLayerType.ARTICULATED_RIGHT -> RigLayerPose(rotDeg = -s1 * 3.2f * amp, tyNorm = -s2 * 0.006f * amp, pivotX = profile.rightPivot.first, pivotY = profile.rightPivot.second)
                BossRigLayerType.ACCENT_CORE -> RigLayerPose(alpha = (0.76f + 0.24f * (0.5f + 0.5f * sFast)).coerceIn(0.6f, 1f), scaleX = 1f + sFast * 0.05f * amp, scaleY = 1f + sFast * 0.05f * amp)
            }
            BossArchetype.HRN -> when (layer) {
                BossRigLayerType.BACK_FRAME -> RigLayerPose(rotDeg = slowAngle * 0.6f)
                BossRigLayerType.BODY_ANCHOR -> RigLayerPose(tyNorm = s1 * 0.012f * amp, scaleX = 1f + s2 * 0.016f * amp, scaleY = 1f - s2 * 0.012f * amp, pivotX = profile.bodyPivot.first, pivotY = profile.bodyPivot.second)
                BossRigLayerType.ARTICULATED_LEFT -> RigLayerPose(tyNorm = sin(t * 2.5f) * 0.022f * amp, rotDeg = sin(t * 2.5f) * 7.5f * amp, pivotX = profile.leftPivot.first, pivotY = profile.leftPivot.second)
                BossRigLayerType.ARTICULATED_RIGHT -> RigLayerPose(tyNorm = sin(t * 2.5f + PI.toFloat()) * 0.022f * amp, rotDeg = sin(t * 2.5f + PI.toFloat()) * -7.5f * amp, pivotX = profile.rightPivot.first, pivotY = profile.rightPivot.second)
                BossRigLayerType.ACCENT_CORE -> RigLayerPose(scaleX = 1f + sFast * 0.08f * amp, scaleY = 1f + sFast * 0.08f * amp, alpha = 0.72f + 0.28f * (0.5f + 0.5f * sFast))
            }
            BossArchetype.SRP -> when (layer) {
                BossRigLayerType.BACK_FRAME -> RigLayerPose(rotDeg = slowAngle * 0.8f)
                BossRigLayerType.BODY_ANCHOR -> RigLayerPose(tyNorm = s1 * 0.020f * amp)
                BossRigLayerType.ARTICULATED_LEFT -> RigLayerPose(rotDeg = -s2 * 10.5f * amp, scaleX = 1f - abs(s2) * 0.08f * amp, pivotX = profile.leftPivot.first, pivotY = profile.leftPivot.second)
                BossRigLayerType.ARTICULATED_RIGHT -> RigLayerPose(rotDeg = s2 * 10.5f * amp, scaleX = 1f - abs(s2) * 0.08f * amp, pivotX = profile.rightPivot.first, pivotY = profile.rightPivot.second)
                BossRigLayerType.ACCENT_CORE -> RigLayerPose(tyNorm = s1 * 0.020f * amp, alpha = 0.78f + 0.22f * (0.5f + 0.5f * sFast))
            }
            BossArchetype.WYM -> when (layer) {
                BossRigLayerType.BACK_FRAME -> RigLayerPose(rotDeg = -slowAngle * 0.7f)
                BossRigLayerType.BODY_ANCHOR -> RigLayerPose(txNorm = sin(t * 1.9f) * 0.016f * amp, rotDeg = sin(t * 1.9f) * 3.8f * amp)
                BossRigLayerType.ARTICULATED_LEFT -> RigLayerPose(txNorm = sin(t * 1.9f + 1.1f) * 0.022f * amp, tyNorm = cos(t * 1.9f + 1.1f) * 0.014f * amp, rotDeg = sin(t * 1.9f + 1.1f) * 6.5f * amp, pivotX = profile.leftPivot.first, pivotY = profile.leftPivot.second)
                BossRigLayerType.ARTICULATED_RIGHT -> RigLayerPose(txNorm = sin(t * 1.9f + 2.2f) * 0.022f * amp, tyNorm = cos(t * 1.9f + 2.2f) * 0.014f * amp, rotDeg = sin(t * 1.9f + 2.2f) * -6.5f * amp, pivotX = profile.rightPivot.first, pivotY = profile.rightPivot.second)
                BossRigLayerType.ACCENT_CORE -> RigLayerPose(txNorm = sin(t * 1.9f) * 0.016f * amp, scaleX = 1f + sFast * 0.07f * amp, scaleY = 1f + sFast * 0.07f * amp)
            }
            BossArchetype.AUT -> {
                val tick = sin(t * 4.2f) * 0.15f + (t * 14f * amp)
                when (layer) {
                    BossRigLayerType.BACK_FRAME -> RigLayerPose(rotDeg = (tick % 360f))
                    BossRigLayerType.BODY_ANCHOR -> RigLayerPose(scaleX = 1f + s2 * 0.015f * amp, scaleY = 1f + s2 * 0.015f * amp)
                    BossRigLayerType.ARTICULATED_LEFT -> RigLayerPose(rotDeg = -((tick * 0.72f) % 360f), pivotX = 0.5f, pivotY = 0.5f)
                    BossRigLayerType.ARTICULATED_RIGHT -> RigLayerPose(rotDeg = ((tick * 1.35f) % 360f), pivotX = 0.5f, pivotY = 0.5f)
                    BossRigLayerType.ACCENT_CORE -> RigLayerPose(scaleX = 1f + sFast * 0.06f * amp, scaleY = 1f + sFast * 0.06f * amp, alpha = 0.80f + 0.20f * (0.5f + 0.5f * sFast))
                }
            }
            BossArchetype.LNT -> when (layer) {
                BossRigLayerType.BACK_FRAME -> RigLayerPose(rotDeg = -slowAngle * 0.4f)
                BossRigLayerType.BODY_ANCHOR -> RigLayerPose(rotDeg = s1 * 5.8f * amp, pivotX = 0.50f, pivotY = 0.06f)
                BossRigLayerType.ARTICULATED_LEFT -> RigLayerPose(rotDeg = sin(t * 1.35f - 0.35f) * 8.2f * amp, pivotX = profile.leftPivot.first, pivotY = profile.leftPivot.second)
                BossRigLayerType.ARTICULATED_RIGHT -> RigLayerPose(rotDeg = sin(t * 1.35f - 0.25f) * 8.2f * amp, pivotX = profile.rightPivot.first, pivotY = profile.rightPivot.second)
                BossRigLayerType.ACCENT_CORE -> RigLayerPose(rotDeg = s1 * 5.8f * amp, pivotX = 0.50f, pivotY = 0.06f, alpha = 0.72f + 0.28f * (0.5f + 0.5f * sin(t * 5.2f)))
            }
            BossArchetype.SNT -> when (layer) {
                BossRigLayerType.BACK_FRAME -> RigLayerPose(rotDeg = slowAngle * 0.5f)
                BossRigLayerType.BODY_ANCHOR -> RigLayerPose(tyNorm = s1 * 0.011f * amp, pivotX = profile.bodyPivot.first, pivotY = profile.bodyPivot.second)
                BossRigLayerType.ARTICULATED_LEFT -> RigLayerPose(rotDeg = s2 * 4.2f * amp, tyNorm = s1 * 0.008f * amp, pivotX = profile.leftPivot.first, pivotY = profile.leftPivot.second)
                BossRigLayerType.ARTICULATED_RIGHT -> RigLayerPose(rotDeg = -s2 * 4.2f * amp, tyNorm = -s1 * 0.008f * amp, pivotX = profile.rightPivot.first, pivotY = profile.rightPivot.second)
                BossRigLayerType.ACCENT_CORE -> RigLayerPose(tyNorm = s1 * 0.011f * amp, alpha = 0.78f + 0.22f * (0.5f + 0.5f * sFast))
            }
            BossArchetype.SOV -> when (layer) {
                BossRigLayerType.BACK_FRAME -> RigLayerPose(rotDeg = ((t * 10f * amp) % 360f))
                BossRigLayerType.BODY_ANCHOR -> RigLayerPose(tyNorm = sin(t * 1.15f) * 0.018f * amp)
                BossRigLayerType.ARTICULATED_LEFT -> RigLayerPose(rotDeg = -((t * 16f * amp) % 360f) * 0.06f + s2 * 5.5f * amp, tyNorm = s1 * 0.012f * amp, pivotX = profile.leftPivot.first, pivotY = profile.leftPivot.second)
                BossRigLayerType.ARTICULATED_RIGHT -> RigLayerPose(rotDeg = ((t * 16f * amp) % 360f) * 0.06f - s2 * 5.5f * amp, tyNorm = s1 * 0.012f * amp, pivotX = profile.rightPivot.first, pivotY = profile.rightPivot.second)
                BossRigLayerType.ACCENT_CORE -> RigLayerPose(scaleX = 1f + sin(t * TWO_PI * 0.45f) * 0.09f * amp, scaleY = 1f + sin(t * TWO_PI * 0.45f) * 0.09f * amp, alpha = 0.76f + 0.24f * (0.5f + 0.5f * sFast))
            }
        }
    }

    /** Evaluates anticipation → recoil → splay → flash → elastic settle for [BossActionAnimator]. */
    fun evaluateActionState(progress: Float, intensity: Float, reduceMotion: Boolean): RigActionState {
        val u = progress.coerceIn(0f, 1f)
        if (reduceMotion || u >= 0.999f || intensity <= 0.001f) return RigActionState()
        val k = intensity.coerceIn(0f, 1f)
        val damped = kotlin.math.exp(-4.6f * u)
        val shake = sin(u * 38f) * damped * 0.028f * k
        val recoilY = if (u < 0.14f) (u / 0.14f) * 0.026f * k else -sin((u - 0.14f) * PI.toFloat()) * damped * 0.036f * k
        val splay = sin(u * PI.toFloat() * 1.4f) * damped * 18f * k
        val scale = 1f + (if (u < 0.15f) -0.055f * k * (u / 0.15f) else sin(u * 14f) * damped * 0.075f * k)
        val flash = ((1f - u * 3.8f).coerceIn(0f, 1f)) * 0.46f * k
        return RigActionState(
            progress = u,
            recoilX = shake,
            recoilY = recoilY,
            limbSplayDeg = splay,
            scalePulse = scale.coerceIn(0.85f, 1.18f),
            rimFlashAlpha = flash,
            shockwaveProgress = (u * 1.25f).coerceIn(0f, 1f),
        )
    }
}

/**
 * Computes square `1:1` **ContentScale.Fit** placement inside any container (`dstOffset`, `dstSize`)
 * so engraving bitmaps can **never** squash or stretch (fixes Bug C permanently!).
 */
fun computeSquareFitPlacement(containerW: Int, containerH: Int): Pair<IntOffset, IntSize> {
    val safeW = containerW.coerceAtLeast(1)
    val safeH = containerH.coerceAtLeast(1)
    val side = min(safeW, safeH)
    val ox = (safeW - side) / 2
    val oy = (safeH - side) / 2
    return IntOffset(ox, oy) to IntSize(side, side)
}

// ─────────────────────────────────────────────────────────────────────────────
// CURBOX-GRADE ORGANIC CALLIGRAPHIC & CONTOUR-FLOW LAYER BAKER
// (Zero rectangle TV-static noise! Crisp bone-ivory/charcoal ink + negative space)
// ─────────────────────────────────────────────────────────────────────────────

private fun bakeOrganicLayer(
    spec: EngravingSpec,
    layer: BossRigLayerType,
    sizePx: Int,
    isDark: Boolean,
    primaryInk: Color,
    secondaryInk: Color,
    accent: Color,
    lockedSilhouette: Boolean,
    density: Density,
    layoutDirection: LayoutDirection,
): ImageBitmap {
    val s = sizePx.coerceIn(64, 1024)
    val bmp = ImageBitmap(s, s)
    val canvas = UiCanvas(bmp)
    val scope = CanvasDrawScope()
    val alphaMul = if (lockedSilhouette) 0.34f else 1f
    val ink = primaryInk.copy(alpha = primaryInk.alpha * alphaMul)
    val sec = secondaryInk.copy(alpha = secondaryInk.alpha * alphaMul)
    val acc = (if (lockedSilhouette) primaryInk else accent).copy(alpha = alphaMul)

    scope.draw(density, layoutDirection, canvas, Size(s.toFloat(), s.toFloat())) {
        val w = size.width
        val cx = w * 0.5f
        val cy = w * 0.5f
        val hair = (w * 0.0038f).coerceIn(0.9f, 2.6f)
        val stroke = (w * 0.0068f).coerceIn(1.4f, 4.2f)

        when (layer) {
            BossRigLayerType.BACK_FRAME -> drawCurboxCompassFrame(cx, cy, w, spec, ink, sec, acc, hair, isDark)
            BossRigLayerType.BODY_ANCHOR -> drawOrganicBodySilhouette(cx, cy, w, spec, ink, sec, stroke, hair, isDark)
            BossRigLayerType.ARTICULATED_LEFT -> drawArticulatedWingOrLimb(cx, cy, w, spec, isRight = false, ink = ink, sec = sec, stroke = stroke, hair = hair)
            BossRigLayerType.ARTICULATED_RIGHT -> drawArticulatedWingOrLimb(cx, cy, w, spec, isRight = true, ink = ink, sec = sec, stroke = stroke, hair = hair)
            BossRigLayerType.ACCENT_CORE -> drawFocalAccentCore(cx, cy, w, spec, acc, ink, hair)
        }
    }
    return bmp
}

/** Razor-fine concentric compass rings, delicate cardinal ticks & multi-tier Finale arcs. */
private fun DrawScope.drawCurboxCompassFrame(
    cx: Float,
    cy: Float,
    w: Float,
    spec: EngravingSpec,
    ink: Color,
    sec: Color,
    acc: Color,
    hair: Float,
    isDark: Boolean,
) {
    val outerR = w * 0.43f
    val innerR = w * 0.365f
    val center = Offset(cx, cy)

    // Delicate broken outer arc (clean negative space — never heavy boxy square borders!)
    val arcAlpha = if (spec.plateFrameTier >= 2) 0.50f else 0.28f
    val arcColor = if (spec.plateFrameTier >= 2) acc.copy(alpha = arcAlpha) else sec.copy(alpha = arcAlpha)
    val arcBounds = Rect(center.x - outerR, center.y - outerR, center.x + outerR, center.y + outerR)
    val segments = if (spec.isFocusArtwork) 4 else (4 + spec.plateFrameTier)
    val sweepGap = 14f
    val segSweep = (360f / segments) - sweepGap
    for (i in 0 until segments) {
        drawArc(
            color = arcColor,
            startAngle = i * (360f / segments) + sweepGap * 0.5f,
            sweepAngle = segSweep,
            useCenter = false,
            topLeft = arcBounds.topLeft,
            size = arcBounds.size,
            style = Stroke(width = hair, cap = StrokeCap.Round),
        )
    }

    // Inner whisper circle
    drawCircle(
        color = ink.copy(alpha = if (isDark) 0.16f else 0.18f),
        radius = innerR,
        center = center,
        style = Stroke(width = hair * 0.8f),
    )

    // Finale extra engraved ring (Quarter = 2, Year W52 = 3)
    if (spec.plateFrameTier >= 2) {
        drawCircle(
            color = acc.copy(alpha = 0.34f),
            radius = w * 0.398f,
            center = center,
            style = Stroke(width = hair * 0.9f),
        )
    }
    if (spec.plateFrameTier >= 3) {
        drawCircle(
            color = acc.copy(alpha = 0.52f),
            radius = w * 0.455f,
            center = center,
            style = Stroke(width = hair * 1.1f),
        )
    }

    // Clean orbital calibration ticks (radial dots/hairlines, zero square blobs)
    val tickCount = (if (spec.isFocusArtwork) 16 else maxOf(12, spec.dialTicks)).coerceIn(12, 52)
    for (i in 0 until tickCount) {
        val a = (i.toFloat() / tickCount.toFloat()) * (2f * PI.toFloat()) - (PI.toFloat() / 2f)
        val major = i % (tickCount / 4).coerceAtLeast(1) == 0
        val r0 = outerR - (if (major) w * 0.032f else w * 0.012f)
        val r1 = outerR + (if (major) w * 0.016f else w * 0.008f)
        val tickColor = if (major) acc.copy(alpha = 0.58f) else ink.copy(alpha = 0.22f)
        drawLine(
            color = tickColor,
            start = Offset(cx + cos(a) * r0, cy + sin(a) * r0),
            end = Offset(cx + cos(a) * r1, cy + sin(a) * r1),
            strokeWidth = if (major) hair * 1.35f else hair * 0.7f,
            cap = StrokeCap.Round,
        )
    }

    // Subtle organic contour-stipple starfield along orbital ring
    val haloDots = 36 + (spec.weekNumber % 24)
    for (i in 0 until haloDots) {
        val frac = i.toFloat() / haloDots.toFloat()
        val a = frac * 2f * PI.toFloat() + (spec.seed % 17L) * 0.1f
        val r = innerR + ((i * 37) % 100) / 100f * (outerR - innerR) * 0.9f
        val dotR = (w * 0.0022f).coerceIn(0.8f, 1.9f)
        drawCircle(
            color = ink.copy(alpha = 0.18f + (i % 3) * 0.08f),
            radius = dotR,
            center = Offset(cx + cos(a) * r, cy + sin(a) * r),
        )
    }
}

/** Sweeping calligraphic Bézier body silhouettes with generous negative space & curved contour ribs. */
private fun DrawScope.drawOrganicBodySilhouette(
    cx: Float,
    cy: Float,
    w: Float,
    spec: EngravingSpec,
    ink: Color,
    sec: Color,
    stroke: Float,
    hair: Float,
    isDark: Boolean,
) {
    val bodyBg = if (isDark) Color(0xFF040507).copy(alpha = 0.65f) else Color(0xFFF4F0E8).copy(alpha = 0.70f)

    when (spec.archetype) {
        BossArchetype.LNT -> {
            // Suspension chain + sculpted cathedral bell dome (clean dark interior + curving contour ribs!)
            drawLine(sec.copy(alpha = 0.75f), Offset(cx, w * 0.08f), Offset(cx, w * 0.25f), strokeWidth = stroke * 0.75f, cap = StrokeCap.Round)
            val bell = Path().apply {
                moveTo(cx, w * 0.23f)
                cubicTo(cx - w * 0.16f, w * 0.24f, cx - w * 0.21f, w * 0.48f, cx - w * 0.25f, w * 0.66f)
                quadraticTo(cx - w * 0.27f, w * 0.72f, cx - w * 0.20f, w * 0.74f)
                quadraticTo(cx, w * 0.78f, cx + w * 0.20f, w * 0.74f)
                quadraticTo(cx + w * 0.27f, w * 0.72f, cx + w * 0.25f, w * 0.66f)
                cubicTo(cx + w * 0.21f, w * 0.48f, cx + w * 0.16f, w * 0.24f, cx, w * 0.23f)
                close()
            }
            drawPath(bell, color = bodyBg)
            drawPath(bell, color = ink.copy(alpha = 0.92f), style = Stroke(width = stroke, join = StrokeJoin.Round))
            // Curving meridian contour lines following the bell's 3D surface
            for (k in -2..2) {
                val spread = k * 0.068f * w
                val rib = Path().apply {
                    moveTo(cx + spread * 0.22f, w * 0.26f)
                    cubicTo(cx + spread * 0.72f, w * 0.42f, cx + spread * 1.15f, w * 0.58f, cx + spread * 1.28f, w * 0.72f)
                }
                drawPath(rib, color = sec.copy(alpha = 0.42f), style = Stroke(width = hair, cap = StrokeCap.Round))
            }
            // Sculpted horizontal band arcs & contour stipples
            for (band in 0..2) {
                val by = w * (0.38f + band * 0.14f)
                val bw = w * (0.14f + band * 0.045f)
                drawArc(
                    color = ink.copy(alpha = 0.36f),
                    startAngle = 12f,
                    sweepAngle = 156f,
                    useCenter = false,
                    topLeft = Offset(cx - bw, by - w * 0.03f),
                    size = Size(bw * 2f, w * 0.06f),
                    style = Stroke(width = hair, cap = StrokeCap.Round),
                )
            }
            drawCurvedStippleBand(cx, w * 0.69f, w * 0.20f, 18, ink.copy(alpha = 0.55f), hair * 0.8f)
        }
        BossArchetype.MON -> {
            // Sweeping gothic arch / obelisk with clean central void
            val spire = Path().apply {
                moveTo(cx, w * 0.17f)
                cubicTo(cx - w * 0.12f, w * 0.32f, cx - w * 0.18f, w * 0.56f, cx - w * 0.19f, w * 0.80f)
                lineTo(cx + w * 0.19f, w * 0.80f)
                cubicTo(cx + w * 0.18f, w * 0.56f, cx + w * 0.12f, w * 0.32f, cx, w * 0.17f)
                close()
            }
            drawPath(spire, color = bodyBg)
            drawPath(spire, color = ink.copy(alpha = 0.90f), style = Stroke(width = stroke, join = StrokeJoin.Round))
            // Inner lancet negative-space arch
            val arch = Path().apply {
                moveTo(cx, w * 0.33f)
                quadraticTo(cx - w * 0.08f, w * 0.45f, cx - w * 0.08f, w * 0.78f)
                lineTo(cx + w * 0.08f, w * 0.78f)
                quadraticTo(cx + w * 0.08f, w * 0.45f, cx, w * 0.33f)
                close()
            }
            drawPath(arch, color = sec.copy(alpha = 0.55f), style = Stroke(width = hair * 1.2f))
            // Stepped contour lines
            for (r in 1..6) {
                val yy = w * (0.29f + r * 0.075f)
                val hw = w * (0.04f + r * 0.022f)
                drawLine(sec.copy(alpha = 0.30f), Offset(cx - hw, yy), Offset(cx + hw, yy), hair)
            }
        }
        BossArchetype.SRP -> {
            // Slender radiant chalice torso & haloed helm
            drawCircle(ink.copy(alpha = 0.90f), radius = w * 0.068f, center = Offset(cx, w * 0.34f), style = Stroke(stroke))
            drawCircle(sec.copy(alpha = 0.38f), radius = w * 0.11f, center = Offset(cx, w * 0.34f), style = Stroke(hair))
            val robe = Path().apply {
                moveTo(cx, w * 0.42f)
                cubicTo(cx - w * 0.09f, w * 0.48f, cx - w * 0.10f, w * 0.68f, cx - w * 0.06f, w * 0.80f)
                quadraticTo(cx, w * 0.74f, cx + w * 0.06f, w * 0.80f)
                cubicTo(cx + w * 0.10f, w * 0.68f, cx + w * 0.09f, w * 0.48f, cx, w * 0.42f)
                close()
            }
            drawPath(robe, color = bodyBg)
            drawPath(robe, color = ink.copy(alpha = 0.88f), style = Stroke(stroke, join = StrokeJoin.Round))
            drawLine(sec.copy(alpha = 0.40f), Offset(cx, w * 0.44f), Offset(cx, w * 0.76f), hair)
        }
        BossArchetype.WYM -> {
            // Sweeping calligraphic S-curve serpent spine with clean scale arcs
            val spine = Path().apply {
                moveTo(cx - w * 0.14f, w * 0.24f)
                cubicTo(cx + w * 0.22f, w * 0.26f, cx - w * 0.24f, w * 0.54f, cx + w * 0.16f, w * 0.74f)
            }
            drawPath(spine, color = ink.copy(alpha = 0.92f), style = Stroke(width = stroke * 1.45f, cap = StrokeCap.Round))
            drawPath(spine, color = bodyBg, style = Stroke(width = stroke * 0.65f, cap = StrokeCap.Round))
            // Outer parallel contour ribbons
            val ribA = Path().apply {
                moveTo(cx - w * 0.16f, w * 0.29f)
                cubicTo(cx + w * 0.16f, w * 0.31f, cx - w * 0.28f, w * 0.58f, cx + w * 0.11f, w * 0.77f)
            }
            val ribB = Path().apply {
                moveTo(cx - w * 0.11f, w * 0.20f)
                cubicTo(cx + w * 0.27f, w * 0.22f, cx - w * 0.19f, w * 0.50f, cx + w * 0.20f, w * 0.70f)
            }
            drawPath(ribA, color = sec.copy(alpha = 0.50f), style = Stroke(hair, cap = StrokeCap.Round))
            drawPath(ribB, color = sec.copy(alpha = 0.50f), style = Stroke(hair, cap = StrokeCap.Round))
        }
        BossArchetype.AUT -> {
            // Concentric sculpted astrolabe shell with spiral nautilus ribs
            drawCircle(color = bodyBg, radius = w * 0.23f, center = Offset(cx, cy))
            drawCircle(ink.copy(alpha = 0.90f), radius = w * 0.23f, center = Offset(cx, cy), style = Stroke(stroke))
            drawCircle(sec.copy(alpha = 0.55f), radius = w * 0.16f, center = Offset(cx, cy), style = Stroke(hair))
            // Fibonacci-inspired curved spokes
            val spokes = 8 + (spec.weekNumber % 6)
            for (i in 0 until spokes) {
                val a = (i.toFloat() / spokes.toFloat()) * (2f * PI.toFloat())
                val p = Path().apply {
                    moveTo(cx + cos(a) * w * 0.08f, cy + sin(a) * w * 0.08f)
                    quadraticTo(
                        cx + cos(a + 0.45f) * w * 0.16f,
                        cy + sin(a + 0.45f) * w * 0.16f,
                        cx + cos(a + 0.2f) * w * 0.23f,
                        cy + sin(a + 0.2f) * w * 0.23f,
                    )
                }
                drawPath(p, color = sec.copy(alpha = 0.45f), style = Stroke(hair, cap = StrokeCap.Round))
            }
        }
        BossArchetype.HRN -> {
            // Sculpted organic carapace / skull dome (inspired by Curbox refined insectoid/stag craft)
            val hull = Path().apply {
                moveTo(cx, w * 0.28f)
                cubicTo(cx - w * 0.16f, w * 0.30f, cx - w * 0.18f, w * 0.58f, cx, w * 0.72f)
                cubicTo(cx + w * 0.18f, w * 0.58f, cx + w * 0.16f, w * 0.30f, cx, w * 0.28f)
                close()
            }
            drawPath(hull, color = bodyBg)
            drawPath(hull, color = ink.copy(alpha = 0.92f), style = Stroke(stroke, join = StrokeJoin.Round))
            // Flow contours curving around the carapace
            for (k in 1..3) {
                val f = k * 0.24f
                val contour = Path().apply {
                    moveTo(cx, w * (0.28f + k * 0.03f))
                    cubicTo(cx - w * 0.16f * f, w * 0.34f, cx - w * 0.18f * f, w * 0.56f, cx, w * (0.72f - k * 0.02f))
                    cubicTo(cx + w * 0.18f * f, w * 0.56f, cx + w * 0.16f * f, w * 0.34f, cx, w * (0.28f + k * 0.03f))
                }
                drawPath(contour, color = sec.copy(alpha = 0.34f), style = Stroke(hair))
            }
        }
        BossArchetype.SNT -> {
            // Sculpted sallet diving helm / knight visor with fine rivets
            val helm = Path().apply {
                moveTo(cx, w * 0.22f)
                cubicTo(cx - w * 0.18f, w * 0.24f, cx - w * 0.20f, w * 0.54f, cx - w * 0.14f, w * 0.72f)
                quadraticTo(cx, w * 0.79f, cx + w * 0.14f, w * 0.72f)
                cubicTo(cx + w * 0.20f, w * 0.54f, cx + w * 0.18f, w * 0.24f, cx, w * 0.22f)
                close()
            }
            drawPath(helm, color = bodyBg)
            drawPath(helm, color = ink.copy(alpha = 0.92f), style = Stroke(stroke, join = StrokeJoin.Round))
            // Curved brow & collar arcs
            drawArc(
                color = sec.copy(alpha = 0.50f),
                startAngle = 15f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(cx - w * 0.14f, w * 0.42f),
                size = Size(w * 0.28f, w * 0.10f),
                style = Stroke(hair * 1.1f),
            )
            drawCurvedStippleBand(cx, w * 0.64f, w * 0.12f, 12, ink.copy(alpha = 0.50f), hair * 0.85f)
        }
        BossArchetype.SOV -> {
            // Sovereign eclipse vessel with delicate radial corona curves
            val vessel = Path().apply {
                moveTo(cx, w * 0.20f)
                cubicTo(cx - w * 0.17f, w * 0.34f, cx - w * 0.17f, w * 0.66f, cx, w * 0.80f)
                cubicTo(cx + w * 0.17f, w * 0.66f, cx + w * 0.17f, w * 0.34f, cx, w * 0.20f)
                close()
            }
            drawPath(vessel, color = bodyBg)
            drawPath(vessel, color = ink.copy(alpha = 0.92f), style = Stroke(stroke, join = StrokeJoin.Round))
            drawCircle(sec.copy(alpha = 0.45f), radius = w * 0.15f, center = Offset(cx, cy), style = Stroke(hair))
            drawCircle(ink.copy(alpha = 0.22f), radius = w * 0.25f, center = Offset(cx, cy), style = Stroke(hair))
        }
    }
}

/** Articulated left/right wings, legs, horns, chains, or orbital arms pivoted at joint roots. */
private fun DrawScope.drawArticulatedWingOrLimb(
    cx: Float,
    cy: Float,
    w: Float,
    spec: EngravingSpec,
    isRight: Boolean,
    ink: Color,
    sec: Color,
    stroke: Float,
    hair: Float,
) {
    val dir = if (isRight) 1f else -1f
    when (spec.archetype) {
        BossArchetype.SRP, BossArchetype.SOV -> {
            // Sweeping feathered calligraphic wings (3 layered graceful arcs!)
            for (tier in 0..2) {
                val span = w * (0.37f - tier * 0.06f)
                val rise = w * (0.28f + tier * 0.09f)
                val droop = w * (0.49f + tier * 0.08f)
                val wing = Path().apply {
                    moveTo(cx + dir * w * 0.08f, w * (0.44f + tier * 0.03f))
                    cubicTo(
                        cx + dir * (span * 0.62f),
                        rise,
                        cx + dir * span,
                        rise + w * 0.08f,
                        cx + dir * (span * 0.92f),
                        droop,
                    )
                    quadraticTo(
                        cx + dir * (span * 0.48f),
                        droop - w * 0.04f,
                        cx + dir * w * 0.09f,
                        w * (0.54f + tier * 0.03f),
                    )
                }
                drawPath(wing, color = ink.copy(alpha = 0.85f - tier * 0.16f), style = Stroke(stroke * (1f - tier * 0.18f), cap = StrokeCap.Round))
            }
        }
        BossArchetype.HRN -> {
            // Sweeping articulated antlers + 3 stepping arachnid/beast legs per side
            val horn = Path().apply {
                moveTo(cx + dir * w * 0.08f, w * 0.34f)
                cubicTo(cx + dir * w * 0.20f, w * 0.18f, cx + dir * w * 0.32f, w * 0.20f, cx + dir * w * 0.35f, w * 0.12f)
            }
            drawPath(horn, color = ink.copy(alpha = 0.90f), style = Stroke(stroke * 1.1f, cap = StrokeCap.Round))
            for (legIdx in 0..2) {
                val rootY = w * (0.44f + legIdx * 0.085f)
                val kneeX = cx + dir * w * (0.28f + legIdx * 0.03f)
                val kneeY = rootY - w * (0.04f - legIdx * 0.025f)
                val footX = cx + dir * w * (0.37f - legIdx * 0.02f)
                val footY = rootY + w * (0.12f + legIdx * 0.05f)
                val leg = Path().apply {
                    moveTo(cx + dir * w * 0.12f, rootY)
                    quadraticTo(kneeX, kneeY, footX, footY)
                }
                drawPath(leg, color = ink.copy(alpha = 0.82f), style = Stroke(stroke * 0.85f, cap = StrokeCap.Round))
                drawCircle(sec.copy(alpha = 0.72f), radius = hair * 1.6f, center = Offset(kneeX * 0.96f + cx * 0.04f, kneeY * 0.94f + rootY * 0.06f))
            }
        }
        BossArchetype.LNT -> {
            // Hanging knotted bell ropes / delicate floating tassel ribbons
            val rope = Path().apply {
                moveTo(cx + dir * w * 0.15f, w * 0.22f)
                cubicTo(cx + dir * w * 0.27f, w * 0.38f, cx + dir * w * 0.28f, w * 0.62f, cx + dir * w * 0.31f, w * 0.80f)
            }
            drawPath(rope, color = sec.copy(alpha = 0.62f), style = Stroke(hair * 1.2f, cap = StrokeCap.Round))
            drawCircle(ink.copy(alpha = 0.78f), radius = w * 0.016f, center = Offset(cx + dir * w * 0.31f, w * 0.80f), style = Stroke(hair))
        }
        BossArchetype.AUT -> {
            // Counter-rotating engraved gear arc
            val gearR = if (isRight) w * 0.295f else w * 0.195f
            val teeth = if (isRight) 12 else 8
            drawCircle(sec.copy(alpha = 0.45f), radius = gearR, center = Offset(cx, cy), style = Stroke(hair))
            for (i in 0 until teeth) {
                val a = (i.toFloat() / teeth.toFloat()) * (2f * PI.toFloat())
                val p1 = Offset(cx + cos(a) * (gearR - w * 0.012f), cy + sin(a) * (gearR - w * 0.012f))
                val p2 = Offset(cx + cos(a) * (gearR + w * 0.020f), cy + sin(a) * (gearR + w * 0.020f))
                drawLine(ink.copy(alpha = 0.72f), p1, p2, strokeWidth = hair * 1.3f, cap = StrokeCap.Round)
            }
        }
        BossArchetype.WYM -> {
            // Sweeping trailing energy fin / whisker arc
            val fin = Path().apply {
                moveTo(cx + dir * w * 0.08f, cy)
                cubicTo(cx + dir * w * 0.26f, cy - w * 0.14f, cx + dir * w * 0.36f, cy + w * 0.04f, cx + dir * w * 0.32f, cy + w * 0.22f)
            }
            drawPath(fin, color = sec.copy(alpha = 0.65f), style = Stroke(stroke * 0.8f, cap = StrokeCap.Round))
        }
        BossArchetype.MON, BossArchetype.SNT -> {
            // Floating buttress blades / guardian shoulder vanes
            val vane = Path().apply {
                moveTo(cx + dir * w * 0.19f, w * 0.38f)
                quadraticTo(cx + dir * w * 0.32f, w * 0.50f, cx + dir * w * 0.24f, w * 0.74f)
                quadraticTo(cx + dir * w * 0.21f, w * 0.56f, cx + dir * w * 0.19f, w * 0.38f)
            }
            drawPath(vane, color = ink.copy(alpha = 0.74f), style = Stroke(hair * 1.5f, join = StrokeJoin.Round))
            drawLine(sec.copy(alpha = 0.42f), Offset(cx + dir * w * 0.24f, w * 0.44f), Offset(cx + dir * w * 0.25f, w * 0.68f), hair)
        }
    }
}

/** Crisp Act-tinted glowing focal core, visor slit, eclipse corona, or swinging bell clapper. */
private fun DrawScope.drawFocalAccentCore(
    cx: Float,
    cy: Float,
    w: Float,
    spec: EngravingSpec,
    accent: Color,
    ink: Color,
    hair: Float,
) {
    val coreCenter = Offset(w * spec.coreX, w * spec.coreY)
    val coreR = (w * spec.coreRadius.coerceIn(0.036f, 0.085f))

    // Soft halo bloom (zero muddy fill blocks!)
    drawCircle(
        brush = Brush.radialGradient(
            0f to accent.copy(alpha = 0.52f),
            0.55f to accent.copy(alpha = 0.18f),
            1f to Color.Transparent,
            center = coreCenter,
            radius = coreR * 3.1f,
        ),
        radius = coreR * 3.1f,
        center = coreCenter,
    )
    // Sharp engraved focal iris / bell clapper / eye
    if (spec.archetype == BossArchetype.SNT) {
        drawLine(
            color = accent.copy(alpha = 0.95f),
            start = Offset(coreCenter.x - coreR * 1.5f, coreCenter.y),
            end = Offset(coreCenter.x + coreR * 1.5f, coreCenter.y),
            strokeWidth = hair * 2.4f,
            cap = StrokeCap.Round,
        )
    } else if (spec.archetype == BossArchetype.LNT) {
        drawLine(ink.copy(alpha = 0.85f), Offset(coreCenter.x, coreCenter.y - coreR * 1.2f), Offset(coreCenter.x, coreCenter.y + coreR * 0.9f), hair * 1.4f)
        drawCircle(accent.copy(alpha = 0.95f), radius = coreR * 0.72f, center = Offset(coreCenter.x, coreCenter.y + coreR * 0.95f))
    } else {
        drawCircle(accent.copy(alpha = 0.94f), radius = coreR * 0.58f, center = coreCenter)
        drawCircle(ink.copy(alpha = 0.85f), radius = coreR * 1.15f, center = coreCenter, style = Stroke(hair * 1.1f))
    }
}

private fun DrawScope.drawCurvedStippleBand(
    cx: Float,
    baseY: Float,
    halfW: Float,
    count: Int,
    color: Color,
    dotR: Float,
) {
    for (i in 0 until count) {
        val f = if (count <= 1) 0f else (i.toFloat() / (count - 1).toFloat()) * 2f - 1f
        val x = cx + f * halfW
        val y = baseY - (1f - f * f) * (halfW * 0.14f)
        drawCircle(color = color, radius = dotR, center = Offset(x, y))
    }
}

/** Simple thread-safe LRU cache holding baked multi-layer rig [ImageBitmap]s. */
object BossRigLayerCache {
    private const val MAX_LAYER_SETS = 12
    private val map = LinkedHashMap<String, Map<BossRigLayerType, ImageBitmap>>(MAX_LAYER_SETS + 2, 0.75f, true)
    private val lock = Any()

    fun get(key: String): Map<BossRigLayerType, ImageBitmap>? = synchronized(lock) { map[key] }

    fun put(key: String, layers: Map<BossRigLayerType, ImageBitmap>) = synchronized(lock) {
        map[key] = layers
        while (map.size > MAX_LAYER_SETS) {
            val eldest = map.entries.iterator().next().key
            map.remove(eldest)
        }
    }

    fun clearAll() = synchronized(lock) { map.clear() }
}

/**
 * Multi-layer **Curbox-Grade Living Articulated Rig Renderer**.
 * - Locked strictly to `1:1` `aspectRatio(1f)` + square `ContentScale.Fit` (zero squash!).
 * - Zero recomposition during 60–120Hz animations: idle motion & hit reactions evaluate inside
 *   `Modifier.graphicsLayer { ... }` driven by `withFrameNanos` under `repeatOnLifecycle(RESUMED)`.
 * - Fires real [HabitatBurstOverlay] sparks & haptic feedback on tap OR external [actionTriggerKey].
 */
@Composable
fun BossRigRenderer(
    slot: PointCloudSlot,
    isDark: Boolean,
    accentColor: Color,
    backgroundColor: Color = Color.Transparent,
    reduceMotion: Boolean = false,
    artAnimationsEnabled: Boolean = true,
    idleAmplitude: Float = 0.75f,
    hitReactionIntensity: Float = 0.85f,
    lockedSilhouette: Boolean = false,
    actionTriggerKey: Long = 0L,
    actionBurstKind: BurstKind = BurstKind.BOSS_IMPACT,
    onTapRig: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val tuning = LocalHabitatMotionTuning.current
    val burstController = LocalBurstController.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val spec = remember(slot.assetKey, slot.bossId, slot.focusArtworkId) {
        when {
            slot.bossId != null -> EngravingRegistry.specForBoss(slot.bossId)
            slot.focusArtworkId != null -> EngravingRegistry.specForFocusArtwork(slot.focusArtworkId)
            else -> EngravingRegistry.specForAssetKey(slot.assetKey)
        }
    }
    val profile = remember(spec) { BossRigMath.resolveProfile(spec) }
    val primaryInk = if (isDark) Color(0xFFECE6D8) else Color(0xFF1A1B1E)
    val secondaryInk = if (isDark) Color(0xFF9EA6B6) else Color(0xFF424650)

    val effectiveAnimate = artAnimationsEnabled && !reduceMotion && !lockedSilhouette
    var clockSec by remember { mutableFloatStateOf(0f) }
    var actionProgress by remember { mutableFloatStateOf(1f) }
    var localTrigger by remember { mutableStateOf(0L) }
    var rigCenterRoot by remember { mutableStateOf(Offset.Zero) }

    // Trigger hit reaction when external Poke/Strike/Focus action increments actionTriggerKey
    LaunchedEffect(actionTriggerKey) {
        if (actionTriggerKey > 0L && !reduceMotion) {
            actionProgress = 0f
            localTrigger = actionTriggerKey
            burstController.fire(
                rootPosition = rigCenterRoot,
                color = accentColor,
                kind = actionBurstKind,
                mode = tuning.particleBurstMode,
                kinematics = burstKinematicsFor(tuning.paletteStyleMode),
                reduceMotion = reduceMotion,
            )
        }
    }

    // Lifecycle-paused GPU clock (stops cleanly when backgrounded or animations OFF!)
    LaunchedEffect(effectiveAnimate, localTrigger, lifecycleOwner) {
        if (!effectiveAnimate && actionProgress >= 0.999f) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNs = 0L
            while (effectiveAnimate || actionProgress < 0.999f) {
                withFrameNanos { ns ->
                    val dt = if (lastNs == 0L) 0.016f else ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    lastNs = ns
                    if (effectiveAnimate) clockSec = (clockSec + dt) % 120f
                    if (actionProgress < 1f) {
                        actionProgress = (actionProgress + dt * 2.1f).coerceAtMost(1f)
                    }
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                rigCenterRoot = Offset(p.x + coords.size.width * 0.5f, p.y + coords.size.height * 0.5f)
            }
            .then(
                if (onTapRig != null) {
                    Modifier.pointerInput(onTapRig, reduceMotion, accentColor) {
                        detectTapGestures { offset ->
                            HabitatHaptics.tick(haptics, strong = true, reduceMotion = reduceMotion)
                            if (!reduceMotion) {
                                actionProgress = 0f
                                localTrigger++
                                val p = rigCenterRoot
                                burstController.fire(
                                    rootPosition = Offset(p.x + (offset.x - size.width * 0.5f), p.y + (offset.y - size.height * 0.5f)),
                                    color = accentColor,
                                    kind = BurstKind.BOSS_IMPACT,
                                    mode = tuning.particleBurstMode,
                                    kinematics = burstKinematicsFor(tuning.paletteStyleMode),
                                    reduceMotion = reduceMotion,
                                )
                            }
                            onTapRig()
                        }
                    }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        val rawSidePx = with(density) { minOf(maxWidth, maxHeight).toPx() }.toInt().coerceIn(96, 960)
        val cacheKey = remember(spec.assetKey, rawSidePx / 64, isDark, accentColor.value, lockedSilhouette) {
            "${spec.assetKey}_${(rawSidePx / 64) * 64}_${if (isDark) "D" else "L"}_${accentColor.value.toString(16)}_${if (lockedSilhouette) "X" else "O"}"
        }
        var layers by remember(cacheKey) { mutableStateOf(BossRigLayerCache.get(cacheKey)) }

        LaunchedEffect(cacheKey, density, layoutDirection) {
            val cached = BossRigLayerCache.get(cacheKey)
            if (cached != null) {
                layers = cached
                return@LaunchedEffect
            }
            val baked = withContext(Dispatchers.Default) {
                val map = HashMap<BossRigLayerType, ImageBitmap>(5)
                for (lt in BossRigLayerType.entries) {
                    map[lt] = bakeOrganicLayer(
                        spec = spec,
                        layer = lt,
                        sizePx = rawSidePx,
                        isDark = isDark,
                        primaryInk = primaryInk,
                        secondaryInk = secondaryInk,
                        accent = accentColor,
                        lockedSilhouette = lockedSilhouette,
                        density = density,
                        layoutDirection = layoutDirection,
                    )
                }
                map
            }
            BossRigLayerCache.put(cacheKey, baked)
            layers = baked
        }

        // Strict 1:1 square container guarantees ZERO aspect distortion across collapse transitions!
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxSize(),
        ) {
            val currentLayers = layers
            if (currentLayers != null) {
                for (lt in BossRigLayerType.entries) {
                    val bmp = currentLayers[lt] ?: continue
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val pose = BossRigMath.evaluateIdlePose(
                                    archetype = spec.archetype,
                                    layer = lt,
                                    timeSec = clockSec,
                                    amplitude = idleAmplitude,
                                    reduceMotion = reduceMotion || !artAnimationsEnabled,
                                    profile = profile,
                                )
                                val act = BossRigMath.evaluateActionState(
                                    progress = actionProgress,
                                    intensity = hitReactionIntensity,
                                    reduceMotion = reduceMotion,
                                )
                                val splay = when (lt) {
                                    BossRigLayerType.ARTICULATED_LEFT -> -act.limbSplayDeg
                                    BossRigLayerType.ARTICULATED_RIGHT -> act.limbSplayDeg
                                    else -> 0f
                                }
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(pose.pivotX, pose.pivotY)
                                translationX = (pose.txNorm + act.recoilX) * size.width
                                translationY = (pose.tyNorm + act.recoilY) * size.height
                                rotationZ = pose.rotDeg + splay
                                scaleX = pose.scaleX * act.scalePulse
                                scaleY = pose.scaleY * act.scalePulse
                                alpha = pose.alpha
                            },
                    ) {
                        val (dstOff, dstSz) = computeSquareFitPlacement(size.width.toInt(), size.height.toInt())
                        drawImage(image = bmp, dstOffset = dstOff, dstSize = dstSz)
                    }
                }
            }

            // Rim flash & shockwave ring strictly in Draw phase
            Canvas(modifier = Modifier.fillMaxSize()) {
                val act = BossRigMath.evaluateActionState(actionProgress, hitReactionIntensity, reduceMotion)
                if (!reduceMotion && act.isActive) {
                    if (act.shockwaveProgress < 0.99f) {
                        val maxR = min(size.width, size.height) * 0.46f
                        drawCircle(
                            color = accentColor.copy(alpha = (1f - act.shockwaveProgress) * 0.55f),
                            radius = (maxR * act.shockwaveProgress).coerceAtLeast(4f),
                            center = Offset(size.width * 0.5f, size.height * 0.5f),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                    if (act.rimFlashAlpha > 0.01f) {
                        drawCircle(
                            color = accentColor.copy(alpha = act.rimFlashAlpha),
                            radius = min(size.width, size.height) * 0.40f,
                            center = Offset(size.width * 0.5f, size.height * 0.5f),
                            style = Stroke(width = 3.5.dp.toPx()),
                        )
                    }
                }
            }
        }
    }
}

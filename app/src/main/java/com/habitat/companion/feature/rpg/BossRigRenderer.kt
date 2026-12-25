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
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.habitat.companion.core.theme.BossArtColorMode
import com.habitat.companion.core.theme.BossThemeProfiles
import com.habitat.companion.core.theme.HabitatHaptics
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.burstKinematicsFor
import com.habitat.companion.ui.components.BurstKind
import com.habitat.companion.ui.components.LocalBurstController
import com.habitat.companion.ui.state.BossArchetype
import com.habitat.companion.ui.state.BossId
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

    /** Continuous gentle radial breathing scale (~4.4s cycle inside Curbox 3.8–5.2s spec). */
    fun evaluateBreathingScale(timeSec: Float, amplitude: Float, reduceMotion: Boolean): Float {
        if (reduceMotion || !timeSec.isFinite()) return 1f
        val amp = amplitude.coerceIn(0f, 1f)
        val phase = (timeSec % 4.4f) / 4.4f * TWO_PI
        return (1f + sin(phase) * 0.028f * amp).coerceIn(0.95f, 1.05f)
    }

    /**
     * Localized **damped spring-back** radial dispersion + curl displacement for a poked dot/curve.
     * Returns `(dx, dy)` in normalized `0..1` coordinates. Strictly finite and settles to `(0, 0)` in `~0.75s`.
     */
    fun evaluatePokeDisplacement(
        px: Float,
        py: Float,
        tapX: Float,
        tapY: Float,
        progress: Float,
        intensity: Float,
        influenceRadius: Float = 0.28f,
    ): Pair<Float, Float> {
        val u = progress.coerceIn(0f, 1f)
        if (u >= 0.995f || intensity <= 0.001f) return 0f to 0f
        if (!px.isFinite() || !py.isFinite() || !tapX.isFinite() || !tapY.isFinite()) return 0f to 0f
        val vx = px - tapX
        val vy = py - tapY
        val dist = kotlin.math.hypot(vx, vy)
        if (dist >= influenceRadius || dist < 0.0001f) return 0f to 0f
        val falloff = (1f - dist / influenceRadius).let { it * it }
        // Quick radial burst then smooth damped harmonic spring return (600–900ms window)
        val env = kotlin.math.exp(-5.0f * u) * kotlin.math.cos(u * 10.5f) * sin(u * PI.toFloat()).coerceAtLeast(0.18f * (1f - u))
        val mag = (0.095f * intensity.coerceIn(0f, 1f) * falloff * env).coerceIn(-0.14f, 0.14f)
        val nx = vx / dist
        val ny = vy / dist
        // Subtle tangential curl swirl for organic liquid dispersion
        val swirl = mag * 0.28f
        val dx = nx * mag - ny * swirl
        val dy = ny * mag + nx * swirl
        return if (dx.isFinite() && dy.isFinite()) dx to dy else 0f to 0f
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
// CURBOX-GRADE ~90% BLUE-NOISE DOT-STIPPLE + ≤10% WHISPER-CONTOUR LAYER BAKER
// (Weighted Halton(2,3) stipple across all 5 GPU layers; bold negative space!)
// ─────────────────────────────────────────────────────────────────────────────

/** Resolved color palette for rendering a Boss or Focus stipple plate. */
@Immutable
data class ResolvedBossArtPalette(
    val primaryInk: Color,
    val secondaryInk: Color,
    val accent: Color,
    val signatureHex: Long,
)

/** Pure-JVM helper computing the exact ink/accent colors for [colorMode] (testable!). */
fun resolveBossArtPalette(
    spec: EngravingSpec,
    isDark: Boolean,
    colorMode: BossArtColorMode,
    themeAccent: Color,
): ResolvedBossArtPalette {
    val actHex = EngravingRegistry.actAccentHex(spec.quarter, isDark)
    val bossProfile = if (!spec.isFocusArtwork) {
        BossId.entries.firstOrNull { it.id == spec.assetKey }?.let { BossThemeProfiles.forBoss(it) }
    } else {
        null
    }
    val signatureColor = when {
        colorMode == BossArtColorMode.BOSS_SIGNATURE && bossProfile != null -> {
            val base = Color(bossProfile.primaryHex)
            if (isDark) base else Color(actHex)
        }
        colorMode == BossArtColorMode.BOSS_SIGNATURE -> Color(actHex)
        else -> themeAccent
    }
    val primaryInk = when {
        isDark && colorMode == BossArtColorMode.BOSS_SIGNATURE -> {
            // Subtle warm-tinted bone/ice ink matching the boss's Act mood while keeping crisp contrast
            when (spec.quarter) {
                1 -> Color(0xFFE3EEF3)
                2 -> Color(0xFFF0E6DC)
                3 -> Color(0xFFF2ECE0)
                else -> Color(0xFFEDE4E7)
            }
        }
        isDark -> Color(0xFFECE6D8)
        else -> Color(0xFF1A1B1E)
    }
    val secondaryInk = when {
        isDark && colorMode == BossArtColorMode.BOSS_SIGNATURE -> primaryInk.copy(alpha = 0.62f)
        isDark -> Color(0xFF9EA6B6)
        else -> Color(0xFF424650)
    }
    return ResolvedBossArtPalette(
        primaryInk = primaryInk,
        secondaryInk = secondaryInk,
        accent = signatureColor,
        signatureHex = actHex,
    )
}

/** Pure-JVM composition telemetry verifying ~90% dot-stipple / ≤10% whisper-contour craft. */
data class StippleLayerStats(
    val dotCount: Int,
    val whisperContourCount: Int,
    val backFrameDots: Int,
    val bodyDots: Int,
    val leftDots: Int,
    val rightDots: Int,
    val accentDots: Int,
) {
    val stippleRatio: Float
        get() {
            val total = (dotCount + whisperContourCount).coerceAtLeast(1)
            return dotCount.toFloat() / total.toFloat()
        }
    val contourRatio: Float get() = 1f - stippleRatio
}

/** Assigns each blue-noise stipple dot to one of the 5 GPU-animated rig layers. */
fun classifyStippleLayer(
    spec: EngravingSpec,
    xNorm: Float,
    yNorm: Float,
    isAccent: Boolean,
): BossRigLayerType {
    if (isAccent) return BossRigLayerType.ACCENT_CORE
    val dx = xNorm - 0.5f
    val dy = yNorm - 0.5f
    val r = kotlin.math.hypot(dx, dy)
    if (r >= 0.345f) return BossRigLayerType.BACK_FRAME
    return when (spec.archetype) {
        BossArchetype.AUT -> when {
            r < 0.14f -> BossRigLayerType.BODY_ANCHOR
            r < 0.255f -> BossRigLayerType.ARTICULATED_LEFT
            else -> BossRigLayerType.ARTICULATED_RIGHT
        }
        BossArchetype.SRP, BossArchetype.SOV -> when {
            dx < -0.11f -> BossRigLayerType.ARTICULATED_LEFT
            dx > 0.11f -> BossRigLayerType.ARTICULATED_RIGHT
            else -> BossRigLayerType.BODY_ANCHOR
        }
        BossArchetype.HRN -> when {
            dx < -0.135f -> BossRigLayerType.ARTICULATED_LEFT
            dx > 0.135f -> BossRigLayerType.ARTICULATED_RIGHT
            else -> BossRigLayerType.BODY_ANCHOR
        }
        BossArchetype.LNT -> when {
            yNorm > 0.68f && dx < -0.06f -> BossRigLayerType.ARTICULATED_LEFT
            yNorm > 0.68f && dx > 0.06f -> BossRigLayerType.ARTICULATED_RIGHT
            dx < -0.19f -> BossRigLayerType.ARTICULATED_LEFT
            dx > 0.19f -> BossRigLayerType.ARTICULATED_RIGHT
            else -> BossRigLayerType.BODY_ANCHOR
        }
        BossArchetype.WYM -> when {
            dx < -0.14f -> BossRigLayerType.ARTICULATED_LEFT
            dx > 0.14f -> BossRigLayerType.ARTICULATED_RIGHT
            else -> BossRigLayerType.BODY_ANCHOR
        }
        BossArchetype.MON, BossArchetype.SNT -> when {
            dx < -0.155f -> BossRigLayerType.ARTICULATED_LEFT
            dx > 0.155f -> BossRigLayerType.ARTICULATED_RIGHT
            else -> BossRigLayerType.BODY_ANCHOR
        }
    }
}

/** Counts dot-stipple vs whisper-contour ratio for a given [EngravingSpec] (pure JVM, unit-tested). */
fun computeStippleLayerComposition(spec: EngravingSpec, targetDots: Int): StippleLayerStats {
    val stipple = EngravingMaskEngine.rasterizeStipple(spec, targetDots = targetDots, maskSize = 160)
    var back = 0
    var body = 0
    var left = 0
    var right = 0
    var acc = 0
    for (i in 0 until stipple.count) {
        val isAccent = (stipple.flags[i].toInt() and 1) != 0
        when (classifyStippleLayer(spec, stipple.x[i], stipple.y[i], isAccent)) {
            BossRigLayerType.BACK_FRAME -> back++
            BossRigLayerType.BODY_ANCHOR -> body++
            BossRigLayerType.ARTICULATED_LEFT -> left++
            BossRigLayerType.ARTICULATED_RIGHT -> right++
            BossRigLayerType.ACCENT_CORE -> acc++
        }
    }
    // Whisper contours are strictly minimal structural accents (compass ticks + crown/finale hairlines)
    val whisperCount = (if (spec.isFocusArtwork) 12 else maxOf(12, spec.dialTicks)) +
        (if (spec.plateFrameTier >= 3) 4 else if (spec.plateFrameTier >= 2) 3 else 2) +
        stipple.hatchCount.coerceAtMost(targetDots / 24)
    return StippleLayerStats(
        dotCount = stipple.count,
        whisperContourCount = whisperCount,
        backFrameDots = back,
        bodyDots = body,
        leftDots = left,
        rightDots = right,
        accentDots = acc,
    )
}

/**
 * Curbox-inspired **80/10/10** dot & curving hairline budgets:
 * - THUMB (`<= 220`): `2,200` dots (`1,800–2,800`) + `22` curving lines (`18–30`)
 * - HALF_SCREEN (`<= 520`): `4,400` dots (`3,500–5,500`) + `38` curving lines (`30–50`)
 * - FULL_SCREEN (`> 520`): `7,600` dots (`6,000–9,500`) + `58` curving lines (`45–75`)
 */
fun resolveDotBudget(sidePx: Int): Pair<Int, Int> = when {
    sidePx <= 220 -> 2_200 to 128    // THUMB
    sidePx <= 520 -> 4_400 to 160    // HALF_SCREEN
    else -> 7_600 to 192             // FULL_SCREEN
}

fun resolveCurveLineBudget(sidePx: Int): Int = when {
    sidePx <= 220 -> 22
    sidePx <= 520 -> 38
    else -> 58
}

/**
 * Pre-allocated typed primitive buffer for live zero-allocation 120Hz rendering:
 * - ~80% sculpted Halton(2,3) dots
 * - ~10% curving hairline orbital/contour segments
 * - ~10%+ intentional breathing voids
 * - 12 slow-drifting ambient specks behind the boss
 */
class RigPrimitiveBuffer(
    val stipple: StippleEngravingData,
    val layerOf: ByteArray,
    val curveCount: Int,
    val curveX0: FloatArray,
    val curveY0: FloatArray,
    val curveCX: FloatArray,
    val curveCY: FloatArray,
    val curveX1: FloatArray,
    val curveY1: FloatArray,
    val curveIsAccent: BooleanArray,
    val ambientCount: Int,
    val ambX: FloatArray,
    val ambY: FloatArray,
    val ambSpeed: FloatArray,
    val ambRadius: FloatArray,
)

/** Builds one deterministic [RigPrimitiveBuffer] off the main thread. */
fun buildRigPrimitiveBuffer(spec: EngravingSpec, sidePx: Int): RigPrimitiveBuffer {
    val (targetDots, maskSize) = resolveDotBudget(sidePx)
    val stipple = EngravingMaskEngine.rasterizeStipple(spec, targetDots = targetDots, maskSize = maskSize)
    val layerOf = ByteArray(stipple.count)
    for (i in 0 until stipple.count) {
        val isAccent = (stipple.flags[i].toInt() and 1) != 0
        layerOf[i] = classifyStippleLayer(spec, stipple.x[i], stipple.y[i], isAccent).ordinal.toByte()
    }

    val curveTotal = resolveCurveLineBudget(sidePx)
    val cx0 = FloatArray(curveTotal)
    val cy0 = FloatArray(curveTotal)
    val ccx = FloatArray(curveTotal)
    val ccy = FloatArray(curveTotal)
    val cx1 = FloatArray(curveTotal)
    val cy1 = FloatArray(curveTotal)
    val cAcc = BooleanArray(curveTotal)
    val twoPi = (2.0 * PI).toFloat()
    val seedBase = (abs(spec.seed) % 991L).toFloat() * 0.01f
    for (i in 0 until curveTotal) {
        val t = i.toFloat() / curveTotal.toFloat()
        val ring = when {
            i % 4 == 0 -> 0.435f
            i % 3 == 0 -> 0.365f
            else -> 0.295f + (i % 5) * 0.022f
        }
        val a0 = t * twoPi + seedBase
        val span = 0.28f + (i % 3) * 0.14f
        val a1 = a0 + span
        val aMid = (a0 + a1) * 0.5f
        val ctrlR = ring + (if (i % 2 == 0) 0.038f else -0.028f)
        cx0[i] = 0.5f + cos(a0) * ring
        cy0[i] = 0.5f + sin(a0) * ring
        ccx[i] = 0.5f + cos(aMid) * ctrlR
        ccy[i] = 0.5f + sin(aMid) * ctrlR
        cx1[i] = 0.5f + cos(a1) * ring
        cy1[i] = 0.5f + sin(a1) * ring
        cAcc[i] = (i % 5 == 0) || (spec.plateFrameTier >= 2 && i % 3 == 0)
    }

    // 12 slow-drifting ambient specks behind boss (Curbox 8–15 range)
    val ambientCount = 12
    val ax = FloatArray(ambientCount)
    val ay = FloatArray(ambientCount)
    val aSpd = FloatArray(ambientCount)
    val aRad = FloatArray(ambientCount)
    for (i in 0 until ambientCount) {
        val ang = (i.toFloat() / ambientCount) * twoPi + seedBase * 2.3f
        val r = 0.34f + (i % 4) * 0.042f
        ax[i] = (0.5f + cos(ang) * r).coerceIn(0.06f, 0.94f)
        ay[i] = (0.5f + sin(ang) * r).coerceIn(0.06f, 0.94f)
        aSpd[i] = 0.16f + (i % 3) * 0.09f
        aRad[i] = 0.8f + (i % 3) * 0.45f
    }

    return RigPrimitiveBuffer(
        stipple = stipple,
        layerOf = layerOf,
        curveCount = curveTotal,
        curveX0 = cx0,
        curveY0 = cy0,
        curveCX = ccx,
        curveCY = ccy,
        curveX1 = cx1,
        curveY1 = cy1,
        curveIsAccent = cAcc,
        ambientCount = ambientCount,
        ambX = ax,
        ambY = ay,
        ambSpeed = aSpd,
        ambRadius = aRad,
    )
}

/**
 * Bakes all 5 independent GPU-ready [ImageBitmap] layers from ONE shared Halton(2,3)
 * weighted blue-noise stipple engraving pass (~90% stipple dots + ≤10% razor-thin whisper contours).
 */
private fun bakeAllStippleLayers(
    spec: EngravingSpec,
    sizePx: Int,
    isDark: Boolean,
    palette: ResolvedBossArtPalette,
    lockedSilhouette: Boolean,
    density: Density,
    layoutDirection: LayoutDirection,
): Map<BossRigLayerType, ImageBitmap> {
    val s = sizePx.coerceIn(64, 960)
    val (targetDots, maskSize) = resolveDotBudget(s)
    val stipple = EngravingMaskEngine.rasterizeStipple(spec, targetDots = targetDots, maskSize = maskSize)
    val alphaMul = if (lockedSilhouette) 0.34f else 1f
    val ink = palette.primaryInk.copy(alpha = palette.primaryInk.alpha * alphaMul)
    val sec = palette.secondaryInk.copy(alpha = palette.secondaryInk.alpha * alphaMul)
    val acc = (if (lockedSilhouette) palette.primaryInk else palette.accent).copy(alpha = alphaMul)

    // Pre-allocate 5 offscreen layer bitmaps & canvases
    val bitmaps = HashMap<BossRigLayerType, ImageBitmap>(5)
    val scopes = HashMap<BossRigLayerType, CanvasDrawScope>(5)
    val canvases = HashMap<BossRigLayerType, UiCanvas>(5)
    for (lt in BossRigLayerType.entries) {
        val bmp = ImageBitmap(s, s)
        bitmaps[lt] = bmp
        canvases[lt] = UiCanvas(bmp)
        scopes[lt] = CanvasDrawScope()
    }

    val sf = s.toFloat()
    val dotScale = (sf / 290f).coerceIn(0.45f, 2.3f)
    val whisperStroke = (sf * 0.0018f).coerceIn(0.55f, 1.05f) // Razor-thin whisper contour (<=1px scale)

    // Bucket stipple indices by layer once (O(N), zero per-frame allocations)
    val buckets = Array(5) { IntArray(0) }
    val counts = IntArray(5)
    val layerOf = IntArray(stipple.count)
    for (i in 0 until stipple.count) {
        val isAccent = (stipple.flags[i].toInt() and 1) != 0
        val li = classifyStippleLayer(spec, stipple.x[i], stipple.y[i], isAccent).ordinal
        layerOf[i] = li
        counts[li]++
    }
    for (li in 0 until 5) buckets[li] = IntArray(counts[li])
    val cursors = IntArray(5)
    for (i in 0 until stipple.count) {
        val li = layerOf[i]
        buckets[li][cursors[li]++] = i
    }

    for (lt in BossRigLayerType.entries) {
        val canvas = canvases[lt] ?: continue
        val scope = scopes[lt] ?: continue
        val indices = buckets[lt.ordinal]
        scope.draw(density, layoutDirection, canvas, Size(sf, sf)) {
            val cx = sf * 0.5f
            val cy = sf * 0.5f

            if (lt == BossRigLayerType.BACK_FRAME) {
                drawWhisperOrbitalFrame(cx, cy, sf, spec, ink, sec, acc, whisperStroke, isDark)
            }

            if (lt == BossRigLayerType.ACCENT_CORE) {
                // Soft ambient core halo behind accent stipple dots
                val coreCenter = Offset(sf * spec.coreX, sf * spec.coreY)
                val coreR = sf * spec.coreRadius.coerceIn(0.036f, 0.085f)
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to acc.copy(alpha = 0.40f),
                        0.55f to acc.copy(alpha = 0.12f),
                        1f to Color.Transparent,
                        center = coreCenter,
                        radius = coreR * 3.0f,
                    ),
                    radius = coreR * 3.0f,
                    center = coreCenter,
                )
            }

            // Paint weighted blue-noise Halton(2,3) stipple dots (~90% of visual energy!)
            for (k in indices.indices) {
                val i = indices[k]
                val flag = stipple.flags[i].toInt()
                val isAccent = (flag and 1) != 0
                val isContour = (flag and 2) != 0
                val tone = stipple.tone[i]
                val px = stipple.x[i] * sf
                val py = stipple.y[i] * sf
                val rad = (stipple.radius[i] * dotScale).coerceIn(0.55f, 3.2f)
                val color = when {
                    isAccent -> acc.copy(alpha = (0.48f + tone * 0.50f).coerceIn(0.32f, 0.96f))
                    isContour -> ink.copy(alpha = (0.46f + tone * 0.48f).coerceIn(0.34f, 0.94f))
                    else -> ink.copy(alpha = (0.20f + tone * 0.68f).coerceIn(0.18f, 0.88f))
                }
                drawCircle(color = color, radius = rad, center = Offset(px, py))
            }

            // Minimal micro-etch cross-hatching ONLY in deepest shadowed body regions
            if (lt == BossRigLayerType.BODY_ANCHOR) {
                val maxH = minOf(stipple.hatchCount, targetDots / 28)
                for (h in 0 until maxH) {
                    drawLine(
                        color = sec.copy(alpha = 0.24f),
                        start = Offset(stipple.hatchX1[h] * sf, stipple.hatchY1[h] * sf),
                        end = Offset(stipple.hatchX2[h] * sf, stipple.hatchY2[h] * sf),
                        strokeWidth = whisperStroke * 0.85f,
                        cap = StrokeCap.Round,
                    )
                }
            }

            if (lt == BossRigLayerType.ACCENT_CORE) {
                val coreCenter = Offset(sf * spec.coreX, sf * spec.coreY)
                val coreR = sf * spec.coreRadius.coerceIn(0.036f, 0.085f)
                drawCircle(
                    color = ink.copy(alpha = 0.42f),
                    radius = coreR * 1.15f,
                    center = coreCenter,
                    style = Stroke(width = whisperStroke),
                )
            }
        }
    }
    return bitmaps
}

/** Razor-thin structural whisper contours (≤10% visual weight): broken orbital arcs, dial ticks & Finale rings. */
private fun DrawScope.drawWhisperOrbitalFrame(
    cx: Float,
    cy: Float,
    w: Float,
    spec: EngravingSpec,
    ink: Color,
    sec: Color,
    acc: Color,
    whisper: Float,
    isDark: Boolean,
) {
    val outerR = w * 0.435f
    val innerR = w * 0.370f
    val center = Offset(cx, cy)
    val arcBounds = Rect(center.x - outerR, center.y - outerR, center.x + outerR, center.y + outerR)
    val segments = if (spec.isFocusArtwork) 4 else (4 + spec.plateFrameTier)
    val sweepGap = 16f
    val segSweep = (360f / segments) - sweepGap
    val arcColor = if (spec.plateFrameTier >= 2) acc.copy(alpha = 0.38f) else sec.copy(alpha = 0.22f)
    for (i in 0 until segments) {
        drawArc(
            color = arcColor,
            startAngle = i * (360f / segments) + sweepGap * 0.5f,
            sweepAngle = segSweep,
            useCenter = false,
            topLeft = arcBounds.topLeft,
            size = arcBounds.size,
            style = Stroke(width = whisper, cap = StrokeCap.Round),
        )
    }

    // Single whisper astrolabe inner ring
    drawCircle(
        color = ink.copy(alpha = if (isDark) 0.13f else 0.14f),
        radius = innerR,
        center = center,
        style = Stroke(width = whisper * 0.85f),
    )

    // Finale extra engraved borders (Quarter = 2, Year W52 = 3)
    if (spec.plateFrameTier >= 2) {
        drawCircle(
            color = acc.copy(alpha = 0.28f),
            radius = w * 0.402f,
            center = center,
            style = Stroke(width = whisper * 0.9f),
        )
    }
    if (spec.plateFrameTier >= 3) {
        drawCircle(
            color = acc.copy(alpha = 0.42f),
            radius = w * 0.460f,
            center = center,
            style = Stroke(width = whisper),
        )
    }

    // Crisp calibration dial ticks (hairlines + dot caps)
    val tickCount = (if (spec.isFocusArtwork) 12 else maxOf(12, spec.dialTicks)).coerceIn(12, 52)
    for (i in 0 until tickCount) {
        val a = (i.toFloat() / tickCount.toFloat()) * (2f * PI.toFloat()) - (PI.toFloat() / 2f)
        val major = i % (tickCount / 4).coerceAtLeast(1) == 0
        val r0 = outerR - (if (major) w * 0.026f else w * 0.010f)
        val r1 = outerR + (if (major) w * 0.014f else w * 0.006f)
        drawLine(
            color = if (major) acc.copy(alpha = 0.48f) else ink.copy(alpha = 0.20f),
            start = Offset(cx + cos(a) * r0, cy + sin(a) * r0),
            end = Offset(cx + cos(a) * r1, cy + sin(a) * r1),
            strokeWidth = if (major) whisper * 1.15f else whisper * 0.75f,
            cap = StrokeCap.Round,
        )
    }
}

/** Simple thread-safe LRU cache holding baked multi-layer rig bitmaps & live primitive buffers. */
object BossRigLayerCache {
    private const val MAX_LAYER_SETS = 12
    private const val MAX_PRIMITIVE_SETS = 16
    private val map = LinkedHashMap<String, Map<BossRigLayerType, ImageBitmap>>(MAX_LAYER_SETS + 2, 0.75f, true)
    private val primitiveMap = LinkedHashMap<String, RigPrimitiveBuffer>(MAX_PRIMITIVE_SETS + 2, 0.75f, true)
    private val lock = Any()

    fun get(key: String): Map<BossRigLayerType, ImageBitmap>? = synchronized(lock) { map[key] }

    fun put(key: String, layers: Map<BossRigLayerType, ImageBitmap>) = synchronized(lock) {
        map[key] = layers
        while (map.size > MAX_LAYER_SETS) {
            val eldest = map.entries.iterator().next().key
            map.remove(eldest)
        }
    }

    fun getPrimitives(key: String): RigPrimitiveBuffer? = synchronized(lock) { primitiveMap[key] }

    fun putPrimitives(key: String, buf: RigPrimitiveBuffer) = synchronized(lock) {
        primitiveMap[key] = buf
        while (primitiveMap.size > MAX_PRIMITIVE_SETS) {
            val eldest = primitiveMap.entries.iterator().next().key
            primitiveMap.remove(eldest)
        }
    }

    fun clearAll() = synchronized(lock) {
        map.clear()
        primitiveMap.clear()
    }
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
    colorMode: BossArtColorMode? = null,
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
    val effectiveColorMode = colorMode ?: tuning.bossArtColorMode
    val palette = remember(spec, isDark, effectiveColorMode, accentColor) {
        resolveBossArtPalette(spec, isDark, effectiveColorMode, accentColor)
    }
    val effectiveAccent = palette.accent
    val profile = remember(spec) { BossRigMath.resolveProfile(spec) }

    val effectiveAnimate = artAnimationsEnabled && !reduceMotion && !lockedSilhouette
    var clockSec by remember { mutableFloatStateOf(0f) }
    var actionProgress by remember { mutableFloatStateOf(1f) }
    var tapNormX by remember { mutableFloatStateOf(0.5f) }
    var tapNormY by remember { mutableFloatStateOf(0.5f) }
    var localTrigger by remember { mutableLongStateOf(0L) }
    var rigCenterRoot by remember { mutableStateOf(Offset.Zero) }
    val reusableCurvePath = remember { Path() }

    // Trigger hit reaction when external Poke/Strike/Focus action increments actionTriggerKey
    LaunchedEffect(actionTriggerKey) {
        if (actionTriggerKey > 0L && !reduceMotion) {
            tapNormX = 0.5f
            tapNormY = 0.48f
            actionProgress = 0f
            localTrigger = actionTriggerKey
            burstController.fire(
                rootPosition = rigCenterRoot,
                color = effectiveAccent,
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
                        // ~750ms damped spring-back window (inside 600–900ms Curbox spec)
                        actionProgress = (actionProgress + dt * 1.33f).coerceAtMost(1f)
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
            .pointerInput(onTapRig, reduceMotion, accentColor) {
                detectTapGestures { offset ->
                    val w = size.width.coerceAtLeast(1).toFloat()
                    val h = size.height.coerceAtLeast(1).toFloat()
                    tapNormX = (offset.x / w).coerceIn(0.05f, 0.95f)
                    tapNormY = (offset.y / h).coerceIn(0.05f, 0.95f)
                    HabitatHaptics.tick(haptics, strong = true, reduceMotion = reduceMotion)
                    if (!reduceMotion) {
                        actionProgress = 0f
                        localTrigger++
                        val p = rigCenterRoot
                        burstController.fire(
                            rootPosition = Offset(p.x + (offset.x - w * 0.5f), p.y + (offset.y - h * 0.5f)),
                            color = effectiveAccent,
                            kind = BurstKind.BOSS_IMPACT,
                            mode = tuning.particleBurstMode,
                            kinematics = burstKinematicsFor(tuning.paletteStyleMode),
                            reduceMotion = reduceMotion,
                        )
                    }
                    onTapRig?.invoke()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val rawSidePx = with(density) { minOf(maxWidth, maxHeight).toPx() }.toInt().coerceIn(96, 960)
        val bucketKey = remember(spec.assetKey, rawSidePx <= 220, rawSidePx <= 520) {
            val tier = when {
                rawSidePx <= 220 -> "T"
                rawSidePx <= 520 -> "H"
                else -> "F"
            }
            "PRIM_${spec.assetKey}_$tier"
        }
        var primBuffer by remember(bucketKey) { mutableStateOf(BossRigLayerCache.getPrimitives(bucketKey)) }

        LaunchedEffect(bucketKey) {
            val cached = BossRigLayerCache.getPrimitives(bucketKey)
            if (cached != null) {
                primBuffer = cached
                return@LaunchedEffect
            }
            val built = withContext(Dispatchers.Default) {
                buildRigPrimitiveBuffer(spec = spec, sidePx = rawSidePx)
            }
            BossRigLayerCache.putPrimitives(bucketKey, built)
            primBuffer = built
        }

        val alphaMul = if (lockedSilhouette) 0.34f else 1f
        val inkBase = palette.primaryInk.copy(alpha = palette.primaryInk.alpha * alphaMul)
        val secBase = palette.secondaryInk.copy(alpha = palette.secondaryInk.alpha * alphaMul)
        val accBase = (if (lockedSilhouette) palette.primaryInk else palette.accent).copy(alpha = alphaMul)

        // Strict 1:1 square container guarantees ZERO aspect distortion across collapse transitions!
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxSize(),
        ) {
            val buffer = primBuffer
            if (buffer != null) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val breath = BossRigMath.evaluateBreathingScale(
                                timeSec = clockSec,
                                amplitude = idleAmplitude,
                                reduceMotion = reduceMotion || !artAnimationsEnabled,
                            )
                            val act = BossRigMath.evaluateActionState(
                                progress = actionProgress,
                                intensity = hitReactionIntensity,
                                reduceMotion = reduceMotion,
                            )
                            translationX = act.recoilX * size.width * 0.45f
                            translationY = act.recoilY * size.height * 0.45f
                            scaleX = breath * act.scalePulse
                            scaleY = breath * act.scalePulse
                        },
                ) {
                    val side = min(size.width, size.height)
                    val ox = (size.width - side) * 0.5f
                    val oy = (size.height - side) * 0.5f
                    val dotScale = (side / 270f).coerceIn(0.65f, 2.3f)
                    val whisperStroke = (side * 0.0022f).coerceIn(0.75f, 1.45f)
                    val pokeActive = !reduceMotion && actionProgress < 0.995f
                    val act = BossRigMath.evaluateActionState(actionProgress, hitReactionIntensity, reduceMotion)
                    val bodyPose = BossRigMath.evaluateIdlePose(
                        archetype = spec.archetype,
                        layer = BossRigLayerType.BODY_ANCHOR,
                        timeSec = clockSec,
                        amplitude = idleAmplitude,
                        reduceMotion = reduceMotion || !artAnimationsEnabled,
                        profile = profile,
                    )

                    // 1. Slow-drifting ambient specks behind boss (8–15 range; GPU-only)
                    if (!lockedSilhouette) {
                        for (i in 0 until buffer.ambientCount) {
                            val phase = clockSec * buffer.ambSpeed[i] + i * 1.7f
                            val driftX = if (effectiveAnimate) sin(phase) * 0.018f else 0f
                            val driftY = if (effectiveAnimate) cos(phase * 0.85f) * 0.018f else 0f
                            val ax = ox + (buffer.ambX[i] + driftX) * side
                            val ay = oy + (buffer.ambY[i] + driftY) * side
                            drawCircle(
                                color = if (i % 3 == 0) accBase.copy(alpha = 0.28f) else inkBase.copy(alpha = 0.16f),
                                radius = (buffer.ambRadius[i] * dotScale).coerceIn(0.7f, 2.6f),
                                center = Offset(ax, ay),
                            )
                        }
                    }

                    // 2. Soft recessed core halo
                    val coreCenter = Offset(ox + spec.coreX * side, oy + spec.coreY * side)
                    val coreR = side * spec.coreRadius.coerceIn(0.036f, 0.085f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to accBase.copy(alpha = 0.34f),
                            0.55f to accBase.copy(alpha = 0.10f),
                            1f to Color.Transparent,
                            center = coreCenter,
                            radius = coreR * 2.8f,
                        ),
                        radius = coreR * 2.8f,
                        center = coreCenter,
                    )

                    // 3. ~10% curving hairline orbital/contour segments (bowing away on poke!)
                    val slowRot = if (effectiveAnimate) (clockSec * 0.08f * idleAmplitude) else 0f
                    val cosR = cos(slowRot)
                    val sinR = sin(slowRot)
                    for (i in 0 until buffer.curveCount) {
                        val x0n = 0.5f + (buffer.curveX0[i] - 0.5f) * cosR - (buffer.curveY0[i] - 0.5f) * sinR
                        val y0n = 0.5f + (buffer.curveX0[i] - 0.5f) * sinR + (buffer.curveY0[i] - 0.5f) * cosR
                        val cxn = 0.5f + (buffer.curveCX[i] - 0.5f) * cosR - (buffer.curveCY[i] - 0.5f) * sinR
                        val cyn = 0.5f + (buffer.curveCX[i] - 0.5f) * sinR + (buffer.curveCY[i] - 0.5f) * cosR
                        val x1n = 0.5f + (buffer.curveX1[i] - 0.5f) * cosR - (buffer.curveY1[i] - 0.5f) * sinR
                        val y1n = 0.5f + (buffer.curveX1[i] - 0.5f) * sinR + (buffer.curveY1[i] - 0.5f) * cosR
                        var bdx = 0f
                        var bdy = 0f
                        if (pokeActive) {
                            val d = BossRigMath.evaluatePokeDisplacement(
                                cxn, cyn, tapNormX, tapNormY, actionProgress, hitReactionIntensity * 1.15f, influenceRadius = 0.34f,
                            )
                            bdx = d.first
                            bdy = d.second
                        }
                        reusableCurvePath.reset()
                        reusableCurvePath.moveTo(ox + x0n * side, oy + y0n * side)
                        reusableCurvePath.quadraticTo(
                            ox + (cxn + bdx) * side,
                            oy + (cyn + bdy) * side,
                            ox + x1n * side,
                            oy + y1n * side,
                        )
                        drawPath(
                            path = reusableCurvePath,
                            color = if (buffer.curveIsAccent[i]) accBase.copy(alpha = 0.38f) else secBase.copy(alpha = 0.24f),
                            style = Stroke(width = whisperStroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }

                    // 4. ~80% sculpted blue-noise dots with live spring-displacement radial dispersion on poke
                    val sData = buffer.stipple
                    val bodyTx = bodyPose.txNorm
                    val bodyTy = bodyPose.tyNorm
                    for (i in 0 until sData.count) {
                        val baseXn = sData.x[i] + bodyTx * 0.55f
                        val baseYn = sData.y[i] + bodyTy * 0.55f
                        var px = baseXn
                        var py = baseYn
                        if (pokeActive) {
                            val disp = BossRigMath.evaluatePokeDisplacement(
                                baseXn, baseYn, tapNormX, tapNormY, actionProgress, hitReactionIntensity,
                            )
                            px += disp.first
                            py += disp.second
                        }
                        val flag = sData.flags[i].toInt()
                        val isAccent = (flag and 1) != 0
                        val isContour = (flag and 2) != 0
                        val tone = sData.tone[i]
                        val rad = (sData.radius[i] * dotScale).coerceIn(0.65f, 3.4f)
                        val color = when {
                            isAccent -> accBase.copy(alpha = (0.52f + tone * 0.46f).coerceIn(0.36f, 0.96f))
                            isContour -> inkBase.copy(alpha = (0.50f + tone * 0.44f).coerceIn(0.36f, 0.94f))
                            else -> inkBase.copy(alpha = (0.24f + tone * 0.64f).coerceIn(0.20f, 0.88f))
                        }
                        drawCircle(color = color, radius = rad, center = Offset(ox + px * side, oy + py * side))
                    }

                    // 5. Dotted shockwave ripple ring & rim flash at exact poke origin
                    if (pokeActive) {
                        val originX = ox + tapNormX * side
                        val originY = oy + tapNormY * side
                        if (act.shockwaveProgress < 0.99f) {
                            val r = (side * 0.42f * act.shockwaveProgress).coerceAtLeast(4f)
                            val dotCount = 28
                            val dotR = (2.dp.toPx() * (1f - act.shockwaveProgress * 0.45f)).coerceAtLeast(1f)
                            val a = (1f - act.shockwaveProgress) * 0.68f
                            for (i in 0 until dotCount) {
                                val theta = (i.toFloat() / dotCount) * (2f * PI.toFloat())
                                drawCircle(
                                    color = effectiveAccent.copy(alpha = a),
                                    radius = dotR,
                                    center = Offset(originX + cos(theta) * r, originY + sin(theta) * r),
                                )
                            }
                        }
                        if (act.rimFlashAlpha > 0.01f) {
                            drawCircle(
                                color = effectiveAccent.copy(alpha = act.rimFlashAlpha),
                                radius = side * 0.40f,
                                center = Offset(ox + side * 0.5f, oy + side * 0.5f),
                                style = Stroke(
                                    width = 1.6.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f), 0f),
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

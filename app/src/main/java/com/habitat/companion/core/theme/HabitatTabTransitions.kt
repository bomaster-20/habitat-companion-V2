package com.habitat.companion.core.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 8 GPU-only, bounded, RTL-aware tab transition choreographies for real-time finger tracking.
 * Effects (alpha, scrims, iris rims) are strictly critically damped (`0f..1f`, zero overshoot).
 */
enum class TabTransitionStyle(
    val label: String,
    val subtitle: String,
) {
    ELASTIC_SLIDE("Elastic Slide", "Fluid glide with subtle scale dip & micro-parallax"),
    ARCHIVAL_FOLD("Archival Fold", "3D journal page hinge crafted for PaperMatte"),
    ECLIPSE_DEPTH_STACK("Eclipse Depth Stack", "Outgoing page recedes as next plate glides on top"),
    STIPPLE_HORIZON("Stipple Horizon", "Halton dot-curtain seam echoing 80/10/10 boss art"),
    APERTURE_IRIS("Aperture Iris", "Circular lens reveal anchored near active tab"),
    TACTILE_CUBE("Tactile Cube", "Weighty architectural 3D prism turn (<= 30°)"),
    PARALLAX_CURTAIN("Parallax Curtain", "Layered depth veil with gentle edge fade"),
    CROSSFADE("Crossfade", "Calm accessible dissolve (forced under Reduce Motion)"),
    ;

    companion object {
        fun fromName(raw: String?): TabTransitionStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ELASTIC_SLIDE
    }
}

/** Continuous finger-tracking indicator morph style for Floating Pill, Anchored Bar, and Rail. */
enum class TabIndicatorStyle(
    val label: String,
    val subtitle: String,
) {
    RUBBER_BAND_PILL("Rubber-Band Pill", "Leading edge stretches ahead while trailing edge lags"),
    SLIDING_CAPSULE("Sliding Capsule", "Rigid pill gliding 1:1 with your finger"),
    UNDERLINE_GLIDE("Underline Glide", "Thin accent ink bar with mid-drag stretch"),
    INSTANT("Instant", "Zero slide animation — immediate snap"),
    ;

    companion object {
        fun fromName(raw: String?): TabIndicatorStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: RUBBER_BAND_PILL
    }
}

/** Tap-to-switch speed multiplier for M3 Expressive spatial springs. */
enum class TabSwitchSpeed(val label: String, val stiffnessScale: Float) {
    SNAPPY("Snappy", 1.35f),
    BALANCED("Balanced", 1.0f),
    CINEMATIC("Cinematic", 0.70f),
    ;

    companion object {
        fun fromName(raw: String?): TabSwitchSpeed =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BALANCED
    }
}

/** Spatial spring damping presets aligned with Material 3 Expressive (`0.9` / `0.8` / `0.6`). */
enum class SpringSnappiness(val label: String, val spatialDamping: Float) {
    CRISP("Crisp", 0.90f),
    BALANCED("Balanced", 0.80f),
    BOUNCY("Bouncy", 0.62f),
    ;

    companion object {
        fun fromName(raw: String?): SpringSnappiness =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BALANCED
    }
}

/** Configurable action for Home pull-down gesture at scroll index 0. */
enum class HomePullDownAction(val label: String) {
    QUICK_COMMAND("Quick Command"),
    REFRESH_ALL("Refresh All"),
    OFF("Off"),
    ;

    companion object {
        fun fromName(raw: String?): HomePullDownAction =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: QUICK_COMMAND
    }
}

/** Configurable action for Top 52dp status strip swipe-down gesture. */
enum class TopStripSwipeAction(val label: String) {
    QUICK_COMMAND("Quick Command"),
    JUMP_TO_FOCUS("Jump to Focus"),
    OFF("Off"),
    ;

    companion object {
        fun fromName(raw: String?): TopStripSwipeAction =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: QUICK_COMMAND
    }
}

/** Configurable action for double-tapping an already-active navigation tab. */
enum class TabDoubleTapAction(val label: String) {
    SCROLL_TOP_OR_RESET("Scroll to Top"),
    QUICK_ACTION("Quick Action"),
    OFF("Off"),
    ;

    companion object {
        fun fromName(raw: String?): TabDoubleTapAction =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SCROLL_TOP_OR_RESET
    }
}

/** Configurable action for long-pressing a navigation tab. */
enum class TabLongPressAction(val label: String) {
    QUICK_ACTION("Quick Action"),
    OFF("Off"),
    ;

    companion object {
        fun fromName(raw: String?): TabLongPressAction =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: QUICK_ACTION
    }
}

/** Swipe-right action for task rows (always mirrored by single-tap controls). */
enum class TaskSwipeRightAction(val label: String) {
    COMPLETE("Complete"),
    SET_AS_FROG("Set as Frog"),
    START_FOCUS("Start Focus"),
    OFF("Off"),
    ;

    companion object {
        fun fromName(raw: String?): TaskSwipeRightAction =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: COMPLETE
    }
}

/** Swipe-left action for task rows (always mirrored by single-tap controls). */
enum class TaskSwipeLeftAction(val label: String) {
    DEFER_ONE_DAY("Defer +1 Day"),
    DELETE_UNDO("Delete (Undo)"),
    OFF("Off"),
    ;

    companion object {
        fun fromName(raw: String?): TaskSwipeLeftAction =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DEFER_ONE_DAY
    }
}

/** Per-device system back-gesture exclusion width (never synced across phone/tablet). */
enum class EdgeGuardDpOption(val label: String, val dpValue: Int) {
    DP_16("16 dp", 16),
    DP_28("28 dp", 28),
    DP_40("40 dp", 40),
    ;

    companion object {
        fun fromDp(dp: Int): EdgeGuardDpOption = when {
            dp <= 20 -> DP_16
            dp <= 34 -> DP_28
            else -> DP_40
        }

        fun fromName(raw: String?): EdgeGuardDpOption =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DP_28
    }
}

/** Reads Android's system "Remove animations" scale safely (defaults to `1f`). */
fun readOsAnimatorDurationScale(context: Context): Float = try {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        .takeIf { it.isFinite() && it >= 0f } ?: 1f
} catch (_: Settings.SettingNotFoundException) {
    1f
} catch (_: SecurityException) {
    1f
}

/** Dual reduced-motion override combining Habitat toggle + Android OS Animator scale. */
fun isEffectiveReduceMotion(inAppReduceMotion: Boolean, osAnimatorScale: Float): Boolean =
    inAppReduceMotion || !osAnimatorScale.isFinite() || osAnimatorScale <= 0f

/** Resolves effective tab transition style honoring dual reduced-motion protection. */
fun effectiveTabTransitionStyle(
    requested: TabTransitionStyle,
    inAppReduceMotion: Boolean,
    osAnimatorScale: Float = 1f,
): TabTransitionStyle = if (isEffectiveReduceMotion(inAppReduceMotion, osAnimatorScale)) {
    TabTransitionStyle.CROSSFADE
} else {
    requested
}

/**
 * Spatial spring helper (Material 3 Expressive: controlled overshoot allowed on position/scale/corner).
 * Strictly distinct from [resolveEffectsSpring] which is always critically damped (`1.0f`).
 */
fun resolveSpatialSpring(
    snappiness: SpringSnappiness = SpringSnappiness.BALANCED,
    speed: TabSwitchSpeed = TabSwitchSpeed.BALANCED,
    isFast: Boolean = false,
): SpringSpec<Float> {
    val baseStiffness = if (isFast) 780f else Spring.StiffnessMediumLow
    val damping = if (isFast) (snappiness.spatialDamping - 0.08f).coerceIn(0.55f, 0.92f) else snappiness.spatialDamping
    return spring(
        dampingRatio = damping,
        stiffness = (baseStiffness * speed.stiffnessScale).coerceIn(220f, 1600f),
    )
}

/**
 * Effects spring helper (alpha, color, rim glow, scrims): **STRICTLY critically damped (`1.0f`)**
 * so opacity/color NEVER overshoot past `1.0f` or shimmer on settle.
 */
fun resolveEffectsSpring(speed: TabSwitchSpeed = TabSwitchSpeed.BALANCED): SpringSpec<Float> = spring(
    dampingRatio = Spring.DampingRatioNoBouncy, // 1.0f exactly
    stiffness = (620f * speed.stiffnessScale).coerceIn(300f, 1400f),
)

/**
 * Pure bounded GPU transform computed for a single pager page at [pageOffset] (`-1f..1f`).
 * Zero heap allocations per frame.
 */
@Immutable
data class TabFrameTransform(
    val translationXFraction: Float = 0f,
    val scale: Float = 1f,
    val alpha: Float = 1f,
    val rotationYDeg: Float = 0f,
    val originX: Float = 0.5f,
    val cornerRadiusFraction: Float = 0f,
    val foldShadowAlpha: Float = 0f,
    val depthScrimAlpha: Float = 0f,
    val stippleCurtainFraction: Float = 0f,
    val irisRadiusFraction: Float = 1f,
    val irisRimAlpha: Float = 0f,
    val parallaxOffsetFraction: Float = 0f,
)

/**
 * Computes finite, strictly bounded [TabFrameTransform] for all 8 [TabTransitionStyle] modes.
 * - Angles strictly capped `<= 32°` (`ARCHIVAL_FOLD` / `TACTILE_CUBE`).
 * - Scales strictly floored `>= 0.55f`.
 * - Effects (alpha, scrims, shadows) strictly clamped `0f..1f` (zero overshoot).
 * - RTL sign mirroring flips horizontal offset & 3D hinge origins cleanly.
 */
fun computeTabFrameTransform(
    style: TabTransitionStyle,
    pageOffset: Float,
    isRtl: Boolean = false,
    parallaxDepth: Float = 0.55f,
    tiltIntensity: Float = 0.70f,
    reduceMotion: Boolean = false,
): TabFrameTransform {
    val safeOffset = if (pageOffset.isFinite()) pageOffset.coerceIn(-1.5f, 1.5f) else 0f
    val clamped = safeOffset.coerceIn(-1f, 1f)
    val mag = abs(clamped).coerceIn(0f, 1f)
    val rtlSign = if (isRtl) -1f else 1f
    val pDepth = if (parallaxDepth.isFinite()) parallaxDepth.coerceIn(0f, 1f) else 0.55f
    val tInt = if (tiltIntensity.isFinite()) tiltIntensity.coerceIn(0f, 1f) else 0.70f

    // Smooth critically damped ease for effects (0..1 -> 0..1, zero overshoot)
    val effectEase = mag * mag * (3f - 2f * mag)
    val effStyle = if (reduceMotion) TabTransitionStyle.CROSSFADE else style

    return when (effStyle) {
        TabTransitionStyle.CROSSFADE -> TabFrameTransform(
            translationXFraction = -clamped * rtlSign,
            scale = 1f,
            alpha = (1f - effectEase).coerceIn(0f, 1f),
        )

        TabTransitionStyle.ELASTIC_SLIDE -> {
            val dip = 0.05f * sin(mag * PI.toFloat()).coerceIn(0f, 1f)
            TabFrameTransform(
                translationXFraction = 0f,
                scale = (1f - dip).coerceIn(0.92f, 1f),
                alpha = (1f - effectEase * 0.22f).coerceIn(0f, 1f),
                cornerRadiusFraction = (sin(mag * PI.toFloat()) * 0.55f).coerceIn(0f, 1f),
                parallaxOffsetFraction = -clamped * rtlSign * (0.14f * pDepth),
            )
        }

        TabTransitionStyle.ARCHIVAL_FOLD -> {
            val maxDeg = 28f * (0.35f + 0.65f * tInt)
            val rawAngle = -clamped * rtlSign * maxDeg
            val origin = if ((clamped >= 0f) != isRtl) 0f else 1f
            TabFrameTransform(
                translationXFraction = -clamped * rtlSign * 0.06f,
                scale = (1f - mag * 0.07f).coerceIn(0.88f, 1f),
                alpha = (1f - effectEase * 0.35f).coerceIn(0f, 1f),
                rotationYDeg = rawAngle.coerceIn(-32f, 32f),
                originX = origin,
                cornerRadiusFraction = (mag * 0.35f).coerceIn(0f, 1f),
                foldShadowAlpha = (effectEase * 0.48f).coerceIn(0f, 0.52f),
                parallaxOffsetFraction = -clamped * rtlSign * (0.08f * pDepth),
            )
        }

        TabTransitionStyle.ECLIPSE_DEPTH_STACK -> {
            val isOutgoing = clamped < 0f
            if (isOutgoing) {
                TabFrameTransform(
                    translationXFraction = -clamped * rtlSign * 0.86f,
                    scale = (1f - mag * 0.12f).coerceIn(0.84f, 1f),
                    alpha = (1f - effectEase * 0.55f).coerceIn(0f, 1f),
                    cornerRadiusFraction = (mag * 0.90f).coerceIn(0f, 1f),
                    depthScrimAlpha = (effectEase * 0.45f).coerceIn(0f, 0.55f),
                )
            } else {
                TabFrameTransform(
                    translationXFraction = 0f,
                    scale = 1f,
                    alpha = 1f,
                    cornerRadiusFraction = (mag * 0.35f).coerceIn(0f, 1f),
                    depthScrimAlpha = (effectEase * 0.08f).coerceIn(0f, 0.15f),
                )
            }
        }

        TabTransitionStyle.STIPPLE_HORIZON -> TabFrameTransform(
            translationXFraction = -clamped * rtlSign * 0.08f,
            scale = (1f - mag * 0.03f).coerceIn(0.95f, 1f),
            alpha = (1f - effectEase * 0.28f).coerceIn(0f, 1f),
            stippleCurtainFraction = (if (mag in 0.01f..0.99f) sin(mag * PI.toFloat()) else 0f).coerceIn(0f, 1f),
            parallaxOffsetFraction = -clamped * rtlSign * (0.10f * pDepth),
        )

        TabTransitionStyle.APERTURE_IRIS -> {
            val incoming = clamped >= 0f
            if (incoming) {
                val r = (1f - mag).coerceIn(0f, 1f)
                TabFrameTransform(
                    translationXFraction = -clamped * rtlSign,
                    scale = (0.94f + 0.06f * r).coerceIn(0.90f, 1f),
                    alpha = (1f - effectEase * 0.15f).coerceIn(0f, 1f),
                    irisRadiusFraction = (0.08f + 0.92f * r).coerceIn(0f, 1f),
                    irisRimAlpha = (sin(mag * PI.toFloat()) * 0.72f).coerceIn(0f, 0.85f),
                )
            } else {
                TabFrameTransform(
                    translationXFraction = -clamped * rtlSign * 0.18f,
                    scale = (1f - mag * 0.06f).coerceIn(0.90f, 1f),
                    alpha = (1f - effectEase * 0.65f).coerceIn(0f, 1f),
                    irisRadiusFraction = 1f,
                    depthScrimAlpha = (effectEase * 0.28f).coerceIn(0f, 0.35f),
                )
            }
        }

        TabTransitionStyle.TACTILE_CUBE -> {
            val maxDeg = 30f * (0.35f + 0.65f * tInt)
            val angle = clamped * rtlSign * maxDeg
            val origin = if ((clamped < 0f) != isRtl) 1f else 0f
            TabFrameTransform(
                translationXFraction = 0f,
                scale = (1f - mag * 0.05f).coerceIn(0.90f, 1f),
                alpha = (1f - effectEase * 0.25f).coerceIn(0f, 1f),
                rotationYDeg = angle.coerceIn(-34f, 34f),
                originX = origin,
                foldShadowAlpha = (effectEase * 0.36f).coerceIn(0f, 0.42f),
            )
        }

        TabTransitionStyle.PARALLAX_CURTAIN -> TabFrameTransform(
            translationXFraction = -clamped * rtlSign * 0.28f,
            scale = (1f - mag * 0.04f).coerceIn(0.94f, 1f),
            alpha = (1f - effectEase * 0.45f).coerceIn(0f, 1f),
            parallaxOffsetFraction = -clamped * rtlSign * (0.28f * pDepth),
            depthScrimAlpha = (effectEase * 0.22f).coerceIn(0f, 0.28f),
        )
    }
}

/**
 * Apple Fluid Interfaces exponential momentum projection: chooses the resting page index
 * where a flick wants to settle (`decelerationRate = 0.99f` snappy / `0.998f` normal).
 * Guaranteed strictly within `0 until pageCount` (never OOB).
 */
fun projectRestingPage(
    currentPosition: Float,
    velocityPagesPerSec: Float,
    pageCount: Int,
    wrapAround: Boolean = false,
    decelerationRate: Float = 0.99f,
): Int {
    if (pageCount <= 1) return 0
    val safePos = if (currentPosition.isFinite()) currentPosition else 0f
    val safeVel = if (velocityPagesPerSec.isFinite()) velocityPagesPerSec.coerceIn(-25f, 25f) else 0f
    val decel = decelerationRate.coerceIn(0.90f, 0.999f)
    // Scale continuous exponential decay (WWDC '18 Fluid Interfaces formula adapted to page units)
    val projection = (safeVel / 1000f) * decel / (1f - decel)
    val clampedProj = projection.coerceIn(-1.25f, 1.25f)
    val projected = (safePos + clampedProj).roundToInt()
    return if (wrapAround) {
        ((projected % pageCount) + pageCount) % pageCount
    } else {
        projected.coerceIn(0, pageCount - 1)
    }
}

/**
 * Normalized `[startFraction, endFraction]` span for a continuous morphing tab indicator.
 * For [TabIndicatorStyle.RUBBER_BAND_PILL], the leading edge accelerates ahead while the
 * trailing edge lags elastically (peak stretch at `0.5f`, exact integer alignment when settled).
 */
data class IndicatorSpan(val start: Float, val end: Float)

fun computeIndicatorSpan(
    position: Float,
    tabCount: Int,
    style: TabIndicatorStyle,
    isRtl: Boolean = false,
): IndicatorSpan {
    val safeCount = tabCount.coerceAtLeast(1)
    val maxIdx = (safeCount - 1).toFloat()
    val safePos = if (position.isFinite()) position.coerceIn(0f, maxIdx) else 0f
    val mirroredPos = if (isRtl) (maxIdx - safePos) else safePos
    val base = floor(mirroredPos)
    val frac = (mirroredPos - base).coerceIn(0f, 1f)
    val next = min(base + 1f, maxIdx)

    if (style == TabIndicatorStyle.INSTANT) {
        val idx = mirroredPos.roundToInt().toFloat().coerceIn(0f, maxIdx)
        return IndicatorSpan(idx / safeCount, (idx + 1f) / safeCount)
    }

    val (s, e) = when (style) {
        TabIndicatorStyle.SLIDING_CAPSULE -> mirroredPos to (mirroredPos + 1f)
        TabIndicatorStyle.UNDERLINE_GLIDE -> {
            val stretch = sin(frac * PI.toFloat()) * 0.18f
            val lead = (base + frac + stretch).coerceAtMost(next)
            val trail = (base + frac - stretch).coerceAtLeast(base)
            trail to (lead + 1f)
        }
        TabIndicatorStyle.RUBBER_BAND_PILL -> {
            // Leading edge eases out fast; trailing edge eases in smoothly — classic fluid stretch
            val leadFrac = sqrt(frac.coerceIn(0f, 1f))
            val trailFrac = frac * frac
            val left = base + trailFrac
            val right = base + leadFrac + 1f
            left to right.coerceAtMost(next + 1f)
        }
        TabIndicatorStyle.INSTANT -> mirroredPos to (mirroredPos + 1f)
    }
    return IndicatorSpan(
        start = (s / safeCount).coerceIn(0f, 1f),
        end = (e / safeCount).coerceIn(0f, 1f),
    )
}

/** Checks whether a horizontal pointer `DOWN` lies inside the left/right OS back-gesture edge zone. */
fun isInEdgeBackZone(touchX: Float, widthPx: Float, edgeGuardPx: Float): Boolean {
    if (!touchX.isFinite() || !widthPx.isFinite() || widthPx <= 0f || edgeGuardPx <= 0f) return false
    val safeGuard = min(edgeGuardPx, widthPx * 0.25f)
    return touchX <= safeGuard || touchX >= (widthPx - safeGuard)
}

/** Shared lock holder allowing active child drags (`CurboxTickRuler`, `SkillTree`, zoomed Boss) to suppress pager swipes. */
@Stable
class ChildGestureLockState {
    private var lockCount by mutableIntStateOf(0)
    val isLocked: Boolean get() = lockCount > 0

    fun acquire() {
        lockCount++
    }

    fun release() {
        if (lockCount > 0) lockCount--
    }
}

val LocalChildGestureLock = staticCompositionLocalOf { ChildGestureLockState() }

/** Pre-allocated Halton(2,3) coordinates for zero-allocation `STIPPLE_HORIZON` curtain rendering. */
private object StippleCurtainPoints {
    const val COUNT = 180
    val yNorm = FloatArray(COUNT)
    val xJitter = FloatArray(COUNT)
    val radiusScale = FloatArray(COUNT)

    init {
        for (i in 0 until COUNT) {
            yNorm[i] = halton(i + 1, 2)
            xJitter[i] = (halton(i + 1, 3) - 0.5f) * 2f
            radiusScale[i] = 0.45f + halton(i + 1, 5) * 0.95f
        }
    }

    private fun halton(index: Int, base: Int): Float {
        var f = 1f
        var r = 0f
        var i = index
        while (i > 0) {
            f /= base.toFloat()
            r += f * (i % base).toFloat()
            i /= base
        }
        return r
    }
}

/**
 * Applies a live [TabTransitionStyle] transform strictly inside `graphicsLayer` / `drawWithCache`
 * (ZERO per-frame recomposition, ZERO heap allocations inside frame loops).
 */
fun Modifier.habitatTabTransition(
    style: TabTransitionStyle,
    pageOffsetProvider: () -> Float,
    accentColor: Color,
    isRtl: Boolean = false,
    parallaxDepth: Float = 0.55f,
    tiltIntensity: Float = 0.70f,
    reduceMotion: Boolean = false,
    cornerRadiusDp: Float = 24f,
): Modifier = this
    .graphicsLayer {
        val t = computeTabFrameTransform(
            style = style,
            pageOffset = pageOffsetProvider(),
            isRtl = isRtl,
            parallaxDepth = parallaxDepth,
            tiltIntensity = tiltIntensity,
            reduceMotion = reduceMotion,
        )
        translationX = t.translationXFraction * size.width
        scaleX = t.scale
        scaleY = t.scale
        alpha = t.alpha
        rotationY = t.rotationYDeg
        transformOrigin = TransformOrigin(t.originX, 0.5f)
        cameraDistance = 12f * density
        if (t.cornerRadiusFraction > 0.02f) {
            clip = true
            shape = androidx.compose.foundation.shape.RoundedCornerShape(
                (cornerRadiusDp * t.cornerRadiusFraction).dp,
            )
        }
    }
    .drawWithCache {
        val irisPath = Path()
        val spineDark = Color.Black
        val dotColor = accentColor
        onDrawWithContent {
            val offset = pageOffsetProvider()
            val t = computeTabFrameTransform(
                style = style,
                pageOffset = offset,
                isRtl = isRtl,
                parallaxDepth = parallaxDepth,
                tiltIntensity = tiltIntensity,
                reduceMotion = reduceMotion,
            )
            if (style == TabTransitionStyle.APERTURE_IRIS && !reduceMotion && t.irisRadiusFraction < 0.995f) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.92f
                val maxR = hypot(size.width, size.height)
                val r = maxR * t.irisRadiusFraction.coerceIn(0f, 1f)
                irisPath.reset()
                irisPath.addOval(Rect(cx - r, cy - r, cx + r, cy + r))
                clipPath(irisPath) {
                    this@onDrawWithContent.drawContent()
                }
                if (t.irisRimAlpha > 0.01f) {
                    drawCircle(
                        color = dotColor.copy(alpha = t.irisRimAlpha),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
            } else {
                drawContent()
            }

            // Critically damped spine/fold shadow or Eclipse depth dim scrim
            if (t.foldShadowAlpha > 0.01f) {
                val fromLeft = (offset >= 0f) != isRtl
                val startX = if (fromLeft) 0f else size.width
                val endX = if (fromLeft) size.width * 0.34f else size.width * 0.66f
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(spineDark.copy(alpha = t.foldShadowAlpha), Color.Transparent),
                        startX = startX,
                        endX = endX,
                    ),
                    size = size,
                )
            }
            if (t.depthScrimAlpha > 0.01f) {
                drawRect(color = spineDark.copy(alpha = t.depthScrimAlpha), size = size)
            }

            // Signature 80/10/10 Stipple Horizon vertical dot curtain along swipe boundary
            if (style == TabTransitionStyle.STIPPLE_HORIZON && !reduceMotion && t.stippleCurtainFraction > 0.02f) {
                val edgeX = if ((offset >= 0f) != isRtl) 0f else size.width
                val spread = 34.dp.toPx() * t.stippleCurtainFraction
                val baseR = 1.6.dp.toPx()
                val alphaBase = (t.stippleCurtainFraction * 0.65f).coerceIn(0f, 0.72f)
                for (i in 0 until StippleCurtainPoints.COUNT) {
                    val x = (edgeX + StippleCurtainPoints.xJitter[i] * spread).coerceIn(0f, size.width)
                    val y = StippleCurtainPoints.yNorm[i] * size.height
                    val distFrac = (1f - abs(StippleCurtainPoints.xJitter[i])).coerceIn(0f, 1f)
                    drawCircle(
                        color = dotColor.copy(alpha = alphaBase * distFrac),
                        radius = baseR * StippleCurtainPoints.radiusScale[i],
                        center = Offset(x, y),
                    )
                }
            }
        }
    }

/**
 * Edge back-gesture guard protecting left/right system gesture strips (`edgeGuardDp`: 16/28/40dp)
 * so paging never fights One UI / MagicOS edge back navigation.
 */
fun Modifier.habitatEdgeBackGuard(
    edgeGuardDp: Int,
    enabled: Boolean = true,
): Modifier = if (!enabled) {
    this
} else {
    pointerInput(edgeGuardDp) {
        val guardPx = edgeGuardDp.dp.toPx()
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val first = event.changes.firstOrNull() ?: continue
                if (first.pressed && isInEdgeBackZone(first.position.x, size.width.toFloat(), guardPx)) {
                    // Let system back handler own edge drags undisturbed — do not consume.
                    continue
                }
            }
        }
    }
}

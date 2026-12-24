package com.habitat.companion.core.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * High-level Metrolist-inspired expressive motion presets controlling real spring damping,
 * stiffness, press squash/stretch, overshoot bounce, and shape-morph ranges.
 */
enum class MotionCalibration(
    val label: String,
    val subtitle: String,
    val dampingRatio: Float,
    val stiffness: Float,
    val pressScaleX: Float,
    val pressScaleY: Float,
    val overshootPeak: Float,
    val cornerMorphDp: Float,
) {
    CALM(
        label = "Calm",
        subtitle = "Crisp restrained settling with minimal overshoot",
        dampingRatio = 0.86f,
        stiffness = Spring.StiffnessMedium,
        pressScaleX = 0.99f,
        pressScaleY = 0.97f,
        overshootPeak = 1.005f,
        cornerMorphDp = 2f,
    ),
    EXPRESSIVE(
        label = "Expressive",
        subtitle = "Default Metrolist-level joyful bounce & morph",
        dampingRatio = 0.46f,
        stiffness = Spring.StiffnessMediumLow,
        pressScaleX = 1.032f,
        pressScaleY = 0.92f,
        overshootPeak = 1.045f,
        cornerMorphDp = 8f,
    ),
    MAXIMUM(
        label = "Maximum",
        subtitle = "Playful dramatic squash, overshoot & corner morph",
        dampingRatio = 0.34f,
        stiffness = Spring.StiffnessMediumLow,
        pressScaleX = 1.06f,
        pressScaleY = 0.88f,
        overshootPeak = 1.08f,
        cornerMorphDp = 12f,
    ),
    ;

    companion object {
        fun fromName(raw: String?): MotionCalibration =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EXPRESSIVE
    }
}

/** Tactile corner geometry family applied globally across cards and grouped stacks. */
enum class CornerShapeFamily(val label: String, val outerDp: Float, val innerDp: Float) {
    COMPACT_ROUNDED("Compact", 16f, 4f),
    COOKIE_SCALLOP("Cookie", 26f, 8f),
    PILL("Pill", 28f, 6f),
    SQUIRCLE("Squircle", 24f, 5f),
    ARCHIVAL_CUT("Archival", 14f, 3f),
    ;

    companion object {
        fun fromName(raw: String?): CornerShapeFamily =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SQUIRCLE
    }
}

/** Vertical gap between cards inside a [HabitatGroupedStack]. */
enum class GroupedStackGap(val label: String, val gapDp: Float) {
    SEAMLESS("Seamless", 0f),
    TIGHT_2DP("Tight 2dp", 2f),
    AIRY_8DP("Airy 8dp", 8f),
    ;

    companion object {
        fun fromName(raw: String?): GroupedStackGap =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TIGHT_2DP
    }
}

/** Surface elevation/hairline treatment balancing clean contrast and minimal overdraw. */
enum class SurfaceContrastStyle(val label: String) {
    FLAT("Flat"),
    SUBTLE_ELEVATION("Subtle"),
    OUTLINED_INK("Outlined"),
    ;

    companion object {
        fun fromName(raw: String?): SurfaceContrastStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OUTLINED_INK
    }
}

/** Global haptic feedback strength for taps, morphs, and boss strikes. */
enum class HapticStrength(val label: String) {
    OFF("Off"),
    LIGHT("Light"),
    CRISP("Crisp"),
    HEAVY("Heavy"),
    ;

    companion object {
        fun fromName(raw: String?): HapticStrength =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CRISP
    }
}

/** Progress bar & slider track visual geometry. */
enum class SliderVisualStyle(val label: String) {
    STANDARD("Standard"),
    WAVY("Wavy"),
    ;

    companion object {
        fun fromName(raw: String?): SliderVisualStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: WAVY
    }
}

/** Structural layout mode for `Home` (`LockCommandScreen`). */
enum class HomeCardLayoutStyle(val label: String, val subtitle: String) {
    MODERN("Modern", "Connected morphing group + bold balance hero"),
    EDITORIAL("Editorial", "Living engraving centerpiece + archival numerals"),
    CLASSIC("Classic", "Ultra-minimal tick-ruler + single pill CTA"),
    ;

    companion object {
        fun fromName(raw: String?): HomeCardLayoutStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MODERN
    }
}

/** Top-level navigation chrome style. */
enum class NavigationChromeStyle(val label: String, val subtitle: String) {
    FLOATING_PILL("Floating Pill", "Capsule dock + detached circular Settings button"),
    ANCHORED_BAR("Classic Bar", "Full-width anchored navigation bar"),
    ;

    companion object {
        fun fromName(raw: String?): NavigationChromeStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FLOATING_PILL
    }
}

/** Navigation / drill-down / showcase transition choreography. */
enum class TransitionStyle(val label: String) {
    TELEPORT_MORPH("Teleport Morph"),
    SPRING_SLIDE("Spring Slide"),
    SNAPPY_SCALE("Snappy Scale"),
    FADE("Fade"),
    ;

    companion object {
        fun fromName(raw: String?): TransitionStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TELEPORT_MORPH
    }
}

/** Micro-particle liquid-dot burst intensity on primary actions. */
enum class ParticleBurstMode(val label: String) {
    OFF("Off"),
    SUBTLE("Subtle"),
    VIBRANT("Vibrant"),
    ;

    companion object {
        fun fromName(raw: String?): ParticleBurstMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: VIBRANT
    }
}

/** 9 real Material 3 expressive palette generation styles. */
enum class PaletteStyleMode(val label: String) {
    DYNAMIC("Dynamic"),
    TONAL_SPOT("Tonal Spot"),
    VIBRANT("Vibrant"),
    EXPRESSIVE("Expressive"),
    RAINBOW("Rainbow"),
    FRUIT_SALAD("Fruit Salad"),
    MONOCHROME("Monochrome"),
    NEUTRAL("Neutral"),
    CONTENT("Content"),
    ;

    companion object {
        fun fromName(raw: String?): PaletteStyleMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EXPRESSIVE
    }
}

/** Built-in typography pairings selectable without downloading external fonts. */
enum class TypographyPairing(val label: String, val subtitle: String) {
    SYSTEM("System", "Platform default sans-serif"),
    ARCHIVAL_SERIF("Archival Serif", "Cinzel display headings + clean body"),
    TECHNICAL_MONO("Technical Mono", "JetBrains Mono numerals & prose"),
    CLEAN_SANS("Clean Sans", "Crisp humanist sans-serif"),
    EDITORIAL_MIXED("Editorial Mixed", "Engraved serif titles + airy sans"),
    ;

    companion object {
        fun fromName(raw: String?): TypographyPairing =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EDITORIAL_MIXED
    }
}

/** Explicit surface polarity + OLED true black theme mode. */
enum class ThemeDisplayMode(val label: String, val subtitle: String) {
    AUTO("Auto (System)", "Follows Android day/night"),
    PAPER_LIGHT("PAPER Light", "Warm archival stock"),
    DARK_SLATE("Dark Slate", "Soft obsidian contrast"),
    PURE_BLACK_AMOLED("Pure Black AMOLED", "True #000000 OLED canvas"),
    ;

    companion object {
        fun fromName(raw: String?): ThemeDisplayMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

/** Per-device display refresh rate target (never synced across devices). */
enum class PreferredRefreshRate(val label: String, val hz: Float?) {
    SYSTEM("System", null),
    HZ_60("60 Hz", 60f),
    HZ_90("90 Hz", 90f),
    HZ_120("120 Hz", 120f),
    ;

    companion object {
        fun fromName(raw: String?): PreferredRefreshRate =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

/** Validates and parses a `#RRGGBB` or `RRGGBB` hex string; returns null if malformed. */
fun parseHexColorOrNull(raw: String?): Color? {
    if (raw.isNullOrBlank()) return null
    val cleaned = raw.trim().removePrefix("#").uppercase()
    if (cleaned.length != 6) return null
    if (!cleaned.all { it in '0'..'9' || it in 'A'..'F' }) return null
    return try {
        val rgb = cleaned.toLong(16)
        Color(0xFF000000L or rgb)
    } catch (_: NumberFormatException) {
        null
    }
}

/** Clamps a user-entered slider thickness safely within `2dp..8dp`. */
fun clampSliderThicknessDp(raw: Float): Float = raw.coerceIn(2f, 8f)

/** Clamps per-device display density scale safely within `0.85f..1.15f` (`85%..115%`). */
fun clampDisplayDensityScale(raw: Float): Float = raw.coerceIn(0.85f, 1.15f)

/**
 * Live motion, shape, particle, and chrome tuning propagated across all screens via
 * [LocalHabitatMotionTuning]. Zero placebo controls: every field drives concrete physics or visuals.
 */
@Immutable
data class HabitatMotionTuning(
    val calibration: MotionCalibration = MotionCalibration.EXPRESSIVE,
    val bounceIntensity: Float = 0.72f,
    val shapeMorphAmount: Float = 0.72f,
    val colorVibrancy: Float = 0.70f,
    val cornerRoundness: Float = 0.65f,
    val reduceMotion: Boolean = false,
    // Phase 8 Metrolist-grade extensions
    val magneticPullDepth: Float = 0.68f,
    val springBounceDamping: Float = 0.48f,
    val transitionSpeed: Float = 1.0f,
    val hapticStrength: HapticStrength = HapticStrength.CRISP,
    val cornerShapeFamily: CornerShapeFamily = CornerShapeFamily.SQUIRCLE,
    val groupedStackGap: GroupedStackGap = GroupedStackGap.TIGHT_2DP,
    val surfaceContrast: SurfaceContrastStyle = SurfaceContrastStyle.OUTLINED_INK,
    val uiEnhancementsEnabled: Boolean = true,
    val sliderStyle: SliderVisualStyle = SliderVisualStyle.WAVY,
    val sliderThicknessDp: Float = 4f,
    val particleBurstMode: ParticleBurstMode = ParticleBurstMode.VIBRANT,
    val transitionStyle: TransitionStyle = TransitionStyle.TELEPORT_MORPH,
    val paletteStyleMode: PaletteStyleMode = PaletteStyleMode.EXPRESSIVE,
    val bossIdleAmplitude: Float = 0.75f,
    val bossHitReactionIntensity: Float = 0.85f,
    val artAnimationsEnabled: Boolean = true,
    val monochromeControls: Boolean = false,
) {
    /** Effective spring damping ratio blended cleanly by [bounceIntensity] and [springBounceDamping]. */
    val effectiveDamping: Float
        get() = if (reduceMotion) {
            1.0f
        } else {
            val base = (calibration.dampingRatio * 0.55f + springBounceDamping.coerceIn(0.28f, 0.95f) * 0.45f)
            (base + (1f - bounceIntensity.coerceIn(0f, 1f)) * 0.34f).coerceIn(0.28f, 0.98f)
        }

    /** Effective spring stiffness for press & content transitions. */
    val effectiveStiffness: Float
        get() = if (reduceMotion) {
            Spring.StiffnessHigh
        } else {
            (calibration.stiffness * transitionSpeed.coerceIn(0.6f, 1.8f)).coerceIn(180f, 1800f)
        }

    /** Effective press squash X factor scaled by [bounceIntensity]. */
    val effectivePressScaleX: Float
        get() = if (reduceMotion) 1.0f else 1f + (calibration.pressScaleX - 1f) * bounceIntensity.coerceIn(0f, 1f)

    /** Effective press squash Y factor scaled by [bounceIntensity]. */
    val effectivePressScaleY: Float
        get() = if (reduceMotion) 1.0f else 1f - (1f - calibration.pressScaleY) * bounceIntensity.coerceIn(0f, 1f)

    /** Effective overshoot peak when releasing a button/pill. */
    val effectiveOvershoot: Float
        get() = if (reduceMotion) 1.0f else 1f + (calibration.overshootPeak - 1f) * bounceIntensity.coerceIn(0f, 1f)

    /** Effective corner-radius morph delta in dp on press/selection. */
    val effectiveCornerMorphDp: Dp
        get() = if (reduceMotion || !uiEnhancementsEnabled) 0.dp else (calibration.cornerMorphDp * shapeMorphAmount.coerceIn(0f, 1f)).dp

    /** Base card corner radius derived from [cornerShapeFamily] and [cornerRoundness]. */
    val cardCornerDp: Dp
        get() = ((cornerShapeFamily.outerDp * 0.5f) + cornerRoundness.coerceIn(0f, 1f) * (cornerShapeFamily.outerDp * 0.5f + 4f))
            .coerceIn(10f, 30f).dp

    /** Inner grouped card corner radius derived from [cornerRoundness] (`2.dp..10.dp`). */
    val innerGroupCornerDp: Dp
        get() = (cornerShapeFamily.innerDp * 0.6f + cornerRoundness.coerceIn(0f, 1f) * 4f)
            .coerceIn(2f, 10f).dp

    /** Effective spacing gap between stacked group rows. */
    val groupGapDp: Dp
        get() = groupedStackGap.gapDp.dp

    /** Effective surface wash alpha driven by [colorVibrancy]. */
    val washAlpha: Float
        get() = (0.06f + colorVibrancy.coerceIn(0f, 1f) * 0.22f)

    /** True when GPU particle bursts should fire on user actions. */
    val burstsEnabled: Boolean
        get() = !reduceMotion && particleBurstMode != ParticleBurstMode.OFF

    /** True when wavy animated progress bars should render. */
    val useWavyProgress: Boolean
        get() = uiEnhancementsEnabled && sliderStyle == SliderVisualStyle.WAVY

    /** Effective clamped slider thickness (`2..8dp`). */
    val effectiveSliderThicknessDp: Dp
        get() = clampSliderThicknessDp(sliderThicknessDp).dp

    fun floatSpring() = spring<Float>(
        dampingRatio = effectiveDamping,
        stiffness = effectiveStiffness,
    )

    fun dpSpring() = spring<Dp>(
        dampingRatio = effectiveDamping.coerceAtLeast(0.40f),
        stiffness = effectiveStiffness,
    )
}

/** CompositionLocal exposing the live [HabitatMotionTuning] everywhere in the Compose tree. */
val LocalHabitatMotionTuning = staticCompositionLocalOf { HabitatMotionTuning() }

/** Scalloped cookie/seal polygon [Shape] for rotating Live-Focus emblems and expressive badges. */
fun cookieScallopShape(lobes: Int = 10, depth: Float = 0.09f): Shape = GenericShape { size, _ ->
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val baseR = min(size.width, size.height) * 0.46f
    val steps = (lobes * 6).coerceAtLeast(36)
    val path = Path()
    for (i in 0..steps) {
        val theta = (i.toFloat() / steps.toFloat()) * (2f * PI.toFloat())
        val wave = 1f + depth.coerceIn(0.02f, 0.20f) * sin(theta * lobes)
        val px = cx + cos(theta) * baseR * wave
        val py = cy + sin(theta) * baseR * wave
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    addPath(path)
}

/**
 * Computes Metrolist / Material 3 Expressive grouped stack corners (`first` / `middle` / `last` / `single`),
 * honoring [CornerShapeFamily] when provided.
 */
fun metrolistGroupShape(
    index: Int,
    count: Int,
    outerCorner: Dp = 24.dp,
    innerCorner: Dp = 4.dp,
    family: CornerShapeFamily = CornerShapeFamily.SQUIRCLE,
): Shape {
    if (family == CornerShapeFamily.ARCHIVAL_CUT) {
        val top = if (index == 0) (outerCorner * 0.65f).coerceAtLeast(6.dp) else innerCorner
        val bottom = if (index == count - 1) (outerCorner * 0.65f).coerceAtLeast(6.dp) else innerCorner
        return CutCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
    }
    if (count <= 1) return if (family == CornerShapeFamily.PILL && outerCorner >= 28.dp) CircleShape else RoundedCornerShape(outerCorner)
    val top = if (index == 0) outerCorner else innerCorner
    val bottom = if (index == count - 1) outerCorner else innerCorner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/**
 * Lightweight GPU-only tactile press physics modifier delivering Metrolist-style squash-on-down,
 * spring overshoot-on-release, and optional haptic tick while strictly honoring `reduceMotion`.
 */
@Composable
fun Modifier.bouncyPress(
    enabled: Boolean = true,
    strongHaptic: Boolean = false,
    onClick: (() -> Unit)? = null,
): Modifier {
    if (!enabled) return this
    val tuning = LocalHabitatMotionTuning.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val scaleX = remember { Animatable(1f) }
    val scaleY = remember { Animatable(1f) }

    return this
        .graphicsLayer {
            this.scaleX = scaleX.value
            this.scaleY = scaleY.value
        }
        .then(
            if (onClick != null) {
                Modifier.pointerInput(tuning.effectiveDamping, tuning.reduceMotion, onClick, enabled) {
                    detectTapGestures(
                        onPress = {
                            if (tuning.reduceMotion) {
                                val released = tryAwaitRelease()
                                if (released) onClick()
                                return@detectTapGestures
                            }
                            scope.launch { scaleX.animateTo(tuning.effectivePressScaleX, tween(60)) }
                            scope.launch { scaleY.animateTo(tuning.effectivePressScaleY, tween(60)) }
                            val released = tryAwaitRelease()
                            if (released) {
                                if (tuning.hapticStrength != HapticStrength.OFF) {
                                    HabitatHaptics.tick(
                                        haptics,
                                        strong = strongHaptic || tuning.hapticStrength == HapticStrength.HEAVY,
                                        reduceMotion = tuning.reduceMotion,
                                    )
                                }
                                val peak = tuning.effectiveOvershoot
                                scope.launch {
                                    scaleX.animateTo(1f + (peak - 1f) * 0.25f, tween(55))
                                    scaleX.animateTo(1f, tuning.floatSpring())
                                }
                                scope.launch {
                                    scaleY.animateTo(peak, tween(55))
                                    scaleY.animateTo(1f, tuning.floatSpring())
                                }
                                onClick()
                            } else {
                                scope.launch { scaleX.animateTo(1f, tuning.floatSpring()) }
                                scope.launch { scaleY.animateTo(1f, tuning.floatSpring()) }
                            }
                        },
                    )
                }
            } else {
                Modifier
            },
        )
}

/**
 * Computes a live spring-safe corner radius for morphing buttons/chips between idle and pressed/selected states.
 */
@Composable
fun rememberMorphingCorner(
    selected: Boolean,
    baseCorner: Dp = 18.dp,
    selectedCorner: Dp = 10.dp,
): Dp {
    val tuning = LocalHabitatMotionTuning.current
    return remember(selected, baseCorner, selectedCorner, tuning.shapeMorphAmount, tuning.uiEnhancementsEnabled) {
        if (selected) {
            (baseCorner - tuning.effectiveCornerMorphDp).coerceAtLeast(selectedCorner)
        } else {
            baseCorner
        }
    }
}

/** Maps a [PaletteStyleMode] to a subtle burst kinematics profile for [HabitatBurstEffect]. */
data class BurstKinematics(
    val velocityScale: Float,
    val swirlFactor: Float,
    val particleScale: Float,
    val ringExpansion: Float,
)

fun burstKinematicsFor(style: PaletteStyleMode): BurstKinematics = when (style) {
    PaletteStyleMode.VIBRANT -> BurstKinematics(1.22f, 0.25f, 1.05f, 1.15f)
    PaletteStyleMode.EXPRESSIVE -> BurstKinematics(1.08f, 0.45f, 1.18f, 1.10f)
    PaletteStyleMode.MONOCHROME -> BurstKinematics(0.95f, 0.0f, 0.85f, 1.00f)
    PaletteStyleMode.RAINBOW -> BurstKinematics(1.18f, 0.60f, 1.10f, 1.20f)
    PaletteStyleMode.FRUIT_SALAD -> BurstKinematics(1.14f, 0.50f, 1.12f, 1.12f)
    PaletteStyleMode.TONAL_SPOT -> BurstKinematics(0.88f, 0.15f, 0.96f, 0.95f)
    PaletteStyleMode.NEUTRAL -> BurstKinematics(0.82f, 0.08f, 0.90f, 0.92f)
    PaletteStyleMode.CONTENT -> BurstKinematics(1.00f, 0.20f, 1.00f, 1.02f)
    PaletteStyleMode.DYNAMIC -> BurstKinematics(1.05f, 0.30f, 1.04f, 1.06f)
}

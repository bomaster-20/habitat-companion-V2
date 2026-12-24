package com.habitat.companion.core.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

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

/**
 * Live motion & geometry tuning propagated across all screens via [LocalHabitatMotionTuning].
 * Zero placebo controls: every field drives concrete spring math, corner geometry, or vibrancy.
 */
@Immutable
data class HabitatMotionTuning(
    val calibration: MotionCalibration = MotionCalibration.EXPRESSIVE,
    val bounceIntensity: Float = 0.72f,
    val shapeMorphAmount: Float = 0.72f,
    val colorVibrancy: Float = 0.70f,
    val cornerRoundness: Float = 0.65f,
    val reduceMotion: Boolean = false,
) {
    /** Effective spring damping ratio blended cleanly by [bounceIntensity]. */
    val effectiveDamping: Float
        get() = if (reduceMotion) {
            1.0f
        } else {
            (calibration.dampingRatio + (1f - bounceIntensity.coerceIn(0f, 1f)) * 0.42f).coerceIn(0.28f, 0.98f)
        }

    /** Effective spring stiffness for press & content transitions. */
    val effectiveStiffness: Float
        get() = if (reduceMotion) Spring.StiffnessHigh else calibration.stiffness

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
        get() = if (reduceMotion) 0.dp else (calibration.cornerMorphDp * shapeMorphAmount.coerceIn(0f, 1f)).dp

    /** Base card corner radius derived from [cornerRoundness] (`10.dp..30.dp`). */
    val cardCornerDp: Dp
        get() = (10f + cornerRoundness.coerceIn(0f, 1f) * 20f).dp

    /** Inner grouped card corner radius derived from [cornerRoundness] (`3.dp..10.dp`). */
    val innerGroupCornerDp: Dp
        get() = (3f + cornerRoundness.coerceIn(0f, 1f) * 7f).dp

    /** Effective surface wash alpha driven by [colorVibrancy]. */
    val washAlpha: Float
        get() = (0.06f + colorVibrancy.coerceIn(0f, 1f) * 0.22f)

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

/**
 * Computes Metrolist / Material 3 Expressive grouped stack corners (`first` / `middle` / `last` / `single`).
 */
fun metrolistGroupShape(
    index: Int,
    count: Int,
    outerCorner: Dp = 22.dp,
    innerCorner: Dp = 5.dp,
): Shape {
    if (count <= 1) return RoundedCornerShape(outerCorner)
    val top = if (index == 0) outerCorner else innerCorner
    val bottom = if (index == count - 1) outerCorner else innerCorner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/**
 * GPU-only tactile press physics modifier delivering Metrolist-style squash-on-down,
 * spring overshoot-on-release, and optional haptic tick while strictly honoring `reduceMotion`.
 */
fun Modifier.bouncyPress(
    enabled: Boolean = true,
    strongHaptic: Boolean = false,
    onClick: (() -> Unit)? = null,
): Modifier = composed {
    if (!enabled) return@composed this
    val tuning = LocalHabitatMotionTuning.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val scaleX = remember { Animatable(1f) }
    val scaleY = remember { Animatable(1f) }

    this
        .graphicsLayer {
            this.scaleX = scaleX.value
            this.scaleY = scaleY.value
        }
        .pointerInput(tuning, onClick, enabled) {
            detectTapGestures(
                onPress = {
                    if (tuning.reduceMotion) {
                        val released = tryAwaitRelease()
                        if (released) {
                            onClick?.invoke()
                        }
                        return@detectTapGestures
                    }
                    scope.launch {
                        scaleX.animateTo(tuning.effectivePressScaleX, tween(70))
                    }
                    scope.launch {
                        scaleY.animateTo(tuning.effectivePressScaleY, tween(70))
                    }
                    val released = tryAwaitRelease()
                    if (released) {
                        HabitatHaptics.tick(haptics, strong = strongHaptic, reduceMotion = tuning.reduceMotion)
                        val peak = tuning.effectiveOvershoot
                        scope.launch {
                            scaleX.animateTo(1f / peak.coerceAtLeast(1f) * 1.0f + (peak - 1f) * 0.25f, tween(65))
                            scaleX.animateTo(1f, tuning.floatSpring())
                        }
                        scope.launch {
                            scaleY.animateTo(peak, tween(65))
                            scaleY.animateTo(1f, tuning.floatSpring())
                        }
                        onClick?.invoke()
                    } else {
                        scope.launch { scaleX.animateTo(1f, tuning.floatSpring()) }
                        scope.launch { scaleY.animateTo(1f, tuning.floatSpring()) }
                    }
                },
            )
        }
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
    return remember(selected, baseCorner, selectedCorner, tuning.shapeMorphAmount) {
        if (selected) {
            (baseCorner - tuning.effectiveCornerMorphDp).coerceAtLeast(selectedCorner)
        } else {
            baseCorner
        }
    }
}

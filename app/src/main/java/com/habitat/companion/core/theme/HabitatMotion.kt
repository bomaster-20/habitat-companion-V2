package com.habitat.companion.core.theme

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Shared tactile motion physics constants (press scales, squash/stretch, hold durations). */
object HabitatMotion {
    const val PRESS_SCALE = 0.96f
    const val PRESS_SCALE_SUBTLE = 0.975f
    const val SQUASH_SCALE_X = 1.035f
    const val SQUASH_SCALE_Y = 0.91f
    const val BACKDROP_SCALE = 0.97f
    const val MIN_PRESS_HOLD_MS = 130L

    // Explicit spring floats (VIBRANT_JIGGLE = 0.42f, BOUNCY = 0.50f, SNAPPY = 0.72f, REDUCED = 1.0f)
    val PressSpring = spring<Float>(
        dampingRatio = 0.42f,
        stiffness = Spring.StiffnessMediumLow,
    )

    val ShapeSpring = spring<Dp>(
        dampingRatio = 0.50f,
        stiffness = Spring.StiffnessMediumLow,
    )

    val SmoothSpring = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMediumLow,
    )

    // Crisp sheet transition without sluggish StiffnessLow float or wobble
    val BackdropSpring = spring<Float>(
        dampingRatio = 0.88f,
        stiffness = Spring.StiffnessMediumLow,
    )

    // Heavy solemn Abyssal motion (damped, no playful jiggle)
    val GlacialFloatSpring = spring<Float>(
        dampingRatio = 0.90f,
        stiffness = Spring.StiffnessLow,
    )

    val GlacialDpSpring = spring<Dp>(
        dampingRatio = 0.92f,
        stiffness = Spring.StiffnessLow,
    )

    fun floatSpring(preset: MotionPreset, glacial: Boolean = false) =
        if (glacial && preset != MotionPreset.REDUCED) {
            GlacialFloatSpring
        } else {
            spring<Float>(
                dampingRatio = preset.dampingRatio,
                stiffness = preset.stiffness,
            )
        }

    fun dpSpring(preset: MotionPreset, glacial: Boolean = false) =
        if (glacial && preset != MotionPreset.REDUCED) {
            GlacialDpSpring
        } else {
            spring<Dp>(
                dampingRatio = preset.dampingRatio.coerceAtLeast(0.45f),
                stiffness = preset.stiffness,
            )
        }

    fun recoilSpring(preset: MotionPreset, glacial: Boolean = false) =
        if (glacial && preset != MotionPreset.REDUCED) {
            GlacialDpSpring
        } else {
            spring<Dp>(
                dampingRatio = preset.dampingRatio.coerceAtLeast(0.48f),
                stiffness = preset.stiffness,
            )
        }

    fun rollingDigitTransition(increasing: Boolean = true): ContentTransform {
        val dir = if (increasing) 1 else -1
        return (slideInVertically(animationSpec = tween(220)) { h -> (h * 0.45f * dir).toInt() } +
            fadeIn(animationSpec = tween(180))) togetherWith
            (slideOutVertically(animationSpec = tween(180)) { h -> (-h * 0.45f * dir).toInt() } +
                fadeOut(animationSpec = tween(140)))
    }
}

fun performHabitatHaptic(
    haptics: HapticFeedback,
    level: HapticsLevel,
    strong: Boolean = false,
) {
    if (!HabitatHaptics.enabled) return
    when (level) {
        HapticsLevel.OFF -> Unit
        HapticsLevel.SUBTLE -> haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        HapticsLevel.PUNCHY -> haptics.performHapticFeedback(
            if (strong) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
        )
    }
}

object HabitatCorners {
    val Hero = RoundedCornerShape(28.dp)
    val Card = RoundedCornerShape(26.dp)
    val CardLarge = RoundedCornerShape(28.dp)
    val InnerCard = RoundedCornerShape(18.dp)
    val Sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val Pill = CircleShape
    val Chip = RoundedCornerShape(14.dp)

    // Segmented group geometry (Metrolist / Curbox signature)
    val SegmentedOuter = 24.dp
    val SegmentedInner = 5.dp
    val SegmentedGap = 2.5.dp
}

val HabitatShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun RollingTabularText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    increasing: Boolean = false,
) {
    AnimatedContent(
        targetState = text,
        transitionSpec = { HabitatMotion.rollingDigitTransition(increasing) },
        label = "rollingTabularDigits",
        modifier = modifier,
    ) { value ->
        Text(
            text = value,
            style = style.copy(fontFeatureSettings = "tnum"),
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Rolling integer display deriving slide direction inside AnimatedContent without
 * mutating any tracking variable during composition.
 */
@Composable
fun RollingTabularInt(
    value: Int,
    format: (Int) -> String = { it.toString() },
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = value,
        transitionSpec = { HabitatMotion.rollingDigitTransition(increasing = targetState >= initialState) },
        label = "rollingTabularInt",
        modifier = modifier,
    ) { target ->
        Text(
            text = format(target),
            style = style.copy(fontFeatureSettings = "tnum"),
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Rolling MM:SS timer rendering MM, :, and SS separately so unchanged
 * minute digits never bounce vertically when seconds tick.
 */
@Composable
fun RollingTimerText(
    minutes: Int,
    seconds: Int,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val tnumStyle = remember(style) { style.copy(fontFeatureSettings = "tnum") }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(
            targetState = "%02d".format(minutes),
            transitionSpec = { HabitatMotion.rollingDigitTransition(increasing = false) },
            label = "rollingTimerMinutes",
        ) { minText ->
            Text(text = minText, style = tnumStyle, color = color, maxLines = 1, softWrap = false)
        }
        Text(text = ":", style = tnumStyle, color = color, maxLines = 1, softWrap = false)
        AnimatedContent(
            targetState = "%02d".format(seconds),
            transitionSpec = { HabitatMotion.rollingDigitTransition(increasing = false) },
            label = "rollingTimerSeconds",
        ) { secText ->
            Text(text = secText, style = tnumStyle, color = color, maxLines = 1, softWrap = false)
        }
    }
}

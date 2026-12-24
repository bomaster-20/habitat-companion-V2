package com.habitat.companion.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.state.CornerStyle
import com.habitat.companion.core.theme.HabitatMotion
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.MotionPreset
import com.habitat.companion.core.theme.performHabitatHaptic

/** Immutable selectable option item rendered inside an expressive segmented button group. */
data class ExpressiveOption<T>(
    val value: T,
    val label: String,
    val enabled: Boolean = true,
)

/**
 * Connected horizontal pill/squircle group (Metrolist / M3 Expressive signature).
 * Selected/pressed segment smoothly expands (weight 1f -> 1.28f), morphs corners
 * (pill <-> 10dp squircle, or razor-flat 2dp/0dp when visual.usesSharpButtons / SHARP_SQUARE),
 * and nudges adjacent items outward by ~2dp (neighborRecoil).
 * Press tracking is updated inside LaunchedEffect (never written during composition).
 */
@Composable
fun <T> ExpressiveButtonGroup(
    options: List<ExpressiveOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 42.dp,
    containerColor: Color = HabitatTheme.colors.cardElevated,
    activeColor: Color = MaterialTheme.colorScheme.primaryContainer,
    activeContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    inactiveContentColor: Color = HabitatTheme.colors.mutedCaption,
) {
    val feel = HabitatTheme.feel
    val visual = HabitatTheme.visual
    val frameCfg = LocalFrameConfig.current
    val haptics = LocalHapticFeedback.current
    val isReduced = feel.motionPreset == MotionPreset.REDUCED
    val isSharp = visual.usesSharpButtons || frameCfg.cornerStyle == CornerStyle.SHARP_SQUARE
    val pressedMap = remember { mutableStateMapOf<Int, Boolean>() }

    val selectedIndex = options.indexOfFirst { it.value == selected }
    val pressedIndex = pressedMap.entries.firstOrNull { it.value }?.key ?: -1
    val activeRecoilIndex = if (pressedIndex >= 0) pressedIndex else selectedIndex
    val border = if (HabitatTheme.colors.borderWidth > 0.dp) {
        BorderStroke(HabitatTheme.colors.borderWidth, HabitatTheme.colors.subtleBorder)
    } else {
        null
    }

    val outerShape = when {
        isSharp -> RoundedCornerShape(2.dp)
        frameCfg.cornerStyle == CornerStyle.PIXEL_STEPPED || frameCfg.cornerStyle == CornerStyle.CHAMFERED -> frameCfg.shapeFor(isCompact = true)
        else -> RoundedCornerShape(height / 2f)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(outerShape)
            .background(containerColor, outerShape)
            .then(if (border != null) Modifier.border(border, outerShape) else Modifier)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = option.value == selected
            val interactionSource = remember(option.value) { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()

            LaunchedEffect(index, isPressed) {
                if (isPressed) {
                    pressedMap[index] = true
                } else {
                    pressedMap.remove(index)
                }
            }

            val targetWeight = when {
                isReduced || isSharp -> 1f
                isPressed || isSelected -> 1.28f
                else -> 1f
            }
            val weight by animateFloatAsState(
                targetValue = targetWeight,
                animationSpec = HabitatMotion.floatSpring(feel.motionPreset, glacial = visual.glacialMotion),
                label = "groupWeight_$index",
            )

            val cornerRadius by animateDpAsState(
                targetValue = when {
                    isSharp -> 0.dp
                    isPressed || isSelected -> 10.dp
                    else -> height / 2f
                },
                animationSpec = HabitatMotion.dpSpring(feel.motionPreset, glacial = visual.glacialMotion),
                label = "groupCorner_$index",
            )

            val recoilDp by animateDpAsState(
                targetValue = when {
                    isReduced || isSharp || activeRecoilIndex < 0 -> 0.dp
                    index == activeRecoilIndex - 1 -> (-2).dp
                    index == activeRecoilIndex + 1 -> 2.dp
                    else -> 0.dp
                },
                animationSpec = HabitatMotion.recoilSpring(feel.motionPreset, glacial = visual.glacialMotion),
                label = "groupRecoil_$index",
            )

            val bg by animateColorAsState(
                targetValue = if (isSelected) activeColor else Color.Transparent,
                animationSpec = tween(180),
                label = "groupBg_$index",
            )
            val fg by animateColorAsState(
                targetValue = when {
                    !option.enabled -> HabitatTheme.colors.mutedCaption.copy(alpha = 0.45f)
                    isSelected -> activeContentColor
                    else -> inactiveContentColor
                },
                animationSpec = tween(180),
                label = "groupFg_$index",
            )

            val itemShape = if (isSharp) {
                RoundedCornerShape(0.dp)
            } else if (frameCfg.cornerStyle == CornerStyle.PIXEL_STEPPED || frameCfg.cornerStyle == CornerStyle.CHAMFERED) {
                frameCfg.shapeFor(isCompact = true)
            } else {
                RoundedCornerShape(cornerRadius)
            }
            Box(
                modifier = Modifier
                    .weight(weight.coerceAtLeast(0.7f))
                    .defaultMinSize(minHeight = height)
                    .graphicsLayer {
                        translationX = recoilDp.toPx()
                    }
                    .clip(itemShape)
                    .background(bg, itemShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true),
                        enabled = option.enabled,
                        role = Role.RadioButton,
                        onClick = {
                            performHabitatHaptic(haptics, feel.hapticsLevel)
                            onSelect(option.value)
                        },
                    )
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = fg,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

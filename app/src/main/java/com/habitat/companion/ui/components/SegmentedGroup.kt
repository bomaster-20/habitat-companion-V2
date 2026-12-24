package com.habitat.companion.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.theme.HabitatCorners
import com.habitat.companion.core.theme.HabitatMotion
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme

/**
 * Connected tonal list geometry (Metrolist / Curbox M3 Expressive signature).
 * Dynamically honors active ShapeProfile (Soft / Expressive / Max Pill) and SurfaceStyle.
 */
fun segmentedItemShape(
    index: Int,
    count: Int,
    outerCorner: Dp = HabitatCorners.SegmentedOuter,
    innerCorner: Dp = HabitatCorners.SegmentedInner,
): RoundedCornerShape {
    if (count <= 1) return RoundedCornerShape(outerCorner)
    return when (index) {
        0 -> RoundedCornerShape(
            topStart = outerCorner,
            topEnd = outerCorner,
            bottomStart = innerCorner,
            bottomEnd = innerCorner,
        )
        count - 1 -> RoundedCornerShape(
            topStart = innerCorner,
            topEnd = innerCorner,
            bottomStart = outerCorner,
            bottomEnd = outerCorner,
        )
        else -> RoundedCornerShape(innerCorner)
    }
}

@Composable
fun SegmentedGroup(
    modifier: Modifier = Modifier,
    gap: Dp = HabitatCorners.SegmentedGap,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        content()
    }
}

@Composable
fun SegmentedSurface(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val feel = HabitatTheme.feel
    val visual = HabitatTheme.visual
    val frameCfg = LocalFrameConfig.current
    val resolvedOuter = when {
        visual.usesSharpButtons || frameCfg.cornerStyle == com.habitat.companion.ui.state.CornerStyle.SHARP_SQUARE -> 2.dp
        frameCfg.cornerStyle == com.habitat.companion.ui.state.CornerStyle.CHAMFERED -> 6.dp
        frameCfg.cornerStyle == com.habitat.companion.ui.state.CornerStyle.PIXEL_STEPPED -> 8.dp
        else -> feel.shapeProfile.segmentedOuter
    }
    val resolvedInner = when {
        visual.usesSharpButtons || frameCfg.cornerStyle == com.habitat.companion.ui.state.CornerStyle.SHARP_SQUARE -> 0.dp
        frameCfg.cornerStyle == com.habitat.companion.ui.state.CornerStyle.PIXEL_STEPPED -> 2.dp
        else -> feel.shapeProfile.segmentedInner
    }
    val shape: Shape = segmentedItemShape(
        index = index,
        count = count,
        outerCorner = resolvedOuter,
        innerCorner = resolvedInner,
    )
    val bg = containerColor ?: semantics.cardSolid.copy(alpha = feel.segmentedRowAlpha)
    val border = if (semantics.borderWidth > 0.dp) {
        BorderStroke(semantics.borderWidth, semantics.subtleBorder)
    } else {
        null
    }

    val surfaceMod = if (onClick != null) {
        modifier
            .fillMaxWidth()
            .habitatPress(
                shape = shape,
                backgroundColor = bg,
                enabled = enabled,
                pressScale = HabitatMotion.PRESS_SCALE_SUBTLE,
                border = border,
                onClick = onClick,
            )
    } else {
        val base = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg, shape)
        if (border != null) base.border(border, shape) else base
    }

    Box(modifier = surfaceMod.padding(contentPadding)) {
        content()
    }
}

@Composable
fun SegmentedRow(
    index: Int,
    count: Int,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    titleBadge: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    containerColor: Color? = null,
    titleColor: Color? = null,
    subtitleColor: Color? = null,
    enabled: Boolean = true,
    minHeight: Dp? = null,
    onClick: (() -> Unit)? = null,
) {
    val semantics = HabitatTheme.colors
    val feel = HabitatTheme.feel
    val vPad = feel.densityPreset.rowVerticalPadding
    val targetMin = minHeight ?: feel.densityPreset.rowMinHeight
    SegmentedSurface(
        index = index,
        count = count,
        modifier = modifier,
        containerColor = containerColor,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = vPad),
        onClick = onClick,
        enabled = enabled,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = (targetMin - vPad * 2).coerceAtLeast(36.dp)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (leading != null) {
                leading()
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        style = HabitatTextTokens.RowTitle,
                        color = titleColor ?: if (enabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            semantics.mutedCaption
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (titleBadge != null) {
                        titleBadge()
                    }
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = HabitatTextTokens.RowSubtitle,
                        color = subtitleColor ?: semantics.mutedCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    content = trailing,
                )
            }
        }
    }
}

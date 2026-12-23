package com.habitat.companion.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.theme.DotMatrixPattern
import com.habitat.companion.ui.theme.HabitatSemanticColors
import com.habitat.companion.ui.theme.HabitatTextTokens
import com.habitat.companion.ui.theme.HabitatTheme
import com.habitat.companion.ui.theme.copy

/**
 * Live-themed mini previews of Home Widgets & Quick Settings Tile matching the active preset,
 * AMOLED state, frame geometry, copy tone, and Dot Matrix pattern label.
 */
@Composable
fun WidgetPreviewCards(
    gold: Int,
    streakDays: Int,
    activePassLabel: String?,
    dotPattern: DotMatrixPattern,
    primary: Color,
    onPrimary: Color,
    onSurface: Color,
    semantics: HabitatSemanticColors,
    modifier: Modifier = Modifier,
) {
    val frameCfg = LocalFrameConfig.current
    val cardShape = frameCfg.shapeFor()
    val pillShape = frameCfg.shapeFor(isCompact = true)
    val copy = HabitatTheme.copy
    val borderWidth = if (semantics.borderWidth > 0.dp) semantics.borderWidth else 0.75.dp
    val borderColor = if (semantics.borderWidth > 0.dp) semantics.subtleBorder else semantics.subtleBorder.copy(alpha = 0.55f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 1. Bar Home Widget preview
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(semantics.canvas)
                .pixelBorder(cardShape, borderColor, borderWidth)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(pillShape)
                    .background(primary.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${copy.formatAmount(gold)} · ${streakDays}d streak",
                    style = HabitatTextTokens.RowTitle,
                    color = onSurface,
                    maxLines = 1,
                )
                Text(
                    text = "Bar Widget · ${dotPattern.label}",
                    style = HabitatTextTokens.RowSubtitle,
                    color = semantics.mutedCaption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(pillShape)
                    .background(primary)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = onPrimary, modifier = Modifier.size(14.dp))
                    Text("25m", style = MaterialTheme.typography.labelSmall, color = onPrimary, maxLines = 1)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 2. Compact Grid Home Widget preview
            Column(
                modifier = Modifier
                    .weight(1.2f)
                    .clip(cardShape)
                    .background(semantics.canvas)
                    .pixelBorder(cardShape, borderColor, borderWidth)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("GRID", style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption)
                    Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = semantics.warning, modifier = Modifier.size(14.dp))
                }
                Text(
                    text = copy.formatAmount(gold),
                    style = HabitatTextTokens.StatHero,
                    color = onSurface,
                    maxLines = 1,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = activePassLabel ?: "No pass",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (activePassLabel != null) semantics.positive else semantics.mutedCaption,
                        maxLines = 1,
                    )
                    Text(
                        text = "${streakDays}d",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                    )
                }
            }

            // 3. Quick Settings Tile preview
            Column(
                modifier = Modifier
                    .weight(0.9f)
                    .clip(cardShape)
                    .background(semantics.cardElevated)
                    .pixelBorder(cardShape, borderColor, borderWidth)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(pillShape)
                        .background(primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = onPrimary, modifier = Modifier.size(16.dp))
                }
                Text(
                    text = "Quick Focus",
                    style = HabitatTextTokens.RowTitle,
                    color = onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "QS Tile",
                    style = MaterialTheme.typography.labelSmall,
                    color = semantics.mutedCaption,
                    maxLines = 1,
                )
            }
        }
    }
}

package com.habitat.companion.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.habitat.companion.ui.state.FrameConfig
import com.habitat.companion.ui.state.HeatmapDayCell
import com.habitat.companion.core.theme.DotMatrixPalettePreset
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.copy

/**
 * Reusable GitHub-style pixel contribution heatmap matching the active FrameConfig & LED palette.
 * Displayed directly on Home (12-18 weeks) and expanded inside ProfileRankSheet (up to 24 weeks).
 */
@Composable
fun ContributionHeatmapCard(
    history: List<HeatmapDayCell>,
    palette: DotMatrixPalettePreset,
    streakDays: Int,
    modifier: Modifier = Modifier,
    isDay1Empty: Boolean = false,
    maxWeeks: Int = 24,
    showFullHistoryLink: Boolean = false,
    onFullHistoryClick: (() -> Unit)? = null,
    title: String = "FOCUS HEATMAP",
) {
    val semantics = HabitatTheme.colors
    val feel = HabitatTheme.feel
    val frameCfg = LocalFrameConfig.current
    val baseLed = if (feel.isDark) palette.baseDark else palette.baseLight
    val crestLed = if (feel.isDark) palette.crestDark else palette.crestLight

    // Group flat day history into columns of 7 (Mon..Sun)
    val allWeeks = remember(history, maxWeeks) {
        val chunked = history.chunked(7)
        if (chunked.size > maxWeeks) chunked.takeLast(maxWeeks) else chunked
    }

    var selectedCellId by remember(history.size) {
        mutableStateOf(history.lastOrNull { it.isToday }?.id ?: history.lastOrNull()?.id)
    }
    val selectedCell = history.firstOrNull { it.id == selectedCellId }
        ?: history.lastOrNull { it.isToday }
        ?: history.lastOrNull()

    val scrollState = rememberScrollState()
    LaunchedEffect(allWeeks.size) {
        if (allWeeks.isNotEmpty()) {
            scrollState.scrollTo(scrollState.maxValue)
        }
    }

    // GitHub-exact 1:1 square cells with decoupled 2.dp micro-radius (independent of outer FrameConfig)
    val cellShape = RoundedCornerShape(2.dp)
    val copy = HabitatTheme.copy

    HabitatCard(
        modifier = modifier,
        hero = true,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.habitatHint("home_heatmap", "${streakDays}d streak"),
            ) {
                Text(
                    text = title,
                    style = HabitatTextTokens.MonoCaption.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "${streakDays}d streak",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = semantics.mutedCaption,
                )
            }
            if (showFullHistoryLink && onFullHistoryClick != null) {
                Text(
                    text = "Full History →",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { onFullHistoryClick() }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val cellSize: Dp = 13.dp
            val gap: Dp = 3.dp
            val dayLabelW: Dp = 18.dp
            val visibleWeeksFit = ((maxWidth - dayLabelW) / (cellSize + gap)).toInt().coerceAtLeast(10)
            val displayedWeeks = if (showFullHistoryLink) {
                allWeeks.takeLast(maxOf(12, minOf(visibleWeeksFit, allWeeks.size)))
            } else {
                allWeeks
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                // Fixed Mon/Wed/Fri rail
                Column(
                    modifier = Modifier
                        .width(dayLabelW)
                        .padding(top = 15.dp),
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    listOf("Mon", "", "Wed", "", "Fri", "", "").forEach { lbl ->
                        Box(
                            modifier = Modifier.size(width = dayLabelW, height = cellSize),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (lbl.isNotEmpty()) {
                                Text(
                                    text = lbl,
                                    style = HabitatTextTokens.MonoCaption.copy(fontSize = 7.sp),
                                    color = semantics.mutedCaption.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }

                // Horizontally scrollable week columns
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    // Month labels row
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        var lastMonth = ""
                        displayedWeeks.forEach { week ->
                            val firstMonth = week.firstOrNull()?.monthLabel.orEmpty()
                            val showLbl = firstMonth.isNotEmpty() && firstMonth != lastMonth
                            if (showLbl) lastMonth = firstMonth
                            Box(modifier = Modifier.width(cellSize)) {
                                if (showLbl) {
                                    Text(
                                        text = firstMonth,
                                        style = HabitatTextTokens.MonoCaption.copy(fontSize = 8.sp),
                                        color = semantics.mutedCaption,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }

                    // 7-row pixel grid
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        displayedWeeks.forEach { week ->
                            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                                for (dow in 0..6) {
                                    val cell = week.getOrNull(dow)
                                    if (cell == null) {
                                        Spacer(modifier = Modifier.size(cellSize))
                                    } else {
                                        val isSelected = cell.id == selectedCell?.id
                                        val cellColor = heatmapColorFor(
                                            level = cell.intensityLevel,
                                            baseLed = baseLed,
                                            crestLed = crestLed,
                                            isDark = feel.isDark,
                                        )
                                        val borderColor = when {
                                            isSelected -> MaterialTheme.colorScheme.onSurface
                                            cell.isToday -> crestLed.copy(alpha = 0.85f)
                                            frameCfg.socketOutline && cell.intensityLevel == 0 -> baseLed.copy(alpha = if (feel.isDark) 0.24f else 0.20f)
                                            else -> Color.Transparent
                                        }
                                        val bWidth = if (isSelected) 1.5.dp else if (cell.isToday) 1.dp else if (frameCfg.socketOutline && cell.intensityLevel == 0) 0.75.dp else 0.dp

                                        Box(
                                            modifier = Modifier
                                                .size(cellSize)
                                                .clip(cellShape)
                                                .background(cellColor, cellShape)
                                                .then(if (bWidth > 0.dp) Modifier.border(bWidth, borderColor, cellShape) else Modifier)
                                                .clickable { selectedCellId = cell.id },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Inline readout bar + Less [][][][][] More legend
        val readoutBg = semantics.cardElevated.copy(alpha = if (feel.isDark) 0.65f else 0.85f)
        val readoutShape = frameCfg.shapeFor(isCompact = true)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(readoutShape)
                .background(readoutBg, readoutShape)
                .pixelBorder(readoutShape, frameCfg.resolveBorderColor(MaterialTheme.colorScheme.onSurface, feel.isDark).copy(alpha = 0.25f), 1.dp)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (isDay1Empty && history.all { it.minutes == 0 }) {
                Text(
                    text = "Complete your first sprint to light up today.",
                    style = MaterialTheme.typography.labelSmall,
                    color = semantics.mutedCaption,
                )
            } else if (selectedCell != null) {
                Text(
                    text = "${selectedCell.dateLabel} · ${selectedCell.minutes}m · ${selectedCell.sprints} sprint${if (selectedCell.sprints == 1) "" else "s"} · +${selectedCell.goldEarned}${copy.currencyUnit}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HabitatMono,
                        fontFeatureSettings = "tnum",
                        fontSize = 10.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.width(6.dp))
            HeatmapLegend(baseLed = baseLed, crestLed = crestLed, isDark = feel.isDark, frameCfg = frameCfg)
        }
    }
}

@Composable
private fun HeatmapLegend(
    baseLed: Color,
    crestLed: Color,
    isDark: Boolean,
    frameCfg: FrameConfig,
) {
    val semantics = HabitatTheme.colors
    val shape = RoundedCornerShape(2.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
    ) {
        Text("Less", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = semantics.mutedCaption)
        (0..4).forEach { lvl ->
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(shape)
                    .background(heatmapColorFor(lvl, baseLed, crestLed, isDark), shape)
                    .then(
                        if (lvl == 0 && frameCfg.socketOutline) {
                            Modifier.border(0.5.dp, baseLed.copy(alpha = 0.25f), shape)
                        } else Modifier,
                    ),
            )
        }
        Text("More", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = semantics.mutedCaption)
    }
}

private fun heatmapColorFor(
    level: Int,
    baseLed: Color,
    crestLed: Color,
    isDark: Boolean,
): Color {
    // True 5-step luminance ramp independent of card borders
    val empty = if (isDark) Color(0xFF141917) else Color(0xFFE7EBE8)
    return when (level) {
        0 -> empty
        1 -> lerp(empty, baseLed, 0.32f)
        2 -> lerp(empty, lerp(baseLed, crestLed, 0.35f), 0.56f)
        3 -> lerp(baseLed, crestLed, 0.68f).copy(alpha = 0.88f)
        else -> crestLed
    }
}

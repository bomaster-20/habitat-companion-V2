package com.habitat.companion.feature.rpg

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.components.ContributionHeatmapCard
import com.habitat.companion.ui.components.HabitatBrandIcon
import com.habitat.companion.ui.components.HabitatCard
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.components.sheetShape
import com.habitat.companion.ui.state.CornerStyle
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.PreviewStateMode
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.copy

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileRankSheet(
    state: HabitatUiState,
    onDismiss: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val xpFraction = (state.xp.toFloat() / state.xpToNextLevel.coerceAtLeast(1)).coerceIn(0f, 1f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = semantics.sheetContainer,
        shape = LocalFrameConfig.current.sheetShape(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HabitatBrandIcon(
                        variant = state.selectedIconVariant,
                        size = 44.dp,
                    )
                    Column {
                        Text(
                            text = copy.rankForLevel(state.level),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Level ${state.level} · Companion Profile",
                            style = HabitatTextTokens.RowSubtitle,
                            color = semantics.mutedCaption,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close profile")
                }
            }

            // XP Progression Card
            HabitatCard(elevated = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Rank Progression",
                        style = HabitatTextTokens.RowTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${state.xp} / ${state.xpToNextLevel} XP",
                        style = HabitatTextTokens.MonoCaption.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                val frameConfig = LocalFrameConfig.current
                LinearProgressIndicator(
                    progress = { xpFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(frameConfig.shapeFor(isCompact = true)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = semantics.cardHighest,
                    strokeCap = if (frameConfig.cornerStyle == CornerStyle.SOFT_ROUNDED) StrokeCap.Round else StrokeCap.Butt,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = copy.rankLadderHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = semantics.mutedCaption,
                )
            }

            // Key RPG Metrics Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ProfileStatTile(
                    icon = Icons.AutoMirrored.Rounded.TrendingUp,
                    label = "${copy.stakeLabel} Win Rate",
                    value = "${state.stakeWinRatePercent}%",
                    detail = "${state.stakeWins}/${state.stakeAttempts} won",
                    modifier = Modifier.weight(1f),
                )
                ProfileStatTile(
                    icon = Icons.Rounded.Schedule,
                    label = "Lifetime Focus",
                    value = state.lifetimeFocusHours,
                    detail = "${state.todayFocusMinutes}m today",
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ProfileStatTile(
                    icon = Icons.Rounded.LocalFireDepartment,
                    label = copy.burnedLabel,
                    value = "${state.burnedGold}${copy.currencyUnit}",
                    detail = "Forfeited ${copy.stakeLabel.lowercase()}",
                    modifier = Modifier.weight(1f),
                )
                ProfileStatTile(
                    icon = Icons.Rounded.AutoAwesome,
                    label = "Current Combo",
                    value = "${state.comboMultiplier}×",
                    detail = "${state.streakDays}-day streak",
                    modifier = Modifier.weight(1f),
                )
            }

            // Expanded reusable Contribution Heatmap (24 weeks = 168 days)
            ContributionHeatmapCard(
                history = state.heatmapHistory,
                palette = state.focusPillConfig.palette,
                streakDays = state.streakDays,
                isDay1Empty = state.previewStateMode == PreviewStateMode.DAY1_EMPTY,
                maxWeeks = 24,
                showFullHistoryLink = false,
                title = "FULL FOCUS HISTORY · 24 WEEKS",
            )
        }
    }
}

@Composable
private fun ProfileStatTile(
    icon: ImageVector,
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    HabitatCard(
        modifier = modifier,
        contentPadding = PaddingValues(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = semantics.mutedCaption,
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.labelSmall,
            color = semantics.mutedCaption.copy(alpha = 0.8f),
        )
    }
}

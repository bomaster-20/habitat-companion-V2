package com.habitat.companion.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.bouncyPress
import com.habitat.companion.core.theme.metrolistGroupShape

/** Status color state for the slim 5-dot Settings Health Strip. */
enum class HealthDotState { OK, WARN, ERROR }

/** Single pill inside the slim 5-chip Settings Health Strip (`Curbox · Shizuku · Sync · Gemini · Anki`). */
data class SettingsHealthChip(
    val label: String,
    val status: HealthDotState,
    val onClick: () -> Unit,
)

/** Returns the leading icon for each of the 5 calm Settings categories. */
fun iconForSettingsCategory(category: SettingsCategory): ImageVector = when (category) {
    SettingsCategory.APPEARANCE -> Icons.Rounded.Palette
    SettingsCategory.LOCKDOWN_CURBOX -> Icons.Rounded.Shield
    SettingsCategory.STUDY_TASKS_AI -> Icons.Rounded.AutoStories
    SettingsCategory.DEVICES_SYNC -> Icons.Rounded.CloudSync
    SettingsCategory.LAYOUT_HELP_TOOLS -> Icons.Rounded.Tune
}

/**
 * Calm landing chrome for the Master-Detail Settings Hub:
 * - Header + `?` Help button
 * - Live Search bar with instant jump results
 * - Slim 5-chip live Health Strip
 * - 5 grouped category cards with tinted icon badges & 1-line live summaries
 * - Bottom footer (`Replay Guided Tour` | `Reset Dismissed Tips`)
 */
@Composable
fun SettingsLandingMasterPane(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    healthChips: List<SettingsHealthChip>,
    selectedCategory: SettingsCategory?,
    summaries: Map<SettingsCategory, String>,
    showHintsAndTips: Boolean,
    dismissedTips: Set<String>,
    onDismissTip: (String) -> Unit,
    onSelectCategory: (SettingsCategory) -> Unit,
    onOpenHelpTours: () -> Unit,
    onReplayQuickStart: () -> Unit,
    onResetTips: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    val searchMatches = SettingsSearchIndex.search(searchQuery)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header + Help button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            IconButton(
                onClick = onOpenHelpTours,
                modifier = Modifier.testTag("settings_help_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                    contentDescription = "Walkthrough Tours & Tips",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

        // Top Live Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Search settings (art, boss, curbox, anki...)") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().testTag("settings_search_input"),
        )

        // Slim 5-Chip Live Health Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .walkthroughTarget(WalkthroughTarget.SETTINGS_HEALTH_STRIP, cornerRadius = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            healthChips.forEach { chip ->
                val dotColor = when (chip.status) {
                    HealthDotState.OK -> semantics.positive
                    HealthDotState.WARN -> semantics.warning
                    HealthDotState.ERROR -> MaterialTheme.colorScheme.error
                }
                Surface(
                    onClick = chip.onClick,
                    shape = RoundedCornerShape(999.dp),
                    color = dotColor.copy(alpha = 0.12f),
                    border = BorderStroke(0.75.dp, dotColor.copy(alpha = 0.35f)),
                    modifier = Modifier.height(36.dp).testTag("settings_health_${chip.label.lowercase()}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Text(
                            text = chip.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Context Tip Banner (max 1 slim banner per screen)
        if (searchQuery.isBlank()) {
            ContextTipBanner(
                tipId = SettingHintCatalog.TIP_SETTINGS,
                showHintsAndTips = showHintsAndTips,
                dismissedTips = dismissedTips,
                onDismiss = onDismissTip,
            )
        }

        // Search Results OR 5 Calm Grouped Category Cards
        if (searchQuery.isNotBlank()) {
            if (searchMatches.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(tuning.cardCornerDp),
                    color = semantics.cardElevated,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No matching settings for \"$searchQuery\". Try: boss, art, curbox, icon, delay, anki, sync, or walkthrough.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    searchMatches.forEachIndexed { idx, entry ->
                        Surface(
                            onClick = {
                                onSelectCategory(entry.category)
                                onSearchChange("")
                            },
                            shape = metrolistGroupShape(idx, searchMatches.size, tuning.cardCornerDp.coerceAtMost(20.dp), tuning.innerGroupCornerDp),
                            color = semantics.cardElevated,
                            modifier = Modifier.fillMaxWidth().testTag("settings_search_result_${entry.id}"),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = iconForSettingsCategory(entry.category),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    )
                                    Text(
                                        text = "${entry.category.shortTitle} · ${entry.description}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantics.mutedCaption,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Open ${entry.title}",
                                    tint = semantics.mutedCaption,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                SettingsCategory.entries.forEachIndexed { idx, category ->
                    val isSelected = selectedCategory == category
                    val iconTint = when (category) {
                        SettingsCategory.APPEARANCE -> MaterialTheme.colorScheme.primary
                        SettingsCategory.LOCKDOWN_CURBOX -> semantics.positive
                        SettingsCategory.STUDY_TASKS_AI -> MaterialTheme.colorScheme.tertiary
                        SettingsCategory.DEVICES_SYNC -> MaterialTheme.colorScheme.secondary
                        SettingsCategory.LAYOUT_HELP_TOOLS -> semantics.warning
                    }
                    Surface(
                        onClick = { onSelectCategory(category) },
                        shape = metrolistGroupShape(idx, SettingsCategory.entries.size, tuning.cardCornerDp.coerceAtMost(22.dp), 8.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else semantics.cardElevated,
                        border = if (isSelected) BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .bouncyPress(onClick = { onSelectCategory(category) })
                            .testTag("settings_category_${category.name.lowercase()}"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(iconTint.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = iconForSettingsCategory(category),
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = category.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = summaries[category].orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantics.mutedCaption,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Open ${category.title}",
                                tint = semantics.mutedCaption,
                            )
                        }
                    }
                }
            }
        }

        // Slim footer: Replay Guided Tour | Reset Dismissed Tips
        Surface(
            shape = RoundedCornerShape(tuning.cardCornerDp.coerceAtMost(18.dp)),
            color = semantics.cardSolid,
            border = BorderStroke(0.75.dp, semantics.subtleBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                TextButton(
                    onClick = onReplayQuickStart,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("settings_footer_replay_tour"),
                ) {
                    Icon(Icons.Rounded.Explore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Replay Guided Tour", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(22.dp)
                        .background(semantics.subtleBorder),
                )
                TextButton(
                    onClick = onResetTips,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("settings_footer_reset_tips"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reset Tips", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Crisp drill-down sub-screen header + collapsible 1-sentence plain-English purpose banner. */
@Composable
fun SettingsSubscreenHeader(
    category: SettingsCategory,
    showBackButton: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (showBackButton) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_subscreen_back"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Settings",
                    )
                }
            }
            Text(
                text = category.title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = category.purposeBanner,
                style = MaterialTheme.typography.bodySmall,
                color = semantics.mutedCaption,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
    }
}

/** Default-collapsed accordion keeping technical controls out of everyday Settings flow. */
@Composable
fun SettingsAdvancedAccordion(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            onClick = onToggle,
            shape = RoundedCornerShape(tuning.cardCornerDp.coerceAtMost(18.dp)),
            color = semantics.cardSolid,
            border = BorderStroke(0.75.dp, semantics.subtleBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    tint = semantics.mutedCaption,
                )
            }
        }
        AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                content()
            }
        }
    }
}

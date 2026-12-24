package com.habitat.companion.feature.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.habitat.companion.ui.components.HabitatExpressiveSwitch

/** Live health indicator state for the slim 5-chip Settings strip. */
enum class HealthChipTone {
    GOOD,
    WARN,
    ERROR,
}

data class SettingsMasterHealthChip(
    val label: String,
    val tone: HealthChipTone,
    val onClick: () -> Unit,
)

/** Data summary for one of the 5 grouped Master Dashboard category cards. */
data class SettingsCategoryCardData(
    val id: SettingsCategoryId,
    val summary: String,
    val icon: ImageVector,
    val badge: String? = null,
    val badgeWarn: Boolean = false,
)

/**
 * Calm Master-Detail Settings Landing view (Vivaldi / iOS / One UI / Metrolist clarity).
 * Contains: Header + `?` Help button, top Search Bar with live jump results, slim 5-chip
 * Live Health Strip, 5 grouped category cards with 1-line live summaries, and Tour/Tips footer.
 */
@Composable
fun SettingsMasterLanding(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    healthChips: List<SettingsMasterHealthChip>,
    categories: List<SettingsCategoryCardData>,
    selectedCategory: SettingsCategoryId?,
    onSelectCategory: (SettingsCategoryId, String?) -> Unit,
    onOpenHelpSheet: () -> Unit,
    onReplayQuickTour: () -> Unit,
    onResetTips: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    val cardCorner = tuning.cardCornerDp.coerceAtLeast(18.dp)
    val searchResults = remember(searchQuery) { SettingsSearchCatalog.search(searchQuery) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header + Help (?) button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Calm control hub for your phone & tablet",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantics.mutedCaption,
                )
            }
            IconButton(
                onClick = onOpenHelpSheet,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("settings_help_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                    contentDescription = "Guided tours and tips",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

        // Slim dismissible Settings tip (max 1 per tab)
        ContextTipBanner(
            tipId = ContextTipIds.SETTINGS_SEARCH,
            text = "Search any setting by keyword, or tap a colored health chip to jump straight to what needs attention.",
        )

        // Top Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Search settings (art, boss, curbox, anki, sync…)") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchChange("") },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().testTag("settings_search_input"),
        )

        // Instant Search Results Dropdown
        if (searchQuery.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(cardCorner),
                color = semantics.cardElevated,
                border = BorderStroke(0.75.dp, semantics.subtleBorder),
                modifier = Modifier.fillMaxWidth().testTag("settings_search_results"),
            ) {
                if (searchResults.isEmpty()) {
                    Text(
                        text = "No settings matched \"$searchQuery\". Try \"art\", \"curbox\", \"sync\", or \"tips\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                        modifier = Modifier.padding(16.dp),
                    )
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        searchResults.forEachIndexed { idx, hit ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        onSearchChange("")
                                        onSelectCategory(hit.category, hit.highlightKey)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("search_hit_${hit.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = hit.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${hit.category.title} · ${hit.description}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantics.mutedCaption,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = semantics.mutedCaption,
                                )
                            }
                            if (idx < searchResults.lastIndex) {
                                HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }
        }

        // Slim 5-Chip Live Health Strip (Curbox · Shizuku · Sync · Gemini · Anki) — wraps cleanly with zero clipping
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .walkthroughTarget(WalkthroughTarget.CURBOX_HEALTH_CHIP, cornerRadius = 16.dp, padding = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            healthChips.forEach { chip ->
                val dotColor = when (chip.tone) {
                    HealthChipTone.GOOD -> semantics.positive
                    HealthChipTone.WARN -> semantics.warning
                    HealthChipTone.ERROR -> semantics.danger
                }
                Surface(
                    onClick = chip.onClick,
                    shape = RoundedCornerShape(999.dp),
                    color = dotColor.copy(alpha = 0.12f),
                    border = BorderStroke(0.75.dp, dotColor.copy(alpha = 0.36f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(40.dp)
                        .testTag("settings_health_${chip.label.lowercase()}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Text(
                            text = chip.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // 5 Generous Grouped Category Cards
        Surface(
            shape = RoundedCornerShape(cardCorner),
            color = semantics.cardElevated,
            border = BorderStroke(0.75.dp, semantics.subtleBorder.copy(alpha = 0.8f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                categories.forEachIndexed { idx, cat ->
                    val isSelected = selectedCategory == cat.id
                    val bg by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Color.Transparent,
                        label = "catSelectBg",
                    )
                    val tourMod = when (cat.id) {
                        SettingsCategoryId.APPEARANCE_FEEL ->
                            Modifier.walkthroughTarget(WalkthroughTarget.SETTINGS_APPEARANCE_CARD, cornerRadius = 14.dp, padding = 2.dp)
                        else -> Modifier
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bg)
                            .then(tourMod)
                            .minimumInteractiveComponentSize()
                            .clickable { onSelectCategory(cat.id, null) }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("settings_cat_${cat.id.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = if (isSelected) 0.22f else 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = cat.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = cat.id.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!cat.badge.isNullOrBlank()) {
                                    val bColor = if (cat.badgeWarn) semantics.warning else semantics.positive
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = bColor.copy(alpha = 0.16f),
                                    ) {
                                        Text(
                                            text = cat.badge,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = HabitatMono,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = bColor,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = cat.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = semantics.mutedCaption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Open ${cat.id.title}",
                            tint = semantics.mutedCaption,
                        )
                    }
                    if (idx < categories.lastIndex) {
                        HorizontalDivider(
                            color = semantics.subtleBorder.copy(alpha = 0.55f),
                            modifier = Modifier.padding(start = 70.dp),
                        )
                    }
                }
            }
        }

        // Calm Footer: Replay Guided Tour | Reset Dismissed Tips
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onReplayQuickTour,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_footer_replay_tour"),
            ) {
                Text("Replay Guided Tour")
            }
            Text("·", color = semantics.mutedCaption, modifier = Modifier.padding(horizontal = 6.dp))
            TextButton(
                onClick = onResetTips,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_footer_reset_tips"),
            ) {
                Text("Reset Dismissed Tips")
            }
        }
    }
}

/** Clean drill-down header with `← Back` (on compact screens) and 1-sentence purpose banner. */
@Composable
fun SettingsDetailHeader(
    category: SettingsCategoryId,
    showBackButton: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (showBackButton) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_detail_back"),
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = category.purpose,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

/** Reusable Guided Tours & Inline Tips card (used inside Layout, Help & Tools). */
@Composable
fun GuidedToursAndTipsCard(
    showHintsAndTips: Boolean,
    dismissedCount: Int,
    onToggleHints: (Boolean) -> Unit,
    onStartTour: (WalkthroughTourId) -> Unit,
    onResetTips: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    Surface(
        shape = RoundedCornerShape(tuning.cardCornerDp.coerceAtLeast(16.dp)),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, semantics.subtleBorder.copy(alpha = 0.7f)),
        modifier = modifier.fillMaxWidth().testTag("settings_tours_tips_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(
                    text = "Guided Tours & Tips",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Show Hints & Contextual Tips", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text(
                        text = if (dismissedCount == 0) "All tip banners active" else "$dismissedCount dismissed banner(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                    )
                }
                HabitatExpressiveSwitch(
                    checked = showHintsAndTips,
                    onCheckedChange = onToggleHints,
                    modifier = Modifier.testTag("settings_toggle_hints"),
                )
            }
            OutlinedButton(
                onClick = onResetTips,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_reset_tips_button"),
            ) {
                Text("Reset Dismissed Tips")
            }
            HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.6f))
            WalkthroughTourId.entries.forEach { tour ->
                Surface(
                    onClick = { onStartTour(tour) },
                    shape = RoundedCornerShape(12.dp),
                    color = semantics.cardSolid,
                    border = BorderStroke(0.75.dp, semantics.subtleBorder),
                    modifier = Modifier.fillMaxWidth().testTag("start_tour_${tour.name.lowercase()}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tour.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                            Text(tour.subtitle, style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Start ${tour.title}", tint = semantics.mutedCaption)
                    }
                }
            }
        }
    }
}

/** Modal bottom sheet launched from the `?` Help button in the Settings header. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsHelpToursSheet(
    showHintsAndTips: Boolean,
    dismissedCount: Int,
    onToggleHints: (Boolean) -> Unit,
    onStartTour: (WalkthroughTourId) -> Unit,
    onResetTips: () -> Unit,
    onDismiss: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = semantics.cardElevated,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Tours & Helpful Tips",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            GuidedToursAndTipsCard(
                showHintsAndTips = showHintsAndTips,
                dismissedCount = dismissedCount,
                onToggleHints = onToggleHints,
                onStartTour = { tour ->
                    onDismiss()
                    onStartTour(tour)
                },
                onResetTips = onResetTips,
            )
        }
    }
}

/** Default icons for the 6 Master Dashboard category cards. */
fun SettingsCategoryId.defaultIcon(): ImageVector = when (this) {
    SettingsCategoryId.APPEARANCE_FEEL -> Icons.Rounded.Palette
    SettingsCategoryId.GESTURES_MOTION -> Icons.Rounded.TouchApp
    SettingsCategoryId.LOCKDOWN_CURBOX -> Icons.Rounded.Lock
    SettingsCategoryId.STUDY_TASKS_AI -> Icons.Rounded.School
    SettingsCategoryId.DEVICES_SYNC -> Icons.Rounded.CloudSync
    SettingsCategoryId.LAYOUT_HELP_TOOLS -> Icons.Rounded.DashboardCustomize
}

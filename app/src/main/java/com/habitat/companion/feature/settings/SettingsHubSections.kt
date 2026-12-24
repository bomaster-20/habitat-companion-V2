package com.habitat.companion.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.MotionCalibration
import com.habitat.companion.core.theme.ButtonPhysicsRole
import com.habitat.companion.core.theme.habitatButtonPhysics
import com.habitat.companion.core.theme.metrolistGroupShape
import com.habitat.companion.feature.lockdown.TimeBankHeroCard
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel

/**
 * 6 clean segmented Settings sub-tabs separating customization, layout order, locking,
 * study/AI, cross-device sync, and diagnostics with zero giant scroll walls.
 */
enum class SettingsSegmentTab(
    val label: String,
    val keywords: List<String>,
) {
    CUSTOMIZATION(
        label = "Customization",
        keywords = listOf("theme", "preview", "art", "clean", "icon", "reroll", "motion", "bounce", "morph", "boss", "challenges", "codex", "roundness", "vibrancy", "density"),
    ),
    LAYOUT(
        label = "Layout",
        keywords = listOf("tab", "order", "reorder", "hide", "show", "boss", "challenges", "home", "more", "tasks", "shop", "reset"),
    ),
    LOCK_CURBOX(
        label = "Lock & Curbox",
        keywords = listOf("curbox", "wizard", "lock", "shizuku", "permission", "api", "reducers", "group", "sync", "test"),
    ),
    STUDY_AI(
        label = "Study & AI",
        keywords = listOf("anki", "gemini", "ai", "proof", "photo", "calendar", "tasks", "delay"),
    ),
    SYNC_BACKUP(
        label = "Sync & Backup",
        keywords = listOf("sync", "backup", "drive", "saf", "lan", "pairing", "theme", "appearance", "export", "import"),
    ),
    DIAGNOSTICS(
        label = "Diagnostics",
        keywords = listOf("diag", "log", "report", "ledger", "checksum", "sandbox", "version", "walkthrough"),
    ),
    ;

    companion object {
        fun search(query: String): List<SettingsSegmentTab> {
            val q = query.trim().lowercase()
            if (q.isEmpty()) return entries
            return entries.filter { tab ->
                tab.label.lowercase().contains(q) || tab.keywords.any { it.contains(q) || q.contains(it) }
            }
        }
    }
}

/** Live status badge data rendered in the 5-pill Health Strip (`Curbox | Shizuku | Sync | Gemini | Anki`). */
data class SettingsHealthPill(
    val label: String,
    val ok: Boolean,
    val onClick: () -> Unit,
)

/**
 * Persistent top live Search bar + 5-pill Health Strip + Segmented 6-tab bar.
 */
@Composable
fun SettingsTopCommandBar(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedSegment: SettingsSegmentTab,
    onSelectSegment: (SettingsSegmentTab) -> Unit,
    healthPills: List<SettingsHealthPill>,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Search settings (boss, curbox, icon, reroll, preview...)") },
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

        // 5-pill Health Strip
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            healthPills.forEach { pill ->
                val tint = if (pill.ok) semantics.positive else semantics.warning
                Surface(
                    onClick = pill.onClick,
                    shape = RoundedCornerShape(999.dp),
                    color = tint.copy(alpha = 0.14f),
                    border = BorderStroke(0.75.dp, tint.copy(alpha = 0.40f)),
                    modifier = Modifier.height(32.dp).testTag("settings_health_${pill.label.lowercase()}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = if (pill.ok) "● ${pill.label}" else "○ ${pill.label}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = tint,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Segmented 6-sub-tab pills
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SettingsSegmentTab.search(searchQuery).forEach { tab ->
                FilterChip(
                    selected = selectedSegment == tab,
                    onClick = { onSelectSegment(tab) },
                    label = { Text(tab.label, maxLines = 1) },
                    modifier = Modifier.height(48.dp).testTag("settings_segment_${tab.name.lowercase()}"),
                )
            }
        }
    }
}

/**
 * Pinned collapsible Truth-Locked Live Preview sharing the exact same [TimeBankHeroCard] composable
 * rendered on `Home` (`LockCommandScreen`). Zero preview drift possible!
 */
@Composable
fun PinnedCustomizationPreviewBanner(
    state: HabitatUiState,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current

    Surface(
        shape = RoundedCornerShape(tuning.cardCornerDp),
        color = semantics.cardSolid,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("settings_pinned_preview"),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "LIVE HOME PREVIEW · ${if (state.bumTimeShowArt) "With Art" else "Clean"}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HabitatMono,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
                TextButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.height(48.dp).testTag("settings_preview_toggle"),
                ) {
                    Text(if (expanded) "Hide Preview" else "Show Preview")
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                val resolvedArt = com.habitat.companion.ui.state.resolveHomeCardArtwork(
                    source = state.homeCardArtSource,
                    selectedFocusArtwork = state.focusPillConfig.focusArtworkId,
                    challengesBossesEnabled = false,
                    weeklyBossId = null,
                )
                TimeBankHeroCard(
                    bankedMinutes = 65,
                    piggyBankMinutes = 40,
                    earnedTodayMinutes = 90,
                    isUnlocked = false,
                    showArt = state.bumTimeShowArt,
                    isDark = isDark,
                    reduceMotion = state.effectiveReduceMotion,
                    slotAssetKey = resolvedArt.assetKey,
                    focusArtworkId = resolvedArt.focusArtworkId,
                    artworkLabel = resolvedArt.displayLabel,
                    compactPreview = true,
                )
            }
        }
    }
}

/**
 * Stage 1 & 2 expressive motion + Home Bum Time Card (`With Art | Clean`) + Bosses control group
 * (Entry Point B of the 3 explicit 1-tap Boss re-add entry points!).
 */
@Composable
fun ExpressiveMotionAndHomeCardSection(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    challengesAndBossesEnabled: Boolean,
    onToggleChallengesAndBosses: (Boolean) -> Unit,
    onOpenBossCodex: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    val activeCal = MotionCalibration.fromName(state.motionCalibration)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Card 1: Bum Time Card Art Toggle
        Surface(
            shape = metrolistGroupShape(0, 3, tuning.cardCornerDp, tuning.innerGroupCornerDp),
            color = semantics.cardElevated,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Home Bum Time Card",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.bumTimeShowArt,
                        onClick = { viewModel.setBumTimeShowArt(true) },
                        label = { Text("With Art") },
                        modifier = Modifier.height(48.dp).testTag("home_card_with_art"),
                    )
                    FilterChip(
                        selected = !state.bumTimeShowArt,
                        onClick = { viewModel.setBumTimeShowArt(false) },
                        label = { Text("Clean (No Art)") },
                        modifier = Modifier.height(48.dp).testTag("home_card_clean"),
                    )
                }
            }
        }

        // Card 2: Expressive Motion Calibration + Real Sliders
        Surface(
            shape = metrolistGroupShape(1, 3, tuning.cardCornerDp, tuning.innerGroupCornerDp),
            color = semantics.cardElevated,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Motion & Shape Physics",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MotionCalibration.entries.forEach { cal ->
                        FilterChip(
                            selected = activeCal == cal,
                            onClick = { viewModel.setMotionCalibration(cal) },
                            label = { Text(cal.label, maxLines = 1) },
                            modifier = Modifier.height(48.dp).testTag("motion_cal_${cal.name.lowercase()}"),
                        )
                    }
                }
                TuningSlider("Bounce Intensity", state.bounceIntensity) { viewModel.setBounceIntensity(it) }
                TuningSlider("Shape Morph Amount", state.shapeMorphAmount) { viewModel.setShapeMorphAmount(it) }
                TuningSlider("Color Vibrancy", state.colorVibrancy) { viewModel.setColorVibrancy(it) }
                TuningSlider("Corner Roundness", state.cornerRoundness) { viewModel.setCornerRoundness(it) }
            }
        }

        // Card 3: Entry Point B — Challenges & 52 Weekly Bosses
        Surface(
            shape = metrolistGroupShape(2, 3, tuning.cardCornerDp, tuning.innerGroupCornerDp),
            color = semantics.cardElevated,
            modifier = Modifier.fillMaxWidth().testTag("settings_boss_visibility_card"),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Challenges & 52 Weekly Bosses",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = if (challengesAndBossesEnabled) "Visible in More tab" else "Hidden — all progress preserved",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                    Switch(
                        checked = challengesAndBossesEnabled,
                        onCheckedChange = onToggleChallengesAndBosses,
                        modifier = Modifier.testTag("toggle_challenges_and_bosses"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Show Boss Card on Home", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = state.showBossCardOnHome && challengesAndBossesEnabled,
                        enabled = challengesAndBossesEnabled,
                        onCheckedChange = { viewModel.setShowBossCardOnHome(it) },
                        modifier = Modifier.testTag("toggle_boss_card_on_home"),
                    )
                }
                OutlinedButton(
                    onClick = onOpenBossCodex,
                    modifier = Modifier.fillMaxWidth().height(48.dp).habitatButtonPhysics(role = ButtonPhysicsRole.SECONDARY).testTag("open_boss_codex_button"),
                ) {
                    Text("Open Boss Codex")
                }
            }
        }
    }
}

/**
 * Stage 5 Reorderable Layout editor (tabs, More sections, Home sections) +
 * Entry Point C for impossible-to-lose Boss Menu Re-Add!
 */
@Composable
fun LayoutReorderSettingsSection(
    layoutState: LayoutOrderState,
    challengesAndBossesEnabled: Boolean,
    showBossCardOnHome: Boolean,
    onMoveTab: (String, Int) -> Unit,
    onToggleTabVisible: (String) -> Unit,
    onMoveMoreSection: (String, Int) -> Unit,
    onRestoreBossesEverywhere: () -> Unit,
    onResetLayout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    val bossVisibility = ModuleVisibilityCoordinator.computeBossVisibility(
        globalChallengesEnabled = challengesAndBossesEnabled,
        layout = layoutState,
        showBossCardOnHome = showBossCardOnHome,
    )

    Column(
        modifier = modifier.fillMaxWidth().testTag("layout_reorder_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Entry Point C: Explicit Boss Menu Re-Add status row
        Surface(
            shape = RoundedCornerShape(tuning.cardCornerDp),
            color = if (bossVisibility.isFullyVisible) semantics.positiveContainer else semantics.warningContainer,
            modifier = Modifier.fillMaxWidth().testTag("layout_boss_restore_card"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Challenges & Bosses",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (bossVisibility.isFullyVisible) semantics.onPositiveContainer else semantics.onWarningContainer,
                    )
                    Text(
                        text = bossVisibility.statusBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (bossVisibility.isFullyVisible) semantics.onPositiveContainer else semantics.onWarningContainer,
                    )
                }
                if (!bossVisibility.isFullyVisible) {
                    OutlinedButton(
                        onClick = onRestoreBossesEverywhere,
                        modifier = Modifier.height(48.dp).testTag("layout_enable_bosses_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Enable & Add")
                    }
                }
            }
        }

        // Bottom Bar / Rail Tab Order
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "Navigation Tabs (Settings cannot be hidden)",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(bottom = 4.dp),
            )
            layoutState.tabOrder.forEachIndexed { idx, key ->
                val isProtected = key == LayoutOrderState.PROTECTED_TAB_SETTINGS
                val visible = layoutState.isTabVisible(key)
                ReorderRow(
                    title = LayoutOrderState.tabLabel(key),
                    subtitle = if (isProtected) "Protected" else if (visible) "Visible" else "Hidden",
                    shapeIndex = idx,
                    shapeCount = layoutState.tabOrder.size,
                    canMoveUp = idx > 0,
                    canMoveDown = idx < layoutState.tabOrder.lastIndex,
                    visible = visible,
                    toggleEnabled = !isProtected,
                    onMoveUp = { onMoveTab(key, -1) },
                    onMoveDown = { onMoveTab(key, +1) },
                    onToggleVisible = { onToggleTabVisible(key) },
                )
            }
        }

        // More Hub Sub-Section Order
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "More Hub Section Order",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(bottom = 4.dp),
            )
            layoutState.moreSectionOrder.forEachIndexed { idx, key ->
                ReorderRow(
                    title = LayoutOrderState.moreSectionLabel(key),
                    subtitle = if (key == ModuleVisibilityCoordinator.CHALLENGES_KEY && !challengesAndBossesEnabled) "Off globally" else "Position ${idx + 1}",
                    shapeIndex = idx,
                    shapeCount = layoutState.moreSectionOrder.size,
                    canMoveUp = idx > 0,
                    canMoveDown = idx < layoutState.moreSectionOrder.lastIndex,
                    visible = true,
                    toggleEnabled = false,
                    onMoveUp = { onMoveMoreSection(key, -1) },
                    onMoveDown = { onMoveMoreSection(key, +1) },
                    onToggleVisible = {},
                )
            }
        }

        OutlinedButton(
            onClick = onResetLayout,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("layout_reset_default_button"),
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Reset Default Layout")
        }
    }
}

@Composable
private fun ReorderRow(
    title: String,
    subtitle: String,
    shapeIndex: Int,
    shapeCount: Int,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    visible: Boolean,
    toggleEnabled: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleVisible: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    Surface(
        shape = metrolistGroupShape(shapeIndex, shapeCount, tuning.cardCornerDp.coerceAtMost(20.dp), tuning.innerGroupCornerDp),
        color = semantics.cardElevated,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = semantics.mutedCaption,
                )
            }
            IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move $title up", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move $title down", modifier = Modifier.size(18.dp))
            }
            if (toggleEnabled) {
                IconButton(onClick = onToggleVisible) {
                    Icon(
                        imageVector = if (visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = if (visible) "Hide $title" else "Show $title",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TuningSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.labelMedium)
            Text(
                text = "${(value * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

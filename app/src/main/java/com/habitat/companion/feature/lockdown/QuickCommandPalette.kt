package com.habitat.companion.feature.lockdown

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ViewCompact
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.habitatPress
import com.habitat.companion.ui.components.pixelBorder
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.HomeSpotlightMode
import com.habitat.companion.feature.rpg.RiteCatalog
import com.habitat.companion.ui.state.ThemeTone
import com.habitat.companion.ui.state.UiDensity
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.copy

private data class PaletteAction(
    val id: String,
    val title: String,
    val subtitle: String,
    val group: String,
    val icon: ImageVector,
    val onRun: () -> Unit,
)

@Composable
fun QuickCommandPalette(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    onJumpToTab: (HabitatTabId) -> Unit,
    onDismiss: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val frameCfg = LocalFrameConfig.current
    val clipboard = LocalClipboardManager.current
    var query by remember { mutableStateOf("") }

    val actions = remember(state.themeTone, state.homeSpotlightMode, state.uiDensity, state.navigationConfig.activeTabs) {
        buildList {
            // All 7 tabs (even hidden tabs reachable!)
            HabitatTabId.entries.forEach { tab ->
                val isVisible = state.navigationConfig.hasTab(tab)
                add(
                    PaletteAction(
                        id = "tab_${tab.name}",
                        title = "Open ${copy.tabLabel(tab)}",
                        subtitle = if (isVisible) "Tab visible in bar" else "Hidden tab · opens via sheet",
                        group = "Navigate",
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        onRun = {
                            if (isVisible) {
                                onJumpToTab(tab)
                            } else {
                                when (tab) {
                                    HabitatTabId.BOSS -> viewModel.setShowBossSheet(true)
                                    HabitatTabId.TREE -> viewModel.setShowTreeSheet(true)
                                    HabitatTabId.LEDGER -> viewModel.setShowLedgerSheet(true)
                                    else -> onJumpToTab(HabitatTabId.SETTINGS)
                                }
                            }
                            onDismiss()
                        },
                    ),
                )
            }
            // Quick actions
            add(
                PaletteAction(
                    id = "randomize",
                    title = "Randomize Whole App",
                    subtitle = "Roll a fresh WCAG-safe seed & replay art",
                    group = "Quick Actions",
                    icon = Icons.Rounded.Casino,
                    onRun = {
                        viewModel.rollRandomTheme()
                        onDismiss()
                    },
                ),
            )
            add(
                PaletteAction(
                    id = "replay_art",
                    title = "Replay Art Animation",
                    subtitle = "1.4s scatter-to-target particle assemble",
                    group = "Quick Actions",
                    icon = Icons.Rounded.Replay,
                    onRun = {
                        viewModel.triggerReplayArtAnimation()
                        onDismiss()
                    },
                ),
            )
            add(
                PaletteAction(
                    id = "toggle_tone",
                    title = "Toggle Theme Tone",
                    subtitle = "Switch between Standard & Abyssal Archive",
                    group = "Quick Actions",
                    icon = Icons.Rounded.DarkMode,
                    onRun = {
                        val next = if (state.themeTone == ThemeTone.STANDARD) ThemeTone.ABYSSAL_ARCHIVE else ThemeTone.STANDARD
                        viewModel.setThemeTone(next)
                        onDismiss()
                    },
                ),
            )
            add(
                PaletteAction(
                    id = "cycle_spotlight",
                    title = "Cycle Home Spotlight",
                    subtitle = "Current: ${state.homeSpotlightMode.label}",
                    group = "Quick Actions",
                    icon = Icons.Rounded.DashboardCustomize,
                    onRun = {
                        val vals = HomeSpotlightMode.entries
                        val next = vals[(state.homeSpotlightMode.ordinal + 1) % vals.size]
                        viewModel.setHomeSpotlightMode(next)
                        onDismiss()
                    },
                ),
            )
            add(
                PaletteAction(
                    id = "parry_urge",
                    title = "Log ${copy.urgeParryLabel}",
                    subtitle = "PREVIEW_ONLY · +1 block & XP",
                    group = "Quick Actions",
                    icon = Icons.Rounded.Shield,
                    onRun = {
                        viewModel.recordUrgeParry()
                        onDismiss()
                    },
                ),
            )
            add(
                PaletteAction(
                    id = "park_thought",
                    title = "Park Thought",
                    subtitle = "Save distraction note for post-session",
                    group = "Quick Actions",
                    icon = Icons.Rounded.EditNote,
                    onRun = {
                        viewModel.setShowParkThoughtSheet(true)
                        onDismiss()
                    },
                ),
            )
            add(
                PaletteAction(
                    id = "toggle_density",
                    title = "Toggle Compact Density",
                    subtitle = "Current: ${state.uiDensity.label}",
                    group = "Quick Actions",
                    icon = Icons.Rounded.ViewCompact,
                    onRun = {
                        val next = if (state.uiDensity == UiDensity.REGULAR) UiDensity.COMPACT else UiDensity.REGULAR
                        viewModel.setUiDensity(next)
                        onDismiss()
                    },
                ),
            )
            add(
                PaletteAction(
                    id = "copy_theme_code",
                    title = "Copy Theme Code",
                    subtitle = "HABITAT_THEME_V1:{...} JSON to clipboard",
                    group = "Quick Actions",
                    icon = Icons.Rounded.ContentCopy,
                    onRun = {
                        val code = viewModel.exportCurrentThemeCode()
                        clipboard.setText(AnnotatedString(code))
                        viewModel.emitSnackbar("Copied ${state.lastSeedCode} JSON theme code")
                        onDismiss()
                    },
                ),
            )
            // All 5 Rites
            RiteCatalog.all.forEach { rite ->
                val profileLabel = if (rite.requiresStrict) "Strict" else "Study"
                add(
                    PaletteAction(
                        id = "rite_${rite.name}",
                        title = "Arm ${RiteCatalog.displayName(rite, state.themeTone)}",
                        subtitle = "${rite.durationMinutes}m · $profileLabel",
                        group = copy.ritualsLabel,
                        icon = Icons.Rounded.AutoAwesome,
                        onRun = {
                            viewModel.armRite(rite)
                            onDismiss()
                        },
                    ),
                )
            }
        }
    }

    val filtered = remember(actions, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) actions else actions.filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.group.lowercase().contains(q)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(semantics.canvas.copy(alpha = 0.72f))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 16.dp, vertical = 48.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            val shape = frameCfg.shapeFor(isHero = true)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = 540.dp)
                    .clip(shape)
                    .background(semantics.sheetContainer)
                    .pixelBorder(shape, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), 1.25.dp)
                    .clickable(enabled = false) {}
                    .padding(14.dp)
                    .testTag("quick_command_palette"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Quick Command Palette",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close command palette")
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Jump to tab, Rite, randomize, copy theme...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("command_palette_search"),
                )

                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filtered, key = { it.id }, contentType = { "command_action" }) { action ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .habitatPress(
                                    shape = frameCfg.shapeFor(isCompact = true),
                                    backgroundColor = semantics.cardElevated,
                                    onClick = action.onRun,
                                )
                                .border(0.75.dp, semantics.subtleBorder, frameCfg.shapeFor(isCompact = true))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = action.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = action.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantics.mutedCaption,
                                )
                            }
                            Text(
                                text = action.group.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                                color = semantics.mutedCaption,
                            )
                        }
                    }
                }
            }
        }
    }
}

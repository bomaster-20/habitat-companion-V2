package com.habitat.companion.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.components.ExpressiveButtonGroup
import com.habitat.companion.ui.components.ExpressiveOption
import com.habitat.companion.ui.components.HabitatCard
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.SectionHeader
import com.habitat.companion.ui.components.SwitchRow
import com.habitat.companion.ui.components.habitatPress
import com.habitat.companion.ui.components.pixelBorder
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.state.BestiaryFilter
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.NavBarPosition
import com.habitat.companion.ui.state.UiDensity
import com.habitat.companion.core.theme.AppThemeRandomizer
import com.habitat.companion.core.theme.BossThemeProfiles
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme

@Composable
fun BossThemesTabContent(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val compactShape = LocalFrameConfig.current.shapeFor(isCompact = true)
    val cardShape = LocalFrameConfig.current.shapeFor()
    var filter by remember { mutableStateOf(BestiaryFilter.ALL) }

    val entries = remember(filter) { BossCatalog.filtered(filter) }

    SectionHeader(title = "BOSS THEMES (30 DISTINCT PALETTES)")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BestiaryFilter.entries.forEach { f ->
            val selected = filter == f
            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .habitatPress(
                        shape = compactShape,
                        backgroundColor = if (selected) MaterialTheme.colorScheme.primary else semantics.cardElevated,
                        onClick = { filter = f },
                    )
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = f.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HabitatMono,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }

    if (state.customPalette != null) {
        HabitatPillButton(
            onClick = { viewModel.clearCustomPalette() },
            containerColor = semantics.cardElevated,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Restore Default Preset Colors")
        }
    }

    entries.chunked(2).forEach { pair ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            pair.forEach { entry ->
                val profile = BossThemeProfiles.forBoss(entry.bossId)
                val pal = profile.toCustomHexPalette()
                val isApplied = state.customPalette?.canvasHex == pal.canvasHex && state.customPalette.primaryHex == pal.primaryHex
                val swatchBorder = Color(pal.textHex).copy(alpha = 0.22f)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .habitatPress(
                            shape = cardShape,
                            backgroundColor = Color(pal.surfaceHex),
                            onClick = { viewModel.applyBossTheme(entry.bossId) },
                        )
                        .pixelBorder(
                            cardShape,
                            if (isApplied) Color(pal.primaryHex) else swatchBorder,
                            if (isApplied) 2.dp else 1.dp,
                        )
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(pal.canvasHex)).border(0.75.dp, swatchBorder, CircleShape))
                            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(pal.primaryHex)))
                            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(pal.secondaryHex)))
                        }
                        if (isApplied) {
                            Icon(Icons.Rounded.Check, contentDescription = "Active", tint = Color(pal.primaryHex), modifier = Modifier.size(14.dp))
                        }
                    }
                    Text(
                        text = profile.themeName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color(pal.textHex),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${entry.tier.label} · ${profile.cornerStyle.shortLabel}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                        color = Color(pal.textHex).copy(alpha = 0.7f),
                        maxLines = 1,
                    )
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .habitatPress(
                                shape = compactShape,
                                backgroundColor = Color(pal.primaryHex).copy(alpha = 0.16f),
                                onClick = { viewModel.scheduleNextWeekBossTheme(entry.index) },
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        val scheduled = state.scheduledNextWeekBossIndex == entry.index
                        Text(
                            text = if (scheduled) "Next Week ✓" else "Schedule Next",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.SemiBold),
                            color = Color(pal.primaryHex),
                        )
                    }
                }
            }
            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun RandomizerTabContent(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val compactShape = LocalFrameConfig.current.shapeFor(isCompact = true)
    val clipboard = LocalClipboardManager.current
    var seedInput by remember { mutableStateOf(state.lastSeedCode) }
    var importText by remember { mutableStateOf("") }

    val activePal = state.customPalette ?: BossThemeProfiles.forBoss(BossCatalog.byIndex(state.bossSlotIndex).bossId).toCustomHexPalette()
    val wcagRatio = AppThemeRandomizer.contrastRatio(Color(activePal.textHex), Color(activePal.surfaceHex))

    SectionHeader(title = "THEME RANDOMIZER & SEED ENGINE")
    HabitatCard(contentPadding = PaddingValues(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Seed ${state.lastSeedCode}",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "WCAG Contrast ${"%.1f".format(wcagRatio)}:1 · ${if (wcagRatio >= 4.5f) "AA Pass" else "Auto-guarded"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontFeatureSettings = "tnum"),
                        color = if (wcagRatio >= 4.5f) semantics.positive else semantics.warning,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(20.dp).clip(CircleShape).background(Color(activePal.canvasHex)).border(1.dp, semantics.subtleBorder, CircleShape))
                    Box(Modifier.size(20.dp).clip(CircleShape).background(Color(activePal.surfaceHex)).border(1.dp, semantics.subtleBorder, CircleShape))
                    Box(Modifier.size(20.dp).clip(CircleShape).background(Color(activePal.primaryHex)))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HabitatPillButton(
                    onClick = {
                        val snap = viewModel.rollRandomTheme()
                        seedInput = snap.seedCode
                    },
                    hintId = "cust_randomizer",
                    hintValue = state.lastSeedCode,
                    modifier = Modifier.weight(1f).testTag("roll_random_theme_button"),
                ) {
                    Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Roll Theme", maxLines = 1, softWrap = false)
                }
                HabitatPillButton(
                    onClick = { viewModel.undoRandomTheme() },
                    enabled = state.randomizerHistory.size >= 2,
                    containerColor = semantics.cardHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo roll", modifier = Modifier.size(18.dp))
                    Text("Undo", maxLines = 1, softWrap = false)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = seedInput,
                    onValueChange = { seedInput = it.take(8) },
                    label = { Text("Seed #XXXX") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f),
                )
                HabitatPillButton(
                    onClick = { viewModel.rollRandomTheme(seedInput.ifBlank { null }) },
                    containerColor = semantics.cardHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Text("Apply")
                }
            }

            SwitchRow(
                title = "Allow Light Themes",
                subtitle = "Default dark-only; enable for airy paper/pastel rolls",
                checked = state.allowLightThemes,
                onCheckedChange = viewModel::setAllowLightThemes,
            )

            Text(
                text = "LOCK AXES",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = semantics.mutedCaption,
            )
            Text(
                text = "Locks this setting when hitting Randomize",
                style = MaterialTheme.typography.labelSmall,
                color = semantics.mutedCaption.copy(alpha = 0.85f),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val locks = state.randomizerLocks
                listOf(
                    Triple("tone", "Tone", locks.lockTone),
                    Triple("palette", "Palette", locks.lockPalette),
                    Triple("frame", "Frame", locks.lockFrame),
                    Triple("dotArt", "Dot Art", locks.lockDotArt),
                    Triple("artwork", "Artwork", locks.lockArtwork),
                ).forEach { (key, label, locked) ->
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .habitatPress(
                                shape = compactShape,
                                backgroundColor = if (locked) MaterialTheme.colorScheme.primaryContainer else semantics.cardHighest,
                                hintId = "cust_locks",
                                hintValue = "$label: ${if (locked) "Locked" else "Unlocked"}",
                                onClick = { viewModel.toggleRandomizerLock(key) },
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = if (locked) MaterialTheme.colorScheme.onPrimaryContainer else semantics.mutedCaption,
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (locked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }

    SectionHeader(title = "SHAREABLE JSON CODE (HABITAT_THEME_V1)")
    HabitatCard(contentPadding = PaddingValues(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HabitatPillButton(
                onClick = {
                    val code = viewModel.exportCurrentThemeCode()
                    importText = code
                    clipboard.setText(AnnotatedString(code))
                    viewModel.emitSnackbar("Copied HABITAT_THEME_V1 code")
                },
                containerColor = semantics.cardHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export & Copy Theme Code")
            }
            OutlinedTextField(
                value = importText,
                onValueChange = { importText = it },
                placeholder = { Text("Paste HABITAT_THEME_V1:{...}") },
                maxLines = 3,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            HabitatPillButton(
                onClick = { viewModel.importThemeCodeJson(importText) },
                enabled = importText.isNotBlank(),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import Theme Code")
            }
        }
    }
}

@Composable
fun LayoutAndAudioControls(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    SectionHeader(title = "LAYOUT & AUDIO")
    HabitatCard(contentPadding = PaddingValues(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "NAVIGATION BAR POSITION",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = semantics.mutedCaption,
            )
            ExpressiveButtonGroup(
                options = NavBarPosition.entries.map { ExpressiveOption(it, it.shortLabel) },
                selected = state.navigationConfig.navBarPosition,
                onSelect = viewModel::setNavBarPosition,
            )

            SwitchRow(
                title = "Monochrome Settings Icons",
                subtitle = "Muted monochrome category icons in Settings hub",
                checked = state.monochromeSettingsIcons,
                onCheckedChange = viewModel::setMonochromeSettingsIcons,
            )
            SwitchRow(
                title = "Boss Ambient Audio",
                subtitle = "Pit-only procedural AudioTrack drone (respects Silent)",
                checked = state.bossAudioEnabled,
                onCheckedChange = viewModel::setBossAudioEnabled,
            )
            if (state.bossAudioEnabled) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Audio Gain Cap", style = HabitatTextTokens.RowSubtitle, color = semantics.mutedCaption)
                        Text(
                            text = "${(state.bossAudioGain * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = state.bossAudioGain,
                        onValueChange = viewModel::setBossAudioGain,
                        valueRange = 0f..0.32f,
                    )
                }
            }
        }
    }
}

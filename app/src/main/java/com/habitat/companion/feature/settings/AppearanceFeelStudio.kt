package com.habitat.companion.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.database.HabitatStyleState
import com.habitat.companion.core.database.HabitatVisualStyleMode
import com.habitat.companion.core.theme.DotMatrixPalettePreset
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.MotionCalibration
import com.habitat.companion.core.theme.ThemeCatalog
import com.habitat.companion.core.theme.ThemePolarity
import com.habitat.companion.core.theme.bouncyPress
import com.habitat.companion.feature.lockdown.TimeBankHeroCard
import com.habitat.companion.feature.rpg.EngravingLod
import com.habitat.companion.feature.rpg.StipplePointCloudCanvas
import com.habitat.companion.ui.components.HabitatBrandIcon
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.ui.state.BrandIconVariant
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.HomeCardArtSource
import com.habitat.companion.ui.state.PointCloudSlot
import com.habitat.companion.ui.state.resolveHomeCardArtwork

/**
 * Calm, truth-locked **Appearance & Feel Studio** (Phase 7 ground-up rebuild).
 *
 * Layout:
 * 1. Pinned collapsible Live Preview rendering the EXACT `TimeBankHeroCard` composable +
 *    interactive `Tap to Feel` bouncy morph button + pill row.
 * 2. 4 crisp grouped cards: Theme & Colors, Home Card Artwork (100% Boss-independent!),
 *    Motion & Feel (with collapsed Advanced physics accordion), and Modes & App Icon (with 3x3 picker).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceFeelStudio(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    styleState: HabitatStyleState,
    themeSyncEnabled: Boolean,
    onToggleThemeSync: (Boolean) -> Unit,
    onToggleAbyssalMode: (Boolean) -> Unit,
    onToggleChallengesAndBosses: (Boolean) -> Unit,
    onOpenThemePicker: () -> Unit,
    onOpenBossCodex: () -> Unit,
    highlightKey: String? = null,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    val systemDark = isSystemInDarkTheme()
    val isDark = when (state.polarity) {
        ThemePolarity.DARK -> true
        ThemePolarity.LIGHT -> false
        ThemePolarity.AUTO -> systemDark
    }

    var previewExpanded by rememberSaveable { mutableStateOf(true) }
    var advancedMotionExpanded by rememberSaveable { mutableStateOf(false) }
    var showEngravingStrip by rememberSaveable { mutableStateOf(false) }
    var showIconPicker by rememberSaveable { mutableStateOf(false) }
    var feelPulseCount by rememberSaveable { mutableStateOf(0) }

    val weeklyBossId = remember(state.weeklyBoss.name) {
        BossCatalog.entries
            .firstOrNull { it.bossId.label.equals(state.weeklyBoss.name, ignoreCase = true) }
            ?.bossId
            ?: BossCatalog.entries.getOrNull(BossCatalog.currentIsoWeekIndex())?.bossId
    }
    val resolvedArt = remember(
        state.homeCardArtSource,
        state.focusPillConfig.focusArtworkId,
        styleState.challengesAndBossesEnabled,
        weeklyBossId,
    ) {
        resolveHomeCardArtwork(
            source = state.homeCardArtSource,
            selectedFocusArtwork = state.focusPillConfig.focusArtworkId,
            challengesBossesEnabled = styleState.challengesAndBossesEnabled,
            weeklyBossId = weeklyBossId,
        )
    }

    val activeTheme = remember(state.themePreset, state.polarity, state.amoledInk) {
        ThemeCatalog.findActive(state.themePreset, state.polarity, state.amoledInk)
    }
    val activeCalibration = MotionCalibration.fromName(state.motionCalibration)
    val cardCorner = tuning.cardCornerDp.coerceAtLeast(16.dp)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // --- 1. Pinned Truth-Locked Live Preview ---
        Surface(
            shape = RoundedCornerShape(cardCorner),
            color = semantics.cardSolid,
            border = BorderStroke(0.75.dp, semantics.subtleBorder),
            modifier = Modifier
                .fillMaxWidth()
                .walkthroughTarget(WalkthroughTarget.APPEARANCE_PREVIEW_BANNER, cornerRadius = cardCorner, padding = 4.dp)
                .testTag("appearance_live_preview_banner"),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "LIVE PREVIEW · ${if (state.bumTimeShowArt) "WITH ART" else "CLEAN"}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                        Text(
                            text = if (state.bumTimeShowArt) resolvedArt.displayLabel else "Minimal card surface",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(
                        onClick = { previewExpanded = !previewExpanded },
                        modifier = Modifier.height(48.dp).testTag("appearance_preview_toggle"),
                    ) {
                        Text(if (previewExpanded) "Hide" else "Show Preview")
                        Icon(
                            imageVector = if (previewExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = previewExpanded,
                    enter = fadeIn() + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                    exit = fadeOut() + shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { feelPulseCount += 1 },
                                shape = RoundedCornerShape((cardCorner * 0.65f).coerceAtLeast(10.dp)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .bouncyPress(onClick = { feelPulseCount += 1 })
                                    .testTag("appearance_tap_to_feel"),
                            ) {
                                Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (feelPulseCount == 0) "Tap to Feel" else "Felt ×$feelPulseCount",
                                    maxLines = 1,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            ) {
                                Text(
                                    text = activeCalibration.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = HabitatMono,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = semantics.cardElevated,
                                border = BorderStroke(0.75.dp, semantics.subtleBorder),
                            ) {
                                Text(
                                    text = if (isDark) "Dark" else "Light",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantics.mutedCaption,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- 2. Card 1: Theme & Colors ---
        StudioCard(
            highlighted = highlightKey == "appearance_theme",
            testTag = "appearance_theme_card",
        ) {
            SettingTitleWithInfo(
                title = "Theme & Colors",
                subtitle = "${activeTheme.label} · ${if (isDark) "Dark" else "Light"}${if (state.amoledInk) " · AMOLED" else ""}",
                hint = SettingHintId.THEME_SYNC,
            )
            // Active swatch preview row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondary),
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(semantics.cardSolid)
                        .padding(1.dp),
                )
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = onOpenThemePicker,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp).testTag("appearance_browse_themes"),
                ) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Browse 12 Themes", maxLines = 1)
                }
            }
            // Quick actions row: Reroll | Lock Light/Dark | Undo
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { viewModel.rerollThemeCatalog() },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("appearance_reroll"),
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reroll", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { viewModel.setThemeLockPolarity(!state.themeLockPolarity) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.1f).height(48.dp).testTag("appearance_lock_polarity"),
                ) {
                    Icon(
                        imageVector = if (state.themeLockPolarity) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (state.themeLockPolarity) "Locked" else "Lock L/D", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { viewModel.undoThemeCatalogRoll() },
                    enabled = state.themeUndoStack.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(0.9f).height(48.dp).testTag("appearance_undo_theme"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Undo", maxLines = 1)
                }
            }
            HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.6f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sync theme across devices",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    )
                    Text(
                        text = if (themeSyncEnabled) "Mirrors colors, art & feel (never Curbox IDs)" else "Keep this device's look separate",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                    )
                }
                Switch(
                    checked = themeSyncEnabled,
                    onCheckedChange = onToggleThemeSync,
                    modifier = Modifier.testTag("appearance_toggle_theme_sync"),
                )
            }
        }

        // --- 3. Card 2: Home Card Artwork (100% Independent of Boss Mode!) ---
        StudioCard(
            highlighted = highlightKey == "appearance_artwork",
            testTag = "appearance_artwork_card",
            modifier = Modifier.walkthroughTarget(WalkthroughTarget.APPEARANCE_ART_CARD, cornerRadius = cardCorner, padding = 4.dp),
        ) {
            SettingTitleWithInfo(
                title = "Home Card Artwork",
                subtitle = "Works anytime — completely independent of Boss mode",
                hint = SettingHintId.BUM_TIME_ART,
            )
            // Always-enabled With Art | Clean segmented chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = state.bumTimeShowArt,
                    onClick = { viewModel.setBumTimeShowArt(true) },
                    label = { Text("With Art") },
                    leadingIcon = if (state.bumTimeShowArt) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("home_card_with_art"),
                )
                FilterChip(
                    selected = !state.bumTimeShowArt,
                    onClick = { viewModel.setBumTimeShowArt(false) },
                    label = { Text("Clean (No Art)") },
                    leadingIcon = if (!state.bumTimeShowArt) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("home_card_clean"),
                )
            }

            // Artwork source picker (visible whenever With Art is active)
            AnimatedVisibility(visible = state.bumTimeShowArt) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Artwork Source",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = semantics.mutedCaption,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = state.homeCardArtSource == HomeCardArtSource.ARCHIVAL_FOCUS_ART,
                            onClick = { viewModel.setHomeCardArtSource(HomeCardArtSource.ARCHIVAL_FOCUS_ART) },
                            label = { Text("Archival Focus Art", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("art_source_archival"),
                        )
                        FilterChip(
                            selected = state.homeCardArtSource == HomeCardArtSource.CURRENT_WEEK_BOSS,
                            onClick = { viewModel.setHomeCardArtSource(HomeCardArtSource.CURRENT_WEEK_BOSS) },
                            label = { Text("Current Week Boss", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("art_source_boss"),
                        )
                    }

                    if (resolvedArt.fellBackFromBoss) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = semantics.warningContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Bosses are currently off — showing ${resolvedArt.displayLabel} from Archival Focus Art until you turn Bosses back on.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }

                    // Compact Swap Engraving + expandable thumbnail strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.cycleHomeFocusArtwork() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("swap_engraving_button"),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Swap Engraving", maxLines = 1)
                        }
                        TextButton(
                            onClick = { showEngravingStrip = !showEngravingStrip },
                            modifier = Modifier.height(48.dp).testTag("toggle_engraving_strip"),
                        ) {
                            Text(if (showEngravingStrip) "Hide Plates" else "Pick Plate (11)")
                        }
                    }

                    AnimatedVisibility(visible = showEngravingStrip) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FocusArtworkId.archivalPlates.forEach { plate ->
                                val selected = state.homeCardArtSource == HomeCardArtSource.ARCHIVAL_FOCUS_ART &&
                                    state.focusPillConfig.focusArtworkId == plate
                                Surface(
                                    onClick = {
                                        viewModel.setHomeCardArtSource(HomeCardArtSource.ARCHIVAL_FOCUS_ART)
                                        viewModel.setFocusArtworkId(plate)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    } else {
                                        semantics.cardSolid
                                    },
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 0.75.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                                    ),
                                    modifier = Modifier
                                        .width(88.dp)
                                        .testTag("engraving_plate_${plate.id}"),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(52.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isDark) Color(0xFF0E1014) else semantics.cardElevated),
                                        ) {
                                            StipplePointCloudCanvas(
                                                slot = PointCloudSlot(
                                                    assetKey = plate.id,
                                                    focusArtworkId = plate,
                                                ),
                                                palette = DotMatrixPalettePreset.NOTHING_MONO,
                                                progress = 1f,
                                                bossPhase = BossPhase.DORMANT,
                                                isDark = isDark,
                                                accentColor = MaterialTheme.colorScheme.primary,
                                                backgroundColor = Color.Transparent,
                                                reduceMotion = true,
                                                lod = EngravingLod.THUMB,
                                                modifier = Modifier.matchParentSize(),
                                            )
                                        }
                                        Text(
                                            text = plate.shortLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- 4. Card 3: Motion & Feel (Everyday presets first, Advanced physics collapsed!) ---
        StudioCard(
            highlighted = highlightKey == "appearance_motion",
            testTag = "appearance_motion_card",
            modifier = Modifier.walkthroughTarget(WalkthroughTarget.APPEARANCE_MOTION_CARD, cornerRadius = cardCorner, padding = 4.dp),
        ) {
            SettingTitleWithInfo(
                title = "Motion & Feel",
                subtitle = "Spring physics and tactile button response",
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MotionCalibration.entries.forEach { cal ->
                    FilterChip(
                        selected = activeCalibration == cal,
                        onClick = { viewModel.setMotionCalibration(cal) },
                        label = { Text(cal.label, maxLines = 1) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("motion_cal_${cal.name.lowercase()}"),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reduce Motion", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text("Calms springs and disables bounce overshoot", style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption)
                }
                Switch(
                    checked = state.accessibility.reduceMotion,
                    onCheckedChange = { viewModel.setReduceMotion(it) },
                    modifier = Modifier.testTag("appearance_reduce_motion"),
                )
            }
            HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.6f))
            AdvancedAccordionHeader(
                title = "Fine-Tune Physics & Spacing (Advanced)",
                subtitle = "Bounce, morph, vibrancy, roundness, and haptics",
                expanded = advancedMotionExpanded,
                onToggle = { advancedMotionExpanded = !advancedMotionExpanded },
                testTag = "appearance_advanced_motion_toggle",
            )
            AnimatedVisibility(visible = advancedMotionExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhysicsSlider("Bounce Intensity", state.bounceIntensity) { viewModel.setBounceIntensity(it) }
                    PhysicsSlider("Shape Morph Amount", state.shapeMorphAmount) { viewModel.setShapeMorphAmount(it) }
                    PhysicsSlider("Color Vibrancy", state.colorVibrancy) { viewModel.setColorVibrancy(it) }
                    PhysicsSlider("Corner Roundness", state.cornerRoundness) { viewModel.setCornerRoundness(it) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Touch Jiggle Tilt", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = state.buttonJiggleTiltEnabled,
                            onCheckedChange = { viewModel.setButtonJiggleTiltEnabled(it) },
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.setMotionCalibration(activeCalibration)
                            viewModel.setBounceIntensity(0.72f)
                            viewModel.setShapeMorphAmount(0.72f)
                            viewModel.setColorVibrancy(0.70f)
                            viewModel.setCornerRoundness(0.65f)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("appearance_reset_physics"),
                    ) {
                        Text("Reset to Preset")
                    }
                }
            }
        }

        // --- 5. Card 4: Modes & App Icon ---
        StudioCard(
            highlighted = highlightKey == "appearance_modes",
            testTag = "appearance_modes_card",
            modifier = Modifier.walkthroughTarget(WalkthroughTarget.APPEARANCE_MODES_CARD, cornerRadius = cardCorner, padding = 4.dp),
        ) {
            Text(
                text = "Modes & App Icon",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            // Abyssal Mode toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Abyssal Mode", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text(
                        text = if (styleState.isAbyssal) "Atmospheric obsidian archive tone" else "Calm high-legibility Paper utility tone",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                    )
                }
                SettingInfoButton(hint = SettingHintId.ABYSSAL_MODE)
                Switch(
                    checked = styleState.isAbyssal,
                    onCheckedChange = onToggleAbyssalMode,
                    modifier = Modifier.testTag("appearance_toggle_abyssal"),
                )
            }
            HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.6f))
            // Entry Point B: Challenges & 52 Weekly Bosses
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Challenges & 52 Weekly Bosses", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text(
                        text = if (styleState.challengesAndBossesEnabled) "Visible in More tab" else "Hidden — progress & card art unaffected",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                    )
                }
                SettingInfoButton(hint = SettingHintId.CHALLENGES_AND_BOSSES)
                Switch(
                    checked = styleState.challengesAndBossesEnabled,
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
                    checked = state.showBossCardOnHome && styleState.challengesAndBossesEnabled,
                    enabled = styleState.challengesAndBossesEnabled,
                    onCheckedChange = { viewModel.setShowBossCardOnHome(it) },
                    modifier = Modifier.testTag("toggle_boss_card_on_home"),
                )
            }
            OutlinedButton(
                onClick = onOpenBossCodex,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_boss_codex_button"),
            ) {
                Text("Open Boss Codex")
            }
            HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.6f))
            // App Icon row opening 3x3 picker sheet
            Surface(
                onClick = { showIconPicker = true },
                shape = RoundedCornerShape(14.dp),
                color = semantics.cardSolid,
                border = BorderStroke(0.75.dp, semantics.subtleBorder),
                modifier = Modifier.fillMaxWidth().testTag("appearance_open_icon_picker"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = "App icon",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "App Icon",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = "${state.selectedIconVariant.label} · Tap to pick from 9 adaptive icons",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "Change",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }

    // --- Tidy 3x3 Adaptive Icon Picker Sheet (all 9 LauncherHMatrix aliases) ---
    if (showIconPicker) {
        ModalBottomSheet(
            onDismissRequest = { showIconPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = semantics.cardElevated,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Choose App Icon",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = "Select any of the 9 adaptive launcher icons. Android updates your home screen icon after applying.",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantics.mutedCaption,
                )
                val rows = remember { BrandIconVariant.entries.chunked(3) }
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowItems.forEach { variant ->
                            val selected = variant == state.selectedIconVariant
                            Surface(
                                onClick = {
                                    viewModel.applyAppIcon(variant)
                                    showIconPicker = false
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else semantics.cardSolid,
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 0.75.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(104.dp)
                                    .testTag("icon_picker_${variant.name.lowercase()}"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    HabitatBrandIcon(
                                        variant = variant,
                                        size = 44.dp,
                                        dotColor = Color(variant.fgColorHex),
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = variant.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioCard(
    highlighted: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) MaterialTheme.colorScheme.primary else semantics.subtleBorder.copy(alpha = 0.7f),
        label = "studioHighlightBorder",
    )
    Surface(
        shape = RoundedCornerShape(tuning.cardCornerDp.coerceAtLeast(16.dp)),
        color = semantics.cardElevated,
        border = BorderStroke(if (highlighted) 2.dp else 0.75.dp, borderColor),
        modifier = modifier.fillMaxWidth().testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
private fun PhysicsSlider(
    label: String,
    value: Float,
    onChange: (Float) -> Unit,
) {
    val semantics = HabitatTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(
                text = "${(value * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = semantics.mutedCaption,
            )
        }
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

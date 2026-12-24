package com.habitat.companion.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.database.HabitatStyleState
import com.habitat.companion.core.database.HabitatStyleStore
import com.habitat.companion.core.database.HabitatVisualStyleMode
import com.habitat.companion.core.theme.DotMatrixPalettePreset
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.MotionCalibration
import com.habitat.companion.core.theme.bouncyPress
import com.habitat.companion.core.theme.metrolistGroupShape
import com.habitat.companion.feature.lockdown.HomeCardArtSource
import com.habitat.companion.feature.lockdown.TimeBankHeroCard
import com.habitat.companion.feature.lockdown.resolveHomeCardArtSlot
import com.habitat.companion.feature.rpg.EngravingLod
import com.habitat.companion.feature.rpg.StipplePointCloudCanvas
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.ui.state.BrandIconVariant
import com.habitat.companion.ui.state.DensityPreset
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.PointCloudSlot

/**
 * Ground-up **Appearance & Feel** customization studio:
 * - Pinned collapsible truth-locked live preview sharing [TimeBankHeroCard] with `Home`
 *   plus an interactive `Tap to Feel` bouncy morph button.
 * - 4 clean, calm cards:
 *   1. Theme & Colors (+ live `Sync theme across devices` switch)
 *   2. Home Card Artwork (100% independent of Boss Mode! Archival Focus plates + optional Boss source)
 *   3. Motion & Feel (3 big preset tiles + collapsed Advanced physics/spacing accordion)
 *   4. Modes & App Icon (Abyssal, Challenges & Bosses, Home Boss Card, tidy 3×3 App Icon picker sheet)
 */
@Composable
fun AppearanceAndFeelStudio(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    styleStore: HabitatStyleStore,
    styleState: HabitatStyleState,
    isDark: Boolean,
    syncAppearancePrefsEnabled: Boolean,
    onToggleSyncAppearancePrefs: (Boolean) -> Unit,
    onToggleChallengesAndBosses: (Boolean) -> Unit,
    onOpenBossCodex: () -> Unit,
    onOpenThemeBrowser: () -> Unit,
    onApplyAppIcon: (BrandIconVariant) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    var previewExpanded by rememberSaveable { mutableStateOf(true) }
    var advancedMotionOpen by rememberSaveable { mutableStateOf(false) }
    var showIconSheet by rememberSaveable { mutableStateOf(false) }
    var feelTapCount by remember { mutableIntStateOf(0) }

    val resolvedArt = remember(
        state.bumTimeArtSource,
        state.bumTimeFocusArtworkId,
        styleState.challengesAndBossesEnabled,
        state.weeklyBoss.catalogId,
    ) {
        resolveHomeCardArtSlot(
            requestedSource = state.bumTimeArtSource,
            selectedFocusArtworkName = state.bumTimeFocusArtworkId,
            challengesAndBossesEnabled = styleState.challengesAndBossesEnabled,
            currentBossId = state.weeklyBoss.catalogId,
        )
    }

    val focusPlates = remember {
        FocusArtworkId.entries.filter { it != FocusArtworkId.FOLLOW_BOSS }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Pinned collapsible Truth-Locked Live Preview
        Surface(
            shape = RoundedCornerShape(tuning.cardCornerDp),
            color = semantics.cardSolid,
            border = BorderStroke(0.75.dp, semantics.subtleBorder),
            modifier = Modifier
                .fillMaxWidth()
                .walkthroughTarget(WalkthroughTarget.CUSTOMIZATION_PREVIEW, cornerRadius = 20.dp)
                .testTag("appearance_live_preview"),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "LIVE PREVIEW · ${if (state.bumTimeShowArt) resolvedArt.label else "Clean"}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HabitatMono,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { previewExpanded = !previewExpanded },
                        modifier = Modifier.height(48.dp).testTag("settings_preview_toggle"),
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
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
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
                            slotAssetKey = resolvedArt.slotAssetKey,
                            focusArtworkId = resolvedArt.focusArtworkId,
                            artLabel = resolvedArt.label,
                            compactPreview = true,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { feelTapCount += 1 },
                                shape = RoundedCornerShape((tuning.cardCornerDp * 0.7f).coerceAtLeast(10.dp)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .bouncyPress(onClick = { feelTapCount += 1 })
                                    .testTag("appearance_tap_to_feel"),
                            ) {
                                Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (feelTapCount == 0) "Tap to Feel" else "Felt ×$feelTapCount", maxLines = 1)
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.height(40.dp),
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = MotionCalibration.fromName(state.motionCalibration).label,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Card 1 — Theme & Colors (+ live Sync Theme Across Devices toggle)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CompactThemePickerCard(
                state = state,
                viewModel = viewModel,
                onOpenBrowser = onOpenThemeBrowser,
            )
            Surface(
                shape = RoundedCornerShape(tuning.cardCornerDp.coerceAtMost(18.dp)),
                color = semantics.cardElevated,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sync theme across devices",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = if (syncAppearancePrefsEnabled) {
                                "Phone & Tablet match (Curbox IDs stay local)"
                            } else {
                                "OFF — Tablet can stay Paper light while Phone is Abyssal"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                    SettingInfoButton(hintId = SettingHintCatalog.ID_THEME_SYNC)
                    Switch(
                        checked = syncAppearancePrefsEnabled,
                        onCheckedChange = onToggleSyncAppearancePrefs,
                        modifier = Modifier.testTag("toggle_theme_sync"),
                    )
                }
            }
        }

        // Card 2 — Home Card Artwork (100% independent of Challenges & Bosses!)
        Surface(
            shape = RoundedCornerShape(tuning.cardCornerDp),
            color = semantics.cardElevated,
            modifier = Modifier
                .fillMaxWidth()
                .walkthroughTarget(WalkthroughTarget.CUSTOMIZATION_ART, cornerRadius = 20.dp)
                .testTag("appearance_home_art_card"),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Home Card Artwork",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "Works cleanly even with Challenges & Bosses OFF.",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                    SettingInfoButton(hintId = SettingHintCatalog.ID_WITH_ART_CLEAN)
                }

                // Always-enabled With Art | Clean segmented toggle
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.bumTimeShowArt,
                        onClick = { viewModel.setBumTimeShowArt(true) },
                        label = { Text("With Art") },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("home_card_with_art"),
                    )
                    FilterChip(
                        selected = !state.bumTimeShowArt,
                        onClick = { viewModel.setBumTimeShowArt(false) },
                        label = { Text("Clean (No Art)") },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("home_card_clean"),
                    )
                }

                AnimatedVisibility(visible = state.bumTimeShowArt) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Art Source",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = semantics.mutedCaption,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HomeCardArtSource.entries.forEach { source ->
                                val selected = HomeCardArtSource.fromName(state.bumTimeArtSource) == source
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.setBumTimeArtSource(source.name) },
                                    label = {
                                        Text(
                                            text = if (source == HomeCardArtSource.ARCHIVAL_FOCUS) "Archival Focus" else "Weekly Boss",
                                            maxLines = 1,
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("home_art_source_${source.name.lowercase()}"),
                                )
                            }
                        }

                        if (resolvedArt.fellBackFromBoss) {
                            Text(
                                text = "Boss mode is OFF — showing Archival Focus Art automatically.",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.warning,
                            )
                        }

                        // Compact Swap Engraving button + thumbnail strip (11 archival Focus plates)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Plate: ${resolvedArt.label}",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    viewModel.setBumTimeArtSource(HomeCardArtSource.ARCHIVAL_FOCUS.name)
                                    viewModel.cycleBumTimeFocusArtwork()
                                },
                                modifier = Modifier.height(48.dp).testTag("swap_home_engraving_button"),
                            ) {
                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Swap Engraving")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            focusPlates.forEach { plate ->
                                val active = resolvedArt.effectiveSource == HomeCardArtSource.ARCHIVAL_FOCUS &&
                                    resolvedArt.focusArtworkId == plate
                                Surface(
                                    onClick = {
                                        viewModel.setBumTimeArtSource(HomeCardArtSource.ARCHIVAL_FOCUS.name)
                                        viewModel.setBumTimeFocusArtworkId(plate)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isDark) MaterialTheme.colorScheme.surfaceContainer else semantics.canvas,
                                    border = BorderStroke(
                                        width = if (active) 2.dp else 0.75.dp,
                                        color = if (active) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                                    ),
                                    modifier = Modifier.size(width = 76.dp, height = 64.dp).testTag("engraving_thumb_${plate.id}"),
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(4.dp),
                                    ) {
                                        Box(modifier = Modifier.size(34.dp).clip(RoundedCornerShape(6.dp))) {
                                            StipplePointCloudCanvas(
                                                slot = PointCloudSlot(assetKey = plate.id, focusArtworkId = plate),
                                                palette = DotMatrixPalettePreset.NOTHING_MONO,
                                                progress = 1f,
                                                bossPhase = BossPhase.DORMANT,
                                                isDark = isDark,
                                                accentColor = MaterialTheme.colorScheme.primary,
                                                reduceMotion = true,
                                                lod = EngravingLod.THUMB,
                                            )
                                        }
                                        Text(
                                            text = plate.shortLabel,
                                            style = MaterialTheme.typography.labelSmall,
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

        // Card 3 — Motion & Feel (3 big tiles + collapsed Advanced accordion)
        Surface(
            shape = RoundedCornerShape(tuning.cardCornerDp),
            color = semantics.cardElevated,
            modifier = Modifier.fillMaxWidth().testTag("appearance_motion_card"),
        ) {
            val activeCal = MotionCalibration.fromName(state.motionCalibration)
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Motion & Feel",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MotionCalibration.entries.forEachIndexed { idx, cal ->
                        val selected = activeCal == cal
                        Surface(
                            onClick = { viewModel.setMotionCalibration(cal) },
                            shape = metrolistGroupShape(idx, MotionCalibration.entries.size, 18.dp, 8.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else semantics.cardSolid,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 0.75.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                                .bouncyPress(onClick = { viewModel.setMotionCalibration(cal) })
                                .testTag("motion_cal_${cal.name.lowercase()}"),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(6.dp),
                            ) {
                                Text(
                                    text = cal.label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                                Text(
                                    text = when (cal) {
                                        MotionCalibration.CALM -> "Subtle"
                                        MotionCalibration.EXPRESSIVE -> "Tactile"
                                        MotionCalibration.MAXIMUM -> "Playful"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantics.mutedCaption,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Reduce Motion", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text("Replaces springs with calm crossfades", style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption)
                    }
                    Switch(
                        checked = state.accessibility.reduceMotion,
                        onCheckedChange = { viewModel.setReduceMotion(it) },
                        modifier = Modifier.testTag("toggle_reduce_motion"),
                    )
                }

                // Collapsed Advanced physics & spacing accordion
                Surface(
                    onClick = { advancedMotionOpen = !advancedMotionOpen },
                    shape = RoundedCornerShape(14.dp),
                    color = semantics.cardSolid,
                    modifier = Modifier.fillMaxWidth().testTag("appearance_advanced_motion_toggle"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Fine-Tune Physics & Spacing (Advanced)",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Icon(
                            imageVector = if (advancedMotionOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                        )
                    }
                }
                AnimatedVisibility(visible = advancedMotionOpen) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StudioSlider("Bounce", state.bounceIntensity) { viewModel.setBounceIntensity(it) }
                        StudioSlider("Morph", state.shapeMorphAmount) { viewModel.setShapeMorphAmount(it) }
                        StudioSlider("Vibrancy", state.colorVibrancy) { viewModel.setColorVibrancy(it) }
                        StudioSlider("Corner Roundness", state.cornerRoundness) { viewModel.setCornerRoundness(it) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Density", style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                DensityPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = state.densityPreset == preset,
                                        onClick = { viewModel.setDensityPreset(preset) },
                                        label = { Text(preset.label, maxLines = 1) },
                                        modifier = Modifier.height(48.dp),
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { viewModel.resetMotionToPreset(activeCal) },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("reset_motion_preset_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reset to ${activeCal.label}")
                        }
                    }
                }
            }
        }

        // Card 4 — Modes & App Icon
        Surface(
            shape = RoundedCornerShape(tuning.cardCornerDp),
            color = semantics.cardElevated,
            modifier = Modifier.fillMaxWidth().testTag("settings_boss_visibility_card"),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        Text("Abyssal Mode", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text(
                            text = if (styleState.isAbyssal) "Obsidian ink & serif headings active" else "Deep dark mode with engraved serif styling",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                    SettingInfoButton(hintId = SettingHintCatalog.ID_ABYSSAL_MODE)
                    Switch(
                        checked = styleState.isAbyssal,
                        onCheckedChange = { enabled ->
                            styleStore.setStyleMode(
                                if (enabled) HabitatVisualStyleMode.ABYSSAL_HORROR else HabitatVisualStyleMode.NORMAL_SOFT,
                            )
                        },
                        modifier = Modifier.testTag("toggle_abyssal_mode"),
                    )
                }

                // Challenges & 52 Weekly Bosses toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Challenges & 52 Weekly Bosses", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text(
                            text = if (styleState.challengesAndBossesEnabled) "Visible in More tab" else "Hidden — all progress preserved",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                    SettingInfoButton(hintId = SettingHintCatalog.ID_CHALLENGES_BOSSES)
                    Switch(
                        checked = styleState.challengesAndBossesEnabled,
                        onCheckedChange = onToggleChallengesAndBosses,
                        modifier = Modifier.testTag("toggle_challenges_and_bosses"),
                    )
                }

                AnimatedVisibility(visible = styleState.challengesAndBossesEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Show Boss Card on Home", style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = state.showBossCardOnHome,
                                onCheckedChange = { viewModel.setShowBossCardOnHome(it) },
                                modifier = Modifier.testTag("toggle_boss_card_on_home"),
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenBossCodex,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_boss_codex_button"),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Boss Codex")
                        }
                    }
                }

                // Compact App Icon row opening tidy 3×3 sheet
                Surface(
                    onClick = { showIconSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    color = semantics.cardSolid,
                    modifier = Modifier.fillMaxWidth().testTag("open_app_icon_sheet_row"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("App Icon", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                            Text(
                                text = "${state.selectedIconVariant.label} · 9 adaptive variants",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.mutedCaption,
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Choose app icon", tint = semantics.mutedCaption)
                    }
                }
            }
        }
    }

    if (showIconSheet) {
        AppIconPickerSheet(
            selected = state.selectedIconVariant,
            onSelect = { variant ->
                onApplyAppIcon(variant)
                showIconSheet = false
            },
            onDismiss = { showIconSheet = false },
        )
    }
}

@Composable
private fun StudioSlider(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppIconPickerSheet(
    selected: BrandIconVariant,
    onSelect: (BrandIconVariant) -> Unit,
    onDismiss: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = semantics.sheetContainer,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Choose App Icon",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            Text(
                text = "All 9 upgraded adaptive icons stay inside Android's safe zone. Launchers may take 1–3s to refresh.",
                style = MaterialTheme.typography.bodySmall,
                color = semantics.mutedCaption,
            )
            val rows = BrandIconVariant.entries.chunked(3)
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowItems.forEach { variant ->
                        val active = variant == selected
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else semantics.cardElevated,
                            border = BorderStroke(
                                width = if (active) 2.dp else 0.75.dp,
                                color = if (active) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelect(variant) }
                                .testTag("icon_pick_${variant.name.lowercase()}"),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (active) MaterialTheme.colorScheme.primary else semantics.cardSolid)
                                        .border(1.dp, semantics.subtleBorder, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = variant.label.take(2).uppercase(),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = HabitatMono,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Text(
                                    text = variant.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    repeat(3 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

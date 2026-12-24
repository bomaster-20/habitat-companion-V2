package com.habitat.companion.feature.settings

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.database.HabitatStyleState
import com.habitat.companion.core.theme.CornerShapeFamily
import com.habitat.companion.core.theme.CustomFontVault
import com.habitat.companion.core.theme.GroupedStackGap
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.HapticStrength
import com.habitat.companion.core.theme.HomeCardLayoutStyle
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.MotionCalibration
import com.habitat.companion.core.theme.NavigationChromeStyle
import com.habitat.companion.core.theme.PaletteStyleMode
import com.habitat.companion.core.theme.ParticleBurstMode
import com.habitat.companion.core.theme.PreferredRefreshRate
import com.habitat.companion.core.theme.SliderVisualStyle
import com.habitat.companion.core.theme.SurfaceContrastStyle
import com.habitat.companion.core.theme.ThemeCatalog
import com.habitat.companion.core.theme.ThemeDisplayMode
import com.habitat.companion.core.theme.ThemePolarity
import com.habitat.companion.core.theme.TransitionStyle
import com.habitat.companion.core.theme.TypographyPairing
import com.habitat.companion.core.theme.burstKinematicsFor
import com.habitat.companion.core.theme.parseHexColorOrNull
import com.habitat.companion.feature.lockdown.TimeBankHeroCard
import com.habitat.companion.feature.rpg.BossRigRenderer
import com.habitat.companion.ui.components.BurstKind
import com.habitat.companion.ui.components.ConnectedGroupAction
import com.habitat.companion.ui.components.HabitatBrandIcon
import com.habitat.companion.ui.components.HabitatConnectedButtonGroup
import com.habitat.companion.ui.components.HabitatDottedSlider
import com.habitat.companion.ui.components.HabitatExpressiveSwitch
import com.habitat.companion.ui.components.HabitatGroupedCard
import com.habitat.companion.ui.components.LocalBurstController
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.BrandIconVariant
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.HomeCardArtSource
import com.habitat.companion.ui.state.PointCloudSlot
import com.habitat.companion.ui.state.resolveHomeCardArtwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Deep Metrolist-grade **Appearance & Feel Studio** (Phase 8 in-place rebuild).
 *
 * Layout:
 * 1. Pinned collapsible Live Preview rendering the EXACT `TimeBankHeroCard`, interactive
 *    `Tap to Feel` connected morphing group, and live mini articulated `BossRigRenderer`.
 * 2. 6 grouped sub-pages:
 *    - Theme & Colors (Display Mode dropdown w/ AMOLED, 12 Themes, 9 Palette styles, #HEX seed)
 *    - Typography & Fonts (5 pairings, SAF .ttf/.otf import, Reset font, UI Enhancements)
 *    - Layout Style & Chrome (Modern/Editorial/Classic, Floating Pill nav, Wavy slider, Art)
 *    - Motion, Particles & Boss Physics (Presets, Particle Bursts, Transitions, Rig sway/hit)
 *    - Display & Smoothness (Per-Device: 120Hz refresh rate, density scale, landscape scaling)
 *    - Modes & App Icons (Abyssal Mode, 52 Weekly Bosses, Home Boss card, 3x3 icon picker)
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
    val burstController = LocalBurstController.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val systemDark = isSystemInDarkTheme()
    val displayMode = ThemeDisplayMode.fromName(state.themeDisplayMode)
    val isDark = when (displayMode) {
        ThemeDisplayMode.PAPER_LIGHT -> false
        ThemeDisplayMode.DARK_SLATE, ThemeDisplayMode.PURE_BLACK_AMOLED -> true
        ThemeDisplayMode.AUTO -> systemDark
    }

    var previewExpanded by rememberSaveable { mutableStateOf(true) }
    var advancedMotionExpanded by rememberSaveable { mutableStateOf(false) }
    var showEngravingStrip by rememberSaveable { mutableStateOf(false) }
    var showIconPicker by rememberSaveable { mutableStateOf(false) }
    var displayMenuOpen by remember { mutableStateOf(false) }
    var feelPulseCount by rememberSaveable { mutableStateOf(0) }
    var rigPokeKey by remember { mutableLongStateOf(0L) }
    var hexDraft by remember(state.seedHexOverride) { mutableStateOf(state.seedHexOverride.orEmpty()) }
    var fontError by remember { mutableStateOf<String?>(null) }
    var rerollCenter by remember { mutableStateOf(Offset.Zero) }

    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val fileName = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) else null
                        }
                }.getOrNull() ?: "Custom Font"
            }
            val result = withContext(Dispatchers.IO) {
                CustomFontVault.importFont(context, uri, fileName)
            }
            when (result) {
                is CustomFontVault.ImportResult.Success -> {
                    fontError = null
                    viewModel.setCustomFont(result.path, result.displayName)
                    viewModel.emitSnackbar("Imported font: ${result.displayName}")
                }
                is CustomFontVault.ImportResult.Failure -> {
                    fontError = result.reason
                    viewModel.emitSnackbar(result.reason)
                }
            }
        }
    }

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
    val activeLayout = HomeCardLayoutStyle.fromName(state.homeCardLayoutStyle)
    val activeChrome = NavigationChromeStyle.fromName(state.navigationChromeStyle)
    val activeShape = CornerShapeFamily.fromName(state.cornerShapeFamily)
    val activeGap = GroupedStackGap.fromName(state.groupedStackGap)
    val activeContrast = SurfaceContrastStyle.fromName(state.surfaceContrast)
    val activeSliderStyle = SliderVisualStyle.fromName(state.sliderStyle)
    val activePaletteStyle = PaletteStyleMode.fromName(state.paletteStyleMode)
    val activeTypography = TypographyPairing.fromName(state.typographyPairing)
    val activeBurstMode = ParticleBurstMode.fromName(state.particleBurstMode)
    val activeTransition = TransitionStyle.fromName(state.transitionStyle)
    val activeHaptics = HapticStrength.fromName(state.hapticStrength)
    val activeRefresh = PreferredRefreshRate.fromName(state.preferredRefreshRate)
    val cardCorner = tuning.cardCornerDp.coerceAtLeast(14.dp)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // --- 1. Pinned Truth-Locked Live Preview (Hero + Tap to Feel + Mini Rig) ---
        HabitatGroupedCard(
            index = 0,
            count = 1,
            modifier = Modifier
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
                            text = "LIVE PREVIEW · ${activeLayout.label.uppercase()} · ${if (state.bumTimeShowArt) "ART" else "CLEAN"}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                        Text(
                            text = "${activeTheme.label} · ${displayMode.label} · ${activeCalibration.label}",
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
                        Text(if (previewExpanded) "Hide" else "Show")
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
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
                                    layoutStyle = activeLayout,
                                    artOpacity = state.homeArtOpacity,
                                    artAnimationsEnabled = state.artAnimationsEnabled,
                                    bossIdleAmplitude = state.bossIdleAmplitude,
                                    bossHitReactionIntensity = state.bossHitReactionIntensity,
                                    compactPreview = true,
                                )
                            }
                            // Mini live articulated rig reacting to Poke & physics sliders!
                            Surface(
                                shape = RoundedCornerShape(cardCorner * 0.7f),
                                color = if (isDark) Color(0xFF050608) else Color(0xFFF4F0E8),
                                border = BorderStroke(0.75.dp, semantics.subtleBorder),
                                modifier = Modifier.size(92.dp).aspectRatio(1f),
                            ) {
                                BossRigRenderer(
                                    slot = PointCloudSlot(
                                        assetKey = resolvedArt.assetKey,
                                        bossId = BossCatalog.findById(resolvedArt.assetKey)?.bossId,
                                        focusArtworkId = if (BossCatalog.findById(resolvedArt.assetKey) == null) {
                                            resolvedArt.focusArtworkId ?: FocusArtworkId.ORBITAL_ASTROLABE
                                        } else {
                                            null
                                        },
                                    ),
                                    isDark = isDark,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    reduceMotion = state.effectiveReduceMotion,
                                    artAnimationsEnabled = state.artAnimationsEnabled,
                                    idleAmplitude = state.bossIdleAmplitude,
                                    hitReactionIntensity = state.bossHitReactionIntensity,
                                    actionTriggerKey = rigPokeKey,
                                    actionBurstKind = BurstKind.BOSS_IMPACT,
                                    onTapRig = { rigPokeKey++ },
                                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                )
                            }
                        }
                        HabitatConnectedButtonGroup(
                            actions = listOf(
                                ConnectedGroupAction(
                                    label = if (feelPulseCount == 0) "Tap to Feel" else "Felt ×$feelPulseCount",
                                    icon = Icons.Rounded.TouchApp,
                                    isPrimary = true,
                                    testTag = "appearance_tap_to_feel",
                                    burstKind = BurstKind.BLOOM_PULSE,
                                    onClick = { feelPulseCount += 1 },
                                ),
                                ConnectedGroupAction(
                                    label = "Poke Rig",
                                    icon = Icons.Rounded.Bolt,
                                    testTag = "appearance_poke_rig",
                                    burstKind = BurstKind.BOSS_IMPACT,
                                    onClick = { rigPokeKey++ },
                                ),
                            ),
                        )
                    }
                }
            }
        }

        // --- 2. Sub-Page 1: Theme & Colors ---
        StudioCard(
            highlighted = highlightKey == "appearance_theme",
            testTag = "appearance_theme_card",
        ) {
            SettingTitleWithInfo(
                title = "1 · Theme & Colors",
                subtitle = "${activeTheme.label} · ${displayMode.label} · ${activePaletteStyle.label}",
                hint = SettingHintId.THEME_SYNC,
            )
            // Visual Display Mode dropdown (Auto | Paper Light | Dark Slate | Pure Black AMOLED)
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { displayMenuOpen = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("appearance_display_mode_dropdown"),
                ) {
                    Icon(
                        imageVector = when (displayMode) {
                            ThemeDisplayMode.AUTO -> Icons.Rounded.BrightnessAuto
                            ThemeDisplayMode.PAPER_LIGHT -> Icons.Rounded.LightMode
                            ThemeDisplayMode.DARK_SLATE -> Icons.Rounded.DarkMode
                            ThemeDisplayMode.PURE_BLACK_AMOLED -> Icons.Rounded.Contrast
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Display Mode: ${displayMode.label}", modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
                    Icon(Icons.Rounded.ExpandMore, contentDescription = null)
                }
                DropdownMenu(
                    expanded = displayMenuOpen,
                    onDismissRequest = { displayMenuOpen = false },
                ) {
                    ThemeDisplayMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label) },
                            leadingIcon = {
                                Icon(
                                    imageVector = when (mode) {
                                        ThemeDisplayMode.AUTO -> Icons.Rounded.BrightnessAuto
                                        ThemeDisplayMode.PAPER_LIGHT -> Icons.Rounded.LightMode
                                        ThemeDisplayMode.DARK_SLATE -> Icons.Rounded.DarkMode
                                        ThemeDisplayMode.PURE_BLACK_AMOLED -> Icons.Rounded.Contrast
                                    },
                                    contentDescription = null,
                                )
                            },
                            trailingIcon = if (mode == displayMode) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                            } else {
                                null
                            },
                            onClick = {
                                displayMenuOpen = false
                                viewModel.setThemeDisplayMode(mode)
                            },
                        )
                    }
                }
            }

            // Active swatch strip + Browse 12 Themes
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                Box(Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondary))
                Box(Modifier.size(26.dp).clip(CircleShape).background(semantics.cardSolid))
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = onOpenThemePicker,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp).testTag("appearance_browse_themes"),
                ) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("12 Themes", maxLines = 1)
                }
            }

            // Quick actions: Reroll (with REROLL_COALESCE burst) | Lock L/D | Undo
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        burstController.fire(
                            rootPosition = rerollCenter,
                            color = semantics.swatchPrimary,
                            kind = BurstKind.REROLL_COALESCE,
                            mode = tuning.particleBurstMode,
                            kinematics = burstKinematicsFor(tuning.paletteStyleMode),
                            reduceMotion = tuning.reduceMotion,
                        )
                        viewModel.rerollThemeCatalog()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .onGloballyPositioned { c ->
                            val p = c.positionInRoot()
                            rerollCenter = Offset(p.x + c.size.width * 0.5f, p.y + c.size.height * 0.5f)
                        }
                        .testTag("appearance_reroll"),
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reroll", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { viewModel.setThemeLockPolarity(!state.themeLockPolarity) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.05f).height(48.dp).testTag("appearance_lock_polarity"),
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
                    modifier = Modifier.weight(0.95f).height(48.dp).testTag("appearance_undo_theme"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Undo", maxLines = 1)
                }
            }

            // 9 Palette Style modes
            Text("Palette Style", style = MaterialTheme.typography.labelMedium, color = semantics.mutedCaption)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PaletteStyleMode.entries.forEach { ps ->
                    FilterChip(
                        selected = activePaletteStyle == ps,
                        onClick = { viewModel.setPaletteStyleMode(ps) },
                        label = { Text(ps.label, maxLines = 1) },
                        modifier = Modifier.height(48.dp).testTag("palette_style_${ps.name.lowercase()}"),
                    )
                }
            }

            // Validated #HEX seed input
            val hexValid = hexDraft.isBlank() || parseHexColorOrNull(hexDraft) != null
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = hexDraft,
                    onValueChange = { hexDraft = it.take(9) },
                    label = { Text("Custom #HEX seed") },
                    placeholder = { Text("#6E56CF") },
                    singleLine = true,
                    isError = !hexValid,
                    supportingText = if (!hexValid) {
                        { Text("Use #RRGGBB (e.g. #2E8B57)") }
                    } else null,
                    modifier = Modifier.weight(1f).testTag("appearance_hex_seed_input"),
                )
                OutlinedButton(
                    onClick = { viewModel.setSeedHexOverride(hexDraft.ifBlank { null }) },
                    enabled = hexValid,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp).testTag("appearance_hex_apply"),
                ) {
                    Text(if (hexDraft.isBlank()) "Clear" else "Apply")
                }
            }

            HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.6f))
            StudioSwitchRow(
                title = "Material You Dynamic Colors",
                subtitle = "Pull wallpaper accent palette on Android 12+",
                checked = state.materialYouEnabled,
                onCheckedChange = { viewModel.setMaterialYouEnabled(it) },
                testTag = "appearance_material_you",
            )
            StudioSwitchRow(
                title = "Colors from Active Artwork",
                subtitle = "Tint controls gently to match Home engraving",
                checked = state.colorsFromArtwork,
                onCheckedChange = { viewModel.setColorsFromArtwork(it) },
                testTag = "appearance_colors_from_art",
            )
            StudioSwitchRow(
                title = "Sync Theme Across Devices",
                subtitle = if (themeSyncEnabled) "Mirrors colors, art & feel (never Curbox IDs or refresh rate)" else "Keep this device's look separate",
                checked = themeSyncEnabled,
                onCheckedChange = onToggleThemeSync,
                testTag = "appearance_toggle_theme_sync",
            )
        }

        // --- 3. Sub-Page 2: Typography & Fonts ---
        StudioCard(
            highlighted = highlightKey == "appearance_typography",
            testTag = "appearance_typography_card",
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("2 · Typography & Fonts", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text(
                        text = state.customFontDisplayName ?: activeTypography.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                    )
                }
                TextButton(
                    onClick = {
                        CustomFontVault.clearCustomFont(context)
                        viewModel.setCustomFont(null, null)
                        viewModel.setTypographyPairing(TypographyPairing.EDITORIAL_MIXED)
                        fontError = null
                    },
                    modifier = Modifier.height(48.dp).testTag("appearance_reset_font"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset font")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TypographyPairing.entries.forEach { pair ->
                    FilterChip(
                        selected = activeTypography == pair && state.customFontPath == null,
                        onClick = {
                            viewModel.setCustomFont(null, null)
                            viewModel.setTypographyPairing(pair)
                        },
                        label = { Text(pair.label, maxLines = 1) },
                        modifier = Modifier.height(48.dp).testTag("font_pairing_${pair.name.lowercase()}"),
                    )
                }
            }
            OutlinedButton(
                onClick = {
                    fontPickerLauncher.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/x-font-opentype", "*/*"))
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("appearance_import_font"),
            ) {
                Icon(Icons.Rounded.FontDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(state.customFontDisplayName?.let { "Replace Font ($it)" } ?: "Import Custom .ttf / .otf Font")
            }
            if (!fontError.isNullOrBlank()) {
                Text(fontError.orEmpty(), style = MaterialTheme.typography.labelSmall, color = semantics.danger)
            }
            StudioSwitchRow(
                title = "UI Enhancements",
                subtitle = "Enable scalloped badges, magnetic pills & tactile accents",
                checked = state.uiEnhancementsEnabled,
                onCheckedChange = { viewModel.setUiEnhancementsEnabled(it) },
                testTag = "appearance_ui_enhancements",
            )
        }

        // --- 4. Sub-Page 3: Layout Style, Chrome & Home Card Artwork ---
        StudioCard(
            highlighted = highlightKey == "appearance_layout" || highlightKey == "appearance_artwork",
            testTag = "appearance_artwork_card",
            modifier = Modifier.walkthroughTarget(WalkthroughTarget.APPEARANCE_ART_CARD, cornerRadius = cardCorner, padding = 4.dp),
        ) {
            SettingTitleWithInfo(
                title = "3 · Layout, Chrome & Artwork",
                subtitle = "Card style, floating pill dock, wavy sliders & engraving art",
                hint = SettingHintId.BUM_TIME_ART,
            )

            Text("Home Card Layout", style = MaterialTheme.typography.labelMedium, color = semantics.mutedCaption)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HomeCardLayoutStyle.entries.forEach { st ->
                    FilterChip(
                        selected = activeLayout == st,
                        onClick = { viewModel.setHomeCardLayoutStyle(st) },
                        label = { Text(st.label, maxLines = 1) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("home_layout_${st.name.lowercase()}"),
                    )
                }
            }

            Text("Navigation Chrome", style = MaterialTheme.typography.labelMedium, color = semantics.mutedCaption)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NavigationChromeStyle.entries.forEach { ch ->
                    FilterChip(
                        selected = activeChrome == ch,
                        onClick = { viewModel.setNavigationChromeStyle(ch) },
                        label = { Text(ch.label, maxLines = 1) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("nav_chrome_${ch.name.lowercase()}"),
                    )
                }
            }

            StudioSwitchRow(
                title = "Floating Live-Focus Bar",
                subtitle = "Rotating scalloped pill shown above nav while focusing",
                checked = state.floatingLiveFocusBarEnabled,
                onCheckedChange = { viewModel.setFloatingLiveFocusBarEnabled(it) },
                testTag = "appearance_floating_live_focus",
            )
            StudioSwitchRow(
                title = "Actions at Bottom",
                subtitle = "Anchor quick action pills at bottom of cards",
                checked = state.actionsAtBottom,
                onCheckedChange = { viewModel.setActionsAtBottom(it) },
                testTag = "appearance_actions_bottom",
            )
            StudioSwitchRow(
                title = "Immersive Hero",
                subtitle = "Expand hero presence and engraving breathing room",
                checked = state.immersiveHeroEnabled,
                onCheckedChange = { viewModel.setImmersiveHeroEnabled(it) },
                testTag = "appearance_immersive_hero",
            )
            StudioSwitchRow(
                title = "Monochrome Controls",
                subtitle = "Neutralize switches & secondary controls for calm focus",
                checked = state.monochromeControls,
                onCheckedChange = { viewModel.setMonochromeControls(it) },
                testTag = "appearance_monochrome_controls",
            )

            Text("Card Shape Family", style = MaterialTheme.typography.labelMedium, color = semantics.mutedCaption)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CornerShapeFamily.entries.forEach { fam ->
                    FilterChip(
                        selected = activeShape == fam,
                        onClick = { viewModel.setCornerShapeFamily(fam) },
                        label = { Text(fam.label, maxLines = 1) },
                        modifier = Modifier.height(48.dp),
                    )
                }
            }

            Text("Stack Gap", style = MaterialTheme.typography.labelMedium, color = semantics.mutedCaption)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GroupedStackGap.entries.forEach { g ->
                    FilterChip(
                        selected = activeGap == g,
                        onClick = { viewModel.setGroupedStackGap(g) },
                        label = { Text(g.label, maxLines = 1) },
                        modifier = Modifier.weight(1f).height(48.dp),
                    )
                }
            }

            Text("Surface Contrast", style = MaterialTheme.typography.labelMedium, color = semantics.mutedCaption)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SurfaceContrastStyle.entries.forEach { sc ->
                    FilterChip(
                        selected = activeContrast == sc,
                        onClick = { viewModel.setSurfaceContrast(sc) },
                        label = { Text(sc.label, maxLines = 1) },
                        modifier = Modifier.weight(1f).height(48.dp),
                    )
                }
            }

            Text("Progress & Slider Style", style = MaterialTheme.typography.labelMedium, color = semantics.mutedCaption)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SliderVisualStyle.entries.forEach { ss ->
                    FilterChip(
                        selected = activeSliderStyle == ss,
                        onClick = { viewModel.setSliderStyle(ss) },
                        label = { Text(ss.label, maxLines = 1) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("slider_style_${ss.name.lowercase()}"),
                    )
                }
            }

            HabitatDottedSlider(
                label = "Slider Thickness",
                value = state.sliderThicknessDp,
                valueRange = 2f..8f,
                valueLabel = "${"%.1f".format(state.sliderThicknessDp)} dp",
                onValueChange = { viewModel.setSliderThicknessDp(it) },
                onReset = { viewModel.setSliderThicknessDp(4f) },
                testTag = "appearance_slider_thickness",
            )

            HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.6f))
            Text("Home Card Artwork (Boss-Independent)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

            AnimatedVisibility(visible = state.bumTimeShowArt) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    HabitatDottedSlider(
                        label = "Art Opacity",
                        value = state.homeArtOpacity,
                        valueRange = 0.15f..0.75f,
                        valueLabel = "${(state.homeArtOpacity * 100).toInt()}%",
                        onValueChange = { viewModel.setHomeArtOpacity(it) },
                        onReset = { viewModel.setHomeArtOpacity(0.45f) },
                        testTag = "appearance_art_opacity",
                    )
                    StudioSwitchRow(
                        title = "Art Animations",
                        subtitle = "Animate engraving sway & breathing",
                        checked = state.artAnimationsEnabled,
                        onCheckedChange = { viewModel.setArtAnimationsEnabled(it) },
                        testTag = "appearance_art_animations",
                    )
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
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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
                                    color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else semantics.cardSolid,
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 0.75.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                                    ),
                                    modifier = Modifier.width(88.dp).testTag("engraving_plate_${plate.id}"),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isDark) Color(0xFF0E1014) else semantics.cardElevated),
                                        ) {
                                            BossRigRenderer(
                                                slot = PointCloudSlot(assetKey = plate.id, focusArtworkId = plate),
                                                isDark = isDark,
                                                accentColor = MaterialTheme.colorScheme.primary,
                                                reduceMotion = true,
                                                artAnimationsEnabled = false,
                                                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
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

        // --- 5. Sub-Page 4: Motion, Particles & Boss Physics ---
        StudioCard(
            highlighted = highlightKey == "appearance_motion",
            testTag = "appearance_motion_card",
            modifier = Modifier.walkthroughTarget(WalkthroughTarget.APPEARANCE_MOTION_CARD, cornerRadius = cardCorner, padding = 4.dp),
        ) {
            SettingTitleWithInfo(
                title = "4 · Motion, Particles & Boss Physics",
                subtitle = "Spring feel, GPU particle bursts, transitions & articulated rig physics",
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MotionCalibration.entries.forEach { cal ->
                    FilterChip(
                        selected = activeCalibration == cal,
                        onClick = { viewModel.setMotionCalibration(cal) },
                        label = { Text(cal.label, maxLines = 1) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("motion_cal_${cal.name.lowercase()}"),
                    )
                }
            }
            StudioSwitchRow(
                title = "Reduce Motion",
                subtitle = "Calms springs, pauses waves, and disables bursts",
                checked = state.accessibility.reduceMotion,
                onCheckedChange = { viewModel.setReduceMotion(it) },
                testTag = "appearance_reduce_motion",
            )
            Text("Click Particle Bursts", style = MaterialTheme.typography.labelMedium, color = semantics.mutedCaption)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ParticleBurstMode.entries.forEach { bm ->
                    FilterChip(
                        selected = activeBurstMode == bm,
                        onClick = { viewModel.setParticleBurstMode(bm) },
                        label = { Text(bm.label, maxLines = 1) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("particle_burst_${bm.name.lowercase()}"),
                    )
                }
            }
            Text("Transition Style", style = MaterialTheme.typography.labelMedium, color = semantics.mutedCaption)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TransitionStyle.entries.forEach { ts ->
                    FilterChip(
                        selected = activeTransition == ts,
                        onClick = { viewModel.setTransitionStyle(ts) },
                        label = { Text(ts.label, maxLines = 1) },
                        modifier = Modifier.height(48.dp),
                    )
                }
            }
            HabitatDottedSlider(
                label = "Boss Idle Amplitude",
                value = state.bossIdleAmplitude,
                valueRange = 0f..1f,
                valueLabel = "${(state.bossIdleAmplitude * 100).toInt()}%",
                onValueChange = { viewModel.setBossIdleAmplitude(it) },
                onReset = { viewModel.setBossIdleAmplitude(0.75f) },
                testTag = "appearance_boss_idle_amp",
            )
            HabitatDottedSlider(
                label = "Boss Hit Reaction Intensity",
                value = state.bossHitReactionIntensity,
                valueRange = 0f..1f,
                valueLabel = "${(state.bossHitReactionIntensity * 100).toInt()}%",
                onValueChange = { viewModel.setBossHitReactionIntensity(it) },
                onReset = { viewModel.setBossHitReactionIntensity(0.85f) },
                testTag = "appearance_boss_hit_amp",
            )

            HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.6f))
            AdvancedAccordionHeader(
                title = "Fine-Tune Spring Physics (Advanced)",
                subtitle = "Bounce, morph, vibrancy, roundness, magnetic pull & haptics",
                expanded = advancedMotionExpanded,
                onToggle = { advancedMotionExpanded = !advancedMotionExpanded },
                testTag = "appearance_advanced_motion_toggle",
            )
            AnimatedVisibility(visible = advancedMotionExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HabitatDottedSlider("Bounce Intensity", state.bounceIntensity, 0f..1f, "${(state.bounceIntensity * 100).toInt()}%", { viewModel.setBounceIntensity(it) }, { viewModel.setBounceIntensity(0.72f) })
                    HabitatDottedSlider("Shape Morph Amount", state.shapeMorphAmount, 0f..1f, "${(state.shapeMorphAmount * 100).toInt()}%", { viewModel.setShapeMorphAmount(it) }, { viewModel.setShapeMorphAmount(0.72f) })
                    HabitatDottedSlider("Color Vibrancy", state.colorVibrancy, 0f..1f, "${(state.colorVibrancy * 100).toInt()}%", { viewModel.setColorVibrancy(it) }, { viewModel.setColorVibrancy(0.70f) })
                    HabitatDottedSlider("Corner Roundness", state.cornerRoundness, 0f..1f, "${(state.cornerRoundness * 100).toInt()}%", { viewModel.setCornerRoundness(it) }, { viewModel.setCornerRoundness(0.65f) })
                    HabitatDottedSlider("Magnetic Pull Depth", state.magneticPullDepth, 0f..1f, "${(state.magneticPullDepth * 100).toInt()}%", { viewModel.setMagneticPullDepth(it) }, { viewModel.setMagneticPullDepth(0.65f) })
                    Text("Haptic Strength", style = MaterialTheme.typography.labelMedium, color = semantics.mutedCaption)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HapticStrength.entries.forEach { hs ->
                            FilterChip(
                                selected = activeHaptics == hs,
                                onClick = { viewModel.setHapticStrength(hs) },
                                label = { Text(hs.label, maxLines = 1) },
                                modifier = Modifier.height(48.dp),
                            )
                        }
                    }
                    StudioSwitchRow(
                        title = "Touch Jiggle Tilt",
                        subtitle = "Subtle rotational spring on press",
                        checked = state.buttonJiggleTiltEnabled,
                        onCheckedChange = { viewModel.setButtonJiggleTiltEnabled(it) },
                    )
                    OutlinedButton(
                        onClick = { viewModel.resetMotionTuningToPreset() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("appearance_reset_physics"),
                    ) {
                        Text("Reset to Preset")
                    }
                }
            }
        }

        // --- 6. Sub-Page 5: Display & Smoothness (STRICTLY PER-DEVICE!) ---
        StudioCard(
            highlighted = highlightKey == "appearance_display",
            testTag = "appearance_display_card",
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text("5 · Display & Smoothness", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = "PER-DEVICE",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Text(
                text = "Never synced — tune S21 FE and Honor Pad 10 independently.",
                style = MaterialTheme.typography.labelSmall,
                color = semantics.mutedCaption,
            )
            Text("Preferred Refresh Rate", style = MaterialTheme.typography.labelMedium, color = semantics.mutedCaption)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PreferredRefreshRate.entries.forEach { rate ->
                    FilterChip(
                        selected = activeRefresh == rate,
                        onClick = { viewModel.setPreferredRefreshRate(rate) },
                        label = { Text(rate.label, maxLines = 1) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("refresh_rate_${rate.name.lowercase()}"),
                    )
                }
            }
            HabitatDottedSlider(
                label = "Display Density Scale",
                value = state.displayDensityScale,
                valueRange = 0.85f..1.15f,
                valueLabel = "${"%.2f".format(state.displayDensityScale)}×",
                onValueChange = { viewModel.setDisplayDensityScale(it) },
                onReset = { viewModel.setDisplayDensityScale(1.0f) },
                testTag = "appearance_density_scale",
            )
            StudioSwitchRow(
                title = "Landscape Scaling",
                subtitle = "Keep split-pane controls generous when rotated on tablets",
                checked = state.landscapeScaling,
                onCheckedChange = { viewModel.setLandscapeScaling(it) },
                testTag = "appearance_landscape_scaling",
            )
        }

        // --- 7. Sub-Page 6: Modes & App Icons ---
        StudioCard(
            highlighted = highlightKey == "appearance_modes",
            testTag = "appearance_modes_card",
            modifier = Modifier.walkthroughTarget(WalkthroughTarget.APPEARANCE_MODES_CARD, cornerRadius = cardCorner, padding = 4.dp),
        ) {
            Text(
                text = "6 · Modes & App Icons",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Abyssal Mode", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text(
                        text = if (styleState.isAbyssal) "Atmospheric obsidian archive tone" else "Calm high-legibility Paper utility tone",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                    )
                }
                SettingInfoButton(hint = SettingHintId.ABYSSAL_MODE)
                HabitatExpressiveSwitch(
                    checked = styleState.isAbyssal,
                    onCheckedChange = onToggleAbyssalMode,
                    modifier = Modifier.testTag("appearance_toggle_abyssal"),
                )
            }
            HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.6f))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Challenges & 52 Weekly Bosses", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text(
                        text = if (styleState.challengesAndBossesEnabled) "Visible in More tab" else "Hidden — progress & card art unaffected",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                    )
                }
                SettingInfoButton(hint = SettingHintId.CHALLENGES_AND_BOSSES)
                HabitatExpressiveSwitch(
                    checked = styleState.challengesAndBossesEnabled,
                    onCheckedChange = onToggleChallengesAndBosses,
                    modifier = Modifier.testTag("toggle_challenges_and_bosses"),
                )
            }
            StudioSwitchRow(
                title = "Show Boss Card on Home",
                subtitle = if (styleState.challengesAndBossesEnabled) "Shows compact HP card below actions" else "Turn on Bosses above first",
                checked = state.showBossCardOnHome && styleState.challengesAndBossesEnabled,
                enabled = styleState.challengesAndBossesEnabled,
                onCheckedChange = { viewModel.setShowBossCardOnHome(it) },
                testTag = "toggle_boss_card_on_home",
            )
            OutlinedButton(
                onClick = onOpenBossCodex,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_boss_codex_button"),
            ) {
                Text("Open Boss Codex")
            }
            HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.6f))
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
                        Icon(Icons.Rounded.Apps, contentDescription = "App icon", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("App Icon", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text(
                            text = "${state.selectedIconVariant.label} · Pick from 9 adaptive icons",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text("Change", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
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
                Text("Choose App Icon", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                Text(
                    text = "Select any of the 9 adaptive launcher icons. Android updates your home screen icon after applying.",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantics.mutedCaption,
                )
                val rows = remember { BrandIconVariant.entries.chunked(3) }
                rows.forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
private fun StudioSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    testTag: String? = null,
) {
    val semantics = HabitatTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption)
        }
        HabitatExpressiveSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
        )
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

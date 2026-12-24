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
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.rounded.Animation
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
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.ViewAgenda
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.habitat.companion.core.theme.BossArtColorMode
import com.habitat.companion.core.theme.CornerShapeFamily
import com.habitat.companion.core.theme.CustomFontVault
import com.habitat.companion.core.theme.GroupedStackGap
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.HapticStrength
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.MotionCalibration
import com.habitat.companion.core.theme.NavigationChromeStyle
import com.habitat.companion.core.theme.PaletteStyleMode
import com.habitat.companion.core.theme.ParticleBurstMode
import com.habitat.companion.core.theme.SliderVisualStyle
import com.habitat.companion.core.theme.SurfaceContrastStyle
import com.habitat.companion.core.theme.ThemeCatalog
import com.habitat.companion.core.theme.ThemeDisplayMode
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
import com.habitat.companion.ui.components.HabitatDropdownOption
import com.habitat.companion.ui.components.HabitatDropdownRow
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
 * Dropdown-first **Appearance & Feel Studio** with collapsible sections and a pinned live preview:
 * 1. Pinned Live Preview rendering the exact [TimeBankHeroCard] + live articulated [BossRigRenderer].
 * 2. Collapsible sections:
 *    - Theme & Colors (Display Mode, 12 Themes, 7 M3 Palette styles, #HEX seed, sync)
 *    - Typography & Controls (5 pairings, custom .ttf/.otf font import, slider style & thickness)
 *    - Artwork & Layout (Home Card Art, Archival vs Current Boss, BossArtColorMode, 11 plates, Chrome & Shapes)
 *    - Motion & Physics (Calibration, Particles, Transitions, Haptics, Rig sway/hit + Advanced tuning)
 *    - Modes & App Icon (Abyssal Mode, 52 Weekly Bosses, 3x3 adaptive icon picker)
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
    var themeExpanded by rememberSaveable { mutableStateOf(true) }
    var typographyExpanded by rememberSaveable { mutableStateOf(false) }
    var artworkExpanded by rememberSaveable { mutableStateOf(false) }
    var motionExpanded by rememberSaveable { mutableStateOf(false) }
    var modesExpanded by rememberSaveable { mutableStateOf(false) }
    var advancedMotionExpanded by rememberSaveable { mutableStateOf(false) }
    var showEngravingStrip by rememberSaveable { mutableStateOf(false) }
    var showIconPicker by rememberSaveable { mutableStateOf(false) }
    var feelPulseCount by rememberSaveable { mutableIntStateOf(0) }
    var rigPokeKey by remember { mutableLongStateOf(0L) }
    var hexDraft by remember(state.seedHexOverride) { mutableStateOf(state.seedHexOverride.orEmpty()) }
    var fontError by remember { mutableStateOf<String?>(null) }
    var rerollCenter by remember { mutableStateOf(Offset.Zero) }

    // Auto-expand target section when arriving via Settings Search or Walkthrough
    LaunchedEffect(highlightKey) {
        when (highlightKey) {
            "appearance_theme" -> themeExpanded = true
            "appearance_typography" -> typographyExpanded = true
            "appearance_layout", "appearance_artwork" -> artworkExpanded = true
            "appearance_motion" -> motionExpanded = true
            "appearance_modes" -> modesExpanded = true
        }
    }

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
    val activeChrome = NavigationChromeStyle.fromName(state.navigationChromeStyle)
    val activeShape = CornerShapeFamily.fromName(state.cornerShapeFamily)
    val activeGap = GroupedStackGap.fromName(state.groupedStackGap)
    val activeContrast = SurfaceContrastStyle.fromName(state.surfaceContrast)
    val activeSliderStyle = SliderVisualStyle.fromName(state.sliderStyle)
    val activePaletteStyle = PaletteStyleMode.fromName(state.paletteStyleMode)
    val activeBossColorMode = BossArtColorMode.fromName(state.bossArtColorMode)
    val activeTypography = TypographyPairing.fromName(state.typographyPairing)
    val activeBurstMode = ParticleBurstMode.fromName(state.particleBurstMode)
    val activeTransition = TransitionStyle.fromName(state.transitionStyle)
    val activeHaptics = HapticStrength.fromName(state.hapticStrength)
    val cardCorner = tuning.cardCornerDp.coerceAtLeast(14.dp)

    // Pre-built memoized dropdown option lists
    val displayModeOptions = remember {
        ThemeDisplayMode.entries.map { mode ->
            HabitatDropdownOption(
                value = mode,
                label = mode.label,
                subtitle = mode.subtitle,
                icon = when (mode) {
                    ThemeDisplayMode.AUTO -> Icons.Rounded.BrightnessAuto
                    ThemeDisplayMode.PAPER_LIGHT -> Icons.Rounded.LightMode
                    ThemeDisplayMode.DARK_SLATE -> Icons.Rounded.DarkMode
                    ThemeDisplayMode.PURE_BLACK_AMOLED -> Icons.Rounded.Contrast
                },
            )
        }
    }
    val paletteOptions = remember {
        PaletteStyleMode.entries.map { ps ->
            HabitatDropdownOption(value = ps, label = ps.label, icon = Icons.Rounded.Palette)
        }
    }
    val typographyOptions = remember {
        TypographyPairing.entries.map { tp ->
            HabitatDropdownOption(value = tp, label = tp.label, subtitle = tp.subtitle, icon = Icons.Rounded.FontDownload)
        }
    }
    val sliderStyleOptions = remember {
        SliderVisualStyle.entries.map { ss ->
            HabitatDropdownOption(
                value = ss,
                label = ss.label,
                subtitle = if (ss == SliderVisualStyle.WAVY) "Animated wave on active timers" else "Clean solid bar",
                icon = Icons.Rounded.LinearScale,
            )
        }
    }
    val bossColorOptions = remember {
        BossArtColorMode.entries.map { cm ->
            HabitatDropdownOption(
                value = cm,
                label = cm.label,
                subtitle = cm.subtitle,
                icon = Icons.Rounded.AutoAwesome,
            )
        }
    }
    val chromeOptions = remember {
        NavigationChromeStyle.entries.map { ch ->
            HabitatDropdownOption(value = ch, label = ch.label, subtitle = ch.subtitle, icon = Icons.Rounded.ViewAgenda)
        }
    }
    val shapeOptions = remember {
        CornerShapeFamily.entries.map { fam ->
            HabitatDropdownOption(value = fam, label = fam.label, icon = Icons.Rounded.RoundedCorner)
        }
    }
    val gapOptions = remember {
        GroupedStackGap.entries.map { g ->
            HabitatDropdownOption(value = g, label = g.label)
        }
    }
    val contrastOptions = remember {
        SurfaceContrastStyle.entries.map { sc ->
            HabitatDropdownOption(value = sc, label = sc.label)
        }
    }
    val calibrationOptions = remember {
        MotionCalibration.entries.map { cal ->
            HabitatDropdownOption(value = cal, label = cal.label, subtitle = cal.subtitle, icon = Icons.Rounded.Tune)
        }
    }
    val burstOptions = remember {
        ParticleBurstMode.entries.map { bm ->
            HabitatDropdownOption(value = bm, label = bm.label, icon = Icons.Rounded.AutoAwesome)
        }
    }
    val transitionOptions = remember {
        TransitionStyle.entries.map { ts ->
            HabitatDropdownOption(value = ts, label = ts.label, icon = Icons.Rounded.Animation)
        }
    }
    val hapticOptions = remember {
        HapticStrength.entries.map { hs ->
            HabitatDropdownOption(value = hs, label = hs.label, icon = Icons.Rounded.Vibration)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                            text = "LIVE PREVIEW · ${if (state.bumTimeShowArt) "ART" else "CLEAN"}",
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
                                    artOpacity = state.homeArtOpacity,
                                    artAnimationsEnabled = state.artAnimationsEnabled,
                                    bossIdleAmplitude = state.bossIdleAmplitude,
                                    bossHitReactionIntensity = state.bossHitReactionIntensity,
                                    compactPreview = true,
                                )
                            }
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
                                    colorMode = activeBossColorMode,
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

        // --- 2. Theme & Colors (Dropdown-first accordion) ---
        CollapsibleStudioCard(
            title = "1 · Theme & Colors",
            subtitle = "${activeTheme.label} · ${displayMode.label} · ${activePaletteStyle.label}",
            expanded = themeExpanded,
            onToggle = { themeExpanded = !themeExpanded },
            highlighted = highlightKey == "appearance_theme",
            hint = SettingHintId.THEME_SYNC,
            cardTestTag = "appearance_theme_card",
            toggleTestTag = "appearance_theme_toggle",
        ) {
            HabitatDropdownRow(
                title = "Display Mode",
                subtitle = displayMode.subtitle,
                options = displayModeOptions,
                selected = displayMode,
                onSelect = { viewModel.setThemeDisplayMode(it) },
                testTag = "appearance_display_mode_dropdown",
            )
            HabitatDropdownRow(
                title = "Palette Style",
                subtitle = "Material 3 color harmony preset",
                options = paletteOptions,
                selected = activePaletteStyle,
                onSelect = { viewModel.setPaletteStyleMode(it) },
                testTag = "appearance_palette_style_dropdown",
            )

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
                title = "Subtle Click Feedback",
                subtitle = "Uses Android system click sound (honors Silent / Vibrate)",
                checked = com.habitat.companion.core.theme.HabitatFeedback.subtleClickEnabled,
                onCheckedChange = { enabled ->
                    com.habitat.companion.core.theme.HabitatFeedback.subtleClickEnabled = enabled
                    context.getSharedPreferences(
                        com.habitat.companion.core.database.HabitatStyleStore.PREFS_NAME,
                        android.content.Context.MODE_PRIVATE,
                    ).edit().putBoolean("subtle_click_feedback_enabled", enabled).apply()
                },
                testTag = "appearance_subtle_click_feedback",
            )
            StudioSwitchRow(
                title = "Sync Theme Across Devices",
                subtitle = if (themeSyncEnabled) "Mirrors colors, art & feel across paired devices" else "Keep this device's look separate",
                checked = themeSyncEnabled,
                onCheckedChange = onToggleThemeSync,
                testTag = "appearance_toggle_theme_sync",
            )
        }

        // --- 3. Typography & Controls ---
        CollapsibleStudioCard(
            title = "2 · Typography & Controls",
            subtitle = "${state.customFontDisplayName ?: activeTypography.label} · ${activeSliderStyle.label} (${"%.0f".format(state.sliderThicknessDp)}dp)",
            expanded = typographyExpanded,
            onToggle = { typographyExpanded = !typographyExpanded },
            highlighted = highlightKey == "appearance_typography",
            cardTestTag = "appearance_typography_card",
            toggleTestTag = "appearance_typography_toggle",
        ) {
            HabitatDropdownRow(
                title = "Font Pairing",
                subtitle = if (state.customFontDisplayName != null) "Custom: ${state.customFontDisplayName}" else activeTypography.subtitle,
                options = typographyOptions,
                selected = activeTypography,
                onSelect = { pair ->
                    viewModel.setCustomFont(null, null)
                    viewModel.setTypographyPairing(pair)
                },
                testTag = "appearance_font_pairing_dropdown",
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = {
                        fontPickerLauncher.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/x-font-opentype", "*/*"))
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("appearance_import_font"),
                ) {
                    Icon(Icons.Rounded.FontDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = state.customFontDisplayName?.let { "Replace ($it)" } ?: "Import .ttf / .otf",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                    Text("Reset")
                }
            }
            if (!fontError.isNullOrBlank()) {
                Text(fontError.orEmpty(), style = MaterialTheme.typography.labelSmall, color = semantics.danger)
            }

            HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.6f))
            HabitatDropdownRow(
                title = "Timer Progress Style",
                subtitle = "Wavy animates strictly on active Focus & Unlock timers",
                options = sliderStyleOptions,
                selected = activeSliderStyle,
                onSelect = { viewModel.setSliderStyle(it) },
                testTag = "appearance_slider_style_dropdown",
            )
            HabitatDottedSlider(
                label = "Slider Thickness",
                value = state.sliderThicknessDp,
                valueRange = 2f..8f,
                valueLabel = "${"%.1f".format(state.sliderThicknessDp)} dp",
                onValueChange = { viewModel.setSliderThicknessDp(it) },
                onReset = { viewModel.setSliderThicknessDp(4f) },
                testTag = "appearance_slider_thickness",
            )
            StudioSwitchRow(
                title = "Monochrome Controls",
                subtitle = "Neutralize secondary control accents for calm focus",
                checked = state.monochromeControls,
                onCheckedChange = { viewModel.setMonochromeControls(it) },
                testTag = "appearance_monochrome_controls",
            )
        }

        // --- 4. Artwork & Layout ---
        CollapsibleStudioCard(
            title = "3 · Artwork & Layout",
            subtitle = "${if (state.bumTimeShowArt) "Art On · ${activeBossColorMode.label}" else "Clean Card"} · ${activeChrome.label}",
            expanded = artworkExpanded,
            onToggle = { artworkExpanded = !artworkExpanded },
            highlighted = highlightKey == "appearance_layout" || highlightKey == "appearance_artwork",
            hint = SettingHintId.BUM_TIME_ART,
            cardTestTag = "appearance_artwork_card",
            toggleTestTag = "appearance_artwork_toggle",
            modifier = Modifier.walkthroughTarget(WalkthroughTarget.APPEARANCE_ART_CARD, cornerRadius = cardCorner, padding = 4.dp),
        ) {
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
                    HabitatDropdownRow(
                        title = "Boss & Engraving Colors",
                        subtitle = activeBossColorMode.subtitle,
                        options = bossColorOptions,
                        selected = activeBossColorMode,
                        onSelect = { viewModel.setBossArtColorMode(it) },
                        testTag = "appearance_boss_color_mode_dropdown",
                    )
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
                                                colorMode = activeBossColorMode,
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

            HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.6f))
            HabitatDropdownRow(
                title = "Navigation Chrome",
                subtitle = activeChrome.subtitle,
                options = chromeOptions,
                selected = activeChrome,
                onSelect = { viewModel.setNavigationChromeStyle(it) },
                testTag = "appearance_nav_chrome_dropdown",
            )
            HabitatDropdownRow(
                title = "Card Shape Family",
                options = shapeOptions,
                selected = activeShape,
                onSelect = { viewModel.setCornerShapeFamily(it) },
                testTag = "appearance_corner_shape_dropdown",
            )
            HabitatDropdownRow(
                title = "Grouped Stack Gap",
                options = gapOptions,
                selected = activeGap,
                onSelect = { viewModel.setGroupedStackGap(it) },
                testTag = "appearance_stack_gap_dropdown",
            )
            HabitatDropdownRow(
                title = "Surface Contrast",
                options = contrastOptions,
                selected = activeContrast,
                onSelect = { viewModel.setSurfaceContrast(it) },
                testTag = "appearance_surface_contrast_dropdown",
            )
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
        }

        // --- 5. Motion & Physics ---
        CollapsibleStudioCard(
            title = "4 · Motion & Physics",
            subtitle = "${activeCalibration.label} · Bursts: ${activeBurstMode.label} · ${activeTransition.label}",
            expanded = motionExpanded,
            onToggle = { motionExpanded = !motionExpanded },
            highlighted = highlightKey == "appearance_motion",
            cardTestTag = "appearance_motion_card",
            toggleTestTag = "appearance_motion_toggle",
            modifier = Modifier.walkthroughTarget(WalkthroughTarget.APPEARANCE_MOTION_CARD, cornerRadius = cardCorner, padding = 4.dp),
        ) {
            HabitatDropdownRow(
                title = "Motion Calibration",
                subtitle = activeCalibration.subtitle,
                options = calibrationOptions,
                selected = activeCalibration,
                onSelect = { viewModel.setMotionCalibration(it) },
                testTag = "appearance_motion_cal_dropdown",
            )
            HabitatDropdownRow(
                title = "Particle Effects",
                subtitle = "Fires selectively on Boss hits & earned victories",
                options = burstOptions,
                selected = activeBurstMode,
                onSelect = { viewModel.setParticleBurstMode(it) },
                testTag = "appearance_particle_burst_dropdown",
            )
            HabitatDropdownRow(
                title = "Transition Style",
                options = transitionOptions,
                selected = activeTransition,
                onSelect = { viewModel.setTransitionStyle(it) },
                testTag = "appearance_transition_style_dropdown",
            )
            HabitatDropdownRow(
                title = "Haptic Strength",
                options = hapticOptions,
                selected = activeHaptics,
                onSelect = { viewModel.setHapticStrength(it) },
                testTag = "appearance_haptic_strength_dropdown",
            )

            StudioSwitchRow(
                title = "Reduce Motion",
                subtitle = "Calms springs, pauses waves, and disables bursts",
                checked = state.accessibility.reduceMotion,
                onCheckedChange = { viewModel.setReduceMotion(it) },
                testTag = "appearance_reduce_motion",
            )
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
                subtitle = "Bounce, morph, vibrancy, roundness, magnetic pull & jiggle",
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

        // --- 6. Modes & App Icon ---
        CollapsibleStudioCard(
            title = "5 · Modes & App Icon",
            subtitle = formatModesSummarySubtitle(
                themeLabel = state.themePreset.name,
                displayMode = displayMode,
                isDark = isDark,
                isAbyssal = styleState.isAbyssal,
                bossesEnabled = styleState.challengesAndBossesEnabled,
                iconLabel = state.selectedIconVariant.label,
            ),
            expanded = modesExpanded,
            onToggle = { modesExpanded = !modesExpanded },
            highlighted = highlightKey == "appearance_modes",
            cardTestTag = "appearance_modes_card",
            toggleTestTag = "appearance_modes_toggle",
            modifier = Modifier.walkthroughTarget(WalkthroughTarget.APPEARANCE_MODES_CARD, cornerRadius = cardCorner, padding = 4.dp),
        ) {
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
private fun CollapsibleStudioCard(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    highlighted: Boolean,
    cardTestTag: String,
    toggleTestTag: String,
    modifier: Modifier = Modifier,
    hint: SettingHintId? = null,
    content: @Composable ColumnScope.() -> Unit,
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
        modifier = modifier.fillMaxWidth().testTag(cardTestTag),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag(toggleTestTag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (hint != null) {
                    SettingInfoButton(hint = hint)
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                exit = fadeOut() + shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.55f))
                    content()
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

/** Pure-JVM dynamic summary subtitle for `5 · Modes & App Icon`. */
fun formatModesSummarySubtitle(
    themeLabel: String,
    displayMode: ThemeDisplayMode,
    isDark: Boolean,
    isAbyssal: Boolean,
    bossesEnabled: Boolean,
    iconLabel: String,
): String {
    val polarity = when (displayMode) {
        ThemeDisplayMode.PURE_BLACK_AMOLED -> "AMOLED"
        ThemeDisplayMode.PAPER_LIGHT -> "Paper"
        ThemeDisplayMode.DARK_SLATE -> "Dark"
        ThemeDisplayMode.AUTO -> if (isDark) "Dark" else "Light"
    }
    val stylePrefix = if (isAbyssal) "Abyssal · $polarity" else polarity
    val bosses = if (bossesEnabled) "Bosses On" else "Bosses Off"
    val cleanTheme = themeLabel
        .replace('_', ' ')
        .trim()
        .lowercase()
        .split(' ')
        .filter { it.isNotBlank() }
        .joinToString(" ") { word -> word.replaceFirstChar { it.uppercaseChar() } }
        .ifBlank { "Default" }
    return "$cleanTheme · $stylePrefix · $bosses · $iconLabel"
}

package com.habitat.companion.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterVintage
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MotionPhotosOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.data.HabitatStyleState
import com.habitat.companion.data.HabitatStyleStore
import com.habitat.companion.data.HabitatVisualStyleMode
import com.habitat.companion.data.LocalHabitatStyle
import com.habitat.companion.ui.components.AmbientDustParticlesCanvas
import com.habitat.companion.ui.components.DurationWheelDialog
import com.habitat.companion.ui.components.EngravedHairlineDivider
import com.habitat.companion.ui.components.ExpressiveButtonGroup
import com.habitat.companion.ui.components.ExpressiveOption
import com.habitat.companion.ui.components.HabitatBrandIcon
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.HabitatSectionHeader
import com.habitat.companion.ui.components.HabitatSettingRow
import com.habitat.companion.ui.components.HabitatSliderRow
import com.habitat.companion.ui.components.HabitatSurfaceCard
import com.habitat.companion.ui.components.HabitatTokens
import com.habitat.companion.ui.components.SegmentedGroup
import com.habitat.companion.ui.components.SegmentedSurface
import com.habitat.companion.ui.components.SegmentedSwitchRow
import com.habitat.companion.ui.components.StatusBadge
import com.habitat.companion.ui.components.ThemeSwatchChip
import com.habitat.companion.ui.components.carvedCornerFiligree
import com.habitat.companion.ui.components.iconForTab
import com.habitat.companion.ui.components.rememberResponsiveMetrics
import com.habitat.companion.ui.components.scaledEngravedDisplay
import com.habitat.companion.ui.components.scaledEngravedEyebrow
import com.habitat.companion.ui.components.scaledEngravedHero
import com.habitat.companion.ui.overlays.walkthroughTarget
import com.habitat.companion.ui.sheets.BossThemesTabContent
import com.habitat.companion.ui.sheets.FrameTabContent
import com.habitat.companion.ui.sheets.LayoutAndAudioControls
import com.habitat.companion.ui.sheets.LookTabContent
import com.habitat.companion.ui.sheets.MatrixTabContent
import com.habitat.companion.ui.sheets.MiniFocusPillPreview
import com.habitat.companion.ui.sheets.RandomizerTabContent
import com.habitat.companion.ui.sheets.SystemTabContent
import com.habitat.companion.ui.state.CustomizeTab
import com.habitat.companion.ui.state.EscalationMode
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.ThemeSourceMode
import com.habitat.companion.ui.state.ThemeTone
import com.habitat.companion.ui.theme.AccentIntensity
import com.habitat.companion.ui.theme.CardOpacityPreset
import com.habitat.companion.ui.theme.DensityPreset
import com.habitat.companion.ui.theme.DockStyle
import com.habitat.companion.ui.theme.DotMatrixIntensity
import com.habitat.companion.ui.theme.DotMatrixPattern
import com.habitat.companion.ui.theme.FocusLauncherMode
import com.habitat.companion.ui.theme.HabitatHaptics
import com.habitat.companion.ui.theme.HabitatMono
import com.habitat.companion.ui.theme.HabitatTextTokens
import com.habitat.companion.ui.theme.HabitatTheme
import com.habitat.companion.ui.theme.HapticsLevel
import com.habitat.companion.ui.theme.HeroTopStat
import com.habitat.companion.ui.theme.MotionPreset
import com.habitat.companion.ui.theme.ShapeProfile
import com.habitat.companion.ui.theme.SurfaceStyle
import com.habitat.companion.ui.theme.ThemePolarity
import com.habitat.companion.ui.theme.ThemePreset
import com.habitat.companion.ui.theme.copy
import com.habitat.companion.ui.theme.defaultCardOpacityFor
import com.habitat.companion.ui.theme.resolveThemePalette
import com.habitat.companion.ui.theme.resolveToneAdjustedPalette
import kotlin.math.abs
import kotlin.math.roundToInt

/** Sections inside the Customization inner tab controlling theme, dot artwork, launcher icon, and feel/rules. */
enum class CustomizationHubSection(val label: String) {
    THEME("Theme"),
    ARTWORK("Art"),
    IDENTITY("Icon"),
    FEEL_RULES("Feel"),
}

private val SOFT_NEUTRAL_PRESETS = listOf(
    ThemePreset.PAPER,
    ThemePreset.SAGE,
    ThemePreset.SKY,
    ThemePreset.WALLPAPER,
)

private val ATMOSPHERIC_PRESETS = listOf(
    ThemePreset.INK,
    ThemePreset.LAVENDER,
    ThemePreset.BLUSH,
    ThemePreset.CLAY,
)

/**
 * Embeddable Customization tab body rendered strictly inside Settings -> Customization.
 * No floating modal chrome, no BackHandler, no duplicate statusBarsPadding.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomizationTabContent(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    styleStore: HabitatStyleStore,
    styleState: HabitatStyleState,
    isCompactWidth: Boolean,
    isLargeFontScale: Boolean,
    initialTab: CustomizeTab = state.customizeTab,
    onOpenWalkthrough: () -> Unit,
    onOpenSystemSurfaces: () -> Unit = { viewModel.setShowSystemSurfacesSheet(true) },
    modifier: Modifier = Modifier,
    controlledSection: CustomizationHubSection? = null,
    onSelectSection: ((CustomizationHubSection) -> Unit)? = null,
    controlledAtmosphericExpanded: Boolean? = null,
    onToggleAtmosphericExpanded: ((Boolean) -> Unit)? = null,
    showInlinePreview: Boolean = true,
    controlledIconMask: String? = null,
    onSelectControlledIconMask: ((String) -> Unit)? = null,
    walkthroughRequesters: Map<String, BringIntoViewRequester> = emptyMap(),
) {
    val semantics = HabitatTheme.colors
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val isDark = when (state.polarity) {
        ThemePolarity.AUTO -> systemDark
        ThemePolarity.DARK -> true
        ThemePolarity.LIGHT -> false
    }
    val effectiveAmoled = isDark && state.amoledInk
    val resolvedOpacity = (state.cardOpacityOverride ?: defaultCardOpacityFor(isDark, effectiveAmoled)).coerceIn(0.68f, 1f)
    val basePreview = resolveThemePalette(
        preset = state.themePreset,
        isDark = isDark,
        amoledEnabled = effectiveAmoled,
        context = context,
        surfaceStyle = state.surfaceStyle,
        accentIntensity = state.accentIntensity,
        cardOpacity = resolvedOpacity,
    )
    val preview = resolveToneAdjustedPalette(
        baseResolved = basePreview,
        tone = state.themeTone,
        preset = state.themePreset,
        isDark = isDark,
        effectiveAmoled = effectiveAmoled,
        resolvedOpacity = resolvedOpacity,
    )
    // Match active Boss/Randomizer custom palette override if applied
    val hasCustomPalette = state.customPalette != null
    val previewPrimary = if (hasCustomPalette) MaterialTheme.colorScheme.primary else preview.colorScheme.primary
    val previewOnPrimary = if (hasCustomPalette) MaterialTheme.colorScheme.onPrimary else preview.colorScheme.onPrimary
    val previewOnSurface = if (hasCustomPalette) MaterialTheme.colorScheme.onSurface else preview.colorScheme.onSurface
    val previewCanvas = if (hasCustomPalette) semantics.canvas else preview.semantics.canvas
    val previewCard = if (hasCustomPalette) semantics.card else preview.semantics.card
    val previewCardSolid = if (hasCustomPalette) semantics.cardSolid else preview.semantics.cardSolid
    val previewBorder = if (hasCustomPalette) semantics.subtleBorder else preview.semantics.subtleBorder

    var localActiveSection by remember(initialTab) {
        mutableStateOf(
            when (initialTab) {
                CustomizeTab.BOSS_THEMES, CustomizeTab.RANDOMIZER -> CustomizationHubSection.THEME
                CustomizeTab.MATRIX -> CustomizationHubSection.ARTWORK
                CustomizeTab.FRAME -> CustomizationHubSection.IDENTITY
                CustomizeTab.SYSTEM -> CustomizationHubSection.FEEL_RULES
            },
        )
    }
    val activeSection = controlledSection ?: localActiveSection
    val updateActiveSection: (CustomizationHubSection) -> Unit = { next ->
        if (onSelectSection != null) onSelectSection(next) else localActiveSection = next
    }
    var keepPaletteOnToneSwitch by remember { mutableStateOf(false) }
    var localSelectedIconMask by remember { mutableStateOf("Squircle") }
    val selectedIconMask = controlledIconMask ?: localSelectedIconMask
    val updateIconMask: (String) -> Unit = { next ->
        if (onSelectControlledIconMask != null) onSelectControlledIconMask(next) else localSelectedIconMask = next
    }
    var confirmReset by remember { mutableStateOf(false) }
    var editingPresetIndex by remember { mutableStateOf<Int?>(null) }
    var addingPreset by remember { mutableStateOf(false) }
    var localAtmosphericExpanded by remember { mutableStateOf(styleState.isAbyssal) }
    val atmosphericExpanded = controlledAtmosphericExpanded ?: localAtmosphericExpanded
    val toggleAtmospheric: () -> Unit = {
        val next = !atmosphericExpanded
        if (onToggleAtmosphericExpanded != null) onToggleAtmosphericExpanded(next) else localAtmosphericExpanded = next
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("customization_tab_content"),
        verticalArrangement = Arrangement.spacedBy(HabitatTokens.sectionGap),
    ) {
        // 1. Live Preview Header Card (omitted here when rendered in right supporting pane on 600dp+ tablets)
        if (showInlinePreview) {
            CustomizationLivePreviewHeader(
                state = state,
                styleState = styleState,
                previewPrimary = previewPrimary,
                previewOnPrimary = previewOnPrimary,
                previewOnSurface = previewOnSurface,
                previewCanvas = previewCanvas,
                previewCard = previewCard,
                previewCardSolid = previewCardSolid,
                previewBorder = previewBorder,
                resolvedOpacity = resolvedOpacity,
                selectedIconMask = selectedIconMask,
                polarityLabel = "${state.polarity.label} · ${if (effectiveAmoled) "AMOLED" else if (isDark) "Dark" else "Light"}",
                isCompactWidth = isCompactWidth,
                isLargeFontScale = isLargeFontScale,
                modifier = Modifier
                    .then(walkthroughRequesters["settings_live_preview"]?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier)
                    .walkthroughTarget("settings_live_preview", cornerRadius = 18.dp, padding = 4.dp),
            )
        }

        // 2. Quick Utility Actions Row (Undo / Random Roll)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HabitatPillButton(
                onClick = { viewModel.undoRandomTheme() },
                enabled = state.randomizerHistory.size >= 2,
                containerColor = semantics.cardSolid,
                contentColor = MaterialTheme.colorScheme.onSurface,
                minHeight = HabitatTokens.minTouchTarget,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Undo", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
            HabitatPillButton(
                onClick = { viewModel.rollRandomTheme() },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                minHeight = HabitatTokens.minTouchTarget,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Roll Theme", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }

        // 3. Hub Section Selector (scroll-safe at 1.3x fontScale)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CustomizationHubSection.entries.forEach { section ->
                val selected = activeSection == section
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(HabitatTokens.pillCorner))
                        .background(if (selected) MaterialTheme.colorScheme.primary else semantics.cardSolid)
                        .border(
                            0.75.dp,
                            if (selected) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                            RoundedCornerShape(HabitatTokens.pillCorner),
                        )
                        .clickable {
                            confirmReset = false
                            updateActiveSection(section)
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("custom_hub_tab_${section.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = section.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 4. Active Section Body
        AnimatedContent(
            targetState = activeSection,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "customHubSection",
        ) { section ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(HabitatTokens.cardGap),
            ) {
                when (section) {
                    CustomizationHubSection.THEME -> ThemeHubSection(
                        state = state,
                        styleStore = styleStore,
                        styleState = styleState,
                        isDark = isDark,
                        effectiveAmoled = effectiveAmoled,
                        keepPalette = keepPaletteOnToneSwitch,
                        onToggleKeepPalette = { keepPaletteOnToneSwitch = it },
                        atmosphericExpanded = atmosphericExpanded,
                        onToggleAtmospheric = toggleAtmospheric,
                        viewModel = viewModel,
                        walkthroughRequesters = walkthroughRequesters,
                    )
                    CustomizationHubSection.ARTWORK -> ArtworkHubSection(
                        state = state,
                        styleStore = styleStore,
                        styleState = styleState,
                        viewModel = viewModel,
                        walkthroughRequesters = walkthroughRequesters,
                    )
                    CustomizationHubSection.IDENTITY -> IdentityHubSection(
                        state = state,
                        viewModel = viewModel,
                        selectedIconMask = selectedIconMask,
                        onSelectIconMask = updateIconMask,
                        walkthroughRequesters = walkthroughRequesters,
                    )
                    CustomizationHubSection.FEEL_RULES -> FeelAndRulesHubSection(
                        state = state,
                        styleStore = styleStore,
                        styleState = styleState,
                        isDark = isDark,
                        effectiveAmoled = effectiveAmoled,
                        viewModel = viewModel,
                        confirmReset = confirmReset,
                        onRequestReset = { confirmReset = true },
                        onCancelReset = { confirmReset = false },
                        onConfirmReset = {
                            viewModel.resetAppearanceToDefaults()
                            styleStore.resetToSoftDefault()
                            confirmReset = false
                        },
                        onEditSlot = { editingPresetIndex = it },
                        onAddSlot = { addingPreset = true },
                        onOpenWalkthrough = onOpenWalkthrough,
                        onOpenSystemSurfaces = onOpenSystemSurfaces,
                    )
                }
            }
        }
    }

    val editIdx = editingPresetIndex
    if (editIdx != null && editIdx in state.quickDurationPresets.indices) {
        DurationWheelDialog(
            title = "Edit Preset Slot",
            initialMinutes = state.quickDurationPresets[editIdx],
            onDismiss = { editingPresetIndex = null },
            onConfirm = { minutes ->
                viewModel.updateQuickDurationSlot(editIdx, minutes)
                editingPresetIndex = null
            },
            confirmLabel = "Save",
        )
    }
    if (addingPreset) {
        DurationWheelDialog(
            title = "Add Quick Preset",
            initialMinutes = 30,
            onDismiss = { addingPreset = false },
            onConfirm = { minutes ->
                viewModel.addQuickDurationPreset(minutes)
                addingPreset = false
            },
            confirmLabel = "Add",
        )
    }
}

/**
 * Legacy full-screen wrapper retained for source compatibility; primary mount is
 * CustomizationTabContent embedded directly inside Settings -> Customization.
 */
@Composable
fun CustomizationScreen(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    initialTab: CustomizeTab = state.customizeTab,
    onDismiss: () -> Unit,
    onOpenWalkthrough: () -> Unit = {
        onDismiss()
        viewModel.setShowOnboardingPreview(true)
    },
    sharedStyleStore: HabitatStyleStore? = null,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val styleStore = sharedStyleStore ?: remember(context) { HabitatStyleStore(context.applicationContext) }
    val styleState = LocalHabitatStyle.current
    val semantics = HabitatTheme.colors

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(semantics.canvas)
            .statusBarsPadding()
            .displayCutoutPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("customization_screen"),
    ) {
        val metrics = rememberResponsiveMetrics(maxWidthDp = maxWidth)
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = metrics.horizontalPadding, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "CUSTOMIZATION",
                    style = scaledEngravedHero(metrics.isCompactWidth, metrics.isLargeFontScale),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .widthIn(max = HabitatTokens.maxSingleColumnWidth)
                    .align(Alignment.CenterHorizontally)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalPadding, vertical = 8.dp),
            ) {
                CustomizationTabContent(
                    state = state,
                    viewModel = viewModel,
                    styleStore = styleStore,
                    styleState = styleState,
                    isCompactWidth = metrics.isCompactWidth,
                    isLargeFontScale = metrics.isLargeFontScale,
                    initialTab = initialTab,
                    onOpenWalkthrough = onOpenWalkthrough,
                    onOpenSystemSurfaces = {
                        onDismiss()
                        viewModel.setShowSystemSurfacesSheet(true)
                    },
                )
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun CustomizationLivePreviewHeader(
    state: HabitatUiState,
    styleState: HabitatStyleState,
    previewPrimary: Color,
    previewOnPrimary: Color,
    previewOnSurface: Color,
    previewCanvas: Color,
    previewCard: Color,
    previewCardSolid: Color,
    previewBorder: Color,
    resolvedOpacity: Float,
    selectedIconMask: String,
    polarityLabel: String,
    isCompactWidth: Boolean,
    isLargeFontScale: Boolean,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val outerShape = RoundedCornerShape(HabitatTokens.cardCorner)
    val innerShape = RoundedCornerShape(if (styleState.isAbyssal) 4.dp else 12.dp)
    val activeTabs = state.navigationConfig.sanitized().activeTabs
    val iconMaskShape = when (selectedIconMask) {
        "Circle" -> CircleShape
        "Rounded" -> RoundedCornerShape(7.dp)
        else -> RoundedCornerShape(10.dp)
    }
    val isMonoMask = selectedIconMask == "Mono"
    val showParticles = styleState.ambientDustParticlesEnabled && !state.effectiveReduceMotion

    val previewGradientBrush = remember(previewCanvas, previewPrimary, previewCardSolid, styleState.isAbyssal) {
        Brush.linearGradient(
            colors = listOf(
                previewCanvas,
                previewPrimary.copy(alpha = if (styleState.isAbyssal) 0.24f else 0.18f),
                previewCardSolid.copy(alpha = 0.92f),
            ),
        )
    }
    val abyssalVignetteBrush = remember {
        Brush.radialGradient(
            colors = listOf(
                Color.Transparent,
                Color.Black.copy(alpha = 0.42f),
            ),
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(outerShape)
            .background(previewGradientBrush)
            .then(
                if (styleState.isAbyssal) {
                    Modifier.background(abyssalVignetteBrush)
                } else {
                    Modifier
                },
            )
            .border(
                if (styleState.isAbyssal) 1.dp else 0.75.dp,
                previewBorder.copy(alpha = if (styleState.isAbyssal) 0.9f else 0.65f),
                outerShape,
            ),
    ) {
        // Omitted completely from composition when disabled or under reduce motion
        if (showParticles) {
            AmbientDustParticlesCanvas(
                tintColor = previewOnSurface,
                fogColor = previewPrimary,
                reduceMotion = false,
                intensity = if (styleState.isAbyssal) 0.9f else 0.55f,
                modifier = Modifier.matchParentSize(),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .carvedCornerFiligree(
                    color = previewPrimary.copy(alpha = 0.65f),
                    enabled = styleState.cornerFiligreeEnabled,
                    cornerLengthDp = 14.dp,
                    insetDp = 8.dp,
                    strokeDp = 1.dp,
                    showDiamonds = styleState.cornerFiligreeEnabled,
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Top bar: Live Preview eyebrow + Mode/Polarity badge + App Icon thumbnail
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(iconMaskShape)
                        .background(if (isMonoMask) previewPrimary.copy(alpha = 0.22f) else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    HabitatBrandIcon(
                        variant = state.selectedIconVariant,
                        size = if (isMonoMask) 22.dp else 28.dp,
                        dotColor = if (isMonoMask) previewOnSurface else Color(state.selectedIconVariant.fgColorHex),
                        monochrome = isMonoMask,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (styleState.engravedSerifEnabled) "LIVE PREVIEW" else "Live Preview",
                        style = scaledEngravedEyebrow(isCompactWidth, isLargeFontScale),
                        color = previewPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${state.themePreset.label} · ${styleState.styleMode.label}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                        color = previewOnSurface.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusBadge(
                    label = polarityLabel,
                    containerColor = previewPrimary.copy(alpha = 0.16f),
                    contentColor = previewPrimary,
                )
            }

            // Inner translucent card demonstrating real CardOpacityPreset alpha over the backdrop
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(innerShape)
                    .background(previewCard)
                    .border(0.75.dp, previewBorder.copy(alpha = 0.75f), innerShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (styleState.engravedSerifEnabled) "SANCTUM OF FOCUS" else "Sanctum of Focus",
                        style = scaledEngravedDisplay(isCompactWidth, isLargeFontScale),
                        color = previewOnSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${(resolvedOpacity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HabitatMono,
                            fontFeatureSettings = "tnum",
                        ),
                        color = previewPrimary,
                    )
                }
                EngravedHairlineDivider(color = previewPrimary.copy(alpha = if (styleState.isAbyssal) 0.85f else 0.35f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(previewPrimary))
                        Box(Modifier.size(14.dp).clip(CircleShape).background(previewOnSurface.copy(alpha = 0.7f)))
                        Box(Modifier.size(14.dp).clip(CircleShape).background(semantics.positive))
                        Text(
                            text = selectedIconMask,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                            color = previewOnSurface.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(if (styleState.isAbyssal) 4.dp else HabitatTokens.pillCorner))
                            .background(previewPrimary)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "Action",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = previewOnPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }

            // Miniature FocusArtworkId stage + DotShape matrix preview
            MiniFocusPillPreview(
                state = state,
                modifier = Modifier.fillMaxWidth(),
            )

            // Compact NavPreset bottom-bar layout strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(if (styleState.isAbyssal) 2.dp else HabitatTokens.pillCorner))
                    .background(previewCardSolid.copy(alpha = 0.88f))
                    .border(0.75.dp, previewBorder.copy(alpha = 0.7f), RoundedCornerShape(if (styleState.isAbyssal) 2.dp else HabitatTokens.pillCorner))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                activeTabs.forEachIndexed { idx, tabId ->
                    val selected = idx == 0
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(if (styleState.isAbyssal) 2.dp else 10.dp))
                            .background(if (selected) previewPrimary.copy(alpha = 0.18f) else Color.Transparent)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Icon(
                            imageVector = iconForTab(tabId),
                            contentDescription = copy.tabLabel(tabId),
                            tint = if (selected) previewPrimary else previewOnSurface.copy(alpha = 0.56f),
                            modifier = Modifier.size(13.dp),
                        )
                        if (state.navigationConfig.showTabLabels && !isCompactWidth && !isLargeFontScale) {
                            Text(
                                text = copy.tabLabel(tabId),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) previewPrimary else previewOnSurface.copy(alpha = 0.56f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Tiny tactile & motion status strip
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StatusBadge(
                    label = "Haptics: ${if (styleState.hapticsEnabled) "On" else "Off"}",
                    containerColor = if (styleState.hapticsEnabled) semantics.positiveContainer.copy(alpha = 0.72f) else previewCardSolid.copy(alpha = 0.85f),
                    contentColor = if (styleState.hapticsEnabled) semantics.onPositiveContainer else previewOnSurface.copy(alpha = 0.68f),
                )
                StatusBadge(
                    label = if (state.effectiveReduceMotion) "Motion: Reduced" else "Motion: Live",
                    containerColor = previewCardSolid.copy(alpha = 0.85f),
                    contentColor = previewOnSurface.copy(alpha = 0.78f),
                )
            }
        }
    }
}

/**
 * Standalone live preview card for two-pane 600dp+ Settings -> Customization layouts.
 */
@Composable
fun CustomizationLivePreviewCard(
    state: HabitatUiState,
    styleState: HabitatStyleState,
    selectedIconMask: String,
    isCompactWidth: Boolean,
    isLargeFontScale: Boolean,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val isDark = when (state.polarity) {
        ThemePolarity.AUTO -> systemDark
        ThemePolarity.DARK -> true
        ThemePolarity.LIGHT -> false
    }
    val effectiveAmoled = isDark && state.amoledInk
    val resolvedOpacity = (state.cardOpacityOverride ?: defaultCardOpacityFor(isDark, effectiveAmoled)).coerceIn(0.68f, 1f)
    val basePreview = resolveThemePalette(
        preset = state.themePreset,
        isDark = isDark,
        amoledEnabled = effectiveAmoled,
        context = context,
        surfaceStyle = state.surfaceStyle,
        accentIntensity = state.accentIntensity,
        cardOpacity = resolvedOpacity,
    )
    val preview = resolveToneAdjustedPalette(
        baseResolved = basePreview,
        tone = state.themeTone,
        preset = state.themePreset,
        isDark = isDark,
        effectiveAmoled = effectiveAmoled,
        resolvedOpacity = resolvedOpacity,
    )
    val hasCustomPalette = state.customPalette != null
    CustomizationLivePreviewHeader(
        state = state,
        styleState = styleState,
        previewPrimary = if (hasCustomPalette) MaterialTheme.colorScheme.primary else preview.colorScheme.primary,
        previewOnPrimary = if (hasCustomPalette) MaterialTheme.colorScheme.onPrimary else preview.colorScheme.onPrimary,
        previewOnSurface = if (hasCustomPalette) MaterialTheme.colorScheme.onSurface else preview.colorScheme.onSurface,
        previewCanvas = if (hasCustomPalette) semantics.canvas else preview.semantics.canvas,
        previewCard = if (hasCustomPalette) semantics.card else preview.semantics.card,
        previewCardSolid = if (hasCustomPalette) semantics.cardSolid else preview.semantics.cardSolid,
        previewBorder = if (hasCustomPalette) semantics.subtleBorder else preview.semantics.subtleBorder,
        resolvedOpacity = resolvedOpacity,
        selectedIconMask = selectedIconMask,
        polarityLabel = "${state.polarity.label} · ${if (effectiveAmoled) "AMOLED" else if (isDark) "Dark" else "Light"}",
        isCompactWidth = isCompactWidth,
        isLargeFontScale = isLargeFontScale,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeHubSection(
    state: HabitatUiState,
    styleStore: HabitatStyleStore,
    styleState: HabitatStyleState,
    isDark: Boolean,
    effectiveAmoled: Boolean,
    keepPalette: Boolean,
    onToggleKeepPalette: (Boolean) -> Unit,
    atmosphericExpanded: Boolean,
    onToggleAtmospheric: () -> Unit,
    viewModel: HabitatViewModel,
    walkthroughRequesters: Map<String, BringIntoViewRequester> = emptyMap(),
) {
    val semantics = HabitatTheme.colors

    // Primary Style Mode: Normal (Soft) vs Abyssal
    HabitatSectionHeader(title = "Visual Style Mode")
    HabitatSurfaceCard(
        elevated = true,
        modifier = Modifier
            .then(walkthroughRequesters["settings_style_mode"]?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier)
            .walkthroughTarget("settings_style_mode", cornerRadius = 16.dp, padding = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HabitatVisualStyleMode.entries.forEach { mode ->
                val selected = styleState.styleMode == mode
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                        .background(if (selected) MaterialTheme.colorScheme.primaryContainer else semantics.cardHighest)
                        .border(
                            if (selected) 1.5.dp else 0.75.dp,
                            if (selected) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                            RoundedCornerShape(HabitatTokens.controlCorner),
                        )
                        .clickable {
                            styleStore.setStyleMode(mode)
                            if (mode == HabitatVisualStyleMode.NORMAL_SOFT) {
                                viewModel.setThemeTone(ThemeTone.STANDARD, applyMatchingPalette = false)
                                viewModel.setAmbientDriftEnabled(false)
                                viewModel.setBreathingEnabled(false)
                            } else {
                                viewModel.setThemeTone(ThemeTone.ABYSSAL_ARCHIVE, applyMatchingPalette = false)
                            }
                        }
                        .padding(12.dp)
                        .testTag("style_mode_${mode.id}"),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (mode == HabitatVisualStyleMode.NORMAL_SOFT) {
                            "Soft default · clean & quiet"
                        } else {
                            "Dramatic serif & atmospheric"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    val haptics = LocalHapticFeedback.current
    HabitatSectionHeader(title = "Feel & Motion")
    SegmentedGroup(
        modifier = Modifier
            .then(walkthroughRequesters["settings_feel_haptics"]?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier)
            .walkthroughTarget("settings_feel_haptics", cornerRadius = 18.dp, padding = 4.dp),
    ) {
        SegmentedSwitchRow(
            index = 0,
            count = 2,
            title = "Haptic Feedback",
            subtitle = if (styleState.hapticsEnabled) {
                "Subtle tactile ticks on unlocks, boss hits & buttons"
            } else {
                "All in-app haptics silenced"
            },
            leadingIcon = Icons.Rounded.Vibration,
            checked = styleState.hapticsEnabled,
            containerColor = semantics.cardSolid,
            modifier = Modifier.testTag("settings_feel_haptics_switch"),
            onCheckedChange = { enabled ->
                styleStore.setHapticsEnabled(enabled)
                HabitatHaptics.enabled = enabled && !state.effectiveReduceMotion
                if (enabled) {
                    HabitatHaptics.playTestTick(haptics, reduceMotion = state.effectiveReduceMotion)
                }
            },
        )
        SegmentedSwitchRow(
            index = 1,
            count = 2,
            title = "Reduce Motion",
            subtitle = "Calm snaps & cross-fades across transitions & tours",
            leadingIcon = Icons.Rounded.MotionPhotosOff,
            checked = state.accessibility.reduceMotion,
            containerColor = semantics.cardSolid,
            onCheckedChange = { viewModel.setReduceMotion(it) },
        )
    }

    HabitatSectionHeader(title = "Polarity & AMOLED")
    ExpressiveButtonGroup(
        options = ThemePolarity.entries.map { ExpressiveOption(it, it.label) },
        selected = state.polarity,
        onSelect = { viewModel.selectPolarity(it) },
        containerColor = semantics.cardSolid,
    )
    SegmentedGroup {
        SegmentedSwitchRow(
            index = 0,
            count = 1,
            title = "True Black AMOLED",
            subtitle = if (isDark) {
                "Pure #000000 canvas + crisp hairlines across all 8 presets"
            } else {
                "Switch polarity to Dark or Auto (Dark) to enable"
            },
            leadingIcon = Icons.Rounded.DarkMode,
            checked = state.amoledInk,
            enabled = isDark,
            containerColor = semantics.cardSolid,
            onCheckedChange = { viewModel.setAmoledInk(it) },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(walkthroughRequesters["settings_soft_presets"]?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier)
            .walkthroughTarget("settings_soft_presets", cornerRadius = 16.dp, padding = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HabitatSectionHeader(title = "Soft & Neutral Presets")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SOFT_NEUTRAL_PRESETS.forEach { preset ->
                ThemeSwatchChip(
                    preset = preset,
                    selected = state.themePreset == preset,
                    isDark = isDark,
                    amoledEnabled = effectiveAmoled,
                    onClick = { viewModel.selectTheme(preset) },
                )
            }
        }
        if (state.themePreset == ThemePreset.WALLPAPER && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            Text(
                text = "Dynamic wallpaper colors require Android 12+; using distinct Slate Teal fallback palette.",
                style = MaterialTheme.typography.labelSmall,
                color = semantics.mutedCaption,
            )
        }
    }

    // Tucked-away expandable Atmospheric / Abyssal Themes & Effects section
    HabitatSurfaceCard(
        elevated = false,
        modifier = Modifier
            .then(walkthroughRequesters["settings_atmospheric_section"]?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier)
            .walkthroughTarget("settings_atmospheric_section", cornerRadius = 18.dp, padding = 4.dp),
    ) {
        HabitatSettingRow(
            title = "Atmospheric / Abyssal Themes & Effects",
            subtitle = if (atmosphericExpanded) {
                "Extra presets, dust particles, serif, filigree, parallax & motion"
            } else {
                "Tap to reveal Abyssal presets & optional visual effects"
            },
            leadingIcon = Icons.Rounded.AutoAwesome,
            trailing = {
                Icon(
                    imageVector = if (atmosphericExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (atmosphericExpanded) "Collapse atmospheric options" else "Expand atmospheric options",
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            onClick = onToggleAtmospheric,
            modifier = Modifier.testTag("toggle_atmospheric_section"),
        )
        AnimatedVisibility(visible = atmosphericExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "MORE THEME PRESETS",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                    color = semantics.mutedCaption,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ATMOSPHERIC_PRESETS.forEach { preset ->
                        ThemeSwatchChip(
                            preset = preset,
                            selected = state.themePreset == preset,
                            isDark = isDark,
                            amoledEnabled = effectiveAmoled,
                            onClick = { viewModel.selectTheme(preset) },
                        )
                    }
                }

                EngravedHairlineDivider(color = semantics.subtleBorder.copy(alpha = 0.5f))

                Text(
                    text = "ATMOSPHERIC VISUAL EFFECTS",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                    color = semantics.mutedCaption,
                )
                SegmentedGroup {
                    SegmentedSwitchRow(
                        index = 0,
                        count = 4,
                        title = "Ambient Dust Particles",
                        subtitle = "Soft drifting fog specks behind UI chrome",
                        leadingIcon = Icons.Rounded.Grain,
                        checked = styleState.ambientDustParticlesEnabled,
                        containerColor = semantics.cardHighest,
                        onCheckedChange = { enabled ->
                            styleStore.setAmbientDustEnabled(enabled)
                            viewModel.setAmbientDriftEnabled(enabled)
                        },
                    )
                    SegmentedSwitchRow(
                        index = 1,
                        count = 4,
                        title = "Corner Filigree",
                        subtitle = "Ornamental carved L-brackets around hero stages",
                        leadingIcon = Icons.Rounded.FilterVintage,
                        checked = styleState.cornerFiligreeEnabled,
                        containerColor = semantics.cardHighest,
                        onCheckedChange = { styleStore.setCornerFiligreeEnabled(it) },
                    )
                    SegmentedSwitchRow(
                        index = 2,
                        count = 4,
                        title = "Engraved Cinzel Serif",
                        subtitle = "Display serif headers (off = clean sans-serif)",
                        leadingIcon = Icons.Rounded.TextFields,
                        checked = styleState.engravedSerifEnabled,
                        containerColor = semantics.cardHighest,
                        onCheckedChange = { styleStore.setEngravedSerifEnabled(it) },
                    )
                    SegmentedSwitchRow(
                        index = 3,
                        count = 4,
                        title = "Ambient Parallax & Breathing",
                        subtitle = "Slow breathing scale & scroll depth on hero art",
                        leadingIcon = Icons.Rounded.Waves,
                        checked = styleState.ambientParallaxEnabled,
                        containerColor = semantics.cardHighest,
                        onCheckedChange = { enabled ->
                            styleStore.setAmbientParallaxEnabled(enabled)
                            viewModel.setBreathingEnabled(enabled)
                        },
                    )
                }

                EngravedHairlineDivider(color = semantics.subtleBorder.copy(alpha = 0.5f))

                Text(
                    text = "THEME COPY TONE",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                    color = semantics.mutedCaption,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeTone.entries.forEach { tone ->
                        val selected = state.themeTone == tone
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                                .background(if (selected) MaterialTheme.colorScheme.primaryContainer else semantics.cardHighest)
                                .border(
                                    if (selected) 1.5.dp else 0.75.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                                    RoundedCornerShape(HabitatTokens.controlCorner),
                                )
                                .clickable {
                                    viewModel.setThemeTone(tone, applyMatchingPalette = !keepPalette)
                                    styleStore.setStyleMode(
                                        if (tone == ThemeTone.ABYSSAL_ARCHIVE) {
                                            HabitatVisualStyleMode.ABYSSAL
                                        } else {
                                            HabitatVisualStyleMode.NORMAL_SOFT
                                        },
                                    )
                                }
                                .padding(12.dp)
                                .testTag("tone_option_${tone.name.lowercase()}"),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = tone.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                text = tone.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.mutedCaption,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Keep current palette when switching tone",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = keepPalette,
                        onCheckedChange = onToggleKeepPalette,
                    )
                }

                BossThemesTabContent(state = state, viewModel = viewModel)
                RandomizerTabContent(state = state, viewModel = viewModel)
            }
        }
    }

    HabitatSectionHeader(title = "Accent Intensity & Source")
    ExpressiveButtonGroup(
        options = AccentIntensity.entries.map { ExpressiveOption(it, it.label) },
        selected = state.accentIntensity,
        onSelect = { viewModel.setAccentIntensity(it) },
        containerColor = semantics.cardSolid,
    )
    ExpressiveButtonGroup(
        options = ThemeSourceMode.entries.map { ExpressiveOption(it, it.shortLabel) },
        selected = state.themeSourceMode,
        onSelect = viewModel::setThemeSourceMode,
        containerColor = semantics.cardSolid,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArtworkHubSection(
    state: HabitatUiState,
    styleStore: HabitatStyleStore,
    styleState: HabitatStyleState,
    viewModel: HabitatViewModel,
    walkthroughRequesters: Map<String, BringIntoViewRequester> = emptyMap(),
) {
    val semantics = HabitatTheme.colors

    MatrixTabContent(
        state = state,
        viewModel = viewModel,
        walkthroughRequesters = walkthroughRequesters,
    )

    HabitatSectionHeader(title = "Background Dot Matrix Pattern")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DotMatrixPattern.entries.forEach { pattern ->
            val selected = state.dotMatrixPattern == pattern
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(HabitatTokens.pillCorner))
                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else semantics.cardSolid)
                    .border(
                        0.75.dp,
                        if (selected) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                        RoundedCornerShape(HabitatTokens.pillCorner),
                    )
                    .clickable { viewModel.setDotMatrixPattern(pattern) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = pattern.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }

    ExpressiveButtonGroup(
        options = DotMatrixIntensity.entries.map { ExpressiveOption(it, it.label) },
        selected = state.dotMatrixIntensity,
        onSelect = { viewModel.setDotMatrixIntensity(it) },
        containerColor = semantics.cardSolid,
    )

    HabitatSectionHeader(title = "Touch Feedback")
    SegmentedGroup {
        SegmentedSwitchRow(
            index = 0,
            count = 1,
            title = "Touch Ripples",
            subtitle = "Water-wave impulse on taps & chart scrubs",
            leadingIcon = Icons.Rounded.TouchApp,
            checked = state.touchRipplesEnabled,
            containerColor = semantics.cardSolid,
            onCheckedChange = { viewModel.setTouchRipplesEnabled(it) },
        )
    }

    LayoutAndAudioControls(state = state, viewModel = viewModel)
}

@Composable
private fun IdentityHubSection(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    selectedIconMask: String,
    onSelectIconMask: (String) -> Unit,
    walkthroughRequesters: Map<String, BringIntoViewRequester> = emptyMap(),
) {
    val semantics = HabitatTheme.colors
    FrameTabContent(state = state, viewModel = viewModel)
    LookTabContent(
        state = state,
        viewModel = viewModel,
        walkthroughRequesters = walkthroughRequesters,
        selectedIconMask = selectedIconMask,
        onSelectIconMask = onSelectIconMask,
    )

    HabitatSectionHeader(title = "Density & Hero Stat")
    ExpressiveButtonGroup(
        options = DensityPreset.entries.map { ExpressiveOption(it, it.label) },
        selected = state.densityPreset,
        onSelect = { viewModel.setDensityPreset(it) },
        containerColor = semantics.cardSolid,
    )
    ExpressiveButtonGroup(
        options = HeroTopStat.entries.map { ExpressiveOption(it, it.label) },
        selected = state.heroTopStat,
        onSelect = { viewModel.setHeroTopStat(it) },
        containerColor = semantics.cardSolid,
    )
    Text(
        text = "Navigation bar style & tab order live in Settings → General → Navigation.",
        style = MaterialTheme.typography.labelSmall,
        color = semantics.mutedCaption,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeelAndRulesHubSection(
    state: HabitatUiState,
    @Suppress("UNUSED_PARAMETER") styleStore: HabitatStyleStore,
    styleState: HabitatStyleState,
    isDark: Boolean,
    effectiveAmoled: Boolean,
    viewModel: HabitatViewModel,
    confirmReset: Boolean,
    onRequestReset: () -> Unit,
    onCancelReset: () -> Unit,
    onConfirmReset: () -> Unit,
    onEditSlot: (Int) -> Unit,
    onAddSlot: () -> Unit,
    onOpenWalkthrough: () -> Unit,
    onOpenSystemSurfaces: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val currentOpacity = state.cardOpacityOverride ?: defaultCardOpacityFor(isDark, effectiveAmoled)
    val jiggleAllowed = state.motionPreset.allowsJiggle && !styleState.isAbyssal

    HabitatSectionHeader(title = "Motion, Shape & Surface")
    ExpressiveButtonGroup(
        options = MotionPreset.entries.map { ExpressiveOption(it, it.label) },
        selected = state.motionPreset,
        onSelect = { viewModel.setMotionPreset(it) },
        containerColor = semantics.cardSolid,
    )
    SegmentedGroup {
        SegmentedSwitchRow(
            index = 0,
            count = 1,
            title = "Button Jiggle Tilt",
            subtitle = when {
                styleState.isAbyssal -> "Paused in Abyssal mode"
                !state.motionPreset.allowsJiggle -> "Paused under Reduced motion preset"
                else -> "Damped release wobble on press"
            },
            leadingIcon = Icons.Rounded.Vibration,
            checked = state.buttonJiggleTiltEnabled && jiggleAllowed,
            enabled = jiggleAllowed,
            containerColor = semantics.cardSolid,
            onCheckedChange = { viewModel.setButtonJiggleTiltEnabled(it) },
        )
    }
    ExpressiveButtonGroup(
        options = ShapeProfile.entries.map { ExpressiveOption(it, it.label) },
        selected = state.shapeProfile,
        onSelect = { viewModel.setShapeProfile(it) },
        containerColor = semantics.cardSolid,
    )
    ExpressiveButtonGroup(
        options = SurfaceStyle.entries.map { ExpressiveOption(it, it.label) },
        selected = state.surfaceStyle,
        onSelect = { viewModel.setSurfaceStyle(it) },
        containerColor = semantics.cardSolid,
    )
    HabitatSurfaceCard(elevated = false) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Card Opacity", style = HabitatTextTokens.RowTitle, color = MaterialTheme.colorScheme.onSurface)
            StatusBadge(
                label = "${(currentOpacity * 100).roundToInt()}%",
                containerColor = semantics.cardHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
            )
        }
        Slider(
            value = currentOpacity,
            onValueChange = { viewModel.setCardOpacityOverride(it) },
            valueRange = 0.68f..1.0f,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = semantics.cardHighest,
            ),
        )
        ExpressiveButtonGroup(
            options = CardOpacityPreset.entries.map { ExpressiveOption(it, it.label) },
            selected = CardOpacityPreset.entries.minByOrNull { preset ->
                val target = when {
                    isDark && effectiveAmoled -> preset.amoledAlpha
                    isDark -> preset.darkAlpha
                    else -> preset.lightAlpha
                }
                abs(currentOpacity - target)
            } ?: CardOpacityPreset.BALANCED,
            onSelect = { viewModel.applyCardOpacityPreset(it, isDark, effectiveAmoled) },
            height = 48.dp,
            containerColor = semantics.cardElevated,
        )
    }
    ExpressiveButtonGroup(
        options = HapticsLevel.entries.map { ExpressiveOption(it, it.label) },
        selected = state.hapticsLevel,
        onSelect = { viewModel.setHapticsLevel(it) },
        containerColor = semantics.cardSolid,
    )

    HabitatSectionHeader(title = "Home Sections Visibility")
    SegmentedGroup {
        SegmentedSwitchRow(
            index = 0,
            count = 3,
            title = "Status Bento Row",
            subtitle = "Compact RPG stats row on Home",
            leadingIcon = Icons.Rounded.Visibility,
            checked = state.showStatusBento,
            containerColor = semantics.cardSolid,
            onCheckedChange = { viewModel.setShowStatusBento(it) },
        )
        SegmentedSwitchRow(
            index = 1,
            count = 3,
            title = "Active Buffs HUD",
            subtitle = "Combo, HP, Boost & Recovery Mode card",
            leadingIcon = Icons.Rounded.Bolt,
            checked = state.showActiveSignals,
            containerColor = semantics.cardSolid,
            onCheckedChange = { viewModel.setShowActiveSignals(it) },
        )
        SegmentedSwitchRow(
            index = 2,
            count = 3,
            title = "Include ${HabitatTheme.copy.stakeLabel} on Start",
            subtitle = "Apply selected stake when starting a focus block",
            leadingIcon = Icons.Rounded.Swipe,
            checked = state.showStakeStrip,
            containerColor = semantics.cardSolid,
            onCheckedChange = { viewModel.setShowStakeStrip(it) },
        )
    }

    HabitatSectionHeader(title = "Focus Defaults & Quick Durations")
    ExpressiveButtonGroup(
        options = FocusLauncherMode.entries.map { ExpressiveOption(it, it.label) },
        selected = state.defaultFocusLauncher,
        onSelect = { viewModel.setDefaultFocusLauncher(it) },
        containerColor = semantics.cardSolid,
    )
    SegmentedGroup {
        SegmentedSwitchRow(
            index = 0,
            count = 1,
            title = "Require Task Gate to Finish",
            subtitle = "Opens Frog / MCQ / Anki / Photo Proof on Done",
            leadingIcon = Icons.Rounded.Lock,
            checked = state.requireTaskToEndFocus,
            containerColor = semantics.cardSolid,
            onCheckedChange = { viewModel.setRequireTaskToEndFocus(it) },
        )
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.quickDurationPresets.forEachIndexed { idx, minutes ->
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(HabitatTokens.pillCorner))
                    .background(semantics.cardSolid)
                    .border(0.75.dp, semantics.subtleBorder, RoundedCornerShape(HabitatTokens.pillCorner))
                    .clickable { onEditSlot(idx) }
                    .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "${minutes}m",
                    style = HabitatTextTokens.TabularKpi,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (state.quickDurationPresets.size > 2) {
                    IconButton(onClick = { viewModel.removeQuickDurationPreset(minutes) }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove ${minutes}m preset",
                            tint = semantics.mutedCaption,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
        if (state.quickDurationPresets.size < 7) {
            HabitatPillButton(
                onClick = onAddSlot,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                minHeight = HabitatTokens.minTouchTarget,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text("+ Add")
            }
        }
    }

    HabitatSectionHeader(title = "Economy Rules")
    ExpressiveButtonGroup(
        options = EscalationMode.entries.map { ExpressiveOption(it, it.label) },
        selected = state.escalationMode,
        onSelect = { viewModel.setEscalationMode(it) },
        containerColor = semantics.cardSolid,
    )
    SegmentedGroup {
        SegmentedSwitchRow(
            index = 0,
            count = 2,
            title = "Coin Boost applies to XP",
            subtitle = "Scope: ${state.boostScopeLabel}",
            leadingIcon = Icons.Rounded.Bolt,
            checked = state.coinBoostAppliesToXp,
            containerColor = semantics.cardSolid,
            onCheckedChange = { viewModel.setCoinBoostAppliesToXp(it) },
        )
        SegmentedSwitchRow(
            index = 1,
            count = 2,
            title = "Fast Preview Delay (5s)",
            subtitle = "Shortens pass confirm countdown",
            leadingIcon = Icons.Rounded.Schedule,
            checked = state.fastPreviewDelay,
            containerColor = semantics.cardSolid,
            onCheckedChange = { viewModel.setFastPreviewDelay(it) },
        )
    }
    SegmentedGroup {
        SegmentedSurface(
            index = 0,
            count = 3,
            containerColor = semantics.cardSolid,
            contentPadding = PaddingValues(14.dp),
        ) {
            HabitatSliderRow(
                title = "Daily Reset Hour",
                valueLabel = state.resetHourLabel,
                value = state.resetHour.toFloat(),
                onValueChange = { viewModel.setResetHour(it.roundToInt()) },
                valueRange = 0f..6f,
                steps = 5,
            )
        }
        SegmentedSurface(
            index = 1,
            count = 3,
            containerColor = semantics.cardSolid,
            contentPadding = PaddingValues(14.dp),
        ) {
            HabitatSliderRow(
                title = "Pass Confirm Delay",
                valueLabel = "${state.passConfirmDelaySec}s",
                value = state.passConfirmDelaySec.toFloat(),
                onValueChange = { viewModel.setPassConfirmDelaySec(it.roundToInt()) },
                valueRange = 0f..120f,
            )
        }
        SegmentedSurface(
            index = 2,
            count = 3,
            containerColor = semantics.cardSolid,
            contentPadding = PaddingValues(14.dp),
        ) {
            HabitatSliderRow(
                title = "Frog Swap Fee",
                valueLabel = HabitatTheme.copy.formatAmount(state.frogSwapFee),
                value = state.frogSwapFee.toFloat(),
                onValueChange = { viewModel.setFrogSwapFee(it.roundToInt()) },
                valueRange = 0f..50f,
            )
        }
    }

    SystemTabContent(
        state = state,
        viewModel = viewModel,
        confirmReset = confirmReset,
        onRequestReset = onRequestReset,
        onCancelReset = onCancelReset,
        onConfirmReset = onConfirmReset,
        onLaunchOnboarding = onOpenWalkthrough,
        onLaunchSystemSurfaces = onOpenSystemSurfaces,
    )
}

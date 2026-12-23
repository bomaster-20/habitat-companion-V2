package com.habitat.companion.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.habitat.companion.ui.components.ExpressiveButtonGroup
import com.habitat.companion.ui.components.ExpressiveOption
import com.habitat.companion.ui.components.HabitatBrandIcon
import com.habitat.companion.ui.components.HabitatCard
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.MatrixBayCanvas
import com.habitat.companion.ui.components.ProceduralDotArt
import com.habitat.companion.ui.components.SectionHeader
import com.habitat.companion.ui.components.StipplePointCloudCanvas
import com.habitat.companion.ui.components.SwitchRow
import com.habitat.companion.ui.components.habitatPress
import com.habitat.companion.ui.components.monolithCornerTicks
import com.habitat.companion.ui.components.pixelBorder
import com.habitat.companion.ui.components.resolveBorderColor
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.components.sheetShape
import com.habitat.companion.ui.overlays.walkthroughTarget
import com.habitat.companion.ui.state.BorderContrast
import com.habitat.companion.ui.state.BorderScope
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.BrandIconVariant
import com.habitat.companion.ui.state.CornerStyle
import com.habitat.companion.ui.state.CustomizeTab
import com.habitat.companion.ui.state.DotArtMode
import com.habitat.companion.ui.state.DotDensity
import com.habitat.companion.ui.state.DotShape
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.FocusState
import com.habitat.companion.ui.state.FrameSourceMode
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.HomeSpotlightMode
import com.habitat.companion.ui.state.MatrixFace
import com.habitat.companion.ui.state.PillLayout
import com.habitat.companion.ui.state.PointCloudSlot
import com.habitat.companion.ui.state.ThemeSourceMode
import com.habitat.companion.ui.state.ThemeTone
import com.habitat.companion.ui.state.WatchStyle
import com.habitat.companion.ui.theme.DotMatrixPalettePreset
import com.habitat.companion.ui.theme.HabitatMono
import com.habitat.companion.ui.theme.HabitatTextTokens
import com.habitat.companion.ui.theme.HabitatTheme
import com.habitat.companion.ui.theme.WindowSizeTier
import com.habitat.companion.ui.theme.copy

private val BorderWidthOptions = listOf(0f, 1f, 1.5f, 2f, 3f)

private fun formatWidthLabel(widthDp: Float): String = when (widthDp) {
    0f -> "0"
    1.5f -> "1.5"
    else -> widthDp.toInt().toString()
}

@Composable
fun MiniFocusPillPreview(
    state: HabitatUiState,
    modifier: Modifier = Modifier,
) {
    val feel = HabitatTheme.feel
    val visual = HabitatTheme.visual
    val cfg = state.focusPillConfig
    val frameCfg = LocalFrameConfig.current
    val outerShape = frameCfg.shapeFor(isHero = true)
    val bayShape = frameCfg.shapeFor(isHero = false, isCompact = true)
    val outerBorder = frameCfg.resolveBorderColor(
        baseColor = cfg.palette.crestDark,
        isDark = feel.isDark,
    )
    val voidBg = if (visual.tone == ThemeTone.ABYSSAL_ARCHIVE) Color(0xFF07080A) else Color(0xFF050608)
    val bayBg = if (feel.isDark) Color(0xFF0A0D0C) else Color(0xFF141816)
    val timerText = if (cfg.showSeconds) "24:08" else "24m"
    val timerStyle = if (cfg.watchStyle == WatchStyle.MONO_CRISP) {
        MaterialTheme.typography.headlineSmall.copy(
            fontFamily = HabitatMono,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
        )
    } else {
        MaterialTheme.typography.headlineSmall.copy(
            fontWeight = FontWeight.ExtraBold,
            fontFeatureSettings = "tnum",
        )
    }

    val isTop = cfg.layout == PillLayout.MATRIX_TOP || cfg.layout == PillLayout.HERO_STAGE
    val isRight = cfg.layout == PillLayout.MATRIX_RIGHT
    val isStrip = cfg.layout == PillLayout.COMPACT_STRIP

    Box(
        modifier = modifier
            .clip(outerShape)
            .background(if (feel.isDark) Color(0xFF0E1110) else Color(0xFF171C19))
            .pixelBorder(
                shape = outerShape,
                color = outerBorder,
                widthDp = frameCfg.borderWidthDp.dp,
            )
            .monolithCornerTicks(visual.crimsonGlowColor.copy(alpha = 0.65f), visual.usesMonolithTicks)
            .padding(10.dp),
    ) {
        val activeBossEntry = BossCatalog.byIndex(state.bossSlotIndex)
        val stageSlot = when (cfg.focusArtworkId) {
            FocusArtworkId.FOLLOW_BOSS -> activeBossEntry.slot
            else -> PointCloudSlot(
                assetKey = "focus_${cfg.focusArtworkId.id}",
                focusArtworkId = cfg.focusArtworkId,
                seed = cfg.focusArtworkId.ordinal * 917L + 404L,
            )
        }
        val stageAccent = if (cfg.focusArtworkId == FocusArtworkId.FOLLOW_BOSS) Color(activeBossEntry.accentColorHex) else null
        val bay: @Composable (Modifier) -> Unit = { m ->
            Box(
                modifier = m
                    .clip(bayShape)
                    .background(if (cfg.dotArtMode == DotArtMode.STIPPLE_POINT_CLOUD) voidBg else bayBg)
                    .pixelBorder(
                        shape = bayShape,
                        color = frameCfg.resolveBorderColor(cfg.palette.crestDark, isDark = true),
                        widthDp = frameCfg.borderWidthDp.coerceAtMost(2f).dp,
                    )
                    .padding(if (cfg.dotArtMode == DotArtMode.STIPPLE_POINT_CLOUD) 2.dp else 6.dp),
            ) {
                when (cfg.dotArtMode) {
                    DotArtMode.STIPPLE_POINT_CLOUD -> StipplePointCloudCanvas(
                        slot = stageSlot,
                        palette = cfg.palette,
                        progress = 0.84f,
                        brokenSeals = if (cfg.focusArtworkId == FocusArtworkId.FOLLOW_BOSS) state.bossSeals.count { it.broken } else 0,
                        bossPhase = state.currentBossPhase,
                        isDark = true,
                        accentColor = stageAccent,
                        backgroundColor = voidBg,
                        highContrast = state.accessibility.highContrast,
                        reduceMotion = state.effectiveReduceMotion,
                        particleBudget = 1200,
                    )
                    DotArtMode.DOT_MATRIX -> MatrixBayCanvas(
                        face = cfg.face,
                        shape = cfg.dotShape,
                        density = cfg.dotDensity,
                        palette = cfg.palette,
                        focusState = FocusState.ACTIVE,
                        focusProgress = 0.58f,
                        glyph = state.selectedLoadout.glyph,
                        isDark = true,
                        isHighStakes = state.highStakesEscrowArmed,
                        highContrast = state.accessibility.highContrast,
                        reduceMotion = state.effectiveReduceMotion,
                        transitionTriggerKey = cfg.face,
                        socketOutline = frameCfg.socketOutline,
                    )
                    DotArtMode.ASCII_GLYPH -> ProceduralDotArt(
                        slot = stageSlot,
                        mode = DotArtMode.ASCII_GLYPH,
                        palette = cfg.palette,
                        progress = 0.84f,
                        bossPhase = state.currentBossPhase,
                        isDark = true,
                        highContrast = state.accessibility.highContrast,
                        reduceMotion = state.effectiveReduceMotion,
                    )
                }
            }
        }

        val readout: @Composable (Modifier) -> Unit = { m ->
            Column(
                modifier = m,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "LIVE PREVIEW · ${cfg.face.label.uppercase()}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HabitatMono,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = cfg.palette.crestDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = timerText,
                    style = timerStyle,
                    color = Color.White,
                    maxLines = 1,
                )
                Text(
                    text = "Tap matrix dots for ripple · ${frameCfg.cornerStyle.shortLabel} ${formatWidthLabel(frameCfg.borderWidthDp)}dp",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (isTop) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                bay(Modifier.fillMaxWidth().height(64.dp))
                readout(Modifier.fillMaxWidth().padding(horizontal = 4.dp))
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isStrip) 66.dp else 88.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!isRight) {
                    bay(
                        Modifier
                            .width(if (isStrip) 96.dp else 132.dp)
                            .fillMaxHeight(),
                    )
                    readout(Modifier.weight(1f))
                } else {
                    readout(Modifier.weight(1f))
                    bay(
                        Modifier
                            .width(if (isStrip) 96.dp else 132.dp)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MatrixTabContent(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    walkthroughRequesters: Map<String, BringIntoViewRequester> = emptyMap(),
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val cfg = state.focusPillConfig

    SectionHeader(title = "PILL LAYOUT")
    ExpressiveButtonGroup(
        options = PillLayout.entries.map { ExpressiveOption(it, it.shortLabel) },
        selected = cfg.layout,
        onSelect = { viewModel.setFocusPillLayout(it) },
    )

    SectionHeader(title = "DOT ART MODE")
    ExpressiveButtonGroup(
        options = DotArtMode.entries.map { ExpressiveOption(it, it.shortLabel) },
        selected = cfg.dotArtMode,
        onSelect = { viewModel.setDotArtMode(it) },
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                walkthroughRequesters["settings_focus_artwork"]?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier,
            )
            .walkthroughTarget("settings_focus_artwork", cornerRadius = 14.dp, padding = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionHeader(title = "HOME STAGE ARTWORK")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val chipShape = LocalFrameConfig.current.shapeFor(isCompact = true)
            FocusArtworkId.entries.forEach { artwork ->
                val selected = cfg.focusArtworkId == artwork
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .habitatPress(
                            shape = chipShape,
                            backgroundColor = if (selected) MaterialTheme.colorScheme.primary else semantics.cardElevated,
                            border = BorderStroke(0.75.dp, if (selected) Color.Transparent else semantics.subtleBorder),
                            onClick = { viewModel.setFocusArtworkId(artwork) },
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = artwork.shortLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }

    SectionHeader(title = "HOME SPOTLIGHT ORDER")
    ExpressiveButtonGroup(
        options = HomeSpotlightMode.entries.map { ExpressiveOption(it, it.shortLabel) },
        selected = state.homeSpotlightMode,
        onSelect = { viewModel.setHomeSpotlightMode(it) },
    )

    SectionHeader(title = "MATRIX FACE")
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MatrixFace.entries.forEach { face ->
            UnlockChip(
                label = face.label,
                unlocked = face in state.unlockedFaces,
                selected = cfg.face == face,
                cost = face.costGold,
                onClick = { viewModel.unlockOrEquipFace(face) },
            )
        }
    }

    SectionHeader(title = "DOT SHAPE & DENSITY")
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DotShape.entries.forEach { ds ->
            UnlockChip(
                label = ds.label,
                unlocked = ds in state.unlockedDotShapes,
                selected = cfg.dotShape == ds,
                cost = ds.costGold,
                onClick = { viewModel.unlockOrEquipDotShape(ds) },
            )
        }
    }
    ExpressiveButtonGroup(
        options = DotDensity.entries.map { ExpressiveOption(it, it.label) },
        selected = cfg.dotDensity,
        onSelect = { viewModel.setFocusPillDotDensity(it) },
    )

    SectionHeader(title = "WATCH STYLE")
    HabitatCard(contentPadding = PaddingValues(14.dp)) {
        ExpressiveButtonGroup(
            options = WatchStyle.entries.map { ExpressiveOption(it, it.label) },
            selected = cfg.watchStyle,
            onSelect = { viewModel.setFocusPillWatchStyle(it) },
        )
        Spacer(modifier = Modifier.height(6.dp))
        SwitchRow(
            title = "Show Seconds",
            subtitle = "Display live ticking seconds readout",
            checked = cfg.showSeconds,
            onCheckedChange = { viewModel.setFocusPillShowSeconds(it) },
        )
        Text(
            text = "Square pixels & Hourglass are included. Locked faces/shapes unlock directly with ${copy.currency.lowercase()}.",
            style = MaterialTheme.typography.labelSmall,
            color = semantics.mutedCaption,
        )
    }
}

@Composable
fun FrameTabContent(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val frameCfg = LocalFrameConfig.current

    SectionHeader(title = "FRAME SOURCE")
    ExpressiveButtonGroup(
        options = FrameSourceMode.entries.map { ExpressiveOption(it, it.label) },
        selected = state.frameSourceMode,
        onSelect = { viewModel.setFrameSourceMode(it) },
    )
    if (state.frameSourceMode == FrameSourceMode.FOLLOW_THEME && state.themeTone == ThemeTone.ABYSSAL_ARCHIVE) {
        Text(
            text = "Abyssal Monolith rule active: Sharp corners & engraved borders on all cards.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }

    SectionHeader(title = "BORDER WIDTH (DP)")
    ExpressiveButtonGroup(
        options = BorderWidthOptions.map { ExpressiveOption(it, formatWidthLabel(it)) },
        selected = frameCfg.borderWidthDp,
        onSelect = { viewModel.setBorderWidthDp(it) },
    )

    SectionHeader(title = "CORNER STYLE")
    ExpressiveButtonGroup(
        options = CornerStyle.entries.map { ExpressiveOption(it, it.shortLabel) },
        selected = frameCfg.cornerStyle,
        onSelect = { viewModel.setCornerStyle(it) },
    )

    SectionHeader(title = "BORDER SCOPE")
    ExpressiveButtonGroup(
        options = BorderScope.entries.map { ExpressiveOption(it, it.shortLabel) },
        selected = frameCfg.borderScope,
        onSelect = { viewModel.setBorderScope(it) },
    )

    SectionHeader(title = "BORDER CONTRAST & SOCKETS")
    HabitatCard(contentPadding = PaddingValues(14.dp)) {
        ExpressiveButtonGroup(
            options = BorderContrast.entries.map { ExpressiveOption(it, it.shortLabel) },
            selected = frameCfg.borderContrast,
            onSelect = { viewModel.setBorderContrast(it) },
        )
        Spacer(modifier = Modifier.height(8.dp))
        SwitchRow(
            title = "Unlit Socket Outlines",
            subtitle = "Render crisp etched outlines around dark matrix LED cells",
            checked = frameCfg.socketOutline,
            onCheckedChange = { viewModel.setSocketOutline(it) },
        )
    }
}

@Composable
fun LookTabContent(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    walkthroughRequesters: Map<String, BringIntoViewRequester> = emptyMap(),
    selectedIconMask: String? = null,
    onSelectIconMask: ((String) -> Unit)? = null,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val compactShape = LocalFrameConfig.current.shapeFor(isCompact = true)
    val cfg = state.focusPillConfig

    SectionHeader(title = "LED PALETTE")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DotMatrixPalettePreset.entries.chunked(3).forEach { rowPalettes ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowPalettes.forEach { palette ->
                    val selected = cfg.palette == palette
                    val unlocked = palette in state.unlockedPalettes
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .habitatPress(
                                shape = compactShape,
                                backgroundColor = if (selected) MaterialTheme.colorScheme.primaryContainer else semantics.cardElevated,
                                border = BorderStroke(
                                    if (selected) 1.5.dp else 0.75.dp,
                                    if (selected) palette.crestDark else semantics.subtleBorder,
                                ),
                                onClick = { viewModel.unlockOrEquipPalette(palette) },
                            )
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(palette.crestDark),
                        )
                        Text(
                            text = if (unlocked) palette.label.substringBefore(" ") else "${palette.costGold}${copy.currencyUnit}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    SectionHeader(title = "APP ICON (9 CURBOX-SIBLING VARIANTS)")
    var localMaskMode by remember { mutableStateOf("Squircle") }
    val activeMaskMode = selectedIconMask ?: localMaskMode
    val updateMaskMode: (String) -> Unit = { next ->
        if (onSelectIconMask != null) onSelectIconMask(next) else localMaskMode = next
    }
    val maskShape = when (activeMaskMode) {
        "Circle" -> CircleShape
        "Rounded" -> androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
        else -> androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    }
    val isMonoMask = activeMaskMode == "Mono"

    HabitatCard(
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier
            .then(
                walkthroughRequesters["settings_app_icon"]?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier,
            )
            .walkthroughTarget("settings_app_icon", cornerRadius = 18.dp, padding = 4.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("Squircle", "Circle", "Rounded", "Mono").forEach { m ->
                    val active = activeMaskMode == m
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .habitatPress(
                                shape = compactShape,
                                backgroundColor = if (active) MaterialTheme.colorScheme.primary else semantics.cardHighest,
                                onClick = { updateMaskMode(m) },
                            )
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = m,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }

            // 3x3 Visual Grid of all 9 Icons at 48dp (updates immediately on tap)
            BrandIconVariant.entries.chunked(3).forEach { rowVariants ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowVariants.forEach { variant ->
                        val isApplied = state.selectedIconVariant == variant
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .habitatPress(
                                    shape = compactShape,
                                    backgroundColor = if (isApplied) MaterialTheme.colorScheme.primaryContainer else semantics.cardElevated,
                                    border = BorderStroke(
                                        if (isApplied) 1.5.dp else 0.75.dp,
                                        if (isApplied) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                                    ),
                                    hintId = "cust_icon",
                                    hintValue = variant.label,
                                    onClick = {
                                        val result = viewModel.applyAppIcon(variant, applyOnBackground = true)
                                        viewModel.emitSnackbar(result.message)
                                    },
                                )
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(maskShape)
                                    .background(if (isMonoMask) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
                                contentAlignment = Alignment.Center,
                            ) {
                                HabitatBrandIcon(
                                    variant = variant,
                                    size = if (isMonoMask) 40.dp else 48.dp,
                                    dotColor = if (isMonoMask) MaterialTheme.colorScheme.onPrimaryContainer else Color(variant.fgColorHex),
                                    monochrome = isMonoMask,
                                )
                                if (isApplied) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(15.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = "Active icon",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(10.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = variant.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isApplied) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Text(
                text = "Selected: ${state.selectedIconVariant.label} ($activeMaskMode) · Applies on your home screen when you leave the app.",
                style = MaterialTheme.typography.labelSmall,
                color = semantics.mutedCaption,
            )
        }
    }
}

@Composable
fun SystemTabContent(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    confirmReset: Boolean,
    onRequestReset: () -> Unit,
    onCancelReset: () -> Unit,
    onConfirmReset: () -> Unit,
    onLaunchOnboarding: () -> Unit,
    onLaunchSystemSurfaces: () -> Unit,
) {
    val semantics = HabitatTheme.colors

    SectionHeader(title = "ACCESSIBILITY")
    HabitatCard(contentPadding = PaddingValues(14.dp)) {
        SwitchRow(
            title = "High Contrast",
            subtitle = "Sharper socket borders and higher card opacity",
            checked = state.accessibility.highContrast,
            onCheckedChange = { viewModel.setHighContrast(it) },
        )
    }

    SectionHeader(title = "PREVIEW SURFACES")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HabitatCard(
            onClick = onLaunchSystemSurfaces,
            contentPadding = PaddingValues(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Layers,
                    contentDescription = "System surfaces preview",
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "System Surfaces Preview",
                        style = HabitatTextTokens.RowTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Widgets, ongoing notification & adaptive icon masks",
                        style = HabitatTextTokens.RowSubtitle,
                        color = semantics.mutedCaption,
                    )
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = semantics.mutedCaption)
            }
        }
    }

    SectionHeader(title = "RESET")
    if (!confirmReset) {
        HabitatPillButton(
            onClick = onRequestReset,
            containerColor = semantics.cardElevated,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reset_appearance_button"),
        ) {
            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("Reset Appearance to Defaults")
        }
    } else {
        HabitatCard(
            containerColor = semantics.cardHighest,
            contentPadding = PaddingValues(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Reset matrix face, square pixel dots, stepped 1.5dp frame, palette, icon variant, and accessibility toggles?",
                    style = HabitatTextTokens.RowSubtitle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HabitatPillButton(
                        onClick = onCancelReset,
                        containerColor = semantics.cardElevated,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(0.75.dp, semantics.subtleBorder),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Cancel")
                    }
                    HabitatPillButton(
                        onClick = onConfirmReset,
                        containerColor = semantics.dangerContainer,
                        contentColor = semantics.onDangerContainer,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("confirm_reset_appearance_button"),
                    ) {
                        Text("Confirm Reset")
                    }
                }
            }
        }
    }
}

@Composable
private fun UnlockChip(
    label: String,
    unlocked: Boolean,
    selected: Boolean,
    cost: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val chipShape = LocalFrameConfig.current.shapeFor(isCompact = true)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .habitatPress(
                shape = chipShape,
                backgroundColor = if (selected) MaterialTheme.colorScheme.primary else semantics.cardElevated,
                border = BorderStroke(0.75.dp, if (selected) Color.Transparent else semantics.subtleBorder),
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!unlocked) {
                Icon(Icons.Rounded.Lock, contentDescription = "Locked", modifier = Modifier.size(12.dp), tint = semantics.warning)
            }
            Text(
                text = if (unlocked) label else "$label · $cost${copy.currencyUnit}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

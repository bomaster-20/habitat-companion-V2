package com.habitat.companion.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.habitat.companion.ui.components.ContributionHeatmapCard
import com.habitat.companion.ui.components.EngravedHairlineDivider
import com.habitat.companion.ui.components.HabitatCard
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.HeaderUtilityRow
import com.habitat.companion.ui.components.LocalDotMatrixAnchorRegistry
import com.habitat.companion.ui.components.LocalDotMatrixController
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.MatrixBayCanvas
import com.habitat.companion.ui.components.MonumentalArtworkFrame
import com.habitat.companion.ui.components.ProceduralDotArt
import com.habitat.companion.ui.components.SectionHeader
import com.habitat.companion.ui.components.StipplePointCloudCanvas
import com.habitat.companion.ui.components.SwitchRow
import com.habitat.companion.ui.components.carvedCornerFiligree
import com.habitat.companion.ui.components.dotMatrixAnchorPx
import com.habitat.companion.ui.components.habitatPress
import com.habitat.companion.ui.components.monolithCornerTicks
import com.habitat.companion.ui.components.pixelBorder
import com.habitat.companion.ui.components.rememberOptionalArtworkResId
import com.habitat.companion.ui.components.resolveBorderColor
import com.habitat.companion.ui.components.scaledEngravedEyebrow
import com.habitat.companion.ui.components.scaledEngravedHero
import com.habitat.companion.data.LocalHabitatStyle
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.overlays.walkthroughTarget
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.BossGenerator
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.ui.state.CornerStyle
import com.habitat.companion.ui.state.CurboxConnectionState
import com.habitat.companion.ui.state.CustomizeTab
import com.habitat.companion.ui.state.DailyBounty
import com.habitat.companion.ui.state.DotArtMode
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.FocusState
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.HomeSpotlightMode
import com.habitat.companion.ui.state.PillLayout
import com.habitat.companion.ui.state.PointCloudSlot
import com.habitat.companion.ui.state.PreviewStateMode
import com.habitat.companion.ui.state.ThemeTone
import com.habitat.companion.ui.state.WatchStyle
import com.habitat.companion.ui.theme.HabitatMono
import com.habitat.companion.ui.theme.HabitatSerif
import com.habitat.companion.ui.theme.HabitatTextTokens
import com.habitat.companion.ui.theme.HabitatTheme
import com.habitat.companion.ui.theme.HeroTopStat
import com.habitat.companion.ui.theme.RollingTabularInt
import com.habitat.companion.ui.theme.RollingTimerText
import com.habitat.companion.ui.theme.WindowSizeTier
import com.habitat.companion.ui.theme.copy

@Composable
fun HomeScreen(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    listState: LazyListState,
    windowSizeTier: WindowSizeTier,
    contentBottomPadding: PaddingValues,
    onJumpToTab: (HabitatTabId) -> Unit = {},
    modifier: Modifier = Modifier,
    walkthroughRequesters: Map<String, BringIntoViewRequester> = emptyMap(),
) {
    val isExpanded = windowSizeTier == WindowSizeTier.EXPANDED
    val semantics = HabitatTheme.colors
    val syncDotColor = if (state.pendingSyncCount == 0) semantics.positive else semantics.warning

    val bossPromoted = when (state.homeSpotlightMode) {
        HomeSpotlightMode.BOSS_FIRST -> true
        HomeSpotlightMode.FOCUS_FIRST -> false
        HomeSpotlightMode.BALANCED -> {
            state.currentBossPhase == BossPhase.ENRAGED ||
                state.challengeModeActive ||
                state.highStakesEscrowArmed
        }
    }

    val openBossTarget = {
        if (state.navigationConfig.hasTab(HabitatTabId.BOSS)) onJumpToTab(HabitatTabId.BOSS)
        else viewModel.setShowBossSheet(true)
    }
    val openTreeTarget = {
        if (state.navigationConfig.hasTab(HabitatTabId.TREE)) onJumpToTab(HabitatTabId.TREE)
        else viewModel.setShowTreeSheet(true)
    }
    val heroParallaxProvider: () -> Float = remember(listState) {
        {
            if (listState.firstVisibleItemIndex <= 1) {
                (listState.firstVisibleItemScrollOffset * 0.14f).coerceIn(0f, 32f)
            } else {
                32f
            }
        }
    }

    if (isExpanded) {
        // True 2-pane Expanded Tablet Command Deck
        Row(
            modifier = modifier
                .fillMaxSize()
                .testTag("home_screen")
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1.15f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(top = 18.dp, bottom = contentBottomPadding.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item { HomeTopBar(state = state, showUtilityRow = false, syncDotColor = syncDotColor, viewModel = viewModel) }
                if (state.previewStateMode == PreviewStateMode.DAY1_EMPTY || state.previewStateMode == PreviewStateMode.SHIZUKU_REVOKED || state.connectionState != CurboxConnectionState.CONNECTED_V7 || state.shizukuState == com.habitat.companion.ui.state.CurboxShizukuState.NOT_GRANTED_IN_CURBOX) {
                    item { HomeEdgeStateBanner(state = state, viewModel = viewModel) }
                }
                item { FocusPillHero(state = state, viewModel = viewModel, isExpanded = true, parallaxOffsetProvider = heroParallaxProvider) }
                item { LoadoutPresetStrip(state = state, viewModel = viewModel) }
                if (state.showActiveSignals) {
                    item { ActiveBuffsHud(state = state, viewModel = viewModel) }
                }
                item { CalendarUpNextCard(state = state, viewModel = viewModel) }
            }
            LazyColumn(
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(top = 18.dp, bottom = contentBottomPadding.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    WeeklyBossCard(
                        state = state,
                        viewModel = viewModel,
                        promoted = bossPromoted,
                        onOpenBoss = openBossTarget,
                        modifier = walkthroughRequesters["home_boss_card"]?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier,
                    )
                }
                if (state.showStatusBento) {
                    item {
                        CompactRpgStatusRow(
                            state = state,
                            viewModel = viewModel,
                            onOpenTree = openTreeTarget,
                        )
                    }
                }
                item { DailyModifiersStrip(state = state, viewModel = viewModel) }
                item { DailyBountiesSection(state = state, viewModel = viewModel) }
                item {
                    ContributionHeatmapCard(
                        history = state.heatmapHistory,
                        palette = state.focusPillConfig.palette,
                        streakDays = state.streakDays,
                        isDay1Empty = state.previewStateMode == PreviewStateMode.DAY1_EMPTY,
                        showFullHistoryLink = true,
                        onFullHistoryClick = { viewModel.setShowProfileSheet(true) },
                        maxWeeks = 24,
                    )
                }
                item { RecentLedgerPeekCard(state = state, viewModel = viewModel) }
            }
        }
    } else {
        // Single-column Compact / centered Medium layout
        Box(
            modifier = modifier
                .fillMaxSize()
                .testTag("home_screen"),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 10.dp,
                    bottom = contentBottomPadding.calculateBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item { HomeTopBar(state = state, showUtilityRow = true, syncDotColor = syncDotColor, viewModel = viewModel) }
                if (state.previewStateMode == PreviewStateMode.DAY1_EMPTY || state.previewStateMode == PreviewStateMode.SHIZUKU_REVOKED || state.connectionState != CurboxConnectionState.CONNECTED_V7 || state.shizukuState == com.habitat.companion.ui.state.CurboxShizukuState.NOT_GRANTED_IN_CURBOX) {
                    item { HomeEdgeStateBanner(state = state, viewModel = viewModel) }
                }
                if (bossPromoted) {
                    item(key = "home_boss_card") {
                        WeeklyBossCard(
                            state = state,
                            viewModel = viewModel,
                            promoted = true,
                            onOpenBoss = openBossTarget,
                            modifier = walkthroughRequesters["home_boss_card"]?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier,
                        )
                    }
                    item { FocusPillHero(state = state, viewModel = viewModel, isExpanded = false, parallaxOffsetProvider = heroParallaxProvider) }
                    item { LoadoutPresetStrip(state = state, viewModel = viewModel) }
                    if (state.showActiveSignals) {
                        item { ActiveBuffsHud(state = state, viewModel = viewModel) }
                    }
                } else {
                    item { FocusPillHero(state = state, viewModel = viewModel, isExpanded = false, parallaxOffsetProvider = heroParallaxProvider) }
                    item { LoadoutPresetStrip(state = state, viewModel = viewModel) }
                    if (state.showActiveSignals) {
                        item { ActiveBuffsHud(state = state, viewModel = viewModel) }
                    }
                    item(key = "home_boss_card") {
                        WeeklyBossCard(
                            state = state,
                            viewModel = viewModel,
                            promoted = false,
                            onOpenBoss = openBossTarget,
                            modifier = walkthroughRequesters["home_boss_card"]?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier,
                        )
                    }
                }
                if (state.showStatusBento) {
                    item {
                        CompactRpgStatusRow(
                            state = state,
                            viewModel = viewModel,
                            onOpenTree = openTreeTarget,
                        )
                    }
                }
                item { CalendarUpNextCard(state = state, viewModel = viewModel) }
                item { DailyModifiersStrip(state = state, viewModel = viewModel) }
                item { DailyBountiesSection(state = state, viewModel = viewModel) }
                item {
                    ContributionHeatmapCard(
                        history = state.heatmapHistory,
                        palette = state.focusPillConfig.palette,
                        streakDays = state.streakDays,
                        isDay1Empty = state.previewStateMode == PreviewStateMode.DAY1_EMPTY,
                        showFullHistoryLink = true,
                        onFullHistoryClick = { viewModel.setShowProfileSheet(true) },
                        maxWeeks = if (windowSizeTier == WindowSizeTier.MEDIUM) 20 else 14,
                    )
                }
                item { RecentLedgerPeekCard(state = state, viewModel = viewModel) }
            }
        }
    }
}

@Composable
private fun HomeTopBar(
    state: HabitatUiState,
    showUtilityRow: Boolean,
    syncDotColor: Color,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val visual = HabitatTheme.visual
    val frameCfg = LocalFrameConfig.current
    val badgeShape = frameCfg.shapeFor(isCompact = true)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showUtilityRow) {
            HeaderUtilityRow(
                level = state.level,
                rankTitle = copy.rankForLevel(state.level),
                syncDotColor = syncDotColor,
                onOpenProfile = { viewModel.setShowProfileSheet(true) },
                onOpenSync = { viewModel.setShowSyncSheet(true) },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val useSerif = LocalHabitatStyle.current.engravedSerifEnabled
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (useSerif) "HABITAT" else "Habitat",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = if (useSerif) HabitatSerif else MaterialTheme.typography.headlineMedium.fontFamily,
                        fontWeight = if (useSerif) FontWeight.SemiBold else FontWeight.Bold,
                        letterSpacing = if (useSerif) {
                            if (visual.letterSpacedHeaders) 3.0.sp else 2.2.sp
                        } else {
                            0.sp
                        },
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${state.todayFocusMinutes}m focused today · ${state.streakDays}d streak",
                    style = HabitatTextTokens.RowSubtitle.copy(fontFeatureSettings = "tnum"),
                    color = semantics.mutedCaption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(badgeShape)
                    .background(semantics.cardElevated)
                    .pixelBorder(badgeShape, semantics.subtleBorder, 0.75.dp)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                val statIcon = when (state.heroTopStat) {
                    HeroTopStat.GOLD -> Icons.Rounded.AutoAwesome
                    HeroTopStat.FOCUS_TIME -> Icons.Rounded.Schedule
                    HeroTopStat.STREAK -> Icons.Rounded.LocalFireDepartment
                }
                val statTint = when (state.heroTopStat) {
                    HeroTopStat.GOLD -> semantics.warning
                    HeroTopStat.FOCUS_TIME -> MaterialTheme.colorScheme.primary
                    HeroTopStat.STREAK -> semantics.danger
                }
                val statValue = when (state.heroTopStat) {
                    HeroTopStat.GOLD -> state.gold
                    HeroTopStat.FOCUS_TIME -> state.todayFocusMinutes
                    HeroTopStat.STREAK -> state.streakDays
                }
                val statFormat: (Int) -> String = when (state.heroTopStat) {
                    HeroTopStat.GOLD -> { v -> "$v${copy.currencyUnit}" }
                    HeroTopStat.FOCUS_TIME -> { v -> "${v}m" }
                    HeroTopStat.STREAK -> { v -> "${v}d" }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = statIcon,
                        contentDescription = state.heroTopStat.label,
                        tint = statTint,
                        modifier = Modifier.size(16.dp),
                    )
                    RollingTabularInt(
                        value = statValue,
                        format = statFormat,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("gold_balance_text"),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeEdgeStateBanner(state: HabitatUiState, viewModel: HabitatViewModel) {
    val semantics = HabitatTheme.colors
    val isDay1 = state.previewStateMode == PreviewStateMode.DAY1_EMPTY
    val isShizuku = state.previewStateMode == PreviewStateMode.SHIZUKU_REVOKED ||
        state.shizukuState == com.habitat.companion.ui.state.CurboxShizukuState.NOT_GRANTED_IN_CURBOX
    val isPermNeeded = state.connectionState == CurboxConnectionState.PERMISSION_NEEDED
    val accent = if (isDay1) MaterialTheme.colorScheme.primary else semantics.warning
    HabitatCard(
        borderTint = accent.copy(alpha = 0.45f),
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = when {
                        isDay1 -> "Day-1 Ready · Start your first block"
                        isShizuku -> "Shizuku Not Granted in Curbox"
                        isPermNeeded -> "Curbox Permission Needed"
                        else -> "Curbox Offline"
                    },
                    style = HabitatTextTokens.RowTitle.copy(fontWeight = FontWeight.SemiBold),
                    color = accent,
                )
                Text(
                    text = when {
                        isDay1 -> "Timer runs standalone right away. Ledger logs populate after your first sprint."
                        isShizuku -> "Curbox reports Shizuku is not active inside Curbox. Grant it in Shizuku / Curbox settings."
                        isPermNeeded -> "Approve Habitat Companion inside Curbox → Reducers → Curbox API."
                        else -> "Focus timer works offline. Strict profile locks resume once Curbox is bound."
                    },
                    style = HabitatTextTokens.RowSubtitle,
                    color = semantics.mutedCaption,
                )
            }
            if (!isDay1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HabitatPillButton(
                        onClick = { viewModel.reconnectCurbox() },
                        containerColor = accent.copy(alpha = 0.16f),
                        contentColor = accent,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        minHeight = 48.dp,
                        modifier = Modifier.testTag("home_curbox_retry_button"),
                    ) {
                        Text("Retry", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                    }
                    HabitatPillButton(
                        onClick = { viewModel.setShowSystemApiSheet(true) },
                        containerColor = semantics.cardHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        minHeight = 48.dp,
                        modifier = Modifier.testTag("home_curbox_hub_button"),
                    ) {
                        Text("Open Hub", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FocusPillHero(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    isExpanded: Boolean,
    parallaxOffsetProvider: (() -> Float)? = null,
) {
    val semantics = HabitatTheme.colors
    val feel = HabitatTheme.feel
    val copy = HabitatTheme.copy
    val visual = HabitatTheme.visual
    val anchorRegistry = LocalDotMatrixAnchorRegistry.current
    val dotController = LocalDotMatrixController.current
    val frameCfg = LocalFrameConfig.current
    val cfg = state.focusPillConfig
    val bayCornerDp = when (frameCfg.cornerStyle) {
        CornerStyle.SHARP_SQUARE -> 0.dp
        CornerStyle.PIXEL_STEPPED -> 4.dp
        CornerStyle.CHAMFERED -> 6.dp
        CornerStyle.SOFT_ROUNDED -> 16.dp
    }
    val bayCornerPx = with(LocalDensity.current) { bayCornerDp.toPx() }
    val shape = frameCfg.shapeFor(isHero = true)
    val bayShape = frameCfg.shapeFor(isHero = false, isCompact = true)

    val session = state.activeFocus
    val isActive = session != null
    val isHighStakes = state.focusState == FocusState.HIGH_STAKES || state.highStakesEscrowArmed
    val displayMinutes = if (session != null) session.remainingSeconds / 60 else state.selectedDurationMinutes
    val displaySeconds = if (session != null) session.remainingSeconds % 60 else 0
    val stakeValue = session?.stake ?: if (state.highStakesEscrowArmed) maxOf(state.selectedStake, 50) else state.selectedStake

    val activeBossEntry = BossCatalog.byIndex(state.bossSlotIndex)
    val stageSlot = when (cfg.focusArtworkId) {
        FocusArtworkId.FOLLOW_BOSS -> activeBossEntry.slot
        else -> PointCloudSlot(
            assetKey = "focus_${cfg.focusArtworkId.id}",
            focusArtworkId = cfg.focusArtworkId,
            seed = cfg.focusArtworkId.ordinal * 917L + 404L,
        )
    }
    val stageProgress = if (cfg.focusArtworkId == FocusArtworkId.FOLLOW_BOSS) state.weeklyBoss.hpFraction else (session?.progress ?: 0.88f)
    val stageSeals = if (cfg.focusArtworkId == FocusArtworkId.FOLLOW_BOSS) state.bossSeals.count { it.broken } else 0
    val stagePhase = if (cfg.focusArtworkId == FocusArtworkId.FOLLOW_BOSS) state.currentBossPhase else BossPhase.DORMANT

    val borderBase by animateColorAsState(
        targetValue = when (state.focusState) {
            FocusState.HIGH_STAKES -> semantics.warning
            FocusState.BROKEN -> semantics.danger
            FocusState.COMPLETE -> semantics.positive
            else -> if (visual.tone == ThemeTone.ABYSSAL_ARCHIVE) visual.crimsonGlowColor else cfg.palette.crestDark
        },
        animationSpec = tween(260),
        label = "pillBorder",
    )
    val resolvedBorderColor = if (state.focusState == FocusState.HIGH_STAKES || state.focusState == FocusState.BROKEN || state.focusState == FocusState.COMPLETE) {
        borderBase.copy(alpha = 0.85f)
    } else {
        frameCfg.resolveBorderColor(borderBase, feel.isDark)
    }
    val outerBorderWidth = if (isHighStakes) frameCfg.borderWidthDp.coerceAtLeast(1.5f).dp else frameCfg.borderWidthDp.dp
    val bayBorderColor = frameCfg.resolveBorderColor(
        if (isHighStakes) semantics.warning else cfg.palette.crestDark,
        isDark = true,
    )
    val voidBg = if (visual.tone == ThemeTone.ABYSSAL_ARCHIVE) Color(0xFF07080A) else Color(0xFF050608)
    val stageAccent = if (isHighStakes) {
        semantics.warning
    } else if (cfg.focusArtworkId == FocusArtworkId.FOLLOW_BOSS) {
        Color(activeBossEntry.accentColorHex)
    } else {
        null
    }

    val timerStyle = when (cfg.watchStyle) {
        WatchStyle.MONO_CRISP -> MaterialTheme.typography.displayMedium.copy(
            fontFamily = HabitatMono,
            fontSize = when (cfg.layout) {
                PillLayout.HERO_STAGE -> 48.sp
                PillLayout.COMPACT_STRIP -> 34.sp
                PillLayout.MATRIX_TOP -> 52.sp
                else -> 44.sp
            },
            lineHeight = if (cfg.layout == PillLayout.COMPACT_STRIP) 38.sp else 54.sp,
            fontWeight = FontWeight.Medium,
            fontFeatureSettings = "tnum",
        )
        WatchStyle.CONDENSED -> MaterialTheme.typography.displayMedium.copy(
            fontSize = when (cfg.layout) {
                PillLayout.HERO_STAGE -> 52.sp
                PillLayout.COMPACT_STRIP -> 36.sp
                PillLayout.MATRIX_TOP -> 56.sp
                else -> 46.sp
            },
            lineHeight = if (cfg.layout == PillLayout.COMPACT_STRIP) 40.sp else 58.sp,
            letterSpacing = (-2).sp,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
        )
    }

    val statusTextColor = when (state.focusState) {
        FocusState.HIGH_STAKES -> semantics.warning
        FocusState.BROKEN -> semantics.danger
        FocusState.COMPLETE -> semantics.positive
        else -> if (cfg.layout == PillLayout.HERO_STAGE) Color(0xFFB6BAC2) else semantics.mutedCaption
    }

    val timerBlock: @Composable (Alignment.Horizontal, Color) -> Unit = { align, digitColor ->
        Column(horizontalAlignment = align) {
            if (cfg.showSeconds) {
                RollingTimerText(
                    minutes = displayMinutes,
                    seconds = displaySeconds,
                    style = timerStyle,
                    color = digitColor,
                )
            } else {
                Text(
                    text = if (isActive) "${displayMinutes}m" else "${displayMinutes}:00",
                    style = timerStyle,
                    color = digitColor,
                    maxLines = 1,
                )
            }
            Text(
                text = "${session?.loadoutLabel ?: state.selectedLoadout.label} · ${state.focusState.label}",
                style = MaterialTheme.typography.labelMedium,
                color = statusTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    val actionControls: @Composable () -> Unit = {
        if (session == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HabitatPillButton(
                    onClick = { viewModel.startFocus() },
                    modifier = Modifier
                        .weight(1f)
                        .walkthroughTarget("home_start_button", cornerRadius = 24.dp, padding = 4.dp)
                        .testTag("start_focus_button"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(copy.focusStartCta)
                }
                HabitatPillButton(
                    onClick = { viewModel.toggleStakeEscrow() },
                    containerColor = if (state.highStakesEscrowArmed) semantics.warning else semantics.cardElevated,
                    contentColor = if (state.highStakesEscrowArmed) semantics.onWarningContainer else MaterialTheme.colorScheme.onSurface,
                ) {
                    Icon(Icons.Rounded.LocalFireDepartment, contentDescription = "Toggle high stakes", modifier = Modifier.size(18.dp))
                    Text(if (state.highStakesEscrowArmed) "Armed" else "Stake")
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HabitatPillButton(
                    onClick = { viewModel.togglePauseFocus() },
                    containerColor = semantics.cardElevated,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(0.95f),
                ) {
                    Icon(
                        imageVector = if (session.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = if (session.paused) "Resume focus" else "Pause focus",
                        modifier = Modifier.size(18.dp),
                    )
                    Text(if (session.paused) "Go" else "Pause")
                }
                HabitatPillButton(
                    onClick = { viewModel.setShowParkThoughtSheet(true) },
                    containerColor = semantics.cardHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Rounded.EditNote, contentDescription = "Park distraction", modifier = Modifier.size(18.dp))
                    if (state.parkedThoughts.isNotEmpty()) {
                        Text("${state.parkedThoughts.size}", style = MaterialTheme.typography.labelSmall)
                    }
                }
                HabitatPillButton(
                    onClick = { viewModel.requestCompleteFocus() },
                    modifier = Modifier
                        .weight(1.1f)
                        .testTag("simulate_complete_button"),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Done")
                }
                HabitatPillButton(
                    onClick = { viewModel.setShowForfeitDialog(true) },
                    containerColor = semantics.dangerContainer,
                    contentColor = semantics.onDangerContainer,
                    modifier = Modifier.testTag("end_focus_button"),
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Hold to forfeit session", modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    val renderArtBay: @Composable (Modifier, Int) -> Unit = { m, budget ->
        when (cfg.dotArtMode) {
            DotArtMode.STIPPLE_POINT_CLOUD -> StipplePointCloudCanvas(
                slot = stageSlot,
                palette = cfg.palette,
                progress = stageProgress,
                brokenSeals = stageSeals,
                bossPhase = stagePhase,
                isDark = true,
                accentColor = stageAccent,
                backgroundColor = voidBg,
                highContrast = state.accessibility.highContrast,
                reduceMotion = state.effectiveReduceMotion,
                particleBudget = budget,
                onTapPulse = {
                    dotController.triggerNormalized(0.5f, 0.35f, strength = 1.1f, tint = stageAccent ?: cfg.palette.crestDark)
                },
                modifier = m,
            )
            DotArtMode.DOT_MATRIX -> MatrixBayCanvas(
                face = cfg.face,
                shape = cfg.dotShape,
                density = cfg.dotDensity,
                palette = cfg.palette,
                focusState = state.focusState,
                focusProgress = session?.progress ?: 0f,
                glyph = state.selectedLoadout.glyph,
                isDark = true,
                isHighStakes = isHighStakes,
                highContrast = state.accessibility.highContrast,
                reduceMotion = state.effectiveReduceMotion,
                transitionTriggerKey = state.lastLoadoutSwitchKey,
                isBursting = state.rewardBurstEvent != null,
                socketOutline = frameCfg.socketOutline,
                modifier = m,
            )
            DotArtMode.ASCII_GLYPH -> ProceduralDotArt(
                slot = stageSlot,
                mode = DotArtMode.ASCII_GLYPH,
                palette = cfg.palette,
                progress = stageProgress,
                brokenSeals = stageSeals,
                bossPhase = stagePhase,
                isDark = true,
                highContrast = state.accessibility.highContrast,
                reduceMotion = state.effectiveReduceMotion,
                modifier = m,
            )
        }
    }

    val habitatStyle = LocalHabitatStyle.current
    if (cfg.layout == PillLayout.HERO_STAGE) {
        val heroFiligree = if (visual.tone == ThemeTone.ABYSSAL_ARCHIVE) {
            (stageAccent ?: visual.crimsonGlowColor).copy(alpha = 0.85f)
        } else {
            borderBase.copy(alpha = 0.55f)
        }
        // Monumental edge-to-edge Hero Focus Stage (atmospheric effects strictly gated by LocalHabitatStyle)
        MonumentalArtworkFrame(
            assetKey = stageSlot.assetKey,
            contentDescription = cfg.focusArtworkId.label,
            scrimColor = voidBg,
            accentColor = stageAccent ?: cfg.palette.crestDark,
            filigreeColor = heroFiligree,
            shape = shape,
            topVignetteAlpha = if (habitatStyle.isAbyssal) 0.56f else 0.24f,
            bottomFadeAlpha = if (habitatStyle.isAbyssal) 0.96f else 0.82f,
            accentGlowAlpha = if (habitatStyle.isAbyssal) (if (isHighStakes) 0.18f else 0.10f) else 0.0f,
            showCornerFiligree = habitatStyle.cornerFiligreeEnabled,
            showTopDiamond = habitatStyle.cornerFiligreeEnabled,
            reduceMotion = state.effectiveReduceMotion,
            breathingEnabled = state.breathingEnabled && habitatStyle.ambientParallaxEnabled,
            parallaxOffsetProvider = if (habitatStyle.ambientParallaxEnabled) parallaxOffsetProvider else null,
            backgroundColor = voidBg,
            modifier = Modifier
                .fillMaxWidth()
                .walkthroughTarget("home_focus_hero", cornerRadius = 22.dp, padding = 4.dp)
                .heightIn(
                    min = if (isExpanded) 328.dp else 304.dp,
                    max = if (LocalDensity.current.fontScale >= 1.15f) {
                        if (isExpanded) 432.dp else 412.dp
                    } else {
                        if (isExpanded) 384.dp else 356.dp
                    },
                )
                .dotMatrixAnchorPx(HabitatTabId.FOCUS, anchorRegistry, bayCornerPx)
                .pixelBorder(shape = shape, color = resolvedBorderColor.copy(alpha = 0.48f), widthDp = outerBorderWidth.coerceAtMost(1.dp)),
            proceduralFallback = {
                renderArtBay(Modifier.fillMaxSize(), 2400)
            },
            overlayContent = {
                // Top floating HUD strip + Desk Clock button (Customization lives strictly in Settings)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MicroChip(label = "${state.comboMultiplier}×", tint = MaterialTheme.colorScheme.primary)
                    if (stakeValue > 0) {
                        MicroChip(label = copy.formatAmount(stakeValue), tint = semantics.warning)
                    }
                    MicroChip(label = "~${state.projectedBossDamage} DMG", tint = if (visual.tone == ThemeTone.ABYSSAL_ARCHIVE) visual.crimsonGlowColor else MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .habitatPress(
                                shape = CircleShape,
                                backgroundColor = Color.Transparent,
                                hintId = "focus_desk_clock",
                                onClick = { viewModel.setShowDeskClock(true) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = "Open Desk Clock mode",
                            tint = Color(0xFFD2D5DC),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }

                // Bottom floating timer + ornamental rule + action deck
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EngravedHairlineDivider(color = stageAccent ?: cfg.palette.crestDark)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        timerBlock(Alignment.Start, Color(0xFFF3F5F8))
                        Text(
                            text = cfg.focusArtworkId.shortLabel.uppercase(),
                            style = scaledEngravedEyebrow(),
                            color = Color(0xFFC5BEB2),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    actionControls()
                }
            },
        )
        return
    }

    // Standard Instrument Card layouts (MATRIX_LEFT / MATRIX_RIGHT / MATRIX_TOP / COMPACT_STRIP)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .walkthroughTarget("home_focus_hero", cornerRadius = 22.dp, padding = 4.dp)
            .clip(shape)
            .background(semantics.cardSolid.copy(alpha = if (feel.isDark) 0.90f else 0.96f), shape)
            .pixelBorder(shape = shape, color = resolvedBorderColor, widthDp = outerBorderWidth)
            .monolithCornerTicks(
                enabled = visual.usesMonolithTicks && habitatStyle.cornerFiligreeEnabled,
                color = visual.crimsonGlowColor.copy(alpha = 0.72f),
            )
            .padding(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MicroChip(label = "${state.comboMultiplier}×", tint = MaterialTheme.colorScheme.primary)
                if (stakeValue > 0) {
                    MicroChip(label = copy.formatAmount(stakeValue), tint = semantics.warning)
                }
                MicroChip(label = "~${state.projectedBossDamage} DMG", tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .habitatPress(
                            shape = CircleShape,
                            backgroundColor = Color.Transparent,
                            hintId = "focus_desk_clock",
                            onClick = { viewModel.setShowDeskClock(true) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = "Open Desk Clock mode",
                        tint = semantics.mutedCaption,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            val matrixBay: @Composable (Modifier) -> Unit = { bayMod ->
                Box(
                    modifier = bayMod
                        .dotMatrixAnchorPx(HabitatTabId.FOCUS, anchorRegistry, bayCornerPx)
                        .clip(bayShape)
                        .background(voidBg, bayShape)
                        .pixelBorder(
                            shape = bayShape,
                            color = bayBorderColor,
                            widthDp = frameCfg.borderWidthDp.coerceAtMost(2f).dp,
                        )
                        .padding(if (cfg.dotArtMode == DotArtMode.STIPPLE_POINT_CLOUD) 2.dp else 6.dp),
                ) {
                    renderArtBay(
                        Modifier.fillMaxSize(),
                        if (cfg.layout == PillLayout.COMPACT_STRIP) 1200 else 1700,
                    )
                }
            }

            when (cfg.layout) {
                PillLayout.MATRIX_LEFT -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        matrixBay(Modifier.width(124.dp).height(98.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            timerBlock(Alignment.Start, MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                PillLayout.MATRIX_RIGHT -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            timerBlock(Alignment.Start, MaterialTheme.colorScheme.onSurface)
                        }
                        matrixBay(Modifier.width(124.dp).height(98.dp))
                    }
                }
                PillLayout.MATRIX_TOP -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        matrixBay(Modifier.fillMaxWidth().height(112.dp))
                        timerBlock(Alignment.CenterHorizontally, MaterialTheme.colorScheme.onSurface)
                    }
                }
                PillLayout.COMPACT_STRIP -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        matrixBay(Modifier.width(82.dp).height(52.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            timerBlock(Alignment.Start, MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                PillLayout.HERO_STAGE -> Unit
            }

            actionControls()
        }
    }
}

@Composable
private fun MicroChip(label: String, tint: Color) {
    val semantics = HabitatTheme.colors
    val chipShape = LocalFrameConfig.current.shapeFor(isCompact = true)
    Box(
        modifier = Modifier
            .clip(chipShape)
            .background(semantics.cardSolid.copy(alpha = 0.78f))
            .pixelBorder(chipShape, tint.copy(alpha = 0.35f), 0.75.dp)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
private fun LoadoutPresetStrip(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val tileShape = LocalFrameConfig.current.shapeFor(isCompact = true)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(title = "FOCUS LOADOUTS")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            state.loadouts.forEach { loadout ->
                val selected = loadout.id == state.selectedLoadoutId
                val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else semantics.card
                val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                Column(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .habitatPress(
                            shape = tileShape,
                            backgroundColor = bg,
                            border = BorderStroke(
                                if (selected) 1.dp else 0.75.dp,
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else semantics.subtleBorder,
                            ),
                            onClick = { viewModel.selectLoadout(loadout.id) },
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = loadout.label,
                        style = HabitatTextTokens.RowTitle.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                        color = fg,
                        maxLines = 1,
                    )
                    Text(
                        text = if (loadout.breakMinutes > 0) "${loadout.durationMinutes}/${loadout.breakMinutes}m · ${loadout.curboxProfile.label}" else "${loadout.durationMinutes}m · Hard Lock",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) fg.copy(alpha = 0.8f) else semantics.mutedCaption,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveBuffsHud(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    HabitatCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BuffPill(
                icon = Icons.Rounded.Bolt,
                label = "Combo ${state.comboMultiplier}×",
                active = state.comboStep > 0,
                modifier = Modifier.weight(1f),
            )
            BuffPill(
                icon = Icons.Rounded.Shield,
                label = "HP ${state.hp}/${state.maxHp}",
                active = state.hp >= 60,
                modifier = Modifier.weight(1f),
            )
            BuffPill(
                icon = Icons.Rounded.AutoAwesome,
                label = state.activeBoost?.let { "${it.multiplier}× Boost" } ?: "No ${copy.currency}",
                active = state.activeBoost != null,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        SwitchRow(
            title = "Recovery Mode",
            subtitle = if (state.recoveryModeActive) "HP drain paused · streak safe" else "Standard discipline rules",
            checked = state.recoveryModeActive,
            onCheckedChange = { viewModel.toggleRecoveryMode() },
            modifier = Modifier.testTag("recovery_mode_toggle"),
        )
    }
}

@Composable
private fun BuffPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val pillShape = LocalFrameConfig.current.shapeFor(isCompact = true)
    Row(
        modifier = modifier
            .clip(pillShape)
            .background(if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else semantics.cardHighest)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) MaterialTheme.colorScheme.primary else semantics.mutedCaption,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else semantics.mutedCaption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun WeeklyBossCard(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    promoted: Boolean,
    onOpenBoss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val visual = HabitatTheme.visual
    val boss = state.weeklyBoss
    val phase = state.currentBossPhase
    val hpTint = when {
        boss.defeated -> semantics.positive
        phase == BossPhase.ENRAGED -> visual.crimsonGlowColor
        else -> MaterialTheme.colorScheme.primary
    }
    val brokenSeals = state.bossSeals.count { it.broken }
    val barShape = LocalFrameConfig.current.shapeFor(isCompact = true)

    val bossEntry = BossCatalog.byIndex(state.bossSlotIndex)
    val bannerResId = rememberOptionalArtworkResId(bossEntry.slot.assetKey)

    val bossStyle = LocalHabitatStyle.current
    HabitatCard(
        elevated = true,
        accentWash = promoted || phase == BossPhase.ENRAGED,
        borderTint = if (promoted || phase == BossPhase.ENRAGED) hpTint.copy(alpha = 0.65f) else null,
        contentPadding = PaddingValues(0.dp),
        onClick = onOpenBoss,
        modifier = modifier.walkthroughTarget("home_boss_card", cornerRadius = 20.dp, padding = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .carvedCornerFiligree(
                    color = hpTint.copy(alpha = 0.42f),
                    enabled = bossStyle.cornerFiligreeEnabled && (promoted || visual.tone == ThemeTone.ABYSSAL_ARCHIVE),
                    cornerLengthDp = 12.dp,
                    insetDp = 5.dp,
                    strokeDp = 0.75.dp,
                    showDiamonds = false,
                ),
        ) {
            if (bannerResId != null) {
                Image(
                    painter = painterResource(id = bannerResId),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.Center,
                    alpha = 0.28f,
                    modifier = Modifier.matchParentSize(),
                )
                val scrimBrush = remember(semantics.cardElevated) {
                    Brush.horizontalGradient(
                        colors = listOf(
                            semantics.cardElevated.copy(alpha = 0.90f),
                            semantics.cardElevated.copy(alpha = 0.56f),
                            semantics.cardElevated.copy(alpha = 0.88f),
                        ),
                    )
                }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(scrimBrush),
                )
            }
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${copy.bossSection} · ${copy.bossPhaseLabel(phase).uppercase()} · $brokenSeals/${state.bossSeals.size} SEALS",
                            style = HabitatTextTokens.MonoCaption.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                            color = hpTint,
                            maxLines = 1,
                        )
                        Text(
                            text = copy.bossTitle(bossEntry).uppercase(),
                            style = scaledEngravedHero(),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${boss.currentHp}/${boss.maxHp}",
                            style = HabitatTextTokens.MonoCaption.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = BossGenerator.cycleCountdownLabel(51, state.bossSlotIndex),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                            color = semantics.mutedCaption,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { boss.hpFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(barShape),
            color = hpTint,
            trackColor = semantics.cardHighest,
            strokeCap = StrokeCap.Butt,
        )
        if (boss.defeated && !boss.chestClaimed) {
            Spacer(modifier = Modifier.height(8.dp))
            HabitatPillButton(
                onClick = { viewModel.claimBossChest() },
                modifier = Modifier.fillMaxWidth(),
                minHeight = 48.dp,
            ) {
                Text("Claim +${copy.formatAmount(boss.bonusChestGold)} & +${boss.relicPointsDrop} Pt")
            }
        }
            }
        }
    }
}

@Composable
private fun CompactRpgStatusRow(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    onOpenTree: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val unlockedCount = state.skillTreeNodes.count { it.unlocked }
    val chipShape = LocalFrameConfig.current.shapeFor(isCompact = true)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HabitatCard(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
        ) {
            Text(
                text = copy.urgeParryLabel.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = semantics.mutedCaption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${state.urgeParryCount}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .habitatPress(
                            shape = chipShape,
                            backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                            hintId = "home_parry",
                            hintValue = "${state.urgeParryCount} blocked",
                            onClick = { viewModel.recordUrgeParry() },
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = copy.urgeParryAction,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        HabitatCard(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            onClick = onOpenTree,
        ) {
            Text(
                text = copy.treeShortLabel.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = semantics.mutedCaption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$unlockedCount/${state.skillTreeNodes.size}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${state.skillPoints} pts",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HabitatMono,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (state.skillPoints > 0) MaterialTheme.colorScheme.primary else semantics.mutedCaption,
                )
            }
        }
    }
}

@Composable
private fun DailyModifiersStrip(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val pillShape = LocalFrameConfig.current.shapeFor(isCompact = true)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clip(pillShape)
                .background(if (state.dailyBoostAvailable) semantics.positiveContainer else semantics.card)
                .pixelBorder(pillShape, semantics.subtleBorder, 0.75.dp)
                .padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = if (state.dailyBoostAvailable) "${copy.dailyBoostLabel} · +15%" else "${copy.dailyBoostLabel} · Used",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (state.dailyBoostAvailable) semantics.onPositiveContainer else semantics.mutedCaption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .habitatPress(
                    shape = pillShape,
                    backgroundColor = if (state.challengeModeActive) semantics.warningContainer else semantics.card,
                    border = BorderStroke(
                        0.75.dp,
                        if (state.challengeModeActive) semantics.warning else semantics.subtleBorder,
                    ),
                    onClick = { viewModel.toggleChallengeMode() },
                )
                .padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = if (state.challengeModeActive) "${copy.challengeModeLabel} · ON" else "${copy.challengeModeLabel} · OFF",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (state.challengeModeActive) semantics.onWarningContainer else semantics.mutedCaption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DailyBountiesSection(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val pillShape = LocalFrameConfig.current.shapeFor(isCompact = true)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(
            title = "${copy.questsSection} (3 SLOTS)",
            trailing = {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .habitatPress(
                            shape = pillShape,
                            backgroundColor = semantics.cardElevated,
                            onClick = { viewModel.rerollBounties() },
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reroll bounties", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Reroll", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            },
        )

        HabitatCard(elevated = false) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (copy.tone == ThemeTone.ABYSSAL_ARCHIVE) "APEX CONTRACT · FLAGSHIP" else "PRIORITY TASK · FLAGSHIP",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = state.frog.title ?: "No flagship task set",
                        style = HabitatTextTokens.RowTitle.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (state.frog.completedToday) state.frog.lastRewardSummary ?: "Completed today" else "High-leverage win · +${copy.formatAmount(30)}+ bonus",
                        style = HabitatTextTokens.RowSubtitle,
                        color = if (state.frog.completedToday) semantics.positive else semantics.mutedCaption,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HabitatPillButton(
                        onClick = { viewModel.swapFrog() },
                        containerColor = semantics.cardHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("swap_frog_button"),
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = "Swap frog", modifier = Modifier.size(16.dp))
                    }
                    HabitatPillButton(
                        onClick = { viewModel.completeFrog() },
                        enabled = !state.frog.completedToday && state.frog.title != null,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("complete_frog_button"),
                    ) {
                        Text(if (state.frog.completedToday) "Done" else "Slay")
                    }
                }
            }
        }

        state.bounties.drop(1).forEach { bounty ->
            BountyContractCard(bounty = bounty, onClaim = { viewModel.claimBounty(bounty.id) })
        }
    }
}

@Composable
private fun BountyContractCard(bounty: DailyBounty, onClaim: () -> Unit) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val ready = bounty.progress >= bounty.target && !bounty.claimed
    HabitatCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(bounty.title, style = HabitatTextTokens.RowTitle, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "${bounty.subtitle} · ${bounty.progress}/${bounty.target}",
                    style = HabitatTextTokens.RowSubtitle.copy(fontFeatureSettings = "tnum"),
                    color = semantics.mutedCaption,
                )
            }
            HabitatPillButton(
                onClick = onClaim,
                enabled = ready,
                containerColor = if (bounty.claimed) semantics.positiveContainer else MaterialTheme.colorScheme.primary,
                contentColor = if (bounty.claimed) semantics.onPositiveContainer else MaterialTheme.colorScheme.onPrimary,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = if (bounty.claimed) "Claimed" else "+${copy.formatAmount(bounty.rewardGold)}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                )
            }
        }
    }
}

@Composable
private fun RecentLedgerPeekCard(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    HabitatCard(
        contentPadding = PaddingValues(14.dp),
        onClick = { viewModel.setShowLedgerSheet(true) },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("RECENT LEDGER", style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption)
            Text("Inspect all →", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(modifier = Modifier.height(6.dp))
        state.ledger.take(3).forEach { evt ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(evt.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(
                    text = if (evt.goldDelta != 0) copy.formatAmount(evt.goldDelta, signed = true) else evt.eventType.label,
                    style = HabitatTextTokens.MonoCaption.copy(fontFeatureSettings = "tnum"),
                    color = when {
                        evt.goldDelta > 0 -> semantics.positive
                        evt.goldDelta < 0 -> semantics.warning
                        else -> semantics.mutedCaption
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarUpNextCard(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = remember(context) {
        var c: android.content.Context? = context
        while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
        c as? android.app.Activity
    }
    val calPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val rationale = activity?.let {
            androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(
                it,
                android.Manifest.permission.READ_CALENDAR,
            )
        } ?: false
        viewModel.onCalendarPermissionResult(granted, shouldShowRationale = rationale)
    }
    val needsCalPerm = !viewModel.hasCalendarReadPermission()
    val calPermanentlyDenied =
        state.calendarAccessState == com.habitat.companion.core.calendar.CalendarAccessState.PERMANENTLY_DENIED
    val frameCfg = LocalFrameConfig.current
    val compactShape = frameCfg.shapeFor(isCompact = true)
    val upNext = remember(state.agendaEntries, state.calendarAccessState) {
        com.habitat.companion.data.AgendaRepository.buildHomeUpNext(
            entries = state.agendaEntries,
            calendarAccessState = state.calendarAccessState,
        )
    }
    val activeRite = state.activeRiteId
    val proofAttention = remember(state.unifiedTasksSnapshot.items) {
        com.habitat.companion.ui.state.ProofGalleryHelpers.summarizeAgendaAttention(state.unifiedTasksSnapshot.items)
    }

    HabitatCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "UP NEXT · TODAY",
                style = MaterialTheme.typography.labelSmall,
                color = semantics.mutedCaption,
            )
            if (activeRite != null) {
                Text(
                    text = com.habitat.companion.ui.state.RiteCatalog.displayName(activeRite, state.themeTone),
                    style = HabitatTextTokens.MonoCaption,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            } else {
                Text(
                    text = if (upNext.overdueCount > 0) "${upNext.overdueCount} overdue · ${upNext.totalTodayCount} today" else "${upNext.totalTodayCount} today",
                    style = HabitatTextTokens.MonoCaption.copy(fontFeatureSettings = "tnum"),
                    color = if (upNext.overdueCount > 0) semantics.danger else semantics.mutedCaption,
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        if (upNext.items.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (entry in upNext.items) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = listOfNotNull(
                                    entry.timeLabel.takeIf { it.isNotBlank() },
                                    "${entry.durationMinutes}m",
                                ).joinToString(" · "),
                                style = HabitatTextTokens.MonoCaption.copy(fontFeatureSettings = "tnum"),
                                color = if (entry.isOverdue) semantics.danger else semantics.mutedCaption,
                                maxLines = 1,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .habitatPress(
                                    shape = compactShape,
                                    backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                                    hintId = "calendar_up_next",
                                    hintValue = "${entry.durationMinutes}m",
                                    onClick = {
                                        val task = entry.linkedTask
                                        val ev = entry.linkedEvent
                                        when {
                                            task != null -> viewModel.armUnifiedTask(task)
                                            ev != null -> viewModel.armCalendarEvent(ev)
                                        }
                                    },
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Arm",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        } else {
            Text(
                text = if (needsCalPerm) {
                    "Calendar access is off. Tasks still appear here when scheduled for today."
                } else {
                    "No tasks or study blocks scheduled for today."
                },
                style = MaterialTheme.typography.bodySmall,
                color = semantics.mutedCaption,
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (needsCalPerm) {
                HabitatPillButton(
                    onClick = {
                        if (calPermanentlyDenied) {
                            val settingsIntent = android.content.Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.fromParts("package", context.packageName, null),
                            )
                            runCatching { context.startActivity(settingsIntent) }
                        } else {
                            calPermLauncher.launch(android.Manifest.permission.READ_CALENDAR)
                        }
                    },
                    containerColor = semantics.warning.copy(alpha = 0.2f),
                    contentColor = semantics.warning,
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("home_grant_calendar_button"),
                ) {
                    Text(
                        if (calPermanentlyDenied) "Open App Settings" else "Enable Calendar",
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            HabitatPillButton(
                onClick = { viewModel.setShowAgendaScreen(true) },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                minHeight = 48.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("home_open_agenda_button"),
            ) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text("Open Agenda", maxLines = 1, softWrap = false)
            }
            HabitatPillButton(
                onClick = {
                    viewModel.selectDuration(25)
                    viewModel.emitSnackbar("Free-gap 25m sprint armed")
                },
                containerColor = semantics.cardHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                minHeight = 48.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text("Free-Gap 25m", maxLines = 1, softWrap = false)
            }
        }
        if (proofAttention.hasAnyIssue) {
            val issueAccent = if (proofAttention.rejectedCount > 0) semantics.danger else semantics.warning
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(compactShape)
                    .background(issueAccent.copy(alpha = 0.14f))
                    .habitatPress(
                        shape = compactShape,
                        backgroundColor = Color.Transparent,
                        hintId = "home_proof_review",
                        hintValue = "Review Proofs",
                        onClick = { viewModel.setShowProofGallerySheet(true) },
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("home_proof_attention_chip"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    tint = issueAccent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = buildString {
                        if (proofAttention.pendingCount > 0) append("${proofAttention.pendingCount} pending")
                        if (proofAttention.pendingCount > 0 && proofAttention.rejectedCount > 0) append(" · ")
                        if (proofAttention.rejectedCount > 0) append("${proofAttention.rejectedCount} rejected")
                        append(" photo proof(s)")
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HabitatMono,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = issueAccent,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Review",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = issueAccent,
                )
            }
        }
    }
}

package com.habitat.companion.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.habitat.companion.data.LocalHabitatStyle
import com.habitat.companion.ui.audio.BossAudioEngine
import com.habitat.companion.ui.components.DotMatrixAnchorRegistry
import com.habitat.companion.ui.components.EngravedHairlineDivider
import com.habitat.companion.ui.components.HabitatCard
import com.habitat.companion.ui.components.HabitatEmptyState
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.HabitatTokens
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.MonumentalArtworkFrame
import com.habitat.companion.ui.components.ProceduralDotArt
import com.habitat.companion.ui.components.StatusBadge
import com.habitat.companion.ui.components.dotMatrixAnchorPx
import com.habitat.companion.ui.components.habitatPress
import com.habitat.companion.ui.components.pixelBorder
import com.habitat.companion.ui.components.rememberOptionalArtworkResId
import com.habitat.companion.ui.components.resolveBorderColor
import com.habitat.companion.ui.components.scaledEngravedDisplay
import com.habitat.companion.ui.components.scaledEngravedEyebrow
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.components.sheetShape
import com.habitat.companion.ui.overlays.walkthroughTarget
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.BossCatalogEntry
import com.habitat.companion.ui.state.BossDifficulty
import com.habitat.companion.ui.state.BossGenerator
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.ui.state.CreakPulseEvent
import com.habitat.companion.ui.state.DotArtMode
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.RiteCatalog
import com.habitat.companion.ui.state.ThemeTone
import com.habitat.companion.ui.theme.HabitatMono
import com.habitat.companion.ui.theme.HabitatTheme
import com.habitat.companion.ui.theme.copy
import kotlinx.coroutines.launch

/** Filter tabs partitioning weekly bosses into active, defeated, and upcoming rosters. */
enum class BossCategoryTab(val label: String) {
    ACTIVE("Active"),
    SLAIN("Slain"),
    UPCOMING("Upcoming"),
}

@Composable
fun BossScreen(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    anchorRegistry: DotMatrixAnchorRegistry,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier,
    selectedCategory: BossCategoryTab? = null,
    onSelectCategory: ((BossCategoryTab) -> Unit)? = null,
) {
    val density = LocalDensity.current
    val cornerPx = with(density) { 20.dp.toPx() }
    val bossListState = rememberLazyListState()
    val parallaxProvider: () -> Float = remember(bossListState) {
        {
            if (bossListState.firstVisibleItemIndex == 0) {
                (bossListState.firstVisibleItemScrollOffset * 0.12f).coerceIn(0f, 32f)
            } else {
                32f
            }
        }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("boss_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            state = bossListState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = bottomPadding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                BossEncounterBody(
                    state = state,
                    viewModel = viewModel,
                    chamberModifier = Modifier.dotMatrixAnchorPx(HabitatTabId.BOSS, anchorRegistry, cornerPx),
                    parallaxOffsetProvider = parallaxProvider,
                    selectedCategory = selectedCategory,
                    onSelectCategory = onSelectCategory,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BossEncounterSheet(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    onDismiss: () -> Unit,
    selectedCategory: BossCategoryTab? = null,
    onSelectCategory: ((BossCategoryTab) -> Unit)? = null,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val frameCfg = LocalFrameConfig.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = frameCfg.sheetShape(),
        containerColor = semantics.sheetContainer,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = copy.bossSection,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }
            }
            item {
                BossEncounterBody(
                    state = state,
                    viewModel = viewModel,
                    selectedCategory = selectedCategory,
                    onSelectCategory = onSelectCategory,
                )
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
fun BossEncounterBody(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    chamberModifier: Modifier = Modifier,
    parallaxOffsetProvider: (() -> Float)? = null,
    selectedCategory: BossCategoryTab? = null,
    onSelectCategory: ((BossCategoryTab) -> Unit)? = null,
) {
    val semantics = HabitatTheme.colors
    val style = LocalHabitatStyle.current
    val copy = HabitatTheme.copy

    var localCategory by remember { mutableStateOf(BossCategoryTab.ACTIVE) }
    val activeCategory = selectedCategory ?: localCategory
    val updateCategory: (BossCategoryTab) -> Unit = { next ->
        if (onSelectCategory != null) onSelectCategory(next) else localCategory = next
    }
    val slainEntries = remember(state.defeatedBossIds) {
        BossCatalog.entries.filter { it.id in state.defeatedBossIds }
    }
    val activeEntry = BossCatalog.byIndex(state.bossSlotIndex)
    val upcomingEntries = remember(state.bossSlotIndex) {
        val all = BossCatalog.entries
        val start = (activeEntry.index + 1).coerceAtMost(all.lastIndex)
        (all.drop(start) + all.take(start)).filter { it.index != activeEntry.index }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Top Segmented Category Tabs: Active | Slain | Upcoming
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .walkthroughTarget("boss_category_tabs", cornerRadius = 14.dp, padding = 4.dp)
                .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                .background(semantics.cardSolid)
                .border(0.75.dp, semantics.subtleBorder, RoundedCornerShape(HabitatTokens.controlCorner))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BossCategoryTab.entries.forEach { tab ->
                val active = activeCategory == tab
                val label = when (tab) {
                    BossCategoryTab.SLAIN -> if (slainEntries.isNotEmpty()) "${tab.label} (${slainEntries.size})" else tab.label
                    BossCategoryTab.UPCOMING -> "${tab.label} (${upcomingEntries.size})"
                    BossCategoryTab.ACTIVE -> tab.label
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { updateCategory(tab) }
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                        .testTag("boss_tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        AnimatedContent(
            targetState = activeCategory,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "bossCategoryContent",
        ) { category ->
            when (category) {
                BossCategoryTab.ACTIVE -> ActiveBossEncounterSection(
                    state = state,
                    entry = activeEntry,
                    viewModel = viewModel,
                    chamberModifier = chamberModifier,
                    parallaxOffsetProvider = if (style.ambientParallaxEnabled) parallaxOffsetProvider else null,
                )

                BossCategoryTab.SLAIN -> SlainBossArchiveSection(
                    state = state,
                    slainEntries = slainEntries,
                    onJumpToActive = { updateCategory(BossCategoryTab.ACTIVE) },
                )

                BossCategoryTab.UPCOMING -> UpcomingBossPagerSection(
                    state = state,
                    upcomingEntries = upcomingEntries,
                    onSelectAsPreview = { index ->
                        viewModel.selectBoss(index)
                        updateCategory(BossCategoryTab.ACTIVE)
                    },
                )
            }
        }
    }
}

@Composable
private fun CenteredBossArtworkStage(
    entry: BossCatalogEntry,
    state: HabitatUiState,
    progress: Float,
    brokenSeals: Int,
    bossPhase: BossPhase,
    parallaxOffsetProvider: (() -> Float)?,
    modifier: Modifier = Modifier,
    onCreakPulse: ((Float) -> Unit)? = null,
) {
    val style = LocalHabitatStyle.current
    val visual = HabitatTheme.visual
    val frameCfg = LocalFrameConfig.current
    val copy = HabitatTheme.copy
    val chamberShape = frameCfg.shapeFor(isHero = true)
    val bossAccent = Color(entry.accentColorHex)
    val voidBg = if (visual.tone == ThemeTone.ABYSSAL_ARCHIVE) Color(0xFF07080A) else Color(0xFF14161A)
    val filigreeTone = if (style.isAbyssal) bossAccent.copy(alpha = 0.78f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

    // Strictly ZERO text, badges, or buttons overlaid on top of artwork
    MonumentalArtworkFrame(
        assetKey = entry.slot.assetKey,
        contentDescription = copy.bossTitle(entry),
        scrimColor = voidBg,
        accentColor = bossAccent,
        filigreeColor = filigreeTone,
        shape = chamberShape,
        topVignetteAlpha = if (style.isAbyssal) 0.42f else 0.06f,
        bottomFadeAlpha = if (style.isAbyssal) 0.36f else 0.0f,
        accentGlowAlpha = if (style.isAbyssal) (if (bossPhase == BossPhase.ENRAGED) 0.18f else 0.09f) else 0.0f,
        showCornerFiligree = style.cornerFiligreeEnabled,
        showTopDiamond = style.cornerFiligreeEnabled,
        reduceMotion = state.effectiveReduceMotion,
        breathingEnabled = state.breathingEnabled && style.ambientParallaxEnabled,
        parallaxOffsetProvider = parallaxOffsetProvider,
        backgroundColor = voidBg,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(4f / 3f),
        proceduralFallback = {
            ProceduralDotArt(
                slot = entry.slot,
                mode = state.focusPillConfig.dotArtMode,
                palette = state.equippedPalette,
                progress = progress,
                brokenSeals = brokenSeals,
                bossPhase = bossPhase,
                isDark = true,
                accentColor = bossAccent,
                backgroundColor = voidBg,
                socketOutline = frameCfg.socketOutline,
                highContrast = state.accessibility.highContrast,
                reduceMotion = state.effectiveReduceMotion || !style.ambientParallaxEnabled,
                breathingEnabled = state.breathingEnabled && style.ambientParallaxEnabled,
                focusActive = state.activeFocus != null,
                focusPaused = state.activeFocus?.paused == true,
                replayTriggerKey = state.replayArtTriggerKey,
                particleBudget = 2400,
                onCreakPulse = onCreakPulse ?: {},
                modifier = Modifier.fillMaxSize(),
            )
        },
        overlayContent = { /* Intentionally clean — title, badges & actions sit strictly BELOW stage */ },
    )
}

@Composable
private fun ActiveBossEncounterSection(
    state: HabitatUiState,
    entry: BossCatalogEntry,
    viewModel: HabitatViewModel,
    chamberModifier: Modifier,
    parallaxOffsetProvider: (() -> Float)?,
) {
    val semantics = HabitatTheme.colors
    val feel = HabitatTheme.feel
    val copy = HabitatTheme.copy
    val style = LocalHabitatStyle.current
    val frameCfg = LocalFrameConfig.current
    val boss = state.weeklyBoss
    val brokenCount = state.bossSeals.count { it.broken }
    val chamberShape = frameCfg.shapeFor(isHero = true)
    val compactShape = frameCfg.shapeFor(isCompact = true)
    val borderColor = frameCfg.resolveBorderColor(MaterialTheme.colorScheme.onSurface, feel.isDark)
    val countdown = BossGenerator.cycleCountdownLabel(cycleWeek = 51, bossSlotIndex = state.bossSlotIndex)
    val phase = state.currentBossPhase
    val phaseColor = when (phase) {
        BossPhase.SLAIN -> semantics.positive
        BossPhase.ENRAGED -> semantics.danger
        BossPhase.WOUNDED -> semantics.warning
        BossPhase.DORMANT -> MaterialTheme.colorScheme.primary
    }
    var showScalingInfo by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val audioEngine = remember(context) { BossAudioEngine(context) }
    val audioActive = state.bossAudioEnabled && !state.bossAudioMuted

    LaunchedEffect(audioActive, entry.audioProfile, state.bossAudioGain, phase) {
        audioEngine.setProfile(entry.audioProfile)
        audioEngine.setGain(state.bossAudioGain)
        audioEngine.setEnraged(phase == BossPhase.ENRAGED)
        if (audioActive) {
            audioEngine.start(entry.audioProfile, state.bossAudioGain, phase == BossPhase.ENRAGED)
        } else {
            audioEngine.stopAndRelease()
        }
    }

    DisposableEffect(lifecycleOwner, audioEngine) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                audioEngine.stopAndRelease()
            } else if (event == Lifecycle.Event.ON_RESUME && audioActive) {
                audioEngine.start(entry.audioProfile, state.bossAudioGain, phase == BossPhase.ENRAGED)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            audioEngine.stopAndRelease()
        }
    }

    val activeRiteDef = state.activeRiteId
    val weaknessDef = boss.weaknessRiteId
    val recentPulse = state.lastCreakPulse?.let { (System.currentTimeMillis() - it.timestampMs) < 900L } == true
    val bossAccent = Color(entry.accentColorHex)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            modifier = chamberModifier
                .fillMaxWidth()
                .clip(chamberShape)
                .background(semantics.cardElevated, chamberShape)
                .pixelBorder(chamberShape, borderColor.copy(alpha = 0.42f), 0.75.dp),
        ) {
            // Centered clean artwork stage (no overlaid text)
            CenteredBossArtworkStage(
                entry = entry,
                state = state,
                progress = boss.hpFraction,
                brokenSeals = brokenCount,
                bossPhase = phase,
                parallaxOffsetProvider = parallaxOffsetProvider,
                onCreakPulse = { intensity ->
                    viewModel.recordCreakPulse(CreakPulseEvent(System.currentTimeMillis(), intensity))
                    if (audioActive) audioEngine.triggerCreak()
                },
                modifier = Modifier.walkthroughTarget("boss_stage", cornerRadius = 18.dp, padding = 4.dp),
            )

            // Title, Active status, HP & controls neatly BELOW stage
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${entry.archetypeTag} · $countdown".uppercase(),
                        style = scaledEngravedEyebrow().copy(fontFeatureSettings = "tnum"),
                        color = if (style.isAbyssal) bossAccent else semantics.mutedCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    StatusBadge(
                        label = copy.bossPhaseLabel(phase).uppercase(),
                        containerColor = phaseColor.copy(alpha = 0.14f),
                        contentColor = phaseColor,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (style.engravedSerifEnabled) copy.bossTitle(entry).uppercase() else copy.bossTitle(entry),
                        style = scaledEngravedDisplay(),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = copy.bossSubtitle(entry),
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                EngravedHairlineDivider(color = if (style.isAbyssal) bossAccent.copy(alpha = 0.7f) else semantics.subtleBorder)

                // HP Bar & Bounty summary
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (boss.defeated) "DEFEATED" else "HP REMAINING",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.SemiBold),
                            color = if (boss.defeated) semantics.positive else semantics.mutedCaption,
                        )
                        Text(
                            text = "${boss.currentHp} / ${boss.maxHp}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { boss.hpFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(9.dp)
                            .clip(compactShape),
                        color = if (boss.defeated) semantics.positive else phaseColor,
                        trackColor = semantics.cardHighest,
                        strokeCap = StrokeCap.Round,
                    )
                    Text(
                        text = "Bounty ${boss.bonusChestGold}${copy.currencyUnit} · ~${state.projectedBossDamage} DMG per session",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HabitatMono,
                            fontFeatureSettings = "tnum",
                        ),
                        color = semantics.warning,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Active Triad Strip: Rite · Tree · Audio
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val matched = state.bossWeaknessMatched
                    Box(
                        modifier = Modifier
                            .clip(compactShape)
                            .background(if (matched) semantics.positive.copy(alpha = 0.16f) else semantics.cardHighest)
                            .border(0.75.dp, if (matched) semantics.positive.copy(alpha = 0.6f) else semantics.subtleBorder, compactShape)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = if (activeRiteDef != null) {
                                "${RiteCatalog.displayName(activeRiteDef, state.themeTone)}${if (matched) " · +25% Weak" else ""}"
                            } else {
                                "Weak: ${RiteCatalog.displayName(weaknessDef, state.themeTone)}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                            color = if (matched) semantics.positive else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(compactShape)
                            .background(semantics.cardHighest)
                            .border(0.75.dp, semantics.subtleBorder, compactShape)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "${copy.treeLabel} · ${state.unlockedTreeSynergyCount} Synergies",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .habitatPress(
                                shape = compactShape,
                                backgroundColor = semantics.cardHighest,
                                hintId = "boss_audio",
                                hintValue = if (audioActive) entry.audioProfile.label else "Muted",
                                onClick = { viewModel.toggleBossAudioMuted() },
                            )
                            .border(0.75.dp, if (audioActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else semantics.subtleBorder, compactShape)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (recentPulse) {
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(semantics.warning))
                        }
                        Icon(
                            imageVector = if (audioActive) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = if (audioActive) "Mute boss audio" else "Unmute boss audio",
                            tint = if (audioActive) MaterialTheme.colorScheme.primary else semantics.mutedCaption,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (audioActive) entry.audioProfile.label else "Muted",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                // Primary Action Deck (Test Creak / Replay / Claim Chest)
                Column(
                    modifier = Modifier.walkthroughTarget("boss_primary_action", cornerRadius = 14.dp, padding = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (boss.defeated && !boss.chestClaimed) {
                        HabitatPillButton(
                            onClick = { viewModel.claimBossChest() },
                            containerColor = semantics.warning,
                            contentColor = semantics.onWarningContainer,
                            minHeight = HabitatTokens.minTouchTarget,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Claim +${boss.bonusChestGold}${copy.currencyUnit} & +${boss.relicPointsDrop} Pt")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HabitatPillButton(
                            onClick = {
                                viewModel.recordCreakPulse(CreakPulseEvent(System.currentTimeMillis(), 1f))
                                audioEngine.triggerCreak()
                            },
                            containerColor = semantics.cardHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            minHeight = HabitatTokens.minTouchTarget,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = "Test creak audio", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Test Audio", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        HabitatPillButton(
                            onClick = { viewModel.triggerReplayArtAnimation() },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            minHeight = HabitatTokens.minTouchTarget,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Replay, contentDescription = "Replay assemble animation", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Replay Art", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                // 5-Rite Selector Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RiteCatalog.all.forEach { rite ->
                        val armed = state.activeRiteId == rite
                        val isWeak = rite == boss.weaknessRiteId
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .habitatPress(
                                    shape = compactShape,
                                    backgroundColor = if (armed) MaterialTheme.colorScheme.primary else semantics.cardHighest,
                                    hintId = "boss_rite",
                                    hintValue = "${RiteCatalog.displayName(rite, state.themeTone)}${if (isWeak) " (Weakness)" else ""}",
                                    onClick = {
                                        viewModel.armRite(rite)
                                        audioEngine.triggerRiteArm()
                                    },
                                )
                                .border(
                                    width = if (isWeak) 1.25.dp else 0.75.dp,
                                    color = if (isWeak && !armed) semantics.positive else Color.Transparent,
                                    shape = compactShape,
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = if (armed) MaterialTheme.colorScheme.onPrimary else if (isWeak) semantics.positive else semantics.mutedCaption,
                            )
                            Text(
                                text = RiteCatalog.displayName(rite, state.themeTone),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (armed) FontWeight.Bold else FontWeight.Medium),
                                color = if (armed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }

                // Render mode toggle: Stipple / Matrix / ASCII
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DotArtMode.entries.forEach { mode ->
                        val selected = state.focusPillConfig.dotArtMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .habitatPress(
                                    shape = compactShape,
                                    backgroundColor = if (selected) MaterialTheme.colorScheme.primary else semantics.cardHighest,
                                    onClick = { viewModel.setDotArtMode(mode) },
                                )
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = mode.shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = HabitatMono,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                // Difficulty Selector + Collapsible Scaling Info
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BossDifficulty.entries.forEach { diff ->
                        val active = state.bossDifficulty == diff
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .habitatPress(
                                    shape = compactShape,
                                    backgroundColor = if (active) MaterialTheme.colorScheme.primaryContainer else semantics.cardHighest,
                                    onClick = { viewModel.setBossDifficulty(diff) },
                                )
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = diff.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .habitatPress(
                                shape = compactShape,
                                backgroundColor = if (showScalingInfo) MaterialTheme.colorScheme.primaryContainer else semantics.cardHighest,
                                onClick = { showScalingInfo = !showScalingInfo },
                            )
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = "Scaling formula info",
                            modifier = Modifier.size(16.dp),
                            tint = if (showScalingInfo) MaterialTheme.colorScheme.onPrimaryContainer else semantics.mutedCaption,
                        )
                    }
                }

                AnimatedVisibility(visible = showScalingInfo) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(compactShape)
                            .background(semantics.canvas.copy(alpha = 0.72f))
                            .padding(10.dp),
                    ) {
                        Text(
                            text = boss.scalingFormulaText.ifBlank {
                                "Offline deterministic generator · Level ${state.level} · +${boss.relicPointsDrop} Skill Pt drop"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontFeatureSettings = "tnum",
                            ),
                            color = semantics.mutedCaption,
                        )
                    }
                }
            }
        }

        // 4 Dynamic Breakable Seals / Milestones
        HabitatCard(elevated = false) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = copy.sealsLabel.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                    color = semantics.mutedCaption,
                )
                Text(
                    text = "$brokenCount / ${state.bossSeals.size} broken",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            state.bossSeals.forEach { seal ->
                val canCrack = !seal.broken && state.todayFocusMinutes >= seal.requiredMinutes
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (seal.broken) Icons.Rounded.CheckCircle else Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = when {
                            seal.broken -> semantics.positive
                            canCrack -> MaterialTheme.colorScheme.primary
                            else -> semantics.mutedCaption
                        },
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = copy.sealLabel(seal),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${seal.requirementSummary} · -${seal.damageOnBreak} HP · +${seal.rewardGold}${copy.currencyUnit}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = semantics.mutedCaption,
                        )
                    }
                    if (!seal.broken) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .habitatPress(
                                    shape = compactShape,
                                    backgroundColor = if (canCrack) MaterialTheme.colorScheme.primary else semantics.cardHighest,
                                    onClick = { viewModel.breakBossSeal(seal.id) },
                                )
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "Crack",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (canCrack) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SlainBossArchiveSection(
    state: HabitatUiState,
    slainEntries: List<BossCatalogEntry>,
    onJumpToActive: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val frameCfg = LocalFrameConfig.current
    val style = LocalHabitatStyle.current
    val chamberShape = frameCfg.shapeFor(isHero = true)

    if (slainEntries.isEmpty()) {
        HabitatCard(elevated = false) {
            HabitatEmptyState(
                icon = Icons.Rounded.WorkspacePremium,
                title = "No Bosses Slain Yet",
                body = "Defeat your active weekly boss by completing focus sessions and cracking seals. Slain trophies archive here automatically.",
                actionLabel = "View Active Boss",
                onAction = onJumpToActive,
            )
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { slainEntries.size })
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val entry = slainEntries.getOrNull(page) ?: return@HorizontalPager
            HabitatCard(elevated = true, contentPadding = PaddingValues(0.dp)) {
                CenteredBossArtworkStage(
                    entry = entry,
                    state = state,
                    progress = 0f,
                    brokenSeals = 4,
                    bossPhase = BossPhase.SLAIN,
                    parallaxOffsetProvider = null,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "#${entry.index + 1} · ${entry.archetypeTag}".uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                            color = semantics.mutedCaption,
                            modifier = Modifier.weight(1f),
                        )
                        StatusBadge(
                            label = "SLAIN",
                            containerColor = semantics.positiveContainer,
                            contentColor = semantics.onPositiveContainer,
                        )
                    }
                    Text(
                        text = if (style.engravedSerifEnabled) copy.bossTitle(entry).uppercase() else copy.bossTitle(entry),
                        style = scaledEngravedDisplay(),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = copy.bossSubtitle(entry),
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (slainEntries.size > 1) {
            PagerFooterControls(
                currentIndex = pagerState.currentPage,
                totalCount = slainEntries.size,
                onPrev = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) } },
                onNext = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(slainEntries.lastIndex)) } },
            )
        }
    }
}

@Composable
private fun UpcomingBossPagerSection(
    state: HabitatUiState,
    upcomingEntries: List<BossCatalogEntry>,
    onSelectAsPreview: (Int) -> Unit,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val style = LocalHabitatStyle.current
    val frameCfg = LocalFrameConfig.current
    val compactShape = frameCfg.shapeFor(isCompact = true)
    if (upcomingEntries.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { upcomingEntries.size })
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("boss_upcoming_pager"),
        ) { page ->
            val entry = upcomingEntries.getOrNull(page) ?: return@HorizontalPager
            val defeated = entry.id in state.defeatedBossIds
            HabitatCard(elevated = true, contentPadding = PaddingValues(0.dp)) {
                CenteredBossArtworkStage(
                    entry = entry,
                    state = state,
                    progress = if (defeated) 0.2f else 0.92f,
                    brokenSeals = if (defeated) 4 else 0,
                    bossPhase = if (defeated) BossPhase.SLAIN else BossPhase.DORMANT,
                    parallaxOffsetProvider = null,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "#${entry.index + 1} · ${entry.archetypeTag} · ×${entry.archetypeHpMult}".uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontFeatureSettings = "tnum",
                            ),
                            color = semantics.mutedCaption,
                            modifier = Modifier.weight(1f),
                        )
                        StatusBadge(
                            label = if (defeated) "Slain Before" else "Upcoming",
                            containerColor = if (defeated) semantics.positiveContainer else semantics.cardHighest,
                            contentColor = if (defeated) semantics.onPositiveContainer else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = if (style.engravedSerifEnabled) copy.bossTitle(entry).uppercase() else copy.bossTitle(entry),
                        style = scaledEngravedDisplay(),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = copy.bossSubtitle(entry),
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    HabitatPillButton(
                        onClick = { onSelectAsPreview(entry.index) },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        minHeight = HabitatTokens.minTouchTarget,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Load in Active Encounter")
                    }
                }
            }
        }

        // Clean < Prev  dots  Next > footer below stage
        PagerFooterControls(
            currentIndex = pagerState.currentPage,
            totalCount = upcomingEntries.size,
            onPrev = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) } },
            onNext = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(upcomingEntries.lastIndex)) } },
        )

        // Compact quick-jump chip strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            upcomingEntries.forEachIndexed { idx, item ->
                val selected = idx == pagerState.currentPage
                val thumbResId = rememberOptionalArtworkResId(item.slot.assetKey)
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(compactShape)
                        .background(if (selected) MaterialTheme.colorScheme.primaryContainer else semantics.cardSolid)
                        .border(
                            if (selected) 1.25.dp else 0.75.dp,
                            if (selected) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                            compactShape,
                        )
                        .clickable { scope.launch { pagerState.animateScrollToPage(idx) } }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (thumbResId != null) {
                        Image(
                            painter = painterResource(id = thumbResId),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.Center,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp)),
                        )
                    }
                    Text(
                        text = "#${item.index + 1}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HabitatMono,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun PagerFooterControls(
    currentIndex: Int,
    totalCount: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val compactShape = LocalFrameConfig.current.shapeFor(isCompact = true)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(compactShape)
                .background(semantics.cardHighest)
                .clickable(enabled = currentIndex > 0, onClick = onPrev)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.ChevronLeft,
                contentDescription = "Previous boss",
                tint = if (currentIndex > 0) MaterialTheme.colorScheme.onSurface else semantics.mutedCaption.copy(alpha = 0.45f),
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Prev",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (currentIndex > 0) MaterialTheme.colorScheme.onSurface else semantics.mutedCaption.copy(alpha = 0.45f),
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "${currentIndex + 1} / $totalCount",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = HabitatMono,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val dotCount = totalCount.coerceAtMost(7)
                val activeDot = if (totalCount <= 7) currentIndex else ((currentIndex.toFloat() / (totalCount - 1).coerceAtLeast(1)) * 6).toInt().coerceIn(0, 6)
                repeat(dotCount) { i ->
                    Box(
                        modifier = Modifier
                            .size(width = if (i == activeDot) 14.dp else 5.dp, height = 5.dp)
                            .clip(CircleShape)
                            .background(if (i == activeDot) MaterialTheme.colorScheme.primary else semantics.subtleBorder),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(compactShape)
                .background(semantics.cardHighest)
                .clickable(enabled = currentIndex < totalCount - 1, onClick = onNext)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Next",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (currentIndex < totalCount - 1) MaterialTheme.colorScheme.onSurface else semantics.mutedCaption.copy(alpha = 0.45f),
            )
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = "Next boss",
                tint = if (currentIndex < totalCount - 1) MaterialTheme.colorScheme.onSurface else semantics.mutedCaption.copy(alpha = 0.45f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

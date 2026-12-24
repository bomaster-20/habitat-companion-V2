package com.habitat.companion.feature.rpg

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.copy
import com.habitat.companion.ui.components.DotMatrixAnchorRegistry
import com.habitat.companion.ui.components.HabitatTokens
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.StatusBadge
import com.habitat.companion.ui.components.dotMatrixAnchorPx
import com.habitat.companion.ui.components.sheetShape
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.BossCatalogEntry
import com.habitat.companion.ui.state.BossDifficulty
import com.habitat.companion.ui.state.BossFamily
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel

/** Filter tabs partitioning weekly bosses (preserved for existing navigation & walkthroughs). */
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
    onOpenAspectBranch: (String) -> Unit = {},
) {
    val density = LocalDensity.current
    val cornerPx = with(density) { 20.dp.toPx() }
    val bossListState = rememberLazyListState()

    val currentIsoWeekIndex = remember { BossCatalog.currentIsoWeekIndex("Africa/Cairo") }
    val isOvertime = remember { BossCatalog.isIsoWeek53Overtime("Africa/Cairo") }
    val effectiveCurrentWeekIndex = if (isOvertime) BossShowcaseState.TOTAL_WEEKS - 1 else currentIsoWeekIndex
    var hasUserSteppedSlot by rememberSaveable { mutableStateOf(false) }
    var showcaseMode by rememberSaveable { mutableStateOf(BossShowcaseMode.WINDOW) }
    var priorShowcaseMode by rememberSaveable { mutableStateOf(BossShowcaseMode.WINDOW) }
    var showcaseEntryIndex by rememberSaveable { mutableIntStateOf(effectiveCurrentWeekIndex) }
    var codexFilter by rememberSaveable {
        mutableStateOf(
            when (selectedCategory) {
                BossCategoryTab.SLAIN -> BossCodexFilter.DEFEATED
                BossCategoryTab.UPCOMING -> BossCodexFilter.UPCOMING
                else -> BossCodexFilter.ALL
            },
        )
    }
    var selectedQuarter by rememberSaveable { mutableStateOf<Int?>(null) }

    // Align bossSlotIndex with the live ISO week once on initial load so Week 1 never appears on Week 52.
    LaunchedEffect(effectiveCurrentWeekIndex) {
        if (!hasUserSteppedSlot && state.bossSlotIndex != effectiveCurrentWeekIndex) {
            viewModel.selectBoss(effectiveCurrentWeekIndex)
        }
    }

    LaunchedEffect(selectedCategory) {
        if (selectedCategory != null) {
            codexFilter = when (selectedCategory) {
                BossCategoryTab.ACTIVE -> {
                    hasUserSteppedSlot = false
                    viewModel.selectBoss(effectiveCurrentWeekIndex)
                    BossCodexFilter.CURRENT
                }
                BossCategoryTab.SLAIN -> BossCodexFilter.DEFEATED
                BossCategoryTab.UPCOMING -> BossCodexFilter.UPCOMING
            }
        }
    }

    val weekHeader = remember(effectiveCurrentWeekIndex, isOvertime, state.bossSlotIndex) {
        BossShowcaseState.resolveBossWeekHeader(
            currentIsoWeekIndex = effectiveCurrentWeekIndex,
            isOvertime = isOvertime,
            selectedSlotIndex = state.bossSlotIndex,
        )
    }
    val activeEntry = weekHeader.displayedEntry
    val activeDefeated = activeEntry.id in state.defeatedBossIds
    val legacyDefeatIds = remember(state.defeatedBossIds) {
        LegacyBossArchive.filterLegacyDefeats(state.defeatedBossIds)
    }
    val filteredCodex = remember(codexFilter, selectedQuarter, currentIsoWeekIndex, state.defeatedBossIds) {
        BossShowcaseState.filterCodex(
            entries = BossCatalog.entries,
            filter = codexFilter,
            quarter = selectedQuarter,
            currentWeekIndex = currentIsoWeekIndex,
            defeatedBossIds = state.defeatedBossIds,
        )
    }

    val openHalf: (Int) -> Unit = { idx ->
        priorShowcaseMode = BossShowcaseMode.WINDOW
        showcaseEntryIndex = idx
        showcaseMode = BossShowcaseMode.HALF_SCREEN
    }
    val openFull: (Int) -> Unit = { idx ->
        priorShowcaseMode = if (showcaseMode == BossShowcaseMode.HALF_SCREEN) BossShowcaseMode.HALF_SCREEN else BossShowcaseMode.WINDOW
        showcaseEntryIndex = idx
        showcaseMode = BossShowcaseMode.FULL_SCREEN
    }

    // Lifecycle-safe ambient drone audio
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val audioEngine = remember(context) { BossAudioEngine(context) }
    val audioActive = state.bossAudioEnabled && !state.bossAudioMuted
    val phase = state.currentBossPhase
    LaunchedEffect(audioActive, activeEntry.audioProfile, state.bossAudioGain, phase) {
        audioEngine.setProfile(activeEntry.audioProfile)
        audioEngine.setGain(state.bossAudioGain)
        audioEngine.setEnraged(phase == BossPhase.ENRAGED)
        if (audioActive) {
            audioEngine.start(activeEntry.audioProfile, state.bossAudioGain, phase == BossPhase.ENRAGED)
        } else {
            audioEngine.stopAndRelease()
        }
    }
    DisposableEffect(lifecycleOwner, audioEngine) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                audioEngine.stopAndRelease()
            } else if (event == Lifecycle.Event.ON_RESUME && audioActive) {
                audioEngine.start(activeEntry.audioProfile, state.bossAudioGain, phase == BossPhase.ENRAGED)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            audioEngine.stopAndRelease()
        }
    }

    Box(
        modifier = modifier.fillMaxSize().testTag("boss_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            state = bossListState,
            modifier = Modifier.fillMaxSize().widthIn(max = 860.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = bottomPadding.calculateBottomPadding() + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "active_header", contentType = "header") {
                val semantics = HabitatTheme.colors
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "THE YEAR OF FOUR MONUMENTS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                letterSpacing = 0.9.sp,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = weekHeader.headerLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantics.mutedCaption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (state.bossAudioEnabled) {
                            IconButton(
                                onClick = { viewModel.toggleBossAudioMuted() },
                                modifier = Modifier.testTag("boss_audio_mute_button"),
                            ) {
                                Icon(
                                    imageVector = if (state.bossAudioMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = if (state.bossAudioMuted) "Unmute boss audio" else "Mute boss audio",
                                )
                            }
                        }
                        if (!weekHeader.isCurrentWeekSelected) {
                            OutlinedButton(
                                onClick = {
                                    hasUserSteppedSlot = false
                                    viewModel.selectBoss(weekHeader.effectiveCurrentIndex)
                                },
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(HabitatTokens.pillCorner),
                            ) {
                                Text("This Week", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Mode 1: WINDOW inline engraving showcase card
            item(key = "active_boss_card_${activeEntry.id}", contentType = "hero_boss_card") {
                BossWindowCard(
                    entry = activeEntry,
                    state = state,
                    isCurrentWeek = weekHeader.isCurrentWeekSelected,
                    isDefeated = activeDefeated,
                    lockedSilhouette = BossShowcaseState.isUpcomingLocked(activeEntry, weekHeader.effectiveCurrentIndex, state.defeatedBossIds),
                    onExpandHalf = { openHalf(activeEntry.index) },
                    onExpandFull = { openFull(activeEntry.index) },
                    onStepBoss = { delta ->
                        hasUserSteppedSlot = true
                        viewModel.selectBoss(BossShowcaseState.stepWeekIndex(activeEntry.index, delta))
                    },
                    onOpenAspectBranch = onOpenAspectBranch,
                    onPrimaryAction = if (weekHeader.isCurrentWeekSelected && activeDefeated && !state.weeklyBoss.chestClaimed) {
                        { viewModel.claimBossChest() }
                    } else {
                        null
                    },
                    primaryActionLabel = if (weekHeader.isCurrentWeekSelected && activeDefeated && !state.weeklyBoss.chestClaimed) "Claim Chest" else null,
                    modifier = Modifier.dotMatrixAnchorPx(HabitatTabId.BOSS, anchorRegistry, cornerPx),
                )
            }

            // Difficulty selector & active Boss Seals
            item(key = "boss_controls", contentType = "boss_controls") {
                BossDifficultyAndSealsCard(
                    state = state,
                    onSelectDifficulty = { viewModel.setBossDifficulty(it) },
                    onBreakSeal = { viewModel.breakBossSeal(it) },
                )
            }

            // 52-Week Codex header + filters
            item(key = "codex_filters", contentType = "codex_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "52-Week Codex",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${filteredCodex.size} plates",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontFeatureSettings = "tnum",
                            ),
                            color = HabitatTheme.colors.mutedCaption,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BossCodexFilter.entries.forEach { f ->
                            FilterChip(
                                selected = codexFilter == f,
                                onClick = {
                                    codexFilter = f
                                    if (onSelectCategory != null) {
                                        when (f) {
                                            BossCodexFilter.DEFEATED -> onSelectCategory(BossCategoryTab.SLAIN)
                                            BossCodexFilter.UPCOMING -> onSelectCategory(BossCategoryTab.UPCOMING)
                                            else -> onSelectCategory(BossCategoryTab.ACTIVE)
                                        }
                                    }
                                },
                                label = { Text(f.label, maxLines = 1) },
                                modifier = Modifier.height(48.dp).testTag("boss_codex_filter_${f.name.lowercase()}"),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = selectedQuarter == null,
                            onClick = { selectedQuarter = null },
                            label = { Text("All Acts", maxLines = 1) },
                            modifier = Modifier.height(48.dp).testTag("boss_quarter_all"),
                        )
                        BossFamily.entries.forEach { fam ->
                            FilterChip(
                                selected = selectedQuarter == fam.quarter,
                                onClick = { selectedQuarter = if (selectedQuarter == fam.quarter) null else fam.quarter },
                                label = { Text("Q${fam.quarter} · ${fam.actCode}", maxLines = 1) },
                                modifier = Modifier.height(48.dp).testTag("boss_quarter_${fam.quarter}"),
                            )
                        }
                    }
                }
            }

            if (filteredCodex.isEmpty()) {
                item(key = "codex_empty", contentType = "empty") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = HabitatTheme.colors.cardSolid,
                        border = BorderStroke(0.75.dp, HabitatTheme.colors.subtleBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "No engraved plates match this filter yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = HabitatTheme.colors.mutedCaption,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                }
            } else {
                items(
                    items = filteredCodex,
                    key = { it.id },
                    contentType = { "codex_plate_row" },
                ) { entry ->
                    val isDefeated = entry.id in state.defeatedBossIds
                    val isCurrent = entry.index == currentIsoWeekIndex
                    val locked = BossShowcaseState.isUpcomingLocked(entry, currentIsoWeekIndex, state.defeatedBossIds)
                    BossCodexRow(
                        entry = entry,
                        state = state,
                        isCurrentWeek = isCurrent,
                        isDefeated = isDefeated,
                        lockedSilhouette = locked,
                        onOpenHalf = { openHalf(entry.index) },
                        onOpenFull = { openFull(entry.index) },
                        onPreviewActive = {
                            hasUserSteppedSlot = true
                            viewModel.selectBoss(entry.index)
                        },
                    )
                }
            }

            // Read-only legacy archive footer only if user carries pre-Phase-5B defeats
            if (legacyDefeatIds.isNotEmpty()) {
                item(key = "legacy_archive_card", contentType = "legacy_archive") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = HabitatTheme.colors.cardSolid,
                        border = BorderStroke(0.75.dp, HabitatTheme.colors.subtleBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Pre-5B Archival Records (${legacyDefeatIds.size})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = legacyDefeatIds.joinToString(" · ") { it.displayTitle },
                                style = MaterialTheme.typography.bodySmall,
                                color = HabitatTheme.colors.mutedCaption,
                            )
                        }
                    }
                }
            }
        }
    }

    // Mode 2: HALF_SCREEN sheet (COMPACT) / split pane (EXPANDED)
    if (showcaseMode == BossShowcaseMode.HALF_SCREEN) {
        val entry = BossCatalog.byIndex(showcaseEntryIndex)
        BossHalfScreenShowcase(
            entry = entry,
            state = state,
            isCurrentWeek = entry.index == currentIsoWeekIndex,
            isDefeated = entry.id in state.defeatedBossIds,
            lockedSilhouette = BossShowcaseState.isUpcomingLocked(entry, currentIsoWeekIndex, state.defeatedBossIds),
            onCollapse = { showcaseMode = BossShowcaseState.collapseTarget(showcaseMode, priorShowcaseMode) },
            onOpenFullScreen = {
                priorShowcaseMode = BossShowcaseMode.HALF_SCREEN
                showcaseMode = BossShowcaseMode.FULL_SCREEN
            },
            onOpenAspectBranch = onOpenAspectBranch,
        )
    }

    // Mode 3: FULL_SCREEN zoomable edge-to-edge engraving gallery
    if (showcaseMode == BossShowcaseMode.FULL_SCREEN) {
        BossFullScreenShowcase(
            entryIndex = showcaseEntryIndex,
            currentWeekIndex = currentIsoWeekIndex,
            state = state,
            onStepIndex = { delta ->
                showcaseEntryIndex = BossShowcaseState.stepWeekIndex(showcaseEntryIndex, delta)
            },
            onSwitchToHalf = { showcaseMode = BossShowcaseMode.HALF_SCREEN },
            onClose = { showcaseMode = BossShowcaseState.collapseTarget(showcaseMode, priorShowcaseMode) },
            onOpenAspectBranch = onOpenAspectBranch,
        )
    }
}

@Composable
private fun BossDifficultyAndSealsCard(
    state: HabitatUiState,
    onSelectDifficulty: (BossDifficulty) -> Unit,
    onBreakSeal: (String) -> Unit,
) {
    val semantics = HabitatTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                BossDifficulty.entries.forEach { diff ->
                    FilterChip(
                        selected = state.bossDifficulty == diff,
                        onClick = { onSelectDifficulty(diff) },
                        label = { Text(diff.label, maxLines = 1) },
                        modifier = Modifier.height(48.dp),
                    )
                }
            }
            if (state.bossSeals.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.bossSeals.forEach { seal ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (seal.broken) semantics.positive.copy(alpha = 0.12f) else semantics.cardSolid,
                            border = BorderStroke(
                                0.75.dp,
                                if (seal.broken) semantics.positive.copy(alpha = 0.45f) else semantics.subtleBorder,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = if (seal.broken) Icons.Rounded.CheckCircle else Icons.Rounded.WorkspacePremium,
                                    contentDescription = null,
                                    tint = if (seal.broken) semantics.positive else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = seal.standardLabel,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = seal.requirementSummary,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantics.mutedCaption,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (!seal.broken) {
                                    OutlinedButton(
                                        onClick = { onBreakSeal(seal.id) },
                                        modifier = Modifier.height(48.dp),
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Text("-${seal.damageOnBreak}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono))
                                    }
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
private fun BossCodexRow(
    entry: BossCatalogEntry,
    state: HabitatUiState,
    isCurrentWeek: Boolean,
    isDefeated: Boolean,
    lockedSilhouette: Boolean,
    onOpenHalf: () -> Unit,
    onOpenFull: () -> Unit,
    onPreviewActive: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val isDark = HabitatTheme.feel.isDark
    val accent = bossEntryAccent(entry, isDark)
    val plateBg = if (isDark) Color(0xFF050608) else Color(0xFFF4F0E8)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = semantics.cardElevated,
        border = BorderStroke(
            width = if (isCurrentWeek || entry.isYearFinale || entry.isQuarterFinale) 1.15.dp else 0.75.dp,
            color = if (isCurrentWeek) accent else if (entry.isYearFinale || entry.isQuarterFinale) accent.copy(alpha = 0.55f) else semantics.subtleBorder,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenHalf)
            .testTag("boss_codex_row_${entry.id}"),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(plateBg),
            ) {
                BossRigRenderer(
                    slot = entry.slot,
                    isDark = isDark,
                    accentColor = accent,
                    backgroundColor = plateBg,
                    reduceMotion = state.effectiveReduceMotion,
                    artAnimationsEnabled = false,
                    lockedSilhouette = lockedSilhouette,
                    modifier = Modifier.fillMaxSize(),
                )
                if (lockedSilhouette) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Upcoming boss",
                        tint = if (isDark) Color(0xFFECE6D8).copy(alpha = 0.6f) else Color(0xFF1A1B1E).copy(alpha = 0.5f),
                        modifier = Modifier.size(16.dp).align(Alignment.Center),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "W${entry.weekNumber} · ${BossCatalog.toRomanNumeral(entry.weekNumber)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                        color = accent,
                    )
                    if (entry.isYearFinale || entry.isQuarterFinale) {
                        StatusBadge(
                            label = if (entry.isYearFinale) "YEAR FINALE" else "Q${entry.family.quarter} FINALE",
                            containerColor = accent.copy(alpha = 0.16f),
                            contentColor = accent,
                        )
                    } else if (isCurrentWeek) {
                        StatusBadge(
                            label = "CURRENT",
                            containerColor = accent.copy(alpha = 0.16f),
                            contentColor = accent,
                        )
                    } else if (isDefeated) {
                        StatusBadge(
                            label = "SLAIN",
                            containerColor = semantics.positive.copy(alpha = 0.16f),
                            contentColor = semantics.positive,
                        )
                    }
                }
                Text(
                    text = entry.standardTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${entry.family.actCode} · ${entry.archetype.label} · Weak: ${entry.aspectWeakness}",
                    style = MaterialTheme.typography.labelSmall,
                    color = semantics.mutedCaption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                if (!lockedSilhouette && !isCurrentWeek) {
                    IconButton(
                        onClick = onPreviewActive,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WorkspacePremium,
                            contentDescription = "Set active preview",
                            tint = accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onOpenFull,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = "Open full screen",
                        tint = semantics.mutedCaption,
                        modifier = Modifier.size(18.dp),
                    )
                }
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
    onOpenAspectBranch: (String) -> Unit = {},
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
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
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
            BossEncounterBody(
                state = state,
                viewModel = viewModel,
                selectedCategory = selectedCategory,
                onSelectCategory = onSelectCategory,
                onOpenAspectBranch = onOpenAspectBranch,
            )
        }
    }
}

@Composable
fun BossEncounterBody(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    chamberModifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") parallaxOffsetProvider: (() -> Float)? = null,
    selectedCategory: BossCategoryTab? = null,
    onSelectCategory: ((BossCategoryTab) -> Unit)? = null,
    onOpenAspectBranch: (String) -> Unit = {},
) {
    val currentIsoWeekIndex = remember { BossCatalog.currentIsoWeekIndex("Africa/Cairo") }
    val isOvertime = remember { BossCatalog.isIsoWeek53Overtime("Africa/Cairo") }
    val weekHeader = remember(currentIsoWeekIndex, isOvertime, state.bossSlotIndex) {
        BossShowcaseState.resolveBossWeekHeader(
            currentIsoWeekIndex = currentIsoWeekIndex,
            isOvertime = isOvertime,
            selectedSlotIndex = state.bossSlotIndex,
        )
    }
    var showcaseMode by rememberSaveable { mutableStateOf(BossShowcaseMode.WINDOW) }
    var priorShowcaseMode by rememberSaveable { mutableStateOf(BossShowcaseMode.WINDOW) }
    var showcaseEntryIndex by rememberSaveable { mutableIntStateOf(weekHeader.displayedIndex) }
    val activeEntry = weekHeader.displayedEntry

    Column(
        modifier = chamberModifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BossWindowCard(
            entry = activeEntry,
            state = state,
            isCurrentWeek = weekHeader.isCurrentWeekSelected,
            isDefeated = activeEntry.id in state.defeatedBossIds,
            lockedSilhouette = BossShowcaseState.isUpcomingLocked(activeEntry, weekHeader.effectiveCurrentIndex, state.defeatedBossIds),
            onExpandHalf = {
                priorShowcaseMode = BossShowcaseMode.WINDOW
                showcaseEntryIndex = activeEntry.index
                showcaseMode = BossShowcaseMode.HALF_SCREEN
            },
            onExpandFull = {
                priorShowcaseMode = BossShowcaseMode.WINDOW
                showcaseEntryIndex = activeEntry.index
                showcaseMode = BossShowcaseMode.FULL_SCREEN
            },
            onStepBoss = { delta ->
                viewModel.selectBoss(BossShowcaseState.stepWeekIndex(activeEntry.index, delta))
            },
            onOpenAspectBranch = onOpenAspectBranch,
            onPrimaryAction = if (weekHeader.isCurrentWeekSelected && activeEntry.id in state.defeatedBossIds && !state.weeklyBoss.chestClaimed) {
                { viewModel.claimBossChest() }
            } else {
                null
            },
            primaryActionLabel = if (weekHeader.isCurrentWeekSelected && activeEntry.id in state.defeatedBossIds && !state.weeklyBoss.chestClaimed) "Claim Chest" else null,
        )
        BossDifficultyAndSealsCard(
            state = state,
            onSelectDifficulty = { viewModel.setBossDifficulty(it) },
            onBreakSeal = { viewModel.breakBossSeal(it) },
        )
        if (selectedCategory != null && onSelectCategory != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BossCategoryTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedCategory == tab,
                        onClick = { onSelectCategory(tab) },
                        label = { Text(tab.label) },
                        modifier = Modifier.height(48.dp),
                    )
                }
            }
        }
    }

    if (showcaseMode == BossShowcaseMode.HALF_SCREEN) {
        val entry = BossCatalog.byIndex(showcaseEntryIndex)
        BossHalfScreenShowcase(
            entry = entry,
            state = state,
            isCurrentWeek = entry.index == currentIsoWeekIndex,
            isDefeated = entry.id in state.defeatedBossIds,
            lockedSilhouette = BossShowcaseState.isUpcomingLocked(entry, currentIsoWeekIndex, state.defeatedBossIds),
            onCollapse = { showcaseMode = BossShowcaseState.collapseTarget(showcaseMode, priorShowcaseMode) },
            onOpenFullScreen = {
                priorShowcaseMode = BossShowcaseMode.HALF_SCREEN
                showcaseMode = BossShowcaseMode.FULL_SCREEN
            },
            onOpenAspectBranch = onOpenAspectBranch,
        )
    }

    if (showcaseMode == BossShowcaseMode.FULL_SCREEN) {
        BossFullScreenShowcase(
            entryIndex = showcaseEntryIndex,
            currentWeekIndex = currentIsoWeekIndex,
            state = state,
            onStepIndex = { delta ->
                showcaseEntryIndex = BossShowcaseState.stepWeekIndex(showcaseEntryIndex, delta)
            },
            onSwitchToHalf = { showcaseMode = BossShowcaseMode.HALF_SCREEN },
            onClose = { showcaseMode = BossShowcaseState.collapseTarget(showcaseMode, priorShowcaseMode) },
            onOpenAspectBranch = onOpenAspectBranch,
        )
    }
}

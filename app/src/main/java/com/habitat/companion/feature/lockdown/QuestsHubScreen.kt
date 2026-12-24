package com.habitat.companion.feature.lockdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import com.habitat.companion.core.theme.LocalChildGestureLock
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.TaskSwipeLeftAction
import com.habitat.companion.core.theme.TaskSwipeRightAction
import com.habitat.companion.core.theme.effectiveTabTransitionStyle
import com.habitat.companion.core.theme.habitatTabTransition
import com.habitat.companion.core.theme.resolveSpatialSpring
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.habitat.companion.ui.components.HabitatProgressBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.feature.anki.AnkiAccessState
import com.habitat.companion.feature.anki.AnkiDeckFilter
import com.habitat.companion.feature.anki.AnkiDeckInfo
import com.habitat.companion.feature.anki.AnkiDeckTreeNode
import com.habitat.companion.feature.anki.AnkiPrefsState
import com.habitat.companion.feature.anki.AnkiVerificationMode
import com.habitat.companion.feature.anki.AnkiVerificationSnapshot
import com.habitat.companion.feature.anki.ankiDeckCountLabel
import com.habitat.companion.feature.anki.buildAnkiDeckTree
import com.habitat.companion.feature.anki.filterAnkiDecks
import com.habitat.companion.feature.proofs.EndOfUnitBlockState
import com.habitat.companion.feature.proofs.EndOfUnitProofMode
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.feature.tasks.TaskProofGate
import com.habitat.companion.feature.tasks.UnifiedTaskItem
import com.habitat.companion.feature.tasks.UnifiedTaskStatus
import com.habitat.companion.core.theme.HabitatTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Sub-tabs organizing daily tasks, upcoming schedule, undated anytime tasks, completed items, and Anki decks. */
enum class QuestsSubTab(val label: String) {
    TODAY("Today"),
    UPCOMING("Upcoming"),
    ANYTIME("Anytime"),
    DONE("Done"),
    ANKI("Anki"),
}

/** Filters [items] for a given [subTab] relative to [todayDate]. */
fun filterQuestsForSubTab(
    items: List<UnifiedTaskItem>,
    subTab: QuestsSubTab,
    todayDate: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): List<UnifiedTaskItem> = when (subTab) {
    QuestsSubTab.TODAY -> items.filter { item ->
        item.status == UnifiedTaskStatus.OPEN && (
            (item.dueMs != null && Instant.ofEpochMilli(item.dueMs).atZone(zoneId).toLocalDate() <= todayDate) ||
                (item.dueMs == null && item.dueLabel.isNotBlank())
            )
    }
    QuestsSubTab.UPCOMING -> items.filter { item ->
        item.status == UnifiedTaskStatus.OPEN &&
            item.dueMs != null &&
            Instant.ofEpochMilli(item.dueMs).atZone(zoneId).toLocalDate() > todayDate
    }
    QuestsSubTab.ANYTIME -> items.filter { item ->
        item.status == UnifiedTaskStatus.OPEN &&
            item.dueMs == null &&
            item.dueLabel.isBlank()
    }
    QuestsSubTab.DONE -> items.filter { it.status == UnifiedTaskStatus.COMPLETED }
    QuestsSubTab.ANKI -> emptyList()
}

/**
 * Tab 2 — Tasks Hub (`Today | Upcoming | Anytime | Done | Anki`).
 * Reuses verified Calendar/Tasks data with payout pills, daily category cap bars,
 * untimed **End-of-Unit Block** mode, Gemini Schedule Import shortcut, Proof Gallery shortcut,
 * and read-only two-stage AnkiDroid verification inside the `Anki` tab.
 */
@Composable
fun QuestsHubScreen(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    selectedSubTab: QuestsSubTab,
    onSelectSubTab: (QuestsSubTab) -> Unit,
    rules: TimeBankRules,
    ankiAccessState: AnkiAccessState,
    ankiDecks: List<AnkiDeckInfo>,
    ankiReviewedToday: Int,
    ankiPrefs: AnkiPrefsState,
    ankiLastSyncedAtMs: Long,
    ankiLastSnapshot: AnkiVerificationSnapshot?,
    ankiError: String?,
    contentBottomPadding: PaddingValues,
    onRequestAnkiPermission: () -> Unit,
    onOpenFullAgenda: () -> Unit,
    modifier: Modifier = Modifier,
    categoryEarnedToday: Map<EarnCategory, Int> = emptyMap(),
    onOpenScheduleImport: () -> Unit = {},
    onOpenProofGallery: () -> Unit = {},
    endOfUnitBlock: EndOfUnitBlockState = EndOfUnitBlockState(),
    onStartEndOfUnitBlock: (String, EarnCategory, EndOfUnitProofMode) -> Unit = { _, _, _ -> },
    onCompleteEndOfUnitBlock: () -> Unit = {},
    onDiscardEndOfUnitBlock: () -> Unit = {},
) {
    val semantics = HabitatTheme.colors
    var todayDate by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            val nowDate = LocalDate.now()
            if (nowDate != todayDate) {
                todayDate = nowDate
            }
        }
    }
    val allItems = state.unifiedTasksSnapshot.items
    val motionTuning = LocalHabitatMotionTuning.current
    val childLock = LocalChildGestureLock.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val subTabs = QuestsSubTab.entries
    val selectedIdx = subTabs.indexOf(selectedSubTab).coerceAtLeast(0)
    val subPagerState = rememberPagerState(initialPage = selectedIdx, pageCount = { subTabs.size })

    LaunchedEffect(selectedIdx) {
        if (subPagerState.currentPage != selectedIdx) {
            if (motionTuning.effectiveReduceMotion) {
                subPagerState.scrollToPage(selectedIdx)
            } else {
                subPagerState.animateScrollToPage(
                    page = selectedIdx,
                    animationSpec = resolveSpatialSpring(
                        snappiness = motionTuning.springSnappiness,
                        speed = motionTuning.tabSwitchSpeed,
                    ),
                )
            }
        }
    }
    LaunchedEffect(subPagerState.settledPage) {
        val settled = subTabs.getOrNull(subPagerState.settledPage)
        if (settled != null && settled != selectedSubTab) {
            onSelectSubTab(settled)
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize().testTag("quests_hub_screen")) {
        val isTwoPane = maxWidth >= 600.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // Horizontally scrollable sub-tabs + quick action bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                QuestsSubTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedSubTab == tab,
                        onClick = { onSelectSubTab(tab) },
                        label = { Text(tab.label, maxLines = 1) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("quests_subtab_${tab.name.lowercase()}"),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenScheduleImport,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("quests_import_schedule_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Text("Import", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenProofGallery,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("quests_open_proof_gallery"),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Proofs", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenFullAgenda,
                    modifier = Modifier.height(48.dp).testTag("quests_open_full_agenda"),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = "Open full Agenda & Add", modifier = Modifier.size(16.dp))
                }
            }

            com.habitat.companion.feature.settings.ContextTipBanner(
                tipId = com.habitat.companion.feature.settings.ContextTipIds.TASKS_WORKFLOW,
                text = "Tap Import to add a schedule, Proofs to inspect AI photo verdicts, or switch to Anki for 4 AM rollover study rewards.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )

            HorizontalPager(
                state = subPagerState,
                userScrollEnabled = motionTuning.swipeSubTabsEnabled && !childLock.isLocked,
                beyondViewportPageCount = 1,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { page ->
                val pageTab = subTabs[page]
                val pageItems = remember(allItems, pageTab, todayDate) {
                    filterQuestsForSubTab(allItems, pageTab, todayDate)
                }
                val effStyle = effectiveTabTransitionStyle(
                    requested = motionTuning.tabTransitionStyle,
                    inAppReduceMotion = motionTuning.reduceMotion,
                    osAnimatorScale = motionTuning.osAnimatorScale,
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .habitatTabTransition(
                            style = effStyle,
                            pageOffsetProvider = {
                                (subPagerState.currentPage - page) + subPagerState.currentPageOffsetFraction
                            },
                            accentColor = MaterialTheme.colorScheme.primary,
                            isRtl = isRtl,
                            parallaxDepth = motionTuning.parallaxDepth,
                            tiltIntensity = motionTuning.tiltIntensity,
                            reduceMotion = motionTuning.effectiveReduceMotion,
                        ),
                ) {
                    if (pageTab == QuestsSubTab.ANKI) {
                        AnkiTabContent(
                            accessState = ankiAccessState,
                            decks = ankiDecks,
                            reviewedToday = ankiReviewedToday,
                            prefs = ankiPrefs,
                            lastSyncedAtMs = ankiLastSyncedAtMs,
                            lastSnapshot = ankiLastSnapshot,
                            errorMessage = ankiError,
                            rules = rules,
                            isTwoPane = isTwoPane,
                            contentBottomPadding = contentBottomPadding,
                            onRequestPermission = onRequestAnkiPermission,
                            onRefresh = { viewModel.refreshAnki() },
                            onToggleDeck = { deckId -> viewModel.ankiRepository?.toggleTrackedDeck(deckId) },
                            onSetTrackedDecks = { ids, tracked -> viewModel.ankiRepository?.setTrackedDecks(ids, tracked) },
                            onToggleCollapsedGroup = { path -> viewModel.ankiRepository?.toggleCollapsedGroup(path) },
                            onSetCollapsedGroups = { paths -> viewModel.ankiRepository?.setCollapsedGroups(paths) },
                            onUpdatePrefs = { transform -> viewModel.ankiRepository?.updatePrefs(transform) },
                            onVerifyAndClaim = { viewModel.verifyAnkiTwoStageAndClaim() },
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 4.dp,
                                bottom = contentBottomPadding.calculateBottomPadding() + 16.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (pageTab == QuestsSubTab.TODAY) {
                                item(key = "category_caps", contentType = "category_caps") {
                                    CategoryCapBarsCard(
                                        categoryEarnedToday = categoryEarnedToday,
                                        rules = rules,
                                    )
                                }
                                item(key = "end_of_unit_block", contentType = "end_of_unit_block") {
                                    EndOfUnitBlockCard(
                                        block = endOfUnitBlock,
                                        onStartBlock = onStartEndOfUnitBlock,
                                        onCompleteWithProof = onCompleteEndOfUnitBlock,
                                        onCancelBlock = onDiscardEndOfUnitBlock,
                                    )
                                }
                            }
                            if (pageItems.isEmpty()) {
                                item(key = "empty_state_${pageTab.name}", contentType = "empty_state") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Text(
                                            text = when (pageTab) {
                                                QuestsSubTab.TODAY -> "Nothing due today"
                                                QuestsSubTab.UPCOMING -> "No upcoming tasks"
                                                QuestsSubTab.ANYTIME -> "No anytime backlog tasks"
                                                else -> "No completed tasks yet"
                                            },
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = "Open Calendar & Tasks or tap Import to load study blocks.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = semantics.mutedCaption,
                                        )
                                        Spacer(Modifier.height(12.dp))
                                        Button(onClick = onOpenFullAgenda, modifier = Modifier.height(48.dp)) {
                                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Open Calendar & Add")
                                        }
                                    }
                                }
                            } else {
                                items(pageItems, key = { it.id }, contentType = { "quest_item" }) { item ->
                                    val rightAction = motionTuning.taskSwipeRightAction
                                    val leftAction = motionTuning.taskSwipeLeftAction
                                    val swipeEnabled = pageTab != QuestsSubTab.DONE &&
                                        (rightAction != TaskSwipeRightAction.OFF || leftAction != TaskSwipeLeftAction.OFF)
                                    val cardContent: @Composable () -> Unit = {
                                        QuestItemCard(
                                            item = item,
                                            rules = rules,
                                            onVerifyPhoto = { viewModel.openCameraProofForTask(item.id) },
                                            onOpenAnki = { onSelectSubTab(QuestsSubTab.ANKI) },
                                            onStartFocus = {
                                                viewModel.selectDuration(item.durationMinutes.coerceIn(5, 180))
                                                viewModel.startFocus()
                                            },
                                        )
                                    }
                                    if (!swipeEnabled) {
                                        cardContent()
                                    } else {
                                        val dismissState = rememberSwipeToDismissBoxState(
                                            confirmValueChange = { value ->
                                                when (value) {
                                                    SwipeToDismissBoxValue.StartToEnd -> when (rightAction) {
                                                        TaskSwipeRightAction.COMPLETE -> { viewModel.completeUnifiedTask(item); false }
                                                        TaskSwipeRightAction.SET_AS_FROG -> { viewModel.setFrogTitle(item.title); false }
                                                        TaskSwipeRightAction.START_FOCUS -> {
                                                            viewModel.selectDuration(item.durationMinutes.coerceIn(5, 180))
                                                            viewModel.startFocus()
                                                            false
                                                        }
                                                        TaskSwipeRightAction.OFF -> false
                                                    }
                                                    SwipeToDismissBoxValue.EndToStart -> when (leftAction) {
                                                        TaskSwipeLeftAction.DEFER_ONE_DAY -> { viewModel.deferUnifiedTaskOneDay(item); false }
                                                        TaskSwipeLeftAction.DELETE_UNDO -> { viewModel.deleteUnifiedTaskWithUndo(item); false }
                                                        TaskSwipeLeftAction.OFF -> false
                                                    }
                                                    SwipeToDismissBoxValue.Settled -> false
                                                }
                                            },
                                        )
                                        SwipeToDismissBox(
                                            state = dismissState,
                                            enableDismissFromStartToEnd = rightAction != TaskSwipeRightAction.OFF,
                                            enableDismissFromEndToStart = leftAction != TaskSwipeLeftAction.OFF,
                                            backgroundContent = {
                                                val dir = dismissState.dismissDirection
                                                val label = when (dir) {
                                                    SwipeToDismissBoxValue.StartToEnd -> rightAction.label
                                                    SwipeToDismissBoxValue.EndToStart -> leftAction.label
                                                    else -> ""
                                                }
                                                val bgColor = when (dir) {
                                                    SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primaryContainer
                                                    SwipeToDismissBoxValue.EndToStart -> if (leftAction == TaskSwipeLeftAction.DELETE_UNDO) {
                                                        MaterialTheme.colorScheme.errorContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.secondaryContainer
                                                    }
                                                    else -> semantics.cardElevated
                                                }
                                                val align = if (dir == SwipeToDismissBoxValue.EndToStart) Alignment.CenterEnd else Alignment.CenterStart
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .background(bgColor)
                                                        .padding(horizontal = 16.dp),
                                                    contentAlignment = align,
                                                ) {
                                                    if (label.isNotBlank()) {
                                                        Text(
                                                            text = label,
                                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        )
                                                    }
                                                }
                                            },
                                            content = { cardContent() },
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
}

@Composable
private fun QuestItemCard(
    item: UnifiedTaskItem,
    rules: TimeBankRules,
    onVerifyPhoto: () -> Unit,
    onOpenAnki: () -> Unit,
    onStartFocus: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val payout = when (item.proofGate) {
        TaskProofGate.ANKI_CHECK -> rules.ankiClearMinutes
        TaskProofGate.CAMERA_AI -> rules.aiProofBonusMinutes
        TaskProofGate.FOCUS_TIMER -> TimeBankEngine.computeFocusEarnMinutes(item.durationMinutes, rules)
        TaskProofGate.NONE -> 0
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.proofGate != TaskProofGate.NONE) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = semantics.cardHighest,
                        ) {
                            Text(
                                text = item.proofGate.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.mutedCaption,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (payout > 0) PayoutPill("+${payout}m")
                    if (item.dueLabel.isNotBlank()) {
                        Text(item.dueLabel, style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption)
                    }
                }
            }
            when (item.proofGate) {
                TaskProofGate.CAMERA_AI -> OutlinedButton(
                    onClick = onVerifyPhoto,
                    modifier = Modifier.height(48.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = "Verify with camera", modifier = Modifier.size(16.dp))
                }
                TaskProofGate.ANKI_CHECK -> OutlinedButton(
                    onClick = onOpenAnki,
                    modifier = Modifier.height(48.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Icon(Icons.Rounded.MenuBook, contentDescription = "Open Anki tab", modifier = Modifier.size(16.dp))
                }
                else -> OutlinedButton(
                    onClick = onStartFocus,
                    modifier = Modifier.height(48.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Icon(Icons.Rounded.Timer, contentDescription = "Start focus block", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun AnkiTabContent(
    accessState: AnkiAccessState,
    decks: List<AnkiDeckInfo>,
    reviewedToday: Int,
    prefs: AnkiPrefsState,
    lastSyncedAtMs: Long,
    lastSnapshot: AnkiVerificationSnapshot?,
    errorMessage: String?,
    rules: TimeBankRules,
    isTwoPane: Boolean,
    contentBottomPadding: PaddingValues,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onToggleDeck: (Long) -> Unit,
    onSetTrackedDecks: (Collection<Long>, Boolean) -> Unit,
    onToggleCollapsedGroup: (String) -> Unit,
    onSetCollapsedGroups: (Set<String>) -> Unit,
    onUpdatePrefs: ((AnkiPrefsState) -> AnkiPrefsState) -> Unit,
    onVerifyAndClaim: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(AnkiDeckFilter.ALL) }

    val trackedDecks = remember(decks, prefs.trackedDeckIds) {
        decks.filter { it.deckId in prefs.trackedDeckIds }
    }
    val trackedDue = remember(trackedDecks) {
        trackedDecks.sumOf { it.dueTotal }
    }
    val trackedCount = remember(decks, prefs.trackedDeckIds) {
        if (decks.isEmpty()) prefs.trackedDeckIds.size else trackedDecks.size
    }
    val filteredDecks = remember(decks, prefs.trackedDeckIds, searchQuery, activeFilter) {
        filterAnkiDecks(decks, prefs.trackedDeckIds, searchQuery, activeFilter)
    }
    val deckTree = remember(filteredDecks, prefs.trackedDeckIds) {
        buildAnkiDeckTree(filteredDecks, prefs.trackedDeckIds)
    }
    val allGroupPaths = remember(deckTree) {
        buildSet {
            fun collect(nodes: List<AnkiDeckTreeNode>) {
                nodes.forEach { n ->
                    if (n.isGroup) {
                        add(n.path)
                        collect(n.children)
                    }
                }
            }
            collect(deckTree)
        }
    }
    val allCollapsed = allGroupPaths.isNotEmpty() && allGroupPaths.all { it in prefs.collapsedGroupPaths }
    val syncLabel = remember(lastSyncedAtMs) {
        if (lastSyncedAtMs <= 0L) "Never synced"
        else "Synced " + DateTimeFormatter.ofPattern("HH:mm").format(
            Instant.ofEpochMilli(lastSyncedAtMs).atZone(ZoneId.systemDefault()),
        )
    }

    val summaryPanel: @Composable () -> Unit = {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = semantics.cardElevated,
            border = BorderStroke(0.75.dp, semantics.subtleBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AnkiDroid Verification",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "${accessState.label} · $syncLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                    OutlinedButton(
                        onClick = onRefresh,
                        modifier = Modifier.height(48.dp).testTag("anki_refresh_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh AnkiDroid", modifier = Modifier.size(16.dp))
                    }
                }

                if (accessState == AnkiAccessState.PERMISSION_REQUIRED) {
                    Button(
                        onClick = onRequestPermission,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("anki_grant_permission_button"),
                    ) {
                        Text("Allow AnkiDroid Deck Read")
                    }
                } else if (accessState == AnkiAccessState.NOT_INSTALLED) {
                    Text(
                        text = "Install AnkiDroid (free, open-source) on this device to verify flashcards automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                    )
                } else if (accessState == AnkiAccessState.READ_ERROR && !errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnkiVerificationMode.entries.forEach { mode ->
                        FilterChip(
                            selected = prefs.mode == mode,
                            onClick = { onUpdatePrefs { it.copy(mode = mode) } },
                            label = { Text(mode.shortLabel) },
                            modifier = Modifier.height(48.dp).testTag("anki_mode_${mode.name.lowercase()}"),
                        )
                    }
                }

                if (trackedCount == 0 && decks.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "0 of ${ankiDeckCountLabel(decks.size)} tracked — select decks below to enable payout.",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                if (prefs.mode == AnkiVerificationMode.DAILY_TARGET) {
                    val ratio = (reviewedToday.toFloat() / prefs.dailyTarget.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    Text(
                        text = "Reviewed today: $reviewedToday / ${prefs.dailyTarget}",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                    HabitatProgressBar(
                        progress = ratio,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(25, 50, 100, 150).forEach { target ->
                            FilterChip(
                                selected = prefs.dailyTarget == target,
                                onClick = { onUpdatePrefs { it.copy(dailyTarget = target) } },
                                label = { Text("$target") },
                                modifier = Modifier.height(48.dp),
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (trackedCount == 0) {
                            "No tracked decks selected"
                        } else {
                            "$trackedDue due across ${ankiDeckCountLabel(trackedCount)} tracked"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                    Text(
                        text = "Reviewed today: $reviewedToday unique notes (rated:1)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = semantics.mutedCaption,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = semantics.cardHighest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "How two-stage payout works",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "1. Hit ${prefs.dailyTarget} reviewed notes → +${prefs.bumMinutesPerDailyTarget}m\n" +
                                "2. Clear all due cards in tracked decks → +${prefs.bumMinutesPerStage2Clear}m bonus",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Read-only check · empty/suspended-only decks excluded. Rollover: Habitat ${rules.rolloverHour}:00, AnkiDroid ${prefs.rolloverHour}:00.",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                }

                Button(
                    onClick = onVerifyAndClaim,
                    enabled = accessState == AnkiAccessState.CONNECTED && trackedCount > 0,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("anki_verify_claim_button"),
                ) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (trackedCount > 0) {
                            "Verify & Claim (+${prefs.bumMinutesPerDailyTarget}m / +${prefs.bumMinutesPerStage2Clear}m)"
                        } else {
                            "Select decks to verify"
                        },
                    )
                }

                if (lastSnapshot != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (lastSnapshot.verified) semantics.positive.copy(alpha = 0.14f) else semantics.cardHighest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (lastSnapshot.verified) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Verified", tint = semantics.positive, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                text = lastSnapshot.reason,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }

    val controlsHeader: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (decks.isEmpty()) {
                        "Deck Explorer"
                    } else {
                        "${trackedCount} of ${ankiDeckCountLabel(decks.size)} tracked"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = semantics.mutedCaption,
                )
                if (allGroupPaths.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            onSetCollapsedGroups(if (allCollapsed) emptySet() else allGroupPaths)
                        },
                        modifier = Modifier.height(48.dp).testTag("anki_expand_collapse_all"),
                    ) {
                        Icon(
                            imageVector = if (allCollapsed) Icons.Rounded.UnfoldMore else Icons.Rounded.UnfoldLess,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (allCollapsed) "Expand all" else "Collapse all")
                    }
                }
            }

            if (decks.isNotEmpty()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search decks…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search decks") },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("anki_deck_search_input"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AnkiDeckFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = { Text(filter.label) },
                            modifier = Modifier.height(48.dp).testTag("anki_filter_${filter.name.lowercase()}"),
                        )
                    }
                }
            }
        }
    }

    val flattenedRows = remember(deckTree, prefs.collapsedGroupPaths, searchQuery) {
        val out = mutableListOf<Pair<AnkiDeckTreeNode, Boolean>>()
        val autoExpand = searchQuery.isNotBlank()
        fun walk(nodes: List<AnkiDeckTreeNode>) {
            nodes.forEach { node ->
                val isCollapsed = !autoExpand && node.isGroup && node.path in prefs.collapsedGroupPaths
                out.add(node to isCollapsed)
                if (node.isGroup && !isCollapsed) {
                    walk(node.children)
                }
            }
        }
        walk(deckTree)
        out
    }

    val treeRow: @Composable (AnkiDeckTreeNode, Boolean) -> Unit = { node, isCollapsed ->
        val indent = (node.depth * 14).dp
        if (node.isGroup) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = semantics.cardHighest,
                border = BorderStroke(
                    0.75.dp,
                    if (node.allTracked) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else semantics.subtleBorder,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = indent)
                    .clickable { onToggleCollapsedGroup(node.path) }
                    .testTag("anki_group_${node.path.replace("::", "_")}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (isCollapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                        contentDescription = if (isCollapsed) "Expand group" else "Collapse group",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = node.segmentLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${node.trackedCount}/${ankiDeckCountLabel(node.totalLeafCount)} tracked · ${node.dueTotal} due",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = semantics.mutedCaption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(
                        onClick = { onSetTrackedDecks(node.memberDeckIds, !node.allTracked) },
                        modifier = Modifier.height(48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Text(
                            text = if (node.allTracked) "Untrack group" else "Track group",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                        )
                    }
                }
            }
        } else {
            val deck = node.leafDeck
            if (deck != null) {
                val checked = deck.deckId in prefs.trackedDeckIds
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = semantics.cardElevated,
                    border = BorderStroke(
                        0.75.dp,
                        if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else semantics.subtleBorder,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = indent)
                        .clickable { onToggleDeck(deck.deckId) }
                        .testTag("anki_deck_${deck.deckId}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { onToggleDeck(deck.deckId) })
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = node.segmentLabel,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "New ${deck.newCount} · Learn ${deck.learnCount} · Rev ${deck.reviewCount}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = semantics.mutedCaption,
                            )
                        }
                        PayoutPill("${deck.dueTotal} due")
                    }
                }
            }
        }
    }

    if (isTwoPane) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = contentBottomPadding.calculateBottomPadding() + 16.dp),
            ) {
                summaryPanel()
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    bottom = contentBottomPadding.calculateBottomPadding() + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "anki_decks_controls", contentType = "section_header") {
                    controlsHeader()
                }
                if (flattenedRows.isEmpty()) {
                    item(key = "anki_decks_empty", contentType = "empty_state") {
                        Text(
                            text = if (decks.isEmpty()) {
                                "No decks loaded yet. Connect AnkiDroid above and tap Refresh."
                            } else {
                                "No decks match this search or filter."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = semantics.mutedCaption,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                } else {
                    items(
                        items = flattenedRows,
                        key = { (node, _) -> if (node.isGroup) "grp_${node.path}" else "deck_${node.leafDeck?.deckId ?: node.path}" },
                        contentType = { (node, _) -> if (node.isGroup) "anki_group" else "anki_deck" },
                    ) { (node, collapsed) ->
                        treeRow(node, collapsed)
                    }
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = contentBottomPadding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "anki_summary_panel", contentType = "anki_summary") { summaryPanel() }
            item(key = "anki_decks_controls", contentType = "section_header") { controlsHeader() }
            if (flattenedRows.isEmpty()) {
                item(key = "anki_decks_empty", contentType = "empty_state") {
                    Text(
                        text = if (decks.isEmpty()) {
                            "No decks loaded yet. Connect AnkiDroid above and tap Refresh."
                        } else {
                            "No decks match this search or filter."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            } else {
                items(
                    items = flattenedRows,
                    key = { (node, _) -> if (node.isGroup) "grp_${node.path}" else "deck_${node.leafDeck?.deckId ?: node.path}" },
                    contentType = { (node, _) -> if (node.isGroup) "anki_group" else "anki_deck" },
                ) { (node, collapsed) ->
                    treeRow(node, collapsed)
                }
            }
        }
    }
}

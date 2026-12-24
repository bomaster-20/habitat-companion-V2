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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.feature.anki.AnkiAccessState
import com.habitat.companion.feature.anki.AnkiDeckInfo
import com.habitat.companion.feature.anki.AnkiPrefsState
import com.habitat.companion.feature.anki.AnkiVerificationMode
import com.habitat.companion.feature.anki.AnkiVerificationSnapshot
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
    val todayDate = remember { LocalDate.now() }
    val allItems = state.unifiedTasksSnapshot.items

    val filteredItems = remember(allItems, selectedSubTab, todayDate) {
        filterQuestsForSubTab(allItems, selectedSubTab, todayDate)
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

            if (selectedSubTab == QuestsSubTab.ANKI) {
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
                    if (selectedSubTab == QuestsSubTab.TODAY) {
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
                    if (filteredItems.isEmpty()) {
                        item(key = "empty_state_${selectedSubTab.name}", contentType = "empty_state") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = when (selectedSubTab) {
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
                        items(filteredItems, key = { it.id }, contentType = { "quest_item" }) { item ->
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
    onUpdatePrefs: ((AnkiPrefsState) -> AnkiPrefsState) -> Unit,
    onVerifyAndClaim: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val trackedDue = remember(decks, prefs.trackedDeckIds) {
        decks.filter { it.deckId in prefs.trackedDeckIds }.sumOf { it.dueTotal }
    }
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

                // Mode switcher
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

                if (prefs.mode == AnkiVerificationMode.DAILY_TARGET) {
                    val ratio = (reviewedToday.toFloat() / prefs.dailyTarget.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    Text(
                        text = "Reviewed Today: $reviewedToday / ${prefs.dailyTarget}",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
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
                        text = "$trackedDue due remaining across ${prefs.trackedDeckIds.size} tracked deck(s)",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                    Text(
                        text = "Reviewed today: $reviewedToday cards",
                        style = MaterialTheme.typography.labelSmall,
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
                            text = "Two-Stage Daily Payout (read-only · empty decks rejected)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "• Stage 1 (Daily Target ${prefs.dailyTarget}): +${prefs.bumMinutesPerDailyTarget}m  (anki_daily_)\n" +
                                "• Stage 2 (0 Due across tracked): +${prefs.bumMinutesPerStage2Clear}m extra  (anki_clear_)",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                        Text(
                            text = "Habitat rolls over at ${rules.rolloverHour}:00 · AnkiDroid rolls over at ${prefs.rolloverHour}:00. Sync AnkiDroid first if reviewed on PC/tablet. reviewedToday uses rated:1 unique notes (not raw revlog presses).",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                }

                Button(
                    onClick = onVerifyAndClaim,
                    enabled = accessState == AnkiAccessState.CONNECTED,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("anki_verify_claim_button"),
                ) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Verify Two-Stage (+${prefs.bumMinutesPerDailyTarget}m / +${prefs.bumMinutesPerStage2Clear}m)")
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

    val deckListContent: @Composable (Modifier) -> Unit = { listMod ->
        LazyColumn(
            modifier = listMod,
            contentPadding = PaddingValues(
                bottom = contentBottomPadding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    text = "Tracked Decks (check decks you must clear)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = semantics.mutedCaption,
                )
            }
            if (decks.isEmpty()) {
                item {
                    Text(
                        text = "No decks loaded yet. Connect AnkiDroid above and tap Refresh.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                    )
                }
            } else {
                items(decks, key = { it.deckId }) { deck ->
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
                            .clickable { onToggleDeck(deck.deckId) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { onToggleDeck(deck.deckId) })
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = deck.name,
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
    }

    if (isTwoPane) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) { summaryPanel() }
            deckListContent(Modifier.weight(1f))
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
            item { summaryPanel() }
            item {
                Text(
                    text = "Tracked Decks",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = semantics.mutedCaption,
                )
            }
            if (decks.isEmpty()) {
                item {
                    Text(
                        text = "No decks loaded yet. Connect AnkiDroid above and tap Refresh.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                    )
                }
            } else {
                items(decks, key = { it.deckId }) { deck ->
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
                            .clickable { onToggleDeck(deck.deckId) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { onToggleDeck(deck.deckId) })
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = deck.name,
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
    }
}

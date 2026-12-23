package com.habitat.companion.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.data.GoogleTasksClient
import com.habitat.companion.ui.components.HabitatCard
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.habitatPress
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.state.AgendaFilterMode
import com.habitat.companion.ui.state.CalendarEventItem
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.TaskFocusPreset
import com.habitat.companion.ui.state.UnifiedTaskItem
import com.habitat.companion.ui.state.UnifiedTaskStatus
import com.habitat.companion.ui.theme.HabitatMono
import com.habitat.companion.ui.theme.HabitatTheme

private tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}

/**
 * Unified Agenda & Tasks picker combining real Google Tasks REST API v1,
 * offline SQLite tasks, and read-only CalendarContract events.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnifiedAgendaTasksCard(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    activeCalendarEvents: List<CalendarEventItem>,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivityOrNull() }
    val semantics = HabitatTheme.colors
    val compactShape = LocalFrameConfig.current.shapeFor(isCompact = true)

    val snapshot = state.unifiedTasksSnapshot
    val google = snapshot.googleState
    var newTaskTitle by remember { mutableStateOf("") }
    var expandedTaskId by remember { mutableStateOf<String?>(null) }

    val authLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { res ->
        val act = activity ?: return@rememberLauncherForActivityResult
        viewModel.handleGoogleAuthResultIntent(act, res.data) { outcome ->
            when (outcome) {
                is GoogleTasksClient.AuthOutcome.Authorized ->
                    viewModel.handleGoogleAuthAuthorized(outcome.accessToken, outcome.accountLabel)
                is GoogleTasksClient.AuthOutcome.NeedsResolution ->
                    viewModel.setGoogleAuthStatus("Authorization requires another prompt. Tap Connect Google.")
                is GoogleTasksClient.AuthOutcome.SetupNeeded ->
                    viewModel.setGoogleAuthStatus(outcome.message, needsSetup = true)
                is GoogleTasksClient.AuthOutcome.Failed ->
                    viewModel.setGoogleAuthStatus(outcome.message)
            }
        }
    }

    val startGoogleConnect: () -> Unit = {
        val act = activity
        if (act == null) {
            viewModel.setGoogleAuthStatus("Unable to open Google authorization from this context.")
        } else {
            viewModel.requestGoogleTasksAuth(act) { outcome ->
                when (outcome) {
                    is GoogleTasksClient.AuthOutcome.Authorized ->
                        viewModel.handleGoogleAuthAuthorized(outcome.accessToken, outcome.accountLabel)
                    is GoogleTasksClient.AuthOutcome.NeedsResolution -> {
                        val req = IntentSenderRequest.Builder(outcome.intentSender).build()
                        runCatching { authLauncher.launch(req) }
                            .onFailure { viewModel.setGoogleAuthStatus("Could not launch Google authorization prompt.") }
                    }
                    is GoogleTasksClient.AuthOutcome.SetupNeeded ->
                        viewModel.setGoogleAuthStatus(outcome.message, needsSetup = true)
                    is GoogleTasksClient.AuthOutcome.Failed ->
                        viewModel.setGoogleAuthStatus(outcome.message)
                }
            }
        }
    }

    val pinnedCalendarIds = remember(snapshot.items) {
        HashSet<String>(snapshot.items.size).apply {
            for (item in snapshot.items) {
                if (item.id.startsWith("calev_") && item.includedInHabitat && item.externalId.isNotBlank()) {
                    add(item.externalId)
                }
            }
        }
    }

    val visibleTasks = remember(snapshot.items, snapshot.filterMode) {
        when (snapshot.filterMode) {
            AgendaFilterMode.ALL, AgendaFilterMode.TASKS -> snapshot.items
            AgendaFilterMode.SELECTED -> snapshot.items.filter { it.includedInHabitat && it.status != UnifiedTaskStatus.SKIPPED }
            AgendaFilterMode.NEEDS_PROOF -> snapshot.items.filter {
                it.proofRequired && !it.isVerified && it.status != UnifiedTaskStatus.COMPLETED && it.status != UnifiedTaskStatus.SKIPPED
            }
            AgendaFilterMode.EVENTS -> emptyList()
        }
    }
    val visibleEvents = remember(activeCalendarEvents, snapshot.filterMode) {
        when (snapshot.filterMode) {
            AgendaFilterMode.ALL, AgendaFilterMode.EVENTS -> activeCalendarEvents
            AgendaFilterMode.SELECTED, AgendaFilterMode.TASKS, AgendaFilterMode.NEEDS_PROOF -> emptyList()
        }
    }

    HabitatCard(contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.TaskAlt,
                    contentDescription = "Agenda and Tasks",
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Agenda & Google Tasks",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (google.connected) {
                            "${google.accountLabel.ifBlank { "Connected" }} · ${snapshot.items.size} task(s)"
                        } else {
                            "Offline SQLite ready · ${snapshot.items.size} task(s)"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                        color = semantics.mutedCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (google.isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    Icon(
                        imageVector = if (google.connected) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                        contentDescription = if (google.connected) "Google Tasks connected" else "Offline mode",
                        tint = if (google.connected) semantics.positive else semantics.mutedCaption,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Google Tasks status + Connect / Sync / Disconnect row
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(compactShape)
                    .background(semantics.cardHighest)
                    .border(
                        0.75.dp,
                        if (google.needsOAuthSetup) semantics.warning.copy(alpha = 0.55f) else semantics.subtleBorder,
                        compactShape,
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = google.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (google.needsOAuthSetup) semantics.warning else semantics.mutedCaption,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!google.connected) {
                        HabitatPillButton(
                            onClick = startGoogleConnect,
                            minHeight = 48.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("google_tasks_connect_button"),
                        ) {
                            Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Connect Google", maxLines = 1, softWrap = false)
                        }
                    } else {
                        HabitatPillButton(
                            onClick = { viewModel.syncGoogleTasksNow() },
                            minHeight = 48.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("google_tasks_sync_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Sync Tasks", maxLines = 1, softWrap = false)
                        }
                        HabitatPillButton(
                            onClick = { viewModel.disconnectGoogleTasks() },
                            containerColor = semantics.card,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            minHeight = 48.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("google_tasks_disconnect_button"),
                        ) {
                            Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Disconnect", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            // Selectable Google Task Lists (persisted)
            if (google.taskLists.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "GOOGLE TASK LISTS TO SYNC",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                        color = semantics.mutedCaption,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        google.taskLists.forEach { list ->
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .habitatPress(
                                        shape = compactShape,
                                        backgroundColor = if (list.selected) MaterialTheme.colorScheme.primary else semantics.cardHighest,
                                        border = BorderStroke(
                                            0.75.dp,
                                            if (list.selected) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                                        ),
                                        onClick = { viewModel.toggleGoogleTaskListSelection(list.id) },
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("google_task_list_chip_${list.id}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = list.title,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (list.selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (list.selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Quick Add Task (syncs to selected Google Task list when connected; always saves offline in SQLite)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = newTaskTitle,
                    onValueChange = { newTaskTitle = it },
                    placeholder = { Text("Add a task or quest…", maxLines = 1) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("unified_add_task_input"),
                )
                HabitatPillButton(
                    onClick = {
                        val trimmed = newTaskTitle.trim()
                        if (trimmed.isNotEmpty()) {
                            viewModel.createUnifiedTask(trimmed, pushToGoogle = google.connected)
                            newTaskTitle = ""
                        }
                    },
                    enabled = newTaskTitle.isNotBlank(),
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("unified_add_task_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add task", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Add", maxLines = 1, softWrap = false)
                }
            }

            // All | Tasks | Events toggle strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AgendaFilterMode.entries.forEach { mode ->
                    val active = snapshot.filterMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .habitatPress(
                                shape = compactShape,
                                backgroundColor = if (active) MaterialTheme.colorScheme.primary else semantics.cardHighest,
                                border = BorderStroke(
                                    0.75.dp,
                                    if (active) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                                ),
                                onClick = { viewModel.setAgendaFilterMode(mode) },
                            )
                            .padding(vertical = 8.dp)
                            .testTag("agenda_filter_${mode.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // Unified Tasks List
            if (visibleTasks.isEmpty() && visibleEvents.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(compactShape)
                        .background(semantics.cardHighest)
                        .border(0.75.dp, semantics.subtleBorder, compactShape)
                        .padding(12.dp),
                ) {
                    Text(
                        text = when (snapshot.filterMode) {
                            AgendaFilterMode.SELECTED -> "No selected tasks yet. Check a task to include it in Habitat."
                            AgendaFilterMode.TASKS -> "No tasks yet. Add one above or connect Google Tasks."
                            AgendaFilterMode.EVENTS -> "No active calendar events match your current filters."
                            AgendaFilterMode.NEEDS_PROOF -> "No tasks are waiting for AI photo proof right now."
                            AgendaFilterMode.ALL -> "No tasks or active calendar events yet. Add a task above or sync Google Tasks."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                    )
                }
            } else {
                visibleTasks.forEach { item ->
                    UnifiedTaskRow(
                        item = item,
                        expanded = expandedTaskId == item.id,
                        onToggleExpanded = {
                            expandedTaskId = if (expandedTaskId == item.id) null else item.id
                        },
                        onToggleIncluded = { included ->
                            viewModel.toggleUnifiedTaskIncluded(item.id, included)
                        },
                        onSelectPreset = { preset, customMin ->
                            viewModel.updateUnifiedTaskPreset(item.id, preset, customMin)
                        },
                        onArm = { viewModel.armUnifiedTask(item) },
                        onComplete = { viewModel.completeUnifiedTask(item) },
                        onSkip = { viewModel.skipUnifiedTask(item) },
                        onProof = { viewModel.openCameraProofForTask(item.id) },
                    )
                }

                visibleEvents.take(10).forEach { ev ->
                    val pinned = ev.id in pinnedCalendarIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(compactShape)
                            .background(semantics.cardHighest)
                            .border(
                                0.75.dp,
                                if (pinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else semantics.subtleBorder,
                                compactShape,
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(compactShape)
                                .clickable { viewModel.pinCalendarEventAsTask(ev) }
                                .padding(6.dp)
                                .testTag("calendar_pin_event_${ev.id}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = if (pinned) "Unpin event from Habitat tasks" else "Pin event to Habitat tasks",
                                tint = if (pinned) MaterialTheme.colorScheme.primary else semantics.mutedCaption,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ev.title,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Event · ${ev.timeLabel} · ${ev.durationMinutes}m · ${ev.role.label}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                                color = semantics.mutedCaption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        HabitatPillButton(
                            onClick = { viewModel.armCalendarEvent(ev) },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            minHeight = 48.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.EventAvailable, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Arm", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnifiedTaskRow(
    item: UnifiedTaskItem,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleIncluded: (Boolean) -> Unit,
    onSelectPreset: (TaskFocusPreset, Int?) -> Unit,
    onArm: () -> Unit,
    onComplete: () -> Unit,
    onSkip: () -> Unit,
    onProof: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val compactShape = LocalFrameConfig.current.shapeFor(isCompact = true)
    val isDone = item.status == UnifiedTaskStatus.COMPLETED
    val isSkipped = item.status == UnifiedTaskStatus.SKIPPED

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(compactShape)
            .background(semantics.cardHighest)
            .border(
                0.75.dp,
                when {
                    item.isVerified -> semantics.positive.copy(alpha = 0.5f)
                    item.includedInHabitat && !isDone && !isSkipped -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    else -> semantics.subtleBorder
                },
                compactShape,
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpanded() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Checkbox(
                checked = item.includedInHabitat,
                onCheckedChange = onToggleIncluded,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("task_include_checkbox_${item.id}"),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = if (isDone || isSkipped) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                    color = if (isDone || isSkipped) semantics.mutedCaption else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildList {
                    add(item.source.label)
                    if (item.listTitle.isNotBlank()) add(item.listTitle)
                    add("${item.durationMinutes}m · ${item.focusPreset.label}")
                    if (item.dueLabel.isNotBlank()) add(item.dueLabel)
                    if (item.isVerified) add("Proof ✓")
                }.joinToString(" · ")
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                    color = if (item.isVerified) semantics.positive else semantics.mutedCaption,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isDone || item.isVerified) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = if (item.isVerified) "Verified with proof" else "Completed",
                    tint = semantics.positive,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // Preset selector + custom duration stepper when expanded
        if (expanded) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(TaskFocusPreset.WARM_UP, TaskFocusPreset.MCQ_SPRINT, TaskFocusPreset.DEEP_BLOCK).forEach { preset ->
                    val active = item.focusPreset == preset
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(compactShape)
                            .background(if (active) MaterialTheme.colorScheme.primary else semantics.card)
                            .border(0.75.dp, if (active) MaterialTheme.colorScheme.primary else semantics.subtleBorder, compactShape)
                            .clickable { onSelectPreset(preset, preset.defaultMinutes) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${preset.label} (${preset.defaultMinutes}m)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    TextButton(
                        onClick = { onSelectPreset(TaskFocusPreset.CUSTOM, (item.durationMinutes - 5).coerceAtLeast(5)) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) { Text("-5m", style = MaterialTheme.typography.labelSmall) }
                    Text(
                        text = "${item.durationMinutes}m",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    TextButton(
                        onClick = { onSelectPreset(TaskFocusPreset.CUSTOM, (item.durationMinutes + 5).coerceAtMost(240)) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) { Text("+5m", style = MaterialTheme.typography.labelSmall) }
                }
            }
        }

        // Compact action strip (>=48dp touch targets)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            HabitatPillButton(
                onClick = onArm,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                minHeight = 48.dp,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.testTag("task_arm_${item.id}"),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(2.dp))
                Text("Start", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
            }
            if (!isDone) {
                HabitatPillButton(
                    onClick = onComplete,
                    containerColor = semantics.positiveContainer,
                    contentColor = semantics.onPositiveContainer,
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("task_complete_${item.id}"),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Complete", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                }
            }
            if (!isDone && !isSkipped) {
                HabitatPillButton(
                    onClick = onSkip,
                    containerColor = semantics.card,
                    contentColor = semantics.mutedCaption,
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("task_skip_${item.id}"),
                ) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Skip", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
            HabitatPillButton(
                onClick = onProof,
                containerColor = semantics.card,
                contentColor = MaterialTheme.colorScheme.onSurface,
                minHeight = 48.dp,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.testTag("task_proof_${item.id}"),
            ) {
                Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(2.dp))
                Text(if (item.isVerified) "Re-verify" else "Proof", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

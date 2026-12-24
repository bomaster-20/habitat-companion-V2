package com.habitat.companion.feature.tasks.agenda

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.habitat.companion.feature.tasks.AgendaEntry
import com.habitat.companion.feature.tasks.CalendarRole
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.feature.tasks.ProofVerificationState
import com.habitat.companion.feature.tasks.TaskItemSource
import com.habitat.companion.feature.tasks.UnifiedTaskItem
import com.habitat.companion.feature.tasks.UnifiedTaskStatus
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

private val MODAL_DATE_FMT = DateTimeFormatter.ofPattern("EEE, MMM d")
private val TIME_24H_FMT = DateTimeFormatter.ofPattern("HH:mm")

/**
 * Simple `+ Add` / Edit Task modal sheet supporting quick date/time chips, duration chips,
 * target list (`Local` or connected Google Task Lists), AI proof toggle, Home Focus pin,
 * and opt-in `Show on Calendar grid`.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AgendaAddEditTaskSheet(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    editingTask: UnifiedTaskItem? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    val tomorrow = remember { today.plusDays(1) }
    val weekend = remember { today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY)) }

    val initialDueDate = remember(editingTask) {
        editingTask?.dueMs?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } ?: today
    }

    var title by remember(editingTask) { mutableStateOf(editingTask?.title.orEmpty()) }
    var notes by remember(editingTask) { mutableStateOf(editingTask?.notes.orEmpty()) }
    var selectedDate by remember(editingTask) { mutableStateOf<LocalDate?>(if (editingTask == null) today else editingTask.dueMs?.let { initialDueDate }) }
    var localTime by remember(editingTask) { mutableStateOf(editingTask?.localTimeOfDay.orEmpty()) }
    var durationMinutes by remember(editingTask) { mutableIntStateOf(editingTask?.durationMinutes ?: 25) }
    var selectedTag by remember(editingTask) {
        mutableStateOf(
            CalendarRole.entries.firstOrNull { it.name == editingTask?.assignedRole } ?: CalendarRole.DEEP_STUDY,
        )
    }
    var proofRequired by remember(editingTask) { mutableStateOf(editingTask?.proofRequired ?: false) }
    var pinToHome by remember(editingTask) { mutableStateOf(editingTask?.includedInHabitat ?: true) }

    val googleLists = state.unifiedTasksSnapshot.googleState.taskLists
    val canPushGoogle = state.unifiedTasksSnapshot.googleState.connected && googleLists.isNotEmpty()
    var saveToListId by remember(editingTask) {
        mutableStateOf(
            editingTask?.takeIf { it.source == TaskItemSource.GOOGLE_TASK }?.listId ?: "",
        )
    }
    val savingToGoogle = saveToListId.isNotBlank() && canPushGoogle
    val writableCalendars = state.calendarSnapshot.writableChannels
    val canWriteCal = viewModel.hasCalendarWritePermission() &&
        state.calendarSnapshot.writeTasksToCalendar &&
        writableCalendars.isNotEmpty()
    var showOnCalendar by remember(editingTask, savingToGoogle) {
        mutableStateOf(
            editingTask?.showOnCalendar ?: (canWriteCal && !savingToGoogle && selectedDate != null),
        )
    }
    var targetCalKey by remember(editingTask) {
        mutableStateOf(
            editingTask?.linkedCalendarKey?.takeIf { it.isNotBlank() }
                ?: state.calendarSnapshot.resolvedDefaultWriteChannel?.stableKey.orEmpty(),
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (editingTask == null) "Add Task" else "Edit Task",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("agenda_add_title_input"),
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            // When chips
            Text("When", style = MaterialTheme.typography.labelMedium, color = HabitatTheme.colors.mutedCaption)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(selected = selectedDate == today, onClick = { selectedDate = today }, label = { Text("Today") })
                FilterChip(selected = selectedDate == tomorrow, onClick = { selectedDate = tomorrow }, label = { Text("Tomorrow") })
                FilterChip(selected = selectedDate == weekend, onClick = { selectedDate = weekend }, label = { Text("This Weekend") })
                FilterChip(
                    selected = selectedDate != null && selectedDate != today && selectedDate != tomorrow && selectedDate != weekend,
                    onClick = {
                        val base = selectedDate ?: today
                        DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                selectedDate = LocalDate.of(y, m + 1, d)
                            },
                            base.year,
                            base.monthValue - 1,
                            base.dayOfMonth,
                        ).show()
                    },
                    label = {
                        Text(selectedDate?.format(MODAL_DATE_FMT) ?: "Pick Date")
                    },
                )
                FilterChip(selected = selectedDate == null, onClick = { selectedDate = null; localTime = "" }, label = { Text("Anytime") })
            }

            if (selectedDate != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = {
                            val base = runCatching { LocalTime.parse(localTime, TIME_24H_FMT) }.getOrDefault(LocalTime.of(14, 0))
                            TimePickerDialog(
                                context,
                                { _, h, min -> localTime = LocalTime.of(h, min).format(TIME_24H_FMT) },
                                base.hour,
                                base.minute,
                                false,
                            ).show()
                        },
                    ) {
                        Text(if (localTime.isBlank()) "Add time" else "Time: $localTime")
                    }
                    if (localTime.isNotBlank()) {
                        TextButton(onClick = { localTime = "" }) { Text("Clear time") }
                    }
                }
            }

            // Duration chips
            Text("Duration", style = MaterialTheme.typography.labelMedium, color = HabitatTheme.colors.mutedCaption)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (mins in listOf(15, 25, 45, 60, 90)) {
                    FilterChip(
                        selected = durationMinutes == mins,
                        onClick = { durationMinutes = mins },
                        label = { Text("${mins}m") },
                    )
                }
            }

            // Save to (create only)
            if (editingTask == null && canPushGoogle) {
                Text("Save to", style = MaterialTheme.typography.labelMedium, color = HabitatTheme.colors.mutedCaption)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = saveToListId.isBlank(),
                        onClick = { saveToListId = "" },
                        label = { Text("Local") },
                    )
                    for (list in googleLists) {
                        FilterChip(
                            selected = saveToListId == list.id,
                            onClick = { saveToListId = list.id },
                            label = { Text(list.title) },
                        )
                    }
                }
            }

            // Tag chips
            Text("Tag", style = MaterialTheme.typography.labelMedium, color = HabitatTheme.colors.mutedCaption)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (tag in listOf(CalendarRole.DEEP_STUDY, CalendarRole.MANDATORY_CLASS, CalendarRole.PERSONAL)) {
                    FilterChip(
                        selected = selectedTag == tag,
                        onClick = { selectedTag = tag },
                        label = { Text(tag.label) },
                    )
                }
            }

            // Toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Require AI Photo Proof before reward", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = proofRequired, onCheckedChange = { proofRequired = it })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Pin to Home Focus queue", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = pinToHome, onCheckedChange = { pinToHome = it })
            }

            if (canWriteCal && selectedDate != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Show on Calendar grid", style = MaterialTheme.typography.bodyMedium)
                            if (savingToGoogle) {
                                Text(
                                    text = "Google Tasks already appear on Google Calendar by date — turn ON to block a specific time slot.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = HabitatTheme.colors.mutedCaption,
                                )
                            }
                        }
                        Switch(checked = showOnCalendar, onCheckedChange = { showOnCalendar = it })
                    }
                    if (showOnCalendar && writableCalendars.size > 1) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (ch in writableCalendars) {
                                FilterChip(
                                    selected = targetCalKey == ch.stableKey,
                                    onClick = { targetCalKey = ch.stableKey },
                                    label = { Text(ch.name) },
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val clean = title.trim()
                    if (clean.isEmpty()) return@Button
                    val targetCal = writableCalendars.firstOrNull { it.stableKey == targetCalKey }
                        ?: state.calendarSnapshot.resolvedDefaultWriteChannel
                    if (editingTask == null) {
                        val listObj = googleLists.firstOrNull { it.id == saveToListId }
                        viewModel.createAgendaTask(
                            title = clean,
                            notes = notes,
                            dueDate = selectedDate,
                            localTimeOfDay = localTime,
                            durationMinutes = durationMinutes,
                            role = selectedTag,
                            proofRequired = proofRequired,
                            includedInHabitat = pinToHome,
                            pushToGoogle = savingToGoogle,
                            targetListId = listObj?.id,
                            targetListTitle = listObj?.title,
                            showOnCalendar = showOnCalendar,
                            targetCalendar = targetCal,
                        )
                    } else {
                        viewModel.updateAgendaTask(
                            existing = editingTask,
                            title = clean,
                            notes = notes,
                            dueDate = selectedDate,
                            localTimeOfDay = localTime,
                            durationMinutes = durationMinutes,
                            role = selectedTag,
                            proofRequired = proofRequired,
                            includedInHabitat = pinToHome,
                            showOnCalendar = showOnCalendar,
                            targetCalendar = targetCal,
                        )
                    }
                    onDismiss()
                },
                enabled = title.trim().isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("agenda_save_task_button"),
            ) {
                Text(if (editingTask == null) "Save Task" else "Update Task")
            }
        }
    }
}

/**
 * Shared Inspector body rendered inside the right pane on Honor Pad 10 (`600dp+`)
 * and inside a bottom sheet on phones.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgendaInspectorContent(
    entry: AgendaEntry,
    viewModel: HabitatViewModel,
    onEditTask: (UnifiedTaskItem) -> Unit,
    onClose: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val semantics = HabitatTheme.colors
    val task = entry.linkedTask
    val event = entry.linkedEvent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (entry.isTask) MaterialTheme.colorScheme.primaryContainer else Color(entry.colorHex.takeIf { it != 0L } ?: 0xFF7FD1AEL).copy(alpha = 0.2f),
                ) {
                    Text(
                        text = if (entry.isTask) entry.subtitle else "Calendar · ${entry.subtitle}",
                        style = HabitatTextTokens.MonoCaption,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (onClose != null) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close details")
                }
            }
        }

        if (entry.timeLabel.isNotBlank() || entry.durationMinutes > 0) {
            Text(
                text = listOfNotNull(
                    entry.timeLabel.takeIf { it.isNotBlank() },
                    "${entry.durationMinutes}m",
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = if (entry.isOverdue) semantics.danger else MaterialTheme.colorScheme.primary,
            )
        }

        val location = event?.location.orEmpty()
        if (location.isNotBlank()) {
            Text(text = "Location: $location", style = MaterialTheme.typography.bodyMedium, color = semantics.mutedCaption)
        }

        val notes = task?.notes.orEmpty().ifBlank { event?.description.orEmpty() }
        if (notes.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (task != null && task.proofRequired) {
            val badgeText = when (task.proofVerificationState) {
                ProofVerificationState.AI_VERIFIED -> "AI Proof Verified"
                ProofVerificationState.REJECTED -> "Rejected: ${task.proofAiReason.ifBlank { "Retake photo" }}"
                ProofVerificationState.PENDING_AI -> "AI Proof Pending"
                else -> "AI Proof Required before +12g"
            }
            Surface(
                color = if (task.isAiVerified) semantics.positiveContainer else semantics.warningContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = if (task.isAiVerified) semantics.onPositiveContainer else semantics.onWarningContainer,
                    modifier = Modifier.padding(10.dp),
                )
            }
        }

        // Type-specific actions
        if (task != null && task.source != com.habitat.companion.feature.tasks.TaskItemSource.CALENDAR_EVENT) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.armUnifiedTask(task); onClose?.invoke() },
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Start Focus")
                }

                if (task.status == UnifiedTaskStatus.OPEN) {
                    val needsProof = task.proofRequired && !task.isAiVerified
                    OutlinedButton(
                        onClick = {
                            if (needsProof) viewModel.openCameraProofForTask(task.id)
                            else viewModel.completeUnifiedTask(task)
                            onClose?.invoke()
                        },
                    ) {
                        Icon(
                            if (needsProof) Icons.Rounded.CameraAlt else Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (needsProof) "Verify Proof" else "Complete")
                    }
                } else {
                    OutlinedButton(onClick = { viewModel.undoTaskCompletionOrSkip(task); onClose?.invoke() }) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Undo")
                    }
                }

                OutlinedButton(onClick = { onEditTask(task) }) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Edit")
                }

                OutlinedButton(onClick = { viewModel.moveTaskToTomorrow(task); onClose?.invoke() }) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tomorrow")
                }

                OutlinedButton(onClick = { viewModel.toggleTaskProofRequired(task) }) {
                    Text(if (task.proofRequired) "AI Proof: ON" else "AI Proof: OFF")
                }

                OutlinedButton(onClick = { viewModel.setFrogTitle(task.title); onClose?.invoke() }) {
                    Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Set as Frog")
                }

                TextButton(
                    onClick = { viewModel.deleteAgendaTask(task); onClose?.invoke() },
                    colors = ButtonDefaults.textButtonColors(contentColor = semantics.danger),
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Delete")
                }
            }
        } else if (event != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { viewModel.armCalendarEvent(event); onClose?.invoke() }) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Start Focus")
                }
                OutlinedButton(onClick = { viewModel.pinCalendarEventAsTask(event); onClose?.invoke() }) {
                    Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (entry.includedInHabitat) "Pinned to Home" else "Pin to Home")
                }
                OutlinedButton(onClick = { viewModel.setFrogTitle(event.title); onClose?.invoke() }) {
                    Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Set as Frog")
                }
                OutlinedButton(onClick = { viewModel.markCalendarEventAttended(event); onClose?.invoke() }) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Mark Attended")
                }
                OutlinedButton(onClick = { viewModel.skipCalendarEventToday(event); onClose?.invoke() }) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Skip Today")
                }
                OutlinedButton(
                    onClick = {
                        val uri = ContentUris.withAppendedId(CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build(), event.startMs.coerceAtLeast(System.currentTimeMillis()))
                        val intent = Intent(Intent.ACTION_VIEW).setData(uri)
                        runCatching { context.startActivity(intent) }.onFailure {
                            viewModel.emitSnackbar("No Calendar app found to open this event.")
                        }
                    },
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open in Calendar")
                }
            }
            Text(
                text = "Pin to Home keeps this calendar event in your Home Focus queue for today (never edits your device calendar).",
                style = MaterialTheme.typography.labelSmall,
                color = semantics.mutedCaption,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

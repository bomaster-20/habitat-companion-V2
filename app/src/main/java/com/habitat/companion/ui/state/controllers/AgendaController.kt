package com.habitat.companion.ui.state.controllers

import com.habitat.companion.core.calendar.CalendarCompletionBehavior
import com.habitat.companion.core.calendar.CalendarContractWriter
import com.habitat.companion.core.calendar.CalendarWriteEngine
import com.habitat.companion.curbox.HabitatDiag
import com.habitat.companion.data.AgendaRepository
import com.habitat.companion.data.GoogleTasksClient
import com.habitat.companion.data.HabitatTasksDatabase
import com.habitat.companion.ui.state.CalendarChannel
import com.habitat.companion.ui.state.CalendarLinkStatus
import com.habitat.companion.ui.state.CalendarRepository
import com.habitat.companion.ui.state.CalendarRole
import com.habitat.companion.ui.state.CalendarSnapshot
import com.habitat.companion.ui.state.NoOpCalendarRepository
import com.habitat.companion.ui.state.PersistedCalendarPrefs
import com.habitat.companion.ui.state.TaskFocusPreset
import com.habitat.companion.ui.state.TaskItemSource
import com.habitat.companion.ui.state.UnifiedTaskItem
import com.habitat.companion.ui.state.UnifiedTaskStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * Coordinates CalendarContract read/write, offline-first Google Tasks REST API v1 sync,
 * and local SQLite persistence without holding Compose UI state.
 */
class AgendaController(
    private val scope: CoroutineScope,
    private val calendarRepository: CalendarRepository = NoOpCalendarRepository,
    private val tasksDatabase: HabitatTasksDatabase? = null,
    private val googleTasksClient: GoogleTasksClient? = null,
    private val agendaRepository: AgendaRepository? = null,
    private val calendarWriterProvider: () -> CalendarContractWriter? = { null },
    private val appPackageName: String = "com.habitat.companion",
    private val localDeviceIdProvider: () -> String = { "" },
) {
    fun hasCalendarReadPermission(): Boolean = calendarRepository.hasReadPermission()

    fun hasCalendarWritePermission(): Boolean = calendarRepository.hasWritePermission()

    suspend fun loadCalendarSnapshot(): CalendarSnapshot = withContext(Dispatchers.IO) {
        try {
            calendarRepository.loadDeviceSnapshot()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            HabitatDiag.log("CAL", "loadDeviceSnapshot failed: ${t.javaClass.simpleName}: ${t.message}")
            CalendarSnapshot(
                status = CalendarLinkStatus.DISCONNECTED,
                statusMessage = "Calendar read failed: ${t.message ?: t.javaClass.simpleName}",
            )
        }
    }

    suspend fun saveCalendarPrefs(prefs: PersistedCalendarPrefs) = withContext(Dispatchers.IO) {
        try {
            calendarRepository.savePrefs(prefs)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            HabitatDiag.log("CAL", "savePrefs failed: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    fun buildPrefsFromSnapshot(
        snap: CalendarSnapshot,
        channels: List<CalendarChannel> = snap.channels,
        hasExplicitSelection: Boolean = snap.channels.isNotEmpty(),
    ): PersistedCalendarPrefs = PersistedCalendarPrefs(
        hasExplicitSelection = hasExplicitSelection,
        selectedCalendarIds = channels.filter { it.enabled }.map { it.id }.toSet(),
        selectedCalendarKeys = channels.filter { it.enabled }.map { it.stableKey }.toSet(),
        channelRoles = channels.associate { it.id to it.role },
        channelRolesByKey = channels.associate { it.stableKey to it.role },
        autoArmUpNext = snap.automation.autoArmUpNext,
        scaleBossWithSchedule = snap.automation.scaleBossWithSchedule,
        suggestFreeGapSprints = snap.automation.suggestFreeGapSprints,
        dayRolloverHour = snap.automation.dayRolloverHour,
        filterWithEventsOnly = snap.filterWithEventsOnly,
        filterHideHolidays = snap.filterHideHolidays,
        filterHideAllDay = snap.filterHideAllDay,
        filterHideDeclined = snap.filterHideDeclined,
        showHiddenCalendars = snap.showHiddenCalendars,
        syncWindowDays = snap.syncWindowDays,
        writeTasksToCalendar = snap.writeTasksToCalendar,
        defaultWriteCalendarKey = snap.defaultWriteCalendarKey,
        completionBehavior = snap.completionBehavior,
    )

    suspend fun loadAllTasks(): List<UnifiedTaskItem> = withContext(Dispatchers.IO) {
        try {
            tasksDatabase?.getAllTasks() ?: emptyList()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            HabitatDiag.log("AGENDA", "getAllTasks failed: ${t.javaClass.simpleName}: ${t.message}")
            emptyList()
        }
    }

    suspend fun loadTaskById(taskId: String): UnifiedTaskItem? = withContext(Dispatchers.IO) {
        try {
            tasksDatabase?.getTaskById(taskId)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            HabitatDiag.log("AGENDA", "getTaskById($taskId) failed: ${t.javaClass.simpleName}: ${t.message}")
            null
        }
    }

    suspend fun upsertTask(item: UnifiedTaskItem): Boolean = withContext(Dispatchers.IO) {
        val db = tasksDatabase ?: return@withContext false
        try {
            db.upsertTask(item)
            true
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            HabitatDiag.log("AGENDA", "upsertTask(${item.id}) failed: ${t.javaClass.simpleName}: ${t.message}")
            false
        }
    }

    suspend fun softDeleteTask(item: UnifiedTaskItem): String? = withContext(Dispatchers.IO) {
        val db = tasksDatabase ?: return@withContext "Database unavailable"
        val now = System.currentTimeMillis()
        // Delete owned linked Calendar event safely (never touches non-Habitat events).
        val linkedId = item.linkedCalendarEventId
        if (linkedId != null && linkedId > 0L && hasCalendarWritePermission()) {
            calendarWriterProvider()?.deleteEventIfOwned(linkedEventId = linkedId, targetEventId = linkedId)
        }
        db.softDeleteTask(
            taskId = item.id,
            lamportClock = item.lamportClock + 1L,
            originDeviceId = localDeviceIdProvider(),
            deletedAtMs = now,
        )
        // Best-effort remote Google Tasks DELETE.
        if (item.source == TaskItemSource.GOOGLE_TASK && item.externalId.isNotBlank()) {
            val gc = googleTasksClient ?: return@withContext null
            val token = gc.getCachedToken()?.takeIf { it.isNotBlank() } ?: return@withContext null
            val res = GoogleTasksClient.executeWithSingleAuthRetry(
                initialToken = token,
                call = { tk -> gc.deleteTask(tk, item.listId, item.externalId) },
                clearAndRefresh = { stale -> gc.clearAndRefreshTokenSilently(stale) },
            )
            if (res is GoogleTasksClient.ApiResult.Error) {
                return@withContext res.message
            }
        }
        null
    }

    suspend fun createLocalOrRemoteTask(
        title: String,
        notes: String,
        dueLabel: String,
        dueMs: Long?,
        dueDate: LocalDate? = null,
        localTimeOfDay: String = "",
        durationMinutes: Int,
        role: CalendarRole,
        proofRequired: Boolean,
        includedInHabitat: Boolean = true,
        pushToGoogle: Boolean,
        targetListId: String?,
        targetListTitle: String?,
        showOnCalendar: Boolean = false,
        targetCalendar: CalendarChannel? = null,
        writeCalendarEnabled: Boolean = false,
    ): Pair<UnifiedTaskItem, String> = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanNotes = notes.trim()
        val clampedDuration = durationMinutes.coerceIn(5, 240)
        val preset = defaultPresetForMinutes(clampedDuration)
        val zone = ZoneId.systemDefault()
        val resolvedDueDate = dueDate ?: dueMs?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
        val resolvedDueMs = resolvedDueDate?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: dueMs
        val resolvedDueLabel = dueLabel.ifBlank { resolvedDueDate?.format(DUE_FMT).orEmpty() }
        val localDeviceId = localDeviceIdProvider()

        val gc = googleTasksClient
        val token = gc?.getCachedToken()
        var createdRemote: UnifiedTaskItem? = null
        var remoteNote = ""
        var syncPending = false
        var pendingOp = ""

        if (pushToGoogle && gc != null && !targetListId.isNullOrBlank()) {
            if (!token.isNullOrBlank()) {
                val res = GoogleTasksClient.executeWithSingleAuthRetry(
                    initialToken = token,
                    call = { tk -> gc.createTask(tk, targetListId, cleanTitle, cleanNotes, resolvedDueDate) },
                    clearAndRefresh = { stale -> gc.clearAndRefreshTokenSilently(stale) },
                )
                when (res) {
                    is GoogleTasksClient.ApiResult.Ok -> {
                        createdRemote = res.data.copy(
                            listTitle = targetListTitle.orEmpty(),
                            dueLabel = resolvedDueLabel,
                            dueMs = resolvedDueMs,
                            localTimeOfDay = localTimeOfDay,
                            durationMinutes = clampedDuration,
                            focusPreset = preset,
                            assignedRole = role.name,
                            proofRequired = proofRequired,
                            includedInHabitat = includedInHabitat,
                            originDeviceId = localDeviceId,
                            showOnCalendar = showOnCalendar,
                        )
                        remoteNote = " (saved to ${targetListTitle ?: "Google Tasks"})"
                    }
                    is GoogleTasksClient.ApiResult.Error -> {
                        HabitatDiag.log("GTASKS", "createTask error: ${res.message}")
                        syncPending = true
                        pendingOp = "CREATE"
                        remoteNote = " (saved offline — will sync later)"
                    }
                }
            } else {
                syncPending = true
                pendingOp = "CREATE"
                remoteNote = " (saved offline — reconnect Google Tasks)"
            }
        }

        var item = createdRemote ?: UnifiedTaskItem(
            id = "local_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}",
            source = if (pushToGoogle && !targetListId.isNullOrBlank()) TaskItemSource.GOOGLE_TASK else TaskItemSource.LOCAL,
            listId = if (pushToGoogle) targetListId.orEmpty() else "",
            listTitle = if (pushToGoogle) targetListTitle.orEmpty() else "",
            title = cleanTitle,
            notes = cleanNotes,
            dueLabel = resolvedDueLabel,
            dueMs = resolvedDueMs,
            localTimeOfDay = localTimeOfDay,
            durationMinutes = clampedDuration,
            focusPreset = preset,
            assignedRole = role.name,
            includedInHabitat = includedInHabitat,
            status = UnifiedTaskStatus.OPEN,
            proofRequired = proofRequired,
            originDeviceId = localDeviceId,
            showOnCalendar = showOnCalendar,
            syncPending = syncPending,
            pendingOp = pendingOp,
        )

        // Optional CalendarContract.Events write on originating device only.
        if (showOnCalendar && writeCalendarEnabled && hasCalendarWritePermission() &&
            targetCalendar != null && targetCalendar.isWritable && resolvedDueDate != null
        ) {
            val calIdLong = targetCalendar.id.toLongOrNull()
            val canInsert = CalendarWriteEngine.shouldAutoInsertOnDevice(
                originDeviceId = item.originDeviceId,
                localDeviceId = localDeviceId,
                isGoogleBackedCalendar = targetCalendar.isGoogleBacked,
                existingLinkedEventId = item.linkedCalendarEventId,
            )
            if (calIdLong != null && canInsert) {
                val parsedTime = parseLocalTimeOrNull(localTimeOfDay)
                val payload = CalendarWriteEngine.buildWritePayload(
                    calendarId = calIdLong,
                    taskId = item.id,
                    title = cleanTitle,
                    notes = cleanNotes,
                    dueDate = resolvedDueDate,
                    localTime = parsedTime,
                    durationMinutes = clampedDuration,
                    zoneId = zone,
                    appPackage = appPackageName,
                )
                val insertedId = calendarWriterProvider()?.insertEvent(payload)
                if (insertedId != null && insertedId > 0L) {
                    item = item.copy(
                        linkedCalendarEventId = insertedId,
                        linkedCalendarKey = targetCalendar.stableKey,
                    )
                    remoteNote += " · on Calendar"
                }
            }
        }

        upsertTask(item)
        item to remoteNote
    }

    /** Updates an existing task locally, pushes PATCH to Google Tasks if linked, and updates linked Calendar event if owned. */
    suspend fun updateTaskDetails(
        existing: UnifiedTaskItem,
        title: String,
        notes: String,
        dueDate: LocalDate?,
        localTimeOfDay: String,
        durationMinutes: Int,
        role: CalendarRole,
        proofRequired: Boolean,
        includedInHabitat: Boolean,
        showOnCalendar: Boolean,
        targetCalendar: CalendarChannel?,
        writeCalendarEnabled: Boolean,
    ): String? = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val cleanTitle = title.trim()
        val cleanNotes = notes.trim()
        val clampedDur = durationMinutes.coerceIn(5, 240)
        val newDueMs = dueDate?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
        val newDueLabel = dueDate?.format(DUE_FMT).orEmpty()

        var updated = existing.copy(
            title = cleanTitle,
            notes = cleanNotes,
            dueMs = newDueMs,
            dueLabel = newDueLabel,
            localTimeOfDay = localTimeOfDay,
            durationMinutes = clampedDur,
            focusPreset = defaultPresetForMinutes(clampedDur),
            assignedRole = role.name,
            proofRequired = proofRequired,
            includedInHabitat = includedInHabitat,
            showOnCalendar = showOnCalendar,
        )

        // Sync linked Calendar event safely.
        val writer = calendarWriterProvider()
        val linkedId = existing.linkedCalendarEventId
        if (writeCalendarEnabled && hasCalendarWritePermission() && writer != null) {
            if (showOnCalendar && dueDate != null) {
                val calChannel = targetCalendar
                val calIdLong = calChannel?.id?.toLongOrNull()
                if (calIdLong != null && calChannel.isWritable) {
                    val payload = CalendarWriteEngine.buildWritePayload(
                        calendarId = calIdLong,
                        taskId = updated.id,
                        title = cleanTitle,
                        notes = cleanNotes,
                        dueDate = dueDate,
                        localTime = parseLocalTimeOrNull(localTimeOfDay),
                        durationMinutes = clampedDur,
                        zoneId = zone,
                        appPackage = appPackageName,
                    )
                    if (linkedId != null && linkedId > 0L) {
                        writer.updateEventIfOwned(linkedId, linkedId, payload)
                    } else if (CalendarWriteEngine.shouldAutoInsertOnDevice(
                            originDeviceId = updated.originDeviceId,
                            localDeviceId = localDeviceIdProvider(),
                            isGoogleBackedCalendar = calChannel.isGoogleBacked,
                            existingLinkedEventId = null,
                        )
                    ) {
                        val newId = writer.insertEvent(payload)
                        if (newId != null && newId > 0L) {
                            updated = updated.copy(linkedCalendarEventId = newId, linkedCalendarKey = calChannel.stableKey)
                        }
                    }
                }
            } else if (!showOnCalendar && linkedId != null && linkedId > 0L) {
                writer.deleteEventIfOwned(linkedId, linkedId)
                updated = updated.copy(linkedCalendarEventId = null, linkedCalendarKey = "")
            }
        }

        // Push PATCH to Google Tasks if linked.
        var syncErr: String? = null
        if (updated.source == TaskItemSource.GOOGLE_TASK && updated.externalId.isNotBlank()) {
            val gc = googleTasksClient
            val token = gc?.getCachedToken()
            if (gc != null && !token.isNullOrBlank()) {
                val res = GoogleTasksClient.executeWithSingleAuthRetry(
                    initialToken = token,
                    call = { tk ->
                        gc.patchTaskFields(
                            accessToken = tk,
                            listId = updated.listId,
                            taskId = updated.externalId,
                            title = cleanTitle,
                            notes = cleanNotes,
                            dueDate = dueDate,
                            clearDue = dueDate == null,
                        )
                    },
                    clearAndRefresh = { stale -> gc.clearAndRefreshTokenSilently(stale) },
                )
                if (res is GoogleTasksClient.ApiResult.Error) {
                    syncErr = res.message
                    updated = updated.copy(syncPending = true, pendingOp = "UPDATE")
                } else {
                    updated = updated.copy(syncPending = false, pendingOp = "")
                }
            } else {
                updated = updated.copy(syncPending = true, pendingOp = "UPDATE")
            }
        }

        upsertTask(updated)
        syncErr
    }

    /** Applies the user's `When a task completes:` Calendar preference safely (ownership verified). */
    suspend fun applyCalendarCompletionBehavior(
        item: UnifiedTaskItem,
        behavior: CalendarCompletionBehavior,
        calendarSnapshot: CalendarSnapshot,
    ) = withContext(Dispatchers.IO) {
        val linkedId = item.linkedCalendarEventId ?: return@withContext
        if (linkedId <= 0L || !hasCalendarWritePermission()) return@withContext
        val writer = calendarWriterProvider() ?: return@withContext
        when (behavior) {
            CalendarCompletionBehavior.LEAVE_UNCHANGED -> Unit
            CalendarCompletionBehavior.REMOVE_FROM_CALENDAR -> {
                writer.deleteEventIfOwned(linkedId, linkedId)
            }
            CalendarCompletionBehavior.KEEP_CHECKED -> {
                val calChannel = calendarSnapshot.channels.firstOrNull { it.stableKey == item.linkedCalendarKey }
                    ?: calendarSnapshot.resolvedDefaultWriteChannel
                    ?: return@withContext
                val calIdLong = calChannel.id.toLongOrNull() ?: return@withContext
                val zone = ZoneId.systemDefault()
                val dueDate = item.dueMs?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
                    ?: LocalDate.now(zone)
                val payload = CalendarWriteEngine.buildWritePayload(
                    calendarId = calIdLong,
                    taskId = item.id,
                    title = CalendarWriteEngine.formatCompletedTitle(item.title),
                    notes = item.notes,
                    dueDate = dueDate,
                    localTime = parseLocalTimeOrNull(item.localTimeOfDay),
                    durationMinutes = item.durationMinutes,
                    zoneId = zone,
                    appPackage = appPackageName,
                )
                writer.updateEventIfOwned(linkedId, linkedId, payload)
            }
        }
    }

    fun publishAgenda(tasks: List<UnifiedTaskItem>, calendarSnap: CalendarSnapshot) {
        val channelsById = calendarSnap.channels.associateBy { it.id }
        val activeEvents = calendarSnap.agenda.filter { ev ->
            val ch = channelsById[ev.calendarId]
            val isHoliday = ch?.isHoliday == true
            ev.role != CalendarRole.IGNORE &&
                (ch?.enabled != false) &&
                !(calendarSnap.filterHideHolidays && isHoliday)
        }
        agendaRepository?.publishSnapshot(tasks, activeEvents)
    }

    suspend fun bulkUpdateTasks(
        taskIds: Set<String>,
        transform: (UnifiedTaskItem) -> UnifiedTaskItem,
    ) = withContext(Dispatchers.IO) {
        val db = tasksDatabase ?: return@withContext
        for (id in taskIds) {
            try {
                val existing = db.getTaskById(id) ?: continue
                db.upsertTask(transform(existing))
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                HabitatDiag.log("AGENDA", "bulkUpdate($id) failed: ${t.javaClass.simpleName}: ${t.message}")
            }
        }
    }

    suspend fun patchGoogleTaskCompletion(item: UnifiedTaskItem, completed: Boolean): String? {
        if (item.source != TaskItemSource.GOOGLE_TASK || item.externalId.isBlank()) return null
        val gc = googleTasksClient ?: return null
        val token = gc.getCachedToken()?.takeIf { it.isNotBlank() } ?: return "Offline — will sync later"
        val res = GoogleTasksClient.executeWithSingleAuthRetry(
            initialToken = token,
            call = { tk -> gc.patchTaskStatus(tk, item.listId, item.externalId, completed) },
            clearAndRefresh = { stale -> gc.clearAndRefreshTokenSilently(stale) },
        )
        return when (res) {
            is GoogleTasksClient.ApiResult.Ok -> null
            is GoogleTasksClient.ApiResult.Error -> {
                HabitatDiag.log("GTASKS", "patchTaskStatus(${item.externalId}) failed: ${res.message}")
                res.message
            }
        }
    }

    fun defaultPresetForMinutes(minutes: Int): TaskFocusPreset =
        AgendaRepository.defaultPresetForMinutes(minutes)

    private fun parseLocalTimeOrNull(raw: String): LocalTime? {
        if (raw.isBlank()) return null
        return runCatching { LocalTime.parse(raw.trim(), TIME_24H_FMT) }.getOrNull()
    }

    companion object {
        private val DUE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")
        private val TIME_24H_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}

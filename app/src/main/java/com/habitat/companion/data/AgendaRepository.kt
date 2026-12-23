package com.habitat.companion.data

import android.content.Context
import com.habitat.companion.core.calendar.CalendarAccessState
import com.habitat.companion.core.calendar.CalendarObserverController
import com.habitat.companion.core.calendar.CalendarWriteEngine
import com.habitat.companion.ui.state.AgendaFilterMode
import com.habitat.companion.ui.state.AgendaTab
import com.habitat.companion.ui.state.CalendarChannel
import com.habitat.companion.ui.state.CalendarEventItem
import com.habitat.companion.ui.state.CalendarRole
import com.habitat.companion.ui.state.GoogleTasksSyncState
import com.habitat.companion.ui.state.ProofVerificationState
import com.habitat.companion.ui.state.TaskFocusPreset
import com.habitat.companion.ui.state.TaskItemSource
import com.habitat.companion.ui.state.UnifiedTaskItem
import com.habitat.companion.ui.state.UnifiedTaskStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar

enum class AgendaTimelineBucket(val label: String) {
    OVERDUE("Overdue"),
    TODAY("Today"),
    TOMORROW("Tomorrow"),
    UPCOMING("Upcoming"),
    ANYTIME("Anytime"),
    HIDDEN("Hidden / Skipped"),
}

enum class AgendaEmptyReason {
    CALENDAR_PERMISSION_OFF,
    ALL_CALENDARS_HIDDEN,
    GOOGLE_SETUP_NEEDED,
    NO_ITEMS_TODAY_HAS_UPCOMING,
    TRULY_EMPTY,
}

data class AgendaEntry(
    val id: String,
    val source: TaskItemSource,
    val title: String,
    val subtitle: String,
    val timeLabel: String,
    val sortTimestampMs: Long?,
    val durationMinutes: Int,
    val includedInHabitat: Boolean,
    val status: UnifiedTaskStatus,
    val proofRequired: Boolean,
    val proofVerificationState: ProofVerificationState,
    val linkedTask: UnifiedTaskItem? = null,
    val linkedEvent: CalendarEventItem? = null,
    val assignedRole: String = "",
    val challengeToken: String = "",
    val colorHex: Long = 0L,
    val isAllDay: Boolean = false,
    val isOverdue: Boolean = false,
    val syncPending: Boolean = false,
    val localDateIso: String = "",
) {
    val isTask: Boolean
        get() = source != TaskItemSource.CALENDAR_EVENT

    val isAiVerified: Boolean
        get() = proofVerificationState == ProofVerificationState.AI_VERIFIED

    val isSkipped: Boolean
        get() = status == UnifiedTaskStatus.SKIPPED

    val isCompleted: Boolean
        get() = status == UnifiedTaskStatus.COMPLETED
}

data class AgendaTimelineGroup(
    val bucket: AgendaTimelineBucket,
    val entries: List<AgendaEntry>,
)

data class AgendaDaySection(
    val headerLabel: String,
    val dateIso: String,
    val entries: List<AgendaEntry>,
)

data class HomeUpNextSummary(
    val items: List<AgendaEntry>,
    val primaryItem: AgendaEntry?,
    val needsCalendarPermission: Boolean,
    val totalTodayCount: Int,
    val overdueCount: Int,
)

/**
 * Single source-of-truth Unified Agenda repository combining Local SQLite tasks,
 * Google Tasks, and CalendarContract events with dedupe for Habitat-owned writes.
 */
class AgendaRepository(
    context: Context? = null,
    onCalendarContentChanged: () -> Unit = {},
) {
    private val appPackageName: String = context?.packageName ?: "com.habitat.companion"
    private val _entries = MutableStateFlow<List<AgendaEntry>>(emptyList())
    val entries: StateFlow<List<AgendaEntry>> = _entries.asStateFlow()

    val observerController: CalendarObserverController = CalendarObserverController(
        context = context,
        onCalendarChanged = onCalendarContentChanged,
    )

    val calendarObserverChanges: StateFlow<Long>
        get() = observerController.lastChangeMs

    val calendarAccessState: StateFlow<CalendarAccessState>
        get() = observerController.accessState

    fun registerCalendarObserver() {
        observerController.registerOnStart()
    }

    fun unregisterCalendarObserver() {
        observerController.unregisterOnStop()
    }

    fun publishSnapshot(
        tasks: List<UnifiedTaskItem>,
        calendarEvents: List<CalendarEventItem>,
    ): List<AgendaEntry> {
        val merged = mergeAgendaEntries(
            tasks = tasks,
            calendarEvents = calendarEvents,
            appPackage = appPackageName,
        )
        _entries.value = merged
        return merged
    }

    companion object {
        private val DAY_HEADER_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d")
        private const val DONE_WINDOW_MS = 14L * 24L * 60L * 60L * 1000L

        /**
         * Proof-gate rule: a task marked [proofRequired] cannot be completed for reward
         * (`+12g`) unless its verification state is [ProofVerificationState.AI_VERIFIED].
         */
        fun canCompleteTaskForReward(item: UnifiedTaskItem): Boolean =
            !item.proofRequired || item.proofVerificationState == ProofVerificationState.AI_VERIFIED

        /**
         * Merges persisted tasks (Local, Google Task, pinned Calendar events) with live
         * CalendarContract events while suppressing duplicates for:
         * 1. Pinned Calendar events (`externalId == ev.id`)
         * 2. Habitat-written Calendar events (`linkedCalendarEventId == ev.rawEventId` or
         *    matching `CUSTOM_APP_PACKAGE` + `CUSTOM_APP_URI`)
         */
        fun mergeAgendaEntries(
            tasks: List<UnifiedTaskItem>,
            calendarEvents: List<CalendarEventItem>,
            appPackage: String = "com.habitat.companion",
        ): List<AgendaEntry> {
            val pinnedEventExternalIds = HashSet<String>(tasks.size)
            val linkedEventIds = HashSet<Long>(tasks.size)
            val habitatAppUris = HashSet<String>(tasks.size)

            for (task in tasks) {
                if (task.source == TaskItemSource.CALENDAR_EVENT && task.externalId.isNotBlank()) {
                    pinnedEventExternalIds.add(task.externalId)
                }
                val linkedId = task.linkedCalendarEventId
                if (linkedId != null && linkedId > 0L) {
                    linkedEventIds.add(linkedId)
                }
                if (task.source != TaskItemSource.CALENDAR_EVENT) {
                    habitatAppUris.add(CalendarWriteEngine.buildHabitatAppUri(task.id))
                }
            }

            val merged = ArrayList<AgendaEntry>(tasks.size + calendarEvents.size)
            for (task in tasks) {
                val subtitle = buildString {
                    append(if (task.source == TaskItemSource.GOOGLE_TASK) "Google" else task.source.label)
                    if (task.listTitle.isNotBlank()) append(" · ").append(task.listTitle)
                    if (task.localTimeOfDay.isNotBlank()) append(" · ").append(task.localTimeOfDay)
                }
                val timeText = buildString {
                    append(task.dueLabel)
                    if (task.localTimeOfDay.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(task.localTimeOfDay)
                    }
                }
                merged.add(
                    AgendaEntry(
                        id = task.id,
                        source = task.source,
                        title = task.title,
                        subtitle = subtitle,
                        timeLabel = timeText,
                        sortTimestampMs = task.dueMs,
                        durationMinutes = task.durationMinutes,
                        includedInHabitat = task.includedInHabitat,
                        status = task.status,
                        proofRequired = task.proofRequired,
                        proofVerificationState = task.proofVerificationState,
                        linkedTask = task,
                        linkedEvent = null,
                        assignedRole = task.assignedRole,
                        challengeToken = task.challengeToken,
                        syncPending = task.syncPending,
                    ),
                )
            }

            for (ev in calendarEvents) {
                if (ev.id in pinnedEventExternalIds) continue
                if (CalendarWriteEngine.shouldSuppressCalendarInstance(
                        eventId = ev.rawEventId,
                        customAppPackage = ev.customAppPackage,
                        customAppUri = ev.customAppUri,
                        expectedAppPackage = appPackage,
                        linkedEventIds = linkedEventIds,
                        habitatTaskAppUris = habitatAppUris,
                    )
                ) {
                    continue
                }
                val startMs = ev.startMs.takeIf { it > 0L }
                val dur = ev.durationMinutes.coerceIn(5, 240)
                val subtitle = ev.calendarName.ifBlank { "Event · ${dur}m" }
                merged.add(
                    AgendaEntry(
                        id = "ev_${ev.id}",
                        source = TaskItemSource.CALENDAR_EVENT,
                        title = ev.title,
                        subtitle = subtitle,
                        timeLabel = ev.timeLabel,
                        sortTimestampMs = startMs,
                        durationMinutes = dur,
                        includedInHabitat = false,
                        status = UnifiedTaskStatus.OPEN,
                        proofRequired = false,
                        proofVerificationState = ProofVerificationState.NONE,
                        linkedTask = null,
                        linkedEvent = ev,
                        assignedRole = ev.role.name,
                        colorHex = ev.colorHex,
                        isAllDay = ev.isAllDay,
                        localDateIso = ev.localDateIso,
                    ),
                )
            }

            merged.sortWith(AGENDA_ENTRY_COMPARATOR)
            return merged
        }

        private val AGENDA_ENTRY_COMPARATOR: Comparator<AgendaEntry> = compareBy(
            { if (it.status == UnifiedTaskStatus.COMPLETED) 1 else 0 },
            { it.sortTimestampMs ?: Long.MAX_VALUE },
            { it.title.lowercase() },
        )

        fun filterAgendaEntries(
            entries: List<AgendaEntry>,
            mode: AgendaFilterMode,
            includedOnly: Boolean = false,
        ): List<AgendaEntry> = entries.filter { entry ->
            val modeOk = when (mode) {
                AgendaFilterMode.ALL -> true
                AgendaFilterMode.SELECTED -> entry.includedInHabitat && !entry.isSkipped && entry.assignedRole != "IGNORE"
                AgendaFilterMode.TASKS -> entry.source != TaskItemSource.CALENDAR_EVENT
                AgendaFilterMode.EVENTS -> entry.source == TaskItemSource.CALENDAR_EVENT && entry.assignedRole != "IGNORE"
                AgendaFilterMode.NEEDS_PROOF -> entry.proofRequired && !entry.isAiVerified && entry.status != UnifiedTaskStatus.COMPLETED && !entry.isSkipped
            }
            val includedOk = !includedOnly || (entry.includedInHabitat && !entry.isSkipped && entry.assignedRole != "IGNORE")
            modeOk && includedOk
        }

        fun groupAgendaTimeline(
            entries: List<AgendaEntry>,
            nowMs: Long = System.currentTimeMillis(),
        ): List<AgendaTimelineGroup> {
            if (entries.isEmpty()) return emptyList()
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val todayStart = cal.timeInMillis
            cal.set(Calendar.HOUR_OF_DAY, 23)
            cal.set(Calendar.MINUTE, 59)
            cal.set(Calendar.SECOND, 59)
            cal.set(Calendar.MILLISECOND, 999)
            val todayEnd = cal.timeInMillis
            cal.add(Calendar.DAY_OF_YEAR, 1)
            val tomorrowEnd = cal.timeInMillis

            val buckets = HashMap<AgendaTimelineBucket, MutableList<AgendaEntry>>(AgendaTimelineBucket.entries.size)
            for (entry in entries) {
                val ts = entry.sortTimestampMs
                val bucket = when {
                    entry.isSkipped || entry.assignedRole == "IGNORE" -> AgendaTimelineBucket.HIDDEN
                    ts == null -> AgendaTimelineBucket.ANYTIME
                    ts < todayStart && entry.status == UnifiedTaskStatus.OPEN -> AgendaTimelineBucket.OVERDUE
                    ts <= todayEnd -> AgendaTimelineBucket.TODAY
                    ts <= tomorrowEnd -> AgendaTimelineBucket.TOMORROW
                    else -> AgendaTimelineBucket.UPCOMING
                }
                buckets.getOrPut(bucket) { ArrayList() }.add(entry)
            }
            val result = ArrayList<AgendaTimelineGroup>(buckets.size)
            for (bucket in AgendaTimelineBucket.entries) {
                val list = buckets[bucket]
                if (!list.isNullOrEmpty()) {
                    result.add(AgendaTimelineGroup(bucket = bucket, entries = list))
                }
            }
            return result
        }

        /**
         * Groups entries cleanly for the 4-tab Agenda mental model (`Today | Upcoming | Anytime | Done`)
         * using the user's current local [ZoneId].
         */
        fun groupForTab(
            entries: List<AgendaEntry>,
            tab: AgendaTab,
            nowMs: Long = System.currentTimeMillis(),
            zoneId: ZoneId = ZoneId.systemDefault(),
            syncWindowDays: Int = 14,
        ): List<AgendaDaySection> {
            val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
            val windowEnd = today.plusDays((syncWindowDays - 1).coerceAtLeast(1).toLong())
            val doneCutoffMs = nowMs - DONE_WINDOW_MS

            fun localDateOf(entry: AgendaEntry): LocalDate? {
                if (entry.localDateIso.length >= 10) {
                    runCatching { return LocalDate.parse(entry.localDateIso.take(10)) }
                }
                val ts = entry.sortTimestampMs ?: return null
                return Instant.ofEpochMilli(ts).atZone(zoneId).toLocalDate()
            }

            return when (tab) {
                AgendaTab.TODAY -> {
                    val overdue = ArrayList<AgendaEntry>()
                    val todayTimed = ArrayList<AgendaEntry>()
                    val todayUntimed = ArrayList<AgendaEntry>()
                    for (entry in entries) {
                        if (entry.status != UnifiedTaskStatus.OPEN || entry.assignedRole == CalendarRole.IGNORE.name) continue
                        val d = localDateOf(entry) ?: continue
                        when {
                            d.isBefore(today) && entry.isTask -> overdue.add(entry.copy(isOverdue = true))
                            d == today -> {
                                if (entry.linkedEvent != null || (entry.linkedTask?.localTimeOfDay?.isNotBlank() == true)) {
                                    todayTimed.add(entry)
                                } else {
                                    todayUntimed.add(entry)
                                }
                            }
                        }
                    }
                    buildList {
                        if (overdue.isNotEmpty()) {
                            add(AgendaDaySection("Overdue", "overdue", overdue.sortedBy { it.sortTimestampMs ?: 0L }))
                        }
                        val todayAll = todayTimed.sortedBy { it.sortTimestampMs ?: Long.MAX_VALUE } +
                            todayUntimed.sortedBy { it.title.lowercase() }
                        if (todayAll.isNotEmpty()) {
                            add(AgendaDaySection("Today — ${today.format(DAY_HEADER_FMT)}", today.toString(), todayAll))
                        }
                    }
                }
                AgendaTab.UPCOMING -> {
                    val byDate = sortedMapOf<LocalDate, MutableList<AgendaEntry>>()
                    val tomorrow = today.plusDays(1)
                    for (entry in entries) {
                        if (entry.status != UnifiedTaskStatus.OPEN || entry.assignedRole == CalendarRole.IGNORE.name) continue
                        val d = localDateOf(entry) ?: continue
                        if (d.isAfter(today) && !d.isAfter(windowEnd)) {
                            byDate.getOrPut(d) { ArrayList() }.add(entry)
                        }
                    }
                    byDate.entries.map { (date, list) ->
                        val header = if (date == tomorrow) {
                            "Tomorrow — ${date.format(DAY_HEADER_FMT)}"
                        } else {
                            date.format(DAY_HEADER_FMT)
                        }
                        AgendaDaySection(
                            headerLabel = header,
                            dateIso = date.toString(),
                            entries = list.sortedWith(compareBy({ it.sortTimestampMs ?: Long.MAX_VALUE }, { it.title.lowercase() })),
                        )
                    }
                }
                AgendaTab.ANYTIME -> {
                    val openUndated = entries.filter {
                        it.status == UnifiedTaskStatus.OPEN &&
                            it.isTask &&
                            localDateOf(it) == null
                    }
                    if (openUndated.isEmpty()) emptyList()
                    else listOf(AgendaDaySection("Anytime", "anytime", openUndated))
                }
                AgendaTab.DONE -> {
                    val done = entries.filter {
                        (it.status == UnifiedTaskStatus.COMPLETED || it.status == UnifiedTaskStatus.SKIPPED) &&
                            ((it.linkedTask?.updatedAtMs ?: nowMs) >= doneCutoffMs || it.sortTimestampMs == null)
                    }.sortedByDescending { it.linkedTask?.updatedAtMs ?: it.sortTimestampMs ?: 0L }
                    if (done.isEmpty()) emptyList()
                    else listOf(AgendaDaySection("Completed & Skipped (14d)", "done", done))
                }
            }
        }

        /** Counts items in the Upcoming tab so empty Today states can point users straight to Upcoming (N). */
        fun countUpcoming(
            entries: List<AgendaEntry>,
            nowMs: Long = System.currentTimeMillis(),
            zoneId: ZoneId = ZoneId.systemDefault(),
            syncWindowDays: Int = 14,
        ): Int = groupForTab(entries, AgendaTab.UPCOMING, nowMs, zoneId, syncWindowDays).sumOf { it.entries.size }

        /** Pure helper returning a clear, human-readable reason why the current Agenda view is empty. */
        fun resolveEmptyReason(
            tab: AgendaTab,
            visibleSectionsCount: Int,
            calendarAccessState: CalendarAccessState,
            channels: List<CalendarChannel>,
            googleState: GoogleTasksSyncState,
            upcomingCount: Int,
        ): AgendaEmptyReason {
            if (visibleSectionsCount > 0) return AgendaEmptyReason.TRULY_EMPTY
            if (tab == AgendaTab.TODAY || tab == AgendaTab.UPCOMING) {
                if (calendarAccessState != CalendarAccessState.GRANTED) {
                    return AgendaEmptyReason.CALENDAR_PERMISSION_OFF
                }
                if (channels.isNotEmpty() && channels.none { it.enabled }) {
                    return AgendaEmptyReason.ALL_CALENDARS_HIDDEN
                }
            }
            if (googleState.needsOAuthSetup) {
                return AgendaEmptyReason.GOOGLE_SETUP_NEEDED
            }
            if (tab == AgendaTab.TODAY && upcomingCount > 0) {
                return AgendaEmptyReason.NO_ITEMS_TODAY_HAS_UPCOMING
            }
            return AgendaEmptyReason.TRULY_EMPTY
        }

        /** Builds Home's "Up Next" summary directly from the exact same `StateFlow<List<AgendaEntry>>` as Agenda. */
        fun buildHomeUpNext(
            entries: List<AgendaEntry>,
            calendarAccessState: CalendarAccessState,
            nowMs: Long = System.currentTimeMillis(),
            zoneId: ZoneId = ZoneId.systemDefault(),
        ): HomeUpNextSummary {
            val todaySections = groupForTab(entries, AgendaTab.TODAY, nowMs, zoneId)
            val overdueCount = todaySections.firstOrNull { it.dateIso == "overdue" }?.entries?.size ?: 0
            val todayOpen = todaySections.flatMap { it.entries }
            val focused = todayOpen.filter { entry ->
                entry.assignedRole != CalendarRole.IGNORE.name &&
                    !entry.isSkipped &&
                    (entry.includedInHabitat || entry.isTask)
            }
            val display = focused.ifEmpty { todayOpen }.take(3)
            return HomeUpNextSummary(
                items = display,
                primaryItem = display.firstOrNull(),
                needsCalendarPermission = calendarAccessState != CalendarAccessState.GRANTED,
                totalTodayCount = todayOpen.size,
                overdueCount = overdueCount,
            )
        }

        fun defaultPresetForMinutes(minutes: Int): TaskFocusPreset = when {
            minutes <= 20 -> TaskFocusPreset.WARM_UP
            minutes <= 35 -> TaskFocusPreset.MCQ_SPRINT
            else -> TaskFocusPreset.DEEP_BLOCK
        }
    }
}

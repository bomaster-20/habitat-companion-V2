package com.habitat.companion

import com.habitat.companion.core.calendar.CalendarAccessState
import com.habitat.companion.data.AgendaEmptyReason
import com.habitat.companion.data.AgendaRepository
import com.habitat.companion.ui.state.AgendaTab
import com.habitat.companion.ui.state.CalendarChannel
import com.habitat.companion.ui.state.CalendarEventItem
import com.habitat.companion.ui.state.CalendarRole
import com.habitat.companion.ui.state.GoogleTasksSyncState
import com.habitat.companion.ui.state.ProofVerificationState
import com.habitat.companion.ui.state.TaskItemSource
import com.habitat.companion.ui.state.UnifiedTaskItem
import com.habitat.companion.ui.state.UnifiedTaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class AgendaUiModelTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    private val today = LocalDate.of(2026, 12, 22)
    private val nowMs = today.atTime(LocalTime.of(10, 0)).atZone(cairo).toInstant().toEpochMilli()

    private fun msOn(date: LocalDate, hour: Int = 12): Long =
        date.atTime(LocalTime.of(hour, 0)).atZone(cairo).toInstant().toEpochMilli()

    @Test
    fun groupForTab_partitionsTodayOverdueUpcomingAnytimeDoneAndExcludesIgnoredOrSkipped() {
        val tasks = listOf(
            UnifiedTaskItem(id = "overdue", source = TaskItemSource.LOCAL, title = "Late Lab", dueMs = msOn(today.minusDays(1))),
            UnifiedTaskItem(id = "today_t", source = TaskItemSource.LOCAL, title = "Revise Ch 3", dueMs = msOn(today, 14)),
            UnifiedTaskItem(id = "tomorrow_t", source = TaskItemSource.GOOGLE_TASK, title = "Submit Essay", dueMs = msOn(today.plusDays(1), 11)),
            UnifiedTaskItem(id = "anytime_t", source = TaskItemSource.LOCAL, title = "Read Paper", dueMs = null),
            UnifiedTaskItem(id = "done_t", source = TaskItemSource.LOCAL, title = "Finished Quiz", dueMs = msOn(today), status = UnifiedTaskStatus.COMPLETED, updatedAtMs = nowMs),
            UnifiedTaskItem(id = "ignored_t", source = TaskItemSource.LOCAL, title = "Noise", dueMs = msOn(today), assignedRole = CalendarRole.IGNORE.name),
            UnifiedTaskItem(id = "skipped_t", source = TaskItemSource.LOCAL, title = "Skipped", dueMs = msOn(today), status = UnifiedTaskStatus.SKIPPED, updatedAtMs = nowMs),
        )
        val events = listOf(
            CalendarEventItem(
                id = "100_1",
                title = "Physics Lecture",
                calendarId = "1",
                timeLabel = "15:00 – 16:00",
                durationMinutes = 60,
                role = CalendarRole.MANDATORY_CLASS,
                startMs = msOn(today, 15),
                localDateIso = today.toString(),
            ),
        )
        val merged = AgendaRepository.mergeAgendaEntries(tasks, events)

        val todaySections = AgendaRepository.groupForTab(merged, AgendaTab.TODAY, nowMs, cairo)
        assertEquals(2, todaySections.size)
        assertEquals("overdue", todaySections[0].dateIso)
        assertEquals(listOf("overdue"), todaySections[0].entries.map { it.id })
        assertTrue(todaySections[0].entries.first().isOverdue)
        val todayIds = todaySections[1].entries.map { it.id }
        assertTrue("today_t" in todayIds)
        assertTrue("ev_100_1" in todayIds)
        assertFalse("ignored_t" in todayIds)
        assertFalse("skipped_t" in todayIds)

        val upcomingSections = AgendaRepository.groupForTab(merged, AgendaTab.UPCOMING, nowMs, cairo)
        assertEquals(1, upcomingSections.size)
        assertTrue(upcomingSections[0].headerLabel.startsWith("Tomorrow —"))
        assertEquals(listOf("tomorrow_t"), upcomingSections[0].entries.map { it.id })

        val anytimeSections = AgendaRepository.groupForTab(merged, AgendaTab.ANYTIME, nowMs, cairo)
        assertEquals(listOf("anytime_t"), anytimeSections.flatMap { it.entries }.map { it.id })

        val doneIds = AgendaRepository.groupForTab(merged, AgendaTab.DONE, nowMs, cairo).flatMap { it.entries }.map { it.id }
        assertTrue("done_t" in doneIds)
        assertTrue("skipped_t" in doneIds)
    }

    @Test
    fun resolveEmptyReason_distinguishesPermissionHiddenSetupUpcomingAndTrulyEmpty() {
        val disabledChannel = CalendarChannel(id = "1", name = "Main", colorHex = 0xFF7FD1AEL, role = CalendarRole.PERSONAL, enabled = false)
        assertEquals(
            AgendaEmptyReason.CALENDAR_PERMISSION_OFF,
            AgendaRepository.resolveEmptyReason(AgendaTab.TODAY, 0, CalendarAccessState.NEEDS_PERMISSION, emptyList(), GoogleTasksSyncState(), 0),
        )
        assertEquals(
            AgendaEmptyReason.ALL_CALENDARS_HIDDEN,
            AgendaRepository.resolveEmptyReason(AgendaTab.TODAY, 0, CalendarAccessState.GRANTED, listOf(disabledChannel), GoogleTasksSyncState(), 0),
        )
        assertEquals(
            AgendaEmptyReason.GOOGLE_SETUP_NEEDED,
            AgendaRepository.resolveEmptyReason(AgendaTab.TODAY, 0, CalendarAccessState.GRANTED, emptyList(), GoogleTasksSyncState(needsOAuthSetup = true), 0),
        )
        assertEquals(
            AgendaEmptyReason.NO_ITEMS_TODAY_HAS_UPCOMING,
            AgendaRepository.resolveEmptyReason(AgendaTab.TODAY, 0, CalendarAccessState.GRANTED, emptyList(), GoogleTasksSyncState(), 3),
        )
        assertEquals(
            AgendaEmptyReason.TRULY_EMPTY,
            AgendaRepository.resolveEmptyReason(AgendaTab.TODAY, 0, CalendarAccessState.GRANTED, emptyList(), GoogleTasksSyncState(), 0),
        )
    }

    @Test
    fun proofGate_blocksCompletionRewardUntilAiVerified() {
        val unverified = UnifiedTaskItem(
            id = "p1",
            source = TaskItemSource.LOCAL,
            title = "Write notes",
            proofRequired = true,
            proofVerificationState = ProofVerificationState.PENDING_AI,
        )
        val verified = unverified.copy(proofVerificationState = ProofVerificationState.AI_VERIFIED)
        assertFalse(AgendaRepository.canCompleteTaskForReward(unverified))
        assertTrue(AgendaRepository.canCompleteTaskForReward(verified))
    }

    @Test
    fun buildHomeUpNext_readsSameEntriesAndReportsOverdueAndPermission() {
        val entries = AgendaRepository.mergeAgendaEntries(
            tasks = listOf(
                UnifiedTaskItem(id = "t1", source = TaskItemSource.LOCAL, title = "Overdue", dueMs = msOn(today.minusDays(1))),
                UnifiedTaskItem(id = "t2", source = TaskItemSource.LOCAL, title = "Today 1", dueMs = msOn(today, 9)),
                UnifiedTaskItem(id = "t3", source = TaskItemSource.LOCAL, title = "Today 2", dueMs = msOn(today, 11)),
                UnifiedTaskItem(id = "t4", source = TaskItemSource.LOCAL, title = "Today 3", dueMs = msOn(today, 13)),
            ),
            calendarEvents = emptyList(),
        )
        val summary = AgendaRepository.buildHomeUpNext(entries, CalendarAccessState.NEEDS_PERMISSION, nowMs, cairo)
        assertTrue(summary.needsCalendarPermission)
        assertEquals(1, summary.overdueCount)
        assertEquals(4, summary.totalTodayCount)
        assertEquals(3, summary.items.size)
        assertEquals("t1", summary.primaryItem?.id)
    }
}

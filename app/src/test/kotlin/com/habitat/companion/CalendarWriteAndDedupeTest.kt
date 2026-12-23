package com.habitat.companion

import android.provider.CalendarContract
import com.habitat.companion.core.calendar.CalendarWriteEngine
import com.habitat.companion.data.AgendaRepository
import com.habitat.companion.ui.state.CalendarEventItem
import com.habitat.companion.ui.state.CalendarRole
import com.habitat.companion.ui.state.TaskItemSource
import com.habitat.companion.ui.state.UnifiedTaskItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class CalendarWriteAndDedupeTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    private val pkg = "com.habitat.companion"

    @Test
    fun isWritableCalendar_requiresVisibleAndAtLeastContributor() {
        assertTrue(CalendarWriteEngine.isWritableCalendar(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR, true))
        assertTrue(CalendarWriteEngine.isWritableCalendar(CalendarContract.Calendars.CAL_ACCESS_OWNER, true))
        assertFalse(CalendarWriteEngine.isWritableCalendar(CalendarContract.Calendars.CAL_ACCESS_READ, true))
        assertFalse(CalendarWriteEngine.isWritableCalendar(CalendarContract.Calendars.CAL_ACCESS_OWNER, false))
    }

    @Test
    fun buildWritePayload_handlesTimedCairoAndAllDayUtcCorrectly() {
        val date = LocalDate.of(2026, 7, 15)
        val timed = CalendarWriteEngine.buildWritePayload(
            calendarId = 5L,
            taskId = "task_1",
            title = "Study Physics",
            notes = "Chapter 4",
            dueDate = date,
            localTime = LocalTime.of(14, 30),
            durationMinutes = 45,
            zoneId = cairo,
            appPackage = pkg,
        )
        assertFalse(timed.isAllDay)
        assertEquals("Africa/Cairo", timed.eventTimezone)
        assertEquals(45 * 60_000L, timed.endMsUtc - timed.startMsUtc)
        assertEquals(CalendarWriteEngine.buildHabitatAppUri("task_1"), timed.customAppUri)

        val allDay = CalendarWriteEngine.buildWritePayload(
            calendarId = 5L,
            taskId = "task_2",
            title = "Lab Report Due",
            notes = "",
            dueDate = date,
            localTime = null,
            durationMinutes = 25,
            zoneId = cairo,
            appPackage = pkg,
        )
        assertTrue(allDay.isAllDay)
        assertEquals("UTC", allDay.eventTimezone)
        assertEquals(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), allDay.startMsUtc)
        assertEquals(86_400_000L, allDay.endMsUtc - allDay.startMsUtc)
    }

    @Test
    fun verifyHabitatOwnership_blocksNonHabitatAndMismatchedEvents() {
        assertTrue(CalendarWriteEngine.verifyHabitatOwnership(expectedLinkedEventId = 10L, targetEventId = 10L, customAppPackage = pkg, expectedAppPackage = pkg))
        assertFalse(CalendarWriteEngine.verifyHabitatOwnership(expectedLinkedEventId = null, targetEventId = 10L, customAppPackage = pkg, expectedAppPackage = pkg))
        assertFalse(CalendarWriteEngine.verifyHabitatOwnership(expectedLinkedEventId = 10L, targetEventId = 11L, customAppPackage = pkg, expectedAppPackage = pkg))
        assertFalse(CalendarWriteEngine.verifyHabitatOwnership(expectedLinkedEventId = 10L, targetEventId = 10L, customAppPackage = "com.google.android.calendar", expectedAppPackage = pkg))
    }

    @Test
    fun mergeAgendaEntries_dedupesHabitatOwnedCalendarInstancesWithoutDoubleEntries() {
        val taskById = UnifiedTaskItem(
            id = "task_link",
            source = TaskItemSource.LOCAL,
            title = "Focus Block",
            dueMs = 1_760_000_000_000L,
            linkedCalendarEventId = 777L,
        )
        val taskByAppUri = UnifiedTaskItem(
            id = "task_uri",
            source = TaskItemSource.GOOGLE_TASK,
            title = "Review Anki",
            dueMs = 1_760_000_500_000L,
        )
        val evLinked = CalendarEventItem(
            id = "777_1",
            title = "Focus Block",
            calendarId = "1",
            timeLabel = "14:00",
            durationMinutes = 25,
            role = CalendarRole.DEEP_STUDY,
            rawEventId = 777L,
            startMs = 1_760_000_000_000L,
        )
        val evByUri = CalendarEventItem(
            id = "888_1",
            title = "Review Anki",
            calendarId = "1",
            timeLabel = "15:00",
            durationMinutes = 25,
            role = CalendarRole.DEEP_STUDY,
            rawEventId = 888L,
            startMs = 1_760_000_500_000L,
            customAppPackage = pkg,
            customAppUri = CalendarWriteEngine.buildHabitatAppUri("task_uri"),
        )
        val evForeign = CalendarEventItem(
            id = "999_1",
            title = "Dentist",
            calendarId = "1",
            timeLabel = "16:00",
            durationMinutes = 30,
            role = CalendarRole.PERSONAL,
            rawEventId = 999L,
            startMs = 1_760_001_000_000L,
        )

        val merged = AgendaRepository.mergeAgendaEntries(
            tasks = listOf(taskById, taskByAppUri),
            calendarEvents = listOf(evLinked, evByUri, evForeign),
            appPackage = pkg,
        )
        assertEquals(3, merged.size)
        assertEquals(setOf("task_link", "task_uri", "ev_999_1"), merged.map { it.id }.toSet())
    }

    @Test
    fun shouldAutoInsertOnDevice_preventsPhoneAndTabletDuplicatesForGoogleCalendars() {
        assertTrue(CalendarWriteEngine.shouldAutoInsertOnDevice("phone", "phone", isGoogleBackedCalendar = true, existingLinkedEventId = null))
        assertFalse(CalendarWriteEngine.shouldAutoInsertOnDevice("phone", "tablet", isGoogleBackedCalendar = true, existingLinkedEventId = null))
        assertFalse(CalendarWriteEngine.shouldAutoInsertOnDevice("phone", "phone", isGoogleBackedCalendar = true, existingLinkedEventId = 55L))
        assertTrue(CalendarWriteEngine.shouldAutoInsertOnDevice("phone", "tablet", isGoogleBackedCalendar = false, existingLinkedEventId = null))
    }

    @Test
    fun formatCompletedTitle_prependsCheckmarkOnce() {
        assertEquals("✓ Study", CalendarWriteEngine.formatCompletedTitle("Study"))
        assertEquals("✓ Study", CalendarWriteEngine.formatCompletedTitle("✓ Study"))
    }
}

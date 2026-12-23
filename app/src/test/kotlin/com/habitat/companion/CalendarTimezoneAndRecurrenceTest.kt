package com.habitat.companion

import com.habitat.companion.core.calendar.CalendarWriteEngine
import com.habitat.companion.ui.state.CalendarRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class CalendarTimezoneAndRecurrenceTest {

    private val cairo = ZoneId.of("Africa/Cairo")

    @Test
    fun allDayUtcMidnight_mapsToSingleExactLocalDateInCairoWinterAndSummer() {
        // Winter (UTC+2)
        val winterDate = LocalDate.of(2026, 1, 15)
        val winterUtcBegin = winterDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val winterUtcEnd = winterDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        assertEquals(winterDate, CalendarWriteEngine.resolveAllDayUtcToLocalDate(winterUtcBegin))
        assertTrue(
            CalendarWriteEngine.allDayOverlapsLocalWindow(
                utcBeginMs = winterUtcBegin,
                utcEndMs = winterUtcEnd,
                windowStartDate = winterDate,
                windowEndDate = winterDate,
            ),
        )
        assertFalse(
            CalendarWriteEngine.allDayOverlapsLocalWindow(
                utcBeginMs = winterUtcBegin,
                utcEndMs = winterUtcEnd,
                windowStartDate = winterDate.minusDays(1),
                windowEndDate = winterDate.minusDays(1),
            ),
        )
        assertFalse(
            CalendarWriteEngine.allDayOverlapsLocalWindow(
                utcBeginMs = winterUtcBegin,
                utcEndMs = winterUtcEnd,
                windowStartDate = winterDate.plusDays(1),
                windowEndDate = winterDate.plusDays(1),
            ),
        )

        // Summer DST (UTC+3 in Africa/Cairo)
        val summerDate = LocalDate.of(2026, 7, 10)
        val summerUtcBegin = summerDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val summerUtcEnd = summerDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        assertEquals(summerDate, CalendarWriteEngine.resolveAllDayUtcToLocalDate(summerUtcBegin))
        assertTrue(
            CalendarWriteEngine.allDayOverlapsLocalWindow(
                utcBeginMs = summerUtcBegin,
                utcEndMs = summerUtcEnd,
                windowStartDate = summerDate,
                windowEndDate = summerDate,
            ),
        )
        assertFalse(
            CalendarWriteEngine.allDayOverlapsLocalWindow(
                utcBeginMs = summerUtcBegin,
                utcEndMs = summerUtcEnd,
                windowStartDate = summerDate.plusDays(1),
                windowEndDate = summerDate.plusDays(2),
            ),
        )

        val localSortMs = CalendarWriteEngine.allDayLocalSortMs(summerUtcBegin, cairo)
        assertEquals(summerDate, java.time.Instant.ofEpochMilli(localSortMs).atZone(cairo).toLocalDate())
    }

    @Test
    fun recurringEventInstanceKeys_areDistinctByBeginTimestamp() {
        val k1 = CalendarWriteEngine.buildEventInstanceKey(eventId = 42L, beginMs = 1_760_000_000_000L)
        val k2 = CalendarWriteEngine.buildEventInstanceKey(eventId = 42L, beginMs = 1_760_086_400_000L)
        assertNotEquals(k1, k2)
        assertEquals("42_1760000000000", k1)
    }

    @Test
    fun inferCalendarTag_neverDefaultsPrimaryOrNormalCalendarToIgnore() {
        assertEquals(
            CalendarRole.PERSONAL,
            CalendarWriteEngine.inferCalendarTag(displayName = "user@gmail.com", ownerAccount = "user@gmail.com", isPrimary = true),
        )
        assertEquals(
            CalendarRole.PERSONAL,
            CalendarWriteEngine.inferCalendarTag(displayName = "Life", ownerAccount = "user@gmail.com", isPrimary = false),
        )
        assertEquals(
            CalendarRole.DEEP_STUDY,
            CalendarWriteEngine.inferCalendarTag(displayName = "Exam Prep"),
        )
        assertEquals(
            CalendarRole.MANDATORY_CLASS,
            CalendarWriteEngine.inferCalendarTag(displayName = "University Lectures"),
        )
    }

    @Test
    fun holidayCalendarDetection_identifiesGoogleAndNamedHolidayCalendars() {
        assertTrue(CalendarWriteEngine.isHolidayCalendar("Holidays in Egypt", "en.eg#holiday@group.v.calendar.google.com"))
        assertTrue(CalendarWriteEngine.isHolidayCalendar("Public Holidays", "local"))
        assertTrue(CalendarWriteEngine.isHolidayCalendar("Holidays", "local"))
        assertFalse(CalendarWriteEngine.isHolidayCalendar("Study Schedule", "user@gmail.com"))
        assertEquals(
            CalendarRole.IGNORE,
            CalendarWriteEngine.inferCalendarTag("Holidays in Egypt", "en.eg#holiday@group.v.calendar.google.com"),
        )
    }
}

package com.habitat.companion.feature.tasks.calendar

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract
import com.habitat.companion.core.diag.HabitatDiag
import com.habitat.companion.feature.tasks.CalendarRole
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/** User preference for how linked Habitat-owned Calendar events react when a task completes. */
enum class CalendarCompletionBehavior(val label: String) {
    KEEP_CHECKED("Keep as \"✓ Title\""),
    REMOVE_FROM_CALENDAR("Remove from Calendar"),
    LEAVE_UNCHANGED("Leave unchanged"),
}

/**
 * Pure-JVM helpers + real `CalendarContract.Events` write/update/delete engine.
 * Guarantees:
 * - Writable calendars require `CALENDAR_ACCESS_LEVEL >= CAL_ACCESS_CONTRIBUTOR` and `VISIBLE == 1`.
 * - Stable calendar keys survive Phone ↔ Tablet sync and account re-syncs.
 * - `ALL_DAY = 1` events are converted strictly through UTC midnight (zero day-shift in `Africa/Cairo`).
 * - Edits/deletes ALWAYS verify Habitat ownership (`CUSTOM_APP_PACKAGE` + `linkedEventId`).
 * - Self-write timestamp window suppresses `ContentObserver` feedback loops.
 * - `originDeviceId` prevents duplicate Google Calendar inserts across Phone + Tablet.
 */
object CalendarWriteEngine {
    const val HABITAT_CUSTOM_APP_URI_PREFIX = "habitat://task/"
    const val SELF_WRITE_SUPPRESS_MS = 2_500L

    fun stableCalendarKey(
        accountName: String,
        ownerAccount: String,
        displayName: String,
    ): String = listOf(accountName, ownerAccount, displayName)
        .joinToString("|") { it.trim().lowercase(Locale.ROOT) }

    fun isWritableCalendar(accessLevel: Int, visible: Boolean): Boolean =
        visible && accessLevel >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR

    fun isGoogleBackedAccount(accountType: String): Boolean =
        accountType.equals("com.google", ignoreCase = true)

    fun isHolidayCalendar(displayName: String, ownerAccount: String = ""): Boolean {
        val lowerName = displayName.lowercase(Locale.ROOT)
        val lowerOwner = ownerAccount.lowercase(Locale.ROOT)
        return lowerOwner.contains("#holiday@group.v.calendar.google.com") ||
            lowerName.contains("holidays in") ||
            lowerName.contains("public holiday") ||
            lowerName == "holidays"
    }

    /**
     * Infers a sensible default tag for a newly discovered calendar.
     * NEVER silently assigns `CalendarRole.IGNORE` to a primary or normal user calendar.
     */
    fun inferCalendarTag(
        displayName: String,
        ownerAccount: String = "",
        isPrimary: Boolean = false,
    ): CalendarRole {
        if (isHolidayCalendar(displayName, ownerAccount)) return CalendarRole.IGNORE
        val lower = displayName.lowercase(Locale.ROOT)
        return when {
            lower.contains("study") || lower.contains("exam") || lower.contains("focus") ||
                lower.contains("prep") || lower.contains("revision") -> CalendarRole.DEEP_STUDY
            lower.contains("class") || lower.contains("lecture") || lower.contains("uni") ||
                lower.contains("course") || lower.contains("school") || lower.contains("lab") -> CalendarRole.MANDATORY_CLASS
            lower.contains("rest") || lower.contains("gym") || lower.contains("workout") ||
                lower.contains("recovery") -> CalendarRole.RECOVERY
            isPrimary -> CalendarRole.PERSONAL
            else -> CalendarRole.PERSONAL
        }
    }

    /** Stable identity for recurring instances so two occurrences never collide on `EVENT_ID` alone. */
    fun buildEventInstanceKey(eventId: Long, beginMs: Long): String = "${eventId}_$beginMs"

    /**
     * Converts an Android `ALL_DAY = 1` event boundary stored at UTC midnight to the exact
     * local [LocalDate] without shifting into yesterday/tomorrow in positive/negative UTC offsets.
     */
    fun resolveAllDayUtcToLocalDate(utcBeginMs: Long): LocalDate =
        Instant.ofEpochMilli(utcBeginMs).atZone(ZoneOffset.UTC).toLocalDate()

    /**
     * Returns whether an `ALL_DAY = 1` event spanning `[utcBeginMs, utcEndMs)` overlaps `[windowStartDate, windowEndDate]`
     * in calendar-date space (exclusive end, matching RFC 5545 / Android CalendarContract).
     */
    fun allDayOverlapsLocalWindow(
        utcBeginMs: Long,
        utcEndMs: Long,
        windowStartDate: LocalDate,
        windowEndDate: LocalDate,
    ): Boolean {
        val startDate = resolveAllDayUtcToLocalDate(utcBeginMs)
        val rawEndDate = resolveAllDayUtcToLocalDate(maxOf(utcEndMs, utcBeginMs + ONE_DAY_MS))
        val endExclusive = if (rawEndDate.isAfter(startDate)) rawEndDate else startDate.plusDays(1)
        val lastIncludedDate = endExclusive.minusDays(1)
        return !lastIncludedDate.isBefore(windowStartDate) && !startDate.isAfter(windowEndDate)
    }

    /** Local epoch millis for the start of an all-day event's UTC date mapped onto [zoneId]. */
    fun allDayLocalSortMs(utcBeginMs: Long, zoneId: ZoneId): Long =
        resolveAllDayUtcToLocalDate(utcBeginMs).atStartOfDay(zoneId).toInstant().toEpochMilli()

    /** UTC-midnight epoch ms for writing an `ALL_DAY = 1` event. */
    fun localDateToAllDayUtcMs(date: LocalDate): Long =
        date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    /** Computes UTC epoch ms for a timed task on [date] at [time] inside [zoneId]. */
    fun localDateTimeToUtcMs(date: LocalDate, time: LocalTime, zoneId: ZoneId): Long =
        date.atTime(time).atZone(zoneId).toInstant().toEpochMilli()

    fun buildHabitatAppUri(taskId: String): String = "$HABITAT_CUSTOM_APP_URI_PREFIX$taskId"

    /** Pure ownership guard: blocks editing or deleting any Calendar event not created by Habitat. */
    fun verifyHabitatOwnership(
        expectedLinkedEventId: Long?,
        targetEventId: Long,
        customAppPackage: String?,
        expectedAppPackage: String,
    ): Boolean {
        if (expectedLinkedEventId == null || expectedLinkedEventId <= 0L) return false
        if (expectedLinkedEventId != targetEventId) return false
        if (!customAppPackage.isNullOrBlank() && customAppPackage != expectedAppPackage) return false
        return true
    }

    /**
     * Prevents Phone + Tablet duplicate Calendar inserts for Google-backed synced calendars.
     * Non-originating devices display the synced event without creating a second copy.
     */
    fun shouldAutoInsertOnDevice(
        originDeviceId: String,
        localDeviceId: String,
        isGoogleBackedCalendar: Boolean,
        existingLinkedEventId: Long?,
    ): Boolean {
        if (existingLinkedEventId != null && existingLinkedEventId > 0L) return false
        if (!isGoogleBackedCalendar) return true
        if (originDeviceId.isBlank() || localDeviceId.isBlank()) return true
        return originDeviceId == localDeviceId
    }

    /** Returns true when a live CalendarContract `Instances` row should be deduped into an existing Habitat task. */
    fun shouldSuppressCalendarInstance(
        eventId: Long,
        customAppPackage: String?,
        customAppUri: String?,
        expectedAppPackage: String,
        linkedEventIds: Set<Long>,
        habitatTaskAppUris: Set<String>,
    ): Boolean {
        if (eventId > 0L && eventId in linkedEventIds) return true
        if (customAppPackage == expectedAppPackage && !customAppUri.isNullOrBlank() && customAppUri in habitatTaskAppUris) {
            return true
        }
        return false
    }

    /** Pure representation of a timed or all-day Habitat write into `CalendarContract.Events`. */
    data class EventWritePayload(
        val calendarId: Long,
        val title: String,
        val description: String,
        val startMsUtc: Long,
        val endMsUtc: Long,
        val isAllDay: Boolean,
        val eventTimezone: String,
        val customAppPackage: String,
        val customAppUri: String,
    )

    fun buildWritePayload(
        calendarId: Long,
        taskId: String,
        title: String,
        notes: String,
        dueDate: LocalDate,
        localTime: LocalTime?,
        durationMinutes: Int,
        zoneId: ZoneId,
        appPackage: String,
    ): EventWritePayload {
        val safeDuration = durationMinutes.coerceIn(5, 480)
        return if (localTime == null) {
            val utcStart = localDateToAllDayUtcMs(dueDate)
            EventWritePayload(
                calendarId = calendarId,
                title = title,
                description = notes,
                startMsUtc = utcStart,
                endMsUtc = utcStart + ONE_DAY_MS,
                isAllDay = true,
                eventTimezone = "UTC",
                customAppPackage = appPackage,
                customAppUri = buildHabitatAppUri(taskId),
            )
        } else {
            val startUtc = localDateTimeToUtcMs(dueDate, localTime, zoneId)
            val endUtc = startUtc + safeDuration * 60_000L
            EventWritePayload(
                calendarId = calendarId,
                title = title,
                description = notes,
                startMsUtc = startUtc,
                endMsUtc = endUtc,
                isAllDay = false,
                eventTimezone = zoneId.id,
                customAppPackage = appPackage,
                customAppUri = buildHabitatAppUri(taskId),
            )
        }
    }

    fun toContentValues(payload: EventWritePayload): ContentValues = ContentValues().apply {
        put(CalendarContract.Events.CALENDAR_ID, payload.calendarId)
        put(CalendarContract.Events.TITLE, payload.title)
        put(CalendarContract.Events.DESCRIPTION, payload.description)
        put(CalendarContract.Events.DTSTART, payload.startMsUtc)
        put(CalendarContract.Events.DTEND, payload.endMsUtc)
        put(CalendarContract.Events.ALL_DAY, if (payload.isAllDay) 1 else 0)
        put(CalendarContract.Events.EVENT_TIMEZONE, payload.eventTimezone)
        put(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_BUSY)
        put(CalendarContract.Events.CUSTOM_APP_PACKAGE, payload.customAppPackage)
        put(CalendarContract.Events.CUSTOM_APP_URI, payload.customAppUri)
    }

    fun formatCompletedTitle(title: String): String {
        val clean = title.trim()
        return if (clean.startsWith("✓ ")) clean else "✓ $clean"
    }

    private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L
}

/**
 * Pure-JVM guard suppressing `ContentObserver` reloads immediately after Habitat's own
 * `CalendarContract.Events` insert/update/delete calls.
 */
class CalendarSelfWriteGuard(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val suppressWindowMs: Long = CalendarWriteEngine.SELF_WRITE_SUPPRESS_MS,
) {
    @Volatile
    private var lastHabitatWriteMs: Long = 0L

    fun recordSelfWrite() {
        lastHabitatWriteMs = clockMs()
    }

    fun shouldSuppressObserverEvent(): Boolean {
        val last = lastHabitatWriteMs
        if (last <= 0L) return false
        return (clockMs() - last) in 0L..suppressWindowMs
    }

    fun lastWriteTimestampMs(): Long = lastHabitatWriteMs
}

/**
 * Real Android `CalendarContract.Events` writer (never writes to `Instances`).
 */
class CalendarContractWriter(
    private val context: Context,
    val selfWriteGuard: CalendarSelfWriteGuard = CalendarSelfWriteGuard(),
) {
    fun insertEvent(payload: CalendarWriteEngine.EventWritePayload): Long? = try {
        val values = CalendarWriteEngine.toContentValues(payload)
        selfWriteGuard.recordSelfWrite()
        val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
        val id = uri?.lastPathSegment?.toLongOrNull()
        if (id != null && id > 0L) {
            HabitatDiag.log("CAL_WRITE", "Inserted event id=$id cal=${payload.calendarId} allDay=${payload.isAllDay}")
        }
        id
    } catch (se: SecurityException) {
        HabitatDiag.log("CAL_WRITE", "insertEvent SecurityException: ${se.message}")
        null
    } catch (t: Throwable) {
        HabitatDiag.log("CAL_WRITE", "insertEvent failed: ${t.javaClass.simpleName}: ${t.message}")
        null
    }

    fun updateEventIfOwned(
        linkedEventId: Long?,
        targetEventId: Long,
        payload: CalendarWriteEngine.EventWritePayload,
    ): Boolean {
        val existingPkg = readCustomAppPackage(targetEventId)
        if (!CalendarWriteEngine.verifyHabitatOwnership(
                expectedLinkedEventId = linkedEventId,
                targetEventId = targetEventId,
                customAppPackage = existingPkg,
                expectedAppPackage = context.packageName,
            )
        ) {
            HabitatDiag.log("CAL_WRITE", "Blocked update on non-Habitat event id=$targetEventId")
            return false
        }
        return try {
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, targetEventId)
            val values = CalendarWriteEngine.toContentValues(payload)
            selfWriteGuard.recordSelfWrite()
            val updated = context.contentResolver.update(uri, values, null, null)
            updated > 0
        } catch (se: SecurityException) {
            HabitatDiag.log("CAL_WRITE", "updateEvent SecurityException: ${se.message}")
            false
        } catch (t: Throwable) {
            HabitatDiag.log("CAL_WRITE", "updateEvent failed: ${t.javaClass.simpleName}: ${t.message}")
            false
        }
    }

    fun deleteEventIfOwned(
        linkedEventId: Long?,
        targetEventId: Long,
    ): Boolean {
        val existingPkg = readCustomAppPackage(targetEventId)
        if (!CalendarWriteEngine.verifyHabitatOwnership(
                expectedLinkedEventId = linkedEventId,
                targetEventId = targetEventId,
                customAppPackage = existingPkg,
                expectedAppPackage = context.packageName,
            )
        ) {
            HabitatDiag.log("CAL_WRITE", "Blocked delete on non-Habitat event id=$targetEventId")
            return false
        }
        return try {
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, targetEventId)
            selfWriteGuard.recordSelfWrite()
            val deleted = context.contentResolver.delete(uri, null, null)
            deleted > 0
        } catch (se: SecurityException) {
            HabitatDiag.log("CAL_WRITE", "deleteEvent SecurityException: ${se.message}")
            false
        } catch (t: Throwable) {
            HabitatDiag.log("CAL_WRITE", "deleteEvent failed: ${t.javaClass.simpleName}: ${t.message}")
            false
        }
    }

    private fun readCustomAppPackage(eventId: Long): String? = try {
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
        context.contentResolver.query(
            uri,
            arrayOf(CalendarContract.Events.CUSTOM_APP_PACKAGE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (_: SecurityException) {
        null
    } catch (_: Throwable) {
        null
    }
}

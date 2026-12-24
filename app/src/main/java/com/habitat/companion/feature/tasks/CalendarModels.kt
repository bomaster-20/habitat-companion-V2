package com.habitat.companion.feature.tasks

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.habitat.companion.feature.tasks.calendar.CalendarCompletionBehavior
import com.habitat.companion.feature.tasks.calendar.CalendarWriteEngine
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class CalendarLinkStatus(val label: String) {
    LINKED("Connected"),
    MOCK_LINKED("Mock Linked"),
    DISCONNECTED("Disconnected"),
    PERMISSION_NEEDED("Permission Needed"),
}

enum class CalendarRole(val label: String, val shortLabel: String) {
    DEEP_STUDY("Study", "Study"),
    MANDATORY_CLASS("Class", "Class"),
    PERSONAL("Personal", "Personal"),
    RECOVERY("Recovery", "Recovery"),
    IGNORE("Ignore", "Ignore"),
}

enum class CalendarWeekLoad(val label: String, val weeklyStudyMinutes: Int) {
    LIGHT("Light 8h", 480),
    NORMAL("Normal 16h", 960),
    EXAM_CRUNCH("Exam Crunch 30h", 1800),
}

@Immutable
data class CalendarChannel(
    val id: String,
    val name: String,
    val role: CalendarRole,
    val colorHex: Long,
    val enabled: Boolean = true,
    val accountName: String = "",
    val accountType: String = "",
    val ownerAccount: String = "",
    val stableKey: String = id,
    val isPrimary: Boolean = false,
    val isHoliday: Boolean = false,
    val isSyncEnabled: Boolean = true,
    val accessLevel: Int = 0,
    val isWritable: Boolean = false,
    val eventCountInWindow: Int = 0,
) {
    val isGoogleBacked: Boolean
        get() = CalendarWriteEngine.isGoogleBackedAccount(accountType)
}

@Immutable
data class CalendarEventItem(
    val id: String,
    val title: String,
    val calendarId: String,
    val timeLabel: String,
    val durationMinutes: Int,
    val role: CalendarRole,
    val isNextUp: Boolean = false,
    val isFreeGap: Boolean = false,
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val rawEventId: Long = 0L,
    val calendarName: String = "",
    val colorHex: Long = 0xFF7FD1AEL,
    val isAllDay: Boolean = false,
    val description: String = "",
    val location: String = "",
    val selfAttendeeStatus: Int = 0,
    val customAppPackage: String = "",
    val customAppUri: String = "",
    val localDateIso: String = "",
)

@Immutable
data class CalendarAutomationConfig(
    val autoArmUpNext: Boolean = true,
    val scaleBossWithSchedule: Boolean = true,
    val suggestFreeGapSprints: Boolean = true,
    val timezoneId: String = ZoneId.systemDefault().id,
    val dayRolloverHour: Int = 4,
)

@Immutable
data class PersistedCalendarPrefs(
    val hasExplicitSelection: Boolean = false,
    val selectedCalendarIds: Set<String> = emptySet(),
    val selectedCalendarKeys: Set<String> = emptySet(),
    val channelRoles: Map<String, CalendarRole> = emptyMap(),
    val channelRolesByKey: Map<String, CalendarRole> = emptyMap(),
    val autoArmUpNext: Boolean = true,
    val scaleBossWithSchedule: Boolean = true,
    val suggestFreeGapSprints: Boolean = true,
    val dayRolloverHour: Int = 4,
    val filterWithEventsOnly: Boolean = false,
    val filterHideHolidays: Boolean = true,
    val filterHideAllDay: Boolean = false,
    val filterHideDeclined: Boolean = true,
    val showHiddenCalendars: Boolean = false,
    val syncWindowDays: Int = 14,
    val writeTasksToCalendar: Boolean = true,
    val defaultWriteCalendarKey: String = "",
    val completionBehavior: CalendarCompletionBehavior = CalendarCompletionBehavior.KEEP_CHECKED,
    val hideAccountEmails: Boolean = false,
)

enum class CalendarEventTemporalStatus(val label: String) {
    LIVE_NOW("Live now"),
    UPCOMING("Upcoming"),
    DONE("Done"),
}

/** Pure-JVM temporal classifier for Calendar events (all-day events stay active throughout their day). */
fun classifyCalendarEventStatus(
    startMs: Long,
    endMs: Long,
    nowMs: Long,
    isAllDay: Boolean = false,
): CalendarEventTemporalStatus = when {
    startMs <= 0L || endMs <= 0L -> CalendarEventTemporalStatus.UPCOMING
    isAllDay && nowMs in startMs..endMs -> CalendarEventTemporalStatus.UPCOMING
    nowMs in startMs..endMs -> CalendarEventTemporalStatus.LIVE_NOW
    nowMs > endMs -> CalendarEventTemporalStatus.DONE
    else -> CalendarEventTemporalStatus.UPCOMING
}

/** Concise plain-English countdown label for an event relative to [nowMs]. */
fun formatRelativeStartLabel(
    startMs: Long,
    endMs: Long,
    nowMs: Long,
    isAllDay: Boolean = false,
): String {
    if (isAllDay) return if (nowMs > endMs) "Done" else "All day"
    return when (classifyCalendarEventStatus(startMs, endMs, nowMs, isAllDay)) {
        CalendarEventTemporalStatus.LIVE_NOW -> "Live now"
        CalendarEventTemporalStatus.DONE -> "Done"
        CalendarEventTemporalStatus.UPCOMING -> {
            val minsUntil = ((startMs - nowMs) / 60_000L).coerceAtLeast(1L)
            when {
                minsUntil < 60L -> "Starts in ${minsUntil}m"
                minsUntil < 24L * 60L -> {
                    val h = minsUntil / 60L
                    val m = minsUntil % 60L
                    if (m == 0L) "In ${h}h" else "In ${h}h ${m}m"
                }
                else -> "Upcoming"
            }
        }
    }
}

/** Privacy helper hiding account emails when the user enables "Hide account emails". */
fun maskAccountEmail(raw: String, hideEmails: Boolean): String {
    val trimmed = raw.trim()
    if (!hideEmails || trimmed.isEmpty()) return trimmed
    val atIdx = trimmed.indexOf('@')
    if (atIdx <= 0) return "Account hidden"
    val firstChar = trimmed.first()
    val domain = trimmed.substring(atIdx + 1)
    return "$firstChar•••@$domain"
}

@Immutable
data class CalendarSnapshot(
    val status: CalendarLinkStatus = CalendarLinkStatus.DISCONNECTED,
    val weekLoad: CalendarWeekLoad = CalendarWeekLoad.NORMAL,
    val channels: List<CalendarChannel> = emptyList(),
    val agenda: List<CalendarEventItem> = emptyList(),
    val automation: CalendarAutomationConfig = CalendarAutomationConfig(),
    val bonusStudyMinutes: Int = 0,
    val measuredWeeklyStudyMinutes: Int? = null,
    val lastSyncedLabel: String = "",
    val statusMessage: String = "",
    val filterWithEventsOnly: Boolean = false,
    val filterHideHolidays: Boolean = true,
    val filterHideAllDay: Boolean = false,
    val filterHideDeclined: Boolean = true,
    val showHiddenCalendars: Boolean = false,
    val syncWindowDays: Int = 14,
    val writeTasksToCalendar: Boolean = true,
    val defaultWriteCalendarKey: String = "",
    val completionBehavior: CalendarCompletionBehavior = CalendarCompletionBehavior.KEEP_CHECKED,
    val hasWritePermission: Boolean = false,
    val hideAccountEmails: Boolean = false,
) {
    val isLinked: Boolean
        get() = status == CalendarLinkStatus.LINKED || status == CalendarLinkStatus.MOCK_LINKED

    val scheduledWeeklyStudyMinutes: Int
        get() = when (status) {
            CalendarLinkStatus.LINKED -> ((measuredWeeklyStudyMinutes ?: 0) + bonusStudyMinutes).coerceAtLeast(0)
            CalendarLinkStatus.MOCK_LINKED -> (weekLoad.weeklyStudyMinutes + bonusStudyMinutes).coerceAtLeast(0)
            else -> 0
        }

    val writableChannels: List<CalendarChannel>
        get() = channels.filter { it.isWritable }

    val resolvedDefaultWriteChannel: CalendarChannel?
        get() = writableChannels.firstOrNull { it.stableKey == defaultWriteCalendarKey }
            ?: writableChannels.firstOrNull { it.isPrimary && !it.isHoliday }
            ?: writableChannels.firstOrNull { !it.isHoliday }
            ?: writableChannels.firstOrNull()

    val upNextEvent: CalendarEventItem?
        get() = if (isLinked) {
            agenda.firstOrNull { it.isNextUp && !it.isFreeGap && it.role != CalendarRole.IGNORE }
                ?: agenda.firstOrNull { !it.isFreeGap && it.role != CalendarRole.IGNORE }
        } else null

    val freeGapEvent: CalendarEventItem?
        get() = if (isLinked) {
            agenda.firstOrNull { it.isFreeGap }
        } else null
}

/** Repository seam backed by [AndroidCalendarRepository] or [NoOpCalendarRepository]. */
interface CalendarRepository {
    fun loadSnapshot(weekLoad: CalendarWeekLoad): CalendarSnapshot
    fun hasReadPermission(): Boolean = false
    fun hasWritePermission(): Boolean = false
    fun loadPrefs(): PersistedCalendarPrefs = PersistedCalendarPrefs()
    fun savePrefs(prefs: PersistedCalendarPrefs) {}
    fun loadDeviceSnapshot(): CalendarSnapshot = loadSnapshot(CalendarWeekLoad.NORMAL)
}

/** Offline no-op calendar source used only for previews / unit tests without Context. */
object NoOpCalendarRepository : CalendarRepository {
    override fun loadSnapshot(weekLoad: CalendarWeekLoad): CalendarSnapshot = CalendarSnapshot(
        status = CalendarLinkStatus.DISCONNECTED,
        weekLoad = weekLoad,
        channels = emptyList(),
        agenda = emptyList(),
    )
}

/**
 * Permission-gated device calendar repository backed strictly by Android's [CalendarContract].
 * - Full `Calendars` projection with stable key persistence (`accountName|ownerAccount|displayName`)
 * - Proper `ALL_DAY = 1` UTC-midnight date mapping (no spillover in `Africa/Cairo`)
 * - Distinct `(EVENT_ID, BEGIN)` instance keys for recurring events
 * - `DELETED = 1` exclusion & optional declined-event filtering
 * - Pre-built `Map<String, CalendarChannel>` (zero N+1 queries)
 * - Writable calendar detection (`CAL_ACCESS_CONTRIBUTOR` + `VISIBLE == 1`)
 */
class AndroidCalendarRepository(
    private val context: Context,
) : CalendarRepository {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun hasReadPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR,
        ) == PackageManager.PERMISSION_GRANTED

    override fun hasWritePermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CALENDAR,
        ) == PackageManager.PERMISSION_GRANTED

    override fun loadPrefs(): PersistedCalendarPrefs {
        val hasExplicit = prefs.getBoolean(KEY_HAS_EXPLICIT_SELECTION, false)
        val selectedIds = prefs.getStringSet(KEY_SELECTED_IDS, emptySet())?.toSet() ?: emptySet()
        val selectedKeys = prefs.getStringSet(KEY_SELECTED_KEYS, emptySet())?.toSet() ?: emptySet()
        val rolesById = parseRoles(prefs.getString(KEY_CHANNEL_ROLES, null))
        val rolesByKey = parseRoles(prefs.getString(KEY_CHANNEL_ROLES_BY_KEY, null))
        val behaviorRaw = prefs.getString(KEY_COMPLETION_BEHAVIOR, null)
        val behavior = CalendarCompletionBehavior.entries.firstOrNull { it.name == behaviorRaw }
            ?: CalendarCompletionBehavior.KEEP_CHECKED
        val windowDays = prefs.getInt(KEY_SYNC_WINDOW_DAYS, 14).let {
            if (it in ALLOWED_SYNC_WINDOWS) it else 14
        }
        return PersistedCalendarPrefs(
            hasExplicitSelection = hasExplicit,
            selectedCalendarIds = selectedIds,
            selectedCalendarKeys = selectedKeys,
            channelRoles = rolesById,
            channelRolesByKey = rolesByKey,
            autoArmUpNext = prefs.getBoolean(KEY_AUTO_ARM, true),
            scaleBossWithSchedule = prefs.getBoolean(KEY_SCALE_BOSS, true),
            suggestFreeGapSprints = prefs.getBoolean(KEY_SUGGEST_GAP, true),
            dayRolloverHour = prefs.getInt(KEY_ROLLOVER_HOUR, 4).coerceIn(0, 6),
            filterWithEventsOnly = prefs.getBoolean(KEY_FILTER_WITH_EVENTS, false),
            filterHideHolidays = prefs.getBoolean(KEY_FILTER_HIDE_HOLIDAYS, true),
            filterHideAllDay = prefs.getBoolean(KEY_FILTER_HIDE_ALL_DAY, false),
            filterHideDeclined = prefs.getBoolean(KEY_FILTER_HIDE_DECLINED, true),
            showHiddenCalendars = prefs.getBoolean(KEY_SHOW_HIDDEN_CALENDARS, false),
            syncWindowDays = windowDays,
            writeTasksToCalendar = prefs.getBoolean(KEY_WRITE_TASKS_TO_CALENDAR, true),
            defaultWriteCalendarKey = prefs.getString(KEY_DEFAULT_WRITE_CALENDAR_KEY, "").orEmpty(),
            completionBehavior = behavior,
            hideAccountEmails = prefs.getBoolean(KEY_HIDE_ACCOUNT_EMAILS, false),
        )
    }

    override fun savePrefs(prefs: PersistedCalendarPrefs) {
        this.prefs.edit()
            .putBoolean(KEY_HAS_EXPLICIT_SELECTION, prefs.hasExplicitSelection)
            .putStringSet(KEY_SELECTED_IDS, prefs.selectedCalendarIds)
            .putStringSet(KEY_SELECTED_KEYS, prefs.selectedCalendarKeys)
            .putString(KEY_CHANNEL_ROLES, encodeRoles(prefs.channelRoles))
            .putString(KEY_CHANNEL_ROLES_BY_KEY, encodeRoles(prefs.channelRolesByKey))
            .putBoolean(KEY_AUTO_ARM, prefs.autoArmUpNext)
            .putBoolean(KEY_SCALE_BOSS, prefs.scaleBossWithSchedule)
            .putBoolean(KEY_SUGGEST_GAP, prefs.suggestFreeGapSprints)
            .putInt(KEY_ROLLOVER_HOUR, prefs.dayRolloverHour.coerceIn(0, 6))
            .putBoolean(KEY_FILTER_WITH_EVENTS, prefs.filterWithEventsOnly)
            .putBoolean(KEY_FILTER_HIDE_HOLIDAYS, prefs.filterHideHolidays)
            .putBoolean(KEY_FILTER_HIDE_ALL_DAY, prefs.filterHideAllDay)
            .putBoolean(KEY_FILTER_HIDE_DECLINED, prefs.filterHideDeclined)
            .putBoolean(KEY_SHOW_HIDDEN_CALENDARS, prefs.showHiddenCalendars)
            .putInt(KEY_SYNC_WINDOW_DAYS, prefs.syncWindowDays.let { if (it in ALLOWED_SYNC_WINDOWS) it else 14 })
            .putBoolean(KEY_WRITE_TASKS_TO_CALENDAR, prefs.writeTasksToCalendar)
            .putString(KEY_DEFAULT_WRITE_CALENDAR_KEY, prefs.defaultWriteCalendarKey)
            .putString(KEY_COMPLETION_BEHAVIOR, prefs.completionBehavior.name)
            .putBoolean(KEY_HIDE_ACCOUNT_EMAILS, prefs.hideAccountEmails)
            .apply()
    }

    override fun loadSnapshot(weekLoad: CalendarWeekLoad): CalendarSnapshot =
        loadDeviceSnapshot().copy(weekLoad = weekLoad)

    override fun loadDeviceSnapshot(): CalendarSnapshot {
        val saved = loadPrefs()
        val zone = ZoneId.systemDefault()
        val writePerm = hasWritePermission()
        val automation = CalendarAutomationConfig(
            autoArmUpNext = saved.autoArmUpNext,
            scaleBossWithSchedule = saved.scaleBossWithSchedule,
            suggestFreeGapSprints = saved.suggestFreeGapSprints,
            timezoneId = zone.id,
            dayRolloverHour = saved.dayRolloverHour,
        )

        if (!hasReadPermission()) {
            return CalendarSnapshot(
                status = CalendarLinkStatus.PERMISSION_NEEDED,
                channels = emptyList(),
                agenda = emptyList(),
                automation = automation,
                measuredWeeklyStudyMinutes = 0,
                statusMessage = "Allow Calendar access to show your device events.",
                filterWithEventsOnly = saved.filterWithEventsOnly,
                filterHideHolidays = saved.filterHideHolidays,
                filterHideAllDay = saved.filterHideAllDay,
                filterHideDeclined = saved.filterHideDeclined,
                showHiddenCalendars = saved.showHiddenCalendars,
                syncWindowDays = saved.syncWindowDays,
                writeTasksToCalendar = saved.writeTasksToCalendar,
                defaultWriteCalendarKey = saved.defaultWriteCalendarKey,
                completionBehavior = saved.completionBehavior,
                hasWritePermission = writePerm,
                hideAccountEmails = saved.hideAccountEmails,
            )
        }

        return try {
            val rawChannels = queryDeviceCalendars(saved)
            val channelsById = HashMap<String, CalendarChannel>(rawChannels.size)
            for (ch in rawChannels) channelsById[ch.id] = ch

            val (agenda, countsByCalId) = queryWindowInstances(
                channelsById = channelsById,
                windowDays = saved.syncWindowDays,
                hideAllDay = saved.filterHideAllDay,
                hideHolidays = saved.filterHideHolidays,
                hideDeclined = saved.filterHideDeclined,
                zone = zone,
            )
            val channelsWithCounts = rawChannels.map { ch ->
                ch.copy(eventCountInWindow = countsByCalId[ch.id] ?: 0)
            }

            val enabledCount = channelsWithCounts.count { it.enabled }
            val sevenDayCutoff = System.currentTimeMillis() + 7L * ONE_DAY_MS
            val weeklyStudyMinutes = agenda
                .filter {
                    it.startMs <= sevenDayCutoff &&
                        (it.role == CalendarRole.DEEP_STUDY || it.role == CalendarRole.MANDATORY_CLASS)
                }
                .sumOf { it.durationMinutes }

            val timeStamp = Instant.ofEpochMilli(System.currentTimeMillis()).atZone(zone).toLocalTime().format(CAL_TIME_FMT)
            val statusMsg = when {
                channelsWithCounts.isEmpty() -> "0 calendars found on this device."
                enabledCount == 0 -> "All ${channelsWithCounts.size} calendars are hidden in Sources."
                agenda.isEmpty() -> "No events in the next ${windowLabel(saved.syncWindowDays)}."
                else -> "${agenda.size} event(s) · $enabledCount/${channelsWithCounts.size} calendars on"
            }

            CalendarSnapshot(
                status = CalendarLinkStatus.LINKED,
                channels = channelsWithCounts,
                agenda = agenda,
                automation = automation,
                measuredWeeklyStudyMinutes = weeklyStudyMinutes,
                lastSyncedLabel = "Synced $timeStamp",
                statusMessage = statusMsg,
                filterWithEventsOnly = saved.filterWithEventsOnly,
                filterHideHolidays = saved.filterHideHolidays,
                filterHideAllDay = saved.filterHideAllDay,
                filterHideDeclined = saved.filterHideDeclined,
                showHiddenCalendars = saved.showHiddenCalendars,
                syncWindowDays = saved.syncWindowDays,
                writeTasksToCalendar = saved.writeTasksToCalendar,
                defaultWriteCalendarKey = saved.defaultWriteCalendarKey,
                completionBehavior = saved.completionBehavior,
                hasWritePermission = writePerm,
                hideAccountEmails = saved.hideAccountEmails,
            )
        } catch (_: SecurityException) {
            CalendarSnapshot(
                status = CalendarLinkStatus.PERMISSION_NEEDED,
                channels = emptyList(),
                agenda = emptyList(),
                automation = automation,
                measuredWeeklyStudyMinutes = 0,
                statusMessage = "Calendar permission was revoked.",
                filterWithEventsOnly = saved.filterWithEventsOnly,
                filterHideHolidays = saved.filterHideHolidays,
                filterHideAllDay = saved.filterHideAllDay,
                filterHideDeclined = saved.filterHideDeclined,
                showHiddenCalendars = saved.showHiddenCalendars,
                syncWindowDays = saved.syncWindowDays,
                writeTasksToCalendar = saved.writeTasksToCalendar,
                defaultWriteCalendarKey = saved.defaultWriteCalendarKey,
                completionBehavior = saved.completionBehavior,
                hasWritePermission = writePerm,
            )
        } catch (e: Exception) {
            CalendarSnapshot(
                status = CalendarLinkStatus.DISCONNECTED,
                channels = emptyList(),
                agenda = emptyList(),
                automation = automation,
                measuredWeeklyStudyMinutes = 0,
                statusMessage = "Unable to read calendars: ${e.message ?: "provider error"}",
                filterWithEventsOnly = saved.filterWithEventsOnly,
                filterHideHolidays = saved.filterHideHolidays,
                filterHideAllDay = saved.filterHideAllDay,
                filterHideDeclined = saved.filterHideDeclined,
                showHiddenCalendars = saved.showHiddenCalendars,
                syncWindowDays = saved.syncWindowDays,
                writeTasksToCalendar = saved.writeTasksToCalendar,
                defaultWriteCalendarKey = saved.defaultWriteCalendarKey,
                completionBehavior = saved.completionBehavior,
                hasWritePermission = writePerm,
            )
        }
    }

    private fun queryDeviceCalendars(saved: PersistedCalendarPrefs): List<CalendarChannel> {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.VISIBLE,
            CalendarContract.Calendars.SYNC_EVENTS,
            CalendarContract.Calendars.OWNER_ACCOUNT,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
        )
        val result = ArrayList<CalendarChannel>()
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            null,
            null,
            "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} COLLATE NOCASE ASC",
        )?.use { cursor ->
            val idxId = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
            val idxName = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
            val idxAccount = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
            val idxAccountType = cursor.getColumnIndex(CalendarContract.Calendars.ACCOUNT_TYPE)
            val idxColor = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_COLOR)
            val idxVisible = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.VISIBLE)
            val idxSync = cursor.getColumnIndex(CalendarContract.Calendars.SYNC_EVENTS)
            val idxOwner = cursor.getColumnIndex(CalendarContract.Calendars.OWNER_ACCOUNT)
            val idxPrimary = cursor.getColumnIndex(CalendarContract.Calendars.IS_PRIMARY)
            val idxAccess = cursor.getColumnIndex(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idxId).toString()
                val name = cursor.getString(idxName)?.takeIf { it.isNotBlank() } ?: "Calendar $id"
                val account = cursor.getString(idxAccount).orEmpty()
                val accountType = if (idxAccountType >= 0) cursor.getString(idxAccountType).orEmpty() else ""
                val owner = if (idxOwner >= 0) cursor.getString(idxOwner).orEmpty() else ""
                val isPrimary = idxPrimary >= 0 && cursor.getInt(idxPrimary) != 0
                val isSync = if (idxSync >= 0) cursor.getInt(idxSync) != 0 else true
                val accessLevel = if (idxAccess >= 0) cursor.getInt(idxAccess) else 0
                val visible = cursor.getInt(idxVisible) != 0
                val rawColor = cursor.getInt(idxColor).toLong() and 0xFFFFFFFFL
                val colorHex = if (rawColor == 0L) 0xFF7FD1AEL else (rawColor or 0xFF000000L)
                val stableKey = CalendarWriteEngine.stableCalendarKey(account, owner, name)
                val isHoliday = CalendarWriteEngine.isHolidayCalendar(name, owner)

                val enabled = if (saved.hasExplicitSelection) {
                    when {
                        saved.selectedCalendarKeys.isNotEmpty() -> stableKey in saved.selectedCalendarKeys
                        else -> id in saved.selectedCalendarIds
                    }
                } else {
                    visible && !(saved.filterHideHolidays && isHoliday)
                }

                // Always resolve persisted tag live by stable key, falling back to legacy ID, then smart default.
                val role = saved.channelRolesByKey[stableKey]
                    ?: saved.channelRoles[id]
                    ?: CalendarWriteEngine.inferCalendarTag(name, owner, isPrimary)

                result.add(
                    CalendarChannel(
                        id = id,
                        name = name,
                        role = role,
                        colorHex = colorHex,
                        enabled = enabled,
                        accountName = account,
                        accountType = accountType,
                        ownerAccount = owner,
                        stableKey = stableKey,
                        isPrimary = isPrimary,
                        isHoliday = isHoliday,
                        isSyncEnabled = isSync,
                        accessLevel = accessLevel,
                        isWritable = CalendarWriteEngine.isWritableCalendar(accessLevel, visible),
                    ),
                )
            }
        }
        return result
    }

    private fun queryWindowInstances(
        channelsById: Map<String, CalendarChannel>,
        windowDays: Int,
        hideAllDay: Boolean,
        hideHolidays: Boolean,
        hideDeclined: Boolean,
        zone: ZoneId,
    ): Pair<List<CalendarEventItem>, Map<String, Int>> {
        val today = LocalDate.now(zone)
        val endDate = today.plusDays((windowDays - 1).coerceAtLeast(0).toLong())
        val localWindowStartMs = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val localWindowEndMs = endDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        // Expand query bounds by ±1 day strictly to capture UTC-midnight ALL_DAY events cleanly.
        val queryStartMs = localWindowStartMs - ONE_DAY_MS
        val queryEndMs = localWindowEndMs + ONE_DAY_MS
        val builder: Uri.Builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, queryStartMs)
        ContentUris.appendId(builder, queryEndMs)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances._ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.SELF_ATTENDEE_STATUS,
            CalendarContract.Instances.AVAILABILITY,
            CalendarContract.Instances.EVENT_COLOR,
            CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.CUSTOM_APP_PACKAGE,
            CalendarContract.Instances.CUSTOM_APP_URI,
            CalendarContract.Events.DELETED,
        )

        val countsByCalId = HashMap<String, Int>()
        val events = ArrayList<CalendarEventItem>()
        val seenKeys = HashSet<String>()
        val tomorrow = today.plusDays(1)
        val nowMs = System.currentTimeMillis()

        context.contentResolver.query(
            builder.build(),
            projection,
            null,
            null,
            "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { cursor ->
            val idxEventId = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
            val idxCalId = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID)
            val idxTitle = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
            val idxBegin = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
            val idxEnd = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
            val idxAllDay = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
            val idxDesc = cursor.getColumnIndex(CalendarContract.Instances.DESCRIPTION)
            val idxLoc = cursor.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)
            val idxStatus = cursor.getColumnIndex(CalendarContract.Instances.SELF_ATTENDEE_STATUS)
            val idxDisplayColor = cursor.getColumnIndex(CalendarContract.Instances.DISPLAY_COLOR)
            val idxEventColor = cursor.getColumnIndex(CalendarContract.Instances.EVENT_COLOR)
            val idxAppPkg = cursor.getColumnIndex(CalendarContract.Instances.CUSTOM_APP_PACKAGE)
            val idxAppUri = cursor.getColumnIndex(CalendarContract.Instances.CUSTOM_APP_URI)
            val idxDeleted = cursor.getColumnIndex(CalendarContract.Events.DELETED)

            while (cursor.moveToNext() && events.size < MAX_WINDOW_EVENTS) {
                if (idxDeleted >= 0 && cursor.getInt(idxDeleted) != 0) continue

                val calId = cursor.getLong(idxCalId).toString()
                val channel = channelsById[calId] ?: continue

                val isAllDay = cursor.getInt(idxAllDay) != 0
                val begin = cursor.getLong(idxBegin)
                val end = cursor.getLong(idxEnd)
                if (end < begin) continue

                val attendeeStatus = if (idxStatus >= 0) cursor.getInt(idxStatus) else 0
                if (hideDeclined && attendeeStatus == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue

                val localDate: LocalDate
                val sortStartMs: Long
                val sortEndMs: Long
                if (isAllDay) {
                    if (!CalendarWriteEngine.allDayOverlapsLocalWindow(begin, end, today, endDate)) continue
                    val rawDate = CalendarWriteEngine.resolveAllDayUtcToLocalDate(begin)
                    localDate = if (rawDate.isBefore(today)) today else rawDate
                    sortStartMs = localDate.atStartOfDay(zone).toInstant().toEpochMilli()
                    sortEndMs = localDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                } else {
                    if (end <= localWindowStartMs || begin >= localWindowEndMs) continue
                    val zonedStart = Instant.ofEpochMilli(begin).atZone(zone)
                    localDate = zonedStart.toLocalDate()
                    sortStartMs = begin
                    sortEndMs = maxOf(end, begin + 60_000L)
                }

                // Count valid events in window per calendar BEFORE hide/enabled filters so Sources shows truth.
                countsByCalId[calId] = (countsByCalId[calId] ?: 0) + 1

                if (!channel.enabled) continue
                if (hideHolidays && channel.isHoliday) continue
                if (hideAllDay && isAllDay) continue

                val rawEventId = cursor.getLong(idxEventId)
                val instanceKey = CalendarWriteEngine.buildEventInstanceKey(rawEventId, begin)
                if (!seenKeys.add(instanceKey)) continue

                val title = cursor.getString(idxTitle)?.takeIf { it.isNotBlank() } ?: "Untitled event"
                val durationMinutes = if (isAllDay) {
                    60
                } else {
                    ((sortEndMs - sortStartMs) / 60_000L).toInt().coerceAtLeast(1)
                }
                val timeLabel = formatEventTimeLabel(
                    localDate = localDate,
                    today = today,
                    tomorrow = tomorrow,
                    startMs = sortStartMs,
                    endMs = sortEndMs,
                    isAllDay = isAllDay,
                    zone = zone,
                )
                val rawColorInt = when {
                    idxDisplayColor >= 0 && !cursor.isNull(idxDisplayColor) -> cursor.getInt(idxDisplayColor)
                    idxEventColor >= 0 && !cursor.isNull(idxEventColor) -> cursor.getInt(idxEventColor)
                    else -> 0
                }
                val resolvedColorHex = if (rawColorInt != 0) {
                    (rawColorInt.toLong() and 0xFFFFFFFFL) or 0xFF000000L
                } else {
                    channel.colorHex
                }

                events.add(
                    CalendarEventItem(
                        id = instanceKey,
                        title = title,
                        calendarId = calId,
                        timeLabel = timeLabel,
                        durationMinutes = durationMinutes,
                        role = channel.role,
                        startMs = sortStartMs,
                        endMs = sortEndMs,
                        rawEventId = rawEventId,
                        calendarName = channel.name,
                        colorHex = resolvedColorHex,
                        isAllDay = isAllDay,
                        description = if (idxDesc >= 0) cursor.getString(idxDesc).orEmpty() else "",
                        location = if (idxLoc >= 0) cursor.getString(idxLoc).orEmpty() else "",
                        selfAttendeeStatus = attendeeStatus,
                        customAppPackage = if (idxAppPkg >= 0) cursor.getString(idxAppPkg).orEmpty() else "",
                        customAppUri = if (idxAppUri >= 0) cursor.getString(idxAppUri).orEmpty() else "",
                        localDateIso = localDate.toString(),
                    ),
                )
            }
        }

        val sorted = events.sortedWith(compareBy({ it.startMs }, { it.title.lowercase(Locale.ROOT) }))
        val firstActionableIdx = sorted.indexOfFirst { it.role != CalendarRole.IGNORE && it.endMs >= nowMs }
        val finalEvents = if (firstActionableIdx >= 0) {
            sorted.mapIndexed { idx, item -> item.copy(isNextUp = idx == firstActionableIdx) }
        } else {
            sorted
        }
        return finalEvents to countsByCalId
    }

    private fun formatEventTimeLabel(
        localDate: LocalDate,
        today: LocalDate,
        tomorrow: LocalDate,
        startMs: Long,
        endMs: Long,
        isAllDay: Boolean,
        zone: ZoneId,
    ): String {
        val dayPrefix = when (localDate) {
            today -> ""
            tomorrow -> "Tomorrow · "
            else -> "${localDate.format(CAL_DAY_PREFIX_FMT)} · "
        }
        if (isAllDay) return "${dayPrefix}All day".trim()
        val s = Instant.ofEpochMilli(startMs).atZone(zone).toLocalTime().format(CAL_CLOCK_FMT)
        val e = Instant.ofEpochMilli(endMs).atZone(zone).toLocalTime().format(CAL_CLOCK_FMT)
        return "$dayPrefix$s – $e"
    }

    private fun encodeRoles(roles: Map<String, CalendarRole>): String =
        roles.entries.joinToString(separator = ";;") { "${it.key}==${it.value.name}" }

    private fun parseRoles(raw: String?): Map<String, CalendarRole> {
        if (raw.isNullOrBlank()) return emptyMap()
        val result = mutableMapOf<String, CalendarRole>()
        val sep = if (raw.contains("==")) ";;" else ";"
        val kvSep = if (raw.contains("==")) "==" else "="
        for (entry in raw.split(sep)) {
            val idx = entry.indexOf(kvSep)
            if (idx <= 0 || idx >= entry.length - kvSep.length) continue
            val key = entry.substring(0, idx)
            val roleName = entry.substring(idx + kvSep.length)
            val role = CalendarRole.entries.firstOrNull { it.name == roleName } ?: continue
            result[key] = role
        }
        return result
    }

    companion object {
        private const val PREFS_NAME = "habitat_calendar_prefs"
        private val CAL_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        private val CAL_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")
        private val CAL_DAY_PREFIX_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d")
        private const val KEY_HAS_EXPLICIT_SELECTION = "has_explicit_selection"
        private const val KEY_SELECTED_IDS = "selected_calendar_ids"
        private const val KEY_SELECTED_KEYS = "selected_calendar_keys"
        private const val KEY_CHANNEL_ROLES = "channel_roles"
        private const val KEY_CHANNEL_ROLES_BY_KEY = "channel_roles_by_key"
        private const val KEY_AUTO_ARM = "auto_arm_up_next"
        private const val KEY_SCALE_BOSS = "scale_boss_with_schedule"
        private const val KEY_SUGGEST_GAP = "suggest_free_gap_sprints"
        private const val KEY_ROLLOVER_HOUR = "day_rollover_hour"
        private const val KEY_FILTER_WITH_EVENTS = "filter_with_events_only"
        private const val KEY_FILTER_HIDE_HOLIDAYS = "filter_hide_holidays"
        private const val KEY_FILTER_HIDE_ALL_DAY = "filter_hide_all_day"
        private const val KEY_FILTER_HIDE_DECLINED = "filter_hide_declined"
        private const val KEY_SHOW_HIDDEN_CALENDARS = "show_hidden_calendars"
        private const val KEY_SYNC_WINDOW_DAYS = "sync_window_days"
        private const val KEY_WRITE_TASKS_TO_CALENDAR = "write_tasks_to_calendar"
        private const val KEY_DEFAULT_WRITE_CALENDAR_KEY = "default_write_calendar_key"
        private const val KEY_COMPLETION_BEHAVIOR = "calendar_completion_behavior"
        private const val KEY_HIDE_ACCOUNT_EMAILS = "hide_account_emails"
        private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L
        private const val MAX_WINDOW_EVENTS = 250
        val ALLOWED_SYNC_WINDOWS = listOf(1, 3, 7, 14, 30)

        fun windowLabel(days: Int): String = if (days <= 1) "Today" else "${days}d"
    }
}

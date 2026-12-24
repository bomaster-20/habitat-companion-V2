package com.habitat.companion.feature.tasks.calendar

import android.content.Context
import com.habitat.companion.feature.tasks.AndroidCalendarRepository
import com.habitat.companion.feature.tasks.CalendarLinkStatus
import com.habitat.companion.feature.tasks.CalendarRepository
import com.habitat.companion.feature.tasks.CalendarSnapshot
import com.habitat.companion.feature.tasks.CalendarWeekLoad
import com.habitat.companion.feature.tasks.PersistedCalendarPrefs

/**
 * Isolated permission-gated `CalendarRepository` in `core/calendar/`.
 * Handles both `READ_CALENDAR` and optional `WRITE_CALENDAR` cleanly while notifying
 * [CalendarObserverController] immediately if `READ_CALENDAR` is missing or revoked.
 */
class SafeCalendarRepository(
    context: Context,
    private val observerController: CalendarObserverController? = null,
) : CalendarRepository {

    private val delegate = AndroidCalendarRepository(context.applicationContext)
    val writer: CalendarContractWriter = CalendarContractWriter(
        context = context.applicationContext,
        selfWriteGuard = observerController?.selfWriteGuard ?: CalendarSelfWriteGuard(),
    )

    override fun hasReadPermission(): Boolean = delegate.hasReadPermission()

    override fun hasWritePermission(): Boolean = delegate.hasWritePermission()

    override fun loadPrefs(): PersistedCalendarPrefs = delegate.loadPrefs()

    override fun savePrefs(prefs: PersistedCalendarPrefs) {
        delegate.savePrefs(prefs)
    }

    override fun loadSnapshot(weekLoad: CalendarWeekLoad): CalendarSnapshot =
        loadDeviceSnapshot().copy(weekLoad = weekLoad)

    override fun loadDeviceSnapshot(): CalendarSnapshot {
        if (!hasReadPermission()) {
            observerController?.unregisterOnStop()
            return delegate.loadDeviceSnapshot()
        }
        val snapshot = delegate.loadDeviceSnapshot()
        if (snapshot.status == CalendarLinkStatus.PERMISSION_NEEDED) {
            observerController?.unregisterOnStop()
        }
        return snapshot
    }
}

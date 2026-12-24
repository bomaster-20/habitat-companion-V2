package com.habitat.companion.feature.tasks.calendar

/**
 * Explicit runtime permission state for `READ_CALENDAR` / `WRITE_CALENDAR`.
 */
enum class CalendarAccessState {
    GRANTED,
    NEEDS_PERMISSION,
    PERMANENTLY_DENIED,
}

/**
 * Independent read and write access states so Agenda degrades gracefully to read-only
 * when `READ_CALENDAR` is granted and `WRITE_CALENDAR` is denied.
 */
data class CalendarDualAccessState(
    val read: CalendarAccessState = CalendarAccessState.NEEDS_PERMISSION,
    val write: CalendarAccessState = CalendarAccessState.NEEDS_PERMISSION,
) {
    val canRead: Boolean get() = read == CalendarAccessState.GRANTED
    val canWrite: Boolean get() = write == CalendarAccessState.GRANTED
}

/**
 * Pure helper mapping permission check + rationale + prior-prompt flags to [CalendarAccessState].
 * Unit-testable on the plain JVM.
 */
fun evaluateCalendarAccessState(
    permissionGranted: Boolean,
    hasRequestedBefore: Boolean,
    shouldShowRationale: Boolean,
): CalendarAccessState = when {
    permissionGranted -> CalendarAccessState.GRANTED
    hasRequestedBefore && !shouldShowRationale -> CalendarAccessState.PERMANENTLY_DENIED
    else -> CalendarAccessState.NEEDS_PERMISSION
}

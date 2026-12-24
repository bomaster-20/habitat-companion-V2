package com.habitat.companion.core.curbox

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.concurrent.ConcurrentHashMap
import com.habitat.companion.core.diag.HabitatDiag

/**
 * Schedules and cancels pass-expiry re-enable alarms with strict `canScheduleExactAlarms()` guard.
 * Falls back cleanly to inexact `setAndAllowWhileIdle()` to avoid SecurityException.
 *
 * Idempotent: re-scheduling the SAME `(passId, expiresAtMs)` signature (reconnect / onResume /
 * reconcile loop) is a no-op that does NOT re-log, keeping `Diag` free of duplicate
 * `[ALARM] Scheduled inexact pass expiry` lines. A changed expiry is re-armed and logged once.
 */
object PassAlarmScheduler {

    const val ACTION_PASS_EXPIRED = "com.habitat.companion.ACTION_PASS_EXPIRED"
    const val EXTRA_PASS_ID = "pass_id"

    /** In-memory `(passId -> expiresAtMs)` signature of the currently armed alarm. */
    private val scheduledSignatures = ConcurrentHashMap<String, Long>()

    /** Pure dedup decision, unit-testable: schedule only when the signature actually changed. */
    fun shouldSchedule(passId: String, expiresAtMs: Long, known: Map<String, Long>): Boolean =
        known[passId] != expiresAtMs

    fun schedulePassExpiry(
        context: Context,
        passId: String,
        expiresAtMs: Long
    ) {
        if (!shouldSchedule(passId, expiresAtMs, scheduledSignatures)) {
            return // Same (passId, expiresAt) already armed — stay silent, stay idempotent
        }
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = maxOf(System.currentTimeMillis() + 1_000L, expiresAtMs)
        val pendingIntent = buildPendingIntent(context, passId)

        // A live PendingIntent from a previous schedule for this passId proves an alarm
        // exists; FLAG_NO_CREATE avoids creating a phantom one just to check.
        val alreadyArmed = existingPendingIntent(context, passId) != null

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        var scheduledExact = false
        if (canExact) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                scheduledExact = true
            } catch (_: SecurityException) {
                // Fall through cleanly to inexact alarm
            }
        }
        if (!scheduledExact) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
        scheduledSignatures[passId] = expiresAtMs
        val mode = if (scheduledExact) "exact" else "inexact"
        val note = if (alreadyArmed) " (re-armed existing alarm, expiry changed)" else ""
        HabitatDiag.log("ALARM", "Scheduled $mode pass expiry id=$passId at=$triggerAt$note")
    }

    fun cancelPassExpiry(context: Context, passId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(buildPendingIntent(context, passId))
        scheduledSignatures.remove(passId)
    }

    private fun existingPendingIntent(context: Context, passId: String): PendingIntent? {
        val intent = Intent(context, PassExpiryReceiver::class.java).apply {
            action = ACTION_PASS_EXPIRED
            putExtra(EXTRA_PASS_ID, passId)
        }
        return PendingIntent.getBroadcast(
            context,
            passId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildPendingIntent(context: Context, passId: String): PendingIntent {
        val intent = Intent(context, PassExpiryReceiver::class.java).apply {
            action = ACTION_PASS_EXPIRED
            putExtra(EXTRA_PASS_ID, passId)
        }
        return PendingIntent.getBroadcast(
            context,
            passId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

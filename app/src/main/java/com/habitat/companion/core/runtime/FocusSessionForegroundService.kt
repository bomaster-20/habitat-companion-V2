package com.habitat.companion.core.runtime

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.habitat.companion.app.HabitatCompanionApp
import com.habitat.companion.app.MainActivity
import com.habitat.companion.core.diag.HabitatDiag
import com.habitat.companion.core.sync.ActiveFocusSyncState
import com.habitat.companion.core.sync.SyncFocusState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Ongoing Android 14–16 compliant Foreground Service (`specialUse`) active strictly while a
 * Focus Session or Pass countdown is running. Displays persistent countdown with **Pause/Resume**
 * and **Stop** actions, and tears down immediately when idle so battery drain stays zero.
 *
 * Safety:
 * - Never blocks Focus start if `POST_NOTIFICATIONS` is denied.
 * - Background starts catch `ForegroundServiceStartNotAllowedException` / `SecurityException`
 *   and fall back cleanly to a standard notification + queued local Curbox lock.
 */
class FocusSessionForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_SYNC_STATE
        val app = applicationContext as? HabitatCompanionApp
        val container = app?.appContainer

        when (action) {
            ACTION_STOP -> {
                tickJob?.cancel()
                container?.handleNotificationStopFocus()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_RESUME -> {
                container?.handleNotificationTogglePauseFocus()
            }
        }

        val session = container?.syncCoordinator?.prefsStore?.getActiveFocusSyncState()
        if (session == null || (session.state != SyncFocusState.ACTIVE && session.state != SyncFocusState.PAUSED)) {
            tickJob?.cancel()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        ensureChannel(this)
        val notification = buildNotification(this, session)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (t: Throwable) {
            HabitatDiag.log("FGS", "startForeground failed: ${t.javaClass.simpleName}: ${t.message}")
            postFallbackNotification(this, session)
            stopSelf()
            return START_NOT_STICKY
        }

        startTickLoop(container)
        return START_STICKY
    }

    private fun startTickLoop(container: com.habitat.companion.app.AppContainer) {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (true) {
                val session = container.syncCoordinator.prefsStore.getActiveFocusSyncState()
                if (session == null || (session.state != SyncFocusState.ACTIVE && session.state != SyncFocusState.PAUSED)) {
                    stopForegroundCompat()
                    stopSelf()
                    break
                }
                if (session.isExpiredAt(System.currentTimeMillis())) {
                    container.handleFocusSessionExpired(session)
                    stopForegroundCompat()
                    stopSelf()
                    break
                }
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (hasNotificationPermission(this@FocusSessionForegroundService)) {
                    nm?.notify(NOTIFICATION_ID, buildNotification(this@FocusSessionForegroundService, session))
                }
                // Update once every 15s when locked/backgrounded (uses Android chronometer for 1s accuracy)
                delay(15_000L)
            }
        }
    }

    private fun stopForegroundCompat() {
        runCatching {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    override fun onDestroy() {
        tickJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "habitat_active_focus"
        const val NOTIFICATION_ID = 4401
        const val ACTION_SYNC_STATE = "com.habitat.companion.FOCUS_FGS_SYNC"
        const val ACTION_PAUSE_RESUME = "com.habitat.companion.FOCUS_FGS_PAUSE_RESUME"
        const val ACTION_STOP = "com.habitat.companion.FOCUS_FGS_STOP"
        const val EXTRA_OPEN_FORFEIT_CONFIRM = "com.habitat.companion.EXTRA_OPEN_FORFEIT_CONFIRM"

        fun hasNotificationPermission(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }

        /**
         * Safely starts/updates the Focus FGS without crashing on Android 14–16 background limits
         * or when `POST_NOTIFICATIONS` is denied.
         */
        fun startOrUpdateSafely(
            context: Context,
            session: ActiveFocusSyncState,
            fromBackground: Boolean = false,
        ) {
            val appCtx = context.applicationContext
            if (session.state != SyncFocusState.ACTIVE && session.state != SyncFocusState.PAUSED) {
                stopSafely(appCtx)
                return
            }
            ensureChannel(appCtx)
            if (fromBackground) {
                // On Android 14–16, attempt FGS cautiously; fall back to standard notification on rejection.
                try {
                    val intent = Intent(appCtx, FocusSessionForegroundService::class.java).apply {
                        action = ACTION_SYNC_STATE
                    }
                    ContextCompat.startForegroundService(appCtx, intent)
                } catch (e: IllegalStateException) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                        HabitatDiag.log("FGS", "Background FGS denied by OS: ${e.message}")
                    } else {
                        HabitatDiag.log("FGS", "Background FGS error: ${e.javaClass.simpleName}: ${e.message}")
                    }
                    postFallbackNotification(appCtx, session)
                } catch (e: SecurityException) {
                    HabitatDiag.log("FGS", "Background FGS security exception: ${e.message}")
                    postFallbackNotification(appCtx, session)
                } catch (t: Throwable) {
                    HabitatDiag.log("FGS", "Background FGS error: ${t.javaClass.simpleName}: ${t.message}")
                    postFallbackNotification(appCtx, session)
                }
                return
            }
            try {
                val intent = Intent(appCtx, FocusSessionForegroundService::class.java).apply {
                    action = ACTION_SYNC_STATE
                }
                ContextCompat.startForegroundService(appCtx, intent)
            } catch (t: Throwable) {
                HabitatDiag.log("FGS", "Foreground start fallback: ${t.javaClass.simpleName}: ${t.message}")
                postFallbackNotification(appCtx, session)
            }
        }

        fun stopSafely(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                appCtx.stopService(Intent(appCtx, FocusSessionForegroundService::class.java))
            }
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            runCatching { nm?.cancel(NOTIFICATION_ID) }
        }

        private fun postFallbackNotification(context: Context, session: ActiveFocusSyncState) {
            if (!hasNotificationPermission(context)) return
            ensureChannel(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            runCatching { nm.notify(NOTIFICATION_ID, buildNotification(context, session)) }
        }

        private fun ensureChannel(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Active Focus Sessions",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Shows your live focus countdown with Pause and Stop confirmation controls."
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }

        private fun buildNotification(context: Context, session: ActiveFocusSyncState): Notification {
            val now = System.currentTimeMillis()
            val isActive = session.state == SyncFocusState.ACTIVE
            val remainingMs = session.remainingMsAt(now)
            val mins = ((remainingMs + 59_999L) / 60_000L).coerceAtLeast(0L)
            val title = if (isActive) {
                session.linkedTitle.ifBlank { "Focus Session Active" }
            } else {
                "Paused · ${session.linkedTitle.ifBlank { "Focus Session" }}"
            }
            val tierText = if (session.logicalLockTier.name != "NONE") {
                " · Lock: ${session.logicalLockTier.label}"
            } else {
                ""
            }
            val contentText = if (isActive) "${mins}m left$tierText" else "${mins}m paused$tierText"

            val openIntent = PendingIntent.getActivity(
                context,
                1,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val pauseIntent = PendingIntent.getService(
                context,
                2,
                Intent(context, FocusSessionForegroundService::class.java).apply { action = ACTION_PAUSE_RESUME },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            // Route "Stop" through MainActivity confirmation dialog so an accidental shade tap
            // cannot silently forfeit an active staked Focus session.
            val stopConfirmIntent = PendingIntent.getActivity(
                context,
                3,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_OPEN_FORFEIT_CONFIRM, true)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title)
                .setContentText(contentText)
                .setOngoing(isActive)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setContentIntent(openIntent)
                .addAction(
                    0,
                    if (isActive) "Pause" else "Resume",
                    pauseIntent,
                )
                .addAction(0, "Stop…", stopConfirmIntent)

            if (isActive && session.endsAtEpochMs > now) {
                builder
                    .setWhen(session.endsAtEpochMs)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setShowWhen(true)
            } else {
                builder.setShowWhen(false)
            }
            return builder.build()
        }
    }
}

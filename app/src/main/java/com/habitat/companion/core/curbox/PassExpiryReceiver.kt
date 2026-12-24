package com.habitat.companion.core.curbox

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.habitat.companion.app.HabitatCompanionApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.habitat.companion.core.diag.HabitatDiag

/**
 * Handles BOOT_COMPLETED and pass-expiry alarms using `goAsync()` with a safe timeout
 * so `bindService` completes before process death and delegates to [PassReconciler].
 */
class PassExpiryReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in HANDLED_ACTIONS) {
            return
        }
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val app = appContext as? HabitatCompanionApp

        CoroutineScope(Dispatchers.IO).launch {
            try {
                HabitatDiag.log("RECEIVER", "Triggered action=$action")
                withTimeoutOrNull(8_000L) {
                    PassReconciler.reconcileExpiredPasses(
                        context = appContext,
                        container = app?.appContainer
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            PassAlarmScheduler.ACTION_PASS_EXPIRED,
        )
    }
}

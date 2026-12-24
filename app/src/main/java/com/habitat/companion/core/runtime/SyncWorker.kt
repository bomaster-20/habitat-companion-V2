package com.habitat.companion.core.runtime

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.habitat.companion.app.HabitatCompanionApp
import com.habitat.companion.core.diag.HabitatDiag
import com.habitat.companion.core.sync.SyncTransportKind
import java.util.concurrent.TimeUnit

/**
 * OEM-resilient WorkManager worker running periodic (15m) and debounced one-shot syncs.
 *
 * Strict background OAuth guard: if Google Drive returns `AUTH_NEEDED` (needs interactive
 * resolution or Cloud Console setup), returns [Result.success] (NO retry loop!) while leaving
 * `sync_state = AUTH_NEEDED` so the top-bar amber `SYNC` pill prompts one-tap reconnect.
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? HabitatCompanionApp ?: return Result.success()
        val container = app.appContainer
        val transport = container.syncCoordinator.prefsStore.getTransport()
        if (transport == SyncTransportKind.UNSET || transport == SyncTransportKind.MANUAL_JSONL) {
            return Result.success()
        }
        val summary = container.syncCoordinator.syncNow()
        if (summary.authNeeded) {
            HabitatDiag.log("WORK", "SyncWorker halted cleanly: AUTH_NEEDED (${summary.message})")
            return Result.success()
        }
        return if (summary.ok) {
            Result.success()
        } else {
            HabitatDiag.log("WORK", "SyncWorker transient failure: ${summary.message}")
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }

    companion object {
        const val PERIODIC_WORK_NAME = "habitat_periodic_sync"
        const val DEBOUNCED_WORK_NAME = "habitat_debounced_sync"

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            runCatching {
                val wm = WorkManager.getInstance(context.applicationContext)
                wm.pruneWork()
                wm.enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    req,
                )
            }.onFailure { t ->
                HabitatDiag.log("WORK", "schedulePeriodic failed: ${t.javaClass.simpleName}: ${t.message}")
            }
        }

        fun enqueueDebouncedFlush(context: Context, delaySeconds: Long = 3L) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(constraints)
                .setInitialDelay(delaySeconds.coerceIn(1L, 30L), TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniqueWork(
                        DEBOUNCED_WORK_NAME,
                        ExistingWorkPolicy.REPLACE,
                        req,
                    )
            }.onFailure { t ->
                HabitatDiag.log("WORK", "enqueueDebouncedFlush failed: ${t.javaClass.simpleName}: ${t.message}")
            }
        }
    }
}

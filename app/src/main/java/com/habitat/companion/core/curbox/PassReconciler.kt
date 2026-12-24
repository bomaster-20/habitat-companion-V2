package com.habitat.companion.core.curbox

import android.content.Context
import com.habitat.companion.app.AppContainer
import com.habitat.companion.core.database.LedgerDatabase
import com.habitat.companion.ledger.LedgerEvent
import com.habitat.companion.ledger.LedgerFolder
import com.habitat.companion.ledger.OwnedPass
import com.habitat.companion.ledger.PassTarget
import com.habitat.companion.ledger.PassTargetKind
import com.habitat.companion.ledger.RpgEngine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.habitat.companion.core.diag.HabitatDiag

/**
 * Pure decision helpers extracted so JUnit tests can verify reconciliation logic without Android.
 */
data class ReconcilePlan(
    val expiredToRelock: List<OwnedPass>,
    val activeToSchedule: List<OwnedPass>
)

/**
 * Overlap-safe restore plan for one expiring pass: a target is only re-enabled when NO other
 * still-running pass holds it paused. `targetsToRestore` excludes FOCUS (a finished pass never
 * force-restarts a focus session) and DND restore stays best-effort (no read-back in API v7).
 */
data class RestoreDecision(
    val targetsToRestore: List<PassTarget>,
    val targetsHeldByOtherPasses: List<PassTarget>
)

object PassReconciler {

    private val mutex = Mutex()

    fun computePlan(folder: LedgerFolder, nowMs: Long): ReconcilePlan {
        val expired = mutableListOf<OwnedPass>()
        val active = mutableListOf<OwnedPass>()
        for (pass in folder.ownedPasses) {
            val expiry = pass.expiresAtMs ?: continue
            if (pass.reconciledAtMs != null) continue
            if (nowMs >= expiry) {
                expired.add(pass)
            } else {
                active.add(pass)
            }
        }
        return ReconcilePlan(expiredToRelock = expired, activeToSchedule = active)
    }

    /**
     * Pure overlap check: re-enable an expiring pass's paused targets ONLY when zero other
     * currently-running passes hold the same target (legacy `targetGroupIds` passes included
     * via [OwnedPass.holdsTarget]).
     */
    fun computeRestoreTargets(
        expired: OwnedPass,
        allPasses: List<OwnedPass>,
        nowMs: Long
    ): RestoreDecision {
        val candidates = expired.heldTargets
            .filter { it.kind != PassTargetKind.FOCUS }
            .distinctBy { it.stableKey }
        val (restore, held) = candidates.partition { target ->
            allPasses.none { other ->
                other.id != expired.id &&
                    other.isCurrentlyRunning(nowMs) &&
                    other.holdsTarget(target)
            }
        }
        return RestoreDecision(targetsToRestore = restore, targetsHeldByOtherPasses = held)
    }

    /** Maps a typed target to its Curbox enable=true call with read-back verification. */
    private suspend fun restoreTarget(
        apiClient: CurboxClient,
        target: PassTarget
    ): Boolean {
        val result = when (target.kind) {
            PassTargetKind.APP_BLOCKER_GROUP -> apiClient.setBlockGroupVerified(target.id, enable = true)
            PassTargetKind.GRAYSCALE_GROUP -> apiClient.setGrayscaleGroupVerified(target.id, enable = true)
            PassTargetKind.KEYWORD_GROUP -> apiClient.setKeywordGroupVerified(target.id, enable = true)
            PassTargetKind.REEL_BLOCKER -> apiClient.setReelBlockerVerified(enable = true)
            PassTargetKind.REEL_COUNTER -> apiClient.setReelCounterVerified(enable = true)
            PassTargetKind.UI_HIDER -> apiClient.setUiHiderVerified(enable = true)
            PassTargetKind.DND -> apiClient.setDndVerified(enable = true)
            PassTargetKind.FOCUS -> return true // never restart a focus session on pass expiry
        }
        val ok = result.isSuccess
        if (!ok) {
            HabitatDiag.log("RECONCILE", "Restore failed ${target.stableKey}: ${result.toUserMessage()}")
        }
        return ok
    }

    /**
     * Idempotent pass reconciliation loop invoked by:
     * (a) `PassExpiryReceiver` (`goAsync()` + timeout),
     * (b) `BOOT_COMPLETED`, and
     * (c) `MainActivity.onResume()` / Curbox reconnect.
     */
    suspend fun reconcileExpiredPasses(
        context: Context,
        container: AppContainer?,
        nowMs: Long = System.currentTimeMillis()
    ) = mutex.withLock {
        val db = LedgerDatabase.getInstance(context)
        val eventsAsc = db.getAllEventsAsc()
        var folder = LedgerFolder()
        val seen = mutableSetOf<String>()
        for (event in eventsAsc) {
            folder = RpgEngine.foldIdempotent(folder, event, seen, nowMs = event.timestampMs)
        }
        val plan = computePlan(folder, nowMs)
        if (plan.expiredToRelock.isNotEmpty() || plan.activeToSchedule.isNotEmpty()) {
            HabitatDiag.log(
                "RECONCILE",
                "expired=${plan.expiredToRelock.size} active=${plan.activeToSchedule.size}"
            )
        }

        val apiClient = container?.curboxClient
        for (pass in plan.expiredToRelock) {
            val decision = computeRestoreTargets(pass, folder.ownedPasses, nowMs)
            if (decision.targetsHeldByOtherPasses.isNotEmpty()) {
                HabitatDiag.log(
                    "RECONCILE",
                    "Overlap-safe: ${decision.targetsHeldByOtherPasses.map { it.stableKey }} still held by other active passes (pass=${pass.id})"
                )
            }
            var allRestored = true
            if (decision.targetsToRestore.isNotEmpty()) {
                val connected = apiClient?.ensureConnected(timeoutMs = 5_000L) ?: false
                if (!connected) {
                    HabitatDiag.log("RECONCILE", "Deferred restore for pass=${pass.id} (Curbox unbound)")
                    continue
                }
                for (target in decision.targetsToRestore) {
                    if (!restoreTarget(apiClient, target)) {
                        allRestored = false
                    }
                }
            }
            if (allRestored) {
                val meta = RpgEngine.buildPassActivatedMetaJson(
                    passType = pass.type,
                    targetGroupIds = pass.targetGroupIds,
                    stoppedFocus = pass.stoppedFocus,
                    activatedAtMs = pass.activatedAtMs ?: pass.purchasedAtMs,
                    expiresAtMs = pass.expiresAtMs ?: nowMs,
                    passId = pass.id,
                    targets = pass.heldTargets
                )
                val expiredEvent = LedgerEvent(
                    type = LedgerEvent.EventType.PASS_EXPIRED,
                    origin = LedgerEvent.ORIGIN_SYSTEM,
                    timestampMs = nowMs,
                    metaJson = meta
                )
                if (container != null) {
                    container.applyEvent(expiredEvent)
                } else {
                    // Cold-boot / headless fallback when Application container is unavailable
                    db.insert(expiredEvent)
                }
                PassAlarmScheduler.cancelPassExpiry(context, pass.id)
                HabitatDiag.log(
                    "RECONCILE",
                    "Marked pass=${pass.id} expired & restored ${decision.targetsToRestore.size} target(s)"
                )
            }
        }

        for (pass in plan.activeToSchedule) {
            val expiry = pass.expiresAtMs ?: continue
            PassAlarmScheduler.schedulePassExpiry(context, pass.id, expiry)
        }

        // Reconcile 12:00 AM sharp logical day rollover (sweep unused minutes -> WEEKEND_PIGGY_BANK & force LOCKED across midnight).
        val store = container?.timeBankStore ?: com.habitat.companion.feature.lockdown.TimeBankStore(context)
        val sweptDays = store.reconcileMidnightRollover(nowMs)
        val nextRolloverMs = com.habitat.companion.feature.lockdown.TimeBankEngine.nextRolloverEpochMs(
            nowMs = nowMs,
            rules = store.rules.value,
        )
        PassAlarmScheduler.schedulePassExpiry(context, MIDNIGHT_ROLLOVER_ALARM_ID, nextRolloverMs)
        if (sweptDays > 0) {
            HabitatDiag.log("RECONCILE", "Midnight rollover swept $sweptDays day(s) into WEEKEND_PIGGY_BANK")
        }

        // Reconcile wall-clock Bum Time / Emergency Override window so 0:00 screen-off & reboot always re-lock.
        val activeWindow = store.activeBumWindow.value
        if (activeWindow != null) {
            val alarmId = activeWindow.alarmId()
            if (!activeWindow.isActiveAt(nowMs)) {
                val expired = store.expireWindowIfElapsed(nowMs)
                PassAlarmScheduler.cancelPassExpiry(context, alarmId)
                if (container != null) {
                    val lockedState = store.toLockdownSyncState(window = null)
                    val connected = container.curboxClient.ensureConnected(timeoutMs = 5_000L)
                    if (connected) {
                        container.curboxClient.applyLockdownState(
                            lockdown = lockedState,
                            localMap = container.syncPrefsStore.getLocalCurboxGroupMap(),
                            nowMs = nowMs,
                        )
                    }
                    if (expired) {
                        HabitatDiag.log("RECONCILE", "Re-locked expired window id=${activeWindow.sessionId} emergency=${activeWindow.isEmergencyOverride} curboxConnected=$connected")
                    }
                }
            } else {
                PassAlarmScheduler.schedulePassExpiry(context, alarmId, activeWindow.endsAtMs)
            }
        } else if (container != null && sweptDays > 0) {
            val connected = container.curboxClient.ensureConnected(timeoutMs = 5_000L)
            if (connected) {
                container.curboxClient.applyLockdownState(
                    lockdown = store.toLockdownSyncState(window = null),
                    localMap = container.syncPrefsStore.getLocalCurboxGroupMap(),
                    nowMs = nowMs,
                )
            }
        }
    }

    /** Stable alarm identifier triggering `PassExpiryReceiver` at local `12:00 AM` rollover. */
    const val MIDNIGHT_ROLLOVER_ALARM_ID = "habitat_midnight_rollover"
}

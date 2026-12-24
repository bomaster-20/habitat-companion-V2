package com.habitat.companion.feature.lockdown

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.habitat.companion.core.diag.HabitatDiag
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/** Direction of a lock-rule or anti-cheat setting change under the "stricter now, looser later" rule. */
enum class SettingsChangeDirection {
    /** Hardens enforcement — applies immediately and cancels any weaker pending change for the same key. */
    STRICTER,

    /** Relaxes enforcement — must wait behind the monotonic Change Delay before user confirmation. */
    LOOSER,
}

/**
 * Queued weakening setting change protected by a monotonic `SystemClock.elapsedRealtime()` countdown.
 *
 * Reboot safety math:
 * - While on the same boot (`nowElapsedMs >= queuedAtElapsedMs`), remaining time is
 *   `max(0, delayMs - (nowElapsedMs - queuedAtElapsedMs))` — completely immune to wall-clock jumps.
 * - If a reboot occurred (`nowElapsedMs < queuedAtElapsedMs`), monotonic time reset to `0`, so we
 *   cannot trust wall clock to credit off-time. The remaining wait restarts conservatively from
 *   `nowElapsedMs` using `remainingMsAtLastSave` (or full `delayMs` if unset).
 */
@Serializable
data class PendingSettingChange(
    val id: String = UUID.randomUUID().toString().take(8),
    val settingKey: String,
    val label: String,
    val newValueJson: String,
    val queuedAtElapsedMs: Long,
    val delayMs: Long,
    val remainingMsAtLastSave: Long = delayMs,
    val queuedAtWallMs: Long = 0L,
    val queuedBootCount: Int = 0,
) {
    /** Remaining wait in milliseconds computed strictly from monotonic elapsed time. */
    fun remainingMsAt(nowElapsedMs: Long): Long {
        if (nowElapsedMs < queuedAtElapsedMs) {
            return remainingMsAtLastSave.coerceAtLeast(delayMs).coerceAtLeast(0L)
        }
        val elapsed = (nowElapsedMs - queuedAtElapsedMs).coerceAtLeast(0L)
        return (delayMs - elapsed).coerceAtLeast(0L)
    }

    /** Returns `true` when the monotonic delay has elapsed on the current boot and awaits confirmation. */
    fun isReadyToApplyAt(nowElapsedMs: Long): Boolean =
        nowElapsedMs >= queuedAtElapsedMs && remainingMsAt(nowElapsedMs) == 0L
}

/** Result of submitting a rule change through [SettingsChangeDelayEngine] / [SettingsChangeDelayStore]. */
sealed interface SettingChangeSubmission {
    /** Applied immediately because it hardened enforcement (or matched current value). */
    data class AppliedImmediately(val cancelledPendingCount: Int) : SettingChangeSubmission

    /** Queued behind the monotonic Change Delay because it loosened enforcement. */
    data class QueuedBehindDelay(val pending: PendingSettingChange) : SettingChangeSubmission
}

/**
 * Pure-JVM monotonic anti-tamper engine backing Curbox-style Settings Change Delay.
 * Zero Android dependencies so unit tests can verify wall-clock tampering, reboot resets,
 * and "stricter now, looser later" cancellation deterministically.
 */
object SettingsChangeDelayEngine {

    /** Selectable hold durations (`30s` default, up to `24h`). */
    val DELAY_PRESETS_SECONDS: List<Int> = listOf(30, 600, 3600, 86_400)

    /** Human-readable preset label for [seconds]. */
    fun formatDelayLabel(seconds: Int): String = when {
        seconds >= 86_400 -> "${seconds / 86_400}d"
        seconds >= 3_600 -> "${seconds / 3_600}h"
        seconds >= 60 -> "${seconds / 60}m"
        else -> "${seconds}s"
    }

    /**
     * Classifies a numeric change by whether higher values are stricter or looser.
     * For example, raising daily caps or earn ratio is `LOOSER`, while raising cooldown or delay is `STRICTER`.
     */
    fun classifyNumeric(
        oldValue: Int,
        newValue: Int,
        higherIsStricter: Boolean,
    ): SettingsChangeDirection {
        if (newValue == oldValue) return SettingsChangeDirection.STRICTER
        val increased = newValue > oldValue
        return if (increased == higherIsStricter) SettingsChangeDirection.STRICTER else SettingsChangeDirection.LOOSER
    }

    /** Classifies a boolean enforcement flag (turning enforcement OFF is `LOOSER`). */
    fun classifyBoolean(
        oldValue: Boolean,
        newValue: Boolean,
        trueIsStricter: Boolean = true,
    ): SettingsChangeDirection {
        if (newValue == oldValue) return SettingsChangeDirection.STRICTER
        return if (newValue == trueIsStricter) SettingsChangeDirection.STRICTER else SettingsChangeDirection.LOOSER
    }

    /**
     * Normalizes persisted pending entries after observing [nowElapsedMs].
     * If a reboot reset `elapsedRealtime()` below `queuedAtElapsedMs`, restarts the timer
     * conservatively from `nowElapsedMs` for the full saved remaining duration so rebooting
     * cannot bypass the delay.
     */
    fun reconcileOnClock(
        pending: List<PendingSettingChange>,
        nowElapsedMs: Long,
        currentBootCount: Int = 0,
    ): List<PendingSettingChange> = pending.map { item ->
        val rebootDetected = nowElapsedMs < item.queuedAtElapsedMs ||
            (currentBootCount > 0 && item.queuedBootCount > 0 && currentBootCount != item.queuedBootCount)
        if (rebootDetected) {
            val conservativeWait = item.remainingMsAtLastSave.coerceAtLeast(item.delayMs).coerceAtLeast(0L)
            item.copy(
                queuedAtElapsedMs = nowElapsedMs,
                delayMs = conservativeWait,
                remainingMsAtLastSave = conservativeWait,
                queuedBootCount = if (currentBootCount > 0) currentBootCount else item.queuedBootCount,
            )
        } else {
            item.copy(remainingMsAtLastSave = item.remainingMsAt(nowElapsedMs))
        }
    }

    /**
     * Applies a **stricter** change by removing any weaker queued change targeting [settingKey].
     */
    fun cancelPendingForKey(
        pending: List<PendingSettingChange>,
        settingKey: String,
    ): Pair<List<PendingSettingChange>, Int> {
        val kept = pending.filterNot { it.settingKey == settingKey }
        return kept to (pending.size - kept.size)
    }

    /**
     * Queues or replaces a pending weakening change for [settingKey] using [nowElapsedMs].
     */
    fun enqueueLooserChange(
        pending: List<PendingSettingChange>,
        settingKey: String,
        label: String,
        newValueJson: String,
        delaySeconds: Int,
        nowElapsedMs: Long,
        nowWallMs: Long = 0L,
        bootCount: Int = 0,
    ): Pair<List<PendingSettingChange>, PendingSettingChange> {
        val safeDelayMs = delaySeconds.coerceAtLeast(30) * 1_000L
        val entry = PendingSettingChange(
            settingKey = settingKey,
            label = label,
            newValueJson = newValueJson,
            queuedAtElapsedMs = nowElapsedMs,
            delayMs = safeDelayMs,
            remainingMsAtLastSave = safeDelayMs,
            queuedAtWallMs = nowWallMs,
            queuedBootCount = bootCount,
        )
        val updated = pending.filterNot { it.settingKey == settingKey } + entry
        return updated to entry
    }
}

/**
 * Persistent Android store for Curbox-style monotonic Settings Change Delay.
 * Uses `SystemClock.elapsedRealtime()` so changing the phone's wall-clock date/time
 * can never accelerate or bypass a pending weakening rule change.
 */
class SettingsChangeDelayStore(
    private val appContext: Context,
    private val elapsedRealtimeMsProvider: () -> Long = { SystemClock.elapsedRealtime() },
    private val wallMsProvider: () -> Long = { System.currentTimeMillis() },
    private val bootCountProvider: () -> Int = {
        runCatching {
            Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, 0)
        }.getOrDefault(0)
    },
) {
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()

    private val _pendingChanges = MutableStateFlow(loadAndReconcile())
    /** Observable list of queued weakening changes awaiting monotonic timer completion. */
    val pendingChanges: StateFlow<List<PendingSettingChange>> = _pendingChanges.asStateFlow()

    /** Re-evaluates reboot safety and updates persisted remaining-wait markers. */
    fun refreshClock() {
        synchronized(lock) {
            val reconciled = SettingsChangeDelayEngine.reconcileOnClock(
                _pendingChanges.value,
                elapsedRealtimeMsProvider(),
                bootCountProvider(),
            )
            _pendingChanges.value = reconciled
            savePending(reconciled)
        }
    }

    /**
     * Submits a rule mutation under the "stricter now, looser later" policy.
     * - If [direction] is [SettingsChangeDirection.STRICTER], cancels weaker pending changes for
     *   [settingKey] and invokes [applyNow] immediately.
     * - If [direction] is [SettingsChangeDirection.LOOSER], queues behind [activeDelaySeconds].
     */
    fun submitChange(
        settingKey: String,
        label: String,
        newValueJson: String,
        direction: SettingsChangeDirection,
        activeDelaySeconds: Int,
        applyNow: () -> Unit,
    ): SettingChangeSubmission {
        return when (direction) {
            SettingsChangeDirection.STRICTER -> {
                val cancelled = synchronized(lock) {
                    val (kept, count) = SettingsChangeDelayEngine.cancelPendingForKey(_pendingChanges.value, settingKey)
                    if (count > 0) {
                        _pendingChanges.value = kept
                        savePending(kept)
                    }
                    count
                }
                applyNow()
                HabitatDiag.log("DELAY", "Applied STRICTER key=$settingKey cancelledPending=$cancelled")
                SettingChangeSubmission.AppliedImmediately(cancelled)
            }
            SettingsChangeDirection.LOOSER -> {
                val entry = synchronized(lock) {
                    val boots = bootCountProvider()
                    val reconciled = SettingsChangeDelayEngine.reconcileOnClock(
                        _pendingChanges.value,
                        elapsedRealtimeMsProvider(),
                        boots,
                    )
                    val (updated, created) = SettingsChangeDelayEngine.enqueueLooserChange(
                        pending = reconciled,
                        settingKey = settingKey,
                        label = label,
                        newValueJson = newValueJson,
                        delaySeconds = activeDelaySeconds,
                        nowElapsedMs = elapsedRealtimeMsProvider(),
                        nowWallMs = wallMsProvider(),
                        bootCount = boots,
                    )
                    _pendingChanges.value = updated
                    savePending(updated)
                    created
                }
                HabitatDiag.log("DELAY", "Queued LOOSER key=$settingKey wait=${activeDelaySeconds}s")
                SettingChangeSubmission.QueuedBehindDelay(entry)
            }
        }
    }

    /** Cancels a queued pending change before it is applied. */
    fun cancelPending(id: String) {
        synchronized(lock) {
            val next = _pendingChanges.value.filterNot { it.id == id }
            _pendingChanges.value = next
            savePending(next)
            HabitatDiag.log("DELAY", "Cancelled pending id=$id")
        }
    }

    /**
     * Confirms and removes a pending change ONLY if its monotonic timer has completed.
     * Returns `null` if still cooling down or missing (fail-closed against premature apply).
     */
    fun consumeReadyChange(id: String): PendingSettingChange? {
        synchronized(lock) {
            val nowElapsed = elapsedRealtimeMsProvider()
            val reconciled = SettingsChangeDelayEngine.reconcileOnClock(
                _pendingChanges.value,
                nowElapsed,
                bootCountProvider(),
            )
            val target = reconciled.firstOrNull { it.id == id }
            if (target == null || !target.isReadyToApplyAt(nowElapsed)) {
                _pendingChanges.value = reconciled
                savePending(reconciled)
                return null
            }
            val remaining = reconciled.filterNot { it.id == id }
            _pendingChanges.value = remaining
            savePending(remaining)
            HabitatDiag.log("DELAY", "Confirmed ready change key=${target.settingKey}")
            return target
        }
    }

    private fun loadAndReconcile(): List<PendingSettingChange> {
        val raw = prefs.getString(KEY_PENDING_JSON, null) ?: return emptyList()
        val parsed = runCatching {
            json.decodeFromString<List<PendingSettingChange>>(raw)
        }.getOrDefault(emptyList())
        val reconciled = SettingsChangeDelayEngine.reconcileOnClock(
            parsed,
            elapsedRealtimeMsProvider(),
            bootCountProvider(),
        )
        savePending(reconciled)
        return reconciled
    }

    private fun savePending(list: List<PendingSettingChange>) {
        runCatching {
            prefs.edit().putString(KEY_PENDING_JSON, json.encodeToString(list)).apply()
        }
    }

    companion object {
        private const val PREFS_NAME = "habitat_change_delay_prefs"
        private const val KEY_PENDING_JSON = "pending_changes_json"
    }
}

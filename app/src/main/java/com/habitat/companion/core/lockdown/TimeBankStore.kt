package com.habitat.companion.core.lockdown

import android.content.Context
import com.habitat.companion.curbox.HabitatDiag
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Local durable store for append-only [TimeBankEntry] rows, [TimeBankRules], and the
 * wall-clock anchored [ActiveBumWindow] shared across Galaxy S21 FE & Honor Pad 10 via sync.
 */
class TimeBankStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()

    private val _events = MutableStateFlow(loadEvents())
    val events: StateFlow<List<TimeBankEntry>> = _events.asStateFlow()

    private val _rules = MutableStateFlow(loadRules())
    val rules: StateFlow<TimeBankRules> = _rules.asStateFlow()

    private val _activeBumWindow = MutableStateFlow(loadActiveWindow())
    val activeBumWindow: StateFlow<ActiveBumWindow?> = _activeBumWindow.asStateFlow()

    val currentBalanceMinutes: Int
        get() = TimeBankEngine.computeBalance(_events.value)

    /**
     * Appends [entry] idempotently by [TimeBankEntry.eventId].
     * Returns `true` if newly appended, `false` if duplicate eventId already existed.
     */
    fun recordEvent(entry: TimeBankEntry): Boolean {
        synchronized(lock) {
            val current = _events.value
            if (entry.eventId.isBlank() || current.any { it.eventId == entry.eventId }) {
                return false
            }
            val updated = TimeBankEngine.dedupeEvents(current + entry)
            _events.value = updated
            saveEvents(updated)
            HabitatDiag.log("TIME_BANK", "event=${entry.kind} delta=${entry.deltaMinutes}m id=${entry.eventId}")
            return true
        }
    }

    /** Merges remote synced entries idempotently without losing local events. */
    fun mergeRemoteEvents(remoteEntries: List<TimeBankEntry>): Int {
        if (remoteEntries.isEmpty()) return 0
        synchronized(lock) {
            val before = _events.value.size
            val merged = TimeBankEngine.dedupeEvents(_events.value + remoteEntries)
            if (merged.size > before) {
                _events.value = merged
                saveEvents(merged)
            }
            return merged.size - before
        }
    }

    fun updateRules(transform: (TimeBankRules) -> TimeBankRules) {
        synchronized(lock) {
            val next = transform(_rules.value)
            _rules.value = next
            runCatching {
                prefs.edit().putString(KEY_RULES_JSON, json.encodeToString(next)).apply()
            }
        }
    }

    /**
     * Spends [minutes] from the banked balance (if sufficient) and starts or extends the
     * wall-clock anchored [ActiveBumWindow]. Returns the created window or `null` if balance insufficient.
     */
    fun spendAndStartBumWindow(
        minutes: Int,
        nowMs: Long = System.currentTimeMillis(),
        originDeviceId: String = "local",
    ): ActiveBumWindow? {
        if (minutes <= 0) return null
        synchronized(lock) {
            val balance = TimeBankEngine.computeBalance(_events.value)
            if (balance < minutes) return null
            val existing = _activeBumWindow.value?.takeIf { it.isActiveAt(nowMs) }
            val sessionId = existing?.sessionId ?: "bum_${UUID.randomUUID().toString().take(8)}"
            val startedAt = existing?.startedAtMs ?: nowMs
            val baseEnd = existing?.endsAtMs?.takeIf { it > nowMs } ?: nowMs
            val endsAt = baseEnd + minutes * 60_000L
            val granted = (existing?.grantedMinutes ?: 0) + minutes

            val spendEvent = TimeBankEntry(
                eventId = "bum_spend_${sessionId}_${nowMs}",
                kind = TimeBankEventKind.BUM_TIME_SPENT,
                deltaMinutes = -minutes,
                label = if (existing == null) "Started ${minutes}m Bum Time" else "Extended +${minutes}m Bum Time",
                sourceRef = sessionId,
                timestampMs = nowMs,
            )
            val updatedEvents = TimeBankEngine.dedupeEvents(_events.value + spendEvent)
            val window = ActiveBumWindow(
                sessionId = sessionId,
                startedAtMs = startedAt,
                endsAtMs = endsAt,
                grantedMinutes = granted,
                originDeviceId = originDeviceId,
            )
            _events.value = updatedEvents
            _activeBumWindow.value = window
            saveEvents(updatedEvents)
            saveActiveWindow(window)
            HabitatDiag.log("TIME_BANK", "started bum window ${minutes}m endsAt=$endsAt id=$sessionId")
            return window
        }
    }

    /**
     * Ends the current [ActiveBumWindow] early, optionally refunding whole remaining minutes.
     * Returns the number of refunded minutes.
     */
    fun endBumWindowEarly(nowMs: Long = System.currentTimeMillis()): Int {
        synchronized(lock) {
            val current = _activeBumWindow.value ?: return 0
            val refund = TimeBankEngine.computeEarlyRelockRefundMinutes(current, nowMs, _rules.value)
            _activeBumWindow.value = null
            saveActiveWindow(null)
            if (refund > 0) {
                val refundEvent = TimeBankEntry(
                    eventId = "bum_refund_${current.sessionId}_$nowMs",
                    kind = TimeBankEventKind.RE_LOCK_REFUND,
                    deltaMinutes = refund,
                    label = "Re-locked early (+${refund}m refunded)",
                    sourceRef = current.sessionId,
                    timestampMs = nowMs,
                )
                val updated = TimeBankEngine.dedupeEvents(_events.value + refundEvent)
                _events.value = updated
                saveEvents(updated)
            }
            HabitatDiag.log("TIME_BANK", "early re-lock refund=${refund}m id=${current.sessionId}")
            return refund
        }
    }

    /** Clears an expired window cleanly and records an expiry marker once. */
    fun expireWindowIfElapsed(nowMs: Long = System.currentTimeMillis()): Boolean {
        synchronized(lock) {
            val current = _activeBumWindow.value ?: return false
            if (current.isActiveAt(nowMs)) return false
            _activeBumWindow.value = null
            saveActiveWindow(null)
            val expiredEvent = TimeBankEntry(
                eventId = "bum_expired_${current.sessionId}",
                kind = TimeBankEventKind.BUM_TIME_EXPIRED,
                deltaMinutes = 0,
                label = "${current.grantedMinutes}m Bum Time ended · Re-locked",
                sourceRef = current.sessionId,
                timestampMs = current.endsAtMs,
            )
            val updated = TimeBankEngine.dedupeEvents(_events.value + expiredEvent)
            _events.value = updated
            saveEvents(updated)
            return true
        }
    }

    /** Applies a remote wall-clock Bum Time window synced from the paired device. */
    fun applyRemoteBumWindow(window: ActiveBumWindow?) {
        synchronized(lock) {
            _activeBumWindow.value = window
            saveActiveWindow(window)
        }
    }

    private fun loadEvents(): List<TimeBankEntry> {
        val raw = prefs.getString(KEY_EVENTS_JSON, null) ?: return emptyList()
        return runCatching {
            TimeBankEngine.dedupeEvents(json.decodeFromString<List<TimeBankEntry>>(raw))
        }.getOrDefault(emptyList())
    }

    private fun saveEvents(list: List<TimeBankEntry>) {
        // Keep last 500 entries so SharedPreferences stays compact and fast
        val bounded = if (list.size > 500) list.takeLast(500) else list
        runCatching {
            prefs.edit().putString(KEY_EVENTS_JSON, json.encodeToString(bounded)).apply()
        }
    }

    private fun loadRules(): TimeBankRules {
        val raw = prefs.getString(KEY_RULES_JSON, null) ?: return TimeBankRules()
        return runCatching {
            json.decodeFromString<TimeBankRules>(raw)
        }.getOrDefault(TimeBankRules())
    }

    private fun loadActiveWindow(): ActiveBumWindow? {
        val raw = prefs.getString(KEY_ACTIVE_WINDOW_JSON, null) ?: return null
        return runCatching {
            json.decodeFromString<ActiveBumWindow>(raw)
        }.getOrNull()
    }

    private fun saveActiveWindow(window: ActiveBumWindow?) {
        runCatching {
            if (window == null) {
                prefs.edit().remove(KEY_ACTIVE_WINDOW_JSON).apply()
            } else {
                prefs.edit().putString(KEY_ACTIVE_WINDOW_JSON, json.encodeToString(window)).apply()
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "habitat_time_bank_prefs"
        private const val KEY_EVENTS_JSON = "events_json"
        private const val KEY_RULES_JSON = "rules_json"
        private const val KEY_ACTIVE_WINDOW_JSON = "active_window_json"
    }
}

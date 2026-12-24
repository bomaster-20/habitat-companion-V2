package com.habitat.companion.feature.lockdown

import android.content.Context
import com.habitat.companion.core.diag.HabitatDiag
import com.habitat.companion.core.sync.LockdownSyncState
import com.habitat.companion.core.sync.LogicalLockTier
import com.habitat.companion.core.sync.SyncLockdownMode
import com.habitat.companion.core.sync.SyncedTimeBankEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Local durable store for append-only [TimeBankEntry] rows, [TimeBankRules], the Essentials
 * Allowlist checklist, Emergency Override cooldown/audit state, and the wall-clock anchored
 * [ActiveBumWindow] shared across Galaxy S21 FE & Honor Pad 10 via sync.
 */
class TimeBankStore(
    context: Context,
    private val onEventRecorded: ((TimeBankEntry) -> Unit)? = null,
    private val onWindowChanged: ((ActiveBumWindow?) -> Unit)? = null,
) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()

    private val _events = MutableStateFlow(loadEvents())
    val events: StateFlow<List<TimeBankEntry>> = _events.asStateFlow()

    private val _rules = MutableStateFlow(loadRules())
    val rules: StateFlow<TimeBankRules> = _rules.asStateFlow()

    private val _activeBumWindow = MutableStateFlow(loadActiveWindow())
    val activeBumWindow: StateFlow<ActiveBumWindow?> = _activeBumWindow.asStateFlow()

    private val _essentialsAllowlist = MutableStateFlow(loadEssentialsAllowlist())
    /** Persistent checklist of essential apps that should stay allowed inside Curbox. */
    val essentialsAllowlist: StateFlow<List<EssentialsAllowlistItem>> = _essentialsAllowlist.asStateFlow()

    private val _lastEmergencyOverrideAtMs = MutableStateFlow(prefs.getLong(KEY_LAST_EMERGENCY_OVERRIDE_MS, 0L))
    /** Epoch millis when the most recent Emergency Override was triggered (`0L` if never). */
    val lastEmergencyOverrideAtMs: StateFlow<Long> = _lastEmergencyOverrideAtMs.asStateFlow()

    val currentBalanceMinutes: Int
        get() = TimeBankEngine.computeBalance(_events.value)

    /**
     * Appends [entry] idempotently by [TimeBankEntry.eventId].
     * Returns `true` if newly appended, `false` if duplicate eventId already existed.
     */
    fun recordEvent(entry: TimeBankEntry): Boolean {
        val appended = synchronized(lock) {
            val current = _events.value
            if (entry.eventId.isBlank() || current.any { it.eventId == entry.eventId }) {
                return false
            }
            val updated = TimeBankEngine.dedupeEvents(current + entry)
            _events.value = updated
            saveEvents(updated)
            HabitatDiag.log("TIME_BANK", "event=${entry.kind} delta=${entry.deltaMinutes}m id=${entry.eventId}")
            true
        }
        if (appended) {
            onEventRecorded?.invoke(entry)
        }
        return appended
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
                val newestOverrideMs = merged
                    .filter { it.kind == TimeBankEventKind.EMERGENCY_OVERRIDE }
                    .maxOfOrNull { it.timestampMs }
                    ?: 0L
                if (newestOverrideMs > _lastEmergencyOverrideAtMs.value) {
                    _lastEmergencyOverrideAtMs.value = newestOverrideMs
                    prefs.edit().putLong(KEY_LAST_EMERGENCY_OVERRIDE_MS, newestOverrideMs).apply()
                }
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

    /** Persists a toggle update on an Essentials Allowlist checklist item. */
    fun toggleEssentialItem(itemId: String, enabled: Boolean) {
        synchronized(lock) {
            val next = _essentialsAllowlist.value.map { item ->
                if (item.id == itemId) item.copy(enabled = enabled) else item
            }
            _essentialsAllowlist.value = next
            runCatching {
                prefs.edit().putString(KEY_ESSENTIALS_JSON, json.encodeToString(next)).apply()
            }
        }
    }

    /** Returns `true` when the Emergency Override cooldown has elapsed as of [nowMs]. */
    fun canTriggerEmergencyOverride(nowMs: Long = System.currentTimeMillis()): Boolean =
        TimeBankEngine.canTriggerEmergencyOverride(_lastEmergencyOverrideAtMs.value, nowMs, _rules.value)

    /**
     * Records an earn event while strictly enforcing the daily [EarnCategory] cap.
     * When the cap is already hit, appends the event with `deltaMinutes = 0` so completion,
     * XP, and audit history are still recorded without minting extra Bum Time.
     * Returns `(appended, mintedMinutes, capReached)`.
     */
    fun recordCappedEarnEvent(
        eventId: String,
        kind: TimeBankEventKind,
        category: EarnCategory,
        requestedMinutes: Int,
        goldDelta: Int = 0,
        xpDelta: Int = 0,
        label: String,
        sourceRef: String = "",
        timestampMs: Long = System.currentTimeMillis(),
    ): Triple<Boolean, Int, Boolean> {
        val (entry, minted, capped) = synchronized(lock) {
            val rules = _rules.value
            val current = _events.value
            if (eventId.isBlank() || current.any { it.eventId == eventId }) {
                return Triple(false, 0, false)
            }
            val alreadyToday = TimeBankEngine.computeCategoryEarnedToday(current, timestampMs, rules)[category] ?: 0
            val clamped = TimeBankEngine.clampEarnByDailyCap(category, requestedMinutes, alreadyToday, rules)
            val isCapped = requestedMinutes > 0 && clamped < requestedMinutes
            val cap = rules.capForCategory(category)
            val finalLabel = if (isCapped && clamped == 0) {
                "$label · Daily cap reached (${alreadyToday}/${cap}m)"
            } else if (isCapped) {
                "$label · Clamped +${clamped}m (${alreadyToday + clamped}/${cap}m cap)"
            } else {
                label
            }
            val ev = TimeBankEntry(
                eventId = eventId,
                kind = kind,
                deltaMinutes = clamped,
                goldDelta = goldDelta,
                xpDelta = xpDelta,
                label = finalLabel,
                sourceRef = sourceRef,
                timestampMs = timestampMs,
                category = category.name,
                bucket = TimeBankBucket.TODAY,
            )
            val updated = TimeBankEngine.dedupeEvents(current + ev)
            _events.value = updated
            saveEvents(updated)
            HabitatDiag.log("TIME_BANK", "cappedEarn cat=${category.name} req=${requestedMinutes}m minted=${clamped}m id=$eventId")
            Triple(ev, clamped, isCapped)
        }
        onEventRecorded?.invoke(entry)
        return Triple(true, minted, capped)
    }

    /**
     * Reconciles the `12:00 AM` logical day rollover idempotently:
     * 1. Sweeps unused prior-day `TODAY` minutes into `WEEKEND_PIGGY_BANK` (`rollover_<yyyy-MM-dd>`).
     * 2. If an active unlock window crossed midnight, terminates it and enforces `LOCKED`.
     * Returns number of new sweep events appended.
     */
    fun reconcileMidnightRollover(nowMs: Long = System.currentTimeMillis()): Int {
        var sweptEvents: List<TimeBankEntry> = emptyList()
        var forcedRelock = false
        synchronized(lock) {
            val rules = _rules.value
            val sweeps = TimeBankEngine.planMidnightRolloverSweeps(_events.value, nowMs, rules)
            if (sweeps.isNotEmpty()) {
                val merged = TimeBankEngine.dedupeEvents(_events.value + sweeps)
                _events.value = merged
                saveEvents(merged)
                sweptEvents = sweeps
                HabitatDiag.log("ROLLOVER", "Swept ${sweeps.size} day(s) into WEEKEND_PIGGY_BANK")
            }
            val currentWindow = _activeBumWindow.value
            if (currentWindow != null && TimeBankEngine.didWindowCrossRollover(currentWindow, nowMs, rules)) {
                _activeBumWindow.value = null
                saveActiveWindow(null)
                forcedRelock = true
                val ev = TimeBankEntry(
                    eventId = "bum_midnight_${currentWindow.sessionId}",
                    kind = TimeBankEventKind.BUM_TIME_EXPIRED,
                    deltaMinutes = 0,
                    label = "Midnight rollover · Re-locked",
                    sourceRef = currentWindow.sessionId,
                    timestampMs = nowMs,
                    bucket = currentWindow.sourceBucket,
                )
                val merged = TimeBankEngine.dedupeEvents(_events.value + ev)
                _events.value = merged
                saveEvents(merged)
                sweptEvents = sweptEvents + ev
                HabitatDiag.log("ROLLOVER", "Window ${currentWindow.sessionId} crossed midnight -> LOCKED")
            }
        }
        sweptEvents.forEach { onEventRecorded?.invoke(it) }
        if (forcedRelock) onWindowChanged?.invoke(null)
        return sweptEvents.count { it.kind == TimeBankEventKind.PIGGY_BANK_SWEEP }
    }

    /**
     * Spends [minutes] from either today's spendable pool or (strictly on configured weekend days)
     * `WEEKEND_PIGGY_BANK` and starts/extends the wall-clock [ActiveBumWindow].
     */
    fun spendAndStartBumWindow(
        minutes: Int,
        nowMs: Long = System.currentTimeMillis(),
        originDeviceId: String = "local",
        activeTier: String = LogicalLockTier.TIER_1.name,
        usePiggyBank: Boolean = false,
    ): ActiveBumWindow? {
        if (minutes <= 0) return null
        val created: Pair<ActiveBumWindow, TimeBankEntry> = synchronized(lock) {
            val rules = _rules.value
            val bucket = if (usePiggyBank) TimeBankBucket.PIGGY_BANK else TimeBankBucket.TODAY
            if (usePiggyBank && !TimeBankEngine.isWeekendDay(nowMs, rules)) {
                HabitatDiag.log("TIME_BANK", "Blocked weekday piggy bank spend")
                return null
            }
            val available = if (usePiggyBank) {
                TimeBankEngine.computePiggyBankMinutes(_events.value)
            } else {
                TimeBankEngine.computeTodayAvailableMinutes(_events.value, nowMs, rules)
            }
            if (available < minutes) return null
            val existing = _activeBumWindow.value?.takeIf {
                it.isActiveAt(nowMs) && !it.isEmergencyOverride && it.sourceBucket == bucket
            }
            val sessionId = existing?.sessionId ?: "bum_${UUID.randomUUID().toString().take(8)}"
            val startedAt = existing?.startedAtMs ?: nowMs
            val baseEnd = existing?.endsAtMs?.takeIf { it > nowMs } ?: nowMs
            val endsAt = baseEnd + minutes * 60_000L
            val granted = (existing?.grantedMinutes ?: 0) + minutes

            val sourceLabel = if (usePiggyBank) "Weekend Piggy Bank" else "Bum Time"
            val spendEvent = TimeBankEntry(
                eventId = "bum_spend_${sessionId}_$nowMs",
                kind = TimeBankEventKind.BUM_TIME_SPENT,
                deltaMinutes = -minutes,
                label = if (existing == null) "Started ${minutes}m $sourceLabel" else "Extended +${minutes}m $sourceLabel",
                sourceRef = sessionId,
                timestampMs = nowMs,
                bucket = bucket,
            )
            val updatedEvents = TimeBankEngine.dedupeEvents(_events.value + spendEvent)
            val window = ActiveBumWindow(
                sessionId = sessionId,
                startedAtMs = startedAt,
                endsAtMs = endsAt,
                grantedMinutes = granted,
                originDeviceId = originDeviceId,
                activeTier = activeTier,
                isEmergencyOverride = false,
                sourceBucket = bucket,
            )
            _events.value = updatedEvents
            _activeBumWindow.value = window
            saveEvents(updatedEvents)
            saveActiveWindow(window)
            HabitatDiag.log("TIME_BANK", "started bum window ${minutes}m bucket=$bucket tier=$activeTier endsAt=$endsAt id=$sessionId")
            window to spendEvent
        }
        onEventRecorded?.invoke(created.second)
        onWindowChanged?.invoke(created.first)
        return created.first
    }

    /**
     * Triggers the cooldown-gated **5m Emergency Override**:
     * - Fails closed (returns `null`) if cooldown has not elapsed.
     * - Appends an immutable `EMERGENCY_OVERRIDE` audit entry applying configured penalties.
     * - Starts a wall-clock [ActiveBumWindow] marked `isEmergencyOverride = true` (auto re-locks at `0:00`).
     */
    fun startEmergencyOverride(
        nowMs: Long = System.currentTimeMillis(),
        originDeviceId: String = "local",
        activeTier: String = LogicalLockTier.TIER_1.name,
    ): ActiveBumWindow? {
        val result: Pair<ActiveBumWindow, TimeBankEntry> = synchronized(lock) {
            val rules = _rules.value
            if (!TimeBankEngine.canTriggerEmergencyOverride(_lastEmergencyOverrideAtMs.value, nowMs, rules)) {
                return null
            }
            val durationMin = rules.emergencyOverrideDurationMinutes.coerceIn(1, 15)
            val penaltyMin = rules.emergencyOverridePenaltyMinutes.coerceAtLeast(0)
            val penaltyGold = rules.emergencyOverridePenaltyGold.coerceAtLeast(0)
            val sessionId = "emg_${UUID.randomUUID().toString().take(8)}"
            val endsAt = nowMs + durationMin * 60_000L

            val auditEvent = TimeBankEntry(
                eventId = "emergency_override_${sessionId}_$nowMs",
                kind = TimeBankEventKind.EMERGENCY_OVERRIDE,
                deltaMinutes = -penaltyMin,
                goldDelta = -penaltyGold,
                label = buildString {
                    append("Emergency Override (${durationMin}m)")
                    if (penaltyMin > 0) append(" · -${penaltyMin}m penalty")
                    if (penaltyGold > 0) append(" · -${penaltyGold}g penalty")
                },
                sourceRef = sessionId,
                timestampMs = nowMs,
            )
            val window = ActiveBumWindow(
                sessionId = sessionId,
                startedAtMs = nowMs,
                endsAtMs = endsAt,
                grantedMinutes = durationMin,
                originDeviceId = originDeviceId,
                activeTier = activeTier,
                isEmergencyOverride = true,
            )
            val updatedEvents = TimeBankEngine.dedupeEvents(_events.value + auditEvent)
            _events.value = updatedEvents
            _activeBumWindow.value = window
            _lastEmergencyOverrideAtMs.value = nowMs
            saveEvents(updatedEvents)
            saveActiveWindow(window)
            prefs.edit().putLong(KEY_LAST_EMERGENCY_OVERRIDE_MS, nowMs).apply()
            HabitatDiag.log("TIME_BANK", "EMERGENCY_OVERRIDE ${durationMin}m penalty=${penaltyMin}m/${penaltyGold}g id=$sessionId")
            window to auditEvent
        }
        onEventRecorded?.invoke(result.second)
        onWindowChanged?.invoke(result.first)
        return result.first
    }

    /**
     * Ends the current [ActiveBumWindow] early, optionally refunding whole remaining minutes
     * (never refunds Emergency Override windows). Returns the number of refunded minutes.
     */
    fun endBumWindowEarly(nowMs: Long = System.currentTimeMillis()): Int {
        var refundEvent: TimeBankEntry? = null
        val refund = synchronized(lock) {
            val current = _activeBumWindow.value ?: return 0
            val computed = TimeBankEngine.computeEarlyRelockRefundMinutes(current, nowMs, _rules.value)
            _activeBumWindow.value = null
            saveActiveWindow(null)
            if (computed > 0) {
                val refundBucket = current.sourceBucket.ifBlank { TimeBankBucket.TODAY }
                val destLabel = if (refundBucket == TimeBankBucket.PIGGY_BANK) "Weekend Piggy Bank" else "Today"
                val ev = TimeBankEntry(
                    eventId = "bum_refund_${current.sessionId}_$nowMs",
                    kind = TimeBankEventKind.RE_LOCK_REFUND,
                    deltaMinutes = computed,
                    label = "Re-locked early (+${computed}m → $destLabel)",
                    sourceRef = current.sessionId,
                    timestampMs = nowMs,
                    bucket = refundBucket,
                )
                refundEvent = ev
                val updated = TimeBankEngine.dedupeEvents(_events.value + ev)
                _events.value = updated
                saveEvents(updated)
            }
            HabitatDiag.log("TIME_BANK", "early re-lock refund=${computed}m id=${current.sessionId}")
            computed
        }
        refundEvent?.let { onEventRecorded?.invoke(it) }
        onWindowChanged?.invoke(null)
        return refund
    }

    /** Clears an expired window cleanly and records an expiry marker once. */
    fun expireWindowIfElapsed(nowMs: Long = System.currentTimeMillis()): Boolean {
        val expiredEvent: TimeBankEntry? = synchronized(lock) {
            val current = _activeBumWindow.value ?: return false
            if (current.isActiveAt(nowMs)) return false
            _activeBumWindow.value = null
            saveActiveWindow(null)
            val labelPrefix = if (current.isEmergencyOverride) "Emergency Override" else "Bum Time"
            val ev = TimeBankEntry(
                eventId = "bum_expired_${current.sessionId}",
                kind = TimeBankEventKind.BUM_TIME_EXPIRED,
                deltaMinutes = 0,
                label = "${current.grantedMinutes}m $labelPrefix ended · Re-locked",
                sourceRef = current.sessionId,
                timestampMs = current.endsAtMs,
            )
            val updated = TimeBankEngine.dedupeEvents(_events.value + ev)
            _events.value = updated
            saveEvents(updated)
            ev
        }
        if (expiredEvent != null) {
            onEventRecorded?.invoke(expiredEvent)
            onWindowChanged?.invoke(null)
            return true
        }
        return false
    }

    /** Applies a remote wall-clock Bum Time window synced from the paired device. */
    fun applyRemoteBumWindow(window: ActiveBumWindow?) {
        synchronized(lock) {
            _activeBumWindow.value = window
            saveActiveWindow(window)
        }
    }

    /** Converts a domain [TimeBankEntry] to a transport-safe [SyncedTimeBankEntry]. */
    fun toSyncedEntry(entry: TimeBankEntry, originDeviceId: String): SyncedTimeBankEntry =
        SyncedTimeBankEntry(
            eventId = entry.eventId,
            kind = entry.kind.name,
            deltaMinutes = entry.deltaMinutes,
            goldDelta = entry.goldDelta,
            xpDelta = entry.xpDelta,
            label = entry.label,
            sourceRef = entry.sourceRef,
            timestampMs = entry.timestampMs,
            originDeviceId = originDeviceId,
            category = entry.category,
            bucket = entry.bucket,
        )

    /** Converts a synced [SyncedTimeBankEntry] back into a domain [TimeBankEntry] (ignores unknown kinds safely). */
    fun toDomainEntry(synced: SyncedTimeBankEntry): TimeBankEntry? {
        val kind = TimeBankEventKind.entries.firstOrNull { it.name == synced.kind } ?: return null
        return TimeBankEntry(
            eventId = synced.eventId,
            kind = kind,
            deltaMinutes = synced.deltaMinutes,
            goldDelta = synced.goldDelta,
            xpDelta = synced.xpDelta,
            label = synced.label,
            sourceRef = synced.sourceRef,
            timestampMs = synced.timestampMs,
            category = synced.category,
            bucket = synced.bucket.ifBlank { TimeBankBucket.TODAY },
        )
    }

    /** Builds a wall-clock [LockdownSyncState] snapshot from an [ActiveBumWindow] (or `null` -> `LOCKED`). */
    fun toLockdownSyncState(window: ActiveBumWindow?, focusActive: Boolean = false): LockdownSyncState {
        val tier = LogicalLockTier.entries.firstOrNull { it.name == window?.activeTier } ?: LogicalLockTier.TIER_1
        return when {
            window != null -> LockdownSyncState(
                mode = SyncLockdownMode.BUM_TIME_ACTIVE,
                sessionId = window.sessionId,
                startedAtEpochMs = window.startedAtMs,
                endsAtEpochMs = window.endsAtMs,
                activeTier = tier,
                grantedMinutes = window.grantedMinutes,
                isEmergencyOverride = window.isEmergencyOverride,
            )
            focusActive -> LockdownSyncState(
                mode = SyncLockdownMode.STUDY_FOCUS,
                activeTier = LogicalLockTier.TIER_1,
            )
            else -> LockdownSyncState(
                mode = SyncLockdownMode.LOCKED,
                activeTier = LogicalLockTier.TIER_1,
            )
        }
    }

    /** Converts a remote [LockdownSyncState] into an [ActiveBumWindow] when currently unlocked. */
    fun fromLockdownSyncState(
        state: LockdownSyncState,
        nowMs: Long = System.currentTimeMillis(),
    ): ActiveBumWindow? = if (state.isBumTimeActiveAt(nowMs) && state.sessionId.isNotBlank()) {
        ActiveBumWindow(
            sessionId = state.sessionId,
            startedAtMs = state.startedAtEpochMs,
            endsAtMs = state.endsAtEpochMs,
            grantedMinutes = state.grantedMinutes.coerceAtLeast(1),
            originDeviceId = state.originDeviceId.ifBlank { "remote" },
            activeTier = state.activeTier.name,
            isEmergencyOverride = state.isEmergencyOverride,
        )
    } else {
        null
    }

    private fun loadEvents(): List<TimeBankEntry> {
        val raw = prefs.getString(KEY_EVENTS_JSON, null) ?: return emptyList()
        return runCatching {
            TimeBankEngine.dedupeEvents(json.decodeFromString<List<TimeBankEntry>>(raw))
        }.getOrDefault(emptyList())
    }

    private fun saveEvents(list: List<TimeBankEntry>) {
        // Always retain immutable EMERGENCY_OVERRIDE audit entries alongside the latest 500 regular events.
        val bounded = if (list.size > 500) {
            val auditOverrides = list.filter { it.kind == TimeBankEventKind.EMERGENCY_OVERRIDE }
            val recentRegular = list.filter { it.kind != TimeBankEventKind.EMERGENCY_OVERRIDE }.takeLast(500)
            TimeBankEngine.dedupeEvents(auditOverrides + recentRegular)
        } else {
            list
        }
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

    private fun loadEssentialsAllowlist(): List<EssentialsAllowlistItem> {
        val raw = prefs.getString(KEY_ESSENTIALS_JSON, null) ?: return DEFAULT_ESSENTIALS_ALLOWLIST
        val saved = runCatching {
            json.decodeFromString<List<EssentialsAllowlistItem>>(raw)
        }.getOrDefault(emptyList()).associateBy { it.id }
        return DEFAULT_ESSENTIALS_ALLOWLIST.map { def ->
            saved[def.id]?.let { def.copy(enabled = it.enabled) } ?: def
        }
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
        private const val KEY_ESSENTIALS_JSON = "essentials_allowlist_json"
        private const val KEY_LAST_EMERGENCY_OVERRIDE_MS = "last_emergency_override_ms"
    }
}

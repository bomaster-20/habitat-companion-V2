package com.habitat.companion.core.lockdown

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.floor

/** Categories of append-only Time Bank ledger events that mint or consume Bum Time minutes. */
@Serializable
enum class TimeBankEventKind(val displayLabel: String) {
    FOCUS_EARNED("Focus"),
    AI_PROOF_EARNED("Photo Proof"),
    ANKI_EARNED("AnkiDroid"),
    BOSS_DEFEATED("Boss Defeat"),
    SHOP_PURCHASED("Gold Exchange"),
    BUM_TIME_SPENT("Bum Time"),
    BUM_TIME_EXPIRED("Expired"),
    RE_LOCK_REFUND("Early Re-Lock"),
}

/** Single immutable, `eventId`-deduplicated Time Bank ledger record (positive mints, negative spends). */
@Serializable
data class TimeBankEntry(
    val eventId: String,
    val kind: TimeBankEventKind,
    val deltaMinutes: Int,
    val goldDelta: Int = 0,
    val xpDelta: Int = 0,
    val label: String,
    val sourceRef: String = "",
    val timestampMs: Long,
)

/** Tunable earn/spend conversion rates backing [TimeBankEngine] calculations. */
@Serializable
data class TimeBankRules(
    val focusMinutesPer25: Int = 10,
    val aiProofBonusMinutes: Int = 10,
    val ankiClearMinutes: Int = 20,
    val ankiDailyTargetMinutes: Int = 15,
    val bossDefeatMinutes: Int = 45,
    val goldCostPer10Min: Int = 20,
    val refundOnEarlyRelock: Boolean = true,
    val quickDurations: List<Int> = listOf(10, 20, 30),
)

/** Persisted active unlock ("Bum Time") window spanning `[startedAtMs, endsAtMs)`. */
@Serializable
data class ActiveBumWindow(
    val sessionId: String,
    val startedAtMs: Long,
    val endsAtMs: Long,
    val grantedMinutes: Int,
    val originDeviceId: String = "local",
) {
    /** Non-negative milliseconds remaining as of [nowMs]. */
    fun remainingMsAt(nowMs: Long): Long = (endsAtMs - nowMs).coerceAtLeast(0L)
    /** Returns `true` while [nowMs] is strictly before [endsAtMs]. */
    fun isActiveAt(nowMs: Long): Boolean = endsAtMs > nowMs
}

/** High-level lock posture derived strictly from active focus session and Bum Time window state. */
sealed interface LockdownState {
    /** Distraction groups remain locked until the user earns or spends Bum Time. */
    data class Locked(
        val reasonLabel: String = "Distractions locked until you study",
    ) : LockdownState

    /** A timed study session is running or paused with pending reward minutes. */
    data class StudyFocus(
        val title: String,
        val remainingMs: Long,
        val isPaused: Boolean,
        val pendingEarnMinutes: Int,
    ) : LockdownState

    /** An unlocked Bum Time window is active and scheduled to auto re-lock at [endsAtMs]. */
    data class BumTimeActive(
        val sessionId: String,
        val startedAtMs: Long,
        val endsAtMs: Long,
        val grantedMinutes: Int,
    ) : LockdownState {
        fun remainingMsAt(nowMs: Long): Long = (endsAtMs - nowMs).coerceAtLeast(0L)
    }
}

/** Rollup snapshot consumed by the Lock Command hero surface and Time Bank sheet. */
data class TimeBankSummary(
    val bankedMinutes: Int,
    val earnedTodayMinutes: Int,
    val spentTodayMinutes: Int,
    val expiredTodayMinutes: Int,
    val goldBalance: Int,
    val goldPurchasableBumMinutes: Int,
    val effectiveCostPer10Min: Int,
    val lockdownState: LockdownState,
    val verifiedProofCount: Int,
    val ankiStatusLabel: String,
    val activeBossName: String,
    val activeBossHpRatio: Float,
) {
    val totalPotentialMinutes: Int get() = (bankedMinutes + goldPurchasableBumMinutes).coerceAtLeast(0)
}

/**
 * Pure Kotlin single source of truth for Bum Time minting, spending, early re-lock refunds,
 * fatigue-adjusted Gold exchange, and LockdownState derivation.
 * Zero fake balances — every number comes strictly from real `eventId`-deduped events.
 */
object TimeBankEngine {

    private val dayFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    /** Deduplicates append-only events strictly by [TimeBankEntry.eventId], preserving chronological order. */
    fun dedupeEvents(events: List<TimeBankEntry>): List<TimeBankEntry> {
        val seen = HashSet<String>(events.size)
        val out = ArrayList<TimeBankEntry>(events.size)
        for (entry in events.sortedBy { it.timestampMs }) {
            if (entry.eventId.isNotBlank() && seen.add(entry.eventId)) {
                out.add(entry)
            }
        }
        return out
    }

    /** Computes net spendable Bum Time minutes strictly from deduped events (never negative). */
    fun computeBalance(events: List<TimeBankEntry>): Int =
        dedupeEvents(events).sumOf { it.deltaMinutes }.coerceAtLeast(0)

    /** Earn ratio for completed focus blocks (e.g. 25m focus → 10m, 50m → 20m, 90m → 36m). */
    fun computeFocusEarnMinutes(focusDurationMinutes: Int, rules: TimeBankRules): Int {
        if (focusDurationMinutes <= 0 || rules.focusMinutesPer25 <= 0) return 0
        return ((focusDurationMinutes * rules.focusMinutesPer25) / 25.0).let { floor(it).toInt() }.coerceAtLeast(1)
    }

    /** Fatigue-adjusted Gold cost for a given number of Bum Time minutes. */
    fun computeGoldBumCost(minutes: Int, fatigueMultiplier: Double, rules: TimeBankRules): Int {
        if (minutes <= 0) return 0
        val safeMult = fatigueMultiplier.coerceIn(1.0, 5.0)
        val basePerMin = rules.goldCostPer10Min.coerceAtLeast(1) / 10.0
        return ceil(minutes * basePerMin * safeMult).toInt().coerceAtLeast(1)
    }

    /** Whole Bum Time minutes purchasable right now with [goldBalance] at [fatigueMultiplier]. */
    fun computeGoldPurchasableMinutes(
        goldBalance: Int,
        fatigueMultiplier: Double,
        rules: TimeBankRules,
    ): Int {
        if (goldBalance <= 0) return 0
        val safeMult = fatigueMultiplier.coerceIn(1.0, 5.0)
        val costPerMin = (rules.goldCostPer10Min.coerceAtLeast(1) / 10.0) * safeMult
        if (costPerMin <= 0.0) return 0
        return floor(goldBalance / costPerMin).toInt().coerceAtLeast(0)
    }

    /**
     * Whole unused minutes refunded when the user taps **Re-Lock Early**.
     * Always clamped to `[0, grantedMinutes]` and returns 0 if refund rule is off.
     */
    fun computeEarlyRelockRefundMinutes(
        window: ActiveBumWindow,
        nowMs: Long,
        rules: TimeBankRules,
    ): Int {
        if (!rules.refundOnEarlyRelock) return 0
        val remainingMs = window.remainingMsAt(nowMs)
        val wholeMins = (remainingMs / 60_000L).toInt()
        return wholeMins.coerceIn(0, window.grantedMinutes.coerceAtLeast(0))
    }

    fun deriveLockdownState(
        nowMs: Long,
        activeBumWindow: ActiveBumWindow?,
        studyFocusActive: Boolean,
        studyFocusTitle: String,
        studyFocusRemainingMs: Long,
        studyFocusPaused: Boolean,
        studyFocusEarnMinutes: Int,
        lockedReasonLabel: String = "Distractions locked until you study",
    ): LockdownState = when {
        activeBumWindow != null && activeBumWindow.isActiveAt(nowMs) -> LockdownState.BumTimeActive(
            sessionId = activeBumWindow.sessionId,
            startedAtMs = activeBumWindow.startedAtMs,
            endsAtMs = activeBumWindow.endsAtMs,
            grantedMinutes = activeBumWindow.grantedMinutes,
        )
        studyFocusActive -> LockdownState.StudyFocus(
            title = studyFocusTitle.ifBlank { "Study Focus" },
            remainingMs = studyFocusRemainingMs.coerceAtLeast(0L),
            isPaused = studyFocusPaused,
            pendingEarnMinutes = studyFocusEarnMinutes.coerceAtLeast(0),
        )
        else -> LockdownState.Locked(reasonLabel = lockedReasonLabel)
    }

    fun deriveSummary(
        nowMs: Long,
        events: List<TimeBankEntry>,
        rules: TimeBankRules,
        goldBalance: Int,
        fatigueMultiplier: Double,
        activeBumWindow: ActiveBumWindow?,
        studyFocusActive: Boolean,
        studyFocusTitle: String,
        studyFocusRemainingMs: Long,
        studyFocusPaused: Boolean,
        studyFocusEarnMinutes: Int,
        verifiedProofCount: Int,
        ankiStatusLabel: String,
        activeBossName: String,
        activeBossHpRatio: Float,
        timezoneId: String = "Africa/Cairo",
    ): TimeBankSummary {
        val deduped = dedupeEvents(events)
        val zone = runCatching { ZoneId.of(timezoneId) }.getOrElse { ZoneId.of("Africa/Cairo") }
        val todayKey = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().format(dayFormatter)
        var earnedToday = 0
        var spentToday = 0
        var expiredToday = 0
        for (e in deduped) {
            val eDay = Instant.ofEpochMilli(e.timestampMs).atZone(zone).toLocalDate().format(dayFormatter)
            if (eDay == todayKey) {
                when {
                    e.kind == TimeBankEventKind.BUM_TIME_EXPIRED -> expiredToday += kotlin.math.abs(e.deltaMinutes)
                    e.deltaMinutes > 0 -> earnedToday += e.deltaMinutes
                    e.deltaMinutes < 0 -> spentToday += -e.deltaMinutes
                }
            }
        }
        val banked = deduped.sumOf { it.deltaMinutes }.coerceAtLeast(0)
        val purchasable = computeGoldPurchasableMinutes(goldBalance, fatigueMultiplier, rules)
        val effectiveCost10 = computeGoldBumCost(10, fatigueMultiplier, rules)
        val lockdownState = deriveLockdownState(
            nowMs = nowMs,
            activeBumWindow = activeBumWindow,
            studyFocusActive = studyFocusActive,
            studyFocusTitle = studyFocusTitle,
            studyFocusRemainingMs = studyFocusRemainingMs,
            studyFocusPaused = studyFocusPaused,
            studyFocusEarnMinutes = studyFocusEarnMinutes,
        )
        return TimeBankSummary(
            bankedMinutes = banked,
            earnedTodayMinutes = earnedToday,
            spentTodayMinutes = spentToday,
            expiredTodayMinutes = expiredToday,
            goldBalance = goldBalance.coerceAtLeast(0),
            goldPurchasableBumMinutes = purchasable,
            effectiveCostPer10Min = effectiveCost10,
            lockdownState = lockdownState,
            verifiedProofCount = verifiedProofCount.coerceAtLeast(0),
            ankiStatusLabel = ankiStatusLabel,
            activeBossName = activeBossName,
            activeBossHpRatio = activeBossHpRatio.coerceIn(0f, 1f),
        )
    }

    /** Formats a duration in `MM:SS` (or `H:MM:SS` when >= 1 hour) using zero floating-point drift. */
    fun formatCountdownMmSs(remainingMs: Long): String {
        val totalSeconds = (remainingMs.coerceAtLeast(0L) + 999L) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }
}

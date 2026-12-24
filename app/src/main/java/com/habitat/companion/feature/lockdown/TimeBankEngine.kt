package com.habitat.companion.feature.lockdown

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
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
    EMERGENCY_OVERRIDE("Emergency Override"),
    PIGGY_BANK_SWEEP("Piggy Bank Sweep"),
    CAP_CLAMPED("Daily Cap Clamped"),
    OVERDRAFT_CLAMPED("Overdraft Clamped"),
}

/** Daily earn cap buckets derived from task/schedule tags (`[CAT:LAB]`, `[CAT:LECTURE]`, etc.). */
@Serializable
enum class EarnCategory(val label: String, val defaultDailyCapMinutes: Int) {
    LAB("Labs", 30),
    LECTURE("Lectures", 20),
    TASK("Tasks / Misc", 40),
    ANKI("Anki", 25),
    FOCUS("Focus", 60),
    BOSS("Boss", 60),
}

/** Selectable weekend day-pairs determining when `WEEKEND_PIGGY_BANK` may be broken. */
@Serializable
enum class WeekendPreset(val label: String, val dayOfWeeks: Set<Int>) {
    FRI_SAT("Fri–Sat (Egypt)", setOf(DayOfWeek.FRIDAY.value, DayOfWeek.SATURDAY.value)),
    SAT_SUN("Sat–Sun", setOf(DayOfWeek.SATURDAY.value, DayOfWeek.SUNDAY.value)),
}

/** Bucket names storing earned/spent minutes inside [TimeBankEntry] and [ActiveBumWindow]. */
object TimeBankBucket {
    const val TODAY = "TODAY"
    const val PIGGY_BANK = "PIGGY_BANK"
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
    val category: String = "",
    val bucket: String = TimeBankBucket.TODAY,
)

/** Checklist entry representing an always-allowed essential app in Curbox setup. */
@Serializable
data class EssentialsAllowlistItem(
    val id: String,
    val label: String,
    val category: String,
    val enabled: Boolean = true,
)

/** Default essentials allowlist covering utilities, Uber, banking, messaging, and tablet/laptop Telegram. */
val DEFAULT_ESSENTIALS_ALLOWLIST: List<EssentialsAllowlistItem> = listOf(
    EssentialsAllowlistItem(
        id = "utilities",
        label = "Utilities (Phone, Maps, Calendar, Calculator, Settings)",
        category = "System",
        enabled = true,
    ),
    EssentialsAllowlistItem(
        id = "uber",
        label = "Uber / Ride-hailing",
        category = "Transit",
        enabled = true,
    ),
    EssentialsAllowlistItem(
        id = "banking",
        label = "Banking & Wallet Apps",
        category = "Finance",
        enabled = true,
    ),
    EssentialsAllowlistItem(
        id = "whatsapp",
        label = "WhatsApp",
        category = "Messaging",
        enabled = true,
    ),
    EssentialsAllowlistItem(
        id = "messenger",
        label = "Messenger",
        category = "Messaging",
        enabled = true,
    ),
    EssentialsAllowlistItem(
        id = "telegram_tablet_laptop",
        label = "Telegram (Tablet / Laptop only)",
        category = "Study Comms",
        enabled = true,
    ),
)

/** Tunable earn/spend conversion rates, daily category caps, rollover, and Emergency Override policy. */
@Serializable
data class TimeBankRules(
    val focusMinutesPer25: Int = 10,
    val aiProofBonusMinutes: Int = 10,
    val ankiClearMinutes: Int = 10,
    val ankiDailyTargetMinutes: Int = 15,
    val bossDefeatMinutes: Int = 45,
    val goldCostPer10Min: Int = 20,
    val refundOnEarlyRelock: Boolean = true,
    val quickDurations: List<Int> = listOf(10, 20, 30),
    val emergencyOverrideDurationMinutes: Int = 5,
    val emergencyOverrideCooldownMinutes: Int = 120,
    val emergencyOverridePenaltyMinutes: Int = 10,
    val emergencyOverridePenaltyGold: Int = 0,
    val rolloverHour: Int = 0,
    val timezoneId: String = "Africa/Cairo",
    val weekendPreset: WeekendPreset = WeekendPreset.FRI_SAT,
    val dailyCapLabMinutes: Int = EarnCategory.LAB.defaultDailyCapMinutes,
    val dailyCapLectureMinutes: Int = EarnCategory.LECTURE.defaultDailyCapMinutes,
    val dailyCapTaskMinutes: Int = EarnCategory.TASK.defaultDailyCapMinutes,
    val dailyCapAnkiMinutes: Int = EarnCategory.ANKI.defaultDailyCapMinutes,
    val requireProofPoseCheck: Boolean = true,
    val bossPenaltiesEnabled: Boolean = true,
    val settingsChangeDelaySeconds: Int = 30,
) {
    /** Returns the configured daily Bum Time cap (minutes) for [category]. */
    fun capForCategory(category: EarnCategory): Int = when (category) {
        EarnCategory.LAB -> dailyCapLabMinutes.coerceAtLeast(0)
        EarnCategory.LECTURE -> dailyCapLectureMinutes.coerceAtLeast(0)
        EarnCategory.TASK -> dailyCapTaskMinutes.coerceAtLeast(0)
        EarnCategory.ANKI -> dailyCapAnkiMinutes.coerceAtLeast(0)
        EarnCategory.FOCUS -> 180
        EarnCategory.BOSS -> 120
    }
}

/** Persisted active unlock ("Bum Time" or Emergency Override) window spanning `[startedAtMs, endsAtMs)`. */
@Serializable
data class ActiveBumWindow(
    val sessionId: String,
    val startedAtMs: Long,
    val endsAtMs: Long,
    val grantedMinutes: Int,
    val originDeviceId: String = "local",
    val activeTier: String = "TIER_1",
    val isEmergencyOverride: Boolean = false,
    val sourceBucket: String = TimeBankBucket.TODAY,
) {
    /** Non-negative milliseconds remaining as of [nowMs]. */
    fun remainingMsAt(nowMs: Long): Long = (endsAtMs - nowMs).coerceAtLeast(0L)
    /** Returns `true` while [nowMs] is strictly before [endsAtMs]. */
    fun isActiveAt(nowMs: Long): Boolean = endsAtMs > nowMs
    /** Stable alarm identifier used with `PassAlarmScheduler`. */
    fun alarmId(): String = if (isEmergencyOverride) "emg_window_$sessionId" else "bum_window_$sessionId"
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

    /** An unlocked Bum Time (or Emergency Override) window is active and scheduled to auto re-lock at [endsAtMs]. */
    data class BumTimeActive(
        val sessionId: String,
        val startedAtMs: Long,
        val endsAtMs: Long,
        val grantedMinutes: Int,
        val isEmergencyOverride: Boolean = false,
    ) : LockdownState {
        fun remainingMsAt(nowMs: Long): Long = (endsAtMs - nowMs).coerceAtLeast(0L)
    }
}

/** Rollup snapshot consumed by the Lock Command hero surface and Time Bank sheet. */
data class TimeBankSummary(
    val bankedMinutes: Int,
    val todayAvailableMinutes: Int = bankedMinutes,
    val weekendPiggyBankMinutes: Int = 0,
    val isWeekendNow: Boolean = false,
    val categoryEarnedToday: Map<EarnCategory, Int> = emptyMap(),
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
 * Emergency Override policy, fatigue-adjusted Gold exchange, and LockdownState derivation.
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

    /** Computes net lifetime balance excluding internal bucket sweep transfers (never double-counts). */
    fun computeBalance(events: List<TimeBankEntry>): Int =
        dedupeEvents(events)
            .filter { it.kind != TimeBankEventKind.PIGGY_BANK_SWEEP }
            .sumOf { it.deltaMinutes }
            .coerceAtLeast(0)

    /** Resolves logical zone safely, falling back to `Africa/Cairo`. */
    fun resolveZone(timezoneId: String): ZoneId =
        runCatching { ZoneId.of(timezoneId) }.getOrElse { ZoneId.of("Africa/Cairo") }

    /**
     * Logical day key (`yyyy-MM-dd`) applying [rolloverHour] (`0` = `12:00 AM` sharp default)
     * in [timezoneId]. Times strictly before [rolloverHour] belong to the previous logical day.
     */
    fun logicalDayKey(
        nowMs: Long,
        timezoneId: String = "Africa/Cairo",
        rolloverHour: Int = 0,
    ): String {
        val zone = resolveZone(timezoneId)
        val safeHour = rolloverHour.coerceIn(0, 23)
        val zoned = Instant.ofEpochMilli(nowMs).atZone(zone)
        val logicalDate = if (zoned.hour < safeHour) zoned.toLocalDate().minusDays(1) else zoned.toLocalDate()
        return logicalDate.format(dayFormatter)
    }

    /** Epoch millis of the next scheduled rollover strictly after [nowMs]. */
    fun nextRolloverEpochMs(
        nowMs: Long,
        rules: TimeBankRules,
    ): Long {
        val zone = resolveZone(rules.timezoneId)
        val safeHour = rules.rolloverHour.coerceIn(0, 23)
        val zoned = Instant.ofEpochMilli(nowMs).atZone(zone)
        val todayRollover = zoned.toLocalDate().atTime(LocalTime.of(safeHour, 0)).atZone(zone)
        val next = if (zoned.isBefore(todayRollover)) todayRollover else todayRollover.plusDays(1)
        return next.toInstant().toEpochMilli()
    }

    /** Returns `true` when the logical day of [nowMs] falls on the configured [WeekendPreset]. */
    fun isWeekendDay(nowMs: Long, rules: TimeBankRules): Boolean {
        val zone = resolveZone(rules.timezoneId)
        val key = logicalDayKey(nowMs, rules.timezoneId, rules.rolloverHour)
        val date = runCatching { LocalDate.parse(key, dayFormatter) }
            .getOrElse { Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate() }
        return date.dayOfWeek.value in rules.weekendPreset.dayOfWeeks
    }

    /** Returns `true` if [window] started on an earlier logical day than [nowMs]. */
    fun didWindowCrossRollover(
        window: ActiveBumWindow,
        nowMs: Long,
        rules: TimeBankRules,
    ): Boolean {
        val startKey = logicalDayKey(window.startedAtMs, rules.timezoneId, rules.rolloverHour)
        val nowKey = logicalDayKey(nowMs, rules.timezoneId, rules.rolloverHour)
        return startKey != nowKey
    }

    /** Net spendable `TODAY` minutes strictly belonging to the current logical day. */
    fun computeTodayAvailableMinutes(
        events: List<TimeBankEntry>,
        nowMs: Long,
        rules: TimeBankRules,
    ): Int {
        val todayKey = logicalDayKey(nowMs, rules.timezoneId, rules.rolloverHour)
        return dedupeEvents(events)
            .filter { entry ->
                entry.kind != TimeBankEventKind.PIGGY_BANK_SWEEP &&
                    entry.bucket != TimeBankBucket.PIGGY_BANK &&
                    logicalDayKey(entry.timestampMs, rules.timezoneId, rules.rolloverHour) == todayKey
            }
            .sumOf { it.deltaMinutes }
            .coerceAtLeast(0)
    }

    /** Net spendable balance sitting inside `WEEKEND_PIGGY_BANK` (sweeps + weekend refunds - weekend spends). */
    fun computePiggyBankMinutes(events: List<TimeBankEntry>): Int =
        dedupeEvents(events)
            .filter { entry ->
                entry.kind == TimeBankEventKind.PIGGY_BANK_SWEEP ||
                    entry.bucket == TimeBankBucket.PIGGY_BANK
            }
            .sumOf { it.deltaMinutes }
            .coerceAtLeast(0)

    /**
     * Plans deterministic idempotent midnight sweep events (`rollover_<yyyy-MM-dd>`) moving
     * unused positive `TODAY` minutes from every completed prior logical day into `WEEKEND_PIGGY_BANK`.
     * Safe to run repeatedly on Phone & Tablet — identical `eventId` prevents double sweeps!
     */
    fun planMidnightRolloverSweeps(
        events: List<TimeBankEntry>,
        nowMs: Long,
        rules: TimeBankRules,
    ): List<TimeBankEntry> {
        val deduped = dedupeEvents(events)
        val todayKey = logicalDayKey(nowMs, rules.timezoneId, rules.rolloverHour)
        val existingIds = deduped.mapTo(HashSet()) { it.eventId }
        val zone = resolveZone(rules.timezoneId)
        val safeHour = rules.rolloverHour.coerceIn(0, 23)

        val balanceByDay = sortedMapOf<String, Int>()
        for (e in deduped) {
            if (e.kind == TimeBankEventKind.PIGGY_BANK_SWEEP || e.bucket == TimeBankBucket.PIGGY_BANK) continue
            val dayKey = logicalDayKey(e.timestampMs, rules.timezoneId, rules.rolloverHour)
            if (dayKey < todayKey) {
                balanceByDay[dayKey] = (balanceByDay[dayKey] ?: 0) + e.deltaMinutes
            }
        }

        val sweeps = mutableListOf<TimeBankEntry>()
        for ((dayKey, netMinutes) in balanceByDay) {
            if (netMinutes <= 0) continue
            val sweepId = buildRolloverEventId(dayKey)
            if (sweepId in existingIds) continue
            val sweepTs = runCatching {
                LocalDate.parse(dayKey, dayFormatter)
                    .plusDays(1)
                    .atTime(LocalTime.of(safeHour, 0))
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()
            }.getOrDefault(nowMs)
            sweeps.add(
                TimeBankEntry(
                    eventId = sweepId,
                    kind = TimeBankEventKind.PIGGY_BANK_SWEEP,
                    deltaMinutes = netMinutes,
                    label = "Midnight sweep ($dayKey) → Weekend Piggy Bank",
                    sourceRef = dayKey,
                    timestampMs = sweepTs,
                    category = "",
                    bucket = TimeBankBucket.PIGGY_BANK,
                ),
            )
        }
        return sweeps
    }

    /** Stable cross-device idempotent rollover event key for a logical day (`yyyy-MM-dd`). */
    fun buildRolloverEventId(logicalDayKey: String): String = "rollover_$logicalDayKey"

    /** Sums net Bum Time minutes minted today per [EarnCategory] including post-merge `CAP_CLAMPED` offsets. */
    fun computeCategoryEarnedToday(
        events: List<TimeBankEntry>,
        nowMs: Long,
        rules: TimeBankRules,
    ): Map<EarnCategory, Int> {
        val todayKey = logicalDayKey(nowMs, rules.timezoneId, rules.rolloverHour)
        val totals = mutableMapOf<EarnCategory, Int>()
        for (e in dedupeEvents(events)) {
            if (logicalDayKey(e.timestampMs, rules.timezoneId, rules.rolloverHour) != todayKey) continue
            val isEarn = e.deltaMinutes > 0
            val isClamp = e.kind == TimeBankEventKind.CAP_CLAMPED && e.deltaMinutes < 0
            if (!isEarn && !isClamp) continue
            val cat = resolveEntryCategory(e) ?: continue
            totals[cat] = ((totals[cat] ?: 0) + e.deltaMinutes).coerceAtLeast(0)
        }
        return totals
    }

    /** Maps an earn (or `CAP_CLAMPED`) event to its [EarnCategory] (returns `null` for refunds/sweeps/gold purchases). */
    fun resolveEntryCategory(entry: TimeBankEntry): EarnCategory? {
        if (entry.category.isNotBlank()) {
            EarnCategory.entries.firstOrNull { it.name.equals(entry.category, ignoreCase = true) }?.let { return it }
        }
        return when (entry.kind) {
            TimeBankEventKind.ANKI_EARNED -> EarnCategory.ANKI
            TimeBankEventKind.FOCUS_EARNED -> EarnCategory.FOCUS
            TimeBankEventKind.BOSS_DEFEATED -> EarnCategory.BOSS
            TimeBankEventKind.AI_PROOF_EARNED -> EarnCategory.TASK
            else -> null
        }
    }

    /**
     * Clamps [requestedMinutes] so today's total for [category] never exceeds [TimeBankRules.capForCategory].
     * Returns `0` when the category has already hit its daily cap (completion/XP still record normally).
     */
    fun clampEarnByDailyCap(
        category: EarnCategory,
        requestedMinutes: Int,
        alreadyEarnedToday: Int,
        rules: TimeBankRules,
    ): Int {
        if (requestedMinutes <= 0) return 0
        val cap = rules.capForCategory(category)
        val remaining = (cap - alreadyEarnedToday.coerceAtLeast(0)).coerceAtLeast(0)
        return requestedMinutes.coerceAtMost(remaining)
    }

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
     * Always clamped to `[0, grantedMinutes]`, returns `0` if refund rule is off, and
     * never refunds Emergency Override windows.
     */
    fun computeEarlyRelockRefundMinutes(
        window: ActiveBumWindow,
        nowMs: Long,
        rules: TimeBankRules,
    ): Int {
        if (!rules.refundOnEarlyRelock || window.isEmergencyOverride) return 0
        val remainingMs = window.remainingMsAt(nowMs)
        val wholeMins = (remainingMs / 60_000L).toInt()
        return wholeMins.coerceIn(0, window.grantedMinutes.coerceAtLeast(0))
    }

    /** Remaining Emergency Override cooldown in milliseconds (`0L` when ready to trigger). */
    fun computeEmergencyOverrideCooldownRemainingMs(
        lastOverrideMs: Long,
        nowMs: Long,
        rules: TimeBankRules,
    ): Long {
        if (lastOverrideMs <= 0L) return 0L
        val cooldownMs = rules.emergencyOverrideCooldownMinutes.coerceAtLeast(1) * 60_000L
        return ((lastOverrideMs + cooldownMs) - nowMs).coerceAtLeast(0L)
    }

    /** Returns `true` when the Emergency Override cooldown has elapsed. */
    fun canTriggerEmergencyOverride(
        lastOverrideMs: Long,
        nowMs: Long,
        rules: TimeBankRules,
    ): Boolean = computeEmergencyOverrideCooldownRemainingMs(lastOverrideMs, nowMs, rules) == 0L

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
            isEmergencyOverride = activeBumWindow.isEmergencyOverride,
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
        val todayKey = logicalDayKey(nowMs, timezoneId, rules.rolloverHour)
        var earnedToday = 0
        var spentToday = 0
        var expiredToday = 0
        for (e in deduped) {
            val eDay = logicalDayKey(e.timestampMs, timezoneId, rules.rolloverHour)
            if (eDay == todayKey && e.kind != TimeBankEventKind.PIGGY_BANK_SWEEP) {
                when {
                    e.kind == TimeBankEventKind.BUM_TIME_EXPIRED -> expiredToday += kotlin.math.abs(e.deltaMinutes)
                    e.kind == TimeBankEventKind.CAP_CLAMPED -> earnedToday = (earnedToday + e.deltaMinutes).coerceAtLeast(0)
                    e.kind == TimeBankEventKind.OVERDRAFT_CLAMPED -> Unit
                    e.deltaMinutes > 0 -> earnedToday += e.deltaMinutes
                    e.deltaMinutes < 0 -> spentToday += -e.deltaMinutes
                }
            }
        }
        val effectiveRules = rules.copy(timezoneId = timezoneId)
        val banked = computeBalance(deduped)
        val todayAvailable = computeTodayAvailableMinutes(deduped, nowMs, effectiveRules)
        val piggyBank = computePiggyBankMinutes(deduped)
        val weekendNow = isWeekendDay(nowMs, effectiveRules)
        val catEarned = computeCategoryEarnedToday(deduped, nowMs, effectiveRules)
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
            todayAvailableMinutes = todayAvailable,
            weekendPiggyBankMinutes = piggyBank,
            isWeekendNow = weekendNow,
            categoryEarnedToday = catEarned,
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

package com.habitat.companion.ledger

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class PassEscalationScope {
    PER_PASS_TYPE,
    SHARED_POOL
}

/**
 * Versioned, JSON-serializable economy configuration.
 * Ready for Slice 3 cross-device sync (S21 FE <-> Honor Pad 10).
 *
 * Inherited V1 defaults:
 * - dayResetHour = 4 (04:00 local)
 * - maxHp = 100, coreHabitMissPenalty = 25, recoveryHpRestore = 50, xpPerLevel = 250
 * - mysteryLootChance = 0.20 (20%)
 *
 * New configurable defaults (tuned for positive ROI & anti-exploit):
 * - eatTheFrogSwapGold = 15
 * - coinBoost15x2hGold = 25 (1.5x / 2h)
 * - coinBoost20x2hGold = 55 (2.0x / 2h)
 * - coinBoostDurationMinutes = 120 (2h), cap = 1 active / no stack
 * - focusStakeTiers = [10, 25, 50], focusStakeBonusRatio = 0.50 (escrow + 50% bonus)
 * - passEscalationScope = PER_PASS_TYPE
 */
@Serializable
data class EconomyConfig(
    val configVersion: Int = CURRENT_CONFIG_VERSION,
    val dayResetHour: Int = DEFAULT_DAY_RESET_HOUR,
    val minFocusMinutesForReward: Int = DEFAULT_MIN_FOCUS_MINUTES,
    val passEscalationEnabled: Boolean = true,
    val passEscalationScope: PassEscalationScope = PassEscalationScope.PER_PASS_TYPE,
    val passEscalationCurve: List<Double> = DEFAULT_PASS_ESCALATION_CURVE,
    val confirmDelaySeconds: Int = DEFAULT_CONFIRM_DELAY_SECONDS,
    val baseDayPassGold: Int = BASE_DAY_PASS_GOLD,
    val baseLeisurePassGold: Int = BASE_LEISURE_PASS_GOLD,
    val streakFreezeGold: Int = STREAK_FREEZE_GOLD,
    val hpPotionGold: Int = HP_POTION_GOLD,
    val eatTheFrogSwapGold: Int = DEFAULT_EAT_THE_FROG_SWAP_GOLD,
    val focusStakeTiers: List<Int> = DEFAULT_FOCUS_STAKE_TIERS,
    val focusStakeBonusRatio: Double = DEFAULT_FOCUS_STAKE_BONUS_RATIO,
    val coinBoost15x2hGold: Int = DEFAULT_COIN_BOOST_15X_2H_GOLD,
    val coinBoost20x2hGold: Int = DEFAULT_COIN_BOOST_20X_2H_GOLD,
    val coinBoostDurationMinutes: Int = DEFAULT_COIN_BOOST_DURATION_MINUTES,
    val coinBoostAppliesToXp: Boolean = false,
    val coinBoostMaxActive: Int = 1,
    val mysteryLootChance: Double = DEFAULT_MYSTERY_LOOT_CHANCE,
    val mysteryLootBonusMinutes: Int = DEFAULT_MYSTERY_LOOT_BONUS_MINUTES,
    val mysteryLootBonusGold: Int = DEFAULT_MYSTERY_LOOT_BONUS_GOLD,
    val eatTheFrogBaseMinutes: Int = DEFAULT_EAT_THE_FROG_BASE_MINUTES,
    val maxHp: Int = MAX_HP,
    val coreHabitMissPenalty: Int = CORE_HABIT_MISS_PENALTY,
    val recoveryHpRestore: Int = RECOVERY_HP_RESTORE,
    val xpPerLevel: Int = XP_PER_LEVEL,
    val emergencyLoanGrantMinutes: Int = EMERGENCY_LOAN_GRANT_MINUTES,
    val emergencyLoanDebtMinutes: Int = EMERGENCY_LOAN_DEBT_MINUTES
) {
    val effectiveDayResetHour: Int
        get() = dayResetHour.coerceIn(0, 6)

    val focusStakeMaxGold: Int
        get() = focusStakeTiers.maxOrNull() ?: 50

    companion object {
        const val CURRENT_CONFIG_VERSION = 2
        const val DEFAULT_DAY_RESET_HOUR = 4
        const val DEFAULT_MIN_FOCUS_MINUTES = 15
        const val DEFAULT_CONFIRM_DELAY_SECONDS = 60
        const val MAX_HP = 100
        const val CORE_HABIT_MISS_PENALTY = 25
        const val RECOVERY_HP_RESTORE = 50
        const val XP_PER_LEVEL = 250
        const val BASE_DAY_PASS_GOLD = 150
        const val BASE_LEISURE_PASS_GOLD = 40
        const val STREAK_FREEZE_GOLD = 60
        const val HP_POTION_GOLD = 30
        const val DEFAULT_EAT_THE_FROG_SWAP_GOLD = 15
        const val DEFAULT_COIN_BOOST_15X_2H_GOLD = 25
        const val DEFAULT_COIN_BOOST_20X_2H_GOLD = 55
        const val DEFAULT_COIN_BOOST_DURATION_MINUTES = 120
        const val DEFAULT_FOCUS_STAKE_BONUS_RATIO = 0.50
        const val DEFAULT_MYSTERY_LOOT_CHANCE = 0.20
        const val DEFAULT_MYSTERY_LOOT_BONUS_MINUTES = 15
        const val DEFAULT_MYSTERY_LOOT_BONUS_GOLD = 50
        const val DEFAULT_EAT_THE_FROG_BASE_MINUTES = 25
        const val EMERGENCY_LOAN_GRANT_MINUTES = 5
        const val EMERGENCY_LOAN_DEBT_MINUTES = 10
        val DEFAULT_FOCUS_STAKE_TIERS: List<Int> = listOf(10, 25, 50)
        val DEFAULT_PASS_ESCALATION_CURVE: List<Double> = listOf(1.0, 1.5, 2.25)
    }
}

/**
 * Forward-compatible, immutable append-only ledger event envelope.
 *
 * Unknown future event types are stored safely in `typeName` and skipped during fold
 * without losing data or crashing. Events with `schemaVersion > CURRENT_SCHEMA_VERSION`
 * are also preserved untouched in SQLite and skipped safely.
 */
@Serializable
data class LedgerEvent(
    val id: String = UUID.randomUUID().toString(),
    val deviceId: String = "local",
    val timestampMs: Long = System.currentTimeMillis(),
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val origin: String = ORIGIN_USER,
    val typeName: String,
    val goldDelta: Int = 0,
    val xpDelta: Int = 0,
    val hpDelta: Int = 0,
    val debtMinutesDelta: Int = 0,
    val metaJson: String = "{}"
) {
    /** Secondary constructor for strongly typed event creation. */
    constructor(
        type: EventType,
        id: String = UUID.randomUUID().toString(),
        deviceId: String = "local",
        timestampMs: Long = System.currentTimeMillis(),
        schemaVersion: Int = CURRENT_SCHEMA_VERSION,
        origin: String = if (type == EventType.DEVELOPER_SANDBOX) ORIGIN_SANDBOX else ORIGIN_USER,
        goldDelta: Int = 0,
        xpDelta: Int = 0,
        hpDelta: Int = 0,
        debtMinutesDelta: Int = 0,
        metaJson: String = "{}"
    ) : this(
        id = id,
        deviceId = deviceId,
        timestampMs = timestampMs,
        schemaVersion = schemaVersion,
        origin = origin,
        typeName = type.name,
        goldDelta = goldDelta,
        xpDelta = xpDelta,
        hpDelta = hpDelta,
        debtMinutesDelta = debtMinutesDelta,
        metaJson = metaJson
    )

    val knownType: EventType?
        get() = EventType.entries.firstOrNull { it.name == typeName }

    val isSandbox: Boolean
        get() = origin == ORIGIN_SANDBOX

    @Serializable
    enum class EventType {
        FOCUS_SESSION_COMPLETED,
        FOCUS_STAKE_PLACED,
        FOCUS_STAKE_WON,
        FOCUS_STAKE_FORFEITED,
        EAT_THE_FROG_COMPLETED,
        EAT_THE_FROG_SWAP,
        MYSTERY_LOOT_CLAIMED,
        SHOP_PURCHASE_DAY_PASS,
        SHOP_PURCHASE_LEISURE_PASS,
        SHOP_PURCHASE_STREAK_FREEZE,
        SHOP_PURCHASE_HP_POTION,
        SHOP_PURCHASE_COIN_BOOST,
        PASS_ACTIVATED,
        PASS_EXPIRED,
        COIN_BOOST_EXPIRED,
        DEBT_PAID_DOWN,
        EMERGENCY_LOAN_TAKEN,
        DAILY_HP_EVALUATION,
        STREAK_FREEZE_CONSUMED,
        REST_DAY_TOGGLED,
        BAD_DAY_RECOVERY_TOGGLED,
        DEVELOPER_SANDBOX,
        SYNC_IMPORT,
        SYNC_EXPORT
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val ORIGIN_USER = "USER"
        const val ORIGIN_SANDBOX = "SANDBOX"
        const val ORIGIN_SYSTEM = "SYSTEM"
    }
}

/**
 * Versioned export envelope ready for Slice 3 Syncthing-Fork import/merge.
 */
@Serializable
data class LedgerExportEnvelope(
    val format: String = FORMAT_ID,
    val schemaVersion: Int = LedgerEvent.CURRENT_SCHEMA_VERSION,
    val configVersion: Int = EconomyConfig.CURRENT_CONFIG_VERSION,
    val exportedAtMs: Long,
    val events: List<LedgerEvent>
) {
    companion object {
        const val FORMAT_ID = "habitat-ledger"
    }
}

@Serializable
data class CoinBoost(
    val id: String,
    val multiplier: Double,
    val durationMinutes: Int,
    val expiresAtMs: Long,
    val appliesToXp: Boolean = false
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs >= expiresAtMs

    fun remainingMinutes(nowMs: Long = System.currentTimeMillis()): Int =
        maxOf(0, ((expiresAtMs - nowMs + 59_999L) / 60_000L).toInt())

    val scopeLabel: String
        get() = if (appliesToXp) "Gold + XP" else "Gold only"
}

@Serializable
data class OwnedPass(
    val id: String = UUID.randomUUID().toString(),
    val type: PassType,
    val purchasedAtMs: Long = System.currentTimeMillis(),
    val activatedAtMs: Long? = null,
    val expiresAtMs: Long? = null,
    val targetGroupIds: List<String> = emptyList(),
    val stoppedFocus: Boolean = false,
    val reconciledAtMs: Long? = null,
    /**
     * Schema-v2: the reducers this pass ACTUALLY switched `enabled -> disabled`
     * (snapshot-before-disable). Empty for legacy passes — they fall back to
     * [targetGroupIds] mapped to app-blocker targets.
     */
    val pausedTargets: List<PassTarget> = emptyList()
) {
    @Serializable
    enum class PassType(val displayName: String) {
        DAY_PASS("Day Pass"),
        LEISURE_PASS_1H("1-Hour Pass"),
        STREAK_FREEZE("Streak Freeze"),
        HP_POTION("HP Potion")
    }

    val isActive: Boolean
        get() = expiresAtMs != null && reconciledAtMs == null

    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        reconciledAtMs != null || (expiresAtMs?.let { nowMs >= it } ?: false)

    fun isCurrentlyRunning(nowMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtMs != null && reconciledAtMs == null && nowMs < expiresAtMs

    /**
     * Does this pass currently hold [target] paused? Legacy passes hold every
     * app-blocker group in [targetGroupIds]; schema-v2 passes hold their
     * snapshot-taken [pausedTargets].
     */
    fun holdsTarget(target: PassTarget): Boolean = when {
        pausedTargets.isNotEmpty() -> pausedTargets.any { it.stableKey == target.stableKey }
        target.kind == PassTargetKind.APP_BLOCKER_GROUP && target.id in targetGroupIds -> true
        else -> false
    }

    /** All reducers this pass holds paused, normalized to typed targets. */
    val heldTargets: List<PassTarget>
        get() = if (pausedTargets.isNotEmpty()) {
            pausedTargets
        } else {
            targetGroupIds.map { PassTarget(PassTargetKind.APP_BLOCKER_GROUP, it) }
        }
}

@Serializable
enum class MysteryLootType(
    val title: String,
    val rewardLabel: String,
    val description: String
) {
    BONUS_MINUTES_15(
        title = "Time Vault Surge",
        rewardLabel = "+15 Bonus Gold/Mins",
        description = "Adds 15 bonus reward minutes (converted to Gold & XP) to your ledger."
    ),
    XP_BOOST_2X(
        title = "Arcane Scholar Elixir",
        rewardLabel = "2x XP Boost",
        description = "Doubles XP earned from the completed session to accelerate leveling."
    ),
    FREE_STREAK_FREEZE(
        title = "Glacier Shield Drop",
        rewardLabel = "Free Streak Freeze",
        description = "Adds +1 Streak Freeze shield to guard your HP if a core habit is missed."
    ),
    GOLD_50(
        title = "Golden Cache",
        rewardLabel = "+50 Gold",
        description = "Adds 50 Gold coins directly to spend in the Gold Shop."
    )
}

@Serializable
data class LedgerFolder(
    val gold: Int = 0,
    val totalXp: Int = 0,
    val level: Int = 1,
    val hp: Int = EconomyConfig.MAX_HP,
    val streakDays: Int = 0,
    val lastCompletedDateIso: String = "",
    val recoveryPenaltyActive: Boolean = false,
    val debtMinutes: Int = 0,
    val activeCoinBoost: CoinBoost? = null,
    val ownedPasses: List<OwnedPass> = emptyList(),
    val passesUsedToday: Int = 0,
    val passesUsedTodayByType: Map<String, Int> = emptyMap(),
    val lastPassResetDay: String = "",
    val focusStakeEscrow: Int = 0,
    val badDayRecoveryActive: Boolean = false,
    val lastDailyBossDate: String = "",
    val dailyBossSwapCount: Int = 0,
    val lastSwapDate: String = "",
    val skippedFutureEventsCount: Int = 0,
    val economyConfig: EconomyConfig = EconomyConfig()
) {
    val xpInLevel: Int
        get() = RpgEngine.xpIntoCurrentLevel(totalXp, economyConfig.xpPerLevel)

    val xpForNextLevel: Int
        get() = economyConfig.xpPerLevel

    val streakMultiplier: Double
        get() = RpgEngine.streakMultiplier(streakDays)

    val hpProgress: Float
        get() = (hp.toFloat() / economyConfig.maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)

    val isDebtClean: Boolean
        get() = debtMinutes <= 0

    val effectiveDayResetHour: Int
        get() = economyConfig.effectiveDayResetHour

    val streakFreezeCount: Int
        get() = ownedPasses.count { it.type == OwnedPass.PassType.STREAK_FREEZE && it.expiresAtMs == null }

    fun passesUsedFor(type: OwnedPass.PassType): Int = when (economyConfig.passEscalationScope) {
        PassEscalationScope.PER_PASS_TYPE -> passesUsedTodayByType[type.name] ?: 0
        PassEscalationScope.SHARED_POOL -> passesUsedToday
    }

    fun activeCoinBoostOrNull(nowMs: Long = System.currentTimeMillis()): CoinBoost? =
        activeCoinBoost?.takeIf { !it.isExpired(nowMs) }

    fun activeTimedPassOrNull(nowMs: Long = System.currentTimeMillis()): OwnedPass? =
        ownedPasses
            .filter { it.isCurrentlyRunning(nowMs) }
            .maxByOrNull { it.expiresAtMs ?: 0L }

    companion object {
        const val MAX_HP = EconomyConfig.MAX_HP
        const val CORE_HABIT_MISS_PENALTY = EconomyConfig.CORE_HABIT_MISS_PENALTY
        const val RECOVERY_HP_RESTORE = EconomyConfig.RECOVERY_HP_RESTORE
        const val XP_PER_LEVEL = EconomyConfig.XP_PER_LEVEL
        const val BASE_DAY_PASS_GOLD = EconomyConfig.BASE_DAY_PASS_GOLD
        const val BASE_LEISURE_PASS_GOLD = EconomyConfig.BASE_LEISURE_PASS_GOLD
        const val STREAK_FREEZE_GOLD = EconomyConfig.STREAK_FREEZE_GOLD
        const val HP_POTION_GOLD = EconomyConfig.HP_POTION_GOLD
        const val EAT_THE_FROG_SWAP_GOLD = EconomyConfig.DEFAULT_EAT_THE_FROG_SWAP_GOLD
    }
}

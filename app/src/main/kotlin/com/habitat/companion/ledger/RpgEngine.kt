package com.habitat.companion.ledger

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.random.Random

data class FocusRewardResult(
    val baseMinutes: Int,
    val streakMultiplier: Double,
    val bossMultiplier: Double,
    val goldenBountyMultiplier: Double,
    val boostGoldMultiplier: Double,
    val boostXpMultiplier: Double,
    val hpPenaltyApplied: Boolean,
    val finalMinutes: Int,
    val goldEarned: Int,
    val xpEarned: Int,
    val hpRestored: Int,
    val newHp: Int,
    val newTotalXp: Int,
    val newLevel: Int,
    val newStreakDays: Int,
    val mysteryLoot: MysteryLootType?
)

data class PassActivationMeta(
    val passId: String?,
    val passType: OwnedPass.PassType,
    val targetGroupIds: List<String>,
    val stoppedFocus: Boolean,
    val activatedAtMs: Long,
    val expiresAtMs: Long,
    val targets: List<PassTarget> = emptyList()
)

/** One non-zero delta pill on a Ledger History row (`+25m`, `+31g`, `+50 XP`, `-10m debt`). */
data class DeltaPill(val text: String, val isPositive: Boolean)

data class EventDisplaySummary(
    val title: String,
    val deltaText: String?,
    val isPositive: Boolean,
    val isNegative: Boolean,
    val isUnknownFuture: Boolean = false,
    /** Every non-zero delta of the event, so Boost / Boss / Stake math is verifiable at a glance. */
    val pills: List<DeltaPill> = emptyList()
)

/**
 * Pure-Kotlin RPG economy engine — ZERO Android dependencies.
 * Forward-compatible: unknown future event types or higher schemaVersion rows
 * are preserved untouched and skipped safely during folding.
 */
object RpgEngine {

    /**
     * Version of the `PASS_ACTIVATED` meta structure itself (NOT the event schema):
     * v2 adds the typed `targets` array. Embedded in metaJson so future readers can
     * branch without guessing.
     */
    const val PASS_META_SCHEMA_VERSION = 2

    private val json = Json { ignoreUnknownKeys = true }

    fun levelForXp(totalXp: Int, xpPerLevel: Int = EconomyConfig.XP_PER_LEVEL): Int =
        1 + (totalXp.coerceAtLeast(0) / xpPerLevel.coerceAtLeast(1))

    fun xpIntoCurrentLevel(totalXp: Int, xpPerLevel: Int = EconomyConfig.XP_PER_LEVEL): Int =
        totalXp.coerceAtLeast(0) % xpPerLevel.coerceAtLeast(1)

    fun streakMultiplier(streakDays: Int): Double = when {
        streakDays >= 7 -> 1.5
        streakDays >= 3 -> 1.25
        else -> 1.0
    }

    fun computeEscalatedPrice(
        basePrice: Int,
        passesUsedToday: Int,
        curve: List<Double>,
        escalationEnabled: Boolean = true
    ): Int {
        if (!escalationEnabled || passesUsedToday <= 0 || curve.isEmpty()) return basePrice
        val index = passesUsedToday.coerceAtMost(curve.lastIndex)
        return (basePrice * curve[index]).roundToInt()
    }

    fun computePassPrice(folder: LedgerFolder, passType: OwnedPass.PassType): Int {
        val cfg = folder.economyConfig
        val base = when (passType) {
            OwnedPass.PassType.DAY_PASS -> cfg.baseDayPassGold
            OwnedPass.PassType.LEISURE_PASS_1H -> cfg.baseLeisurePassGold
            OwnedPass.PassType.STREAK_FREEZE -> cfg.streakFreezeGold
            OwnedPass.PassType.HP_POTION -> cfg.hpPotionGold
        }
        return when (passType) {
            OwnedPass.PassType.DAY_PASS,
            OwnedPass.PassType.LEISURE_PASS_1H -> computeEscalatedPrice(
                basePrice = base,
                passesUsedToday = folder.passesUsedFor(passType),
                curve = cfg.passEscalationCurve,
                escalationEnabled = cfg.passEscalationEnabled
            )
            else -> base
        }
    }

    fun logicalDayKey(
        timestampMs: Long,
        resetHour: Int = EconomyConfig.DEFAULT_DAY_RESET_HOUR,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val clampedHour = resetHour.coerceIn(0, 6)
        val zdt = Instant.ofEpochMilli(timestampMs).atZone(zoneId)
        val logicalDate: LocalDate = if (zdt.hour < clampedHour) zdt.toLocalDate().minusDays(1) else zdt.toLocalDate()
        return logicalDate.toString()
    }

    fun nextDayResetEpochMs(
        nowMs: Long,
        resetHour: Int = EconomyConfig.DEFAULT_DAY_RESET_HOUR,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val clampedHour = resetHour.coerceIn(0, 6)
        val zdt = Instant.ofEpochMilli(nowMs).atZone(zoneId)
        val todayReset = zdt.toLocalDate().atTime(clampedHour, 0).atZone(zoneId)
        val nextReset = if (zdt.isBefore(todayReset)) todayReset else todayReset.plusDays(1)
        return nextReset.toInstant().toEpochMilli()
    }

    fun rollMysteryLoot(
        random: Random = Random.Default,
        chance: Double = EconomyConfig.DEFAULT_MYSTERY_LOOT_CHANCE
    ): MysteryLootType? {
        if (chance <= 0.0) return null
        if (random.nextDouble() >= chance) return null
        val entries = MysteryLootType.entries
        return entries[random.nextInt(entries.size)]
    }

    fun canActivateCoinBoost(folder: LedgerFolder, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (folder.economyConfig.coinBoostMaxActive <= 0) return false
        return folder.activeCoinBoostOrNull(nowMs) == null
    }

    /**
     * Repository-level no-op suppression — prevents writing zero-impact noise rows
     * such as `DEBT_PAID_DOWN {"minutes":0}` to SQLite.
     */
    fun shouldPersistEvent(folder: LedgerFolder, event: LedgerEvent): Boolean {
        if (event.schemaVersion > LedgerEvent.CURRENT_SCHEMA_VERSION) return true
        val type = event.knownType ?: return true // Preserve unknown future event types untouched
        return when (type) {
            LedgerEvent.EventType.DEBT_PAID_DOWN -> {
                val paid = event.metaJson.getIntOrNull("minutes") ?: event.debtMinutesDelta.let { if (it < 0) -it else 0 }
                paid > 0 && folder.debtMinutes > 0
            }
            LedgerEvent.EventType.DEVELOPER_SANDBOX -> {
                val action = event.metaJson.getStringOrNull("sandbox")
                !action.isNullOrBlank() || event.goldDelta != 0 || event.xpDelta != 0 || event.hpDelta != 0 || event.debtMinutesDelta != 0
            }
            LedgerEvent.EventType.SHOP_PURCHASE_COIN_BOOST -> canActivateCoinBoost(folder, event.timestampMs)
            else -> true
        }
    }

    fun computeFocusReward(
        folder: LedgerFolder,
        baseMinutes: Int,
        isDailyBoss: Boolean = false,
        isGoldenBounty: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        random: Random? = null
    ): FocusRewardResult {
        val cfg = folder.economyConfig
        val todayIso = logicalDayKey(nowMs, cfg.effectiveDayResetHour, zoneId)
        val yesterdayIso = LocalDate.parse(todayIso).minusDays(1).toString()
        val nextStreak = when (folder.lastCompletedDateIso) {
            todayIso -> folder.streakDays.coerceAtLeast(1)
            yesterdayIso -> folder.streakDays + 1
            else -> 1
        }
        val streakMult = streakMultiplier(nextStreak)
        val bossMult = if (isDailyBoss) 1.5 else 1.0
        val goldenMult = if (isGoldenBounty) 2.0 else 1.0
        val hpPenalty = folder.recoveryPenaltyActive || folder.hp <= 0
        val hpFactor = if (hpPenalty) 0.5 else 1.0

        val activeBoost = folder.activeCoinBoostOrNull(nowMs)
        val boostGoldMult = activeBoost?.multiplier ?: 1.0
        val boostXpMult = if (activeBoost != null && activeBoost.appliesToXp) activeBoost.multiplier else 1.0

        val finalMinutes = (baseMinutes * streakMult * bossMult * hpFactor).roundToInt().coerceAtLeast(1)
        val goldEarned = (finalMinutes * goldenMult * boostGoldMult).roundToInt().coerceAtLeast(5)
        val xpEarned = (finalMinutes * 2 * goldenMult * boostXpMult).roundToInt().coerceAtLeast(1)

        val hpRestored = if (hpPenalty) cfg.recoveryHpRestore else 0
        val newHp = (folder.hp + hpRestored).coerceIn(0, cfg.maxHp)
        val newTotalXp = folder.totalXp + xpEarned
        val newLevel = levelForXp(newTotalXp, cfg.xpPerLevel)

        val loot = random?.let { rollMysteryLoot(it, cfg.mysteryLootChance) }

        return FocusRewardResult(
            baseMinutes = baseMinutes,
            streakMultiplier = streakMult,
            bossMultiplier = bossMult,
            goldenBountyMultiplier = goldenMult,
            boostGoldMultiplier = boostGoldMult,
            boostXpMultiplier = boostXpMult,
            hpPenaltyApplied = hpPenalty,
            finalMinutes = finalMinutes,
            goldEarned = goldEarned,
            xpEarned = xpEarned,
            hpRestored = hpRestored,
            newHp = newHp,
            newTotalXp = newTotalXp,
            newLevel = newLevel,
            newStreakDays = nextStreak,
            mysteryLoot = loot
        )
    }

    fun evaluateDailyHp(
        folder: LedgerFolder,
        missedCore: Boolean
    ): Triple<Int, Boolean, Boolean> {
        val cfg = folder.economyConfig
        if (!missedCore) return Triple(folder.hp, folder.hp <= 0, false)
        if (folder.badDayRecoveryActive) {
            return Triple(folder.hp, folder.recoveryPenaltyActive, false)
        }
        if (folder.streakFreezeCount > 0) {
            return Triple(folder.hp, false, true)
        }
        val nextHp = (folder.hp - cfg.coreHabitMissPenalty).coerceAtLeast(0)
        return Triple(nextHp, nextHp <= 0, false)
    }

    /**
     * Schema-v2 activation meta: typed `targets` array (the reducers the pass actually
     * switched off, snapshot-before-disable) + legacy `targetGroupIds`/`stoppedFocus`
     * fields kept populated so older readers still fold the event correctly.
     */
    fun buildPassActivatedMetaJson(
        passType: OwnedPass.PassType,
        targetGroupIds: List<String>,
        stoppedFocus: Boolean,
        activatedAtMs: Long,
        expiresAtMs: Long,
        passId: String? = null,
        targets: List<PassTarget> = emptyList()
    ): String = buildJsonObject {
        put("schemaVersion", PASS_META_SCHEMA_VERSION)
        put("passType", passType.name)
        put("activatedAtMs", activatedAtMs)
        put("expiresAtMs", expiresAtMs)
        put("stoppedFocus", stoppedFocus)
        if (!passId.isNullOrBlank()) put("passId", passId)
        putJsonArray("targetGroupIds") {
            targetGroupIds.filter { it.isNotBlank() }.distinct().forEach { add(it) }
        }
        // Keep legacy single field populated for backward compatibility with older readers
        targetGroupIds.firstOrNull { it.isNotBlank() }?.let { put("targetGroupId", it) }
        val normalizedTargets = targets.ifEmpty {
            targetGroupIds.filter { it.isNotBlank() }.distinct().map {
                PassTarget(PassTargetKind.APP_BLOCKER_GROUP, it)
            }
        }
        putJsonArray("targets") {
            normalizedTargets.forEach { target ->
                add(buildJsonObject {
                    put("kind", target.kind.name)
                    put("id", target.id)
                    put("name", target.name)
                })
            }
        }
    }.toString()

    /** Parses the typed `targets` array written by [buildPassActivatedMetaJson]. */
    fun extractPassTargets(metaJson: String): List<PassTarget> {
        val obj = metaJson.parseJsonObject() ?: return emptyList()
        val array = obj["targets"] as? JsonArray ?: return emptyList()
        return array.mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            val kindName = (o["kind"] as? JsonPrimitive)?.content ?: return@mapNotNull null
            val kind = PassTargetKind.entries.firstOrNull { it.name == kindName } ?: return@mapNotNull null
            PassTarget(
                kind = kind,
                id = (o["id"] as? JsonPrimitive)?.content.orEmpty(),
                name = (o["name"] as? JsonPrimitive)?.content.orEmpty()
            )
        }.distinctBy { it.stableKey }
    }

    fun extractPassActivationMeta(metaJson: String): PassActivationMeta? {
        val passType = extractPassType(metaJson) ?: return null
        val obj = metaJson.parseJsonObject()
        val arrayIds = (obj?.get("targetGroupIds") as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.content?.takeIf { s -> s.isNotBlank() } }
            .orEmpty()
        val legacyId = metaJson.getStringOrNull("targetGroupId")?.takeIf { it.isNotBlank() }
        val groupIds = if (arrayIds.isNotEmpty()) arrayIds else listOfNotNull(legacyId)
        val expiresAtMs = extractExpiresAtMs(metaJson) ?: return null
        val activatedAtMs = metaJson.getLongOrNull("activatedAtMs") ?: 0L
        val stoppedFocus = metaJson.getBooleanOrNull("stoppedFocus") ?: false
        return PassActivationMeta(
            passId = metaJson.getStringOrNull("passId"),
            passType = passType,
            targetGroupIds = groupIds.distinct(),
            stoppedFocus = stoppedFocus,
            activatedAtMs = activatedAtMs,
            expiresAtMs = expiresAtMs,
            targets = extractPassTargets(metaJson)
        )
    }

    fun extractExpiresAtMs(metaJson: String): Long? = metaJson.getLongOrNull("expiresAtMs")

    fun extractTargetGroupId(metaJson: String): String? =
        extractTargetGroupIds(metaJson).firstOrNull()

    fun extractTargetGroupIds(metaJson: String): List<String> {
        val obj = metaJson.parseJsonObject()
        val arrayIds = (obj?.get("targetGroupIds") as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.content?.takeIf { s -> s.isNotBlank() } }
            .orEmpty()
        if (arrayIds.isNotEmpty()) return arrayIds.distinct()
        return listOfNotNull(metaJson.getStringOrNull("targetGroupId")?.takeIf { it.isNotBlank() })
    }

    fun extractPassType(metaJson: String): OwnedPass.PassType? {
        val name = metaJson.getStringOrNull("passType") ?: return null
        return OwnedPass.PassType.entries.firstOrNull { it.name == name }
    }

    fun buildExportEnvelope(events: List<LedgerEvent>, nowMs: Long = System.currentTimeMillis()): LedgerExportEnvelope =
        LedgerExportEnvelope(
            format = LedgerExportEnvelope.FORMAT_ID,
            schemaVersion = LedgerEvent.CURRENT_SCHEMA_VERSION,
            configVersion = EconomyConfig.CURRENT_CONFIG_VERSION,
            exportedAtMs = nowMs,
            events = events
        )

    /**
     * Plain-English summary for human-readable Ledger History UI.
     */
    fun formatEventSummary(event: LedgerEvent): EventDisplaySummary {
        val type = event.knownType
        if (event.schemaVersion > LedgerEvent.CURRENT_SCHEMA_VERSION || type == null) {
            return EventDisplaySummary(
                title = "Future event (${event.typeName})",
                deltaText = "v${event.schemaVersion}",
                isPositive = false,
                isNegative = false,
                isUnknownFuture = true
            )
        }
        val goldStr = when {
            event.goldDelta > 0 -> "+${event.goldDelta}g"
            event.goldDelta < 0 -> "${event.goldDelta}g"
            else -> null
        }
        return when (type) {
            LedgerEvent.EventType.FOCUS_SESSION_COMPLETED -> {
                val mins = event.metaJson.getIntOrNull("minutes") ?: 0
                val delta = goldStr ?: if (mins > 0) "+${mins}m" else null
                EventDisplaySummary(
                    "Focus Complete ${mins}m",
                    delta,
                    isPositive = true,
                    isNegative = false,
                    pills = rewardPills(event, baseMinutes = mins, includeMinutes = true)
                )
            }
            LedgerEvent.EventType.EAT_THE_FROG_COMPLETED -> {
                val mins = event.metaJson.getIntOrNull("minutes") ?: 0
                EventDisplaySummary(
                    "Eat the Frog ${mins}m",
                    goldStr,
                    isPositive = true,
                    isNegative = false,
                    pills = rewardPills(event, baseMinutes = mins, includeMinutes = true)
                )
            }
            LedgerEvent.EventType.EAT_THE_FROG_SWAP -> {
                val fee = event.metaJson.getIntOrNull("feeGold") ?: -event.goldDelta
                EventDisplaySummary("Eat the Frog Swap", "-${fee}g", isPositive = false, isNegative = true)
            }
            LedgerEvent.EventType.SHOP_PURCHASE_DAY_PASS -> {
                val price = event.metaJson.getIntOrNull("price") ?: -event.goldDelta
                EventDisplaySummary("Day Pass", "-${price}g", isPositive = false, isNegative = true)
            }
            LedgerEvent.EventType.SHOP_PURCHASE_LEISURE_PASS -> {
                val price = event.metaJson.getIntOrNull("price") ?: -event.goldDelta
                EventDisplaySummary("1-Hour Pass", "-${price}g", isPositive = false, isNegative = true)
            }
            LedgerEvent.EventType.SHOP_PURCHASE_STREAK_FREEZE -> {
                val price = event.metaJson.getIntOrNull("price") ?: -event.goldDelta
                EventDisplaySummary("Streak Freeze", "-${price}g", isPositive = false, isNegative = true)
            }
            LedgerEvent.EventType.SHOP_PURCHASE_HP_POTION -> {
                val price = event.metaJson.getIntOrNull("price") ?: -event.goldDelta
                EventDisplaySummary("HP Potion (+50 HP)", "-${price}g", isPositive = false, isNegative = true)
            }
            LedgerEvent.EventType.SHOP_PURCHASE_COIN_BOOST -> {
                val mult = event.metaJson.getDoubleOrNull("multiplier") ?: 1.5
                val dur = event.metaJson.getIntOrNull("durationMinutes") ?: 120
                val price = event.metaJson.getIntOrNull("price") ?: -event.goldDelta
                EventDisplaySummary("${mult}x Coin Boost (${dur}m)", "-${price}g", isPositive = false, isNegative = true)
            }
            LedgerEvent.EventType.PASS_ACTIVATED -> {
                val pType = extractPassType(event.metaJson)?.displayName ?: "Pass"
                val count = extractTargetGroupIds(event.metaJson).size
                val targetLabel = if (count > 0) " ($count group${if (count == 1) "" else "s"})" else ""
                EventDisplaySummary("$pType Activated$targetLabel", "Active", isPositive = true, isNegative = false)
            }
            LedgerEvent.EventType.PASS_EXPIRED -> {
                val pType = extractPassType(event.metaJson)?.displayName ?: "Pass"
                EventDisplaySummary("$pType Expired", "Re-locked", isPositive = false, isNegative = false)
            }
            LedgerEvent.EventType.FOCUS_STAKE_PLACED -> {
                val stake = event.metaJson.getIntOrNull("stakeGold") ?: -event.goldDelta
                EventDisplaySummary("Focus Stake Placed", "-${stake}g", isPositive = false, isNegative = true)
            }
            LedgerEvent.EventType.FOCUS_STAKE_WON -> {
                val stake = event.metaJson.getIntOrNull("stakeGold") ?: 0
                val bonus = (stake * 0.5).roundToInt()
                EventDisplaySummary("Focus Stake Won", "+${stake + bonus}g", isPositive = true, isNegative = false)
            }
            LedgerEvent.EventType.FOCUS_STAKE_FORFEITED -> {
                val stake = event.metaJson.getIntOrNull("stakeGold") ?: 0
                EventDisplaySummary("Focus Stake Lost", "-${stake}g", isPositive = false, isNegative = true)
            }
            LedgerEvent.EventType.MYSTERY_LOOT_CLAIMED -> {
                val lootName = event.metaJson.getStringOrNull("lootType")
                val loot = MysteryLootType.entries.firstOrNull { it.name == lootName }
                EventDisplaySummary("Mystery Loot: ${loot?.title ?: "Reward"}", goldStr ?: loot?.rewardLabel, isPositive = true, isNegative = false)
            }
            LedgerEvent.EventType.DEBT_PAID_DOWN -> {
                val paid = event.metaJson.getIntOrNull("minutes") ?: 0
                EventDisplaySummary("Debt Paid Down", "-${paid}m", isPositive = true, isNegative = false)
            }
            LedgerEvent.EventType.EMERGENCY_LOAN_TAKEN -> {
                val debtAdd = event.metaJson.getIntOrNull("debtMinutes") ?: 10
                EventDisplaySummary("Emergency Loan", "+${debtAdd}m debt", isPositive = false, isNegative = true)
            }
            LedgerEvent.EventType.BAD_DAY_RECOVERY_TOGGLED,
            LedgerEvent.EventType.REST_DAY_TOGGLED -> EventDisplaySummary("Bad Day / Recovery Toggled", null, isPositive = false, isNegative = false)
            LedgerEvent.EventType.DAILY_HP_EVALUATION -> {
                val missed = event.metaJson.getBooleanOrNull("missedCore") ?: false
                EventDisplaySummary("Daily HP Check", if (missed) "Missed core" else "Passed", isPositive = !missed, isNegative = missed)
            }
            LedgerEvent.EventType.STREAK_FREEZE_CONSUMED -> EventDisplaySummary("Streak Freeze Used", "-1 shield", isPositive = false, isNegative = false)
            LedgerEvent.EventType.COIN_BOOST_EXPIRED -> EventDisplaySummary("Coin Boost Expired", null, isPositive = false, isNegative = false)
            LedgerEvent.EventType.DEVELOPER_SANDBOX -> {
                val label = when (event.metaJson.getStringOrNull("sandbox")) {
                    "add_100g" -> "Sandbox: +100g"
                    "add_500g" -> "Sandbox: +500g"
                    "set_gold_zero" -> "Sandbox: Gold → 0"
                    "set_hp_50" -> "Sandbox: HP → 50"
                    "set_streak_7" -> "Sandbox: Streak → 7d"
                    "reset_frog" -> "Sandbox: Reset Frog"
                    "expire_passes" -> "Sandbox: Expire Passes"
                    else -> "Sandbox Adjustment"
                }
                val d = goldStr ?: if (event.xpDelta != 0) "${event.xpDelta} XP" else if (event.hpDelta != 0) "${event.hpDelta} HP" else null
                EventDisplaySummary(label, d, isPositive = event.goldDelta > 0 || event.xpDelta > 0, isNegative = event.goldDelta < 0 || event.hpDelta < 0)
            }
            LedgerEvent.EventType.SYNC_IMPORT -> EventDisplaySummary("Ledger Sync Import", null, isPositive = true, isNegative = false)
            LedgerEvent.EventType.SYNC_EXPORT -> EventDisplaySummary("Ledger Sync Export", null, isPositive = false, isNegative = false)
        }
    }

    /**
     * Every non-zero reward delta of an earn event, derived from the meta the writer
     * computed at event-creation time (so folding never re-rolls or drifts):
     * `+25m`, `+31g`, `+50 XP`, `-10m debt`, stake wins/losses included.
     */
    private fun rewardPills(event: LedgerEvent, baseMinutes: Int, includeMinutes: Boolean): List<DeltaPill> {
        val pills = mutableListOf<DeltaPill>()
        if (includeMinutes && baseMinutes > 0) pills += DeltaPill("+${baseMinutes}m", isPositive = true)
        val goldEarned = event.metaJson.getIntOrNull("goldEarned") ?: event.goldDelta
        if (goldEarned > 0) pills += DeltaPill("+${goldEarned}g", isPositive = true)
        val xpEarned = event.metaJson.getIntOrNull("xpEarned") ?: event.xpDelta
        if (xpEarned > 0) pills += DeltaPill("+${xpEarned} XP", isPositive = true)
        val debtPaid = event.metaJson.getIntOrNull("debtPaidMinutes") ?: 0
        if (debtPaid > 0) pills += DeltaPill("-${debtPaid}m debt", isPositive = true)
        val stakeGold = event.metaJson.getIntOrNull("stakeGold") ?: 0
        if (stakeGold > 0) {
            if (event.metaJson.getBooleanOrNull("stakeWon") == true) {
                pills += DeltaPill("+${stakeGold}g stake", isPositive = true)
            } else {
                pills += DeltaPill("-${stakeGold}g stake", isPositive = false)
            }
        }
        return pills
    }

    /**
     * Pure focus-stake settlement: when the live focus session stops, the placed stake is
     * WON (escrow returned + 50% bonus on settle) only if the session reached its planned
     * end; an early stop forfeits the escrow.
     */
    fun resolveFocusStakeOnStop(stakeEndsAtMs: Long, nowMs: Long): Boolean = nowMs >= stakeEndsAtMs

    /**
     * Pure fold function — deterministic, zero Android deps.
     * Unknown future event types or higher schemaVersion events are skipped safely
     * and counted in `skippedFutureEventsCount` without throwing or mutating balances.
     */
    fun fold(
        folder: LedgerFolder,
        event: LedgerEvent,
        nowMs: Long = event.timestampMs,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): LedgerFolder {
        if (event.schemaVersion > LedgerEvent.CURRENT_SCHEMA_VERSION) {
            return folder.copy(skippedFutureEventsCount = folder.skippedFutureEventsCount + 1)
        }
        val eventType = event.knownType
            ?: return folder.copy(skippedFutureEventsCount = folder.skippedFutureEventsCount + 1)

        val cfg = folder.economyConfig
        val resetFolder = applyDailyPassResetIfNeeded(folder, nowMs, zoneId)
        val dayKey = logicalDayKey(nowMs, cfg.effectiveDayResetHour, zoneId)

        return when (eventType) {
            LedgerEvent.EventType.FOCUS_SESSION_COMPLETED -> {
                val baseMinutes = event.metaJson.getIntOrNull("minutes") ?: 0
                val isBoss = event.metaJson.getBooleanOrNull("isBoss") ?: false
                val isGolden = event.metaJson.getBooleanOrNull("isGoldenBounty") ?: false
                val stakeWon = event.metaJson.getBooleanOrNull("stakeWon") ?: false
                val stakeGold = event.metaJson.getIntOrNull("stakeGold") ?: 0

                val reward = computeFocusReward(
                    folder = resetFolder,
                    baseMinutes = baseMinutes,
                    isDailyBoss = isBoss,
                    isGoldenBounty = isGolden,
                    nowMs = nowMs,
                    zoneId = zoneId
                )

                var newGold = resetFolder.gold + reward.goldEarned
                var newEscrow = resetFolder.focusStakeEscrow
                if (stakeWon && stakeGold > 0) {
                    val bonus = (stakeGold * cfg.focusStakeBonusRatio).roundToInt()
                    newGold += stakeGold + bonus
                    newEscrow = (newEscrow - stakeGold).coerceAtLeast(0)
                } else if (stakeGold > 0) {
                    newEscrow = (newEscrow - stakeGold).coerceAtLeast(0)
                }

                val debtPaid = event.metaJson.getIntOrNull("debtPaidMinutes") ?: 0
                val newDebt = (resetFolder.debtMinutes - debtPaid).coerceAtLeast(0)

                resetFolder.copy(
                    gold = newGold,
                    totalXp = reward.newTotalXp,
                    level = reward.newLevel,
                    hp = reward.newHp,
                    streakDays = reward.newStreakDays,
                    lastCompletedDateIso = dayKey,
                    recoveryPenaltyActive = false,
                    debtMinutes = newDebt,
                    focusStakeEscrow = newEscrow
                )
            }

            LedgerEvent.EventType.FOCUS_STAKE_PLACED -> {
                val requested = event.metaJson.getIntOrNull("stakeGold") ?: return resetFolder
                val allowedTier = cfg.focusStakeTiers.filter { it <= requested }.maxOrNull() ?: return resetFolder
                if (resetFolder.gold < allowedTier) return resetFolder
                resetFolder.copy(
                    gold = resetFolder.gold - allowedTier,
                    focusStakeEscrow = resetFolder.focusStakeEscrow + allowedTier
                )
            }

            LedgerEvent.EventType.FOCUS_STAKE_WON -> {
                val rawStake = event.metaJson.getIntOrNull("stakeGold") ?: resetFolder.focusStakeEscrow
                val stakeGold = rawStake.coerceAtMost(resetFolder.focusStakeEscrow)
                if (stakeGold <= 0) return resetFolder
                val bonus = (stakeGold * cfg.focusStakeBonusRatio).roundToInt()
                resetFolder.copy(
                    gold = resetFolder.gold + stakeGold + bonus,
                    focusStakeEscrow = (resetFolder.focusStakeEscrow - stakeGold).coerceAtLeast(0)
                )
            }

            LedgerEvent.EventType.FOCUS_STAKE_FORFEITED -> {
                val rawStake = event.metaJson.getIntOrNull("stakeGold") ?: resetFolder.focusStakeEscrow
                val stakeGold = rawStake.coerceAtMost(resetFolder.focusStakeEscrow)
                resetFolder.copy(
                    focusStakeEscrow = (resetFolder.focusStakeEscrow - stakeGold).coerceAtLeast(0)
                )
            }

            LedgerEvent.EventType.EAT_THE_FROG_COMPLETED -> {
                val baseMinutes = event.metaJson.getIntOrNull("minutes") ?: 0
                val isBoss = event.metaJson.getBooleanOrNull("isBoss") ?: true
                val isGolden = event.metaJson.getBooleanOrNull("isGoldenBounty") ?: false
                val reward = computeFocusReward(
                    folder = resetFolder,
                    baseMinutes = baseMinutes,
                    isDailyBoss = isBoss,
                    isGoldenBounty = isGolden,
                    nowMs = nowMs,
                    zoneId = zoneId
                )
                resetFolder.copy(
                    gold = resetFolder.gold + reward.goldEarned,
                    totalXp = reward.newTotalXp,
                    level = reward.newLevel,
                    hp = reward.newHp,
                    streakDays = reward.newStreakDays,
                    lastCompletedDateIso = dayKey,
                    recoveryPenaltyActive = false,
                    lastDailyBossDate = event.metaJson.getStringOrNull("date") ?: dayKey
                )
            }

            LedgerEvent.EventType.EAT_THE_FROG_SWAP -> {
                val fee = event.metaJson.getIntOrNull("feeGold") ?: cfg.eatTheFrogSwapGold
                if (resetFolder.gold < fee) return resetFolder
                val nextSwapCount = if (resetFolder.lastSwapDate == dayKey) resetFolder.dailyBossSwapCount + 1 else 1
                resetFolder.copy(
                    gold = resetFolder.gold - fee,
                    dailyBossSwapCount = nextSwapCount,
                    lastSwapDate = dayKey
                )
            }

            LedgerEvent.EventType.MYSTERY_LOOT_CLAIMED -> {
                val lootName = event.metaJson.getStringOrNull("lootType")
                val loot = MysteryLootType.entries.firstOrNull { it.name == lootName } ?: return resetFolder
                when (loot) {
                    MysteryLootType.BONUS_MINUTES_15 -> {
                        val bonusGold = cfg.mysteryLootBonusMinutes
                        val bonusXp = cfg.mysteryLootBonusMinutes * 2
                        val nextXp = resetFolder.totalXp + bonusXp
                        resetFolder.copy(
                            gold = resetFolder.gold + bonusGold,
                            totalXp = nextXp,
                            level = levelForXp(nextXp, cfg.xpPerLevel)
                        )
                    }
                    MysteryLootType.XP_BOOST_2X -> {
                        val extraXp = event.xpDelta.coerceAtLeast(30)
                        val nextXp = resetFolder.totalXp + extraXp
                        resetFolder.copy(
                            totalXp = nextXp,
                            level = levelForXp(nextXp, cfg.xpPerLevel)
                        )
                    }
                    MysteryLootType.FREE_STREAK_FREEZE -> {
                        resetFolder.copy(
                            ownedPasses = resetFolder.ownedPasses + OwnedPass(
                                type = OwnedPass.PassType.STREAK_FREEZE,
                                purchasedAtMs = nowMs
                            )
                        )
                    }
                    MysteryLootType.GOLD_50 -> resetFolder.copy(gold = resetFolder.gold + cfg.mysteryLootBonusGold)
                }
            }

            LedgerEvent.EventType.SHOP_PURCHASE_DAY_PASS -> {
                val price = event.metaJson.getIntOrNull("price")
                    ?: computePassPrice(resetFolder, OwnedPass.PassType.DAY_PASS)
                val byType = resetFolder.passesUsedTodayByType.toMutableMap()
                byType[OwnedPass.PassType.DAY_PASS.name] = (byType[OwnedPass.PassType.DAY_PASS.name] ?: 0) + 1
                val passId = event.metaJson.getStringOrNull("passId") ?: event.id
                resetFolder.copy(
                    gold = (resetFolder.gold - price).coerceAtLeast(0),
                    ownedPasses = resetFolder.ownedPasses + OwnedPass(
                        id = passId,
                        type = OwnedPass.PassType.DAY_PASS,
                        purchasedAtMs = nowMs
                    ),
                    passesUsedToday = resetFolder.passesUsedToday + 1,
                    passesUsedTodayByType = byType
                )
            }

            LedgerEvent.EventType.SHOP_PURCHASE_LEISURE_PASS -> {
                val price = event.metaJson.getIntOrNull("price")
                    ?: computePassPrice(resetFolder, OwnedPass.PassType.LEISURE_PASS_1H)
                val byType = resetFolder.passesUsedTodayByType.toMutableMap()
                byType[OwnedPass.PassType.LEISURE_PASS_1H.name] = (byType[OwnedPass.PassType.LEISURE_PASS_1H.name] ?: 0) + 1
                val passId = event.metaJson.getStringOrNull("passId") ?: event.id
                resetFolder.copy(
                    gold = (resetFolder.gold - price).coerceAtLeast(0),
                    ownedPasses = resetFolder.ownedPasses + OwnedPass(
                        id = passId,
                        type = OwnedPass.PassType.LEISURE_PASS_1H,
                        purchasedAtMs = nowMs
                    ),
                    passesUsedToday = resetFolder.passesUsedToday + 1,
                    passesUsedTodayByType = byType
                )
            }

            LedgerEvent.EventType.SHOP_PURCHASE_STREAK_FREEZE -> {
                val price = event.metaJson.getIntOrNull("price") ?: cfg.streakFreezeGold
                resetFolder.copy(
                    gold = (resetFolder.gold - price).coerceAtLeast(0),
                    ownedPasses = resetFolder.ownedPasses + OwnedPass(
                        id = event.id,
                        type = OwnedPass.PassType.STREAK_FREEZE,
                        purchasedAtMs = nowMs
                    )
                )
            }

            LedgerEvent.EventType.SHOP_PURCHASE_HP_POTION -> {
                val price = event.metaJson.getIntOrNull("price") ?: cfg.hpPotionGold
                val newHp = (resetFolder.hp + cfg.recoveryHpRestore).coerceAtMost(cfg.maxHp)
                resetFolder.copy(
                    gold = (resetFolder.gold - price).coerceAtLeast(0),
                    hp = newHp,
                    recoveryPenaltyActive = if (newHp > 0) false else resetFolder.recoveryPenaltyActive
                )
            }

            LedgerEvent.EventType.SHOP_PURCHASE_COIN_BOOST -> {
                if (!canActivateCoinBoost(resetFolder, nowMs)) return resetFolder
                val mult = event.metaJson.getDoubleOrNull("multiplier") ?: 1.5
                val dur = event.metaJson.getIntOrNull("durationMinutes") ?: cfg.coinBoostDurationMinutes
                val appliesToXp = event.metaJson.getBooleanOrNull("appliesToXp") ?: cfg.coinBoostAppliesToXp
                val defaultPrice = if (mult >= 2.0) cfg.coinBoost20x2hGold else cfg.coinBoost15x2hGold
                val price = event.metaJson.getIntOrNull("price") ?: defaultPrice
                if (resetFolder.gold < price) return resetFolder
                val expiresAtMs = event.metaJson.getLongOrNull("expiresAtMs") ?: (nowMs + dur * 60_000L)
                resetFolder.copy(
                    gold = resetFolder.gold - price,
                    activeCoinBoost = CoinBoost(
                        id = event.id,
                        multiplier = mult,
                        durationMinutes = dur,
                        expiresAtMs = expiresAtMs,
                        appliesToXp = appliesToXp
                    )
                )
            }

            LedgerEvent.EventType.PASS_ACTIVATED -> {
                val passType = extractPassType(event.metaJson) ?: return resetFolder
                val passId = event.metaJson.getStringOrNull("passId")
                val targetGroupIds = extractTargetGroupIds(event.metaJson)
                val typedTargets = extractPassTargets(event.metaJson)
                val stoppedFocus = event.metaJson.getBooleanOrNull("stoppedFocus") ?: false
                val activatedAtMs = event.metaJson.getLongOrNull("activatedAtMs") ?: nowMs
                val defaultExpiry = when (passType) {
                    OwnedPass.PassType.DAY_PASS -> nextDayResetEpochMs(nowMs, cfg.effectiveDayResetHour, zoneId)
                    OwnedPass.PassType.LEISURE_PASS_1H -> nowMs + 60 * 60_000L
                    else -> nowMs
                }
                val expiresAtMs = extractExpiresAtMs(event.metaJson) ?: defaultExpiry
                var activated = false
                val updatedPasses = resetFolder.ownedPasses.map { pass ->
                    val matches = if (passId != null) {
                        pass.id == passId && pass.expiresAtMs == null
                    } else {
                        !activated && pass.type == passType && pass.expiresAtMs == null
                    }
                    if (matches) {
                        activated = true
                        pass.copy(
                            activatedAtMs = activatedAtMs,
                            expiresAtMs = expiresAtMs,
                            targetGroupIds = targetGroupIds,
                            stoppedFocus = stoppedFocus,
                            pausedTargets = typedTargets
                        )
                    } else {
                        pass
                    }
                }
                resetFolder.copy(ownedPasses = updatedPasses)
            }

            LedgerEvent.EventType.PASS_EXPIRED -> {
                val passType = extractPassType(event.metaJson) ?: return resetFolder
                val passId = event.metaJson.getStringOrNull("passId")
                val expiry = extractExpiresAtMs(event.metaJson) ?: nowMs
                val updatedPasses = resetFolder.ownedPasses.map { pass ->
                    val matches = if (passId != null) pass.id == passId else pass.type == passType && pass.expiresAtMs != null && pass.reconciledAtMs == null
                    if (matches) pass.copy(expiresAtMs = minOf(pass.expiresAtMs ?: expiry, expiry), reconciledAtMs = nowMs) else pass
                }
                resetFolder.copy(ownedPasses = updatedPasses)
            }

            LedgerEvent.EventType.COIN_BOOST_EXPIRED -> resetFolder.copy(activeCoinBoost = null)

            LedgerEvent.EventType.DEBT_PAID_DOWN -> {
                val paid = event.metaJson.getIntOrNull("minutes") ?: event.debtMinutesDelta.let { if (it < 0) -it else 0 }
                if (paid <= 0) return resetFolder
                resetFolder.copy(debtMinutes = (resetFolder.debtMinutes - paid).coerceAtLeast(0))
            }

            LedgerEvent.EventType.EMERGENCY_LOAN_TAKEN -> {
                val debtAdd = event.metaJson.getIntOrNull("debtMinutes") ?: cfg.emergencyLoanDebtMinutes
                resetFolder.copy(debtMinutes = resetFolder.debtMinutes + debtAdd)
            }

            LedgerEvent.EventType.DAILY_HP_EVALUATION -> {
                val missed = event.metaJson.getBooleanOrNull("missedCore") ?: false
                val (newHp, penaltyActive, consumedFreeze) = evaluateDailyHp(resetFolder, missed)
                val nextPasses = if (consumedFreeze) {
                    var removed = false
                    resetFolder.ownedPasses.filter { pass ->
                        if (!removed && pass.type == OwnedPass.PassType.STREAK_FREEZE && pass.expiresAtMs == null) {
                            removed = true
                            false
                        } else {
                            true
                        }
                    }
                } else {
                    resetFolder.ownedPasses
                }
                resetFolder.copy(
                    hp = newHp,
                    recoveryPenaltyActive = penaltyActive,
                    ownedPasses = nextPasses
                )
            }

            LedgerEvent.EventType.STREAK_FREEZE_CONSUMED -> {
                var removed = false
                val nextPasses = resetFolder.ownedPasses.filter { pass ->
                    if (!removed && pass.type == OwnedPass.PassType.STREAK_FREEZE && pass.expiresAtMs == null) {
                        removed = true
                        false
                    } else {
                        true
                    }
                }
                resetFolder.copy(ownedPasses = nextPasses)
            }

            LedgerEvent.EventType.REST_DAY_TOGGLED,
            LedgerEvent.EventType.BAD_DAY_RECOVERY_TOGGLED -> {
                resetFolder.copy(badDayRecoveryActive = !resetFolder.badDayRecoveryActive)
            }

            LedgerEvent.EventType.DEVELOPER_SANDBOX -> {
                val sandbox = event.metaJson.getStringOrNull("sandbox")
                when (sandbox) {
                    "set_gold_zero" -> resetFolder.copy(gold = 0)
                    "set_hp_50" -> resetFolder.copy(hp = 50.coerceAtMost(cfg.maxHp), recoveryPenaltyActive = false)
                    "set_streak_7" -> resetFolder.copy(streakDays = 7, lastCompletedDateIso = dayKey)
                    "reset_frog" -> resetFolder.copy(dailyBossSwapCount = 0, lastSwapDate = "", lastDailyBossDate = "")
                    "expire_passes" -> resetFolder.copy(
                        ownedPasses = resetFolder.ownedPasses.map { pass ->
                            if (pass.expiresAtMs != null && pass.reconciledAtMs == null) pass.copy(expiresAtMs = nowMs - 1_000L) else pass
                        }
                    )
                    else -> {
                        val nextXp = (resetFolder.totalXp + event.xpDelta).coerceAtLeast(0)
                        resetFolder.copy(
                            gold = (resetFolder.gold + event.goldDelta).coerceAtLeast(0),
                            totalXp = nextXp,
                            level = levelForXp(nextXp, cfg.xpPerLevel),
                            hp = (resetFolder.hp + event.hpDelta).coerceIn(0, cfg.maxHp),
                            debtMinutes = (resetFolder.debtMinutes + event.debtMinutesDelta).coerceAtLeast(0)
                        )
                    }
                }
            }

            LedgerEvent.EventType.SYNC_IMPORT,
            LedgerEvent.EventType.SYNC_EXPORT -> resetFolder
        }
    }

    fun shouldResetPassesToday(
        folder: LedgerFolder,
        nowMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val todayKey = logicalDayKey(nowMs, folder.effectiveDayResetHour, zoneId)
        return folder.lastPassResetDay.isNotEmpty() && folder.lastPassResetDay != todayKey
    }

    fun applyDailyPassResetIfNeeded(
        folder: LedgerFolder,
        nowMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): LedgerFolder {
        val todayKey = logicalDayKey(nowMs, folder.effectiveDayResetHour, zoneId)
        return when {
            folder.lastPassResetDay.isEmpty() -> folder.copy(lastPassResetDay = todayKey)
            folder.lastPassResetDay != todayKey -> folder.copy(
                passesUsedToday = 0,
                passesUsedTodayByType = emptyMap(),
                lastPassResetDay = todayKey,
                dailyBossSwapCount = if (folder.lastSwapDate != todayKey) 0 else folder.dailyBossSwapCount
            )
            else -> folder
        }
    }

    fun foldIdempotent(
        folder: LedgerFolder,
        event: LedgerEvent,
        seenIds: MutableSet<String>,
        nowMs: Long = event.timestampMs,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): LedgerFolder {
        if (!seenIds.add(event.id)) return folder
        return fold(folder, event, nowMs, zoneId)
    }

    private fun String.parseJsonObject(): JsonObject? =
        try {
            json.parseToJsonElement(this).jsonObject
        } catch (_: Exception) {
            null
        }

    private fun String.getPrimitive(key: String): JsonPrimitive? =
        parseJsonObject()?.get(key) as? JsonPrimitive

    private fun String.getIntOrNull(key: String): Int? = getPrimitive(key)?.intOrNull
    private fun String.getLongOrNull(key: String): Long? = getPrimitive(key)?.longOrNull
    private fun String.getDoubleOrNull(key: String): Double? = getPrimitive(key)?.doubleOrNull
    private fun String.getBooleanOrNull(key: String): Boolean? = getPrimitive(key)?.booleanOrNull
    private fun String.getStringOrNull(key: String): String? =
        getPrimitive(key)?.let { if (it.isString) it.content else it.toString() }

    fun newEventId(): String = UUID.randomUUID().toString()
}

fun computeEscalatedPrice(
    basePrice: Int,
    passesUsedToday: Int,
    curve: List<Double>,
    escalationEnabled: Boolean = true
): Int = RpgEngine.computeEscalatedPrice(basePrice, passesUsedToday, curve, escalationEnabled)

fun logicalDayKey(
    timestampMs: Long,
    resetHour: Int = EconomyConfig.DEFAULT_DAY_RESET_HOUR
): String = RpgEngine.logicalDayKey(timestampMs, resetHour)

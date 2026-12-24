package com.habitat.companion.core.ledger

import com.habitat.companion.ledger.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

class LedgerModelsTest {

    private val utc: ZoneId = ZoneId.of("UTC")

    private fun epochUtc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(utc).toInstant().toEpochMilli()

    @Test
    fun `day reset defaults to 04_00 matching V1`() {
        val cfg = EconomyConfig()
        assertEquals(4, cfg.dayResetHour)
        assertEquals("2026-12-18", RpgEngine.logicalDayKey(epochUtc(2026, 12, 19, 3, 59), cfg.dayResetHour, utc))
        assertEquals("2026-12-19", RpgEngine.logicalDayKey(epochUtc(2026, 12, 19, 4, 0), cfg.dayResetHour, utc))
    }

    @Test
    fun `streak multipliers match V1 tiers`() {
        assertEquals(1.0, RpgEngine.streakMultiplier(0), 0.001)
        assertEquals(1.25, RpgEngine.streakMultiplier(3), 0.001)
        assertEquals(1.5, RpgEngine.streakMultiplier(7), 0.001)
    }

    @Test
    fun `focus reward computes gold xp level and streak`() {
        val now = epochUtc(2026, 12, 19, 10, 0)
        val folder = LedgerFolder(gold = 100, totalXp = 220, level = 1, hp = 100, streakDays = 6, lastCompletedDateIso = "2026-12-18")
        val result = RpgEngine.computeFocusReward(folder, baseMinutes = 20, nowMs = now, zoneId = utc)
        assertEquals(7, result.newStreakDays)
        assertEquals(30, result.goldEarned)
        assertEquals(60, result.xpEarned)
        assertEquals(2, result.newLevel)
    }

    @Test
    fun `golden bounty doubles gold and xp`() {
        val now = epochUtc(2026, 12, 19, 10, 0)
        val result = RpgEngine.computeFocusReward(LedgerFolder(), baseMinutes = 25, isGoldenBounty = true, nowMs = now, zoneId = utc)
        assertEquals(50, result.goldEarned)
        assertEquals(100, result.xpEarned)
    }

    @Test
    fun `eat the frog boss plus 50 percent and configurable swap fee`() {
        val now = epochUtc(2026, 12, 19, 10, 0)
        val folder = LedgerFolder(gold = 100)
        val reward = RpgEngine.computeFocusReward(folder, baseMinutes = 20, isDailyBoss = true, nowMs = now, zoneId = utc)
        assertEquals(30, reward.goldEarned)

        val swapped = RpgEngine.fold(folder, LedgerEvent(type = LedgerEvent.EventType.EAT_THE_FROG_SWAP, timestampMs = now), nowMs = now, zoneId = utc)
        assertEquals(85, swapped.gold)
        assertEquals(1, swapped.dailyBossSwapCount)
    }

    @Test
    fun `coin boost ROI defaults 2h pricing gold-only vs gold-plus-xp and cap 1 no stack`() {
        val cfg = EconomyConfig()
        assertEquals(25, cfg.coinBoost15x2hGold)
        assertEquals(55, cfg.coinBoost20x2hGold)
        assertEquals(120, cfg.coinBoostDurationMinutes)

        val now = epochUtc(2026, 12, 19, 10, 0)
        val folder = LedgerFolder(gold = 200, economyConfig = cfg)
        val buy = LedgerEvent(
            type = LedgerEvent.EventType.SHOP_PURCHASE_COIN_BOOST,
            timestampMs = now,
            metaJson = """{"multiplier":2.0,"durationMinutes":120}"""
        )
        val withBoost = RpgEngine.fold(folder, buy, nowMs = now, zoneId = utc)
        assertEquals(145, withBoost.gold)
        assertFalse(RpgEngine.canActivateCoinBoost(withBoost, now))
        // No-op suppression prevents stacking
        assertFalse(RpgEngine.shouldPersistEvent(withBoost, buy.copy(id = "stack-attempt")))

        // Gold-only doubles gold, leaves XP at 1x
        val goldOnly = RpgEngine.computeFocusReward(withBoost, baseMinutes = 20, nowMs = now + 1_000L, zoneId = utc)
        assertEquals(40, goldOnly.goldEarned)
        assertEquals(40, goldOnly.xpEarned)

        // Gold+XP doubles both
        val both = withBoost.copy(activeCoinBoost = withBoost.activeCoinBoost?.copy(appliesToXp = true))
        val bothReward = RpgEngine.computeFocusReward(both, baseMinutes = 20, nowMs = now + 1_000L, zoneId = utc)
        assertEquals(40, bothReward.goldEarned)
        assertEquals(80, bothReward.xpEarned)
    }

    @Test
    fun `mystery loot 20 percent roll works with seeded random`() {
        val rng = Random(42)
        var hits = 0
        repeat(1000) { if (RpgEngine.rollMysteryLoot(rng, 0.20) != null) hits++ }
        assertTrue("Expected ~200 hits, got $hits", hits in 150..250)
        assertNull(RpgEngine.rollMysteryLoot(Random(1), chance = 0.0))
        assertNotNull(RpgEngine.rollMysteryLoot(Random(1), chance = 1.0))
    }

    @Test
    fun `zero minute debt paydown is suppressed at repository boundary`() {
        val clean = LedgerFolder(debtMinutes = 0)
        val noop = LedgerEvent(type = LedgerEvent.EventType.DEBT_PAID_DOWN, metaJson = """{"minutes":0}""")
        assertFalse(RpgEngine.shouldPersistEvent(clean, noop))

        val indebted = LedgerFolder(debtMinutes = 10)
        val valid = LedgerEvent(type = LedgerEvent.EventType.DEBT_PAID_DOWN, metaJson = """{"minutes":5}""")
        assertTrue(RpgEngine.shouldPersistEvent(indebted, valid))
    }

    @Test
    fun `forward compatibility skips unknown future event types and higher schemaVersion`() {
        val start = LedgerFolder(gold = 100)
        val unknownFuture = LedgerEvent(
            id = "future-1",
            deviceId = "pad-10",
            timestampMs = 1_000L,
            schemaVersion = 1,
            origin = LedgerEvent.ORIGIN_USER,
            typeName = "ANKI_SUPER_BOUNTY_V9",
            goldDelta = 999,
            metaJson = """{"deck":"Cardiology"}"""
        )
        val higherSchema = LedgerEvent(
            id = "future-2",
            deviceId = "pad-10",
            timestampMs = 2_000L,
            schemaVersion = 99,
            origin = LedgerEvent.ORIGIN_USER,
            typeName = LedgerEvent.EventType.DEVELOPER_SANDBOX.name,
            goldDelta = 500
        )

        val afterUnknown = RpgEngine.fold(start, unknownFuture)
        assertEquals(100, afterUnknown.gold)
        assertEquals(1, afterUnknown.skippedFutureEventsCount)
        assertTrue(RpgEngine.formatEventSummary(unknownFuture).isUnknownFuture)

        val afterSchema = RpgEngine.fold(afterUnknown, higherSchema)
        assertEquals(100, afterSchema.gold)
        assertEquals(2, afterSchema.skippedFutureEventsCount)
        assertTrue(RpgEngine.shouldPersistEvent(start, unknownFuture))
        assertTrue(RpgEngine.shouldPersistEvent(start, higherSchema))
    }

    @Test
    fun `per pass type vs shared pool escalation`() {
        val now = epochUtc(2026, 12, 19, 10, 0)
        val buyLeisure = LedgerEvent(type = LedgerEvent.EventType.SHOP_PURCHASE_LEISURE_PASS, timestampMs = now, metaJson = """{"price":40}""")

        // PER_PASS_TYPE default: buying 1-Hour Pass must NOT jump Day Pass from 150g to 225g
        val perType = RpgEngine.fold(LedgerFolder(gold = 500, economyConfig = EconomyConfig(passEscalationScope = PassEscalationScope.PER_PASS_TYPE)), buyLeisure, nowMs = now, zoneId = utc)
        assertEquals(150, RpgEngine.computePassPrice(perType, OwnedPass.PassType.DAY_PASS))
        assertEquals(60, RpgEngine.computePassPrice(perType, OwnedPass.PassType.LEISURE_PASS_1H))

        // SHARED_POOL: buying 1-Hour Pass DOES escalate Day Pass
        val shared = RpgEngine.fold(LedgerFolder(gold = 500, economyConfig = EconomyConfig(passEscalationScope = PassEscalationScope.SHARED_POOL)), buyLeisure, nowMs = now, zoneId = utc)
        assertEquals(225, RpgEngine.computePassPrice(shared, OwnedPass.PassType.DAY_PASS))
    }

    @Test
    fun `capped focus stakes enforce tiers and plus 50 percent bonus`() {
        val now = epochUtc(2026, 12, 19, 10, 0)
        val start = LedgerFolder(gold = 200)
        // Requesting 999g clamps down to highest allowed tier (50g)
        val placed = RpgEngine.fold(start, LedgerEvent(type = LedgerEvent.EventType.FOCUS_STAKE_PLACED, timestampMs = now, metaJson = """{"stakeGold":999}"""), nowMs = now, zoneId = utc)
        assertEquals(150, placed.gold)
        assertEquals(50, placed.focusStakeEscrow)

        // Winning returns escrow (50g) + 50% bonus (25g) = +75g (net +25g profit)
        val won = RpgEngine.fold(placed, LedgerEvent(type = LedgerEvent.EventType.FOCUS_STAKE_WON, timestampMs = now, metaJson = """{"stakeGold":50}"""), nowMs = now, zoneId = utc)
        assertEquals(225, won.gold)
        assertEquals(0, won.focusStakeEscrow)
    }

    @Test
    fun `streak freeze x2 groups cleanly in derived ui state and matches boost label`() {
        val now = epochUtc(2026, 12, 19, 10, 0)
        val folder = LedgerFolder(
            gold = 100,
            hp = 100,
            ownedPasses = listOf(
                OwnedPass(id = "f1", type = OwnedPass.PassType.STREAK_FREEZE, purchasedAtMs = now),
                OwnedPass(id = "f2", type = OwnedPass.PassType.STREAK_FREEZE, purchasedAtMs = now + 1000)
            ),
            economyConfig = EconomyConfig(coinBoostAppliesToXp = false)
        )
        val state = deriveUiState(folder, nowMs = now)
        val freezeStack = state.groupedInventory.first { it.type == OwnedPass.PassType.STREAK_FREEZE }
        assertEquals(2, freezeStack.count)
        assertEquals(2, freezeStack.readyCount)
        assertEquals("Gold only", state.coinBoostScopeLabel)
        assertTrue(state.hpIsFull)
        assertFalse(state.hpPotionEnabled)
        assertTrue(state.hpPotionSubtext.contains("full", ignoreCase = true))
    }

    @Test
    fun `export envelope includes format version and sandbox origin isolation`() {
        val userEvent = LedgerEvent(type = LedgerEvent.EventType.SHOP_PURCHASE_STREAK_FREEZE, goldDelta = -60, metaJson = """{"price":60}""")
        val sandboxEvent = LedgerEvent(type = LedgerEvent.EventType.DEVELOPER_SANDBOX, goldDelta = 100, metaJson = """{"sandbox":"add_100g"}""")
        assertEquals(LedgerEvent.ORIGIN_USER, userEvent.origin)
        assertEquals(LedgerEvent.ORIGIN_SANDBOX, sandboxEvent.origin)
        assertTrue(sandboxEvent.isSandbox)

        val env = RpgEngine.buildExportEnvelope(listOf(userEvent, sandboxEvent), nowMs = 123456L)
        assertEquals("habitat-ledger", env.format)
        assertEquals(1, env.schemaVersion)
        assertEquals(2, env.events.size)
    }

    @Test
    fun `idempotent fold ignores duplicate event IDs`() {
        val event = LedgerEvent(id = "dup-1", type = LedgerEvent.EventType.DEVELOPER_SANDBOX, goldDelta = 100)
        val seen = mutableSetOf<String>()
        val first = RpgEngine.foldIdempotent(LedgerFolder(gold = 0), event, seen)
        val dup = RpgEngine.foldIdempotent(first, event, seen)
        assertEquals(100, dup.gold)
        assertEquals(1, seen.size)
    }

    @Test
    fun `pass activation meta stores targetGroupIds stoppedFocus activatedAtMs and expiresAtMs`() {
        val meta = RpgEngine.buildPassActivatedMetaJson(
            passType = OwnedPass.PassType.LEISURE_PASS_1H,
            targetGroupIds = listOf("grp_social", "grp_video"),
            stoppedFocus = true,
            activatedAtMs = 1_000L,
            expiresAtMs = 3_601_000L,
            passId = "p1"
        )
        val parsed = RpgEngine.extractPassActivationMeta(meta)
        assertNotNull(parsed)
        assertEquals(listOf("grp_social", "grp_video"), parsed?.targetGroupIds)
        assertTrue(parsed?.stoppedFocus == true)
        assertEquals(3_601_000L, parsed?.expiresAtMs)
    }
}

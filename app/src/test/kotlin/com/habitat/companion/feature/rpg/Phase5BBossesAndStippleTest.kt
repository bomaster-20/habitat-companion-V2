package com.habitat.companion.feature.rpg

import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.BossFamily
import com.habitat.companion.ui.state.BossId
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.PointCloudSlot
import com.habitat.companion.ui.state.SkillTreeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class Phase5BBossesAndStippleTest {

    @Test
    fun rosterHasExact52UniqueBossesWithFour13WeekActsAndFinales() {
        val entries = BossCatalog.entries
        assertEquals(52, entries.size)
        assertEquals(52, BossId.entries.size)

        // Bijection across weeks 1..52
        assertEquals((1..52).toList(), entries.map { it.weekNumber }.sorted())
        assertEquals(52, entries.map { it.id }.toSet().size)
        assertEquals(52, entries.map { it.slot.assetKey }.toSet().size)

        // Zero legacy IDs leak into the active 52-week rotation
        for (entry in entries) {
            assertFalse("Legacy ID leaked: ${entry.id}", LegacyBossArchive.isLegacyId(entry.id))
        }

        // 13 bosses per narrative Act (Q1..Q4)
        for (fam in BossFamily.entries) {
            assertEquals("Expected 13 bosses in ${fam.name}", 13, BossCatalog.byQuarter(fam.quarter).size)
        }

        // Quarter Finales (Weeks 13, 26, 39) & Year-End Finale (Week 52)
        val quarterFinales = entries.filter { it.isQuarterFinale }.map { it.weekNumber }.sorted()
        assertEquals(listOf(13, 26, 39), quarterFinales)
        val yearFinales = entries.filter { it.isYearFinale }.map { it.weekNumber }
        assertEquals(listOf(52), yearFinales)
    }

    @Test
    fun everyBossWeaknessBindsStrictlyToPhase5ASkillTreeBranches() {
        val validBranches = SkillTreeCatalog.BRANCH_ORDER.toSet() - "CORE"
        for (boss in BossId.entries) {
            assertTrue(
                "Boss ${boss.id} has invalid aspectWeakness '${boss.aspectWeakness}'",
                boss.aspectWeakness in validBranches,
            )
            // Verify RiteCatalog derives weakness cleanly without crashing
            val rite = RiteCatalog.weaknessForBoss(boss)
            assertNotNull(rite)
        }
    }

    @Test
    fun legacyBossArchiveMapsAll30RetiredIdsAndSupportsTrenchUnlock() {
        assertEquals(30, LegacyBossArchive.RETIRED_BOSS_COUNT)
        val legacySample = "hollow_knight"
        assertTrue(LegacyBossArchive.isLegacyId(legacySample))
        assertNull(BossCatalog.findById(legacySample))
        assertNotEquals(legacySample, LegacyBossArchive.resolveDisplayTitle(legacySample))

        val trenchIds = setOf("abyssal_leviathan")
        assertTrue(RiteCatalog.isUnlocked(RiteId.RITE_OF_THE_TRENCH, level = 1, defeatedBossIds = trenchIds))
        assertTrue(RiteCatalog.isUnlocked(RiteId.RITE_OF_THE_TRENCH, level = 1, defeatedBossIds = setOf(BossId.W13_TRENCH_LEVIATHAN.id)))
        assertFalse(RiteCatalog.isUnlocked(RiteId.RITE_OF_THE_TRENCH, level = 1, defeatedBossIds = setOf(BossId.W14_PLUMB_BOB.id)))

        val mixed = setOf(BossId.W01_TIDE_BELL.id, "event_horizon", "iron_golem")
        assertEquals(listOf("event_horizon", "iron_golem"), LegacyBossArchive.filterLegacyDefeats(mixed).map { it.legacyId })
    }

    @Test
    fun engravingMaskEngineIsDeterministicAndProducesUniquePlatesForAll52Bosses() {
        val signatures = mutableSetOf<Long>()
        for (boss in BossId.entries) {
            val spec = EngravingRegistry.specForBoss(boss)
            val maskA = EngravingMaskEngine.renderTonalMask(spec, width = 96, height = 96)
            val maskB = EngravingMaskEngine.renderTonalMask(spec, width = 96, height = 96)
            assertEquals("Tonal mask non-deterministic for ${boss.id}", maskA.signatureHash(), maskB.signatureHash())
            signatures.add(maskA.signatureHash())
        }
        assertEquals("Expected 52 unique tonal mask signatures across curated roster", 52, signatures.size)

        // Spot-check Stage B stipple determinism & immutability
        val spec52 = EngravingRegistry.specForBoss(BossId.W52_YEAR_SOVEREIGN)
        val stippleA = EngravingMaskEngine.rasterizeStipple(spec52, targetDots = 1_200, maskSize = 96)
        val stippleB = EngravingMaskEngine.rasterizeStipple(spec52, targetDots = 1_200, maskSize = 96)
        assertEquals(stippleA.signatureHash(), stippleB.signatureHash())
        assertTrue(stippleA.count > 400)
        assertEquals(3, spec52.plateFrameTier)

        // Upgraded Focus artworks all rasterize cleanly through PointCloudProvider
        for (art in FocusArtworkId.entries) {
            val cloud = PointCloudProvider.getOrGenerate(PointCloudSlot(assetKey = art.id, focusArtworkId = art), targetCount = 900)
            assertTrue("Focus artwork ${art.id} produced too few points", cloud.count > 200)
        }
    }

    @Test
    fun lruQuotaTrackerEnforcesTierQuotasAndEvictsEldest() {
        val evicted = mutableListOf<String>()
        val fullTracker = LruQuotaTracker<String>(EngravingLod.FULL_SCREEN.maxEntries) { evicted.add(it) }
        assertEquals(2, EngravingLod.FULL_SCREEN.maxEntries)
        assertEquals(4, EngravingLod.HALF_SCREEN.maxEntries)
        assertEquals(16, EngravingLod.THUMB.maxEntries)

        fullTracker.recordPut("w01")
        fullTracker.recordPut("w02")
        assertTrue(fullTracker.touch("w01")) // w01 becomes MRU; w02 becomes LRU
        fullTracker.recordPut("w03")
        assertEquals(2, fullTracker.size())
        assertEquals(listOf("w02"), evicted)
        assertEquals(listOf("w01", "w03"), fullTracker.keysSnapshot())

        fullTracker.clear()
        assertEquals(0, fullTracker.size())
    }

    @Test
    fun bossShowcaseStateTransitionsAndCodexFilteringWorkCleanly() {
        assertEquals(BossShowcaseMode.HALF_SCREEN, BossShowcaseState.collapseTarget(BossShowcaseMode.FULL_SCREEN, BossShowcaseMode.HALF_SCREEN))
        assertEquals(BossShowcaseMode.WINDOW, BossShowcaseState.collapseTarget(BossShowcaseMode.FULL_SCREEN, BossShowcaseMode.WINDOW))
        assertEquals(BossShowcaseMode.WINDOW, BossShowcaseState.collapseTarget(BossShowcaseMode.HALF_SCREEN, BossShowcaseMode.WINDOW))

        assertEquals(51, BossShowcaseState.stepWeekIndex(0, -1))
        assertEquals(0, BossShowcaseState.stepWeekIndex(51, +1))
        assertEquals(51 to 1, BossShowcaseState.neighborIndices(0))
        assertEquals(1.0f, BossShowcaseState.clampZoom(0.2f), 0.001f)
        assertEquals(3.0f, BossShowcaseState.clampZoom(5.5f), 0.001f)

        val defeated = setOf(BossId.W01_TIDE_BELL.id, BossId.W13_TRENCH_LEVIATHAN.id)
        val q1Defeated = BossShowcaseState.filterCodex(filter = BossCodexFilter.DEFEATED, quarter = 1, currentWeekIndex = 4, defeatedBossIds = defeated)
        assertEquals(2, q1Defeated.size)
        val currentOnly = BossShowcaseState.filterCodex(filter = BossCodexFilter.CURRENT, quarter = null, currentWeekIndex = 4, defeatedBossIds = defeated)
        assertEquals(listOf(BossId.W05_CHAIN_CHOIR.id), currentOnly.map { it.id })
        val upcomingQ1 = BossShowcaseState.filterCodex(filter = BossCodexFilter.UPCOMING, quarter = 1, currentWeekIndex = 4, defeatedBossIds = defeated)
        assertFalse(upcomingQ1.any { it.id == BossId.W13_TRENCH_LEVIATHAN.id }) // already defeated
        assertTrue(upcomingQ1.any { it.id == BossId.W12_BRASS_DIVER.id })
    }

    @Test
    fun isoWeekRotationAndRomanNumeralsMatchArchivalBounds() {
        val jan5 = ZonedDateTime.of(2026, 1, 5, 12, 0, 0, 0, ZoneId.of("Africa/Cairo")).toInstant().toEpochMilli()
        assertEquals(1, BossCatalog.currentIsoWeekIndex("Africa/Cairo", jan5))
        val any = BossCatalog.currentIsoWeekIndex("Africa/Cairo", Instant.now().toEpochMilli())
        assertTrue(any in 0..51)

        assertEquals("I", BossCatalog.toRomanNumeral(1))
        assertEquals("XIII", BossCatalog.toRomanNumeral(13))
        assertEquals("XXVI", BossCatalog.toRomanNumeral(26))
        assertEquals("XXXIX", BossCatalog.toRomanNumeral(39))
        assertEquals("LII", BossCatalog.toRomanNumeral(52))
    }
}

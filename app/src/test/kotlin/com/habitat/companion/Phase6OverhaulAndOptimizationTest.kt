package com.habitat.companion

import com.habitat.companion.core.curbox.CurboxFsmState
import com.habitat.companion.core.curbox.CurboxSyncHealth
import com.habitat.companion.core.curbox.CurboxSyncHealthStatus
import com.habitat.companion.core.curbox.PendingCurboxAction
import com.habitat.companion.core.curbox.TestLockState
import com.habitat.companion.core.database.HabitatStyleState
import com.habitat.companion.core.database.PersistedAppearanceState
import com.habitat.companion.core.database.SyncedAppearanceMapper
import com.habitat.companion.core.sync.LocalCurboxGroupMap
import com.habitat.companion.core.sync.LocalCurboxGroupTarget
import com.habitat.companion.core.sync.LogicalLockTier
import com.habitat.companion.core.sync.SyncCategoryToggles
import com.habitat.companion.core.theme.HabitatMotionTuning
import com.habitat.companion.core.theme.MotionCalibration
import com.habitat.companion.core.theme.ThemeCatalog
import com.habitat.companion.core.theme.ThemeFilterTag
import com.habitat.companion.core.theme.ThemePolarity
import com.habitat.companion.core.theme.ThemePreset
import com.habitat.companion.feature.rpg.EngravingRegistry
import com.habitat.companion.feature.rpg.EngravingMaskEngine
import com.habitat.companion.feature.settings.LayoutOrderState
import com.habitat.companion.feature.settings.ModuleVisibilityCoordinator
import com.habitat.companion.feature.settings.SettingsSegmentTab
import com.habitat.companion.ui.state.BossCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

class Phase6OverhaulAndOptimizationTest {

    @Test
    fun motionCalibrationProducesDistinctPhysicsAndHonorsReduceMotion() {
        val calm = HabitatMotionTuning(calibration = MotionCalibration.CALM, bounceIntensity = 0.72f)
        val expressive = HabitatMotionTuning(calibration = MotionCalibration.EXPRESSIVE, bounceIntensity = 0.72f)
        val max = HabitatMotionTuning(calibration = MotionCalibration.MAXIMUM, bounceIntensity = 0.72f)
        val reduced = HabitatMotionTuning(calibration = MotionCalibration.MAXIMUM, bounceIntensity = 1.0f, reduceMotion = true)

        assertTrue("MAXIMUM should be bouncier than EXPRESSIVE", max.effectiveDamping < expressive.effectiveDamping)
        assertTrue("EXPRESSIVE should be bouncier than CALM", expressive.effectiveDamping < calm.effectiveDamping)
        assertTrue("MAXIMUM overshoot should exceed EXPRESSIVE", max.effectiveOvershoot > expressive.effectiveOvershoot)
        assertTrue("EXPRESSIVE corner morph should exceed CALM", expressive.effectiveCornerMorphDp > calm.effectiveCornerMorphDp)
        assertEquals(1.0f, reduced.effectiveOvershoot, 0.0001f)
        assertEquals(1.0f, reduced.effectivePressScaleX, 0.0001f)
        assertEquals(1.0f, reduced.effectivePressScaleY, 0.0001f)
    }

    @Test
    fun themeCatalogSearchFilterRerollLockAndSyncDefaultOn() {
        assertEquals("Phase 6 consolidated theme catalog should expose 12 curated themes", 12, ThemeCatalog.count)
        assertTrue("Appearance sync must default ON", SyncCategoryToggles().appearancePrefs)

        val amoled = ThemeCatalog.filter("", ThemeFilterTag.AMOLED)
        assertTrue(amoled.isNotEmpty())
        assertTrue(amoled.all { it.amoledInk })

        val paperHits = ThemeCatalog.filter("paper", ThemeFilterTag.ALL)
        assertTrue(paperHits.any { it.preset == ThemePreset.PAPER })

        val start = ThemeCatalog.findActive(ThemePreset.PAPER, ThemePolarity.LIGHT, amoledInk = false)
        val rerolledLight = ThemeCatalog.reroll(start.id, lockPolarity = true, currentPolarity = ThemePolarity.LIGHT, seed = 42L)
        assertNotEquals(start.id, rerolledLight.id)
        assertTrue(rerolledLight.preferredPolarity == ThemePolarity.LIGHT || rerolledLight.preferredPolarity == ThemePolarity.AUTO)

        // Synced appearance mapper round-trips Phase 6 fields cleanly
        val persisted = PersistedAppearanceState(
            bumTimeShowArt = false,
            showBossCardOnHome = true,
            motionCalibration = "MAXIMUM",
            bounceIntensity = 0.88f,
            shapeMorphAmount = 0.91f,
            colorVibrancy = 0.80f,
            cornerRoundness = 0.40f,
        )
        val synced = SyncedAppearanceMapper.toSyncedState(persisted, HabitatStyleState())
        val applied = SyncedAppearanceMapper.applyToPersisted(synced, PersistedAppearanceState())
        assertFalse(applied.bumTimeShowArt)
        assertTrue(applied.showBossCardOnHome)
        assertEquals("MAXIMUM", applied.motionCalibration)
        assertEquals(0.88f, applied.bounceIntensity, 0.001f)
        assertEquals(0.91f, applied.shapeMorphAmount, 0.001f)
    }

    @Test
    fun layoutOrderStoreGuardsSettingsAndMovesCleanly() {
        val initial = LayoutOrderState.default()
        val moved = initial.moveTab("SHOP", -1)
        assertEquals(listOf("HOME", "SHOP", "TASKS", "LEDGER", "SETTINGS"), moved.tabOrder)

        val attemptHideSettings = moved.toggleTabVisible(LayoutOrderState.PROTECTED_TAB_SETTINGS)
        assertTrue("Settings tab must NEVER be hideable", attemptHideSettings.isTabVisible(LayoutOrderState.PROTECTED_TAB_SETTINGS))

        val hideShop = moved.toggleTabVisible("SHOP")
        assertFalse(hideShop.isTabVisible("SHOP"))

        val movedMore = initial.moveMoreSection("CHALLENGES", -2)
        assertEquals(1, movedMore.moreSectionOrder.indexOf("CHALLENGES"))
    }

    @Test
    fun moduleVisibilityCoordinatorPreventsBossSplitBrain() {
        var globalBosses = false
        var homeBossCard = false
        var layout = LayoutOrderState.default().copy(
            moreSectionOrder = listOf("TIME_BANK", "PROOFS", "SKILL_TREE"),
            homeHiddenSections = setOf(ModuleVisibilityCoordinator.CHALLENGES_KEY),
        )
        val hiddenSnap = ModuleVisibilityCoordinator.computeBossVisibility(globalBosses, layout, homeBossCard)
        assertFalse(hiddenSnap.isFullyVisible)
        assertTrue(hiddenSnap.statusBadge.contains("Off globally"))

        ModuleVisibilityCoordinator.restoreBossesEverywhere(
            setGlobalEnabled = { globalBosses = it },
            updateLayout = { fn -> layout = fn(layout) },
            setHomeBossCard = { homeBossCard = it },
        )
        val restoredSnap = ModuleVisibilityCoordinator.computeBossVisibility(globalBosses, layout, homeBossCard)
        assertTrue(restoredSnap.isFullyVisible)
        assertTrue(homeBossCard)
        assertTrue(ModuleVisibilityCoordinator.CHALLENGES_KEY in layout.moreSectionOrder)
        assertFalse(ModuleVisibilityCoordinator.CHALLENGES_KEY in layout.homeHiddenSections)
    }

    @Test
    fun settingsSearchFindsCriticalPhase6Keywords() {
        for (kw in listOf("boss", "challenges", "codex", "curbox", "preview", "icon", "reroll", "sync")) {
            assertTrue("Settings search must match '$kw'", SettingsSegmentTab.search(kw).isNotEmpty())
        }
    }

    @Test
    fun curboxSyncHealthDetectsDriftSupportsOneGroupFallbackAnd10sTestRelease() {
        val oneGroupMap = LocalCurboxGroupMap().withMapping(
            LogicalLockTier.TIER_1,
            LocalCurboxGroupTarget(appBlockerGroupId = "grp_social"),
        )
        // Single-group fallback resolves both tiers cleanly
        assertEquals(listOf("grp_social"), CurboxSyncHealth.resolveEffectiveGroupIds(oneGroupMap))

        val inSync = CurboxSyncHealth.evaluate(
            fsmState = CurboxFsmState.READY,
            expectLocked = true,
            groupMap = oneGroupMap,
            liveBlockGroups = mapOf("grp_social" to true),
        )
        assertEquals(CurboxSyncHealthStatus.IN_SYNC, inSync.status)

        val drifted = CurboxSyncHealth.evaluate(
            fsmState = CurboxFsmState.READY,
            expectLocked = true,
            groupMap = oneGroupMap,
            liveBlockGroups = mapOf("grp_social" to false),
        )
        assertEquals(CurboxSyncHealthStatus.SYNC_MISMATCH, drifted.status)
        assertEquals(listOf("grp_social"), drifted.mismatchedGroupIds)

        val permNeeded = CurboxSyncHealth.evaluate(
            fsmState = CurboxFsmState.CONNECTED_UNGRANTED,
            expectLocked = true,
            groupMap = oneGroupMap,
            liveBlockGroups = emptyMap(),
        )
        assertEquals(CurboxSyncHealthStatus.PERMISSION_NEEDED, permNeeded.status)
        assertTrue(permNeeded.summary.contains("Reducers → Advanced → Curbox API → Allow other apps"))

        // Queue deduplication keeps newest state per groupId
        val q1 = CurboxSyncHealth.enqueueDeduplicated(emptyList(), PendingCurboxAction("1", "grp_social", true, 100L))
        val q2 = CurboxSyncHealth.enqueueDeduplicated(q1, PendingCurboxAction("2", "grp_social", false, 200L))
        assertEquals(1, q2.size)
        assertFalse(q2.first().shouldBeActive)

        // 10s Test Lock auto-release safety check
        val testLock = TestLockState.start("grp_social", nowMs = 1_000L)
        assertFalse(testLock.shouldAutoRelease(5_000L))
        assertTrue(testLock.shouldAutoRelease(11_000L))
    }

    @Test
    fun isoWeek53ClampsCleanlyToWeek52Overtime() {
        val zone = ZoneId.of("Africa/Cairo")
        val dec28 = LocalDate.of(2026, 12, 28).atStartOfDay(zone).toInstant().toEpochMilli()
        val jan03 = LocalDate.of(2027, 1, 3).atStartOfDay(zone).toInstant().toEpochMilli()
        val normalDay = LocalDate.of(2026, 6, 15).atStartOfDay(zone).toInstant().toEpochMilli()

        assertTrue(BossCatalog.isIsoWeek53Overtime("Africa/Cairo", dec28))
        assertTrue(BossCatalog.isIsoWeek53Overtime("Africa/Cairo", jan03))
        assertEquals(51, BossCatalog.currentIsoWeekIndex("Africa/Cairo", dec28))
        assertEquals(51, BossCatalog.currentIsoWeekIndex("Africa/Cairo", jan03))
        assertFalse(BossCatalog.isIsoWeek53Overtime("Africa/Cairo", normalDay))
    }

    @Test
    fun allNineAdaptiveLauncherIconSetsExistAndEngravingRemainsDeterministic() {
        val iconPrefixes = listOf(
            "h_matrix", "chamber_spark", "hourglass_dots", "eclipse_ring",
            "void_eye", "abyssal_spire", "stipple_orbit", "crowned_node", "seraph_sigil",
        )
        val resDir = listOf(
            File("src/main/res/drawable"),
            File("app/src/main/res/drawable"),
        ).firstOrNull { it.isDirectory }
        if (resDir != null) {
            iconPrefixes.forEach { prefix ->
                listOf("bg", "fg", "mono").forEach { layer ->
                    val f = File(resDir, "ic_launcher_${prefix}_${layer}.xml")
                    assertTrue("Missing adaptive icon drawable: ${f.name}", f.exists() && f.length() > 100L)
                }
            }
        }

        // ByteArray contour buffer remains 100% deterministic across repeated calls
        val spec = EngravingRegistry.specForBoss(BossCatalog.entries.first().bossId)
        val sig1 = EngravingMaskEngine.renderTonalMask(spec, width = 96, height = 96).signatureHash()
        val sig2 = EngravingMaskEngine.renderTonalMask(spec, width = 96, height = 96).signatureHash()
        assertEquals(sig1, sig2)
    }
}

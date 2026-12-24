package com.habitat.companion

import com.habitat.companion.core.database.HabitatStyleState
import com.habitat.companion.core.database.PersistedAppearanceState
import com.habitat.companion.core.database.SyncedAppearanceMapper
import com.habitat.companion.core.sync.SyncMergeEngine
import com.habitat.companion.feature.settings.ContextTipIds
import com.habitat.companion.feature.settings.HintTipsState
import com.habitat.companion.feature.settings.SettingHintId
import com.habitat.companion.feature.settings.SettingsCategoryId
import com.habitat.companion.feature.settings.SettingsSearchCatalog
import com.habitat.companion.feature.settings.WalkthroughCatalog
import com.habitat.companion.feature.settings.WalkthroughStateMachine
import com.habitat.companion.feature.settings.WalkthroughTarget
import com.habitat.companion.feature.settings.WalkthroughTourId
import com.habitat.companion.ui.state.BossId
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.HomeCardArtSource
import com.habitat.companion.ui.state.resolveHomeCardArtwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests validating Phase 7 UI/UX rebuild invariants:
 * - Independent `Bum Time` card art & graceful Boss-mode fallback
 * - Master-Detail Settings Search Catalog
 * - Inline Hints & Tips state persistence/reset semantics
 * - Compile-time safe WalkthroughEngine state machine & auto-skip termination
 * - Per-device Curbox group mapping sync isolation hardening
 */
class Phase7UiSettingsAndWalkthroughTest {

    @Test
    fun homeCardArtworkWorksCompletelyIndependentlyOfBossMode() {
        assertEquals(11, FocusArtworkId.archivalPlates.size)
        assertFalse(FocusArtworkId.FOLLOW_BOSS in FocusArtworkId.archivalPlates)

        // Bosses OFF + Archival Focus Art -> resolves cleanly to chosen Focus plate
        val archivalOff = resolveHomeCardArtwork(
            source = HomeCardArtSource.ARCHIVAL_FOCUS_ART,
            selectedFocusArtwork = FocusArtworkId.ORBITAL_ASTROLABE,
            challengesBossesEnabled = false,
            weeklyBossId = BossId.W01_TIDE_BELL,
        )
        assertEquals(FocusArtworkId.ORBITAL_ASTROLABE.id, archivalOff.assetKey)
        assertEquals(FocusArtworkId.ORBITAL_ASTROLABE, archivalOff.focusArtworkId)
        assertNull(archivalOff.bossId)
        assertFalse(archivalOff.fellBackFromBoss)

        // Bosses OFF + Current Week Boss -> graceful fallback to archival Focus Art (never blank!)
        val bossFallback = resolveHomeCardArtwork(
            source = HomeCardArtSource.CURRENT_WEEK_BOSS,
            selectedFocusArtwork = FocusArtworkId.FOLLOW_BOSS,
            challengesBossesEnabled = false,
            weeklyBossId = BossId.W01_TIDE_BELL,
        )
        assertEquals(FocusArtworkId.ORBITAL_ASTROLABE.id, bossFallback.assetKey)
        assertNull(bossFallback.bossId)
        assertTrue(bossFallback.fellBackFromBoss)

        // Bosses ON + Current Week Boss -> resolves to real weekly Boss engraving
        val bossOn = resolveHomeCardArtwork(
            source = HomeCardArtSource.CURRENT_WEEK_BOSS,
            selectedFocusArtwork = FocusArtworkId.SILENT_HOURGLASS,
            challengesBossesEnabled = true,
            weeklyBossId = BossId.W13_TRENCH_LEVIATHAN,
        )
        assertEquals(BossId.W13_TRENCH_LEVIATHAN.id, bossOn.assetKey)
        assertEquals(BossId.W13_TRENCH_LEVIATHAN, bossOn.bossId)
        assertNull(bossOn.focusArtworkId)
        assertFalse(bossOn.fellBackFromBoss)

        // SyncedAppearanceMapper round-trips Home card art source & Focus engraving plate
        val persisted = PersistedAppearanceState(
            bumTimeShowArt = true,
            homeCardArtSource = HomeCardArtSource.CURRENT_WEEK_BOSS.name,
            focusPillConfig = PersistedAppearanceState().focusPillConfig.copy(
                focusArtworkId = FocusArtworkId.DROWNED_TRENCH.name,
            ),
        )
        val synced = SyncedAppearanceMapper.toSyncedState(persisted, HabitatStyleState())
        val applied = SyncedAppearanceMapper.applyToPersisted(synced, PersistedAppearanceState())
        assertTrue(applied.bumTimeShowArt)
        assertEquals(HomeCardArtSource.CURRENT_WEEK_BOSS.name, applied.homeCardArtSource)
        assertEquals(FocusArtworkId.DROWNED_TRENCH.name, applied.focusPillConfig.focusArtworkId)
    }

    @Test
    fun settingsSearchCatalogFindsAllCorePhase7KeywordsAndRanksCleanly() {
        val keywords = listOf(
            "boss", "art", "curbox", "icon", "reroll", "delay",
            "anki", "gemini", "sync", "walkthrough", "piggy", "override",
        )
        for (kw in keywords) {
            val hits = SettingsSearchCatalog.search(kw)
            assertTrue("Expected Settings search hit for '$kw'", hits.isNotEmpty())
        }
        assertTrue(SettingsSearchCatalog.search("").isEmpty())
        assertTrue(SettingsSearchCatalog.search("   ").isEmpty())
        assertTrue(SettingsSearchCatalog.search("zzqxj-nonexistent").isEmpty())

        val artTop = SettingsSearchCatalog.search("Home Card Artwork").first()
        assertEquals(SettingsCategoryId.APPEARANCE_FEEL, artTop.category)
        assertEquals("appearance_artwork", artTop.highlightKey)

        val curboxTop = SettingsSearchCatalog.search("curbox").first()
        assertEquals(SettingsCategoryId.LOCKDOWN_CURBOX, curboxTop.category)
    }

    @Test
    fun hintsAndTipsStateDismissesIndependentlyResetsAndCovers12Topics() {
        assertEquals(12, SettingHintId.entries.size)
        for (hint in SettingHintId.entries) {
            assertTrue("Hint title blank for ${hint.name}", hint.title.isNotBlank())
            assertTrue("Hint body blank for ${hint.name}", hint.body.isNotBlank())
        }

        val initial = HintTipsState()
        assertTrue(initial.showHintsAndTips)
        assertTrue(initial.shouldShowTip(ContextTipIds.HOME_WELCOME))
        assertTrue(initial.shouldShowTip(ContextTipIds.SETTINGS_SEARCH))

        val dismissedOne = initial.dismiss(ContextTipIds.HOME_WELCOME)
        assertFalse(dismissedOne.shouldShowTip(ContextTipIds.HOME_WELCOME))
        assertTrue(dismissedOne.shouldShowTip(ContextTipIds.SETTINGS_SEARCH))

        val turnedOff = dismissedOne.copy(showHintsAndTips = false)
        assertFalse(turnedOff.shouldShowTip(ContextTipIds.SETTINGS_SEARCH))

        val restored = turnedOff.resetAll()
        assertTrue(restored.showHintsAndTips)
        assertTrue(restored.dismissedTipIds.isEmpty())
        assertTrue(restored.shouldShowTip(ContextTipIds.HOME_WELCOME))
    }

    @Test
    fun walkthroughEngineDefinesValidToursSupportsBackNextSkipAndAutoSkipTermination() {
        assertTrue(WalkthroughTarget.entries.isNotEmpty())
        assertEquals(4, WalkthroughTourId.entries.size)

        val quickStart = WalkthroughCatalog.stepsFor(WalkthroughTourId.QUICK_START)
        assertEquals("Quick Start Tour must have exactly 8 steps", 8, quickStart.size)

        for (tourId in WalkthroughTourId.entries) {
            val steps = WalkthroughCatalog.stepsFor(tourId)
            assertTrue("Tour ${tourId.name} must have steps", steps.isNotEmpty())
            val ids = steps.map { it.id }
            assertEquals("Duplicate step id in ${tourId.name}", ids.size, ids.toSet().size)
            steps.forEach { step ->
                assertTrue(step.title.isNotBlank())
                assertTrue(step.body.isNotBlank())
                assertNotNull(step.route)
                assertNotNull(step.target)
            }
        }

        // Back / Next / bounds clamping
        var sm = WalkthroughStateMachine.start(WalkthroughTourId.CURBOX_SETUP)
        assertEquals(1, sm.displayStepNumber)
        assertEquals(3, sm.totalSteps)
        assertEquals(0, sm.back().currentIndex) // cannot go below 0
        sm = sm.next()
        assertEquals(2, sm.displayStepNumber)
        sm = sm.back()
        assertEquals(1, sm.displayStepNumber)

        // Auto-skip always advances and terminates cleanly at finished = true
        var skipSm = WalkthroughStateMachine.start(WalkthroughTourId.BOSSES_SKILL_TREE)
        var guard = 0
        while (!skipSm.finished && guard < 10) {
            skipSm = skipSm.autoSkipCurrentMissing()
            guard++
        }
        assertTrue(skipSm.finished)
        assertEquals(skipSm.totalSteps, skipSm.skippedStepIds.size)

        // Skip Tour immediately terminates
        val skipped = WalkthroughStateMachine.start(WalkthroughTourId.QUICK_START).skipTour()
        assertTrue(skipped.finished)
    }

    @Test
    fun syncMergeEngineBlocksPerDeviceCurboxGroupMappingKeys() {
        val forbidden = listOf(
            "local_curbox_group_map_json",
            "curbox_map_v1",
            "group_map",
            "app_blocker_group_id",
            "focus_group_primary",
            "tier_1_mapping",
            "tier_2_mapping",
        )
        for (k in forbidden) {
            assertFalse("Key '$k' must NEVER sync across devices", SyncMergeEngine.isAllowedSharedPrefKey(k))
        }
        assertTrue(SyncMergeEngine.isAllowedSharedPrefKey("theme_preset"))
        assertTrue(SyncMergeEngine.isAllowedSharedPrefKey("bum_time_show_art"))

        val cleaned = SyncMergeEngine.sanitizeSharedPrefs(
            mapOf(
                "local_curbox_group_map_json" to "{\"tier1\":\"grp_123\"}",
                "app_blocker_group_id" to "grp_abc",
                "theme_preset" to "PAPER",
            ),
        )
        assertEquals(mapOf("theme_preset" to "PAPER"), cleaned)
    }
}

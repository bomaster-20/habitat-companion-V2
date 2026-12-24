package com.habitat.companion

import com.habitat.companion.core.curbox.CurboxFsmState
import com.habitat.companion.core.sync.SyncMergeEngine
import com.habitat.companion.feature.lockdown.HomeCardArtSource
import com.habitat.companion.feature.lockdown.resolveHomeCardArtSlot
import com.habitat.companion.feature.settings.SettingHintCatalog
import com.habitat.companion.feature.settings.SettingsCategory
import com.habitat.companion.feature.settings.SettingsSearchIndex
import com.habitat.companion.feature.settings.TipsStateLogic
import com.habitat.companion.feature.settings.WalkthroughCatalog
import com.habitat.companion.feature.settings.WalkthroughStateMachine
import com.habitat.companion.feature.settings.WalkthroughTarget
import com.habitat.companion.feature.settings.WalkthroughTourKind
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.HabitatUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 7 unit verification suite covering:
 * - Independent `bumTimeShowArt` / `HomeCardArtSource` resolution (works with Boss mode OFF)
 * - Master-Detail 5-category Settings search index & live summaries
 * - Hints & Context Tips state lifecycle (dismiss, global hide, reset)
 * - Typed Walkthrough state machine (no dead IDs, auto-skip, Back/Next/Skip/timeout safety)
 * - Per-device Curbox group mapping isolation in SyncMergeEngine
 */
class Phase7UiSettingsAndWalkthroughTest {

    @Test
    fun homeCardArt_worksIndependentlyWhenBossModeIsOff() {
        val resolved = resolveHomeCardArtSlot(
            requestedSource = HomeCardArtSource.ARCHIVAL_FOCUS.name,
            selectedFocusArtworkName = FocusArtworkId.SILENT_HOURGLASS.name,
            challengesAndBossesEnabled = false,
            currentBossId = null,
        )
        assertEquals(HomeCardArtSource.ARCHIVAL_FOCUS, resolved.effectiveSource)
        assertEquals(FocusArtworkId.SILENT_HOURGLASS, resolved.focusArtworkId)
        assertEquals(FocusArtworkId.SILENT_HOURGLASS.id, resolved.slotAssetKey)
        assertFalse(resolved.fellBackFromBoss)
    }

    @Test
    fun homeCardArt_bossSourceSafelyFallsBackWhenBossModeIsOff() {
        val resolved = resolveHomeCardArtSlot(
            requestedSource = HomeCardArtSource.CURRENT_WEEK_BOSS.name,
            selectedFocusArtworkName = FocusArtworkId.CALM_NEBULA.name,
            challengesAndBossesEnabled = false,
            currentBossId = "w01_tide_bell",
        )
        assertEquals(HomeCardArtSource.ARCHIVAL_FOCUS, resolved.effectiveSource)
        assertEquals(FocusArtworkId.CALM_NEBULA, resolved.focusArtworkId)
        assertTrue(resolved.fellBackFromBoss)
    }

    @Test
    fun settingsSearch_findsExactTargetsForAllCoreQueries() {
        val expected = mapOf(
            "boss" to SettingsCategory.APPEARANCE,
            "art" to SettingsCategory.APPEARANCE,
            "curbox" to SettingsCategory.LOCKDOWN_CURBOX,
            "reroll" to SettingsCategory.APPEARANCE,
            "delay" to SettingsCategory.LOCKDOWN_CURBOX,
            "anki" to SettingsCategory.STUDY_TASKS_AI,
            "icon" to SettingsCategory.APPEARANCE,
            "walkthrough" to SettingsCategory.LAYOUT_HELP_TOOLS,
        )
        expected.forEach { (query, expectedCategory) ->
            val hits = SettingsSearchIndex.search(query)
            assertTrue("Expected hits for '$query'", hits.isNotEmpty())
            assertTrue(
                "Expected '$query' to include $expectedCategory, got ${hits.map { it.category }}",
                hits.any { it.category == expectedCategory },
            )
        }
        val summary = SettingsSearchIndex.liveSummary(
            category = SettingsCategory.DEVICES_SYNC,
            state = HabitatUiState(),
            challengesAndBossesEnabled = false,
            curboxFsmState = CurboxFsmState.READY,
            curboxMappedCount = 2,
            syncHealthOk = true,
            ankiReady = true,
            syncAppearancePrefsEnabled = false,
        )
        assertTrue(summary.contains("Per-device theme"))
    }

    @Test
    fun hintsAndTips_dismissHideAndResetWorkCleanly() {
        val tipId = SettingHintCatalog.TIP_HOME
        assertTrue(TipsStateLogic.isTipVisible(tipId, showHintsAndTips = true, dismissedTips = emptySet()))
        val dismissed = TipsStateLogic.dismiss(emptySet(), tipId)
        assertFalse(TipsStateLogic.isTipVisible(tipId, showHintsAndTips = true, dismissedTips = dismissed))
        assertFalse(TipsStateLogic.isTipVisible(SettingHintCatalog.TIP_TASKS, showHintsAndTips = false, dismissedTips = emptySet()))
        val reset = TipsStateLogic.resetAll()
        assertTrue(TipsStateLogic.isTipVisible(tipId, showHintsAndTips = true, dismissedTips = reset))
        assertEquals(12, SettingHintCatalog.hints.size)
        assertEquals(5, SettingHintCatalog.tips.size)
    }

    @Test
    fun walkthrough_allStepsUseUniqueValidTargetsAndAutoSkipBossWhenOff() {
        // Quick Start has exactly 8 crisp steps with unique typed targets
        assertEquals(8, WalkthroughCatalog.quickStartSteps.size)
        assertEquals(8, WalkthroughCatalog.quickStartSteps.map { it.target }.distinct().size)

        // Bosses & Tree mini-tour auto-skips BOSS_CODEX when Bosses are OFF
        val machine = WalkthroughStateMachine(WalkthroughTourKind.BOSSES_AND_TREE)
        val first = machine.start(bossesEnabled = false)
        assertEquals(WalkthroughTarget.MORE_TAB, first?.target)
        val second = machine.next(bossesEnabled = false)
        assertEquals(WalkthroughTarget.ASPECT_TREE, second?.target)
        assertTrue(WalkthroughTarget.BOSS_CODEX in machine.skippedTargets)
        val back = machine.back()
        assertEquals(WalkthroughTarget.MORE_TAB, back?.target)
    }

    @Test
    fun walkthrough_timeoutAndSkipNeverSoftLock() {
        val machine = WalkthroughStateMachine(WalkthroughTourKind.CURBOX_SETUP)
        assertNotNull(machine.start(bossesEnabled = false, availableTabs = setOf(HabitatTabId.SETTINGS, HabitatTabId.FOCUS)))
        val afterTimeout = machine.onTargetMissingOrTimeout(bossesEnabled = false)
        assertNotNull(afterTimeout)
        machine.onTargetMissingOrTimeout(bossesEnabled = false)
        val finished = machine.onTargetMissingOrTimeout(bossesEnabled = false)
        assertNull(finished)
        assertFalse(machine.isActive)

        val skipMachine = WalkthroughStateMachine(WalkthroughTourKind.QUICK_START)
        skipMachine.start(bossesEnabled = true)
        skipMachine.skipAll()
        assertFalse(skipMachine.isActive)
        assertNull(skipMachine.currentStep)
    }

    @Test
    fun syncSanitizeSharedPrefs_blocksCurboxGroupMappingsAndSecrets() {
        val incoming = mapOf(
            "theme_preset" to "PAPER",
            "local_curbox_group_map_json" to """{"mappings":{"TIER_1":{"appBlockerGroupId":"spoofed-id"}}}""",
            "curbox_block_groups" to "evil",
            "group_map_v1" to "evil",
            "gemini_api_key" to "AIzaSecret",
            "pairing_code" to "123456",
        )
        val sanitized = SyncMergeEngine.sanitizeSharedPrefs(incoming)
        assertEquals(mapOf("theme_preset" to "PAPER"), sanitized)
        assertFalse(SyncMergeEngine.isAllowedSharedPrefKey("local_curbox_group_map_json"))
        assertFalse(SyncMergeEngine.isAllowedSharedPrefKey("curbox_group_ids"))
        assertFalse(SyncMergeEngine.isAllowedSharedPrefKey("tier_group_map"))
    }
}

package com.habitat.companion.core.ledger

import com.habitat.companion.ledger.*
import com.habitat.companion.app.PassTransactionEngine
import com.habitat.companion.core.curbox.CurboxActionResult
import com.habitat.companion.core.curbox.CurboxCapabilityMatrix
import com.habitat.companion.core.curbox.PassAlarmScheduler
import com.habitat.companion.core.curbox.PassReconciler
import com.habitat.companion.core.theme.ThemePolarity
import com.habitat.companion.core.theme.ThemePreset
import com.habitat.companion.core.theme.ThemeRegistry
import com.habitat.companion.core.theme.themeSpecFor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginAndPassArchitectureTest {

    @Test
    fun `two-phase pass transaction rolls back when Curbox rejects or state unchanged`() = runBlocking {
        val rolledBack = mutableListOf<PassTarget>()
        val g1 = PassTarget(PassTargetKind.APP_BLOCKER_GROUP, "g1")
        val g2 = PassTarget(PassTargetKind.GRAYSCALE_GROUP, "g2")
        val focus = PassTarget(PassTargetKind.FOCUS, "focus")

        // Case 1: Stop focus returns DENIED -> aborts without disabling groups
        val stopDenied = PassTransactionEngine.executeAndVerify(
            focusCurrentlyActive = true,
            targets = listOf(focus, g1),
            executeStopFocus = { CurboxActionResult.Rejected("STOP_FOCUS", "DENIED", "Not allowed") },
            executeDisable = { error("Should not be called") },
        )
        assertFalse(stopDenied.committed)
        assertTrue(stopDenied.message.contains("DENIED"))

        // Case 2: g1 succeeds, g2 returns StateUnchanged -> rolls back g1
        val secondUnchanged = PassTransactionEngine.executeAndVerify(
            focusCurrentlyActive = false,
            targets = listOf(g1, g2),
            executeStopFocus = { CurboxActionResult.Verified("STOP_FOCUS", "ok") },
            executeDisable = { target ->
                if (target.id == "g1") CurboxActionResult.Verified("SET_APP_BLOCKER_GROUP", "paused")
                else CurboxActionResult.StateUnchanged("SET_GRAYSCALE_GROUP", "state=false", "state=true")
            },
            rollbackEnable = { target -> rolledBack.add(target) },
        )
        assertFalse(secondUnchanged.committed)
        assertEquals(listOf(g1), rolledBack)
        assertTrue(secondUnchanged.message.contains("state=true"))
    }

    @Test
    fun `pass reconciler separates expired passes from active passes idempotently`() {
        val now = 10_000L
        val folder = LedgerFolder(
            ownedPasses = listOf(
                OwnedPass(id = "expired", type = OwnedPass.PassType.LEISURE_PASS_1H, expiresAtMs = 9_000L, targetGroupIds = listOf("g1")),
                OwnedPass(id = "already_done", type = OwnedPass.PassType.LEISURE_PASS_1H, expiresAtMs = 5_000L, reconciledAtMs = 6_000L),
                OwnedPass(id = "still_active", type = OwnedPass.PassType.DAY_PASS, expiresAtMs = 20_000L, targetGroupIds = listOf("g2")),
            )
        )
        val plan = PassReconciler.computePlan(folder, now)
        assertEquals(listOf("expired"), plan.expiredToRelock.map { it.id })
        assertEquals(listOf("still_active"), plan.activeToSchedule.map { it.id })
    }

    @Test
    fun `pass reconciler holds shared target when another active pass still holds it`() {
        val now = 10_000L
        val shared = PassTarget(PassTargetKind.APP_BLOCKER_GROUP, "social")
        val unique = PassTarget(PassTargetKind.REEL_BLOCKER, "global")
        val focus = PassTarget(PassTargetKind.FOCUS, "focus")
        val expiring = OwnedPass(
            id = "hour_1",
            type = OwnedPass.PassType.LEISURE_PASS_1H,
            expiresAtMs = 9_500L,
            pausedTargets = listOf(shared, unique, focus),
        )
        val activeDay = OwnedPass(
            id = "day_1",
            type = OwnedPass.PassType.DAY_PASS,
            expiresAtMs = 50_000L,
            pausedTargets = listOf(shared),
        )
        val decision = PassReconciler.computeRestoreTargets(expiring, listOf(expiring, activeDay), now)
        assertEquals(listOf(unique), decision.targetsToRestore)
        assertEquals(listOf(shared), decision.targetsHeldByOtherPasses)
    }

    @Test
    fun `pass alarm scheduler deduplicates identical signatures and re-arms changed expiry`() {
        val known = mapOf("p1" to 20_000L)
        assertFalse(PassAlarmScheduler.shouldSchedule("p1", 20_000L, known))
        assertTrue(PassAlarmScheduler.shouldSchedule("p1", 25_000L, known))
        assertTrue(PassAlarmScheduler.shouldSchedule("p2", 20_000L, known))
    }

    @Test
    fun `curbox capability matrix enables exact tiers for v3 v4 v6 v7`() {
        val v2 = CurboxCapabilityMatrix.forVersion(2)
        assertFalse(v2.supportsUnlockConditionsRead)
        assertFalse(v2.supportsFocusEndsAt)
        assertFalse(v2.supportsUsageHistory)
        assertFalse(v2.supportsListeners)
        assertFalse(v2.supportsPomodoro)
        assertFalse(v2.supportsHostCompanion)

        val v3 = CurboxCapabilityMatrix.forVersion(3)
        assertTrue(v3.supportsUnlockConditionsRead)
        assertFalse(v3.supportsFocusEndsAt)
        assertFalse(v3.supportsUsageHistory)
        assertFalse(v3.supportsListeners)
        assertFalse(v3.supportsPomodoro)
        assertFalse(v3.supportsHostCompanion)

        val v4 = CurboxCapabilityMatrix.forVersion(4)
        assertTrue(v4.supportsUnlockConditionsRead)
        assertTrue(v4.supportsFocusEndsAt)
        assertFalse(v4.supportsUsageHistory)
        assertFalse(v4.supportsListeners)
        assertFalse(v4.supportsPomodoro)
        assertFalse(v4.supportsHostCompanion)

        val v6 = CurboxCapabilityMatrix.forVersion(6)
        assertTrue(v6.supportsUnlockConditionsRead)
        assertTrue(v6.supportsFocusEndsAt)
        assertTrue(v6.supportsUsageHistory)
        assertTrue(v6.supportsListeners)
        assertTrue(v6.supportsHostCompanion)
        assertFalse(v6.supportsPomodoro)

        val v7 = CurboxCapabilityMatrix.forVersion(7)
        assertTrue(v7.supportsUnlockConditionsRead)
        assertTrue(v7.supportsEndsAtAndPomodoro)
        assertTrue(v7.supportsListenersAndPhase)
        assertTrue(v7.supportsHostCompanion)
    }

    @Test
    fun `newest-first ordering check places purchase right after earn at head`() {
        val earn = LedgerEvent(id = "e1", type = LedgerEvent.EventType.FOCUS_SESSION_COMPLETED, timestampMs = 1_000L)
        val purchase = LedgerEvent(id = "e2", type = LedgerEvent.EventType.SHOP_PURCHASE_LEISURE_PASS, timestampMs = 2_000L)
        val desc = listOf(earn, purchase).sortedWith(compareByDescending<LedgerEvent> { it.timestampMs })
        assertEquals("e2", desc.first().id)
        assertEquals("1-Hour Pass", RpgEngine.formatEventSummary(desc.first()).title)
    }

    @Test
    fun `theme registry provides all 8 distinct presets with consistent chip swatches and schemes`() {
        assertEquals(8, ThemePreset.entries.size)
        assertEquals(8, ThemeRegistry.size)
        assertEquals(ThemePreset.entries.toSet(), ThemeRegistry.map { it.preset }.toSet())
        assertEquals(listOf(ThemePolarity.AUTO, ThemePolarity.DARK, ThemePolarity.LIGHT), ThemePolarity.entries)

        val nonWallpaperSpecs = ThemeRegistry.filter { it.preset != ThemePreset.WALLPAPER }
        assertEquals(7, nonWallpaperSpecs.map { it.darkSemantics.swatchPrimary }.toSet().size)
        assertEquals(7, nonWallpaperSpecs.map { it.lightSemantics.swatchPrimary }.toSet().size)

        ThemeRegistry.forEach { spec ->
            assertEquals(spec, themeSpecFor(spec.preset))
            assertTrue(spec.darkSemantics.canvas != spec.lightSemantics.canvas)
            assertTrue(spec.darkSemantics.swatchPrimary != spec.lightSemantics.swatchPrimary)

            ThemePolarity.entries.forEach { polarity ->
                val isDark = when (polarity) {
                    ThemePolarity.AUTO -> true
                    ThemePolarity.DARK -> true
                    ThemePolarity.LIGHT -> false
                }
                val scheme = if (isDark) spec.darkScheme else spec.lightScheme
                val semantics = if (isDark) spec.darkSemantics else spec.lightSemantics
                assertEquals(scheme.primary, semantics.swatchPrimary)
                assertEquals(semantics.cardElevated, semantics.swatchSurface)
                assertEquals(scheme.background, semantics.canvas)
            }
        }
    }
}

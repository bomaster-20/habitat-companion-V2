package com.habitat.companion

import com.habitat.companion.core.lockdown.ActiveBumWindow
import com.habitat.companion.core.lockdown.LockdownState
import com.habitat.companion.core.lockdown.TimeBankEngine
import com.habitat.companion.core.lockdown.TimeBankEntry
import com.habitat.companion.core.lockdown.TimeBankEventKind
import com.habitat.companion.core.lockdown.TimeBankRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeBankAndLockdownTest {

    private val defaultRules = TimeBankRules(
        focusMinutesPer25 = 10,
        aiProofBonusMinutes = 10,
        ankiClearMinutes = 20,
        goldCostPer10Min = 20,
        refundOnEarlyRelock = true,
    )

    @Test
    fun dedupeEvents_preventsDoubleMintingAndFloorsBalanceAtZero() {
        val now = 1_700_000_000_000L
        val events = listOf(
            TimeBankEntry("ev_1", TimeBankEventKind.FOCUS_EARNED, 10, label = "25m Focus", timestampMs = now),
            TimeBankEntry("ev_1", TimeBankEventKind.FOCUS_EARNED, 10, label = "Duplicate!", timestampMs = now + 5),
            TimeBankEntry("ev_2", TimeBankEventKind.ANKI_EARNED, 20, label = "Anki 0 due", timestampMs = now + 10),
            TimeBankEntry("ev_3", TimeBankEventKind.BUM_TIME_SPENT, -15, label = "Spent 15m", timestampMs = now + 20),
        )
        assertEquals(15, TimeBankEngine.computeBalance(events))

        val overspent = events + TimeBankEntry("ev_4", TimeBankEventKind.BUM_TIME_SPENT, -100, label = "Too much", timestampMs = now + 30)
        assertEquals(0, TimeBankEngine.computeBalance(overspent))
    }

    @Test
    fun focusEarnAndGoldPricing_scaleProperlyWithFatigue() {
        assertEquals(10, TimeBankEngine.computeFocusEarnMinutes(25, defaultRules))
        assertEquals(20, TimeBankEngine.computeFocusEarnMinutes(50, defaultRules))
        assertEquals(36, TimeBankEngine.computeFocusEarnMinutes(90, defaultRules))

        assertEquals(20, TimeBankEngine.computeGoldBumCost(10, 1.0, defaultRules))
        assertEquals(30, TimeBankEngine.computeGoldBumCost(10, 1.5, defaultRules))
        assertEquals(50, TimeBankEngine.computeGoldPurchasableMinutes(100, 1.0, defaultRules))
        assertEquals(33, TimeBankEngine.computeGoldPurchasableMinutes(100, 1.5, defaultRules))
    }

    @Test
    fun earlyRelockRefund_floorsWholeMinutesAndRespectsToggle() {
        val window = ActiveBumWindow(
            sessionId = "bum_1",
            startedAtMs = 1_000_000L,
            endsAtMs = 1_000_000L + 20 * 60_000L,
            grantedMinutes = 20,
        )
        // 12m 45s left -> 12 whole minutes refunded
        val refund = TimeBankEngine.computeEarlyRelockRefundMinutes(
            window = window,
            nowMs = 1_000_000L + 7 * 60_000L + 15_000L,
            rules = defaultRules,
        )
        assertEquals(12, refund)

        val disabled = TimeBankEngine.computeEarlyRelockRefundMinutes(
            window = window,
            nowMs = 1_000_000L + 5 * 60_000L,
            rules = defaultRules.copy(refundOnEarlyRelock = false),
        )
        assertEquals(0, disabled)
    }

    @Test
    fun deriveLockdownState_transitionsCleanlyBetweenLockedFocusAndBumTime() {
        val now = 2_000_000L
        val locked = TimeBankEngine.deriveLockdownState(
            nowMs = now,
            activeBumWindow = null,
            studyFocusActive = false,
            studyFocusTitle = "",
            studyFocusRemainingMs = 0L,
            studyFocusPaused = false,
            studyFocusEarnMinutes = 0,
        )
        assertTrue(locked is LockdownState.Locked)

        val focus = TimeBankEngine.deriveLockdownState(
            nowMs = now,
            activeBumWindow = null,
            studyFocusActive = true,
            studyFocusTitle = "Physiology Block",
            studyFocusRemainingMs = 900_000L,
            studyFocusPaused = false,
            studyFocusEarnMinutes = 10,
        )
        assertTrue(focus is LockdownState.StudyFocus)

        val activeWindow = ActiveBumWindow("bum_x", now - 1000L, now + 600_000L, 10)
        val unlocked = TimeBankEngine.deriveLockdownState(
            nowMs = now,
            activeBumWindow = activeWindow,
            studyFocusActive = false,
            studyFocusTitle = "",
            studyFocusRemainingMs = 0L,
            studyFocusPaused = false,
            studyFocusEarnMinutes = 0,
        )
        assertTrue(unlocked is LockdownState.BumTimeActive)
    }

    @Test
    fun formatCountdownMmSs_formatsMinutesAndHoursAccurately() {
        assertEquals("00:00", TimeBankEngine.formatCountdownMmSs(0L))
        assertEquals("01:05", TimeBankEngine.formatCountdownMmSs(65_000L))
        assertEquals("14:22", TimeBankEngine.formatCountdownMmSs(862_000L))
        assertEquals("1:02:03", TimeBankEngine.formatCountdownMmSs(3_723_000L))
    }
}

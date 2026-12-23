package com.habitat.companion

import com.habitat.companion.core.curbox.CurboxBindDecision
import com.habitat.companion.core.curbox.CurboxContract
import com.habitat.companion.core.curbox.CurboxFsmState
import com.habitat.companion.core.curbox.CurboxStateMachine
import com.habitat.companion.core.curbox.CurboxUnlockConditionActivity
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurboxReworkTest {

    @Test
    fun concurrentForegroundProbes_areSingleFlight() = runTest {
        var now = 1_000L
        val fsm = CurboxStateMachine(clockMs = { now })

        val decisions = (1..8).map {
            async {
                fsm.requestForegroundBind(
                    installedPackage = CurboxContract.PKG_CURBOX_RELEASE,
                    appVersionName = "8-playstore",
                    bindServiceAvailable = true,
                )
            }
        }.awaitAll()

        val started = decisions.filterIsInstance<CurboxBindDecision.StartBind>()
        val skipped = decisions.filterIsInstance<CurboxBindDecision.Skip>()
        assertEquals(1, started.size)
        assertEquals(7, skipped.size)
        assertEquals(CurboxFsmState.BINDING, fsm.snapshot.value.state)
    }

    @Test
    fun connectedUngrantedBinder_isNeverResetAsStale() = runTest {
        var now = 1_000L
        val fsm = CurboxStateMachine(clockMs = { now }, foregroundCooldownMs = 100L)

        val first = fsm.requestForegroundBind(
            installedPackage = CurboxContract.PKG_CURBOX_RELEASE,
            appVersionName = "8-playstore",
            bindServiceAvailable = true,
        )
        assertTrue(first is CurboxBindDecision.StartBind)

        fsm.onHandshakeCompleted(
            packageName = CurboxContract.PKG_CURBOX_RELEASE,
            apiVersion = 7,
            granted = false,
            appVersionName = "8-playstore",
        )
        assertEquals(CurboxFsmState.CONNECTED_UNGRANTED, fsm.snapshot.value.state)
        assertTrue(fsm.snapshot.value.hasLiveBinder)
        assertFalse(fsm.snapshot.value.isReady)

        // Advance far past cooldown — must still keep the live CONNECTED_UNGRANTED binder.
        now += 60_000L
        val second = fsm.requestForegroundBind(
            installedPackage = CurboxContract.PKG_CURBOX_RELEASE,
            appVersionName = "8-playstore",
            bindServiceAvailable = true,
            force = false,
        )
        assertTrue(second is CurboxBindDecision.Skip)
        assertEquals("connected_ungranted_live", (second as CurboxBindDecision.Skip).reason)
        assertEquals(CurboxFsmState.CONNECTED_UNGRANTED, fsm.snapshot.value.state)
    }

    @Test
    fun onBackground_cancelsPendingBindTimeoutWithoutDroppingLiveBinder() = runTest {
        val fsm = CurboxStateMachine(clockMs = { 1_000L })

        val started = fsm.requestForegroundBind(
            installedPackage = CurboxContract.PKG_CURBOX_RELEASE,
            appVersionName = "8-playstore",
            bindServiceAvailable = true,
        ) as CurboxBindDecision.StartBind
        assertFalse(fsm.snapshot.value.shouldCancelBindTimeout)

        fsm.onBackground()
        assertTrue(fsm.snapshot.value.shouldCancelBindTimeout)
        assertEquals(CurboxFsmState.BINDING, fsm.snapshot.value.state)

        // Once handshake finishes with a live binder, backgrounding must NOT drop it.
        fsm.onHandshakeCompleted(
            packageName = CurboxContract.PKG_CURBOX_RELEASE,
            apiVersion = 7,
            granted = true,
        )
        fsm.onBackground()
        assertEquals(CurboxFsmState.READY, fsm.snapshot.value.state)
        assertTrue(fsm.snapshot.value.hasLiveBinder)
        assertFalse(fsm.onBindTimeout(started.attemptId))
    }

    @Test
    fun permissionFlow_transitionsBetweenUngrantedRequestingAndReady() = runTest {
        val fsm = CurboxStateMachine(clockMs = { 1_000L })
        fsm.onHandshakeCompleted(CurboxContract.PKG_CURBOX_RELEASE, apiVersion = 7, granted = false)

        assertTrue(fsm.onPermissionRequestStarted())
        assertEquals(CurboxFsmState.REQUESTING_PERMISSION, fsm.snapshot.value.state)

        // Cancelling returns to CONNECTED_UNGRANTED without unbinding.
        fsm.onPermissionFlowCancelled()
        assertEquals(CurboxFsmState.CONNECTED_UNGRANTED, fsm.snapshot.value.state)

        // Granting promotes to READY.
        assertTrue(fsm.onPermissionRequestStarted())
        fsm.onPermissionResultRechecked(granted = true, apiVersion = 7)
        assertEquals(CurboxFsmState.READY, fsm.snapshot.value.state)
        assertEquals(7, fsm.snapshot.value.apiVersion)

        // Revocation returns cleanly to CONNECTED_UNGRANTED while preserving live binder.
        fsm.onGrantRevoked()
        assertEquals(CurboxFsmState.CONNECTED_UNGRANTED, fsm.snapshot.value.state)
    }

    @Test
    fun foregroundCooldown_deduplicatesDisconnectedRetries() = runTest {
        var now = 5_000L
        val fsm = CurboxStateMachine(clockMs = { now }, foregroundCooldownMs = 2_500L)

        val first = fsm.requestForegroundBind(CurboxContract.PKG_CURBOX_RELEASE, "8-playstore", true)
        assertTrue(first is CurboxBindDecision.StartBind)
        fsm.onDisconnected()

        now += 500L
        val tooSoon = fsm.requestForegroundBind(CurboxContract.PKG_CURBOX_RELEASE, "8-playstore", true)
        assertEquals(CurboxBindDecision.Skip("foreground_cooldown"), tooSoon)

        now += 2_500L
        val allowed = fsm.requestForegroundBind(CurboxContract.PKG_CURBOX_RELEASE, "8-playstore", true)
        assertTrue(allowed is CurboxBindDecision.StartBind)
    }

    @Test
    fun notInstalledAndMissingBindService_setExpectedStates() = runTest {
        val fsm = CurboxStateMachine(clockMs = { 1_000L })

        val missing = fsm.requestForegroundBind(null, null, false)
        assertTrue(missing is CurboxBindDecision.Skip)
        assertEquals(CurboxFsmState.NOT_INSTALLED, fsm.snapshot.value.state)

        val noService = fsm.requestForegroundBind(CurboxContract.PKG_CURBOX_RELEASE, "8-playstore", false)
        assertTrue(noService is CurboxBindDecision.Skip)
        assertEquals(CurboxFsmState.ERROR, fsm.snapshot.value.state)
    }

    @Test
    fun computeBackoffDelayMs_isExponentialAndCapped() {
        assertEquals(1_000L, CurboxStateMachine.computeBackoffDelayMs(1))
        assertEquals(2_000L, CurboxStateMachine.computeBackoffDelayMs(2))
        assertEquals(4_000L, CurboxStateMachine.computeBackoffDelayMs(3))
        assertEquals(8_000L, CurboxStateMachine.computeBackoffDelayMs(4))
        assertEquals(16_000L, CurboxStateMachine.computeBackoffDelayMs(5))
        assertEquals(30_000L, CurboxStateMachine.computeBackoffDelayMs(6))
        assertEquals(30_000L, CurboxStateMachine.computeBackoffDelayMs(20))
    }

    @Test
    fun contractDenylistAndFlavorNotice_matchCurboxApiV7() {
        assertTrue(CurboxContract.READ_ONLY_DENYLIST.contains("SAVE_FOCUS_GROUP"))
        assertTrue(CurboxContract.READ_ONLY_DENYLIST.contains("DELETE_FOCUS_GROUP"))

        val playNotice = CurboxContract.flavorNotice("8-playstore")
        assertNotNull(playNotice)
        assertTrue(playNotice!!.contains("Play Store"))

        val fdroidNotice = CurboxContract.flavorNotice("8-fdroid")
        assertNotNull(fdroidNotice)
        assertTrue(fdroidNotice!!.contains("F-Droid"))

        assertNull(CurboxContract.flavorNotice("8-github"))
    }

    @Test
    fun unlockRequestValidation_enforcesCallerActionConditionAndRequestId() {
        val valid = CurboxUnlockConditionActivity.validateUnlockRequest(
            action = CurboxContract.ACTION_CHECK_UNLOCK_CONDITION,
            callingPackage = CurboxContract.PKG_CURBOX_RELEASE,
            expectedCaller = CurboxContract.PKG_CURBOX_RELEASE,
            conditionId = CurboxContract.HABITAT_CONDITION_ID,
            requestId = "req_12345",
        )
        assertEquals(
            CurboxUnlockConditionActivity.UnlockRequestValidation.Valid(
                conditionId = CurboxContract.HABITAT_CONDITION_ID,
                requestId = "req_12345",
            ),
            valid,
        )

        assertEquals(
            CurboxUnlockConditionActivity.UnlockRequestValidation.Invalid("invalid_action"),
            CurboxUnlockConditionActivity.validateUnlockRequest(
                action = "com.evil.ACTION",
                callingPackage = CurboxContract.PKG_CURBOX_RELEASE,
                expectedCaller = CurboxContract.PKG_CURBOX_RELEASE,
                conditionId = CurboxContract.HABITAT_CONDITION_ID,
                requestId = "req_1",
            ),
        )
        assertEquals(
            CurboxUnlockConditionActivity.UnlockRequestValidation.Invalid("caller_mismatch"),
            CurboxUnlockConditionActivity.validateUnlockRequest(
                action = CurboxContract.ACTION_CHECK_UNLOCK_CONDITION,
                callingPackage = "com.attacker.app",
                expectedCaller = CurboxContract.PKG_CURBOX_RELEASE,
                conditionId = CurboxContract.HABITAT_CONDITION_ID,
                requestId = "req_1",
            ),
        )
        assertEquals(
            CurboxUnlockConditionActivity.UnlockRequestValidation.Invalid("caller_mismatch"),
            CurboxUnlockConditionActivity.validateUnlockRequest(
                action = CurboxContract.ACTION_CHECK_UNLOCK_CONDITION,
                callingPackage = CurboxContract.PKG_CURBOX_RELEASE,
                expectedCaller = null,
                conditionId = CurboxContract.HABITAT_CONDITION_ID,
                requestId = "req_1",
            ),
        )
        assertEquals(
            CurboxUnlockConditionActivity.UnlockRequestValidation.Invalid("invalid_condition_id"),
            CurboxUnlockConditionActivity.validateUnlockRequest(
                action = CurboxContract.ACTION_CHECK_UNLOCK_CONDITION,
                callingPackage = CurboxContract.PKG_CURBOX_RELEASE,
                expectedCaller = CurboxContract.PKG_CURBOX_RELEASE,
                conditionId = "../bad",
                requestId = "req_1",
            ),
        )
        assertEquals(
            CurboxUnlockConditionActivity.UnlockRequestValidation.Invalid("unknown_condition_id"),
            CurboxUnlockConditionActivity.validateUnlockRequest(
                action = CurboxContract.ACTION_CHECK_UNLOCK_CONDITION,
                callingPackage = CurboxContract.PKG_CURBOX_RELEASE,
                expectedCaller = CurboxContract.PKG_CURBOX_RELEASE,
                conditionId = "other_plugin_id",
                requestId = "req_1",
            ),
        )
        assertEquals(
            CurboxUnlockConditionActivity.UnlockRequestValidation.Invalid("invalid_request_id"),
            CurboxUnlockConditionActivity.validateUnlockRequest(
                action = CurboxContract.ACTION_CHECK_UNLOCK_CONDITION,
                callingPackage = CurboxContract.PKG_CURBOX_RELEASE,
                expectedCaller = CurboxContract.PKG_CURBOX_RELEASE,
                conditionId = CurboxContract.HABITAT_CONDITION_ID,
                requestId = "",
            ),
        )
        assertEquals(
            CurboxUnlockConditionActivity.UnlockRequestValidation.Invalid("invalid_request_id"),
            CurboxUnlockConditionActivity.validateUnlockRequest(
                action = CurboxContract.ACTION_CHECK_UNLOCK_CONDITION,
                callingPackage = CurboxContract.PKG_CURBOX_RELEASE,
                expectedCaller = CurboxContract.PKG_CURBOX_RELEASE,
                conditionId = CurboxContract.HABITAT_CONDITION_ID,
                requestId = "x".repeat(CurboxContract.MAX_REQUEST_ID_LENGTH + 1),
            ),
        )
    }
}

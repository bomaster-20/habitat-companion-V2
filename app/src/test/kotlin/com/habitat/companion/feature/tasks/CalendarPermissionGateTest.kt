package com.habitat.companion.feature.tasks

import com.habitat.companion.feature.tasks.calendar.CalendarAccessState
import com.habitat.companion.feature.tasks.calendar.CalendarObserverController
import com.habitat.companion.feature.tasks.calendar.evaluateCalendarAccessState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarPermissionGateTest {

    @Test
    fun evaluateCalendarAccessState_coversAllTransitions() {
        assertEquals(
            CalendarAccessState.GRANTED,
            evaluateCalendarAccessState(permissionGranted = true, hasRequestedBefore = false, shouldShowRationale = false),
        )
        assertEquals(
            CalendarAccessState.NEEDS_PERMISSION,
            evaluateCalendarAccessState(permissionGranted = false, hasRequestedBefore = false, shouldShowRationale = false),
        )
        assertEquals(
            CalendarAccessState.NEEDS_PERMISSION,
            evaluateCalendarAccessState(permissionGranted = false, hasRequestedBefore = true, shouldShowRationale = true),
        )
        assertEquals(
            CalendarAccessState.PERMANENTLY_DENIED,
            evaluateCalendarAccessState(permissionGranted = false, hasRequestedBefore = true, shouldShowRationale = false),
        )
    }

    @Test
    fun observer_refusesToRegisterWithoutPermission() {
        var registerCalls = 0
        val controller = CalendarObserverController(
            context = null,
            permissionChecker = { false },
            rawRegisterOverride = { registerCalls++ },
            rawUnregisterOverride = {},
        )

        assertFalse(controller.registerOnStart())
        assertFalse(controller.isRegistered())
        assertEquals(0, registerCalls)
        assertEquals(CalendarAccessState.NEEDS_PERMISSION, controller.accessState.value)
    }

    @Test
    fun observer_registersOnceWhenGrantedAndUnregistersOnStop() {
        var registerCalls = 0
        var unregisterCalls = 0
        val controller = CalendarObserverController(
            context = null,
            permissionChecker = { true },
            rawRegisterOverride = { registerCalls++ },
            rawUnregisterOverride = { unregisterCalls++ },
        )

        assertTrue(controller.registerOnStart())
        assertTrue(controller.registerOnStart())
        assertTrue(controller.isRegistered())
        assertEquals(1, registerCalls)

        controller.unregisterOnStop()
        controller.unregisterOnStop()
        assertFalse(controller.isRegistered())
        assertEquals(1, unregisterCalls)
    }

    @Test
    fun observer_catchesSecurityExceptionAndUpdatesStateCleanly() {
        var registerCalls = 0
        var unregisterCalls = 0
        val controller = CalendarObserverController(
            context = null,
            permissionChecker = { true },
            rawRegisterOverride = {
                registerCalls++
                throw SecurityException("CalendarProvider2 denied")
            },
            rawUnregisterOverride = { unregisterCalls++ },
        )

        assertFalse(controller.registerOnStart())
        assertFalse(controller.isRegistered())
        assertEquals(1, registerCalls)
        assertEquals(0, unregisterCalls)
        assertEquals(CalendarAccessState.NEEDS_PERMISSION, controller.accessState.value)
    }

    @Test
    fun onPermissionResult_grantsAndRefreshesOrRevokesAndUnregisters() {
        var granted = false
        var registerCalls = 0
        var unregisterCalls = 0
        var refreshCalls = 0
        val controller = CalendarObserverController(
            context = null,
            onCalendarChanged = { refreshCalls++ },
            permissionChecker = { granted },
            rawRegisterOverride = { registerCalls++ },
            rawUnregisterOverride = { unregisterCalls++ },
        )

        // Permanently denied when rejected without rationale after prompt.
        controller.onPermissionResult(granted = false, shouldShowRationale = false)
        assertEquals(CalendarAccessState.PERMANENTLY_DENIED, controller.accessState.value)
        assertEquals(0, registerCalls)
        assertEquals(0, refreshCalls)

        // Granted immediately registers and refreshes.
        granted = true
        controller.onPermissionResult(granted = true, shouldShowRationale = false)
        assertEquals(CalendarAccessState.GRANTED, controller.accessState.value)
        assertTrue(controller.isRegistered())
        assertEquals(1, registerCalls)
        assertEquals(1, refreshCalls)

        // Revocation detected on refresh unregisters cleanly.
        granted = false
        val state = controller.refreshPermissionState(shouldShowRationale = true)
        assertEquals(CalendarAccessState.NEEDS_PERMISSION, state)
        assertFalse(controller.isRegistered())
        assertEquals(1, unregisterCalls)
    }

    @Test
    fun selfWriteGuard_suppressesWithinWindowAndAllowsAfterExpiry() {
        var now = 10_000L
        val guard = com.habitat.companion.feature.tasks.calendar.CalendarSelfWriteGuard(
            clockMs = { now },
            suppressWindowMs = 2_500L,
        )
        assertFalse(guard.shouldSuppressObserverEvent())

        guard.recordSelfWrite()
        assertTrue(guard.shouldSuppressObserverEvent())

        now = 12_500L
        assertTrue(guard.shouldSuppressObserverEvent())

        now = 12_501L
        assertFalse(guard.shouldSuppressObserverEvent())
    }
}

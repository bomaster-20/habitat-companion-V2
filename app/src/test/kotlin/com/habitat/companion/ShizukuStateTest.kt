package com.habitat.companion

import com.habitat.companion.core.shizuku.ShizukuStatus
import com.habitat.companion.core.shizuku.evaluateShizukuState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuStateTest {

    @Test
    fun notInstalled_whenNoPackageAndNoBinder() {
        val snap = evaluateShizukuState(
            packageInstalled = false,
            binderAlive = false,
            isPreV11 = false,
            permissionGranted = false,
            shouldShowRationale = false,
            permissionEverDenied = false,
            uid = -1,
            version = -1,
        )
        assertEquals(ShizukuStatus.NOT_INSTALLED, snap.status)
        assertFalse(snap.isReady)
        assertEquals("", snap.privilegeLabel)
    }

    @Test
    fun stopped_whenInstalledButBinderDown() {
        val snap = evaluateShizukuState(
            packageInstalled = true,
            binderAlive = false,
            isPreV11 = false,
            permissionGranted = false,
            shouldShowRationale = false,
            permissionEverDenied = false,
            uid = -1,
            version = -1,
        )
        assertEquals(ShizukuStatus.STOPPED, snap.status)
        assertFalse(snap.isReady)
    }

    @Test
    fun needsPermission_whenBinderAliveAndNeverDenied() {
        val snap = evaluateShizukuState(
            packageInstalled = true,
            binderAlive = true,
            isPreV11 = false,
            permissionGranted = false,
            shouldShowRationale = false,
            permissionEverDenied = false,
            uid = -1,
            version = 13,
        )
        assertEquals(ShizukuStatus.NEEDS_PERMISSION, snap.status)
        assertEquals(13, snap.version)
    }

    @Test
    fun deniedOpenShizuku_whenRationaleOrEverDeniedOrPreV11() {
        val rationale = evaluateShizukuState(
            packageInstalled = true,
            binderAlive = true,
            isPreV11 = false,
            permissionGranted = false,
            shouldShowRationale = true,
            permissionEverDenied = false,
            uid = -1,
            version = 13,
        )
        assertEquals(ShizukuStatus.DENIED_OPEN_SHIZUKU, rationale.status)

        val denied = evaluateShizukuState(
            packageInstalled = true,
            binderAlive = true,
            isPreV11 = false,
            permissionGranted = false,
            shouldShowRationale = false,
            permissionEverDenied = true,
            uid = -1,
            version = 13,
        )
        assertEquals(ShizukuStatus.DENIED_OPEN_SHIZUKU, denied.status)

        val preV11 = evaluateShizukuState(
            packageInstalled = true,
            binderAlive = true,
            isPreV11 = true,
            permissionGranted = true,
            shouldShowRationale = false,
            permissionEverDenied = false,
            uid = 0,
            version = 10,
        )
        assertEquals(ShizukuStatus.DENIED_OPEN_SHIZUKU, preV11.status)
        assertTrue(preV11.detail.contains("outdated"))
    }

    @Test
    fun ready_reportsRootShellAndSuiWithoutManagerPackage() {
        val root = evaluateShizukuState(
            packageInstalled = true,
            binderAlive = true,
            isPreV11 = false,
            permissionGranted = true,
            shouldShowRationale = false,
            permissionEverDenied = false,
            uid = 0,
            version = 13,
            isSui = false,
        )
        assertEquals(ShizukuStatus.READY, root.status)
        assertTrue(root.isReady)
        assertEquals("uid=0 (root)", root.privilegeLabel)
        assertTrue(root.detail.startsWith("Shizuku ready"))

        val shell = evaluateShizukuState(
            packageInstalled = true,
            binderAlive = true,
            isPreV11 = false,
            permissionGranted = true,
            shouldShowRationale = false,
            permissionEverDenied = false,
            uid = 2000,
            version = 13,
            isSui = false,
        )
        assertEquals(ShizukuStatus.READY, shell.status)
        assertEquals("uid=2000 (shell)", shell.privilegeLabel)

        val sui = evaluateShizukuState(
            packageInstalled = false,
            binderAlive = true,
            isPreV11 = false,
            permissionGranted = true,
            shouldShowRationale = false,
            permissionEverDenied = false,
            uid = 0,
            version = 13,
            isSui = true,
        )
        assertEquals(ShizukuStatus.READY, sui.status)
        assertTrue(sui.isSui)
        assertTrue(sui.detail.startsWith("Sui ready"))
    }
}

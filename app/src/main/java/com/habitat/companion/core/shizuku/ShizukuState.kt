package com.habitat.companion.core.shizuku

/**
 * Real Shizuku / Sui status tracked completely independently of Curbox (`CURBOX_API.md` exposes no Shizuku field).
 */
enum class ShizukuStatus {
    NOT_INSTALLED,
    STOPPED,
    NEEDS_PERMISSION,
    DENIED_OPEN_SHIZUKU,
    READY,
}

data class ShizukuSnapshot(
    val status: ShizukuStatus = ShizukuStatus.STOPPED,
    val packageInstalled: Boolean = false,
    val binderAlive: Boolean = false,
    val uid: Int = -1,
    val version: Int = -1,
    val isSui: Boolean = false,
    val detail: String = "Checking Shizuku…",
) {
    val isReady: Boolean get() = status == ShizukuStatus.READY
    val privilegeLabel: String
        get() = when {
            !isReady -> ""
            uid == 0 -> "uid=0 (root)"
            uid == 2000 -> "uid=2000 (shell)"
            uid >= 0 -> "uid=$uid"
            else -> "uid=unknown"
        }
}

/**
 * Pure state evaluation helper (unit-testable on the plain JVM without Android/Shizuku binder stubs).
 */
fun evaluateShizukuState(
    packageInstalled: Boolean,
    binderAlive: Boolean,
    isPreV11: Boolean,
    permissionGranted: Boolean,
    shouldShowRationale: Boolean,
    permissionEverDenied: Boolean,
    uid: Int,
    version: Int,
    isSui: Boolean = false,
): ShizukuSnapshot {
    // Sui can be active without the Shizuku manager app package installed.
    if (!binderAlive && !packageInstalled) {
        return ShizukuSnapshot(
            status = ShizukuStatus.NOT_INSTALLED,
            packageInstalled = false,
            binderAlive = false,
            detail = "Shizuku app not installed (and no Sui binder active)",
        )
    }
    if (!binderAlive) {
        return ShizukuSnapshot(
            status = ShizukuStatus.STOPPED,
            packageInstalled = packageInstalled,
            binderAlive = false,
            detail = "Shizuku is installed but not running — start it via Wireless Debugging or ADB",
        )
    }
    if (isPreV11) {
        return ShizukuSnapshot(
            status = ShizukuStatus.DENIED_OPEN_SHIZUKU,
            packageInstalled = packageInstalled,
            binderAlive = true,
            version = version,
            isSui = isSui,
            detail = "Shizuku v$version is outdated (v11+ required) — open Shizuku to update",
        )
    }
    if (permissionGranted) {
        val label = when {
            uid == 0 -> "uid=0 (root)"
            uid == 2000 -> "uid=2000 (shell)"
            uid >= 0 -> "uid=$uid"
            else -> "uid=?"
        }
        val runtime = if (isSui) "Sui" else "Shizuku"
        return ShizukuSnapshot(
            status = ShizukuStatus.READY,
            packageInstalled = packageInstalled,
            binderAlive = true,
            uid = uid,
            version = version,
            isSui = isSui,
            detail = "$runtime ready ($label · v$version)",
        )
    }
    if (shouldShowRationale || permissionEverDenied) {
        return ShizukuSnapshot(
            status = ShizukuStatus.DENIED_OPEN_SHIZUKU,
            packageInstalled = packageInstalled,
            binderAlive = true,
            version = version,
            isSui = isSui,
            detail = "Permission denied — open Shizuku to authorize Habitat Companion",
        )
    }
    return ShizukuSnapshot(
        status = ShizukuStatus.NEEDS_PERMISSION,
        packageInstalled = packageInstalled,
        binderAlive = true,
        version = version,
        isSui = isSui,
        detail = "Shizuku v$version running — tap Grant to authorize Habitat Companion",
    )
}

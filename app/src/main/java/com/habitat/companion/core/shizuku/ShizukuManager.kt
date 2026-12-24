package com.habitat.companion.core.shizuku

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.habitat.companion.core.diag.HabitatDiag
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

/**
 * Real official Shizuku-API 13.1.5 lifecycle & permission tracker.
 *
 * - Supports both Shizuku manager (`moe.shizuku.privileged.api`) and Sui (binder without manager APK).
 * - Uses sticky binder received/dead listeners and `OnRequestPermissionResultListener`.
 * - Zero deprecated `Shizuku.newProcess()` calls; privileged actions must bind a [ShizukuUserService].
 */
class ShizukuManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _snapshot = MutableStateFlow(ShizukuSnapshot())
    val snapshot: StateFlow<ShizukuSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var listenersRegistered = false

    @Volatile
    private var permissionRequestCodeSeed = DEFAULT_REQUEST_CODE

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        HabitatDiag.log("SHIZUKU", "onBinderReceived")
        refresh()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        HabitatDiag.log("SHIZUKU", "onBinderDead")
        refresh()
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        HabitatDiag.log("SHIZUKU", "onRequestPermissionResult code=$requestCode result=$grantResult")
        if (grantResult == PackageManager.PERMISSION_GRANTED) {
            prefs.edit().putBoolean(KEY_PERMISSION_DENIED, false).apply()
        } else {
            prefs.edit().putBoolean(KEY_PERMISSION_DENIED, true).apply()
        }
        refresh()
    }

    fun start() {
        if (!listenersRegistered) {
            try {
                Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
                Shizuku.addBinderDeadListener(binderDeadListener)
                Shizuku.addRequestPermissionResultListener(permissionResultListener)
                listenersRegistered = true
            } catch (t: Throwable) {
                HabitatDiag.log("SHIZUKU", "listener registration failed: ${t.javaClass.simpleName}: ${t.message}")
            }
        }
        refresh()
    }

    fun stop() {
        if (!listenersRegistered) return
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        } catch (t: Throwable) {
            HabitatDiag.log("SHIZUKU", "listener removal failed: ${t.javaClass.simpleName}: ${t.message}")
        }
        listenersRegistered = false
    }

    fun refresh(): ShizukuSnapshot {
        val packageInstalled = isPackageInstalled(SHIZUKU_PACKAGE)
        val binderAlive = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        val isPreV11 = binderAlive && try {
            Shizuku.isPreV11()
        } catch (_: Throwable) {
            false
        }
        val granted = binderAlive && !isPreV11 && try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
        val shouldShowRationale = binderAlive && !isPreV11 && !granted && try {
            Shizuku.shouldShowRequestPermissionRationale()
        } catch (_: Throwable) {
            false
        }
        val uid = if (binderAlive && !isPreV11 && granted) {
            try {
                Shizuku.getUid()
            } catch (_: Throwable) {
                -1
            }
        } else {
            -1
        }
        val version = if (binderAlive) {
            try {
                Shizuku.getVersion()
            } catch (_: Throwable) {
                -1
            }
        } else {
            -1
        }
        // When binder is alive without the Shizuku manager package installed, Sui is providing the binder.
        val isSui = binderAlive && !packageInstalled
        val deniedBefore = if (granted) {
            false
        } else {
            prefs.getBoolean(KEY_PERMISSION_DENIED, false)
        }

        val next = evaluateShizukuState(
            packageInstalled = packageInstalled,
            binderAlive = binderAlive,
            isPreV11 = isPreV11,
            permissionGranted = granted,
            shouldShowRationale = shouldShowRationale,
            permissionEverDenied = deniedBefore,
            uid = uid,
            version = version,
            isSui = isSui,
        )
        _snapshot.value = next
        return next
    }

    /**
     * Launches the official Shizuku runtime permission dialog.
     * Returns `false` if binder is not alive, outdated, or already permanently denied.
     */
    fun requestPermission(): Boolean {
        val current = refresh()
        if (current.status != ShizukuStatus.NEEDS_PERMISSION) return false
        return try {
            Shizuku.requestPermission(permissionRequestCodeSeed++)
            true
        } catch (t: Throwable) {
            HabitatDiag.log("SHIZUKU", "requestPermission failed: ${t.javaClass.simpleName}: ${t.message}")
            prefs.edit().putBoolean(KEY_PERMISSION_DENIED, true).apply()
            refresh()
            false
        }
    }

    /** Returns an Intent to open the Shizuku app if installed, otherwise `null`. */
    fun buildOpenShizukuIntent(): Intent? =
        appContext.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)

    private fun isPackageInstalled(packageName: String): Boolean = try {
        appContext.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    } catch (_: Throwable) {
        false
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val PREFS_NAME = "habitat_shizuku_prefs"
        private const val KEY_PERMISSION_DENIED = "permission_denied"
        private const val DEFAULT_REQUEST_CODE = 4201
    }
}

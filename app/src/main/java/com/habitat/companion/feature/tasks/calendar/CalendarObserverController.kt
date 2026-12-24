package com.habitat.companion.feature.tasks.calendar

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.habitat.companion.core.diag.HabitatDiag
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Permission-gated `CalendarContract` observer controller.
 *
 * Eliminates `CalendarProvider2` `SecurityException` spam:
 * - ALWAYS checks `READ_CALENDAR` permission before calling `registerContentObserver`.
 * - Registers at most once on `ON_START`; unregisters cleanly on `ON_STOP` or permission revoke.
 * - Catches `SecurityException` as defense-in-depth with zero retry spam.
 *
 * Test-only parameters [rawRegisterOverride] and [rawUnregisterOverride] allow plain-JVM unit
 * tests to verify registration lifecycle and idempotency without an Android `ContentResolver`;
 * production callers must leave both `null`.
 */
class CalendarObserverController(
    private val context: Context?,
    private val onCalendarChanged: () -> Unit = {},
    private val permissionChecker: () -> Boolean = {
        context != null &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CALENDAR,
            ) == PackageManager.PERMISSION_GRANTED
    },
    private val registerAction: (observer: ContentObserver, uris: List<Uri>) -> Unit = { observer, uris ->
        val ctx = checkNotNull(context)
        for (uri in uris) {
            ctx.contentResolver.registerContentObserver(uri, true, observer)
        }
    },
    private val unregisterAction: (observer: ContentObserver) -> Unit = { observer ->
        context?.contentResolver?.unregisterContentObserver(observer)
    },
    private val observedUris: List<Uri> = emptyList(),
    private val rawRegisterOverride: (() -> Unit)? = null,
    private val rawUnregisterOverride: (() -> Unit)? = null,
    val selfWriteGuard: CalendarSelfWriteGuard = CalendarSelfWriteGuard(),
) {
    private val prefs by lazy {
        context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _accessState = MutableStateFlow(
        evaluateCalendarAccessState(
            permissionGranted = permissionChecker(),
            hasRequestedBefore = prefs?.getBoolean(KEY_REQUESTED_ONCE, false) ?: false,
            shouldShowRationale = false,
        ),
    )
    val accessState: StateFlow<CalendarAccessState> = _accessState.asStateFlow()

    private val _lastChangeMs = MutableStateFlow(0L)
    val lastChangeMs: StateFlow<Long> = _lastChangeMs.asStateFlow()

    @Volatile
    private var observerRegistered = false

    @Volatile
    private var blockedBySecurityException = false

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private var debounceRunnable: Runnable? = null

    private val contentObserver: ContentObserver? by lazy {
        if (context == null && observedUris.isEmpty()) {
            null
        } else {
            object : ContentObserver(mainHandler) {
                override fun onChange(selfChange: Boolean) {
                    if (selfWriteGuard.shouldSuppressObserverEvent()) return
                    scheduleDebouncedRefresh()
                }
            }
        }
    }

    private val targetUris: List<Uri>
        get() = observedUris.ifEmpty {
            listOf(
                CalendarContract.Events.CONTENT_URI,
                CalendarContract.Instances.CONTENT_URI,
            )
        }

    private fun scheduleDebouncedRefresh() {
        debounceRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            if (selfWriteGuard.shouldSuppressObserverEvent()) return@Runnable
            _lastChangeMs.value = System.currentTimeMillis()
            onCalendarChanged()
        }
        debounceRunnable = r
        mainHandler.postDelayed(r, OBSERVER_DEBOUNCE_MS)
    }

    /** Call on `ON_START`. Registers once only when `READ_CALENDAR` is granted. */
    fun registerOnStart(): Boolean {
        if (!permissionChecker()) {
            unregisterOnStop()
            updateAccessState(granted = false, shouldShowRationale = false, markRequested = false)
            return false
        }
        if (observerRegistered) {
            updateAccessState(granted = true, shouldShowRationale = false, markRequested = false)
            return true
        }
        return try {
            if (rawRegisterOverride != null) {
                rawRegisterOverride.invoke()
            } else {
                val obs = contentObserver ?: return false
                registerAction(obs, targetUris)
            }
            observerRegistered = true
            blockedBySecurityException = false
            updateAccessState(granted = true, shouldShowRationale = false, markRequested = false)
            true
        } catch (se: SecurityException) {
            // Defense-in-depth: log once per denial and do NOT retry in a loop.
            if (!blockedBySecurityException) {
                HabitatDiag.log("CAL", "registerContentObserver SecurityException: ${se.message}")
            }
            blockedBySecurityException = true
            observerRegistered = false
            updateAccessState(granted = false, shouldShowRationale = false, markRequested = false)
            false
        } catch (t: Throwable) {
            HabitatDiag.log("CAL", "registerContentObserver failed: ${t.javaClass.simpleName}: ${t.message}")
            observerRegistered = false
            false
        }
    }

    /** Call on `ON_STOP` or permission revoke. Cancels pending debounce callbacks and unregisters cleanly. */
    fun unregisterOnStop() {
        if (context != null) {
            debounceRunnable?.let { mainHandler.removeCallbacks(it) }
            debounceRunnable = null
        }
        if (!observerRegistered) return
        try {
            if (rawUnregisterOverride != null) {
                rawUnregisterOverride.invoke()
            } else {
                val obs = contentObserver ?: return
                unregisterAction(obs)
            }
        } catch (se: SecurityException) {
            HabitatDiag.log("CAL", "unregisterContentObserver SecurityException: ${se.message}")
        } catch (t: Throwable) {
            HabitatDiag.log("CAL", "unregisterContentObserver failed: ${t.javaClass.simpleName}: ${t.message}")
        }
        observerRegistered = false
    }

    /** Call immediately after the `RequestPermission` ActivityResultLauncher returns. */
    fun onPermissionResult(granted: Boolean, shouldShowRationale: Boolean) {
        blockedBySecurityException = false
        updateAccessState(
            granted = granted,
            shouldShowRationale = shouldShowRationale,
            markRequested = true,
        )
        if (granted) {
            registerOnStart()
            onCalendarChanged()
        } else {
            unregisterOnStop()
        }
    }

    /** Re-evaluates permission state (e.g., returning from App Settings). */
    fun refreshPermissionState(shouldShowRationale: Boolean = false): CalendarAccessState {
        val granted = permissionChecker()
        val state = updateAccessState(
            granted = granted,
            shouldShowRationale = shouldShowRationale,
            markRequested = false,
        )
        if (granted && !observerRegistered) {
            registerOnStart()
            onCalendarChanged()
        } else if (!granted && observerRegistered) {
            unregisterOnStop()
        }
        return state
    }

    fun isRegistered(): Boolean = observerRegistered

    private fun updateAccessState(
        granted: Boolean,
        shouldShowRationale: Boolean,
        markRequested: Boolean,
    ): CalendarAccessState {
        val requestedBefore = if (markRequested) {
            prefs?.edit()?.putBoolean(KEY_REQUESTED_ONCE, true)?.apply()
            true
        } else {
            prefs?.getBoolean(KEY_REQUESTED_ONCE, false) ?: false
        }
        val next = evaluateCalendarAccessState(
            permissionGranted = granted,
            hasRequestedBefore = requestedBefore,
            shouldShowRationale = shouldShowRationale,
        )
        _accessState.value = next
        return next
    }

    companion object {
        private const val PREFS_NAME = "habitat_calendar_prefs"
        private const val KEY_REQUESTED_ONCE = "read_calendar_requested_once"
        private const val OBSERVER_DEBOUNCE_MS = 650L
    }
}

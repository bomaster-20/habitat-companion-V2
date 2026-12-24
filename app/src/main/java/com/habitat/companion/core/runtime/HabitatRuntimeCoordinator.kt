package com.habitat.companion.core.runtime

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.habitat.companion.core.diag.HabitatDiag
import com.habitat.companion.core.sync.SyncCoordinator
import com.habitat.companion.core.sync.SyncTransportKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Unified always-on lifecycle + connectivity coordinator owned by `AppContainer`.
 *
 * - On `ON_START`: invalidates stale Curbox probe TTL, re-binds Curbox, triggers debounced
 *   sync pull/flush if online, reconciles active Focus/Pass timers against wall clock.
 * - On network regain: flushes pending outbox with cooldown (zero request storms on flaky mobile data).
 * - On `ON_STOP`: pauses foreground-only loops while WorkManager & alarms stay armed.
 */
class HabitatRuntimeCoordinator(
    private val context: Context,
    private val ioScope: CoroutineScope,
    private val syncCoordinator: SyncCoordinator,
    private val onForegroundResume: () -> Unit,
    private val onBackgroundPause: () -> Unit,
) : DefaultLifecycleObserver {

    private val appContext = context.applicationContext
    private val registered = AtomicBoolean(false)
    private val lastNetworkFlushMs = AtomicLong(0L)
    private var networkFlushJob: Job? = null

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            scheduleNetworkRegainFlush()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            if (networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                scheduleNetworkRegainFlush()
            }
        }
    }

    fun start() {
        if (!registered.compareAndSet(false, true)) return
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        schedulePeriodicSync()
        registerNetworkCallbackSafely()
    }

    fun schedulePeriodicSync() {
        SyncWorker.schedulePeriodic(appContext)
    }

    private fun registerNetworkCallbackSafely() {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        try {
            cm.registerNetworkCallback(req, networkCallback)
        } catch (t: Throwable) {
            HabitatDiag.log("RUNTIME", "registerNetworkCallback failed: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        onForegroundResume()
        val transport = syncCoordinator.prefsStore.getTransport()
        if (transport != SyncTransportKind.UNSET && transport != SyncTransportKind.MANUAL_JSONL) {
            ioScope.launch {
                val now = System.currentTimeMillis()
                if (now - lastNetworkFlushMs.get() >= FOREGROUND_SYNC_COOLDOWN_MS) {
                    lastNetworkFlushMs.set(now)
                    syncCoordinator.syncNow()
                }
            }
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        networkFlushJob?.cancel()
        networkFlushJob = null
        onBackgroundPause()
    }

    private fun scheduleNetworkRegainFlush() {
        val transport = syncCoordinator.prefsStore.getTransport()
        if (transport == SyncTransportKind.UNSET || transport == SyncTransportKind.MANUAL_JSONL) return
        val now = System.currentTimeMillis()
        if (now - lastNetworkFlushMs.get() < NETWORK_COOLDOWN_MS) return
        networkFlushJob?.cancel()
        networkFlushJob = ioScope.launch {
            delay(1_500L)
            lastNetworkFlushMs.set(System.currentTimeMillis())
            syncCoordinator.syncNow()
        }
    }

    companion object {
        private const val NETWORK_COOLDOWN_MS = 15_000L
        private const val FOREGROUND_SYNC_COOLDOWN_MS = 10_000L
    }
}

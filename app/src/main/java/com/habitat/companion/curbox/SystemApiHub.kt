package com.habitat.companion.curbox

import com.habitat.companion.core.curbox.CurboxClient
import com.habitat.companion.core.curbox.CurboxFsmState
import com.habitat.companion.core.shizuku.ShizukuSnapshot
import com.habitat.companion.core.shizuku.ShizukuStatus
import com.habitat.companion.ui.state.CurboxConnectionState
import com.habitat.companion.ui.state.CurboxPingResult
import com.habitat.companion.ui.state.CurboxShizukuState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Semantic color tone for compact Curbox/Shizuku status pills in top chrome. */
enum class PillTone { OK, WARN, OFFLINE }

/** Coarse-grained Curbox IPC bridge posture projected from [CurboxFsmState] for UI diagnostics. */
enum class SystemBridgeState(val label: String) {
    CURBOX_MISSING("Curbox not installed"),
    NO_BIND_SERVICE("No api.BIND service"),
    OFFLINE("Curbox offline"),
    ERROR("IPC error"),
    BINDING("Binding…"),
    PERMISSION_NEEDED("Approval needed"),
    REQUESTING_PERMISSION("Awaiting approval…"),
    ACTIVE("Connected"),
}

/** Compact header indicator pairing independent Curbox and Shizuku status labels and tones. */
data class SystemApiPillState(
    val curboxShortLabel: String,
    val shizukuShortLabel: String,
    val curboxTone: PillTone,
    val shizukuTone: PillTone,
    val accessibleSummary: String,
)

/** Unified observable snapshot emitted by [SystemApiHub.snapshot] for Curbox IPC and Shizuku. */
data class SystemApiSnapshot(
    val connectionState: CurboxConnectionState = CurboxConnectionState.DISCONNECTED,
    val bridgeState: SystemBridgeState = SystemBridgeState.OFFLINE,
    val fsmState: CurboxFsmState = CurboxFsmState.DISCONNECTED,
    val apiVersion: Int = 0,
    val selectedPackage: String? = null,
    val curboxInstalled: Boolean = false,
    val curboxVersionName: String? = null,
    val flavorNotice: String? = null,
    val candidates: List<CurboxClient.CurboxInstallCandidate> = emptyList(),
    val bindServiceFound: Boolean = false,
    val isBinding: Boolean = false,
    val unlockConditionRegistered: Boolean = false,
    // Real Shizuku state tracked completely independently of Curbox
    val shizukuSnapshot: ShizukuSnapshot = ShizukuSnapshot(),
    val shizukuAppInstalled: Boolean = false,
    val shizukuState: CurboxShizukuState = CurboxShizukuState.UNKNOWN_OFFLINE,
    val listenerActive: Boolean = false,
    val lastPushEvent: String = "",
    val lastPushAtLabel: String = "",
    val lastPushAtMs: Long = 0L,
    val focusSummary: String = "",
    val lockedGroupsSummary: String = "",
    val lastPingResult: CurboxPingResult? = null,
    val errorMessage: String? = null,
    val statusDetail: String = CurboxConnectionState.DISCONNECTED.label,
    val recentEvents: List<String> = emptyList(),
)

/**
 * Single foreground-aware hub coordinating Curbox IPC FSM state, live `ICurboxListener`
 * push event streams, and completely independent Shizuku-API 13.1.5 state.
 */
class SystemApiHub(
    private val onRequestConnect: () -> Unit = {},
    private val onRequestForceReconnect: () -> Unit = {},
    private val onRequestTestPing: () -> Unit = {},
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val _snapshot = MutableStateFlow(SystemApiSnapshot())
    val snapshot: StateFlow<SystemApiSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var lastAutoBindAttemptMs: Long = 0L

    /** Called on app launch / `ProcessLifecycleOwner` ON_START. Deduplicated against live/binding states. */
    fun onAppForeground() {
        val snap = _snapshot.value
        if (snap.fsmState == CurboxFsmState.READY ||
            snap.fsmState == CurboxFsmState.CONNECTED_UNGRANTED ||
            snap.fsmState == CurboxFsmState.REQUESTING_PERMISSION ||
            snap.fsmState == CurboxFsmState.BINDING
        ) {
            return
        }
        val now = clockMs()
        if (now - lastAutoBindAttemptMs < AUTO_BIND_COOLDOWN_MS) {
            return
        }
        lastAutoBindAttemptMs = now
        appendEvent("FG", "Foreground probe triggered")
        onRequestConnect()
    }

    fun onAppBackground() {
        appendEvent("BG", "App moved to background")
    }

    fun retryBind() {
        lastAutoBindAttemptMs = clockMs()
        appendEvent("BIND", "Manual re-check requested")
        onRequestForceReconnect()
    }

    fun runTestPing() {
        appendEvent("PING", "Diagnostic ping started")
        onRequestTestPing()
    }

    fun updateShizuku(shizuku: ShizukuSnapshot) {
        val compatState = when (shizuku.status) {
            ShizukuStatus.READY -> CurboxShizukuState.ACTIVE_IN_CURBOX
            ShizukuStatus.NEEDS_PERMISSION, ShizukuStatus.DENIED_OPEN_SHIZUKU -> CurboxShizukuState.NOT_GRANTED_IN_CURBOX
            ShizukuStatus.NOT_INSTALLED, ShizukuStatus.STOPPED -> CurboxShizukuState.UNKNOWN_OFFLINE
        }
        _snapshot.update { cur ->
            cur.copy(
                shizukuSnapshot = shizuku,
                shizukuAppInstalled = shizuku.packageInstalled,
                shizukuState = compatState,
            )
        }
    }

    fun updateFromClient(
        connectionState: CurboxConnectionState,
        apiVersion: Int,
        isBinding: Boolean,
        shizukuAppInstalled: Boolean,
        shizukuState: CurboxShizukuState,
        listenerActive: Boolean,
        lastPingResult: CurboxPingResult?,
        errorMessage: String?,
        statusDetail: String,
        curboxInstalled: Boolean = _snapshot.value.curboxInstalled,
        curboxVersionName: String? = _snapshot.value.curboxVersionName,
        bindServiceFound: Boolean = _snapshot.value.bindServiceFound,
        focusSummary: String = _snapshot.value.focusSummary,
        lockedGroupsSummary: String = _snapshot.value.lockedGroupsSummary,
        fsmState: CurboxFsmState = _snapshot.value.fsmState,
        selectedPackage: String? = _snapshot.value.selectedPackage,
        flavorNotice: String? = _snapshot.value.flavorNotice,
        candidates: List<CurboxClient.CurboxInstallCandidate> = _snapshot.value.candidates,
        unlockConditionRegistered: Boolean = _snapshot.value.unlockConditionRegistered,
    ) {
        val derived = deriveBridgeState(
            connectionState = connectionState,
            isBinding = isBinding,
            curboxInstalled = curboxInstalled,
            bindServiceFound = bindServiceFound,
            errorMessage = errorMessage,
            fsmState = fsmState,
        )
        _snapshot.update { cur ->
            cur.copy(
                connectionState = connectionState,
                bridgeState = derived,
                fsmState = fsmState,
                apiVersion = apiVersion,
                selectedPackage = selectedPackage,
                curboxInstalled = curboxInstalled,
                curboxVersionName = curboxVersionName,
                flavorNotice = flavorNotice,
                candidates = candidates,
                bindServiceFound = bindServiceFound,
                isBinding = isBinding,
                unlockConditionRegistered = unlockConditionRegistered,
                shizukuAppInstalled = shizukuAppInstalled,
                shizukuState = shizukuState,
                listenerActive = listenerActive && connectionState == CurboxConnectionState.CONNECTED_V7,
                focusSummary = focusSummary,
                lockedGroupsSummary = lockedGroupsSummary,
                lastPingResult = lastPingResult ?: cur.lastPingResult,
                errorMessage = errorMessage,
                statusDetail = statusDetail,
            )
        }
    }

    fun recordPushEvent(what: String) {
        val now = clockMs()
        val timeLabel = formatClock(now)
        val clean = what.ifBlank { "state_changed" }
        HabitatDiag.log("HUB", "PUSH $clean")
        _snapshot.update { cur ->
            val line = "[$timeLabel] PUSH $clean"
            cur.copy(
                listenerActive = true,
                lastPushEvent = clean,
                lastPushAtLabel = timeLabel,
                lastPushAtMs = now,
                recentEvents = prependBounded(cur.recentEvents, line),
            )
        }
    }

    private fun appendEvent(tag: String, message: String) {
        val timeLabel = formatClock(clockMs())
        val line = "[$timeLabel] $tag $message"
        HabitatDiag.log("HUB", "$tag $message")
        _snapshot.update { cur ->
            cur.copy(recentEvents = prependBounded(cur.recentEvents, line))
        }
    }

    private fun prependBounded(existing: List<String>, line: String): List<String> {
        val nextSize = (existing.size + 1).coerceAtMost(MAX_RECENT_EVENTS)
        val out = ArrayList<String>(nextSize)
        out.add(line)
        val copyCount = nextSize - 1
        for (i in 0 until copyCount) {
            out.add(existing[i])
        }
        return out
    }

    private fun formatClock(ms: Long): String =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalTime().format(CLOCK_FMT)

    companion object {
        private const val AUTO_BIND_COOLDOWN_MS = 4_000L
        private val CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
        const val MAX_RECENT_EVENTS = 20

        fun deriveBridgeState(
            connectionState: CurboxConnectionState,
            isBinding: Boolean,
            curboxInstalled: Boolean,
            bindServiceFound: Boolean,
            errorMessage: String?,
            fsmState: CurboxFsmState = CurboxFsmState.DISCONNECTED,
        ): SystemBridgeState = when {
            fsmState == CurboxFsmState.REQUESTING_PERMISSION -> SystemBridgeState.REQUESTING_PERMISSION
            isBinding || fsmState == CurboxFsmState.BINDING -> SystemBridgeState.BINDING
            connectionState == CurboxConnectionState.CONNECTED_V7 || fsmState == CurboxFsmState.READY ->
                SystemBridgeState.ACTIVE
            connectionState == CurboxConnectionState.PERMISSION_NEEDED ||
                fsmState == CurboxFsmState.CONNECTED_UNGRANTED -> SystemBridgeState.PERMISSION_NEEDED
            !curboxInstalled && !bindServiceFound -> SystemBridgeState.CURBOX_MISSING
            curboxInstalled && !bindServiceFound -> SystemBridgeState.NO_BIND_SERVICE
            !errorMessage.isNullOrBlank() || fsmState == CurboxFsmState.ERROR -> SystemBridgeState.ERROR
            else -> SystemBridgeState.OFFLINE
        }

        fun humanStatusMessage(snapshot: SystemApiSnapshot): String = when (snapshot.bridgeState) {
            SystemBridgeState.CURBOX_MISSING -> "Curbox is not installed"
            SystemBridgeState.NO_BIND_SERVICE -> {
                val ver = snapshot.curboxVersionName?.let { " v$it" }.orEmpty()
                "Curbox$ver exposes no api.BIND service"
            }
            SystemBridgeState.BINDING -> "Binding to Curbox IPC (5s timeout)…"
            SystemBridgeState.REQUESTING_PERMISSION -> "Awaiting approval inside Curbox…"
            SystemBridgeState.PERMISSION_NEEDED ->
                "Curbox connected — tap Request Approval to grant Habitat Companion access"
            SystemBridgeState.ACTIVE ->
                "Connected to Curbox API v${snapshot.apiVersion}"
            SystemBridgeState.ERROR ->
                snapshot.errorMessage?.takeIf { it.isNotBlank() } ?: "Curbox IPC error"
            SystemBridgeState.OFFLINE ->
                snapshot.errorMessage?.takeIf { it.isNotBlank() } ?: "Curbox offline"
        }

        fun humanShizukuMessage(snapshot: SystemApiSnapshot): String {
            val sz = snapshot.shizukuSnapshot
            return when (sz.status) {
                ShizukuStatus.READY -> {
                    val runtime = if (sz.isSui) "Sui" else "Shizuku"
                    "$runtime READY (${sz.privilegeLabel})"
                }
                ShizukuStatus.NEEDS_PERMISSION -> "Needs permission — tap Grant"
                ShizukuStatus.DENIED_OPEN_SHIZUKU -> "Denied — open Shizuku to allow"
                ShizukuStatus.STOPPED -> "Stopped (installed)"
                ShizukuStatus.NOT_INSTALLED -> "Not installed"
            }
        }

        /**
         * Pure state-mapping helper for the always-visible `CB · SZ` top-bar status pill.
         * Drives `CB` from Curbox FSM and `SZ` independently from real Shizuku-API state.
         */
        fun computePillState(snapshot: SystemApiSnapshot): SystemApiPillState {
            val effectiveBridge = deriveBridgeState(
                connectionState = snapshot.connectionState,
                isBinding = snapshot.isBinding,
                curboxInstalled = snapshot.curboxInstalled,
                bindServiceFound = snapshot.bindServiceFound,
                errorMessage = snapshot.errorMessage,
                fsmState = snapshot.fsmState,
            )
            val cbTone = when (effectiveBridge) {
                SystemBridgeState.ACTIVE -> PillTone.OK
                SystemBridgeState.BINDING,
                SystemBridgeState.PERMISSION_NEEDED,
                SystemBridgeState.REQUESTING_PERMISSION -> PillTone.WARN
                else -> PillTone.OFFLINE
            }
            val cbLabel = when (effectiveBridge) {
                SystemBridgeState.BINDING -> "CB…"
                SystemBridgeState.PERMISSION_NEEDED,
                SystemBridgeState.REQUESTING_PERMISSION -> "CB!"
                else -> "CB"
            }

            val szTone = when (snapshot.shizukuSnapshot.status) {
                ShizukuStatus.READY -> PillTone.OK
                ShizukuStatus.NEEDS_PERMISSION,
                ShizukuStatus.DENIED_OPEN_SHIZUKU -> PillTone.WARN
                ShizukuStatus.STOPPED,
                ShizukuStatus.NOT_INSTALLED -> PillTone.OFFLINE
            }
            val szLabel = when (snapshot.shizukuSnapshot.status) {
                ShizukuStatus.READY -> "SZ"
                ShizukuStatus.NEEDS_PERMISSION,
                ShizukuStatus.DENIED_OPEN_SHIZUKU -> "SZ!"
                ShizukuStatus.STOPPED,
                ShizukuStatus.NOT_INSTALLED -> "SZ"
            }

            val cbDesc = humanStatusMessage(snapshot)
            val szDesc = humanShizukuMessage(snapshot)
            return SystemApiPillState(
                curboxShortLabel = cbLabel,
                shizukuShortLabel = szLabel,
                curboxTone = cbTone,
                shizukuTone = szTone,
                accessibleSummary = "System status: $cbDesc. Shizuku: $szDesc. Tap to open details.",
            )
        }
    }
}

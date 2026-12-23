package com.habitat.companion.ui.state.controllers

import com.habitat.companion.curbox.HabitatDiag
import com.habitat.companion.ui.state.CurboxBridge
import com.habitat.companion.ui.state.CurboxPingResult
import com.habitat.companion.ui.state.CurboxProfile
import com.habitat.companion.ui.state.CurboxStatusSnapshot
import com.habitat.companion.ui.state.NoOpCurboxBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Focused controller wrapping Curbox IPC bridge state, diagnostics, reconnects,
 * and developer console raw query/list calls.
 */
class SystemApiController(
    private val scope: CoroutineScope,
    private val curboxBridge: CurboxBridge = NoOpCurboxBridge,
    private val onStatusUpdated: (CurboxStatusSnapshot) -> Unit = {},
    private val onPingRecorded: (CurboxPingResult) -> Unit = {},
    private val onDiagLine: (String) -> Unit = {},
    private val onSnackbar: (String) -> Unit = {},
) {
    val statusFlow: StateFlow<CurboxStatusSnapshot> = curboxBridge.statusFlow

    private val _lastConsoleOutput = MutableStateFlow("")
    val lastConsoleOutput: StateFlow<String> = _lastConsoleOutput.asStateFlow()

    private val _consoleBusy = MutableStateFlow(false)
    val consoleBusy: StateFlow<Boolean> = _consoleBusy.asStateFlow()

    init {
        if (curboxBridge !== NoOpCurboxBridge) {
            scope.launch {
                curboxBridge.statusFlow.collect { snap ->
                    onStatusUpdated(snap)
                }
            }
        }
    }

    fun setProfile(profile: CurboxProfile): String {
        val msg = curboxBridge.setProfile(profile)
        HabitatDiag.log("CURBOX", "profile=${profile.id} -> $msg")
        onDiagLine("[CURBOX] profile=${profile.id}")
        return msg
    }

    fun reconnect(): String {
        val msg = curboxBridge.reconnect()
        HabitatDiag.log("BIND", "manual reconnect -> $msg")
        onDiagLine("[BIND] $msg")
        return msg
    }

    fun triggerBreakGlass(): String {
        val msg = curboxBridge.triggerBreakGlass()
        HabitatDiag.log("BREAK_GLASS", msg)
        onDiagLine("[BREAK_GLASS] $msg")
        return msg
    }

    fun runTestPing() {
        scope.launch {
            try {
                val res = curboxBridge.runTestPing()
                onPingRecorded(res)
                onDiagLine("[PING] ${res.summary}")
                onSnackbar(if (res.succeeded) "Curbox ping OK" else "Curbox ping: ${res.summary.take(52)}")
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val fallback = CurboxPingResult(
                    timestampLabel = formatTimeNow(),
                    succeeded = false,
                    summary = "Ping exception: ${t.javaClass.simpleName}",
                    rawDetails = t.message ?: t.toString(),
                )
                HabitatDiag.log("PING", "ERROR ${fallback.summary}: ${fallback.rawDetails}")
                onPingRecorded(fallback)
                onDiagLine("[PING] ERROR ${fallback.summary}")
                onSnackbar("Curbox ping failed: ${t.javaClass.simpleName}")
            }
        }
    }

    fun recordConsoleOutput(output: String) {
        _lastConsoleOutput.value = output
        HabitatDiag.log("CONSOLE", output.lineSequence().firstOrNull().orEmpty().take(160))
    }

    fun setConsoleBusy(busy: Boolean) {
        _consoleBusy.value = busy
    }

    fun formatTimeNow(): String = LocalTime.now().format(TIME_FMT)

    companion object {
        private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}

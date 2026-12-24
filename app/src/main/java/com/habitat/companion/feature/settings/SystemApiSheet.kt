package com.habitat.companion.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.curbox.CurboxFsmState
import com.habitat.companion.core.shizuku.ShizukuStatus
import com.habitat.companion.core.diag.HabitatDiag
import com.habitat.companion.core.curbox.PillTone
import com.habitat.companion.core.curbox.SystemApiHub
import com.habitat.companion.core.curbox.SystemApiSnapshot
import com.habitat.companion.core.curbox.SystemBridgeState
import kotlinx.coroutines.launch
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.HabitatTokens
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.habitatPress
import com.habitat.companion.ui.components.sheetShape
import com.habitat.companion.ui.state.CurboxConnectionState
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme

/**
 * Always-visible compact `CB · SZ` top-bar status pill backed by [SystemApiHub].
 * Reserving >= 48.dp interactive touch target while keeping visual chrome slim.
 */
@Composable
fun SystemApiStatusPill(
    snapshot: SystemApiSnapshot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val pill = remember(snapshot) { SystemApiHub.computePillState(snapshot) }
    val cbColor = when (pill.curboxTone) {
        PillTone.OK -> semantics.positive
        PillTone.WARN -> semantics.warning
        PillTone.OFFLINE -> semantics.mutedCaption
    }
    val szColor = when (pill.shizukuTone) {
        PillTone.OK -> semantics.positive
        PillTone.WARN -> semantics.warning
        PillTone.OFFLINE -> semantics.mutedCaption
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics { contentDescription = pill.accessibleSummary }
            .habitatPress(
                shape = CircleShape,
                backgroundColor = semantics.cardElevated.copy(alpha = 0.94f),
                border = BorderStroke(0.75.dp, semantics.subtleBorder),
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("system_api_status_pill"),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(cbColor),
            )
            Text(
                text = pill.curboxShortLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HabitatMono,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = "·",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = semantics.mutedCaption,
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(szColor),
            )
            Text(
                text = pill.shizukuShortLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HabitatMono,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Live diagnostic sheet opened from the always-visible `CB · SZ` top-bar pill.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SystemApiSheet(
    snapshot: SystemApiSnapshot,
    diagLogs: List<String>,
    onRetryBind: () -> Unit,
    onRunTestPing: () -> Unit,
    onDismiss: () -> Unit,
    onRawQuery: (suspend (String) -> String)? = null,
    onRawList: (suspend (String) -> String)? = null,
    onRequestCurboxApproval: () -> Unit = {},
    onOpenCurboxSettings: () -> Unit = {},
    onSelectCurboxPackage: (String) -> Unit = {},
    onToggleUnlockCondition: (Boolean) -> Unit = {},
    onGrantShizuku: () -> Unit = {},
    onOpenShizuku: () -> Unit = {},
) {
    val context = LocalContext.current
    val semantics = HabitatTheme.colors
    val frameCfg = LocalFrameConfig.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var consoleExpanded by remember { mutableStateOf(false) }
    var consoleOutput by remember { mutableStateOf("") }
    var consoleBusy by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = frameCfg.sheetShape(),
        containerColor = semantics.sheetContainer,
        dragHandle = { BottomSheetDefaults.DragHandle(color = semantics.mutedCaption.copy(alpha = 0.45f)) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "System API Hub",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Live Curbox IPC · ICurboxListener · Shizuku",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                        color = semantics.mutedCaption,
                    )
                }
                if (snapshot.isBinding) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // Curbox Status Card
            val cbColor = when {
                snapshot.isBinding -> semantics.warning
                snapshot.fsmState == CurboxFsmState.READY -> semantics.positive
                snapshot.fsmState == CurboxFsmState.CONNECTED_UNGRANTED ||
                    snapshot.fsmState == CurboxFsmState.REQUESTING_PERMISSION -> semantics.warning
                else -> semantics.danger
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                    .background(semantics.cardHighest)
                    .border(0.75.dp, semantics.subtleBorder, RoundedCornerShape(HabitatTokens.controlCorner))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = "CURBOX (CB): ${snapshot.bridgeState.label} · ${SystemApiHub.humanStatusMessage(snapshot)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                    color = cbColor,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!snapshot.selectedPackage.isNullOrBlank()) {
                    val verSuffix = snapshot.curboxVersionName?.let { " · v$it" }.orEmpty()
                    Text(
                        text = "PKG: ${snapshot.selectedPackage}$verSuffix",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                        color = semantics.mutedCaption,
                    )
                }
                if (snapshot.focusSummary.isNotBlank()) {
                    Text(
                        text = "FOCUS: ${snapshot.focusSummary}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (snapshot.lockedGroupsSummary.isNotBlank()) {
                    Text(
                        text = "LOCKED: ${snapshot.lockedGroupsSummary}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                        color = semantics.mutedCaption,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "LISTENER: ${
                        when {
                            snapshot.listenerActive && snapshot.lastPushEvent.isNotBlank() ->
                                "Active · last push ${snapshot.lastPushEvent} (${snapshot.lastPushAtLabel})"
                            snapshot.listenerActive -> "Active · awaiting pushes"
                            else -> "Inactive"
                        }
                    }",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                    color = if (snapshot.listenerActive) semantics.positive else semantics.mutedCaption,
                )
                if (!snapshot.errorMessage.isNullOrBlank()) {
                    Text(
                        text = snapshot.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.danger,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Gentle flavor note (e.g. Play Store vs F-Droid/GitHub) — never an error
            if (!snapshot.flavorNotice.isNullOrBlank()) {
                Text(
                    text = snapshot.flavorNotice,
                    style = MaterialTheme.typography.bodySmall,
                    color = semantics.mutedCaption,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                        .background(semantics.canvas)
                        .border(0.75.dp, semantics.subtleBorder, RoundedCornerShape(HabitatTokens.controlCorner))
                        .padding(10.dp),
                )
            }

            // Multi-install Curbox selector when more than one api.BIND installation is present
            if (snapshot.candidates.size > 1) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                        .background(semantics.cardHighest)
                        .border(0.75.dp, semantics.subtleBorder, RoundedCornerShape(HabitatTokens.controlCorner))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "CURBOX INSTALLATION",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                        color = semantics.mutedCaption,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        snapshot.candidates.forEach { candidate ->
                            val selected = candidate.packageName == snapshot.selectedPackage
                            HabitatPillButton(
                                onClick = { onSelectCurboxPackage(candidate.packageName) },
                                containerColor = if (selected) MaterialTheme.colorScheme.primary else semantics.canvas,
                                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                minHeight = 48.dp,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                val ver = candidate.versionName?.let { " ($it)" }.orEmpty()
                                Text("${candidate.label}$ver", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }

            if (snapshot.fsmState == CurboxFsmState.CONNECTED_UNGRANTED ||
                snapshot.fsmState == CurboxFsmState.REQUESTING_PERMISSION
            ) {
                HabitatPillButton(
                    onClick = onRequestCurboxApproval,
                    containerColor = semantics.warning.copy(alpha = 0.2f),
                    contentColor = semantics.warning,
                    minHeight = 48.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("system_api_approve_button"),
                ) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Request Approval", maxLines = 1, softWrap = false)
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HabitatPillButton(
                    onClick = onRetryBind,
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("system_api_retry_bind"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Re-check", maxLines = 1, softWrap = false)
                }
                HabitatPillButton(
                    onClick = onOpenCurboxSettings,
                    containerColor = semantics.cardHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("system_api_open_curbox_settings"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open Curbox API Settings", maxLines = 1, softWrap = false)
                }
                HabitatPillButton(
                    onClick = onRunTestPing,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("system_api_test_ping"),
                ) {
                    Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Run Test Ping", maxLines = 1, softWrap = false)
                }
            }

            // Optional Curbox Unlock Requirement Plugin toggle (when connected & granted)
            if (snapshot.fsmState == CurboxFsmState.READY) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                        .background(semantics.cardHighest)
                        .border(0.75.dp, semantics.subtleBorder, RoundedCornerShape(HabitatTokens.controlCorner))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Camera Proof Unlock Plugin",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (snapshot.unlockConditionRegistered) {
                                "Registered with Curbox as an unlock requirement"
                            } else {
                                "Not registered — tap to add Habitat photo proof"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    HabitatPillButton(
                        onClick = { onToggleUnlockCondition(!snapshot.unlockConditionRegistered) },
                        containerColor = if (snapshot.unlockConditionRegistered) semantics.cardHighest else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (snapshot.unlockConditionRegistered) semantics.danger else MaterialTheme.colorScheme.onPrimaryContainer,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("system_api_unlock_plugin_toggle"),
                    ) {
                        Text(
                            text = if (snapshot.unlockConditionRegistered) "Remove" else "Register",
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // Independent Official Shizuku-API 13.1.5 Card
            val sz = snapshot.shizukuSnapshot
            val szColor = when (sz.status) {
                ShizukuStatus.READY -> semantics.positive
                ShizukuStatus.NEEDS_PERMISSION,
                ShizukuStatus.DENIED_OPEN_SHIZUKU -> semantics.warning
                ShizukuStatus.STOPPED,
                ShizukuStatus.NOT_INSTALLED -> semantics.mutedCaption
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                    .background(semantics.cardHighest)
                    .border(0.75.dp, szColor.copy(alpha = 0.4f), RoundedCornerShape(HabitatTokens.controlCorner))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "SHIZUKU (SZ): ${SystemApiHub.humanShizukuMessage(snapshot)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                    color = szColor,
                )
                if (sz.binderAlive) {
                    val runtime = if (sz.isSui) "Sui" else "Shizuku"
                    val verLabel = if (sz.version >= 0) "v${sz.version}" else "unknown"
                    Text(
                        text = "$runtime API $verLabel · ${sz.privilegeLabel}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                        color = semantics.mutedCaption,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (sz.status == ShizukuStatus.NEEDS_PERMISSION) {
                        HabitatPillButton(
                            onClick = onGrantShizuku,
                            containerColor = semantics.warning.copy(alpha = 0.2f),
                            contentColor = semantics.warning,
                            minHeight = 48.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("system_api_shizuku_grant"),
                        ) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Grant", maxLines = 1, softWrap = false)
                        }
                    }
                    if (sz.packageInstalled) {
                        HabitatPillButton(
                            onClick = onOpenShizuku,
                            containerColor = semantics.canvas,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            minHeight = 48.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("system_api_open_shizuku"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open Shizuku", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            snapshot.lastPingResult?.let { ping ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                        .background(semantics.canvas)
                        .border(
                            0.75.dp,
                            if (ping.succeeded) semantics.positive.copy(alpha = 0.45f) else semantics.warning.copy(alpha = 0.45f),
                            RoundedCornerShape(HabitatTokens.controlCorner),
                        )
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = "LAST PING (${ping.timestampLabel}) · ${if (ping.succeeded) "OK" else "FAIL"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                        color = if (ping.succeeded) semantics.positive else semantics.warning,
                    )
                    Text(
                        text = ping.summary,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (ping.rawDetails.isNotBlank()) {
                        Text(
                            text = ping.rawDetails,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                            color = semantics.mutedCaption,
                        )
                    }
                }
            }

            // Collapsed Developer Console for raw read-only IPC queries
            if (onRawQuery != null || onRawList != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                        .background(semantics.canvas)
                        .border(0.75.dp, semantics.subtleBorder, RoundedCornerShape(HabitatTokens.controlCorner))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TextButton(
                        onClick = { consoleExpanded = !consoleExpanded },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("system_api_dev_console_toggle"),
                    ) {
                        Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Developer Console (Raw IPC)",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = if (consoleExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (consoleExpanded) "Collapse console" else "Expand console",
                        )
                    }
                    AnimatedVisibility(visible = consoleExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val runCall: (String, suspend () -> String) -> Unit = { label, call ->
                                    if (!consoleBusy) {
                                        consoleBusy = true
                                        scope.launch {
                                            val result = call()
                                            consoleOutput = "$label\n$result"
                                            consoleBusy = false
                                        }
                                    }
                                }
                                onRawList?.let { fn ->
                                    listOf("STATUS", "FOCUS_GROUPS", "APP_BLOCKER_GROUPS").forEach { key ->
                                        TextButton(
                                            onClick = { runCall("list($key)") { fn(key) } },
                                            enabled = !consoleBusy,
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Text("list($key)", style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono))
                                        }
                                    }
                                }
                                onRawQuery?.let { fn ->
                                    listOf("FOCUS_ACTIVE", "SCREENTIME_TODAY", "REELS_TODAY").forEach { key ->
                                        TextButton(
                                            onClick = { runCall("query($key)") { fn(key) } },
                                            enabled = !consoleBusy,
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Text("query($key)", style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono))
                                        }
                                    }
                                }
                            }
                            if (consoleBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            }
                            if (consoleOutput.isNotBlank()) {
                                Text(
                                    text = consoleOutput.take(1200),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(semantics.cardHighest)
                                        .padding(8.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Recent live hub & diag events (up to 20)
            val lines = remember(snapshot.recentEvents, diagLogs) {
                snapshot.recentEvents.ifEmpty { diagLogs }.take(SystemApiHub.MAX_RECENT_EVENTS)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                    .background(semantics.canvas)
                    .border(0.75.dp, semantics.subtleBorder, RoundedCornerShape(HabitatTokens.controlCorner))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "RECENT EVENTS (${lines.size}/${SystemApiHub.MAX_RECENT_EVENTS})",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                        color = semantics.mutedCaption,
                    )
                    TextButton(
                        onClick = {
                            val text = HabitatDiag.dumpText().ifBlank { lines.joinToString("\n") }
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Habitat Diagnostics", text))
                            Toast.makeText(context, "Diagnostics copied", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy Diag")
                    }
                }
                lines.forEach { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                        color = semantics.mutedCaption,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

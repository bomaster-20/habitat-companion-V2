package com.habitat.companion.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.sync.ActivePairingSession
import com.habitat.companion.core.sync.ConflictAuditKind
import com.habitat.companion.core.sync.ConflictAuditRecord
import com.habitat.companion.core.sync.DeviceHeartbeat
import com.habitat.companion.core.sync.LanDiscoveredPeer
import com.habitat.companion.core.sync.LanPairedPeer
import com.habitat.companion.core.sync.LanSyncSnapshot
import com.habitat.companion.core.sync.LanTransportState
import com.habitat.companion.core.sync.LocalCurboxGroupMap
import com.habitat.companion.core.sync.LocalCurboxGroupTarget
import com.habitat.companion.core.sync.LogicalLockTier
import com.habitat.companion.core.sync.PairingKeyVault
import com.habitat.companion.core.sync.PairingVaultBlob
import com.habitat.companion.core.sync.SyncCategoryToggles
import com.habitat.companion.core.sync.SyncTransportKind
import com.habitat.companion.core.runtime.OemBatteryHelper
import com.habitat.companion.ui.components.HabitatCard
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.SectionHeader
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val HEARTBEAT_TIME_FMT = SimpleDateFormat("MMM d · HH:mm", Locale.getDefault())

/**
 * First-run / transport picker showing strictly the 3 zero-cost sync options.
 */
@Composable
fun SyncTransportPickerSection(
    selected: SyncTransportKind,
    onSelect: (SyncTransportKind) -> Unit,
    driveNeedsAuth: Boolean,
    hasDriveToken: Boolean,
    safFolderUri: String?,
    onConnectDrive: () -> Unit,
    onPickSafFolder: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val choices = remember {
        listOf(
            SyncTransportKind.DRIVE_APPDATA,
            SyncTransportKind.SAF_FOLDER,
            SyncTransportKind.MANUAL_JSONL,
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(title = "SYNC TRANSPORT (100% FREE)")
        choices.forEach { kind ->
            val active = kind == selected
            HabitatCard(
                containerColor = if (active) MaterialTheme.colorScheme.primaryContainer else semantics.card,
                borderTint = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else null,
                contentPadding = PaddingValues(14.dp),
                onClick = { onSelect(kind) },
                modifier = Modifier.testTag("sync_transport_${kind.name.lowercase()}"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = when (kind) {
                            SyncTransportKind.DRIVE_APPDATA -> Icons.Rounded.CloudDone
                            SyncTransportKind.SAF_FOLDER -> Icons.Rounded.FolderOpen
                            else -> Icons.Rounded.UploadFile
                        },
                        contentDescription = null,
                        tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = kind.label,
                            style = HabitatTextTokens.RowTitle,
                            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = kind.subtitle,
                            style = HabitatTextTokens.RowSubtitle,
                            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f) else semantics.mutedCaption,
                        )
                    }
                    if (active) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (selected == SyncTransportKind.DRIVE_APPDATA) {
            HabitatCard(contentPadding = PaddingValues(12.dp)) {
                Text(
                    text = when {
                        driveNeedsAuth -> "Google Drive authorization needed. Tap to reconnect with drive.appdata scope."
                        hasDriveToken -> "Google Drive appDataFolder connected. Per-device immutable deltas sync automatically."
                        else -> "Connect your Google account once to enable private appDataFolder sync across Phone & Tablet."
                    },
                    style = HabitatTextTokens.RowSubtitle,
                    color = if (driveNeedsAuth) semantics.warning else semantics.mutedCaption,
                )
                Spacer(modifier = Modifier.height(8.dp))
                HabitatPillButton(
                    onClick = onConnectDrive,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drive_connect_button"),
                ) {
                    Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(if (hasDriveToken && !driveNeedsAuth) "Reconnect Drive" else "Connect Google Drive")
                }
            }
        }

        if (selected == SyncTransportKind.SAF_FOLDER) {
            HabitatCard(contentPadding = PaddingValues(12.dp)) {
                Text(
                    text = if (!safFolderUri.isNullOrBlank()) {
                        "Folder linked via SAF. SyncThing or Drive sync handles transport while Habitat merges delta files atomically."
                    } else {
                        "Pick a folder shared between your Galaxy S21 FE and Honor Pad 10 (e.g., via Syncthing)."
                    },
                    style = HabitatTextTokens.RowSubtitle,
                    color = semantics.mutedCaption,
                )
                Spacer(modifier = Modifier.height(8.dp))
                HabitatPillButton(
                    onClick = onPickSafFolder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("saf_pick_folder_button"),
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(if (!safFolderUri.isNullOrBlank()) "Change Synced Folder" else "Choose Synced Folder")
                }
            }
        }
    }
}

@Composable
fun RegisteredDevicesSection(
    localDeviceId: String,
    localDeviceLabel: String,
    localLamportClock: Long,
    devices: List<DeviceHeartbeat>,
) {
    val semantics = HabitatTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(title = "REGISTERED DEVICES")
        // Local device row
        HabitatCard(
            contentPadding = PaddingValues(12.dp),
            borderTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (localDeviceLabel.contains("pad", ignoreCase = true) ||
                        localDeviceLabel.contains("tab", ignoreCase = true)
                    ) Icons.Rounded.TabletAndroid else Icons.Rounded.PhoneAndroid,
                    contentDescription = localDeviceLabel,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$localDeviceLabel (This device)",
                        style = HabitatTextTokens.RowTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "id=${localDeviceId.take(8)} · clock=$localLamportClock",
                        style = HabitatTextTokens.MonoCaption,
                        color = semantics.mutedCaption,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(semantics.positive),
                )
            }
        }
        devices.filter { it.deviceId != localDeviceId }.forEach { dev ->
            val seen = remember(dev.lastSeenMs) {
                if (dev.lastSeenMs > 0L) HEARTBEAT_TIME_FMT.format(Date(dev.lastSeenMs)) else "Never"
            }
            HabitatCard(contentPadding = PaddingValues(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = if (dev.deviceLabel.contains("pad", ignoreCase = true) ||
                            dev.model.contains("pad", ignoreCase = true)
                        ) Icons.Rounded.TabletAndroid else Icons.Rounded.PhoneAndroid,
                        contentDescription = dev.deviceLabel,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dev.deviceLabel.ifBlank { dev.model },
                            style = HabitatTextTokens.RowTitle,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$seen · id=${dev.deviceId.take(8)} · clock=${dev.latestLamportClock}",
                            style = HabitatTextTokens.MonoCaption,
                            color = semantics.mutedCaption,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(semantics.positive),
                    )
                }
            }
        }
    }
}

@Composable
fun SyncCategoryTogglesSection(
    toggles: SyncCategoryToggles,
    onUpdate: (SyncCategoryToggles) -> Unit,
) {
    val semantics = HabitatTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionHeader(title = "WHAT SYNCS")
        HabitatCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ToggleRow("Ledger & Economy", "Append-only deduplicated events", toggles.ledger) {
                    onUpdate(toggles.copy(ledger = it))
                }
                ToggleRow("Agenda & Tasks", "Tasks, tombstones, completion state", toggles.agendaTasks) {
                    onUpdate(toggles.copy(agendaTasks = it))
                }
                ToggleRow("Lockdown & Time Bank", "Minutes, caps, and wall-clock unlocks", toggles.lockdown) {
                    onUpdate(toggles.copy(lockdown = it))
                }
                ToggleRow("Focus Sessions", "Wall-clock timer & mapped lock tier", toggles.focusSession) {
                    onUpdate(toggles.copy(focusSession = it))
                }
                ToggleRow("Theme & Appearance", "Converge preset, polarity & style (LWW)", toggles.appearancePrefs) {
                    onUpdate(toggles.copy(appearancePrefs = it))
                }
                ToggleRow("Proof Photos", "Content-addressed proof_<sha256>.jpg", toggles.proofPhotos) {
                    onUpdate(toggles.copy(proofPhotos = it))
                }
                if (toggles.proofPhotos) {
                    ToggleRow("Proof Photos on Wi-Fi only", "Recommended to save mobile data", toggles.wifiOnlyProofPhotos) {
                        onUpdate(toggles.copy(wifiOnlyProofPhotos = it))
                    }
                }
            }
        }
        HabitatCard(
            contentPadding = PaddingValues(12.dp),
            containerColor = semantics.cardElevated,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(
                    text = "Gemini API keys stay Keystore-encrypted per device and never sync automatically — use the one-time Pairing Vault below when transferring securely.",
                    style = HabitatTextTokens.RowSubtitle,
                    color = semantics.mutedCaption,
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val semantics = HabitatTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = HabitatTextTokens.RowTitle, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = HabitatTextTokens.RowSubtitle, color = semantics.mutedCaption)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
fun LocalCurboxGroupMapSection(
    groupMap: LocalCurboxGroupMap,
    onSave: (LocalCurboxGroupMap) -> Unit,
) {
    val semantics = HabitatTheme.colors
    var expanded by remember { mutableStateOf(false) }
    var activeTier by remember { mutableStateOf(LogicalLockTier.TIER_1) }
    val currentTarget = groupMap.mappings[activeTier.name] ?: LocalCurboxGroupTarget()
    var focusId by remember(activeTier, groupMap) { mutableStateOf(currentTarget.focusGroupId) }
    var appBlockerId by remember(activeTier, groupMap) { mutableStateOf(currentTarget.appBlockerGroupId) }
    var grayscaleId by remember(activeTier, groupMap) { mutableStateOf(currentTarget.grayscaleGroupId) }
    var keywordId by remember(activeTier, groupMap) { mutableStateOf(currentTarget.keywordGroupId) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(title = "LOCAL CURBOX GROUP MAP")
        HabitatCard(
            contentPadding = PaddingValues(14.dp),
            onClick = { expanded = !expanded },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (expanded) "Hide Tier Mappings" else "Map Tier 1 / Tier 2 to Local Curbox IDs",
                        style = HabitatTextTokens.RowTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Device-local only (${groupMap.mappings.size} tier(s) mapped). Falls back cleanly when a single group is mapped.",
                        style = HabitatTextTokens.RowSubtitle,
                        color = semantics.mutedCaption,
                    )
                }
                Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            if (expanded) {
                Spacer(modifier = Modifier.height(10.dp))
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LogicalLockTier.entries.filter { it != LogicalLockTier.NONE }.forEach { tier ->
                        val isSel = tier == activeTier
                        HabitatPillButton(
                            onClick = { activeTier = tier },
                            containerColor = if (isSel) MaterialTheme.colorScheme.primary else semantics.cardHighest,
                            contentColor = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text(tier.label, maxLines = 1, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = focusId,
                    onValueChange = { focusId = it },
                    label = { Text("Focus Group ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = appBlockerId,
                    onValueChange = { appBlockerId = it },
                    label = { Text("App Blocker Group ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = grayscaleId,
                    onValueChange = { grayscaleId = it },
                    label = { Text("Grayscale Group ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = keywordId,
                    onValueChange = { keywordId = it },
                    label = { Text("Keyword Group ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                HabitatPillButton(
                    onClick = {
                        onSave(
                            groupMap.withMapping(
                                activeTier,
                                LocalCurboxGroupTarget(
                                    focusGroupId = focusId.trim(),
                                    appBlockerGroupId = appBlockerId.trim(),
                                    grayscaleGroupId = grayscaleId.trim(),
                                    keywordGroupId = keywordId.trim(),
                                ),
                            ),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Save ${activeTier.label} Mapping")
                }
            }
        }
    }
}

@Composable
fun OemBatteryReliabilityCard(
    status: OemBatteryHelper.BatteryStatus,
    onOpenSettings: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(title = "BACKGROUND RELIABILITY (${status.oem.label.uppercase()})")
        HabitatCard(
            contentPadding = PaddingValues(14.dp),
            borderTint = if (status.ignoringBatteryOptimizations) null else semantics.warning.copy(alpha = 0.45f),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (status.ignoringBatteryOptimizations) Icons.Rounded.BatteryChargingFull else Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = if (status.ignoringBatteryOptimizations) semantics.positive else semantics.warning,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (status.ignoringBatteryOptimizations) "Battery Unrestricted" else "Battery Optimization Active",
                        style = HabitatTextTokens.RowTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = status.instructions,
                        style = HabitatTextTokens.RowSubtitle,
                        color = semantics.mutedCaption,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            HabitatPillButton(
                onClick = onOpenSettings,
                containerColor = semantics.cardHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_battery_settings_button"),
            ) {
                Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Open Battery Settings")
            }
        }
    }
}

/** Layer 1 Instant LAN Sync card (`_habitat-sync._tcp.`) with AES-256-GCM peer sync controls. */
@Composable
fun LanSyncSection(
    snapshot: LanSyncSnapshot,
    isSyncingLan: Boolean,
    onRefreshDiscovery: () -> Unit,
    onSyncPeer: (LanDiscoveredPeer) -> Unit,
    onUnpairPeer: (LanPairedPeer) -> Unit,
) {
    val semantics = HabitatTheme.colors
    val dotTint = when (snapshot.state) {
        LanTransportState.SYNCED, LanTransportState.PEERS_FOUND -> semantics.positive
        LanTransportState.DISCOVERING -> MaterialTheme.colorScheme.primary
        LanTransportState.ISOLATED_OR_UNAVAILABLE -> semantics.warning
        LanTransportState.NO_WIFI, LanTransportState.STOPPED -> semantics.mutedCaption
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(title = "INSTANT LAN SYNC (_habitat-sync._tcp.)")
        HabitatCard(contentPadding = PaddingValues(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Wifi,
                    contentDescription = "Wi-Fi LAN Sync",
                    tint = dotTint,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (snapshot.state) {
                            LanTransportState.PEERS_FOUND -> "Device(s) Ready on Same Wi-Fi"
                            LanTransportState.SYNCED -> "AES-256-GCM LAN Synced"
                            LanTransportState.DISCOVERING -> "Discovering Peers on Wi-Fi"
                            LanTransportState.ISOLATED_OR_UNAVAILABLE -> "AP / Client Isolation Fallback"
                            LanTransportState.NO_WIFI -> "Waiting for Wi-Fi"
                            LanTransportState.STOPPED -> "LAN Discovery Paused"
                        },
                        style = HabitatTextTokens.RowTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = snapshot.statusDetail,
                        style = HabitatTextTokens.RowSubtitle,
                        color = if (snapshot.state == LanTransportState.ISOLATED_OR_UNAVAILABLE) {
                            semantics.warning
                        } else {
                            semantics.mutedCaption
                        },
                    )
                }
                HabitatPillButton(
                    onClick = onRefreshDiscovery,
                    containerColor = semantics.cardHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("lan_refresh_button"),
                ) {
                    Text("Scan", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (snapshot.discoveredPeers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    snapshot.discoveredPeers.forEach { peer ->
                        HabitatCard(
                            containerColor = semantics.cardElevated,
                            contentPadding = PaddingValues(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = peer.deviceLabel,
                                        style = HabitatTextTokens.RowTitle,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${peer.host}:${peer.port} · ${if (peer.isPaired) "Paired (AES-256-GCM)" else "Not paired yet"}",
                                        style = HabitatTextTokens.MonoCaption,
                                        color = if (peer.isPaired) semantics.positive else semantics.warning,
                                    )
                                }
                                if (peer.isPaired) {
                                    HabitatPillButton(
                                        onClick = { onSyncPeer(peer) },
                                        enabled = !isSyncingLan,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("lan_sync_peer_${peer.deviceId.take(8)}"),
                                    ) {
                                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Text(if (isSyncingLan) "Syncing…" else "Sync LAN")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (snapshot.pairedPeers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                snapshot.pairedPeers.forEach { paired ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Paired: ${paired.peerLabel} (${paired.peerDeviceId.take(8)})",
                            style = HabitatTextTokens.MonoCaption,
                            color = semantics.mutedCaption,
                            modifier = Modifier.weight(1f),
                        )
                        HabitatPillButton(
                            onClick = { onUnpairPeer(paired) },
                            containerColor = semantics.cardHighest,
                            contentColor = MaterialTheme.colorScheme.error,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Icon(Icons.Rounded.LinkOff, contentDescription = "Unpair peer", modifier = Modifier.size(14.dp))
                            Text("Unpair", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Encrypted **Pairing-Code Key Vault** section:
 * - Sender generates an 8-char unambiguous code (PBKDF2-HMAC-SHA256 120k + AES-256-GCM, 5m TTL)
 *   to transfer Gemini BYOK key + LAN shared secret over LAN or one-time Drive AppData blob.
 * - Receiver enters code (max 5 attempts before lockout & code rotation) to decrypt straight into Keystore.
 */
@Composable
fun PairingVaultSection(
    hasLocalGeminiKey: Boolean,
    activeSession: ActivePairingSession?,
    discoveredPeers: List<LanDiscoveredPeer>,
    incomingLanVaults: List<PairingVaultBlob>,
    driveVaultBlobs: List<PairingVaultBlob>,
    pairingFeedback: String?,
    isBusy: Boolean,
    onCreateSession: (includeGeminiKey: Boolean) -> Unit,
    onSendSessionOverLan: (LanDiscoveredPeer, ActivePairingSession) -> Unit,
    onUploadSessionToDrive: (ActivePairingSession) -> Unit,
    onCancelSession: () -> Unit,
    onFetchDriveVaults: () -> Unit,
    onDecryptAndPair: (blob: PairingVaultBlob, enteredCode: String) -> Unit,
) {
    val semantics = HabitatTheme.colors
    var expanded by remember { mutableStateOf(false) }
    var includeGeminiKey by remember(hasLocalGeminiKey) { mutableStateOf(hasLocalGeminiKey) }
    var enteredCode by rememberSaveable { mutableStateOf("") }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(activeSession) {
        while (activeSession != null) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val allPendingVaults = remember(incomingLanVaults, driveVaultBlobs) {
        (incomingLanVaults + driveVaultBlobs).distinctBy { it.vaultId }.filterNot { it.isExpiredAt(nowMs) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(title = "PAIRING-CODE KEY VAULT")
        HabitatCard(
            contentPadding = PaddingValues(14.dp),
            onClick = { expanded = !expanded },
            modifier = Modifier.testTag("pairing_vault_card"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.VpnKey, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (expanded) "Hide Device Pairing & Key Transfer" else "Pair Devices & Transfer Gemini Key Securely",
                        style = HabitatTextTokens.RowTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = buildString {
                            append("PBKDF2-HMAC-SHA256 + AES-256-GCM · 5m TTL · 5-attempt lockout")
                            if (allPendingVaults.isNotEmpty()) append(" · ${allPendingVaults.size} incoming")
                        },
                        style = HabitatTextTokens.RowSubtitle,
                        color = if (allPendingVaults.isNotEmpty()) semantics.positive else semantics.mutedCaption,
                    )
                }
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(12.dp))
                pairingFeedback?.let { msg ->
                    HabitatCard(
                        containerColor = semantics.cardElevated,
                        contentPadding = PaddingValues(10.dp),
                    ) {
                        Text(
                            text = msg,
                            style = HabitatTextTokens.RowSubtitle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("pairing_vault_feedback"),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // --- Sender flow ---
                Text(
                    text = "SEND / PAIR THIS DEVICE",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = HabitatMono),
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (hasLocalGeminiKey) {
                    ToggleRow(
                        title = "Include Gemini API Key",
                        subtitle = "Encrypts Keystore API key alongside LAN session key",
                        checked = includeGeminiKey,
                        onCheckedChange = { includeGeminiKey = it },
                    )
                } else {
                    Text(
                        text = "No local Gemini key saved — creates an encrypted LAN pairing code.",
                        style = HabitatTextTokens.RowSubtitle,
                        color = semantics.mutedCaption,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                if (activeSession == null || activeSession.blob.isExpiredAt(nowMs)) {
                    HabitatPillButton(
                        onClick = { onCreateSession(hasLocalGeminiKey && includeGeminiKey) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("generate_pairing_code_button"),
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Generate One-Time Pairing Code")
                    }
                } else {
                    val remainingSec = (activeSession.remainingMsAt(nowMs) / 1000L).coerceAtLeast(0L)
                    val mm = remainingSec / 60L
                    val ss = remainingSec % 60L
                    HabitatCard(
                        containerColor = semantics.cardElevated,
                        borderTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Text(
                            text = PairingKeyVault.formatForDisplay(activeSession.pairingCode),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = HabitatMono,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("pairing_code_display"),
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "Expires in %02d:%02d · %s",
                                mm,
                                ss,
                                if (activeSession.includesGeminiKey) "Gemini + LAN key sealed" else "LAN key sealed",
                            ),
                            style = HabitatTextTokens.MonoCaption,
                            color = semantics.mutedCaption,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        discoveredPeers.forEach { peer ->
                            HabitatPillButton(
                                onClick = { onSendSessionOverLan(peer, activeSession) },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp)
                                    .testTag("send_vault_lan_button"),
                            ) {
                                Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Send via Wi-Fi LAN to ${peer.deviceLabel}")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HabitatPillButton(
                                onClick = { onUploadSessionToDrive(activeSession) },
                                enabled = !isBusy,
                                containerColor = semantics.cardHighest,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("upload_vault_drive_button"),
                            ) {
                                Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Drive Fallback")
                            }
                            HabitatPillButton(
                                onClick = onCancelSession,
                                containerColor = semantics.cardHighest,
                                contentColor = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("cancel_pairing_session_button"),
                            ) {
                                Text("Cancel")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // --- Receiver flow ---
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "RECEIVE ON THIS DEVICE",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = HabitatMono),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    HabitatPillButton(
                        onClick = onFetchDriveVaults,
                        enabled = !isBusy,
                        containerColor = semantics.cardHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("check_drive_vaults_button"),
                    ) {
                        Text("Check Drive Vault", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = enteredCode,
                    onValueChange = { enteredCode = it.uppercase().take(12) },
                    label = { Text("Enter 6–8 char Pairing Code") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pairing_code_input"),
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (allPendingVaults.isEmpty()) {
                    Text(
                        text = "No incoming vault received yet. Send over Wi-Fi LAN or tap Check Drive Vault.",
                        style = HabitatTextTokens.RowSubtitle,
                        color = semantics.mutedCaption,
                    )
                } else {
                    allPendingVaults.forEach { blob ->
                        HabitatCard(
                            containerColor = semantics.cardElevated,
                            contentPadding = PaddingValues(10.dp),
                        ) {
                            Text(
                                text = "From: ${blob.senderDeviceLabel.ifBlank { blob.senderDeviceId.take(8) }}",
                                style = HabitatTextTokens.RowTitle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Vault ${blob.vaultId.take(8)} · PBKDF2 ${blob.kdfIterations} iters",
                                style = HabitatTextTokens.MonoCaption,
                                color = semantics.mutedCaption,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            HabitatPillButton(
                                onClick = { onDecryptAndPair(blob, enteredCode) },
                                enabled = !isBusy && PairingKeyVault.normalizeCode(enteredCode).length >= PairingKeyVault.MIN_CODE_LENGTH,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("decrypt_pairing_vault_button"),
                            ) {
                                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Decrypt & Pair Device")
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Transparent expandable log showing Phase 3 6-layer conflict & anti-cheat resolutions. */
@Composable
fun ConflictAuditSection(
    records: List<ConflictAuditRecord>,
    onClear: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    var expanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(title = "CONFLICT & ANTI-CHEAT AUDIT LOG")
        HabitatCard(
            contentPadding = PaddingValues(14.dp),
            onClick = { expanded = !expanded },
            modifier = Modifier.testTag("conflict_audit_card"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = if (records.isEmpty()) semantics.positive else semantics.warning,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (records.isEmpty()) "Zero Conflict Clamps Recorded" else "${records.size} Resolver Action(s) Logged",
                        style = HabitatTextTokens.RowTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (expanded) "Tap to collapse audit history" else "Caps, clock-skew guards, tombstones & proof locks",
                        style = HabitatTextTokens.RowSubtitle,
                        color = semantics.mutedCaption,
                    )
                }
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(10.dp))
                if (records.isEmpty()) {
                    Text(
                        text = "All synced deltas merged cleanly within daily caps and wall-clock bounds.",
                        style = HabitatTextTokens.RowSubtitle,
                        color = semantics.mutedCaption,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        records.take(15).forEach { rec ->
                            val stamp = remember(rec.timestampMs) {
                                HEARTBEAT_TIME_FMT.format(Date(rec.timestampMs))
                            }
                            HabitatCard(
                                containerColor = semantics.cardElevated,
                                contentPadding = PaddingValues(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = rec.kind.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = HabitatMono,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = when (rec.kind) {
                                            ConflictAuditKind.PROOF_PRESERVED -> semantics.positive
                                            ConflictAuditKind.CLOCK_SKEW_CLAMPED,
                                            ConflictAuditKind.CAP_CLAMPED,
                                            ConflictAuditKind.WINDOW_CLAMPED,
                                            ConflictAuditKind.OVERDRAFT_CLAMPED -> semantics.warning
                                            ConflictAuditKind.TOMBSTONE_WON -> MaterialTheme.colorScheme.primary
                                        },
                                    )
                                    Text(
                                        text = stamp,
                                        style = HabitatTextTokens.MonoCaption,
                                        color = semantics.mutedCaption,
                                    )
                                }
                                Text(
                                    text = rec.summary,
                                    style = HabitatTextTokens.RowSubtitle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    HabitatPillButton(
                        onClick = onClear,
                        containerColor = semantics.cardHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clear_conflict_audit_button"),
                    ) {
                        Text("Clear Audit Log")
                    }
                }
            }
        }
    }
}

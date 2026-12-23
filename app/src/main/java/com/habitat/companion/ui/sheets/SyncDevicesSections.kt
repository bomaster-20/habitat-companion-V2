package com.habitat.companion.ui.sheets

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.data.sync.DeviceHeartbeat
import com.habitat.companion.data.sync.LocalCurboxGroupMap
import com.habitat.companion.data.sync.LocalCurboxGroupTarget
import com.habitat.companion.data.sync.LogicalLockTier
import com.habitat.companion.data.sync.SyncCategoryToggles
import com.habitat.companion.data.sync.SyncTransportKind
import com.habitat.companion.runtime.OemBatteryHelper
import com.habitat.companion.ui.components.HabitatCard
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.SectionHeader
import com.habitat.companion.ui.theme.HabitatMono
import com.habitat.companion.ui.theme.HabitatTextTokens
import com.habitat.companion.ui.theme.HabitatTheme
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
                ToggleRow("Focus Sessions", "Wall-clock timer & mapped lock tier", toggles.focusSession) {
                    onUpdate(toggles.copy(focusSession = it))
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
                    text = "Gemini API keys stay Keystore-encrypted per device and are never synced or backed up.",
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
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = HabitatTextTokens.RowTitle, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = HabitatTextTokens.RowSubtitle, color = semantics.mutedCaption)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun LocalCurboxGroupMapSection(
    groupMap: LocalCurboxGroupMap,
    onSave: (LocalCurboxGroupMap) -> Unit,
) {
    val semantics = HabitatTheme.colors
    var expanded by remember { mutableStateOf(false) }
    var activeTier by remember { mutableStateOf(LogicalLockTier.SOCIAL) }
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
                        text = if (expanded) "Hide Tier Mappings" else "Map Synced Focus Tiers to Local Curbox IDs",
                        style = HabitatTextTokens.RowTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Device-local only (${groupMap.mappings.size} tier(s) mapped). Uses verified START_FOCUS / STOP_FOCUS / SET_*_GROUP commands.",
                        style = HabitatTextTokens.RowSubtitle,
                        color = semantics.mutedCaption,
                    )
                }
                Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            if (expanded) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LogicalLockTier.entries.filter { it != LogicalLockTier.NONE }.forEach { tier ->
                        val isSel = tier == activeTier
                        HabitatPillButton(
                            onClick = { activeTier = tier },
                            containerColor = if (isSel) MaterialTheme.colorScheme.primary else semantics.cardHighest,
                            contentColor = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(tier.label.take(6), maxLines = 1, style = MaterialTheme.typography.labelSmall)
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

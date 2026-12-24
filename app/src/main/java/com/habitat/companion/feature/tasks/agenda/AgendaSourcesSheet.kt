package com.habitat.companion.feature.tasks.agenda

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import com.habitat.companion.feature.tasks.calendar.CalendarAccessState
import com.habitat.companion.feature.tasks.calendar.CalendarCompletionBehavior
import com.habitat.companion.feature.tasks.SigningInfoHelper
import com.habitat.companion.ui.components.HabitatCard
import com.habitat.companion.feature.tasks.AndroidCalendarRepository
import com.habitat.companion.feature.tasks.CalendarChannel
import com.habitat.companion.feature.tasks.CalendarRole
import com.habitat.companion.feature.tasks.GoogleTasksConnectionStatus
import com.habitat.companion.feature.tasks.maskAccountEmail
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme

/**
 * Crystal-clear 3-card Sources sheet:
 * 1. Phone Calendar (read + optional opt-in write)
 * 2. Google Tasks (OAuth + live APK SHA-1 setup card + non-destructive disconnect)
 * 3. Local Habitat Tasks (always ON, 100% offline)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AgendaSourcesSheet(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    onConnectGoogleTasks: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findHostActivity() }
    val semantics = HabitatTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val calSnap = state.calendarSnapshot
    val google = state.unifiedTasksSnapshot.googleState

    val liveSha1 = remember(context) {
        SigningInfoHelper.getInstalledSigningSha1(context) ?: "Unavailable on this build"
    }

    var searchQuery by remember { mutableStateOf("") }
    var showRevokeAllDialog by remember { mutableStateOf(false) }

    val dualPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val readGranted = result[Manifest.permission.READ_CALENDAR] ?: viewModel.hasCalendarReadPermission()
        val writeGranted = result[Manifest.permission.WRITE_CALENDAR] ?: viewModel.hasCalendarWritePermission()
        val readRationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.READ_CALENDAR)
        } ?: false
        val writeRationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.WRITE_CALENDAR)
        } ?: false
        viewModel.onCalendarDualPermissionResult(
            readGranted = readGranted,
            readShouldShowRationale = readRationale,
            writeGranted = writeGranted,
            writeShouldShowRationale = writeRationale,
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sources",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Choose what appears in Agenda & Home Focus.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("sources_close_button")) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Sources")
                }
            }

            // 1. PHONE CALENDAR CARD
            val readGranted = viewModel.hasCalendarReadPermission()
            val readPermanentlyDenied = state.calendarAccessState == CalendarAccessState.PERMANENTLY_DENIED
            val enabledCalCount = calSnap.channels.count { it.enabled }
            val calPillText = when {
                !readGranted && readPermanentlyDenied -> "Permission Blocked"
                !readGranted -> "Permission Needed"
                calSnap.channels.isEmpty() -> "0 Calendars Found"
                else -> "Connected ($enabledCalCount calendars)"
            }
            val calPillOk = readGranted && enabledCalCount > 0

            HabitatCard(contentPadding = PaddingValues(14.dp)) {
                SourceCardHeader(
                    icon = Icons.Rounded.CalendarMonth,
                    title = "Phone Calendar",
                    subtitle = "Read-only events from Android's Calendar app",
                    pillText = calPillText,
                    pillPositive = calPillOk,
                )
                Spacer(Modifier.height(10.dp))

                if (!readGranted) {
                    Button(
                        onClick = {
                            if (readPermanentlyDenied) {
                                openAppPermissionSettings(context)
                            } else {
                                dualPermLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.READ_CALENDAR,
                                        Manifest.permission.WRITE_CALENDAR,
                                    ),
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sources_allow_calendar_button"),
                    ) {
                        Text(if (readPermanentlyDenied) "Open App Settings" else "Allow Calendar Access")
                    }
                } else {
                    // Sync window chips
                    Text(
                        text = "Sync window",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantics.mutedCaption,
                    )
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (days in AndroidCalendarRepository.ALLOWED_SYNC_WINDOWS) {
                            FilterChip(
                                selected = calSnap.syncWindowDays == days,
                                onClick = { viewModel.setCalendarSyncWindowDays(days) },
                                label = { Text(AndroidCalendarRepository.windowLabel(days)) },
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Hide all-day events", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = calSnap.filterHideAllDay,
                            onCheckedChange = { viewModel.toggleCalendarFilter("hideAllDay", it) },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Hide holidays", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = calSnap.filterHideHolidays,
                            onCheckedChange = { viewModel.toggleCalendarFilter("hideHolidays", it) },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hide account emails", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "Masks email addresses for screenshots & demos.",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.mutedCaption,
                            )
                        }
                        Switch(
                            checked = calSnap.hideAccountEmails,
                            onCheckedChange = { viewModel.toggleCalendarFilter("hideAccountEmails", it) },
                            modifier = Modifier.testTag("sources_hide_emails_switch"),
                        )
                    }

                    if (calSnap.channels.size > 4) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search calendars") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    val filteredChannels = remember(calSnap.channels, searchQuery) {
                        if (searchQuery.isBlank()) calSnap.channels
                        else calSnap.channels.filter {
                            it.name.contains(searchQuery, ignoreCase = true) ||
                                it.accountName.contains(searchQuery, ignoreCase = true)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    for (channel in filteredChannels) {
                        CalendarSourceRow(
                            channel = channel,
                            hideEmails = calSnap.hideAccountEmails,
                            onToggle = { viewModel.toggleCalendarChannelEnabled(channel.id) },
                            onChangeRole = { role -> viewModel.setCalendarChannelRole(channel.id, role) },
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val writeGranted = viewModel.hasCalendarWritePermission()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Allow writing tasks to Calendar",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    )
                                    Text(
                                        text = if (writeGranted) {
                                            "Opt-in per task when adding or editing."
                                        } else {
                                            "Optional write permission not granted (read-only mode)."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = semantics.mutedCaption,
                                    )
                                }
                                if (writeGranted) {
                                    Switch(
                                        checked = calSnap.writeTasksToCalendar,
                                        onCheckedChange = { viewModel.toggleCalendarFilter("writeTasksToCalendar", it) },
                                    )
                                } else {
                                    TextButton(
                                        onClick = {
                                            dualPermLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.READ_CALENDAR,
                                                    Manifest.permission.WRITE_CALENDAR,
                                                ),
                                            )
                                        },
                                    ) {
                                        Text("Allow")
                                    }
                                }
                            }

                            if (writeGranted && calSnap.writeTasksToCalendar && calSnap.writableChannels.isNotEmpty()) {
                                DefaultWriteCalendarDropdown(
                                    writableChannels = calSnap.writableChannels,
                                    selectedKey = calSnap.resolvedDefaultWriteChannel?.stableKey.orEmpty(),
                                    onSelect = { viewModel.setDefaultWriteCalendarKey(it) },
                                )
                                CompletionBehaviorDropdown(
                                    selected = calSnap.completionBehavior,
                                    onSelect = { viewModel.setCalendarCompletionBehavior(it) },
                                )
                            }
                        }
                    }
                }
            }

            // 2. GOOGLE TASKS CARD
            val gPillText = when (google.status) {
                GoogleTasksConnectionStatus.CONNECTED ->
                    if (google.accountLabel.isNotBlank()) "Connected (${maskAccountEmail(google.accountLabel, calSnap.hideAccountEmails)})" else "Connected"
                GoogleTasksConnectionStatus.OAUTH_SETUP_NEEDED -> "OAuth Setup Needed"
                GoogleTasksConnectionStatus.OFFLINE -> "Offline"
                GoogleTasksConnectionStatus.TOKEN_EXPIRED -> "Token Expired"
                GoogleTasksConnectionStatus.NOT_CONNECTED -> "Not Connected"
            }

            HabitatCard(contentPadding = PaddingValues(14.dp)) {
                SourceCardHeader(
                    icon = Icons.Rounded.CheckCircle,
                    title = "Google Tasks",
                    subtitle = "Two-way checkable tasks from your Google account",
                    pillText = gPillText,
                    pillPositive = google.status == GoogleTasksConnectionStatus.CONNECTED && google.connected,
                )
                Spacer(Modifier.height(10.dp))

                if (google.status == GoogleTasksConnectionStatus.OAUTH_SETUP_NEEDED || google.needsOAuthSetup) {
                    OAuthSetupGuideCard(
                        packageName = context.packageName,
                        sha1 = liveSha1,
                        onCopySha1 = {
                            val cm = context.getSystemService(ClipboardManager::class.java)
                            cm?.setPrimaryClip(ClipData.newPlainText("APK SHA-1", liveSha1))
                            viewModel.emitSnackbar("SHA-1 copied to clipboard")
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                }

                if (!google.connected || google.status == GoogleTasksConnectionStatus.TOKEN_EXPIRED) {
                    Button(
                        onClick = onConnectGoogleTasks,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sources_connect_google_tasks_button"),
                    ) {
                        Text(
                            if (google.status == GoogleTasksConnectionStatus.TOKEN_EXPIRED) {
                                "Reconnect Google Tasks"
                            } else {
                                "Connect Google Tasks"
                            },
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (google.lastSyncedLabel.isNotBlank()) {
                                "Last synced ${google.lastSyncedLabel}"
                            } else {
                                google.statusMessage
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = semantics.mutedCaption,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = { viewModel.syncGoogleTasksNow() },
                            enabled = !google.isSyncing,
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (google.isSyncing) "Syncing…" else "Sync Now")
                        }
                    }

                    if (google.taskLists.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        for (list in google.taskLists) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.toggleGoogleTaskListSelection(list.id) }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = list.selected,
                                    onCheckedChange = { viewModel.toggleGoogleTaskListSelection(list.id) },
                                )
                                Text(
                                    text = list.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.disconnectGoogleTasks() },
                            modifier = Modifier.testTag("sources_disconnect_google_tasks_button"),
                        ) {
                            Text("Disconnect Tasks")
                        }
                        TextButton(onClick = { showRevokeAllDialog = true }) {
                            Text("Revoke all Google permissions", color = semantics.danger)
                        }
                    }
                }
            }

            // 3. LOCAL HABITAT TASKS CARD
            HabitatCard(contentPadding = PaddingValues(14.dp)) {
                SourceCardHeader(
                    icon = Icons.Rounded.OfflinePin,
                    title = "Local Habitat Tasks",
                    subtitle = "Private tasks stored on this device (and synced via Habitat Sync if enabled).",
                    pillText = "Always ON",
                    pillPositive = true,
                )
            }
        }
    }

    if (showRevokeAllDialog) {
        AlertDialog(
            onDismissRequest = { showRevokeAllDialog = false },
            title = { Text("Revoke all Google permissions?") },
            text = {
                Text("This clears ALL Google authorizations granted to Habitat Companion, including Google Drive sync if enabled.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRevokeAllDialog = false
                        viewModel.disconnectGoogleTasks()
                        runCatching {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://myaccount.google.com/permissions"),
                            )
                            context.startActivity(intent)
                        }
                        viewModel.emitSnackbar("Local Google Tasks session cleared. Revoke app access in Google Account settings to wipe all scopes.")
                    },
                ) {
                    Text("Disconnect & Continue", color = semantics.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRevokeAllDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SourceCardHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    pillText: String,
    pillPositive: Boolean,
) {
    val semantics = HabitatTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (pillPositive) MaterialTheme.colorScheme.primary else semantics.warning,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(22.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = semantics.mutedCaption,
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (pillPositive) semantics.positiveContainer else semantics.warningContainer,
            ) {
                Text(
                    text = pillText,
                    style = HabitatTextTokens.MonoCaption.copy(fontWeight = FontWeight.SemiBold),
                    color = if (pillPositive) semantics.onPositiveContainer else semantics.onWarningContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun CalendarSourceRow(
    channel: CalendarChannel,
    hideEmails: Boolean,
    onToggle: () -> Unit,
    onChangeRole: (CalendarRole) -> Unit,
) {
    val semantics = HabitatTheme.colors
    var roleExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(Color(channel.colorHex)),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = channel.name,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    if (channel.accountName.isNotBlank()) append(maskAccountEmail(channel.accountName, hideEmails)).append(" · ")
                    append("${channel.eventCountInWindow} events")
                    if (channel.isHoliday) append(" · Holiday")
                },
                style = MaterialTheme.typography.bodySmall,
                color = semantics.mutedCaption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { roleExpanded = true },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = channel.role.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Change tag", modifier = Modifier.size(14.dp))
                }
            }
            DropdownMenu(expanded = roleExpanded, onDismissRequest = { roleExpanded = false }) {
                listOf(
                    CalendarRole.DEEP_STUDY,
                    CalendarRole.MANDATORY_CLASS,
                    CalendarRole.PERSONAL,
                    CalendarRole.IGNORE,
                ).forEach { tag ->
                    DropdownMenuItem(
                        text = { Text(tag.label) },
                        onClick = {
                            roleExpanded = false
                            onChangeRole(tag)
                        },
                    )
                }
            }
        }
        Switch(checked = channel.enabled, onCheckedChange = { onToggle() })
    }
}

@Composable
private fun DefaultWriteCalendarDropdown(
    writableChannels: List<CalendarChannel>,
    selectedKey: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val active = writableChannels.firstOrNull { it.stableKey == selectedKey } ?: writableChannels.first()
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Color(active.colorHex)),
            )
            Spacer(Modifier.width(8.dp))
            Text("Default Write: ${active.name}", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (ch in writableChannels) {
                DropdownMenuItem(
                    text = { Text("${ch.name} (${ch.accountName.ifBlank { "Device" }})") },
                    onClick = {
                        expanded = false
                        onSelect(ch.stableKey)
                    },
                )
            }
        }
    }
}

@Composable
private fun CompletionBehaviorDropdown(
    selected: CalendarCompletionBehavior,
    onSelect: (CalendarCompletionBehavior) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "When a task completes: ${selected.label}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            CalendarCompletionBehavior.entries.forEach { behavior ->
                DropdownMenuItem(
                    text = { Text(behavior.label) },
                    onClick = {
                        expanded = false
                        onSelect(behavior)
                    },
                )
            }
        }
    }
}

@Composable
private fun OAuthSetupGuideCard(
    packageName: String,
    sha1: String,
    onCopySha1: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, semantics.warning.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .background(semantics.warningContainer.copy(alpha = 0.5f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = semantics.warning, modifier = Modifier.size(18.dp))
            Text(
                text = "Google Tasks OAuth Setup (3 steps)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = "1. Package name: $packageName",
            style = HabitatTextTokens.MonoCaption,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "2. Live APK signing SHA-1:",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = sha1,
                style = HabitatTextTokens.MonoCaption,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onCopySha1, modifier = Modifier.testTag("sources_copy_sha1_button")) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy SHA-1", modifier = Modifier.size(18.dp))
            }
        }
        Text(
            text = "3. Enable Google Tasks API in Google Cloud Console (free, no card) and add your Gmail under OAuth consent screen → Test users.",
            style = MaterialTheme.typography.bodySmall,
            color = semantics.mutedCaption,
        )
    }
}

internal fun openAppPermissionSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    )
    runCatching { context.startActivity(intent) }
}

internal fun Context.findHostActivity(): Activity? {
    var cur: Context? = this
    while (cur is android.content.ContextWrapper) {
        if (cur is Activity) return cur
        cur = cur.baseContext
    }
    return null
}

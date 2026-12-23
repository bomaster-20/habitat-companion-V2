package com.habitat.companion.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.calendar.CalendarAccessState
import com.habitat.companion.ui.components.HabitatCard
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.SwitchRow
import com.habitat.companion.ui.components.habitatPress
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.CalendarLinkStatus
import com.habitat.companion.ui.state.CalendarRole
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.theme.BossThemeProfiles
import com.habitat.companion.ui.theme.HabitatMono
import com.habitat.companion.ui.theme.HabitatTheme

/**
 * Slice 3B: Real read-only CalendarContract integration hub inside Settings -> Calendar.
 * Explicitly requests READ_CALENDAR at runtime and persists selected calendars & role mappings.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarSettingsCard(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val context = LocalContext.current
    val activity = remember(context) {
        var c: Context? = context
        while (c is ContextWrapper && c !is Activity) c = c.baseContext
        c as? Activity
    }
    val semantics = HabitatTheme.colors
    val compactShape = LocalFrameConfig.current.shapeFor(isCompact = true)
    val snap = state.calendarSnapshot

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val rationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.READ_CALENDAR)
        } ?: false
        viewModel.onCalendarPermissionResult(granted, shouldShowRationale = rationale)
    }

    LaunchedEffect(Unit) {
        viewModel.refreshCalendarFromDevice()
        viewModel.refreshUnifiedTasks()
    }

    val hasPermission = viewModel.hasCalendarReadPermission() &&
        snap.status != CalendarLinkStatus.PERMISSION_NEEDED

    val nextBossEntry = BossCatalog.byIndex(state.scheduledNextWeekBossIndex ?: (state.bossSlotIndex + 1))
    val nextBossTheme = BossThemeProfiles.forBoss(nextBossEntry.bossId)

    val eventCountsByCalId = remember(snap.agenda) {
        snap.agenda.groupingBy { it.calendarId }.eachCount()
    }
    val channelsById = remember(snap.channels) {
        snap.channels.associateBy { it.id }
    }
    val isHolidayChannel: (String) -> Boolean = { name ->
        name.contains("holiday", ignoreCase = true)
    }
    val (hiddenChannelsCount, visibleChannels) = remember(
        snap.channels,
        eventCountsByCalId,
        snap.filterHideHolidays,
        snap.filterWithEventsOnly,
        snap.showHiddenCalendars,
    ) {
        val hidden = snap.channels.filter { ch ->
            val isHoliday = ch.name.contains("holiday", ignoreCase = true)
            val hasEvents = (eventCountsByCalId[ch.id] ?: 0) > 0
            (snap.filterHideHolidays && isHoliday) || (snap.filterWithEventsOnly && !hasEvents)
        }
        val visible = if (snap.showHiddenCalendars) {
            snap.channels
        } else {
            val hiddenIds = hidden.mapTo(HashSet(hidden.size)) { it.id }
            snap.channels.filterNot { it.id in hiddenIds }
        }
        hidden.size to visible
    }

    val activeAgenda = remember(snap.agenda, channelsById, snap.filterHideHolidays) {
        snap.agenda.filter { ev ->
            val ch = channelsById[ev.calendarId]
            ev.role != CalendarRole.IGNORE &&
                (ch?.enabled != false) &&
                !(snap.filterHideHolidays && ch != null && ch.name.contains("holiday", ignoreCase = true))
        }
    }
    val hiddenAgendaCount = (snap.agenda.size - activeAgenda.size).coerceAtLeast(0)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    HabitatCard(contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = "Calendar sync", tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Calendar & Schedule Sync",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val subtitle = when {
                        !hasPermission -> "Read-only · ${snap.status.label}"
                        snap.lastSyncedLabel.isNotEmpty() ->
                            "Read-only · ${snap.scheduledWeeklyStudyMinutes}m/wk · ${snap.lastSyncedLabel}"
                        else -> "Read-only · ${snap.status.label} (${snap.scheduledWeeklyStudyMinutes}m/wk)"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontFeatureSettings = "tnum"),
                        color = semantics.mutedCaption,
                    )
                }
            }

            // Permission / Refresh Control
            if (!hasPermission) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(compactShape)
                        .background(semantics.cardHighest)
                        .border(0.75.dp, semantics.subtleBorder, compactShape)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = snap.statusMessage.ifBlank {
                            "Grant read-only access to load your device calendars and upcoming study blocks. Data stays on-device."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val isPermanentlyDenied = state.calendarAccessState == CalendarAccessState.PERMANENTLY_DENIED
                    HabitatPillButton(
                        onClick = {
                            if (isPermanentlyDenied) {
                                val settingsIntent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                )
                                runCatching { context.startActivity(settingsIntent) }
                            } else {
                                permissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calendar_grant_permission_button"),
                    ) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isPermanentlyDenied) "Open App Settings" else "Grant Calendar Access")
                    }
                }
            } else {
                val headerSummary = if (snap.channels.isEmpty()) {
                    snap.statusMessage.ifBlank { "Connected to device calendars (read-only)." }
                } else {
                    "${activeAgenda.size} active event(s) · ${visibleChannels.size} of ${snap.channels.size} calendars shown"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = headerSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                        modifier = Modifier.weight(1f),
                    )
                    HabitatPillButton(
                        onClick = { viewModel.refreshCalendarFromDevice() },
                        containerColor = semantics.cardHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("calendar_refresh_button"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh calendars", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh", maxLines = 1, softWrap = false)
                    }
                }

                // Compact persisted filter chips
                if (snap.channels.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CalendarFilterChip(
                            label = "With events only",
                            active = snap.filterWithEventsOnly,
                            onClick = { viewModel.toggleCalendarFilter("withEventsOnly", !snap.filterWithEventsOnly) },
                            testTag = "calendar_filter_with_events",
                        )
                        CalendarFilterChip(
                            label = "Hide holidays",
                            active = snap.filterHideHolidays,
                            onClick = { viewModel.toggleCalendarFilter("hideHolidays", !snap.filterHideHolidays) },
                            testTag = "calendar_filter_hide_holidays",
                        )
                        if (hiddenChannelsCount > 0 || snap.showHiddenCalendars) {
                            CalendarFilterChip(
                                label = "Show hidden ($hiddenChannelsCount)",
                                active = snap.showHiddenCalendars,
                                onClick = { viewModel.toggleCalendarFilter("showHidden", !snap.showHiddenCalendars) },
                                testTag = "calendar_filter_show_hidden",
                            )
                        }
                    }
                }

                // Real Device Calendar Selection & Role Mapping
                Text("DEVICE CALENDARS & ROLES", style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono), color = semantics.mutedCaption)
                if (snap.channels.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(compactShape)
                            .background(semantics.cardHighest)
                            .border(0.75.dp, semantics.subtleBorder, compactShape)
                            .padding(12.dp),
                    ) {
                        Text(
                            text = "No calendars found on this device. Add an account or local calendar, then tap Refresh.",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantics.mutedCaption,
                        )
                    }
                } else {
                    if (visibleChannels.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(compactShape)
                                .background(semantics.cardHighest)
                                .border(0.75.dp, semantics.subtleBorder, compactShape)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "All ${snap.channels.size} calendars are filtered out.",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantics.mutedCaption,
                                modifier = Modifier.weight(1f),
                            )
                            HabitatPillButton(
                                onClick = { viewModel.toggleCalendarFilter("showHidden", true) },
                                containerColor = semantics.card,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ) {
                                Text("Show all", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                    visibleChannels.forEach { channel ->
                        val count = eventCountsByCalId[channel.id] ?: 0
                        val subtitleParts = buildList {
                            if (channel.accountName.isNotBlank()) add(channel.accountName)
                            if (isHolidayChannel(channel.name)) add("Holiday")
                            add(if (count == 1) "1 event" else "$count events")
                        }.joinToString(" · ")

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(compactShape)
                                .background(semantics.cardHighest)
                                .border(
                                    0.75.dp,
                                    if (channel.enabled && channel.role != CalendarRole.IGNORE) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    } else {
                                        semantics.subtleBorder
                                    },
                                    compactShape,
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .habitatPress(
                                        shape = compactShape,
                                        backgroundColor = Color.Transparent,
                                        onClick = { viewModel.toggleCalendarChannelEnabled(channel.id) },
                                    )
                                    .testTag("calendar_channel_toggle_${channel.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(channel.colorHex)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = channel.name,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = subtitleParts,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantics.mutedCaption,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = if (channel.enabled) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = if (channel.enabled) "Selected calendar" else "Unselected calendar",
                                    tint = if (channel.enabled) MaterialTheme.colorScheme.primary else semantics.mutedCaption,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CalendarRole.entries.forEach { role ->
                                    val active = channel.role == role
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .habitatPress(
                                                shape = compactShape,
                                                backgroundColor = if (active) MaterialTheme.colorScheme.primary else semantics.card,
                                                border = androidx.compose.foundation.BorderStroke(
                                                    0.75.dp,
                                                    if (active) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                                                ),
                                                hintId = "calendar_roles",
                                                hintValue = "${channel.name}: ${role.label}",
                                                onClick = { viewModel.setCalendarChannelRole(channel.id, role) },
                                            )
                                            .padding(horizontal = 4.dp, vertical = 7.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = role.shortLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (hiddenChannelsCount > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .habitatPress(
                                    shape = compactShape,
                                    backgroundColor = semantics.cardHighest,
                                    border = androidx.compose.foundation.BorderStroke(0.75.dp, semantics.subtleBorder),
                                    onClick = { viewModel.toggleCalendarFilter("showHidden", !snap.showHiddenCalendars) },
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("calendar_toggle_hidden_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (snap.showHiddenCalendars) {
                                    "Hide $hiddenChannelsCount filtered calendar(s)"
                                } else {
                                    "Show $hiddenChannelsCount hidden calendar(s)"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = if (snap.showHiddenCalendars) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = semantics.mutedCaption,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Rollover Hour (stacked vertically so chips never crowd at 360dp / 1.3x fontScale)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Rollover Hour",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(0, 2, 4, 6).forEach { hr ->
                        val active = snap.automation.dayRolloverHour == hr
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .habitatPress(
                                    shape = compactShape,
                                    backgroundColor = if (active) MaterialTheme.colorScheme.primary else semantics.cardHighest,
                                    hintId = "calendar_rollover",
                                    hintValue = "%02d:00".format(hr),
                                    onClick = { viewModel.setCalendarRolloverHour(hr) },
                                )
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "%02d:00".format(hr),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontFeatureSettings = "tnum"),
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Automation toggles
            SwitchRow(
                title = "Auto-Arm Study Blocks",
                subtitle = "Suggest timer & Curbox profile for Study events",
                checked = snap.automation.autoArmUpNext,
                onCheckedChange = { viewModel.toggleCalendarAutomation("autoFocus", it) },
            )
            SwitchRow(
                title = "Scale Weekly Boss HP",
                subtitle = "Blend scheduled study minutes into Boss HP formula",
                checked = snap.automation.scaleBossWithSchedule,
                onCheckedChange = { viewModel.toggleCalendarAutomation("scale", it) },
            )
            SwitchRow(
                title = "Suggest Free-Gap Sprints",
                subtitle = "Next week: ${nextBossEntry.standardTitle} (${nextBossTheme.themeName})",
                checked = snap.automation.suggestFreeGapSprints,
                onCheckedChange = { viewModel.toggleCalendarAutomation("gap", it) },
            )

            // Upcoming Agenda from CalendarContract (strictly excludes Ignore / disabled / hidden holiday events)
            Text("UPCOMING AGENDA (7 DAYS)", style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono), color = semantics.mutedCaption)
            if (activeAgenda.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(compactShape)
                        .background(semantics.cardHighest)
                        .border(0.75.dp, semantics.subtleBorder, compactShape)
                        .padding(12.dp),
                ) {
                    Text(
                        text = when {
                            !hasPermission -> "Grant calendar access above to display upcoming events."
                            hiddenAgendaCount > 0 -> "No active events. $hiddenAgendaCount ignored/hidden event(s) are suppressed."
                            else -> "No upcoming timed events found in your active calendars."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                    )
                }
            } else {
                activeAgenda.take(8).forEach { ev ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(compactShape)
                            .background(semantics.cardHighest)
                            .border(0.75.dp, semantics.subtleBorder, compactShape)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ev.title,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${ev.timeLabel} · ${ev.durationMinutes}m · ${ev.role.label}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontFeatureSettings = "tnum"),
                                color = semantics.mutedCaption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .habitatPress(
                                    shape = compactShape,
                                    backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                                    onClick = { viewModel.armCalendarEvent(ev) },
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Icon(Icons.Rounded.EventAvailable, contentDescription = "Arm event", modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text("Arm", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                if (hiddenAgendaCount > 0) {
                    Text(
                        text = "$hiddenAgendaCount ignored/hidden event(s) hidden",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                        color = semantics.mutedCaption,
                    )
                }
            }
        }
    }
    UnifiedAgendaTasksCard(
        state = state,
        viewModel = viewModel,
        activeCalendarEvents = activeAgenda,
    )
    }
}

@Composable
private fun CalendarFilterChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val semantics = HabitatTheme.colors
    val chipShape = LocalFrameConfig.current.shapeFor(isCompact = true)
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .habitatPress(
                shape = chipShape,
                backgroundColor = if (active) MaterialTheme.colorScheme.primary else semantics.cardHighest,
                border = androidx.compose.foundation.BorderStroke(
                    0.75.dp,
                    if (active) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                ),
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

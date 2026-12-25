package com.habitat.companion.feature.tasks

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.core.app.ActivityCompat
import com.habitat.companion.feature.tasks.calendar.CalendarAccessState
import com.habitat.companion.feature.tasks.agenda.AgendaAddEditTaskSheet
import com.habitat.companion.feature.tasks.agenda.AgendaInspectorContent
import com.habitat.companion.feature.tasks.agenda.AgendaSourcesSheet
import com.habitat.companion.feature.tasks.agenda.findHostActivity
import com.habitat.companion.feature.tasks.agenda.openAppPermissionSettings
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val STRIP_DOW_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
private val STRIP_DAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d", Locale.getDefault())

/**
 * Unified Agenda screen built on one crystal-clear 3-part model:
 * - Sources sheet (`Phone Calendar`, `Google Tasks`, `Local Habitat Tasks`)
 * - 4 clean tabs (`Today | Upcoming | Anytime | Done`) with distinct Task vs Event row visuals
 * - Adaptive detail inspector (persistent right pane on `600dp+` tablets, bottom sheet on phones)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AgendaScreen(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }

    val context = LocalContext.current
    val activity = remember(context) { context.findHostActivity() }
    val semantics = HabitatTheme.colors
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }

    var activeTab by remember { mutableStateOf(AgendaTab.TODAY) }
    var showDateStrip by remember { mutableStateOf(false) }
    var selectedDateFilterIso by remember { mutableStateOf<String?>(null) }
    var showLegend by remember { mutableStateOf(false) }

    var showSourcesSheet by remember { mutableStateOf(false) }
    var showAddEditSheet by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<UnifiedTaskItem?>(null) }

    var selectedEntryId by remember { mutableStateOf<String?>(null) }
    var showPhoneInspectorSheet by remember { mutableStateOf(false) }

    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedTaskIds by remember { mutableStateOf(emptySet<String>()) }

    // Google Tasks OAuth resolution launcher (keeps drive.appdata untouched on normal disconnect)
    val googleAuthOutcomeHandler: (GoogleTasksClient.AuthOutcome) -> Unit = { outcome ->
        when (outcome) {
            is GoogleTasksClient.AuthOutcome.Authorized -> {
                viewModel.handleGoogleAuthAuthorized(outcome.accessToken, outcome.accountLabel)
            }
            is GoogleTasksClient.AuthOutcome.SetupNeeded -> {
                viewModel.setGoogleAuthStatus(
                    message = outcome.message,
                    needsSetup = true,
                    status = GoogleTasksConnectionStatus.OAUTH_SETUP_NEEDED,
                )
            }
            is GoogleTasksClient.AuthOutcome.Failed -> {
                val isOffline = outcome.message.contains("offline", ignoreCase = true) ||
                    outcome.message.contains("network", ignoreCase = true)
                viewModel.setGoogleAuthStatus(
                    message = outcome.message,
                    needsSetup = false,
                    status = if (isOffline) GoogleTasksConnectionStatus.OFFLINE else GoogleTasksConnectionStatus.NOT_CONNECTED,
                )
            }
            is GoogleTasksClient.AuthOutcome.NeedsResolution -> Unit
        }
    }

    val googleAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (activity != null && result.data != null) {
            viewModel.handleGoogleAuthResultIntent(activity, result.data, googleAuthOutcomeHandler)
        } else if (result.resultCode == android.app.Activity.RESULT_OK && activity != null) {
            viewModel.handleGoogleAuthResultIntent(activity, result.data, googleAuthOutcomeHandler)
        } else {
            viewModel.setGoogleAuthStatus(
                message = "Google Tasks sign-in canceled.",
                needsSetup = false,
                status = GoogleTasksConnectionStatus.NOT_CONNECTED,
            )
        }
    }

    val launchGoogleTasksConnect: () -> Unit = {
        if (activity != null) {
            viewModel.requestGoogleTasksAuth(activity) { outcome ->
                when (outcome) {
                    is GoogleTasksClient.AuthOutcome.NeedsResolution -> {
                        val req = IntentSenderRequest.Builder(outcome.intentSender).build()
                        googleAuthLauncher.launch(req)
                    }
                    else -> googleAuthOutcomeHandler(outcome)
                }
            }
        } else {
            viewModel.emitSnackbar("Unable to launch Google sign-in from this context.")
        }
    }

    // Calendar permission launcher for empty state action
    val calPermLauncher = rememberLauncherForActivityResult(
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

    val entries = state.agendaEntries
    val nowMs = remember(entries, activeTab, state.calendarSnapshot.lastSyncedLabel) {
        System.currentTimeMillis()
    }
    val syncWindowDays = state.calendarSnapshot.syncWindowDays.coerceAtLeast(1)

    val tabCounts = remember(entries, nowMs, syncWindowDays) {
        AgendaTab.entries.associateWith { tab ->
            AgendaRepository.groupForTab(entries, tab, nowMs, zone, syncWindowDays).sumOf { it.entries.size }
        }
    }

    val rawSections = remember(entries, activeTab, nowMs, syncWindowDays) {
        AgendaRepository.groupForTab(entries, activeTab, nowMs, zone, syncWindowDays)
    }
    val visibleSections = remember(rawSections, activeTab, selectedDateFilterIso) {
        if (activeTab == AgendaTab.UPCOMING && selectedDateFilterIso != null) {
            rawSections.filter { it.dateIso == selectedDateFilterIso }
        } else {
            rawSections
        }
    }

    val upcomingCount = tabCounts[AgendaTab.UPCOMING] ?: 0
    val emptyReason = remember(
        activeTab,
        visibleSections,
        state.calendarAccessState,
        state.calendarSnapshot.channels,
        state.unifiedTasksSnapshot.googleState,
        upcomingCount,
    ) {
        AgendaRepository.resolveEmptyReason(
            tab = activeTab,
            visibleSectionsCount = visibleSections.size,
            calendarAccessState = state.calendarAccessState,
            channels = state.calendarSnapshot.channels,
            googleState = state.unifiedTasksSnapshot.googleState,
            upcomingCount = upcomingCount,
        )
    }

    val selectedEntry = remember(entries, selectedEntryId) {
        entries.firstOrNull { it.id == selectedEntryId }
    }

    val readGranted = viewModel.hasCalendarReadPermission()
    val googleNeedsSetup = state.unifiedTasksSnapshot.googleState.needsOAuthSetup ||
        state.unifiedTasksSnapshot.googleState.status == GoogleTasksConnectionStatus.OAUTH_SETUP_NEEDED
    val sourcesHealthy = readGranted && !googleNeedsSetup &&
        (state.calendarSnapshot.channels.isEmpty() || state.calendarSnapshot.channels.any { it.enabled })

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        color = MaterialTheme.colorScheme.background,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideTablet = maxWidth >= 600.dp

            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                AgendaHeaderBar(
                    todayCount = tabCounts[AgendaTab.TODAY] ?: 0,
                    sourcesHealthy = sourcesHealthy,
                    multiSelectMode = multiSelectMode,
                    showLegend = showLegend,
                    onBack = onDismiss,
                    onOpenSources = { showSourcesSheet = true },
                    onToggleLegend = { showLegend = !showLegend },
                    onToggleMultiSelect = {
                        multiSelectMode = !multiSelectMode
                        if (!multiSelectMode) selectedTaskIds = emptySet()
                    },
                    onAddTask = {
                        editingTask = null
                        showAddEditSheet = true
                    },
                )

                if (showLegend) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, semantics.subtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .testTag("agenda_legend_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Agenda Guide",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = "• Pin to Home keeps a calendar event in today's Home Focus queue (read-only on your device calendar).\n" +
                                    "• Live now / Starts in Xm / Done track timing relative to the NOW divider.\n" +
                                    "• Tap any item to Start Focus, Set as Frog, or Open in Calendar.",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.mutedCaption,
                            )
                        }
                    }
                }

                // 4-tab bar + Today jump
                AgendaTabBar(
                    activeTab = activeTab,
                    tabCounts = tabCounts,
                    showDateStrip = showDateStrip,
                    onSelectTab = { tab ->
                        activeTab = tab
                        if (tab != AgendaTab.UPCOMING) selectedDateFilterIso = null
                    },
                    onToggleDateStrip = { showDateStrip = !showDateStrip },
                    onJumpToday = {
                        activeTab = AgendaTab.TODAY
                        selectedDateFilterIso = null
                    },
                )

                // Quick persisted calendar source filter strip
                if (state.calendarSnapshot.channels.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        state.calendarSnapshot.channels.take(8).forEach { ch ->
                            FilterChip(
                                selected = ch.enabled,
                                onClick = { viewModel.toggleCalendarChannelEnabled(ch.id) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(ch.colorHex).copy(alpha = if (ch.enabled) 1f else 0.4f)),
                                    )
                                },
                                label = {
                                    Text(
                                        text = ch.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.height(40.dp).minimumInteractiveComponentSize(),
                            )
                        }
                    }
                }

                if (activeTab == AgendaTab.UPCOMING && showDateStrip) {
                    UpcomingDateStrip(
                        today = today,
                        selectedDateIso = selectedDateFilterIso,
                        countsByDate = remember(rawSections) {
                            rawSections.associate { it.dateIso to it.entries.size }
                        },
                        onSelectDate = { iso ->
                            selectedDateFilterIso = if (selectedDateFilterIso == iso) null else iso
                        },
                    )
                }

                // Multi-select action bar
                if (multiSelectMode) {
                    MultiSelectActionBar(
                        selectedCount = selectedTaskIds.size,
                        onPinToday = {
                            val n = selectedTaskIds.size
                            viewModel.bulkUpdateAgendaTasks(
                                taskIds = selectedTaskIds,
                                transform = { it.copy(includedInHabitat = true, dueMs = nowMs) },
                                message = "Pinned ${if (n == 1) "1 task" else "$n tasks"} to Home",
                            )
                            selectedTaskIds = emptySet()
                            multiSelectMode = false
                        },
                        onSetRole = { role ->
                            val n = selectedTaskIds.size
                            viewModel.bulkUpdateAgendaTasks(
                                taskIds = selectedTaskIds,
                                transform = { it.copy(assignedRole = role.name) },
                                message = "Tagged ${if (n == 1) "1 task" else "$n tasks"} as ${role.shortLabel}",
                            )
                        },
                        onSetDuration = { mins ->
                            val n = selectedTaskIds.size
                            viewModel.bulkUpdateAgendaTasks(
                                taskIds = selectedTaskIds,
                                transform = { it.copy(durationMinutes = mins) },
                                message = "Set duration to ${mins}m for ${if (n == 1) "1 task" else "$n tasks"}",
                            )
                        },
                        onRequireProof = {
                            val n = selectedTaskIds.size
                            viewModel.bulkUpdateAgendaTasks(
                                taskIds = selectedTaskIds,
                                transform = { it.copy(proofRequired = true) },
                                message = "AI proof required on ${if (n == 1) "1 task" else "$n tasks"}",
                            )
                        },
                        onSkip = {
                            val n = selectedTaskIds.size
                            viewModel.bulkUpdateAgendaTasks(
                                taskIds = selectedTaskIds,
                                transform = { it.copy(status = UnifiedTaskStatus.SKIPPED) },
                                message = "Skipped ${if (n == 1) "1 task" else "$n tasks"}",
                            )
                            selectedTaskIds = emptySet()
                            multiSelectMode = false
                        },
                        onClear = {
                            selectedTaskIds = emptySet()
                            multiSelectMode = false
                        },
                    )
                }

                HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.55f))

                // Body (two-pane on Honor Pad 10 >= 600.dp, single column on phone)
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        if (visibleSections.isEmpty()) {
                            AgendaEmptyState(
                                tab = activeTab,
                                reason = emptyReason,
                                upcomingCount = upcomingCount,
                                permanentlyDenied = state.calendarAccessState == CalendarAccessState.PERMANENTLY_DENIED,
                                onAllowCalendar = {
                                    if (state.calendarAccessState == CalendarAccessState.PERMANENTLY_DENIED) {
                                        openAppPermissionSettings(context)
                                    } else {
                                        calPermLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.READ_CALENDAR,
                                                Manifest.permission.WRITE_CALENDAR,
                                            ),
                                        )
                                    }
                                },
                                onOpenSources = { showSourcesSheet = true },
                                onGoUpcoming = { activeTab = AgendaTab.UPCOMING },
                                onAddTask = {
                                    editingTask = null
                                    showAddEditSheet = true
                                },
                            )
                        } else {
                            AgendaSectionsList(
                                sections = visibleSections,
                                nowMs = nowMs,
                                showNowDivider = activeTab == AgendaTab.TODAY,
                                selectedEntryId = selectedEntryId,
                                multiSelectMode = multiSelectMode,
                                selectedTaskIds = selectedTaskIds,
                                onTapEntry = { entry ->
                                    val task = entry.linkedTask
                                    if (multiSelectMode && task != null && task.source != TaskItemSource.CALENDAR_EVENT) {
                                        selectedTaskIds = if (task.id in selectedTaskIds) {
                                            selectedTaskIds - task.id
                                        } else {
                                            selectedTaskIds + task.id
                                        }
                                    } else {
                                        selectedEntryId = entry.id
                                        if (!isWideTablet) showPhoneInspectorSheet = true
                                    }
                                },
                                onToggleTaskCheck = { task ->
                                    if (task.status == UnifiedTaskStatus.OPEN) {
                                        if (task.proofRequired && !task.isAiVerified) {
                                            viewModel.openCameraProofForTask(task.id)
                                        } else {
                                            viewModel.completeUnifiedTask(task)
                                        }
                                    } else {
                                        viewModel.undoTaskCompletionOrSkip(task)
                                    }
                                },
                                onTogglePinEvent = { event ->
                                    viewModel.pinCalendarEventAsTask(event)
                                },
                            )
                        }
                    }

                    if (isWideTablet) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(semantics.subtleBorder.copy(alpha = 0.6f)),
                        )
                        Box(
                            modifier = Modifier
                                .width(380.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.surfaceContainerLow),
                        ) {
                            if (selectedEntry != null) {
                                AgendaInspectorContent(
                                    entry = selectedEntry,
                                    viewModel = viewModel,
                                    onEditTask = { task ->
                                        editingTask = task
                                        showAddEditSheet = true
                                    },
                                    onClose = { selectedEntryId = null },
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    AgendaStippleEmblem(color = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.height(14.dp))
                                    Text(
                                        text = "Select a task or event",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Start Focus, Pin to Home, Set as Frog, or open in Calendar.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = semantics.mutedCaption,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Phone bottom sheet Inspector
    if (showPhoneInspectorSheet && selectedEntry != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPhoneInspectorSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            AgendaInspectorContent(
                entry = selectedEntry,
                viewModel = viewModel,
                onEditTask = { task ->
                    showPhoneInspectorSheet = false
                    editingTask = task
                    showAddEditSheet = true
                },
                onClose = { showPhoneInspectorSheet = false },
            )
        }
    }

    if (showSourcesSheet) {
        AgendaSourcesSheet(
            state = state,
            viewModel = viewModel,
            onConnectGoogleTasks = launchGoogleTasksConnect,
            onDismiss = { showSourcesSheet = false },
        )
    }

    if (showAddEditSheet) {
        AgendaAddEditTaskSheet(
            state = state,
            viewModel = viewModel,
            editingTask = editingTask,
            onDismiss = {
                showAddEditSheet = false
                editingTask = null
            },
        )
    }
}

@Composable
private fun AgendaHeaderBar(
    todayCount: Int,
    sourcesHealthy: Boolean,
    multiSelectMode: Boolean,
    showLegend: Boolean,
    onBack: () -> Unit,
    onOpenSources: () -> Unit,
    onToggleLegend: () -> Unit,
    onToggleMultiSelect: () -> Unit,
    onAddTask: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("agenda_close_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Close Agenda",
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Agenda",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = if (todayCount == 1) "1 item today" else "$todayCount items today",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = semantics.mutedCaption,
                maxLines = 1,
            )
        }

        IconButton(
            onClick = onToggleLegend,
            modifier = Modifier.testTag("agenda_help_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = "Agenda legend and help",
                tint = if (showLegend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Sources chip with health dot
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, semantics.subtleBorder),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onOpenSources)
                .testTag("agenda_sources_button"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (sourcesHealthy) semantics.positive else semantics.warning),
                )
                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(
                    text = "Sources",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }

        IconButton(
            onClick = onToggleMultiSelect,
            modifier = Modifier.testTag("agenda_select_mode_button"),
        ) {
            Icon(
                imageVector = if (multiSelectMode) Icons.Rounded.Close else Icons.Rounded.Checklist,
                contentDescription = if (multiSelectMode) "Exit selection" else "Select tasks",
                tint = if (multiSelectMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Button(
            onClick = onAddTask,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier
                .height(40.dp)
                .minimumInteractiveComponentSize()
                .testTag("agenda_add_task_button"),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(3.dp))
            Text("Add", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun AgendaTabBar(
    activeTab: AgendaTab,
    tabCounts: Map<AgendaTab, Int>,
    showDateStrip: Boolean,
    onSelectTab: (AgendaTab) -> Unit,
    onToggleDateStrip: () -> Unit,
    onJumpToday: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AgendaTab.entries.forEach { tab ->
            val count = tabCounts[tab] ?: 0
            FilterChip(
                selected = activeTab == tab,
                onClick = { onSelectTab(tab) },
                label = {
                    Text(
                        text = if (count > 0 && tab != AgendaTab.DONE) "${tab.label} · $count" else tab.label,
                        maxLines = 1,
                    )
                },
                modifier = Modifier.testTag("agenda_tab_${tab.name.lowercase()}"),
            )
        }
        if (activeTab == AgendaTab.UPCOMING) {
            FilterChip(
                selected = showDateStrip,
                onClick = onToggleDateStrip,
                label = { Text("14d strip", maxLines = 1) },
            )
            TextButton(onClick = onJumpToday, modifier = Modifier.height(48.dp)) {
                Text("Today")
            }
        }
    }
}

@Composable
private fun UpcomingDateStrip(
    today: LocalDate,
    selectedDateIso: String?,
    countsByDate: Map<String, Int>,
    onSelectDate: (String) -> Unit,
) {
    val semantics = HabitatTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (offset in 1L..14L) {
            val day = today.plusDays(offset)
            val iso = day.toString()
            val count = countsByDate[iso] ?: 0
            val selected = selectedDateIso == iso
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                ),
                modifier = Modifier
                    .width(52.dp)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectDate(iso) },
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = day.format(STRIP_DOW_FMT),
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                    )
                    Text(
                        text = day.format(STRIP_DAY_FMT),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (count > 0) MaterialTheme.colorScheme.primary else Color.Transparent),
                    )
                }
            }
        }
    }
}

@Composable
private fun AgendaSectionsList(
    sections: List<AgendaDaySection>,
    nowMs: Long,
    showNowDivider: Boolean,
    selectedEntryId: String?,
    multiSelectMode: Boolean,
    selectedTaskIds: Set<String>,
    onTapEntry: (AgendaEntry) -> Unit,
    onToggleTaskCheck: (UnifiedTaskItem) -> Unit,
    onTogglePinEvent: (com.habitat.companion.feature.tasks.CalendarEventItem) -> Unit,
) {
    val semantics = HabitatTheme.colors
    var nowDividerRendered = false
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (section in sections) {
            item(key = "hdr_${section.dateIso}", contentType = "section_header") {
                val isOverdue = section.dateIso == "overdue"
                val configLocales = LocalConfiguration.current.locales
                val activeLocale = remember(configLocales) {
                    if (!configLocales.isEmpty) configLocales[0] else Locale.ROOT
                }
                Text(
                    text = section.headerLabel.uppercase(activeLocale),
                    style = HabitatTextTokens.MonoCaption.copy(fontWeight = FontWeight.Bold),
                    color = if (isOverdue) semantics.danger else semantics.mutedCaption,
                    modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 2.dp),
                )
            }
            val nowInsertIdx = if (showNowDivider && !nowDividerRendered && section.dateIso != "overdue") {
                val firstActive = section.entries.indexOfFirst { entry ->
                    val ev = entry.linkedEvent
                    ev != null && ev.endMs >= nowMs
                }
                val hasPast = section.entries.any { entry ->
                    val ev = entry.linkedEvent
                    ev != null && !ev.isAllDay && ev.endMs in 1L until nowMs
                }
                if (firstActive > 0 && hasPast) {
                    nowDividerRendered = true
                    firstActive
                } else -1
            } else -1

            section.entries.forEachIndexed { idx, entry ->
                if (idx == nowInsertIdx) {
                    item(key = "now_divider_${section.dateIso}", contentType = "now_divider") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                            Text(
                                text = "NOW",
                                style = HabitatTextTokens.MonoCaption.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            )
                        }
                    }
                }
                item(
                    key = "${section.dateIso}_${entry.id}",
                    contentType = if (entry.isTask) "task_row" else "event_row",
                ) {
                    val isSelected = entry.id == selectedEntryId
                    val task = entry.linkedTask
                    if (task != null && entry.isTask) {
                        AgendaTaskRow(
                            entry = entry,
                            task = task,
                            isSelected = isSelected,
                            multiSelectMode = multiSelectMode,
                            isCheckedForBulk = task.id in selectedTaskIds,
                            onTap = { onTapEntry(entry) },
                            onToggleCheck = { onToggleTaskCheck(task) },
                        )
                    } else {
                        AgendaEventRow(
                            entry = entry,
                            nowMs = nowMs,
                            isSelected = isSelected,
                            onTap = { onTapEntry(entry) },
                            onTogglePin = {
                                entry.linkedEvent?.let(onTogglePinEvent)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgendaTaskRow(
    entry: AgendaEntry,
    task: UnifiedTaskItem,
    isSelected: Boolean,
    multiSelectMode: Boolean,
    isCheckedForBulk: Boolean,
    onTap: () -> Unit,
    onToggleCheck: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val isDone = task.status == UnifiedTaskStatus.COMPLETED
    val isSkipped = task.status == UnifiedTaskStatus.SKIPPED
    val needsProof = task.proofRequired && !task.isAiVerified && task.status == UnifiedTaskStatus.OPEN

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else semantics.subtleBorder.copy(alpha = 0.6f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onTap),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (multiSelectMode) {
                Checkbox(
                    checked = isCheckedForBulk,
                    onCheckedChange = { onTap() },
                )
            } else {
                // Round Check Circle (48.dp touch target)
                IconButton(
                    onClick = onToggleCheck,
                    modifier = Modifier.testTag("agenda_check_${task.id}"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isDone -> semantics.positive
                                    needsProof -> semantics.warningContainer
                                    else -> Color.Transparent
                                },
                            )
                            .border(
                                width = 2.dp,
                                color = when {
                                    isDone -> semantics.positive
                                    isSkipped -> semantics.mutedCaption
                                    needsProof -> semantics.warning
                                    entry.isOverdue -> semantics.danger
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            isDone -> Icon(Icons.Rounded.Check, contentDescription = "Completed", tint = Color.White, modifier = Modifier.size(15.dp))
                            needsProof -> Icon(Icons.Rounded.CameraAlt, contentDescription = "Verify Proof", tint = semantics.onWarningContainer, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium,
                        textDecoration = if (isDone || isSkipped) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                    color = if (isDone || isSkipped) semantics.mutedCaption else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (entry.timeLabel.isNotBlank()) {
                        Text(
                            text = entry.timeLabel,
                            style = HabitatTextTokens.MonoCaption,
                            color = if (entry.isOverdue) semantics.danger else semantics.mutedCaption,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = entry.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (task.syncPending) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(semantics.warning),
                        )
                    }
                }
                if (task.proofRequired) {
                    ProofInlineBadge(task.proofVerificationState)
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(end = 8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = "${entry.durationMinutes}m",
                        style = HabitatTextTokens.MonoCaption,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (entry.includedInHabitat) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pinned to Focus",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AgendaEventRow(
    entry: AgendaEntry,
    nowMs: Long,
    isSelected: Boolean,
    onTap: () -> Unit,
    onTogglePin: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val barColor = if (entry.colorHex != 0L) Color(entry.colorHex) else MaterialTheme.colorScheme.primary
    val ev = entry.linkedEvent
    val temporal = if (ev != null) {
        classifyCalendarEventStatus(ev.startMs, ev.endMs, nowMs, ev.isAllDay)
    } else {
        CalendarEventTemporalStatus.UPCOMING
    }
    val statusLabel = if (ev != null) {
        formatRelativeStartLabel(ev.startMs, ev.endMs, nowMs, ev.isAllDay)
    } else ""
    val isPast = temporal == CalendarEventTemporalStatus.DONE
    val isLive = temporal == CalendarEventTemporalStatus.LIVE_NOW

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = when {
            isSelected -> barColor.copy(alpha = 0.14f)
            isLive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.30f)
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (isSelected || isLive) 1.5.dp else 1.dp,
            color = when {
                isSelected -> barColor
                isLive -> MaterialTheme.colorScheme.primary
                else -> semantics.subtleBorder.copy(alpha = 0.6f)
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isPast && !isSelected) 0.58f else 1f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onTap),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Vertical Color Bar (distinct Calendar Event affordance)
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(barColor),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = listOfNotNull(
                            if (entry.isAllDay) "All day" else entry.timeLabel.takeIf { it.isNotBlank() },
                            if (!entry.isAllDay && entry.durationMinutes > 0) "${entry.durationMinutes}m" else null,
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = semantics.mutedCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (statusLabel.isNotBlank() && statusLabel != "Upcoming" && statusLabel != "All day") {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = when (temporal) {
                                CalendarEventTemporalStatus.LIVE_NOW -> semantics.positiveContainer
                                CalendarEventTemporalStatus.DONE -> MaterialTheme.colorScheme.surfaceContainerHigh
                                CalendarEventTemporalStatus.UPCOMING -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            },
                        ) {
                            Text(
                                text = statusLabel,
                                style = HabitatTextTokens.MonoCaption.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = when (temporal) {
                                    CalendarEventTemporalStatus.LIVE_NOW -> semantics.onPositiveContainer
                                    CalendarEventTemporalStatus.DONE -> semantics.mutedCaption
                                    CalendarEventTemporalStatus.UPCOMING -> MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            TextButton(
                onClick = onTogglePin,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("agenda_pin_event_${entry.id}"),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = if (entry.includedInHabitat) "Pinned to Home" else "Pin to Home",
                    tint = if (entry.includedInHabitat) barColor else semantics.mutedCaption,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = if (entry.includedInHabitat) "Pinned" else "Pin to Home",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (entry.includedInHabitat) barColor else semantics.mutedCaption,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ProofInlineBadge(proofState: ProofVerificationState) {
    val semantics = HabitatTheme.colors
    val (label, bg, fg, icon) = when (proofState) {
        ProofVerificationState.AI_VERIFIED -> Quad("Verified", semantics.positiveContainer, semantics.onPositiveContainer, Icons.Rounded.VerifiedUser)
        ProofVerificationState.REJECTED -> Quad("Rejected", semantics.dangerContainer, semantics.onDangerContainer, Icons.Rounded.Warning)
        else -> Quad("Proof Pending", semantics.warningContainer, semantics.onWarningContainer, Icons.Rounded.CameraAlt)
    }
    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(11.dp))
            Text(label, style = HabitatTextTokens.MonoCaption, color = fg)
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun MultiSelectActionBar(
    selectedCount: Int,
    onPinToday: () -> Unit,
    onSetRole: (CalendarRole) -> Unit,
    onSetDuration: (Int) -> Unit,
    onRequireProof: () -> Unit,
    onSkip: () -> Unit,
    onClear: () -> Unit,
) {
    var roleMenuOpen by remember { mutableStateOf(false) }
    var durMenuOpen by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "$selectedCount selected",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(end = 4.dp),
            )
            TextButton(onClick = onPinToday, enabled = selectedCount > 0) { Text("Pin to Home") }
            Box {
                TextButton(onClick = { roleMenuOpen = true }, enabled = selectedCount > 0) { Text("Tag") }
                DropdownMenu(expanded = roleMenuOpen, onDismissRequest = { roleMenuOpen = false }) {
                    listOf(CalendarRole.DEEP_STUDY, CalendarRole.MANDATORY_CLASS, CalendarRole.PERSONAL).forEach { role ->
                        DropdownMenuItem(
                            text = { Text(role.label) },
                            onClick = { roleMenuOpen = false; onSetRole(role) },
                        )
                    }
                }
            }
            Box {
                TextButton(onClick = { durMenuOpen = true }, enabled = selectedCount > 0) { Text("Duration") }
                DropdownMenu(expanded = durMenuOpen, onDismissRequest = { durMenuOpen = false }) {
                    listOf(15, 25, 45, 60, 90).forEach { mins ->
                        DropdownMenuItem(
                            text = { Text("${mins}m") },
                            onClick = { durMenuOpen = false; onSetDuration(mins) },
                        )
                    }
                }
            }
            TextButton(onClick = onRequireProof, enabled = selectedCount > 0) { Text("AI Proof") }
            TextButton(onClick = onSkip, enabled = selectedCount > 0) { Text("Skip") }
            TextButton(onClick = onClear) { Text("Clear") }
        }
    }
}

@Composable
private fun AgendaEmptyState(
    tab: AgendaTab,
    reason: AgendaEmptyReason,
    upcomingCount: Int,
    permanentlyDenied: Boolean,
    onAllowCalendar: () -> Unit,
    onOpenSources: () -> Unit,
    onGoUpcoming: () -> Unit,
    onAddTask: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val (title, body, primaryLabel, primaryAction) = when (reason) {
        AgendaEmptyReason.CALENDAR_PERMISSION_OFF -> Quad(
            "Calendar access is off",
            "Allow Calendar access so your phone events appear alongside your tasks.",
            if (permanentlyDenied) "Open App Settings" else "Allow Access",
            onAllowCalendar,
        )
        AgendaEmptyReason.ALL_CALENDARS_HIDDEN -> Quad(
            "All calendars are hidden",
            "Turn on at least one calendar inside Sources to see events here.",
            "Open Sources",
            onOpenSources,
        )
        AgendaEmptyReason.GOOGLE_SETUP_NEEDED -> Quad(
            "Google Tasks setup needed",
            "Finish the 3-step OAuth setup in Sources (with live SHA-1 copy) to sync your Google Tasks.",
            "View Setup Steps",
            onOpenSources,
        )
        AgendaEmptyReason.NO_ITEMS_TODAY_HAS_UPCOMING -> Quad(
            "Nothing scheduled for today",
            "You have ${if (upcomingCount == 1) "1 upcoming item" else "$upcomingCount upcoming items"} waiting in Upcoming.",
            "Upcoming ($upcomingCount)",
            onGoUpcoming,
        )
        AgendaEmptyReason.TRULY_EMPTY -> Quad(
            when (tab) {
                AgendaTab.TODAY -> "Your day is clear"
                AgendaTab.UPCOMING -> "No upcoming items"
                AgendaTab.ANYTIME -> "No anytime tasks yet"
                AgendaTab.DONE -> "No completed tasks in the last 14 days"
            },
            if (tab == AgendaTab.DONE) "Check off tasks from Today or Upcoming to see them here."
            else "Add a quick task or connect a source to build your study queue.",
            "Add Task",
            onAddTask,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AgendaStippleEmblem(
            color = when (reason) {
                AgendaEmptyReason.CALENDAR_PERMISSION_OFF,
                AgendaEmptyReason.GOOGLE_SETUP_NEEDED,
                -> semantics.warning
                else -> MaterialTheme.colorScheme.primary
            },
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = semantics.mutedCaption,
            textAlign = TextAlign.Center,
        )
        if (tab != AgendaTab.DONE || reason != AgendaEmptyReason.TRULY_EMPTY) {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = primaryAction) {
                    Text(primaryLabel)
                }
                if (reason != AgendaEmptyReason.TRULY_EMPTY && tab != AgendaTab.DONE) {
                    OutlinedButton(onClick = onAddTask) { Text("Add Task") }
                }
            }
        }
    }
}

/** Quiet ~50-dot stipple ring emblem matching the Curbox-inspired 80/10/10 aesthetic. */
@Composable
private fun AgendaStippleEmblem(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(72.dp)) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val maxR = size.minDimension * 0.42f
        val dotCount = 52
        for (i in 0 until dotCount) {
            val angle = (i.toFloat() / dotCount) * (2.0 * PI).toFloat()
            val ringFactor = when (i % 3) {
                0 -> 1.0f
                1 -> 0.72f
                else -> 0.42f
            }
            val r = maxR * ringFactor
            val px = cx + cos(angle) * r
            val py = cy + sin(angle) * r
            val dotR = if (i % 5 == 0) 2.2f else 1.4f
            val alpha = if (ringFactor > 0.9f) 0.72f else if (ringFactor > 0.6f) 0.44f else 0.28f
            drawCircle(
                color = color.copy(alpha = alpha),
                radius = dotR,
                center = Offset(px, py),
            )
        }
    }
}

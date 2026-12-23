package com.habitat.companion.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.components.HabitatCard
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.HeaderUtilityRow
import com.habitat.companion.ui.components.LocalDotMatrixAnchorRegistry
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.SectionHeader
import com.habitat.companion.ui.components.SwitchRow
import com.habitat.companion.ui.components.dotMatrixAnchorPx
import com.habitat.companion.ui.components.pixelBorder
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.overlays.walkthroughTarget
import com.habitat.companion.ui.state.CurboxConnectionState
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.PluginStatus
import com.habitat.companion.ui.state.PreviewStateMode
import com.habitat.companion.ui.theme.HabitatTextTokens
import com.habitat.companion.ui.theme.HabitatTheme
import com.habitat.companion.ui.theme.WindowSizeTier
import com.habitat.companion.ui.theme.copy

@Composable
fun PluginsScreen(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    listState: LazyListState,
    windowSizeTier: WindowSizeTier,
    contentBottomPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val isExpanded = windowSizeTier == WindowSizeTier.EXPANDED
    val semantics = HabitatTheme.colors
    val syncDotColor = if (state.pendingSyncCount == 0) semantics.positive else semantics.warning

    if (isExpanded) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .testTag("plugins_screen")
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(top = 18.dp, bottom = contentBottomPadding.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item { PluginsHeaderBanner(state = state, showUtilityRow = false, syncDotColor = syncDotColor, viewModel = viewModel) }
                if (state.previewStateMode == PreviewStateMode.CURBOX_UNBOUND || state.previewStateMode == PreviewStateMode.SHIZUKU_REVOKED || state.shizukuState == com.habitat.companion.ui.state.CurboxShizukuState.NOT_GRANTED_IN_CURBOX || state.connectionState != CurboxConnectionState.CONNECTED_V7) {
                    item { PluginsEdgeStateBanner(state = state, viewModel = viewModel) }
                }
                item {
                    Box(modifier = Modifier.walkthroughTarget("plugins_main_card", cornerRadius = 18.dp, padding = 4.dp)) {
                        ProofGatesGroup(state = state, viewModel = viewModel)
                    }
                }
                item { CurboxHooksGroup(state = state, viewModel = viewModel) }
            }
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(top = 18.dp, bottom = contentBottomPadding.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item { StudyFeedsGroup(state = state, viewModel = viewModel) }
                item { AutoTriggersGroup(state = state, viewModel = viewModel) }
                item { LedgerSyncNodeCard(state = state, viewModel = viewModel) }
                item { AppearanceAndSandboxCard(state = state, viewModel = viewModel) }
            }
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxSize()
                .testTag("plugins_screen"),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 10.dp,
                    bottom = contentBottomPadding.calculateBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item { PluginsHeaderBanner(state = state, showUtilityRow = true, syncDotColor = syncDotColor, viewModel = viewModel) }
                if (state.previewStateMode == PreviewStateMode.CURBOX_UNBOUND || state.previewStateMode == PreviewStateMode.SHIZUKU_REVOKED || state.shizukuState == com.habitat.companion.ui.state.CurboxShizukuState.NOT_GRANTED_IN_CURBOX || state.connectionState != CurboxConnectionState.CONNECTED_V7) {
                    item { PluginsEdgeStateBanner(state = state, viewModel = viewModel) }
                }
                item {
                    Box(modifier = Modifier.walkthroughTarget("plugins_main_card", cornerRadius = 18.dp, padding = 4.dp)) {
                        ProofGatesGroup(state = state, viewModel = viewModel)
                    }
                }
                item { CurboxHooksGroup(state = state, viewModel = viewModel) }
                item { StudyFeedsGroup(state = state, viewModel = viewModel) }
                item { AutoTriggersGroup(state = state, viewModel = viewModel) }
                item { LedgerSyncNodeCard(state = state, viewModel = viewModel) }
                item { AppearanceAndSandboxCard(state = state, viewModel = viewModel) }
            }
        }
    }
}

@Composable
private fun PluginsHeaderBanner(
    state: HabitatUiState,
    showUtilityRow: Boolean,
    syncDotColor: Color,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val feel = HabitatTheme.feel
    val copy = HabitatTheme.copy
    val anchorRegistry = LocalDotMatrixAnchorRegistry.current
    val cornerDp = 24.dp
    val cornerPx = with(LocalDensity.current) { cornerDp.toPx() }
    val shape = LocalFrameConfig.current.shapeFor(isHero = true)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showUtilityRow) {
            HeaderUtilityRow(
                level = state.level,
                rankTitle = copy.rankForLevel(state.level),
                syncDotColor = syncDotColor,
                onOpenProfile = { viewModel.setShowProfileSheet(true) },
                onOpenSync = { viewModel.setShowSyncSheet(true) },
            )
        }

        // Compact horizontal dot-matrix status strip anchor for Plugins
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .dotMatrixAnchorPx(com.habitat.companion.ui.state.HabitatTabId.PLUGINS, anchorRegistry, cornerPx)
                .clip(shape)
                .background(semantics.cardSolid.copy(alpha = if (feel.isDark) 0.42f else 0.56f), shape)
                .border(BorderStroke(1.dp, semantics.subtleBorder), shape)
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Plugins",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${state.enabledPluginCount} of ${state.totalPluginCount} modules active",
                        style = HabitatTextTokens.RowSubtitle,
                        color = semantics.mutedCaption,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "${state.enabledPluginCount}/${state.totalPluginCount} ON",
                        style = HabitatTextTokens.MonoCaption.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProofGatesGroup(state: HabitatUiState, viewModel: HabitatViewModel) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val stampShape = LocalFrameConfig.current.shapeFor(isCompact = true)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(
            title = "PROOF GATES",
            trailing = { StatusPip(if (state.plugins.photoProofGate) PluginStatus.ACTIVE else PluginStatus.NEEDS_SETUP) },
        )
        HabitatCard(
            contentPadding = PaddingValues(14.dp),
            hintId = "plugin_proof",
        ) {
            SwitchRow(
                title = "Photo Proof Gate",
                subtitle = "Require desk verification to unlock early exits",
                checked = state.plugins.photoProofGate,
                onCheckedChange = { viewModel.togglePlugin("photo_proof", it) },
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.proofStamps.forEach { stamp ->
                    Box(
                        modifier = Modifier
                            .clip(stampShape)
                            .background(semantics.cardElevated)
                            .pixelBorder(stampShape, semantics.positive.copy(alpha = 0.35f), 0.75.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Column {
                            Text(stamp.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                            Text(stamp.timeLabel, style = MaterialTheme.typography.labelSmall, color = semantics.positive)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            HabitatPillButton(
                onClick = {
                    viewModel.setShowCameraProofSheet(true)
                },
                containerColor = semantics.cardHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("Capture Photo Proof")
            }
        }
    }
}

@Composable
private fun CurboxHooksGroup(state: HabitatUiState, viewModel: HabitatViewModel) {
    val copy = HabitatTheme.copy
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(
            title = "CURBOX HOOKS",
            trailing = { StatusPip(PluginStatus.ACTIVE) },
        )
        HabitatCard(contentPadding = PaddingValues(14.dp)) {
            SwitchRow(
                title = "Focus Rewards Engine",
                subtitle = "Grant ${copy.currency} + XP on completed Curbox blocks",
                checked = state.plugins.focusRewards,
                onCheckedChange = { viewModel.togglePlugin("focus_rewards", it) },
            )
            SwitchRow(
                title = "Pass Fatigue Escalation",
                subtitle = "1.0× → 1.5× → 2.5× repeat pass pricing",
                checked = state.plugins.passEscalation,
                onCheckedChange = { viewModel.togglePlugin("pass_escalation", it) },
            )
            SwitchRow(
                title = "Focus ${copy.stakeLabel} Escrow",
                subtitle = "Burn staked ${copy.currency.lowercase()} if session breaks early",
                checked = state.plugins.focusStakes,
                onCheckedChange = { viewModel.togglePlugin("focus_stakes", it) },
            )
        }
    }
}

@Composable
private fun StudyFeedsGroup(state: HabitatUiState, viewModel: HabitatViewModel) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(
            title = "STUDY FEEDS",
            trailing = { StatusPip(PluginStatus.ACTIVE) },
        )
        HabitatCard(
            contentPadding = PaddingValues(14.dp),
            hintId = "plugin_study",
        ) {
            Text(
                text = "MCQ & Lecture Sprint Logger",
                style = HabitatTextTokens.RowTitle.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "${state.mcqCount} MCQs · ${state.ankiCardsCount} Anki cards queued",
                style = HabitatTextTokens.RowSubtitle,
                color = semantics.mutedCaption,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HabitatPillButton(
                    onClick = { viewModel.addMcqCount(10) },
                    containerColor = semantics.cardHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                ) { Text("+10 MCQ") }
                HabitatPillButton(
                    onClick = { viewModel.addAnkiCardsCount(25) },
                    containerColor = semantics.cardHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                ) { Text("+25 Anki") }
            }
            Spacer(modifier = Modifier.height(8.dp))
            HabitatPillButton(
                onClick = { viewModel.claimPendingBounty() },
                enabled = state.pendingBountyGold > 0,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("Claim Study Bounty (${copy.formatAmount(state.pendingBountyGold, signed = true)})")
            }
        }

        // Physical Reset / Movement Bounty
        HabitatCard(
            contentPadding = PaddingValues(14.dp),
            hintId = "plugin_movement",
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Movement Reset Bounty", style = HabitatTextTokens.RowTitle, color = MaterialTheme.colorScheme.onSurface)
                    Text("${state.movementSteps} steps logged · 10m walk bonus", style = HabitatTextTokens.RowSubtitle, color = semantics.mutedCaption)
                }
                HabitatPillButton(
                    onClick = { viewModel.claimMovementBounty() },
                    enabled = !state.movementBountyClaimed,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(if (state.movementBountyClaimed) "Done" else "+25${copy.currencyUnit}")
                }
            }
        }
    }
}

@Composable
private fun AutoTriggersGroup(state: HabitatUiState, viewModel: HabitatViewModel) {
    val semantics = HabitatTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(
            title = "AUTO-TRIGGERS",
            trailing = { StatusPip(PluginStatus.NEEDS_SETUP) },
        )
        HabitatCard(contentPadding = PaddingValues(14.dp)) {
            SwitchRow(
                title = "Auto-Focus Calendar Sync",
                subtitle = "Arm Study profile during scheduled exam blocks",
                checked = state.calendarAutoFocusEnabled,
                onCheckedChange = { viewModel.toggleCalendarAutoFocus(it) },
            )
            Spacer(modifier = Modifier.height(8.dp))
            state.schedules.forEach { block ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = if (block.enabled) MaterialTheme.colorScheme.primary else semantics.mutedCaption, modifier = Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(block.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${block.windowLabel} · ${block.profile.label}", style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption)
                    }
                    HabitatPillButton(
                        onClick = { viewModel.toggleScheduleBlock(block.id) },
                        containerColor = if (block.enabled) MaterialTheme.colorScheme.primaryContainer else semantics.cardHighest,
                        contentColor = if (block.enabled) MaterialTheme.colorScheme.onPrimaryContainer else semantics.mutedCaption,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        minHeight = 48.dp,
                    ) {
                        Text(if (block.enabled) "Active" else "Off", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun LedgerSyncNodeCard(state: HabitatUiState, viewModel: HabitatViewModel) {
    val semantics = HabitatTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(
            title = "MULTI-DEVICE LEDGER NODE",
            trailing = { StatusPip(PluginStatus.STUB) },
        )
        HabitatCard(
            contentPadding = PaddingValues(14.dp),
            hintId = "plugin_sync",
            hintValue = state.syncTransportMode.label,
            onClick = { viewModel.setShowSyncSheet(true) },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.Sync, contentDescription = null, tint = semantics.positive)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Sync & Backup (${state.syncTransportMode.label})", style = HabitatTextTokens.RowTitle, color = MaterialTheme.colorScheme.onSurface)
                    Text("${state.pairedDevices.size} devices · ${state.pendingSyncCount} queued · Tap to simulate", style = HabitatTextTokens.RowSubtitle, color = semantics.mutedCaption)
                }
                Text("Open →", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun PluginsEdgeStateBanner(state: HabitatUiState, viewModel: HabitatViewModel) {
    val semantics = HabitatTheme.colors
    val isShizuku = state.previewStateMode == PreviewStateMode.SHIZUKU_REVOKED ||
        state.shizukuState == com.habitat.companion.ui.state.CurboxShizukuState.NOT_GRANTED_IN_CURBOX
    val isPermNeeded = state.connectionState == CurboxConnectionState.PERMISSION_NEEDED
    HabitatCard(
        borderTint = semantics.warning.copy(alpha = 0.45f),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        isShizuku -> "Shizuku Not Granted in Curbox"
                        isPermNeeded -> "Curbox Permission Needed"
                        else -> "Curbox Offline · Hooks Paused"
                    },
                    style = HabitatTextTokens.RowTitle.copy(fontWeight = FontWeight.SemiBold),
                    color = semantics.warning,
                )
                Text(
                    text = when {
                        isShizuku -> "Curbox reports Shizuku is not active inside Curbox. Grant it in Shizuku / Curbox settings."
                        isPermNeeded -> "Approve Habitat Companion inside Curbox → Reducers → Curbox API."
                        else -> "Curbox is offline. Automated blockers are paused safely until rebound."
                    },
                    style = HabitatTextTokens.RowSubtitle,
                    color = semantics.mutedCaption,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            HabitatPillButton(
                onClick = { viewModel.reconnectCurbox() },
                containerColor = semantics.cardHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                minHeight = 48.dp,
            ) {
                Text("Retry", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun AppearanceAndSandboxCard(state: HabitatUiState, viewModel: HabitatViewModel) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    var showCleanConfirm by remember { mutableStateOf(false) }
    HabitatCard(contentPadding = PaddingValues(14.dp)) {
        SwitchRow(
            title = "Developer Sandbox",
            subtitle = "Seed signals, add ${copy.currency.lowercase()}, reset state for testing",
            checked = state.plugins.developerSandbox,
            onCheckedChange = { viewModel.togglePlugin("dev_sandbox", it) },
            modifier = Modifier.testTag("developer_sandbox_switch"),
        )
        if (state.plugins.developerSandbox) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HabitatPillButton(
                    onClick = { viewModel.sandboxAddGold(100) },
                    containerColor = semantics.cardHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                ) { Text("+100${copy.currencyUnit}") }
                HabitatPillButton(
                    onClick = { viewModel.sandboxSeedDemoSignals() },
                    containerColor = semantics.cardHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                ) { Text("Seed") }
                HabitatPillButton(
                    onClick = { showCleanConfirm = true },
                    containerColor = semantics.cardHighest,
                    contentColor = semantics.danger,
                    modifier = Modifier.weight(1f),
                ) { Text("Clean") }
            }
        }
    }
    if (showCleanConfirm) {
        AlertDialog(
            onDismissRequest = { showCleanConfirm = false },
            containerColor = semantics.sheetContainer,
            title = {
                Text(
                    text = "Clear Sandbox Events?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Text(
                    text = "Removes synthetic sandbox entries from the local database and ledger view. Break-glass safety audit logs and real focus history are permanently protected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantics.mutedCaption,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearSandboxRows()
                        showCleanConfirm = false
                    },
                ) {
                    Text("Clear Sandbox", color = semantics.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCleanConfirm = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                }
            },
        )
    }
}

@Composable
private fun StatusPip(status: PluginStatus) {
    val semantics = HabitatTheme.colors
    val color = when (status) {
        PluginStatus.ACTIVE -> semantics.positive
        PluginStatus.NEEDS_SETUP -> semantics.warning
        PluginStatus.STUB -> semantics.mutedCaption
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(status.label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

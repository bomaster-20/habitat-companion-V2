package com.habitat.companion.feature.lockdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.SegmentedGroup
import com.habitat.companion.ui.components.SegmentedSurface
import com.habitat.companion.ui.components.SegmentedSwitchRow
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.StatusBadge
import com.habitat.companion.ui.components.habitatPress
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.components.sheetShape
import com.habitat.companion.ui.state.CurboxFlavor
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.PassType
import com.habitat.companion.ui.state.TargetStatus
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.RollingTabularText
import com.habitat.companion.core.theme.copy
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PassConfirmSheet(
    passType: PassType,
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val frameCfg = LocalFrameConfig.current
    val compactShape = frameCfg.shapeFor(isCompact = true)
    val cardShape = frameCfg.shapeFor()
    val cost = state.effectiveCostFor(passType)
    val multiplier = state.escalationMultiplierFor(passType)
    val multiplierLabel = when (multiplier) {
        1.0 -> "1.0×"
        1.5 -> "1.5×"
        else -> "2.25×"
    }
    val isDayPass = passType == PassType.DAY
    val hourPassActive = state.activePasses.any { it.type == PassType.HOUR }

    val initialSelected = remember(passType, state.targets, state.storeFlavor) {
        state.targets.filter { target ->
            val assigned = if (isDayPass) target.includeInDayPass else target.includeInHourPass
            val playUnavailable = target.isUiHiderGlobal && state.storeFlavor == CurboxFlavor.PLAY_STORE
            val extendsFromHour = isDayPass && target.status == TargetStatus.PAUSED &&
                PassType.HOUR in target.heldByPasses && PassType.DAY !in target.heldByPasses
            assigned && !playUnavailable && target.status != TargetStatus.OFF &&
                (target.status != TargetStatus.PAUSED || extendsFromHour)
        }.map { it.id }.toSet()
    }

    var selectedIds by remember(
        passType,
        state.storeFlavor,
        state.targets.map { Triple(it.id, it.status, it.heldByPasses) },
    ) {
        mutableStateOf(initialSelected)
    }
    var stopFocus by remember(passType) { mutableStateOf(state.activeFocus != null) }
    var reason by rememberSaveable(passType) { mutableStateOf("") }

    val effectiveSelectedIds = remember(selectedIds, state.targets, state.storeFlavor, isDayPass) {
        state.targets.filter { target ->
            val playUnavailable = target.isUiHiderGlobal && state.storeFlavor == CurboxFlavor.PLAY_STORE
            val isOff = target.status == TargetStatus.OFF
            val extendsFromHour = isDayPass && target.status == TargetStatus.PAUSED &&
                PassType.HOUR in target.heldByPasses && PassType.DAY !in target.heldByPasses
            val alreadyPausedSameOrBetter = target.status == TargetStatus.PAUSED && !extendsFromHour
            val canToggle = !playUnavailable && !isOff && !alreadyPausedSameOrBetter
            canToggle && target.id in selectedIds
        }.map { it.id }.toSet()
    }
    val activeStopFocus = stopFocus && state.activeFocus != null
    val nothingSelected = effectiveSelectedIds.isEmpty() && !activeStopFocus

    val activeDelay = if (state.fastPreviewDelay) 5 else state.passConfirmDelaySec
    var remainingSeconds by remember(passType, activeDelay) { mutableIntStateOf(activeDelay) }

    LaunchedEffect(passType, activeDelay) {
        remainingSeconds = activeDelay
        while (remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds -= 1
        }
    }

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
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header with rolling price pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Confirm ${passType.label}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = if (isDayPass) "Extends until ${state.resetHourLabel} reset" else "Light pause for 60m",
                        style = HabitatTextTokens.RowSubtitle,
                        color = semantics.mutedCaption,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusBadge(
                        label = multiplierLabel,
                        containerColor = if (multiplier > 1.0) semantics.warningContainer else semantics.cardHighest,
                        contentColor = if (multiplier > 1.0) semantics.onWarningContainer else semantics.mutedCaption,
                    )
                    Box(
                        modifier = Modifier
                            .clip(compactShape)
                            .background(semantics.cardHighest)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        RollingTabularText(
                            text = copy.formatAmount(cost),
                            style = HabitatTextTokens.TabularPrice,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // Delay row with Fast Preview chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Configured: ${state.passConfirmDelaySec}s",
                    style = HabitatTextTokens.TabularKpi,
                    color = semantics.mutedCaption,
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .habitatPress(
                            shape = compactShape,
                            backgroundColor = if (state.fastPreviewDelay) semantics.warningContainer else semantics.card,
                            onClick = { viewModel.setFastPreviewDelay(!state.fastPreviewDelay) },
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (state.fastPreviewDelay) "Fast Preview (5s)" else "Use Full Delay",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.fastPreviewDelay) semantics.onWarningContainer else semantics.mutedCaption,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            // Day Pass 3-row Vacation Cross-Check (Calendar · Tasks · Gemini Risk)
            if (isDayPass) {
                VacationPassCrossCheckCard(
                    result = state.dayPassCrossCheck,
                    onRetry = { viewModel.refreshDayPassCrossCheck() },
                    shape = cardShape,
                )
            }

            // Overlap banner
            if (isDayPass && hourPassActive) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(compactShape)
                        .background(semantics.positiveContainer)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = "Already paused by 1-Hour Pass — Day Pass extends until ${state.resetHourLabel}",
                        style = HabitatTextTokens.RowSubtitle,
                        color = semantics.onPositiveContainer,
                    )
                }
            }

            // SegmentedGroup target checklist
            SegmentedGroup {
                state.targets.forEachIndexed { idx, target ->
                    val playUnavailable = target.isUiHiderGlobal && state.storeFlavor == CurboxFlavor.PLAY_STORE
                    val isOff = target.status == TargetStatus.OFF
                    val extendsFromHour = isDayPass && target.status == TargetStatus.PAUSED &&
                        PassType.HOUR in target.heldByPasses && PassType.DAY !in target.heldByPasses
                    val alreadyPausedSameOrBetter = target.status == TargetStatus.PAUSED && !extendsFromHour
                    val canToggle = !playUnavailable && !isOff && !alreadyPausedSameOrBetter
                    val checked = target.id in selectedIds && canToggle

                    val helperText = when {
                        playUnavailable -> "Unavailable on Play Store"
                        isOff -> "Currently Off"
                        extendsFromHour -> "Paused by 1-Hour Pass · extends to ${state.resetHourLabel}"
                        alreadyPausedSameOrBetter -> "Already paused until ${target.pausedUntilLabel ?: state.resetHourLabel}"
                        target.note != null -> target.note
                        else -> target.category.label
                    }

                    SegmentedSurface(
                        index = idx,
                        count = state.targets.size,
                        containerColor = semantics.card,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedIds = if (isChecked) selectedIds + target.id else selectedIds - target.id
                                },
                                enabled = canToggle,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = MaterialTheme.colorScheme.primary,
                                    checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            )
                            Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = target.name,
                                        style = HabitatTextTokens.RowTitle,
                                        color = if (canToggle) MaterialTheme.colorScheme.onSurface else semantics.mutedCaption,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (target.note == "No API read-back") {
                                        StatusBadge(
                                            label = "No API read-back",
                                            containerColor = semantics.warningContainer,
                                            contentColor = semantics.onWarningContainer,
                                        )
                                    } else if (playUnavailable) {
                                        StatusBadge(
                                            label = "Play N/A",
                                            containerColor = semantics.warningContainer,
                                            contentColor = semantics.onWarningContainer,
                                        )
                                    }
                                }
                                Text(
                                    text = helperText,
                                    style = HabitatTextTokens.RowSubtitle,
                                    color = if (extendsFromHour) semantics.positive else semantics.mutedCaption,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Stop Focus guard row
            SegmentedSwitchRow(
                index = 0,
                count = 1,
                title = "Stop Focus",
                subtitle = if (state.activeFocus == null) "No active Focus session" else "Ends current ${state.activeFocus.groupName} block",
                leadingIcon = Icons.Rounded.TimerOff,
                checked = stopFocus && state.activeFocus != null,
                enabled = state.activeFocus != null,
                containerColor = semantics.card,
                onCheckedChange = { stopFocus = it },
            )

            // Sleek tonal reason input (no harsh outline box!)
            TextField(
                value = reason,
                onValueChange = { reason = it },
                placeholder = { Text("Why right now? (optional note)") },
                maxLines = 2,
                shape = cardShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = semantics.card,
                    unfocusedContainerColor = semantics.card,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            if (nothingSelected) {
                Text(
                    text = "Select at least one target or enable Stop Focus",
                    style = HabitatTextTokens.RowSubtitle,
                    color = semantics.mutedCaption,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HabitatPillButton(
                    onClick = onDismiss,
                    containerColor = semantics.cardHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(0.85f),
                ) {
                    Text("Cancel", maxLines = 1, softWrap = false)
                }
                val crossCheckAllowed = !isDayPass ||
                    (state.dayPassCrossCheck.allowed && !state.dayPassCrossCheck.isChecking)
                val confirmEnabled = remainingSeconds <= 0 &&
                    !nothingSelected &&
                    crossCheckAllowed &&
                    !state.isPassPurchaseInFlight &&
                    cost > 0 &&
                    state.gold >= cost
                HabitatPillButton(
                    onClick = {
                        viewModel.confirmPassPurchase(
                            type = passType,
                            selectedTargetIds = effectiveSelectedIds,
                            stopFocus = activeStopFocus,
                            reason = reason,
                        )
                    },
                    enabled = confirmEnabled,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.weight(1.35f).testTag("pass_confirm_button"),
                ) {
                    if (remainingSeconds > 0) {
                        RollingTabularText(
                            text = "Confirm in ${remainingSeconds}s",
                            style = HabitatTextTokens.TabularKpi,
                            color = LocalContentColor.current,
                            increasing = false,
                        )
                    } else if (isDayPass && state.dayPassCrossCheck.isChecking) {
                        Text(
                            text = "Checking Risk…",
                            style = HabitatTextTokens.TabularKpi,
                            maxLines = 1,
                            softWrap = false,
                        )
                    } else if (isDayPass && !state.dayPassCrossCheck.allowed) {
                        Text(
                            text = "Blocked by Audit",
                            style = HabitatTextTokens.TabularKpi,
                            maxLines = 1,
                            softWrap = false,
                        )
                    } else {
                        Text(
                            text = "Confirm · ${copy.formatAmount(cost)}",
                            style = HabitatTextTokens.TabularKpi,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun VacationPassCrossCheckCard(
    result: VacationPassCheckResult,
    onRetry: () -> Unit,
    shape: androidx.compose.ui.graphics.Shape,
) {
    val semantics = HabitatTheme.colors
    val verdictTint = when {
        result.isChecking -> semantics.warning
        result.allowed -> semantics.positive
        else -> semantics.danger
    }
    Surface(
        shape = shape,
        color = semantics.card,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vacation_pass_crosscheck_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Vacation Day-Pass Audit",
                        style = HabitatTextTokens.RowTitle.copy(fontWeight = FontWeight.Bold),
                        color = verdictTint,
                    )
                    Text(
                        text = result.headline,
                        style = HabitatTextTokens.RowSubtitle,
                        color = semantics.mutedCaption,
                    )
                }
                OutlinedButton(
                    onClick = onRetry,
                    enabled = !result.isChecking,
                    modifier = Modifier.height(48.dp).testTag("vacation_pass_retry_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Retry cross-check", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Retry", maxLines = 1)
                }
            }

            listOf(result.calendarGate, result.tasksGate, result.geminiGate).forEach { gate ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("crosscheck_gate_${gate.name.lowercase().replace(" ", "_")}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (gate.status) {
                        CrossCheckGateStatus.PASSED -> Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "Passed",
                            tint = semantics.positive,
                            modifier = Modifier.size(18.dp),
                        )
                        CrossCheckGateStatus.CHECKING -> CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = semantics.warning,
                        )
                        CrossCheckGateStatus.PENDING -> Icon(
                            Icons.Rounded.HourglassTop,
                            contentDescription = "Pending",
                            tint = semantics.mutedCaption,
                            modifier = Modifier.size(18.dp),
                        )
                        CrossCheckGateStatus.BLOCKED -> Icon(
                            Icons.Rounded.Block,
                            contentDescription = "Blocked",
                            tint = semantics.danger,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = gate.name,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = gate.detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                }
            }
        }
    }
}

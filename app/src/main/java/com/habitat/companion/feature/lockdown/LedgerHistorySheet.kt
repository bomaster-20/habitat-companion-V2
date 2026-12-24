package com.habitat.companion.feature.lockdown

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.components.EmptyStateCard
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.IconWell
import com.habitat.companion.ui.components.IconWellTone
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.SegmentedSurface
import com.habitat.companion.ui.components.StatusBadge
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.components.sheetShape
import com.habitat.companion.ui.state.DeltaTone
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.LedgerEvent
import com.habitat.companion.ui.state.LedgerOrigin
import com.habitat.companion.core.theme.HabitatCorners
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.copy

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LedgerHistorySheet(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val semantics = HabitatTheme.colors
    val frameCfg = LocalFrameConfig.current
    val compactShape = frameCfg.shapeFor(isCompact = true)
    val context = LocalContext.current
    var expandedId by remember { mutableStateOf<String?>(null) }
    val sandboxCount = state.sandboxRowCount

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
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ledger History",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "schema v1 · config v2 · ${state.ledger.size} events",
                        style = HabitatTextTokens.RowSubtitle,
                        color = semantics.mutedCaption,
                    )
                }
                HabitatPillButton(
                    onClick = {
                        val json = state.buildLedgerExportJson()
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Habitat Ledger JSON", json))
                        viewModel.emitSnackbar("Exported ${state.ledger.size} events (habitat-ledger v1)")
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    minHeight = 42.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Text("Export JSON", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                }
            }

            // Guarded Clear Sandbox bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(compactShape)
                    .background(semantics.card)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (sandboxCount > 0) {
                        "Remove $sandboxCount sandbox row${if (sandboxCount == 1) "" else "s"} — real history stays safe"
                    } else {
                        "No sandbox rows"
                    },
                    style = HabitatTextTokens.RowSubtitle,
                    color = if (sandboxCount > 0) MaterialTheme.colorScheme.onSurface else semantics.mutedCaption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                HabitatPillButton(
                    onClick = { viewModel.clearSandboxRows() },
                    enabled = sandboxCount > 0,
                    containerColor = if (sandboxCount > 0) semantics.dangerContainer else semantics.cardHighest,
                    contentColor = if (sandboxCount > 0) semantics.onDangerContainer else semantics.mutedCaption,
                    minHeight = 40.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(15.dp))
                    Text("Clear Sandbox", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                }
            }

            // Connected newest-first SegmentedGroup list (or calm empty state)
            if (state.ledger.isEmpty()) {
                EmptyStateCard(
                    title = "No ledger events yet",
                    subtitle = "Complete a focus session, swap a Frog, or purchase a pass to log entries here.",
                    icon = Icons.Rounded.Schedule,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp),
                    verticalArrangement = Arrangement.spacedBy(HabitatCorners.SegmentedGap),
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    itemsIndexed(
                        items = state.ledger,
                        key = { _, event -> event.id },
                    ) { index, event ->
                        LedgerSegmentedRow(
                            index = index,
                            count = state.ledger.size,
                            event = event,
                            expanded = expandedId == event.id,
                            onToggle = { expandedId = if (expandedId == event.id) null else event.id },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LedgerSegmentedRow(
    index: Int,
    count: Int,
    event: LedgerEvent,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val compactShape = LocalFrameConfig.current.shapeFor(isCompact = true)
    val (icon, iconTone) = when {
        event.origin == LedgerOrigin.SANDBOX -> Icons.Rounded.DeveloperMode to IconWellTone.WARNING
        event.type.contains("PASS") -> Icons.Rounded.Schedule to IconWellTone.WARNING
        event.type.contains("FOCUS") -> Icons.Rounded.Timer to IconWellTone.POSITIVE
        event.type.contains("FROG") -> Icons.Rounded.TaskAlt to IconWellTone.PRIMARY
        event.type.contains("BOOST") -> Icons.Rounded.Bolt to IconWellTone.WARNING
        else -> Icons.Rounded.Shield to IconWellTone.NEUTRAL
    }
    val deltaPills = buildList<Pair<String, DeltaTone>> {
        val d = event.deltas
        if (d.minutes != 0) add((if (d.minutes > 0) "+${d.minutes}m" else "${d.minutes}m") to DeltaTone.NEUTRAL)
        if (d.gold != 0) add(copy.formatAmount(d.gold, signed = true) to if (d.gold > 0) DeltaTone.POSITIVE else DeltaTone.WARNING)
        if (d.xp != 0) add((if (d.xp > 0) "+${d.xp} XP" else "${d.xp} XP") to DeltaTone.POSITIVE)
        if (d.hp != 0) add((if (d.hp > 0) "+${d.hp} HP" else "${d.hp} HP") to if (d.hp > 0) DeltaTone.POSITIVE else DeltaTone.DANGER)
        if (d.debtMinutes != 0) add((if (d.debtMinutes > 0) "+${d.debtMinutes}m debt" else "${d.debtMinutes}m debt") to if (d.debtMinutes < 0) DeltaTone.POSITIVE else DeltaTone.WARNING)
        if (d.stakeGold != 0) add("${copy.formatAmount(d.stakeGold, signed = true)} ${copy.stakeLabel.lowercase()}" to if (d.stakeGold > 0) DeltaTone.POSITIVE else DeltaTone.DANGER)
    }

    SegmentedSurface(
        index = index,
        count = count,
        containerColor = semantics.card,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        onClick = onToggle,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconWell(icon = icon, tone = iconTone, size = 36.dp, iconSize = 18.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = event.title,
                            style = HabitatTextTokens.RowTitle,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (event.origin != LedgerOrigin.USER) {
                            StatusBadge(
                                label = event.origin.name,
                                containerColor = if (event.origin == LedgerOrigin.SANDBOX) semantics.warningContainer else semantics.cardHighest,
                                contentColor = if (event.origin == LedgerOrigin.SANDBOX) semantics.onWarningContainer else semantics.mutedCaption,
                            )
                        }
                        if (event.isUnknownFuture) {
                            StatusBadge(
                                label = "v${event.schemaVersion}",
                                containerColor = semantics.warningContainer,
                                contentColor = semantics.onWarningContainer,
                            )
                        }
                    }
                    Text(
                        text = event.timestampLabel + if (!event.note.isNullOrBlank()) " · ${event.note}" else "",
                        style = HabitatTextTokens.RowSubtitle,
                        color = semantics.mutedCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse JSON" else "Expand JSON",
                    tint = semantics.mutedCaption,
                    modifier = Modifier.size(18.dp),
                )
            }

            if (deltaPills.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(start = 48.dp),
                ) {
                    deltaPills.forEach { (label, tone) ->
                        val (bg, fg) = when (tone) {
                            DeltaTone.POSITIVE -> semantics.positiveContainer to semantics.onPositiveContainer
                            DeltaTone.WARNING -> semantics.warningContainer to semantics.onWarningContainer
                            DeltaTone.DANGER -> semantics.dangerContainer to semantics.onDangerContainer
                            DeltaTone.NEUTRAL -> semantics.cardHighest to MaterialTheme.colorScheme.onSurface
                        }
                        StatusBadge(label = label, containerColor = bg, contentColor = fg)
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .clip(compactShape)
                        .background(semantics.canvas)
                        .padding(12.dp),
                ) {
                    Text(
                        text = event.toPrettyJson(),
                        style = HabitatTextTokens.MonoLog,
                        color = semantics.mutedCaption,
                    )
                }
            }
        }
    }
}

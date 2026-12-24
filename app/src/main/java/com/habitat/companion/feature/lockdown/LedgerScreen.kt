package com.habitat.companion.feature.lockdown

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.components.DotMatrixAnchorRegistry
import com.habitat.companion.ui.components.HabitatCard
import com.habitat.companion.ui.components.HabitatEmptyState
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.dotMatrixAnchorPx
import com.habitat.companion.ui.components.habitatHint
import com.habitat.companion.ui.components.habitatPress
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.feature.settings.walkthroughTarget
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.LedgerEventType
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.copy
import com.habitat.companion.feature.settings.SettingsScreen

@Composable
fun LedgerScreen(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    anchorRegistry: DotMatrixAnchorRegistry,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val cornerPx = with(density) { 14.dp.toPx() }
    val semantics = HabitatTheme.colors
    val stripShape = LocalFrameConfig.current.shapeFor(isCompact = true)

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("ledger_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = bottomPadding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                // Thin header timeline dot-matrix strip
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 32.dp)
                        .clip(stripShape)
                        .background(semantics.cardElevated.copy(alpha = 0.72f))
                        .dotMatrixAnchorPx(HabitatTabId.LEDGER, anchorRegistry, cornerPx)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = "APPEND-ONLY EVENT LOG · ${state.ledger.size} EVENTS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HabitatMono,
                            fontFeatureSettings = "tnum",
                        ),
                        color = semantics.mutedCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            item {
                LedgerInspectorBody(
                    state = state,
                    viewModel = viewModel,
                    maxVisible = 25,
                    modifier = Modifier.walkthroughTarget("ledger_main_card", cornerRadius = 18.dp, padding = 4.dp),
                )
            }
        }
    }
}

/**
 * Reusable filterable Append-Only Ledger inspector shared by LedgerScreen and SettingsScreen.
 * Preserves testTag("open_ledger_button").
 */
@Composable
fun LedgerInspectorBody(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    maxVisible: Int = 6,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val compactShape = LocalFrameConfig.current.shapeFor(isCompact = true)
    val filtered = remember(state.ledger, state.ledgerFilter) {
        state.ledger.filter { state.ledgerFilter == null || it.eventType == state.ledgerFilter }
    }
    val visible = remember(filtered, maxVisible) { filtered.take(maxVisible) }

    HabitatCard(elevated = false, modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Append-Only Ledger",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${filtered.size} matching · ${state.pendingSyncCount} queued",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HabitatMono,
                        fontFeatureSettings = "tnum",
                    ),
                    color = semantics.mutedCaption,
                )
            }
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .habitatPress(
                        shape = compactShape,
                        backgroundColor = semantics.cardHighest,
                        onClick = { viewModel.setShowLedgerSheet(true) },
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("open_ledger_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInFull,
                    contentDescription = "Open full ledger sheet",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.height(14.dp),
                )
                Text(
                    text = "Full",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val allActive = state.ledgerFilter == null
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .habitatPress(
                        shape = compactShape,
                        backgroundColor = if (allActive) MaterialTheme.colorScheme.primary else semantics.cardHighest,
                        onClick = { viewModel.setLedgerFilter(null) },
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "All",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (allActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                )
            }
            LedgerEventType.entries.forEach { eventType ->
                val active = state.ledgerFilter == eventType
                val label = if (eventType == LedgerEventType.GOLD) copy.currency else eventType.label
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .habitatPress(
                            shape = compactShape,
                            backgroundColor = if (active) MaterialTheme.colorScheme.primary else semantics.cardHighest,
                            onClick = { viewModel.setLedgerFilter(eventType) },
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (visible.isEmpty()) {
            HabitatEmptyState(
                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                title = if (state.ledgerFilter != null) "No matching events" else "Ledger is empty",
                body = if (state.ledgerFilter != null) {
                    "No append-only events match the ${state.ledgerFilter.label} filter yet."
                } else {
                    "Complete a focus session, unlock an Aspect, or log a rite to populate the ledger."
                },
                actionLabel = if (state.ledgerFilter != null) "Show All" else null,
                onAction = if (state.ledgerFilter != null) {
                    { viewModel.setLedgerFilter(null) }
                } else {
                    null
                },
            )
        } else {
            visible.forEachIndexed { idx, event ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .habitatHint("ledger_event", "L#${event.lamportSeq}")
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "L#${event.lamportSeq} · ${event.deviceId} · ${event.syncStatus.label}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HabitatMono,
                            fontFeatureSettings = "tnum",
                        ),
                        color = semantics.mutedCaption,
                        maxLines = 1,
                    )
                }
                if (event.goldDelta != 0) {
                    val sign = if (event.goldDelta > 0) "+" else ""
                    Text(
                        text = "$sign${event.goldDelta}${copy.currencyUnit}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = HabitatMono,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (event.goldDelta > 0) semantics.positive else semantics.danger,
                    )
                }
            }
            if (idx < visible.lastIndex) {
                HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.4f))
            }
            }
        }
    }
}

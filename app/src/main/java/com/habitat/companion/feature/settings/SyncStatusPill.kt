package com.habitat.companion.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.sync.SyncHealthState
import com.habitat.companion.core.sync.SyncStatusSnapshot
import com.habitat.companion.ui.components.habitatPress
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme

/**
 * Compact top-bar `SYNC` status pill with color-coded health dot:
 * - Green: synced / idle
 * - Blue spinner: syncing now
 * - Amber: offline with queued outbox or auth reconnect needed
 * - Red: sync error
 * - Muted: unconfigured (tap to pick sync transport)
 */
@Composable
fun SyncStatusPill(
    snapshot: SyncStatusSnapshot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compactMode: Boolean = false,
) {
    val semantics = HabitatTheme.colors
    val dotColor = when (snapshot.health) {
        SyncHealthState.IDLE_SYNCED -> semantics.positive
        SyncHealthState.SYNCING -> MaterialTheme.colorScheme.primary
        SyncHealthState.OFFLINE_PENDING, SyncHealthState.AUTH_NEEDED -> semantics.warning
        SyncHealthState.ERROR -> MaterialTheme.colorScheme.error
        SyncHealthState.UNCONFIGURED -> semantics.mutedCaption
    }
    val shortLabel = when {
        snapshot.health == SyncHealthState.SYNCING -> "SYNC"
        snapshot.health == SyncHealthState.AUTH_NEEDED -> "AUTH"
        snapshot.health == SyncHealthState.ERROR -> "ERR"
        snapshot.pendingOutboxCount > 0 -> "${snapshot.pendingOutboxCount}Q"
        snapshot.health == SyncHealthState.UNCONFIGURED -> if (compactMode) "S" else "SYNC"
        else -> if (compactMode) "OK" else "SYNC"
    }
    val summary = when (snapshot.health) {
        SyncHealthState.IDLE_SYNCED -> "Sync healthy, all changes synced"
        SyncHealthState.SYNCING -> "Sync in progress"
        SyncHealthState.OFFLINE_PENDING -> "Sync offline, ${snapshot.pendingOutboxCount} queued changes"
        SyncHealthState.AUTH_NEEDED -> "Google Drive authorization needed"
        SyncHealthState.ERROR -> "Sync error: ${snapshot.statusMessage}"
        SyncHealthState.UNCONFIGURED -> "Sync not configured, tap to set up"
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics { contentDescription = summary }
            .habitatPress(
                shape = CircleShape,
                backgroundColor = semantics.cardElevated.copy(alpha = 0.94f),
                border = BorderStroke(0.75.dp, semantics.subtleBorder),
                onClick = onClick,
            )
            .padding(horizontal = if (compactMode) 7.dp else 9.dp, vertical = 6.dp)
            .testTag("sync_status_pill"),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (snapshot.health == SyncHealthState.SYNCING) {
                CircularProgressIndicator(
                    modifier = Modifier.size(8.dp),
                    strokeWidth = 1.5.dp,
                    color = dotColor,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            }
            Text(
                text = shortLabel,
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

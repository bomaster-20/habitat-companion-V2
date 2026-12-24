package com.habitat.companion.feature.lockdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.curbox.SystemApiSnapshot
import com.habitat.companion.core.sync.SyncStatusSnapshot
import com.habitat.companion.feature.settings.SyncStatusPill
import com.habitat.companion.feature.settings.SystemApiStatusPill
import com.habitat.companion.feature.settings.walkthroughTarget
import com.habitat.companion.core.theme.HabitatTheme
import kotlinx.coroutines.delay

/**
 * Clean 52.dp frosted top chrome bar centered on the Lockdown product loop:
 * Left: Live Lock status pill (with isolated leaf countdown when unlocked/focusing)
 * Right: Tappable Bum Time chip · compact CB·SZ · SYNC · Settings gear (⚙)
 *
 * Designed to stay readable at 360dp width and 1.3x fontScale without clipping.
 */
@Composable
fun LockdownTopStrip(
    activeBumWindow: ActiveBumWindow?,
    studyFocusActive: Boolean,
    studyFocusEndsLabel: String,
    bankedMinutes: Int,
    systemApiSnapshot: SystemApiSnapshot,
    syncSnapshot: SyncStatusSnapshot,
    compactMode: Boolean,
    onOpenTimeBank: () -> Unit,
    onOpenSystemApi: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenSettings: () -> Unit,
    onWindowExpired: () -> Unit,
    showSettingsGear: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(semantics.canvas.copy(alpha = 0.94f))
            .statusBarsPadding()
            .displayCutoutPadding()
            .then(
                Modifier.let { m ->
                    com.habitat.companion.feature.settings.WalkthroughTarget.TOP_STATUS_STRIP.let { t ->
                        m.walkthroughTarget(t, cornerRadius = 14.dp, padding = 2.dp)
                    }
                },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left: Live Lock / Unlocked Timer Pill
            LockStatusPill(
                activeBumWindow = activeBumWindow,
                studyFocusActive = studyFocusActive,
                studyFocusEndsLabel = studyFocusEndsLabel,
                onWindowExpired = onWindowExpired,
                modifier = Modifier.weight(1f, fill = false),
            )

            Spacer(Modifier.weight(1f))

            // Tappable Bum Time Chip
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = semantics.cardElevated,
                border = BorderStroke(0.75.dp, semantics.subtleBorder),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onOpenTimeBank)
                    .testTag("top_bum_time_chip"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = "Bum Time balance",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "${bankedMinutes}m",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (!compactMode) {
                SyncStatusPill(
                    snapshot = syncSnapshot,
                    compactMode = false,
                    onClick = onOpenSync,
                )
            }

            SystemApiStatusPill(
                snapshot = systemApiSnapshot,
                onClick = onOpenSystemApi,
            )

            if (showSettingsGear) {
                // Persistent Settings Gear (hidden when FLOATING_PILL shows detached circular Settings button)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenSettings)
                        .testTag("top_settings_gear"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(semantics.cardElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Open Settings",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(0.75.dp)
                .background(semantics.subtleBorder.copy(alpha = 0.55f)),
        )
    }
}

/**
 * Isolated leaf composable for the lock state pill so 1-second timer ticks never
 * cause the parent screen or navigation shell to recompose.
 */
@Composable
private fun LockStatusPill(
    activeBumWindow: ActiveBumWindow?,
    studyFocusActive: Boolean,
    studyFocusEndsLabel: String,
    onWindowExpired: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    var nowMs by remember(activeBumWindow?.sessionId) { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(activeBumWindow?.sessionId, activeBumWindow?.endsAtMs) {
        val window = activeBumWindow ?: return@LaunchedEffect
        while (true) {
            val current = System.currentTimeMillis()
            nowMs = current
            if (!window.isActiveAt(current)) {
                onWindowExpired()
                break
            }
            delay(1_000L)
        }
    }

    val isUnlocked = activeBumWindow != null && activeBumWindow.isActiveAt(nowMs)
    val pillColor = when {
        isUnlocked -> semantics.positive.copy(alpha = 0.16f)
        studyFocusActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        else -> semantics.cardElevated
    }
    val tint = when {
        isUnlocked -> semantics.positive
        studyFocusActive -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when {
        isUnlocked -> semantics.positive.copy(alpha = 0.45f)
        studyFocusActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else -> semantics.subtleBorder
    }
    val labelText = when {
        isUnlocked -> TimeBankEngine.formatCountdownMmSs(activeBumWindow?.remainingMsAt(nowMs) ?: 0L)
        studyFocusActive -> "FOCUS ${studyFocusEndsLabel.take(5)}"
        else -> "LOCKED"
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = pillColor,
        border = BorderStroke(0.75.dp, borderColor),
        modifier = modifier.testTag("top_lock_status_pill"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                contentDescription = if (isUnlocked) "Unlocked" else "Locked",
                tint = tint,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = tint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

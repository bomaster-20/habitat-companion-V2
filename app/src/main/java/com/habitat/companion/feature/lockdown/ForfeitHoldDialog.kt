package com.habitat.companion.feature.lockdown

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.pixelBorder
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.state.FocusState
import com.habitat.companion.ui.state.HabitatUiState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.minimumInteractiveComponentSize
import com.habitat.companion.ui.components.LocalHintController
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.copy
import kotlinx.coroutines.delay

/**
 * Tactile 1.5s hold-to-forfeit confirmation dialog replacing instant accidental abort.
 */
@Composable
fun ForfeitHoldDialog(
    state: HabitatUiState,
    onConfirmForfeit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val frameCfg = LocalFrameConfig.current
    val dialogShape = frameCfg.shapeFor(isHero = true)
    val bayShape = frameCfg.shapeFor(isCompact = true)
    val session = state.activeFocus
    val stakeAtRisk = session?.stake ?: 0
    val minutesLost = ((session?.totalSeconds ?: 0) / 60).coerceAtLeast(1)

    var holding by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(holding) {
        if (holding) {
            val stepMs = 30L
            val totalMs = 3000f
            while (holding && holdProgress < 1f) {
                delay(stepMs)
                holdProgress = (holdProgress + stepMs / totalMs).coerceAtMost(1f)
            }
            if (holdProgress >= 1f) {
                holding = false
                onConfirmForfeit()
            }
        } else {
            holdProgress = 0f
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .clip(dialogShape)
                .background(semantics.sheetContainer)
                .pixelBorder(dialogShape, semantics.danger.copy(alpha = 0.45f), 1.dp)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val hintController = LocalHintController.current
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "BAIL OUT / FORFEIT?",
                    style = HabitatTextTokens.MonoCaption.copy(fontWeight = FontWeight.Bold),
                    color = semantics.danger,
                )
                IconButton(
                    onClick = { hintController.show("focus_forfeit") },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                        contentDescription = "About hold-to-forfeit",
                        tint = semantics.mutedCaption,
                    )
                }
            }
            Text(
                text = "Breaking focus triggers immediate penalties:",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )

            // Clean layered forfeit hold meter
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(bayShape)
                    .background(semantics.cardElevated)
                    .pixelBorder(bayShape, semantics.danger.copy(alpha = 0.25f + holdProgress * 0.65f), 1.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (holdProgress > 0.02f) "Hold to confirm forfeit (${(holdProgress * 100).toInt()}%)" else "Press and hold below to confirm break",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (holdProgress > 0.02f) semantics.danger else semantics.mutedCaption,
                    )
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { holdProgress.coerceIn(0f, 1f) },
                        color = semantics.danger,
                        trackColor = semantics.cardHighest,
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    )
                }
            }

            ConsequenceRow(
                label = "Escrowed ${copy.currency} Burned",
                value = when {
                    stakeAtRisk <= 0 -> copy.formatAmount(0)
                    copy.tone == com.habitat.companion.ui.state.ThemeTone.ABYSSAL_ARCHIVE -> "${copy.formatAmount(stakeAtRisk)} → Ash"
                    else -> "${copy.formatAmount(stakeAtRisk)} forfeited"
                },
            )
            ConsequenceRow("Combo Reset", "${state.comboMultiplier}× → 1.0×")
            ConsequenceRow("Weekly Boss HP Lost", "-$minutesLost dmg forfeited")
            ConsequenceRow("Curbox Cooldown", "30s Break-Glass lock")

            Spacer(modifier = Modifier.height(4.dp))

            // Hold for 3 Seconds destructive progress bar button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(CircleShape)
                    .background(semantics.dangerContainer)
                    .border(1.dp, semantics.danger.copy(alpha = 0.5f), CircleShape)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            holding = true
                            try {
                                waitForUpOrCancellation()
                            } finally {
                                holding = false
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .fillMaxWidth(holdProgress)
                        .background(semantics.danger),
                )
                Text(
                    text = if (holding) "Keep holding… ${((1f - holdProgress) * 3f).coerceAtLeast(0.1f).let { "%.1f".format(it) }}s" else "Hold 3s to Forfeit",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (holdProgress > 0.45f) MaterialTheme.colorScheme.onError else semantics.onDangerContainer,
                )
            }

            HabitatPillButton(
                onClick = onDismiss,
                containerColor = semantics.cardHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Stay Focused")
            }
        }
    }
}

@Composable
private fun ConsequenceRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = HabitatTheme.colors.mutedCaption)
        Text(value, style = HabitatTextTokens.MonoCaption.copy(fontWeight = FontWeight.Bold), color = HabitatTheme.colors.danger)
    }
}

package com.habitat.companion.feature.lockdown

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.pixelBorder
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.state.SessionReceipt
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.copy

/**
 * Thermal / dot-matrix session receipt ticket displayed right after RewardBurstOverlay completes.
 */
@Composable
fun SessionReceiptDialog(
    receipt: SessionReceipt,
    onDismiss: () -> Unit,
    onToggleThought: (String) -> Unit = {},
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val frameCfg = LocalFrameConfig.current
    val dotColor = semantics.mutedCaption.copy(alpha = 0.4f)
    val shape = frameCfg.shapeFor(isHero = true)
    val compactShape = frameCfg.shapeFor(isCompact = true)

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .clip(shape)
                .background(semantics.sheetContainer, shape)
                .pixelBorder(shape, semantics.subtleBorder, 1.dp)
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "SESSION RECEIPT",
                style = HabitatTextTokens.MonoCaption.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "${receipt.durationMinutes} min · ${receipt.loadoutLabel}",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )

            // Dotted thermal perforation divider
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
            ) {
                val step = 9.dp.toPx()
                var x = 4.dp.toPx()
                while (x < size.width) {
                    drawCircle(color = dotColor, radius = 1.6.dp.toPx(), center = Offset(x, size.height * 0.5f))
                    x += step
                }
            }

            ReceiptRow("Combo Multiplier", "${receipt.comboMultiplier}×")
            ReceiptRow("Stake Outcome", receipt.stakeOutcome)
            ReceiptRow("Weekly Boss Damage", "-${receipt.bossDamage} HP")
            ReceiptRow("${copy.currency} Delta", copy.formatAmount(receipt.goldDelta, signed = true))
            ReceiptRow("XP Earned", "+${receipt.xpDelta} XP")

            if (receipt.parkedThoughts.isNotEmpty()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                ) {
                    val step = 9.dp.toPx()
                    var x = 4.dp.toPx()
                    while (x < size.width) {
                        drawCircle(color = dotColor, radius = 1.6.dp.toPx(), center = Offset(x, size.height * 0.5f))
                        x += step
                    }
                }
                Text(
                    text = "PARKED DISTRACTIONS (${receipt.parkedThoughts.size})",
                    style = HabitatTextTokens.MonoCaption.copy(fontWeight = FontWeight.Bold),
                    color = semantics.warning,
                )
                receipt.parkedThoughts.forEach { thought ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(compactShape)
                            .background(semantics.cardElevated.copy(alpha = 0.7f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Checkbox(
                            checked = thought.checked,
                            onCheckedChange = { onToggleThought(thought.id) },
                        )
                        Text(
                            text = thought.text,
                            style = MaterialTheme.typography.bodySmall.copy(
                                textDecoration = if (thought.checked) {
                                    androidx.compose.ui.text.style.TextDecoration.LineThrough
                                } else {
                                    null
                                },
                            ),
                            color = if (thought.checked) semantics.mutedCaption else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
            ) {
                val step = 9.dp.toPx()
                var x = 4.dp.toPx()
                while (x < size.width) {
                    drawCircle(color = dotColor, radius = 1.6.dp.toPx(), center = Offset(x, size.height * 0.5f))
                    x += step
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("LEDGER EVENT ID", style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption)
                Text(receipt.eventId, style = HabitatTextTokens.MonoCaption, color = semantics.mutedCaption)
            }

            Spacer(modifier = Modifier.height(6.dp))
            HabitatPillButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Done")
            }
        }
    }
}

@Composable
private fun ReceiptRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = HabitatTheme.colors.mutedCaption)
        Text(
            value,
            style = HabitatTextTokens.MonoCaption.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

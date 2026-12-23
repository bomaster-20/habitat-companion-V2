package com.habitat.companion.ui.lockdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.anki.AnkiAccessState
import com.habitat.companion.core.anki.AnkiPrefsState
import com.habitat.companion.core.anki.AnkiVerificationMode
import com.habitat.companion.core.lockdown.TimeBankRules
import com.habitat.companion.ui.theme.HabitatTheme

/**
 * Clean AnkiDroid settings card embedded inside SettingsScreen.
 */
@Composable
fun AnkiSettingsCard(
    accessState: AnkiAccessState,
    prefs: AnkiPrefsState,
    deckCount: Int,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onUpdatePrefs: ((AnkiPrefsState) -> AnkiPrefsState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AnkiDroid Verification",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = "${accessState.label} · ${prefs.trackedDeckIds.size} tracked · $deckCount found",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                    )
                }
                if (accessState == AnkiAccessState.PERMISSION_REQUIRED) {
                    Button(
                        onClick = onRequestPermission,
                        modifier = Modifier.height(48.dp).testTag("settings_anki_grant_button"),
                    ) {
                        Text("Allow", maxLines = 1)
                    }
                } else {
                    OutlinedButton(
                        onClick = onRefresh,
                        modifier = Modifier.height(48.dp).testTag("settings_anki_refresh_button"),
                    ) {
                        Text("Refresh", maxLines = 1)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnkiVerificationMode.entries.forEach { mode ->
                    FilterChip(
                        selected = prefs.mode == mode,
                        onClick = { onUpdatePrefs { it.copy(mode = mode) } },
                        label = { Text(mode.shortLabel) },
                        modifier = Modifier.height(48.dp),
                    )
                }
            }

            Text(
                text = "Daily rollover hour (${prefs.timezoneId}): ${prefs.rolloverHour}:00",
                style = MaterialTheme.typography.labelSmall,
                color = semantics.mutedCaption,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 3, 4, 5).forEach { hr ->
                    FilterChip(
                        selected = prefs.rolloverHour == hr,
                        onClick = { onUpdatePrefs { it.copy(rolloverHour = hr) } },
                        label = { Text("${hr}:00") },
                        modifier = Modifier.height(48.dp),
                    )
                }
            }
        }
    }
}

/**
 * Clean editable Bum Time earn/refund rules card embedded inside SettingsScreen.
 */
@Composable
fun LockRulesSettingsCard(
    rules: TimeBankRules,
    onUpdateRules: ((TimeBankRules) -> TimeBankRules) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Lockdown & Bum Time Rules",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            RuleStepperRow(
                label = "25m Focus payout",
                valueLabel = "+${rules.focusMinutesPer25}m",
                onMinus = { onUpdateRules { it.copy(focusMinutesPer25 = (it.focusMinutesPer25 - 1).coerceAtLeast(1)) } },
                onPlus = { onUpdateRules { it.copy(focusMinutesPer25 = (it.focusMinutesPer25 + 1).coerceAtMost(30)) } },
            )
            RuleStepperRow(
                label = "AI photo proof bonus",
                valueLabel = "+${rules.aiProofBonusMinutes}m",
                onMinus = { onUpdateRules { it.copy(aiProofBonusMinutes = (it.aiProofBonusMinutes - 5).coerceAtLeast(0)) } },
                onPlus = { onUpdateRules { it.copy(aiProofBonusMinutes = (it.aiProofBonusMinutes + 5).coerceAtMost(45)) } },
            )
            RuleStepperRow(
                label = "Anki 0 Due payout",
                valueLabel = "+${rules.ankiClearMinutes}m",
                onMinus = { onUpdateRules { it.copy(ankiClearMinutes = (it.ankiClearMinutes - 5).coerceAtLeast(5)) } },
                onPlus = { onUpdateRules { it.copy(ankiClearMinutes = (it.ankiClearMinutes + 5).coerceAtMost(60)) } },
            )
            RuleStepperRow(
                label = "Gold cost per 10m",
                valueLabel = "${rules.goldCostPer10Min}g",
                onMinus = { onUpdateRules { it.copy(goldCostPer10Min = (it.goldCostPer10Min - 5).coerceAtLeast(5)) } },
                onPlus = { onUpdateRules { it.copy(goldCostPer10Min = (it.goldCostPer10Min + 5).coerceAtMost(100)) } },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Refund unused minutes", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                    Text("Re-locking early returns whole remaining minutes", style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption)
                }
                Switch(
                    checked = rules.refundOnEarlyRelock,
                    onCheckedChange = { checked -> onUpdateRules { it.copy(refundOnEarlyRelock = checked) } },
                )
            }
        }
    }
}

@Composable
private fun RuleStepperRow(
    label: String,
    valueLabel: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(onClick = onMinus, modifier = Modifier.widthIn(min = 48.dp).height(48.dp)) {
                Text("−")
            }
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.primary,
            )
            OutlinedButton(onClick = onPlus, modifier = Modifier.widthIn(min = 48.dp).height(48.dp)) {
                Text("+")
            }
        }
    }
}

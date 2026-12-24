package com.habitat.companion.feature.lockdown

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
import com.habitat.companion.feature.anki.AnkiAccessState
import com.habitat.companion.feature.anki.AnkiPrefsState
import com.habitat.companion.feature.anki.AnkiVerificationMode
import com.habitat.companion.core.theme.HabitatTheme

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
    onDelayedRuleChange: ((key: String, label: String, newValueJson: String, direction: SettingsChangeDirection, applyNow: () -> Unit) -> Unit)? = null,
) {
    val semantics = HabitatTheme.colors
    fun applyRule(
        key: String,
        label: String,
        newValueJson: String,
        direction: SettingsChangeDirection,
        transform: (TimeBankRules) -> TimeBankRules,
    ) {
        val applyNow = { onUpdateRules(transform) }
        if (onDelayedRuleChange != null) {
            onDelayedRuleChange(key, label, newValueJson, direction, applyNow)
        } else {
            applyNow()
        }
    }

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
                onMinus = {
                    val next = (rules.focusMinutesPer25 - 1).coerceAtLeast(1)
                    applyRule("focusMinutesPer25", "Focus payout ${rules.focusMinutesPer25}m → ${next}m", "$next",
                        SettingsChangeDelayEngine.classifyNumeric(rules.focusMinutesPer25, next, higherIsStricter = false)) {
                        it.copy(focusMinutesPer25 = next)
                    }
                },
                onPlus = {
                    val next = (rules.focusMinutesPer25 + 1).coerceAtMost(30)
                    applyRule("focusMinutesPer25", "Raise Focus payout ${rules.focusMinutesPer25}m → ${next}m", "$next",
                        SettingsChangeDelayEngine.classifyNumeric(rules.focusMinutesPer25, next, higherIsStricter = false)) {
                        it.copy(focusMinutesPer25 = next)
                    }
                },
            )
            RuleStepperRow(
                label = "AI photo proof bonus",
                valueLabel = "+${rules.aiProofBonusMinutes}m",
                onMinus = {
                    val next = (rules.aiProofBonusMinutes - 5).coerceAtLeast(0)
                    applyRule("aiProofBonusMinutes", "Proof bonus ${rules.aiProofBonusMinutes}m → ${next}m", "$next",
                        SettingsChangeDelayEngine.classifyNumeric(rules.aiProofBonusMinutes, next, higherIsStricter = false)) {
                        it.copy(aiProofBonusMinutes = next)
                    }
                },
                onPlus = {
                    val next = (rules.aiProofBonusMinutes + 5).coerceAtMost(45)
                    applyRule("aiProofBonusMinutes", "Raise proof bonus ${rules.aiProofBonusMinutes}m → ${next}m", "$next",
                        SettingsChangeDelayEngine.classifyNumeric(rules.aiProofBonusMinutes, next, higherIsStricter = false)) {
                        it.copy(aiProofBonusMinutes = next)
                    }
                },
            )
            RuleStepperRow(
                label = "Gold cost per 10m",
                valueLabel = "${rules.goldCostPer10Min}g",
                onMinus = {
                    val next = (rules.goldCostPer10Min - 5).coerceAtLeast(5)
                    applyRule("goldCostPer10Min", "Lower Gold cost ${rules.goldCostPer10Min}g → ${next}g", "$next",
                        SettingsChangeDelayEngine.classifyNumeric(rules.goldCostPer10Min, next, higherIsStricter = true)) {
                        it.copy(goldCostPer10Min = next)
                    }
                },
                onPlus = {
                    val next = (rules.goldCostPer10Min + 5).coerceAtMost(100)
                    applyRule("goldCostPer10Min", "Raise Gold cost ${rules.goldCostPer10Min}g → ${next}g", "$next",
                        SettingsChangeDelayEngine.classifyNumeric(rules.goldCostPer10Min, next, higherIsStricter = true)) {
                        it.copy(goldCostPer10Min = next)
                    }
                },
            )
            Text(
                text = "Weekend Piggy Bank days (Egypt default: Fri–Sat)",
                style = MaterialTheme.typography.labelSmall,
                color = semantics.mutedCaption,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WeekendPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = rules.weekendPreset == preset,
                        onClick = {
                            if (preset != rules.weekendPreset) {
                                applyRule(
                                    "weekendPreset",
                                    "Switch weekend days to ${preset.label}",
                                    preset.name,
                                    SettingsChangeDirection.LOOSER,
                                ) { it.copy(weekendPreset = preset) }
                            }
                        },
                        label = { Text(preset.label) },
                        modifier = Modifier.height(48.dp),
                    )
                }
            }
            RuleStepperRow(
                label = "Daily cap · LAB",
                valueLabel = "${rules.dailyCapLabMinutes}m",
                onMinus = {
                    val next = (rules.dailyCapLabMinutes - 5).coerceAtLeast(10)
                    applyRule("dailyCapLabMinutes", "LAB cap ${rules.dailyCapLabMinutes}m → ${next}m", "$next",
                        SettingsChangeDelayEngine.classifyNumeric(rules.dailyCapLabMinutes, next, higherIsStricter = false)) {
                        it.copy(dailyCapLabMinutes = next)
                    }
                },
                onPlus = {
                    val next = (rules.dailyCapLabMinutes + 5).coerceAtMost(120)
                    applyRule("dailyCapLabMinutes", "Raise LAB cap ${rules.dailyCapLabMinutes}m → ${next}m", "$next",
                        SettingsChangeDelayEngine.classifyNumeric(rules.dailyCapLabMinutes, next, higherIsStricter = false)) {
                        it.copy(dailyCapLabMinutes = next)
                    }
                },
            )
            RuleStepperRow(
                label = "Daily cap · LECTURE",
                valueLabel = "${rules.dailyCapLectureMinutes}m",
                onMinus = {
                    val next = (rules.dailyCapLectureMinutes - 5).coerceAtLeast(10)
                    applyRule("dailyCapLectureMinutes", "LECTURE cap ${rules.dailyCapLectureMinutes}m → ${next}m", "$next",
                        SettingsChangeDelayEngine.classifyNumeric(rules.dailyCapLectureMinutes, next, higherIsStricter = false)) {
                        it.copy(dailyCapLectureMinutes = next)
                    }
                },
                onPlus = {
                    val next = (rules.dailyCapLectureMinutes + 5).coerceAtMost(120)
                    applyRule("dailyCapLectureMinutes", "Raise LECTURE cap ${rules.dailyCapLectureMinutes}m → ${next}m", "$next",
                        SettingsChangeDelayEngine.classifyNumeric(rules.dailyCapLectureMinutes, next, higherIsStricter = false)) {
                        it.copy(dailyCapLectureMinutes = next)
                    }
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Mandatory hand pose check", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                    Text("Disabling waits behind Change Delay", style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption)
                }
                Switch(
                    checked = rules.requireProofPoseCheck,
                    onCheckedChange = { checked ->
                        applyRule("requireProofPoseCheck", "Pose check → ${if (checked) "ON" else "OFF"}", "$checked",
                            SettingsChangeDelayEngine.classifyBoolean(rules.requireProofPoseCheck, checked, trueIsStricter = true)) {
                            it.copy(requireProofPoseCheck = checked)
                        }
                    },
                )
            }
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
            RuleStepperRow(
                label = "Emergency override penalty",
                valueLabel = "-${rules.emergencyOverridePenaltyMinutes}m",
                onMinus = {
                    val next = (rules.emergencyOverridePenaltyMinutes - 5).coerceAtLeast(0)
                    applyRule("emergencyOverridePenaltyMinutes", "Override penalty ${rules.emergencyOverridePenaltyMinutes}m → ${next}m", "$next",
                        SettingsChangeDelayEngine.classifyNumeric(rules.emergencyOverridePenaltyMinutes, next, higherIsStricter = true)) {
                        it.copy(emergencyOverridePenaltyMinutes = next)
                    }
                },
                onPlus = {
                    val next = (rules.emergencyOverridePenaltyMinutes + 5).coerceAtMost(60)
                    applyRule("emergencyOverridePenaltyMinutes", "Raise override penalty ${rules.emergencyOverridePenaltyMinutes}m → ${next}m", "$next",
                        SettingsChangeDelayEngine.classifyNumeric(rules.emergencyOverridePenaltyMinutes, next, higherIsStricter = true)) {
                        it.copy(emergencyOverridePenaltyMinutes = next)
                    }
                },
            )
            RuleStepperRow(
                label = "Emergency override cooldown",
                valueLabel = "${rules.emergencyOverrideCooldownMinutes}m",
                onMinus = {
                    val next = (rules.emergencyOverrideCooldownMinutes - 30).coerceAtLeast(30)
                    applyRule("emergencyOverrideCooldownMinutes", "Shorten override cooldown ${rules.emergencyOverrideCooldownMinutes}m → ${next}m", "$next",
                        SettingsChangeDelayEngine.classifyNumeric(rules.emergencyOverrideCooldownMinutes, next, higherIsStricter = true)) {
                        it.copy(emergencyOverrideCooldownMinutes = next)
                    }
                },
                onPlus = {
                    val next = (rules.emergencyOverrideCooldownMinutes + 30).coerceAtMost(720)
                    applyRule("emergencyOverrideCooldownMinutes", "Raise override cooldown ${rules.emergencyOverrideCooldownMinutes}m → ${next}m", "$next",
                        SettingsChangeDelayEngine.classifyNumeric(rules.emergencyOverrideCooldownMinutes, next, higherIsStricter = true)) {
                        it.copy(emergencyOverrideCooldownMinutes = next)
                    }
                },
            )
        }
    }
}

/**
 * Persistent checklist reminding the user which essential apps stay allowlisted in Curbox
 * across both devices (utilities, Uber, banking, WhatsApp, Messenger, tablet/laptop Telegram).
 */
@Composable
fun EssentialsAllowlistCard(
    items: List<EssentialsAllowlistItem>,
    onToggleItem: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = modifier.fillMaxWidth().testTag("essentials_allowlist_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Essentials Allowlist Checklist",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            Text(
                text = "Keep these essentials excluded from Curbox Tier 1 / Tier 2 locks.",
                style = MaterialTheme.typography.labelSmall,
                color = semantics.mutedCaption,
            )
            items.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = item.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                    Switch(
                        checked = item.enabled,
                        onCheckedChange = { checked -> onToggleItem(item.id, checked) },
                        modifier = Modifier.testTag("essential_toggle_${item.id}"),
                    )
                }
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

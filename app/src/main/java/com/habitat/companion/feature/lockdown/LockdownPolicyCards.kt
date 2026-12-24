package com.habitat.companion.feature.lockdown

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.feature.proofs.EndOfUnitBlockState
import com.habitat.companion.feature.proofs.EndOfUnitProofMode
import kotlinx.coroutines.delay

/** Compact live **Daily Category Earn Caps** bar row for Tasks and Time Bank surfaces. */
@Composable
fun CategoryCapBarsCard(
    categoryEarnedToday: Map<EarnCategory, Int>,
    rules: TimeBankRules,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val tracked = listOf(EarnCategory.LAB, EarnCategory.LECTURE, EarnCategory.TASK, EarnCategory.ANKI)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = modifier.fillMaxWidth().testTag("category_caps_card"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Daily Category Caps (${rules.rolloverHour}:00 reset)",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            tracked.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { cat ->
                        val earned = categoryEarnedToday[cat] ?: 0
                        val cap = rules.capForCategory(cat).coerceAtLeast(1)
                        val ratio = (earned.toFloat() / cap.toFloat()).coerceIn(0f, 1f)
                        val capped = earned >= cap
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${cat.label} $earned/${cap}m",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (capped) FontWeight.Bold else FontWeight.Medium,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = if (capped) semantics.warning else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { ratio },
                                color = if (capped) semantics.warning else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                            )
                            if (capped) {
                                Text(
                                    text = "Daily cap reached ($earned/${cap}m)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantics.warning,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Shows the **Weekend Piggy Bank** balance swept at `12:00 AM` and weekend-only unlock controls. */
@Composable
fun WeekendPiggyBankCard(
    piggyMinutes: Int,
    isWeekendNow: Boolean,
    weekendPreset: WeekendPreset,
    onSpendPiggy: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = semantics.cardHighest,
        border = BorderStroke(0.75.dp, if (isWeekendNow) semantics.positive.copy(alpha = 0.5f) else semantics.subtleBorder),
        modifier = modifier.fillMaxWidth().testTag("weekend_piggy_bank_card"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (isWeekendNow) Icons.Rounded.Savings else Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = if (isWeekendNow) semantics.positive else semantics.mutedCaption,
                        modifier = Modifier.size(18.dp),
                    )
                    Column {
                        Text(
                            text = "Weekend Piggy Bank",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = if (isWeekendNow) {
                                "Weekend active (${weekendPreset.label}) · Ready to spend"
                            } else {
                                "Locked on weekdays · Opens ${weekendPreset.label}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                }
                Text(
                    text = "${piggyMinutes}m",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (isWeekendNow) semantics.positive else MaterialTheme.colorScheme.onSurface,
                )
            }
            if (isWeekendNow && piggyMinutes >= 10) {
                Button(
                    onClick = { onSpendPiggy(10) },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("piggy_bank_spend_10m"),
                ) {
                    Text("Break 10m from Piggy Bank")
                }
            }
        }
    }
}

/**
 * Curbox-style monotonic **Settings Change Delay** card showing the active hold preset
 * (`30s`, `10m`, `1h`, `24h`) and live countdown rows for pending weakening rule changes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsChangeDelayCard(
    activeDelaySeconds: Int,
    pendingChanges: List<PendingSettingChange>,
    onSelectDelayPreset: (Int) -> Unit,
    onApplyReady: (String) -> Unit,
    onCancelPending: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    var nowElapsedMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(pendingChanges.size) {
        if (pendingChanges.isEmpty()) return@LaunchedEffect
        while (true) {
            nowElapsedMs = SystemClock.elapsedRealtime()
            delay(1_000L)
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = modifier.fillMaxWidth().testTag("settings_change_delay_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Column {
                    Text("Anti-Tamper Change Delay", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text(
                        text = "Stricter changes apply immediately. Looser changes wait on the monotonic boot clock.",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SettingsChangeDelayEngine.DELAY_PRESETS_SECONDS.forEach { sec ->
                    FilterChip(
                        selected = activeDelaySeconds == sec,
                        onClick = { onSelectDelayPreset(sec) },
                        label = { Text(SettingsChangeDelayEngine.formatDelayLabel(sec)) },
                        modifier = Modifier.height(48.dp).testTag("delay_preset_${sec}s"),
                    )
                }
            }
            if (pendingChanges.isNotEmpty()) {
                pendingChanges.forEach { item ->
                    val remaining = item.remainingMsAt(nowElapsedMs)
                    val ready = item.isReadyToApplyAt(nowElapsedMs)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = semantics.cardHighest,
                        border = BorderStroke(0.75.dp, if (ready) semantics.warning else semantics.subtleBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(item.label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                            Text(
                                text = if (ready) "Ready to confirm" else "Waiting ${TimeBankEngine.formatCountdownMmSs(remaining)} (reboot-safe monotonic timer)",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = if (ready) semantics.warning else semantics.mutedCaption,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onCancelPending(item.id) },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) {
                                    Text("Cancel")
                                }
                                if (ready) {
                                    Button(
                                        onClick = { onApplyReady(item.id) },
                                        modifier = Modifier.weight(1f).height(48.dp),
                                    ) {
                                        Text("Apply")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Untimed **End-of-Unit Block** card ideal for continuous Notein lectures or MCQ banks on tablets.
 * Mints zero Bum Time until the mandatory End snapshot passes `AI_VERIFIED`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EndOfUnitBlockCard(
    block: EndOfUnitBlockState,
    onStartBlock: (title: String, category: EarnCategory, mode: EndOfUnitProofMode) -> Unit,
    onCompleteWithProof: () -> Unit,
    onCancelBlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    var draftTitle by remember { mutableStateOf("") }
    var draftCategory by remember { mutableStateOf(EarnCategory.LECTURE) }
    var draftMode by remember { mutableStateOf(EndOfUnitProofMode.WORK_SNAPSHOT) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, if (block.isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else semantics.subtleBorder),
        modifier = modifier.fillMaxWidth().testTag("end_of_unit_block_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Column {
                    Text("End-of-Unit Block (Untimed)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text(
                        text = "Zero forced breaks · Submit End snapshot (+ pose) to unlock Bum Time.",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                    )
                }
            }
            if (!block.isActive) {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    label = { Text("Unit title (e.g., Renal Lecture 3 / 40 MCQs)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("eou_title_input"),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(EarnCategory.LECTURE, EarnCategory.LAB, EarnCategory.TASK).forEach { cat ->
                        FilterChip(
                            selected = draftCategory == cat,
                            onClick = { draftCategory = cat },
                            label = { Text(cat.label) },
                            modifier = Modifier.height(48.dp),
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EndOfUnitProofMode.entries.forEach { mode ->
                        FilterChip(
                            selected = draftMode == mode,
                            onClick = { draftMode = mode },
                            label = { Text(mode.label) },
                            modifier = Modifier.height(48.dp),
                        )
                    }
                }
                Button(
                    onClick = {
                        onStartBlock(draftTitle.ifBlank { "${draftCategory.label} Unit" }, draftCategory, draftMode)
                        draftTitle = ""
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("eou_start_button"),
                ) {
                    Text("Start Continuous Block")
                }
            } else {
                Text(
                    text = "${block.title} · ${block.earnCategory.label} · ${block.proofMode.label}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                if (block.lastReason.isNotBlank()) {
                    Text(
                        text = block.lastReason,
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.warning,
                    )
                }
                if (block.lastQuestionsAnswered != null || block.lastScoreText.isNotBlank()) {
                    val parts = listOfNotNull(
                        block.lastQuestionsAnswered?.let { "$it questions" },
                        block.lastScoreText.takeIf { it.isNotBlank() }?.let { "Score: $it" },
                    )
                    Text(
                        text = "Last extraction: ${parts.joinToString(" · ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onCancelBlock,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text("Discard")
                    }
                    Button(
                        onClick = onCompleteWithProof,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("eou_complete_proof_button"),
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("End Proof")
                    }
                }
            }
        }
    }
}

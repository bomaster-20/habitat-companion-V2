package com.habitat.companion.ui.lockdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.anki.AnkiAccessState
import com.habitat.companion.core.anki.AnkiPrefsState
import com.habitat.companion.core.lockdown.ActiveBumWindow
import com.habitat.companion.core.lockdown.TimeBankEngine
import com.habitat.companion.core.lockdown.TimeBankRules
import com.habitat.companion.data.sync.SyncHealthState
import com.habitat.companion.data.sync.SyncStatusSnapshot
import com.habitat.companion.core.curbox.CurboxFsmState
import com.habitat.companion.curbox.SystemApiSnapshot
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.UnifiedTaskStatus
import com.habitat.companion.ui.theme.HabitatTheme
import kotlinx.coroutines.delay

/**
 * Tab 1 — LOCK Command Screen.
 * Single unmistakable mental model: distractions stay locked on both phone & tablet
 * until you study, verify, and spend earned Bum Time.
 *
 * Adapts to a genuine two-pane layout on EXPANDED screens (>= 600dp Honor Pad 10 PaperMatte).
 */
@Composable
fun LockCommandScreen(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    bankedMinutes: Int,
    rules: TimeBankRules,
    activeBumWindow: ActiveBumWindow?,
    ankiAccessState: AnkiAccessState,
    ankiPrefs: AnkiPrefsState,
    ankiTotalDue: Int,
    ankiReviewedToday: Int,
    systemApiSnapshot: SystemApiSnapshot,
    syncSnapshot: SyncStatusSnapshot,
    contentBottomPadding: PaddingValues,
    onOpenTimeBank: () -> Unit,
    onJumpToQuestsAnki: () -> Unit,
    onJumpToQuestsToday: () -> Unit,
    onJumpToBoss: () -> Unit,
    onOpenSystemApi: () -> Unit,
    onOpenSync: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showStopConfirm by remember { mutableStateOf(false) }

    val attentionReason: Pair<String, () -> Unit>? = remember(
        systemApiSnapshot.fsmState,
        ankiAccessState,
        syncSnapshot.health,
    ) {
        when {
            systemApiSnapshot.fsmState != CurboxFsmState.READY -> "Curbox permission needed to lock distractions" to onOpenSystemApi
            ankiAccessState == AnkiAccessState.PERMISSION_REQUIRED -> "Allow AnkiDroid access to verify flashcards" to onJumpToQuestsAnki
            syncSnapshot.health == SyncHealthState.ERROR || syncSnapshot.health == SyncHealthState.AUTH_NEEDED ->
                "Dual-device sync needs attention" to onOpenSync
            else -> null
        }
    }

    val nextQuest = remember(state.unifiedTasksSnapshot.items) {
        state.unifiedTasksSnapshot.items.firstOrNull { it.status == UnifiedTaskStatus.OPEN }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("lock_command_screen"),
    ) {
        val isTwoPane = maxWidth >= 600.dp
        val scrollState = rememberScrollState()

        val heroCard: @Composable () -> Unit = {
            HeroLockBumCard(
                state = state,
                bankedMinutes = bankedMinutes,
                rules = rules,
                activeBumWindow = activeBumWindow,
                onUseBumTime = { mins -> viewModel.spendBumTime(mins) },
                onReLockEarly = { viewModel.reLockEarly() },
                onOpenTimeBank = onOpenTimeBank,
                onTogglePauseFocus = { viewModel.togglePauseFocus() },
                onVerifyAndFinish = { viewModel.openCameraProofForTask(nextQuest?.id) },
                onRequestStopFocus = { showStopConfirm = true },
            )
        }

        val secondaryColumn: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (attentionReason != null) {
                    AttentionBanner(
                        message = attentionReason.first,
                        onClick = attentionReason.second,
                    )
                }
                EarnNowStrip(
                    rules = rules,
                    ankiAccessState = ankiAccessState,
                    ankiPrefs = ankiPrefs,
                    ankiTotalDue = ankiTotalDue,
                    ankiReviewedToday = ankiReviewedToday,
                    nextQuestTitle = nextQuest?.title,
                    nextQuestGateLabel = nextQuest?.proofGate?.label,
                    onClickAnki = onJumpToQuestsAnki,
                    onClickNextQuest = onJumpToQuestsToday,
                    onQuickFocus = { mins ->
                        viewModel.selectDuration(mins)
                        viewModel.startFocus()
                    },
                )
                ActiveBossMiniCard(
                    bossName = state.weeklyBoss.name,
                    currentHp = state.weeklyBoss.currentHp,
                    maxHp = state.weeklyBoss.maxHp,
                    bonusBumMinutes = rules.bossDefeatMinutes,
                    onClick = onJumpToBoss,
                )
            }
        }

        if (isTwoPane) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .padding(contentBottomPadding),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(modifier = Modifier.weight(1.1f)) {
                    heroCard()
                }
                Box(modifier = Modifier.weight(1f)) {
                    secondaryColumn()
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .padding(contentBottomPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                heroCard()
                secondaryColumn()
            }
        }
    }

    if (showStopConfirm) {
        AlertDialog(
            onDismissRequest = { showStopConfirm = false },
            title = { Text("Stop active focus?") },
            text = { Text("Stopping early won't earn Bum Time for this block.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showStopConfirm = false
                        viewModel.forfeitActiveFocus()
                    },
                ) {
                    Text("Stop", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showStopConfirm = false }) {
                    Text("Keep Focusing")
                }
            },
        )
    }
}

@Composable
private fun HeroLockBumCard(
    state: HabitatUiState,
    bankedMinutes: Int,
    rules: TimeBankRules,
    activeBumWindow: ActiveBumWindow?,
    onUseBumTime: (Int) -> Unit,
    onReLockEarly: () -> Unit,
    onOpenTimeBank: () -> Unit,
    onTogglePauseFocus: () -> Unit,
    onVerifyAndFinish: () -> Unit,
    onRequestStopFocus: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    var nowMs by remember(activeBumWindow?.sessionId) { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(activeBumWindow?.sessionId, activeBumWindow?.endsAtMs) {
        val window = activeBumWindow ?: return@LaunchedEffect
        while (true) {
            val current = System.currentTimeMillis()
            nowMs = current
            if (!window.isActiveAt(current)) break
            delay(1_000L)
        }
    }

    val isUnlocked = activeBumWindow != null && activeBumWindow.isActiveAt(nowMs)
    val activeFocus = state.activeFocus

    val borderColor = when {
        isUnlocked -> semantics.positive.copy(alpha = 0.55f)
        activeFocus != null -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        else -> semantics.subtleBorder
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = semantics.cardElevated,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when {
                // STATE B — BUM_TIME_ACTIVE
                isUnlocked && activeBumWindow != null -> {
                    val remainingMs = activeBumWindow.remainingMsAt(nowMs)
                    val totalMs = (activeBumWindow.grantedMinutes * 60_000L).coerceAtLeast(1L)
                    val progress = (remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                    val refundPreview = TimeBankEngine.computeEarlyRelockRefundMinutes(activeBumWindow, nowMs, rules)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(semantics.positive.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = "Unlocked", tint = semantics.positive)
                        }
                        Column {
                            Text(
                                text = "Bum Time Active",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = semantics.positive,
                            )
                            Text(
                                text = "Auto re-locks phone & tablet at 0:00",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.mutedCaption,
                            )
                        }
                    }

                    Text(
                        text = TimeBankEngine.formatCountdownMmSs(remainingMs),
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = semantics.positive,
                        trackColor = semantics.cardHighest,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onReLockEarly,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onSurface),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .testTag("hero_relock_early_button"),
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (refundPreview > 0) "Re-Lock (+${refundPreview}m)" else "Re-Lock Early",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = { onUseBumTime(10) },
                            enabled = bankedMinutes >= 10,
                            modifier = Modifier
                                .weight(0.9f)
                                .height(48.dp)
                                .testTag("hero_extend_10m_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("10m", maxLines = 1)
                        }
                    }
                }

                // STATE C — STUDY_FOCUS
                activeFocus != null -> {
                    val pendingEarn = TimeBankEngine.computeFocusEarnMinutes(activeFocus.totalSeconds / 60, rules)
                    val remainingLabel = TimeBankEngine.formatCountdownMmSs(activeFocus.remainingSeconds * 1_000L)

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
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = activeFocus.loadoutLabel,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = "+${pendingEarn}m",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    Text(
                        text = remainingLabel,
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    LinearProgressIndicator(
                        progress = { activeFocus.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onTogglePauseFocus,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("hero_focus_pause_button"),
                        ) {
                            Icon(
                                if (activeFocus.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (activeFocus.paused) "Resume" else "Pause", maxLines = 1)
                        }
                        Button(
                            onClick = onVerifyAndFinish,
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .testTag("hero_verify_finish_button"),
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Verify", maxLines = 1)
                        }
                    }
                    TextButton(
                        onClick = onRequestStopFocus,
                        modifier = Modifier.align(Alignment.CenterHorizontally).height(48.dp),
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop…", color = MaterialTheme.colorScheme.error)
                    }
                }

                // STATE A — LOCKED
                else -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = "Locked", tint = MaterialTheme.colorScheme.primary)
                        }
                        Column {
                            Text(
                                text = "Distractions Locked",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = "Study & verify to earn Bum Time",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.mutedCaption,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column {
                            Text(
                                text = "BANKED BUM TIME",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.mutedCaption,
                            )
                            Text(
                                text = "${bankedMinutes}m",
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        TextButton(
                            onClick = onOpenTimeBank,
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Exchange")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rules.quickDurations.take(3).forEach { mins ->
                            Button(
                                onClick = { onUseBumTime(mins) },
                                enabled = bankedMinutes >= mins,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("hero_unlock_${mins}m_button"),
                            ) {
                                Text("${mins}m", maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenTimeBank,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("hero_unlock_custom_button"),
                        ) {
                            Text("More", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EarnNowStrip(
    rules: TimeBankRules,
    ankiAccessState: AnkiAccessState,
    ankiPrefs: AnkiPrefsState,
    ankiTotalDue: Int,
    ankiReviewedToday: Int,
    nextQuestTitle: String?,
    nextQuestGateLabel: String?,
    onClickAnki: () -> Unit,
    onClickNextQuest: () -> Unit,
    onQuickFocus: (Int) -> Unit,
) {
    val semantics = HabitatTheme.colors
    val ankiSubtitle = when (ankiAccessState) {
        AnkiAccessState.NOT_INSTALLED -> "Install AnkiDroid to connect decks"
        AnkiAccessState.PERMISSION_REQUIRED -> "Tap to grant read permission"
        AnkiAccessState.READ_ERROR -> "Unable to read decks — tap to retry"
        AnkiAccessState.CONNECTED -> when (ankiPrefs.mode) {
            com.habitat.companion.core.anki.AnkiVerificationMode.CLEAR_DECKS ->
                if (ankiTotalDue == 0 && ankiPrefs.trackedDeckIds.isNotEmpty()) "0 due · Ready to verify!"
                else "$ankiTotalDue due across ${ankiPrefs.trackedDeckIds.size} deck(s)"
            com.habitat.companion.core.anki.AnkiVerificationMode.DAILY_TARGET ->
                "$ankiReviewedToday / ${ankiPrefs.dailyTarget} reviewed today"
        }
    }
    val ankiPayout = when (ankiPrefs.mode) {
        com.habitat.companion.core.anki.AnkiVerificationMode.CLEAR_DECKS -> rules.ankiClearMinutes
        com.habitat.companion.core.anki.AnkiVerificationMode.DAILY_TARGET -> rules.ankiDailyTargetMinutes
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Earn Bum Time Right Now",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )

            // Row 1: AnkiDroid
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = semantics.cardHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClickAnki)
                    .testTag("earn_row_anki"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("AnkiDroid", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                        Text(ankiSubtitle, style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    PayoutPill("+${ankiPayout}m")
                }
            }

            // Row 2: Next Quest
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = semantics.cardHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClickNextQuest)
                    .testTag("earn_row_next_quest"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = nextQuestTitle ?: "Add your next quest",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (!nextQuestGateLabel.isNullOrBlank() && nextQuestGateLabel != "None") {
                                "Gate: $nextQuestGateLabel"
                            } else {
                                "Open Quests to schedule or verify"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                    PayoutPill("+${rules.aiProofBonusMinutes}m")
                }
            }

            // Row 3: Quick Focus buttons (25m | 50m | 90m)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(25, 50, 90).forEach { dur ->
                    val earn = TimeBankEngine.computeFocusEarnMinutes(dur, rules)
                    OutlinedButton(
                        onClick = { onQuickFocus(dur) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("earn_quick_focus_${dur}m"),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                    ) {
                        Text("${dur}m · +${earn}m", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveBossMiniCard(
    bossName: String,
    currentHp: Int,
    maxHp: Int,
    bonusBumMinutes: Int,
    onClick: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val safeMax = maxHp.coerceAtLeast(1)
    val ratio = (currentHp.toFloat() / safeMax.toFloat()).coerceIn(0f, 1f)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("home_boss_mini_card"),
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
                Text(
                    text = bossName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                PayoutPill("Defeat +${bonusBumMinutes}m")
            }
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.error,
                trackColor = semantics.cardHighest,
            )
            Text(
                text = "$currentHp / $safeMax HP remaining",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = semantics.mutedCaption,
            )
        }
    }
}

@Composable
private fun AttentionBanner(message: String, onClick: () -> Unit) {
    val semantics = HabitatTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = semantics.warning.copy(alpha = 0.14f),
        border = BorderStroke(0.75.dp, semantics.warning.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("attention_banner"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = "Attention", tint = semantics.warning, modifier = Modifier.size(18.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text("Fix", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = semantics.warning)
        }
    }
}

@Composable
internal fun PayoutPill(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

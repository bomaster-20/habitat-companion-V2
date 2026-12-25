package com.habitat.companion.feature.lockdown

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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.feature.anki.AnkiAccessState
import com.habitat.companion.feature.anki.AnkiPrefsState
import com.habitat.companion.core.sync.SyncHealthState
import com.habitat.companion.core.sync.SyncStatusSnapshot
import com.habitat.companion.core.curbox.CurboxFsmState
import com.habitat.companion.core.curbox.SystemApiSnapshot
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.feature.tasks.UnifiedTaskStatus
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.feature.settings.walkthroughTarget
import com.habitat.companion.ui.components.HabitatProgressBar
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
    lastEmergencyOverrideAtMs: Long = 0L,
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
    timeBankSummary: TimeBankSummary? = null,
    challengesAndBossesEnabled: Boolean = false,
    onTriggerQuickCommand: (() -> Unit)? = null,
    onRefreshAll: (() -> Unit)? = null,
) {
    var showStopConfirm by remember { mutableStateOf(false) }
    var showEmergencyConfirm by remember { mutableStateOf(false) }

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
        val motionTuning = LocalHabitatMotionTuning.current
        val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
        val pullAction = motionTuning.homePullDownAction
        var pullOffsetPx by remember { mutableFloatStateOf(0f) }
        var pullArmed by remember { mutableStateOf(false) }
        val pullThresholdPx = 150f
        val pullNestedScroll = remember(pullAction, scrollState) {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                override fun onPostScroll(
                    consumed: androidx.compose.ui.geometry.Offset,
                    available: androidx.compose.ui.geometry.Offset,
                    source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
                ): androidx.compose.ui.geometry.Offset {
                    if (pullAction == com.habitat.companion.core.theme.HomePullDownAction.OFF) return androidx.compose.ui.geometry.Offset.Zero
                    if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput &&
                        scrollState.value == 0 && available.y > 0f
                    ) {
                        val next = (pullOffsetPx + available.y * 0.42f).coerceIn(0f, 220f)
                        pullOffsetPx = next
                        val nowArmed = next >= pullThresholdPx
                        if (nowArmed && !pullArmed) {
                            pullArmed = true
                            com.habitat.companion.core.theme.HabitatHaptics.tick(
                                haptics,
                                strong = false,
                                reduceMotion = motionTuning.effectiveReduceMotion,
                            )
                        } else if (!nowArmed) {
                            pullArmed = false
                        }
                        return androidx.compose.ui.geometry.Offset(0f, available.y)
                    }
                    return androidx.compose.ui.geometry.Offset.Zero
                }

                override suspend fun onPostFling(
                    consumed: androidx.compose.ui.unit.Velocity,
                    available: androidx.compose.ui.unit.Velocity,
                ): androidx.compose.ui.unit.Velocity {
                    if (pullArmed) {
                        when (pullAction) {
                            com.habitat.companion.core.theme.HomePullDownAction.QUICK_COMMAND -> onTriggerQuickCommand?.invoke()
                            com.habitat.companion.core.theme.HomePullDownAction.REFRESH_ALL -> onRefreshAll?.invoke()
                            com.habitat.companion.core.theme.HomePullDownAction.OFF -> Unit
                        }
                    }
                    pullArmed = false
                    pullOffsetPx = 0f
                    return androidx.compose.ui.unit.Velocity.Zero
                }
            }
        }

        val heroCard: @Composable () -> Unit = {
            val isDarkNow = androidx.compose.foundation.isSystemInDarkTheme().let { sys ->
                when (state.polarity) {
                    com.habitat.companion.core.theme.ThemePolarity.DARK -> true
                    com.habitat.companion.core.theme.ThemePolarity.LIGHT -> false
                    com.habitat.companion.core.theme.ThemePolarity.AUTO -> sys
                }
            }
            val weeklyBossId = remember(state.weeklyBoss.name) {
                com.habitat.companion.ui.state.BossCatalog.entries
                    .firstOrNull { it.bossId.label.equals(state.weeklyBoss.name, ignoreCase = true) }
                    ?.bossId
                    ?: com.habitat.companion.ui.state.BossCatalog.entries
                        .getOrNull(com.habitat.companion.ui.state.BossCatalog.currentIsoWeekIndex())
                        ?.bossId
            }
            val resolvedArt = remember(
                state.homeCardArtSource,
                state.focusPillConfig.focusArtworkId,
                challengesAndBossesEnabled,
                weeklyBossId,
            ) {
                com.habitat.companion.ui.state.resolveHomeCardArtwork(
                    source = state.homeCardArtSource,
                    selectedFocusArtwork = state.focusPillConfig.focusArtworkId,
                    challengesBossesEnabled = challengesAndBossesEnabled,
                    weeklyBossId = weeklyBossId,
                )
            }
            val nowMs = remember(activeBumWindow?.sessionId, lastEmergencyOverrideAtMs) {
                System.currentTimeMillis()
            }
            val overrideCooldownMs = TimeBankEngine.computeEmergencyOverrideCooldownRemainingMs(
                lastOverrideMs = lastEmergencyOverrideAtMs,
                nowMs = nowMs,
                rules = rules,
            )
            val overrideReady = overrideCooldownMs == 0L
            val overrideCooldownLabel = if (overrideReady) {
                "${rules.emergencyOverrideDurationMinutes}m Emergency Override"
            } else {
                val minsLeft = ((overrideCooldownMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                "Emergency Override (${minsLeft}m cooldown)"
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                com.habitat.companion.feature.settings.ContextTipBanner(
                    tipId = com.habitat.companion.feature.settings.ContextTipIds.HOME_WELCOME,
                    text = "Earn Bum Time with focus sprints or verified tasks. Customize card art anytime in Settings → Appearance.",
                )
                // Bug A FIX: Render strictly ONE unified hero card on Home!
                if (activeBumWindow == null && state.activeFocus == null) {
                    TimeBankHeroCard(
                        bankedMinutes = bankedMinutes,
                        piggyBankMinutes = timeBankSummary?.weekendPiggyBankMinutes ?: 0,
                        earnedTodayMinutes = timeBankSummary?.earnedTodayMinutes ?: 0,
                        spentTodayMinutes = timeBankSummary?.spentTodayMinutes,
                        isUnlocked = false,
                        showArt = state.bumTimeShowArt,
                        isDark = isDarkNow,
                        reduceMotion = state.effectiveReduceMotion,
                        slotAssetKey = resolvedArt.assetKey,
                        focusArtworkId = resolvedArt.focusArtworkId,
                        artworkLabel = resolvedArt.displayLabel,
                        artOpacity = state.homeArtOpacity,
                        artAnimationsEnabled = state.artAnimationsEnabled,
                        bossIdleAmplitude = state.bossIdleAmplitude,
                        bossHitReactionIntensity = state.bossHitReactionIntensity,
                        selectedFocusMinutes = state.selectedDurationMinutes,
                        onSelectFocusMinutes = { viewModel.selectDuration(it) },
                        onUseBumTime = { viewModel.spendBumTime(rules.quickDurations.firstOrNull() ?: 10) },
                        onStartFocus = { viewModel.startFocus() },
                        onOpenLedger = onOpenTimeBank,
                        emergencyOverrideLabel = overrideCooldownLabel,
                        emergencyOverrideEnabled = overrideReady,
                        onRequestEmergencyOverride = { showEmergencyConfirm = true },
                    )
                } else {
                    HeroLockBumCard(
                        state = state,
                        bankedMinutes = bankedMinutes,
                        timeBankSummary = timeBankSummary,
                        rules = rules,
                        activeBumWindow = activeBumWindow,
                        lastEmergencyOverrideAtMs = lastEmergencyOverrideAtMs,
                        onUseBumTime = { mins -> viewModel.spendBumTime(mins) },
                        onReLockEarly = { viewModel.reLockEarly() },
                        onRequestEmergencyOverride = { showEmergencyConfirm = true },
                        onOpenTimeBank = onOpenTimeBank,
                        onStartFocus = { viewModel.startFocus() },
                        onTogglePauseFocus = { viewModel.togglePauseFocus() },
                        onVerifyAndFinish = { viewModel.openCameraProofForTask(nextQuest?.id) },
                        onRequestStopFocus = { showStopConfirm = true },
                    )
                }
            }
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
                    modifier = Modifier.walkthroughTarget(
                        com.habitat.companion.feature.settings.WalkthroughTarget.HOME_PIGGY_AND_ACTIONS,
                        cornerRadius = 18.dp,
                        padding = 4.dp,
                    ),
                )
                DailyRitualsMiniCard(
                    state = state,
                    onSwapFrog = { viewModel.swapFrog() },
                    onCompleteFrog = { viewModel.completeFrog() },
                    modifier = Modifier.walkthroughTarget(
                        com.habitat.companion.feature.settings.WalkthroughTarget.HOME_DAILY_RITUALS,
                        cornerRadius = 18.dp,
                        padding = 4.dp,
                    ),
                )
                if (challengesAndBossesEnabled) {
                    ActiveBossMiniCard(
                        bossName = state.weeklyBoss.name,
                        currentHp = state.weeklyBoss.currentHp,
                        maxHp = state.weeklyBoss.maxHp,
                        bonusBumMinutes = rules.bossDefeatMinutes,
                        onClick = onJumpToBoss,
                    )
                }
            }
        }

        if (pullOffsetPx > 8f && pullAction != com.habitat.companion.core.theme.HomePullDownAction.OFF) {
            Surface(
                shape = CircleShape,
                color = if (pullArmed) MaterialTheme.colorScheme.primaryContainer else HabitatTheme.colors.cardElevated,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = if (pullArmed) 0.7f else 0.3f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp),
            ) {
                Text(
                    text = if (pullArmed) "Release · ${pullAction.label}" else "Pull · ${pullAction.label}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (pullArmed) MaterialTheme.colorScheme.onPrimaryContainer else HabitatTheme.colors.mutedCaption,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        if (isTwoPane) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (pullAction != com.habitat.companion.core.theme.HomePullDownAction.OFF) {
                            Modifier.nestedScroll(pullNestedScroll)
                        } else {
                            Modifier
                        },
                    )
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
                    .then(
                        if (pullAction != com.habitat.companion.core.theme.HomePullDownAction.OFF) {
                            Modifier.nestedScroll(pullNestedScroll)
                        } else {
                            Modifier
                        },
                    )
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

    if (showEmergencyConfirm) {
        val penaltySummary = buildString {
            append("Unlocks distractions for ${rules.emergencyOverrideDurationMinutes}m and auto re-locks at 0:00.\n\n")
            append("• Logs an immutable EMERGENCY_OVERRIDE audit entry\n")
            if (rules.emergencyOverridePenaltyMinutes > 0) {
                append("• Penalty: -${rules.emergencyOverridePenaltyMinutes}m Bum Time\n")
            }
            if (rules.emergencyOverridePenaltyGold > 0) {
                append("• Gold penalty: -${rules.emergencyOverridePenaltyGold}g\n")
            }
            append("• Cooldown: ${rules.emergencyOverrideCooldownMinutes}m before next override\n")
            append("• Early re-lock does not refund override minutes")
        }
        AlertDialog(
            onDismissRequest = { showEmergencyConfirm = false },
            icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = HabitatTheme.colors.warning) },
            title = { Text("Start ${rules.emergencyOverrideDurationMinutes}m Emergency Override?") },
            text = { Text(penaltySummary) },
            confirmButton = {
                Button(
                    onClick = {
                        showEmergencyConfirm = false
                        viewModel.triggerEmergencyOverride()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.height(48.dp).testTag("confirm_emergency_override_button"),
                ) {
                    Text("Override (${rules.emergencyOverrideDurationMinutes}m)")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEmergencyConfirm = false },
                    modifier = Modifier.height(48.dp),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun HeroLockBumCard(
    state: HabitatUiState,
    bankedMinutes: Int,
    timeBankSummary: TimeBankSummary?,
    rules: TimeBankRules,
    activeBumWindow: ActiveBumWindow?,
    lastEmergencyOverrideAtMs: Long,
    onUseBumTime: (Int) -> Unit,
    onReLockEarly: () -> Unit,
    onRequestEmergencyOverride: () -> Unit,
    onOpenTimeBank: () -> Unit,
    onStartFocus: () -> Unit,
    onTogglePauseFocus: () -> Unit,
    onVerifyAndFinish: () -> Unit,
    onRequestStopFocus: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    var nowMs by remember(activeBumWindow?.sessionId, lastEmergencyOverrideAtMs) { mutableLongStateOf(System.currentTimeMillis()) }
    val cooldownActive = TimeBankEngine.computeEmergencyOverrideCooldownRemainingMs(
        lastOverrideMs = lastEmergencyOverrideAtMs,
        nowMs = nowMs,
        rules = rules,
    ) > 0L

    LaunchedEffect(activeBumWindow?.sessionId, activeBumWindow?.endsAtMs, lastEmergencyOverrideAtMs, cooldownActive) {
        if (activeBumWindow == null && !cooldownActive) return@LaunchedEffect
        while (true) {
            val current = System.currentTimeMillis()
            nowMs = current
            val windowStillActive = activeBumWindow?.isActiveAt(current) == true
            val stillCoolingDown = TimeBankEngine.computeEmergencyOverrideCooldownRemainingMs(
                lastOverrideMs = lastEmergencyOverrideAtMs,
                nowMs = current,
                rules = rules,
            ) > 0L
            if (!windowStillActive && !stillCoolingDown) break
            delay(if (windowStillActive) 1_000L else 15_000L)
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
                isUnlocked -> {
                    val remainingMs = activeBumWindow.remainingMsAt(nowMs)
                    val totalMs = (activeBumWindow.grantedMinutes * 60_000L).coerceAtLeast(1L)
                    val progress = (remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                    val refundPreview = TimeBankEngine.computeEarlyRelockRefundMinutes(activeBumWindow, nowMs, rules)

                    val isEmergency = activeBumWindow.isEmergencyOverride
                    val accentColor = if (isEmergency) semantics.warning else semantics.positive
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isEmergency) Icons.Rounded.WarningAmber else Icons.Rounded.LockOpen,
                                contentDescription = if (isEmergency) "Emergency Override Active" else "Unlocked",
                                tint = accentColor,
                            )
                        }
                        Column {
                            Text(
                                text = if (isEmergency) "Emergency Override Active" else "Bum Time Active",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = accentColor,
                            )
                            Text(
                                text = if (isEmergency) "Logged · Auto re-locks at 0:00 (no refund)" else "Auto re-locks phone & tablet at 0:00",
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

                    HabitatProgressBar(
                        progress = progress,
                        color = if (isEmergency) semantics.warning else semantics.positive,
                        trackColor = semantics.cardHighest,
                        allowWavy = true,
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

                    HabitatProgressBar(
                        progress = activeFocus.progress.coerceIn(0f, 1f),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = semantics.cardHighest,
                        allowWavy = true,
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

                    if (timeBankSummary != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = semantics.cardHighest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenTimeBank)
                                .testTag("hero_time_bank_summary"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Savings,
                                        contentDescription = "Piggy bank",
                                        tint = if (timeBankSummary.isWeekendNow) semantics.positive else semantics.mutedCaption,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "Today ${timeBankSummary.todayAvailableMinutes}m · Piggy ${timeBankSummary.weekendPiggyBankMinutes}m",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "+${timeBankSummary.earnedTodayMinutes}m / -${timeBankSummary.spentTodayMinutes}m",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = semantics.mutedCaption,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onStartFocus,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("hero_start_focus_button"),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Start Focus (${state.selectedDurationMinutes}m)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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

                    val cooldownRemainingMs = TimeBankEngine.computeEmergencyOverrideCooldownRemainingMs(
                        lastOverrideMs = lastEmergencyOverrideAtMs,
                        nowMs = nowMs,
                        rules = rules,
                    )
                    val cooldownReady = cooldownRemainingMs == 0L
                    val cooldownLabel = if (cooldownReady) {
                        "${rules.emergencyOverrideDurationMinutes}m Emergency Override"
                    } else {
                        val minsLeft = ((cooldownRemainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                        "Emergency Override (${minsLeft}m cooldown)"
                    }
                    OutlinedButton(
                        onClick = onRequestEmergencyOverride,
                        enabled = cooldownReady,
                        border = BorderStroke(
                            1.dp,
                            if (cooldownReady) semantics.warning.copy(alpha = 0.7f) else semantics.subtleBorder,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("hero_emergency_override_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = "Emergency Override",
                            tint = if (cooldownReady) semantics.warning else semantics.mutedCaption,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = cooldownLabel,
                            color = if (cooldownReady) semantics.warning else semantics.mutedCaption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val hasTrackedDecks = ankiPrefs.trackedDeckIds.isNotEmpty()
    val ankiSubtitle = when (ankiAccessState) {
        AnkiAccessState.NOT_INSTALLED -> "Install AnkiDroid to connect decks"
        AnkiAccessState.PERMISSION_REQUIRED -> "Tap to grant read permission"
        AnkiAccessState.READ_ERROR -> "Unable to read decks — tap to retry"
        AnkiAccessState.CONNECTED -> if (!hasTrackedDecks) {
            "Select decks to enable payout"
        } else when (ankiPrefs.mode) {
            com.habitat.companion.feature.anki.AnkiVerificationMode.CLEAR_DECKS ->
                if (ankiTotalDue == 0) "0 due · Ready to verify!"
                else "$ankiTotalDue due across ${com.habitat.companion.feature.anki.ankiDeckCountLabel(ankiPrefs.trackedDeckIds.size)}"
            com.habitat.companion.feature.anki.AnkiVerificationMode.DAILY_TARGET ->
                "$ankiReviewedToday / ${ankiPrefs.dailyTarget} reviewed today"
        }
    }
    val ankiPayout = when {
        ankiAccessState != AnkiAccessState.CONNECTED || !hasTrackedDecks -> 0
        ankiPrefs.mode == com.habitat.companion.feature.anki.AnkiVerificationMode.CLEAR_DECKS -> rules.ankiClearMinutes
        else -> rules.ankiDailyTargetMinutes
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = modifier.fillMaxWidth(),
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
                        Text(ankiSubtitle, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = semantics.mutedCaption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (ankiPayout > 0) {
                        PayoutPill("+${ankiPayout}m")
                    } else {
                        PayoutPill("Set up")
                    }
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
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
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
                        Text(
                            text = "${dur}m·+${earn}m",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyRitualsMiniCard(
    state: HabitatUiState,
    onSwapFrog: () -> Unit,
    onCompleteFrog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    var showFrogHelp by remember { mutableStateOf(false) }
    val hasFrog = !state.frog.title.isNullOrBlank()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_daily_rituals_card"),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "Eat the Frog · Daily Priority",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    androidx.compose.material3.IconButton(
                        onClick = { showFrogHelp = !showFrogHelp },
                        modifier = Modifier.testTag("home_frog_help_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "About Eat the Frog",
                            tint = semantics.mutedCaption,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (state.dailyBoostAvailable) semantics.positive.copy(alpha = 0.16f) else semantics.cardHighest,
                ) {
                    Text(
                        text = if (state.dailyBoostAvailable) "Daily Boost +15%" else "Daily Boost Used",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (state.dailyBoostAvailable) semantics.positive else semantics.mutedCaption,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            if (showFrogHelp) {
                Text(
                    text = "Pick your single highest-leverage task for today. Completing it triggers the +15% Daily Boost along with bonus Gold and XP.",
                    style = MaterialTheme.typography.labelSmall,
                    color = semantics.mutedCaption,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.frog.title ?: "Pick today's highest-leverage task",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            state.frog.completedToday -> state.frog.lastRewardSummary ?: "Completed today"
                            !hasFrog -> "No priority chosen yet"
                            else -> "Complete priority win for bonus Gold & XP"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.frog.completedToday) semantics.positive else semantics.mutedCaption,
                    )
                }
                if (hasFrog) {
                    OutlinedButton(
                        onClick = onSwapFrog,
                        modifier = Modifier.height(48.dp).testTag("home_swap_frog_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = "Swap priority task", modifier = Modifier.size(16.dp))
                    }
                    Button(
                        onClick = onCompleteFrog,
                        enabled = !state.frog.completedToday,
                        modifier = Modifier.height(48.dp).testTag("home_complete_frog_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) {
                        Text(if (state.frog.completedToday) "Done" else "Complete")
                    }
                } else {
                    Button(
                        onClick = onSwapFrog,
                        modifier = Modifier.height(48.dp).testTag("home_pick_frog_button"),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) {
                        Text("Pick Frog")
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
            HabitatProgressBar(
                progress = ratio,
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

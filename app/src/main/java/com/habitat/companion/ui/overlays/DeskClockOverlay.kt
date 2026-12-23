package com.habitat.companion.ui.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.MatrixBayCanvas
import com.habitat.companion.ui.components.ProceduralDotArt
import com.habitat.companion.ui.components.StipplePointCloudCanvas
import com.habitat.companion.ui.components.habitatHint
import com.habitat.companion.ui.components.monolithCornerTicks
import com.habitat.companion.ui.components.pixelBorder
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.DotArtMode
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.FocusState
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.PointCloudSlot
import com.habitat.companion.ui.state.ThemeTone
import com.habitat.companion.ui.theme.HabitatTextTokens
import com.habitat.companion.ui.theme.HabitatTheme
import com.habitat.companion.ui.theme.RollingTimerText
import com.habitat.companion.ui.theme.copy

/**
 * Fullscreen OLED-dim distraction-free "Desk Clock" mode optimized for tablet stands (Honor Pad 10)
 * and phone landscape/portrait alike.
 */
@Composable
fun DeskClockOverlay(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val visual = HabitatTheme.visual
    val frameCfg = LocalFrameConfig.current
    val cfg = state.focusPillConfig
    val session = state.activeFocus
    val isActive = session != null
    val minutes = if (session != null) session.remainingSeconds / 60 else state.selectedDurationMinutes
    val seconds = if (session != null) session.remainingSeconds % 60 else 0
    val isHigh = state.focusState == FocusState.HIGH_STAKES || state.highStakesEscrowArmed
    val stake = session?.stake ?: if (state.highStakesEscrowArmed) maxOf(state.selectedStake, 50) else state.selectedStake
    val heroShape = frameCfg.shapeFor(isHero = true)
    val activeBossEntry = BossCatalog.byIndex(state.bossSlotIndex)
    val stageSlot = when (cfg.focusArtworkId) {
        FocusArtworkId.FOLLOW_BOSS -> activeBossEntry.slot
        else -> PointCloudSlot(
            assetKey = "focus_${cfg.focusArtworkId.id}",
            focusArtworkId = cfg.focusArtworkId,
            seed = cfg.focusArtworkId.ordinal * 917L + 404L,
        )
    }
    val stageAccent = if (cfg.focusArtworkId == FocusArtworkId.FOLLOW_BOSS) Color(activeBossEntry.accentColorHex) else null
    val voidBg = if (visual.tone == ThemeTone.ABYSSAL_ARCHIVE) Color(0xFF07080A) else Color(0xFF050608)
    val bayBorderColor = if (visual.usesMonolithTicks) {
        visual.crimsonGlowColor.copy(alpha = 0.45f)
    } else {
        cfg.palette.crestDark.copy(alpha = 0.28f)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
    ) {
        val isWide = maxWidth >= 600.dp

        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            // Subtle top status strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.habitatHint("focus_desk_clock", "${state.comboMultiplier}× · ${state.activeCurboxProfile.label}"),
                ) {
                    DeskBadge("${state.comboMultiplier}×", cfg.palette.crestDark)
                    if (stake > 0) DeskBadge("${copy.formatAmount(stake)} ${copy.stakeLabel.lowercase()}", semantics.warning)
                    DeskBadge(state.activeCurboxProfile.label, semantics.mutedCaption)
                }
                IconButton(onClick = { viewModel.setShowDeskClock(false) }) {
                    Icon(
                        imageVector = Icons.Rounded.CloseFullscreen,
                        contentDescription = "Exit Desk Clock",
                        tint = semantics.mutedCaption,
                    )
                }
            }

            // Centerpiece: Oversized MatrixBuffer + giant timer digits
            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1.1f)
                            .height(260.dp)
                            .clip(heroShape)
                            .background(if (cfg.dotArtMode == DotArtMode.STIPPLE_POINT_CLOUD) voidBg else Color(0xFF080A09))
                            .pixelBorder(heroShape, bayBorderColor, frameCfg.borderWidthDp.coerceAtLeast(1f).dp)
                            .monolithCornerTicks(visual.crimsonGlowColor.copy(alpha = 0.65f), visual.usesMonolithTicks)
                            .padding(if (cfg.dotArtMode == DotArtMode.STIPPLE_POINT_CLOUD) 4.dp else 18.dp),
                    ) {
                        DeskClockArtworkBay(
                            state = state,
                            stageSlot = stageSlot,
                            stageAccent = stageAccent,
                            voidBg = voidBg,
                            progress = session?.progress ?: 0f,
                            isHigh = isHigh,
                            socketOutline = frameCfg.socketOutline,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        RollingTimerText(
                            minutes = minutes,
                            seconds = seconds,
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = 96.sp,
                                lineHeight = 100.sp,
                                fontWeight = FontWeight.Light,
                                fontFeatureSettings = "tnum",
                            ),
                            color = Color(0xFFECEFED),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${session?.loadoutLabel ?: state.selectedLoadout.label} · ${state.focusState.label}",
                            style = HabitatTextTokens.MonoCaption,
                            color = Color(0xFF8C9792),
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(heroShape)
                            .background(if (cfg.dotArtMode == DotArtMode.STIPPLE_POINT_CLOUD) voidBg else Color(0xFF080A09))
                            .pixelBorder(heroShape, bayBorderColor, frameCfg.borderWidthDp.coerceAtLeast(1f).dp)
                            .monolithCornerTicks(visual.crimsonGlowColor.copy(alpha = 0.65f), visual.usesMonolithTicks)
                            .padding(if (cfg.dotArtMode == DotArtMode.STIPPLE_POINT_CLOUD) 4.dp else 14.dp),
                    ) {
                        DeskClockArtworkBay(
                            state = state,
                            stageSlot = stageSlot,
                            stageAccent = stageAccent,
                            voidBg = voidBg,
                            progress = session?.progress ?: 0f,
                            isHigh = isHigh,
                            socketOutline = frameCfg.socketOutline,
                        )
                    }
                    Spacer(modifier = Modifier.height(28.dp))
                    RollingTimerText(
                        minutes = minutes,
                        seconds = seconds,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 82.sp,
                            lineHeight = 86.sp,
                            fontWeight = FontWeight.Light,
                            fontFeatureSettings = "tnum",
                        ),
                        color = Color(0xFFECEFED),
                    )
                    Text(
                        text = session?.loadoutLabel ?: state.selectedLoadout.label,
                        style = HabitatTextTokens.MonoCaption,
                        color = Color(0xFF8C9792),
                    )
                }
            }

            // Unobtrusive bottom control row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HabitatPillButton(
                    onClick = { if (isActive) viewModel.togglePauseFocus() else viewModel.startFocus() },
                    containerColor = semantics.cardHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    hintId = if (isActive) "focus_pause" else "focus_start",
                ) {
                    Icon(
                        imageVector = if (isActive && !session.paused) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(if (!isActive) "Start" else if (session.paused) "Resume" else "Pause")
                }
                HabitatPillButton(
                    onClick = { viewModel.setShowParkThoughtSheet(true) },
                    containerColor = semantics.cardHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    hintId = "focus_park_thought",
                    hintValue = "${state.parkedThoughts.size}",
                ) {
                    Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Park (${state.parkedThoughts.size})")
                }
                if (isActive) {
                    HabitatPillButton(
                        onClick = { viewModel.setShowForfeitDialog(true) },
                        containerColor = semantics.dangerContainer,
                        contentColor = semantics.onDangerContainer,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        hintId = "focus_forfeit",
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Bail Out", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun DeskClockArtworkBay(
    state: HabitatUiState,
    stageSlot: PointCloudSlot,
    stageAccent: Color?,
    voidBg: Color,
    progress: Float,
    isHigh: Boolean,
    socketOutline: Boolean,
) {
    val cfg = state.focusPillConfig
    when (cfg.dotArtMode) {
        DotArtMode.STIPPLE_POINT_CLOUD -> StipplePointCloudCanvas(
            slot = stageSlot,
            palette = cfg.palette,
            progress = progress.coerceAtLeast(0.75f),
            brokenSeals = if (cfg.focusArtworkId == FocusArtworkId.FOLLOW_BOSS) state.bossSeals.count { it.broken } else 0,
            bossPhase = state.currentBossPhase,
            isDark = true,
            accentColor = stageAccent,
            backgroundColor = voidBg,
            highContrast = state.accessibility.highContrast,
            reduceMotion = state.effectiveReduceMotion,
            particleBudget = 2400,
        )
        DotArtMode.DOT_MATRIX -> MatrixBayCanvas(
            face = cfg.face,
            shape = cfg.dotShape,
            density = cfg.dotDensity,
            palette = cfg.palette,
            focusState = state.focusState,
            focusProgress = progress,
            glyph = state.selectedLoadout.glyph,
            isDark = true,
            isHighStakes = isHigh,
            highContrast = state.accessibility.highContrast,
            reduceMotion = state.effectiveReduceMotion,
            transitionTriggerKey = state.lastLoadoutSwitchKey,
            socketOutline = socketOutline,
        )
        DotArtMode.ASCII_GLYPH -> ProceduralDotArt(
            slot = stageSlot,
            mode = DotArtMode.ASCII_GLYPH,
            palette = cfg.palette,
            progress = progress.coerceAtLeast(0.75f),
            bossPhase = state.currentBossPhase,
            isDark = true,
            backgroundColor = voidBg,
            highContrast = state.accessibility.highContrast,
            reduceMotion = state.effectiveReduceMotion,
        )
    }
}

@Composable
private fun DeskBadge(label: String, tint: Color) {
    val badgeShape = LocalFrameConfig.current.shapeFor(isCompact = true)
    Box(
        modifier = Modifier
            .clip(badgeShape)
            .background(Color(0xFF141816))
            .border(0.75.dp, tint.copy(alpha = 0.35f), badgeShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(label, style = HabitatTextTokens.MonoCaption, color = tint)
    }
}

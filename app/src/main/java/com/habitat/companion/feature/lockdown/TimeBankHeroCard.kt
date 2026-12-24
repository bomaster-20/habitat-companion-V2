package com.habitat.companion.feature.lockdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.HomeCardLayoutStyle
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.RollingTabularInt
import com.habitat.companion.core.theme.bouncyPress
import com.habitat.companion.feature.rpg.BossRigRenderer
import com.habitat.companion.feature.settings.WalkthroughTarget
import com.habitat.companion.feature.settings.walkthroughTarget
import com.habitat.companion.ui.components.BurstKind
import com.habitat.companion.ui.components.ConnectedGroupAction
import com.habitat.companion.ui.components.CurboxTickRuler
import com.habitat.companion.ui.components.HabitatConnectedButtonGroup
import com.habitat.companion.ui.components.HabitatMorphPrimaryButton
import com.habitat.companion.ui.components.HabitatProgressBar
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.PointCloudSlot

/**
 * Single-Source-of-Truth **Unified Time Bank / Bum Time Hero Card** shared identically between
 * `Home` (`LockCommandScreen`) and `Settings -> Appearance & Feel`'s pinned Live Preview so visual
 * parity is mathematically guaranteed (and fixes Bug A: zero duplicate hero card on Home!).
 *
 * Supports all 3 Phase 8 layout styles (`MODERN`, `EDITORIAL`, `CLASSIC`), independent Curbox-grade
 * articulated `BossRigRenderer` backdrop (`showArt` + `artOpacity`), dual-mode `HabitatProgressBar`
 * (`Standard | Wavy`), optional `CurboxTickRuler`, and Metrolist `HabitatConnectedButtonGroup`.
 */
@Composable
fun TimeBankHeroCard(
    bankedMinutes: Int,
    piggyBankMinutes: Int,
    earnedTodayMinutes: Int,
    isUnlocked: Boolean,
    showArt: Boolean,
    isDark: Boolean,
    reduceMotion: Boolean,
    slotAssetKey: String = FocusArtworkId.ORBITAL_ASTROLABE.id,
    focusArtworkId: FocusArtworkId? = FocusArtworkId.ORBITAL_ASTROLABE,
    artworkLabel: String = "Engraving art",
    onUseBumTime: (() -> Unit)? = null,
    onStartFocus: (() -> Unit)? = null,
    onOpenLedger: (() -> Unit)? = null,
    compactPreview: Boolean = false,
    layoutStyle: HomeCardLayoutStyle = HomeCardLayoutStyle.MODERN,
    artOpacity: Float = 0.45f,
    artAnimationsEnabled: Boolean = true,
    bossIdleAmplitude: Float = 0.75f,
    bossHitReactionIntensity: Float = 0.85f,
    selectedFocusMinutes: Int? = null,
    onSelectFocusMinutes: ((Int) -> Unit)? = null,
    spentTodayMinutes: Int? = null,
    quickDurations: List<Int> = listOf(10, 15, 20),
    onQuickUnlockMinutes: ((Int) -> Unit)? = null,
    emergencyOverrideLabel: String? = null,
    emergencyOverrideEnabled: Boolean = false,
    onRequestEmergencyOverride: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    val cornerDp = tuning.cardCornerDp
    val accent = if (isUnlocked) semantics.positive else MaterialTheme.colorScheme.primary
    val containerColor = if (isDark && tuning.reduceMotion.not() && semantics.canvas == Color.Black) {
        Color(0xFF0A0C10)
    } else if (isDark) {
        semantics.cardElevated
    } else {
        semantics.cardElevated
    }
    val scrimColor = containerColor
    val totalPool = (bankedMinutes + piggyBankMinutes).coerceAtLeast(1)
    val todayFrac = (bankedMinutes.toFloat() / totalPool.toFloat()).coerceIn(0f, 1f)
    val statusText = if (isUnlocked) "UNLOCKED" else "LOCKED"
    val clampedOpacity = artOpacity.coerceIn(0.10f, 0.85f)

    val tourModifier = if (!compactPreview) {
        Modifier.walkthroughTarget(
            WalkthroughTarget.HOME_TIME_BANK_HERO,
            cornerRadius = cornerDp,
            padding = 4.dp,
        )
    } else {
        Modifier
    }

    val resolvedSlot = PointCloudSlot(
        assetKey = slotAssetKey,
        bossId = BossCatalog.findById(slotAssetKey)?.bossId,
        focusArtworkId = if (BossCatalog.findById(slotAssetKey) == null) {
            focusArtworkId ?: FocusArtworkId.ORBITAL_ASTROLABE
        } else {
            null
        },
    )

    Surface(
        shape = RoundedCornerShape(cornerDp),
        color = containerColor,
        border = BorderStroke(
            width = if (isUnlocked) 1.25.dp else 0.85.dp,
            color = accent.copy(alpha = if (isUnlocked) 0.55f else 0.28f),
        ),
        modifier = modifier
            .fillMaxWidth()
            .then(tourModifier)
            .bouncyPress(enabled = onOpenLedger != null, onClick = onOpenLedger)
            .testTag(if (compactPreview) "preview_time_bank_hero" else "home_time_bank_hero"),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Curbox-grade articulated engraving backdrop — 100% independent of Boss mode!
            if (showArt) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = if (layoutStyle == HomeCardLayoutStyle.EDITORIAL) 0.dp else 4.dp)
                        .size(if (compactPreview) 148.dp else 210.dp)
                        .aspectRatio(1f)
                        .alpha(clampedOpacity),
                    contentAlignment = Alignment.Center,
                ) {
                    BossRigRenderer(
                        slot = resolvedSlot,
                        isDark = isDark,
                        accentColor = accent,
                        backgroundColor = Color.Transparent,
                        reduceMotion = reduceMotion,
                        artAnimationsEnabled = artAnimationsEnabled && !compactPreview,
                        idleAmplitude = bossIdleAmplitude,
                        hitReactionIntensity = bossHitReactionIntensity,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                    )
                }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                0f to scrimColor.copy(alpha = if (isDark) 0.90f else 0.92f),
                                0.54f to scrimColor.copy(alpha = if (isDark) 0.54f else 0.58f),
                                1f to scrimColor.copy(alpha = if (isDark) 0.16f else 0.20f),
                            ),
                        ),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (compactPreview) 14.dp else 18.dp,
                        vertical = if (compactPreview) 12.dp else 16.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(if (compactPreview) 8.dp else 12.dp),
            ) {
                // Header status strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (isUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            contentDescription = statusText,
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (layoutStyle == HomeCardLayoutStyle.CLASSIC) {
                                "DISTRACTIONS LOCKED"
                            } else {
                                "BUM TIME BANK"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.7.sp,
                            ),
                            color = accent,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!compactPreview && onOpenLedger != null) {
                            TextButton(
                                onClick = onOpenLedger,
                                modifier = Modifier.height(48.dp),
                            ) {
                                Text("Exchange", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = accent.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = HabitatMono,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }

                // Balance presentation switches by HomeCardLayoutStyle
                when (layoutStyle) {
                    HomeCardLayoutStyle.EDITORIAL -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            RollingTabularInt(
                                value = bankedMinutes,
                                style = if (compactPreview) {
                                    MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold)
                                } else {
                                    MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold)
                                },
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "min available · Piggy ${piggyBankMinutes}m",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantics.mutedCaption,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    HomeCardLayoutStyle.MODERN, HomeCardLayoutStyle.CLASSIC -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                RollingTabularInt(
                                    value = bankedMinutes,
                                    style = if (compactPreview) {
                                        MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                                    } else {
                                        MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold)
                                    },
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "min available",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantics.mutedCaption,
                                    modifier = Modifier.padding(bottom = if (compactPreview) 4.dp else 6.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Savings,
                                    contentDescription = null,
                                    tint = semantics.mutedCaption,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Piggy ${piggyBankMinutes}m",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = HabitatMono,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = semantics.mutedCaption,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                // Segmented Today / Piggy Bank pool bar (Standard or Wavy!)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HabitatProgressBar(
                        progress = todayFrac,
                        color = accent,
                        trackColor = accent.copy(alpha = 0.16f),
                    )
                    val deltaSummary = if (spentTodayMinutes != null) {
                        "Today +${earnedTodayMinutes}m / -${spentTodayMinutes}m"
                    } else {
                        "Today +${earnedTodayMinutes}m earned"
                    }
                    Text(
                        text = "$deltaSummary · ${if (showArt) artworkLabel else "Clean card"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Tactile Curbox duration tick-ruler (only on full Home idle hero)
                if (!compactPreview && selectedFocusMinutes != null && onSelectFocusMinutes != null) {
                    CurboxTickRuler(
                        selectedMinutes = selectedFocusMinutes,
                        onSelectMinutes = onSelectFocusMinutes,
                        accentColor = accent,
                    )
                }

                // Primary morph button + Metrolist connected button group on Home
                if (!compactPreview && (onUseBumTime != null || onStartFocus != null)) {
                    val primaryLabel = if (selectedFocusMinutes != null) {
                        "Start Focus (${selectedFocusMinutes}m)"
                    } else {
                        "Start Focus"
                    }
                    if (onStartFocus != null && selectedFocusMinutes != null) {
                        HabitatMorphPrimaryButton(
                            label = primaryLabel,
                            icon = Icons.Rounded.PlayArrow,
                            onClick = onStartFocus,
                            accentColor = accent,
                            modifier = Modifier.fillMaxWidth().testTag("hero_start_focus_button"),
                        )
                    }

                    val groupActions = buildList {
                        if (onUseBumTime != null) {
                            add(
                                ConnectedGroupAction(
                                    label = "Use Bum",
                                    icon = Icons.Rounded.Timer,
                                    enabled = bankedMinutes > 0,
                                    isPrimary = onStartFocus == null || selectedFocusMinutes == null,
                                    testTag = "hero_use_bum_time",
                                    burstKind = BurstKind.CELEBRATE,
                                    onClick = onUseBumTime,
                                ),
                            )
                        }
                        if (onStartFocus != null && selectedFocusMinutes == null) {
                            add(
                                ConnectedGroupAction(
                                    label = "Focus",
                                    icon = Icons.Rounded.PlayArrow,
                                    isPrimary = true,
                                    testTag = "hero_start_focus",
                                    burstKind = BurstKind.BLOOM_PULSE,
                                    onClick = onStartFocus,
                                ),
                            )
                        }
                        if (onRequestEmergencyOverride != null) {
                            add(
                                ConnectedGroupAction(
                                    label = "Override",
                                    icon = Icons.Rounded.WarningAmber,
                                    enabled = emergencyOverrideEnabled,
                                    testTag = "hero_emergency_override_button",
                                    burstKind = BurstKind.BOSS_IMPACT,
                                    onClick = onRequestEmergencyOverride,
                                ),
                            )
                        }
                    }
                    if (groupActions.isNotEmpty()) {
                        HabitatConnectedButtonGroup(
                            actions = groupActions,
                            accentColor = accent,
                        )
                    }

                    if (onQuickUnlockMinutes != null && quickDurations.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            quickDurations.take(3).forEach { mins ->
                                OutlinedButton(
                                    onClick = { onQuickUnlockMinutes(mins) },
                                    enabled = bankedMinutes >= mins,
                                    shape = RoundedCornerShape((cornerDp * 0.6f).coerceAtLeast(10.dp)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("hero_unlock_${mins}m_button"),
                                ) {
                                    Text("${mins}m", maxLines = 1, style = MaterialTheme.typography.labelMedium.copy(fontFamily = HabitatMono))
                                }
                            }
                            if (onOpenLedger != null) {
                                OutlinedButton(
                                    onClick = onOpenLedger,
                                    shape = RoundedCornerShape((cornerDp * 0.6f).coerceAtLeast(10.dp)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("hero_unlock_custom_button"),
                                ) {
                                    Text("More", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    if (emergencyOverrideLabel != null && !emergencyOverrideEnabled) {
                        Text(
                            text = emergencyOverrideLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                }
            }
        }
    }
}

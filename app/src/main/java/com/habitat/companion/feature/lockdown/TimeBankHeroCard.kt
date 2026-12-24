package com.habitat.companion.feature.lockdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.RollingTabularInt
import com.habitat.companion.core.theme.ButtonPhysicsRole
import com.habitat.companion.core.theme.habitatButtonPhysics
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
 * `Home` (`LockCommandScreen`) and `Settings -> Appearance & Feel`'s pinned Live Preview.
 *
 * Calm, spacious, Curbox-grade layout:
 * - Upper-right dot-stipple engraving (`BossRigRenderer`) sits completely CLEAR of the Focus ruler.
 * - Clean split bar showing `Today's Pool` vs `Weekend Piggy Bank` on its own breathing row.
 * - Precision snapping horizontal `CurboxTickRuler` with giant tappable rolling numeral.
 * - Single primary `Start Focus` action + clean `Use Bum | Override` connected group (no redundant chip rows).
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
    artOpacity: Float = 0.45f,
    artAnimationsEnabled: Boolean = true,
    bossIdleAmplitude: Float = 0.75f,
    bossHitReactionIntensity: Float = 0.85f,
    selectedFocusMinutes: Int? = null,
    onSelectFocusMinutes: ((Int) -> Unit)? = null,
    spentTodayMinutes: Int? = null,
    emergencyOverrideLabel: String? = null,
    emergencyOverrideEnabled: Boolean = false,
    onRequestEmergencyOverride: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    val cornerDp = tuning.cardCornerDp
    val accent = if (isUnlocked) semantics.positive else MaterialTheme.colorScheme.primary
    val containerColor = if (isDark && semantics.canvas == Color.Black) {
        Color(0xFF0A0C10)
    } else {
        semantics.cardElevated
    }
    val totalPool = (bankedMinutes + piggyBankMinutes).coerceAtLeast(1)
    val todayFrac = (bankedMinutes.toFloat() / totalPool.toFloat()).coerceIn(0f, 1f)
    val statusText = if (isUnlocked) "UNLOCKED" else "LOCKED"
    val clampedOpacity = artOpacity.coerceIn(0.10f, 0.82f)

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
            .habitatButtonPhysics(
                role = ButtonPhysicsRole.SECONDARY,
                enabled = onOpenLedger != null,
                onClick = onOpenLedger,
            )
            .testTag(if (compactPreview) "preview_time_bank_hero" else "home_time_bank_hero"),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Curbox-grade dot-stipple engraving anchored cleanly in upper-right CLEAR of the Focus ruler!
            if (showArt) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 6.dp)
                        .size(if (compactPreview) 118.dp else 148.dp)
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
                        colorMode = tuning.bossArtColorMode,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(if (compactPreview) 144.dp else 184.dp)
                        .background(
                            Brush.radialGradient(
                                0f to Color.Transparent,
                                0.52f to containerColor.copy(alpha = if (isDark) 0.42f else 0.48f),
                                0.90f to containerColor.copy(alpha = if (isDark) 0.92f else 0.95f),
                                1f to containerColor,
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
                verticalArrangement = Arrangement.spacedBy(if (compactPreview) 10.dp else 14.dp),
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
                            text = "BUM TIME BANK",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                            ),
                            color = accent,
                        )
                    }
                    if (!compactPreview && onOpenLedger != null) {
                        TextButton(
                            onClick = onOpenLedger,
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text(
                                text = "Exchange",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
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

                // Clean balance row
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
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = semantics.cardHighest.copy(alpha = 0.85f),
                        border = BorderStroke(0.75.dp, semantics.subtleBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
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
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }

                // Static split gauge: Today's Pool vs Weekend Piggy Bank (never wavy when idle!)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    HabitatProgressBar(
                        progress = todayFrac,
                        color = accent,
                        trackColor = accent.copy(alpha = 0.16f),
                        allowWavy = false,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val deltaSummary = if (spentTodayMinutes != null) {
                            "Today +${earnedTodayMinutes}m / -${spentTodayMinutes}m"
                        } else {
                            "Today +${earnedTodayMinutes}m earned"
                        }
                        Text(
                            text = deltaSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (showArt) {
                            Text(
                                text = artworkLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.mutedCaption.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Precision snapping horizontal duration tick-ruler (clear of engraving!)
                if (!compactPreview && selectedFocusMinutes != null && onSelectFocusMinutes != null) {
                    CurboxTickRuler(
                        selectedMinutes = selectedFocusMinutes,
                        onSelectMinutes = onSelectFocusMinutes,
                        accentColor = accent,
                    )
                }

                // Concise action row: Start Focus + Use Bum | Override
                if (!compactPreview && (onUseBumTime != null || onStartFocus != null)) {
                    val primaryLabel = if (selectedFocusMinutes != null) {
                        "Start Focus · ${selectedFocusMinutes}m"
                    } else {
                        "Start Focus"
                    }
                    if (onStartFocus != null && selectedFocusMinutes != null) {
                        HabitatMorphPrimaryButton(
                            label = primaryLabel,
                            icon = Icons.Rounded.PlayArrow,
                            onClick = onStartFocus,
                            accentColor = accent,
                            burstKind = BurstKind.BLOOM_PULSE,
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
                                    burstKind = BurstKind.BLOOM_PULSE,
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
                                    burstKind = null,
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

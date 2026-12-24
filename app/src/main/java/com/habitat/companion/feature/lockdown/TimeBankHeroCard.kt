package com.habitat.companion.feature.lockdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.RollingTabularInt
import com.habitat.companion.core.theme.bouncyPress
import com.habitat.companion.feature.rpg.EngravingLod
import com.habitat.companion.feature.rpg.StipplePointCloudCanvas
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.core.theme.DotMatrixPalettePreset
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.PointCloudSlot
import com.habitat.companion.feature.settings.walkthroughTarget

/**
 * Single-Source-of-Truth **Time Bank / Bum Time Hero Card** shared identically between
 * `Home` (`LockCommandScreen`) and `Settings → Customization`'s pinned Live Preview so
 * visual parity is mathematically guaranteed (zero preview drift possible).
 *
 * - `showArt = true` (`With Art`): blends a cached Phase 5B procedural engraving watermark harmoniously
 *   behind bold typography with high contrast in both `PAPER` light and `Abyssal` dark.
 * - `showArt = false` (`Clean`): crisp Curbox-minimal hero with rolling tabular numerals and pool bar.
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
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    val cornerDp = tuning.cardCornerDp
    val accent = if (isUnlocked) semantics.positive else MaterialTheme.colorScheme.primary
    val containerColor = if (isDark) Color(0xFF0E1014) else semantics.cardElevated
    val scrimColor = if (isDark) Color(0xFF0E1014) else semantics.cardElevated
    val totalPool = (bankedMinutes + piggyBankMinutes).coerceAtLeast(1)
    val todayFrac = (bankedMinutes.toFloat() / totalPool.toFloat()).coerceIn(0f, 1f)
    val statusText = if (isUnlocked) "UNLOCKED" else "LOCKED"

    val tourModifier = if (!compactPreview) {
        Modifier.walkthroughTarget(
            com.habitat.companion.feature.settings.WalkthroughTarget.HOME_TIME_BANK_HERO,
            cornerRadius = cornerDp,
            padding = 4.dp,
        )
    } else {
        Modifier
    }

    Surface(
        shape = RoundedCornerShape(cornerDp),
        color = containerColor,
        border = BorderStroke(
            width = if (isUnlocked) 1.25.dp else 0.75.dp,
            color = accent.copy(alpha = if (isUnlocked) 0.55f else 0.25f),
        ),
        modifier = modifier
            .fillMaxWidth()
            .then(tourModifier)
            .bouncyPress(enabled = onOpenLedger != null, onClick = onOpenLedger)
            .testTag(if (compactPreview) "preview_time_bank_hero" else "home_time_bank_hero"),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Cached Phase 5B procedural engraving backdrop — 100% independent of Boss mode!
            if (showArt) {
                val artSlot = PointCloudSlot(
                    assetKey = slotAssetKey,
                    bossId = BossCatalog.findById(slotAssetKey)?.bossId,
                    focusArtworkId = if (BossCatalog.findById(slotAssetKey) == null) {
                        focusArtworkId ?: FocusArtworkId.ORBITAL_ASTROLABE
                    } else {
                        null
                    },
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(if (isDark) 0.54f else 0.42f),
                ) {
                    StipplePointCloudCanvas(
                        slot = artSlot,
                        palette = DotMatrixPalettePreset.NOTHING_MONO,
                        progress = 1f,
                        bossPhase = BossPhase.DORMANT,
                        isDark = isDark,
                        accentColor = accent,
                        backgroundColor = Color.Transparent,
                        reduceMotion = reduceMotion,
                        lod = EngravingLod.THUMB,
                        modifier = Modifier.matchParentSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                0f to scrimColor.copy(alpha = if (isDark) 0.84f else 0.88f),
                                0.52f to scrimColor.copy(alpha = if (isDark) 0.44f else 0.50f),
                                1f to scrimColor.copy(alpha = if (isDark) 0.14f else 0.18f),
                            ),
                        ),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (compactPreview) 14.dp else 18.dp, vertical = if (compactPreview) 12.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (compactPreview) 8.dp else 12.dp),
            ) {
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
                            ),
                            color = accent,
                        )
                    }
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

                // Bold rolling tabular balance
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

                // Segmented Today / Piggy Bank pool indicator
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { todayFrac },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = accent,
                        trackColor = accent.copy(alpha = 0.16f),
                        strokeCap = StrokeCap.Round,
                    )
                    Text(
                        text = "Today +${earnedTodayMinutes}m earned · ${if (showArt) artworkLabel else "Clean card"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (!compactPreview && (onUseBumTime != null || onStartFocus != null)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (onUseBumTime != null) {
                            Button(
                                onClick = onUseBumTime,
                                enabled = bankedMinutes > 0,
                                shape = RoundedCornerShape((cornerDp * 0.65f).coerceAtLeast(10.dp)),
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .bouncyPress(enabled = bankedMinutes > 0, onClick = onUseBumTime)
                                    .testTag("hero_use_bum_time"),
                            ) {
                                Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Use Bum Time", maxLines = 1)
                            }
                        }
                        if (onStartFocus != null) {
                            OutlinedButton(
                                onClick = onStartFocus,
                                shape = RoundedCornerShape((cornerDp * 0.65f).coerceAtLeast(10.dp)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .bouncyPress(onClick = onStartFocus)
                                    .testTag("hero_start_focus"),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Start Focus", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

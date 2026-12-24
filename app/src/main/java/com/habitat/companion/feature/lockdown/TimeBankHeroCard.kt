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
import com.habitat.companion.core.theme.DotMatrixPalettePreset
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.RollingTabularInt
import com.habitat.companion.core.theme.bouncyPress
import com.habitat.companion.feature.rpg.EngravingLod
import com.habitat.companion.feature.rpg.StipplePointCloudCanvas
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.PointCloudSlot

/**
 * Artwork source for the shared `Home` / Live Preview [TimeBankHeroCard].
 * Completely decoupled from `Challenges & Bosses`: [ARCHIVAL_FOCUS] always renders
 * cleanly even when Boss mode is OFF.
 */
enum class HomeCardArtSource(val label: String, val subtitle: String) {
    ARCHIVAL_FOCUS("Archival Focus Art", "Calm engraving plates — works with Boss mode OFF"),
    CURRENT_WEEK_BOSS("Current Week Boss", "Mirrors this week's rotating boss engraving"),
    ;

    companion object {
        fun fromName(raw: String): HomeCardArtSource =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ARCHIVAL_FOCUS
    }
}

/** Resolved engraving target and fallback status for [TimeBankHeroCard]. */
data class ResolvedHomeCardArt(
    val effectiveSource: HomeCardArtSource,
    val slotAssetKey: String,
    val focusArtworkId: FocusArtworkId?,
    val label: String,
    val fellBackFromBoss: Boolean,
)

/**
 * Pure resolver guaranteeing `bumTimeShowArt` works 100% independently of Boss Mode.
 * If [requestedSource] is [HomeCardArtSource.CURRENT_WEEK_BOSS] while [challengesAndBossesEnabled]
 * is `false`, it gracefully falls back to the selected archival Focus engraving.
 */
fun resolveHomeCardArtSlot(
    requestedSource: String,
    selectedFocusArtworkName: String,
    challengesAndBossesEnabled: Boolean,
    currentBossId: String?,
): ResolvedHomeCardArt {
    val focusPlates = FocusArtworkId.entries.filter { it != FocusArtworkId.FOLLOW_BOSS }
    val selectedFocus = focusPlates.firstOrNull {
        it.name.equals(selectedFocusArtworkName, ignoreCase = true) ||
            it.id.equals(selectedFocusArtworkName, ignoreCase = true)
    } ?: FocusArtworkId.ORBITAL_ASTROLABE

    val source = HomeCardArtSource.fromName(requestedSource)
    if (source == HomeCardArtSource.CURRENT_WEEK_BOSS && challengesAndBossesEnabled) {
        val bossEntry = currentBossId?.let { BossCatalog.findById(it) }
            ?: BossCatalog.entries.firstOrNull()
        if (bossEntry != null) {
            return ResolvedHomeCardArt(
                effectiveSource = HomeCardArtSource.CURRENT_WEEK_BOSS,
                slotAssetKey = bossEntry.id,
                focusArtworkId = null,
                label = bossEntry.standardTitle,
                fellBackFromBoss = false,
            )
        }
    }

    return ResolvedHomeCardArt(
        effectiveSource = HomeCardArtSource.ARCHIVAL_FOCUS,
        slotAssetKey = selectedFocus.id,
        focusArtworkId = selectedFocus,
        label = selectedFocus.label,
        fellBackFromBoss = source == HomeCardArtSource.CURRENT_WEEK_BOSS && !challengesAndBossesEnabled,
    )
}

/**
 * Single-Source-of-Truth **Time Bank / Bum Time Hero Card** shared identically between
 * `Home` (`LockCommandScreen`) and `Settings → Appearance & Feel`'s pinned Live Preview so
 * visual parity is mathematically guaranteed (zero preview drift possible).
 *
 * - `showArt = true` (`With Art`): renders a crisp polarity-aware engraving plate on the right
 *   half behind a smooth left-weighted legibility scrim so text stays sharp in both `PAPER` light
 *   and `Abyssal` dark — 100% independent of `Challenges & Bosses`.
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
    artLabel: String? = null,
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
    val bossEntry = BossCatalog.findById(slotAssetKey)

    Surface(
        shape = RoundedCornerShape(cornerDp),
        color = containerColor,
        border = BorderStroke(
            width = if (isUnlocked) 1.25.dp else 0.75.dp,
            color = accent.copy(alpha = if (isUnlocked) 0.55f else 0.25f),
        ),
        modifier = modifier
            .fillMaxWidth()
            .bouncyPress(enabled = onOpenLedger != null, onClick = onOpenLedger)
            .testTag(if (compactPreview) "preview_time_bank_hero" else "home_time_bank_hero"),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Crisp polarity-aware engraving plate backdrop (left-scrim protects text contrast)
            if (showArt) {
                val artSlot = PointCloudSlot(
                    assetKey = slotAssetKey,
                    bossId = bossEntry?.bossId,
                    focusArtworkId = if (bossEntry == null) {
                        focusArtworkId ?: FocusArtworkId.ORBITAL_ASTROLABE
                    } else {
                        null
                    },
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(if (isDark) 0.62f else 0.50f),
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
                                0f to scrimColor.copy(alpha = if (isDark) 0.86f else 0.84f),
                                0.50f to scrimColor.copy(alpha = if (isDark) 0.52f else 0.50f),
                                1f to scrimColor.copy(alpha = if (isDark) 0.10f else 0.08f),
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
                    val plateLabel = artLabel ?: bossEntry?.standardTitle ?: focusArtworkId?.shortLabel ?: "Archival"
                    Text(
                        text = if (showArt) {
                            "Today +${earnedTodayMinutes}m · $plateLabel"
                        } else {
                            "Today +${earnedTodayMinutes}m earned · Clean card"
                        },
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

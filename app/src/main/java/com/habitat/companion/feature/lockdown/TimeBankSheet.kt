package com.habitat.companion.feature.lockdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.theme.HabitatTheme

/**
 * Quick Time Bank breakdown sheet opened from the top-bar Bum Time chip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeBankSheet(
    bankedMinutes: Int,
    goldBalance: Int,
    goldUnit: String,
    fatigueMultiplier: Double,
    rules: TimeBankRules,
    onUseBumTime: (Int) -> Unit,
    onBuyWithGold: (Int) -> Unit,
    onDismiss: () -> Unit,
    todayAvailableMinutes: Int = bankedMinutes,
    weekendPiggyBankMinutes: Int = 0,
    isWeekendNow: Boolean = false,
    categoryEarnedToday: Map<EarnCategory, Int> = emptyMap(),
    onSpendPiggyBank: (Int) -> Unit = {},
) {
    val semantics = HabitatTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val costFor10 = TimeBankEngine.computeGoldBumCost(10, fatigueMultiplier, rules)
    val buyableMinutes = TimeBankEngine.computeGoldPurchasableMinutes(goldBalance, fatigueMultiplier, rules)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = semantics.cardElevated,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = "Bum Time Bank",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Today Available", style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption)
                        Text(
                            text = "${todayAvailableMinutes}m",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = semantics.cardHighest,
                    border = BorderStroke(0.75.dp, semantics.subtleBorder),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Buyable w/ Gold", style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption)
                        Text(
                            text = "+${buyableMinutes}m",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "$goldBalance$goldUnit available",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                }
            }

            WeekendPiggyBankCard(
                piggyMinutes = weekendPiggyBankMinutes,
                isWeekendNow = isWeekendNow,
                weekendPreset = rules.weekendPreset,
                onSpendPiggy = { mins ->
                    onSpendPiggyBank(mins)
                    onDismiss()
                },
            )

            CategoryCapBarsCard(
                categoryEarnedToday = categoryEarnedToday,
                rules = rules,
            )

            Text(
                text = "Quick Unlock (phone & tablet together)",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = semantics.mutedCaption,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rules.quickDurations.take(3).forEach { mins ->
                    Button(
                        onClick = {
                            onUseBumTime(mins)
                            onDismiss()
                        },
                        enabled = todayAvailableMinutes >= mins,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("time_bank_use_${mins}m"),
                    ) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("${mins}m", maxLines = 1)
                    }
                }
            }

            OutlinedButton(
                onClick = { onBuyWithGold(10) },
                enabled = goldBalance >= costFor10,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("time_bank_buy_10m"),
            ) {
                Icon(Icons.Rounded.MonetizationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Convert $costFor10$goldUnit → +10m Bum Time")
            }

            HorizontalDivider(color = semantics.subtleBorder)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Current Earn Rates",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "25m Focus → +${rules.focusMinutesPer25}m · AI Photo Proof → +${rules.aiProofBonusMinutes}m",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantics.mutedCaption,
                )
                Text(
                    text = "Anki S1 Target → +${rules.ankiDailyTargetMinutes}m · S2 Clear → +${rules.ankiClearMinutes}m · Boss → +${rules.bossDefeatMinutes}m",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantics.mutedCaption,
                )
            }
        }
    }
}

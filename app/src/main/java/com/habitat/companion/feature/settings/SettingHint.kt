package com.habitat.companion.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.LocalHabitatMotionTuning

/** Plain-English explainer item used by tap-friendly `(i)` info buttons. */
@Immutable
data class SettingHintItem(
    val id: String,
    val title: String,
    val shortSubtitle: String,
    val detailBody: String,
    val quickTag: String? = null,
)

/** Slim dismissible context tip shown at most once per primary screen. */
@Immutable
data class ContextTipItem(
    val id: String,
    val label: String,
    val message: String,
)

/** Pure-JVM state logic for showing, dismissing, and resetting tips. */
object TipsStateLogic {
    fun isTipVisible(tipId: String, showHintsAndTips: Boolean, dismissedTips: Set<String>): Boolean =
        showHintsAndTips && tipId !in dismissedTips

    fun dismiss(current: Set<String>, tipId: String): Set<String> = current + tipId

    fun resetAll(): Set<String> = emptySet()
}

/**
 * Curated plain-English explanations for all non-obvious Habitat Companion mechanics
 * and per-tab context tips (zero developer jargon).
 */
object SettingHintCatalog {
    const val ID_WITH_ART_CLEAN = "with_art_clean"
    const val ID_WEEKEND_PIGGY_BANK = "weekend_piggy_bank"
    const val ID_DAILY_CATEGORY_CAPS = "daily_category_caps"
    const val ID_SETTINGS_CHANGE_DELAY = "settings_change_delay"
    const val ID_EMERGENCY_OVERRIDE = "emergency_override"
    const val ID_ANKI_4AM_ROLLOVER = "anki_4am_rollover"
    const val ID_CURBOX_ALLOW_APPS = "curbox_allow_other_apps"
    const val ID_LAN_SYNC_PAIRING = "lan_sync_pairing"
    const val ID_THEME_SYNC = "theme_sync"
    const val ID_ABYSSAL_MODE = "abyssal_mode"
    const val ID_CHALLENGES_BOSSES = "challenges_bosses"
    const val ID_VACATION_DAY_PASS = "vacation_day_pass"

    const val TIP_HOME = "tip_home"
    const val TIP_TASKS = "tip_tasks"
    const val TIP_SHOP = "tip_shop"
    const val TIP_MORE = "tip_more"
    const val TIP_SETTINGS = "tip_settings"

    val hints: Map<String, SettingHintItem> = listOf(
        SettingHintItem(
            id = ID_WITH_ART_CLEAN,
            title = "With Art / Clean",
            shortSubtitle = "Toggle the engraving plate behind your Home Time Bank card.",
            detailBody = "With Art shows your chosen archival copperplate engraving behind a soft readability gradient. Clean hides the illustration for a minimal number-only card. Works 100% independently of Challenges & Bosses.",
            quickTag = "HOME CARD",
        ),
        SettingHintItem(
            id = ID_WEEKEND_PIGGY_BANK,
            title = "Weekend Piggy Bank",
            shortSubtitle = "Sweeps unused weekday minutes here at 12:00 AM.",
            detailBody = "Any unspent weekday Bum Time rolls automatically into your Weekend Piggy Bank at midnight (12:00 AM). It stays protected during the week and unlocks cleanly on Fri–Sat so hard work never goes to waste.",
            quickTag = "12:00 AM SWEEP",
        ),
        SettingHintItem(
            id = ID_DAILY_CATEGORY_CAPS,
            title = "Daily Category Caps",
            shortSubtitle = "Prevents farming all your free time from one task type.",
            detailBody = "Each study source (Focus, Anki, Tasks, Lectures, Labs) has its own daily earn limit. Once a bar fills up, you can still keep studying — extra Bum Time just comes from rounding out other categories.",
            quickTag = "FAIR BALANCE",
        ),
        SettingHintItem(
            id = ID_SETTINGS_CHANGE_DELAY,
            title = "Settings Change Delay",
            shortSubtitle = "Stricter now, looser after countdown.",
            detailBody = "Making rules harder (tighter caps, stricter lock groups) takes effect immediately. Making rules looser waits out a cooling-off countdown that survives app restarts and reboots — stopping impulse edits.",
            quickTag = "ANTI-IMPULSE",
        ),
        SettingHintItem(
            id = ID_EMERGENCY_OVERRIDE,
            title = "Emergency Override",
            shortSubtitle = "5m unlock, 10m penalty, 0 refund, 120m synced cooldown.",
            detailBody = "Need an urgent blocked app right now? Emergency Override grants 5 minutes immediately, logs a permanent entry, deducts 10 minutes with zero early-lock refund, and starts a 120-minute cooldown synced across Phone & Tablet.",
            quickTag = "5M · -10M · 120M CD",
        ),
        SettingHintItem(
            id = ID_ANKI_4AM_ROLLOVER,
            title = "Anki 4:00 AM vs Habitat 12:00 AM",
            shortSubtitle = "Late-night flashcards still count fairly across both clocks.",
            detailBody = "AnkiDroid starts a new review day at 4:00 AM by default, while Habitat sweeps your Time Bank at 12:00 AM. The 2-stage Anki sync handles the 4-hour gap cleanly so midnight study never double-pays or disappears.",
            quickTag = "CLOCK ALIGNMENT",
        ),
        SettingHintItem(
            id = ID_CURBOX_ALLOW_APPS,
            title = "Curbox API & Essentials",
            shortSubtitle = "Allow other apps inside Curbox so Habitat can lock/unlock safely.",
            detailBody = "In Curbox, open Reducers → Advanced → Curbox API → Allow other apps. Your Phone, Banking, Emergency, and Essentials stay exempt so you can never lock yourself out of vital apps.",
            quickTag = "REQUIRED SETUP",
        ),
        SettingHintItem(
            id = ID_LAN_SYNC_PAIRING,
            title = "LAN Sync & Pairing Code",
            shortSubtitle = "Instant local Phone ↔ Tablet sync with encrypted key transfer.",
            detailBody = "When both devices share Wi-Fi, Habitat discovers your peer automatically without cloud accounts. A one-time 6-digit pairing code transfers your Gemini proof key encrypted inside your local device vault.",
            quickTag = "ZERO CLOUD",
        ),
        SettingHintItem(
            id = ID_THEME_SYNC,
            title = "Sync Theme Across Devices",
            shortSubtitle = "Turn OFF to keep Tablet in PAPER light while Phone uses Abyssal dark.",
            detailBody = "When ON, theme presets, Home card art, and motion tuning stay matched between Phone and Tablet. Curbox group IDs ALWAYS stay strictly per-device so one screen never overwrites the other's locks.",
            quickTag = "PER-DEVICE SAFE",
        ),
        SettingHintItem(
            id = ID_ABYSSAL_MODE,
            title = "Abyssal Mode",
            shortSubtitle = "Switches to deep obsidian ink, serif headings & optional ambient dust.",
            detailBody = "Transforms Habitat from calm Curbox-serious PAPER styling into high-contrast obsidian dark mode with engraved serif headings. Purely visual — zero effect on timers, locks, or points.",
            quickTag = "ATMOSPHERE",
        ),
        SettingHintItem(
            id = ID_CHALLENGES_BOSSES,
            title = "Challenges & 52 Weekly Bosses",
            shortSubtitle = "Hiding preserves all 52-week progress, XP, and Skill Tree unlocks.",
            detailBody = "Turn OFF anytime for a calm Curbox-serious workspace. None of your defeated bosses, XP, or Aspect Tree nodes are deleted — restore them in one tap from More, Appearance & Feel, or Layout & Help.",
            quickTag = "NON-DESTRUCTIVE",
        ),
        SettingHintItem(
            id = ID_VACATION_DAY_PASS,
            title = "3-Gate Day-Pass Protection",
            shortSubtitle = "Prevents accidental full-day unlocks during a tough week.",
            detailBody = "Buying a full Vacation Day-Pass requires passing 3 quick checks (cost confirmation, schedule awareness, and cool-off hold) so a real rest day is intentional — never a tired mis-tap.",
            quickTag = "3-GATE GUARD",
        ),
    ).associateBy { it.id }

    val tips: Map<String, ContextTipItem> = listOf(
        ContextTipItem(
            id = TIP_HOME,
            label = "TIP",
            message = "Unused weekday minutes sweep into your Piggy Bank at 12:00 AM (Fri–Sat open). Swap Home card art anytime in Settings → Appearance.",
        ),
        ContextTipItem(
            id = TIP_TASKS,
            label = "TIP",
            message = "Daily Category Caps balance study types. Anki uses 4:00 AM while Habitat sweeps at 12:00 AM — use Import to pull schedules fast.",
        ),
        ContextTipItem(
            id = TIP_SHOP,
            label = "TIP",
            message = "Day-Passes use a 3-gate check to prevent impulse full-day unlocks. Hour passes unlock cleanly from earned Gold.",
        ),
        ContextTipItem(
            id = TIP_MORE,
            label = "TIP",
            message = "Open the Aspect Tree to pinch-zoom prerequisites. If Bosses are hidden, restore them in one tap at the bottom — progress is never lost.",
        ),
        ContextTipItem(
            id = TIP_SETTINGS,
            label = "TIP",
            message = "Tap any amber dot in the Health Strip to jump straight to setup, or use Search above to find any toggle instantly.",
        ),
    ).associateBy { it.id }

    fun hintFor(id: String): SettingHintItem = hints[id] ?: SettingHintItem(
        id = id,
        title = "About this setting",
        shortSubtitle = "Configured for this device.",
        detailBody = "Adjust this option anytime. Rule-loosening changes respect your active Change Delay.",
    )

    fun tipFor(id: String): ContextTipItem? = tips[id]
}

/**
 * Tap-friendly `48.dp` `(i)` info button opening a clean plain-English explainer card.
 * Avoids long-press-only tooltips so phone users can always discover explanations.
 */
@Composable
fun SettingInfoButton(
    hintId: String,
    modifier: Modifier = Modifier,
) {
    var open by remember(hintId) { mutableStateOf(false) }
    val hint = remember(hintId) { SettingHintCatalog.hintFor(hintId) }
    val semantics = HabitatTheme.colors

    IconButton(
        onClick = { open = true },
        modifier = modifier.testTag("info_hint_$hintId"),
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = "Info about ${hint.title}",
            tint = semantics.mutedCaption,
            modifier = Modifier.size(20.dp),
        )
    }

    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            containerColor = semantics.sheetContainer,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    hint.quickTag?.let { tag ->
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = hint.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            },
            text = {
                Text(
                    text = hint.detailBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { open = false },
                    modifier = Modifier.height(48.dp).testTag("info_hint_close_$hintId"),
                ) {
                    Text("Got it")
                }
            },
        )
    }
}

/**
 * Slim, dismissible per-screen Context Tip Banner (max 1 per tab).
 * Hidden automatically when [showHintsAndTips] is `false` or the tip ID is in [dismissedTips].
 */
@Composable
fun ContextTipBanner(
    tipId: String,
    showHintsAndTips: Boolean,
    dismissedTips: Set<String>,
    onDismiss: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tip = remember(tipId) { SettingHintCatalog.tipFor(tipId) } ?: return
    val visible = TipsStateLogic.isTipVisible(tipId, showHintsAndTips, dismissedTips)
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(tuning.cardCornerDp.coerceAtMost(18.dp)),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)),
            modifier = Modifier.fillMaxWidth().testTag("context_tip_$tipId"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lightbulb,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = tip.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { onDismiss(tipId) },
                    modifier = Modifier.height(48.dp).testTag("context_tip_dismiss_$tipId"),
                ) {
                    Text(
                        text = "Got it",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = semantics.mutedCaption.let { MaterialTheme.colorScheme.primary },
                    )
                }
            }
        }
    }
}

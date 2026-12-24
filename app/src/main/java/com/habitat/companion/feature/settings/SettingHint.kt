package com.habitat.companion.feature.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pure, immutable state for user-controlled inline hints and dismissible context tip banners.
 * Tested directly on the JVM without Android framework dependencies.
 */
@Immutable
data class HintTipsState(
    val showHintsAndTips: Boolean = true,
    val dismissedTipIds: Set<String> = emptySet(),
) {
    /** Returns true when the given contextual banner should be displayed. */
    fun shouldShowTip(tipId: String): Boolean = showHintsAndTips && tipId !in dismissedTipIds

    /** Marks a single contextual tip banner as dismissed without hiding other tips. */
    fun dismiss(tipId: String): HintTipsState = copy(dismissedTipIds = dismissedTipIds + tipId)

    /** Restores all dismissed tips and turns global hints back on. */
    fun resetAll(): HintTipsState = copy(showHintsAndTips = true, dismissedTipIds = emptySet())
}

/**
 * SharedPreferences-backed store persisting `showHintsAndTips` and `dismissedTipIds`
 * strictly locally on device (`habitat_hints_prefs`).
 */
class HintTipsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<HintTipsState> = _state.asStateFlow()

    private fun readState(): HintTipsState {
        val show = prefs.getBoolean(KEY_SHOW_HINTS, true)
        val dismissed = prefs.getStringSet(KEY_DISMISSED_IDS, emptySet()).orEmpty().toSet()
        return HintTipsState(showHintsAndTips = show, dismissedTipIds = dismissed)
    }

    /** Updates whether inline contextual tip banners appear across tabs. */
    fun setShowHintsAndTips(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_HINTS, enabled).apply()
        _state.value = _state.value.copy(showHintsAndTips = enabled)
    }

    /** Dismisses a specific contextual banner permanently until the user taps Reset Tips. */
    fun dismissTip(tipId: String) {
        val updated = _state.value.dismiss(tipId)
        prefs.edit().putStringSet(KEY_DISMISSED_IDS, updated.dismissedTipIds).apply()
        _state.value = updated
    }

    /** Restores every dismissed tip banner and re-enables inline hints globally. */
    fun resetAllTips() {
        prefs.edit()
            .putBoolean(KEY_SHOW_HINTS, true)
            .remove(KEY_DISMISSED_IDS)
            .apply()
        _state.value = HintTipsState(showHintsAndTips = true, dismissedTipIds = emptySet())
    }

    companion object {
        const val PREFS_NAME = "habitat_hints_prefs"
        private const val KEY_SHOW_HINTS = "show_hints_and_tips"
        private const val KEY_DISMISSED_IDS = "dismissed_tip_ids"
    }
}

/** CompositionLocal exposing live hint/tip visibility and dismissal callbacks cleanly. */
data class HintTipsController(
    val state: HintTipsState = HintTipsState(),
    val onDismissTip: (String) -> Unit = {},
)

val LocalHintTipsController = staticCompositionLocalOf { HintTipsController() }

/**
 * Plain-English, accurate, non-cringe explainer definitions for every key Habitat setting.
 * Displayed via tap-to-open [SettingInfoButton] popovers (never long-press-only).
 */
enum class SettingHintId(
    val title: String,
    val body: String,
    val formulaOrPath: String? = null,
) {
    BUM_TIME_ART(
        title = "With Art vs Clean Card",
        body = "With Art blends a calm cached engraving behind your Home Bum Time card. Clean removes the engraving for a purely minimal card. Both work anytime — even with Challenges & Bosses turned off.",
        formulaOrPath = "Uses cached archival plates (zero extra downloads)",
    ),
    WEEKEND_PIGGY_BANK(
        title = "Weekend Piggy Bank",
        body = "Part of each day's earned minutes rolls into a protected reserve that unlocks on weekends. You can keep weekday limits tight while still enjoying earned downtime later in the week.",
        formulaOrPath = "Banked = Available now · Piggy = Saved for weekend",
    ),
    DAILY_CATEGORY_CAPS(
        title = "Daily Category Caps",
        body = "Caps stop one easy habit from paying out unlimited screen time. Lab, Lecture, Focus, and Anki each have their own daily ceiling. Cross-device sync enforces the same cap after merging offline earns.",
        formulaOrPath = "Example: Lecture capped so you mix study modes",
    ),
    SETTINGS_CHANGE_DELAY(
        title = "Settings Change Delay",
        body = "Stricter rules take effect right away. Weaker rules (higher caps, shorter cooldowns, easier proof) wait behind a tamper-resistant timer using the device's monotonic clock so impulse tweaks cannot bypass lockouts.",
        formulaOrPath = "Stricter = Instant · Weaker = Queued behind delay",
    ),
    EMERGENCY_OVERRIDE(
        title = "Emergency Override",
        body = "When you genuinely need blocked apps right now, Emergency Override grants a short audited unlock. It charges a configurable time penalty and starts a cooldown so it stays a safety valve instead of a loophole.",
        formulaOrPath = "Logged permanently in the ledger & synced",
    ),
    ANKI_VS_HABITAT_ROLLOVER(
        title = "Anki 4:00 AM vs Habitat 12:00 AM",
        body = "Anki starts a new review day at 4:00 AM by default, while Habitat rolls over daily Time Bank caps at midnight (12:00 AM) local time. Late-night Anki reviews between 12 AM and 4 AM still count safely without double-paying.",
        formulaOrPath = "Anki: 04:00 · Habitat: 00:00 (configurable)",
    ),
    CURBOX_ALLOW_OTHER_APPS(
        title = "Curbox Permission & Essentials",
        body = "Curbox blocks third-party API commands unless 'Allow other apps' is enabled. Always keep Phone, Banking, InstaPay, and Emergency apps allowlisted in Essentials so they are never locked.",
        formulaOrPath = "Curbox → Reducers → Advanced → Curbox API → Allow other apps",
    ),
    LAN_SYNC_PAIRING(
        title = "LAN Sync & Pairing Code",
        body = "Devices on the same Wi-Fi exchange signed, encrypted deltas directly without any cloud server. Pairing generates a device-bound key stored inside the encrypted Android vault; Curbox group IDs always stay per-device.",
        formulaOrPath = "AES-GCM · Zero cloud · Per-device Curbox IDs",
    ),
    THEME_SYNC(
        title = "Sync Theme Across Devices",
        body = "When enabled, your color preset, Light/Dark polarity, card artwork choice, and motion feel converge across your paired phone and tablet automatically. Local Curbox app-group IDs and API keys are NEVER synced.",
        formulaOrPath = "Last-Write-Wins (Lamport clock)",
    ),
    ABYSSAL_MODE(
        title = "Abyssal Mode",
        body = "Switches typography, ink contrast, and visual copy into the atmospheric obsidian archive tone. Turn it off anytime for the calm, high-legibility Paper utility aesthetic.",
        formulaOrPath = "Visual style only — all data & locks stay identical",
    ),
    CHALLENGES_AND_BOSSES(
        title = "Challenges & 52 Weekly Bosses",
        body = "Adds an optional rotating weekly engraving boss and 17-node Skill Tree inside the More tab. Turning this off hides RPG UI cleanly without deleting progress or affecting your Home card artwork.",
        formulaOrPath = "Restore anytime from More, Appearance, or Layout",
    ),
    THREE_GATE_DAY_PASS(
        title = "3-Gate Day-Pass",
        body = "Temporary leisure passes use deliberate friction before unlocking: confirm intent, wait through the short countdown delay, and clear your active proof/escrow check so unlocks are always conscious choices.",
        formulaOrPath = "Gate 1: Confirm · Gate 2: Cooldown · Gate 3: Verify",
    ),
}

/** Canonical IDs for the slim dismissible contextual tip banners (max 1 per tab). */
object ContextTipIds {
    const val HOME_WELCOME = "tip_home_welcome"
    const val TASKS_WORKFLOW = "tip_tasks_workflow"
    const val SHOP_HEAT = "tip_shop_heat"
    const val MORE_MODULES = "tip_more_modules"
    const val SETTINGS_SEARCH = "tip_settings_search"
}

/**
 * Tap-to-open inline info button (48.dp touch target) displaying a crisp M3 dialog card
 * with plain-English copy. Works reliably with one tap on phones, tablets, and TalkBack.
 */
@Composable
fun SettingInfoButton(
    hint: SettingHintId,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current

    IconButton(
        onClick = { open = true },
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("info_btn_${hint.name.lowercase()}"),
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = "Info about ${hint.title}",
            tint = semantics.mutedCaption,
            modifier = Modifier.size(19.dp),
        )
    }

    if (open) {
        Dialog(
            onDismissRequest = { open = false },
            properties = DialogProperties(usePlatformDefaultWidth = true),
        ) {
            Surface(
                shape = RoundedCornerShape(tuning.cardCornerDp.coerceAtLeast(18.dp)),
                color = semantics.cardElevated,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("info_dialog_${hint.name.lowercase()}"),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = hint.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = hint.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    hint.formulaOrPath?.let { extra ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = extra,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = HabitatMono,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Button(
                            onClick = { open = false },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text("Got it")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Slim, calm, dismissible contextual tip banner (max 1 per tab).
 * Automatically hides when the user dismisses it or turns off inline tips in Settings.
 */
@Composable
fun ContextTipBanner(
    tipId: String,
    text: String,
    modifier: Modifier = Modifier,
) {
    val controller = LocalHintTipsController.current
    val visible = controller.state.shouldShowTip(tipId)
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        Surface(
            shape = RoundedCornerShape((tuning.cardCornerDp * 0.78f).coerceAtLeast(12.dp)),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
            modifier = modifier
                .fillMaxWidth()
                .testTag("context_tip_$tipId"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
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
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                TextButton(
                    onClick = { controller.onDismissTip(tipId) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("dismiss_tip_$tipId"),
                ) {
                    Text(
                        text = "Got it",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Convenience header row combining a section title with an optional [SettingInfoButton]. */
@Composable
fun SettingTitleWithInfo(
    title: String,
    hint: SettingHintId? = null,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = semantics.mutedCaption,
                )
            }
        }
        if (hint != null) {
            Spacer(Modifier.width(4.dp))
            SettingInfoButton(hint = hint)
        }
    }
}

/** Reusable compact collapsible section header for progressive-disclosure `Advanced` accordions. */
@Composable
fun AdvancedAccordionHeader(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = semantics.mutedCaption,
                )
            }
            Text(
                text = if (expanded) "Hide ▲" else "Show ▼",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = HabitatMono,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

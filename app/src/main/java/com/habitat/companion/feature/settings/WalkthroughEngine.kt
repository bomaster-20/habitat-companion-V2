package com.habitat.companion.feature.settings

import androidx.compose.runtime.Immutable
import com.habitat.companion.ui.state.HabitatTabId

/**
 * Compile-time safe spotlight target IDs replacing the brittle 29-string legacy walkthrough.
 * Every anchor registered in UI and referenced in a tour shares this single enum so stale
 * or dead target IDs are impossible at compile time.
 */
enum class WalkthroughTarget(val displayLabel: String) {
    STATUS_STRIP("Top Status Strip"),
    HOME_HERO("Time Bank Hero"),
    HOME_PIGGY_BANK("Weekend Piggy Bank"),
    HOME_QUICK_ACTIONS("Quick Actions"),
    TASKS_TAB("Tasks Tab"),
    SHOP_TAB("Shop Tab"),
    MORE_TAB("More Tab"),
    SETTINGS_TAB("Settings Tab"),
    SETTINGS_HEALTH_STRIP("Health Strip"),
    CURBOX_WIZARD("Curbox Setup Wizard"),
    CUSTOMIZATION_PREVIEW("Live Home Preview"),
    CUSTOMIZATION_ART("Home Card Artwork"),
    BOSS_CODEX("Boss Codex"),
    ASPECT_TREE("Aspect Tree"),
}

/** Optional high-level tour catalog selectable from Settings → Layout, Help & Tools. */
enum class WalkthroughTourKind(
    val title: String,
    val subtitle: String,
    val durationLabel: String,
) {
    QUICK_START(
        title = "Quick Start Tour",
        subtitle = "8 quick stops across Home, Tasks, Shop, More & Settings.",
        durationLabel = "~45s",
    ),
    CURBOX_SETUP(
        title = "Curbox Setup Tour",
        subtitle = "Verify permissions, group mapping & the 10s test lock.",
        durationLabel = "~25s",
    ),
    CUSTOMIZE_FEEL(
        title = "Customize Feel & Art",
        subtitle = "Live preview, With Art / Clean, themes & motion presets.",
        durationLabel = "~25s",
    ),
    BOSSES_AND_TREE(
        title = "Bosses & Skill Tree",
        subtitle = "Weekly bosses, Aspect Tree zoom & non-destructive toggle.",
        durationLabel = "~25s",
    ),
}

/** Single typed spotlight step definition. */
@Immutable
data class WalkthroughStepDef(
    val target: WalkthroughTarget,
    val title: String,
    val body: String,
    val destinationTab: HabitatTabId,
    val destinationSettingsCategory: SettingsCategory? = null,
    val requiresBossesEnabled: Boolean = false,
)

/** Catalog of short, focused, skippable guided tours. */
object WalkthroughCatalog {

    val quickStartSteps: List<WalkthroughStepDef> = listOf(
        WalkthroughStepDef(
            target = WalkthroughTarget.STATUS_STRIP,
            title = "Live Lock Status",
            body = "See LOCKED or Bum Time status, device sync health, and your active controls at a glance.",
            destinationTab = HabitatTabId.FOCUS,
        ),
        WalkthroughStepDef(
            target = WalkthroughTarget.HOME_HERO,
            title = "Time Bank Hero",
            body = "Your earned minutes live here. Switch between With Art engravings and Clean mode anytime in Appearance.",
            destinationTab = HabitatTabId.FOCUS,
        ),
        WalkthroughStepDef(
            target = WalkthroughTarget.HOME_PIGGY_BANK,
            title = "Weekend Piggy Bank",
            body = "Unused weekday minutes sweep here automatically at 12:00 AM and unlock on Fri–Sat.",
            destinationTab = HabitatTabId.FOCUS,
        ),
        WalkthroughStepDef(
            target = WalkthroughTarget.HOME_QUICK_ACTIONS,
            title = "Quick Actions",
            body = "Start a Focus session, spend quick Bum Time minutes, or use the audited 5m Emergency Override.",
            destinationTab = HabitatTabId.FOCUS,
        ),
        WalkthroughStepDef(
            target = WalkthroughTarget.TASKS_TAB,
            title = "Tasks & Anki",
            body = "Track Daily Category Caps, import study schedules, and sync AnkiDroid (4:00 AM clock aligned).",
            destinationTab = HabitatTabId.PLUGINS,
        ),
        WalkthroughStepDef(
            target = WalkthroughTarget.SHOP_TAB,
            title = "Shop & Day-Pass",
            body = "Exchange Gold for hour passes or upgrades. Full Vacation Day-Passes use a 3-gate check.",
            destinationTab = HabitatTabId.SHOP,
        ),
        WalkthroughStepDef(
            target = WalkthroughTarget.MORE_TAB,
            title = "More & Restore Bosses",
            body = "Open Time Bank, Proofs, and the Aspect Tree. Hidden Bosses can always be restored here in one tap.",
            destinationTab = HabitatTabId.LEDGER,
        ),
        WalkthroughStepDef(
            target = WalkthroughTarget.SETTINGS_TAB,
            title = "Calm 5-Category Settings",
            body = "Jump straight into Appearance, Curbox Setup, Study/AI, Sync, or Layout & Help — with live search.",
            destinationTab = HabitatTabId.SETTINGS,
        ),
    )

    val curboxSetupSteps: List<WalkthroughStepDef> = listOf(
        WalkthroughStepDef(
            target = WalkthroughTarget.SETTINGS_HEALTH_STRIP,
            title = "Live Health Strip",
            body = "Amber dots show anything missing setup. Tap Curbox or Shizuku to jump right in.",
            destinationTab = HabitatTabId.SETTINGS,
        ),
        WalkthroughStepDef(
            target = WalkthroughTarget.CURBOX_WIZARD,
            title = "6-Step Curbox Wizard",
            body = "Enable Curbox API → Allow other apps, map Tier 1/2 groups locally, and run the 10s test lock.",
            destinationTab = HabitatTabId.SETTINGS,
            destinationSettingsCategory = SettingsCategory.LOCKDOWN_CURBOX,
        ),
        WalkthroughStepDef(
            target = WalkthroughTarget.HOME_QUICK_ACTIONS,
            title = "Safe Re-Lock Test",
            body = "Once connected, spending or overriding Bum Time cleanly locks and re-locks on both devices.",
            destinationTab = HabitatTabId.FOCUS,
        ),
    )

    val customizeFeelSteps: List<WalkthroughStepDef> = listOf(
        WalkthroughStepDef(
            target = WalkthroughTarget.CUSTOMIZATION_PREVIEW,
            title = "Truth-Locked Preview",
            body = "Shares the exact Home card widget — every color, bounce, and art toggle updates live.",
            destinationTab = HabitatTabId.SETTINGS,
            destinationSettingsCategory = SettingsCategory.APPEARANCE,
        ),
        WalkthroughStepDef(
            target = WalkthroughTarget.CUSTOMIZATION_ART,
            title = "Independent Card Art",
            body = "Choose With Art or Clean and swap archival engravings — works even with Boss mode OFF.",
            destinationTab = HabitatTabId.SETTINGS,
            destinationSettingsCategory = SettingsCategory.APPEARANCE,
        ),
        WalkthroughStepDef(
            target = WalkthroughTarget.HOME_HERO,
            title = "Check Your Home Screen",
            body = "Return Home anytime to see your exact engraving plate and motion feel in action.",
            destinationTab = HabitatTabId.FOCUS,
        ),
    )

    val bossesAndTreeSteps: List<WalkthroughStepDef> = listOf(
        WalkthroughStepDef(
            target = WalkthroughTarget.MORE_TAB,
            title = "Non-Destructive Toggle",
            body = "Challenges & 52 Weekly Bosses stay hidden until you want them — all XP and unlocks stay safe.",
            destinationTab = HabitatTabId.LEDGER,
        ),
        WalkthroughStepDef(
            target = WalkthroughTarget.BOSS_CODEX,
            title = "52-Week Boss Codex",
            body = "Inspect weekly engravings in Window, Half, or Full-Screen zoom and jump straight to weakness branches.",
            destinationTab = HabitatTabId.LEDGER,
            requiresBossesEnabled = true,
        ),
        WalkthroughStepDef(
            target = WalkthroughTarget.ASPECT_TREE,
            title = "Aspect Tree",
            body = "Pinch-zoom prerequisites across all 4 branches or toggle into List accordion view.",
            destinationTab = HabitatTabId.LEDGER,
        ),
    )

    fun stepsFor(kind: WalkthroughTourKind): List<WalkthroughStepDef> = when (kind) {
        WalkthroughTourKind.QUICK_START -> quickStartSteps
        WalkthroughTourKind.CURBOX_SETUP -> curboxSetupSteps
        WalkthroughTourKind.CUSTOMIZE_FEEL -> customizeFeelSteps
        WalkthroughTourKind.BOSSES_AND_TREE -> bossesAndTreeSteps
    }
}

/**
 * Pure-JVM self-healing walkthrough state machine.
 * Guarantees impossible-to-stuck progression: missing/hidden targets auto-skip cleanly,
 * Back/Next/Skip never overflow bounds, and anchor timeouts finish gracefully.
 */
class WalkthroughStateMachine(
    val tourKind: WalkthroughTourKind = WalkthroughTourKind.QUICK_START,
    private val steps: List<WalkthroughStepDef> = WalkthroughCatalog.stepsFor(tourKind),
) {
    var currentIndex: Int = 0
        private set

    var isActive: Boolean = false
        private set

    var skippedTargets: MutableSet<WalkthroughTarget> = mutableSetOf()
        private set

    val currentStep: WalkthroughStepDef?
        get() = if (isActive && currentIndex in steps.indices) steps[currentIndex] else null

    val totalSteps: Int
        get() = steps.size.coerceAtLeast(1)

    val stepNumber: Int
        get() = (currentIndex + 1).coerceIn(1, totalSteps)

    val isLastStep: Boolean
        get() = currentIndex >= steps.lastIndex

    fun start(bossesEnabled: Boolean, availableTabs: Set<HabitatTabId>? = null): WalkthroughStepDef? {
        skippedTargets.clear()
        isActive = steps.isNotEmpty()
        currentIndex = 0
        if (!isActive) return null
        return advancePastUnavailable(bossesEnabled, availableTabs)
    }

    fun next(bossesEnabled: Boolean, availableTabs: Set<HabitatTabId>? = null): WalkthroughStepDef? {
        if (!isActive) return null
        currentIndex += 1
        return advancePastUnavailable(bossesEnabled, availableTabs)
    }

    fun back(): WalkthroughStepDef? {
        if (!isActive) return null
        var prev = currentIndex - 1
        while (prev >= 0 && steps[prev].target in skippedTargets) {
            prev -= 1
        }
        currentIndex = prev.coerceAtLeast(0)
        return currentStep
    }

    fun skipAll() {
        isActive = false
    }

    /** Called when an anchor fails to mount within the 1,200ms bounded wait window. */
    fun onTargetMissingOrTimeout(bossesEnabled: Boolean, availableTabs: Set<HabitatTabId>? = null): WalkthroughStepDef? {
        val step = currentStep ?: run {
            isActive = false
            return null
        }
        skippedTargets.add(step.target)
        currentIndex += 1
        return advancePastUnavailable(bossesEnabled, availableTabs)
    }

    private fun advancePastUnavailable(bossesEnabled: Boolean, availableTabs: Set<HabitatTabId>?): WalkthroughStepDef? {
        while (currentIndex < steps.size) {
            val candidate = steps[currentIndex]
            val blockedByBoss = candidate.requiresBossesEnabled && !bossesEnabled
            val blockedByTab = availableTabs != null && candidate.destinationTab !in availableTabs
            if (!blockedByBoss && !blockedByTab) {
                return candidate
            }
            skippedTargets.add(candidate.target)
            currentIndex += 1
        }
        isActive = false
        return null
    }

    companion object {
        const val ANCHOR_TIMEOUT_MS = 1_200L
    }
}

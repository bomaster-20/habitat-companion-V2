package com.habitat.companion.feature.settings

import androidx.compose.runtime.Immutable
import com.habitat.companion.core.curbox.CurboxFsmState
import com.habitat.companion.ui.state.HabitatUiState

/**
 * 5 calm, scannable top-level categories powering the ground-up Master-Detail Settings hub.
 * Replaces the cluttered horizontal 6-tab chip wall.
 */
enum class SettingsCategory(
    val title: String,
    val shortTitle: String,
    val purposeBanner: String,
    val keywords: List<String>,
) {
    APPEARANCE(
        title = "Appearance & Feel",
        shortTitle = "Appearance",
        purposeBanner = "Pick your theme, toggle Home engraving art, tune motion feel, switch icons, or enable Abyssal & Boss modes.",
        keywords = listOf(
            "theme", "color", "palette", "paper", "abyssal", "dark", "light",
            "art", "clean", "engraving", "bum", "home", "preview", "swap",
            "motion", "bounce", "morph", "vibrancy", "roundness", "density", "calm", "expressive", "maximum",
            "icon", "launcher", "reroll", "undo", "boss", "bosses", "challenges", "codex", "font", "serif",
        ),
    ),
    LOCKDOWN_CURBOX(
        title = "Lockdown & Curbox",
        shortTitle = "Lock & Curbox",
        purposeBanner = "Connect Curbox, map your local lock groups, adjust daily caps, rollover, Change Delay, and emergency overrides.",
        keywords = listOf(
            "curbox", "wizard", "lock", "unlock", "shizuku", "permission", "api",
            "reducers", "allow", "group", "tier", "essentials", "exempt", "banking",
            "piggy", "rollover", "midnight", "cap", "caps", "delay", "change", "override", "emergency", "rules", "test",
        ),
    ),
    STUDY_TASKS_AI(
        title = "Study, Tasks & AI",
        shortTitle = "Study & AI",
        purposeBanner = "Configure Shizuku privileges, Calendar/Tasks sources, AnkiDroid (4:00 AM aligned), and Gemini photo proofs.",
        keywords = listOf(
            "anki", "ankidroid", "flashcard", "4am", "4:00", "gemini", "ai", "key",
            "proof", "camera", "photo", "calendar", "tasks", "google", "import", "schedule", "shizuku",
        ),
    ),
    DEVICES_SYNC(
        title = "Devices & Sync",
        shortTitle = "Sync & Devices",
        purposeBanner = "Keep Phone and Tablet aligned via LAN sync, pairing-code key transfer, theme sync, backups, and conflict logs.",
        keywords = listOf(
            "sync", "lan", "wifi", "peer", "tablet", "phone", "pairing", "code", "vault",
            "theme", "backup", "drive", "saf", "syncthing", "jsonl", "export", "import", "conflict", "ledger",
        ),
    ),
    LAYOUT_HELP_TOOLS(
        title = "Layout, Help & Tools",
        shortTitle = "Layout & Help",
        purposeBanner = "Reorder tabs, restore hidden Bosses, replay guided tours, control hints & tips, and inspect diagnostics.",
        keywords = listOf(
            "layout", "tab", "tabs", "order", "reorder", "hide", "show", "restore", "boss", "bosses",
            "walkthrough", "tour", "guide", "replay", "hint", "hints", "tip", "tips", "help",
            "proof", "gallery", "ledger", "checksum", "diagnostics", "sandbox", "break-glass", "version",
        ),
    ),
}

/** Single searchable setting item jumping directly to a category and card key. */
@Immutable
data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val description: String,
    val category: SettingsCategory,
    val keywords: List<String>,
)

/** Live search catalog across all 5 categories with plain-English titles and descriptions. */
object SettingsSearchIndex {
    val entries: List<SettingsSearchEntry> = listOf(
        SettingsSearchEntry("theme_gallery", "Theme & Colors", "Browse 12 themes, Reroll, Lock Light/Dark & Undo.", SettingsCategory.APPEARANCE, listOf("theme", "color", "reroll", "undo", "paper", "palette")),
        SettingsSearchEntry("home_card_art", "Home Card Artwork", "With Art or Clean, Archival Focus plates & Swap Engraving.", SettingsCategory.APPEARANCE, listOf("art", "clean", "bum", "engraving", "swap", "home")),
        SettingsSearchEntry("motion_feel", "Motion & Feel", "Calm, Expressive, Maximum presets & physics sliders.", SettingsCategory.APPEARANCE, listOf("motion", "bounce", "morph", "roundness", "vibrancy", "density")),
        SettingsSearchEntry("abyssal_mode", "Abyssal Mode", "Obsidian dark theme, engraved serif & ambient dust.", SettingsCategory.APPEARANCE, listOf("abyssal", "dark", "serif", "dust")),
        SettingsSearchEntry("challenges_bosses", "Challenges & 52 Weekly Bosses", "Toggle Bosses non-destructively & show Home card.", SettingsCategory.APPEARANCE, listOf("boss", "bosses", "challenges", "codex")),
        SettingsSearchEntry("app_icon", "App Icon (9 Variants)", "Switch adaptive launcher icons safely via activity-alias.", SettingsCategory.APPEARANCE, listOf("icon", "launcher", "alias", "matrix")),
        SettingsSearchEntry("curbox_wizard", "Curbox Setup Wizard", "6-step guided setup, group mapping & 10s test lock.", SettingsCategory.LOCKDOWN_CURBOX, listOf("curbox", "wizard", "api", "reducers", "group", "test")),
        SettingsSearchEntry("lock_rules", "Lockdown Rules & Rollover", "Daily caps, Weekend Piggy Bank & Essentials allowlist.", SettingsCategory.LOCKDOWN_CURBOX, listOf("piggy", "bank", "rollover", "cap", "caps", "essentials", "rules")),
        SettingsSearchEntry("change_delay", "Settings Change Delay", "Stricter now, looser after reboot-safe countdown.", SettingsCategory.LOCKDOWN_CURBOX, listOf("delay", "change", "countdown", "anti-cheat")),
        SettingsSearchEntry("emergency_override", "Emergency Override", "5m unlock, 10m penalty, 0 refund & 120m cooldown.", SettingsCategory.LOCKDOWN_CURBOX, listOf("override", "emergency", "break-glass")),
        SettingsSearchEntry("anki_sync", "AnkiDroid Integration", "2-stage flashcard sync with 4:00 AM day alignment.", SettingsCategory.STUDY_TASKS_AI, listOf("anki", "ankidroid", "flashcard", "4am")),
        SettingsSearchEntry("gemini_ai", "Gemini Proof Camera", "Configure proof verification key & camera capture.", SettingsCategory.STUDY_TASKS_AI, listOf("gemini", "ai", "proof", "camera", "photo")),
        SettingsSearchEntry("calendar_tasks", "Calendar & Tasks Sources", "Connect read-only schedules and Google Tasks.", SettingsCategory.STUDY_TASKS_AI, listOf("calendar", "tasks", "import", "schedule")),
        SettingsSearchEntry("lan_sync", "LAN Sync & Pairing Code", "Instant Phone ↔ Tablet sync & encrypted key transfer.", SettingsCategory.DEVICES_SYNC, listOf("sync", "lan", "pairing", "code", "wifi", "tablet", "phone")),
        SettingsSearchEntry("theme_sync", "Sync Theme Across Devices", "Keep Tablet light while Phone stays dark when OFF.", SettingsCategory.DEVICES_SYNC, listOf("theme", "sync", "appearance")),
        SettingsSearchEntry("backups", "Backups & Conflict Log", "Google Drive, SAF folder, JSONL export & audit log.", SettingsCategory.DEVICES_SYNC, listOf("backup", "drive", "saf", "jsonl", "conflict")),
        SettingsSearchEntry("layout_reorder", "Reorder Tabs & Modules", "Customize tab order, More sections & hide optional tabs.", SettingsCategory.LAYOUT_HELP_TOOLS, listOf("layout", "reorder", "tab", "hide", "order")),
        SettingsSearchEntry("restore_bosses", "Restore Hidden Bosses", "1-tap restore without losing XP or defeated weeks.", SettingsCategory.LAYOUT_HELP_TOOLS, listOf("boss", "bosses", "restore", "hidden")),
        SettingsSearchEntry("walkthrough_tours", "Walkthrough Tours", "Quick Start (8 steps) + 3 optional mini-tours.", SettingsCategory.LAYOUT_HELP_TOOLS, listOf("walkthrough", "tour", "guide", "replay", "help")),
        SettingsSearchEntry("hints_tips", "Hints & Tips", "Show or hide inline banners and reset dismissed tips.", SettingsCategory.LAYOUT_HELP_TOOLS, listOf("hint", "hints", "tip", "tips")),
        SettingsSearchEntry("diagnostics", "Ledger & Diagnostics", "Checksum, proof gallery, console logs & app version.", SettingsCategory.LAYOUT_HELP_TOOLS, listOf("diag", "diagnostics", "ledger", "checksum", "sandbox", "version")),
    )

    fun search(query: String): List<SettingsSearchEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return entries.filter { entry ->
            entry.title.lowercase().contains(q) ||
                entry.description.lowercase().contains(q) ||
                entry.category.title.lowercase().contains(q) ||
                entry.keywords.any { kw -> kw.contains(q) || q.contains(kw) }
        }
    }

    /** Generates crisp 1-line live summaries rendered on each Settings Dashboard Hub card. */
    fun liveSummary(
        category: SettingsCategory,
        state: HabitatUiState,
        challengesAndBossesEnabled: Boolean,
        curboxFsmState: CurboxFsmState,
        curboxMappedCount: Int,
        syncHealthOk: Boolean,
        ankiReady: Boolean,
        syncAppearancePrefsEnabled: Boolean = true,
    ): String = when (category) {
        SettingsCategory.APPEARANCE -> {
            val art = if (state.bumTimeShowArt) "Art ON" else "Clean"
            val cal = state.motionCalibration.lowercase().replaceFirstChar { it.uppercase() }
            "$cal · ${state.themePreset.label} · $art"
        }
        SettingsCategory.LOCKDOWN_CURBOX -> {
            val status = if (curboxFsmState == CurboxFsmState.READY) "In sync" else "Needs setup"
            val groups = if (curboxMappedCount == 1) "1 group" else "$curboxMappedCount groups"
            "$groups · $status"
        }
        SettingsCategory.STUDY_TASKS_AI -> {
            val anki = if (ankiReady) "Anki Ready" else "Anki Setup"
            val ai = if (state.geminiKeyConfigured) "Gemini Ready" else "Gemini Off"
            "$anki · $ai"
        }
        SettingsCategory.DEVICES_SYNC -> {
            val sync = if (syncHealthOk) "Synced" else "Local / Ready"
            val theme = if (syncAppearancePrefsEnabled) "Theme Sync ON" else "Per-device theme"
            "$sync · $theme"
        }
        SettingsCategory.LAYOUT_HELP_TOOLS -> {
            val boss = if (challengesAndBossesEnabled) "Bosses ON" else "Bosses Hidden"
            val tips = if (state.showHintsAndTips) "Tips ON" else "Tips OFF"
            "$boss · $tips · Tours"
        }
    }
}

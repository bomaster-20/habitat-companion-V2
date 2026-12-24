package com.habitat.companion.feature.settings

/**
 * The 5 calm, intuitive top-level categories in the rebuilt Settings Master-Detail Hub.
 */
enum class SettingsCategoryId(
    val title: String,
    val purpose: String,
) {
    APPEARANCE_FEEL(
        title = "Appearance & Feel",
        purpose = "Customize colors, Home card artwork, tactile motion, Abyssal mode, and your app icon.",
    ),
    LOCKDOWN_CURBOX(
        title = "Lockdown & Curbox",
        purpose = "Connect Curbox, allowlist essentials, configure lock rules, and inspect live sync health.",
    ),
    STUDY_TASKS_AI(
        title = "Study, Tasks & AI",
        purpose = "Tune Anki flashcard rewards, AI photo proof verification, Calendar, and task behavior.",
    ),
    DEVICES_SYNC(
        title = "Devices & Sync",
        purpose = "Keep your phone and tablet in sync over Wi-Fi, Google Drive, or a local folder.",
    ),
    LAYOUT_HELP_TOOLS(
        title = "Layout, Help & Tools",
        purpose = "Reorder tabs, restore hidden modules, replay guided tours, reset tips, and export diagnostics.",
    ),
}

/**
 * Indexed setting entry backing the top Settings search bar.
 * Tapping a search result jumps straight to [category] and briefly highlights [highlightKey].
 */
data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val description: String,
    val category: SettingsCategoryId,
    val highlightKey: String,
    val keywords: List<String>,
)

/**
 * Complete, pure JVM-testable search catalog for every user-facing setting in Phase 7.
 */
object SettingsSearchCatalog {
    val entries: List<SettingsSearchEntry> = listOf(
        // Appearance & Feel (Phase 8: 6 Metrolist-style sub-pages)
        SettingsSearchEntry(
            id = "theme_colors",
            title = "Theme & Colors",
            description = "Display mode (AMOLED), 12 themes, 9 palette styles, custom #HEX seed, reroll & undo",
            category = SettingsCategoryId.APPEARANCE_FEEL,
            highlightKey = "appearance_theme",
            keywords = listOf("theme", "color", "palette", "reroll", "light", "dark", "paper", "amoled", "undo", "preset", "hex", "seed", "material you", "swatch", "contrast"),
        ),
        SettingsSearchEntry(
            id = "theme_sync",
            title = "Sync Theme Across Devices",
            description = "Mirror colors, polarity, card art, and motion feel across paired devices",
            category = SettingsCategoryId.APPEARANCE_FEEL,
            highlightKey = "appearance_theme",
            keywords = listOf("sync", "theme", "mirror", "appearance", "cross-device", "tablet"),
        ),
        SettingsSearchEntry(
            id = "typography_fonts",
            title = "Typography & Custom Fonts",
            description = "5 built-in font pairings, SAF .ttf/.otf import, Reset font, and UI Enhancements",
            category = SettingsCategoryId.APPEARANCE_FEEL,
            highlightKey = "appearance_typography",
            keywords = listOf("font", "typography", "ttf", "otf", "serif", "mono", "sans", "import", "editorial", "enhancements", "reset"),
        ),
        SettingsSearchEntry(
            id = "layout_chrome",
            title = "Layout Style & Chrome",
            description = "Modern/Editorial/Classic card, floating pill nav, live-focus bar, wavy slider & thickness",
            category = SettingsCategoryId.APPEARANCE_FEEL,
            highlightKey = "appearance_layout",
            keywords = listOf("layout", "chrome", "floating", "pill", "cookie", "scallop", "wavy", "slider", "thickness", "ruler", "stack", "gap", "shape", "squircle", "modern", "editorial", "classic", "monochrome", "hero"),
        ),
        SettingsSearchEntry(
            id = "bum_time_art",
            title = "Home Card Artwork",
            description = "Switch With Art or Clean, art opacity, animations, and 11 archival plates",
            category = SettingsCategoryId.APPEARANCE_FEEL,
            highlightKey = "appearance_artwork",
            keywords = listOf("art", "clean", "engraving", "bum", "home", "card", "preview", "plate", "astrolabe", "swap", "opacity", "backdrop"),
        ),
        SettingsSearchEntry(
            id = "motion_feel",
            title = "Motion, Particles & Boss Physics",
            description = "Calm/Expressive/Maximum springs, particle bursts, transitions, sway & hit intensity",
            category = SettingsCategoryId.APPEARANCE_FEEL,
            highlightKey = "appearance_motion",
            keywords = listOf("motion", "bounce", "morph", "spring", "vibrancy", "roundness", "physics", "reduce", "haptic", "calm", "particle", "burst", "teleport", "sway", "rig", "poke", "recoil", "amplitude"),
        ),
        SettingsSearchEntry(
            id = "display_smoothness",
            title = "Display & Smoothness (Per-Device)",
            description = "120Hz preferred refresh rate, display density scale, and landscape scaling",
            category = SettingsCategoryId.APPEARANCE_FEEL,
            highlightKey = "appearance_display",
            keywords = listOf("display", "smooth", "120hz", "90hz", "60hz", "refresh", "rate", "density", "scale", "landscape", "per-device", "fps"),
        ),
        SettingsSearchEntry(
            id = "abyssal_mode",
            title = "Abyssal Mode",
            description = "Toggle the obsidian atmospheric archive tone",
            category = SettingsCategoryId.APPEARANCE_FEEL,
            highlightKey = "appearance_modes",
            keywords = listOf("abyssal", "tone", "dark", "archive", "serif", "mode", "style"),
        ),
        SettingsSearchEntry(
            id = "challenges_bosses",
            title = "Challenges & 52 Weekly Bosses",
            description = "Show or hide weekly bosses, Home boss card, and open the Boss Codex",
            category = SettingsCategoryId.APPEARANCE_FEEL,
            highlightKey = "appearance_modes",
            keywords = listOf("boss", "challenges", "codex", "rpg", "weekly", "skill", "tree", "restore"),
        ),
        SettingsSearchEntry(
            id = "app_icon",
            title = "App Icon",
            description = "Pick from all 9 adaptive launcher icon designs",
            category = SettingsCategoryId.APPEARANCE_FEEL,
            highlightKey = "appearance_modes",
            keywords = listOf("icon", "launcher", "logo", "alias", "badge", "adaptive"),
        ),
        // Lockdown & Curbox
        SettingsSearchEntry(
            id = "curbox_wizard",
            title = "Curbox Setup & Live Sync",
            description = "6-step guided Curbox connection, Allow other apps, group IDs, and 10s Test Lock",
            category = SettingsCategoryId.LOCKDOWN_CURBOX,
            highlightKey = "curbox_setup",
            keywords = listOf("curbox", "shizuku", "permission", "reducers", "allow", "group", "test", "lock", "wizard", "tier"),
        ),
        SettingsSearchEntry(
            id = "lock_rules_caps",
            title = "Lock Rules, Piggy Bank & Caps",
            description = "Configure earn rates, Weekend Piggy Bank split, and daily category caps",
            category = SettingsCategoryId.LOCKDOWN_CURBOX,
            highlightKey = "lock_rules",
            keywords = listOf("piggy", "weekend", "cap", "caps", "earn", "rate", "bum", "bank", "override", "emergency", "penalty"),
        ),
        SettingsSearchEntry(
            id = "change_delay",
            title = "Settings Change Delay",
            description = "Tamper-resistant cooldown delaying weaker rule edits",
            category = SettingsCategoryId.LOCKDOWN_CURBOX,
            highlightKey = "lock_delay",
            keywords = listOf("delay", "cooldown", "tamper", "strict", "pending", "clock", "lockout"),
        ),
        SettingsSearchEntry(
            id = "essentials_allowlist",
            title = "Essentials Allowlist",
            description = "Apps like Phone, Banking, and InstaPay that can never be blocked",
            category = SettingsCategoryId.LOCKDOWN_CURBOX,
            highlightKey = "lock_essentials",
            keywords = listOf("allowlist", "essential", "bank", "instapay", "phone", "emergency", "exempt"),
        ),
        // Study, Tasks & AI
        SettingsSearchEntry(
            id = "anki_settings",
            title = "AnkiDroid Rewards",
            description = "Link AnkiDroid decks and configure 4:00 AM vs midnight rollover rewards",
            category = SettingsCategoryId.STUDY_TASKS_AI,
            highlightKey = "study_anki",
            keywords = listOf("anki", "flashcard", "deck", "review", "rollover", "study", "4am"),
        ),
        SettingsSearchEntry(
            id = "gemini_ai",
            title = "Gemini AI Photo Proof",
            description = "Manage AI verification key, strictness, and proof photo check rules",
            category = SettingsCategoryId.STUDY_TASKS_AI,
            highlightKey = "study_gemini",
            keywords = listOf("gemini", "ai", "proof", "photo", "camera", "key", "verify", "pose"),
        ),
        SettingsSearchEntry(
            id = "calendar_tasks",
            title = "Calendar & Schedule Sync",
            description = "Read-only Calendar access and Google Tasks import settings",
            category = SettingsCategoryId.STUDY_TASKS_AI,
            highlightKey = "study_calendar",
            keywords = listOf("calendar", "google", "tasks", "agenda", "schedule", "import", "event"),
        ),
        // Devices & Sync
        SettingsSearchEntry(
            id = "sync_hub",
            title = "LAN Sync, Pairing & Backup",
            description = "Pair phone & tablet over Wi-Fi, configure Drive or SAF folder sync",
            category = SettingsCategoryId.DEVICES_SYNC,
            highlightKey = "sync_hub",
            keywords = listOf("sync", "lan", "wifi", "pairing", "code", "vault", "drive", "saf", "folder", "backup", "export", "import"),
        ),
        // Layout, Help & Tools
        SettingsSearchEntry(
            id = "layout_order",
            title = "Tab & Section Order",
            description = "Reorder bottom tabs, show/hide tabs, reorder More sections, restore Bosses",
            category = SettingsCategoryId.LAYOUT_HELP_TOOLS,
            highlightKey = "layout_order",
            keywords = listOf("tab", "order", "reorder", "hide", "layout", "more", "shop", "tasks", "boss", "restore"),
        ),
        SettingsSearchEntry(
            id = "walkthrough_tips",
            title = "Guided Tours & Inline Tips",
            description = "Replay Quick Start or mini-tours, toggle tips, and reset dismissed banners",
            category = SettingsCategoryId.LAYOUT_HELP_TOOLS,
            highlightKey = "layout_help",
            keywords = listOf("walkthrough", "tour", "guide", "help", "tips", "hint", "hints", "replay", "reset", "tutorial"),
        ),
        SettingsSearchEntry(
            id = "diagnostics",
            title = "Diagnostics & Audit Logs",
            description = "Inspect diagnostic logs, conflict audit history, and copy support bundle",
            category = SettingsCategoryId.LAYOUT_HELP_TOOLS,
            highlightKey = "layout_diag",
            keywords = listOf("diag", "diagnostic", "log", "report", "audit", "checksum", "bundle", "version", "debug"),
        ),
    )

    /** Scores and returns matching settings entries for plain-English search queries. */
    fun search(query: String): List<SettingsSearchEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val tokens = q.split(Regex("\\s+")).filter { it.isNotBlank() }
        return entries
            .mapNotNull { entry ->
                val titleL = entry.title.lowercase()
                val descL = entry.description.lowercase()
                val kwHits = tokens.count { tok ->
                    titleL.contains(tok) ||
                        descL.contains(tok) ||
                        entry.keywords.any { it.contains(tok) || tok.contains(it) }
                }
                if (kwHits == 0) {
                    null
                } else {
                    val bonus = if (titleL.contains(q)) 4 else 0
                    entry to (kwHits * 2 + bonus)
                }
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }
}

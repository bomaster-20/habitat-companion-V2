package com.habitat.companion.feature.settings

import androidx.compose.runtime.Immutable
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.ThemeTone

/**
 * Structured explainer entry powering global long-press hints and `?` Inspect Mode.
 * Tone-aware: switches cleanly between STANDARD and ABYSSAL_ARCHIVE copy.
 */
@Immutable
data class HabitatHint(
    val id: String,
    val category: String,
    val standardTitle: String,
    val abyssalTitle: String,
    val standardBody: String,
    val abyssalBody: String,
    val formulaHint: String? = null,
    val jumpTargetTab: HabitatTabId? = null,
) {
    fun titleFor(tone: ThemeTone): String =
        if (tone == ThemeTone.ABYSSAL_ARCHIVE) abyssalTitle else standardTitle

    fun bodyFor(tone: ThemeTone): String =
        if (tone == ThemeTone.ABYSSAL_ARCHIVE) abyssalBody else standardBody
}

object HintRegistry {
    private val map: Map<String, HabitatHint> = listOf(
        // --- 7 Navigation Tabs ---
        HabitatHint("tab_focus", "Navigate", "Focus Tab", "Chamber Tab", "Your main command deck for timers, loadouts, quests, and daily rhythm.", "Primary vigil chamber housing chronometer, rituals, and active threats.", jumpTargetTab = HabitatTabId.FOCUS),
        HabitatHint("tab_shop", "Navigate", "Shop Tab", "Exchange Tab", "Spend earned Gold on passes, buffs, vault upgrades, and Focus Pill cosmetics.", "Trade Shards for temporary wards, vessel boosts, and relic cosmetics.", jumpTargetTab = HabitatTabId.SHOP),
        HabitatHint("tab_plugins", "Navigate", "Plugins Tab", "Bounties Tab", "Connect proof gates, movement/study bounties, schedules, and local sync.", "Attach optional seals, physical proof gates, and ledger conduits.", jumpTargetTab = HabitatTabId.PLUGINS),
        HabitatHint("tab_boss", "Navigate", "Weekly Challenge", "Abyssal Boss", "Face the rotating weekly entity with breakable milestones, Rites, and procedural audio.", "Confront the cycling horror across 4 cracked seals and themed atmospheres.", jumpTargetTab = HabitatTabId.BOSS),
        HabitatHint("tab_tree", "Navigate", "Skill Tree", "Aspect Tree", "Spend earned skill points on the 17-node radial constellation with Rite synergies.", "Etch aspects into the radial spire to amplify rituals and boss damage.", jumpTargetTab = HabitatTabId.TREE),
        HabitatHint("tab_ledger", "Navigate", "Ledger Tab", "Archive Ledger", "Inspect every append-only Gold/XP/Boss/Calendar event with sync metadata.", "Chronicle every immutable Shard, Seal, and Ritual entry in sequence.", jumpTargetTab = HabitatTabId.LEDGER),
        HabitatHint("tab_settings", "Navigate", "Settings Hub", "Engine Hub", "Manage Curbox safety, Customization, Navigation tabs, Calendar, Sync, and Diagnostics.", "Configure Curbox wards, appearance, navigation, calendar, and archive tools.", jumpTargetTab = HabitatTabId.SETTINGS),

        // --- Header Global Tools ---
        HabitatHint("header_customize", "Appearance", "Customize Look & Themes", "Customize Look & Themes", "Open the 5-tab customization hub: Themes, Random, Art, Frame, and Layout. Applies live everywhere.", "Shape obsidian palettes, particle art, engraved frames, icons, and audio live across every view."),
        HabitatHint("header_commands", "Navigation", "Quick Command Palette", "Quick Command Palette", "Fuzzy-search all 7 tabs (even hidden ones), quick actions, and all 5 Rites in one tap.", "Summon any tab, ritual, theme roll, or archive action without digging through menus."),
        HabitatHint("header_inspect", "Help", "Inspect Mode (?)", "Inspect Mode (?)", "When ON, tapping any control shows its explainer instead of triggering it. Tap Done to exit.", "Toggle field-manual mode: tap any glyph or control to inspect its purpose safely."),
        HabitatHint("header_viewport", "Preview", "Viewport & Edge States", "Viewport & Edge States", "PREVIEW_ONLY: Test Phone 390dp, Tablet 720/1080dp, Day-1 Empty, Unbound, Shizuku Revoked, and No-Gold states.", "PREVIEW_ONLY: Simulate compact/tablet widths and fault conditions without wiping real state."),

        // --- Focus Hero & Controls ---
        HabitatHint("focus_timer", "Focus", "Live Session Timer", "Vigil Chronometer", "Counts down your active sprint with tabular numerals so digits never jitter.", "Tracks your unbroken vigil. Tabular digits lock cleanly against obsidian.", "DMG = min × combo × rite"),
        HabitatHint("focus_loadout", "Focus", "Loadout Preset", "Ritual Loadout", "Selects duration, break ratio, and matrix glyph before launching a session.", "Chooses vigil length, rest interval, and engraved matrix glyph."),
        HabitatHint("focus_start", "Focus", "Start Focus", "Begin Vigil", "Locks distractions under the active Curbox profile and starts earning Gold, XP, and Boss DMG.", "Seals the chamber under your active profile to earn Shards, XP, and strike the threat."),
        HabitatHint("focus_pause", "Focus", "Pause / Resume", "Hold / Resume", "Briefly halts your active countdown while preserving session progress.", "Suspends the chronometer without breaking the seal."),
        HabitatHint("focus_stake", "Stakes", "High-Stakes Escrow", "Binding Escrow", "Locks 50+ Gold in escrow for bonus payout on completion. Forfeiting burns it permanently.", "Pledges 50+ Shards into crimson escrow. Breaking early turns them to ash.", "50g+ -> Bonus on win, burned on forfeit"),
        HabitatHint("focus_combo", "Focus", "Combo Multiplier", "Resonance Multiplier", "Chains completed sprints to boost both Gold earned and Weekly Boss damage.", "Consecutive unbroken vigils amplify Shard yield and Boss damage.", "Range: 1.0x .. 2.5x"),
        HabitatHint("focus_desk_clock", "Focus", "Desk Clock Mode", "Silent Vigil Clock", "Fullscreen OLED-dim timer built for horizontal phone stands and Honor Pad tablets.", "Minimalist dark-void timepiece with live stipple art for bedside or desk stands."),
        HabitatHint("focus_park_thought", "Focus", "Park Distraction", "Seal Thought", "Quickly capture a stray thought mid-sprint so you can review it safely on the receipt.", "Trap passing urges on paper to be reviewed only after the vigil closes."),
        HabitatHint("focus_forfeit", "Safety", "Hold-to-Forfeit", "Break Seal (Forfeit)", "Press and hold continuously for 3 full seconds to bail out. Burns escrow and resets combo.", "Three-second friction lock prevents impulsive abandonment. Burns escrow and resets resonance."),
        HabitatHint("focus_tune", "Appearance", "Customize Art & Pill", "Customize Art & Pill", "Jumps straight to Customization → Art to swap Stipple/Matrix/ASCII, artwork, or dot shape.", "Opens Art controls to shift particle rendering, relic scene, or dot geometry."),
        HabitatHint("calendar_up_next", "Calendar", "Up Next (Calendar)", "Scheduled Vigil", "PREVIEW_ONLY mock calendar block. Tap Arm Event to load its exact duration into your timer.", "PREVIEW_ONLY read-only calendar preview. Arms the block's duration directly.", jumpTargetTab = HabitatTabId.SETTINGS),
        HabitatHint("calendar_gap_sprint", "Calendar", "Free-Gap Sprint", "Gap Sprint", "Fits a quick 25m sprint inside an open gap between scheduled calendar blocks.", "Claims an unguarded gap between duties with a swift 25-minute vigil."),

        // --- Home Modules ---
        HabitatHint("home_boss_banner", "Boss", "Weekly Challenge Banner", "Active Horror Banner", "Shows live HP, cycle countdown, and phase of this week's rotating entity.", "Tracks remaining vitality, phase shifts, and time left in the weekly cycle.", jumpTargetTab = HabitatTabId.BOSS),
        HabitatHint("home_parry", "Discipline", "Temptations Blocked", "Urge Parries", "Tap +1 whenever you resist a distraction urge to build bonus XP and discipline streak.", "Record each deflected whisper to charge Willpower XP and fortify the Veil."),
        HabitatHint("home_tree_chip", "Progression", "Skill Tree Shortcut", "Aspect Spire Shortcut", "Opens your 17-node radial constellation to spend points and view active Rite synergies.", "Enter the radial constellation to invest points and inspect Aspect links.", jumpTargetTab = HabitatTabId.TREE),
        HabitatHint("home_daily_boost", "Modifiers", "Daily Boost", "Daily Omen", "Grants +15% reward on your first completed focus session each day.", "Favorable omen boosting the first completed vigil each cycle by +15%.", "+15% Gold/Shards & XP"),
        HabitatHint("home_challenge_mode", "Modifiers", "Challenge Mode", "Binding Flaw", "Raises forfeit penalty while granting +25% bonus reward on completion.", "Voluntary flaw intensifying loss on break while granting +25% bonus yield.", "+25% payout / stricter break"),
        HabitatHint("home_quests", "Focus", "Daily Quests", "Daily Contracts", "Short daily goals (including your Flagship task) that award Gold and XP.", "Sworn daily tasks anchored by one Flagship objective."),
        HabitatHint("home_heatmap", "Consistency", "Activity Heatmap", "Vigil Archive Grid", "GitHub-style 7-row grid of daily focus minutes. Tap any square to inspect its exact stats.", "Every 1:1 square marks a day's depth. Outer frame and 5-step ramp follow your theme."),
        HabitatHint("home_streak_armor", "Consistency", "Streak Armor", "Ward Sockets", "Frozen shields that automatically protect your daily streak on a missed day.", "Charged ward slots absorbing one missed cycle without shattering your streak."),
        HabitatHint("home_bestiary", "Boss", "Bestiary Shelf", "Archive of Slain", "Browse all 30 procedural bosses, preview their skins, or inspect defeated trophies.", "Review all 30 catalogued entities, their unique themes, and sealed kills."),

        // --- Boss Screen ---
        HabitatHint("boss_hp", "Boss", "Boss HP & Phase", "Threat Vitality & Phase", "Phase shifts from Calm → Wounded → Enraged (<30% HP) → Slain as you complete focus sessions.", "Below 30% vitality the entity enrages, accelerating breathing tempo and audio cues."),
        HabitatHint("boss_dmg", "Boss", "Live DMG Projection", "Projected Strike", "Estimated damage your next completed focus session will deal including Rite & Tree bonuses.", "Combines duration, combo multiplier, unlocked Tree perks, and +25% weakness match.", "Base × Combo × Weakness(+25%)"),
        HabitatHint("boss_seals", "Boss", "Breakable Milestones", "Breakable Seals", "4 sub-challenges that crack chunks of Boss HP and award bonus Gold/XP immediately.", "Four binding seals guarding the entity. Cracking each tears away HP and grants Shards."),
        HabitatHint("boss_rite", "Triad", "Weakness Rite", "Weakness Ritual", "Matching the boss's weakness Rite grants +25% damage and triggers a creak-flinch pulse.", "Arming the resonant ritual deals +25% bonus damage and agitates the entity."),
        HabitatHint("boss_triad_strip", "Triad", "Active Triad Strip", "Triad Resonance Bar", "Summarizes your armed Rite, unlocked Tree synergies, and live pit-only Boss Audio status.", "Displays linked Ritual, Aspect synergies, and procedural audio state."),
        HabitatHint("boss_audio", "Audio", "Boss Ambient Audio", "Chamber Audio Drone", "Pure Kotlin AudioTrack ambient drone active ONLY on the Boss tab. Respects Silent/Vibrate.", "Pit-only synthesized drone & creak SFX. Gain capped safely at <= 32%."),
        HabitatHint("boss_wear_theme", "Appearance", "Wear Boss Theme", "Adopt Entity Theme", "Applies this boss's curated palette, corner style, dot shape, and artwork across the whole app.", "Wraps every screen, heatmap, and dock in this entity's distinct visual profile."),
        HabitatHint("boss_replay", "Visuals", "Replay Assemble", "Replay Summoning", "Re-runs the 1.4-second scatter-to-target stipple particle entrance animation.", "Replays the 1.4s particle convergence from scattered dust into form."),
        HabitatHint("boss_filter", "Boss", "Bestiary Filter", "Archive Filter", "Switch between All 30 entities, Weekly Bosses, Mini-Bosses, and Slain trophies.", "Filter the 30-entity codex by tier or defeated status."),
        HabitatHint("boss_scaling", "Boss", "Deterministic Scaling", "Cycle Scaling Formula", "100% offline math driven by year, week, level, 14-day average, calendar load, and difficulty.", "Local seeded scaling using recent 14-day depth, scheduled load, and difficulty."),

        // --- Skill Tree ---
        HabitatHint("tree_core", "Progression", "YOU Core", "Vessel Core", "Center anchor of the 17-node radial constellation. Branch Resonance arcs wrap around it.", "Heart of your Aspect spire. Surrounding arcs track earned resonance per branch."),
        HabitatHint("tree_reset", "Progression", "Reset Tree", "Refund Aspects", "Refunds all spent points so you can test new branch synergies freely in preview.", "Reclaims invested Aspect points for reconfiguration."),
        HabitatHint("tree_center", "Navigation", "Recenter View", "Recenter Spire", "Snaps pan and pinch-zoom back to the center YOU core.", "Restores zoom and pan offset to the central core."),
        HabitatHint("tree_node", "Progression", "Skill Node", "Aspect Node", "Tap to inspect exact perk, prerequisites, and Rite synergy. Unlock with earned points.", "Each node strengthens a branch and may enhance one of the 5 named Rites."),

        // --- Shop ---
        HabitatHint("shop_heat", "Economy", "Fatigue Heat Meter", "Temptation Heat", "Buying leisure passes rapidly increases their Gold cost temporarily to curb binges.", "Repeated indulgences raise Shard cost temporarily until heat cools down."),
        HabitatHint("shop_freeze", "Shop", "Streak Freeze", "Ward Charge", "Stores a protective charge that prevents streak loss if you miss a day.", "Adds one protective ward slot against an unintended missed day."),
        HabitatHint("shop_elixir", "Shop", "2x Elixir", "Double Yield Elixir", "Doubles Gold/XP earned during your next focus block.", "Doubles Shard and XP output for the next completed vigil."),
        HabitatHint("shop_vault", "Shop", "Vault Cap & Interest", "Archive Vault", "Stores reserve Gold with a cap boost and gentle passive interest reward.", "Expands protected reserve storage and periodic Shard yield."),
        HabitatHint("shop_cosmetics", "Shop", "Dual-Unlock Cosmetics", "Relic Cosmetics", "Unlock faces, dot shapes, and LED palettes with Gold, then equip inside Customization.", "Owned relics unlock globally and equip cleanly inside Customize."),
        HabitatHint("shop_escrow", "Stakes", "Escrow & Burned Total", "Ashen Escrow", "Tracks forfeited Gold permanently burned to keep stakes real and honest.", "Displays total forfeited Shards permanently reduced to ash."),

        // --- Plugins ---
        HabitatHint("plugin_proof", "Plugins", "Proof Gates", "Verification Seals", "Optional post-session confirmation or CameraX photo proof hash before releasing reward.", "Requires task check-off or SHA-256 photo proof hash to close a vigil."),
        HabitatHint("plugin_study", "Plugins", "Study-Deck Bounty", "Codex Bounty", "Awards bonus Gold/XP when completing daily flashcard or study review targets.", "Grants bonus yield for clearing daily spaced-repetition targets."),
        HabitatHint("plugin_movement", "Plugins", "Movement Bounty", "Vitality Bounty", "Rewards daily walk/training check-ins to balance deep screen work.", "Links physical recovery blocks directly into daily progression."),
        HabitatHint("plugin_sync", "Sync", "Ledger Sync Node", "Archive Sync Conduit", "Local-only Syncthing / LAN peer replication between phone and Honor Pad tablet.", "Offline append-only peer sync with UUID/Lamport deduplication."),

        // --- Ledger & Sync ---
        HabitatHint("ledger_event", "Ledger", "Append-Only Event", "Immutable Entry", "Every Gold, XP, Boss, Calendar, and Ritual event carries an eventId and Lamport sequence.", "Tamper-resistant chronological record with deterministic merge sequence."),
        HabitatHint("sync_mode", "Sync", "Sync Transport", "Conduit Mode", "Choose Local Only, Syncthing Folder, or LAN Peer (zero cloud servers required).", "Offline-first transport bridging phone and tablet without cloud accounts."),
        HabitatHint("sync_simulate", "Sync", "Simulate Tablet Event", "Simulate Peer Event", "PREVIEW_ONLY: Injects a mock Honor Pad 10 event to verify duplicate-proof merging.", "PREVIEW_ONLY: Demonstrates Lamport deduplication from a second device."),

        // --- Settings & Customization ---
        HabitatHint("settings_hero_customize", "Appearance", "Customize Look & Themes", "Customize Look & Themes", "Live swatch summary of your current mode, theme, and boss skin. Tap to open all 5 customization tabs.", "Instant portal into Themes, Randomizer, Particle Art, Frame Geometry, and Layout."),
        HabitatHint("settings_curbox", "Safety", "Curbox v7 Engine", "Curbox v7 Ward", "Local AIDL binder state (`ICurboxApi v7`) enforcing app blocking without cloud tracking.", "Tracks live binding to Curbox v7 enforcement service on device."),
        HabitatHint("settings_shizuku", "Safety", "Shizuku Status", "Shizuku Authority", "Privilege bridge required for seamless Curbox app blocking and profile switching.", "Monitors active Shizuku permission required for profile enforcement."),
        HabitatHint("settings_safety_exempt", "Safety", "Always-Exempt Apps", "Sacred Exemptions", "InstaPay Egypt, Banking, Phone, and Emergency apps can NEVER be blocked under any mode.", "InstaPay Egypt, Banking, Phone, and Emergency remain unconditionally exempt."),
        HabitatHint("settings_break_glass", "Safety", "Break-Glass Cooldown", "Emergency Unseal", "Audited 30-second cooldown emergency unlock that records an immutable ledger entry.", "Temporary emergency release governed by a 30s audited cooldown."),
        HabitatHint("settings_tone", "Appearance", "Theme Tone Switch", "Tone Morph", "Flips the entire app between STANDARD (modern dark utility) and ABYSSAL_ARCHIVE (obsidian horror lore).", "Transforms palette, corner geometry, motion feel, and copy deck globally."),
        HabitatHint("cust_source_mode", "Appearance", "Theme Source Mode", "Palette Source", "Manual stays fixed; Follow Boss rotates weekly with the boss; Auto-Random rolls a weekly seed.", "Controls whether your theme stays fixed, follows each weekly boss, or rolls automatically."),
        HabitatHint("cust_randomizer", "Appearance", "Seeded Randomizer", "Seed Engine", "Rolls cohesive palettes & frames with automatic WCAG >= 4.5:1 text contrast checking.", "Deterministic #XXXX seed generator guarded for AA readability across dark & light modes."),
        HabitatHint("cust_locks", "Appearance", "Randomizer Locks", "Axis Locks", "Locks any category (Tone, Palette, Frame, Dot Art, Artwork) so Randomize leaves it untouched.", "Pins chosen visual dimensions while rerolling the rest."),
        HabitatHint("cust_theme_json", "Appearance", "Theme Code JSON", "HABITAT_THEME_V1", "Single-line copy/paste code sharing colors, tone, corners, border width, dots, and artwork.", "Portable crash-safe JSON envelope sharing an exact visual preset offline."),
        HabitatHint("cust_frame", "Appearance", "Pixel Frame Geometry", "Engraved Frame", "Controls border width, corner style (Sharp/Pixel/Chamfer/Round), scope, contrast, and socket outlines.", "Propagates live to cards, hero bays, chips, sheets, and the Heatmap outer frame."),
        HabitatHint("cust_dots", "Appearance", "Art & Matrix Mode", "Stipple & Matrix", "Switches between Stipple Point Cloud, virtual LED Dot Matrix, and ASCII Glyph rendering.", "Configures rendering mode, artwork scene, dot shape, density, and breathing motion."),
        HabitatHint("cust_icon", "Appearance", "9-Variant App Icon", "Launcher Sigil", "Preview 9 Curbox-sibling icons across masks. Real Android builds switch via <activity-alias>.", "Choose from 9 architectural icons with monochrome Android 13+ support."),
        HabitatHint("cust_audio", "Audio", "Boss Audio & Gain", "Chamber Drone Gain", "Enables pit-only procedural AudioTrack drone with a safe <= 32% gain cap.", "Toggles procedural boss audio and caps output gain safely."),
        HabitatHint("cust_density", "Layout", "UI Density", "Layout Density", "Switches spacing and rhythm between Regular and Compact across screens.", "Adjusts vertical padding and card rhythm for phone or tablet."),
        HabitatHint("cust_rail_pos", "Layout", "Bar / Rail Position", "Navigation Anchor", "Moves the compact dock (Bottom/Top) or tablet NavigationRail (Left/Right).", "Anchors navigation chrome ergonomically for one-handed or tablet use."),
        HabitatHint("cust_accessibility", "Accessibility", "Reduce Motion & High Contrast", "Motion & Contrast", "Replaces spatial morphs with calm crossfades and boosts border/card contrast.", "Accessibility overrides honored by every canvas, card, and transition."),
        HabitatHint("calendar_roles", "Calendar", "Calendar Role Mapper", "Duty Role Mapper", "Tag each read-only calendar as Deep Study, Mandatory Class, Recovery, or Ignore.", "Maps local calendars into Study load scaling, class blocks, or recovery."),
        HabitatHint("calendar_rollover", "Calendar", "Day Rollover Hour", "Cycle Rollover", "Shift-aware boundary (00:00–06:00 AM) deciding when streaks and Daily Quests reset.", "Sets the late-night reset hour so after-midnight work still counts for today."),
    ).associateBy { it.id }

    fun get(id: String): HabitatHint = map[id] ?: HabitatHint(
        id = id,
        category = "Info",
        standardTitle = id.replace('_', ' ').replaceFirstChar { it.uppercase() },
        abyssalTitle = id.replace('_', ' ').replaceFirstChar { it.uppercase() },
        standardBody = "Interactive control synced with your active Habitat theme and settings.",
        abyssalBody = "Interactive instrument glyph bound to your active archive configuration.",
    )
}

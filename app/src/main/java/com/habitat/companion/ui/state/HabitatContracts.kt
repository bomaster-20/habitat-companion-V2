package com.habitat.companion.ui.state

import androidx.compose.runtime.Immutable
import com.habitat.companion.core.theme.AccentIntensity
import com.habitat.companion.core.theme.DensityPreset
import com.habitat.companion.core.theme.DotMatrixIntensity
import com.habitat.companion.core.theme.DotMatrixPalettePreset
import com.habitat.companion.core.theme.DotMatrixPattern
import com.habitat.companion.core.theme.MotionPreset
import com.habitat.companion.core.theme.ShapeProfile
import com.habitat.companion.core.theme.SurfaceStyle
import com.habitat.companion.core.theme.ThemePolarity
import com.habitat.companion.core.theme.ThemePreset
import kotlin.math.roundToInt

/**
 * Pure UI contracts decoupled from mock or real backend implementations.
 * Migrate package `com.habitat.companion.ui.state` -> `com.habitat.companion.ui.state` directly.
 */

enum class ThemeTone(val label: String, val shortLabel: String, val subtitle: String) {
    STANDARD(
        label = "Standard",
        shortLabel = "Standard",
        subtitle = "Clean #0E1014 geometric utility · snappy tactile bounce",
    ),
    ABYSSAL_ARCHIVE(
        label = "Abyssal Archive",
        shortLabel = "Abyssal",
        subtitle = "Obsidian #040507 void, sharp monoliths & crimson wax",
    ),
}

enum class HomeSpotlightMode(val label: String, val shortLabel: String, val subtitle: String) {
    FOCUS_FIRST(
        label = "Focus First",
        shortLabel = "Focus",
        subtitle = "Hero Focus stage sits first above Boss & Heatmap",
    ),
    BOSS_FIRST(
        label = "Boss First",
        shortLabel = "Boss",
        subtitle = "Weekly Encounter centerpiece sits pinned at top of Home",
    ),
    BALANCED(
        label = "Balanced Auto",
        shortLabel = "Auto",
        subtitle = "Focus first by default; promotes Enraged Boss or High Stakes",
    ),
}

enum class FrameSourceMode(val label: String, val shortLabel: String) {
    FOLLOW_THEME("Follow Theme", "Auto"),
    MANUAL("Manual Frame", "Manual"),
}

enum class ThemeSourceMode(val label: String, val shortLabel: String) {
    MANUAL("Manual", "Manual"),
    FOLLOW_WEEKLY_BOSS("Follow Boss", "Boss"),
    AUTO_RANDOM_WEEKLY("Weekly Auto", "Auto"),
}

enum class EnemyTier(val label: String) {
    WEEKLY_BOSS("Weekly"),
    EXTRA_ENEMY("Extra"),
}

enum class BestiaryFilter(val label: String) {
    ALL("All (30)"),
    WEEKLY("Weekly (20)"),
    EXTRA("Extra (10)"),
}

enum class BossAudioProfile(val label: String, val baseFreqHz: Float) {
    ABYSSAL_LEVIATHAN("Abyssal Sub", 40f),
    COLOSSUS_IRON("Colossus Iron", 48f),
    BEAST_CHITIN("Beast Chitin", 54f),
    COSMIC_MONOLITH("Cosmic Monolith", 36f),
    HORROR_WRAITH("Horror Wraith", 50f),
}

@Immutable
data class CreakPulseEvent(
    val timestampMs: Long,
    val intensity: Float,
)

enum class UiDensity(val label: String, val shortLabel: String) {
    REGULAR("Regular", "Reg"),
    COMPACT("Compact", "Compact"),
}

enum class NavBarPosition(val label: String, val shortLabel: String) {
    BOTTOM("Bottom Bar", "Bottom"),
    TOP("Top Bar", "Top"),
    LEFT_RAIL("Left Rail", "Left"),
    RIGHT_RAIL("Right Rail", "Right"),
}

enum class HabitatTabId(
    val defaultLabel: String,
    val isPinned: Boolean = false,
) {
    FOCUS("Home", isPinned = true),
    SHOP("Shop"),
    PLUGINS("Tasks"),
    BOSS("Boss"),
    TREE("Skills"),
    LEDGER("More"),
    SETTINGS("Settings", isPinned = true),
}

enum class BarStyle(val label: String, val shortLabel: String) {
    STANDARD_M3("Standard M3", "Standard"),
    COMPACT_PILL("Compact Pill", "Pill"),
    PIXEL_FRAMED("Pixel Framed", "Pixel"),
}

enum class NavPreset(
    val label: String,
    val tabs: List<HabitatTabId>,
) {
    MINIMAL(
        label = "Minimal",
        tabs = listOf(HabitatTabId.FOCUS, HabitatTabId.SHOP, HabitatTabId.SETTINGS),
    ),
    BALANCED(
        label = "Balanced",
        tabs = listOf(HabitatTabId.FOCUS, HabitatTabId.PLUGINS, HabitatTabId.SHOP, HabitatTabId.LEDGER, HabitatTabId.SETTINGS),
    ),
    FULL_RPG(
        label = "Full RPG",
        tabs = listOf(HabitatTabId.FOCUS, HabitatTabId.BOSS, HabitatTabId.TREE, HabitatTabId.SHOP, HabitatTabId.SETTINGS),
    ),
}

@Immutable
data class NavigationConfig(
    val activeTabs: List<HabitatTabId> = NavPreset.BALANCED.tabs,
    val showTabLabels: Boolean = true,
    val compactBarStyle: BarStyle = BarStyle.COMPACT_PILL,
    val navBarPosition: NavBarPosition = NavBarPosition.BOTTOM,
) {
    /** Guarantees FOCUS first, SETTINGS last, unique entries, and 2..5 tabs total. */
    fun sanitized(): NavigationConfig {
        val middle = activeTabs
            .filter { !it.isPinned }
            .distinct()
            .take(MAX_TABS - 2)
        return copy(activeTabs = listOf(HabitatTabId.FOCUS) + middle + listOf(HabitatTabId.SETTINGS))
    }

    val middleTabs: List<HabitatTabId>
        get() = sanitized().activeTabs.filter { !it.isPinned }

    fun hasTab(tabId: HabitatTabId): Boolean = tabId in sanitized().activeTabs

    companion object {
        const val MIN_TABS = 2
        const val MAX_TABS = 5
        val TOGGLEABLE_TABS = listOf(
            HabitatTabId.SHOP,
            HabitatTabId.PLUGINS,
            HabitatTabId.BOSS,
            HabitatTabId.TREE,
            HabitatTabId.LEDGER,
        )
    }
}

enum class SettingsCategory(val label: String) {
    CURBOX("Curbox & Safety"),
    APPEARANCE("Customization"),
    NAVIGATION("Navigation"),
    CALENDAR("Calendar"),
    SYNC("Sync & Backup"),
    DATA("Data & Modules"),
    TOOLS("Tools & Preview"),
}

enum class DotArtMode(val label: String, val shortLabel: String) {
    STIPPLE_POINT_CLOUD("Stipple Cloud", "Stipple"),
    DOT_MATRIX("Dot Matrix", "Matrix"),
    ASCII_GLYPH("ASCII Glyph", "ASCII"),
}

enum class BossFamily(val label: String) {
    COSMIC("Cosmic"),
    BEASTS("Beasts"),
    HUMANOIDS("Humanoids"),
    HORRORS("Horrors"),
}

enum class BossPhase(val standardLabel: String, val abyssalLabel: String) {
    DORMANT("Steady", "Dormant"),
    WOUNDED("Pressured", "Fracturing"),
    ENRAGED("Critical (<33%)", "Enraged (<33%)"),
    SLAIN("Defeated", "Slain"),
}

/**
 * 20 genuinely distinct procedural boss architectures organized into 4 thematic families.
 * Every entry maps 1-to-1 to an authentic algorithmic point-cloud builder in ui/components/bossart/.
 */
enum class BossId(
    val id: String,
    val label: String,
    val family: BossFamily,
    val tier: EnemyTier = EnemyTier.WEEKLY_BOSS,
    val audioProfile: BossAudioProfile = BossAudioProfile.COSMIC_MONOLITH,
) {
    // Family 1: Cosmic (5)
    EVENT_HORIZON("event_horizon", "Event Horizon", BossFamily.COSMIC, EnemyTier.WEEKLY_BOSS, BossAudioProfile.COSMIC_MONOLITH),
    RINGED_LEVIATHAN("ringed_leviathan", "Ringed Giant", BossFamily.COSMIC, EnemyTier.WEEKLY_BOSS, BossAudioProfile.COSMIC_MONOLITH),
    OBELISK_ECLIPSE("obelisk_eclipse", "Solar Monolith", BossFamily.COSMIC, EnemyTier.WEEKLY_BOSS, BossAudioProfile.COSMIC_MONOLITH),
    SUNKEN_CATHEDRAL("sunken_cathedral", "Sunken Cathedral", BossFamily.COSMIC, EnemyTier.WEEKLY_BOSS, BossAudioProfile.COSMIC_MONOLITH),
    VOID_EYE("void_eye", "Void Eye", BossFamily.COSMIC, EnemyTier.WEEKLY_BOSS, BossAudioProfile.COSMIC_MONOLITH),

    // Family 2: Beasts (5)
    ABYSSAL_LEVIATHAN("abyssal_leviathan", "Abyssal Leviathan", BossFamily.BEASTS, EnemyTier.WEEKLY_BOSS, BossAudioProfile.ABYSSAL_LEVIATHAN),
    GLASS_JELLYFISH("glass_jellyfish", "Glass Jellyfish", BossFamily.BEASTS, EnemyTier.WEEKLY_BOSS, BossAudioProfile.ABYSSAL_LEVIATHAN),
    KRAKEN_MAW("kraken_maw", "Kraken Maw", BossFamily.BEASTS, EnemyTier.WEEKLY_BOSS, BossAudioProfile.ABYSSAL_LEVIATHAN),
    HOUND_OF_ASH("hound_of_ash", "Hound of Ash", BossFamily.BEASTS, EnemyTier.WEEKLY_BOSS, BossAudioProfile.BEAST_CHITIN),
    BONE_STAG("bone_stag", "Bone Stag", BossFamily.BEASTS, EnemyTier.WEEKLY_BOSS, BossAudioProfile.BEAST_CHITIN),

    // Family 3: Humanoids (5)
    FALLEN_SERAPH("fallen_seraph", "Fallen Seraph", BossFamily.HUMANOIDS, EnemyTier.WEEKLY_BOSS, BossAudioProfile.HORROR_WRAITH),
    COLOSSUS_TITAN("colossus_titan", "Colossus Titan", BossFamily.HUMANOIDS, EnemyTier.WEEKLY_BOSS, BossAudioProfile.COLOSSUS_IRON),
    ORC_WARLORD("orc_warlord", "Iron Warlord", BossFamily.HUMANOIDS, EnemyTier.WEEKLY_BOSS, BossAudioProfile.COLOSSUS_IRON),
    GOBLIN_STALKER("goblin_stalker", "Clockwork Stalker", BossFamily.HUMANOIDS, EnemyTier.WEEKLY_BOSS, BossAudioProfile.BEAST_CHITIN),
    HOLLOW_KNIGHT("hollow_knight", "Hollow Knight", BossFamily.HUMANOIDS, EnemyTier.WEEKLY_BOSS, BossAudioProfile.COLOSSUS_IRON),

    // Family 4: Horrors (5)
    THREE_HEADED_HYDRA("three_headed_hydra", "Three-Headed Hydra", BossFamily.HORRORS, EnemyTier.WEEKLY_BOSS, BossAudioProfile.BEAST_CHITIN),
    WIDOW_SPIDER("widow_spider", "Widow Weaver", BossFamily.HORRORS, EnemyTier.WEEKLY_BOSS, BossAudioProfile.BEAST_CHITIN),
    PALE_MOTH("pale_moth", "Pale Moth", BossFamily.HORRORS, EnemyTier.WEEKLY_BOSS, BossAudioProfile.HORROR_WRAITH),
    IRON_GOLEM("iron_golem", "Iron Golem", BossFamily.HORRORS, EnemyTier.WEEKLY_BOSS, BossAudioProfile.COLOSSUS_IRON),
    CROWNED_IDOL("crowned_idol", "Crowned Idol", BossFamily.HORRORS, EnemyTier.WEEKLY_BOSS, BossAudioProfile.HORROR_WRAITH),

    // Extra Batch 1 (10 — OPTIONAL_FUTURE_BACKLOG Daily Encounter pool)
    LANTERN_ANGLER("lantern_angler", "Abyssal Angler", BossFamily.BEASTS, EnemyTier.EXTRA_ENEMY, BossAudioProfile.ABYSSAL_LEVIATHAN),
    DIVING_BELL_HUSK("diving_bell_husk", "Drowned Diver", BossFamily.HUMANOIDS, EnemyTier.EXTRA_ENEMY, BossAudioProfile.COLOSSUS_IRON),
    SHROUDED_REAPER("shrouded_reaper", "Ash Scythe", BossFamily.HORRORS, EnemyTier.EXTRA_ENEMY, BossAudioProfile.HORROR_WRAITH),
    CENTIPEDE_OF_ASH("centipede_of_ash", "Trench Wyrm", BossFamily.BEASTS, EnemyTier.EXTRA_ENEMY, BossAudioProfile.BEAST_CHITIN),
    ASTRAL_ORRERY("astral_orrery", "Shattered Astrolabe", BossFamily.COSMIC, EnemyTier.EXTRA_ENEMY, BossAudioProfile.COSMIC_MONOLITH),
    RIBCAGE_MAW("ribcage_maw", "Bone Vault", BossFamily.HORRORS, EnemyTier.EXTRA_ENEMY, BossAudioProfile.BEAST_CHITIN),
    TIDE_MANTIS("tide_mantis", "Reef Stalker", BossFamily.BEASTS, EnemyTier.EXTRA_ENEMY, BossAudioProfile.BEAST_CHITIN),
    CHANDELIER_SIPHON("chandelier_siphon", "Deep Siphonophore", BossFamily.BEASTS, EnemyTier.EXTRA_ENEMY, BossAudioProfile.ABYSSAL_LEVIATHAN),
    WEEPING_MASK("weeping_mask", "Silent Visage", BossFamily.HORRORS, EnemyTier.EXTRA_ENEMY, BossAudioProfile.HORROR_WRAITH),
    TWISTED_ROOTS("twisted_roots", "Hollow Willow", BossFamily.HORRORS, EnemyTier.EXTRA_ENEMY, BossAudioProfile.HORROR_WRAITH),
}

/**
 * Ambient stipple artworks selectable on the Home Hero Focus stage.
 * 3 free starters (Drowned Trench, Eclipse Aperture, Silent Horizon) + 4 dual-unlock prestige pieces.
 */
enum class FocusArtworkId(
    val id: String,
    val label: String,
    val shortLabel: String,
    val costGold: Int = 0,
    val isPrestige: Boolean = false,
) {
    FOLLOW_BOSS("follow_boss", "Mirror Weekly Boss", "Boss", 0, false),
    DROWNED_TRENCH("drowned_trench", "Drowned Trench", "Trench", 0, false),
    ECLIPSE_APERTURE("eclipse_aperture", "Eclipse Aperture", "Eclipse", 0, false),
    SILENT_HORIZON("silent_horizon", "Silent Horizon", "Horizon", 0, false),
    PALE_SPIRE("pale_spire", "Pale Spire", "Spire", 120, true),
    ABYSSAL_BEACON("abyssal_beacon", "Abyssal Beacon", "Beacon", 140, true),
    CINDER_HEARTH("cinder_hearth", "Cinder Hearth", "Hearth", 110, true),
    SUNKEN_IDOL("sunken_idol", "Sunken Idol", "Idol", 160, true),
    // Legacy aliases preserved for smooth upgrades
    STARLIGHT_SANCTUM("starlight_sanctum", "Starlight Sanctum", "Sanctum", 0, false),
    CALM_NEBULA("calm_nebula", "Calm Nebula", "Nebula", 0, false),
    ORBITAL_ASTROLABE("orbital_astrolabe", "Orbital Astrolabe", "Astrolabe", 0, false),
    SILENT_HOURGLASS("silent_hourglass", "Silent Hourglass", "Hourglass", 0, false),
}

enum class BossDifficulty(val label: String, val mult: Float, val pointDrop: Int) {
    STORY("Story", 0.78f, 1),
    STANDARD("Standard", 1.0f, 1),
    NIGHTMARE("Nightmare", 1.32f, 2),
}

@Immutable
data class PointCloudSlot(
    val assetKey: String,
    val bossId: BossId? = null,
    val focusArtworkId: FocusArtworkId? = null,
    val seed: Long = 1011L,
    val bakedAssetReady: Boolean = false,
    val proceduralReady: Boolean = true,
) {
    val label: String
        get() = bossId?.label ?: focusArtworkId?.label ?: assetKey
}

@Immutable
data class BossCatalogEntry(
    val index: Int,
    val id: String,
    val slot: PointCloudSlot,
    val archetypeTag: String,
    val standardTitle: String,
    val abyssalTitle: String,
    val standardSubtitle: String,
    val abyssalSubtitle: String,
    val archetypeHpMult: Float,
    val accentColorHex: Long,
    val tier: EnemyTier = EnemyTier.WEEKLY_BOSS,
) {
    val bossId: BossId get() = slot.bossId ?: BossId.EVENT_HORIZON
    val family: BossFamily get() = bossId.family
    val audioProfile: BossAudioProfile get() = bossId.audioProfile
}

/** Merge seam so future BossArtExtraBatch2.kt packs plug into Bestiary with 1 line. */
object EnemyRegistry {
    fun merge(vararg batches: List<BossCatalogEntry>): List<BossCatalogEntry> =
        batches.flatMap { it }
}

object BossCatalog {
    val weeklyEntries: List<BossCatalogEntry> = listOf(
        // 1..5: Cosmic
        BossCatalogEntry(
            index = 0, id = "boss_01_event_horizon",
            slot = PointCloudSlot("boss_01_event_horizon", bossId = BossId.EVENT_HORIZON, seed = 1011L, bakedAssetReady = false),
            archetypeTag = "COSMIC",
            standardTitle = "Singularity", abyssalTitle = "The Event Horizon",
            standardSubtitle = "Warped photon ring testing unbroken deep-work sprints",
            abyssalSubtitle = "A devouring black core bending wandering eyes inward",
            archetypeHpMult = 1.00f, accentColorHex = 0xFFF0B84CL,
        ),
        BossCatalogEntry(
            index = 1, id = "boss_02_ringed_leviathan",
            slot = PointCloudSlot("boss_02_ringed_leviathan", bossId = BossId.RINGED_LEVIATHAN, seed = 2022L, bakedAssetReady = false),
            archetypeTag = "COSMIC",
            standardTitle = "Ringed Giant", abyssalTitle = "Saturn's Coffin",
            standardSubtitle = "Tilted terminator world ringed by weekly endurance bands",
            abyssalSubtitle = "Dead ice rings orbiting an iron-dark slumber",
            archetypeHpMult = 1.06f, accentColorHex = 0xFFEBC378L,
        ),
        BossCatalogEntry(
            index = 2, id = "boss_03_obelisk_eclipse",
            slot = PointCloudSlot("boss_03_obelisk_eclipse", bossId = BossId.OBELISK_ECLIPSE, seed = 3033L, bakedAssetReady = false),
            archetypeTag = "COSMIC",
            standardTitle = "Solar Monolith", abyssalTitle = "The Pale Spire",
            standardSubtitle = "Fractured obsidian needle cutting a blazing eclipse corona",
            abyssalSubtitle = "Ancient spire standing silent beneath an eclipsed sun",
            archetypeHpMult = 1.14f, accentColorHex = 0xFFE2DFD7L,
        ),
        BossCatalogEntry(
            index = 3, id = "boss_04_sunken_cathedral",
            slot = PointCloudSlot("boss_04_sunken_cathedral", bossId = BossId.SUNKEN_CATHEDRAL, seed = 4044L, bakedAssetReady = false),
            archetypeTag = "COSMIC",
            standardTitle = "Tidal Citadel", abyssalTitle = "Sunken Cathedral",
            standardSubtitle = "Rose-window spires emerging through deep ocean swells",
            abyssalSubtitle = "Twin drowned belfries Toll-marked below the abyssal trench",
            archetypeHpMult = 1.12f, accentColorHex = 0xFF87CCF2L,
        ),
        BossCatalogEntry(
            index = 4, id = "boss_05_void_eye",
            slot = PointCloudSlot("boss_05_void_eye", bossId = BossId.VOID_EYE, seed = 5055L, bakedAssetReady = false),
            archetypeTag = "COSMIC",
            standardTitle = "Celestial Iris", abyssalTitle = "The Watcher's Lid",
            standardSubtitle = "Almond slit pupil burning in radial eyelash flare rays",
            abyssalSubtitle = "Unsleeping cosmic eye measuring every broken promise",
            archetypeHpMult = 1.04f, accentColorHex = 0xFFD84B4BL,
        ),

        // 6..10: Beasts
        BossCatalogEntry(
            index = 5, id = "boss_06_abyssal_leviathan",
            slot = PointCloudSlot("boss_06_abyssal_leviathan", bossId = BossId.ABYSSAL_LEVIATHAN, seed = 6066L, bakedAssetReady = false),
            archetypeTag = "BEAST",
            standardTitle = "Trench Serpent", abyssalTitle = "Abyssal Leviathan",
            standardSubtitle = "Coiled S-curve sea serpent armored in dorsal fin ridges",
            abyssalSubtitle = "Colossal jawed horror coiling out of bottomless night",
            archetypeHpMult = 1.16f, accentColorHex = 0xFF64BFEFL,
        ),
        BossCatalogEntry(
            index = 6, id = "boss_07_glass_jellyfish",
            slot = PointCloudSlot("boss_07_glass_jellyfish", bossId = BossId.GLASS_JELLYFISH, seed = 7077L, bakedAssetReady = false),
            archetypeTag = "BEAST",
            standardTitle = "Glass Jellyfish", abyssalTitle = "The Pale Medusae",
            standardSubtitle = "Bioluminescent scalloped dome trailing 13 hypnotic tentacles",
            abyssalSubtitle = "Hollow drifter humming through midnight notification feeds",
            archetypeHpMult = 0.96f, accentColorHex = 0xFF94DFC7L,
        ),
        BossCatalogEntry(
            index = 7, id = "boss_08_kraken_maw",
            slot = PointCloudSlot("boss_08_kraken_maw", bossId = BossId.KRAKEN_MAW, seed = 8088L, bakedAssetReady = false),
            archetypeTag = "BEAST",
            standardTitle = "Reef Kraken", abyssalTitle = "Maw of the Deep",
            standardSubtitle = "Six curling sucker-lined arms surrounding a toothed beak",
            abyssalSubtitle = "Six thrashing limbs dragging idle schedules under water",
            archetypeHpMult = 1.15f, accentColorHex = 0xFF53E5B0L,
        ),
        BossCatalogEntry(
            index = 8, id = "boss_09_hound_of_ash",
            slot = PointCloudSlot("boss_09_hound_of_ash", bossId = BossId.HOUND_OF_ASH, seed = 9099L, bakedAssetReady = false),
            archetypeTag = "BEAST",
            standardTitle = "Ember Hound", abyssalTitle = "Hound of Ash",
            standardSubtitle = "Low-slung prowling predator ringed in rising hearth cinders",
            abyssalSubtitle = "Lean cinder wolf stalking distracted late-night hours",
            archetypeHpMult = 1.02f, accentColorHex = 0xFFEF6B62L,
        ),
        BossCatalogEntry(
            index = 9, id = "boss_10_bone_stag",
            slot = PointCloudSlot("boss_10_bone_stag", bossId = BossId.BONE_STAG, seed = 10101L, bakedAssetReady = false),
            archetypeTag = "BEAST",
            standardTitle = "Timber Stag", abyssalTitle = "The Pale Hart",
            standardSubtitle = "Sweeping 5-tine antlers crowned above a quiet woodland skull",
            abyssalSubtitle = "Branching bone crown haunting the winter study thicket",
            archetypeHpMult = 1.05f, accentColorHex = 0xFFE2DFD7L,
        ),

        // 11..15: Humanoids
        BossCatalogEntry(
            index = 10, id = "boss_11_fallen_seraph",
            slot = PointCloudSlot("boss_11_fallen_seraph", bossId = BossId.FALLEN_SERAPH, seed = 11113L, bakedAssetReady = false),
            archetypeTag = "HUMANOID",
            standardTitle = "Winged Guardian", abyssalTitle = "The Fallen Seraph",
            standardSubtitle = "Symmetrical multi-tiered pinion plumes below a crisp halo",
            abyssalSubtitle = "Ash-feathered warden presiding over unbroken focus blocks",
            archetypeHpMult = 1.12f, accentColorHex = 0xFFD84B4BL,
        ),
        BossCatalogEntry(
            index = 11, id = "boss_12_colossus_titan",
            slot = PointCloudSlot("boss_12_colossus_titan", bossId = BossId.COLOSSUS_TITAN, seed = 12127L, bakedAssetReady = false),
            archetypeTag = "HUMANOID",
            standardTitle = "Stone Colossus", abyssalTitle = "Rift Titan",
            standardSubtitle = "Slab-shouldered granite giant pierced by glowing chest fissures",
            abyssalSubtitle = "Ancient stone hulk cracked along burning tectonic seams",
            archetypeHpMult = 1.24f, accentColorHex = 0xFFE8BE9DL,
        ),
        BossCatalogEntry(
            index = 12, id = "boss_13_orc_warlord",
            slot = PointCloudSlot("boss_13_orc_warlord", bossId = BossId.ORC_WARLORD, seed = 13139L, bakedAssetReady = false),
            archetypeTag = "HUMANOID",
            standardTitle = "Iron Warlord", abyssalTitle = "Tusked Despot",
            standardSubtitle = "Horned pauldron silhouette clutching a serrated battleaxe",
            abyssalSubtitle = "Brutal spiked champion guarding the weekly threshold",
            archetypeHpMult = 1.18f, accentColorHex = 0xFFF0C37BL,
        ),
        BossCatalogEntry(
            index = 13, id = "boss_14_goblin_stalker",
            slot = PointCloudSlot("boss_14_goblin_stalker", bossId = BossId.GOBLIN_STALKER, seed = 14143L, bakedAssetReady = false),
            archetypeTag = "HUMANOID",
            standardTitle = "Shadow Prowler", abyssalTitle = "Knife-Eared Lurker",
            standardSubtitle = "Crouched sharp-eared silhouette gripping twin curved blades",
            abyssalSubtitle = "Twitching scavenger preying on 5-minute context switches",
            archetypeHpMult = 0.94f, accentColorHex = 0xFF66DFB5L,
        ),
        BossCatalogEntry(
            index = 14, id = "boss_15_hollow_knight",
            slot = PointCloudSlot("boss_15_hollow_knight", bossId = BossId.HOLLOW_KNIGHT, seed = 15157L, bakedAssetReady = false),
            archetypeTag = "HUMANOID",
            standardTitle = "Greatsword Warden", abyssalTitle = "The Hollow Knight",
            standardSubtitle = "Crested greathelm resting on a grounded longsword hilt",
            abyssalSubtitle = "Empty suit of cathedral plate still keeping watch",
            archetypeHpMult = 1.16f, accentColorHex = 0xFF9FD0F2L,
        ),

        // 16..20: Horrors
        BossCatalogEntry(
            index = 15, id = "boss_16_three_headed_hydra",
            slot = PointCloudSlot("boss_16_three_headed_hydra", bossId = BossId.THREE_HEADED_HYDRA, seed = 16169L, bakedAssetReady = false),
            archetypeTag = "HORROR",
            standardTitle = "Three-Headed Hydra", abyssalTitle = "Choir of Fangs",
            standardSubtitle = "Three fanned serpentine necks roaring over armored scales",
            abyssalSubtitle = "Triple-crowned beast splitting each severed distraction in two",
            archetypeHpMult = 1.22f, accentColorHex = 0xFF53E5B0L,
        ),
        BossCatalogEntry(
            index = 16, id = "boss_17_widow_spider",
            slot = PointCloudSlot("boss_17_widow_spider", bossId = BossId.WIDOW_SPIDER, seed = 17173L, bakedAssetReady = false),
            archetypeTag = "HORROR",
            standardTitle = "Silk Weaver", abyssalTitle = "Crimson Widow",
            standardSubtitle = "Eight arched legs suspended across a stark radial silk web",
            abyssalSubtitle = "Hourglass-marked arachnid spinning infinite scroll traps",
            archetypeHpMult = 1.04f, accentColorHex = 0xFFD84B4BL,
        ),
        BossCatalogEntry(
            index = 17, id = "boss_18_pale_moth",
            slot = PointCloudSlot("boss_18_pale_moth", bossId = BossId.PALE_MOTH, seed = 18181L, bakedAssetReady = false),
            archetypeTag = "HORROR",
            standardTitle = "Lunar Moth", abyssalTitle = "The Pale Moth",
            standardSubtitle = "Four wide eyespot wings framed by feathered antennae plumes",
            abyssalSubtitle = "Moon-dusted phantom drawn toward unshielded desk lamps",
            archetypeHpMult = 1.00f, accentColorHex = 0xFFCBBBF2L,
        ),
        BossCatalogEntry(
            index = 18, id = "boss_19_iron_golem",
            slot = PointCloudSlot("boss_19_iron_golem", bossId = BossId.IRON_GOLEM, seed = 19193L, bakedAssetReady = false),
            archetypeTag = "HORROR",
            standardTitle = "Forge Construct", abyssalTitle = "The Iron Furnace",
            standardSubtitle = "Riveted square hull guarding an exposed ember furnace core",
            abyssalSubtitle = "Heavy foundry sentinel stoking dead willpower into slag",
            archetypeHpMult = 1.20f, accentColorHex = 0xFFFFD98AL,
        ),
        BossCatalogEntry(
            index = 19, id = "boss_20_crowned_idol",
            slot = PointCloudSlot("boss_20_crowned_idol", bossId = BossId.CROWNED_IDOL, seed = 20207L, bakedAssetReady = false),
            archetypeTag = "HORROR",
            standardTitle = "Apex Sovereign", abyssalTitle = "The Crowned Idol",
            standardSubtitle = "Three-spired floating regalia suspended over a dark mask",
            abyssalSubtitle = "Final hushed relic of the deep archive beneath silent stars",
            archetypeHpMult = 1.28f, accentColorHex = 0xFFD84B4BL,
        ),
    )

    val extraBatch1Entries: List<BossCatalogEntry> = listOf(
        BossCatalogEntry(
            index = 20, id = "extra_21_lantern_angler",
            slot = PointCloudSlot("extra_21_lantern_angler", bossId = BossId.LANTERN_ANGLER, seed = 21211L),
            archetypeTag = "BEAST",
            standardTitle = "Abyssal Angler", abyssalTitle = "Lure Maw",
            standardSubtitle = "Deep trench hunter swaying a glowing lure above toothed jaws",
            abyssalSubtitle = "A false star dangling over bottomless midnight teeth",
            archetypeHpMult = 0.96f, accentColorHex = 0xFFD2F055L, tier = EnemyTier.EXTRA_ENEMY,
        ),
        BossCatalogEntry(
            index = 21, id = "extra_22_diving_bell_husk",
            slot = PointCloudSlot("extra_22_diving_bell_husk", bossId = BossId.DIVING_BELL_HUSK, seed = 22229L),
            archetypeTag = "HUMANOID",
            standardTitle = "Drowned Diver", abyssalTitle = "Iron Bell",
            standardSubtitle = "Riveted brass helmet leaking slow rising air bubbles",
            abyssalSubtitle = "Empty pressure husk walking the flooded archive floor",
            archetypeHpMult = 1.08f, accentColorHex = 0xFFE29D62L, tier = EnemyTier.EXTRA_ENEMY,
        ),
        BossCatalogEntry(
            index = 22, id = "extra_23_shrouded_reaper",
            slot = PointCloudSlot("extra_23_shrouded_reaper", bossId = BossId.SHROUDED_REAPER, seed = 23231L),
            archetypeTag = "HORROR",
            standardTitle = "Ash Scythe", abyssalTitle = "Pale Reaper",
            standardSubtitle = "Hooded cloak silhouette braced behind a sweeping crescent blade",
            abyssalSubtitle = "Silent harvester pruning wasted afternoon hours",
            archetypeHpMult = 1.06f, accentColorHex = 0xFFD6D9E0L, tier = EnemyTier.EXTRA_ENEMY,
        ),
        BossCatalogEntry(
            index = 23, id = "extra_24_centipede_of_ash",
            slot = PointCloudSlot("extra_24_centipede_of_ash", bossId = BossId.CENTIPEDE_OF_ASH, seed = 24247L),
            archetypeTag = "BEAST",
            standardTitle = "Trench Wyrm", abyssalTitle = "Ash Centipede",
            standardSubtitle = "Segmented S-coil armor lined with fluttering razor legs",
            abyssalSubtitle = "Cinder-plated crawler threading through unguarded minutes",
            archetypeHpMult = 1.04f, accentColorHex = 0xFFF28B50L, tier = EnemyTier.EXTRA_ENEMY,
        ),
        BossCatalogEntry(
            index = 24, id = "extra_25_astral_orrery",
            slot = PointCloudSlot("extra_25_astral_orrery", bossId = BossId.ASTRAL_ORRERY, seed = 25253L),
            archetypeTag = "COSMIC",
            standardTitle = "Shattered Astrolabe", abyssalTitle = "Void Orrery",
            standardSubtitle = "Concentric brass planetary rings ticking in counter-rotation",
            abyssalSubtitle = "Broken celestial clock measuring borrowed time",
            archetypeHpMult = 1.05f, accentColorHex = 0xFFE8C66AL, tier = EnemyTier.EXTRA_ENEMY,
        ),
        BossCatalogEntry(
            index = 25, id = "extra_26_ribcage_maw",
            slot = PointCloudSlot("extra_26_ribcage_maw", bossId = BossId.RIBCAGE_MAW, seed = 26261L),
            archetypeTag = "HORROR",
            standardTitle = "Bone Vault", abyssalTitle = "Leviathan Ribs",
            standardSubtitle = "Vaulted ivory arches curving around a dim beating heart",
            abyssalSubtitle = "Hollow ribcage shrine enclosing a starving core",
            archetypeHpMult = 1.10f, accentColorHex = 0xFFEBE4D4L, tier = EnemyTier.EXTRA_ENEMY,
        ),
        BossCatalogEntry(
            index = 26, id = "extra_27_tide_mantis",
            slot = PointCloudSlot("extra_27_tide_mantis", bossId = BossId.TIDE_MANTIS, seed = 27271L),
            archetypeTag = "BEAST",
            standardTitle = "Reef Stalker", abyssalTitle = "Scythe Mantis",
            standardSubtitle = "Raised twin raptorial blades balanced over a slender thorax",
            abyssalSubtitle = "Patient ambush hunter waiting for a broken timer",
            archetypeHpMult = 0.98f, accentColorHex = 0xFF5CE0C6L, tier = EnemyTier.EXTRA_ENEMY,
        ),
        BossCatalogEntry(
            index = 27, id = "extra_28_chandelier_siphon",
            slot = PointCloudSlot("extra_28_chandelier_siphon", bossId = BossId.CHANDELIER_SIPHON, seed = 28283L),
            archetypeTag = "BEAST",
            standardTitle = "Deep Siphonophore", abyssalTitle = "Abyssal Curtain",
            standardSubtitle = "Tiered bioluminescent canopy trailing gossamer filaments",
            abyssalSubtitle = "Hanging glass curtain drifting silently across dark water",
            archetypeHpMult = 0.94f, accentColorHex = 0xFF8CAEFFL, tier = EnemyTier.EXTRA_ENEMY,
        ),
        BossCatalogEntry(
            index = 28, id = "extra_29_weeping_mask",
            slot = PointCloudSlot("extra_29_weeping_mask", bossId = BossId.WEEPING_MASK, seed = 29297L),
            archetypeTag = "HORROR",
            standardTitle = "Silent Visage", abyssalTitle = "Cracked Porcelain",
            standardSubtitle = "Split porcelain face spilling pale vertical tear trails",
            abyssalSubtitle = "A fractured mask weeping ash into the quiet study",
            archetypeHpMult = 0.99f, accentColorHex = 0xFF80CCF5L, tier = EnemyTier.EXTRA_ENEMY,
        ),
        BossCatalogEntry(
            index = 29, id = "extra_30_twisted_roots",
            slot = PointCloudSlot("extra_30_twisted_roots", bossId = BossId.TWISTED_ROOTS, seed = 30307L),
            archetypeTag = "HORROR",
            standardTitle = "Hollow Willow", abyssalTitle = "Blighted Tree",
            standardSubtitle = "Gnarled boughs and drifting spores over deep splayed roots",
            abyssalSubtitle = "Dead bark wrapped tight around forgotten resolves",
            archetypeHpMult = 1.07f, accentColorHex = 0xFF9CD478L, tier = EnemyTier.EXTRA_ENEMY,
        ),
    )

    val entries: List<BossCatalogEntry> = EnemyRegistry.merge(weeklyEntries, extraBatch1Entries)

    fun filtered(filter: BestiaryFilter): List<BossCatalogEntry> = when (filter) {
        BestiaryFilter.ALL -> entries
        BestiaryFilter.WEEKLY -> entries.filter { it.tier == EnemyTier.WEEKLY_BOSS }
        BestiaryFilter.EXTRA -> entries.filter { it.tier == EnemyTier.EXTRA_ENEMY }
    }

    fun byIndex(index: Int): BossCatalogEntry {
        if (entries.isEmpty()) error("BossCatalog cannot be empty")
        val normalized = ((index % entries.size) + entries.size) % entries.size
        return entries[normalized]
    }

    fun byId(id: String): BossCatalogEntry = entries.firstOrNull { it.id == id } ?: entries.first()
}

@Immutable
data class BossSeal(
    val id: String,
    val standardLabel: String,
    val abyssalLabel: String,
    val requirementSummary: String,
    val requiredMinutes: Int,
    val damageOnBreak: Int = 95,
    val rewardGold: Int = 25,
    val rewardXp: Int = 45,
    val broken: Boolean = false,
)

/**
 * 17-node Radial Constellation Skill Tree node:
 * Ring 0 = Center YOU ("Root Anchor")
 * Ring 1..3 = 4 orthogonal radial branches (DEPTH, VEIL, REAPER, CRAFT)
 * Ring 4 = 4 inter-branch Bridge Keystones requiring 2 parent nodes
 */
@Immutable
data class SkillTreeNode(
    val id: String,
    val branch: String, // "CORE", "DEPTH", "VEIL", "REAPER", "CRAFT"
    val ring: Int,      // 0..4
    val angleDeg: Float,
    val standardName: String,
    val abyssalName: String,
    val flavorStandard: String,
    val flavorAbyssal: String,
    val effectLabel: String,
    val costPoints: Int,
    val requiresIds: List<String> = emptyList(),
    val unlocked: Boolean = false,
)

@Immutable
data class SkillBonusSummary(
    val focusYieldMult: Float = 1.0f,
    val xpMult: Float = 1.0f,
    val bossDamageMult: Float = 1.0f,
    val sealCritBonus: Int = 0,
    val parryXpBonus: Int = 0,
    val passDiscountRate: Float = 0.0f,
    val stakeReturnBonus: Float = 0.0f,
    val debtClearMultiplier: Float = 1.0f,
    val vaultInterestBonus: Float = 0.0f,
    val freeDailyPassReroll: Boolean = false,
)

object SkillTreeCatalog {
    fun defaultRadialNodes(): List<SkillTreeNode> = listOf(
        // Ring 0 — Center Anchor
        SkillTreeNode(
            id = "r_core", branch = "CORE", ring = 0, angleDeg = 0f,
            standardName = "Root Anchor", abyssalName = "Vessel Core",
            flavorStandard = "Every sprint starts with one deliberate lock-in.",
            flavorAbyssal = "An obsidian tether anchored against the tide.",
            effectLabel = "+5% Focus Coin & XP", costPoints = 1, requiresIds = emptyList(), unlocked = true,
        ),

        // NORTH (-90 deg): DEPTH (Sprints & Yield)
        SkillTreeNode(
            id = "d_1", branch = "DEPTH", ring = 1, angleDeg = -90f,
            standardName = "Steady Cadence", abyssalName = "Cold Pulse",
            flavorStandard = "Smooth warmup across your first 25 minutes.",
            flavorAbyssal = "Quiet breath beneath black water.",
            effectLabel = "+8% Focus Yield", costPoints = 1, requiresIds = listOf("r_core"),
        ),
        SkillTreeNode(
            id = "d_2", branch = "DEPTH", ring = 2, angleDeg = -90f,
            standardName = "Deep Current", abyssalName = "Trench Descent",
            flavorStandard = "Maintains momentum across consecutive sessions.",
            flavorAbyssal = "The deeper the block, the brighter the bone sparks.",
            effectLabel = "+12% Sprint XP", costPoints = 1, requiresIds = listOf("d_1"),
        ),
        SkillTreeNode(
            id = "d_3", branch = "DEPTH", ring = 3, angleDeg = -90f,
            standardName = "Flow Sovereign", abyssalName = "Bottomless Stillness",
            flavorStandard = "Capstone focus discipline multiplier.",
            flavorAbyssal = "Nothing breaks the glass above the chamber.",
            effectLabel = "+15% Focus Yield", costPoints = 2, requiresIds = listOf("d_2"),
        ),

        // EAST (0 deg): VEIL (Urge-Parry & Recovery)
        SkillTreeNode(
            id = "v_1", branch = "VEIL", ring = 1, angleDeg = 0f,
            standardName = "Pause Reflex", abyssalName = "Iron Shroud",
            flavorStandard = "Catch distracting impulses before unlocking passes.",
            flavorAbyssal = "Turn away from the tempting whisper.",
            effectLabel = "+4 XP / Urge-Parry", costPoints = 1, requiresIds = listOf("r_core"),
        ),
        SkillTreeNode(
            id = "v_2", branch = "VEIL", ring = 2, angleDeg = 0f,
            standardName = "Clean Recovery", abyssalName = "Cinder Balm",
            flavorStandard = "Burned focus debt repairs faster on completion.",
            flavorAbyssal = "Cold ash cools back into black stone.",
            effectLabel = "2.0× Debt Paydown", costPoints = 1, requiresIds = listOf("v_1"),
        ),
        SkillTreeNode(
            id = "v_3", branch = "VEIL", ring = 3, angleDeg = 0f,
            standardName = "Unshaken Ward", abyssalName = "Blank Veil",
            flavorStandard = "Protects combo momentum through rough afternoons.",
            flavorAbyssal = "Zero static leaks through your ward.",
            effectLabel = "+10% Focus XP & +6 Parry XP", costPoints = 2, requiresIds = listOf("v_2"),
        ),

        // SOUTH (90 deg): REAPER (Boss Strike & Seals)
        SkillTreeNode(
            id = "b_1", branch = "REAPER", ring = 1, angleDeg = 90f,
            standardName = "Edge Strike", abyssalName = "Harpoon Edge",
            flavorStandard = "Sharpens every completed minute against weekly bosses.",
            flavorAbyssal = "Hone the shard against Leviathan hide.",
            effectLabel = "+15% Boss DMG", costPoints = 1, requiresIds = listOf("r_core"),
        ),
        SkillTreeNode(
            id = "b_2", branch = "REAPER", ring = 2, angleDeg = 90f,
            standardName = "Seal Breaker", abyssalName = "Oath Cleaver",
            flavorStandard = "Extra burst impact when shattering boss milestones.",
            flavorAbyssal = "Every snapped seal bleeds crimson dust.",
            effectLabel = "+45 DMG on Seal Break", costPoints = 1, requiresIds = listOf("b_1"),
        ),
        SkillTreeNode(
            id = "b_3", branch = "REAPER", ring = 3, angleDeg = 90f,
            standardName = "Slayer's Verdict", abyssalName = "Abyssal Execution",
            flavorStandard = "Massive endgame pressure on Critical bosses.",
            flavorAbyssal = "Strike straight through enraged armor.",
            effectLabel = "+25% Boss DMG", costPoints = 2, requiresIds = listOf("b_2"),
        ),

        // WEST (180 deg): CRAFT (Economy, Vault & Stakes)
        SkillTreeNode(
            id = "c_1", branch = "CRAFT", ring = 1, angleDeg = 180f,
            standardName = "Thrift Ledger", abyssalName = "Weighmaster",
            flavorStandard = "Trims discretionary pass overhead in the Shop.",
            flavorAbyssal = "Spend fewer Shards to bend the threshold.",
            effectLabel = "-10% Shop Pass Cost", costPoints = 1, requiresIds = listOf("r_core"),
        ),
        SkillTreeNode(
            id = "c_2", branch = "CRAFT", ring = 2, angleDeg = 180f,
            standardName = "Bold Escrow", abyssalName = "Ash Covenant",
            flavorStandard = "Increases return bonus when winning staked sprints.",
            flavorAbyssal = "What is risked in dark oil returns doubled in bone.",
            effectLabel = "+20% Stake Bonus", costPoints = 1, requiresIds = listOf("c_1"),
        ),
        SkillTreeNode(
            id = "c_3", branch = "CRAFT", ring = 3, angleDeg = 180f,
            standardName = "Vault Mint", abyssalName = "Red Crucible",
            flavorStandard = "Compounds focus earnings into steady Shop surplus.",
            flavorAbyssal = "Refine raw discipline inside obsidian vaults.",
            effectLabel = "+10% Focus Yield & -5% Pass Cost", costPoints = 2, requiresIds = listOf("c_2"),
        ),

        // RING 4 — Diagonal Inter-Branch Bridge Keystones (require BOTH adjacent Ring 2 nodes)
        SkillTreeNode(
            id = "k_ne", branch = "DEPTH", ring = 4, angleDeg = -45f,
            standardName = "Calm Apex", abyssalName = "Silent Sanctuary",
            flavorStandard = "Bridge between Depth and Veil: deep serenity boosts parry rewards.",
            flavorAbyssal = "Neither urge nor noise disturbs the sunken sanctuary.",
            effectLabel = "+10% Focus Yield & +5 Parry XP", costPoints = 2, requiresIds = listOf("d_2", "v_2"),
        ),
        SkillTreeNode(
            id = "k_se", branch = "REAPER", ring = 4, angleDeg = 45f,
            standardName = "Counter-Breach", abyssalName = "Crimson Parry",
            flavorStandard = "Bridge between Veil and Reaper: blocking urges fuels boss strikes.",
            flavorAbyssal = "Turn deflected impulse into lethal crimson steel.",
            effectLabel = "+20% Boss DMG & +35 Seal DMG", costPoints = 2, requiresIds = listOf("v_2", "b_2"),
        ),
        SkillTreeNode(
            id = "k_sw", branch = "REAPER", ring = 4, angleDeg = 135f,
            standardName = "War Chest", abyssalName = "Iron Tribute",
            flavorStandard = "Bridge between Reaper and Craft: boss strikes amplify stake returns.",
            flavorAbyssal = "Every blow cracks open a tribute cache.",
            effectLabel = "+25% Stake Bonus & +10% Boss DMG", costPoints = 2, requiresIds = listOf("b_2", "c_2"),
        ),
        SkillTreeNode(
            id = "k_nw", branch = "CRAFT", ring = 4, angleDeg = -135f,
            standardName = "Daily Free Grace", abyssalName = "Unbroken Seal",
            flavorStandard = "Bridge between Craft and Depth: unlocks free daily emergency grace discount.",
            flavorAbyssal = "A single crack permitted before the escalation tide rises.",
            effectLabel = "Free Escalation Shield & +10% XP", costPoints = 2, requiresIds = listOf("c_2", "d_2"),
        ),
    )

    fun computeBonuses(nodes: List<SkillTreeNode>): SkillBonusSummary {
        var focusYield = 1.0f
        var xp = 1.0f
        var bossDmg = 1.0f
        var sealCrit = 0
        var parryXp = 0
        var passDiscount = 0.0f
        var stakeBonus = 0.0f
        var debtMult = 1.0f
        var freeGrace = false

        nodes.filter { it.unlocked }.forEach { node ->
            when (node.id) {
                "r_core" -> {
                    focusYield += 0.05f
                    xp += 0.05f
                }
                "d_1" -> focusYield += 0.08f
                "d_2" -> xp += 0.12f
                "d_3" -> focusYield += 0.15f
                "v_1" -> parryXp += 4
                "v_2" -> debtMult = maxOf(debtMult, 2.0f)
                "v_3" -> {
                    xp += 0.10f
                    parryXp += 6
                }
                "b_1" -> bossDmg += 0.15f
                "b_2" -> sealCrit += 45
                "b_3" -> bossDmg += 0.25f
                "c_1" -> passDiscount += 0.10f
                "c_2" -> stakeBonus += 0.20f
                "c_3" -> {
                    focusYield += 0.10f
                    passDiscount += 0.05f
                }
                "k_ne" -> {
                    focusYield += 0.10f
                    parryXp += 5
                }
                "k_se" -> {
                    bossDmg += 0.20f
                    sealCrit += 35
                }
                "k_sw" -> {
                    stakeBonus += 0.25f
                    bossDmg += 0.10f
                }
                "k_nw" -> {
                    freeGrace = true
                    xp += 0.10f
                }
            }
        }

        return SkillBonusSummary(
            focusYieldMult = (focusYield * 100f).roundToInt() / 100f,
            xpMult = (xp * 100f).roundToInt() / 100f,
            bossDamageMult = (bossDmg * 100f).roundToInt() / 100f,
            sealCritBonus = sealCrit,
            parryXpBonus = parryXp,
            passDiscountRate = passDiscount.coerceIn(0f, 0.35f),
            stakeReturnBonus = stakeBonus,
            debtClearMultiplier = debtMult,
            vaultInterestBonus = 0.0f,
            freeDailyPassReroll = freeGrace,
        )
    }
}

enum class PillLayout(val label: String, val shortLabel: String) {
    HERO_STAGE("Hero Stage", "Stage"),
    MATRIX_LEFT("Matrix Left", "Left"),
    MATRIX_RIGHT("Matrix Right", "Right"),
    MATRIX_TOP("Matrix Top", "Top"),
    COMPACT_STRIP("Compact Strip", "Strip"),
}

enum class MatrixFace(val id: String, val label: String, val costGold: Int) {
    HOURGLASS_SAND("hourglass_sand", "Hourglass", 0),
    PIXEL_RING("pixel_ring", "Pixel Ring", 0),
    BAR_EQUALIZER("bar_equalizer", "Equalizer", 65),
    STATE_GLYPH("state_glyph", "State Glyph", 0),
    PULSE_SCOPE("pulse_scope", "Pulse Scope", 85),
}

enum class DotShape(val id: String, val label: String, val costGold: Int) {
    PIXEL_SQUARE("pixel_square", "Square", 0),
    CIRCLE("circle", "Circle", 0),
    LED_BAR("led_bar", "LED Bar", 55),
    DIAMOND("diamond", "Diamond", 70),
}

enum class DotDensity(val label: String, val cols: Int, val rows: Int) {
    CHUNKY("Chunky", 9, 7),
    BALANCED("Balanced", 13, 9),
    FINE("Fine", 17, 11),
}

enum class WatchStyle(val label: String) {
    MONO_CRISP("Mono Crisp"),
    CONDENSED("Condensed"),
}

enum class BrandIconVariant(
    val id: String,
    val label: String,
    val subtitle: String,
    val aliasClassName: String,
    val resKey: String,
    val bgColorHex: Long,
    val borderColorHex: Long,
    val fgColorHex: Long,
    val accentColorHex: Long,
) {
    H_MATRIX_NODE(
        id = "h_matrix",
        label = "H-Matrix",
        subtitle = "4x4 dot-matrix H + amber pip",
        aliasClassName = ".LauncherHMatrix",
        resKey = "h_matrix",
        bgColorHex = 0xFF111513L,
        borderColorHex = 0xFF2E3833L,
        fgColorHex = 0xFFE7ECE9L,
        accentColorHex = 0xFFF0B84CL,
    ),
    CHAMBER_SPARK(
        id = "chamber_spark",
        label = "Chamber Spark",
        subtitle = "Cut-corner frame + 3-dot cluster",
        aliasClassName = ".LauncherChamberSpark",
        resKey = "chamber_spark",
        bgColorHex = 0xFF0E1214L,
        borderColorHex = 0xFF2D3A40L,
        fgColorHex = 0xFFE6EEF0L,
        accentColorHex = 0xFF7FD1AEL,
    ),
    HOURGLASS_DOTS(
        id = "hourglass_dots",
        label = "Hourglass",
        subtitle = "Minimal dot hourglass in frame",
        aliasClassName = ".LauncherHourglassDots",
        resKey = "hourglass_dots",
        bgColorHex = 0xFF121014L,
        borderColorHex = 0xFF352E3BL,
        fgColorHex = 0xFFEDE8F0L,
        accentColorHex = 0xFFE8BD74L,
    ),
    ECLIPSE_RING(
        id = "eclipse_ring",
        label = "Eclipse",
        subtitle = "Dark sphere + photon crescent arc",
        aliasClassName = ".LauncherEclipseRing",
        resKey = "eclipse_ring",
        bgColorHex = 0xFF08090CL,
        borderColorHex = 0xFF252A33L,
        fgColorHex = 0xFFF2ECE1L,
        accentColorHex = 0xFFF2B64EL,
    ),
    VOID_EYE(
        id = "void_eye",
        label = "Void Eye",
        subtitle = "Almond outline + razor slit pupil",
        aliasClassName = ".LauncherVoidEye",
        resKey = "void_eye",
        bgColorHex = 0xFF0B0709L,
        borderColorHex = 0xFF382228L,
        fgColorHex = 0xFFEDE4E6L,
        accentColorHex = 0xFFD95353L,
    ),
    ABYSSAL_SPIRE(
        id = "abyssal_spire",
        label = "Abyssal Spire",
        subtitle = "Notched monolith + tide lines",
        aliasClassName = ".LauncherAbyssalSpire",
        resKey = "abyssal_spire",
        bgColorHex = 0xFF070C0EL,
        borderColorHex = 0xFF1E3236L,
        fgColorHex = 0xFFE2EAEBL,
        accentColorHex = 0xFF66C8B8L,
    ),
    STIPPLE_ORBIT(
        id = "stipple_orbit",
        label = "Stipple Orbit",
        subtitle = "Tilted ring + sphere + 2 stars",
        aliasClassName = ".LauncherStippleOrbit",
        resKey = "stipple_orbit",
        bgColorHex = 0xFF0A0D16L,
        borderColorHex = 0xFF242D45L,
        fgColorHex = 0xFFE7ECF7L,
        accentColorHex = 0xFF8CAEFFL,
    ),
    CROWNED_NODE(
        id = "crowned_node",
        label = "Crowned Node",
        subtitle = "5-dot crown + flat horizon bar",
        aliasClassName = ".LauncherCrownedNode",
        resKey = "crowned_node",
        bgColorHex = 0xFF110F0BL,
        borderColorHex = 0xFF3A3224L,
        fgColorHex = 0xFFF2ECE0L,
        accentColorHex = 0xFFE6BD66L,
    ),
    SERAPH_SIGIL(
        id = "seraph_sigil",
        label = "Seraph Sigil",
        subtitle = "3-bar wings + diamond core",
        aliasClassName = ".LauncherSeraphSigil",
        resKey = "seraph_sigil",
        bgColorHex = 0xFF0F1012L,
        borderColorHex = 0xFF32353CL,
        fgColorHex = 0xFFECEEF2L,
        accentColorHex = 0xFF94DFC7L,
    ),
}

enum class PreviewStateMode(val label: String, val shortLabel: String) {
    NORMAL("Normal", "Norm"),
    DAY1_EMPTY("Day-1 Empty", "Day-1"),
    CURBOX_UNBOUND("Curbox Unbound", "Unbound"),
    SHIZUKU_REVOKED("Shizuku Revoked", "Shizuku"),
    INSUFFICIENT_GOLD("No Gold", "No Gold"),
}

enum class CornerStyle(val label: String, val shortLabel: String) {
    SHARP_SQUARE("Sharp Square", "Sharp"),
    PIXEL_STEPPED("Pixel Stepped", "Pixel"),
    CHAMFERED("Chamfered", "Chamfer"),
    SOFT_ROUNDED("Soft Rounded", "Round"),
}

enum class BorderScope(val label: String, val shortLabel: String) {
    MATRIX_ONLY("Matrix Only", "Matrix"),
    PILL_AND_HERO("Pill & Hero", "Hero"),
    ALL_CARDS("All Cards", "All"),
}

enum class BorderContrast(val label: String, val shortLabel: String, val darkAlpha: Float, val lightAlpha: Float) {
    SUBTLE("Subtle", "Subtle", 0.22f, 0.18f),
    CRISP("Crisp", "Crisp", 0.44f, 0.34f),
    HIGH("High", "High", 0.78f, 0.65f),
}

enum class CustomizeTab(val label: String, val shortLabel: String) {
    BOSS_THEMES("Themes", "Themes"),
    RANDOMIZER("Random", "Random"),
    MATRIX("Art", "Art"),
    FRAME("Frame", "Frame"),
    SYSTEM("Layout", "Layout"),
}

@Immutable
data class FrameConfig(
    val borderWidthDp: Float = 1.5f,
    val cornerStyle: CornerStyle = CornerStyle.PIXEL_STEPPED,
    val borderScope: BorderScope = BorderScope.PILL_AND_HERO,
    val socketOutline: Boolean = true,
    val borderContrast: BorderContrast = BorderContrast.CRISP,
)

@Immutable
data class HeatmapDayCell(
    val id: String,
    val dateLabel: String,
    val monthLabel: String,
    val dayOfWeekIndex: Int, // 0 = Mon .. 6 = Sun
    val minutes: Int,
    val sprints: Int,
    val goldEarned: Int,
    val isToday: Boolean = false,
) {
    val intensityLevel: Int
        get() = when {
            minutes <= 0 -> 0
            minutes < 25 -> 1
            minutes < 60 -> 2
            minutes < 120 -> 3
            else -> 4
        }
}

@Immutable
data class FocusPillConfig(
    val layout: PillLayout = PillLayout.HERO_STAGE,
    val face: MatrixFace = MatrixFace.HOURGLASS_SAND,
    val dotShape: DotShape = DotShape.PIXEL_SQUARE,
    val dotDensity: DotDensity = DotDensity.BALANCED,
    val watchStyle: WatchStyle = WatchStyle.MONO_CRISP,
    val showSeconds: Boolean = true,
    val palette: DotMatrixPalettePreset = DotMatrixPalettePreset.NOTHING_MONO,
    val dotArtMode: DotArtMode = DotArtMode.STIPPLE_POINT_CLOUD,
    val focusArtworkId: FocusArtworkId = FocusArtworkId.STARLIGHT_SANCTUM,
)

@Immutable
data class AccessibilityConfig(
    val reduceMotion: Boolean = false,
    val highContrast: Boolean = false,
)

@Immutable
data class AppearanceConfig(
    val themeSourceMode: ThemeSourceMode = ThemeSourceMode.MANUAL,
    val tone: ThemeTone = ThemeTone.STANDARD,
    val polarity: ThemePolarity = ThemePolarity.LIGHT,
    val preset: ThemePreset = ThemePreset.PAPER,
    val amoledInk: Boolean = false,
    val motionPreset: MotionPreset = MotionPreset.SNAPPY,
    val shapeProfile: ShapeProfile = ShapeProfile.SOFT,
    val surfaceStyle: SurfaceStyle = SurfaceStyle.TONAL,
    val accentIntensity: AccentIntensity = AccentIntensity.SUBTLE,
    val densityPreset: DensityPreset = DensityPreset.COMFORTABLE,
    val uiDensity: UiDensity = UiDensity.REGULAR,
    val dotMatrixPattern: DotMatrixPattern = DotMatrixPattern.OFF,
    val dotMatrixIntensity: DotMatrixIntensity = DotMatrixIntensity.SUBTLE,
    val homeSpotlightMode: HomeSpotlightMode = HomeSpotlightMode.FOCUS_FIRST,
    val frameSourceMode: FrameSourceMode = FrameSourceMode.FOLLOW_THEME,
    val frameConfig: FrameConfig = FrameConfig(),
    val pillConfig: FocusPillConfig = FocusPillConfig(),
    val accessibility: AccessibilityConfig = AccessibilityConfig(),
    val breathingEnabled: Boolean = false,
    val bossAudioEnabled: Boolean = false,
    val bossAudioGain: Float = 0.22f,
    val monochromeSettingsIcons: Boolean = false,
)

@Immutable
data class ParkedThought(
    val id: String,
    val text: String,
    val timeLabel: String,
    val checked: Boolean = false,
)

enum class CurboxShizukuState(val label: String) {
    ACTIVE_IN_CURBOX("Active inside Curbox"),
    NOT_GRANTED_IN_CURBOX("Not granted in Curbox"),
    UNKNOWN_OFFLINE("Unknown while offline"),
}

@Immutable
data class CurboxPingResult(
    val timestampLabel: String,
    val succeeded: Boolean,
    val summary: String,
    val rawDetails: String,
)

@Immutable
data class CurboxStatusSnapshot(
    val connectionState: CurboxConnectionState,
    val shizukuGranted: Boolean,
    val apiVersion: Int,
    val activeProfile: CurboxProfile,
    val safetyExemptApps: List<String> = listOf("InstaPay Egypt", "Banking", "Phone", "Emergency"),
    val statusDetail: String = connectionState.label,
    val isBinding: Boolean = false,
    val errorMessage: String? = null,
    val shizukuState: CurboxShizukuState = CurboxShizukuState.UNKNOWN_OFFLINE,
    val shizukuAppInstalled: Boolean = false,
    val lastPingResult: CurboxPingResult? = null,
)

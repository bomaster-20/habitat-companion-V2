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

/** Four narrative Acts spanning the 52-week Year of Four Monuments. */
enum class BossFamily(
    val label: String,
    val actCode: String,
    val quarter: Int,
    val subtitle: String,
    val darkAccentHex: Long,
    val lightInkHex: Long,
) {
    SUNKEN_WATCH("The Sunken Watch", "Act I", 1, "Trench depth, flooded brass, silence", 0xFF6BC2F5L, 0xFF0E6495L),
    IRON_QUARRY("The Iron Quarry", "Act II", 2, "Brutalist stone, kilns, gears, weight", 0xFFE59A5CL, 0xFF8C4A1EL),
    PALE_OBSERVATORY("The Pale Observatory", "Act III", 3, "Domes, optics, eclipses, precision", 0xFFD9C382L, 0xFF7A6326L),
    BLACK_ARCHIVE("The Black Archive", "Act IV", 4, "Tall stacks, seals, silent monuments", 0xFFD47A7AL, 0xFF7C2E35L),
}

/** Eight modular procedural engraving rigs used by the Stage A silhouette pipeline. */
enum class BossArchetype(val code: String, val label: String) {
    MON("MON", "Monolith"),
    SNT("SNT", "Armored Sentinel"),
    WYM("WYM", "Abyssal Wyrm"),
    AUT("AUT", "Astral Automaton"),
    LNT("LNT", "Lantern-Bearer"),
    HRN("HRN", "Horned Colossus"),
    SRP("SRP", "Winged Seraph"),
    SOV("SOV", "Crowned Sovereign"),
}

enum class BossPhase(val standardLabel: String, val abyssalLabel: String) {
    DORMANT("Steady", "Dormant"),
    WOUNDED("Pressured", "Fracturing"),
    ENRAGED("Critical (<33%)", "Enraged (<33%)"),
    SLAIN("Defeated", "Slain"),
}

/**
 * 52 brand-new curated weekly bosses ("The Year of Four Monuments").
 * Every boss binds [aspectWeakness] strictly to a real branch ID in [SkillTreeCatalog.BRANCH_ORDER]
 * (`"DEPTH"`, `"VEIL"`, `"REAPER"`, `"CRAFT"`), and carries escalating HP, rewards, lore,
 * and a unique structural [com.habitat.companion.feature.rpg.EngravingSpec].
 */
enum class BossId(
    val weekNumber: Int,
    val id: String,
    val label: String,
    val epithet: String,
    val family: BossFamily,
    val archetype: BossArchetype,
    val aspectWeakness: String,
    val baseHp: Int,
    val rewardGold: Int,
    val rewardBumTimeMinutes: Int,
    val paletteAccentHex: Long,
    val loreLine: String,
    val audioProfile: BossAudioProfile,
    val isQuarterFinale: Boolean = false,
    val isYearFinale: Boolean = false,
) {
    // Act I — The Sunken Watch (Q1, Weeks 1–13)
    W01_TIDE_BELL(1, "w01_tide_bell", "The Drowned Bell", "First Toll of the Shallows", BossFamily.SUNKEN_WATCH, BossArchetype.LNT, "DEPTH", 450, 90, 20, 0xFF6BC2F5L, "Cracked bronze hanging on frayed anchor rope; rings once for every postponed hour.", BossAudioProfile.ABYSSAL_LEVIATHAN),
    W02_BRINE_WARD(2, "w02_brine_ward", "Salthelm", "Warden of the Floodgate", BossFamily.SUNKEN_WATCH, BossArchetype.SNT, "VEIL", 475, 95, 20, 0xFF7BC8BFL, "Encrusted iron visor bolted shut against leaking impulses.", BossAudioProfile.COLOSSUS_IRON),
    W03_KEEL_DRAGGER(3, "w03_keel_dragger", "The Keel-Dragger", "Scavenger of Split Hulls", BossFamily.SUNKEN_WATCH, BossArchetype.WYM, "REAPER", 500, 100, 20, 0xFF5CA8D8L, "Coiled timber-ribbed serpent dragging broken vows across the shoals.", BossAudioProfile.ABYSSAL_LEVIATHAN),
    W04_GLASS_NAUTILUS(4, "w04_glass_nautilus", "Pale Nautilus", "Spiral of Measured Breath", BossFamily.SUNKEN_WATCH, BossArchetype.AUT, "DEPTH", 525, 105, 20, 0xFFA2D6E6L, "Logarithmic chambers balanced inside brass meridian calipers.", BossAudioProfile.COSMIC_MONOLITH),
    W05_CHAIN_CHOIR(5, "w05_chain_choir", "The Anchor Choir", "Six Links in Frozen Current", BossFamily.SUNKEN_WATCH, BossArchetype.MON, "CRAFT", 550, 110, 20, 0xFF7DA3B8L, "Six iron links stacked upright like tuning forks in cold water.", BossAudioProfile.COLOSSUS_IRON),
    W06_LANTERN_MAW(6, "w06_lantern_maw", "Bathyscaphe IX", "The Unlit Pressure Hull", BossFamily.SUNKEN_WATCH, BossArchetype.LNT, "DEPTH", 575, 115, 25, 0xFFD9BE7AL, "Riveted diving sphere carrying a single shuttered headlamp.", BossAudioProfile.ABYSSAL_LEVIATHAN),
    W07_REED_STAG(7, "w07_reed_stag", "Marrow-Coral Stag", "Grazer of the Bleached Shelf", BossFamily.SUNKEN_WATCH, BossArchetype.HRN, "VEIL", 600, 120, 25, 0xFFCFE2E0L, "Branching calcified antlers rising above quiet silt meadows.", BossAudioProfile.BEAST_CHITIN),
    W08_SILT_SCRIBE(8, "w08_silt_scribe", "The Silt Archivist", "Ledger of Forgotten Hours", BossFamily.SUNKEN_WATCH, BossArchetype.SOV, "CRAFT", 625, 125, 25, 0xFF9AC2D4L, "Water-stained crown resting above tallies washed clear by the tide.", BossAudioProfile.HORROR_WRAITH),
    W09_RIB_ARCH(9, "w09_rib_arch", "Whalefall Gate", "Span of the Trench Floor", BossFamily.SUNKEN_WATCH, BossArchetype.MON, "REAPER", 650, 130, 25, 0xFFDDD6C6L, "Colossal curved ribcage vault framing the descent past daylight.", BossAudioProfile.COLOSSUS_IRON),
    W10_OAR_SERAPH(10, "w10_oar_seraph", "Six-Oar Seraph", "Rowing Against Still Water", BossFamily.SUNKEN_WATCH, BossArchetype.SRP, "DEPTH", 675, 135, 25, 0xFF7FD1D8L, "Six feathered oar-blades sweeping in slow, tireless cadence.", BossAudioProfile.HORROR_WRAITH),
    W11_BLACK_LAMPREY(11, "w11_black_lamprey", "The Sounding Coil", "Fathom-Cutter of the Shelf", BossFamily.SUNKEN_WATCH, BossArchetype.WYM, "VEIL", 700, 140, 25, 0xFF5A9CC4L, "Weighted plumb-coil spiraling straight down into silence.", BossAudioProfile.ABYSSAL_LEVIATHAN),
    W12_BRASS_DIVER(12, "w12_brass_diver", "Suit No. Zero", "The Diver Who Stayed Down", BossFamily.SUNKEN_WATCH, BossArchetype.SNT, "REAPER", 725, 145, 30, 0xFFD9B26FL, "Heavy twelve-bolt copper helm with a cracked salt-clouded viewport.", BossAudioProfile.COLOSSUS_IRON),
    W13_TRENCH_LEVIATHAN(13, "w13_trench_leviathan", "MARIS REX", "Q1 Finale · Sovereign of Crush Depth", BossFamily.SUNKEN_WATCH, BossArchetype.WYM, "DEPTH", 1050, 240, 45, 0xFF4FB3E8L, "Double-ringed leviathan coiled around the floor of the first quarter.", BossAudioProfile.ABYSSAL_LEVIATHAN, isQuarterFinale = true),

    // Act II — The Iron Quarry (Q2, Weeks 14–26)
    W14_PLUMB_BOB(14, "w14_plumb_bob", "The Plumb Line", "Weight That Never Sways", BossFamily.IRON_QUARRY, BossArchetype.MON, "CRAFT", 650, 130, 25, 0xFFD49E6AL, "Octagonal brass weight suspended dead-center over quarry bedrock.", BossAudioProfile.COLOSSUS_IRON),
    W15_CINDER_OX(15, "w15_cinder_ox", "Kiln-Bull", "Furnace of Heavy Mornings", BossFamily.IRON_QUARRY, BossArchetype.HRN, "REAPER", 680, 135, 25, 0xFFE87E4AL, "Angular grate-faced bull venting quiet heat from twin smokestack horns.", BossAudioProfile.BEAST_CHITIN),
    W16_SLATE_HERALD(16, "w16_slate_herald", "The Slate Herald", "Bearer of Unstruck Chisels", BossFamily.IRON_QUARRY, BossArchetype.SNT, "VEIL", 710, 140, 25, 0xFF9EA8B4L, "Shale pauldrons notched with every clean block cut from the wall.", BossAudioProfile.COLOSSUS_IRON),
    W17_COUNTERWEIGHT(17, "w17_counterweight", "Counterweight IV", "Pulley of the Long Shaft", BossFamily.IRON_QUARRY, BossArchetype.AUT, "CRAFT", 740, 145, 25, 0xFFC8A678L, "Balanced iron blocks rising only when equal labor sinks below.", BossAudioProfile.COLOSSUS_IRON),
    W18_MORTAR_WIDOW(18, "w18_mortar_widow", "The Mortar Saint", "Binder of Dry Masonry", BossFamily.IRON_QUARRY, BossArchetype.LNT, "VEIL", 770, 150, 25, 0xFFDCCBB4L, "Troweled lantern hood casting plumb lines over fresh stone courses.", BossAudioProfile.HORROR_WRAITH),
    W19_ESCAPEMENT(19, "w19_escapement", "Great Escapement", "Tooth of the Borrowed Hour", BossFamily.IRON_QUARRY, BossArchetype.AUT, "DEPTH", 800, 155, 30, 0xFFE2B466L, "Interlocked anchor wheel releasing time one measured click at a time.", BossAudioProfile.COSMIC_MONOLITH),
    W20_IRON_CRANE(20, "w20_iron_crane", "Gantry Colossus", "Sky-Beam Above the Pit", BossFamily.IRON_QUARRY, BossArchetype.HRN, "CRAFT", 830, 160, 30, 0xFFC28258L, "Riveted lattice horns towering above the limestone terrace.", BossAudioProfile.COLOSSUS_IRON),
    W21_LEAD_VEIL(21, "w21_lead_veil", "The Lead Curtain", "Keeper of the Deaf Room", BossFamily.IRON_QUARRY, BossArchetype.MON, "VEIL", 860, 165, 30, 0xFF8E9AA6L, "Heavy draped slab muting every chime from the outside yard.", BossAudioProfile.COLOSSUS_IRON),
    W22_RIVET_ANGEL(22, "w22_rivet_angel", "Riveted Seraph", "Pinion of Sheet Iron", BossFamily.IRON_QUARRY, BossArchetype.SRP, "REAPER", 890, 170, 30, 0xFFD49068L, "Overlapping steel feathers stamped with quarry inspection marks.", BossAudioProfile.HORROR_WRAITH),
    W23_BOILER_WYRM(23, "w23_boiler_wyrm", "The Flue Serpent", "Breath of Soot and Pressure", BossFamily.IRON_QUARRY, BossArchetype.WYM, "DEPTH", 920, 175, 30, 0xFFE47B48L, "Coiled stove-pipe body glowing along every riveted seam.", BossAudioProfile.BEAST_CHITIN),
    W24_ANVIL_KING(24, "w24_anvil_king", "Hammerless Regent", "Judge of Untempered Steel", BossFamily.IRON_QUARRY, BossArchetype.SOV, "CRAFT", 950, 180, 30, 0xFFCAA570L, "Crowned horn-anvil waiting silently for a clean strike.", BossAudioProfile.COLOSSUS_IRON),
    W25_BELL_FOUNDRY(25, "w25_bell_foundry", "The Cracked Mold", "Casting of the Final Strike", BossFamily.IRON_QUARRY, BossArchetype.LNT, "REAPER", 980, 185, 35, 0xFFDF8B56L, "Split clay core glowing white along a hairline seam.", BossAudioProfile.COLOSSUS_IRON),
    W26_BASALT_COLOSSUS(26, "w26_basalt_colossus", "THE FOUNDER'S PILLAR", "Q2 Finale · Atlas of the Quarry Floor", BossFamily.IRON_QUARRY, BossArchetype.HRN, "REAPER", 1350, 280, 45, 0xFFE8914EL, "Double-ringed basalt giant bearing the full weight of midyear.", BossAudioProfile.COLOSSUS_IRON, isQuarterFinale = true),

    // Act III — The Pale Observatory (Q3, Weeks 27–39)
    W27_SUNDIAL_SPEAR(27, "w27_sundial_spear", "Gnomon", "Blade of the Noon Shadow", BossFamily.PALE_OBSERVATORY, BossArchetype.MON, "DEPTH", 820, 165, 30, 0xFFDCC888L, "Needle-sharp bronze fin dividing morning from afternoon cleanly.", BossAudioProfile.COSMIC_MONOLITH),
    W28_LENS_EYE(28, "w28_lens_eye", "The Third Objective", "Aperture That Never Blinks", BossFamily.PALE_OBSERVATORY, BossArchetype.AUT, "VEIL", 855, 170, 30, 0xFFE8D8A2L, "Concentric brass iris leaves calibrated down to zero drift.", BossAudioProfile.COSMIC_MONOLITH),
    W29_CHALK_IBIS(29, "w29_chalk_ibis", "Chalk Ibis", "Measure of the Dry Wind", BossFamily.PALE_OBSERVATORY, BossArchetype.SRP, "VEIL", 890, 175, 30, 0xFFEAE5D8L, "Swept bone-white wings tracing arcs across slate dome plates.", BossAudioProfile.HORROR_WRAITH),
    W30_ASTROLABE_KNIGHT(30, "w30_astrolabe_knight", "Meridian Guard", "Oath of the Zero Line", BossFamily.PALE_OBSERVATORY, BossArchetype.SNT, "CRAFT", 925, 180, 30, 0xFFD4B974L, "Armored helm framed by degree-marked brass altitude arcs.", BossAudioProfile.COLOSSUS_IRON),
    W31_VERMILION_COMET(31, "w31_vermilion_comet", "Aphelion Hound", "Runner at the Furthest Arc", BossFamily.PALE_OBSERVATORY, BossArchetype.HRN, "REAPER", 960, 185, 30, 0xFFE27C60L, "Horned silhouette trailing a narrow comet plume across the zenith.", BossAudioProfile.BEAST_CHITIN),
    W32_PRISM_LAMP(32, "w32_prism_lamp", "Refractor", "Splitter of Single Intent", BossFamily.PALE_OBSERVATORY, BossArchetype.LNT, "DEPTH", 995, 190, 35, 0xFF9ACCF2L, "Stacked crown-glass wedges bending pale light into clean bands.", BossAudioProfile.COSMIC_MONOLITH),
    W33_ORRERY_EEL(33, "w33_orrery_eel", "The Ecliptic Coil", "Rings Turning Out of Phase", BossFamily.PALE_OBSERVATORY, BossArchetype.WYM, "CRAFT", 1030, 195, 35, 0xFFD9BE78L, "Orbiting planetary wireframes braided around a brass spine.", BossAudioProfile.COSMIC_MONOLITH),
    W34_MARBLE_BUST(34, "w34_marble_bust", "The Blind Surveyor", "Triangulator of Empty Peaks", BossFamily.PALE_OBSERVATORY, BossArchetype.SOV, "VEIL", 1065, 200, 35, 0xFFE2DDD0L, "Alabaster head ringed with theodolite vernier ticks.", BossAudioProfile.COSMIC_MONOLITH),
    W35_PLUMB_WING(35, "w35_plumb_wing", "Zenith Seraph", "Pinions Hung in Thin Air", BossFamily.PALE_OBSERVATORY, BossArchetype.SRP, "DEPTH", 1100, 205, 35, 0xFFCDE0F0L, "Symmetrical barometer wings poised at the dome's highest oculus.", BossAudioProfile.HORROR_WRAITH),
    W36_MERCURY_WELL(36, "w36_mercury_well", "Quicksilver Pool", "Mirror of the Still Ceiling", BossFamily.PALE_OBSERVATORY, BossArchetype.MON, "VEIL", 1135, 210, 35, 0xFFB8C6D4L, "Parabolic liquid basin held motionless inside a stone rim.", BossAudioProfile.COSMIC_MONOLITH),
    W37_PENDULUM_WARDEN(37, "w37_pendulum_warden", "Foucault's Knight", "Slow Turn of the Earth", BossFamily.PALE_OBSERVATORY, BossArchetype.SNT, "CRAFT", 1170, 215, 35, 0xFFD9B86AL, "Sweeping iron bob swinging faithfully over engraved compass lines.", BossAudioProfile.COLOSSUS_IRON),
    W38_TRANSIT_RING(38, "w38_transit_ring", "The Brass Meridian", "Cradle of Passing Stars", BossFamily.PALE_OBSERVATORY, BossArchetype.AUT, "REAPER", 1205, 220, 40, 0xFFE4CA78L, "Counter-balanced transit circle locked squarely on true north.", BossAudioProfile.COSMIC_MONOLITH),
    W39_ECLIPSE_CROWN(39, "w39_eclipse_crown", "SOLIS UMBRA", "Q3 Finale · Witness of the Black Ring", BossFamily.PALE_OBSERVATORY, BossArchetype.SOV, "VEIL", 1650, 320, 45, 0xFFF0CA64L, "Stark solar corona blazing behind an occluded black disc.", BossAudioProfile.COSMIC_MONOLITH, isQuarterFinale = true),

    // Act IV — The Black Archive (Q4, Weeks 40–52)
    W40_WAX_SENTINEL(40, "w40_wax_sentinel", "Red Seal Guard", "Warden of the Closed Margin", BossFamily.BLACK_ARCHIVE, BossArchetype.SNT, "REAPER", 1020, 195, 35, 0xFFD46464L, "Carved wax crest bolted across iron clasp-plates.", BossAudioProfile.COLOSSUS_IRON),
    W41_MOTH_FOLIO(41, "w41_moth_folio", "The Index Moth", "Wing of Torn Footnotes", BossFamily.BLACK_ARCHIVE, BossArchetype.SRP, "VEIL", 1060, 200, 35, 0xFFDCCDC2L, "Layered vellum wings etched with tiny line numbers and errata.", BossAudioProfile.HORROR_WRAITH),
    W42_SPINE_WORM(42, "w42_spine_worm", "Binding Wyrm", "Stitcher of Loose Leaves", BossFamily.BLACK_ARCHIVE, BossArchetype.WYM, "CRAFT", 1100, 205, 35, 0xFFC29076L, "Segmented leather spine laced tight with waxed linen cord.", BossAudioProfile.BEAST_CHITIN),
    W43_IRON_LECTERN(43, "w43_iron_lectern", "The High Lectern", "Pulpit Above the Stacks", BossFamily.BLACK_ARCHIVE, BossArchetype.MON, "DEPTH", 1140, 210, 35, 0xFF9EA2B0L, "Tall wrought-iron reading desk dominating the unlit gallery.", BossAudioProfile.COLOSSUS_IRON),
    W44_CANDELABRA_ELK(44, "w44_candelabra_elk", "Tallow Hart", "Seven Flames in Silent Aisle", BossFamily.BLACK_ARCHIVE, BossArchetype.HRN, "DEPTH", 1180, 215, 35, 0xFFE8B978L, "Seven steady taper flames perched atop broad antler branches.", BossAudioProfile.HORROR_WRAITH),
    W45_HOURGLASS_ABBOT(45, "w45_hourglass_abbot", "Abbot of Last Grains", "Keeper of the Narrow Neck", BossFamily.BLACK_ARCHIVE, BossArchetype.LNT, "VEIL", 1220, 220, 40, 0xFFD8B078L, "Hooded robe parting around a lit glass waist of falling sand.", BossAudioProfile.HORROR_WRAITH),
    W46_KEY_AUTOMATON(46, "w46_key_automaton", "The Master Tumbler", "Seven Teeth of the Vault", BossFamily.BLACK_ARCHIVE, BossArchetype.AUT, "CRAFT", 1260, 225, 40, 0xFFC8A670L, "Stacked brass ward-pins waiting for the single right profile.", BossAudioProfile.COLOSSUS_IRON),
    W47_QUILL_ARCHON(47, "w47_quill_archon", "Iron Nib", "Recorder of Broken Vows", BossFamily.BLACK_ARCHIVE, BossArchetype.SRP, "REAPER", 1300, 230, 40, 0xFFC87478L, "Split steel feather poised cleanly over an open ruling line.", BossAudioProfile.HORROR_WRAITH),
    W48_VELVET_JUDGE(48, "w48_velvet_judge", "The Unopened Folio", "Chapter Without Return", BossFamily.BLACK_ARCHIVE, BossArchetype.SOV, "DEPTH", 1340, 235, 40, 0xFFBA6874L, "Heavy clasped tome crowned with a brass corner bookmark.", BossAudioProfile.HORROR_WRAITH),
    W49_BONE_ABACUS(49, "w49_bone_abacus", "The Final Tally", "Beads Drawn to One End", BossFamily.BLACK_ARCHIVE, BossArchetype.AUT, "CRAFT", 1380, 240, 40, 0xFFE2DACCL, "Parallel rods holding every kept and spent session of the year.", BossAudioProfile.COSMIC_MONOLITH),
    W50_ASH_BELL(50, "w50_ash_bell", "Vesper Hound", "Sentinel of Midnight Doors", BossFamily.BLACK_ARCHIVE, BossArchetype.HRN, "REAPER", 1420, 245, 40, 0xFFD06A64L, "Low iron muzzle ringed in faint cinders outside the archive gate.", BossAudioProfile.BEAST_CHITIN),
    W51_GATE_TITAN(51, "w51_gate_titan", "The Twelfth Threshold", "Hinge Between Two Years", BossFamily.BLACK_ARCHIVE, BossArchetype.SNT, "VEIL", 1480, 260, 45, 0xFFB8A89CL, "Twin armored doors standing ajar between December and January.", BossAudioProfile.COLOSSUS_IRON),
    W52_YEAR_SOVEREIGN(52, "w52_year_sovereign", "CHRONARCH OF THE STILL YEAR", "Year-End Finale · Sovereign of All Fifty-Two", BossFamily.BLACK_ARCHIVE, BossArchetype.SOV, "REAPER", 2100, 420, 45, 0xFFE6C26CL, "Towering crowned monument ringed by fifty-two engraved dial ticks inside a triple archival plate.", BossAudioProfile.COSMIC_MONOLITH, isYearFinale = true),
    ;

    val tier: EnemyTier
        get() = EnemyTier.WEEKLY_BOSS
}

/**
 * Ambient stipple artworks selectable on the Home Hero Focus stage (upgraded onto the Phase 5B engraving engine).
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
    STARLIGHT_SANCTUM("starlight_sanctum", "Starlight Sanctum", "Sanctum", 0, false),
    CALM_NEBULA("calm_nebula", "Calm Nebula", "Nebula", 0, false),
    ORBITAL_ASTROLABE("orbital_astrolabe", "Orbital Astrolabe", "Astrolabe", 0, false),
    SILENT_HOURGLASS("silent_hourglass", "Silent Hourglass", "Hourglass", 0, false),
    ;

    companion object {
        /** The 11 calm archival engraving plates available independently of Boss mode. */
        val archivalPlates: List<FocusArtworkId> = entries.filter { it != FOLLOW_BOSS }
    }
}

/**
 * Selects which cached engraving artwork renders behind the Home `Bum Time` hero card
 * when `bumTimeShowArt` (`With Art`) is enabled. Completely independent of Boss mode:
 * [ARCHIVAL_FOCUS_ART] always renders in calm utility mode with zero RPG clutter.
 */
enum class HomeCardArtSource(
    val label: String,
    val description: String,
) {
    ARCHIVAL_FOCUS_ART(
        label = "Archival Focus Art",
        description = "Calm engraved plates — works anytime, even with Bosses off.",
    ),
    CURRENT_WEEK_BOSS(
        label = "Current Week Boss",
        description = "Shows this week's engraving when Challenges & Bosses are on.",
    ),
}

/** Resolved engraving target passed identically to Home and Customization Live Preview. */
@Immutable
data class ResolvedHomeCardArtwork(
    val assetKey: String,
    val displayLabel: String,
    val bossId: BossId? = null,
    val focusArtworkId: FocusArtworkId? = null,
    val fellBackFromBoss: Boolean = false,
)

/**
 * Pure single-source-of-truth resolver for the `Bum Time` hero card engraving.
 * Never gates `With Art` on Boss mode: when [source] is [HomeCardArtSource.CURRENT_WEEK_BOSS]
 * and [challengesBossesEnabled] is false, gracefully falls back to an archival Focus plate.
 */
fun resolveHomeCardArtwork(
    source: HomeCardArtSource,
    selectedFocusArtwork: FocusArtworkId,
    challengesBossesEnabled: Boolean,
    weeklyBossId: BossId?,
): ResolvedHomeCardArtwork {
    val safeFocusPlate = if (selectedFocusArtwork == FocusArtworkId.FOLLOW_BOSS) {
        FocusArtworkId.ORBITAL_ASTROLABE
    } else {
        selectedFocusArtwork
    }
    return if (source == HomeCardArtSource.CURRENT_WEEK_BOSS && challengesBossesEnabled && weeklyBossId != null) {
        ResolvedHomeCardArtwork(
            assetKey = weeklyBossId.id,
            displayLabel = weeklyBossId.label,
            bossId = weeklyBossId,
            focusArtworkId = null,
            fellBackFromBoss = false,
        )
    } else {
        ResolvedHomeCardArtwork(
            assetKey = safeFocusPlate.id,
            displayLabel = safeFocusPlate.label,
            bossId = null,
            focusArtworkId = safeFocusPlate,
            fellBackFromBoss = source == HomeCardArtSource.CURRENT_WEEK_BOSS && !challengesBossesEnabled,
        )
    }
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
    val bossId: BossId get() = slot.bossId ?: BossId.W01_TIDE_BELL
    val family: BossFamily get() = bossId.family
    val archetype: BossArchetype get() = bossId.archetype
    val weekNumber: Int get() = bossId.weekNumber
    val aspectWeakness: String get() = bossId.aspectWeakness
    val loreLine: String get() = bossId.loreLine
    val rewardGold: Int get() = bossId.rewardGold
    val rewardBumTimeMinutes: Int get() = bossId.rewardBumTimeMinutes
    val isQuarterFinale: Boolean get() = bossId.isQuarterFinale
    val isYearFinale: Boolean get() = bossId.isYearFinale
    val audioProfile: BossAudioProfile get() = bossId.audioProfile
}

/** Merge seam so future roster packs plug in cleanly. */
object EnemyRegistry {
    fun merge(vararg batches: List<BossCatalogEntry>): List<BossCatalogEntry> =
        batches.flatMap { it }
}

/**
 * Active 52-week boss rotation registry ("The Year of Four Monuments").
 * Zero retired pre-Phase-5B bosses appear in [entries].
 */
object BossCatalog {
    val weeklyEntries: List<BossCatalogEntry> = BossId.entries.mapIndexed { idx, boss ->
        BossCatalogEntry(
            index = idx,
            id = boss.id,
            slot = PointCloudSlot(
                assetKey = boss.id,
                bossId = boss,
                seed = 7_919L * (idx + 1) + boss.weekNumber * 131L,
                bakedAssetReady = false,
            ),
            archetypeTag = boss.archetype.code,
            standardTitle = boss.label,
            abyssalTitle = boss.label,
            standardSubtitle = boss.epithet,
            abyssalSubtitle = boss.epithet,
            archetypeHpMult = when {
                boss.isYearFinale -> 1.48f
                boss.isQuarterFinale -> 1.28f
                else -> 1.0f + ((boss.weekNumber - 1) % 13) * 0.015f
            },
            accentColorHex = boss.paletteAccentHex,
            tier = EnemyTier.WEEKLY_BOSS,
        )
    }

    val entries: List<BossCatalogEntry> = EnemyRegistry.merge(weeklyEntries)

    fun filtered(filter: BestiaryFilter): List<BossCatalogEntry> = when (filter) {
        BestiaryFilter.ALL -> entries
        BestiaryFilter.WEEKLY -> entries
        BestiaryFilter.EXTRA -> entries.filter { it.isQuarterFinale || it.isYearFinale }
    }

    /** Returns entries belonging to a specific quarter (`1..4`). */
    fun byQuarter(quarter: Int): List<BossCatalogEntry> =
        entries.filter { it.family.quarter == quarter }

    fun byIndex(index: Int): BossCatalogEntry {
        if (entries.isEmpty()) error("BossCatalog cannot be empty")
        val normalized = ((index % entries.size) + entries.size) % entries.size
        return entries[normalized]
    }

    fun byId(id: String): BossCatalogEntry =
        entries.firstOrNull { it.id == id } ?: entries.first()

    /** Finds a boss entry by exact ID without falling back (returns `null` for retired legacy IDs). */
    fun findById(id: String): BossCatalogEntry? =
        entries.firstOrNull { it.id == id }

    /** Computes the current 0-based ISO week index (`0..51`) in [zoneId], clamping ISO Week 53 cleanly to Week 52 (`51`). */
    fun currentIsoWeekIndex(
        zoneId: String = "Africa/Cairo",
        epochMs: Long = System.currentTimeMillis(),
    ): Int {
        val zone = runCatching { java.time.ZoneId.of(zoneId) }.getOrDefault(java.time.ZoneId.of("UTC"))
        val date = java.time.Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
        val week = date.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear())
        return (week - 1).coerceIn(0, 51)
    }

    /** Returns `true` during ISO Week 53 (e.g. `2026-12-28`–`2027-01-03`), when Week 52 holds as Year-End Overtime. */
    fun isIsoWeek53Overtime(
        zoneId: String = "Africa/Cairo",
        epochMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val zone = runCatching { java.time.ZoneId.of(zoneId) }.getOrDefault(java.time.ZoneId.of("UTC"))
        val date = java.time.Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
        return date.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear()) >= 53
    }

    /** Formats a week number (`1..52`) as a crisp archival Roman numeral (`I`..`LII`). */
    fun toRomanNumeral(number: Int): String {
        val n = number.coerceIn(1, 52)
        val pairs = listOf(50 to "L", 40 to "XL", 10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I")
        var rem = n
        val sb = StringBuilder()
        for ((v, s) in pairs) {
            while (rem >= v) {
                sb.append(s)
                rem -= v
            }
        }
        return sb.toString()
    }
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
    /** Canonical display and traversal order of Aspect Tree branches (reused by Phase 5B boss weakness linking). */
    val BRANCH_ORDER: List<String> = listOf("CORE", "DEPTH", "VEIL", "REAPER", "CRAFT")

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

    /**
     * Returns all transitive upstream prerequisite IDs for [nodeId] (excluding [nodeId] itself),
     * safe against cycles via a visited set.
     */
    fun prerequisiteChain(
        nodeId: String,
        nodes: List<SkillTreeNode> = defaultRadialNodes(),
    ): Set<String> {
        val byId = nodes.associateBy { it.id }
        val result = LinkedHashSet<String>()
        val stack = ArrayDeque<String>()
        byId[nodeId]?.requiresIds?.forEach(stack::addLast)
        while (stack.isNotEmpty()) {
            val current = stack.removeFirst()
            if (result.add(current)) {
                byId[current]?.requiresIds?.forEach { parentId ->
                    if (parentId !in result) stack.addLast(parentId)
                }
            }
        }
        return result
    }

    /**
     * Returns all transitive downstream dependent IDs unlocked after [nodeId]
     * (excluding [nodeId] itself), safe against cycles.
     */
    fun downstreamDependents(
        nodeId: String,
        nodes: List<SkillTreeNode> = defaultRadialNodes(),
    ): Set<String> {
        val children = HashMap<String, MutableList<String>>()
        nodes.forEach { node ->
            node.requiresIds.forEach { reqId ->
                children.getOrPut(reqId) { mutableListOf() }.add(node.id)
            }
        }
        val result = LinkedHashSet<String>()
        val stack = ArrayDeque<String>()
        children[nodeId]?.forEach(stack::addLast)
        while (stack.isNotEmpty()) {
            val current = stack.removeFirst()
            if (result.add(current)) {
                children[current]?.forEach { childId ->
                    if (childId !in result) stack.addLast(childId)
                }
            }
        }
        return result
    }

    /**
     * Validates DAG invariants (unique IDs, known branches, valid prerequisite IDs, acyclic graph,
     * and positive costs). Returns an empty list when the catalog is structurally sound.
     */
    fun validateDag(nodes: List<SkillTreeNode> = defaultRadialNodes()): List<String> {
        val issues = mutableListOf<String>()
        val byId = HashMap<String, SkillTreeNode>()
        nodes.forEach { node ->
            if (byId.put(node.id, node) != null) {
                issues.add("Duplicate node id: ${node.id}")
            }
            if (node.branch !in BRANCH_ORDER) {
                issues.add("Unknown branch '${node.branch}' on node ${node.id}")
            }
            if (node.costPoints <= 0) {
                issues.add("Non-positive costPoints (${node.costPoints}) on node ${node.id}")
            }
        }
        nodes.forEach { node ->
            node.requiresIds.forEach { reqId ->
                if (reqId !in byId) {
                    issues.add("Missing prerequisite '$reqId' referenced by ${node.id}")
                }
            }
        }
        // DFS 3-color cycle detection (0=unvisited, 1=visiting, 2=done)
        val color = HashMap<String, Int>()
        fun dfs(id: String): Boolean {
            when (color[id] ?: 0) {
                1 -> return true
                2 -> return false
            }
            color[id] = 1
            byId[id]?.requiresIds?.forEach { reqId ->
                if (reqId in byId && dfs(reqId)) {
                    issues.add("Cycle detected involving $id -> $reqId")
                    color[id] = 2
                    return true
                }
            }
            color[id] = 2
            return false
        }
        nodes.forEach { dfs(it.id) }
        return issues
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

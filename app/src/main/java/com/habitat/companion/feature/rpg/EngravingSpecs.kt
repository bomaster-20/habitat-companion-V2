package com.habitat.companion.feature.rpg

import androidx.compose.runtime.Immutable
import com.habitat.companion.ui.state.BossArchetype
import com.habitat.companion.ui.state.BossFamily
import com.habitat.companion.ui.state.BossId
import com.habitat.companion.ui.state.FocusArtworkId

/** Distinct structural silhouettes rendered by Stage A of [EngravingMaskEngine]. */
enum class EngravingMotif {
    BELL,
    FLOODGATE_HELM,
    KEEL_SERPENT,
    NAUTILUS,
    CHAIN_STACK,
    BATHYSCAPHE,
    CORAL_STAG,
    SILT_CROWN,
    RIB_ARCH,
    OAR_SERAPH,
    SOUNDING_COIL,
    DIVING_HELM,
    TRENCH_LEVIATHAN,
    PLUMB_BOB,
    FURNACE_BULL,
    SLATE_SHIELD,
    COUNTERWEIGHT,
    MORTAR_LANTERN,
    ESCAPEMENT_WHEEL,
    GANTRY_HORNS,
    DRAPED_SLAB,
    IRON_SERAPH,
    BOILER_WYRM,
    ANVIL_REGENT,
    CRACKED_MOLD,
    BASALT_ATLAS,
    GNOMON_BLADE,
    APERTURE_LENS,
    CHALK_IBIS,
    ASTROLABE_KNIGHT,
    COMET_HOUND,
    PRISM_LAMP,
    ORRERY_COIL,
    MARBLE_BUST,
    ZENITH_SERAPH,
    MERCURY_BASIN,
    PENDULUM_KNIGHT,
    TRANSIT_CIRCLE,
    ECLIPSE_DISC,
    WAX_SEAL_GUARD,
    INDEX_MOTH,
    BINDING_WYRM,
    HIGH_LECTERN,
    CANDELABRA_STAG,
    HOURGLASS_ABBOT,
    KEY_TUMBLER,
    QUILL_ARCHON,
    OPEN_FOLIO_KING,
    BONE_ABACUS,
    VESPER_HOUND,
    TWIN_GATE_TITAN,
    YEAR_CHRONARCH,
    // Upgraded Focus artwork motifs
    FOCUS_TRENCH,
    FOCUS_ECLIPSE,
    FOCUS_HORIZON,
    FOCUS_SPIRE,
    FOCUS_BEACON,
    FOCUS_HEARTH,
    FOCUS_IDOL,
    FOCUS_SANCTUM,
    FOCUS_NEBULA,
    FOCUS_ASTROLABE,
    FOCUS_HOURGLASS,
}

/**
 * Explicit bespoke structural blueprint for every boss and Focus artwork.
 * Zero random seed-only clones: each boss pairs its archetype rig with a named [motif],
 * distinct geometry counts, halo/tick configuration, and archival plate border tier.
 */
@Immutable
data class EngravingSpec(
    val assetKey: String,
    val archetype: BossArchetype,
    val motif: EngravingMotif,
    val quarter: Int,
    val weekNumber: Int,
    val appendageCount: Int,
    val haloRings: Int,
    val dialTicks: Int,
    val coreX: Float = 0.50f,
    val coreY: Float = 0.48f,
    val coreRadius: Float = 0.055f,
    val tiltRad: Float = 0f,
    val plateFrameTier: Int = 1, // 1 = standard, 2 = Quarter Finale, 3 = Year-End Sovereign
    val seed: Long,
    val isFocusArtwork: Boolean = false,
)

object EngravingRegistry {

    /** Returns the explicit bespoke [EngravingSpec] for each of the 52 curated bosses. */
    fun specForBoss(boss: BossId): EngravingSpec {
        val frameTier = when {
            boss.isYearFinale -> 3
            boss.isQuarterFinale -> 2
            else -> 1
        }
        val baseSeed = boss.weekNumber * 1009L + boss.id.hashCode().toLong() * 31L
        val (motif, appendages, halos, ticks, coreY, tilt) = when (boss) {
            // Act I — The Sunken Watch (Q1)
            BossId.W01_TIDE_BELL -> SpecArgs(EngravingMotif.BELL, 2, 1, 8, 0.58f, -0.05f)
            BossId.W02_BRINE_WARD -> SpecArgs(EngravingMotif.FLOODGATE_HELM, 4, 1, 6, 0.44f, 0f)
            BossId.W03_KEEL_DRAGGER -> SpecArgs(EngravingMotif.KEEL_SERPENT, 5, 0, 0, 0.46f, 0.14f)
            BossId.W04_GLASS_NAUTILUS -> SpecArgs(EngravingMotif.NAUTILUS, 7, 2, 12, 0.50f, -0.08f)
            BossId.W05_CHAIN_CHOIR -> SpecArgs(EngravingMotif.CHAIN_STACK, 6, 1, 6, 0.50f, 0f)
            BossId.W06_LANTERN_MAW -> SpecArgs(EngravingMotif.BATHYSCAPHE, 4, 1, 8, 0.46f, 0.04f)
            BossId.W07_REED_STAG -> SpecArgs(EngravingMotif.CORAL_STAG, 5, 1, 0, 0.54f, 0f)
            BossId.W08_SILT_SCRIBE -> SpecArgs(EngravingMotif.SILT_CROWN, 5, 1, 10, 0.48f, 0f)
            BossId.W09_RIB_ARCH -> SpecArgs(EngravingMotif.RIB_ARCH, 6, 1, 0, 0.56f, 0f)
            BossId.W10_OAR_SERAPH -> SpecArgs(EngravingMotif.OAR_SERAPH, 6, 2, 12, 0.45f, 0f)
            BossId.W11_BLACK_LAMPREY -> SpecArgs(EngravingMotif.SOUNDING_COIL, 4, 1, 8, 0.50f, -0.18f)
            BossId.W12_BRASS_DIVER -> SpecArgs(EngravingMotif.DIVING_HELM, 12, 1, 12, 0.46f, 0f)
            BossId.W13_TRENCH_LEVIATHAN -> SpecArgs(EngravingMotif.TRENCH_LEVIATHAN, 7, 2, 24, 0.50f, 0.08f)
            // Act II — The Iron Quarry (Q2)
            BossId.W14_PLUMB_BOB -> SpecArgs(EngravingMotif.PLUMB_BOB, 2, 1, 4, 0.58f, 0f)
            BossId.W15_CINDER_OX -> SpecArgs(EngravingMotif.FURNACE_BULL, 2, 1, 6, 0.52f, 0f)
            BossId.W16_SLATE_HERALD -> SpecArgs(EngravingMotif.SLATE_SHIELD, 4, 1, 8, 0.48f, 0f)
            BossId.W17_COUNTERWEIGHT -> SpecArgs(EngravingMotif.COUNTERWEIGHT, 4, 2, 12, 0.50f, 0.12f)
            BossId.W18_MORTAR_WIDOW -> SpecArgs(EngravingMotif.MORTAR_LANTERN, 3, 1, 6, 0.50f, 0f)
            BossId.W19_ESCAPEMENT -> SpecArgs(EngravingMotif.ESCAPEMENT_WHEEL, 12, 2, 16, 0.50f, -0.10f)
            BossId.W20_IRON_CRANE -> SpecArgs(EngravingMotif.GANTRY_HORNS, 4, 0, 8, 0.56f, 0f)
            BossId.W21_LEAD_VEIL -> SpecArgs(EngravingMotif.DRAPED_SLAB, 5, 1, 0, 0.48f, 0f)
            BossId.W22_RIVET_ANGEL -> SpecArgs(EngravingMotif.IRON_SERAPH, 6, 1, 10, 0.44f, 0f)
            BossId.W23_BOILER_WYRM -> SpecArgs(EngravingMotif.BOILER_WYRM, 6, 1, 8, 0.50f, 0.16f)
            BossId.W24_ANVIL_KING -> SpecArgs(EngravingMotif.ANVIL_REGENT, 5, 1, 8, 0.52f, 0f)
            BossId.W25_BELL_FOUNDRY -> SpecArgs(EngravingMotif.CRACKED_MOLD, 3, 1, 6, 0.50f, 0.06f)
            BossId.W26_BASALT_COLOSSUS -> SpecArgs(EngravingMotif.BASALT_ATLAS, 6, 2, 24, 0.48f, 0f)
            // Act III — The Pale Observatory (Q3)
            BossId.W27_SUNDIAL_SPEAR -> SpecArgs(EngravingMotif.GNOMON_BLADE, 2, 2, 12, 0.54f, 0.22f)
            BossId.W28_LENS_EYE -> SpecArgs(EngravingMotif.APERTURE_LENS, 8, 3, 24, 0.50f, 0f)
            BossId.W29_CHALK_IBIS -> SpecArgs(EngravingMotif.CHALK_IBIS, 4, 1, 12, 0.44f, -0.04f)
            BossId.W30_ASTROLABE_KNIGHT -> SpecArgs(EngravingMotif.ASTROLABE_KNIGHT, 4, 2, 18, 0.46f, 0f)
            BossId.W31_VERMILION_COMET -> SpecArgs(EngravingMotif.COMET_HOUND, 3, 2, 12, 0.48f, -0.20f)
            BossId.W32_PRISM_LAMP -> SpecArgs(EngravingMotif.PRISM_LAMP, 3, 2, 12, 0.50f, 0.05f)
            BossId.W33_ORRERY_EEL -> SpecArgs(EngravingMotif.ORRERY_COIL, 5, 3, 16, 0.50f, 0.28f)
            BossId.W34_MARBLE_BUST -> SpecArgs(EngravingMotif.MARBLE_BUST, 4, 2, 24, 0.46f, 0f)
            BossId.W35_PLUMB_WING -> SpecArgs(EngravingMotif.ZENITH_SERAPH, 6, 2, 16, 0.46f, 0f)
            BossId.W36_MERCURY_WELL -> SpecArgs(EngravingMotif.MERCURY_BASIN, 3, 3, 12, 0.54f, 0f)
            BossId.W37_PENDULUM_WARDEN -> SpecArgs(EngravingMotif.PENDULUM_KNIGHT, 2, 2, 18, 0.62f, 0.14f)
            BossId.W38_TRANSIT_RING -> SpecArgs(EngravingMotif.TRANSIT_CIRCLE, 4, 3, 36, 0.50f, -0.18f)
            BossId.W39_ECLIPSE_CROWN -> SpecArgs(EngravingMotif.ECLIPSE_DISC, 12, 3, 36, 0.50f, 0f)
            // Act IV — The Black Archive (Q4)
            BossId.W40_WAX_SENTINEL -> SpecArgs(EngravingMotif.WAX_SEAL_GUARD, 6, 1, 8, 0.48f, 0f)
            BossId.W41_MOTH_FOLIO -> SpecArgs(EngravingMotif.INDEX_MOTH, 4, 1, 10, 0.46f, 0f)
            BossId.W42_SPINE_WORM -> SpecArgs(EngravingMotif.BINDING_WYRM, 8, 1, 8, 0.50f, -0.14f)
            BossId.W43_IRON_LECTERN -> SpecArgs(EngravingMotif.HIGH_LECTERN, 2, 1, 6, 0.42f, 0f)
            BossId.W44_CANDELABRA_ELK -> SpecArgs(EngravingMotif.CANDELABRA_STAG, 7, 1, 7, 0.36f, 0f)
            BossId.W45_HOURGLASS_ABBOT -> SpecArgs(EngravingMotif.HOURGLASS_ABBOT, 2, 1, 12, 0.52f, 0f)
            BossId.W46_KEY_AUTOMATON -> SpecArgs(EngravingMotif.KEY_TUMBLER, 7, 2, 14, 0.50f, 0f)
            BossId.W47_QUILL_ARCHON -> SpecArgs(EngravingMotif.QUILL_ARCHON, 4, 1, 8, 0.56f, 0.24f)
            BossId.W48_VELVET_JUDGE -> SpecArgs(EngravingMotif.OPEN_FOLIO_KING, 4, 2, 12, 0.50f, 0f)
            BossId.W49_BONE_ABACUS -> SpecArgs(EngravingMotif.BONE_ABACUS, 6, 1, 10, 0.50f, 0f)
            BossId.W50_ASH_BELL -> SpecArgs(EngravingMotif.VESPER_HOUND, 3, 1, 8, 0.52f, 0f)
            BossId.W51_GATE_TITAN -> SpecArgs(EngravingMotif.TWIN_GATE_TITAN, 4, 2, 12, 0.50f, 0f)
            BossId.W52_YEAR_SOVEREIGN -> SpecArgs(EngravingMotif.YEAR_CHRONARCH, 7, 3, 52, 0.46f, 0f)
        }
        return EngravingSpec(
            assetKey = boss.id,
            archetype = boss.archetype,
            motif = motif,
            quarter = boss.family.quarter,
            weekNumber = boss.weekNumber,
            appendageCount = appendages,
            haloRings = halos,
            dialTicks = ticks,
            coreY = coreY,
            coreRadius = if (boss.isYearFinale) 0.068f else if (boss.isQuarterFinale) 0.060f else 0.048f,
            tiltRad = tilt,
            plateFrameTier = frameTier,
            seed = baseSeed,
            isFocusArtwork = false,
        )
    }

    /** Returns the upgraded engraving spec for ambient Focus stage artwork. */
    fun specForFocusArtwork(artwork: FocusArtworkId): EngravingSpec = when (artwork) {
        FocusArtworkId.DROWNED_TRENCH -> EngravingSpec(artwork.id, BossArchetype.MON, EngravingMotif.FOCUS_TRENCH, 1, 0, 4, 1, 0, 0.5f, 0.48f, 0.04f, 0f, 1, 8101L, true)
        FocusArtworkId.ECLIPSE_APERTURE -> EngravingSpec(artwork.id, BossArchetype.SOV, EngravingMotif.FOCUS_ECLIPSE, 3, 0, 8, 2, 24, 0.5f, 0.48f, 0.05f, 0f, 1, 8209L, true)
        FocusArtworkId.SILENT_HORIZON -> EngravingSpec(artwork.id, BossArchetype.MON, EngravingMotif.FOCUS_HORIZON, 1, 0, 3, 1, 0, 0.5f, 0.50f, 0.03f, 0f, 1, 8311L, true)
        FocusArtworkId.PALE_SPIRE -> EngravingSpec(artwork.id, BossArchetype.MON, EngravingMotif.FOCUS_SPIRE, 4, 0, 2, 1, 8, 0.5f, 0.34f, 0.035f, 0f, 1, 8419L, true)
        FocusArtworkId.ABYSSAL_BEACON -> EngravingSpec(artwork.id, BossArchetype.LNT, EngravingMotif.FOCUS_BEACON, 1, 0, 4, 2, 12, 0.5f, 0.36f, 0.048f, 0f, 1, 8521L, true)
        FocusArtworkId.CINDER_HEARTH -> EngravingSpec(artwork.id, BossArchetype.LNT, EngravingMotif.FOCUS_HEARTH, 2, 0, 3, 1, 6, 0.5f, 0.62f, 0.052f, 0f, 1, 8623L, true)
        FocusArtworkId.SUNKEN_IDOL -> EngravingSpec(artwork.id, BossArchetype.SOV, EngravingMotif.FOCUS_IDOL, 4, 0, 5, 2, 12, 0.5f, 0.46f, 0.045f, 0f, 1, 8731L, true)
        FocusArtworkId.STARLIGHT_SANCTUM, FocusArtworkId.FOLLOW_BOSS -> EngravingSpec(artwork.id, BossArchetype.AUT, EngravingMotif.FOCUS_SANCTUM, 3, 0, 6, 2, 16, 0.5f, 0.46f, 0.04f, 0f, 1, 8837L, true)
        FocusArtworkId.CALM_NEBULA -> EngravingSpec(artwork.id, BossArchetype.WYM, EngravingMotif.FOCUS_NEBULA, 3, 0, 3, 2, 0, 0.5f, 0.48f, 0.05f, 0.25f, 1, 8941L, true)
        FocusArtworkId.ORBITAL_ASTROLABE -> EngravingSpec(artwork.id, BossArchetype.AUT, EngravingMotif.FOCUS_ASTROLABE, 3, 0, 3, 3, 24, 0.5f, 0.46f, 0.042f, 0.30f, 1, 9049L, true)
        FocusArtworkId.SILENT_HOURGLASS -> EngravingSpec(artwork.id, BossArchetype.LNT, EngravingMotif.FOCUS_HOURGLASS, 4, 0, 2, 1, 12, 0.5f, 0.50f, 0.036f, 0f, 1, 9151L, true)
    }

    /** Convenience lookup from a generic asset key string. */
    fun specForAssetKey(assetKey: String): EngravingSpec {
        BossId.entries.firstOrNull { it.id == assetKey }?.let { return specForBoss(it) }
        FocusArtworkId.entries.firstOrNull { it.id == assetKey }?.let { return specForFocusArtwork(it) }
        return specForBoss(BossId.W01_TIDE_BELL)
    }

    /** Quarter accent helper respecting polarity-aware PAPER vs Abyssal theming. */
    fun actAccentHex(quarter: Int, isDark: Boolean): Long = when (quarter) {
        1 -> if (isDark) BossFamily.SUNKEN_WATCH.darkAccentHex else BossFamily.SUNKEN_WATCH.lightInkHex
        2 -> if (isDark) BossFamily.IRON_QUARRY.darkAccentHex else BossFamily.IRON_QUARRY.lightInkHex
        3 -> if (isDark) BossFamily.PALE_OBSERVATORY.darkAccentHex else BossFamily.PALE_OBSERVATORY.lightInkHex
        else -> if (isDark) BossFamily.BLACK_ARCHIVE.darkAccentHex else BossFamily.BLACK_ARCHIVE.lightInkHex
    }

    private data class SpecArgs(
        val motif: EngravingMotif,
        val appendages: Int,
        val halos: Int,
        val ticks: Int,
        val coreY: Float,
        val tilt: Float,
    )
}

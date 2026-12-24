package com.habitat.companion.feature.rpg

import androidx.compose.runtime.Immutable

/**
 * Read-only historical fallback record for a pre-Phase-5B retired boss ID.
 * Keeps older SQLite defeats, stats, and incoming sync envelopes safe without
 * showing retired bosses in the active 52-week rotation or Codex.
 */
@Immutable
data class ArchivedLegacyBoss(
    val legacyId: String,
    val displayTitle: String,
    val archivedFamilyLabel: String,
    val countsTowardTrenchUnlock: Boolean = false,
)

/**
 * Tiny read-only archive mapping pre-Phase-5B retired boss identifiers to safe historical labels.
 * Zero retired bosses ever appear in [com.habitat.companion.ui.state.BossCatalog.entries].
 */
object LegacyBossArchive {
    private val archivedById: Map<String, ArchivedLegacyBoss> = mapOf(
        "boss_01_event_horizon" to ArchivedLegacyBoss("boss_01_event_horizon", "Event Horizon (Legacy)", "Archived S1", true),
        "event_horizon" to ArchivedLegacyBoss("event_horizon", "Event Horizon (Legacy)", "Archived S1", true),
        "boss_02_ringed_leviathan" to ArchivedLegacyBoss("boss_02_ringed_leviathan", "Ringed Giant (Legacy)", "Archived S1", true),
        "ringed_leviathan" to ArchivedLegacyBoss("ringed_leviathan", "Ringed Giant (Legacy)", "Archived S1", true),
        "boss_03_obelisk_eclipse" to ArchivedLegacyBoss("boss_03_obelisk_eclipse", "Solar Monolith (Legacy)", "Archived S1", true),
        "obelisk_eclipse" to ArchivedLegacyBoss("obelisk_eclipse", "Solar Monolith (Legacy)", "Archived S1", true),
        "boss_04_sunken_cathedral" to ArchivedLegacyBoss("boss_04_sunken_cathedral", "Sunken Cathedral (Legacy)", "Archived S1", true),
        "sunken_cathedral" to ArchivedLegacyBoss("sunken_cathedral", "Sunken Cathedral (Legacy)", "Archived S1", true),
        "boss_05_void_eye" to ArchivedLegacyBoss("boss_05_void_eye", "Void Eye (Legacy)", "Archived S1", true),
        "void_eye" to ArchivedLegacyBoss("void_eye", "Void Eye (Legacy)", "Archived S1", true),
        "boss_06_abyssal_leviathan" to ArchivedLegacyBoss("boss_06_abyssal_leviathan", "Abyssal Leviathan (Legacy)", "Archived S1", true),
        "abyssal_leviathan" to ArchivedLegacyBoss("abyssal_leviathan", "Abyssal Leviathan (Legacy)", "Archived S1", true),
        "boss_07_glass_jellyfish" to ArchivedLegacyBoss("boss_07_glass_jellyfish", "Glass Jellyfish (Legacy)", "Archived S1"),
        "glass_jellyfish" to ArchivedLegacyBoss("glass_jellyfish", "Glass Jellyfish (Legacy)", "Archived S1"),
        "boss_08_kraken_maw" to ArchivedLegacyBoss("boss_08_kraken_maw", "Kraken Maw (Legacy)", "Archived S1"),
        "kraken_maw" to ArchivedLegacyBoss("kraken_maw", "Kraken Maw (Legacy)", "Archived S1"),
        "boss_09_hound_of_ash" to ArchivedLegacyBoss("boss_09_hound_of_ash", "Hound of Ash (Legacy)", "Archived S1"),
        "hound_of_ash" to ArchivedLegacyBoss("hound_of_ash", "Hound of Ash (Legacy)", "Archived S1"),
        "boss_10_bone_stag" to ArchivedLegacyBoss("boss_10_bone_stag", "Bone Stag (Legacy)", "Archived S1"),
        "bone_stag" to ArchivedLegacyBoss("bone_stag", "Bone Stag (Legacy)", "Archived S1"),
        "boss_11_fallen_seraph" to ArchivedLegacyBoss("boss_11_fallen_seraph", "Fallen Seraph (Legacy)", "Archived S1"),
        "fallen_seraph" to ArchivedLegacyBoss("fallen_seraph", "Fallen Seraph (Legacy)", "Archived S1"),
        "boss_12_colossus_titan" to ArchivedLegacyBoss("boss_12_colossus_titan", "Colossus Titan (Legacy)", "Archived S1"),
        "colossus_titan" to ArchivedLegacyBoss("colossus_titan", "Colossus Titan (Legacy)", "Archived S1"),
        "boss_13_orc_warlord" to ArchivedLegacyBoss("boss_13_orc_warlord", "Iron Warlord (Legacy)", "Archived S1"),
        "orc_warlord" to ArchivedLegacyBoss("orc_warlord", "Iron Warlord (Legacy)", "Archived S1"),
        "boss_14_goblin_stalker" to ArchivedLegacyBoss("boss_14_goblin_stalker", "Clockwork Stalker (Legacy)", "Archived S1"),
        "goblin_stalker" to ArchivedLegacyBoss("goblin_stalker", "Clockwork Stalker (Legacy)", "Archived S1"),
        "boss_15_hollow_knight" to ArchivedLegacyBoss("boss_15_hollow_knight", "Hollow Knight (Legacy)", "Archived S1"),
        "hollow_knight" to ArchivedLegacyBoss("hollow_knight", "Hollow Knight (Legacy)", "Archived S1"),
        "boss_16_three_headed_hydra" to ArchivedLegacyBoss("boss_16_three_headed_hydra", "Three-Headed Hydra (Legacy)", "Archived S1"),
        "three_headed_hydra" to ArchivedLegacyBoss("three_headed_hydra", "Three-Headed Hydra (Legacy)", "Archived S1"),
        "boss_17_widow_spider" to ArchivedLegacyBoss("boss_17_widow_spider", "Widow Weaver (Legacy)", "Archived S1"),
        "widow_spider" to ArchivedLegacyBoss("widow_spider", "Widow Weaver (Legacy)", "Archived S1"),
        "boss_18_pale_moth" to ArchivedLegacyBoss("boss_18_pale_moth", "Pale Moth (Legacy)", "Archived S1"),
        "pale_moth" to ArchivedLegacyBoss("pale_moth", "Pale Moth (Legacy)", "Archived S1"),
        "boss_19_iron_golem" to ArchivedLegacyBoss("boss_19_iron_golem", "Iron Golem (Legacy)", "Archived S1"),
        "iron_golem" to ArchivedLegacyBoss("iron_golem", "Iron Golem (Legacy)", "Archived S1"),
        "boss_20_crowned_idol" to ArchivedLegacyBoss("boss_20_crowned_idol", "Crowned Idol (Legacy)", "Archived S1"),
        "crowned_idol" to ArchivedLegacyBoss("crowned_idol", "Crowned Idol (Legacy)", "Archived S1"),
        "extra_21_lantern_angler" to ArchivedLegacyBoss("extra_21_lantern_angler", "Abyssal Angler (Legacy)", "Archived S1"),
        "lantern_angler" to ArchivedLegacyBoss("lantern_angler", "Abyssal Angler (Legacy)", "Archived S1"),
        "extra_22_diving_bell_husk" to ArchivedLegacyBoss("extra_22_diving_bell_husk", "Drowned Diver (Legacy)", "Archived S1"),
        "diving_bell_husk" to ArchivedLegacyBoss("diving_bell_husk", "Drowned Diver (Legacy)", "Archived S1"),
        "extra_23_shrouded_reaper" to ArchivedLegacyBoss("extra_23_shrouded_reaper", "Ash Scythe (Legacy)", "Archived S1"),
        "shrouded_reaper" to ArchivedLegacyBoss("shrouded_reaper", "Ash Scythe (Legacy)", "Archived S1"),
        "extra_24_centipede_of_ash" to ArchivedLegacyBoss("extra_24_centipede_of_ash", "Trench Wyrm (Legacy)", "Archived S1"),
        "centipede_of_ash" to ArchivedLegacyBoss("centipede_of_ash", "Trench Wyrm (Legacy)", "Archived S1"),
        "extra_25_astral_orrery" to ArchivedLegacyBoss("extra_25_astral_orrery", "Shattered Astrolabe (Legacy)", "Archived S1", true),
        "astral_orrery" to ArchivedLegacyBoss("astral_orrery", "Shattered Astrolabe (Legacy)", "Archived S1", true),
        "extra_26_ribcage_maw" to ArchivedLegacyBoss("extra_26_ribcage_maw", "Bone Vault (Legacy)", "Archived S1"),
        "ribcage_maw" to ArchivedLegacyBoss("ribcage_maw", "Bone Vault (Legacy)", "Archived S1"),
        "extra_27_tide_mantis" to ArchivedLegacyBoss("extra_27_tide_mantis", "Reef Stalker (Legacy)", "Archived S1"),
        "tide_mantis" to ArchivedLegacyBoss("tide_mantis", "Reef Stalker (Legacy)", "Archived S1"),
        "extra_28_chandelier_siphon" to ArchivedLegacyBoss("extra_28_chandelier_siphon", "Deep Siphonophore (Legacy)", "Archived S1"),
        "chandelier_siphon" to ArchivedLegacyBoss("chandelier_siphon", "Deep Siphonophore (Legacy)", "Archived S1"),
        "extra_29_weeping_mask" to ArchivedLegacyBoss("extra_29_weeping_mask", "Silent Visage (Legacy)", "Archived S1"),
        "weeping_mask" to ArchivedLegacyBoss("weeping_mask", "Silent Visage (Legacy)", "Archived S1"),
        "extra_30_twisted_roots" to ArchivedLegacyBoss("extra_30_twisted_roots", "Hollow Willow (Legacy)", "Archived S1"),
        "twisted_roots" to ArchivedLegacyBoss("twisted_roots", "Hollow Willow (Legacy)", "Archived S1"),
    )

    /** Total distinct retired pre-Phase-5B boss concepts preserved for read-only historical lookup. */
    const val RETIRED_BOSS_COUNT: Int = 30

    /** Returns the archived legacy metadata for [id], or `null` if [id] is not a retired pre-Phase-5B ID. */
    fun lookup(id: String): ArchivedLegacyBoss? = archivedById[id]

    /** Returns `true` if [id] belongs to the retired pre-Phase-5B roster. */
    fun isLegacyId(id: String): Boolean = id in archivedById

    /** Resolves any stored historical defeat ID safely, falling back gracefully to an unknown archived label. */
    fun resolveDisplayTitle(id: String): String =
        archivedById[id]?.displayTitle ?: "Archived Record ($id)"

    /** Returns all unique legacy defeat records from a mixed set of stored defeat IDs. */
    fun filterLegacyDefeats(defeatedIds: Set<String>): List<ArchivedLegacyBoss> =
        defeatedIds.mapNotNull { archivedById[it] }.distinctBy { it.displayTitle }
}

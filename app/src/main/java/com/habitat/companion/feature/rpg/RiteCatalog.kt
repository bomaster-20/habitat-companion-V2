package com.habitat.companion.feature.rpg

import androidx.compose.runtime.Immutable
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.BossId
import com.habitat.companion.ui.state.ThemeTone

/**
 * 5 Named Rites bridging the Triad: BOSS <-> ASPECT TREE <-> RITES.
 * Arming a Rite configures focus rules, agitates the active boss,
 * grants +25% bonus DMG when matching the boss's weaknessRiteId, and feeds Branch Resonance XP.
 */
enum class RiteId(
    val id: String,
    val standardName: String,
    val abyssalName: String,
    val branchKey: String,
    val loadoutId: String,
    val durationMinutes: Int,
    val autoFlaw: Boolean,
    val autoStake: Int,
    val requiresStrict: Boolean,
    val unlockSummary: String,
    val sealBonusLabel: String,
    val flavorStandard: String,
    val flavorAbyssal: String,
) {
    RITE_IGNITION(
        id = "rite_ignition",
        standardName = "Quick Ignition",
        abyssalName = "Rite of Ignition",
        branchKey = "CRAFT",
        loadoutId = "warm_up",
        durationMinutes = 15,
        autoFlaw = false,
        autoStake = 0,
        requiresStrict = false,
        unlockSummary = "Starter",
        sealBonusLabel = "Warm-Up Chain · trims Shop heat",
        flavorStandard = "Low-friction 15m ignition block to break inertia.",
        flavorAbyssal = "Strike the flint before the cold takes hold.",
    ),
    RITE_STILL_VIGIL(
        id = "rite_still_vigil",
        standardName = "Deep Vigil",
        abyssalName = "Rite of Still Vigil",
        branchKey = "DEPTH",
        loadoutId = "deep_block",
        durationMinutes = 50,
        autoFlaw = false,
        autoStake = 0,
        requiresStrict = false,
        unlockSummary = "Starter",
        sealBonusLabel = "Desk Clock Ready · +15% Focus Yield",
        flavorStandard = "Unbroken 50/10 Study block built for Desk Clock mode.",
        flavorAbyssal = "Sit motionless inside the quiet chamber until dawn.",
    ),
    RITE_THE_WARD(
        id = "rite_the_ward",
        standardName = "Discipline Ward",
        abyssalName = "Rite of the Ward",
        branchKey = "VEIL",
        loadoutId = "mcq_sprint",
        durationMinutes = 25,
        autoFlaw = false,
        autoStake = 0,
        requiresStrict = true,
        unlockSummary = "Starter",
        sealBonusLabel = "Strict 25/5 · Parry charge boost",
        flavorStandard = "25/5 MCQ Sprint under Strict lock to sharpen urge control.",
        flavorAbyssal = "Raise the pale veil and parry every wandering whisper.",
    ),
    RITE_BLOOD_OATH(
        id = "rite_blood_oath",
        standardName = "High-Stakes Oath",
        abyssalName = "Rite of Blood Oath",
        branchKey = "REAPER",
        loadoutId = "exam_lock",
        durationMinutes = 50,
        autoFlaw = true,
        autoStake = 75,
        requiresStrict = true,
        unlockSummary = "Slay 1 Boss or reach Lv.4",
        sealBonusLabel = "Auto-Stake 75 · Heavy Boss Stagger",
        flavorStandard = "50m Strict with Challenge Mode ON and 75g escrowed.",
        flavorAbyssal = "Sign the crimson ledger with 75 Shards in escrow.",
    ),
    RITE_OF_THE_TRENCH(
        id = "rite_of_the_trench",
        standardName = "Abyssal Marathon",
        abyssalName = "Rite of the Trench",
        branchKey = "DEPTH",
        loadoutId = "exam_lock",
        durationMinutes = 90,
        autoFlaw = true,
        autoStake = 50,
        requiresStrict = true,
        unlockSummary = "Slay any Act I or Finale Boss",
        sealBonusLabel = "90m Strict · Massive Seal Crack Bonus",
        flavorStandard = "Unbroken 90m strict exam marathon with huge milestone bonus.",
        flavorAbyssal = "Descend ninety minutes beneath the trench with zero tether.",
    ),
}

@Immutable
data class RiteDefinition(
    val id: RiteId,
    val isUnlocked: Boolean,
    val isWeaknessMatch: Boolean,
)

object RiteCatalog {
    val all: List<RiteId> = RiteId.entries

    fun byId(id: String): RiteId = all.firstOrNull { it.id == id } ?: RiteId.RITE_IGNITION

    fun displayName(rite: RiteId, tone: ThemeTone): String =
        if (tone == ThemeTone.ABYSSAL_ARCHIVE) rite.abyssalName else rite.standardName

    fun displayFlavor(rite: RiteId, tone: ThemeTone): String =
        if (tone == ThemeTone.ABYSSAL_ARCHIVE) rite.flavorAbyssal else rite.flavorStandard

    fun isUnlocked(
        rite: RiteId,
        level: Int,
        defeatedBossIds: Set<String>,
        unlockedRiteIds: Set<RiteId> = emptySet(),
    ): Boolean {
        if (rite in unlockedRiteIds) return true
        return when (rite) {
            RiteId.RITE_IGNITION, RiteId.RITE_STILL_VIGIL, RiteId.RITE_THE_WARD -> true
            RiteId.RITE_BLOOD_OATH -> defeatedBossIds.isNotEmpty() || level >= 4
            RiteId.RITE_OF_THE_TRENCH -> defeatedBossIds.any { id ->
                val active = BossCatalog.findById(id)
                if (active != null) {
                    active.family.quarter == 1 || active.isQuarterFinale || active.isYearFinale
                } else {
                    LegacyBossArchive.lookup(id)?.countsTowardTrenchUnlock == true
                }
            }
        }
    }

    /** Maps every boss's Phase 5A [BossId.aspectWeakness] branch cleanly to its matching Rite. */
    fun weaknessForBoss(bossId: BossId): RiteId = when (bossId.aspectWeakness) {
        "DEPTH" -> if (bossId.isQuarterFinale || bossId.isYearFinale) RiteId.RITE_OF_THE_TRENCH else RiteId.RITE_STILL_VIGIL
        "VEIL" -> RiteId.RITE_THE_WARD
        "REAPER" -> RiteId.RITE_BLOOD_OATH
        "CRAFT" -> RiteId.RITE_IGNITION
        else -> RiteId.RITE_STILL_VIGIL
    }

    fun synergyRiteForNode(nodeId: String): RiteId? = when (nodeId) {
        "d_2", "d_3", "k_nw" -> RiteId.RITE_STILL_VIGIL
        "v_1", "v_3", "k_ne" -> RiteId.RITE_THE_WARD
        "b_2", "b_3", "k_se" -> RiteId.RITE_BLOOD_OATH
        "c_1", "c_2", "k_sw" -> RiteId.RITE_IGNITION
        "d_1" -> RiteId.RITE_OF_THE_TRENCH
        else -> null
    }
}

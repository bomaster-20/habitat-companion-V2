package com.habitat.companion.feature.rpg

import androidx.compose.runtime.Immutable
import kotlin.math.roundToInt
import kotlin.random.Random
import com.habitat.companion.ui.state.BossAudioProfile
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.BossCatalogEntry
import com.habitat.companion.ui.state.BossDifficulty
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.ui.state.BossSeal
import com.habitat.companion.ui.state.EnemyTier
import com.habitat.companion.ui.state.HeatmapDayCell

/**
 * 100% local deterministic encounter generator (zero API or network calls).
 * Given (cycleYear, cycleWeek, bossSlotIndex), two synced devices (S21 FE & Honor Pad 10)
 * independently compute the exact same boss stats, HP, rewards, and 4 breakable seals.
 */
@Immutable
data class GeneratedEncounter(
    val catalogEntry: BossCatalogEntry,
    val seed: Long,
    val difficulty: BossDifficulty,
    val maxHp: Int,
    val bonusChestGold: Int,
    val bonusChestXp: Int,
    val relicPointsDrop: Int,
    val seals: List<BossSeal>,
    val scalingFormulaText: String,
    val weaknessRiteId: RiteId = RiteId.RITE_IGNITION,
    val audioProfile: BossAudioProfile = BossAudioProfile.COSMIC_MONOLITH,
    val tier: EnemyTier = EnemyTier.WEEKLY_BOSS,
)

object BossGenerator {

    fun computeEncounterSeed(cycleYear: Int, cycleWeek: Int, bossSlotIndex: Int): Long {
        var h = 1125899906842597L
        h = h * 31L + cycleYear.toLong()
        h = h * 31L + cycleWeek.toLong()
        h = h * 31L + bossSlotIndex.toLong()
        return h xor (h ushr 21)
    }

    fun computeRecent14DayAvgMinutes(history: List<HeatmapDayCell>): Int {
        if (history.isEmpty()) return 0
        val recent = history.takeLast(14)
        return (recent.sumOf { it.minutes } / recent.size.toFloat()).roundToInt().coerceAtLeast(0)
    }

    fun roundTo50(value: Float): Int {
        val step = (value / 50f).roundToInt() * 50
        return step.coerceAtLeast(350)
    }

    fun computePhase(hp: Int, maxHp: Int, defeated: Boolean): BossPhase {
        if (defeated || hp <= 0) return BossPhase.SLAIN
        val frac = (hp.toFloat() / maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
        return when {
            frac < 0.33f -> BossPhase.ENRAGED
            frac < 0.72f -> BossPhase.WOUNDED
            else -> BossPhase.DORMANT
        }
    }

    /**
     * Deterministic offline weekly reset countdown formatted cleanly without wall-clock network dependencies.
     */
    fun cycleCountdownLabel(cycleWeek: Int, bossSlotIndex: Int): String {
        val seed = ((cycleWeek * 17 + bossSlotIndex * 7) % 5)
        val daysLeft = (2 + (seed % 3)).coerceIn(1, 6)
        val hoursLeft = (6 + (seed * 5) % 17).coerceIn(1, 23)
        return "${daysLeft}d ${hoursLeft}h left"
    }

    /**
     * Live projected Boss damage preview shown on Focus Stage & Boss Encounter cards.
     */
    fun projectFocusBossDamage(
        durationMinutes: Int,
        comboStep: Int = 0,
        brokenSeals: Int = 0,
        challengeMode: Boolean = false,
        isHighStakes: Boolean = false,
        bossDamageMult: Float = 1.0f,
        riteWeaknessMatched: Boolean = false,
    ): Int {
        val rawBase = (durationMinutes * 3.1f + 22f)
        val comboFactor = 1f + (comboStep.coerceIn(0, 4) * 0.12f)
        val sealFactor = 1f + (brokenSeals.coerceIn(0, 4) * 0.08f)
        val stakesFactor = if (isHighStakes || challengeMode) 1.25f else 1f
        val weaknessFactor = if (riteWeaknessMatched) 1.25f else 1f
        return (rawBase * comboFactor * sealFactor * stakesFactor * bossDamageMult * weaknessFactor)
            .roundToInt()
            .coerceAtLeast(15)
    }

    fun generate(
        slotIndex: Int,
        level: Int,
        recent14DayAvgMinutes: Int,
        difficulty: BossDifficulty = BossDifficulty.STANDARD,
        cycleYear: Int = 2026,
        cycleWeek: Int = 51,
        alreadyDefeated: Boolean = false,
        scheduledWeeklyStudyMinutes: Int = 0,
    ): GeneratedEncounter {
        val entry = BossCatalog.byIndex(slotIndex)
        val safeLevel = level.coerceAtLeast(1)
        val safeAvg = recent14DayAvgMinutes.coerceAtLeast(0)
        val safeCalendarWeekly = scheduledWeeklyStudyMinutes.coerceAtLeast(0)
        val calendarDailyBonus = (safeCalendarWeekly / 7f) * 0.35f
        val seed = computeEncounterSeed(cycleYear, cycleWeek, entry.index)
        val rng = Random(seed)

        val baseScale = (entry.bossId.baseHp * 0.65f) + 180f + safeLevel * 55f + safeAvg * 2.8f + calendarDailyBonus
        val maxHp = roundTo50(baseScale * difficulty.mult * entry.archetypeHpMult)

        val rewardScale = maxOf(entry.bossId.rewardGold.toFloat(), maxHp / 4.2f) *
            if (difficulty == BossDifficulty.NIGHTMARE) 1.25f else 1f
        val bonusChestGold = (rewardScale / 10f).roundToInt().coerceAtLeast(8) * 10
        val bonusChestXp = ((maxHp * 0.22f) / 10f).roundToInt().coerceAtLeast(10) * 10

        val seal1Min = maxOf(15, (safeAvg * 0.45f).roundToInt().coerceAtMost(45))
        val seal2Min = maxOf(25, (safeAvg * 0.75f).roundToInt().coerceAtMost(75))
        val seal3Min = maxOf(45, (safeAvg * 1.10f).roundToInt().coerceAtMost(120))
        val seal4Min = maxOf(60, (safeAvg * 1.45f).roundToInt().coerceAtMost(180))

        val sprintsTarget = (2 + (safeAvg / 45)).coerceIn(2, 5)
        val parryTarget = (2 + safeLevel / 2 + rng.nextInt(0, 2)).coerceIn(2, 7)
        val strictBlockMin = if (safeAvg < 20) 25 else 50
        val baseSealDmg = (maxHp * 0.14f).roundToInt().coerceIn(55, 220)

        val sealTemplates = listOf(
            BossSeal(
                id = "seal_${entry.index}_1",
                standardLabel = "Unbroken Cadence ($sprintsTarget×)",
                abyssalLabel = "First Crack ($sprintsTarget× Sprints)",
                requirementSummary = "Finish $sprintsTarget unbroken focus sprints · ${seal1Min}m today",
                requiredMinutes = seal1Min,
                damageOnBreak = baseSealDmg,
                rewardGold = 20 + safeLevel * 3,
                rewardXp = 40 + safeLevel * 5,
                broken = alreadyDefeated,
            ),
            BossSeal(
                id = "seal_${entry.index}_2",
                standardLabel = "Distraction Guard ($parryTarget×)",
                abyssalLabel = "Urge-Parry Ward ($parryTarget×)",
                requirementSummary = "Log $parryTarget parries & reach ${seal2Min}m focus today",
                requiredMinutes = seal2Min,
                damageOnBreak = baseSealDmg,
                rewardGold = 25 + safeLevel * 4,
                rewardXp = 50 + safeLevel * 5,
                broken = alreadyDefeated,
            ),
            BossSeal(
                id = "seal_${entry.index}_3",
                standardLabel = "Strict Block (${strictBlockMin}m+)",
                abyssalLabel = "Shattered Ward (${strictBlockMin}m+)",
                requirementSummary = "Hold a ${strictBlockMin}m+ strict block · ${seal3Min}m cumulative",
                requiredMinutes = seal3Min,
                damageOnBreak = (baseSealDmg * 1.15f).roundToInt(),
                rewardGold = 35 + safeLevel * 4,
                rewardXp = 65 + safeLevel * 8,
                broken = alreadyDefeated,
            ),
            BossSeal(
                id = "seal_${entry.index}_4",
                standardLabel = "Challenge Capstone",
                abyssalLabel = "Final Binding Flaw",
                requirementSummary = "Complete a high-stakes run · ${seal4Min}m milestone",
                requiredMinutes = seal4Min,
                damageOnBreak = (baseSealDmg * 1.3f).roundToInt(),
                rewardGold = 45 + safeLevel * 5,
                rewardXp = 90 + safeLevel * 10,
                broken = alreadyDefeated,
            ),
        )

        val calPart = if (safeCalendarWeekly > 0) " + cal(${safeCalendarWeekly}m/7×0.35)" else ""
        val formula = "round50((360 + L$safeLevel×85 + ${safeAvg}m×3.5$calPart) × ${difficulty.mult}×${entry.archetypeHpMult}) = $maxHp HP · seed #${(seed and 0xFFFF).toString(16).uppercase()}"

        return GeneratedEncounter(
            catalogEntry = entry,
            seed = seed,
            difficulty = difficulty,
            maxHp = maxHp,
            bonusChestGold = bonusChestGold,
            bonusChestXp = bonusChestXp,
            relicPointsDrop = difficulty.pointDrop,
            seals = sealTemplates,
            scalingFormulaText = formula,
            weaknessRiteId = RiteCatalog.weaknessForBoss(entry.bossId),
            audioProfile = entry.audioProfile,
            tier = entry.tier,
        )
    }
}

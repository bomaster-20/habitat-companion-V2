package com.habitat.companion.feature.rpg

import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.BossSeal
import com.habitat.companion.ui.state.FocusSession
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.InventoryGroup
import com.habitat.companion.ui.state.SkillTreeNode
import kotlin.math.roundToInt

/**
 * Pure, deterministic progression & economy controller encapsulating XP curve math,
 * focus payout rewards, fatigue/pass pricing, boss damage, and Aspect skill-tree math.
 * Preserves all existing formulas and IDs identically.
 */
object ProgressionEconomyController {

    data class XpResult(
        val level: Int,
        val xp: Int,
        val xpToNextLevel: Int,
        val gainedLevels: Int,
    )

    data class FocusRewardOutcome(
        val minutes: Int,
        val earnedFocusGold: Int,
        val stakeReturn: Int,
        val totalGoldEarned: Int,
        val earnedXp: Int,
        val debtCleared: Int,
        val xpResult: XpResult,
        val bossDamage: Int,
        val updatedSeals: List<BossSeal>,
        val newlyBrokenSeals: Int,
        val bossHpAfter: Int,
        val bossSlainNow: Boolean,
        val comboMult: Double,
        val riteWeaknessMatched: Boolean,
    )

    fun applyXp(level: Int, totalXp: Int, xpMax: Int): XpResult {
        var lvl = level
        var xp = totalXp.coerceAtLeast(0)
        var max = xpMax.coerceAtLeast(1)
        while (xp >= max) {
            xp -= max
            lvl += 1
            max += 60
        }
        return XpResult(
            level = lvl,
            xp = xp,
            xpToNextLevel = max,
            gainedLevels = (lvl - level).coerceAtLeast(0),
        )
    }

    fun computeFocusRewards(
        state: HabitatUiState,
        session: FocusSession,
        nowMs: Long = System.currentTimeMillis(),
    ): FocusRewardOutcome {
        val minutes = (session.totalSeconds / 60).coerceAtLeast(1)
        val bonuses = state.skillBonuses
        val comboMult = state.comboMultiplier
        val boostMult = state.activeBoost?.multiplier ?: 1.0
        val modifierMult = (if (state.dailyBoostAvailable) 1.15 else 1.0) *
            (if (state.challengeModeActive) 1.25 else 1.0)
        val interestBonus = (state.permanentUpgrades.firstOrNull { it.id == "vault_interest" }?.level ?: 0) * 0.02
        val baseGold = if (state.plugins.focusRewards) minutes else 0
        val earnedFocusGold = (baseGold * boostMult * comboMult * modifierMult * bonuses.focusYieldMult).roundToInt()
        val stakeReturn = if (session.stake > 0) {
            (session.stake * (1.5 + interestBonus + bonuses.stakeReturnBonus)).roundToInt()
        } else {
            0
        }
        val totalGoldEarned = earnedFocusGold + stakeReturn

        val baseXp = if (state.plugins.focusRewards) minutes * 3 else 0
        val rawXp = if (state.coinBoostAppliesToXp && state.activeBoost != null) {
            baseXp * boostMult
        } else {
            baseXp.toDouble()
        }
        val earnedXp = (rawXp * bonuses.xpMult).roundToInt()

        val debtCleared = minOf(state.debtMinutes, (minutes * bonuses.debtClearMultiplier).roundToInt())
        val xpRes = applyXp(state.level, state.xp + earnedXp, state.xpToNextLevel)
        val nextTodayMinutes = state.todayFocusMinutes + minutes
        val riteWeaknessMatched = state.bossWeaknessMatched
        val bossDamage = BossGenerator.projectFocusBossDamage(
            durationMinutes = minutes,
            comboStep = state.comboStep,
            brokenSeals = state.bossSeals.count { it.broken },
            challengeMode = state.challengeModeActive,
            isHighStakes = session.stake >= 50 || state.highStakesEscrowArmed,
            bossDamageMult = bonuses.bossDamageMult,
            riteWeaknessMatched = riteWeaknessMatched,
        )
        val bossHpAfter = (state.weeklyBoss.currentHp - bossDamage).coerceAtLeast(0)
        val updatedSeals = state.bossSeals.map { seal ->
            if (!seal.broken && nextTodayMinutes >= seal.requiredMinutes) seal.copy(broken = true) else seal
        }
        val newlyBrokenSeals = updatedSeals.count { it.broken } - state.bossSeals.count { it.broken }
        val bossSlainNow = state.weeklyBoss.currentHp > 0 && bossHpAfter == 0
        return FocusRewardOutcome(
            minutes = minutes,
            earnedFocusGold = earnedFocusGold,
            stakeReturn = stakeReturn,
            totalGoldEarned = totalGoldEarned,
            earnedXp = earnedXp,
            debtCleared = debtCleared,
            xpResult = xpRes,
            bossDamage = bossDamage,
            updatedSeals = updatedSeals,
            newlyBrokenSeals = newlyBrokenSeals,
            bossHpAfter = bossHpAfter,
            bossSlainNow = bossSlainNow,
            comboMult = comboMult,
            riteWeaknessMatched = riteWeaknessMatched,
        )
    }

    sealed interface SkillTreeUnlockOutcome {
        data class Unlocked(
            val node: SkillTreeNode,
            val updatedNodes: List<SkillTreeNode>,
            val remainingPoints: Int,
        ) : SkillTreeUnlockOutcome

        data class AlreadyUnlocked(val node: SkillTreeNode) : SkillTreeUnlockOutcome
        data class MissingPrerequisites(val node: SkillTreeNode) : SkillTreeUnlockOutcome
        data class InsufficientPoints(val node: SkillTreeNode, val required: Int, val available: Int) : SkillTreeUnlockOutcome
        data object NotFound : SkillTreeUnlockOutcome
    }

    fun canUnlockNode(node: SkillTreeNode, allNodes: List<SkillTreeNode>, availablePoints: Int): Boolean {
        if (node.unlocked || availablePoints < node.costPoints) return false
        val unlockedIds = allNodes.filter { it.unlocked }.map { it.id }.toSet()
        return node.requiresIds.all { it in unlockedIds }
    }

    /**
     * Pure atomic unlock transition used by [com.habitat.companion.ui.state.HabitatViewModel.unlockSkillNode]
     * inside a critical section so duplicate rapid taps cannot double-spend points.
     */
    fun attemptUnlockNode(
        nodes: List<SkillTreeNode>,
        availablePoints: Int,
        nodeId: String,
    ): SkillTreeUnlockOutcome {
        val node = nodes.firstOrNull { it.id == nodeId } ?: return SkillTreeUnlockOutcome.NotFound
        if (node.unlocked) return SkillTreeUnlockOutcome.AlreadyUnlocked(node)
        val unlockedIds = nodes.asSequence().filter { it.unlocked }.map { it.id }.toSet()
        if (!node.requiresIds.all { it in unlockedIds }) {
            return SkillTreeUnlockOutcome.MissingPrerequisites(node)
        }
        if (availablePoints < node.costPoints) {
            return SkillTreeUnlockOutcome.InsufficientPoints(node, node.costPoints, availablePoints)
        }
        return SkillTreeUnlockOutcome.Unlocked(
            node = node.copy(unlocked = true),
            updatedNodes = nodes.map { if (it.id == nodeId) it.copy(unlocked = true) else it },
            remainingPoints = availablePoints - node.costPoints,
        )
    }

    fun refundedSkillPoints(nodes: List<SkillTreeNode>): Int =
        nodes.filter { it.unlocked && it.id != "r_core" }.sumOf { it.costPoints }

    fun incrementInventory(list: List<InventoryGroup>, id: String, label: String): List<InventoryGroup> {
        val existing = list.find { it.id == id }
        return if (existing != null) {
            list.map { if (it.id == id) it.copy(quantity = it.quantity + 1) else it }
        } else {
            list + InventoryGroup(id, label, 1)
        }
    }

    fun decrementInventory(list: List<InventoryGroup>, id: String): List<InventoryGroup> =
        list.mapNotNull {
            when {
                it.id != id -> it
                it.quantity > 1 -> it.copy(quantity = it.quantity - 1)
                else -> null
            }
        }

    fun currentBossEntry(slotIndex: Int) = BossCatalog.byIndex(slotIndex)
}

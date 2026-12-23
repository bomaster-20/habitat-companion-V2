package com.habitat.companion.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.habitat.companion.ui.state.BossCatalogEntry
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.ui.state.BossSeal
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.SkillTreeNode
import com.habitat.companion.ui.state.ThemeTone

/**
 * Single centralized copy & lore dictionary driven by ThemeTone.
 * Flipping ThemeTone switches terminology, boss titles, rank ladders, branch names, and phase tags
 * globally with ZERO screen duplication.
 */
@Immutable
data class CopyDeck(
    val tone: ThemeTone,
    val currency: String,
    val currencyUnit: String,
    val focusTitle: String,
    val focusStartCta: String,
    val questsSection: String,
    val flagshipLabel: String,
    val bossSection: String,
    val bossFallbackTitle: String,
    val sealsLabel: String,
    val treeLabel: String,
    val treeShortLabel: String,
    val urgeParryLabel: String,
    val urgeParryShort: String,
    val urgeParryAction: String,
    val dailyBoostLabel: String,
    val dailyBoostDesc: String,
    val challengeModeLabel: String,
    val challengeModeDesc: String,
    val bestiaryLabel: String,
    val ritualsLabel: String = "Rituals",
    val burnedLabel: String,
    val stakeLabel: String,
    val rankLadderHint: String,
    val ranks: List<String>,
    val branchLabels: Map<String, String>,
    val tabLabels: Map<HabitatTabId, String>,
) {
    fun rankForLevel(level: Int): String = when {
        level <= 2 -> ranks[0]
        level <= 5 -> ranks[1]
        level <= 9 -> ranks[2]
        level <= 14 -> ranks[3]
        else -> ranks[4]
    }

    fun bossTitle(entry: BossCatalogEntry): String = when (tone) {
        ThemeTone.STANDARD -> entry.standardTitle
        ThemeTone.ABYSSAL_ARCHIVE -> entry.abyssalTitle
    }

    fun bossSubtitle(entry: BossCatalogEntry): String = when (tone) {
        ThemeTone.STANDARD -> entry.standardSubtitle
        ThemeTone.ABYSSAL_ARCHIVE -> entry.abyssalSubtitle
    }

    fun bossPhaseLabel(phase: BossPhase): String = when (tone) {
        ThemeTone.STANDARD -> phase.standardLabel
        ThemeTone.ABYSSAL_ARCHIVE -> phase.abyssalLabel
    }

    fun sealLabel(seal: BossSeal): String = when (tone) {
        ThemeTone.STANDARD -> seal.standardLabel
        ThemeTone.ABYSSAL_ARCHIVE -> seal.abyssalLabel
    }

    fun nodeName(node: SkillTreeNode): String = when (tone) {
        ThemeTone.STANDARD -> node.standardName
        ThemeTone.ABYSSAL_ARCHIVE -> node.abyssalName
    }

    fun nodeFlavor(node: SkillTreeNode): String = when (tone) {
        ThemeTone.STANDARD -> node.flavorStandard
        ThemeTone.ABYSSAL_ARCHIVE -> node.flavorAbyssal
    }

    fun branchLabel(branchKey: String): String = branchLabels[branchKey] ?: branchKey

    fun tabLabel(tabId: HabitatTabId): String = tabLabels[tabId] ?: tabId.defaultLabel

    fun formatAmount(amount: Int, signed: Boolean = false): String {
        val prefix = when {
            signed && amount > 0 -> "+"
            else -> ""
        }
        return "$prefix$amount$currencyUnit"
    }
}

object HabitatCopy {
    val Standard = CopyDeck(
        tone = ThemeTone.STANDARD,
        currency = "Gold",
        currencyUnit = "g",
        focusTitle = "Focus",
        focusStartCta = "Start Focus",
        questsSection = "DAILY QUESTS",
        flagshipLabel = "PRIORITY TASK · FLAGSHIP",
        bossSection = "WEEKLY CHALLENGE",
        bossFallbackTitle = "Obsidian Monolith",
        sealsLabel = "Breakable Milestones",
        treeLabel = "Skill Tree",
        treeShortLabel = "Skill Tree",
        urgeParryLabel = "Temptations Blocked",
        urgeParryShort = "Blocked",
        urgeParryAction = "+1 Block",
        dailyBoostLabel = "Daily Boost",
        dailyBoostDesc = "+15% focus reward on first completed sprint today",
        challengeModeLabel = "Challenge Mode",
        challengeModeDesc = "Harder stake penalty, +25% bonus reward on completion",
        bestiaryLabel = "Bestiary / Slain",
        ritualsLabel = "Rituals",
        burnedLabel = "Forfeited Total",
        stakeLabel = "Stake",
        rankLadderHint = "Novice (L1–2) → Apprentice (L3–5) → Adept (L6–9) → Master (L10–14) → Legend (L15+)",
        ranks = listOf("Novice", "Apprentice", "Adept", "Master", "Legend"),
        branchLabels = mapOf(
            "CORE" to "Core",
            "DEPTH" to "Depth",
            "VEIL" to "Veil",
            "REAPER" to "Reaper",
            "CRAFT" to "Craft",
        ),
        tabLabels = mapOf(
            HabitatTabId.FOCUS to "Focus",
            HabitatTabId.SHOP to "Shop",
            HabitatTabId.PLUGINS to "Plugins",
            HabitatTabId.BOSS to "Challenge",
            HabitatTabId.TREE to "Tree",
            HabitatTabId.LEDGER to "Ledger",
            HabitatTabId.SETTINGS to "Settings",
        ),
    )

    val Abyssal = CopyDeck(
        tone = ThemeTone.ABYSSAL_ARCHIVE,
        currency = "Shards",
        currencyUnit = "s",
        focusTitle = "Focus Vessel",
        focusStartCta = "Ignite Vessel",
        questsSection = "CONTRACTS",
        flagshipLabel = "FLAGSHIP OATH · PRIORITY",
        bossSection = "NIGHTMARE LEVIATHAN",
        bossFallbackTitle = "The Drowned Maw",
        sealsLabel = "Breakable Seals",
        treeLabel = "Aspect Tree",
        treeShortLabel = "Aspect Tree",
        urgeParryLabel = "Urge Parries",
        urgeParryShort = "Parries",
        urgeParryAction = "+1 Parry",
        dailyBoostLabel = "Omen",
        dailyBoostDesc = "+15% Shard yield on the first vessel sealed today",
        challengeModeLabel = "Binding Flaw",
        challengeModeDesc = "Deeper ash penalty on breach, +25% Shard tribute on victory",
        bestiaryLabel = "Slain Horrors",
        ritualsLabel = "Rites",
        burnedLabel = "Burned Ash",
        stakeLabel = "Escrow",
        rankLadderHint = "Dormant (L1–2) → Awakened (L3–5) → Ascended (L6–9) → Transcendent (L10–14) → Sovereign (L15+)",
        ranks = listOf("Dormant", "Awakened", "Ascended", "Transcendent", "Sovereign"),
        branchLabels = mapOf(
            "CORE" to "Anchor",
            "DEPTH" to "Abyss",
            "VEIL" to "Shroud",
            "REAPER" to "Maw",
            "CRAFT" to "Forge",
        ),
        tabLabels = mapOf(
            HabitatTabId.FOCUS to "Vessel",
            HabitatTabId.SHOP to "Vault",
            HabitatTabId.PLUGINS to "Rites",
            HabitatTabId.BOSS to "Leviathan",
            HabitatTabId.TREE to "Aspects",
            HabitatTabId.LEDGER to "Archive",
            HabitatTabId.SETTINGS to "Settings",
        ),
    )

    fun forTone(tone: ThemeTone): CopyDeck = when (tone) {
        ThemeTone.STANDARD -> Standard
        ThemeTone.ABYSSAL_ARCHIVE -> Abyssal
    }

    fun defaultPaletteFor(tone: ThemeTone): DotMatrixPalettePreset = when (tone) {
        ThemeTone.STANDARD -> DotMatrixPalettePreset.NOTHING_MONO
        ThemeTone.ABYSSAL_ARCHIVE -> DotMatrixPalettePreset.ABYSSAL_BONE
    }
}

val LocalThemeTone = staticCompositionLocalOf { ThemeTone.STANDARD }
val LocalHabitatCopy = staticCompositionLocalOf { HabitatCopy.Standard }

val HabitatTheme.copy: CopyDeck
    @Composable
    @ReadOnlyComposable
    get() = LocalHabitatCopy.current

package com.habitat.companion.feature.settings

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Pure-JVM, unit-testable ordering & visibility state for tabs and inside-page sections.
 * `SETTINGS` is strictly protected (never hideable) so users can never lock themselves out.
 */
@Serializable
data class LayoutOrderState(
    val tabOrder: List<String> = DEFAULT_TAB_ORDER,
    val hiddenTabs: Set<String> = emptySet(),
    val homeSectionOrder: List<String> = DEFAULT_HOME_SECTIONS,
    val homeHiddenSections: Set<String> = emptySet(),
    val tasksSubTabOrder: List<String> = DEFAULT_TASKS_SUBTABS,
    val moreSectionOrder: List<String> = DEFAULT_MORE_SECTIONS,
    val shopSectionOrder: List<String> = DEFAULT_SHOP_SECTIONS,
) {
    fun sanitized(): LayoutOrderState {
        val mergedTabs = (tabOrder.filter { it in DEFAULT_TAB_ORDER }.distinct() + DEFAULT_TAB_ORDER).distinct()
        val safeHidden = hiddenTabs.filter { it != PROTECTED_TAB_SETTINGS && it in DEFAULT_TAB_ORDER }.toSet()
        val mergedHome = (homeSectionOrder.filter { it in DEFAULT_HOME_SECTIONS }.distinct() + DEFAULT_HOME_SECTIONS).distinct()
        val mergedTasks = (tasksSubTabOrder.filter { it in DEFAULT_TASKS_SUBTABS }.distinct() + DEFAULT_TASKS_SUBTABS).distinct()
        val mergedMore = (moreSectionOrder.filter { it in DEFAULT_MORE_SECTIONS }.distinct() + DEFAULT_MORE_SECTIONS).distinct()
        val mergedShop = (shopSectionOrder.filter { it in DEFAULT_SHOP_SECTIONS }.distinct() + DEFAULT_SHOP_SECTIONS).distinct()
        return copy(
            tabOrder = mergedTabs,
            hiddenTabs = safeHidden,
            homeSectionOrder = mergedHome,
            tasksSubTabOrder = mergedTasks,
            moreSectionOrder = mergedMore,
            shopSectionOrder = mergedShop,
        )
    }

    /** Moves [item] one slot earlier/later inside [list]. Pure helper for deterministic tests. */
    fun moveTab(key: String, delta: Int): LayoutOrderState =
        sanitized().let { s -> s.copy(tabOrder = moveInList(s.tabOrder, key, delta)) }

    fun toggleTabVisible(key: String): LayoutOrderState {
        if (key == PROTECTED_TAB_SETTINGS) return sanitized()
        val s = sanitized()
        val next = if (key in s.hiddenTabs) s.hiddenTabs - key else s.hiddenTabs + key
        return s.copy(hiddenTabs = next)
    }

    fun setTabVisible(key: String, visible: Boolean): LayoutOrderState {
        if (key == PROTECTED_TAB_SETTINGS) return sanitized()
        val s = sanitized()
        val next = if (visible) s.hiddenTabs - key else s.hiddenTabs + key
        return s.copy(hiddenTabs = next)
    }

    fun moveHomeSection(key: String, delta: Int): LayoutOrderState =
        sanitized().let { s -> s.copy(homeSectionOrder = moveInList(s.homeSectionOrder, key, delta)) }

    fun toggleHomeSectionVisible(key: String): LayoutOrderState {
        val s = sanitized()
        val next = if (key in s.homeHiddenSections) s.homeHiddenSections - key else s.homeHiddenSections + key
        return s.copy(homeHiddenSections = next)
    }

    fun moveMoreSection(key: String, delta: Int): LayoutOrderState =
        sanitized().let { s -> s.copy(moreSectionOrder = moveInList(s.moreSectionOrder, key, delta)) }

    fun moveTasksSubTab(key: String, delta: Int): LayoutOrderState =
        sanitized().let { s -> s.copy(tasksSubTabOrder = moveInList(s.tasksSubTabOrder, key, delta)) }

    fun moveShopSection(key: String, delta: Int): LayoutOrderState =
        sanitized().let { s -> s.copy(shopSectionOrder = moveInList(s.shopSectionOrder, key, delta)) }

    fun isTabVisible(key: String): Boolean =
        key == PROTECTED_TAB_SETTINGS || key !in hiddenTabs

    fun isHomeSectionVisible(key: String): Boolean = key !in homeHiddenSections

    companion object {
        const val PROTECTED_TAB_SETTINGS = "SETTINGS"

        val DEFAULT_TAB_ORDER = listOf("HOME", "TASKS", "SHOP", "LEDGER", "SETTINGS")
        val DEFAULT_HOME_SECTIONS = listOf("HERO_BANK", "ATTENTION", "EARN_NOW", "DAILY_RITUALS", "BOSS_MINI")
        val DEFAULT_TASKS_SUBTABS = listOf("TODAY", "ANKI", "CALENDAR", "HABITS")
        val DEFAULT_MORE_SECTIONS = listOf("TIME_BANK", "PROOFS", "SKILL_TREE", "CHALLENGES")
        val DEFAULT_SHOP_SECTIONS = listOf("PASSES", "BOOSTS", "UPGRADES", "COSMETICS")

        fun default(): LayoutOrderState = LayoutOrderState()

        fun moveInList(items: List<String>, key: String, delta: Int): List<String> {
            val idx = items.indexOf(key)
            if (idx < 0) return items
            val target = (idx + delta).coerceIn(0, items.lastIndex)
            if (idx == target) return items
            val mutable = items.toMutableList()
            val moved = mutable.removeAt(idx)
            mutable.add(target, moved)
            return mutable
        }

        fun tabLabel(key: String): String = when (key) {
            "HOME" -> "Home"
            "TASKS" -> "Tasks"
            "SHOP" -> "Shop"
            "LEDGER" -> "More"
            "SETTINGS" -> "Settings"
            else -> key
        }

        fun homeSectionLabel(key: String): String = when (key) {
            "HERO_BANK" -> "Bum Time Hero"
            "ATTENTION" -> "Attention Banner"
            "EARN_NOW" -> "Earn Now Strip"
            "DAILY_RITUALS" -> "Daily Rituals"
            "BOSS_MINI" -> "Boss Mini Card"
            else -> key
        }

        fun moreSectionLabel(key: String): String = when (key) {
            "TIME_BANK" -> "Time Bank"
            "PROOFS" -> "Proofs"
            "SKILL_TREE" -> "Skill Tree"
            "CHALLENGES" -> "Challenges & 52 Bosses"
            else -> key
        }
    }
}

/**
 * SharedPreferences-backed store (`habitat_layout_order_prefs`) persisting user tab and section order.
 * Pure JSON serialization, zero `.commit()` calls (uses `.apply()`).
 */
class LayoutOrderStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<LayoutOrderState> = _state.asStateFlow()

    private fun readState(): LayoutOrderState {
        val raw = prefs.getString(KEY_LAYOUT_JSON, null) ?: return LayoutOrderState.default()
        return runCatching { json.decodeFromString<LayoutOrderState>(raw).sanitized() }
            .getOrDefault(LayoutOrderState.default())
    }

    fun update(transform: (LayoutOrderState) -> LayoutOrderState) {
        val next = transform(_state.value).sanitized()
        prefs.edit().putString(KEY_LAYOUT_JSON, json.encodeToString(next)).apply()
        _state.value = next
    }

    fun resetAll() {
        update { LayoutOrderState.default() }
    }

    companion object {
        const val PREFS_NAME = "habitat_layout_order_prefs"
        private const val KEY_LAYOUT_JSON = "layout_order_v1"
    }
}

/**
 * Single source of truth reconciling `challengesAndBossesEnabled` (global feature flag)
 * with `LayoutOrderState` so the Boss menu can never get stuck in a hidden split-brain state.
 */
@Immutable
data class BossVisibilitySnapshot(
    val globalEnabled: Boolean,
    val tabVisible: Boolean,
    val showCardOnHome: Boolean,
) {
    val isFullyVisible: Boolean get() = globalEnabled && tabVisible
    val statusBadge: String
        get() = when {
            !globalEnabled -> "Off globally — tap to enable & add"
            !tabVisible -> "Hidden in layout — tap to restore"
            else -> "Visible in More"
        }
}

object ModuleVisibilityCoordinator {
    const val CHALLENGES_KEY = "CHALLENGES"

    fun computeBossVisibility(
        globalChallengesEnabled: Boolean,
        layout: LayoutOrderState,
        showBossCardOnHome: Boolean,
    ): BossVisibilitySnapshot = BossVisibilitySnapshot(
        globalEnabled = globalChallengesEnabled,
        tabVisible = CHALLENGES_KEY !in layout.homeHiddenSections,
        showCardOnHome = globalChallengesEnabled && showBossCardOnHome,
    )

    /** Atomically enables global Challenges & Bosses AND ensures it is visible in the layout order. */
    fun restoreBossesEverywhere(
        setGlobalEnabled: (Boolean) -> Unit,
        updateLayout: ((LayoutOrderState) -> LayoutOrderState) -> Unit,
        setHomeBossCard: ((Boolean) -> Unit)? = null,
    ) {
        setGlobalEnabled(true)
        updateLayout { layout ->
            val withSection = if (CHALLENGES_KEY in layout.moreSectionOrder) {
                layout.moreSectionOrder
            } else {
                layout.moreSectionOrder + CHALLENGES_KEY
            }
            layout.copy(
                moreSectionOrder = withSection,
                homeHiddenSections = layout.homeHiddenSections - CHALLENGES_KEY,
            )
        }
        setHomeBossCard?.invoke(true)
    }

    /** Hides Challenges & Bosses cleanly without deleting any XP, skill tree nodes, or defeated bosses. */
    fun hideBossesCleanly(
        setGlobalEnabled: (Boolean) -> Unit,
        setHomeBossCard: (Boolean) -> Unit,
    ) {
        setGlobalEnabled(false)
        setHomeBossCard(false)
    }
}

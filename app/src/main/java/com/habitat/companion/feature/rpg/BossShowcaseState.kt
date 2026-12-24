package com.habitat.companion.feature.rpg

import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.BossCatalogEntry

/** Three presentation modes for the Phase 5B boss engraving showcase. */
enum class BossShowcaseMode {
    WINDOW,
    HALF_SCREEN,
    FULL_SCREEN,
}

/** Codex filter chips partitioning the 52-week boss roster. */
enum class BossCodexFilter(val label: String) {
    ALL("All"),
    DEFEATED("Defeated"),
    CURRENT("Current"),
    UPCOMING("Upcoming"),
}

/**
 * Pure-JVM state transition, ISO-week ordering, and Codex filter helpers for the
 * 3-mode expandable boss showcase. Unit-tested directly in `Phase5BBossesAndStippleTest`.
 */
object BossShowcaseState {
    const val TOTAL_WEEKS = 52
    const val MIN_GALLERY_ZOOM = 1.0f
    const val MAX_GALLERY_ZOOM = 3.0f

    /**
     * Resolves the destination mode when `BackHandler` or the Collapse button fires.
     * - `FULL_SCREEN` returns to [priorMode] (`HALF_SCREEN` if entered from Half, else `WINDOW`).
     * - `HALF_SCREEN` always collapses to `WINDOW`.
     * - `WINDOW` returns `WINDOW`.
     */
    fun collapseTarget(
        current: BossShowcaseMode,
        priorMode: BossShowcaseMode,
    ): BossShowcaseMode = when (current) {
        BossShowcaseMode.FULL_SCREEN -> if (priorMode == BossShowcaseMode.HALF_SCREEN) {
            BossShowcaseMode.HALF_SCREEN
        } else {
            BossShowcaseMode.WINDOW
        }
        BossShowcaseMode.HALF_SCREEN -> BossShowcaseMode.WINDOW
        BossShowcaseMode.WINDOW -> BossShowcaseMode.WINDOW
    }

    /** Steps a 0-based week index (`0..51`) by [delta], wrapping cleanly across the 52-week year. */
    fun stepWeekIndex(
        currentIndex: Int,
        delta: Int,
        total: Int = TOTAL_WEEKS,
        wrap: Boolean = true,
    ): Int {
        if (total <= 0) return 0
        val next = currentIndex + delta
        return if (wrap) {
            ((next % total) + total) % total
        } else {
            next.coerceIn(0, total - 1)
        }
    }

    /** Returns `true` when [entry] is scheduled strictly after [currentWeekIndex] and not yet defeated. */
    fun isUpcomingLocked(
        entry: BossCatalogEntry,
        currentWeekIndex: Int,
        defeatedBossIds: Set<String>,
    ): Boolean = entry.index > currentWeekIndex && entry.id !in defeatedBossIds

    /** Filters the active 52-week roster by [filter] and optional quarter (`1..4`, or `null` for all Acts). */
    fun filterCodex(
        entries: List<BossCatalogEntry> = BossCatalog.entries,
        filter: BossCodexFilter,
        quarter: Int?,
        currentWeekIndex: Int,
        defeatedBossIds: Set<String>,
    ): List<BossCatalogEntry> = entries.filter { entry ->
        val matchesQuarter = quarter == null || entry.family.quarter == quarter
        if (!matchesQuarter) return@filter false
        when (filter) {
            BossCodexFilter.ALL -> true
            BossCodexFilter.DEFEATED -> entry.id in defeatedBossIds
            BossCodexFilter.CURRENT -> entry.index == currentWeekIndex
            BossCodexFilter.UPCOMING -> isUpcomingLocked(entry, currentWeekIndex, defeatedBossIds)
        }
    }

    /** Clamps pinch-to-zoom scale strictly within `1.0f..3.0f`. */
    fun clampZoom(scale: Float): Float = scale.coerceIn(MIN_GALLERY_ZOOM, MAX_GALLERY_ZOOM)

    /** Returns the neighbor indices (`prev`, `next`) prefetched in `FULL_SCREEN` mode. */
    fun neighborIndices(currentIndex: Int, total: Int = TOTAL_WEEKS): Pair<Int, Int> =
        stepWeekIndex(currentIndex, -1, total) to stepWeekIndex(currentIndex, +1, total)
}

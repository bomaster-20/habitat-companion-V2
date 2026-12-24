package com.habitat.companion.feature.settings

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Compile-time safe anchor identifiers shared directly between UI modifiers and walkthrough
 * tour steps. Zero fragile string IDs — removing a target causes a compiler error instead of
 * a silently broken spotlight cutout.
 */
enum class WalkthroughTarget {
    // 8-step Quick Start Tour targets
    TOP_STATUS_STRIP,
    HOME_TIME_BANK_HERO,
    HOME_PIGGY_AND_ACTIONS,
    HOME_DAILY_RITUALS,
    NAV_TAB_TASKS,
    NAV_TAB_SHOP,
    NAV_TAB_MORE,
    NAV_TAB_SETTINGS,

    // Optional Mini-Tour: Curbox Setup
    CURBOX_HEALTH_CHIP,
    SETTINGS_LOCK_CARD,

    // Optional Mini-Tour: Customize Feel & Art
    SETTINGS_APPEARANCE_CARD,
    APPEARANCE_PREVIEW_BANNER,
    APPEARANCE_ART_CARD,
    APPEARANCE_MOTION_CARD,

    // Optional Mini-Tour: Bosses & Skill Tree
    MORE_BOSS_OR_RESTORE,
    MORE_SKILL_TREE_ENTRY,
    APPEARANCE_MODES_CARD,
}

/**
 * High-level screen destinations the WalkthroughEngine navigates to automatically before
 * highlighting each step's [WalkthroughTarget].
 */
enum class TourRoute {
    HOME,
    TASKS,
    SHOP,
    MORE,
    SETTINGS_HUB,
    SETTINGS_APPEARANCE,
    SETTINGS_LOCK_CURBOX,
    SETTINGS_STUDY_AI,
    SETTINGS_SYNC,
    SETTINGS_LAYOUT_TOOLS,
}

/**
 * Coordinates & framing geometry for a single coachmark highlight target,
 * stored strictly in the coordinate space of the root overlay container.
 */
@Immutable
data class WalkthroughTargetSpec(
    val bounds: Rect,
    val cornerRadius: Dp = 14.dp,
    val padding: Dp = 6.dp,
)

/**
 * Persistent registry holding attached [WalkthroughTarget] bounds for the morphing spotlight tour.
 * Uses [rootOffset] subtraction so cutouts remain pixel-exact across display cutouts, status bars,
 * and multi-window layouts on both S21 FE and Honor Pad 10.
 */
@Stable
class SpotlightTourController {
    private val targets = mutableStateMapOf<WalkthroughTarget, WalkthroughTargetSpec>()
    private val targetOwners = mutableMapOf<WalkthroughTarget, Any>()

    var rootOffset: Offset by mutableStateOf(Offset.Zero)
        internal set

    var active by mutableStateOf(false)
        internal set

    fun register(
        target: WalkthroughTarget,
        boundsInRoot: Rect,
        cornerRadius: Dp = 14.dp,
        padding: Dp = 6.dp,
        ownerToken: Any? = null,
    ) {
        if (boundsInRoot.width <= 1f || boundsInRoot.height <= 1f) return
        if (!boundsInRoot.left.isFinite() || !boundsInRoot.top.isFinite() ||
            !boundsInRoot.right.isFinite() || !boundsInRoot.bottom.isFinite()
        ) return
        val localRect = boundsInRoot.translate(-rootOffset)
        if (ownerToken != null) {
            targetOwners[target] = ownerToken
        }
        val existing = targets[target]
        if (existing == null ||
            kotlin.math.abs(existing.bounds.left - localRect.left) > 0.5f ||
            kotlin.math.abs(existing.bounds.top - localRect.top) > 0.5f ||
            kotlin.math.abs(existing.bounds.width - localRect.width) > 0.5f ||
            kotlin.math.abs(existing.bounds.height - localRect.height) > 0.5f ||
            existing.cornerRadius != cornerRadius ||
            existing.padding != padding
        ) {
            targets[target] = WalkthroughTargetSpec(
                bounds = localRect,
                cornerRadius = cornerRadius,
                padding = padding,
            )
        }
    }

    fun unregister(target: WalkthroughTarget, ownerToken: Any? = null) {
        if (ownerToken != null) {
            val currentOwner = targetOwners[target]
            if (currentOwner != null && currentOwner !== ownerToken) return
            targetOwners.remove(target)
        } else {
            targetOwners.remove(target)
        }
        targets.remove(target)
    }

    fun specFor(target: WalkthroughTarget): WalkthroughTargetSpec? = targets[target]

    fun hasTarget(target: WalkthroughTarget): Boolean = targets[target] != null

    fun clear() {
        targetOwners.clear()
        targets.clear()
    }
}

val LocalSpotlightTourController = staticCompositionLocalOf<SpotlightTourController?> { null }

/**
 * Attaches a compile-time safe [WalkthroughTarget] anchor to a composable for spotlight tours.
 * Zero layout overhead when no tour is active. Uses a 0.5px jitter threshold to avoid thrashing
 * inside scrolling lists.
 */
fun Modifier.walkthroughTarget(
    target: WalkthroughTarget,
    cornerRadius: Dp = 14.dp,
    padding: Dp = 6.dp,
): Modifier = composed {
    val controller = LocalSpotlightTourController.current ?: return@composed this
    if (!controller.active) return@composed this
    val ownerToken = remember(target) { Any() }
    DisposableEffect(controller, target, ownerToken) {
        onDispose { controller.unregister(target, ownerToken) }
    }
    this.onGloballyPositioned { coords ->
        if (coords.isAttached) {
            controller.register(
                target = target,
                boundsInRoot = coords.boundsInRoot(),
                cornerRadius = cornerRadius,
                padding = padding,
                ownerToken = ownerToken,
            )
        }
    }
}

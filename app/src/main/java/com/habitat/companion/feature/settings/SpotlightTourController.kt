package com.habitat.companion.feature.settings

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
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
 * Persistent registry holding attached target bounds for the morphing spotlight tour.
 * Subtracting [rootOffset] guarantees pixel-exact cutouts regardless of punch-hole cutouts,
 * status bars, or multi-window offsets on Samsung Galaxy S21 FE and tablets.
 */
@Stable
class SpotlightTourController {
    private val targets = mutableStateMapOf<String, WalkthroughTargetSpec>()
    private val targetOwners = mutableMapOf<String, Any>()

    var rootOffset: Offset by mutableStateOf(Offset.Zero)
        internal set

    var active by mutableStateOf(false)
        internal set

    fun register(
        id: String,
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
            targetOwners[id] = ownerToken
        }
        val existing = targets[id]
        if (existing == null ||
            existing.bounds != localRect ||
            existing.cornerRadius != cornerRadius ||
            existing.padding != padding
        ) {
            targets[id] = WalkthroughTargetSpec(
                bounds = localRect,
                cornerRadius = cornerRadius,
                padding = padding,
            )
        }
    }

    fun unregister(id: String, ownerToken: Any? = null) {
        if (ownerToken != null) {
            val currentOwner = targetOwners[id]
            if (currentOwner != null && currentOwner !== ownerToken) {
                return
            }
            targetOwners.remove(id)
        } else {
            targetOwners.remove(id)
        }
        targets.remove(id)
    }

    fun specFor(id: String): WalkthroughTargetSpec? = targets[id]

    fun clear() {
        targetOwners.clear()
        targets.clear()
    }
}

val LocalSpotlightTourController = staticCompositionLocalOf<SpotlightTourController?> { null }

/**
 * Registers a composable as a spotlight target for the persistent morphing walkthrough.
 * Safe no-op if no [SpotlightTourController] is provided.
 */
fun Modifier.walkthroughTarget(
    id: String,
    cornerRadius: Dp = 14.dp,
    padding: Dp = 6.dp,
): Modifier = composed {
    val controller = LocalSpotlightTourController.current ?: return@composed this
    if (!controller.active) {
        return@composed this
    }
    val ownerToken = androidx.compose.runtime.remember(id) { Any() }
    DisposableEffect(controller, id, ownerToken) {
        onDispose {
            controller.unregister(id, ownerToken)
        }
    }
    this.onGloballyPositioned { coords ->
        if (coords.isAttached) {
            controller.register(
                id = id,
                boundsInRoot = coords.boundsInRoot(),
                cornerRadius = cornerRadius,
                padding = padding,
                ownerToken = ownerToken,
            )
        }
    }
}

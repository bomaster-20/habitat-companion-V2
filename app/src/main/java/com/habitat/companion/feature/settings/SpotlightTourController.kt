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
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Coordinates & framing geometry for a single spotlight highlight target,
 * stored strictly in the coordinate space of the root overlay container.
 */
@Immutable
data class WalkthroughTargetSpec(
    val bounds: Rect,
    val cornerRadius: Dp = 14.dp,
    val padding: Dp = 6.dp,
)

/**
 * Persistent typed registry holding attached [WalkthroughTarget] bounds for the spotlight tour.
 * Powered by `Modifier.onLayoutRectChanged` to avoid `onGloballyPositioned` layout thrashing
 * inside scrolling lists and tablets.
 */
@Stable
class SpotlightTourController {
    private val typedTargets = mutableStateMapOf<WalkthroughTarget, WalkthroughTargetSpec>()
    private val typedOwners = mutableMapOf<WalkthroughTarget, Any>()

    var rootOffset: Offset by mutableStateOf(Offset.Zero)
        internal set

    var active by mutableStateOf(false)
        internal set

    /** Registers bounds for a compile-time safe [WalkthroughTarget]. */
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
            typedOwners[target] = ownerToken
        }
        val existing = typedTargets[target]
        if (existing == null ||
            existing.bounds != localRect ||
            existing.cornerRadius != cornerRadius ||
            existing.padding != padding
        ) {
            typedTargets[target] = WalkthroughTargetSpec(
                bounds = localRect,
                cornerRadius = cornerRadius,
                padding = padding,
            )
        }
    }

    /** Unregisters a previously attached [WalkthroughTarget] if still owned by [ownerToken]. */
    fun unregister(target: WalkthroughTarget, ownerToken: Any? = null) {
        if (ownerToken != null) {
            val currentOwner = typedOwners[target]
            if (currentOwner != null && currentOwner !== ownerToken) return
            typedOwners.remove(target)
        } else {
            typedOwners.remove(target)
        }
        typedTargets.remove(target)
    }

    /** Returns the latest measured bounds for [target], or `null` if not currently mounted. */
    fun specFor(target: WalkthroughTarget): WalkthroughTargetSpec? = typedTargets[target]

    /** Clears all tracked targets (called when a tour finishes or is skipped). */
    fun clear() {
        typedOwners.clear()
        typedTargets.clear()
    }
}

val LocalSpotlightTourController = staticCompositionLocalOf<SpotlightTourController?> { null }

/**
 * Registers a composable as a typed spotlight anchor using `Modifier.onLayoutRectChanged`
 * (throttled & debounced to avoid thrashing during scrolls). Safe no-op when no tour is active.
 */
fun Modifier.walkthroughTarget(
    target: WalkthroughTarget,
    cornerRadius: Dp = 16.dp,
    padding: Dp = 6.dp,
): Modifier = composed {
    val controller = LocalSpotlightTourController.current ?: return@composed this
    if (!controller.active) return@composed this
    val ownerToken = remember(target) { Any() }
    DisposableEffect(controller, target, ownerToken) {
        onDispose { controller.unregister(target, ownerToken) }
    }
    this.onLayoutRectChanged(
        throttleMillis = 32L,
        debounceMillis = 64L,
    ) { relativeBounds ->
        val r = relativeBounds.boundsInRoot
        controller.register(
            target = target,
            boundsInRoot = Rect(
                left = r.left.toFloat(),
                top = r.top.toFloat(),
                right = r.right.toFloat(),
                bottom = r.bottom.toFloat(),
            ),
            cornerRadius = cornerRadius,
            padding = padding,
            ownerToken = ownerToken,
        )
    }
}

/**
 * No-op compatibility shim for legacy string anchors removed in Phase 7.
 * All active walkthrough stops use the compile-time safe [WalkthroughTarget] overload.
 */
@Deprecated("Use typed WalkthroughTarget overload instead")
fun Modifier.walkthroughTarget(
    @Suppress("UNUSED_PARAMETER") id: String,
    @Suppress("UNUSED_PARAMETER") cornerRadius: Dp = 14.dp,
    @Suppress("UNUSED_PARAMETER") padding: Dp = 6.dp,
): Modifier = this

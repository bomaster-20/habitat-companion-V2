package com.habitat.companion.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.state.CurboxConnectionState
import com.habitat.companion.ui.state.FocusGlyph
import com.habitat.companion.ui.state.FocusState
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.core.theme.DotMatrixIntensity
import com.habitat.companion.core.theme.DotMatrixPalettePreset
import com.habitat.companion.core.theme.DotMatrixPattern
import com.habitat.companion.core.theme.DotMatrixRipplePattern
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.MotionPreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

@Immutable
data class DotRipple(
    val x: Float,
    val y: Float,
    val startNanos: Long,
    val strength: Float,
    val tint: Color?,
    val isCascade: Boolean = false,
)

@Immutable
data class AnchorBounds(
    val rect: Rect,
    val cornerRadiusPx: Float,
)

/**
 * Shared registry capturing real-time Rect + CornerRadius in root coordinates
 * strictly keyed by HabitatTabId (NEVER by integer pager index).
 */
class DotMatrixAnchorRegistry {
    internal val anchors = mutableStateMapOf<HabitatTabId, AnchorBounds>()
    var rootOffset: Offset by mutableStateOf(Offset.Zero)
        internal set

    fun update(tabId: HabitatTabId, rectInRoot: Rect, cornerRadiusPx: Float) {
        val finite = rectInRoot.left.isFinite() && rectInRoot.top.isFinite() &&
            rectInRoot.right.isFinite() && rectInRoot.bottom.isFinite() &&
            rootOffset.x.isFinite() && rootOffset.y.isFinite() && cornerRadiusPx.isFinite()
        if (finite && rectInRoot.width > 1f && rectInRoot.height > 1f) {
            anchors[tabId] = AnchorBounds(
                rect = rectInRoot.translate(-rootOffset),
                cornerRadiusPx = cornerRadiusPx.coerceAtLeast(0f),
            )
        }
    }

    fun getOrFallback(tabId: HabitatTabId, rootSize: IntSize): AnchorBounds {
        anchors[tabId]?.let { return it }
        val w = rootSize.width.toFloat().coerceAtLeast(100f)
        val h = rootSize.height.toFloat().coerceAtLeast(100f)
        return when (tabId) {
            HabitatTabId.FOCUS -> AnchorBounds(Rect(w * 0.06f, h * 0.14f, w * 0.45f, h * 0.30f), 20f)
            HabitatTabId.SHOP -> AnchorBounds(Rect(0f, 0f, w, h), 0f)
            HabitatTabId.BOSS -> AnchorBounds(Rect(w * 0.04f, h * 0.10f, w * 0.96f, h * 0.48f), 24f)
            HabitatTabId.TREE -> AnchorBounds(Rect(0f, 0f, w, h), 0f)
            HabitatTabId.PLUGINS -> AnchorBounds(Rect(w * 0.05f, h * 0.11f, w * 0.95f, h * 0.21f), 40f)
            HabitatTabId.LEDGER -> AnchorBounds(Rect(w * 0.05f, h * 0.10f, w * 0.95f, h * 0.16f), 24f)
            HabitatTabId.SETTINGS -> AnchorBounds(Rect(w * 0.05f, h * 0.11f, w * 0.95f, h * 0.19f), 32f)
        }
    }
}

val LocalDotMatrixAnchorRegistry = staticCompositionLocalOf { DotMatrixAnchorRegistry() }

/**
 * Records a composable's bounds relative to the root shell for morphing dot-matrix clipping.
 */
fun Modifier.dotMatrixAnchor(
    tabId: HabitatTabId,
    registry: DotMatrixAnchorRegistry,
    cornerRadiusDp: Dp = 28.dp,
): Modifier = this.onGloballyPositioned { coords ->
    val rect = coords.boundsInRoot()
    val pxPerDp = (coords.size.width.coerceAtLeast(1) / 300f).coerceIn(2f, 3.5f)
    registry.update(tabId, rect, cornerRadiusDp.value * pxPerDp)
}

fun Modifier.dotMatrixAnchorPx(
    tabId: HabitatTabId,
    registry: DotMatrixAnchorRegistry,
    cornerRadiusPx: Float,
): Modifier = this.onGloballyPositioned { coords ->
    registry.update(tabId, coords.boundsInRoot(), cornerRadiusPx)
}

/**
 * Coordinates slower, tactile dot-matrix ripples and press-hold swells across the single
 * persistent root MorphingDotMatrixCanvas.
 */
class DotMatrixController {
    internal val ripples = mutableStateListOf<DotRipple>()
    internal var rootSize: IntSize = IntSize.Zero
    private var rootOrigin: Offset = Offset.Zero
    internal var lastFrameNanos: Long = 0L

    internal var holdPosition: Offset? by mutableStateOf(null)
    internal var holdStartNanos: Long = 0L

    fun updateFrameNanos(nanos: Long) {
        lastFrameNanos = nanos
    }

    fun updateRootGeometry(origin: Offset, size: IntSize) {
        rootOrigin = origin
        rootSize = size
    }

    fun triggerAtRoot(offset: Offset, strength: Float = 1f, tint: Color? = null, isCascade: Boolean = false) {
        val local = offset - rootOrigin
        triggerLocal(local, strength, tint, isCascade)
    }

    fun triggerLocal(localOffset: Offset, strength: Float = 1f, tint: Color? = null, isCascade: Boolean = false) {
        val now = if (lastFrameNanos > 0L) lastFrameNanos else System.nanoTime()
        if (ripples.size >= MAX_RIPPLES) {
            ripples.removeAt(0)
        }
        ripples.add(
            DotRipple(
                x = localOffset.x,
                y = localOffset.y,
                startNanos = now,
                strength = strength.coerceIn(0.2f, 1.8f),
                tint = tint,
                isCascade = isCascade,
            ),
        )
    }

    fun triggerNormalized(nx: Float, ny: Float, strength: Float = 1f, tint: Color? = null, isCascade: Boolean = false) {
        val w = rootSize.width.toFloat().coerceAtLeast(1f)
        val h = rootSize.height.toFloat().coerceAtLeast(1f)
        triggerLocal(Offset(nx.coerceIn(0f, 1f) * w, ny.coerceIn(0f, 1f) * h), strength, tint, isCascade)
    }

    fun beginHold(localOffset: Offset) {
        holdPosition = localOffset
        holdStartNanos = if (lastFrameNanos > 0L) lastFrameNanos else System.nanoTime()
    }

    fun updateHold(localOffset: Offset) {
        if (holdPosition != null) {
            holdPosition = localOffset
        }
    }

    fun endHold() {
        holdPosition = null
    }

    fun pruneExpired(nowNanos: Long) {
        ripples.removeAll { r ->
            val maxAge = if (r.isCascade) CASCADE_DURATION_SEC else RIPPLE_DURATION_SEC
            (nowNanos - r.startNanos) / 1_000_000_000f > maxAge
        }
    }

    companion object {
        const val MAX_RIPPLES = 5
        const val RIPPLE_DURATION_SEC = 1.2f
        const val CASCADE_DURATION_SEC = 1.5f
    }
}

val LocalDotMatrixController = staticCompositionLocalOf { DotMatrixController() }

/**
 * Observes taps and press-and-hold gestures on PointerEventPass.Initial WITHOUT consuming
 * events so buttons, cards, and scrolls continue working seamlessly while emitting live ripples.
 */
fun Modifier.dotMatrixTouchSource(
    controller: DotMatrixController,
    enabled: Boolean,
): Modifier = if (!enabled) {
    this
} else {
    this.pointerInput(controller, enabled) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            controller.triggerLocal(down.position, strength = 0.85f)
            controller.beginHold(down.position)
            try {
                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed) break
                    controller.updateHold(change.position)
                }
            } finally {
                controller.endHold()
            }
        }
    }
}

// 5x5 pixel glyphs now live inside MatrixFramebuffer.kt (STATE_GLYPH renderer)

/**
 * Lightweight legacy geometry bridge preserving anchor/controller coordinate tracking
 * with zero animated dot-matrix grid rendering or idle `withFrameNanos` loops.
 */
@Composable
fun MorphingDotMatrixCanvas(
    @Suppress("UNUSED_PARAMETER") activeTabId: HabitatTabId,
    @Suppress("UNUSED_PARAMETER") activeTabs: List<HabitatTabId>,
    anchorRegistry: DotMatrixAnchorRegistry,
    controller: DotMatrixController,
    @Suppress("UNUSED_PARAMETER") palette: DotMatrixPalettePreset,
    @Suppress("UNUSED_PARAMETER") ripplePattern: DotMatrixRipplePattern,
    @Suppress("UNUSED_PARAMETER") focusState: FocusState,
    @Suppress("UNUSED_PARAMETER") focusProgress: Float,
    @Suppress("UNUSED_PARAMETER") focusGlyph: FocusGlyph,
    @Suppress("UNUSED_PARAMETER") isHighStakes: Boolean,
    @Suppress("UNUSED_PARAMETER") enabledPluginCount: Int,
    @Suppress("UNUSED_PARAMETER") totalPluginCount: Int,
    @Suppress("UNUSED_PARAMETER") curboxConnectionState: CurboxConnectionState,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") pagerPosition: Float = 0f,
    @Suppress("UNUSED_PARAMETER") reduceMotion: Boolean = false,
    @Suppress("UNUSED_PARAMETER") highContrast: Boolean = false,
    @Suppress("UNUSED_PARAMETER") dotPattern: DotMatrixPattern = DotMatrixPattern.OFF,
    @Suppress("UNUSED_PARAMETER") dotIntensity: DotMatrixIntensity = DotMatrixIntensity.SUBTLE,
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val topLeft = coords.boundsInRoot().topLeft
                if (topLeft.x.isFinite() && topLeft.y.isFinite()) {
                    anchorRegistry.rootOffset = topLeft
                    controller.updateRootGeometry(topLeft, coords.size)
                }
            },
    ) {
        // Static layered background handled directly by HabitatTheme semantics.canvas.
    }
}

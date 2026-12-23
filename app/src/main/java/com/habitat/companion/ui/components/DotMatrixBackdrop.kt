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
import com.habitat.companion.ui.theme.DotMatrixIntensity
import com.habitat.companion.ui.theme.DotMatrixPalettePreset
import com.habitat.companion.ui.theme.DotMatrixPattern
import com.habitat.companion.ui.theme.DotMatrixRipplePattern
import com.habitat.companion.ui.theme.HabitatTheme
import com.habitat.companion.ui.theme.MotionPreset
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
 * Single persistent root MorphingDotMatrixCanvas shared by ALL tabs.
 * Never torn down when switching tabs — smoothly morphs its clip window, corner radius,
 * alpha, tint, and trailing perimeter glow between tab anchors with slow, tactile physics.
 */
@Composable
fun MorphingDotMatrixCanvas(
    activeTabId: HabitatTabId,
    activeTabs: List<HabitatTabId>,
    anchorRegistry: DotMatrixAnchorRegistry,
    controller: DotMatrixController,
    palette: DotMatrixPalettePreset,
    ripplePattern: DotMatrixRipplePattern,
    focusState: FocusState,
    focusProgress: Float,
    focusGlyph: FocusGlyph,
    isHighStakes: Boolean,
    enabledPluginCount: Int,
    totalPluginCount: Int,
    curboxConnectionState: CurboxConnectionState,
    modifier: Modifier = Modifier,
    pagerPosition: Float = activeTabs.indexOf(activeTabId).coerceAtLeast(0).toFloat(),
    reduceMotion: Boolean = false,
    highContrast: Boolean = false,
    dotPattern: DotMatrixPattern = DotMatrixPattern.OFF,
    dotIntensity: DotMatrixIntensity = DotMatrixIntensity.SUBTLE,
) {
    val feel = HabitatTheme.feel
    val isReduced = reduceMotion || feel.motionPreset == MotionPreset.REDUCED
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var frameNanos by remember { mutableLongStateOf(0L) }
    val safeTabs = remember(activeTabs) {
        activeTabs.ifEmpty { listOf(HabitatTabId.FOCUS, HabitatTabId.SETTINGS) }
    }

    // Continuous frame clock driving slow ambient diagonal waves (5500ms), Focus burn-down,
    // Plugins pulse, Settings heartbeat, Boss/Tree accents, ripples (1200ms), and hold swell (400ms).
    // Pauses completely while hidden/settled on FOCUS with zero active ripples or holds (0 idle wakeups).
    LaunchedEffect(isReduced, activeTabId) {
        if (isReduced) {
            frameNanos = System.nanoTime()
            return@LaunchedEffect
        }
        while (true) {
            val needsFrames = activeTabId != HabitatTabId.FOCUS ||
                controller.ripples.isNotEmpty() ||
                controller.holdPosition != null
            if (!needsFrames) {
                snapshotFlow {
                    activeTabId != HabitatTabId.FOCUS ||
                        controller.ripples.isNotEmpty() ||
                        controller.holdPosition != null ||
                        pagerPosition >= 0.04f
                }.first { it }
            }
            val nanos = withFrameNanos { it }
            frameNanos = nanos
            controller.updateFrameNanos(nanos)
            controller.pruneExpired(nanos)
        }
    }

    // Perimeter glow boost (+0.12f alpha decaying over ~380ms on every tab transition)
    val transitionGlow = remember { Animatable(0f) }
    LaunchedEffect(activeTabId, isReduced) {
        if (!isReduced) {
            transitionGlow.snapTo(0.12f)
            transitionGlow.animateTo(0f, animationSpec = tween(durationMillis = 380))
        } else {
            transitionGlow.snapTo(0f)
        }
    }

    // Directional interpolation across adjacent active tabs synced directly to HorizontalPager position
    val maxIdx = (safeTabs.size - 1).coerceAtLeast(0)
    val safePos = if (pagerPosition.isFinite()) pagerPosition else 0f
    val clampedPos = safePos.coerceIn(0f, maxIdx.toFloat())
    val lowerIdx = clampedPos.toInt().coerceIn(0, maxIdx)
    val upperIdx = (lowerIdx + 1).coerceIn(0, maxIdx)
    val frac = (clampedPos - lowerIdx).coerceIn(0f, 1f)
    val lowerAnchor = anchorRegistry.getOrFallback(safeTabs.getOrNull(lowerIdx) ?: HabitatTabId.FOCUS, rootSize)
    val upperAnchor = anchorRegistry.getOrFallback(safeTabs.getOrNull(upperIdx) ?: HabitatTabId.FOCUS, rootSize)

    // Smoothly fade the root morph layer out when settled on FOCUS (keyed by HabitatTabId, never hardcoded 0f)
    val focusIndex = safeTabs.indexOf(HabitatTabId.FOCUS)
    val focusDistance = if (focusIndex >= 0) abs(clampedPos - focusIndex.toFloat()).coerceIn(0f, 1f) else 1f
    val targetLayerAlpha = when {
        focusDistance < 0.04f -> 0f
        else -> ((focusDistance - 0.04f) / 0.24f).coerceIn(0f, 1f)
    }
    val layerAlpha by animateFloatAsState(
        targetValue = targetLayerAlpha,
        animationSpec = tween(durationMillis = if (isReduced) 220 else 160),
        label = "dmHomeFade",
    )

    // Travel intensity peaks mid-swipe between tabs (0 -> 1 -> 0) for subtle velocity stretch & glow
    val swipeTravel = kotlin.math.sin(frac * PI.toFloat()).coerceIn(0f, 1f)
    val blendedLeft = lowerAnchor.rect.left + (upperAnchor.rect.left - lowerAnchor.rect.left) * frac
    val blendedTop = lowerAnchor.rect.top + (upperAnchor.rect.top - lowerAnchor.rect.top) * frac
    val blendedRight = lowerAnchor.rect.right + (upperAnchor.rect.right - lowerAnchor.rect.right) * frac
    val blendedBottom = lowerAnchor.rect.bottom + (upperAnchor.rect.bottom - lowerAnchor.rect.bottom) * frac
    val blendedCorner = lowerAnchor.cornerRadiusPx + (upperAnchor.cornerRadiusPx - lowerAnchor.cornerRadiusPx) * frac

    val morphSpring = remember(isReduced) {
        if (isReduced) {
            spring<Float>(dampingRatio = 1f, stiffness = 900f)
        } else {
            spring<Float>(dampingRatio = 0.84f, stiffness = 190f)
        }
    }

    val animLeft by animateFloatAsState(blendedLeft, morphSpring, label = "dmLeft")
    val animTop by animateFloatAsState(blendedTop, morphSpring, label = "dmTop")
    val animRight by animateFloatAsState(blendedRight, morphSpring, label = "dmRight")
    val animBottom by animateFloatAsState(blendedBottom, morphSpring, label = "dmBottom")
    val animCorner by animateFloatAsState(blendedCorner, morphSpring, label = "dmCorner")

    val contrastBoost = if (highContrast) 0.08f else 0f
    val targetBaseAlpha = when (activeTabId) {
        HabitatTabId.FOCUS -> if (focusState == FocusState.PAUSED) 0.08f else 0.11f
        HabitatTabId.SHOP -> 0.09f + contrastBoost * 0.4f
        HabitatTabId.PLUGINS -> 0.13f + contrastBoost * 0.5f
        HabitatTabId.BOSS -> 0.11f + contrastBoost * 0.4f
        HabitatTabId.TREE -> 0.10f + contrastBoost * 0.4f
        HabitatTabId.LEDGER -> 0.12f + contrastBoost * 0.4f
        HabitatTabId.SETTINGS -> 0.13f + contrastBoost * 0.5f
    }
    // Shop peak alpha stays calm and restrained behind translucent cards
    val targetPeakAlpha = when (activeTabId) {
        HabitatTabId.FOCUS -> if (focusState == FocusState.PAUSED) 0.20f else 0.36f
        HabitatTabId.SHOP -> (0.26f + contrastBoost).coerceAtMost(0.34f)
        HabitatTabId.PLUGINS -> 0.44f + contrastBoost
        HabitatTabId.BOSS -> 0.34f + contrastBoost
        HabitatTabId.TREE -> 0.30f + contrastBoost
        HabitatTabId.LEDGER -> 0.40f + contrastBoost
        HabitatTabId.SETTINGS -> 0.46f + contrastBoost
    }
    val animBaseAlpha by animateFloatAsState(targetBaseAlpha, tween(if (isReduced) 220 else 260), label = "dmBaseAlpha")
    val animPeakAlpha by animateFloatAsState(targetPeakAlpha, tween(if (isReduced) 220 else 260), label = "dmPeakAlpha")

    val baseColor = if (feel.isDark) palette.baseDark else palette.baseLight
    val crestColor = if (feel.isDark) palette.crestDark else palette.crestLight
    val accentColor = MaterialTheme.colorScheme.primary
    val goldColor = HabitatTheme.colors.warning
    val dangerColor = HabitatTheme.colors.danger
    val okColor = HabitatTheme.colors.positive

    val clipPath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val topLeft = coords.boundsInRoot().topLeft
                if (topLeft.x.isFinite() && topLeft.y.isFinite()) {
                    anchorRegistry.rootOffset = topLeft
                    controller.updateRootGeometry(topLeft, coords.size)
                }
            }
            .onSizeChanged { rootSize = it },
    ) {
        if (size.width <= 1f || size.height <= 1f || layerAlpha <= 0.005f) return@Canvas
        val left = animLeft.coerceIn(0f, size.width)
        val top = animTop.coerceIn(0f, size.height)
        val right = animRight.coerceIn(left + 1f, size.width)
        val bottom = animBottom.coerceIn(top + 1f, size.height)
        val rectW = (right - left).coerceAtLeast(1f)
        val rectH = (bottom - top).coerceAtLeast(1f)

        val timeSec = frameNanos / 1_000_000_000f
        val pitch = 12.dp.toPx()
        val baseR = 1.6.dp.toPx()
        val maxR = 3.4.dp.toPx()
        val glowBoost = transitionGlow.value

        clipPath.reset()
        clipPath.addRoundRect(
            RoundRect(
                rect = Rect(left, top, right, bottom),
                cornerRadius = CornerRadius(animCorner.coerceAtLeast(0f)),
            ),
        )

        val startCol = (left / pitch).toInt().coerceAtLeast(0)
        val endCol = (right / pitch).toInt() + 1
        val startRow = (top / pitch).toInt().coerceAtLeast(0)
        val endRow = (bottom / pitch).toInt() + 1

        val activeRipples = controller.ripples
        val holdPos = controller.holdPosition
        val holdElapsed = if (holdPos != null) ((frameNanos - controller.holdStartNanos) / 1_000_000_000f).coerceIn(0f, 1f) else 0f
        val holdSwell = if (holdPos != null) (holdElapsed / 0.40f).coerceIn(0f, 1f) else 0f

        val rippleSpeedPx = 140.dp.toPx()
        val waveBandPx = 68.dp.toPx()
        val invTwoBandSq = 1f / (2f * waveBandPx * waveBandPx)
        val sonarBand1Px = 26.dp.toPx()
        val invTwoSonar1Sq = 1f / (2f * sonarBand1Px * sonarBand1Px)
        val sonarBand2Px = 22.dp.toPx()
        val invTwoSonar2Sq = 1f / (2f * sonarBand2Px * sonarBand2Px)
        val ripplePushMaxPx = 4.5.dp.toPx()

        val focusEffectiveCrest = when {
            focusState == FocusState.BROKEN -> dangerColor
            isHighStakes || focusState == FocusState.HIGH_STAKES || focusState == FocusState.COMPLETE -> goldColor
            else -> crestColor
        }

        clipPath(clipPath) {
            val pillCenterX = left + rectW * 0.5f
            val pillCenterY = top + rectH * 0.5f
            val pillMaxDist = hypot(rectW * 0.5f, rectH * 0.5f).coerceAtLeast(1f)

            for (r in startRow..endRow) {
                val y = r * pitch + pitch * 0.5f
                if (y < top - pitch || y > bottom + pitch) continue
                val ny = ((y - top) / rectH).coerceIn(0f, 1f)

                for (c in startCol..endCol) {
                    val x = c * pitch + pitch * 0.5f
                    if (x < left - pitch || x > right + pitch) continue
                    val nx = ((x - left) / rectW).coerceIn(0f, 1f)

                    val diagPhase = (timeSec * (2f * PI.toFloat() / 5.5f)) - (nx * 2.2f + ny * 1.4f)
                    var waveEnergy = if (isReduced) 0.1f else ((sin(diagPhase) + 1f) * 0.5f) * 0.34f
                    var dotColor = baseColor
                    var dotX = x
                    var dotY = y

                    when (activeTabId) {
                        HabitatTabId.FOCUS -> {
                            when (focusState) {
                                FocusState.IDLE -> {
                                    dotColor = lerp(baseColor, focusEffectiveCrest, waveEnergy * 0.6f)
                                }
                                FocusState.ARMED -> {
                                    val distNorm = hypot(x - pillCenterX, y - pillCenterY) / pillMaxDist
                                    val ringPos = 1f - ((timeSec * 0.48f) % 1f)
                                    val ringEnergy = exp(-((distNorm - ringPos) * (distNorm - ringPos)) / 0.018f)
                                    waveEnergy = max(waveEnergy * 0.4f, ringEnergy * 0.9f)
                                    dotColor = lerp(baseColor, focusEffectiveCrest, ringEnergy)
                                }
                                FocusState.ACTIVE, FocusState.HIGH_STAKES -> {
                                    val burn = focusProgress.coerceIn(0f, 1f)
                                    val edgeDist = abs(nx - burn)
                                    val breath = 0.5f + 0.5f * sin(timeSec * (2f * PI.toFloat() / 3.0f))
                                    val edgeGlow = exp(-(edgeDist * edgeDist) / 0.0045f) * (0.55f + breath * 0.45f)
                                    if (nx < burn) {
                                        waveEnergy = 0.58f + edgeGlow * 0.42f
                                        dotColor = lerp(baseColor, focusEffectiveCrest, 0.72f + edgeGlow * 0.28f)
                                    } else {
                                        waveEnergy = waveEnergy * 0.42f + edgeGlow * 0.8f
                                        dotColor = lerp(baseColor, focusEffectiveCrest, edgeGlow * 0.85f)
                                    }
                                    if (ny > 0.88f) {
                                        if (nx <= burn) {
                                            waveEnergy = 1f
                                            dotColor = focusEffectiveCrest
                                        } else {
                                            waveEnergy = 0.14f
                                        }
                                    }
                                }
                                FocusState.PAUSED -> {
                                    val burn = focusProgress.coerceIn(0f, 1f)
                                    waveEnergy = if (nx <= burn) 0.28f else 0.08f
                                    dotColor = lerp(baseColor, focusEffectiveCrest, if (nx <= burn) 0.35f else 0f)
                                }
                                FocusState.COMPLETE -> {
                                    val distNorm = hypot(x - pillCenterX, y - pillCenterY) / pillMaxDist
                                    val ring = ((sin(timeSec * 3.8f - distNorm * 8f) + 1f) * 0.5f) * 0.65f
                                    waveEnergy = max(0.32f, ring)
                                    dotColor = lerp(baseColor, goldColor, 0.8f)
                                }
                                FocusState.BROKEN -> {
                                    val drainOffset = (timeSec * 14f) % (pitch * 2.5f)
                                    dotY += drainOffset * (0.4f + (c % 3) * 0.25f)
                                    waveEnergy = (0.36f * (1f - ny * 0.65f)).coerceAtLeast(0.05f)
                                    dotColor = lerp(baseColor, dangerColor, 0.65f)
                                }
                            }
                        }

                        HabitatTabId.PLUGINS -> {
                            val activeFrac = if (totalPluginCount > 0) enabledPluginCount.toFloat() / totalPluginCount else 0f
                            val pulse = 0.5f + 0.5f * sin(timeSec * 1.4f - nx * 4.5f)
                            if (nx <= activeFrac) {
                                waveEnergy = 0.36f + pulse * 0.42f
                                dotColor = lerp(baseColor, crestColor, 0.65f + pulse * 0.25f)
                            } else {
                                waveEnergy = 0.08f
                            }
                        }

                        HabitatTabId.SETTINGS -> {
                            when (curboxConnectionState) {
                                CurboxConnectionState.CONNECTED_V7 -> {
                                    val breath = 0.5f + 0.5f * sin(timeSec * 1.7f)
                                    val centerGlow = 1f - abs(nx - 0.5f) * 1.25f
                                    waveEnergy = (0.28f + breath * 0.48f) * centerGlow.coerceIn(0.35f, 1f)
                                    dotColor = lerp(baseColor, okColor, 0.72f)
                                }
                                CurboxConnectionState.PERMISSION_NEEDED -> {
                                    val sweepX = (timeSec * 0.52f) % 1f
                                    val sweep = exp(-((nx - sweepX) * (nx - sweepX)) / 0.022f)
                                    waveEnergy = 0.16f + sweep * 0.82f
                                    dotColor = lerp(baseColor, goldColor, 0.55f + sweep * 0.45f)
                                }
                                CurboxConnectionState.DISCONNECTED -> {
                                    val blink = if ((timeSec * 0.9f) % 1f < 0.42f) 0.42f else 0.06f
                                    waveEnergy = blink
                                    dotColor = lerp(baseColor, dangerColor, 0.7f)
                                }
                            }
                        }

                        HabitatTabId.BOSS -> {
                            // Subtle ominous pulsing horizon around the boss art chamber
                            val pulse = 0.5f + 0.5f * sin(timeSec * 1.25f - hypot(nx - 0.5f, ny - 0.5f) * 5.2f)
                            waveEnergy = 0.16f + pulse * 0.34f
                            dotColor = lerp(baseColor, accentColor, 0.32f + pulse * 0.35f)
                        }

                        HabitatTabId.TREE -> {
                            // Sparse twinkling constellation star-dots
                            val hash = ((r * 73 + c * 139) % 19)
                            if (hash == 0 || hash == 7) {
                                val twinkle = 0.5f + 0.5f * sin(timeSec * 1.1f + hash * 1.7f)
                                waveEnergy = 0.25f + twinkle * 0.52f
                                dotColor = lerp(baseColor, crestColor, 0.55f + twinkle * 0.4f)
                            } else {
                                waveEnergy = 0.06f
                            }
                        }

                        HabitatTabId.LEDGER -> {
                            // Crisp chronological scanline strip
                            val scanX = (timeSec * 0.24f) % 1f
                            val scan = exp(-((nx - scanX) * (nx - scanX)) / 0.015f)
                            waveEnergy = 0.16f + scan * 0.55f
                            dotColor = lerp(baseColor, crestColor, 0.45f + scan * 0.4f)
                        }

                        HabitatTabId.SHOP -> {
                            dotColor = lerp(baseColor, crestColor, waveEnergy * 0.55f)
                        }
                    }

                    // User-selected background geometric dot-matrix pattern & intensity
                    if (dotPattern != DotMatrixPattern.OFF) {
                        val px = nx - 0.5f
                        val py = ny - 0.5f
                        val rad = hypot(px, py)
                        val ang = atan2(py, px)
                        val pEnergy = when (dotPattern) {
                            DotMatrixPattern.OFF -> 0f
                            DotMatrixPattern.GALAXY -> {
                                val spiral = sin(ang * 2f - rad * 18f + timeSec * 0.85f)
                                ((spiral * 0.5f + 0.5f) * (1f - rad * 1.35f).coerceIn(0f, 1f))
                            }
                            DotMatrixPattern.VORTEX -> {
                                val swirl = cos(ang * 3f + rad * 14f - timeSec * 1.1f)
                                ((swirl * 0.5f + 0.5f) * (0.35f + rad * 0.9f).coerceIn(0f, 1f))
                            }
                            DotMatrixPattern.FLOWER -> {
                                val petal = 0.24f + 0.16f * cos(ang * 6f + timeSec * 0.45f)
                                exp(-((rad - petal) * (rad - petal)) / 0.008f)
                            }
                            DotMatrixPattern.DNA -> {
                                val s1 = 0.5f + 0.22f * sin(ny * 10f + timeSec * 0.9f)
                                val s2 = 0.5f - 0.22f * sin(ny * 10f + timeSec * 0.9f)
                                max(
                                    exp(-((nx - s1) * (nx - s1)) / 0.0045f),
                                    exp(-((nx - s2) * (nx - s2)) / 0.0045f),
                                )
                            }
                            DotMatrixPattern.ORBITS -> {
                                val ring1 = exp(-((rad - 0.20f) * (rad - 0.20f)) / 0.0018f)
                                val ring2 = exp(-((rad - 0.36f) * (rad - 0.36f)) / 0.0022f)
                                max(ring1, ring2) * (0.65f + 0.35f * sin(ang * 2f - timeSec * 0.9f))
                            }
                            DotMatrixPattern.GRID -> {
                                val gx = abs(((nx * 6f) % 1f) - 0.5f)
                                val gy = abs(((ny * 10f) % 1f) - 0.5f)
                                if (gx > 0.36f || gy > 0.36f) 0.72f else 0.08f
                            }
                        }
                        val intensityGain = when (dotIntensity) {
                            DotMatrixIntensity.SUBTLE -> 0.42f
                            DotMatrixIntensity.BALANCED -> 0.72f
                            DotMatrixIntensity.VIVID -> 1.0f
                        }
                        val boosted = pEnergy.coerceIn(0f, 1f) * intensityGain
                        if (boosted > 0.02f) {
                            waveEnergy = max(waveEnergy, boosted)
                            dotColor = lerp(dotColor, accentColor, (boosted * 0.65f).coerceIn(0f, 0.85f))
                        }
                    }

                    // Active tap/click ripples (1200ms lifetime, ~140 dp/s, physical outward displacement)
                    for (ri in activeRipples.indices) {
                        val ripple = activeRipples[ri]
                        val maxAge = if (ripple.isCascade) DotMatrixController.CASCADE_DURATION_SEC else DotMatrixController.RIPPLE_DURATION_SEC
                        val age = (frameNanos - ripple.startNanos) / 1_000_000_000f
                        if (age < 0f || age > maxAge) continue

                        val dx = x - ripple.x
                        val dy = dotY - ripple.y
                        val dist = hypot(dx, dy).coerceAtLeast(0.5f)
                        val envelope = if (age < 0.5f) {
                            1f
                        } else {
                            ((maxAge - age) / (maxAge - 0.5f)).coerceIn(0f, 1f).let { it * it }
                        }

                        val front = age * rippleSpeedPx * (if (ripple.isCascade) 1.35f else 1f)
                        val localEnergy = when (ripplePattern) {
                            DotMatrixRipplePattern.CLASSIC_WAVE -> {
                                val diff = dist - front
                                exp(-(diff * diff) * invTwoBandSq) * envelope * ripple.strength
                            }
                            DotMatrixRipplePattern.SONAR_RING -> {
                                val d1 = dist - front
                                val d2 = dist - front * 0.62f
                                val r1 = exp(-(d1 * d1) * invTwoSonar1Sq)
                                val r2 = exp(-(d2 * d2) * invTwoSonar2Sq) * 0.65f
                                max(r1, r2) * envelope * ripple.strength
                            }
                            DotMatrixRipplePattern.DIAGONAL_RAIN -> {
                                val proj = (dx * 0.72f + dy * 0.69f)
                                val diff = abs(proj) - front
                                exp(-(diff * diff) * invTwoBandSq) * envelope * ripple.strength
                            }
                        }

                        if (localEnergy > 0.02f) {
                            waveEnergy = max(waveEnergy, localEnergy.coerceAtMost(1f))
                            val rTint = ripple.tint ?: if (ripple.isCascade) goldColor else crestColor
                            dotColor = lerp(dotColor, rTint, localEnergy.coerceIn(0f, 1f))
                            if (!isReduced) {
                                val pushPx = ripplePushMaxPx * localEnergy
                                dotX += (dx / dist) * pushPx
                                dotY += (dy / dist) * pushPx
                            }
                        }
                    }

                    // Press-and-hold local swell (400ms smooth rise)
                    if (holdPos != null && holdSwell > 0.01f) {
                        val hDist = hypot(x - holdPos.x, dotY - holdPos.y)
                        val hRadius = 92.dp.toPx()
                        if (hDist < hRadius) {
                            val hFalloff = (1f - hDist / hRadius)
                            val swell = hFalloff * hFalloff * holdSwell * 0.72f
                            waveEnergy = max(waveEnergy, swell)
                            dotColor = lerp(dotColor, crestColor, swell)
                        }
                    }

                    var edgeBoost = 0f
                    val activeGlow = if (isReduced) 0f else (glowBoost + swipeTravel * 0.08f)
                    if (activeGlow > 0.002f) {
                        val minEdge = minOf(x - left, right - x, y - top, bottom - y).coerceAtLeast(0f)
                        if (minEdge < 36.dp.toPx()) {
                            edgeBoost = activeGlow * (1f - minEdge / 36.dp.toPx())
                        }
                    }

                    val clampedE = waveEnergy.coerceIn(0f, 1f)
                    val radius = baseR + (maxR - baseR) * clampedE
                    val alpha = ((animBaseAlpha + (animPeakAlpha - animBaseAlpha) * clampedE + edgeBoost) * layerAlpha).coerceIn(0f, 0.78f)

                    if (!isReduced && swipeTravel > 0.08f) {
                        val stretchX = radius * (2f + swipeTravel * 1.1f)
                        val stretchY = radius * 1.85f
                        drawRoundRect(
                            color = dotColor.copy(alpha = alpha),
                            topLeft = Offset(dotX - stretchX * 0.5f, dotY - stretchY * 0.5f),
                            size = androidx.compose.ui.geometry.Size(stretchX, stretchY),
                            cornerRadius = CornerRadius(stretchY * 0.5f),
                        )
                    } else {
                        drawCircle(
                            color = dotColor.copy(alpha = alpha),
                            radius = radius,
                            center = Offset(dotX, dotY),
                        )
                    }
                }
            }

            if (activeTabId == HabitatTabId.FOCUS && layerAlpha < 0.99f) {
                val dimCenter = Offset(left + rectW * 0.5f, top + rectH * 0.44f)
                val dimColor = if (feel.isDark) Color.Black.copy(alpha = 0.25f * layerAlpha) else Color.White.copy(alpha = 0.28f * layerAlpha)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(dimColor, Color.Transparent),
                        center = dimCenter,
                        radius = minOf(rectW, rectH) * 0.44f,
                    ),
                    radius = minOf(rectW, rectH) * 0.44f,
                    center = dimCenter,
                )
            }
        }
    }
}

package com.habitat.companion.feature.rpg

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.theme.DotMatrixPalettePreset
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.ui.state.PointCloudSlot
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

private val VoidDarkBg = Color(0xFF040507)
private val VoidLightBg = Color(0xFF0E1014)

/**
 * Deterministic offscreen bitmap cache key for [StipplePointCloudCanvas].
 * Pre-baking static stipple points once per key removes continuous idle `withFrameNanos` loops.
 */
@Immutable
data class StippleCacheKey(
    val assetKey: String,
    val widthPx: Int,
    val heightPx: Int,
    val baseToneValue: ULong,
    val crestToneValue: ULong,
    val progressBucket: Int,
    val brokenSeals: Int,
    val bossPhase: BossPhase,
    val highContrast: Boolean,
    val particleBudget: Int,
) {
    companion object {
        fun from(
            slot: PointCloudSlot,
            widthPx: Int,
            heightPx: Int,
            baseTone: Color,
            crestTone: Color,
            progress: Float,
            brokenSeals: Int,
            bossPhase: BossPhase,
            highContrast: Boolean,
            particleBudget: Int,
        ): StippleCacheKey = StippleCacheKey(
            assetKey = slot.assetKey,
            widthPx = widthPx.coerceAtLeast(32),
            heightPx = heightPx.coerceAtLeast(32),
            baseToneValue = baseTone.value,
            crestToneValue = crestTone.value,
            progressBucket = (progress.coerceIn(0f, 1f) * 20f).toInt(),
            brokenSeals = brokenSeals.coerceIn(0, 8),
            bossPhase = bossPhase,
            highContrast = highContrast,
            particleBudget = particleBudget.coerceIn(100, 4000),
        )
    }
}

private fun bakeStipplePointCloudBitmap(
    slot: PointCloudSlot,
    key: StippleCacheKey,
    density: Density,
    layoutDirection: LayoutDirection,
): ImageBitmap {
    val w = key.widthPx
    val h = key.heightPx
    val bitmap = ImageBitmap(w, h)
    val canvas = Canvas(bitmap)
    val drawScope = CanvasDrawScope()

    val cloud = PointCloudProvider.getOrGenerate(slot = slot, targetCount = key.particleBudget)
    val baseTone = Color(key.baseToneValue)
    val crestTone = Color(key.crestToneValue)
    val midTone = lerp(baseTone, crestTone, 0.24f)
    val hotTone = lerp(baseTone, crestTone, 0.74f)

    val buckets = Array(3) { Array(4) { ArrayList<Offset>(640) } }
    val minDim = minOf(w, h).toFloat()
    val drawScale = minDim * 0.94f
    val offsetX = (w - drawScale) * 0.5f
    val offsetY = (h - drawScale) * 0.5f

    val hpFrac = (key.progressBucket / 20f).coerceIn(0f, 1f)
    val baseScatter = ((1f - hpFrac) * 0.42f + (key.brokenSeals / 4f) * 0.34f).coerceIn(0f, 0.68f)
    val damageScatter = if (key.bossPhase == BossPhase.SLAIN) 0.92f else baseScatter
    val contrastLift = if (key.highContrast) 0.16f else 0f

    val layerStrokeMult = floatArrayOf(0.85f, 1.15f, 1.55f)
    val alphaLevels = floatArrayOf(0.24f, 0.48f, 0.74f, 0.96f)

    for (i in 0 until cloud.count) {
        var nx = cloud.x[i]
        var ny = cloud.y[i]
        var dotAlpha = cloud.alpha[i]
        val layer = cloud.layer[i].toInt().coerceIn(0, 2)

        if (damageScatter > 0.05f && ((i % 7 == 0) || key.bossPhase == BossPhase.SLAIN) && layer >= 1) {
            val ox = nx - 0.5f
            val oy = ny - 0.5f
            val angleSpread = (i * 0.17f)
            nx += ox * damageScatter * 0.28f + cos(angleSpread) * damageScatter * 0.015f
            ny += oy * damageScatter * 0.28f + sin(angleSpread) * damageScatter * 0.015f
            dotAlpha *= (1f - damageScatter * 0.48f)
        }

        val cx = offsetX + nx * drawScale
        val cy = offsetY + ny * drawScale
        if (cx < -4f || cx > w + 4f || cy < -4f || cy > h + 4f) continue

        val finalAlpha = (dotAlpha + contrastLift).coerceIn(0.05f, 1f)
        val alphaBucket = when {
            finalAlpha < 0.35f -> 0
            finalAlpha < 0.60f -> 1
            finalAlpha < 0.85f -> 2
            else -> 3
        }
        buckets[layer][alphaBucket].add(Offset(cx, cy))
    }

    drawScope.draw(
        density = density,
        layoutDirection = layoutDirection,
        canvas = canvas,
        size = Size(w.toFloat(), h.toFloat()),
    ) {
        val baseStrokePx = 1.45.dp.toPx()
        for (l in 0..2) {
            val layerColor = when (l) {
                0 -> baseTone
                1 -> midTone
                else -> hotTone
            }
            val strokeW = baseStrokePx * layerStrokeMult[l]
            for (ab in 0..3) {
                val list = buckets[l][ab]
                if (list.isNotEmpty()) {
                    drawPoints(
                        points = list,
                        pointMode = PointMode.Points,
                        color = layerColor.copy(alpha = (alphaLevels[ab] + contrastLift * 0.5f).coerceIn(0.1f, 1f)),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }

    return bitmap
}

/**
 * High-density cached **Stipple Point Cloud** renderer.
 * - Pre-bakes all ~2,400 points **once** into an offscreen [ImageBitmap] keyed by [StippleCacheKey].
 * - Zero continuous `while (true) { withFrameNanos { ... } }` idle frame churn.
 * - Tap feedback runs exclusively via GPU-composited `graphicsLayer` spring recoil + a finite
 *   transient shock ring `Animatable` that terminates cleanly after 420ms.
 */
@Composable
fun StipplePointCloudCanvas(
    slot: PointCloudSlot,
    palette: DotMatrixPalettePreset,
    progress: Float = 1f,
    brokenSeals: Int = 0,
    bossPhase: BossPhase = BossPhase.DORMANT,
    isDark: Boolean = true,
    accentColor: Color? = null,
    backgroundColor: Color? = null,
    highContrast: Boolean = false,
    reduceMotion: Boolean = false,
    @Suppress("UNUSED_PARAMETER") breathingEnabled: Boolean = false,
    @Suppress("UNUSED_PARAMETER") focusActive: Boolean = false,
    @Suppress("UNUSED_PARAMETER") focusPaused: Boolean = false,
    replayTriggerKey: Long = 0L,
    particleBudget: Int = 2500,
    @Suppress("UNUSED_PARAMETER") onCreakPulse: ((Float) -> Unit)? = null,
    onTapPulse: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val visual = HabitatTheme.visual
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val scope = rememberCoroutineScope()

    val voidBg = backgroundColor ?: if (isDark) VoidDarkBg else VoidLightBg
    val baseTone = palette.baseDark
    val crestTone = when {
        bossPhase == BossPhase.ENRAGED -> visual.crimsonGlowColor
        accentColor != null -> accentColor
        else -> palette.crestDark
    }

    val gpuScale = remember { Animatable(1f) }
    val ringProgress = remember { Animatable(1f) }
    var lastTapNorm by remember { mutableStateOf(Offset(0.5f, 0.5f)) }

    LaunchedEffect(replayTriggerKey, reduceMotion) {
        if (replayTriggerKey > 0L && !reduceMotion) {
            gpuScale.snapTo(0.92f)
            gpuScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(voidBg)
            .pointerInput(onTapPulse, reduceMotion) {
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    lastTapNorm = Offset((offset.x / w).coerceIn(0f, 1f), (offset.y / h).coerceIn(0f, 1f))
                    onTapPulse?.invoke()
                    if (!reduceMotion) {
                        scope.launch {
                            gpuScale.snapTo(0.96f)
                            gpuScale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                            )
                        }
                        scope.launch {
                            ringProgress.snapTo(0f)
                            ringProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                            )
                        }
                    }
                }
            },
    ) {
        val widthPx = with(density) { maxWidth.toPx() }.toInt().coerceAtLeast(32)
        val heightPx = with(density) { maxHeight.toPx() }.toInt().coerceAtLeast(32)
        val cacheKey = remember(
            slot.assetKey,
            widthPx,
            heightPx,
            baseTone.value,
            crestTone.value,
            progress,
            brokenSeals,
            bossPhase,
            highContrast,
            particleBudget,
        ) {
            StippleCacheKey.from(
                slot = slot,
                widthPx = widthPx,
                heightPx = heightPx,
                baseTone = baseTone,
                crestTone = crestTone,
                progress = progress,
                brokenSeals = brokenSeals,
                bossPhase = bossPhase,
                highContrast = highContrast,
                particleBudget = particleBudget,
            )
        }

        val bakedBitmap = remember(cacheKey, density, layoutDirection) {
            bakeStipplePointCloudBitmap(
                slot = slot,
                key = cacheKey,
                density = density,
                layoutDirection = layoutDirection,
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = gpuScale.value
                    scaleX = s
                    scaleY = s
                },
        ) {
            if (size.width <= 1f || size.height <= 1f) return@Canvas
            drawImage(
                image = bakedBitmap,
                dstSize = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)),
            )
            val rp = ringProgress.value
            if (!reduceMotion && rp in 0.001f..0.995f) {
                val center = Offset(lastTapNorm.x * size.width, lastTapNorm.y * size.height)
                val maxR = minOf(size.width, size.height) * 0.42f
                val alpha = (1f - rp) * 0.7f
                drawCircle(
                    color = crestTone.copy(alpha = alpha),
                    radius = (maxR * rp).coerceAtLeast(2f),
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
    }
}

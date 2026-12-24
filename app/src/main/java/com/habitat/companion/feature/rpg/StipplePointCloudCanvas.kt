package com.habitat.companion.feature.rpg

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.ui.state.PointCloudSlot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val VoidDarkBg = Color(0xFF050608)
private val PaperLightBg = Color(0xFFF4F0E8)
private val ObsidianInk = Color(0xFF1A1B1E)
private val BoneIvoryInk = Color(0xFFECE6D8)
private val CoolSilverInk = Color(0xFFB4BAC6)

/**
 * Deterministic offscreen bitmap cache key preserved for Phase 4 compatibility tests
 * and legacy callers.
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
            particleBudget = particleBudget.coerceIn(100, 24_000),
        )
    }
}

private fun resolveEngravingSpec(slot: PointCloudSlot): EngravingSpec = when {
    slot.bossId != null -> EngravingRegistry.specForBoss(slot.bossId)
    slot.focusArtworkId != null -> EngravingRegistry.specForFocusArtwork(slot.focusArtworkId)
    else -> EngravingRegistry.specForAssetKey(slot.assetKey)
}

/**
 * Renders a precomputed [StippleEngravingData] buffer into a crisp polarity-aware [ImageBitmap]
 * with cross-hatching, copperplate archival framing, act-specific corner glyphs, and locked silhouette mode.
 */
private fun bakeEngravingBitmap(
    spec: EngravingSpec,
    engraving: StippleEngravingData,
    key: EngravingCacheKey,
    isDark: Boolean,
    primaryInk: Color,
    secondaryInk: Color,
    accentColor: Color,
    density: Density,
    layoutDirection: LayoutDirection,
): ImageBitmap {
    val w = key.widthPx.coerceAtLeast(48)
    val h = key.heightPx.coerceAtLeast(48)
    val bitmap = ImageBitmap(w, h)
    val canvas = Canvas(bitmap)
    val drawScope = CanvasDrawScope()

    val minDim = min(w, h).toFloat()
    val drawScale = minDim * (if (spec.plateFrameTier >= 3) 0.84f else if (spec.plateFrameTier == 2) 0.87f else 0.90f)
    val offsetX = (w - drawScale) * 0.5f
    val offsetY = (h - drawScale) * 0.5f

    val hpFrac = (key.progressBucket / 20f).coerceIn(0f, 1f)
    val damageScatter = if (key.bossPhase == BossPhase.SLAIN) {
        0.48f
    } else if (!spec.isFocusArtwork && !key.lockedSilhouette) {
        ((1f - hpFrac) * 0.24f + (key.brokenSeals / 4f) * 0.16f).coerceIn(0f, 0.36f)
    } else {
        0f
    }
    val contrastLift = if (key.highContrast) 0.14f else 0f

    val silhouetteVeil = if (key.lockedSilhouette) 0.30f else 1f
    val inkColor = if (key.lockedSilhouette) primaryInk.copy(alpha = 0.55f) else primaryInk
    val contourColor = if (key.lockedSilhouette) primaryInk.copy(alpha = 0.35f) else secondaryInk
    val coreColor = if (key.lockedSilhouette) primaryInk.copy(alpha = 0.28f) else accentColor

    // Bucket dots: [0=ink, 1=contour, 2=accent] x [4 alpha bands]
    val dotBuckets = Array(3) { Array(4) { ArrayList<Offset>(engraving.count / 10 + 16) } }
    val alphaLevels = floatArrayOf(0.24f, 0.48f, 0.74f, 0.95f)
    val sizeMult = floatArrayOf(0.88f, 1.18f, 1.42f)

    for (i in 0 until engraving.count) {
        var nx = engraving.x[i]
        var ny = engraving.y[i]
        var tone = engraving.tone[i]
        val flag = engraving.flags[i].toInt()
        val isAccent = (flag and 1) != 0
        val isContour = (flag and 2) != 0

        if (damageScatter > 0.04f && (i % 9 == 0 || key.bossPhase == BossPhase.SLAIN) && !isContour) {
            val ox = nx - 0.5f
            val oy = ny - 0.5f
            val a = i * 0.19f
            nx += ox * damageScatter * 0.24f + cos(a) * damageScatter * 0.014f
            ny += oy * damageScatter * 0.24f + sin(a) * damageScatter * 0.014f
            tone *= (1f - damageScatter * 0.42f)
        }

        val cx = offsetX + nx * drawScale
        val cy = offsetY + ny * drawScale
        if (cx < -3f || cx > w + 3f || cy < -3f || cy > h + 3f) continue

        val effTone = ((tone * silhouetteVeil) + contrastLift).coerceIn(0.06f, 1f)
        val alphaIdx = when {
            effTone < 0.34f -> 0
            effTone < 0.58f -> 1
            effTone < 0.82f -> 2
            else -> 3
        }
        val groupIdx = when {
            isAccent -> 2
            isContour -> 1
            else -> 0
        }
        dotBuckets[groupIdx][alphaIdx].add(Offset(cx, cy))
    }

    drawScope.draw(
        density = density,
        layoutDirection = layoutDirection,
        canvas = canvas,
        size = Size(w.toFloat(), h.toFloat()),
    ) {
        val lodScale = when (key.lod) {
            EngravingLod.THUMB -> 1.10f
            EngravingLod.HALF_SCREEN -> 0.96f
            EngravingLod.FULL_SCREEN -> 0.84f
        }
        val baseStrokePx = (minDim / 340f).coerceIn(0.85f, 2.35f) * lodScale

        // Archival plate borders + Act corner glyphs (omitted for full-bleed Focus stage)
        if (!spec.isFocusArtwork) {
            drawArchivalPlateFrame(
                w = w.toFloat(),
                h = h.toFloat(),
                quarter = spec.quarter,
                frameTier = spec.plateFrameTier,
                ink = inkColor,
                accent = coreColor,
                isDark = isDark,
                locked = key.lockedSilhouette,
            )
        }

        // Cross-hatch strokes in deepest shadows for museum-grade engraving depth
        if (engraving.hatchCount > 0) {
            val hatchAlpha = (if (isDark) 0.24f else 0.28f) * silhouetteVeil
            val hatchColor = inkColor.copy(alpha = hatchAlpha)
            val hatchWidth = (baseStrokePx * 0.62f).coerceAtLeast(0.6f)
            val hatchStep = if (key.lod == EngravingLod.THUMB) 2 else 1
            var hi = 0
            while (hi < engraving.hatchCount) {
                val x1 = offsetX + engraving.hatchX1[hi] * drawScale
                val y1 = offsetY + engraving.hatchY1[hi] * drawScale
                val x2 = offsetX + engraving.hatchX2[hi] * drawScale
                val y2 = offsetY + engraving.hatchY2[hi] * drawScale
                drawLine(
                    color = hatchColor,
                    start = Offset(x1, y1),
                    end = Offset(x2, y2),
                    strokeWidth = hatchWidth,
                    cap = StrokeCap.Round,
                )
                hi += hatchStep
            }
        }

        // Weighted stipple dots
        for (g in 0..2) {
            val baseColor = when (g) {
                0 -> inkColor
                1 -> contourColor
                else -> coreColor
            }
            val strokeW = baseStrokePx * sizeMult[g]
            for (ab in 0..3) {
                val list = dotBuckets[g][ab]
                if (list.isNotEmpty()) {
                    val alpha = (alphaLevels[ab] * (if (isDark) 0.94f else 0.98f) + contrastLift * 0.4f)
                        .coerceIn(0.08f, 1f)
                    drawPoints(
                        points = list,
                        pointMode = PointMode.Points,
                        color = baseColor.copy(alpha = alpha),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        // Locked Codex veil overlay (subtle geometric eclipse band)
        if (key.lockedSilhouette) {
            val bandAlpha = if (isDark) 0.22f else 0.14f
            drawRect(
                color = (if (isDark) VoidDarkBg else PaperLightBg).copy(alpha = bandAlpha),
                size = Size(w.toFloat(), h.toFloat()),
            )
        }
    }

    return bitmap
}

private fun DrawScope.drawArchivalPlateFrame(
    w: Float,
    h: Float,
    quarter: Int,
    frameTier: Int,
    ink: Color,
    accent: Color,
    isDark: Boolean,
    locked: Boolean,
) {
    val pad = (min(w, h) * 0.055f).coerceIn(6f, 26f)
    val radius = (min(w, h) * 0.5f - pad).coerceAtLeast(16f)
    val center = Offset(w * 0.5f, h * 0.5f)
    val frameAlpha = when {
        locked -> 0.16f
        frameTier >= 3 -> 0.54f
        frameTier == 2 -> 0.42f
        else -> 0.22f
    }
    val outerStroke = (min(w, h) * 0.0032f).coerceIn(0.8f, 2.0f)
    val innerStroke = (outerStroke * 0.72f).coerceAtLeast(0.6f)
    val primaryFrameColor = if (frameTier >= 2 && !locked) accent.copy(alpha = frameAlpha) else ink.copy(alpha = frameAlpha)

    // Concentric hairline ring 1 (all bosses)
    drawCircle(
        color = primaryFrameColor,
        radius = radius,
        center = center,
        style = Stroke(width = outerStroke),
    )

    // Ring 2 (Quarter Finales: Weeks 13, 26, 39 + Year Finale 52)
    if (frameTier >= 2) {
        val gap = (min(w, h) * 0.022f).coerceIn(4f, 14f)
        drawRoundRect(
            color = ink.copy(alpha = if (locked) 0.14f else if (isDark) 0.36f else 0.40f),
            topLeft = Offset(pad + gap, pad + gap),
            size = Size(w - (pad + gap) * 2f, h - (pad + gap) * 2f),
            cornerRadius = CornerRadius(2f, 2f),
            style = Stroke(width = innerStroke),
        )
    }

    // Ring 3 (Year-End Finale: Week 52 Sovereign)
    if (frameTier >= 3) {
        val gap2 = (min(w, h) * 0.042f).coerceIn(8f, 26f)
        drawRoundRect(
            color = accent.copy(alpha = if (locked) 0.16f else 0.50f),
            topLeft = Offset(pad + gap2, pad + gap2),
            size = Size(w - (pad + gap2) * 2f, h - (pad + gap2) * 2f),
            cornerRadius = CornerRadius(2f, 2f),
            style = Stroke(width = innerStroke),
        )
    }

    // Act-specific corner glyphs
    val glyphColor = if (locked) ink.copy(alpha = 0.22f) else accent.copy(alpha = 0.55f)
    val arm = (min(w, h) * 0.055f).coerceIn(6f, 28f)
    val corners = listOf(
        Offset(pad, pad) to Offset(1f, 1f),
        Offset(w - pad, pad) to Offset(-1f, 1f),
        Offset(pad, h - pad) to Offset(1f, -1f),
        Offset(w - pad, h - pad) to Offset(-1f, -1f),
    )
    corners.forEach { (pt, dir) ->
        when (quarter) {
            1 -> {
                // Q1 Sunken Watch: wave/depth ticks
                drawLine(glyphColor, pt + Offset(dir.x * 2f, dir.y * arm * 0.45f), pt + Offset(dir.x * arm, dir.y * arm * 0.45f), innerStroke)
                drawLine(glyphColor, pt + Offset(dir.x * 2f, dir.y * arm * 0.72f), pt + Offset(dir.x * arm * 0.65f, dir.y * arm * 0.72f), innerStroke)
            }
            2 -> {
                // Q2 Iron Quarry: bracket rivets
                drawCircle(glyphColor, radius = (outerStroke * 1.45f).coerceIn(1.6f, 3.8f), center = pt + Offset(dir.x * arm * 0.35f, dir.y * arm * 0.35f))
                drawLine(glyphColor, pt, pt + Offset(dir.x * arm * 0.75f, 0f), outerStroke)
                drawLine(glyphColor, pt, pt + Offset(0f, dir.y * arm * 0.75f), outerStroke)
            }
            3 -> {
                // Q3 Pale Observatory: degree calibration ticks
                val d = arm * 0.55f
                drawLine(glyphColor, pt + Offset(dir.x * d, 0f), pt + Offset(dir.x * d, dir.y * d * 0.4f), innerStroke)
                drawLine(glyphColor, pt + Offset(0f, dir.y * d), pt + Offset(dir.x * d * 0.4f, dir.y * d), innerStroke)
                drawLine(glyphColor, pt + Offset(dir.x * 2f, dir.y * 2f), pt + Offset(dir.x * d * 0.65f, dir.y * d * 0.65f), innerStroke)
            }
            else -> {
                // Q4 Black Archive: folio margin rules
                val m = arm * 0.42f
                drawLine(glyphColor, pt + Offset(dir.x * m, dir.y * 2f), pt + Offset(dir.x * m, dir.y * arm * 0.9f), innerStroke)
                drawLine(glyphColor, pt + Offset(dir.x * 2f, dir.y * m), pt + Offset(dir.x * arm * 0.9f, dir.y * m), innerStroke)
            }
        }
    }
}

/**
 * Prefetches a [EngravingLod.THUMB] bitmap off-thread into [EngravingBitmapCache]
 * so `Prev / Next` swiping inside the `FULL_SCREEN` gallery renders neighbors instantaneously.
 */
suspend fun prefetchEngravingThumbnail(
    assetKey: String,
    widthPx: Int,
    heightPx: Int,
    isDark: Boolean,
    accentHex: Long,
    density: Density,
    layoutDirection: LayoutDirection,
    lockedSilhouette: Boolean = false,
) {
    val safeW = widthPx.coerceIn(64, 512)
    val safeH = heightPx.coerceIn(64, 512)
    val paletteKey = "${if (isDark) "D" else "L"}_${accentHex.toString(16)}"
    val key = EngravingCacheKey(
        assetKey = assetKey,
        lod = EngravingLod.THUMB,
        widthPx = safeW,
        heightPx = safeH,
        paletteKey = paletteKey,
        progressBucket = 20,
        brokenSeals = 0,
        bossPhase = BossPhase.DORMANT,
        highContrast = false,
        lockedSilhouette = lockedSilhouette,
    )
    if (EngravingBitmapCache.get(key) != null) return
    withContext(Dispatchers.Default) {
        val spec = EngravingRegistry.specForAssetKey(assetKey)
        val engraving = EngravingMaskEngine.rasterizeStipple(
            spec = spec,
            targetDots = EngravingLod.THUMB.targetDots,
            maskSize = EngravingLod.THUMB.maskSize,
        )
        val primaryInk = if (isDark) BoneIvoryInk else ObsidianInk
        val secondaryInk = if (isDark) CoolSilverInk else ObsidianInk.copy(alpha = 0.85f)
        val accent = Color(accentHex)
        val bmp = bakeEngravingBitmap(
            spec = spec,
            engraving = engraving,
            key = key,
            isDark = isDark,
            primaryInk = primaryInk,
            secondaryInk = secondaryInk,
            accentColor = accent,
            density = density,
            layoutDirection = layoutDirection,
        )
        EngravingBitmapCache.put(key, bmp)
    }
}

/**
 * Next-gen cached **Two-Stage Stipple Engraving** renderer.
 * - Stage A + B bake off-thread on `Dispatchers.Default` into [EngravingBitmapCache] (`2 / 4 / 16` LRU).
 * - Immediately paints the best cached lower-LOD fallback while higher-LOD (`HALF_SCREEN`/`FULL_SCREEN`) bakes,
 *   then smoothly cross-fades once ready.
 * - Polarity-aware: `PAPER` light uses museum copperplate charcoal/obsidian ink on warm ivory paper;
 *   `Abyssal Mode` dark uses luminous bone-ivory/silver ink on pure obsidian.
 * - GPU-only `graphicsLayer` tap feedback (spring recoil, transient flash, expanding shockwave) with zero dot mutation.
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
    breathingEnabled: Boolean = false,
    @Suppress("UNUSED_PARAMETER") focusActive: Boolean = false,
    @Suppress("UNUSED_PARAMETER") focusPaused: Boolean = false,
    replayTriggerKey: Long = 0L,
    particleBudget: Int = 4500,
    lod: EngravingLod = EngravingLod.THUMB,
    lockedSilhouette: Boolean = false,
    @Suppress("UNUSED_PARAMETER") onCreakPulse: ((Float) -> Unit)? = null,
    onTapPulse: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val visual = HabitatTheme.visual
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val scope = rememberCoroutineScope()

    val spec = remember(slot.assetKey, slot.bossId, slot.focusArtworkId) {
        resolveEngravingSpec(slot)
    }
    val plateBg = backgroundColor ?: if (isDark) VoidDarkBg else PaperLightBg
    val primaryInk = if (isDark) lerp(BoneIvoryInk, palette.baseDark, 0.25f) else ObsidianInk
    val secondaryInk = if (isDark) CoolSilverInk else ObsidianInk.copy(alpha = 0.86f)
    val effectiveAccent = when {
        bossPhase == BossPhase.ENRAGED && !lockedSilhouette -> visual.crimsonGlowColor
        accentColor != null -> accentColor
        !spec.isFocusArtwork -> Color(EngravingRegistry.actAccentHex(spec.quarter, isDark))
        isDark -> palette.crestDark
        else -> palette.crestLight
    }
    val paletteKey = remember(isDark, primaryInk.value, effectiveAccent.value, highContrast) {
        "${if (isDark) "D" else "L"}_${primaryInk.value.toString(16)}_${effectiveAccent.value.toString(16)}_${if (highContrast) "H" else "N"}"
    }

    val gpuScale = remember { Animatable(1f) }
    val ringProgress = remember { Animatable(1f) }
    val flashAlpha = remember { Animatable(0f) }
    var lastTapNorm by remember { mutableStateOf(Offset(0.5f, 0.5f)) }

    // Optional ultra-subtle GPU-only idle breathing (paused when reduceMotion is true)
    val breatheScale = if (breathingEnabled && !reduceMotion && !lockedSilhouette) {
        val transition = rememberInfiniteTransition(label = "engraving_breathe")
        val value by transition.animateFloat(
            initialValue = 0.992f,
            targetValue = 1.008f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4_200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "breathe_scale",
        )
        value
    } else {
        1f
    }

    LaunchedEffect(replayTriggerKey, reduceMotion) {
        if (replayTriggerKey > 0L && !reduceMotion) {
            gpuScale.snapTo(0.94f)
            gpuScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(plateBg)
            .let { base ->
                if (onTapPulse != null) {
                    base.pointerInput(onTapPulse, reduceMotion) {
                        detectTapGestures { offset ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            lastTapNorm = Offset((offset.x / w).coerceIn(0f, 1f), (offset.y / h).coerceIn(0f, 1f))
                            onTapPulse()
                            if (!reduceMotion) {
                                scope.launch {
                                    gpuScale.snapTo(0.965f)
                                    gpuScale.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium,
                                        ),
                                    )
                                }
                                scope.launch {
                                    ringProgress.snapTo(0f)
                                    ringProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                                    )
                                }
                                scope.launch {
                                    flashAlpha.snapTo(0.18f)
                                    flashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 220))
                                }
                            }
                        }
                    }
                } else {
                    base
                }
            },
    ) {
        val rawW = with(density) { maxWidth.toPx() }.toInt().coerceAtLeast(48)
        val rawH = with(density) { maxHeight.toPx() }.toInt().coerceAtLeast(48)
        val maxSide = when (lod) {
            EngravingLod.THUMB -> 512
            EngravingLod.HALF_SCREEN -> 960
            EngravingLod.FULL_SCREEN -> 1440
        }
        val scaleDown = min(1f, maxSide.toFloat() / maxOf(rawW, rawH).toFloat())
        val bakeW = (rawW * scaleDown).toInt().coerceAtLeast(48)
        val bakeH = (rawH * scaleDown).toInt().coerceAtLeast(48)

        val progressBucket = (progress.coerceIn(0f, 1f) * 20f).toInt()
        val cacheKey = remember(
            slot.assetKey,
            lod,
            bakeW,
            bakeH,
            paletteKey,
            progressBucket,
            brokenSeals,
            bossPhase,
            highContrast,
            lockedSilhouette,
        ) {
            EngravingCacheKey(
                assetKey = slot.assetKey,
                lod = lod,
                widthPx = bakeW,
                heightPx = bakeH,
                paletteKey = paletteKey,
                progressBucket = progressBucket,
                brokenSeals = brokenSeals.coerceIn(0, 8),
                bossPhase = bossPhase,
                highContrast = highContrast,
                lockedSilhouette = lockedSilhouette,
            )
        }

        val effectiveTargetDots = when (lod) {
            EngravingLod.THUMB -> maxOf(EngravingLod.THUMB.targetDots, particleBudget.coerceAtMost(6_500))
            EngravingLod.HALF_SCREEN -> EngravingLod.HALF_SCREEN.targetDots
            EngravingLod.FULL_SCREEN -> EngravingLod.FULL_SCREEN.targetDots
        }

        var displayedBitmap by remember(cacheKey) {
            mutableStateOf<ImageBitmap?>(
                EngravingBitmapCache.get(cacheKey)
                    ?: EngravingBitmapCache.bestAvailableFallback(
                        assetKey = slot.assetKey,
                        paletteKey = paletteKey,
                        lockedSilhouette = lockedSilhouette,
                        preferredLod = lod,
                    ),
            )
        }
        var previousBitmap by remember(slot.assetKey, paletteKey, lockedSilhouette) {
            mutableStateOf<ImageBitmap?>(null)
        }
        val crossFade = remember(cacheKey) {
            Animatable(if (EngravingBitmapCache.get(cacheKey) != null) 1f else 0.72f)
        }

        LaunchedEffect(cacheKey, density, layoutDirection) {
            val cached = EngravingBitmapCache.get(cacheKey)
            if (cached != null) {
                displayedBitmap = cached
                previousBitmap = null
                crossFade.snapTo(1f)
                return@LaunchedEffect
            }
            val baked = withContext(Dispatchers.Default) {
                val engraving = EngravingMaskEngine.rasterizeStipple(
                    spec = spec,
                    targetDots = effectiveTargetDots,
                    maskSize = lod.maskSize,
                )
                bakeEngravingBitmap(
                    spec = spec,
                    engraving = engraving,
                    key = cacheKey,
                    isDark = isDark,
                    primaryInk = primaryInk,
                    secondaryInk = secondaryInk,
                    accentColor = effectiveAccent,
                    density = density,
                    layoutDirection = layoutDirection,
                )
            }
            EngravingBitmapCache.put(cacheKey, baked)
            previousBitmap = displayedBitmap
            displayedBitmap = baked
            if (!reduceMotion && previousBitmap != null) {
                crossFade.snapTo(0f)
                crossFade.animateTo(1f, animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
            } else {
                crossFade.snapTo(1f)
            }
            previousBitmap = null
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = gpuScale.value * breatheScale
                    scaleX = s
                    scaleY = s
                },
        ) {
            if (size.width <= 1f || size.height <= 1f) return@Canvas
            val (dstOff, dstSz) = computeSquareFitPlacement(size.width.toInt(), size.height.toInt())
            val prev = previousBitmap
            val curr = displayedBitmap
            val fade = crossFade.value.coerceIn(0f, 1f)
            if (prev != null && fade < 0.99f) {
                drawImage(image = prev, dstOffset = dstOff, dstSize = dstSz, alpha = 1f - fade)
            }
            if (curr != null) {
                drawImage(image = curr, dstOffset = dstOff, dstSize = dstSz, alpha = if (prev != null) fade else 1f)
            }
            val fa = flashAlpha.value
            if (!reduceMotion && fa > 0.005f) {
                drawRect(color = effectiveAccent.copy(alpha = fa))
            }
            val rp = ringProgress.value
            if (!reduceMotion && rp in 0.001f..0.995f) {
                val center = Offset(lastTapNorm.x * size.width, lastTapNorm.y * size.height)
                val maxR = min(size.width, size.height) * 0.42f
                drawCircle(
                    color = effectiveAccent.copy(alpha = (1f - rp) * 0.65f),
                    radius = (maxR * rp).coerceAtLeast(2f),
                    center = center,
                    style = Stroke(width = 1.8.dp.toPx()),
                )
            }
        }
    }
}

/** Convenience helper exposing archival label text (`WEEK XII · Q1`) for plates and accessibility. */
fun engravingPlateCaption(assetKey: String): String {
    val entry = BossCatalog.findById(assetKey) ?: return ""
    return "WEEK ${BossCatalog.toRomanNumeral(entry.weekNumber)} · Q${entry.family.quarter}"
}

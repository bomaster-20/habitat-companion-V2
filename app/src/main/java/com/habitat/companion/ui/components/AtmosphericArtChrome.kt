package com.habitat.companion.ui.components

import android.annotation.SuppressLint
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val OptionalDrawableCache = ConcurrentHashMap<String, Int>()
private val NonAssetKeyRegex = Regex("[^a-z0-9_]")

/**
 * Resolves an optional high-detail WebP/PNG drawable placed in `res/drawable-nodpi/` (or
 * `res/drawable/`) by exact resource key so updated artwork drops straight in with zero code
 * changes. Returns `null` when no bundled bitmap exists yet, keeping procedural fallback active.
 */
@SuppressLint("DiscouragedApi")
@DrawableRes
@Composable
fun rememberOptionalArtworkResId(assetKey: String): Int? {
    val packageName = LocalContext.current.packageName
    val resources = LocalResources.current
    return remember(resources, packageName, assetKey) {
        val sanitized = assetKey.lowercase().replace(NonAssetKeyRegex, "_")
        val cached = OptionalDrawableCache[sanitized]
        val resolvedId = cached ?: resources
            .getIdentifier(sanitized, "drawable", packageName)
            .also { OptionalDrawableCache[sanitized] = it }
        resolvedId.takeIf { it != 0 }
    }
}

/**
 * Draws crisp, minimal carved corner filigree (hairline L-brackets + subtle serif diamond ticks)
 * using `drawWithCache` so there are zero per-frame allocations.
 */
fun Modifier.carvedCornerFiligree(
    color: Color,
    enabled: Boolean = true,
    cornerLengthDp: Dp = 14.dp,
    insetDp: Dp = 6.dp,
    strokeDp: Dp = 0.85.dp,
    showDiamonds: Boolean = true,
): Modifier = if (!enabled || color.alpha <= 0.001f) {
    this
} else {
    this.drawWithCache {
        val inset = insetDp.toPx()
        val rawLen = cornerLengthDp.toPx()
        val stroke = strokeDp.toPx()
        val diamondR = (stroke * 2.1f).coerceAtLeast(1.8.dp.toPx())
        val secondaryColor = color.copy(alpha = (color.alpha * 0.42f).coerceIn(0f, 1f))
        val path = Path()
        onDrawWithContent {
            drawContent()
            val w = size.width
            val h = size.height
            if (w <= inset * 2f + 4f || h <= inset * 2f + 4f) return@onDrawWithContent
            val len = rawLen.coerceAtMost(min(w, h) * 0.22f)

            // Top-left L
            drawLine(color, Offset(inset, inset), Offset(inset + len, inset), stroke, StrokeCap.Square)
            drawLine(color, Offset(inset, inset), Offset(inset, inset + len), stroke, StrokeCap.Square)
            // Top-right L
            drawLine(color, Offset(w - inset, inset), Offset(w - inset - len, inset), stroke, StrokeCap.Square)
            drawLine(color, Offset(w - inset, inset), Offset(w - inset, inset + len), stroke, StrokeCap.Square)
            // Bottom-left L
            drawLine(color, Offset(inset, h - inset), Offset(inset + len, h - inset), stroke, StrokeCap.Square)
            drawLine(color, Offset(inset, h - inset), Offset(inset, h - inset - len), stroke, StrokeCap.Square)
            // Bottom-right L
            drawLine(color, Offset(w - inset, h - inset), Offset(w - inset - len, h - inset), stroke, StrokeCap.Square)
            drawLine(color, Offset(w - inset, h - inset), Offset(w - inset, h - inset - len), stroke, StrokeCap.Square)

            // Subtle inset hairline miter accent on each corner
            val innerOffset = inset + 3.dp.toPx()
            val tickLen = (len * 0.42f).coerceAtLeast(4f)
            if (w > innerOffset * 2f + tickLen * 2f && h > innerOffset * 2f + tickLen * 2f) {
                drawLine(secondaryColor, Offset(innerOffset, innerOffset), Offset(innerOffset + tickLen, innerOffset), stroke * 0.7f, StrokeCap.Square)
                drawLine(secondaryColor, Offset(w - innerOffset, innerOffset), Offset(w - innerOffset - tickLen, innerOffset), stroke * 0.7f, StrokeCap.Square)
                drawLine(secondaryColor, Offset(innerOffset, h - innerOffset), Offset(innerOffset + tickLen, h - innerOffset), stroke * 0.7f, StrokeCap.Square)
                drawLine(secondaryColor, Offset(w - innerOffset, h - innerOffset), Offset(w - innerOffset - tickLen, h - innerOffset), stroke * 0.7f, StrokeCap.Square)
            }

            if (showDiamonds && min(w, h) >= 120.dp.toPx()) {
                val midX = w * 0.5f
                val r = diamondR
                // Top center tiny carved diamond
                path.reset()
                path.moveTo(midX, inset - r * 0.7f)
                path.lineTo(midX + r, inset)
                path.lineTo(midX, inset + r * 0.7f)
                path.lineTo(midX - r, inset)
                path.close()
                drawPath(path, color = color.copy(alpha = (color.alpha * 0.72f).coerceIn(0f, 1f)))
                drawLine(
                    color = secondaryColor,
                    start = Offset(inset + len + 6.dp.toPx(), inset),
                    end = Offset((midX - r - 6.dp.toPx()).coerceAtLeast(inset + len + 6.dp.toPx()), inset),
                    strokeWidth = stroke * 0.65f,
                )
                drawLine(
                    color = secondaryColor,
                    start = Offset((midX + r + 6.dp.toPx()).coerceAtMost(w - inset - len - 6.dp.toPx()), inset),
                    end = Offset(w - inset - len - 6.dp.toPx(), inset),
                    strokeWidth = stroke * 0.65f,
                )
            }
        }
    }
}

/**
 * Refined ornamental horizontal divider with tapered gradient wings and a small carved diamond center.
 */
@Composable
fun EngravedHairlineDivider(
    color: Color,
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.layout.Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(9.dp)
            .drawWithCache {
                val midX = size.width * 0.5f
                val midY = size.height * 0.5f
                val gap = 7.dp.toPx()
                val r = 2.6.dp.toPx()
                val stroke = 0.75.dp.toPx()
                val wingColor = color.copy(alpha = 0.52f)
                val diamondColor = color.copy(alpha = 0.75f)
                val leftBrush = if (midX - gap > 0f) {
                    Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, wingColor),
                        startX = 0f,
                        endX = midX - gap,
                    )
                } else {
                    null
                }
                val rightBrush = if (midX - gap > 0f) {
                    Brush.horizontalGradient(
                        colors = listOf(wingColor, Color.Transparent),
                        startX = midX + gap,
                        endX = size.width,
                    )
                } else {
                    null
                }
                val diamond = Path().apply {
                    moveTo(midX, midY - r)
                    lineTo(midX + r * 1.2f, midY)
                    lineTo(midX, midY + r)
                    lineTo(midX - r * 1.2f, midY)
                    close()
                }
                onDrawBehind {
                    if (leftBrush != null && rightBrush != null) {
                        drawLine(leftBrush, Offset(0f, midY), Offset(midX - gap, midY), strokeWidth = stroke)
                        drawLine(rightBrush, Offset(midX + gap, midY), Offset(size.width, midY), strokeWidth = stroke)
                    }
                    drawPath(diamond, color = diamondColor)
                }
            },
    )
}

/**
 * Monumental edge-to-edge artwork stage supporting both drop-in WebP/PNG assets in
 * `res/drawable-nodpi/` (rendered with `ContentScale.Crop`) and existing procedural Canvas artwork.
 *
 * Adds:
 * - Subtle slow ambient breathing/drift & optional scroll-driven vertical parallax (respects `reduceMotion`)
 * - Top vignette + deep bottom gradient fade matching `scrimColor` across all 8 ThemePresets
 * - Restrained radial accent glow (never loud neon)
 * - Carved minimal hairline border & corner filigree
 */
@Composable
fun MonumentalArtworkFrame(
    assetKey: String,
    contentDescription: String?,
    scrimColor: Color,
    accentColor: Color,
    filigreeColor: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    topVignetteAlpha: Float = 0.62f,
    bottomFadeAlpha: Float = 0.96f,
    accentGlowAlpha: Float = 0.14f,
    showCornerFiligree: Boolean = true,
    showTopDiamond: Boolean = true,
    reduceMotion: Boolean = false,
    breathingEnabled: Boolean = true,
    parallaxOffsetProvider: (() -> Float)? = null,
    backgroundColor: Color = scrimColor,
    proceduralFallback: @Composable BoxScope.() -> Unit,
    overlayContent: @Composable BoxScope.() -> Unit = {},
) {
    val optionalResId = rememberOptionalArtworkResId(assetKey)
    val animateDrift = breathingEnabled && !reduceMotion

    val driftProgress by if (animateDrift) {
        val transition = rememberInfiniteTransition(label = "monumental_art_drift")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "drift_phase",
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor, shape),
    ) {
        // Layer 1: Edge-to-edge artwork (drop-in high-detail drawable or procedural Canvas)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val parallaxY = parallaxOffsetProvider?.invoke()?.coerceIn(-48f, 48f) ?: 0f
                    if (animateDrift) {
                        val theta = driftProgress * 2f * PI.toFloat()
                        val breathScale = 1.03f + 0.022f * (0.5f + 0.5f * sin(theta))
                        val driftY = cos(theta) * 5.dp.toPx()
                        scaleX = breathScale
                        scaleY = breathScale
                        translationY = driftY + parallaxY
                    } else {
                        scaleX = 1f
                        scaleY = 1f
                        translationY = parallaxY
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (optionalResId != null) {
                Image(
                    painter = painterResource(id = optionalResId),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                proceduralFallback()
            }
        }

        // Layer 2: Restrained radial accent atmosphere (no loud neon)
        if (accentGlowAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = accentGlowAlpha),
                                accentColor.copy(alpha = accentGlowAlpha * 0.25f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.36f),
                            radius = maxOf(size.width, size.height) * 0.62f,
                        )
                        onDrawBehind { drawRect(brush) }
                    },
            )
        }

        // Layer 3: Refined atmospheric top vignette + deep bottom surface fade
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val topBrush = Brush.verticalGradient(
                        0.0f to scrimColor.copy(alpha = topVignetteAlpha),
                        0.32f to scrimColor.copy(alpha = topVignetteAlpha * 0.22f),
                        0.50f to Color.Transparent,
                    )
                    val bottomBrush = Brush.verticalGradient(
                        0.42f to Color.Transparent,
                        0.72f to scrimColor.copy(alpha = bottomFadeAlpha * 0.62f),
                        0.90f to scrimColor.copy(alpha = bottomFadeAlpha * 0.90f),
                        1.0f to scrimColor.copy(alpha = bottomFadeAlpha),
                    )
                    val edgeBrush = Brush.horizontalGradient(
                        0.0f to scrimColor.copy(alpha = 0.28f),
                        0.12f to Color.Transparent,
                        0.88f to Color.Transparent,
                        1.0f to scrimColor.copy(alpha = 0.28f),
                    )
                    onDrawBehind {
                        drawRect(topBrush)
                        drawRect(edgeBrush)
                        drawRect(bottomBrush)
                    }
                },
        )

        // Layer 4: Minimal carved hairline frame & delicate corner filigree
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pixelBorder(shape = shape, color = filigreeColor.copy(alpha = 0.24f), widthDp = 0.75.dp)
                .carvedCornerFiligree(
                    color = filigreeColor.copy(alpha = 0.58f),
                    enabled = showCornerFiligree,
                    cornerLengthDp = 16.dp,
                    insetDp = 8.dp,
                    strokeDp = 0.85.dp,
                    showDiamonds = showTopDiamond,
                ),
        )

        // Layer 5: Crisp overlaid titles, badges, and controls
        overlayContent()
    }
}

private const val DUST_PARTICLE_COUNT = 22

/**
 * Ultra-subtle, lightweight drifting fog/dust particles rendered behind UI chrome.
 * Uses flat primitive FloatArrays and only 22 particles (+ 2 faint fog wisps) for silky 60/120Hz.
 */
@Composable
fun AmbientDustParticlesCanvas(
    tintColor: Color,
    fogColor: Color,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
) {
    val particles = remember {
        val seedX = FloatArray(DUST_PARTICLE_COUNT)
        val seedY = FloatArray(DUST_PARTICLE_COUNT)
        val speedY = FloatArray(DUST_PARTICLE_COUNT)
        val driftAmp = FloatArray(DUST_PARTICLE_COUNT)
        val driftPhase = FloatArray(DUST_PARTICLE_COUNT)
        val radiusDp = FloatArray(DUST_PARTICLE_COUNT)
        val baseAlpha = FloatArray(DUST_PARTICLE_COUNT)
        var s = 0x5EED_4C19L
        fun nextF(): Float {
            s = (s * 6364136223846793005L + 1442695040888963407L)
            return ((s ushr 40).toLong() and 0xFFFFFFL).toFloat() / 0x1000000.toFloat()
        }
        for (i in 0 until DUST_PARTICLE_COUNT) {
            seedX[i] = nextF()
            seedY[i] = nextF()
            speedY[i] = 0.012f + nextF() * 0.024f
            driftAmp[i] = 0.014f + nextF() * 0.026f
            driftPhase[i] = nextF() * 2f * PI.toFloat()
            radiusDp[i] = 0.9f + nextF() * 1.45f
            baseAlpha[i] = 0.08f + nextF() * 0.16f
        }
        DustFieldData(seedX, seedY, speedY, driftAmp, driftPhase, radiusDp, baseAlpha)
    }

    val phase by if (!reduceMotion) {
        val transition = rememberInfiniteTransition(label = "ambient_dust_drift")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 32_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "dust_t",
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0.24f) }
    }

    val scale = intensity.coerceIn(0.2f, 1.6f)
    val fog1Colors = remember(fogColor, scale) {
        listOf(fogColor.copy(alpha = 0.048f * scale), Color.Transparent)
    }
    val fog2Colors = remember(tintColor, scale) {
        listOf(tintColor.copy(alpha = 0.036f * scale), Color.Transparent)
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val w = size.width
        val h = size.height
        val angle = phase * 2f * PI.toFloat()
        val densityPx = density

        // Two ultra-faint slow-drifting atmospheric fog banks
        val fog1Radius = min(w, h) * 0.72f
        val fog1Center = Offset(
            x = w * (0.28f + 0.14f * sin(angle)),
            y = h * (0.22f + 0.05f * cos(angle)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = fog1Colors,
                center = fog1Center,
                radius = fog1Radius,
            ),
            radius = fog1Radius,
            center = fog1Center,
        )

        val fog2Radius = min(w, h) * 0.65f
        val fog2Center = Offset(
            x = w * (0.76f - 0.12f * cos(angle)),
            y = h * (0.78f - 0.06f * sin(angle)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = fog2Colors,
                center = fog2Center,
                radius = fog2Radius,
            ),
            radius = fog2Radius,
            center = fog2Center,
        )

        // Low-count softly rising dust motes
        for (i in 0 until DUST_PARTICLE_COUNT) {
            val yRaw = (particles.seedY[i] - phase * particles.speedY[i] * 28f) % 1f
            val ny = if (yRaw < 0f) yRaw + 1f else yRaw
            val nx = (particles.seedX[i] + sin(angle + particles.driftPhase[i]) * particles.driftAmp[i]).coerceIn(0.01f, 0.99f)
            val twinkle = 0.65f + 0.35f * sin(angle * 2f + particles.driftPhase[i] * 1.7f)
            val edgeFade = (min(ny, 1f - ny) * 6f).coerceIn(0f, 1f)
            val a = (particles.baseAlpha[i] * twinkle * edgeFade * scale).coerceIn(0f, 0.30f)
            if (a <= 0.01f) continue
            drawCircle(
                color = tintColor.copy(alpha = a),
                radius = particles.radiusDp[i] * densityPx,
                center = Offset(nx * w, ny * h),
            )
        }
    }
}

private class DustFieldData(
    val seedX: FloatArray,
    val seedY: FloatArray,
    val speedY: FloatArray,
    val driftAmp: FloatArray,
    val driftPhase: FloatArray,
    val radiusDp: FloatArray,
    val baseAlpha: FloatArray,
)

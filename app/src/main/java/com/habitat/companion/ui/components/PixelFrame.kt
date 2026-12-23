package com.habitat.companion.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.state.BorderContrast
import com.habitat.companion.ui.state.BorderScope
import com.habitat.companion.ui.state.CornerStyle
import com.habitat.companion.ui.state.FrameConfig
import com.habitat.companion.ui.state.FrameSourceMode
import com.habitat.companion.ui.state.ThemeTone
import kotlin.math.min

val LocalFrameConfig = staticCompositionLocalOf { FrameConfig() }

fun resolveEffectiveFrameConfig(
    manual: FrameConfig,
    sourceMode: FrameSourceMode,
    tone: ThemeTone,
): FrameConfig = when {
    sourceMode == FrameSourceMode.FOLLOW_THEME && tone == ThemeTone.ABYSSAL_ARCHIVE -> manual.copy(
        cornerStyle = CornerStyle.SHARP_SQUARE,
        borderWidthDp = manual.borderWidthDp.coerceAtLeast(1f),
        borderScope = BorderScope.ALL_CARDS,
        borderContrast = if (manual.borderContrast == BorderContrast.SUBTLE) BorderContrast.CRISP else manual.borderContrast,
    )
    else -> manual
}

/**
 * Reusable geometric frame shape matching Habitat's pixel-border & monolithic styles:
 * - SHARP_SQUARE: crisp 0.dp industrial right angles (Abyssal Archive monolith default)
 * - PIXEL_STEPPED: true 2-step notched stair-stepped corners on a crisp 4.dp grid
 * - CHAMFERED: clean 45-degree cut corners
 * - SOFT_ROUNDED: restrained 16.dp rounded corners
 */
@Immutable
class PixelFrameShape(
    private val cornerStyle: CornerStyle,
    private val stepDp: Dp = 4.dp,
    private val chamferDp: Dp = 7.dp,
    private val roundedDp: Dp = 16.dp,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = size.width
        val h = size.height
        val maxCut = min(w, h) * 0.28f

        return when (cornerStyle) {
            CornerStyle.SHARP_SQUARE -> {
                val p = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                Outline.Generic(p)
            }
            CornerStyle.PIXEL_STEPPED -> {
                val s = with(density) { stepDp.toPx() }.coerceAtMost(maxCut * 0.5f)
                val p = Path().apply {
                    moveTo(s * 2f, 0f)
                    lineTo(w - s * 2f, 0f)
                    lineTo(w - s * 2f, s)
                    lineTo(w - s, s)
                    lineTo(w - s, s * 2f)
                    lineTo(w, s * 2f)
                    lineTo(w, h - s * 2f)
                    lineTo(w - s, h - s * 2f)
                    lineTo(w - s, h - s)
                    lineTo(w - s * 2f, h - s)
                    lineTo(w - s * 2f, h)
                    lineTo(s * 2f, h)
                    lineTo(s * 2f, h - s)
                    lineTo(s, h - s)
                    lineTo(s, h - s * 2f)
                    lineTo(0f, h - s * 2f)
                    lineTo(0f, s * 2f)
                    lineTo(s, s * 2f)
                    lineTo(s, s)
                    lineTo(s * 2f, s)
                    close()
                }
                Outline.Generic(p)
            }
            CornerStyle.CHAMFERED -> {
                val c = with(density) { chamferDp.toPx() }.coerceAtMost(maxCut)
                val p = Path().apply {
                    moveTo(c, 0f)
                    lineTo(w - c, 0f)
                    lineTo(w, c)
                    lineTo(w, h - c)
                    lineTo(w - c, h)
                    lineTo(c, h)
                    lineTo(0f, h - c)
                    lineTo(0f, c)
                    close()
                }
                Outline.Generic(p)
            }
            CornerStyle.SOFT_ROUNDED -> {
                val r = with(density) { roundedDp.toPx() }.coerceAtMost(min(w, h) * 0.5f)
                Outline.Rounded(RoundRect(0f, 0f, w, h, CornerRadius(r)))
            }
        }
    }
}

/**
 * Draws a razor-sharp pixel-crisp outline following the exact active CornerStyle path.
 */
fun Modifier.pixelBorder(
    shape: Shape,
    color: Color,
    widthDp: Dp,
): Modifier = if (widthDp <= 0.dp || color.alpha <= 0.001f) {
    this
} else {
    this.drawWithCache {
        val strokePx = widthDp.toPx()
        val outline = shape.createOutline(size, layoutDirection, this)
        val stroke = Stroke(width = strokePx)
        onDrawWithContent {
            drawContent()
            drawOutline(outline = outline, color = color, style = stroke)
        }
    }
}

/**
 * Crisp engraved architectural right-angle corner ticks rendered on Abyssal Archive monolith cards & viewports.
 */
fun Modifier.monolithCornerTicks(
    color: Color,
    enabled: Boolean,
    tickLengthDp: Dp = 7.dp,
    strokeDp: Dp = 1.25.dp,
): Modifier = if (!enabled || color.alpha <= 0.001f) {
    this
} else {
    this.drawWithCache {
        val t = tickLengthDp.toPx().coerceAtMost(min(size.width, size.height) * 0.25f)
        val s = strokeDp.toPx()
        onDrawWithContent {
            drawContent()
            val w = size.width
            val h = size.height
            // Top-left
            drawLine(color, Offset(0f, 0f), Offset(t, 0f), s, StrokeCap.Square)
            drawLine(color, Offset(0f, 0f), Offset(0f, t), s, StrokeCap.Square)
            // Top-right
            drawLine(color, Offset(w, 0f), Offset(w - t, 0f), s, StrokeCap.Square)
            drawLine(color, Offset(w, 0f), Offset(w, t), s, StrokeCap.Square)
            // Bottom-left
            drawLine(color, Offset(0f, h), Offset(t, h), s, StrokeCap.Square)
            drawLine(color, Offset(0f, h), Offset(0f, h - t), s, StrokeCap.Square)
            // Bottom-right
            drawLine(color, Offset(w, h), Offset(w - t, h), s, StrokeCap.Square)
            drawLine(color, Offset(w, h), Offset(w, h - t), s, StrokeCap.Square)
        }
    }
}

fun FrameConfig.shapeFor(isHero: Boolean = false, isCompact: Boolean = false): PixelFrameShape =
    PixelFrameShape(
        cornerStyle = cornerStyle,
        stepDp = when {
            isCompact -> 2.dp
            isHero -> 4.dp
            else -> 3.dp
        },
        chamferDp = when {
            isCompact -> 4.dp
            isHero -> 8.dp
            else -> 6.dp
        },
        roundedDp = when {
            isCompact -> 8.dp
            isHero -> 22.dp
            else -> 16.dp
        },
    )

fun FrameConfig.sheetShape(): PixelFrameShape = when (cornerStyle) {
    CornerStyle.SHARP_SQUARE -> PixelFrameShape(CornerStyle.SHARP_SQUARE)
    CornerStyle.PIXEL_STEPPED -> PixelFrameShape(CornerStyle.PIXEL_STEPPED, stepDp = 4.dp)
    CornerStyle.CHAMFERED -> PixelFrameShape(CornerStyle.CHAMFERED, chamferDp = 8.dp)
    CornerStyle.SOFT_ROUNDED -> PixelFrameShape(CornerStyle.SOFT_ROUNDED, roundedDp = 24.dp)
}

fun FrameConfig.appliesToCard(isHero: Boolean = false): Boolean = when (borderScope) {
    BorderScope.MATRIX_ONLY -> false
    BorderScope.PILL_AND_HERO -> isHero
    BorderScope.ALL_CARDS -> true
}

fun FrameConfig.resolveBorderColor(baseColor: Color, isDark: Boolean): Color {
    val a = if (isDark) borderContrast.darkAlpha else borderContrast.lightAlpha
    return baseColor.copy(alpha = a)
}

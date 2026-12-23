package com.habitat.companion.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.state.BrandIconVariant

/**
 * Crisp architectural Curbox-sibling brand mark composable supporting 9 distinct flat geometric variants:
 * H_MATRIX_NODE (default), CHAMBER_SPARK, HOURGLASS_DOTS, ECLIPSE_RING, VOID_EYE,
 * ABYSSAL_SPIRE, STIPPLE_ORBIT, CROWNED_NODE, and SERAPH_SIGIL.
 */
@Composable
fun HabitatBrandIcon(
    variant: BrandIconVariant = BrandIconVariant.H_MATRIX_NODE,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    containerColor: Color = Color(variant.bgColorHex),
    borderColor: Color = Color(variant.borderColorHex),
    dotColor: Color = Color(variant.fgColorHex),
    dimDotColor: Color = Color(variant.borderColorHex),
    accentPipColor: Color = Color(variant.accentColorHex),
    monochrome: Boolean = false,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val corner = w * 0.24f

        if (!monochrome) {
            drawRoundRect(
                color = containerColor,
                topLeft = Offset.Zero,
                size = Size(w, h),
                cornerRadius = CornerRadius(corner),
            )
            drawRoundRect(
                color = borderColor,
                topLeft = Offset(w * 0.06f, h * 0.06f),
                size = Size(w * 0.88f, h * 0.88f),
                cornerRadius = CornerRadius(corner * 0.8f),
                style = Stroke(width = w * 0.035f),
            )
        } else {
            drawRoundRect(
                color = dotColor,
                topLeft = Offset(w * 0.06f, h * 0.06f),
                size = Size(w * 0.88f, h * 0.88f),
                cornerRadius = CornerRadius(corner * 0.8f),
                style = Stroke(width = w * 0.055f),
            )
        }

        val active = dotColor
        val dim = if (monochrome) Color.Transparent else dimDotColor
        val pip = if (monochrome) dotColor else accentPipColor

        when (variant) {
            BrandIconVariant.H_MATRIX_NODE -> {
                val pad = w * 0.24f
                val step = (w - pad * 2f) / 3f
                val r = w * 0.072f
                val pattern = arrayOf("1002", "1111", "1111", "1001")
                for (row in 0..3) {
                    for (col in 0..3) {
                        val cx = pad + col * step
                        val cy = pad + row * step
                        when (pattern[row][col]) {
                            '1' -> drawCircle(active, r, Offset(cx, cy))
                            '2' -> drawCircle(pip, r, Offset(cx, cy))
                            else -> if (!monochrome) drawCircle(dim, r * 0.72f, Offset(cx, cy))
                        }
                    }
                }
            }
            BrandIconVariant.CHAMBER_SPARK -> {
                val inset = w * 0.22f
                val c = w * 0.12f
                val path = Path().apply {
                    moveTo(inset + c, inset)
                    lineTo(w - inset - c, inset)
                    lineTo(w - inset, inset + c)
                    lineTo(w - inset, h - inset - c)
                    lineTo(w - inset - c, h - inset)
                    lineTo(inset + c, h - inset)
                    lineTo(inset, h - inset - c)
                    lineTo(inset, inset + c)
                    close()
                }
                drawPath(path, active, style = Stroke(width = w * 0.06f, join = StrokeJoin.Miter))
                drawCircle(pip, w * 0.095f, Offset(w * 0.60f, h * 0.39f))
                drawCircle(active, w * 0.052f, Offset(w * 0.42f, h * 0.57f))
                drawCircle(active, w * 0.038f, Offset(w * 0.58f, h * 0.62f))
            }
            BrandIconVariant.HOURGLASS_DOTS -> {
                val r = w * 0.068f
                val coords = listOf(
                    0.30f to 0.25f, 0.50f to 0.25f, 0.70f to 0.25f,
                    0.40f to 0.38f, 0.60f to 0.38f,
                    0.50f to 0.50f,
                    0.40f to 0.62f, 0.60f to 0.62f,
                    0.30f to 0.75f, 0.50f to 0.75f, 0.70f to 0.75f,
                )
                coords.forEachIndexed { idx, (nx, ny) ->
                    drawCircle(
                        color = if (idx == 5) pip else active,
                        radius = if (idx == 5) r * 1.15f else r,
                        center = Offset(w * nx, h * ny),
                    )
                }
            }
            BrandIconVariant.ECLIPSE_RING -> {
                // Dark sphere bitten by crisp photon crescent arc
                val outerR = w * 0.27f
                drawCircle(active, outerR, Offset(w * 0.5f, h * 0.5f), style = Stroke(width = w * 0.055f))
                drawArc(
                    color = pip,
                    startAngle = -55f,
                    sweepAngle = 145f,
                    useCenter = false,
                    topLeft = Offset(w * 0.20f, h * 0.20f),
                    size = Size(w * 0.60f, h * 0.60f),
                    style = Stroke(width = w * 0.075f, cap = StrokeCap.Round),
                )
                if (!monochrome) {
                    drawCircle(containerColor, w * 0.19f, Offset(w * 0.44f, h * 0.48f))
                }
            }
            BrandIconVariant.VOID_EYE -> {
                // Horizontal almond outline + razor vertical slit pupil
                val eyePath = Path().apply {
                    moveTo(w * 0.17f, h * 0.50f)
                    quadraticTo(w * 0.50f, h * 0.20f, w * 0.83f, h * 0.50f)
                    quadraticTo(w * 0.50f, h * 0.80f, w * 0.17f, h * 0.50f)
                    close()
                }
                drawPath(eyePath, active, style = Stroke(width = w * 0.06f, join = StrokeJoin.Round))
                drawLine(
                    color = pip,
                    start = Offset(w * 0.50f, h * 0.36f),
                    end = Offset(w * 0.50f, h * 0.64f),
                    strokeWidth = w * 0.065f,
                    cap = StrokeCap.Round,
                )
                drawCircle(active, w * 0.032f, Offset(w * 0.50f, h * 0.50f))
            }
            BrandIconVariant.ABYSSAL_SPIRE -> {
                // Brutalist notched monolith over 2 horizontal tide lines
                val spire = Path().apply {
                    moveTo(w * 0.50f, h * 0.19f)
                    lineTo(w * 0.60f, h * 0.33f)
                    lineTo(w * 0.57f, h * 0.36f)
                    lineTo(w * 0.61f, h * 0.62f)
                    lineTo(w * 0.39f, h * 0.62f)
                    lineTo(w * 0.43f, h * 0.36f)
                    lineTo(w * 0.40f, h * 0.33f)
                    close()
                }
                drawPath(spire, active)
                drawLine(pip, Offset(w * 0.24f, h * 0.70f), Offset(w * 0.76f, h * 0.70f), strokeWidth = w * 0.055f, cap = StrokeCap.Square)
                drawLine(active, Offset(w * 0.32f, h * 0.80f), Offset(w * 0.68f, h * 0.80f), strokeWidth = w * 0.045f, cap = StrokeCap.Square)
            }
            BrandIconVariant.STIPPLE_ORBIT -> {
                // Compact sphere + tilted orbital ring + 2 star specks
                rotate(-24f, Offset(w * 0.50f, h * 0.50f)) {
                    drawOval(
                        color = pip,
                        topLeft = Offset(w * 0.16f, h * 0.40f),
                        size = Size(w * 0.68f, h * 0.20f),
                        style = Stroke(width = w * 0.055f),
                    )
                }
                drawCircle(active, w * 0.145f, Offset(w * 0.50f, h * 0.50f))
                drawCircle(active, w * 0.042f, Offset(w * 0.28f, h * 0.27f))
                drawCircle(pip, w * 0.036f, Offset(w * 0.73f, h * 0.72f))
            }
            BrandIconVariant.CROWNED_NODE -> {
                // 5-dot sovereign crown hovering above a flat horizon bar
                val crownDots = listOf(
                    0.26f to 0.48f,
                    0.37f to 0.36f,
                    0.50f to 0.26f,
                    0.63f to 0.36f,
                    0.74f to 0.48f,
                )
                crownDots.forEachIndexed { idx, (nx, ny) ->
                    drawCircle(
                        color = if (idx == 2) pip else active,
                        radius = if (idx == 2) w * 0.072f else w * 0.058f,
                        center = Offset(w * nx, h * ny),
                    )
                }
                drawRect(
                    color = active,
                    topLeft = Offset(w * 0.24f, h * 0.64f),
                    size = Size(w * 0.52f, h * 0.08f),
                )
                drawCircle(pip, w * 0.036f, Offset(w * 0.50f, h * 0.79f))
            }
            BrandIconVariant.SERAPH_SIGIL -> {
                // Symmetrical 3-bar wings flanking a central diamond core
                val barYs = floatArrayOf(0.34f, 0.50f, 0.66f)
                val barLens = floatArrayOf(0.22f, 0.18f, 0.12f)
                barYs.forEachIndexed { i, ny ->
                    val len = w * barLens[i]
                    drawLine(active, Offset(w * 0.37f - len, h * ny), Offset(w * 0.37f, h * ny), strokeWidth = w * 0.058f, cap = StrokeCap.Square)
                    drawLine(active, Offset(w * 0.63f, h * ny), Offset(w * 0.63f + len, h * ny), strokeWidth = w * 0.058f, cap = StrokeCap.Square)
                }
                val diamond = Path().apply {
                    moveTo(w * 0.50f, h * 0.30f)
                    lineTo(w * 0.60f, h * 0.50f)
                    lineTo(w * 0.50f, h * 0.70f)
                    lineTo(w * 0.40f, h * 0.50f)
                    close()
                }
                drawPath(diamond, pip)
            }
        }
    }
}

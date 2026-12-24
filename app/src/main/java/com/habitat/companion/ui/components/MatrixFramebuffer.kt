package com.habitat.companion.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.state.DotDensity
import com.habitat.companion.ui.state.DotShape
import com.habitat.companion.ui.state.FocusGlyph
import com.habitat.companion.ui.state.FocusState
import com.habitat.companion.ui.state.MatrixFace
import com.habitat.companion.core.theme.DotMatrixPalettePreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Hardware-grade virtual dot-matrix framebuffer storing per-cell brightness (0..1)
 * and optional tint override so every Focus Pill face renders real functional pixel graphics.
 */
class MatrixBuffer(val cols: Int, val rows: Int) {
    val brightness = FloatArray(cols * rows)
    val tintOverride = arrayOfNulls<Color>(cols * rows)

    fun clear() {
        brightness.fill(0f)
        tintOverride.fill(null)
    }

    fun setCell(col: Int, row: Int, level: Float, tint: Color? = null) {
        if (col in 0 until cols && row in 0 until rows) {
            val idx = row * cols + col
            brightness[idx] = level.coerceIn(0f, 1f)
            if (tint != null) tintOverride[idx] = tint
        }
    }

    fun maxCell(col: Int, row: Int, level: Float, tint: Color? = null) {
        if (col in 0 until cols && row in 0 until rows) {
            val idx = row * cols + col
            val clamped = level.coerceIn(0f, 1f)
            if (clamped >= brightness[idx]) {
                brightness[idx] = clamped
                if (tint != null) tintOverride[idx] = tint
            }
        }
    }

    fun getBrightness(col: Int, row: Int): Float = brightness[row * cols + col]
    fun getTint(col: Int, row: Int): Color? = tintOverride[row * cols + col]
}

// 5x5 crisp pixel sprites for STATE_GLYPH renderer
private fun spriteFor(glyph: FocusGlyph, focusState: FocusState): Array<String> = when (focusState) {
    FocusState.PAUSED -> arrayOf(
        ".###.",
        "##...",
        "##...",
        "##...",
        ".###.",
    ) // Calm moon
    FocusState.COMPLETE -> arrayOf(
        "....#",
        "...##",
        "#.##.",
        ".##..",
        "..#..",
    ) // Victory check
    else -> when (glyph) {
        FocusGlyph.FLAME -> arrayOf(
            "..#..",
            ".###.",
            "#####",
            "##.##",
            ".###.",
        )
        FocusGlyph.SHIELD -> arrayOf(
            ".###.",
            "#####",
            "#####",
            ".###.",
            "..#..",
        )
        FocusGlyph.LOCK -> arrayOf(
            ".###.",
            ".#.#.",
            "#####",
            "##.##",
            "#####",
        )
        FocusGlyph.SPRINT -> arrayOf(
            "..##.",
            ".##..",
            "#####",
            "..##.",
            ".##..",
        )
    }
}

private fun fillHourglass(buf: MatrixBuffer, progress: Float, active: Boolean, timeSec: Float) {
    val cx = (buf.cols - 1) * 0.5f
    val maxHalfW = (buf.cols - 1) * 0.45f
    val midRow = (buf.rows - 1) * 0.5f
    val topCountTarget = ((1f - progress.coerceIn(0f, 1f)) * (buf.rows * 0.5f)).coerceAtLeast(0f)
    val botCountTarget = (progress.coerceIn(0f, 1f) * (buf.rows * 0.5f)).coerceAtLeast(0f)

    for (r in 0 until buf.rows) {
        val distFromMid = abs(r - midRow) / max(1f, midRow)
        val allowedHalf = max(0.8f, maxHalfW * (0.18f + 0.82f * distFromMid))
        for (c in 0 until buf.cols) {
            if (abs(c - cx) <= allowedHalf) {
                if (r < midRow) {
                    val rowsFromMid = midRow - r
                    val lit = if (rowsFromMid <= topCountTarget + 0.1f) 0.92f else 0.12f
                    buf.setCell(c, r, lit)
                } else if (r > midRow) {
                    val rowsFromBot = (buf.rows - 1 - r) + 0.35f
                    val lit = if (rowsFromBot <= botCountTarget + 0.1f) 0.95f else 0.10f
                    buf.setCell(c, r, lit)
                } else {
                    val drip = if (active) (0.55f + 0.45f * sin(timeSec * 4.2f)) else 0.45f
                    buf.setCell(c, r, drip)
                }
            }
        }
    }
    // Single falling sand grain while active
    if (active && progress < 0.99f) {
        val grainPhase = (timeSec * 1.4f) % 1f
        val grainRow = (midRow + grainPhase * (buf.rows - 1 - midRow)).toInt().coerceIn(0, buf.rows - 1)
        buf.maxCell(cx.toInt(), grainRow, 1f)
    }
}

private fun fillPixelRing(buf: MatrixBuffer, progress: Float, active: Boolean, timeSec: Float) {
    val cx = (buf.cols - 1) * 0.5f
    val cy = (buf.rows - 1) * 0.5f
    val ringR = min(buf.cols, buf.rows) * 0.40f
    val clamped = progress.coerceIn(0f, 1f)
    val idleAngle = (timeSec * 0.65f) % (2f * PI.toFloat())

    for (r in 0 until buf.rows) {
        for (c in 0 until buf.cols) {
            val dx = c - cx
            val dy = r - cy
            val dist = hypot(dx, dy)
            if (abs(dist - ringR) <= 0.78f) {
                var ang = atan2(dy, dx) + PI.toFloat() * 0.5f
                if (ang < 0f) ang += 2f * PI.toFloat()
                val frac = ang / (2f * PI.toFloat())
                if (active || clamped > 0.01f) {
                    val lit = if (frac <= clamped) 0.96f else 0.16f
                    val pulse = if (active && abs(frac - clamped) < 0.09f) 0.65f + 0.35f * sin(timeSec * 3.5f) else lit
                    buf.setCell(c, r, max(lit, pulse))
                } else {
                    val arcDist = abs(((ang - idleAngle + 3f * PI.toFloat()) % (2f * PI.toFloat())) - PI.toFloat())
                    buf.setCell(c, r, if (arcDist < 0.9f) 0.90f else 0.18f)
                }
            }
        }
    }
    // Center dot indicator
    buf.maxCell(cx.toInt(), cy.toInt(), if (active) 0.55f + 0.35f * sin(timeSec * 2.2f) else 0.42f)
}

private fun fillBarEqualizer(buf: MatrixBuffer, progress: Float, active: Boolean, timeSec: Float) {
    val progCols = (progress.coerceIn(0f, 1f) * buf.cols)
    for (c in 0 until buf.cols) {
        val baseRatio = if (active) {
            val sway = 0.25f + 0.65f * ((sin(timeSec * 2.0f + c * 0.85f) + 1f) * 0.5f)
            if (c < progCols) max(0.55f, sway) else sway * 0.48f
        } else {
            0.22f + 0.32f * ((sin(timeSec * 0.9f + c * 0.65f) + 1f) * 0.5f)
        }
        val barH = (baseRatio * buf.rows).coerceIn(1f, buf.rows.toFloat())
        for (r in 0 until buf.rows) {
            val fromBottom = buf.rows - 1 - r
            if (fromBottom < barH) {
                val intensity = if (c < progCols) 0.96f else 0.48f
                buf.setCell(c, r, intensity)
            }
        }
    }
}

private fun fillStateGlyph(buf: MatrixBuffer, glyph: FocusGlyph, focusState: FocusState, timeSec: Float) {
    val sprite = spriteFor(glyph, focusState)
    val startC = (buf.cols - 5) / 2
    val startR = (buf.rows - 5) / 2
    val breath = 0.82f + 0.18f * sin(timeSec * 2.1f)
    for (sr in 0..4) {
        for (sc in 0..4) {
            if (sprite[sr][sc] == '#') {
                buf.setCell(startC + sc, startR + sr, breath)
            }
        }
    }
}

private fun fillPulseScope(buf: MatrixBuffer, focusState: FocusState, timeSec: Float) {
    val cy = (buf.rows - 1) * 0.5f
    if (focusState == FocusState.PAUSED) {
        val pulse = 0.45f + 0.55f * ((sin(timeSec * 1.4f) + 1f) * 0.5f)
        buf.setCell(buf.cols / 2, buf.rows / 2, pulse)
        return
    }
    val active = focusState == FocusState.ACTIVE || focusState == FocusState.HIGH_STAKES
    val speed = if (active) 2.6f else 1.0f
    val amp = if (active) buf.rows * 0.34f else buf.rows * 0.18f
    for (c in 0 until buf.cols) {
        val norm = c.toFloat() / max(1, buf.cols - 1)
        val wave = sin(norm * 6.2f - timeSec * speed) * amp
        val y = cy + wave
        for (r in 0 until buf.rows) {
            val d = abs(r - y)
            if (d < 0.72f) {
                buf.setCell(c, r, 1f - d * 0.35f)
            } else if (d < 1.35f) {
                buf.maxCell(c, r, 0.25f)
            }
        }
    }
}

/**
 * Interactive Focus Pill virtual-framebuffer LED bay with:
 * - Lit vs. unlit socket contrast & subtle lit-only bloom
 * - Direct cell tap ripples (1100ms exhale tail)
 * - Ignition sweep, Pause dim moon/dot, Loadout dissolve, Stake amber corner brackets,
 *   Gold victory burst, and live Hold-to-Forfeit crack/drain (`forfeitHoldProgress`).
 */
@Composable
fun MatrixBayCanvas(
    face: MatrixFace,
    shape: DotShape,
    density: DotDensity,
    palette: DotMatrixPalettePreset,
    focusState: FocusState,
    focusProgress: Float,
    glyph: FocusGlyph,
    isDark: Boolean,
    isHighStakes: Boolean,
    highContrast: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    forfeitHoldProgress: Float = 0f,
    transitionTriggerKey: Any? = null,
    isBursting: Boolean = false,
    socketOutline: Boolean = true,
) {
    val buffer = remember(density) { MatrixBuffer(density.cols, density.rows) }
    var frameNanos by remember { mutableLongStateOf(0L) }
    var tapCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var tapStartNanos by remember { mutableLongStateOf(0L) }
    var sweepStartNanos by remember { mutableLongStateOf(0L) }
    var dissolveStartNanos by remember { mutableLongStateOf(0L) }
    var burstStartNanos by remember { mutableLongStateOf(0L) }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            frameNanos = System.nanoTime()
            return@LaunchedEffect
        }
        while (true) {
            frameNanos = withFrameNanos { it }
        }
    }

    LaunchedEffect(focusState) {
        if (focusState == FocusState.ACTIVE || focusState == FocusState.HIGH_STAKES) {
            sweepStartNanos = System.nanoTime()
        }
    }

    LaunchedEffect(transitionTriggerKey, face) {
        dissolveStartNanos = System.nanoTime()
    }

    LaunchedEffect(isBursting) {
        if (isBursting) burstStartNanos = System.nanoTime()
    }

    val goldTint = Color(0xFFF0B84C)
    val dangerTint = Color(0xFFEF6B62)
    val baseLed = if (isDark) palette.baseDark else palette.baseLight
    val crestLed = if (isDark) palette.crestDark else palette.crestLight
    val activeTint = when {
        forfeitHoldProgress > 0.02f -> lerp(goldTint, dangerTint, forfeitHoldProgress)
        focusState == FocusState.BROKEN -> dangerTint
        focusState == FocusState.COMPLETE || isHighStakes -> goldTint
        else -> crestLed
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(density, reduceMotion) {
                detectTapGestures { offset ->
                    val cellW = size.width.toFloat() / density.cols
                    val cellH = size.height.toFloat() / density.rows
                    val col = (offset.x / cellW).toInt().coerceIn(0, density.cols - 1)
                    val row = (offset.y / cellH).toInt().coerceIn(0, density.rows - 1)
                    tapCell = col to row
                    tapStartNanos = System.nanoTime()
                }
            },
    ) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val now = if (frameNanos > 0L) frameNanos else System.nanoTime()
        val timeSec = if (reduceMotion) 0f else (now / 1_000_000_000f)

        buffer.clear()

        // 1. Primary MatrixFace renderer
        if (focusState == FocusState.PAUSED) {
            if (face == MatrixFace.PULSE_SCOPE) {
                fillPulseScope(buffer, focusState, timeSec)
            } else {
                // Freeze & dim to calm moon / single breathing dot
                fillStateGlyph(buffer, glyph, FocusState.PAUSED, timeSec)
                for (i in buffer.brightness.indices) buffer.brightness[i] *= 0.58f
            }
        } else if (focusState == FocusState.COMPLETE) {
            fillStateGlyph(buffer, glyph, FocusState.COMPLETE, timeSec)
            for (i in buffer.brightness.indices) buffer.brightness[i] = max(buffer.brightness[i], 0f)
        } else {
            val isActive = focusState == FocusState.ACTIVE || focusState == FocusState.HIGH_STAKES
            when (face) {
                MatrixFace.HOURGLASS_SAND -> fillHourglass(buffer, focusProgress, isActive, timeSec)
                MatrixFace.PIXEL_RING -> fillPixelRing(buffer, focusProgress, isActive, timeSec)
                MatrixFace.BAR_EQUALIZER -> fillBarEqualizer(buffer, focusProgress, isActive, timeSec)
                MatrixFace.STATE_GLYPH -> fillStateGlyph(buffer, glyph, focusState, timeSec)
                MatrixFace.PULSE_SCOPE -> fillPulseScope(buffer, focusState, timeSec)
            }
        }

        // 2. Ignition sweep left-to-right on Focus Start
        val sweepAge = (now - sweepStartNanos) / 1_000_000_000f
        if (!reduceMotion && sweepStartNanos > 0L && sweepAge in 0f..0.7f) {
            val sweepCol = (sweepAge / 0.7f) * (buffer.cols + 2) - 1f
            for (r in 0 until buffer.rows) {
                for (c in 0 until buffer.cols) {
                    val d = abs(c - sweepCol)
                    if (d < 1.8f) buffer.maxCell(c, r, (1f - d / 1.8f) * 0.95f, activeTint)
                }
            }
        }

        // 3. Loadout switch subtle pixel dissolve
        val dissolveAge = (now - dissolveStartNanos) / 1_000_000_000f
        if (!reduceMotion && dissolveStartNanos > 0L && dissolveAge in 0f..0.38f) {
            val progress = dissolveAge / 0.38f
            for (r in 0 until buffer.rows) {
                for (c in 0 until buffer.cols) {
                    val hash = ((c * 31 + r * 17) % 11) / 11f
                    if (hash > progress) {
                        buffer.setCell(c, r, buffer.getBrightness(c, r) * 0.35f)
                    }
                }
            }
        }

        // 4. Direct cell tap ripple (1100ms exhale tail)
        val tc = tapCell
        val tapAge = (now - tapStartNanos) / 1_000_000_000f
        if (!reduceMotion && tc != null && tapAge in 0f..1.1f) {
            val front = tapAge * 8.5f
            val env = (1f - tapAge / 1.1f).let { it * it }
            for (r in 0 until buffer.rows) {
                for (c in 0 until buffer.cols) {
                    val dist = hypot((c - tc.first).toFloat(), (r - tc.second).toFloat())
                    val ring = exp(-((dist - front) * (dist - front)) / 1.4f) * env
                    if (ring > 0.08f) buffer.maxCell(c, r, ring, activeTint)
                }
            }
        }

        // 5. Gold pixel burst on complete / claim
        val burstAge = (now - burstStartNanos) / 1_000_000_000f
        if (!reduceMotion && burstStartNanos > 0L && burstAge in 0f..1.05f) {
            val cx = (buffer.cols - 1) * 0.5f
            val cy = (buffer.rows - 1) * 0.5f
            val front = burstAge * max(buffer.cols, buffer.rows) * 0.9f
            val fade = (1f - burstAge / 1.05f).coerceIn(0f, 1f)
            for (r in 0 until buffer.rows) {
                for (c in 0 until buffer.cols) {
                    val d = abs(hypot(c - cx, r - cy) - front)
                    if (d < 1.6f) buffer.maxCell(c, r, fade * (1f - d / 1.6f), goldTint)
                }
            }
        }

        // 6. Hold-to-Forfeit live amber-red crack/drain spreading across active cells
        if (forfeitHoldProgress > 0.01f) {
            val drainRows = forfeitHoldProgress * (buffer.rows + 1.5f)
            for (r in 0 until buffer.rows) {
                for (c in 0 until buffer.cols) {
                    val jitter = ((c * 7 + r * 3) % 5) * 0.16f
                    val crackEdge = r + jitter
                    if (crackEdge < drainRows) {
                        val b = if (r.toFloat() > drainRows - 1.4f) 1f else 0.72f * (1f - forfeitHoldProgress * 0.35f)
                        buffer.setCell(c, r, b, lerp(goldTint, dangerTint, forfeitHoldProgress))
                    }
                }
            }
        }

        // Draw cells with hardware-grade socket vs. lit contrast
        val pad = 4.dp.toPx()
        val cellW = (size.width - pad * 2f) / buffer.cols
        val cellH = (size.height - pad * 2f) / buffer.rows
        val baseDim = min(cellW, cellH)
        val socketAlpha = if (highContrast) 0.18f else 0.07f

        for (r in 0 until buffer.rows) {
            val cy = pad + r * cellH + cellH * 0.5f
            for (c in 0 until buffer.cols) {
                val cx = pad + c * cellW + cellW * 0.5f
                val b = buffer.getBrightness(c, r)
                val tint = buffer.getTint(c, r) ?: activeTint
                val isLit = b > 0.14f

                if (!isLit) {
                    val unlitRadius = baseDim * 0.23f
                    drawLedShape(
                        shape = shape,
                        cx = cx,
                        cy = cy,
                        radius = unlitRadius,
                        color = baseLed.copy(alpha = if (socketOutline) socketAlpha * 1.15f else socketAlpha),
                        outline = socketOutline || highContrast,
                    )
                } else {
                    val litAlpha = (0.82f + b * 0.18f).coerceIn(0.82f, 1f)
                    val litRadius = baseDim * (0.29f + b * 0.11f)
                    // Subtle soft bloom ONLY on lit cells
                    drawCircle(
                        color = tint.copy(alpha = (0.16f * b).coerceIn(0.04f, 0.22f)),
                        radius = litRadius * 1.6f,
                        center = Offset(cx, cy),
                    )
                    drawLedShape(
                        shape = shape,
                        cx = cx,
                        cy = cy,
                        radius = litRadius,
                        color = tint.copy(alpha = litAlpha),
                        outline = false,
                    )
                }
            }
        }

        // Warm amber corner brackets when Stake / High-Stakes is armed
        if (isHighStakes && forfeitHoldProgress <= 0.01f) {
            val bLen = 10.dp.toPx()
            val stroke = 2.dp.toPx()
            val c = goldTint.copy(alpha = 0.85f)
            // Top-left
            drawLine(c, Offset(2f, 2f), Offset(2f + bLen, 2f), stroke)
            drawLine(c, Offset(2f, 2f), Offset(2f, 2f + bLen), stroke)
            // Top-right
            drawLine(c, Offset(size.width - 2f, 2f), Offset(size.width - 2f - bLen, 2f), stroke)
            drawLine(c, Offset(size.width - 2f, 2f), Offset(size.width - 2f, 2f + bLen), stroke)
            // Bottom-left
            drawLine(c, Offset(2f, size.height - 2f), Offset(2f + bLen, size.height - 2f), stroke)
            drawLine(c, Offset(2f, size.height - 2f), Offset(2f, size.height - 2f - bLen), stroke)
            // Bottom-right
            drawLine(c, Offset(size.width - 2f, size.height - 2f), Offset(size.width - 2f - bLen, size.height - 2f), stroke)
            drawLine(c, Offset(size.width - 2f, size.height - 2f), Offset(size.width - 2f, size.height - 2f - bLen), stroke)
        }
    }
}

private fun DrawScope.drawLedShape(
    shape: DotShape,
    cx: Float,
    cy: Float,
    radius: Float,
    color: Color,
    outline: Boolean,
) {
    when (shape) {
        DotShape.CIRCLE -> {
            drawCircle(color = color, radius = radius, center = Offset(cx, cy))
            if (outline) drawCircle(color = color.copy(alpha = 0.35f), radius = radius, center = Offset(cx, cy), style = Stroke(1f))
        }
        DotShape.PIXEL_SQUARE -> {
            val s = radius * 1.82f
            drawRect(
                color = color,
                topLeft = Offset(cx - s * 0.5f, cy - s * 0.5f),
                size = Size(s, s),
            )
            if (outline) {
                drawRect(
                    color = color.copy(alpha = 0.42f),
                    topLeft = Offset(cx - s * 0.5f, cy - s * 0.5f),
                    size = Size(s, s),
                    style = Stroke(1f),
                )
            }
        }
        DotShape.LED_BAR -> {
            val w = radius * 2.1f
            val h = radius * 0.92f
            drawRoundRect(
                color = color,
                topLeft = Offset(cx - w * 0.5f, cy - h * 0.5f),
                size = Size(w, h),
                cornerRadius = CornerRadius(h * 0.5f),
            )
        }
        DotShape.DIAMOND -> {
            val p = Path().apply {
                moveTo(cx, cy - radius * 1.15f)
                lineTo(cx + radius * 1.15f, cy)
                lineTo(cx, cy + radius * 1.15f)
                lineTo(cx - radius * 1.15f, cy)
                close()
            }
            drawPath(p, color = color)
        }
    }
}

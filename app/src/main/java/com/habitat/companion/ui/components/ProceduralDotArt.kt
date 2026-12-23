package com.habitat.companion.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.habitat.companion.ui.state.DotArtMode
import com.habitat.companion.ui.state.PointCloudSlot
import com.habitat.companion.ui.theme.DotMatrixPalettePreset
import com.habitat.companion.ui.theme.HabitatMono
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

@Immutable
private data class CachedDotGrid(
    val cols: Int,
    val rows: Int,
    val values: FloatArray,
    val accents: FloatArray,
)

private val AsciiRamp = " .:-=+*#%@"

/**
 * Rasterizes any 20-boss PointCloudSlot cleanly into a Dot Matrix or ASCII Glyph framebuffer
 * so all 20 bosses automatically support STIPPLE_POINT_CLOUD, DOT_MATRIX, and ASCII_GLYPH.
 */
private fun buildGridFromPointCloud(
    slot: PointCloudSlot,
    cols: Int,
    rows: Int,
    progressBucket: Int,
    brokenSeals: Int,
): CachedDotGrid {
    val cloud = PointCloudProvider.getOrGenerate(slot, targetCount = 2000)
    val total = cols * rows
    val accum = FloatArray(total)
    val accentAccum = FloatArray(total)
    val counts = IntArray(total)

    for (i in 0 until cloud.count) {
        val c = (cloud.x[i] * cols).toInt().coerceIn(0, cols - 1)
        val r = (cloud.y[i] * rows).toInt().coerceIn(0, rows - 1)
        val idx = r * cols + c
        accum[idx] += cloud.alpha[i] * (0.7f + cloud.size[i] * 0.3f)
        if (cloud.layer[i].toInt() >= 2) {
            accentAccum[idx] += cloud.alpha[i]
        }
        counts[idx]++
    }

    val hpFrac = (progressBucket / 20f).coerceIn(0f, 1f)
    val crackStrength = (brokenSeals / 4f) * 0.45f
    val values = FloatArray(total)
    val accents = FloatArray(total)

    for (r in 0 until rows) {
        val ny = (r + 0.5f) / rows.toFloat()
        for (c in 0 until cols) {
            val nx = (c + 0.5f) / cols.toFloat()
            val idx = r * cols + c
            val raw = (accum[idx] / 2.2f).coerceIn(0f, 1f)
            var acc = if (counts[idx] > 0) (accentAccum[idx] / (counts[idx] * 0.65f)).coerceIn(0f, 1f) else 0f

            val fissureDiag = abs(sin((nx * 9.5f + ny * 7.2f) * PI.toFloat()))
            val fractured = if (crackStrength > 0.05f && fissureDiag < crackStrength * 0.26f && raw > 0.1f) {
                acc = 1f
                raw * 0.22f
            } else {
                raw * (0.48f + hpFrac * 0.52f)
            }
            values[idx] = fractured.coerceIn(0f, 1f)
            accents[idx] = acc.coerceIn(0f, 1f)
        }
    }
    return CachedDotGrid(cols, rows, values, accents)
}

/**
 * Unified artwork renderer for all 20 BossCatalog entries & Focus Pill previews:
 * - STIPPLE_POINT_CLOUD -> crisp obsidian void StipplePointCloudCanvas (~2,400–2,800 pinpoint dots)
 * - DOT_MATRIX -> crisp square LED matrix rasterized from the slot's PointCloudData
 * - ASCII_GLYPH -> crisp monospace ASCII art rasterized from the slot's PointCloudData
 */
@Composable
fun ProceduralDotArt(
    slot: PointCloudSlot,
    mode: DotArtMode,
    palette: DotMatrixPalettePreset,
    progress: Float, // 0..1 remaining HP / intensity
    brokenSeals: Int = 0,
    bossPhase: com.habitat.companion.ui.state.BossPhase = com.habitat.companion.ui.state.BossPhase.DORMANT,
    isDark: Boolean = true,
    accentColor: Color? = null,
    backgroundColor: Color? = null,
    socketOutline: Boolean = true,
    highContrast: Boolean = false,
    reduceMotion: Boolean = false,
    breathingEnabled: Boolean = true,
    focusActive: Boolean = false,
    focusPaused: Boolean = false,
    replayTriggerKey: Long = 0L,
    particleBudget: Int = 2500,
    onCreakPulse: ((Float) -> Unit)? = null,
    onTapPulse: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (mode == DotArtMode.STIPPLE_POINT_CLOUD) {
        StipplePointCloudCanvas(
            slot = slot,
            palette = palette,
            progress = progress,
            brokenSeals = brokenSeals,
            bossPhase = bossPhase,
            isDark = isDark,
            accentColor = accentColor,
            backgroundColor = backgroundColor,
            highContrast = highContrast,
            reduceMotion = reduceMotion,
            breathingEnabled = breathingEnabled,
            focusActive = focusActive,
            focusPaused = focusPaused,
            replayTriggerKey = replayTriggerKey,
            particleBudget = particleBudget,
            onCreakPulse = onCreakPulse,
            onTapPulse = onTapPulse,
            modifier = modifier,
        )
        return
    }

    val progressBucket = (progress.coerceIn(0f, 1f) * 20f).toInt()
    val density = LocalDensity.current
    val baseTone = if (isDark) palette.baseDark else palette.baseLight
    val crestTone = accentColor ?: if (isDark) palette.crestDark else palette.crestLight

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val widthPx = with(density) { maxWidth.toPx() }.toInt().coerceAtLeast(32)
        val heightPx = with(density) { maxHeight.toPx() }.toInt().coerceAtLeast(32)
        val targetPitchDp = when (mode) {
            DotArtMode.DOT_MATRIX -> 10.dp
            DotArtMode.ASCII_GLYPH -> 9.dp
            DotArtMode.STIPPLE_POINT_CLOUD -> 8.dp
        }
        val pitchPx = with(density) { targetPitchDp.toPx() }.coerceAtLeast(1f)
        val cols = (widthPx / pitchPx).toInt().coerceIn(10, 46)
        val rows = (heightPx / pitchPx).toInt().coerceIn(6, 28)

        val grid = remember(slot, progressBucket, brokenSeals, cols, rows) {
            buildGridFromPointCloud(slot, cols, rows, progressBucket, brokenSeals)
        }

        if (mode == DotArtMode.ASCII_GLYPH) {
            val ascii = remember(grid) {
                buildString {
                    for (r in 0 until grid.rows) {
                        for (c in 0 until grid.cols) {
                            val v = grid.values[r * grid.cols + c]
                            val chIdx = (v * (AsciiRamp.length - 1)).toInt().coerceIn(0, AsciiRamp.length - 1)
                            append(AsciiRamp[chIdx])
                        }
                        if (r < grid.rows - 1) append('\n')
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = ascii,
                    fontFamily = HabitatMono,
                    fontWeight = FontWeight.Medium,
                    fontSize = 8.sp,
                    lineHeight = 9.sp,
                    color = if (highContrast) baseTone else baseTone.copy(alpha = 0.88f),
                    textAlign = TextAlign.Center,
                    softWrap = false,
                )
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cellW = size.width / grid.cols
                val cellH = size.height / grid.rows
                val stroke = Stroke(width = 0.7f)
                val side = min(cellW, cellH) * 0.76f

                for (r in 0 until grid.rows) {
                    val cy = r * cellH + cellH * 0.5f
                    for (c in 0 until grid.cols) {
                        val cx = c * cellW + cellW * 0.5f
                        val idx = r * grid.cols + c
                        val v = grid.values[idx]
                        val a = grid.accents[idx]
                        val dotColor = lerp(baseTone, crestTone, a)
                        val topLeft = Offset(cx - side * 0.5f, cy - side * 0.5f)
                        val sz = Size(side, side)
                        if (v > 0.10f) {
                            drawRect(
                                color = dotColor.copy(alpha = (0.20f + v * 0.80f).coerceAtMost(1f)),
                                topLeft = topLeft,
                                size = sz,
                            )
                        } else if (socketOutline) {
                            drawRect(
                                color = baseTone.copy(alpha = 0.16f),
                                topLeft = topLeft,
                                size = sz,
                                style = stroke,
                            )
                        }
                    }
                }
            }
        }
    }
}

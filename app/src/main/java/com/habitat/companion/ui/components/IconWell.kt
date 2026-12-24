package com.habitat.companion.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.theme.HabitatTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Semantic foreground/background accent palette for rounded icon wells and badges. */
enum class IconWellTone {
    NEUTRAL,
    PRIMARY,
    POSITIVE,
    WARNING,
    DANGER,
    MUTED,
}

/**
 * 40dp rounded-squircle (13dp corner) or circular leading icon container
 * tinted softly (~14-18% alpha) for instant Metrolist / Curbox row scanning.
 */
@Composable
fun IconWell(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tone: IconWellTone = IconWellTone.NEUTRAL,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    circular: Boolean = false,
    contentDescription: String? = null,
) {
    val semantics = HabitatTheme.colors
    val scheme = MaterialTheme.colorScheme
    val (bg, tint) = when (tone) {
        IconWellTone.NEUTRAL -> semantics.cardHighest to scheme.onSurface
        IconWellTone.PRIMARY -> scheme.primary.copy(alpha = 0.16f) to scheme.primary
        IconWellTone.POSITIVE -> semantics.positive.copy(alpha = 0.16f) to semantics.positive
        IconWellTone.WARNING -> semantics.warning.copy(alpha = 0.16f) to semantics.warning
        IconWellTone.DANGER -> semantics.danger.copy(alpha = 0.16f) to semantics.danger
        IconWellTone.MUTED -> semantics.cardElevated to semantics.mutedCaption.copy(alpha = 0.72f)
    }
    val frameCfg = LocalFrameConfig.current
    val shape = if (circular) CircleShape else frameCfg.shapeFor(isCompact = true)

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bg, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun IconWell(
    icon: ImageVector,
    backgroundColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    circular: Boolean = false,
    contentDescription: String? = null,
) {
    val frameCfg = LocalFrameConfig.current
    val shape = if (circular) CircleShape else frameCfg.shapeFor(isCompact = true)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(backgroundColor, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun CookieBurstBadge(
    containerColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    lobes: Int = 10,
    rotationDegrees: Float = 0f,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val radius = this.size.minDimension / 2f
            val steps = lobes.coerceAtLeast(6) * 8
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val path = Path()
            for (i in 0 until steps) {
                val theta = (i.toDouble() / steps) * (2.0 * PI)
                val r = radius * (0.91 + 0.09 * cos(lobes * theta)).toFloat()
                val x = cx + (r * cos(theta)).toFloat()
                val y = cy + (r * sin(theta)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            rotate(degrees = rotationDegrees) {
                drawPath(path = path, color = containerColor)
            }
        }
        content()
    }
}

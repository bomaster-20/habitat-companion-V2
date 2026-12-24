package com.habitat.companion.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.theme.HabitatMotion
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.ThemePreset
import com.habitat.companion.core.theme.resolveThemePalette

/**
 * Theme preset chip driven strictly from resolveThemePalette().
 * Smoothly morphs resting corner radius & swatch check when selected.
 */
@Composable
fun ThemeSwatchChip(
    preset: ThemePreset,
    selected: Boolean,
    isDark: Boolean,
    amoledEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val preview = resolveThemePalette(
        preset = preset,
        isDark = isDark,
        amoledEnabled = amoledEnabled,
        context = context,
    )
    val restingRadius by animateDpAsState(
        targetValue = if (selected) 14.dp else 24.dp,
        animationSpec = HabitatMotion.ShapeSpring,
        label = "swatchCornerMorph",
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            preview.semantics.swatchPrimary.copy(alpha = 0.16f)
        } else {
            HabitatTheme.colors.cardElevated
        },
        animationSpec = tween(180),
        label = "swatchBg",
    )
    val border = if (selected) {
        BorderStroke(1.5.dp, preview.semantics.swatchPrimary)
    } else if (HabitatTheme.colors.borderWidth > 0.dp) {
        BorderStroke(HabitatTheme.colors.borderWidth, HabitatTheme.colors.subtleBorder)
    } else {
        null
    }

    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = 46.dp)
            .habitatMorphPress(
                restingRadius = restingRadius,
                pressedRadius = 11.dp,
                backgroundColor = bgColor,
                border = border,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(preview.semantics.swatchPrimary)
                .border(1.5.dp, preview.semantics.canvas.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = preview.colorScheme.onPrimary,
                    modifier = Modifier.size(12.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(preview.semantics.swatchSurface),
                )
            }
        }
        Text(
            text = preset.label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
        )
    }
}

package com.habitat.companion.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.habitat.companion.core.database.LocalHabitatStyle
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme

/**
 * Shared responsive design tokens & structural building blocks for Habitat Companion.
 * Tuned for Samsung Galaxy S21 FE (360-412dp width, ~20:9, cutout, 1.0x-1.3x fontScale)
 * as well as medium/expanded tablets.
 */
val LocalHabitatMonochromeSettingsIcons = staticCompositionLocalOf { false }

/** Canonical spacing, radius, touch-target (`48.dp`), and single-column max-width design tokens. */
object HabitatTokens {
    val pageHorizontal: Dp = 16.dp
    val pageHorizontalExpanded: Dp = 20.dp
    val sectionGap: Dp = 20.dp
    val cardGap: Dp = 12.dp
    val cardPadding: Dp = 16.dp
    val compactPadding: Dp = 12.dp
    val cardCorner: Dp = 16.dp
    val controlCorner: Dp = 12.dp
    val pillCorner: Dp = 999.dp
    val minTouchTarget: Dp = 48.dp
    val maxSingleColumnWidth: Dp = 680.dp
}

/** Container-derived responsive layout flags computed from available width and user font scale. */
@Immutable
data class HabitatResponsiveMetrics(
    val availableWidthDp: Dp,
    val fontScale: Float,
    val isCompactWidth: Boolean,
    val isLargeFontScale: Boolean,
    val horizontalPadding: Dp,
)

@Composable
fun rememberResponsiveMetrics(maxWidthDp: Dp? = null): HabitatResponsiveMetrics {
    val density = LocalDensity.current
    val fontScale = density.fontScale
    val width = maxWidthDp ?: 412.dp
    return remember(width, fontScale) {
        val compact = width < 380.dp
        val largeFont = fontScale >= 1.15f
        HabitatResponsiveMetrics(
            availableWidthDp = width,
            fontScale = fontScale,
            isCompactWidth = compact,
            isLargeFontScale = largeFont,
            horizontalPadding = if (compact) 12.dp else HabitatTokens.pageHorizontal,
        )
    }
}

/**
 * Responsive display typography helper:
 * - In `Normal (Soft)` mode (default): clean, legible sans-serif with calm tracking.
 * - In `Abyssal` / serif mode (`engravedSerifEnabled`): scaled `Cinzel` engraved serif
 *   tuned for narrow widths (< 380dp) and large fontScale (>= 1.15x).
 */
@Composable
fun scaledEngravedDisplay(
    isCompactWidth: Boolean = false,
    isLargeFontScale: Boolean = LocalDensity.current.fontScale >= 1.15f,
): TextStyle {
    val useSerif = LocalHabitatStyle.current.engravedSerifEnabled
    if (!useSerif) {
        val base = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
        return when {
            isCompactWidth && isLargeFontScale -> base.copy(fontSize = 19.sp, lineHeight = 24.sp, letterSpacing = (-0.1).sp)
            isCompactWidth || isLargeFontScale -> base.copy(fontSize = 21.sp, lineHeight = 26.sp, letterSpacing = (-0.1).sp)
            else -> base.copy(fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.2).sp)
        }
    }
    val base = HabitatTextTokens.EngravedDisplay
    return when {
        isCompactWidth && isLargeFontScale -> base.copy(
            fontSize = 18.sp,
            lineHeight = 23.sp,
            letterSpacing = 0.8.sp,
        )
        isCompactWidth || isLargeFontScale -> base.copy(
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = 1.1.sp,
        )
        else -> base
    }
}

@Composable
fun scaledEngravedHero(
    isCompactWidth: Boolean = false,
    isLargeFontScale: Boolean = LocalDensity.current.fontScale >= 1.15f,
): TextStyle {
    val useSerif = LocalHabitatStyle.current.engravedSerifEnabled
    if (!useSerif) {
        val base = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
        return when {
            isCompactWidth && isLargeFontScale -> base.copy(fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = 0.sp)
            isCompactWidth || isLargeFontScale -> base.copy(fontSize = 19.sp, lineHeight = 24.sp, letterSpacing = 0.sp)
            else -> base.copy(fontSize = 21.sp, lineHeight = 26.sp, letterSpacing = (-0.1).sp)
        }
    }
    val base = HabitatTextTokens.EngravedHeroTitle
    return when {
        isCompactWidth && isLargeFontScale -> base.copy(
            fontSize = 16.sp,
            lineHeight = 21.sp,
            letterSpacing = 0.8.sp,
        )
        isCompactWidth || isLargeFontScale -> base.copy(
            fontSize = 18.sp,
            lineHeight = 23.sp,
            letterSpacing = 1.1.sp,
        )
        else -> base
    }
}

@Composable
fun scaledEngravedEyebrow(
    isCompactWidth: Boolean = false,
    isLargeFontScale: Boolean = LocalDensity.current.fontScale >= 1.15f,
): TextStyle {
    val useSerif = LocalHabitatStyle.current.engravedSerifEnabled
    if (!useSerif) {
        val base = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = if (isCompactWidth || isLargeFontScale) 0.4.sp else 0.7.sp,
        )
        return base
    }
    val base = HabitatTextTokens.EngravedEyebrow
    return if (isCompactWidth || isLargeFontScale) {
        base.copy(fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 1.0.sp)
    } else {
        base
    }
}

/**
 * Inset-aware full-page shell respecting status bar, display cutout, IME, and navigation bar.
 * Exposes [HabitatResponsiveMetrics] computed strictly from available constraints.
 */
@Composable
fun HabitatPageScaffold(
    modifier: Modifier = Modifier,
    applyTopInsets: Boolean = false,
    applyBottomInsets: Boolean = false,
    applyCutoutInsets: Boolean = false,
    contentAlignment: Alignment = Alignment.TopCenter,
    content: @Composable (HabitatResponsiveMetrics) -> Unit,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .then(if (applyTopInsets) Modifier.statusBarsPadding() else Modifier)
            .then(if (applyCutoutInsets) Modifier.displayCutoutPadding() else Modifier)
            .then(if (applyBottomInsets) Modifier.navigationBarsPadding().imePadding() else Modifier),
        contentAlignment = contentAlignment,
    ) {
        val metrics = rememberResponsiveMetrics(maxWidthDp = maxWidth)
        content(metrics)
    }
}

/**
 * Consistent editorial section header with engraved/mono eyebrow + optional trailing action.
 */
@Composable
fun HabitatSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val semantics = HabitatTheme.colors
    val largeFont = LocalDensity.current.fontScale >= 1.15f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HabitatMono,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = if (largeFont) 0.7.sp else 1.2.sp,
                ),
                color = semantics.mutedCaption,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = semantics.mutedCaption.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

/**
 * Elevated flat surface container with subtle single-stroke hairline border (avoids double borders).
 */
@Composable
fun HabitatSurfaceCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    borderTint: Color? = null,
    containerColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(HabitatTokens.cardPadding),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val semantics = HabitatTheme.colors
    val shape = RoundedCornerShape(HabitatTokens.cardCorner)
    val bg = containerColor ?: if (elevated) semantics.cardElevated else semantics.cardSolid
    val border = borderTint ?: semantics.subtleBorder.copy(alpha = if (elevated) 0.78f else 0.55f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg, shape)
            .border(BorderStroke(0.75.dp, border), shape)
            .then(
                if (onClick != null) {
                    Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/**
 * Accessible >=48dp setting row that wraps gracefully at 1.3x fontScale without collisions.
 */
@Composable
fun HabitatSettingRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    leadingTint: Color? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val semantics = HabitatTheme.colors
    val monochromeIcons = LocalHabitatMonochromeSettingsIcons.current
    val shape = RoundedCornerShape(HabitatTokens.controlCorner)
    val resolvedTint = if (monochromeIcons) semantics.mutedCaption else (leadingTint ?: MaterialTheme.colorScheme.primary)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (leadingIcon != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(resolvedTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = resolvedTint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = HabitatTextTokens.RowTitle.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = HabitatTextTokens.RowSubtitle,
                    color = semantics.mutedCaption,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

/**
 * Polished empty-state card with crisp icon, clear explanation, and optional primary action.
 */
@Composable
fun HabitatEmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val semantics = HabitatTheme.colors
    HabitatSurfaceCard(
        modifier = modifier,
        elevated = false,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 22.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = semantics.mutedCaption,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(2.dp))
                HabitatPillButton(
                    onClick = onAction,
                    minHeight = HabitatTokens.minTouchTarget,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Text(actionLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

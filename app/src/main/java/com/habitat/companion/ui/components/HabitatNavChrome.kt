package com.habitat.companion.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.habitat.companion.feature.settings.walkthroughTarget
import com.habitat.companion.ui.state.BarStyle
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.core.theme.HabitatMotion
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.MotionPreset
import com.habitat.companion.core.theme.performHabitatHaptic

/** Top-level navigation destination pairing a tab identifier with its label and icon states. */
data class HabitatNavDestination(
    val id: HabitatTabId,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

/**
 * Dynamic adaptive bottom dock driven by NavigationConfig (BarStyle + showLabels + 2..5 tabs)
 * and ThemeTone (Standard floating geometric pill vs Abyssal razor monolithic flat crimson-ruled dock).
 */
@Composable
fun HabitatBottomDock(
    destinations: List<HabitatNavDestination>,
    selectedTabId: HabitatTabId,
    onSelect: (HabitatTabId) -> Unit,
    modifier: Modifier = Modifier,
    showLabels: Boolean = true,
    barStyle: BarStyle = BarStyle.COMPACT_PILL,
    onOpenCommandPalette: (() -> Unit)? = null,
) {
    val semantics = HabitatTheme.colors
    val feel = HabitatTheme.feel
    val visual = HabitatTheme.visual
    val frameCfg = LocalFrameConfig.current
    val rippleController = LocalDotMatrixController.current

    val isMonolithDock = visual.usesRazorNavRule || barStyle == BarStyle.STANDARD_M3
    val isPixelFramed = !visual.usesRazorNavRule && barStyle == BarStyle.PIXEL_FRAMED

    val dockShape = when {
        visual.usesRazorNavRule -> RoundedCornerShape(0.dp)
        barStyle == BarStyle.STANDARD_M3 -> RoundedCornerShape(0.dp)
        barStyle == BarStyle.PIXEL_FRAMED -> frameCfg.shapeFor(isHero = false, isCompact = true)
        else -> CircleShape
    }

    val dockBg = if (visual.usesRazorNavRule) {
        semantics.cardSolid.copy(alpha = 0.96f)
    } else {
        semantics.cardElevated.copy(alpha = if (feel.isAmoled) 0.94f else 0.95f)
    }
    val dockBorderColor = if (visual.usesRazorNavRule) {
        visual.engravedBorderColor
    } else {
        frameCfg.resolveBorderColor(MaterialTheme.colorScheme.onSurface, feel.isDark)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isMonolithDock) {
                    Modifier
                        .background(dockBg)
                        .border(0.75.dp, dockBorderColor)
                        .navigationBarsPadding()
                } else {
                    Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = if (!showLabels) 28.dp else 14.dp, vertical = 10.dp)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (showLabels) 66.dp else 56.dp)
                .clip(dockShape)
                .background(if (isMonolithDock) Color.Transparent else dockBg, dockShape)
                .then(
                    when {
                        isPixelFramed -> Modifier.pixelBorder(
                            shape = dockShape,
                            color = dockBorderColor,
                            widthDp = frameCfg.borderWidthDp.coerceAtLeast(1f).dp,
                        )
                        !isMonolithDock -> Modifier.border(
                            BorderStroke(
                                if (semantics.borderWidth > 0.dp) semantics.borderWidth else 0.75.dp,
                                semantics.subtleBorder,
                            ),
                            dockShape,
                        )
                        else -> Modifier
                    },
                )
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            destinations.forEach { dest ->
                NavChromeItem(
                    destination = dest,
                    selected = dest.id == selectedTabId,
                    showLabel = showLabels,
                    barStyle = barStyle,
                    onClick = { itemCenter ->
                        rippleController.triggerAtRoot(
                            offset = itemCenter,
                            strength = 0.95f,
                            tint = if (visual.usesRazorNavRule) visual.crimsonGlowColor else null,
                        )
                        onSelect(dest.id)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .let { m ->
                            val wt = when (dest.id) {
                                HabitatTabId.PLUGINS -> com.habitat.companion.feature.settings.WalkthroughTarget.NAV_TAB_TASKS
                                HabitatTabId.SHOP -> com.habitat.companion.feature.settings.WalkthroughTarget.NAV_TAB_SHOP
                                HabitatTabId.LEDGER -> com.habitat.companion.feature.settings.WalkthroughTarget.NAV_TAB_MORE
                                HabitatTabId.SETTINGS -> com.habitat.companion.feature.settings.WalkthroughTarget.NAV_TAB_SETTINGS
                                else -> null
                            }
                            if (wt != null) m.walkthroughTarget(wt, cornerRadius = 18.dp, padding = 4.dp) else m
                        }
                        .testTag("nav_tab_${dest.id.name.lowercase()}"),
                )
            }
        }
    }
}

/**
 * Vertically centered wrapContentHeight floating pill NavigationRail (>= 600dp tablet / landscape)
 * or razor monolithic rail in Abyssal Archive.
 */
@Composable
fun HabitatNavRail(
    destinations: List<HabitatNavDestination>,
    selectedTabId: HabitatTabId,
    onSelect: (HabitatTabId) -> Unit,
    modifier: Modifier = Modifier,
    showLabels: Boolean = true,
    barStyle: BarStyle = BarStyle.COMPACT_PILL,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val semantics = HabitatTheme.colors
    val feel = HabitatTheme.feel
    val visual = HabitatTheme.visual
    val frameCfg = LocalFrameConfig.current
    val rippleController = LocalDotMatrixController.current
    val railShape = when {
        visual.usesRazorNavRule -> PixelFrameShape(com.habitat.companion.ui.state.CornerStyle.SHARP_SQUARE)
        barStyle == BarStyle.PIXEL_FRAMED -> frameCfg.shapeFor(isHero = true)
        else -> RoundedCornerShape(32.dp)
    }
    val borderColor = if (visual.usesRazorNavRule) {
        visual.engravedBorderColor
    } else if (barStyle == BarStyle.PIXEL_FRAMED) {
        frameCfg.resolveBorderColor(MaterialTheme.colorScheme.onSurface, feel.isDark)
    } else {
        semantics.subtleBorder
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (footer != null) Arrangement.SpaceBetween else Arrangement.Center,
    ) {
        if (footer != null) {
            Spacer(modifier = Modifier.height(8.dp))
        }
        Column(
            modifier = Modifier
                .width(80.dp)
                .wrapContentHeight()
                .clip(railShape)
                .background(semantics.cardElevated.copy(alpha = 0.94f), railShape)
                .then(
                    if (barStyle == BarStyle.PIXEL_FRAMED || visual.usesRazorNavRule) {
                        Modifier.pixelBorder(railShape, borderColor, frameCfg.borderWidthDp.coerceAtLeast(1f).dp)
                    } else {
                        Modifier.border(0.75.dp, borderColor, railShape)
                    },
                )
                .padding(vertical = 14.dp, horizontal = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            destinations.forEach { dest ->
                NavChromeItem(
                    destination = dest,
                    selected = dest.id == selectedTabId,
                    showLabel = showLabels,
                    barStyle = barStyle,
                    onClick = { itemCenter ->
                        rippleController.triggerAtRoot(
                            offset = itemCenter,
                            strength = 0.9f,
                            tint = if (visual.usesRazorNavRule) visual.crimsonGlowColor else null,
                        )
                        onSelect(dest.id)
                    },
                    modifier = Modifier
                        .let { m ->
                            val wt = when (dest.id) {
                                HabitatTabId.PLUGINS -> com.habitat.companion.feature.settings.WalkthroughTarget.NAV_TAB_TASKS
                                HabitatTabId.SHOP -> com.habitat.companion.feature.settings.WalkthroughTarget.NAV_TAB_SHOP
                                HabitatTabId.LEDGER -> com.habitat.companion.feature.settings.WalkthroughTarget.NAV_TAB_MORE
                                HabitatTabId.SETTINGS -> com.habitat.companion.feature.settings.WalkthroughTarget.NAV_TAB_SETTINGS
                                else -> null
                            }
                            if (wt != null) m.walkthroughTarget(wt, cornerRadius = 18.dp, padding = 4.dp) else m
                        }
                        .testTag("rail_tab_${dest.id.name.lowercase()}"),
                )
            }
        }
        if (footer != null) {
            Column(
                modifier = Modifier
                    .width(80.dp)
                    .padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = footer,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NavChromeItem(
    destination: HabitatNavDestination,
    selected: Boolean,
    showLabel: Boolean,
    barStyle: BarStyle,
    onClick: (Offset) -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val feel = HabitatTheme.feel
    val visual = HabitatTheme.visual
    val frameCfg = LocalFrameConfig.current
    val hintController = LocalHintController.current
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val boundsHolder = remember { NavItemBoundsHolder() }
    val hintId = remember(destination.id) { "tab_${destination.id.name.lowercase()}" }

    val capsuleScale = remember { Animatable(1f) }
    LaunchedEffect(selected, visual.glacialMotion) {
        if (selected && feel.motionPreset != MotionPreset.REDUCED && !visual.glacialMotion) {
            capsuleScale.animateTo(
                targetValue = 1f,
                animationSpec = keyframes {
                    durationMillis = 320
                    0.88f at 0
                    1.08f at 130
                    1f at 320
                },
            )
        }
    }

    val pillWidth by animateDpAsState(
        targetValue = if (selected) 52.dp else 30.dp,
        animationSpec = HabitatMotion.dpSpring(feel.motionPreset, glacial = visual.glacialMotion),
        label = "navCapsuleWidth",
    )
    val pillBg by animateColorAsState(
        targetValue = when {
            !selected -> Color.Transparent
            visual.usesRazorNavRule -> visual.crimsonGlowColor.copy(alpha = 0.14f)
            else -> MaterialTheme.colorScheme.primaryContainer
        },
        animationSpec = tween(200),
        label = "navCapsuleBg",
    )
    val iconColor by animateColorAsState(
        targetValue = when {
            selected && visual.usesRazorNavRule -> visual.crimsonGlowColor
            selected -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> semantics.mutedCaption
        },
        animationSpec = tween(200),
        label = "navIconColor",
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface else semantics.mutedCaption,
        animationSpec = tween(200),
        label = "navLabelColor",
    )
    val indicatorShape = when {
        visual.usesRazorNavRule -> RoundedCornerShape(0.dp)
        barStyle == BarStyle.PIXEL_FRAMED -> frameCfg.shapeFor(isCompact = true)
        else -> CircleShape
    }

    Column(
        modifier = modifier
            .onGloballyPositioned { coords ->
                boundsHolder.origin = coords.positionInRoot()
                boundsHolder.size = coords.size
            }
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(indicatorShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.Tab,
                onLongClick = {
                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    hintController.show(hintId, destination.label)
                },
                onClick = {
                    if (hintController.inspectMode) {
                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        hintController.show(hintId, destination.label)
                        return@combinedClickable
                    }
                    if (!selected) {
                        performHabitatHaptic(haptics, feel.hapticsLevel)
                    }
                    onClick(
                        Offset(
                            boundsHolder.origin.x + boundsHolder.size.width * 0.5f,
                            boundsHolder.origin.y + boundsHolder.size.height * 0.5f,
                        ),
                    )
                },
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (visual.usesRazorNavRule) {
            // Glowing crimson top active-rule indicator for Abyssal monolithic dock
            Box(
                modifier = Modifier
                    .width(if (selected) 36.dp else 0.dp)
                    .height(2.dp)
                    .background(if (selected) visual.crimsonGlowColor else Color.Transparent),
            )
        }
        Box(
            modifier = Modifier
                .width(pillWidth)
                .height(26.dp)
                .graphicsLayer {
                    scaleX = capsuleScale.value
                    scaleY = capsuleScale.value
                }
                .clip(indicatorShape)
                .background(pillBg, indicatorShape),
            contentAlignment = Alignment.Center,
        ) {
            Crossfade(
                targetState = selected,
                animationSpec = tween(180),
                label = "navIconCrossfade",
            ) { isSelected ->
                Icon(
                    imageVector = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
                    contentDescription = destination.label,
                    tint = iconColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (showLabel) {
            Text(
                text = if (visual.letterSpacedHeaders) destination.label.uppercase() else destination.label,
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private class NavItemBoundsHolder {
    var origin: Offset = Offset.Zero
    var size: IntSize = IntSize.Zero
}

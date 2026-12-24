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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.habitat.companion.core.theme.ButtonPhysicsRole
import com.habitat.companion.core.theme.HabitatConnectedGroupScope
import com.habitat.companion.core.theme.HabitatFeedback
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatMotion
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.MotionPreset
import com.habitat.companion.core.theme.NavigationChromeStyle
import com.habitat.companion.core.theme.TabIndicatorStyle
import com.habitat.companion.core.theme.burstKinematicsFor
import com.habitat.companion.core.theme.computeIndicatorSpan
import com.habitat.companion.core.theme.cookieScallopShape
import com.habitat.companion.core.theme.habitatButtonPhysics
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
    navigationChromeStyle: NavigationChromeStyle = NavigationChromeStyle.FLOATING_PILL,
    onOpenCommandPalette: (() -> Unit)? = null,
    pagerPositionProvider: (() -> Float)? = null,
    onDoubleTapActive: ((HabitatTabId) -> Unit)? = null,
    onLongPressTab: ((HabitatTabId) -> Unit)? = null,
) {
    val semantics = HabitatTheme.colors
    val feel = HabitatTheme.feel
    val visual = HabitatTheme.visual
    val frameCfg = LocalFrameConfig.current
    val rippleController = LocalDotMatrixController.current
    val burstController = LocalBurstController.current
    val tuning = LocalHabitatMotionTuning.current

    val useFloatingPill = navigationChromeStyle == NavigationChromeStyle.FLOATING_PILL && !visual.usesRazorNavRule
    val isMonolithDock = visual.usesRazorNavRule || (!useFloatingPill && barStyle == BarStyle.STANDARD_M3)
    val isPixelFramed = !visual.usesRazorNavRule && barStyle == BarStyle.PIXEL_FRAMED && !useFloatingPill

    val dockShape = when {
        useFloatingPill -> CircleShape
        visual.usesRazorNavRule -> RoundedCornerShape(0.dp)
        barStyle == BarStyle.STANDARD_M3 -> RoundedCornerShape(0.dp)
        barStyle == BarStyle.PIXEL_FRAMED -> frameCfg.shapeFor(isHero = false, isCompact = true)
        else -> CircleShape
    }

    val dockBg = if (visual.usesRazorNavRule) {
        semantics.cardSolid.copy(alpha = 0.96f)
    } else if (semantics.canvas == Color.Black) {
        Color(0xFF0A0C10).copy(alpha = 0.95f)
    } else {
        semantics.cardElevated.copy(alpha = if (feel.isAmoled) 0.94f else 0.96f)
    }
    val dockBorderColor = if (visual.usesRazorNavRule) {
        visual.engravedBorderColor
    } else if (useFloatingPill) {
        semantics.subtleBorder
    } else {
        frameCfg.resolveBorderColor(MaterialTheme.colorScheme.onSurface, feel.isDark)
    }

    // In FLOATING_PILL mode, detach Settings into its own crisp circular quick button (Metrolist chrome!)
    val settingsDest = if (useFloatingPill) destinations.firstOrNull { it.id == HabitatTabId.SETTINGS } else null
    val primaryDestinations = if (settingsDest != null) destinations.filter { it.id != HabitatTabId.SETTINGS } else destinations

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
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.36f to semantics.canvas.copy(alpha = 0.72f),
                                1f to semantics.canvas.copy(alpha = 0.94f),
                            ),
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = if (!showLabels && settingsDest == null) 28.dp else 14.dp, vertical = 10.dp)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val indicatorColor = if (visual.usesRazorNavRule) {
                visual.crimsonGlowColor.copy(alpha = 0.22f)
            } else {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
            }
            val underlineColor = if (visual.usesRazorNavRule) visual.crimsonGlowColor else MaterialTheme.colorScheme.primary
            val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val indStyle = if (tuning.effectiveReduceMotion) TabIndicatorStyle.INSTANT else tuning.tabIndicatorStyle
            val selectedPrimaryIdx = primaryDestinations.indexOfFirst { it.id == selectedTabId }
            val hasContinuousTrack = pagerPositionProvider != null && primaryDestinations.isNotEmpty() &&
                (settingsDest == null || selectedPrimaryIdx >= 0)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = if (showLabels) 64.dp else 54.dp)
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
                                    dockBorderColor,
                                ),
                                dockShape,
                            )
                            else -> Modifier
                        },
                    )
                    .then(
                        if (hasContinuousTrack) {
                            Modifier.drawWithCache {
                                val padPx = 6.dp.toPx()
                                val barH = if (indStyle == TabIndicatorStyle.UNDERLINE_GLIDE) 3.dp.toPx() else (size.height - 14.dp.toPx()).coerceAtLeast(28.dp.toPx())
                                val barTop = if (indStyle == TabIndicatorStyle.UNDERLINE_GLIDE) size.height - 6.dp.toPx() else (size.height - barH) * 0.5f
                                val corner = if (visual.usesRazorNavRule) 2.dp.toPx() else barH * 0.5f
                                onDrawBehind {
                                    val usableW = (size.width - padPx * 2f).coerceAtLeast(1f)
                                    val rawPos = pagerPositionProvider?.invoke() ?: selectedPrimaryIdx.coerceAtLeast(0).toFloat()
                                    val clampedForPrimary = rawPos.coerceIn(0f, (primaryDestinations.size - 1).coerceAtLeast(0).toFloat())
                                    if (settingsDest == null || rawPos <= primaryDestinations.size - 0.55f) {
                                        val span = computeIndicatorSpan(
                                            position = clampedForPrimary,
                                            tabCount = primaryDestinations.size,
                                            style = indStyle,
                                            isRtl = isRtl,
                                        )
                                        val x0 = padPx + span.start * usableW + 3.dp.toPx()
                                        val x1 = padPx + span.end * usableW - 3.dp.toPx()
                                        val w = (x1 - x0).coerceAtLeast(6.dp.toPx())
                                        drawRoundRect(
                                            color = if (indStyle == TabIndicatorStyle.UNDERLINE_GLIDE) underlineColor else indicatorColor,
                                            topLeft = Offset(x0, barTop),
                                            size = Size(w, barH),
                                            cornerRadius = CornerRadius(corner, corner),
                                        )
                                    }
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                HabitatConnectedGroupScope(itemCount = primaryDestinations.size) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = if (showLabels) 64.dp else 54.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        primaryDestinations.forEachIndexed { idx, dest ->
                            NavChromeItem(
                                destination = dest,
                                selected = dest.id == selectedTabId,
                                showLabel = showLabels,
                                barStyle = barStyle,
                                drawOwnPill = !hasContinuousTrack,
                                groupIndex = idx,
                                onClick = { itemCenter ->
                                    rippleController.triggerAtRoot(
                                        offset = itemCenter,
                                        strength = 0.85f,
                                        tint = if (visual.usesRazorNavRule) visual.crimsonGlowColor else null,
                                    )
                                    if (dest.id == selectedTabId) {
                                        onDoubleTapActive?.invoke(dest.id)
                                    } else {
                                        onSelect(dest.id)
                                    }
                                },
                                onLongClick = {
                                    onLongPressTab?.invoke(dest.id) ?: onOpenCommandPalette?.invoke()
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

            // Detached circular Settings quick button (FLOATING_PILL mode) with 120Hz button physics
            if (settingsDest != null) {
                val isSelected = selectedTabId == HabitatTabId.SETTINGS
                val boundsHolder = remember { NavItemBoundsHolder() }
                val primaryColor = MaterialTheme.colorScheme.primary
                Surface(
                    shape = CircleShape,
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else dockBg,
                    border = BorderStroke(
                        width = if (isSelected) 1.25.dp else 0.75.dp,
                        color = if (isSelected) primaryColor.copy(alpha = 0.6f) else dockBorderColor,
                    ),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .size(if (showLabels) 60.dp else 54.dp)
                        .onGloballyPositioned { coords ->
                            boundsHolder.origin = coords.positionInRoot()
                            boundsHolder.size = coords.size
                        }
                        .clip(CircleShape)
                        .habitatButtonPhysics(
                            role = ButtonPhysicsRole.ICON_FAB,
                            rimColor = primaryColor,
                            isLightSurface = !feel.isDark,
                            onClick = { onSelect(HabitatTabId.SETTINGS) },
                        )
                        .walkthroughTarget(
                            com.habitat.companion.feature.settings.WalkthroughTarget.NAV_TAB_SETTINGS,
                            cornerRadius = 30.dp,
                            padding = 4.dp,
                        )
                        .testTag("nav_tab_settings"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isSelected) settingsDest.selectedIcon else settingsDest.unselectedIcon,
                            contentDescription = settingsDest.label,
                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else semantics.mutedCaption,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Optional Metrolist-style **Floating Live-Focus Pill** hovering above the bottom dock whenever
 * a focus sprint is active. Features a rotating `cookieScallopShape` emblem + circular progress
 * arc + leaf-isolated `MM:SS` countdown + Pause/Resume + Stop buttons. Hidden when idle.
 */
@Composable
fun FloatingLiveFocusBar(
    title: String,
    remainingSeconds: Int,
    progress: Float,
    paused: Boolean,
    onTapOpen: () -> Unit,
    onTogglePause: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    val primary = MaterialTheme.colorScheme.primary
    val shouldSpin = !paused && !tuning.reduceMotion

    val rotationDeg = if (shouldSpin) {
        val inf = rememberInfiniteTransition(label = "live_focus_spin")
        val deg by inf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
            label = "spin_deg",
        )
        deg
    } else {
        0f
    }

    val mm = (remainingSeconds.coerceAtLeast(0)) / 60
    val ss = (remainingSeconds.coerceAtLeast(0)) % 60
    val countdownText = remember(mm, ss) { "%02d:%02d".format(mm, ss) }
    val clampedProgress = progress.coerceIn(0f, 1f)

    Surface(
        shape = CircleShape,
        color = if (semantics.canvas == Color.Black) Color(0xFF101318).copy(alpha = 0.96f) else semantics.cardElevated.copy(alpha = 0.97f),
        border = BorderStroke(1.dp, primary.copy(alpha = 0.45f)),
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(CircleShape)
            .clickable(onClick = onTapOpen)
            .testTag("floating_live_focus_bar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Rotating scalloped emblem + circular progress arc
            Box(
                modifier = Modifier.size(40.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .graphicsLayer { rotationZ = rotationDeg }
                        .clip(cookieScallopShape(lobes = 10, depth = 0.09f))
                        .background(primary.copy(alpha = if (paused) 0.30f else 0.92f)),
                )
                Canvas(modifier = Modifier.size(38.dp)) {
                    val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(
                        color = primary.copy(alpha = 0.22f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = stroke,
                    )
                    drawArc(
                        color = primary,
                        startAngle = -90f,
                        sweepAngle = 360f * clampedProgress,
                        useCenter = false,
                        style = stroke,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title.ifBlank { "Focus Sprint" },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (paused) "$countdownText · Paused" else "$countdownText remaining",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HabitatMono,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (paused) semantics.warning else primary,
                    maxLines = 1,
                )
            }

            IconButton(
                onClick = onTogglePause,
                modifier = Modifier.testTag("floating_focus_pause_button"),
            ) {
                Icon(
                    imageVector = if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = if (paused) "Resume focus" else "Pause focus",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(
                onClick = onStop,
                modifier = Modifier.testTag("floating_focus_stop_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = "Stop focus",
                    tint = semantics.danger,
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
    pagerPositionProvider: (() -> Float)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val semantics = HabitatTheme.colors
    val feel = HabitatTheme.feel
    val visual = HabitatTheme.visual
    val frameCfg = LocalFrameConfig.current
    val rippleController = LocalDotMatrixController.current
    val tuning = LocalHabitatMotionTuning.current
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
    val indStyle = if (tuning.effectiveReduceMotion) TabIndicatorStyle.INSTANT else tuning.tabIndicatorStyle
    val indicatorColor = if (visual.usesRazorNavRule) {
        visual.crimsonGlowColor.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
    }
    val underlineColor = if (visual.usesRazorNavRule) visual.crimsonGlowColor else MaterialTheme.colorScheme.primary
    val selectedIdx = destinations.indexOfFirst { it.id == selectedTabId }.coerceAtLeast(0)
    val hasContinuousTrack = pagerPositionProvider != null && destinations.isNotEmpty()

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
                .then(
                    if (hasContinuousTrack) {
                        Modifier.drawWithCache {
                            val padY = 14.dp.toPx()
                            val barW = if (indStyle == TabIndicatorStyle.UNDERLINE_GLIDE) 3.dp.toPx() else (size.width - 14.dp.toPx()).coerceAtLeast(48.dp.toPx())
                            val barLeft = if (indStyle == TabIndicatorStyle.UNDERLINE_GLIDE) 6.dp.toPx() else (size.width - barW) * 0.5f
                            val corner = if (visual.usesRazorNavRule) 2.dp.toPx() else 16.dp.toPx()
                            onDrawBehind {
                                val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
                                val rawPos = (pagerPositionProvider?.invoke() ?: selectedIdx.toFloat())
                                    .coerceIn(0f, (destinations.size - 1).coerceAtLeast(0).toFloat())
                                val span = computeIndicatorSpan(
                                    position = rawPos,
                                    tabCount = destinations.size,
                                    style = indStyle,
                                    isRtl = false,
                                )
                                val y0 = padY + span.start * usableH + 3.dp.toPx()
                                val y1 = padY + span.end * usableH - 3.dp.toPx()
                                val h = (y1 - y0).coerceAtLeast(12.dp.toPx())
                                drawRoundRect(
                                    color = if (indStyle == TabIndicatorStyle.UNDERLINE_GLIDE) underlineColor else indicatorColor,
                                    topLeft = Offset(barLeft, y0),
                                    size = Size(barW, h),
                                    cornerRadius = CornerRadius(corner, corner),
                                )
                            }
                        }
                    } else {
                        Modifier
                    },
                )
                .padding(vertical = 14.dp, horizontal = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            destinations.forEachIndexed { idx, dest ->
                NavChromeItem(
                    destination = dest,
                    selected = dest.id == selectedTabId,
                    showLabel = showLabels,
                    barStyle = barStyle,
                    drawOwnPill = !hasContinuousTrack,
                    groupIndex = idx,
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
    drawOwnPill: Boolean = true,
    groupIndex: Int = -1,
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
                .background(if (drawOwnPill) pillBg else Color.Transparent, indicatorShape),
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

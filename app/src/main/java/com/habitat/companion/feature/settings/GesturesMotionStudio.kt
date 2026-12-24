package com.habitat.companion.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.theme.ButtonPhysicsProfile
import com.habitat.companion.core.theme.ButtonPhysicsRole
import com.habitat.companion.core.theme.EdgeGuardDpOption
import com.habitat.companion.core.theme.HabitatConnectedGroupScope
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.HapticStrength
import com.habitat.companion.core.theme.HomePullDownAction
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.MotionCalibration
import com.habitat.companion.core.theme.SpringSnappiness
import com.habitat.companion.core.theme.TabDoubleTapAction
import com.habitat.companion.core.theme.TabIndicatorStyle
import com.habitat.companion.core.theme.TabLongPressAction
import com.habitat.companion.core.theme.TabSwitchSpeed
import com.habitat.companion.core.theme.TabTransitionStyle
import com.habitat.companion.core.theme.TaskSwipeLeftAction
import com.habitat.companion.core.theme.TaskSwipeRightAction
import com.habitat.companion.core.theme.TopStripSwipeAction
import com.habitat.companion.core.theme.computeIndicatorSpan
import com.habitat.companion.core.theme.effectiveTabTransitionStyle
import com.habitat.companion.core.theme.habitatButtonPhysics
import com.habitat.companion.core.theme.habitatTabTransition
import com.habitat.companion.core.theme.resolveSpatialSpring
import com.habitat.companion.ui.components.HabitatDottedSlider
import com.habitat.companion.ui.components.HabitatExpressiveSwitch
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import kotlinx.coroutines.launch

/**
 * Dedicated Phase 10 `Gestures & Motion` Settings Tab with a live Interactive Sandbox
 * (mini 3-page `Home · Tasks · Shop` tab switcher + live 120Hz Button Physics Test Pad),
 * single source of truth for tab transitions, indicators, button physics, app-wide gestures,
 * shared feedback (honoring Android OS "Remove animations"), and per-device Edge Back Guard.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GesturesMotionStudio(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    highlightKey: String? = null,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val feel = HabitatTheme.feel
    val tuning = LocalHabitatMotionTuning.current
    val scope = rememberCoroutineScope()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val tabStyle = TabTransitionStyle.fromName(state.tabTransitionStyle)
    val indicatorStyle = TabIndicatorStyle.fromName(state.tabIndicatorStyle)
    val speed = TabSwitchSpeed.fromName(state.tabSwitchSpeed)
    val snappiness = SpringSnappiness.fromName(state.springSnappiness)
    val physicsProfile = ButtonPhysicsProfile.fromName(state.buttonPhysicsProfile)
    val homePull = HomePullDownAction.fromName(state.homePullDownAction)
    val topStrip = TopStripSwipeAction.fromName(state.topStripSwipeAction)
    val doubleTap = TabDoubleTapAction.fromName(state.tabDoubleTapAction)
    val longPress = TabLongPressAction.fromName(state.tabLongPressAction)
    val swipeRight = TaskSwipeRightAction.fromName(state.taskSwipeRightAction)
    val swipeLeft = TaskSwipeLeftAction.fromName(state.taskSwipeLeftAction)
    val edgeGuard = EdgeGuardDpOption.fromDp(state.edgeGuardDp)
    val haptics = HapticStrength.fromName(state.hapticStrength)
    val calibration = MotionCalibration.fromName(state.motionCalibration)

    var sandboxExpanded by rememberSaveable { mutableStateOf(true) }
    var advancedExpanded by rememberSaveable { mutableStateOf(false) }
    var lockedShakeCount by remember { mutableIntStateOf(0) }
    var lastTapLabel by remember { mutableStateOf("Tap or press-drag any pad control") }

    val osReduced = tuning.osAnimatorScale <= 0f
    val cardShape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("gestures_motion_studio"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // OS Reduced-Motion Status Banner when active
        if (osReduced || state.accessibility.reduceMotion) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().testTag("gm_reduced_motion_banner"),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (osReduced) "Android \"Remove animations\" is active" else "Reduce Motion is active",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "Tabs safely switch with Crossfade and button physics run flat with instant feedback.",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                }
            }
        }

        // --- PINNED COLLAPSIBLE LIVE INTERACTIVE SANDBOX ---
        Surface(
            shape = cardShape,
            color = semantics.cardElevated,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth().testTag("gm_sandbox_card"),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { sandboxExpanded = !sandboxExpanded }
                        .testTag("gm_sandbox_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Interactive Sandbox",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "${tabStyle.label} · ${indicatorStyle.label} · ${physicsProfile.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = if (sandboxExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (sandboxExpanded) "Collapse sandbox" else "Expand sandbox",
                    )
                }

                AnimatedVisibility(visible = sandboxExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Mini 3-page swipeable tab demo
                        val sandboxLabels = listOf("Home", "Tasks", "Shop")
                        val sandboxIcons = listOf(Icons.Rounded.Home, Icons.Rounded.CheckCircle, Icons.Rounded.Storefront)
                        val sandboxPager = rememberPagerState(initialPage = 0, pageCount = { 3 })
                        val effStyle = effectiveTabTransitionStyle(tabStyle, state.accessibility.reduceMotion, tuning.osAnimatorScale)
                        val effInd = if (tuning.effectiveReduceMotion) TabIndicatorStyle.INSTANT else indicatorStyle
                        val primaryColor = MaterialTheme.colorScheme.primary
                        val pillColor = MaterialTheme.colorScheme.primaryContainer

                        HorizontalPager(
                            state = sandboxPager,
                            beyondViewportPageCount = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(semantics.canvas.copy(alpha = 0.7f)),
                        ) { page ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(semantics.cardHighest)
                                    .habitatTabTransition(
                                        style = effStyle,
                                        pageOffsetProvider = {
                                            (sandboxPager.currentPage - page) + sandboxPager.currentPageOffsetFraction
                                        },
                                        accentColor = primaryColor,
                                        isRtl = isRtl,
                                        parallaxDepth = state.parallaxDepth,
                                        tiltIntensity = state.tiltIntensity,
                                        reduceMotion = tuning.effectiveReduceMotion,
                                        cornerRadiusDp = 12f,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(sandboxIcons[page], contentDescription = null, tint = primaryColor)
                                    Column {
                                        Text(
                                            text = sandboxLabels[page],
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        )
                                        Text(
                                            text = "Drag sideways · ${effStyle.label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = semantics.mutedCaption,
                                        )
                                    }
                                }
                            }
                        }

                        // Mini morphing pill dock synced 1:1 to sandboxPager
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(CircleShape)
                                .background(semantics.cardHighest)
                                .drawWithCache {
                                    val padPx = 4.dp.toPx()
                                    val barH = if (effInd == TabIndicatorStyle.UNDERLINE_GLIDE) 3.dp.toPx() else size.height - 8.dp.toPx()
                                    val barTop = if (effInd == TabIndicatorStyle.UNDERLINE_GLIDE) size.height - 6.dp.toPx() else (size.height - barH) * 0.5f
                                    onDrawBehind {
                                        val usableW = (size.width - padPx * 2f).coerceAtLeast(1f)
                                        val pos = (sandboxPager.currentPage + sandboxPager.currentPageOffsetFraction).coerceIn(0f, 2f)
                                        val span = computeIndicatorSpan(pos, 3, effInd, isRtl)
                                        val x0 = padPx + span.start * usableW + 2.dp.toPx()
                                        val x1 = padPx + span.end * usableW - 2.dp.toPx()
                                        drawRoundRect(
                                            color = if (effInd == TabIndicatorStyle.UNDERLINE_GLIDE) primaryColor else pillColor,
                                            topLeft = Offset(x0, barTop),
                                            size = Size((x1 - x0).coerceAtLeast(6.dp.toPx()), barH),
                                            cornerRadius = CornerRadius(barH * 0.5f, barH * 0.5f),
                                        )
                                    }
                                },
                        ) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                sandboxLabels.forEachIndexed { idx, label ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxSize()
                                            .clickable {
                                                scope.launch {
                                                    if (tuning.effectiveReduceMotion || !state.animateTabOnTap) {
                                                        sandboxPager.scrollToPage(idx)
                                                    } else {
                                                        sandboxPager.animateScrollToPage(
                                                            page = idx,
                                                            animationSpec = resolveSpatialSpring(snappiness, speed),
                                                        )
                                                    }
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (sandboxPager.currentPage == idx) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            color = if (sandboxPager.currentPage == idx) primaryColor else semantics.mutedCaption,
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.5f))

                        // Live Button Physics Test Pad
                        Text(
                            text = "Button Physics Test Pad · $lastTapLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = primaryColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .habitatButtonPhysics(
                                        role = ButtonPhysicsRole.PRIMARY_CTA,
                                        profileOverride = physicsProfile,
                                        rimColor = Color.White,
                                        isLightSurface = false,
                                        onClick = { lastTapLabel = "Primary CTA fired" },
                                    )
                                    .testTag("gm_pad_primary"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("Primary CTA", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .habitatButtonPhysics(
                                        role = ButtonPhysicsRole.DESTRUCTIVE,
                                        profileOverride = physicsProfile,
                                        lockedShakeTrigger = lockedShakeCount,
                                        rimColor = semantics.danger,
                                        isLightSurface = !feel.isDark,
                                        onClick = {
                                            lockedShakeCount++
                                            lastTapLabel = "Locked shake triggered"
                                        },
                                    )
                                    .testTag("gm_pad_locked_shake"),
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Locked Shake", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                                }
                            }
                        }

                        HabitatConnectedGroupScope(itemCount = 3) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                                listOf("Prev", "Action", "Next").forEachIndexed { idx, lbl ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (idx == 1) MaterialTheme.colorScheme.tertiaryContainer else semantics.cardHighest,
                                        modifier = Modifier
                                            .weight(if (idx == 1) 1.3f else 1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .habitatButtonPhysics(
                                                role = ButtonPhysicsRole.CONNECTED_GROUP,
                                                profileOverride = physicsProfile,
                                                groupIndex = idx,
                                                rimColor = primaryColor,
                                                isLightSurface = !feel.isDark,
                                                onClick = { lastTapLabel = "Group '$lbl' tapped" },
                                            ),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(lbl, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- SECTION 1: Tab Switching & Animations ---
        GmSectionCard(title = "1 · Tab Switching & Animations", subtitle = "${tabStyle.label} · ${indicatorStyle.label} · ${speed.label}") {
            GmSwitchRow("Swipe between main tabs", "Drag anywhere to switch Home, Tasks, Shop, More & Settings", state.swipeMainTabsEnabled) {
                viewModel.updateGesturesMotion { s -> s.copy(swipeMainTabsEnabled = it) }
            }
            GmSwitchRow("Swipe between sub-tabs", "Enable swiping inside Tasks (Today/Anki) and More sections", state.swipeSubTabsEnabled) {
                viewModel.updateGesturesMotion { s -> s.copy(swipeSubTabsEnabled = it) }
            }
            GmDropdownRow("Tab Transition Style", tabStyle.label, TabTransitionStyle.entries, { it.label }) {
                viewModel.updateGesturesMotion { s -> s.copy(tabTransitionStyle = it.name) }
            }
            GmDropdownRow("Tab Indicator Morph", indicatorStyle.label, TabIndicatorStyle.entries, { it.label }) {
                viewModel.updateGesturesMotion { s -> s.copy(tabIndicatorStyle = it.name) }
            }
            GmDropdownRow("Switch Speed", speed.label, TabSwitchSpeed.entries, { it.label }) {
                viewModel.updateGesturesMotion { s -> s.copy(tabSwitchSpeed = it.name) }
            }
            GmSwitchRow("Animate on tab tap", "Smoothly glide instead of jumping immediately", state.animateTabOnTap) {
                viewModel.updateGesturesMotion { s -> s.copy(animateTabOnTap = it) }
            }
            GmSwitchRow("Wrap around tabs", "Optional continuous loop from Settings back to Home", state.wrapAroundTabs) {
                viewModel.updateGesturesMotion { s -> s.copy(wrapAroundTabs = it) }
            }
        }

        // --- SECTION 2: Button Physics & Feel ---
        GmSectionCard(title = "2 · Button Physics & Feel", subtitle = "${physicsProfile.label} · Area-preserving 120Hz GPU springs") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ButtonPhysicsProfile.entries.forEach { profile ->
                    FilterChip(
                        selected = physicsProfile == profile,
                        onClick = { viewModel.updateGesturesMotion { s -> s.copy(buttonPhysicsProfile = profile.name) } },
                        label = { Text(profile.label) },
                        modifier = Modifier.height(48.dp).testTag("gm_physics_${profile.name.lowercase()}"),
                    )
                }
            }
            GmSwitchRow("Contact-point rim glow", "Subtle ink/light bloom strictly at finger touch point", state.touchPointRimGlowEnabled) {
                viewModel.updateGesturesMotion { s -> s.copy(touchPointRimGlowEnabled = it) }
            }
            GmSwitchRow("Neighbor magnetic ripple", "Adjacent buttons subtly yield apart in connected groups", state.neighborMagneticRippleEnabled) {
                viewModel.updateGesturesMotion { s -> s.copy(neighborMagneticRippleEnabled = it) }
            }
            GmSwitchRow("Locked micro-shake", "Tactile horizontal nudge when a control is unavailable", state.lockedShakeEnabled) {
                viewModel.updateGesturesMotion { s -> s.copy(lockedShakeEnabled = it) }
            }
        }

        // --- SECTION 3: App-Wide Gestures ---
        GmSectionCard(title = "3 · App-Wide Gestures", subtitle = "Every gesture has a single-tap alternative (WCAG 2.5.7)") {
            GmDropdownRow("Home Pull-Down", homePull.label, HomePullDownAction.entries, { it.label }) {
                viewModel.updateGesturesMotion { s -> s.copy(homePullDownAction = it.name) }
            }
            GmDropdownRow("Top Strip Swipe-Down", topStrip.label, TopStripSwipeAction.entries, { it.label }) {
                viewModel.updateGesturesMotion { s -> s.copy(topStripSwipeAction = it.name) }
            }
            GmDropdownRow("Active Tab Double-Tap", doubleTap.label, TabDoubleTapAction.entries, { it.label }) {
                viewModel.updateGesturesMotion { s -> s.copy(tabDoubleTapAction = it.name) }
            }
            GmDropdownRow("Tab Long-Press", longPress.label, TabLongPressAction.entries, { it.label }) {
                viewModel.updateGesturesMotion { s -> s.copy(tabLongPressAction = it.name) }
            }
            GmDropdownRow("Task Swipe Right", swipeRight.label, TaskSwipeRightAction.entries, { it.label }) {
                viewModel.updateGesturesMotion { s -> s.copy(taskSwipeRightAction = it.name) }
            }
            GmDropdownRow("Task Swipe Left", swipeLeft.label, TaskSwipeLeftAction.entries, { it.label }) {
                viewModel.updateGesturesMotion { s -> s.copy(taskSwipeLeftAction = it.name) }
            }
            GmSwitchRow("Boss vertical stage swipe", "Swipe up/down between Window, Half, and Full engravings", state.bossStageVerticalSwipeEnabled) {
                viewModel.updateGesturesMotion { s -> s.copy(bossStageVerticalSwipeEnabled = it) }
            }
            GmSwitchRow("Show gesture hints", "Subtle one-line affordance tips on new gestures", state.showGestureHints) {
                viewModel.updateGesturesMotion { s -> s.copy(showGestureHints = it) }
            }
        }

        // --- SECTION 4: Shared Feedback (Single source of truth) ---
        GmSectionCard(title = "4 · Shared Feedback", subtitle = "${calibration.label} · Haptics: ${haptics.label}") {
            GmDropdownRow("Motion Scheme & Calibration", calibration.label, MotionCalibration.entries, { it.label }) {
                viewModel.setMotionCalibration(it)
            }
            GmDropdownRow("Haptic Strength", haptics.label, HapticStrength.entries, { it.label }) {
                viewModel.setHapticStrength(it)
            }
            GmSwitchRow("Reduce Motion", "Calms springs, pauses ambient waves, disables bursts", state.accessibility.reduceMotion) {
                viewModel.setReduceMotion(it)
            }
            Text(
                text = "OS \"Remove animations\": ${if (osReduced) "ON (forcing calm mode)" else "Off (${tuning.osAnimatorScale}x)"}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = semantics.mutedCaption,
            )
        }

        // --- SECTION 5: Advanced Gesture & Physics Tuning (Collapsed by default) ---
        Surface(
            shape = cardShape,
            color = semantics.cardElevated,
            border = BorderStroke(0.75.dp, semantics.subtleBorder),
            modifier = Modifier.fillMaxWidth().testTag("gm_advanced_card"),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { advancedExpanded = !advancedExpanded }
                        .testTag("gm_advanced_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "5 · Advanced Tuning & Edge Guard",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "Per-device Edge Guard (${edgeGuard.label}), spring snappiness & damping",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                    Icon(
                        imageVector = if (advancedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                    )
                }

                AnimatedVisibility(visible = advancedExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Strictly PER-DEVICE Edge Back Guard (excluded from sync)
                        Text(
                            text = "Back-Gesture Edge Guard (This Device Only)",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EdgeGuardDpOption.entries.forEach { opt ->
                                FilterChip(
                                    selected = edgeGuard == opt,
                                    onClick = { viewModel.updateGesturesMotion { s -> s.copy(edgeGuardDp = opt.dpValue) } },
                                    label = { Text(opt.label) },
                                    modifier = Modifier.height(48.dp).testTag("gm_edge_guard_${opt.dpValue}"),
                                )
                            }
                        }
                        GmDropdownRow("Spring Snappiness", snappiness.label, SpringSnappiness.entries, { it.label }) {
                            viewModel.updateGesturesMotion { s -> s.copy(springSnappiness = it.name) }
                        }
                        HabitatDottedSlider("Swipe Resistance", state.swipeResistance, 0.5f..1.5f, "${(state.swipeResistance * 100).toInt()}%", { v -> viewModel.updateGesturesMotion { it.copy(swipeResistance = v) } }, { viewModel.updateGesturesMotion { it.copy(swipeResistance = 1.0f) } })
                        HabitatDottedSlider("Parallax Depth", state.parallaxDepth, 0f..1f, "${(state.parallaxDepth * 100).toInt()}%", { v -> viewModel.updateGesturesMotion { it.copy(parallaxDepth = v) } }, { viewModel.updateGesturesMotion { it.copy(parallaxDepth = 0.55f) } })
                        HabitatDottedSlider("3D Tilt Intensity", state.tiltIntensity, 0f..1f, "${(state.tiltIntensity * 100).toInt()}%", { v -> viewModel.updateGesturesMotion { it.copy(tiltIntensity = v) } }, { viewModel.updateGesturesMotion { it.copy(tiltIntensity = 0.70f) } })
                        HabitatDottedSlider("Press Depth", state.buttonPressDepth, 0.88f..0.98f, "${(state.buttonPressDepth * 100).toInt()}%", { v -> viewModel.updateGesturesMotion { it.copy(buttonPressDepth = v) } }, { viewModel.updateGesturesMotion { it.copy(buttonPressDepth = 0.94f) } })
                        HabitatDottedSlider("Rebound Bounce", state.reboundBounce, 0f..1f, "${(state.reboundBounce * 100).toInt()}%", { v -> viewModel.updateGesturesMotion { it.copy(reboundBounce = v) } }, { viewModel.updateGesturesMotion { it.copy(reboundBounce = 0.65f) } })
                        HabitatDottedSlider("Magnetic Pull", state.magneticPullDp, 0f..6f, String.format("%.1fdp", state.magneticPullDp), { v -> viewModel.updateGesturesMotion { it.copy(magneticPullDp = v) } }, { viewModel.updateGesturesMotion { it.copy(magneticPullDp = 4.0f) } })
                        HabitatDottedSlider("Rim Glow Vibrance", state.vibranceRimGlow, 0f..1f, "${(state.vibranceRimGlow * 100).toInt()}%", { v -> viewModel.updateGesturesMotion { it.copy(vibranceRimGlow = v) } }, { viewModel.updateGesturesMotion { it.copy(vibranceRimGlow = 0.85f) } })

                        OutlinedButton(
                            onClick = { viewModel.resetGesturesAndMotion() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gm_reset_all_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reset Gestures & Motion")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GmSectionCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    val semantics = HabitatTheme.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption)
            }
            content()
        }
    }
}

@Composable
private fun GmSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val semantics = HabitatTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption)
        }
        HabitatExpressiveSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun <T> GmDropdownRow(
    title: String,
    selectedLabel: String,
    options: List<T>,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val semantics = HabitatTheme.colors
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(semantics.cardHighest.copy(alpha = 0.65f))
                .minimumInteractiveComponentSize()
                .clickable { expanded = true }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(selectedLabel, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(labelFor(opt)) },
                    onClick = {
                        expanded = false
                        onSelect(opt)
                    },
                )
            }
        }
    }
}

package com.habitat.companion.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.state.CornerStyle
import com.habitat.companion.core.theme.HabitatMotion
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.MotionPreset
import com.habitat.companion.core.theme.performHabitatHaptic
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Reusable M3 Expressive press surface modifier for dense scrolling rows.
 * Adapts spring damping smoothly when Abyssal Archive glacial motion is active.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.habitatPress(
    shape: Shape,
    backgroundColor: Color,
    enabled: Boolean = true,
    pressScale: Float = HabitatMotion.PRESS_SCALE,
    border: BorderStroke? = null,
    hapticOnClick: Boolean = true,
    role: Role = Role.Button,
    hintId: String? = null,
    hintValue: String? = null,
    onClick: () -> Unit,
): Modifier {
    val feel = HabitatTheme.feel
    val visual = HabitatTheme.visual
    val interactionSource = remember { MutableInteractionSource() }
    var visualPressed by remember { mutableStateOf(false) }

    LaunchedEffect(interactionSource) {
        var pressStartMs = 0L
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    pressStartMs = System.currentTimeMillis()
                    visualPressed = true
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    val elapsed = System.currentTimeMillis() - pressStartMs
                    val remain = (HabitatMotion.MIN_PRESS_HOLD_MS - elapsed).coerceAtLeast(0L)
                    if (remain > 0L) delay(remain)
                    visualPressed = false
                }
            }
        }
    }

    val targetScale = when {
        !visualPressed || !enabled -> 1f
        feel.motionPreset == MotionPreset.REDUCED -> 0.985f
        visual.glacialMotion -> 0.98f
        else -> pressScale
    }
    val scale = animateFloatAsState(
        targetValue = targetScale,
        animationSpec = HabitatMotion.floatSpring(feel.motionPreset, glacial = visual.glacialMotion),
        label = "habitatPressScale",
    )
    val haptics = LocalHapticFeedback.current

    val borderMod = if (border != null && border.width > 0.dp) {
        Modifier.border(border, shape)
    } else {
        Modifier
    }

    val hintController = LocalHintController.current
    return this
        .graphicsLayer {
            val s = scale.value
            scaleX = s
            scaleY = s
        }
        .clip(shape)
        .background(backgroundColor, shape)
        .then(borderMod)
        .then(
            if (hintId != null) {
                Modifier.combinedClickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true),
                    enabled = enabled,
                    role = role,
                    onLongClick = {
                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        hintController.show(hintId, hintValue)
                    },
                    onClick = {
                        if (hintController.inspectMode) {
                            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            hintController.show(hintId, hintValue)
                        } else {
                            if (hapticOnClick) {
                                performHabitatHaptic(haptics, feel.hapticsLevel)
                            }
                            onClick()
                        }
                    },
                )
            } else {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true),
                    enabled = enabled,
                    role = role,
                    onClick = {
                        if (hapticOnClick) {
                            performHabitatHaptic(haptics, feel.hapticsLevel)
                        }
                        onClick()
                    },
                )
            },
        )
}

/**
 * Metrolist-style squash-and-stretch morphing press modifier (synced with ThemeTone & FrameConfig).
 * In Standard mode: snappy squash/stretch + squircle corner morph + optional jiggle release.
 * In Abyssal Archive / SHARP_SQUARE: razor monolithic press with damped settle and zero wobble.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.habitatMorphPress(
    restingRadius: Dp,
    pressedRadius: Dp,
    backgroundColor: Color,
    enabled: Boolean = true,
    enableJiggleTilt: Boolean = true,
    border: BorderStroke? = null,
    hapticOnClick: Boolean = true,
    strongHaptic: Boolean = false,
    role: Role = Role.Button,
    hintId: String? = null,
    hintValue: String? = null,
    onClick: () -> Unit,
): Modifier {
    val feel = HabitatTheme.feel
    val visual = HabitatTheme.visual
    val frameCfg = LocalFrameConfig.current
    val isSharpMonolith = visual.usesSharpButtons || frameCfg.cornerStyle == CornerStyle.SHARP_SQUARE

    val effectiveRest = if (isSharpMonolith) 2.dp else restingRadius
    val effectivePressed = when {
        isSharpMonolith -> 0.dp
        pressedRadius < restingRadius -> pressedRadius.coerceAtMost(feel.shapeProfile.pressedCorner)
        else -> pressedRadius
    }

    val interactionSource = remember { MutableInteractionSource() }
    var visualPressed by remember { mutableStateOf(false) }
    val jiggleRotation = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(interactionSource) {
        var pressStartMs = 0L
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    pressStartMs = System.currentTimeMillis()
                    visualPressed = true
                }
                is PressInteraction.Release -> {
                    val elapsed = System.currentTimeMillis() - pressStartMs
                    val remain = (HabitatMotion.MIN_PRESS_HOLD_MS - elapsed).coerceAtLeast(0L)
                    if (remain > 0L) delay(remain)
                    visualPressed = false
                    if (enabled && enableJiggleTilt && feel.effectiveJiggleTilt && !visual.glacialMotion) {
                        scope.launch {
                            jiggleRotation.snapTo(0f)
                            jiggleRotation.animateTo(
                                targetValue = 0f,
                                animationSpec = keyframes {
                                    durationMillis = 360
                                    2.4f at 70
                                    -1.4f at 165
                                    0.6f at 255
                                    0f at 360
                                },
                            )
                        }
                    }
                }
                is PressInteraction.Cancel -> {
                    visualPressed = false
                }
            }
        }
    }

    val isReduced = feel.motionPreset == MotionPreset.REDUCED
    val targetScaleX = when {
        !visualPressed || !enabled -> 1f
        isReduced -> 0.99f
        visual.glacialMotion -> 0.985f
        else -> HabitatMotion.SQUASH_SCALE_X
    }
    val targetScaleY = when {
        !visualPressed || !enabled -> 1f
        isReduced -> 0.99f
        visual.glacialMotion -> 0.97f
        else -> HabitatMotion.SQUASH_SCALE_Y
    }
    val springSpec = HabitatMotion.floatSpring(feel.motionPreset, glacial = visual.glacialMotion)
    val scaleX = animateFloatAsState(targetValue = targetScaleX, animationSpec = springSpec, label = "morphScaleX")
    val scaleY = animateFloatAsState(targetValue = targetScaleY, animationSpec = springSpec, label = "morphScaleY")
    val radius by animateDpAsState(
        targetValue = if (visualPressed && enabled && !isReduced) effectivePressed else effectiveRest,
        animationSpec = HabitatMotion.dpSpring(feel.motionPreset, glacial = visual.glacialMotion),
        label = "morphRadius",
    )
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(radius)
    val resolvedBorder = border ?: if (isSharpMonolith) {
        BorderStroke(0.75.dp, visual.engravedBorderColor)
    } else {
        null
    }
    val borderMod = if (resolvedBorder != null && resolvedBorder.width > 0.dp) {
        Modifier.border(resolvedBorder, shape)
    } else {
        Modifier
    }

    val hintController = LocalHintController.current
    return this
        .graphicsLayer {
            this.scaleX = scaleX.value
            this.scaleY = scaleY.value
            this.rotationZ = if (feel.effectiveJiggleTilt && enableJiggleTilt && !visual.glacialMotion) jiggleRotation.value else 0f
        }
        .clip(shape)
        .background(backgroundColor, shape)
        .then(borderMod)
        .then(
            if (hintId != null) {
                Modifier.combinedClickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true),
                    enabled = enabled,
                    role = role,
                    onLongClick = {
                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        hintController.show(hintId, hintValue)
                    },
                    onClick = {
                        if (hintController.inspectMode) {
                            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            hintController.show(hintId, hintValue)
                        } else {
                            if (hapticOnClick) {
                                performHabitatHaptic(haptics, feel.hapticsLevel, strong = strongHaptic)
                            }
                            onClick()
                        }
                    },
                )
            } else {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true),
                    enabled = enabled,
                    role = role,
                    onClick = {
                        if (hapticOnClick) {
                            performHabitatHaptic(haptics, feel.hapticsLevel, strong = strongHaptic)
                        }
                        onClick()
                    },
                )
            },
        )
}

@Composable
fun HabitatCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    hero: Boolean = false,
    accentWash: Boolean = false,
    shape: Shape? = null,
    contentPadding: PaddingValues? = null,
    containerColor: Color? = null,
    translucentAlpha: Float? = null,
    borderTint: Color? = null,
    hintId: String? = null,
    hintValue: String? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val semantics = HabitatTheme.colors
    val feel = HabitatTheme.feel
    val visual = HabitatTheme.visual
    val frameCfg = LocalFrameConfig.current
    val resolvedShape = shape ?: frameCfg.shapeFor(isHero = hero)
    val resolvedPadding = contentPadding ?: PaddingValues(
        if (hero) feel.densityPreset.cardPadding + 4.dp else feel.densityPreset.cardPadding,
    )
    val baseBg = containerColor ?: if (elevated) {
        semantics.cardElevated.copy(alpha = feel.heroCardAlpha)
    } else {
        semantics.card
    }
    val bg = if (translucentAlpha != null) {
        baseBg.copy(alpha = translucentAlpha.coerceIn(0.45f, 1f))
    } else {
        baseBg
    }
    val useFrameBorder = frameCfg.appliesToCard(isHero = hero) && frameCfg.borderWidthDp > 0f
    val borderWidth = if (useFrameBorder) frameCfg.borderWidthDp.dp else if (borderTint != null) 1.dp else semantics.borderWidth
    val resolvedBorderColor = when {
        borderTint != null -> borderTint
        useFrameBorder -> frameCfg.resolveBorderColor(MaterialTheme.colorScheme.onSurface, feel.isDark)
        else -> semantics.subtleBorder
    }

    val surfaceModifier = if (onClick != null) {
        modifier
            .fillMaxWidth()
            .habitatPress(
                shape = resolvedShape,
                backgroundColor = bg,
                pressScale = HabitatMotion.PRESS_SCALE_SUBTLE,
                border = null,
                hintId = hintId,
                hintValue = hintValue,
                onClick = onClick,
            )
            .pixelBorder(resolvedShape, resolvedBorderColor, borderWidth)
            .monolithCornerTicks(
                color = visual.crimsonGlowColor.copy(alpha = 0.7f),
                enabled = hero && visual.usesMonolithTicks,
            )
    } else {
        modifier
            .fillMaxWidth()
            .clip(resolvedShape)
            .background(bg, resolvedShape)
            .then(if (hintId != null) Modifier.habitatHint(hintId, hintValue) else Modifier)
            .pixelBorder(resolvedShape, resolvedBorderColor, borderWidth)
            .monolithCornerTicks(
                color = visual.crimsonGlowColor.copy(alpha = 0.7f),
                enabled = hero && visual.usesMonolithTicks,
            )
    }

    val washColor = semantics.accentWash
    val washModifier = if (accentWash) {
        Modifier.drawBehind {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(washColor, Color.Transparent),
                    center = Offset(size.width * 0.14f, size.height * 0.04f),
                    radius = size.maxDimension * 0.78f,
                ),
                center = Offset(size.width * 0.14f, size.height * 0.04f),
                radius = size.maxDimension * 0.78f,
            )
        }
    } else {
        Modifier
    }

    Box(modifier = surfaceModifier.then(washModifier)) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(resolvedPadding),
                content = content,
            )
        }
    }
}

@Composable
fun HabitatPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    enabled: Boolean = true,
    enableJiggleTilt: Boolean = true,
    strongHaptic: Boolean = false,
    minHeight: Dp = 48.dp,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    hintId: String? = null,
    hintValue: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val semantics = HabitatTheme.colors
    val visual = HabitatTheme.visual
    val resolvedContainer = if (enabled) containerColor else semantics.cardHighest
    val resolvedContent = if (enabled) contentColor else semantics.mutedCaption
    val resolvedBorder = border ?: if (visual.usesSharpButtons) {
        BorderStroke(0.85.dp, visual.engravedBorderColor)
    } else if (!enabled && semantics.borderWidth > 0.dp) {
        BorderStroke(semantics.borderWidth, semantics.subtleBorder)
    } else {
        null
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = minHeight)
            .habitatMorphPress(
                restingRadius = if (visual.usesSharpButtons) 2.dp else minHeight / 2f,
                pressedRadius = if (visual.usesSharpButtons) 0.dp else HabitatTheme.feel.shapeProfile.pressedCorner,
                backgroundColor = resolvedContainer,
                enabled = enabled,
                enableJiggleTilt = enableJiggleTilt,
                strongHaptic = strongHaptic,
                border = resolvedBorder,
                hintId = hintId,
                hintValue = hintValue,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides resolvedContent) {
            Row(
                modifier = Modifier.padding(contentPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

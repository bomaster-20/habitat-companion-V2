package com.habitat.companion.feature.lockdown

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.habitat.companion.ui.components.CookieBurstBadge
import com.habitat.companion.ui.components.LocalDotMatrixController
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.state.RewardBurstEvent
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.MotionPreset
import com.habitat.companion.core.theme.copy
import com.habitat.companion.core.theme.performHabitatHaptic
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class ConfettiDotSpec(
    val angleRad: Float,
    val distFraction: Float,
    val radiusDp: Float,
    val isAccent: Boolean,
)

private val ConfettiSpecs: List<ConfettiDotSpec> = List(14) { i ->
    val angle = (i.toFloat() / 14f) * 2f * PI.toFloat() + (i % 3) * 0.14f
    ConfettiDotSpec(
        angleRad = angle,
        distFraction = 0.62f + (i % 4) * 0.14f,
        radiusDp = 3.5f + (i % 3) * 1.8f,
        isAccent = i % 2 == 0,
    )
}

/**
 * Celebratory floating burst overlay mounted above content layer.
 * Shows a scalloped cookie burst badge, 14 expanding confetti dots, rolling +Xg / +XP chips,
 * and auto-dismisses after ~2.2 seconds.
 */
@Composable
fun RewardBurstOverlay(
    event: RewardBurstEvent?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val frameCfg = LocalFrameConfig.current
    val feel = HabitatTheme.feel
    val haptics = LocalHapticFeedback.current
    val rippleController = LocalDotMatrixController.current
    val isReduced = feel.motionPreset == MotionPreset.REDUCED

    val burstScale = remember { Animatable(0f) }
    val confettiProgress = remember { Animatable(0f) }
    val chipDrift = remember { Animatable(0f) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val goldenColor = semantics.warning

    LaunchedEffect(event?.id) {
        if (event == null) return@LaunchedEffect
        performHabitatHaptic(haptics, feel.hapticsLevel, strong = true)
        rippleController.triggerNormalized(
            nx = 0.5f,
            ny = 0.42f,
            strength = if (event.isGolden) 1.55f else 1.25f,
            tint = if (event.isGolden) goldenColor else primaryColor,
        )
        burstScale.snapTo(if (isReduced) 0.85f else 0.25f)
        confettiProgress.snapTo(0f)
        chipDrift.snapTo(0f)

        launch {
            burstScale.animateTo(
                targetValue = 1f,
                animationSpec = if (isReduced) {
                    tween(160)
                } else {
                    spring(dampingRatio = 0.44f, stiffness = Spring.StiffnessMediumLow)
                },
            )
        }
        launch {
            confettiProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 820, easing = FastOutSlowInEasing),
            )
        }
        launch {
            chipDrift.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1550, easing = LinearEasing),
            )
        }
        delay(2200L)
        onDismiss()
    }

    AnimatedVisibility(
        visible = event != null,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(260)),
        modifier = modifier.fillMaxSize(),
    ) {
        val current = event ?: return@AnimatedVisibility
        val accentTint = if (current.isGolden) semantics.warning else MaterialTheme.colorScheme.primary
        val accentContainer = if (current.isGolden) semantics.warningContainer else MaterialTheme.colorScheme.primaryContainer
        val onAccentContainer = if (current.isGolden) semantics.onWarningContainer else MaterialTheme.colorScheme.onPrimaryContainer

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.22f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.Center,
        ) {
            // Expanding confetti dots
            if (!isReduced) {
                Canvas(modifier = Modifier.size(260.dp)) {
                    val p = confettiProgress.value
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val maxR = size.minDimension * 0.48f
                    val alpha = (1f - p * 0.92f).coerceIn(0f, 1f)
                    ConfettiSpecs.forEach { spec ->
                        val r = p * maxR * spec.distFraction
                        val x = cx + cos(spec.angleRad) * r
                        val y = cy + sin(spec.angleRad) * r - p * 16.dp.toPx()
                        val dotColor = if (spec.isAccent) accentTint else semantics.positive
                        drawCircle(
                            color = dotColor.copy(alpha = alpha),
                            radius = spec.radiusDp.dp.toPx() * (1f - p * 0.35f),
                            center = Offset(x, y),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = burstScale.value
                        scaleY = burstScale.value
                    }
                    .clip(frameCfg.shapeFor(isHero = true))
                    .background(semantics.sheetContainer)
                    .padding(horizontal = 28.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CookieBurstBadge(
                    containerColor = accentContainer,
                    size = 64.dp,
                    lobes = 10,
                    rotationDegrees = confettiProgress.value * 40f,
                ) {
                    Icon(
                        imageVector = if (current.isGolden) Icons.Rounded.AutoAwesome else Icons.Rounded.Star,
                        contentDescription = null,
                        tint = onAccentContainer,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Text(
                    text = current.title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )

                // Drifting delta chips
                Row(
                    modifier = Modifier.graphicsLayer {
                        translationY = -chipDrift.value * 10.dp.toPx()
                    },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (current.goldDelta > 0) {
                        Box(
                            modifier = Modifier
                                .clip(frameCfg.shapeFor(isCompact = true))
                                .background(semantics.warningContainer)
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = copy.formatAmount(current.goldDelta, signed = true),
                                style = HabitatTextTokens.TabularKpi,
                                color = semantics.onWarningContainer,
                            )
                        }
                    }
                    if (current.xpDelta > 0) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(semantics.positiveContainer)
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = "+${current.xpDelta} XP",
                                style = HabitatTextTokens.TabularKpi,
                                color = semantics.onPositiveContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}

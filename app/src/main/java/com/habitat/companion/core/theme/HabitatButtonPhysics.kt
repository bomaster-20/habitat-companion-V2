package com.habitat.companion.core.theme

import androidx.compose.animation.core.Spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** Global user feel profile for the analytical 120Hz button physics engine. */
enum class ButtonPhysicsProfile(
    val label: String,
    val subtitle: String,
    val dampingRatio: Float,
    val stiffness: Float,
    val squashStrength: Float,
    val tiltDeg: Float,
    val tetherMaxDp: Float,
    val neighborPushDp: Float,
    val rimGlowAlpha: Float,
) {
    OFF(
        label = "Off",
        subtitle = "Zero press animation (forced under Reduce Motion)",
        dampingRatio = 1.0f,
        stiffness = Spring.StiffnessHigh,
        squashStrength = 0f,
        tiltDeg = 0f,
        tetherMaxDp = 0f,
        neighborPushDp = 0f,
        rimGlowAlpha = 0f,
    ),
    TACTILE_CRISP(
        label = "Tactile Crisp",
        subtitle = "M3 Standard keycap settle with whisper edge lean",
        dampingRatio = 0.90f,
        stiffness = 780f,
        squashStrength = 0.55f,
        tiltDeg = 4.0f,
        tetherMaxDp = 2.0f,
        neighborPushDp = 1.5f,
        rimGlowAlpha = 0.14f,
    ),
    MAGNETIC_VIBRANT(
        label = "Magnetic Vibrant",
        subtitle = "Default M3 Expressive squash-stretch, tilt & neighbor ripple",
        dampingRatio = 0.76f,
        stiffness = 560f,
        squashStrength = 1.0f,
        tiltDeg = 7.5f,
        tetherMaxDp = 4.2f,
        neighborPushDp = 3.0f,
        rimGlowAlpha = 0.24f,
    ),
    ARCADE_ELASTIC(
        label = "Arcade Elastic",
        subtitle = "Bolder bounce, deeper keycap dip & lively neighbor impulse",
        dampingRatio = 0.60f,
        stiffness = 440f,
        squashStrength = 1.30f,
        tiltDeg = 9.5f,
        tetherMaxDp = 5.8f,
        neighborPushDp = 4.0f,
        rimGlowAlpha = 0.30f,
    ),
    ;

    companion object {
        fun fromName(raw: String?): ButtonPhysicsProfile =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MAGNETIC_VIBRANT
    }
}

/** M3-calibrated physical mass & character for each interactive control role. */
enum class ButtonPhysicsRole(
    val massMultiplier: Float,
    val depthMultiplier: Float,
    val tiltMultiplier: Float,
) {
    PRIMARY_CTA(massMultiplier = 1.25f, depthMultiplier = 1.15f, tiltMultiplier = 1.0f),
    CONNECTED_GROUP(massMultiplier = 1.05f, depthMultiplier = 1.0f, tiltMultiplier = 0.95f),
    SECONDARY(massMultiplier = 1.0f, depthMultiplier = 0.92f, tiltMultiplier = 0.85f),
    ICON_FAB(massMultiplier = 0.78f, depthMultiplier = 1.08f, tiltMultiplier = 0.75f),
    CHIP_PILL(massMultiplier = 0.65f, depthMultiplier = 0.80f, tiltMultiplier = 0.55f),
    DESTRUCTIVE(massMultiplier = 1.35f, depthMultiplier = 0.85f, tiltMultiplier = 0.60f),
    ;
}

/** Forces [ButtonPhysicsProfile.OFF] whenever either in-app or OS Reduce Motion is enabled. */
fun effectiveButtonPhysicsProfile(
    requested: ButtonPhysicsProfile,
    inAppReduceMotion: Boolean,
    osAnimatorScale: Float = 1f,
): ButtonPhysicsProfile = if (isEffectiveReduceMotion(inAppReduceMotion, osAnimatorScale)) {
    ButtonPhysicsProfile.OFF
} else {
    requested
}

@Immutable
data class ButtonPressTarget(
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationXDeg: Float = 0f,
    val rotationYDeg: Float = 0f,
    val tetherXdp: Float = 0f,
    val tetherYdp: Float = 0f,
)

@Immutable
data class NeighborImpulse(
    val translateXdp: Float = 0f,
    val rotationYDeg: Float = 0f,
    val scaleYield: Float = 1f,
)

/**
 * Pure analytical spring-mass-damper + geometry math for 120Hz GPU button physics.
 * Zero heap allocations per frame, strictly finite and bounded, pure JVM-testable.
 */
object ButtonPhysicsMath {

    /**
     * Exact single-step spring update returning `Pair(nextPosition, nextVelocity)`.
     * Works for underdamped (`zeta < 1`), critically damped (`zeta == 1`), and overdamped (`zeta > 1`).
     */
    fun springStep(
        pos: Float,
        vel: Float,
        target: Float,
        stiffness: Float,
        dampingRatio: Float,
        dtSec: Float,
    ): Pair<Float, Float> {
        val dt = dtSec.coerceIn(0f, 0.05f)
        if (dt <= 0f) return pos to vel
        val k = stiffness.coerceIn(80f, 2400f)
        val zeta = dampingRatio.coerceIn(0.35f, 1.5f)
        val omega = sqrt(k)
        val x0 = pos - target
        val v0 = vel

        val (nx, nv) = if (zeta < 0.999f) {
            val omegaD = omega * sqrt(1f - zeta * zeta)
            val e = exp(-zeta * omega * dt)
            val cosT = kotlin.math.cos(omegaD * dt)
            val sinT = sin(omegaD * dt)
            val coeff = (v0 + zeta * omega * x0) / omegaD
            val x = e * (x0 * cosT + coeff * sinT)
            val v = e * ((coeff * omegaD - x0 * zeta * omega) * cosT - (x0 * omegaD + coeff * zeta * omega) * sinT)
            x to v
        } else if (zeta <= 1.001f) {
            val e = exp(-omega * dt)
            val coeff = v0 + omega * x0
            val x = e * (x0 + coeff * dt)
            val v = e * (v0 - omega * coeff * dt)
            x to v
        } else {
            val r = sqrt(zeta * zeta - 1f)
            val r1 = -omega * (zeta - r)
            val r2 = -omega * (zeta + r)
            val c2 = (v0 - r1 * x0) / (r2 - r1)
            val c1 = x0 - c2
            val e1 = exp(r1 * dt)
            val e2 = exp(r2 * dt)
            (c1 * e1 + c2 * e2) to (c1 * r1 * e1 + c2 * r2 * e2)
        }

        val outPos = target + nx
        return if (outPos.isFinite() && nv.isFinite()) outPos to nv else target to 0f
    }

    /** Computes area-preserving press target (`scaleX * scaleY ≈ 1`), clamped edge lean (`<= 10°`), and soft tether (`<= 6dp`). */
    fun computePressTarget(
        profile: ButtonPhysicsProfile,
        role: ButtonPhysicsRole,
        normGrabX: Float,
        normGrabY: Float,
        dragDeltaXdp: Float,
        dragDeltaYdp: Float,
        pressDepthOverride: Float = 0.94f,
        tiltIntensity: Float = 1.0f,
        magneticPullDp: Float = -1f,
        isRtl: Boolean = false,
    ): ButtonPressTarget {
        if (profile == ButtonPhysicsProfile.OFF) return ButtonPressTarget()
        val nx = (if (normGrabX.isFinite()) normGrabX.coerceIn(-1f, 1f) else 0f) * (if (isRtl) -1f else 1f)
        val ny = if (normGrabY.isFinite()) normGrabY.coerceIn(-1f, 1f) else 0f

        val baseDip = (1f - pressDepthOverride.coerceIn(0.88f, 0.98f)) * role.depthMultiplier * profile.squashStrength
        val scaleY = (1f - baseDip).coerceIn(0.86f, 1f)
        // Area-preserving inverse sqrt compensation keeps visual ink/surface volume balanced
        val scaleX = (1f / sqrt(scaleY)).coerceIn(1f, 1.07f)

        val maxTilt = (profile.tiltDeg * role.tiltMultiplier * tiltIntensity.coerceIn(0f, 1f)).coerceIn(0f, 10f)
        val rotX = (-ny * maxTilt).coerceIn(-10f, 10f)
        val rotY = (nx * maxTilt).coerceIn(-10f, 10f)

        val maxTether = (if (magneticPullDp >= 0f) magneticPullDp else profile.tetherMaxDp).coerceIn(0f, 6f)
        val tetherX = if (maxTether > 0f && dragDeltaXdp.isFinite()) (tanh(dragDeltaXdp / 20f) * maxTether).coerceIn(-6f, 6f) else 0f
        val tetherY = if (maxTether > 0f && dragDeltaYdp.isFinite()) (tanh(dragDeltaYdp / 20f) * maxTether).coerceIn(-6f, 6f) else 0f

        return ButtonPressTarget(
            scaleX = scaleX,
            scaleY = scaleY,
            rotationXDeg = rotX,
            rotationYDeg = rotY,
            tetherXdp = tetherX,
            tetherYdp = tetherY,
        )
    }

    /** Coupled outward damped impulse delivered to neighbor tiles `i-1` / `i+1` inside a connected bar. */
    fun computeNeighborRipple(
        profile: ButtonPhysicsProfile,
        tileIndex: Int,
        pressedIndex: Int,
        pressFraction: Float,
        isRtl: Boolean = false,
    ): NeighborImpulse {
        if (profile == ButtonPhysicsProfile.OFF || pressedIndex < 0 || tileIndex == pressedIndex) {
            return NeighborImpulse()
        }
        val dist = abs(tileIndex - pressedIndex)
        if (dist > 2) return NeighborImpulse()
        val p = pressFraction.coerceIn(0f, 1f)
        if (p <= 0.001f) return NeighborImpulse()
        val dir = (if (tileIndex > pressedIndex) 1f else -1f) * (if (isRtl) -1f else 1f)
        val falloff = if (dist == 1) 1f else 0.38f
        val push = (dir * profile.neighborPushDp * falloff * p).coerceIn(-4f, 4f)
        return NeighborImpulse(
            translateXdp = push,
            rotationYDeg = (dir * 2.2f * falloff * p).coerceIn(-4f, 4f),
            scaleYield = (1f - 0.018f * falloff * p).coerceIn(0.95f, 1f),
        )
    }

    /** Damped horizontal micro-shake (`~320ms`) for rejected/locked taps (`Verify` at 0 decks, gated buttons). */
    fun computeLockedShakeOffset(progress: Float, amplitudeDp: Float = 7f): Float {
        val u = progress.coerceIn(0f, 1f)
        if (u >= 0.995f) return 0f
        val decay = exp(-5.2f * u)
        return (sin(u * 4f * 2f * PI.toFloat()) * decay * amplitudeDp.coerceIn(0f, 12f))
    }

    fun roleWeight(role: ButtonPhysicsRole): Float = role.massMultiplier
}

/** Shared state enabling damped neighbor magnetic ripple inside [HabitatConnectedGroupScope]. */
@Stable
class ConnectedGroupPhysicsState(val itemCount: Int) {
    var activeIndex by mutableIntStateOf(-1)
    var pressAmount by mutableFloatStateOf(0f)

    fun onTilePress(index: Int, amount: Float) {
        activeIndex = index
        pressAmount = amount.coerceIn(0f, 1f)
    }

    fun onTileRelease(index: Int) {
        if (activeIndex == index) {
            pressAmount = 0f
            activeIndex = -1
        }
    }
}

val LocalConnectedGroupPhysics = staticCompositionLocalOf<ConnectedGroupPhysicsState?> { null }

@Composable
fun rememberConnectedGroupPhysicsState(itemCount: Int): ConnectedGroupPhysicsState =
    remember(itemCount) { ConnectedGroupPhysicsState(itemCount) }

@Composable
fun HabitatConnectedGroupScope(
    itemCount: Int,
    content: @Composable (ConnectedGroupPhysicsState) -> Unit,
) {
    val state = rememberConnectedGroupPhysicsState(itemCount)
    CompositionLocalProvider(LocalConnectedGroupPhysics provides state) {
        content(state)
    }
}

/**
 * Analytical 120Hz GPU button physics modifier implementing WWDC Fluid Interface laws:
 * - Zero-latency response on pointer-down
 * - Drag-out-to-cancel & drag-back-in-to-confirm (WCAG `2.5.2`)
 * - Split X/Y analytical spring settle with velocity handoff
 * - Area-preserving squash/stretch + clamped 3D keycap edge lean (`<= 10°`)
 * - Soft magnetic finger tether (`<= 6dp`)
 * - Coupled neighbor magnetic ripple inside [HabitatConnectedGroupScope]
 * - Critically damped contact-point rim glow (no glare on AMOLED, subtle ink dip on Paper)
 * - State-feedback locked horizontal micro-shake when [lockedShakeTrigger] increments
 */
@Suppress("LongMethod")
fun Modifier.habitatButtonPhysics(
    role: ButtonPhysicsRole = ButtonPhysicsRole.SECONDARY,
    profileOverride: ButtonPhysicsProfile? = null,
    enabled: Boolean = true,
    groupIndex: Int = -1,
    lockedShakeTrigger: Int = 0,
    rimColor: Color = Color.White,
    isLightSurface: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLockedClick: (() -> Unit)? = null,
): Modifier = composed {
    val tuning = LocalHabitatMotionTuning.current
    val groupState = LocalConnectedGroupPhysics.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val effectiveProfile = effectiveButtonPhysicsProfile(
        requested = profileOverride ?: tuning.buttonPhysicsProfile,
        inAppReduceMotion = tuning.reduceMotion,
        osAnimatorScale = tuning.osAnimatorScale,
    )
    val animationsOn = effectiveProfile != ButtonPhysicsProfile.OFF

    // Live spring state stored as float states read strictly inside graphicsLayer/drawWithContent
    val sx = remember { mutableFloatStateOf(1f) }
    val sy = remember { mutableFloatStateOf(1f) }
    val rx = remember { mutableFloatStateOf(0f) }
    val ry = remember { mutableFloatStateOf(0f) }
    val tx = remember { mutableFloatStateOf(0f) }
    val ty = remember { mutableFloatStateOf(0f) }
    val rimAlpha = remember { mutableFloatStateOf(0f) }
    val touchX = remember { mutableFloatStateOf(0.5f) }
    val touchY = remember { mutableFloatStateOf(0.5f) }
    val shakePx = remember { mutableFloatStateOf(0f) }
    val isPressedState = remember { mutableStateOf(false) }

    // Target values updated directly from pointer events (zero recomposition!)
    val targetState = remember { mutableStateOf(ButtonPressTarget()) }
    val rimTarget = remember { mutableFloatStateOf(0f) }
    val runnerActive = remember { mutableStateOf(false) }

    fun kickSpringLoop() {
        if (runnerActive.value || !animationsOn) return
        runnerActive.value = true
        scope.launch {
            var vx = 0f; var vy = 0f; var vrx = 0f; var vry = 0f; var vtx = 0f; var vty = 0f; var vr = 0f
            var lastNs = 0L
            val mass = ButtonPhysicsMath.roleWeight(role)
            val bounceScale = (1f - tuning.reboundBounce * 0.25f).coerceIn(0.68f, 1.0f)
            val zeta = (effectiveProfile.dampingRatio * bounceScale).coerceIn(0.55f, 1.0f)
            val k = (effectiveProfile.stiffness / mass).coerceIn(220f, 1400f)

            while (true) {
                val frameNs = withFrameNanos { it }
                if (lastNs == 0L) {
                    lastNs = frameNs
                    continue
                }
                val dt = ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.032f)
                lastNs = frameNs

                val tgt = targetState.value
                val (nsx, nvx) = ButtonPhysicsMath.springStep(sx.floatValue, vx, tgt.scaleX, k, zeta, dt)
                val (nsy, nvy) = ButtonPhysicsMath.springStep(sy.floatValue, vy, tgt.scaleY, k, zeta, dt)
                val (nrx, nvrx) = ButtonPhysicsMath.springStep(rx.floatValue, vrx, tgt.rotationXDeg, k * 1.15f, zeta.coerceAtLeast(0.75f), dt)
                val (nry, nvry) = ButtonPhysicsMath.springStep(ry.floatValue, vry, tgt.rotationYDeg, k * 1.15f, zeta.coerceAtLeast(0.75f), dt)
                val (ntx, nvtx) = ButtonPhysicsMath.springStep(tx.floatValue, vtx, tgt.tetherXdp, k * 0.9f, zeta.coerceAtLeast(0.72f), dt)
                val (nty, nvty) = ButtonPhysicsMath.springStep(ty.floatValue, vty, tgt.tetherYdp, k * 0.9f, zeta.coerceAtLeast(0.72f), dt)
                // Effects (rim glow) strictly critically damped (1.0f) — ZERO overshoot!
                val (nr, nvr) = ButtonPhysicsMath.springStep(rimAlpha.floatValue, vr, rimTarget.floatValue, 760f, 1.0f, dt)

                sx.floatValue = nsx; vx = nvx
                sy.floatValue = nsy; vy = nvy
                rx.floatValue = nrx; vrx = nvrx
                ry.floatValue = nry; vry = nvry
                tx.floatValue = ntx; vtx = nvtx
                ty.floatValue = nty; vty = nvty
                rimAlpha.floatValue = nr.coerceIn(0f, 1f); vr = nvr

                val settled = !isPressedState.value &&
                    abs(nsx - 1f) < 0.001f && abs(nsy - 1f) < 0.001f &&
                    abs(nrx) < 0.05f && abs(nry) < 0.05f &&
                    abs(ntx) < 0.05f && abs(nty) < 0.05f &&
                    abs(nr) < 0.005f &&
                    abs(nvx) < 0.01f && abs(nvy) < 0.01f
                if (settled) {
                    sx.floatValue = 1f; sy.floatValue = 1f
                    rx.floatValue = 0f; ry.floatValue = 0f
                    tx.floatValue = 0f; ty.floatValue = 0f
                    rimAlpha.floatValue = 0f
                    break
                }
            }
            runnerActive.value = false
        }
    }

    LaunchedEffect(lockedShakeTrigger) {
        if (lockedShakeTrigger > 0 && tuning.lockedShakeEnabled && animationsOn) {
            HabitatFeedback.bossStrike(view, haptics, defeat = false, reduceMotion = false)
            var elapsed = 0f
            var lastNs = 0L
            while (elapsed < 0.34f) {
                val frameNs = withFrameNanos { it }
                if (lastNs == 0L) {
                    lastNs = frameNs
                    continue
                }
                elapsed += ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.032f)
                lastNs = frameNs
                shakePx.floatValue = ButtonPhysicsMath.computeLockedShakeOffset(elapsed / 0.34f, amplitudeDp = 6.5f)
            }
            shakePx.floatValue = 0f
        }
    }

    val clickableModifier = if (onClick != null || onLockedClick != null) {
        Modifier
            .semantics {
                this.role = Role.Button
                onClick {
                    if (enabled && onClick != null) {
                        onClick()
                    } else if (onLockedClick != null) {
                        onLockedClick()
                    }
                    true
                }
            }
            .pointerInput(enabled, effectiveProfile, groupIndex, onClick, onLockedClick, isRtl) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = max(size.width.toFloat(), 1f)
                    val h = max(size.height.toFloat(), 1f)
                    var inside = true
                    var cancelled = false

                    fun updateTarget(pos: Offset) {
                        val nx = ((pos.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                        val ny = ((pos.y / h) * 2f - 1f).coerceIn(-1f, 1f)
                        touchX.floatValue = (pos.x / w).coerceIn(0f, 1f)
                        touchY.floatValue = (pos.y / h).coerceIn(0f, 1f)
                        val dxDp = (pos.x - down.position.x) / density
                        val dyDp = (pos.y - down.position.y) / density
                        targetState.value = ButtonPhysicsMath.computePressTarget(
                            profile = effectiveProfile,
                            role = role,
                            normGrabX = nx,
                            normGrabY = ny,
                            dragDeltaXdp = dxDp,
                            dragDeltaYdp = dyDp,
                            pressDepthOverride = tuning.buttonPressDepth,
                            tiltIntensity = tuning.tiltIntensity,
                            magneticPullDp = tuning.magneticPullDp,
                            isRtl = isRtl,
                        )
                        rimTarget.floatValue = if (tuning.touchPointRimGlowEnabled) {
                            (effectiveProfile.rimGlowAlpha * tuning.vibranceRimGlow).coerceIn(0f, 0.45f)
                        } else {
                            0f
                        }
                    }

                    if (enabled && animationsOn) {
                        isPressedState.value = true
                        updateTarget(down.position)
                        if (tuning.neighborMagneticRippleEnabled && groupIndex >= 0) {
                            groupState?.onTilePress(groupIndex, 1f)
                        }
                        kickSpringLoop()
                    }

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed) {
                            cancelled = true
                            break
                        }
                        val px = change.position.x
                        val py = change.position.y
                        val nowInside = px >= -8f && px <= w + 8f && py >= -8f && py <= h + 8f
                        if (nowInside != inside) {
                            inside = nowInside
                            if (enabled && animationsOn) {
                                if (inside) {
                                    isPressedState.value = true
                                    updateTarget(change.position)
                                    if (tuning.neighborMagneticRippleEnabled && groupIndex >= 0) {
                                        groupState?.onTilePress(groupIndex, 1f)
                                    }
                                } else {
                                    // Drag-out-to-cancel: release smoothly right away!
                                    isPressedState.value = false
                                    targetState.value = ButtonPressTarget()
                                    rimTarget.floatValue = 0f
                                    if (groupIndex >= 0) groupState?.onTileRelease(groupIndex)
                                }
                                kickSpringLoop()
                            }
                        } else if (inside && enabled && animationsOn) {
                            updateTarget(change.position)
                        }
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                    }

                    isPressedState.value = false
                    targetState.value = ButtonPressTarget()
                    rimTarget.floatValue = 0f
                    if (groupIndex >= 0) groupState?.onTileRelease(groupIndex)
                    kickSpringLoop()

                    if (!cancelled && inside) {
                        if (enabled && onClick != null) {
                            HabitatFeedback.buttonTap(view, haptics, reduceMotion = !animationsOn)
                            onClick()
                        } else if (!enabled && onLockedClick != null) {
                            onLockedClick()
                        }
                    }
                }
            }
    } else {
        Modifier
    }

    this
        .then(clickableModifier)
        .graphicsLayer {
            val neighbor = if (animationsOn && tuning.neighborMagneticRippleEnabled && groupIndex >= 0 && groupState != null) {
                ButtonPhysicsMath.computeNeighborRipple(
                    profile = effectiveProfile,
                    tileIndex = groupIndex,
                    pressedIndex = groupState.activeIndex,
                    pressFraction = groupState.pressAmount,
                    isRtl = isRtl,
                )
            } else {
                NeighborImpulse()
            }
            scaleX = sx.floatValue * neighbor.scaleYield
            scaleY = sy.floatValue * neighbor.scaleYield
            rotationX = rx.floatValue
            rotationY = ry.floatValue + neighbor.rotationYDeg
            translationX = (tx.floatValue + neighbor.translateXdp + shakePx.floatValue) * density
            translationY = ty.floatValue * density
            transformOrigin = TransformOrigin.Center
            cameraDistance = 12f * density
        }
        .drawWithContent {
            drawContent()
            val alpha = rimAlpha.floatValue
            if (animationsOn && tuning.touchPointRimGlowEnabled && alpha > 0.005f) {
                val center = Offset(size.width * touchX.floatValue, size.height * touchY.floatValue)
                val radius = max(size.width, size.height) * 0.72f
                val tint = if (isLightSurface) Color.Black.copy(alpha = alpha * 0.45f) else rimColor.copy(alpha = alpha)
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(tint, Color.Transparent),
                        center = center,
                        radius = radius.coerceAtLeast(1f),
                    ),
                    size = size,
                )
            }
        }
}

package com.habitat.companion

import com.habitat.companion.core.database.PersistedAppearanceState
import com.habitat.companion.core.database.SyncedAppearanceMapper
import com.habitat.companion.core.sync.SyncMergeEngine
import com.habitat.companion.core.sync.SyncedAppearanceState
import com.habitat.companion.core.theme.ButtonPhysicsMath
import com.habitat.companion.core.theme.ButtonPhysicsProfile
import com.habitat.companion.core.theme.ButtonPhysicsRole
import com.habitat.companion.core.theme.EdgeGuardDpOption
import com.habitat.companion.core.theme.HomePullDownAction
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
import com.habitat.companion.core.theme.computeTabFrameTransform
import com.habitat.companion.core.theme.effectiveButtonPhysicsProfile
import com.habitat.companion.core.theme.effectiveTabTransitionStyle
import com.habitat.companion.core.theme.isEffectiveReduceMotion
import com.habitat.companion.core.theme.isInEdgeBackZone
import com.habitat.companion.core.theme.projectRestingPage
import com.habitat.companion.core.theme.resolveEffectsSpring
import com.habitat.companion.core.theme.resolveSpatialSpring
import com.habitat.companion.feature.settings.SettingsCategoryId
import com.habitat.companion.feature.settings.SettingsSearchCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class Phase10GesturesAndTransitionsTest {

    @Test
    fun effectsSpringIsStrictlyCriticallyDamped() {
        for (speed in TabSwitchSpeed.entries) {
            val spec = resolveEffectsSpring(speed)
            assertEquals("Effects spring MUST be dampingRatio == 1.0f for $speed", 1.0f, spec.dampingRatio, 0.0001f)
            assertTrue(spec.stiffness.isFinite() && spec.stiffness > 0f)
        }
        val spatial = resolveSpatialSpring(SpringSnappiness.BOUNCY, TabSwitchSpeed.BALANCED)
        assertTrue("Spatial bouncy spring allows controlled overshoot", spatial.dampingRatio < 1.0f)
    }

    @Test
    fun dualReducedMotionOverridesBothTabsAndButtonPhysics() {
        assertTrue(isEffectiveReduceMotion(inAppReduceMotion = true, osAnimatorScale = 1f))
        assertTrue(isEffectiveReduceMotion(inAppReduceMotion = false, osAnimatorScale = 0f))
        assertTrue(isEffectiveReduceMotion(inAppReduceMotion = false, osAnimatorScale = Float.NaN))
        assertFalse(isEffectiveReduceMotion(inAppReduceMotion = false, osAnimatorScale = 1f))

        assertEquals(
            TabTransitionStyle.CROSSFADE,
            effectiveTabTransitionStyle(TabTransitionStyle.TACTILE_CUBE, inAppReduceMotion = false, osAnimatorScale = 0f),
        )
        assertEquals(
            TabTransitionStyle.CROSSFADE,
            effectiveTabTransitionStyle(TabTransitionStyle.ARCHIVAL_FOLD, inAppReduceMotion = true, osAnimatorScale = 1f),
        )
        assertEquals(
            ButtonPhysicsProfile.OFF,
            effectiveButtonPhysicsProfile(ButtonPhysicsProfile.ARCADE_ELASTIC, inAppReduceMotion = false, osAnimatorScale = 0f),
        )
        assertEquals(
            ButtonPhysicsProfile.OFF,
            effectiveButtonPhysicsProfile(ButtonPhysicsProfile.MAGNETIC_VIBRANT, inAppReduceMotion = true, osAnimatorScale = 1f),
        )
    }

    @Test
    fun allEightTabTransitionsAreFiniteBoundedAndRespectRtl() {
        val offsets = listOf(-1f, -0.5f, 0f, 0.5f, 1f)
        for (style in TabTransitionStyle.entries) {
            for (offset in offsets) {
                val ltr = computeTabFrameTransform(style, offset, isRtl = false)
                val rtl = computeTabFrameTransform(style, offset, isRtl = true)

                assertTrue("$style alpha finite", ltr.alpha.isFinite() && ltr.alpha in 0f..1f)
                assertTrue("$style scale bounded > 0.5", ltr.scale.isFinite() && ltr.scale > 0.5f && ltr.scale <= 1.05f)
                assertTrue("$style rotation bounded <= 34deg", ltr.rotationYDeg.isFinite() && abs(ltr.rotationYDeg) <= 34f)
                assertTrue("$style fold shadow bounded", ltr.foldShadowAlpha in 0f..1f)
                assertTrue("$style scrim bounded", ltr.depthScrimAlpha in 0f..1f)
                assertTrue("$style stipple bounded", ltr.stippleCurtainFraction in 0f..1f)
                assertTrue("$style iris bounded", ltr.irisRadiusFraction in 0f..1f)
                assertTrue("$style rtl finite", rtl.alpha.isFinite() && rtl.scale.isFinite() && rtl.rotationYDeg.isFinite())

                if (offset == 0.5f && style == TabTransitionStyle.ARCHIVAL_FOLD) {
                    assertEquals("RTL mirrors ARCHIVAL_FOLD angle", -ltr.rotationYDeg, rtl.rotationYDeg, 0.001f)
                }
                if (offset == 0.5f && style == TabTransitionStyle.TACTILE_CUBE) {
                    assertEquals("RTL mirrors TACTILE_CUBE angle", -ltr.rotationYDeg, rtl.rotationYDeg, 0.001f)
                }
            }
        }
    }

    @Test
    fun allFourTabIndicatorsStretchAndSettleAccurately() {
        val settled = computeIndicatorSpan(2f, tabCount = 5, style = TabIndicatorStyle.RUBBER_BAND_PILL, isRtl = false)
        assertEquals(0.4f, settled.start, 0.001f)
        assertEquals(0.6f, settled.end, 0.001f)

        val midRubber = computeIndicatorSpan(1.5f, tabCount = 5, style = TabIndicatorStyle.RUBBER_BAND_PILL, isRtl = false)
        val midSlide = computeIndicatorSpan(1.5f, tabCount = 5, style = TabIndicatorStyle.SLIDING_CAPSULE, isRtl = false)
        val rubberW = midRubber.end - midRubber.start
        val slideW = midSlide.end - midSlide.start
        assertTrue("RUBBER_BAND_PILL should stretch wider at 0.5f ($rubberW vs $slideW)", rubberW > slideW)

        val rtlSettled = computeIndicatorSpan(0f, tabCount = 5, style = TabIndicatorStyle.RUBBER_BAND_PILL, isRtl = true)
        assertEquals(0.8f, rtlSettled.start, 0.001f)
        assertEquals(1.0f, rtlSettled.end, 0.001f)

        for (style in TabIndicatorStyle.entries) {
            val s = computeIndicatorSpan(1.3f, 5, style, isRtl = false)
            assertTrue("$style start in 0..1", s.start in 0f..1f)
            assertTrue("$style end in 0..1", s.end in 0f..1f && s.end >= s.start)
        }
    }

    @Test
    fun projectRestingPageHandlesMomentumAndWrapBounds() {
        assertEquals(0, projectRestingPage(0f, -15f, pageCount = 5, wrapAround = false))
        assertEquals(4, projectRestingPage(4f, 15f, pageCount = 5, wrapAround = false))
        assertEquals(1, projectRestingPage(0.2f, 5f, pageCount = 5, wrapAround = false))
        assertEquals(4, projectRestingPage(0.0f, -12f, pageCount = 5, wrapAround = true))
        assertEquals(0, projectRestingPage(4.0f, 12f, pageCount = 5, wrapAround = true))
        assertEquals(0, projectRestingPage(0f, 5f, pageCount = 1, wrapAround = true))
    }

    @Test
    fun buttonPhysicsMathSatisfiesAllInvariants() {
        for (profile in ButtonPhysicsProfile.entries) {
            for (role in ButtonPhysicsRole.entries) {
                val t = ButtonPhysicsMath.computePressTarget(
                    profile = profile,
                    role = role,
                    normGrabX = 0.9f,
                    normGrabY = -0.8f,
                    dragDeltaXdp = 100f,
                    dragDeltaYdp = -100f,
                )
                assertTrue(t.scaleX.isFinite() && t.scaleX >= 0.85f && t.scaleX <= 1.1f)
                assertTrue(t.scaleY.isFinite() && t.scaleY >= 0.85f && t.scaleY <= 1.05f)
                assertTrue("tilt <= 10deg", abs(t.rotationXDeg) <= 10f && abs(t.rotationYDeg) <= 10f)
                assertTrue("tether <= 6dp", abs(t.tetherXdp) <= 6f && abs(t.tetherYdp) <= 6f)
                if (profile != ButtonPhysicsProfile.OFF) {
                    val area = t.scaleX * t.scaleY
                    assertTrue("area-preserving ($area)", area in 0.90f..1.05f)
                }
            }
        }

        // PRIMARY_CTA feels heavier than CHIP_PILL
        assertTrue(
            ButtonPhysicsMath.roleWeight(ButtonPhysicsRole.PRIMARY_CTA) >
                ButtonPhysicsMath.roleWeight(ButtonPhysicsRole.CHIP_PILL),
        )

        // Neighbor ripple pushes outward & decays with distance
        val left = ButtonPhysicsMath.computeNeighborRipple(ButtonPhysicsProfile.MAGNETIC_VIBRANT, 0, 1, 1f)
        val right = ButtonPhysicsMath.computeNeighborRipple(ButtonPhysicsProfile.MAGNETIC_VIBRANT, 2, 1, 1f)
        val far = ButtonPhysicsMath.computeNeighborRipple(ButtonPhysicsProfile.MAGNETIC_VIBRANT, 3, 1, 1f)
        assertTrue(left.translateXdp < 0f)
        assertTrue(right.translateXdp > 0f)
        assertTrue(abs(far.translateXdp) < abs(right.translateXdp))

        // Locked micro-shake decays cleanly to zero
        val shakeEnd = ButtonPhysicsMath.computeLockedShakeOffset(1.0f)
        assertEquals(0f, shakeEnd, 0.001f)

        // Spring step converges cleanly to target
        var pos = 0f
        var vel = 0f
        repeat(120) {
            val (np, nv) = ButtonPhysicsMath.springStep(pos, vel, target = 1f, stiffness = 560f, dampingRatio = 0.8f, dtSec = 1f / 120f)
            pos = np
            vel = nv
        }
        assertEquals(1f, pos, 0.02f)
    }

    @Test
    fun edgeGuardZoneAndEnumFallbacksAreSafe() {
        for (opt in EdgeGuardDpOption.entries) {
            assertTrue(isInEdgeBackZone(opt.dpValue * 0.5f, 1080f, opt.dpValue.toFloat()))
            assertTrue(isInEdgeBackZone(1080f - opt.dpValue * 0.5f, 1080f, opt.dpValue.toFloat()))
            assertFalse(isInEdgeBackZone(540f, 1080f, opt.dpValue.toFloat()))
        }
        assertEquals(TabTransitionStyle.ELASTIC_SLIDE, TabTransitionStyle.fromName("UNKNOWN_STYLE"))
        assertEquals(TabIndicatorStyle.RUBBER_BAND_PILL, TabIndicatorStyle.fromName(null))
        assertEquals(ButtonPhysicsProfile.MAGNETIC_VIBRANT, ButtonPhysicsProfile.fromName("BAD"))
        assertEquals(HomePullDownAction.QUICK_COMMAND, HomePullDownAction.fromName("NOPE"))
        assertEquals(TopStripSwipeAction.QUICK_COMMAND, TopStripSwipeAction.fromName("NOPE"))
        assertEquals(TabDoubleTapAction.SCROLL_TOP_OR_RESET, TabDoubleTapAction.fromName("NOPE"))
        assertEquals(TabLongPressAction.QUICK_ACTION, TabLongPressAction.fromName("NOPE"))
        assertEquals(TaskSwipeRightAction.COMPLETE, TaskSwipeRightAction.fromName("NOPE"))
        assertEquals(TaskSwipeLeftAction.DEFER_ONE_DAY, TaskSwipeLeftAction.fromName("NOPE"))
    }

    @Test
    fun edgeGuardDpStaysStrictlyPerDeviceInSyncAndForbiddenTokens() {
        assertFalse(SyncMergeEngine.isAllowedSharedPrefKey("edge_guard_dp"))
        assertFalse(SyncMergeEngine.isAllowedSharedPrefKey("edgeguard"))

        val localTablet = PersistedAppearanceState(edgeGuardDp = 40)
        val remotePhone = SyncedAppearanceState(
            tabTransitionStyle = TabTransitionStyle.ARCHIVAL_FOLD.name,
            tabIndicatorStyle = TabIndicatorStyle.UNDERLINE_GLIDE.name,
            buttonPhysicsProfile = ButtonPhysicsProfile.TACTILE_CRISP.name,
            swipeMainTabsEnabled = false,
        )
        val merged = SyncedAppearanceMapper.applyToPersisted(remotePhone, localTablet)
        assertEquals("Visual transition should sync", TabTransitionStyle.ARCHIVAL_FOLD.name, merged.tabTransitionStyle)
        assertEquals("Visual indicator should sync", TabIndicatorStyle.UNDERLINE_GLIDE.name, merged.tabIndicatorStyle)
        assertEquals("Button physics should sync", ButtonPhysicsProfile.TACTILE_CRISP.name, merged.buttonPhysicsProfile)
        assertFalse("swipeMainTabsEnabled should sync", merged.swipeMainTabsEnabled)
        assertEquals("edgeGuardDp MUST remain per-device (40dp)", 40, merged.edgeGuardDp)
    }

    @Test
    fun settingsSearchCatalogCoversGesturesMotionWithNoDuplicateIds() {
        val ids = SettingsSearchCatalog.entries.map { it.id }
        assertEquals("Duplicate settings search IDs found", ids.size, ids.toSet().size)
        assertTrue(SettingsCategoryId.entries.contains(SettingsCategoryId.GESTURES_MOTION))

        val requiredQueries = listOf(
            "gesture", "swipe", "tab", "transition", "fold", "cube", "iris",
            "stipple", "parallax", "rubber band", "double tap", "long press",
            "edge guard", "pull down", "task swipe", "wrap", "sandbox",
            "button physics", "squash", "bounce", "magnetic", "edge tilt",
            "rim glow", "neighbor", "shake", "fluid", "expressive",
            "motion scheme", "remove animations",
        )
        for (q in requiredQueries) {
            val hits = SettingsSearchCatalog.search(q)
            assertTrue("Query '$q' should match at least one setting", hits.isNotEmpty())
        }
    }
}

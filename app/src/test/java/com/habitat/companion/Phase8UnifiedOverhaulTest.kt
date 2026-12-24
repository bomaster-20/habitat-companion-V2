package com.habitat.companion

import androidx.compose.ui.graphics.Color
import com.habitat.companion.core.database.PersistedAppearanceState
import com.habitat.companion.core.database.SyncedAppearanceMapper
import com.habitat.companion.core.sync.SyncMergeEngine
import com.habitat.companion.core.sync.SyncedAppearanceState
import com.habitat.companion.core.theme.BossArtColorMode
import com.habitat.companion.core.theme.BurstKinematics
import com.habitat.companion.core.theme.CustomFontVault
import com.habitat.companion.core.theme.PaletteStyleMode
import com.habitat.companion.core.theme.ParticleBurstMode
import com.habitat.companion.core.theme.ThemeDisplayMode
import com.habitat.companion.core.theme.burstKinematicsFor
import com.habitat.companion.core.theme.clampSliderThicknessDp
import com.habitat.companion.core.theme.parseHexColorOrNull
import com.habitat.companion.feature.rpg.BossRigLayerType
import com.habitat.companion.feature.rpg.BossRigMath
import com.habitat.companion.feature.rpg.BossShowcaseState
import com.habitat.companion.feature.rpg.EngravingRegistry
import com.habitat.companion.feature.rpg.computeSquareFitPlacement
import com.habitat.companion.feature.rpg.computeStippleLayerComposition
import com.habitat.companion.feature.rpg.resolveBossArtPalette
import com.habitat.companion.feature.settings.SettingsSearchCatalog
import com.habitat.companion.feature.settings.WalkthroughTarget
import com.habitat.companion.ui.components.BurstKind
import com.habitat.companion.ui.components.BurstParticlePool
import com.habitat.companion.ui.components.clampFocusDurationMinutes
import com.habitat.companion.ui.components.snapToDurationPreset
import com.habitat.companion.ui.state.BossArchetype
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.BossId
import com.habitat.companion.ui.state.FocusArtworkId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM verification suite covering Phase 8:
 * - Bug B: ISO-week / overtime Boss header consistency
 * - Bug C: Square `1:1` fit placement preventing engraving squash
 * - Bug D: Scoped Curbox preference token isolation
 * - 52-boss + 11 Focus-plate 5-layer `BossRigMath` profiles & bounded poses
 * - Bounded `BurstParticlePool` (`MAX_PARTICLES = 24`)
 * - Hex parser, clamps, `CustomFontVault` magic header validator
 * - Per-device display/font isolation in `SyncedAppearanceMapper`
 * - `SettingsSearchCatalog` Phase 8 keywords + `WalkthroughTarget` integrity
 */
class Phase8UnifiedOverhaulTest {

    @Test
    fun bossWeekHeader_matchesWeek1Week52MismatchAndOvertime() {
        val w1 = BossShowcaseState.resolveBossWeekHeader(
            currentIsoWeekIndex = 0,
            isOvertime = false,
            selectedSlotIndex = 0,
        )
        assertEquals(0, w1.effectiveCurrentIndex)
        assertEquals(0, w1.displayedIndex)
        assertTrue(w1.isCurrentWeekSelected)
        assertTrue(w1.headerLabel.startsWith("ISO Week 1/52"))
        assertFalse(w1.headerLabel.contains("Year-End Overtime"))

        val w52 = BossShowcaseState.resolveBossWeekHeader(
            currentIsoWeekIndex = 51,
            isOvertime = false,
            selectedSlotIndex = 51,
        )
        assertEquals(51, w52.effectiveCurrentIndex)
        assertEquals(BossId.W52_YEAR_SOVEREIGN.id, w52.displayedEntry.id)
        assertTrue(w52.isCurrentWeekSelected)
        assertTrue(w52.headerLabel.startsWith("ISO Week 52/52"))

        val mismatch = BossShowcaseState.resolveBossWeekHeader(
            currentIsoWeekIndex = 51,
            isOvertime = false,
            selectedSlotIndex = 0,
        )
        assertFalse(mismatch.isCurrentWeekSelected)
        assertEquals(0, mismatch.displayedIndex)
        assertEquals(51, mismatch.effectiveCurrentIndex)
        assertTrue(mismatch.headerLabel.contains("Viewing W1/52"))
        assertTrue(mismatch.headerLabel.contains("Live W52/52"))

        val overtime = BossShowcaseState.resolveBossWeekHeader(
            currentIsoWeekIndex = 52,
            isOvertime = true,
            selectedSlotIndex = 51,
        )
        assertEquals(51, overtime.effectiveCurrentIndex)
        assertEquals(BossId.W52_YEAR_SOVEREIGN.id, overtime.displayedEntry.id)
        assertTrue(overtime.isCurrentWeekSelected)
        assertTrue(overtime.isOvertime)
        assertTrue(overtime.headerLabel.contains(" · Year-End Overtime"))
    }

    @Test
    fun squareFitPlacement_preservesExactOneToOneCenteredBounds() {
        val (phoneOffset, phoneSize) = computeSquareFitPlacement(1080, 2400)
        assertEquals(1080, phoneSize.width)
        assertEquals(1080, phoneSize.height)
        assertEquals(0, phoneOffset.x)
        assertEquals((2400 - 1080) / 2, phoneOffset.y)

        val (tabletOffset, tabletSize) = computeSquareFitPlacement(2560, 1600)
        assertEquals(1600, tabletSize.width)
        assertEquals(1600, tabletSize.height)
        assertEquals((2560 - 1600) / 2, tabletOffset.x)
        assertEquals(0, tabletOffset.y)

        val (squareOffset, squareSize) = computeSquareFitPlacement(512, 512)
        assertEquals(512, squareSize.width)
        assertEquals(512, squareSize.height)
        assertEquals(0, squareOffset.x)
        assertEquals(0, squareOffset.y)
    }

    @Test
    fun syncPrefFilter_blocksCurboxAndSecretsWhileAllowingBenignKeys() {
        assertFalse(SyncMergeEngine.isAllowedSharedPrefKey("curbox_tier_1"))
        assertFalse(SyncMergeEngine.isAllowedSharedPrefKey("curbox_tier_2"))
        assertFalse(SyncMergeEngine.isAllowedSharedPrefKey("local_curbox_group"))
        assertFalse(SyncMergeEngine.isAllowedSharedPrefKey("gemini_api_key"))
        assertTrue(SyncMergeEngine.isAllowedSharedPrefKey("theme_preset"))
        assertTrue(SyncMergeEngine.isAllowedSharedPrefKey("reward_tier_1_bonus"))
    }

    @Test
    fun bossRigMath_all52BossesAnd11FocusPlatesHaveFiniteBoundedPoses() {
        assertEquals(52, BossCatalog.entries.size)
        val archival = FocusArtworkId.archivalPlates
        assertEquals(11, archival.size)

        val seenArchetypes = mutableSetOf<BossArchetype>()
        val times = listOf(0f, 0.4f, 1.35f, 3.7f, 11.2f, 59.9f)

        BossCatalog.entries.forEach { entry ->
            val spec = EngravingRegistry.specForAssetKey(entry.id)
            val profile = BossRigMath.resolveProfile(spec)
            seenArchetypes += profile.archetype
            assertEquals(5, profile.layers.size)
            BossRigLayerType.entries.forEach { layer ->
                times.forEach { t ->
                    val pose = BossRigMath.evaluateIdlePose(
                        archetype = profile.archetype,
                        layer = layer,
                        timeSec = t,
                        amplitude = 1f,
                        reduceMotion = false,
                        profile = profile,
                    )
                    assertTrue(
                        "Unbounded pose for ${entry.id}/$layer@$t: $pose",
                        pose.isFiniteAndBounded(),
                    )
                }
            }
        }
        assertEquals(8, seenArchetypes.size)

        archival.forEach { plate ->
            val spec = EngravingRegistry.specForFocusArtwork(plate)
            val profile = BossRigMath.resolveProfile(spec)
            assertEquals(5, profile.layers.size)
            BossRigLayerType.entries.forEach { layer ->
                val pose = BossRigMath.evaluateIdlePose(
                    archetype = profile.archetype,
                    layer = layer,
                    timeSec = 1.9f,
                    amplitude = 0.8f,
                    reduceMotion = false,
                    profile = profile,
                )
                assertTrue("Unbounded pose for $plate/$layer: $pose", pose.isFiniteAndBounded())
            }
        }

        // Action reaction remains finite & bounded from 0f..1f
        for (step in 0..20) {
            val u = step / 20f
            val action = BossRigMath.evaluateActionState(progress = u, intensity = 1f, reduceMotion = false)
            assertTrue(action.recoilX.isFinite() && action.recoilY.isFinite())
            assertTrue(action.limbSplayDeg.isFinite() && action.scalePulse.isFinite())
            assertTrue(action.rimFlashAlpha in 0f..1f)
            assertTrue(action.shockwaveProgress in 0f..1f)
        }
    }

    @Test
    fun burstParticlePool_capsAt24AndClearsOnOffOrReduceMotion() {
        assertEquals(24, BurstParticlePool.MAX_PARTICLES)
        val pool = BurstParticlePool()
        val kinematics = burstKinematicsFor(PaletteStyleMode.VIBRANT)

        repeat(5) {
            pool.emit(
                originX = 120f,
                originY = 240f,
                colorArgb = 0xFF7FD1AEL,
                kind = BurstKind.BOSS_IMPACT,
                mode = ParticleBurstMode.VIBRANT,
                kinematics = kinematics,
            )
        }
        assertTrue(pool.activeCount() in 1..BurstParticlePool.MAX_PARTICLES)

        pool.emit(
            originX = 120f,
            originY = 240f,
            colorArgb = 0xFF7FD1AEL,
            kind = BurstKind.CELEBRATE,
            mode = ParticleBurstMode.OFF,
            kinematics = BurstKinematics(1f, 0.2f, 1f, 1f),
        )
        assertEquals(0, pool.activeCount())

        val mono = burstKinematicsFor(PaletteStyleMode.MONOCHROME)
        assertTrue(mono.velocityScale < kinematics.velocityScale)
        assertEquals(0f, mono.swirlFactor, 0.0001f)
    }

    @Test
    fun themeParsersClampsAndFontMagicValidation_workCleanly() {
        assertNotNull(parseHexColorOrNull("#7FD1AE"))
        assertNotNull(parseHexColorOrNull("1F2937"))
        assertNull(parseHexColorOrNull("#ZZZZZZ"))
        assertNull(parseHexColorOrNull("#12345"))
        assertNull(parseHexColorOrNull(""))

        assertEquals(2f, clampSliderThicknessDp(0.5f), 0.001f)
        assertEquals(8f, clampSliderThicknessDp(20f), 0.001f)
        assertEquals(5.5f, clampSliderThicknessDp(5.5f), 0.001f)

        // Removed filler palette names cleanly fall back to EXPRESSIVE
        assertEquals(PaletteStyleMode.EXPRESSIVE, PaletteStyleMode.fromName("RAINBOW"))
        assertEquals(PaletteStyleMode.EXPRESSIVE, PaletteStyleMode.fromName("FRUIT_SALAD"))
        assertEquals(7, PaletteStyleMode.entries.size)

        // Focus duration ruler clamps & preset snapping
        assertEquals(5, clampFocusDurationMinutes(1))
        assertEquals(180, clampFocusDurationMinutes(240))
        assertEquals(42, clampFocusDurationMinutes(42))
        assertEquals(45, snapToDurationPreset(41, listOf(15, 25, 45, 60, 90)))
        assertEquals(25, snapToDurationPreset(22, listOf(15, 25, 45, 60, 90)))

        assertTrue(CustomFontVault.hasValidFontHeader(byteArrayOf(0x00, 0x01, 0x00, 0x00)))
        assertTrue(CustomFontVault.hasValidFontHeader("OTTO".toByteArray()))
        assertTrue(CustomFontVault.hasValidFontHeader("ttcf".toByteArray()))
        assertFalse(CustomFontVault.hasValidFontHeader("MZ\u0090\u0000".toByteArray()))
        assertFalse(CustomFontVault.hasValidFontHeader(byteArrayOf(0x00, 0x01)))
    }

    @Test
    fun stippleCompositionAndBossArtColorModes_matchCraftSpecs() {
        val bossSpec = EngravingRegistry.specForAssetKey(BossId.entries.first().id)
        val stats = computeStippleLayerComposition(bossSpec, targetDots = 6000)
        assertTrue("Expected >= 90% stipple dots, got ${stats.stippleRatio}", stats.stippleRatio >= 0.90f)
        assertTrue("Expected <= 10% whisper contours, got ${stats.contourRatio}", stats.contourRatio <= 0.10f)
        assertTrue("Expected dots in body anchor layer", stats.bodyDots > 0)
        assertTrue("Expected dots in accent core layer", stats.accentDots > 0)

        val themeAccent = Color(0xFF4F46E5L)
        val followTheme = resolveBossArtPalette(
            spec = bossSpec,
            isDark = true,
            colorMode = BossArtColorMode.FOLLOW_APP_THEME,
            themeAccent = themeAccent,
        )
        assertEquals(themeAccent, followTheme.accent)

        val bossSig = resolveBossArtPalette(
            spec = bossSpec,
            isDark = true,
            colorMode = BossArtColorMode.BOSS_SIGNATURE,
            themeAccent = themeAccent,
        )
        assertTrue("Expected signature color to differ from arbitrary theme accent", bossSig.accent != themeAccent)
    }

    @Test
    fun syncedAppearanceMapper_preservesPerDeviceDisplayAndFontFields() {
        val local = PersistedAppearanceState(
            landscapeScaling = true,
            customFontPath = "/data/user/0/com.habitat.companion/files/custom_fonts/active_user_font.ttf",
            customFontDisplayName = "MySerif.ttf",
        )
        val remote = SyncedAppearanceState(
            themeDisplayMode = ThemeDisplayMode.PURE_BLACK_AMOLED.name,
            paletteStyleMode = "RAINBOW",
            bossArtColorMode = BossArtColorMode.BOSS_SIGNATURE.name,
            sliderThicknessDp = 6f,
        )

        val merged = SyncedAppearanceMapper.applyToPersisted(remote, local)
        // Synced appearance fields update & normalize legacy strings
        assertEquals(ThemeDisplayMode.PURE_BLACK_AMOLED.name, merged.themeDisplayMode)
        assertEquals(PaletteStyleMode.EXPRESSIVE.name, merged.paletteStyleMode)
        assertEquals(BossArtColorMode.BOSS_SIGNATURE.name, merged.bossArtColorMode)
        assertEquals(6f, merged.sliderThicknessDp, 0.001f)
        // Per-device display & custom font fields remain strictly local
        assertTrue(merged.landscapeScaling)
        assertEquals(local.customFontPath, merged.customFontPath)
        assertEquals("MySerif.ttf", merged.customFontDisplayName)
    }

    @Test
    fun settingsSearchCatalogAndWalkthroughTargets_coverAllPhase8Keywords() {
        val keywords = listOf(
            "hex", "font", "amoled", "stipple", "signature", "tablet",
            "floating", "wavy", "thickness", "cookie", "particle",
            "burst", "ruler", "sway", "rig", "poke",
        )
        keywords.forEach { kw ->
            val hits = SettingsSearchCatalog.search(kw)
            assertTrue("Expected SettingsSearchCatalog hit for '$kw'", hits.isNotEmpty())
        }

        val targetNames = WalkthroughTarget.entries.map { it.name }
        assertTrue(targetNames.isNotEmpty())
        assertTrue(targetNames.all { it.isNotBlank() })
        assertEquals(targetNames.size, targetNames.toSet().size)
    }
}

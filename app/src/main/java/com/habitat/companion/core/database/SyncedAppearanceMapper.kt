package com.habitat.companion.core.database

import com.habitat.companion.core.sync.SyncedAppearanceState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Pure mapper converting between local DataStore/Prefs ([PersistedAppearanceState] + [HabitatStyleState])
 * and transport-safe [SyncedAppearanceState] envelopes (never touching API keys or device secrets).
 */
object SyncedAppearanceMapper {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun toSyncedState(
        appearance: PersistedAppearanceState,
        style: HabitatStyleState,
    ): SyncedAppearanceState = SyncedAppearanceState(
        themePreset = appearance.themePreset,
        polarity = appearance.polarity,
        themeTone = appearance.themeTone,
        amoledInk = appearance.amoledInk,
        cardOpacityOverride = appearance.cardOpacityOverride,
        customPaletteJson = appearance.customPalette?.let { json.encodeToString(it) },
        shapeProfile = appearance.shapeProfile,
        surfaceStyle = appearance.surfaceStyle,
        accentIntensity = appearance.accentIntensity,
        densityPreset = appearance.densityPreset,
        uiDensity = appearance.uiDensity,
        motionPreset = appearance.motionPreset,
        dotMatrixPattern = appearance.dotMatrixPattern,
        dotMatrixIntensity = appearance.dotMatrixIntensity,
        equippedPalette = appearance.equippedPalette,
        equippedRipple = appearance.equippedRipple,
        monochromeSettingsIcons = appearance.monochromeSettingsIcons,
        styleMode = style.styleMode.id,
        ambientDustParticlesEnabled = style.ambientDustParticlesEnabled,
        engravedSerifEnabled = style.engravedSerifEnabled,
        cornerFiligreeEnabled = style.cornerFiligreeEnabled,
        ambientParallaxEnabled = style.ambientParallaxEnabled,
        challengesAndBossesEnabled = style.challengesAndBossesEnabled,
        hapticsEnabled = style.hapticsEnabled,
        bumTimeShowArt = appearance.bumTimeShowArt,
        homeCardArtSource = appearance.homeCardArtSource,
        homeFocusArtworkId = appearance.focusPillConfig.focusArtworkId,
        showBossCardOnHome = appearance.showBossCardOnHome,
        motionCalibration = appearance.motionCalibration,
        bounceIntensity = appearance.bounceIntensity,
        shapeMorphAmount = appearance.shapeMorphAmount,
        colorVibrancy = appearance.colorVibrancy,
        cornerRoundness = appearance.cornerRoundness,
        themeDisplayMode = appearance.themeDisplayMode,
        paletteStyleMode = appearance.paletteStyleMode,
        colorsFromArtwork = appearance.colorsFromArtwork,
        materialYouEnabled = appearance.materialYouEnabled,
        seedHexOverride = appearance.seedHexOverride,
        typographyPairing = appearance.typographyPairing,
        uiEnhancementsEnabled = appearance.uiEnhancementsEnabled,
        homeCardLayoutStyle = appearance.homeCardLayoutStyle,
        actionsAtBottom = appearance.actionsAtBottom,
        navigationChromeStyle = appearance.navigationChromeStyle,
        floatingLiveFocusBarEnabled = appearance.floatingLiveFocusBarEnabled,
        liveFocusCookieShape = appearance.liveFocusCookieShape,
        liveFocusRotateActive = appearance.liveFocusRotateActive,
        liveFocusProgressRing = appearance.liveFocusProgressRing,
        immersiveHeroEnabled = appearance.immersiveHeroEnabled,
        homeArtOpacity = appearance.homeArtOpacity.coerceIn(0.15f, 0.75f),
        cornerShapeFamily = appearance.cornerShapeFamily,
        groupedStackGap = appearance.groupedStackGap,
        surfaceContrast = appearance.surfaceContrast,
        monochromeControls = appearance.monochromeControls,
        sliderStyle = appearance.sliderStyle,
        sliderThicknessDp = appearance.sliderThicknessDp.coerceIn(2f, 8f),
        particleBurstMode = appearance.particleBurstMode,
        transitionStyle = appearance.transitionStyle,
        magneticPullDepth = appearance.magneticPullDepth.coerceIn(0f, 1f),
        springBounceDamping = appearance.springBounceDamping.coerceIn(0.28f, 0.95f),
        transitionSpeed = appearance.transitionSpeed.coerceIn(0.6f, 1.8f),
        hapticStrength = appearance.hapticStrength,
        bossIdleAmplitude = appearance.bossIdleAmplitude.coerceIn(0f, 1f),
        bossHitReactionIntensity = appearance.bossHitReactionIntensity.coerceIn(0f, 1f),
        artAnimationsEnabled = appearance.artAnimationsEnabled,
    )

    fun applyToPersisted(
        synced: SyncedAppearanceState,
        current: PersistedAppearanceState,
    ): PersistedAppearanceState {
        val parsedCustom = synced.customPaletteJson?.let { raw ->
            runCatching { json.decodeFromString<CustomHexPaletteDto>(raw) }.getOrNull()
        }
        return current.copy(
            themePreset = synced.themePreset,
            polarity = synced.polarity,
            themeTone = synced.themeTone,
            amoledInk = synced.amoledInk,
            cardOpacityOverride = synced.cardOpacityOverride,
            customPalette = parsedCustom,
            shapeProfile = synced.shapeProfile,
            surfaceStyle = synced.surfaceStyle,
            accentIntensity = synced.accentIntensity,
            densityPreset = synced.densityPreset,
            uiDensity = synced.uiDensity,
            motionPreset = synced.motionPreset,
            dotMatrixPattern = synced.dotMatrixPattern,
            dotMatrixIntensity = synced.dotMatrixIntensity,
            equippedPalette = synced.equippedPalette,
            equippedRipple = synced.equippedRipple,
            monochromeSettingsIcons = synced.monochromeSettingsIcons,
            bumTimeShowArt = synced.bumTimeShowArt,
            homeCardArtSource = synced.homeCardArtSource,
            focusPillConfig = current.focusPillConfig.copy(focusArtworkId = synced.homeFocusArtworkId),
            showBossCardOnHome = synced.showBossCardOnHome,
            motionCalibration = synced.motionCalibration,
            bounceIntensity = synced.bounceIntensity.coerceIn(0f, 1f),
            shapeMorphAmount = synced.shapeMorphAmount.coerceIn(0f, 1f),
            colorVibrancy = synced.colorVibrancy.coerceIn(0f, 1f),
            cornerRoundness = synced.cornerRoundness.coerceIn(0f, 1f),
            themeDisplayMode = synced.themeDisplayMode,
            paletteStyleMode = synced.paletteStyleMode,
            colorsFromArtwork = synced.colorsFromArtwork,
            materialYouEnabled = synced.materialYouEnabled,
            seedHexOverride = synced.seedHexOverride,
            typographyPairing = synced.typographyPairing,
            uiEnhancementsEnabled = synced.uiEnhancementsEnabled,
            homeCardLayoutStyle = synced.homeCardLayoutStyle,
            actionsAtBottom = synced.actionsAtBottom,
            navigationChromeStyle = synced.navigationChromeStyle,
            floatingLiveFocusBarEnabled = synced.floatingLiveFocusBarEnabled,
            liveFocusCookieShape = synced.liveFocusCookieShape,
            liveFocusRotateActive = synced.liveFocusRotateActive,
            liveFocusProgressRing = synced.liveFocusProgressRing,
            immersiveHeroEnabled = synced.immersiveHeroEnabled,
            homeArtOpacity = synced.homeArtOpacity.coerceIn(0.15f, 0.75f),
            cornerShapeFamily = synced.cornerShapeFamily,
            groupedStackGap = synced.groupedStackGap,
            surfaceContrast = synced.surfaceContrast,
            monochromeControls = synced.monochromeControls,
            sliderStyle = synced.sliderStyle,
            sliderThicknessDp = synced.sliderThicknessDp.coerceIn(2f, 8f),
            particleBurstMode = synced.particleBurstMode,
            transitionStyle = synced.transitionStyle,
            magneticPullDepth = synced.magneticPullDepth.coerceIn(0f, 1f),
            springBounceDamping = synced.springBounceDamping.coerceIn(0.28f, 0.95f),
            transitionSpeed = synced.transitionSpeed.coerceIn(0.6f, 1.8f),
            hapticStrength = synced.hapticStrength,
            bossIdleAmplitude = synced.bossIdleAmplitude.coerceIn(0f, 1f),
            bossHitReactionIntensity = synced.bossHitReactionIntensity.coerceIn(0f, 1f),
            artAnimationsEnabled = synced.artAnimationsEnabled,
            // Explicitly preserve per-device refresh/density/landscape/font settings untouched!
            preferredRefreshRate = current.preferredRefreshRate,
            displayDensityScale = current.displayDensityScale,
            landscapeScaling = current.landscapeScaling,
            customFontPath = current.customFontPath,
            customFontDisplayName = current.customFontDisplayName,
        )
    }

    fun resolveStyleMode(id: String): HabitatVisualStyleMode =
        HabitatVisualStyleMode.entries.firstOrNull { it.id == id }
            ?: HabitatVisualStyleMode.NORMAL_SOFT

    /** Content signature ignoring Lamport version metadata so remote applies never echo back locally. */
    fun contentFingerprint(synced: SyncedAppearanceState): Int =
        synced.copy(version = com.habitat.companion.core.sync.SyncVersion()).hashCode()
}

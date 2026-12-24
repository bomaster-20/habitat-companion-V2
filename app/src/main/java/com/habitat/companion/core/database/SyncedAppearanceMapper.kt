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
        )
    }

    fun resolveStyleMode(id: String): HabitatVisualStyleMode =
        HabitatVisualStyleMode.entries.firstOrNull { it.id == id }
            ?: HabitatVisualStyleMode.NORMAL_SOFT

    /** Content signature ignoring Lamport version metadata so remote applies never echo back locally. */
    fun contentFingerprint(synced: SyncedAppearanceState): Int =
        synced.copy(version = com.habitat.companion.core.sync.SyncVersion()).hashCode()
}

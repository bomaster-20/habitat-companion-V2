package com.habitat.companion.core.database

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.habitat.companion.ui.state.AccessibilityConfig
import com.habitat.companion.ui.state.BarStyle
import com.habitat.companion.ui.state.BorderContrast
import com.habitat.companion.ui.state.BorderScope
import com.habitat.companion.ui.state.BrandIconVariant
import com.habitat.companion.ui.state.CornerStyle
import com.habitat.companion.ui.state.DotArtMode
import com.habitat.companion.ui.state.DotDensity
import com.habitat.companion.ui.state.DotShape
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.FocusPillConfig
import com.habitat.companion.ui.state.FrameConfig
import com.habitat.companion.ui.state.FrameSourceMode
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HomeCardArtSource
import com.habitat.companion.ui.state.HomeSpotlightMode
import com.habitat.companion.ui.state.MatrixFace
import com.habitat.companion.ui.state.NavBarPosition
import com.habitat.companion.ui.state.NavPreset
import com.habitat.companion.ui.state.NavigationConfig
import com.habitat.companion.ui.state.PillLayout
import com.habitat.companion.ui.state.ThemeSourceMode
import com.habitat.companion.ui.state.ThemeTone
import com.habitat.companion.ui.state.UiDensity
import com.habitat.companion.ui.state.WatchStyle
import com.habitat.companion.core.theme.AccentIntensity
import com.habitat.companion.core.theme.CustomHexPalette
import com.habitat.companion.core.theme.DensityPreset
import com.habitat.companion.core.theme.DockStyle
import com.habitat.companion.core.theme.DotMatrixIntensity
import com.habitat.companion.core.theme.DotMatrixPalettePreset
import com.habitat.companion.core.theme.DotMatrixPattern
import com.habitat.companion.core.theme.DotMatrixRipplePattern
import com.habitat.companion.core.theme.HapticsLevel
import com.habitat.companion.core.theme.HeroTopStat
import com.habitat.companion.core.theme.MotionPreset
import com.habitat.companion.core.theme.RandomizerLocks
import com.habitat.companion.core.theme.ShapeProfile
import com.habitat.companion.core.theme.SurfaceStyle
import com.habitat.companion.core.theme.ThemePolarity
import com.habitat.companion.core.theme.ThemePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class CustomHexPaletteDto(
    val seedCode: String = "#0000",
    val canvasHex: Long = 0xFF0E1014L,
    val surfaceHex: Long = 0xFF161A20L,
    val primaryHex: Long = 0xFF7FD1AEL,
    val secondaryHex: Long = 0xFFF0C37BL,
    val textHex: Long = 0xFFE7ECEAL,
    val isLight: Boolean = false,
)

@Serializable
data class RandomizerLocksDto(
    val lockTone: Boolean = false,
    val lockPalette: Boolean = false,
    val lockFrame: Boolean = false,
    val lockDotArt: Boolean = false,
    val lockArtwork: Boolean = false,
)

@Serializable
data class FrameConfigDto(
    val borderWidthDp: Float = 1.5f,
    val cornerStyle: String = CornerStyle.PIXEL_STEPPED.name,
    val borderScope: String = BorderScope.PILL_AND_HERO.name,
    val socketOutline: Boolean = true,
    val borderContrast: String = BorderContrast.CRISP.name,
)

@Serializable
data class FocusPillConfigDto(
    val layout: String = PillLayout.HERO_STAGE.name,
    val face: String = MatrixFace.HOURGLASS_SAND.name,
    val dotShape: String = DotShape.PIXEL_SQUARE.name,
    val dotDensity: String = DotDensity.BALANCED.name,
    val watchStyle: String = WatchStyle.MONO_CRISP.name,
    val showSeconds: Boolean = true,
    val palette: String = DotMatrixPalettePreset.NOTHING_MONO.name,
    val dotArtMode: String = DotArtMode.STIPPLE_POINT_CLOUD.name,
    val focusArtworkId: String = FocusArtworkId.STARLIGHT_SANCTUM.name,
)

@Serializable
data class NavigationConfigDto(
    val activeTabs: List<String> = NavPreset.BALANCED.tabs.map { it.name },
    val showTabLabels: Boolean = true,
    val compactBarStyle: String = BarStyle.COMPACT_PILL.name,
    val navBarPosition: String = NavBarPosition.BOTTOM.name,
)

@Serializable
data class AccessibilityConfigDto(
    val reduceMotion: Boolean = false,
    val highContrast: Boolean = false,
)

@Serializable
data class PersistedAppearanceState(
    val themeSourceMode: String = ThemeSourceMode.MANUAL.name,
    val themeTone: String = ThemeTone.STANDARD.name,
    val themePreset: String = ThemePreset.PAPER.name,
    val polarity: String = ThemePolarity.LIGHT.name,
    val amoledInk: Boolean = false,
    val cardOpacityOverride: Float? = null,
    val customPalette: CustomHexPaletteDto? = null,
    val allowLightThemes: Boolean = true,
    val randomizerLocks: RandomizerLocksDto = RandomizerLocksDto(),
    val lastSeedCode: String = "#0E14",
    val selectedIconVariant: String = BrandIconVariant.H_MATRIX_NODE.name,
    val frameSourceMode: String = FrameSourceMode.FOLLOW_THEME.name,
    val frameConfig: FrameConfigDto = FrameConfigDto(),
    val focusPillConfig: FocusPillConfigDto = FocusPillConfigDto(),
    val navigationConfig: NavigationConfigDto = NavigationConfigDto(),
    val accessibility: AccessibilityConfigDto = AccessibilityConfigDto(),
    val uiDensity: String = UiDensity.REGULAR.name,
    val densityPreset: String = DensityPreset.COMFORTABLE.name,
    val motionPreset: String = MotionPreset.SNAPPY.name,
    val buttonJiggleTiltEnabled: Boolean = false,
    val shapeProfile: String = ShapeProfile.SOFT.name,
    val surfaceStyle: String = SurfaceStyle.TONAL.name,
    val accentIntensity: String = AccentIntensity.SUBTLE.name,
    val hapticsLevel: String = HapticsLevel.SUBTLE.name,
    val dockStyle: String = DockStyle.FLOATING_PILL.name,
    val heroTopStat: String = HeroTopStat.GOLD.name,
    val dotMatrixPattern: String = DotMatrixPattern.OFF.name,
    val dotMatrixIntensity: String = DotMatrixIntensity.SUBTLE.name,
    val equippedPalette: String = DotMatrixPalettePreset.NOTHING_MONO.name,
    val equippedRipple: String = DotMatrixRipplePattern.CLASSIC_WAVE.name,
    val touchRipplesEnabled: Boolean = false,
    val ambientDriftEnabled: Boolean = false,
    val breathingEnabled: Boolean = false,
    val bossAudioEnabled: Boolean = false,
    val bossAudioMuted: Boolean = true,
    val bossAudioGain: Float = 0.22f,
    val monochromeSettingsIcons: Boolean = false,
    val homeSpotlightMode: String = HomeSpotlightMode.FOCUS_FIRST.name,
    val onboardingCompleted: Boolean = false,
    // Phase 6 expressive physics & truth-locked Home/Preview toggles
    val bumTimeShowArt: Boolean = true,
    val homeCardArtSource: String = HomeCardArtSource.ARCHIVAL_FOCUS_ART.name,
    val showBossCardOnHome: Boolean = false,
    val motionCalibration: String = "EXPRESSIVE",
    val bounceIntensity: Float = 0.72f,
    val shapeMorphAmount: Float = 0.72f,
    val colorVibrancy: Float = 0.70f,
    val cornerRoundness: Float = 0.65f,
    // Phase 8 synced appearance/chrome/physics
    val themeDisplayMode: String = "AUTO",
    val paletteStyleMode: String = "EXPRESSIVE",
    val colorsFromArtwork: Boolean = false,
    val materialYouEnabled: Boolean = false,
    val seedHexOverride: String? = null,
    val typographyPairing: String = "EDITORIAL_MIXED",
    val bossArtColorMode: String = "FOLLOW_APP_THEME",
    val actionsAtBottom: Boolean = false,
    val navigationChromeStyle: String = "FLOATING_PILL",
    val floatingLiveFocusBarEnabled: Boolean = true,
    val liveFocusCookieShape: Boolean = true,
    val liveFocusRotateActive: Boolean = true,
    val liveFocusProgressRing: Boolean = true,
    val immersiveHeroEnabled: Boolean = false,
    val homeArtOpacity: Float = 0.50f,
    val cornerShapeFamily: String = "SQUIRCLE",
    val groupedStackGap: String = "TIGHT_2DP",
    val surfaceContrast: String = "OUTLINED_INK",
    val monochromeControls: Boolean = false,
    val sliderStyle: String = "STANDARD",
    val sliderThicknessDp: Float = 4f,
    val particleBurstMode: String = "SUBTLE",
    val transitionStyle: String = "TELEPORT_MORPH",
    val magneticPullDepth: Float = 0.68f,
    val springBounceDamping: Float = 0.48f,
    val transitionSpeed: Float = 1.0f,
    val hapticStrength: String = "CRISP",
    val bossIdleAmplitude: Float = 0.75f,
    val bossHitReactionIntensity: Float = 0.85f,
    val artAnimationsEnabled: Boolean = true,
    // Phase 10 synced visual gestures, transitions & 120Hz button physics
    val swipeMainTabsEnabled: Boolean = true,
    val swipeSubTabsEnabled: Boolean = true,
    val tabTransitionStyle: String = "ELASTIC_SLIDE",
    val tabIndicatorStyle: String = "RUBBER_BAND_PILL",
    val tabSwitchSpeed: String = "BALANCED",
    val animateTabOnTap: Boolean = true,
    val wrapAroundTabs: Boolean = false,
    val buttonPhysicsProfile: String = "MAGNETIC_VIBRANT",
    val touchPointRimGlowEnabled: Boolean = true,
    val neighborMagneticRippleEnabled: Boolean = true,
    val lockedShakeEnabled: Boolean = true,
    val homePullDownAction: String = "QUICK_COMMAND",
    val topStripSwipeAction: String = "QUICK_COMMAND",
    val tabDoubleTapAction: String = "SCROLL_TOP_OR_RESET",
    val tabLongPressAction: String = "QUICK_ACTION",
    val bossStageVerticalSwipeEnabled: Boolean = true,
    val taskSwipeRightAction: String = "COMPLETE",
    val taskSwipeLeftAction: String = "DEFER_ONE_DAY",
    val showGestureHints: Boolean = true,
    val swipeResistance: Float = 1.0f,
    val springSnappiness: String = "BALANCED",
    val parallaxDepth: Float = 0.55f,
    val tiltIntensity: Float = 0.70f,
    val buttonPressDepth: Float = 0.94f,
    val reboundBounce: Float = 0.65f,
    val magneticPullDp: Float = 4.0f,
    val vibranceRimGlow: Float = 0.85f,
    // STRICTLY PER-DEVICE (never synced!)
    val edgeGuardDp: Int = 28,
    val landscapeScaling: Boolean = false,
    val customFontPath: String? = null,
    val customFontDisplayName: String? = null,
)

private inline fun <reified T : Enum<T>> enumOrDefault(name: String, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: fallback

fun HabitatUiState.toPersistedAppearance(onboardingCompleted: Boolean = !showOnboardingPreview): PersistedAppearanceState =
    PersistedAppearanceState(
        themeSourceMode = themeSourceMode.name,
        themeTone = themeTone.name,
        themePreset = themePreset.name,
        polarity = polarity.name,
        amoledInk = amoledInk,
        cardOpacityOverride = cardOpacityOverride,
        customPalette = customPalette?.let {
            CustomHexPaletteDto(
                seedCode = it.seedCode,
                canvasHex = it.canvasHex,
                surfaceHex = it.surfaceHex,
                primaryHex = it.primaryHex,
                secondaryHex = it.secondaryHex,
                textHex = it.textHex,
                isLight = it.isLight,
            )
        },
        allowLightThemes = allowLightThemes,
        randomizerLocks = RandomizerLocksDto(
            lockTone = randomizerLocks.lockTone,
            lockPalette = randomizerLocks.lockPalette,
            lockFrame = randomizerLocks.lockFrame,
            lockDotArt = randomizerLocks.lockDotArt,
            lockArtwork = randomizerLocks.lockArtwork,
        ),
        lastSeedCode = lastSeedCode,
        selectedIconVariant = selectedIconVariant.name,
        frameSourceMode = frameSourceMode.name,
        frameConfig = FrameConfigDto(
            borderWidthDp = frameConfig.borderWidthDp,
            cornerStyle = frameConfig.cornerStyle.name,
            borderScope = frameConfig.borderScope.name,
            socketOutline = frameConfig.socketOutline,
            borderContrast = frameConfig.borderContrast.name,
        ),
        focusPillConfig = FocusPillConfigDto(
            layout = focusPillConfig.layout.name,
            face = focusPillConfig.face.name,
            dotShape = focusPillConfig.dotShape.name,
            dotDensity = focusPillConfig.dotDensity.name,
            watchStyle = focusPillConfig.watchStyle.name,
            showSeconds = focusPillConfig.showSeconds,
            palette = focusPillConfig.palette.name,
            dotArtMode = focusPillConfig.dotArtMode.name,
            focusArtworkId = focusPillConfig.focusArtworkId.name,
        ),
        navigationConfig = NavigationConfigDto(
            activeTabs = navigationConfig.sanitized().activeTabs.map { it.name },
            showTabLabels = navigationConfig.showTabLabels,
            compactBarStyle = navigationConfig.compactBarStyle.name,
            navBarPosition = navigationConfig.navBarPosition.name,
        ),
        accessibility = AccessibilityConfigDto(
            reduceMotion = accessibility.reduceMotion,
            highContrast = accessibility.highContrast,
        ),
        uiDensity = uiDensity.name,
        densityPreset = densityPreset.name,
        motionPreset = motionPreset.name,
        buttonJiggleTiltEnabled = buttonJiggleTiltEnabled,
        shapeProfile = shapeProfile.name,
        surfaceStyle = surfaceStyle.name,
        accentIntensity = accentIntensity.name,
        hapticsLevel = hapticsLevel.name,
        dockStyle = dockStyle.name,
        heroTopStat = heroTopStat.name,
        dotMatrixPattern = dotMatrixPattern.name,
        dotMatrixIntensity = dotMatrixIntensity.name,
        equippedPalette = equippedPalette.name,
        equippedRipple = equippedRipple.name,
        touchRipplesEnabled = touchRipplesEnabled,
        ambientDriftEnabled = ambientDriftEnabled,
        breathingEnabled = breathingEnabled,
        bossAudioEnabled = bossAudioEnabled,
        bossAudioMuted = bossAudioMuted,
        bossAudioGain = bossAudioGain,
        monochromeSettingsIcons = monochromeSettingsIcons,
        homeSpotlightMode = homeSpotlightMode.name,
        onboardingCompleted = onboardingCompleted,
        bumTimeShowArt = bumTimeShowArt,
        homeCardArtSource = homeCardArtSource.name,
        showBossCardOnHome = showBossCardOnHome,
        motionCalibration = motionCalibration,
        bounceIntensity = bounceIntensity.coerceIn(0f, 1f),
        shapeMorphAmount = shapeMorphAmount.coerceIn(0f, 1f),
        colorVibrancy = colorVibrancy.coerceIn(0f, 1f),
        cornerRoundness = cornerRoundness.coerceIn(0f, 1f),
        themeDisplayMode = themeDisplayMode,
        paletteStyleMode = paletteStyleMode,
        colorsFromArtwork = colorsFromArtwork,
        materialYouEnabled = materialYouEnabled,
        seedHexOverride = seedHexOverride,
        typographyPairing = typographyPairing,
        bossArtColorMode = bossArtColorMode,
        actionsAtBottom = actionsAtBottom,
        navigationChromeStyle = navigationChromeStyle,
        floatingLiveFocusBarEnabled = floatingLiveFocusBarEnabled,
        liveFocusCookieShape = liveFocusCookieShape,
        liveFocusRotateActive = liveFocusRotateActive,
        liveFocusProgressRing = liveFocusProgressRing,
        immersiveHeroEnabled = immersiveHeroEnabled,
        homeArtOpacity = homeArtOpacity.coerceIn(0.15f, 0.75f),
        cornerShapeFamily = cornerShapeFamily,
        groupedStackGap = groupedStackGap,
        surfaceContrast = surfaceContrast,
        monochromeControls = monochromeControls,
        sliderStyle = sliderStyle,
        sliderThicknessDp = sliderThicknessDp.coerceIn(2f, 8f),
        particleBurstMode = particleBurstMode,
        transitionStyle = transitionStyle,
        magneticPullDepth = magneticPullDepth.coerceIn(0f, 1f),
        springBounceDamping = springBounceDamping.coerceIn(0.28f, 0.95f),
        transitionSpeed = transitionSpeed.coerceIn(0.6f, 1.8f),
        hapticStrength = hapticStrength,
        bossIdleAmplitude = bossIdleAmplitude.coerceIn(0f, 1f),
        bossHitReactionIntensity = bossHitReactionIntensity.coerceIn(0f, 1f),
        artAnimationsEnabled = artAnimationsEnabled,
        swipeMainTabsEnabled = swipeMainTabsEnabled,
        swipeSubTabsEnabled = swipeSubTabsEnabled,
        tabTransitionStyle = tabTransitionStyle,
        tabIndicatorStyle = tabIndicatorStyle,
        tabSwitchSpeed = tabSwitchSpeed,
        animateTabOnTap = animateTabOnTap,
        wrapAroundTabs = wrapAroundTabs,
        buttonPhysicsProfile = buttonPhysicsProfile,
        touchPointRimGlowEnabled = touchPointRimGlowEnabled,
        neighborMagneticRippleEnabled = neighborMagneticRippleEnabled,
        lockedShakeEnabled = lockedShakeEnabled,
        homePullDownAction = homePullDownAction,
        topStripSwipeAction = topStripSwipeAction,
        tabDoubleTapAction = tabDoubleTapAction,
        tabLongPressAction = tabLongPressAction,
        bossStageVerticalSwipeEnabled = bossStageVerticalSwipeEnabled,
        taskSwipeRightAction = taskSwipeRightAction,
        taskSwipeLeftAction = taskSwipeLeftAction,
        showGestureHints = showGestureHints,
        swipeResistance = swipeResistance.coerceIn(0.7f, 1.4f),
        springSnappiness = springSnappiness,
        parallaxDepth = parallaxDepth.coerceIn(0f, 1f),
        tiltIntensity = tiltIntensity.coerceIn(0f, 1f),
        buttonPressDepth = buttonPressDepth.coerceIn(0.88f, 0.98f),
        reboundBounce = reboundBounce.coerceIn(0f, 1f),
        magneticPullDp = magneticPullDp.coerceIn(0f, 6f),
        vibranceRimGlow = vibranceRimGlow.coerceIn(0f, 1f),
        edgeGuardDp = edgeGuardDp.coerceIn(16, 40),
        landscapeScaling = landscapeScaling,
        customFontPath = customFontPath,
        customFontDisplayName = customFontDisplayName,
    )

fun PersistedAppearanceState.applyTo(state: HabitatUiState): HabitatUiState =
    state.copy(
        themeSourceMode = enumOrDefault(themeSourceMode, ThemeSourceMode.MANUAL),
        themeTone = enumOrDefault(themeTone, ThemeTone.STANDARD),
        themePreset = enumOrDefault(themePreset, ThemePreset.PAPER),
        polarity = enumOrDefault(polarity, ThemePolarity.LIGHT),
        amoledInk = amoledInk,
        cardOpacityOverride = cardOpacityOverride,
        customPalette = customPalette?.let {
            CustomHexPalette(
                seedCode = it.seedCode,
                canvasHex = it.canvasHex,
                surfaceHex = it.surfaceHex,
                primaryHex = it.primaryHex,
                secondaryHex = it.secondaryHex,
                textHex = it.textHex,
                isLight = it.isLight,
            )
        },
        allowLightThemes = allowLightThemes,
        randomizerLocks = RandomizerLocks(
            lockTone = randomizerLocks.lockTone,
            lockPalette = randomizerLocks.lockPalette,
            lockFrame = randomizerLocks.lockFrame,
            lockDotArt = randomizerLocks.lockDotArt,
            lockArtwork = randomizerLocks.lockArtwork,
        ),
        lastSeedCode = lastSeedCode,
        selectedIconVariant = enumOrDefault(selectedIconVariant, BrandIconVariant.H_MATRIX_NODE),
        frameSourceMode = enumOrDefault(frameSourceMode, FrameSourceMode.FOLLOW_THEME),
        frameConfig = FrameConfig(
            borderWidthDp = frameConfig.borderWidthDp.coerceIn(0.5f, 3f),
            cornerStyle = enumOrDefault(frameConfig.cornerStyle, CornerStyle.PIXEL_STEPPED),
            borderScope = enumOrDefault(frameConfig.borderScope, BorderScope.PILL_AND_HERO),
            socketOutline = frameConfig.socketOutline,
            borderContrast = enumOrDefault(frameConfig.borderContrast, BorderContrast.CRISP),
        ),
        focusPillConfig = FocusPillConfig(
            layout = enumOrDefault(focusPillConfig.layout, PillLayout.HERO_STAGE),
            face = enumOrDefault(focusPillConfig.face, MatrixFace.HOURGLASS_SAND),
            dotShape = enumOrDefault(focusPillConfig.dotShape, DotShape.PIXEL_SQUARE),
            dotDensity = enumOrDefault(focusPillConfig.dotDensity, DotDensity.BALANCED),
            watchStyle = enumOrDefault(focusPillConfig.watchStyle, WatchStyle.MONO_CRISP),
            showSeconds = focusPillConfig.showSeconds,
            palette = enumOrDefault(focusPillConfig.palette, DotMatrixPalettePreset.NOTHING_MONO),
            dotArtMode = enumOrDefault(focusPillConfig.dotArtMode, DotArtMode.STIPPLE_POINT_CLOUD),
            focusArtworkId = enumOrDefault(focusPillConfig.focusArtworkId, FocusArtworkId.STARLIGHT_SANCTUM),
        ),
        navigationConfig = NavigationConfig(
            activeTabs = navigationConfig.activeTabs.mapNotNull { name ->
                HabitatTabId.entries.firstOrNull { it.name == name }
            }.ifEmpty { NavPreset.BALANCED.tabs },
            showTabLabels = navigationConfig.showTabLabels,
            compactBarStyle = enumOrDefault(navigationConfig.compactBarStyle, BarStyle.COMPACT_PILL),
            navBarPosition = enumOrDefault(navigationConfig.navBarPosition, NavBarPosition.BOTTOM),
        ).sanitized(),
        accessibility = AccessibilityConfig(
            reduceMotion = accessibility.reduceMotion,
            highContrast = accessibility.highContrast,
        ),
        uiDensity = enumOrDefault(uiDensity, UiDensity.REGULAR),
        densityPreset = enumOrDefault(densityPreset, DensityPreset.COMFORTABLE),
        motionPreset = enumOrDefault(motionPreset, MotionPreset.SNAPPY),
        buttonJiggleTiltEnabled = buttonJiggleTiltEnabled,
        shapeProfile = enumOrDefault(shapeProfile, ShapeProfile.SOFT),
        surfaceStyle = enumOrDefault(surfaceStyle, SurfaceStyle.TONAL),
        accentIntensity = enumOrDefault(accentIntensity, AccentIntensity.SUBTLE),
        hapticsLevel = enumOrDefault(hapticsLevel, HapticsLevel.SUBTLE),
        dockStyle = enumOrDefault(dockStyle, DockStyle.FLOATING_PILL),
        heroTopStat = enumOrDefault(heroTopStat, HeroTopStat.GOLD),
        dotMatrixPattern = enumOrDefault(dotMatrixPattern, DotMatrixPattern.OFF),
        dotMatrixIntensity = enumOrDefault(dotMatrixIntensity, DotMatrixIntensity.SUBTLE),
        equippedPalette = enumOrDefault(equippedPalette, DotMatrixPalettePreset.NOTHING_MONO),
        equippedRipple = enumOrDefault(equippedRipple, DotMatrixRipplePattern.CLASSIC_WAVE),
        touchRipplesEnabled = touchRipplesEnabled,
        ambientDriftEnabled = ambientDriftEnabled,
        breathingEnabled = breathingEnabled,
        bossAudioEnabled = bossAudioEnabled,
        bossAudioMuted = bossAudioMuted,
        bossAudioGain = bossAudioGain.coerceIn(0f, 0.32f),
        monochromeSettingsIcons = monochromeSettingsIcons,
        homeSpotlightMode = enumOrDefault(homeSpotlightMode, HomeSpotlightMode.BALANCED),
        showOnboardingPreview = state.showOnboardingPreview,
        bumTimeShowArt = bumTimeShowArt,
        homeCardArtSource = enumOrDefault(homeCardArtSource, HomeCardArtSource.ARCHIVAL_FOCUS_ART),
        showBossCardOnHome = showBossCardOnHome,
        motionCalibration = motionCalibration,
        bounceIntensity = bounceIntensity.coerceIn(0f, 1f),
        shapeMorphAmount = shapeMorphAmount.coerceIn(0f, 1f),
        colorVibrancy = colorVibrancy.coerceIn(0f, 1f),
        cornerRoundness = cornerRoundness.coerceIn(0f, 1f),
        themeDisplayMode = themeDisplayMode,
        paletteStyleMode = com.habitat.companion.core.theme.PaletteStyleMode.fromName(paletteStyleMode).name,
        colorsFromArtwork = colorsFromArtwork,
        materialYouEnabled = materialYouEnabled,
        seedHexOverride = seedHexOverride,
        typographyPairing = typographyPairing,
        bossArtColorMode = com.habitat.companion.core.theme.BossArtColorMode.fromName(bossArtColorMode).name,
        actionsAtBottom = actionsAtBottom,
        navigationChromeStyle = navigationChromeStyle,
        floatingLiveFocusBarEnabled = floatingLiveFocusBarEnabled,
        liveFocusCookieShape = liveFocusCookieShape,
        liveFocusRotateActive = liveFocusRotateActive,
        liveFocusProgressRing = liveFocusProgressRing,
        immersiveHeroEnabled = immersiveHeroEnabled,
        homeArtOpacity = homeArtOpacity.coerceIn(0.15f, 0.75f),
        cornerShapeFamily = cornerShapeFamily,
        groupedStackGap = groupedStackGap,
        surfaceContrast = surfaceContrast,
        monochromeControls = monochromeControls,
        sliderStyle = sliderStyle,
        sliderThicknessDp = sliderThicknessDp.coerceIn(2f, 8f),
        particleBurstMode = particleBurstMode,
        transitionStyle = transitionStyle,
        magneticPullDepth = magneticPullDepth.coerceIn(0f, 1f),
        springBounceDamping = springBounceDamping.coerceIn(0.28f, 0.95f),
        transitionSpeed = transitionSpeed.coerceIn(0.6f, 1.8f),
        hapticStrength = hapticStrength,
        bossIdleAmplitude = bossIdleAmplitude.coerceIn(0f, 1f),
        bossHitReactionIntensity = bossHitReactionIntensity.coerceIn(0f, 1f),
        artAnimationsEnabled = artAnimationsEnabled,
        gesturesMotion = com.habitat.companion.ui.state.GesturesMotionPrefs(
            swipeMainTabsEnabled = swipeMainTabsEnabled,
            swipeSubTabsEnabled = swipeSubTabsEnabled,
            tabTransitionStyle = com.habitat.companion.core.theme.TabTransitionStyle.fromName(tabTransitionStyle).name,
            tabIndicatorStyle = com.habitat.companion.core.theme.TabIndicatorStyle.fromName(tabIndicatorStyle).name,
            tabSwitchSpeed = com.habitat.companion.core.theme.TabSwitchSpeed.fromName(tabSwitchSpeed).name,
            animateTabOnTap = animateTabOnTap,
            wrapAroundTabs = wrapAroundTabs,
            buttonPhysicsProfile = com.habitat.companion.core.theme.ButtonPhysicsProfile.fromName(buttonPhysicsProfile).name,
            touchPointRimGlowEnabled = touchPointRimGlowEnabled,
            neighborMagneticRippleEnabled = neighborMagneticRippleEnabled,
            lockedShakeEnabled = lockedShakeEnabled,
            homePullDownAction = com.habitat.companion.core.theme.HomePullDownAction.fromName(homePullDownAction).name,
            topStripSwipeAction = com.habitat.companion.core.theme.TopStripSwipeAction.fromName(topStripSwipeAction).name,
            tabDoubleTapAction = com.habitat.companion.core.theme.TabDoubleTapAction.fromName(tabDoubleTapAction).name,
            tabLongPressAction = com.habitat.companion.core.theme.TabLongPressAction.fromName(tabLongPressAction).name,
            bossStageVerticalSwipeEnabled = bossStageVerticalSwipeEnabled,
            taskSwipeRightAction = com.habitat.companion.core.theme.TaskSwipeRightAction.fromName(taskSwipeRightAction).name,
            taskSwipeLeftAction = com.habitat.companion.core.theme.TaskSwipeLeftAction.fromName(taskSwipeLeftAction).name,
            showGestureHints = showGestureHints,
            swipeResistance = swipeResistance.coerceIn(0.7f, 1.4f),
            springSnappiness = com.habitat.companion.core.theme.SpringSnappiness.fromName(springSnappiness).name,
            parallaxDepth = parallaxDepth.coerceIn(0f, 1f),
            tiltIntensity = tiltIntensity.coerceIn(0f, 1f),
            buttonPressDepth = buttonPressDepth.coerceIn(0.88f, 0.98f),
            reboundBounce = reboundBounce.coerceIn(0f, 1f),
            magneticPullDp = magneticPullDp.coerceIn(0f, 6f),
            vibranceRimGlow = vibranceRimGlow.coerceIn(0f, 1f),
            edgeGuardDp = edgeGuardDp.coerceIn(16, 40),
        ),
        landscapeScaling = landscapeScaling,
        customFontPath = customFontPath,
        customFontDisplayName = customFontDisplayName,
    )

/**
 * DataStore-backed persistence for `LocalHabitatAppearance`, `ThemeSourceMode`,
 * `FrameConfig`, `BrandIconVariant`, `UiDensity`, `NavBarPosition`, and `NavigationConfig`.
 * Zero KSP / zero Room — uses `kotlinx.serialization.json`.
 */
class AppearanceStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val appearanceFlow: Flow<PersistedAppearanceState> = context.habitatCompanionDataStore.data.map { prefs ->
        val raw = prefs[KEY_APPEARANCE] ?: return@map PersistedAppearanceState()
        runCatching { json.decodeFromString<PersistedAppearanceState>(raw) }
            .getOrDefault(PersistedAppearanceState())
    }

    suspend fun load(): PersistedAppearanceState = appearanceFlow.first()

    suspend fun save(state: PersistedAppearanceState) {
        val encoded = json.encodeToString(state)
        context.habitatCompanionDataStore.edit { prefs ->
            prefs[KEY_APPEARANCE] = encoded
        }
    }

    companion object {
        val KEY_APPEARANCE = stringPreferencesKey("habitat_appearance_v1")
    }
}

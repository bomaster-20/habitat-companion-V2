package com.habitat.companion.core.theme

import android.content.Context
import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Single declarative Curbox / Metrolist-inspired theme & customization registry.
 * 4-step tonal surface ladder: canvas -> card -> cardElevated -> cardHighest.
 * AMOLED (#000000 canvas + #232323 0.75dp hairlines) works across ALL 8 dark presets.
 */
enum class ThemePreset(val id: String, val label: String) {
    WALLPAPER("wallpaper", "Wallpaper"),
    SAGE("sage", "Sage"),
    PAPER("paper", "Paper"),
    INK("ink", "Ink"),
    SKY("sky", "Sky"),
    LAVENDER("lavender", "Lavender"),
    BLUSH("blush", "Blush"),
    CLAY("clay", "Clay"),
}

enum class ThemePolarity(val label: String) {
    AUTO("Auto"),
    DARK("Dark"),
    LIGHT("Light"),
}

enum class WindowSizeTier {
    COMPACT,  // < 600dp
    MEDIUM,   // 600..839dp
    EXPANDED, // >= 840dp
}

fun resolveWindowSizeTier(maxWidth: Dp): WindowSizeTier = when {
    maxWidth < 600.dp -> WindowSizeTier.COMPACT
    maxWidth < 840.dp -> WindowSizeTier.MEDIUM
    else -> WindowSizeTier.EXPANDED
}

enum class PreviewViewport(val label: String, val shortLabel: String, val widthDp: Int?) {
    AUTO("Auto", "Auto", null),
    PHONE_390("Phone 390", "390", 390),
    TAB_PORT_720("Tab Port 720", "720", 720),
    TAB_LAND_1080("Tab Land 1080", "1080", 1080),
}

/**
 * Unlockable & equippable Dot-Matrix cosmetic palettes (Section 5).
 * Applied live to the single persistent root MorphingDotMatrixCanvas & 30-day heatmap.
 */
enum class DotMatrixPalettePreset(
    val id: String,
    val label: String,
    val costGold: Int,
    val baseDark: Color,
    val crestDark: Color,
    val baseLight: Color,
    val crestLight: Color,
    val haloColor: Color,
) {
    NOTHING_MONO(
        id = "nothing_mono",
        label = "Nothing Mono",
        costGold = 0,
        baseDark = Color(0xFFE7ECE9),
        crestDark = Color(0xFFFFFFFF),
        baseLight = Color(0xFF28302C),
        crestLight = Color(0xFF0E1210),
        haloColor = Color(0xFFE2E6E4),
    ),
    AMBER_CRT(
        id = "amber_crt",
        label = "Amber CRT",
        costGold = 80,
        baseDark = Color(0xFFEBC378),
        crestDark = Color(0xFFFFD98A),
        baseLight = Color(0xFF8C5B12),
        crestLight = Color(0xFFB8710A),
        haloColor = Color(0xFFF0B44C),
    ),
    EMERALD_MATRIX(
        id = "emerald_matrix",
        label = "Emerald Matrix",
        costGold = 95,
        baseDark = Color(0xFF66DFB5),
        crestDark = Color(0xFFA7FFE0),
        baseLight = Color(0xFF146B50),
        crestLight = Color(0xFF0E8F67),
        haloColor = Color(0xFF53E5B0),
    ),
    BLOOD_MOON(
        id = "blood_moon",
        label = "Blood Moon",
        costGold = 120,
        baseDark = Color(0xFFE97F78),
        crestDark = Color(0xFFFFB2AB),
        baseLight = Color(0xFF8F2D27),
        crestLight = Color(0xFFBF362F),
        haloColor = Color(0xFFEF6B62),
    ),
    ICE_RADAR(
        id = "ice_radar",
        label = "Ice Radar",
        costGold = 110,
        baseDark = Color(0xFF87CCF2),
        crestDark = Color(0xFFC9ECFF),
        baseLight = Color(0xFF1B5D82),
        crestLight = Color(0xFF1876AA),
        haloColor = Color(0xFF64BFEF),
    ),
    ABYSSAL_BONE(
        id = "abyssal_bone",
        label = "Abyssal Bone",
        costGold = 0,
        baseDark = Color(0xFFE2DFD7),
        crestDark = Color(0xFFB83232),
        baseLight = Color(0xFF3E3B36),
        crestLight = Color(0xFF9E2626),
        haloColor = Color(0xFFB83232),
    ),
    // Optional free pink presets (NOT default — tucked inside palette library)
    SAKURA_INK(
        id = "sakura_ink",
        label = "Sakura Ink",
        costGold = 0,
        baseDark = Color(0xFFF3C6D6),
        crestDark = Color(0xFFFFE0EC),
        baseLight = Color(0xFF7A2D49),
        crestLight = Color(0xFF4A172B),
        haloColor = Color(0xFFF48FB1),
    ),
    ABYSSAL_ROSE(
        id = "abyssal_rose",
        label = "Abyssal Rose",
        costGold = 0,
        baseDark = Color(0xFFE699B0),
        crestDark = Color(0xFFD14B6F),
        baseLight = Color(0xFF631C32),
        crestLight = Color(0xFF4A172B),
        haloColor = Color(0xFFD14B6F),
    ),
    NEON_BLOSSOM(
        id = "neon_blossom",
        label = "Neon Blossom",
        costGold = 0,
        baseDark = Color(0xFFFF88C2),
        crestDark = Color(0xFFFFD1E8),
        baseLight = Color(0xFF8C1D56),
        crestLight = Color(0xFF4A172B),
        haloColor = Color(0xFFFF5CA8),
    ),
    MILKSHAKE_PASTEL(
        id = "milkshake_pastel",
        label = "Milkshake Pastel",
        costGold = 0,
        baseDark = Color(0xFFF5CADB),
        crestDark = Color(0xFF4A172B),
        baseLight = Color(0xFF4A172B),
        crestLight = Color(0xFF8A2850),
        haloColor = Color(0xFFEC9EBE),
    ),
}

/**
 * Unlockable & equippable Dot-Matrix ripple propagation styles (Section 5).
 */
enum class DotMatrixRipplePattern(
    val id: String,
    val label: String,
    val costGold: Int,
) {
    CLASSIC_WAVE("classic_wave", "Classic Wave", 0),
    SONAR_RING("sonar_ring", "Sonar Ring", 75),
    DIAGONAL_RAIN("diagonal_rain", "Diagonal Rain", 90),
}

enum class MotionPreset(
    val label: String,
    val dampingRatio: Float,
    val stiffness: Float,
    val allowsJiggle: Boolean,
) {
    VIBRANT_JIGGLE("Vibrant", 0.42f, Spring.StiffnessMediumLow, true),
    BOUNCY("Bouncy", 0.50f, Spring.StiffnessMediumLow, true),
    SNAPPY("Snappy", 0.72f, Spring.StiffnessMedium, true),
    REDUCED("Reduced", 1.0f, Spring.StiffnessHigh, false),
}

enum class ShapeProfile(
    val label: String,
    val heroCorner: Dp,
    val cardCorner: Dp,
    val segmentedOuter: Dp,
    val segmentedInner: Dp,
    val pressedCorner: Dp,
    val chipCorner: Dp,
) {
    SOFT("Soft", 18.dp, 16.dp, 16.dp, 4.dp, 10.dp, 10.dp),
    EXPRESSIVE("Expressive", 28.dp, 26.dp, 24.dp, 5.dp, 12.dp, 14.dp),
    MAX_PILL("Max Pill", 34.dp, 32.dp, 30.dp, 7.dp, 16.dp, 18.dp),
}

enum class SurfaceStyle(val label: String) {
    TONAL("Tonal"),
    HAIRLINE("Hairline"),
    ELEVATED("Elevated"),
}

enum class AccentIntensity(
    val label: String,
    val washAlpha: Float,
    val containerBlend: Float,
) {
    SUBTLE("Subtle", 0.08f, 0.0f),
    BALANCED("Balanced", 0.14f, 0.16f),
    VIBRANT("Vibrant", 0.24f, 0.34f),
}

enum class HapticsLevel(val label: String) {
    OFF("Off"),
    SUBTLE("Subtle"),
    PUNCHY("Punchy"),
}

enum class DensityPreset(
    val label: String,
    val sectionGap: Dp,
    val rowVerticalPadding: Dp,
    val rowMinHeight: Dp,
    val cardPadding: Dp,
) {
    COMPACT("Compact", 12.dp, 9.dp, 54.dp, 14.dp),
    COMFORTABLE("Comfortable", 16.dp, 12.dp, 62.dp, 18.dp),
    SPACIOUS("Spacious", 22.dp, 16.dp, 70.dp, 22.dp),
}

enum class DockStyle(val label: String) {
    FLOATING_PILL("Pill"),
    ICONS_ONLY("Icons"),
    CLASSIC_BAR("Classic"),
}

enum class HeroTopStat(val label: String) {
    GOLD("Gold"),
    FOCUS_TIME("Focus"),
    STREAK("Streak"),
}

enum class FocusLauncherMode(val label: String) {
    LOCAL_TIMER("Local Timer"),
    CURBOX_FOCUS("Curbox Focus"),
}

enum class FocusPhase(val label: String) {
    FOCUS("Focus"),
    SHORT_BREAK("Short Break"),
    LONG_BREAK("Long Break"),
}

enum class DotMatrixPattern(val label: String) {
    OFF("Off"),
    GALAXY("Galaxy"),
    VORTEX("Vortex"),
    FLOWER("Flower"),
    DNA("DNA"),
    ORBITS("Orbits"),
    GRID("Grid"),
}

enum class DotMatrixIntensity(
    val label: String,
    val baseAlpha: Float,
    val waveAmp: Float,
) {
    SUBTLE("Subtle", 0.10f, 8f),
    BALANCED("Balanced", 0.13f, 14f),
    VIVID("Vivid", 0.16f, 20f),
}

enum class CardOpacityPreset(val label: String, val darkAlpha: Float, val lightAlpha: Float, val amoledAlpha: Float) {
    AIRY("Airy", 0.74f, 0.85f, 0.70f),
    BALANCED("Balanced", 0.86f, 0.93f, 0.80f),
    SOLID("Solid", 0.96f, 0.98f, 0.94f),
}

@Immutable
data class HabitatFeel(
    val motionPreset: MotionPreset = MotionPreset.VIBRANT_JIGGLE,
    val buttonJiggleTiltEnabled: Boolean = true,
    val shapeProfile: ShapeProfile = ShapeProfile.EXPRESSIVE,
    val surfaceStyle: SurfaceStyle = SurfaceStyle.TONAL,
    val accentIntensity: AccentIntensity = AccentIntensity.BALANCED,
    val hapticsLevel: HapticsLevel = HapticsLevel.PUNCHY,
    val densityPreset: DensityPreset = DensityPreset.COMFORTABLE,
    val cardOpacity: Float = 0.86f,
    val isDark: Boolean = true,
    val isAmoled: Boolean = false,
) {
    val effectiveJiggleTilt: Boolean
        get() = buttonJiggleTiltEnabled && motionPreset.allowsJiggle

    val heroCardAlpha: Float
        get() = cardOpacity.coerceIn(0.68f, 1f)

    val segmentedRowAlpha: Float
        get() = (if (isDark) cardOpacity + 0.05f else cardOpacity + 0.03f).coerceIn(0.72f, 1f)

    val sheetSurfaceAlpha: Float
        get() = 0.96f
}

@Immutable
data class HabitatSemanticColors(
    val canvas: Color,
    val card: Color,
    val cardSolid: Color,
    val cardElevated: Color,
    val cardHighest: Color,
    val sheetContainer: Color,
    val subtleBorder: Color,
    val borderWidth: Dp,
    val mutedCaption: Color,
    val positive: Color,
    val positiveContainer: Color,
    val onPositiveContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val swatchPrimary: Color,
    val swatchSurface: Color,
    val accentWash: Color,
)

@Immutable
data class ThemeSpec(
    val preset: ThemePreset,
    val darkScheme: ColorScheme,
    val lightScheme: ColorScheme,
    val darkSemantics: HabitatSemanticColors,
    val lightSemantics: HabitatSemanticColors,
)

@Immutable
data class ResolvedHabitatPalette(
    val colorScheme: ColorScheme,
    val semantics: HabitatSemanticColors,
    val isDark: Boolean,
    val isAmoled: Boolean,
)

private fun darkSemantics(
    canvas: Color,
    card: Color,
    cardElevated: Color,
    cardHighest: Color,
    mutedCaption: Color,
    swatchPrimary: Color,
    subtleBorder: Color = Color(0xFF28322E),
    borderWidth: Dp = 0.dp,
) = HabitatSemanticColors(
    canvas = canvas,
    card = card,
    cardSolid = card,
    cardElevated = cardElevated,
    cardHighest = cardHighest,
    sheetContainer = cardElevated.copy(alpha = 0.97f),
    subtleBorder = subtleBorder,
    borderWidth = borderWidth,
    mutedCaption = mutedCaption,
    positive = Color(0xFF94DFC7),
    positiveContainer = Color(0xFF193229),
    onPositiveContainer = Color(0xFFC9F2E4),
    warning = Color(0xFFF0C37B),
    warningContainer = Color(0xFF312614),
    onWarningContainer = Color(0xFFFBE3B8),
    danger = Color(0xFFF09992),
    dangerContainer = Color(0xFF351D1B),
    onDangerContainer = Color(0xFFFFDAD6),
    swatchPrimary = swatchPrimary,
    swatchSurface = cardElevated,
    accentWash = swatchPrimary.copy(alpha = 0.14f),
)

private fun lightSemantics(
    canvas: Color,
    card: Color,
    cardElevated: Color,
    cardHighest: Color,
    mutedCaption: Color,
    swatchPrimary: Color,
    subtleBorder: Color = Color(0xFFD2DBD6),
    borderWidth: Dp = 0.dp,
) = HabitatSemanticColors(
    canvas = canvas,
    card = card,
    cardSolid = card,
    cardElevated = cardElevated,
    cardHighest = cardHighest,
    sheetContainer = cardElevated.copy(alpha = 0.98f),
    subtleBorder = subtleBorder,
    borderWidth = borderWidth,
    mutedCaption = mutedCaption,
    positive = Color(0xFF1F6E56),
    positiveContainer = Color(0xFFD6F1E7),
    onPositiveContainer = Color(0xFF0A2B20),
    warning = Color(0xFF8C5B12),
    warningContainer = Color(0xFFFAEBD1),
    onWarningContainer = Color(0xFF331F02),
    danger = Color(0xFFA23E38),
    dangerContainer = Color(0xFFFCE3E0),
    onDangerContainer = Color(0xFF3D0C0A),
    swatchPrimary = swatchPrimary,
    swatchSurface = cardElevated,
    accentWash = swatchPrimary.copy(alpha = 0.12f),
)

private val SageSpec = ThemeSpec(
    preset = ThemePreset.SAGE,
    darkScheme = darkColorScheme(
        primary = Color(0xFF94DFC7),
        onPrimary = Color(0xFF0A211A),
        primaryContainer = Color(0xFF1B382F),
        onPrimaryContainer = Color(0xFFC9F2E4),
        secondary = Color(0xFFAAC6BC),
        onSecondary = Color(0xFF13261F),
        secondaryContainer = Color(0xFF212E28),
        onSecondaryContainer = Color(0xFFD7E7E0),
        tertiary = Color(0xFFF0C37B),
        onTertiary = Color(0xFF2E1E04),
        background = Color(0xFF0A0E0C),
        onBackground = Color(0xFFE7ECE9),
        surface = Color(0xFF0A0E0C),
        onSurface = Color(0xFFE7ECE9),
        surfaceVariant = Color(0xFF1F2A25),
        onSurfaceVariant = Color(0xFF98A8A0),
        surfaceContainerLowest = Color(0xFF070A08),
        surfaceContainerLow = Color(0xFF101613),
        surfaceContainer = Color(0xFF16201C),
        surfaceContainerHigh = Color(0xFF1F2B26),
        surfaceContainerHighest = Color(0xFF2A3832),
        outline = Color(0xFF3A4B43),
        outlineVariant = Color(0xFF26332D),
    ),
    lightScheme = lightColorScheme(
        primary = Color(0xFF226955),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFC8EFE1),
        onPrimaryContainer = Color(0xFF08241C),
        secondary = Color(0xFF47645A),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE0EAE5),
        onSecondaryContainer = Color(0xFF142720),
        tertiary = Color(0xFF8C5B12),
        onTertiary = Color(0xFFFFFFFF),
        background = Color(0xFFEEF3F0),
        onBackground = Color(0xFF141A17),
        surface = Color(0xFFEEF3F0),
        onSurface = Color(0xFF141A17),
        surfaceVariant = Color(0xFFE2E9E5),
        onSurfaceVariant = Color(0xFF4D5D56),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF7FAF8),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceContainerHigh = Color(0xFFE7EEEC),
        surfaceContainerHighest = Color(0xFFD9E3DE),
        outline = Color(0xFF7B8B83),
        outlineVariant = Color(0xFFCAD5CF),
    ),
    darkSemantics = darkSemantics(
        canvas = Color(0xFF0A0E0C),
        card = Color(0xFF16201C),
        cardElevated = Color(0xFF1F2B26),
        cardHighest = Color(0xFF2A3832),
        mutedCaption = Color(0xFF98A8A0),
        swatchPrimary = Color(0xFF94DFC7),
        subtleBorder = Color(0xFF2B3B34),
    ),
    lightSemantics = lightSemantics(
        canvas = Color(0xFFEEF3F0),
        card = Color(0xFFFFFFFF),
        cardElevated = Color(0xFFE7EEEC),
        cardHighest = Color(0xFFD9E3DE),
        mutedCaption = Color(0xFF4D5D56),
        swatchPrimary = Color(0xFF226955),
        subtleBorder = Color(0xFFCBD6D0),
    ),
)

private val PaperSpec = ThemeSpec(
    preset = ThemePreset.PAPER,
    darkScheme = darkColorScheme(
        primary = Color(0xFFE2D8C7),
        onPrimary = Color(0xFF201B14),
        primaryContainer = Color(0xFF3A3329),
        onPrimaryContainer = Color(0xFFF2EBDF),
        secondary = Color(0xFFC5BBA9),
        onSecondary = Color(0xFF231E16),
        secondaryContainer = Color(0xFF29251F),
        onSecondaryContainer = Color(0xFFE5DDD0),
        tertiary = Color(0xFFD9B277),
        onTertiary = Color(0xFF2A1D09),
        background = Color(0xFF0F0D0B),
        onBackground = Color(0xFFECE8E1),
        surface = Color(0xFF0F0D0B),
        onSurface = Color(0xFFECE8E1),
        surfaceVariant = Color(0xFF26221C),
        onSurfaceVariant = Color(0xFFA8A094),
        surfaceContainerLowest = Color(0xFF0A0907),
        surfaceContainerLow = Color(0xFF171411),
        surfaceContainer = Color(0xFF1E1A16),
        surfaceContainerHigh = Color(0xFF28231E),
        surfaceContainerHighest = Color(0xFF332D27),
        outline = Color(0xFF474139),
        outlineVariant = Color(0xFF2F2B25),
    ),
    lightScheme = lightColorScheme(
        primary = Color(0xFF3D3428),
        onPrimary = Color(0xFFFAF6EE),
        primaryContainer = Color(0xFFEBE2D1),
        onPrimaryContainer = Color(0xFF1F1A12),
        secondary = Color(0xFF665D4F),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFEBE3D5),
        onSecondaryContainer = Color(0xFF231E16),
        tertiary = Color(0xFF8A6024),
        onTertiary = Color(0xFFFFFFFF),
        background = Color(0xFFF2ECE2),
        onBackground = Color(0xFF1E1A14),
        surface = Color(0xFFF2ECE2),
        onSurface = Color(0xFF1E1A14),
        surfaceVariant = Color(0xFFE8E1D3),
        onSurfaceVariant = Color(0xFF5F574B),
        surfaceContainerLowest = Color(0xFFFFFDF8),
        surfaceContainerLow = Color(0xFFF9F5ED),
        surfaceContainer = Color(0xFFFFFCF6),
        surfaceContainerHigh = Color(0xFFEDE6DA),
        surfaceContainerHighest = Color(0xFFE1D9C9),
        outline = Color(0xFF8B8273),
        outlineVariant = Color(0xFFD4CCB9),
    ),
    darkSemantics = darkSemantics(
        canvas = Color(0xFF0F0D0B),
        card = Color(0xFF1E1A16),
        cardElevated = Color(0xFF28231E),
        cardHighest = Color(0xFF332D27),
        mutedCaption = Color(0xFFA8A094),
        swatchPrimary = Color(0xFFE2D8C7),
        subtleBorder = Color(0xFF39332B),
    ),
    lightSemantics = lightSemantics(
        canvas = Color(0xFFF2ECE2),
        card = Color(0xFFFFFCF6),
        cardElevated = Color(0xFFEDE6DA),
        cardHighest = Color(0xFFE1D9C9),
        mutedCaption = Color(0xFF5F574B),
        swatchPrimary = Color(0xFF3D3428),
        subtleBorder = Color(0xFFD6CEBE),
    ),
)

private val InkSpec = ThemeSpec(
    preset = ThemePreset.INK,
    darkScheme = darkColorScheme(
        primary = Color(0xFFF2F4F5),
        onPrimary = Color(0xFF101213),
        primaryContainer = Color(0xFF2D3236),
        onPrimaryContainer = Color(0xFFF4F5F6),
        secondary = Color(0xFFC2C7CC),
        onSecondary = Color(0xFF171A1D),
        secondaryContainer = Color(0xFF25282C),
        onSecondaryContainer = Color(0xFFE4E7EA),
        tertiary = Color(0xFFF0C37B),
        onTertiary = Color(0xFF2B1C04),
        background = Color(0xFF0C0E10),
        onBackground = Color(0xFFECEFF1),
        surface = Color(0xFF0C0E10),
        onSurface = Color(0xFFECEFF1),
        surfaceVariant = Color(0xFF22262A),
        onSurfaceVariant = Color(0xFFA0A7AE),
        surfaceContainerLowest = Color(0xFF08090A),
        surfaceContainerLow = Color(0xFF131517),
        surfaceContainer = Color(0xFF1A1E22),
        surfaceContainerHigh = Color(0xFF23282D),
        surfaceContainerHighest = Color(0xFF2E343A),
        outline = Color(0xFF42474D),
        outlineVariant = Color(0xFF2A2E33),
    ),
    lightScheme = lightColorScheme(
        primary = Color(0xFF17191C),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE3E6EA),
        onPrimaryContainer = Color(0xFF101214),
        secondary = Color(0xFF535961),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE5E8EC),
        onSecondaryContainer = Color(0xFF171A1D),
        tertiary = Color(0xFF8C5B12),
        onTertiary = Color(0xFFFFFFFF),
        background = Color(0xFFF0F2F4),
        onBackground = Color(0xFF121417),
        surface = Color(0xFFF0F2F4),
        onSurface = Color(0xFF121417),
        surfaceVariant = Color(0xFFE5E7EA),
        onSurfaceVariant = Color(0xFF545B63),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF9FAFB),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceContainerHigh = Color(0xFFEAEDF0),
        surfaceContainerHighest = Color(0xFFDFE3E8),
        outline = Color(0xFF7D858E),
        outlineVariant = Color(0xFFCFD4DA),
    ),
    darkSemantics = darkSemantics(
        canvas = Color(0xFF0C0E10),
        card = Color(0xFF1A1E22),
        cardElevated = Color(0xFF23282D),
        cardHighest = Color(0xFF2E343A),
        mutedCaption = Color(0xFFA0A7AE),
        swatchPrimary = Color(0xFFF2F4F5),
        subtleBorder = Color(0xFF333940),
    ),
    lightSemantics = lightSemantics(
        canvas = Color(0xFFF0F2F4),
        card = Color(0xFFFFFFFF),
        cardElevated = Color(0xFFEAEDF0),
        cardHighest = Color(0xFFDFE3E8),
        mutedCaption = Color(0xFF545B63),
        swatchPrimary = Color(0xFF17191C),
        subtleBorder = Color(0xFFCED4DC),
    ),
)

private val SkySpec = ThemeSpec(
    preset = ThemePreset.SKY,
    darkScheme = darkColorScheme(
        primary = Color(0xFF9FD0F2),
        onPrimary = Color(0xFF0A2030),
        primaryContainer = Color(0xFF1B3447),
        onPrimaryContainer = Color(0xFFD0E9FA),
        secondary = Color(0xFFABC2D3),
        onSecondary = Color(0xFF142430),
        secondaryContainer = Color(0xFF202B34),
        onSecondaryContainer = Color(0xFFD7E4EE),
        tertiary = Color(0xFFF0C37B),
        onTertiary = Color(0xFF2E1E04),
        background = Color(0xFF090D11),
        onBackground = Color(0xFFE6ECF1),
        surface = Color(0xFF090D11),
        onSurface = Color(0xFFE6ECF1),
        surfaceVariant = Color(0xFF1D2730),
        onSurfaceVariant = Color(0xFF96A7B5),
        surfaceContainerLowest = Color(0xFF06090C),
        surfaceContainerLow = Color(0xFF11161C),
        surfaceContainer = Color(0xFF172028),
        surfaceContainerHigh = Color(0xFF202C36),
        surfaceContainerHighest = Color(0xFF2A3844),
        outline = Color(0xFF394754),
        outlineVariant = Color(0xFF24303B),
    ),
    lightScheme = lightColorScheme(
        primary = Color(0xFF245F87),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFCDE5F7),
        onPrimaryContainer = Color(0xFF0A2030),
        secondary = Color(0xFF4C6070),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFDEE7EE),
        onSecondaryContainer = Color(0xFF14232F),
        tertiary = Color(0xFF8C5B12),
        onTertiary = Color(0xFFFFFFFF),
        background = Color(0xFFECF2F6),
        onBackground = Color(0xFF131A20),
        surface = Color(0xFFECF2F6),
        onSurface = Color(0xFF131A20),
        surfaceVariant = Color(0xFFE0E8EE),
        onSurfaceVariant = Color(0xFF4C5D6B),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF7FAFC),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceContainerHigh = Color(0xFFE6EEF3),
        surfaceContainerHighest = Color(0xFFD8E4EC),
        outline = Color(0xFF7B8A96),
        outlineVariant = Color(0xFFC9D4DC),
    ),
    darkSemantics = darkSemantics(
        canvas = Color(0xFF090D11),
        card = Color(0xFF172028),
        cardElevated = Color(0xFF202C36),
        cardHighest = Color(0xFF2A3844),
        mutedCaption = Color(0xFF96A7B5),
        swatchPrimary = Color(0xFF9FD0F2),
        subtleBorder = Color(0xFF2C3B48),
    ),
    lightSemantics = lightSemantics(
        canvas = Color(0xFFECF2F6),
        card = Color(0xFFFFFFFF),
        cardElevated = Color(0xFFE6EEF3),
        cardHighest = Color(0xFFD8E4EC),
        mutedCaption = Color(0xFF4C5D6B),
        swatchPrimary = Color(0xFF245F87),
        subtleBorder = Color(0xFFC8D4DE),
    ),
)

private val LavenderSpec = ThemeSpec(
    preset = ThemePreset.LAVENDER,
    darkScheme = darkColorScheme(
        primary = Color(0xFFCBBBF2),
        onPrimary = Color(0xFF1E1636),
        primaryContainer = Color(0xFF2F2847),
        onPrimaryContainer = Color(0xFFE5DEFA),
        secondary = Color(0xFFBEB7D1),
        onSecondary = Color(0xFF1E1A2B),
        secondaryContainer = Color(0xFF262231),
        onSecondaryContainer = Color(0xFFE2DCEE),
        tertiary = Color(0xFFF0C37B),
        onTertiary = Color(0xFF2E1E04),
        background = Color(0xFF0C0B11),
        onBackground = Color(0xFFECEAF2),
        surface = Color(0xFF0C0B11),
        onSurface = Color(0xFFECEAF2),
        surfaceVariant = Color(0xFF221F2C),
        onSurfaceVariant = Color(0xFFA29CB5),
        surfaceContainerLowest = Color(0xFF08070B),
        surfaceContainerLow = Color(0xFF14121A),
        surfaceContainer = Color(0xFF1C1925),
        surfaceContainerHigh = Color(0xFF262231),
        surfaceContainerHighest = Color(0xFF312C3F),
        outline = Color(0xFF423D50),
        outlineVariant = Color(0xFF2B2736),
    ),
    lightScheme = lightColorScheme(
        primary = Color(0xFF5B4A8A),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE5DDF7),
        onPrimaryContainer = Color(0xFF1C1333),
        secondary = Color(0xFF5E576E),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE8E4F0),
        onSecondaryContainer = Color(0xFF1E1A28),
        tertiary = Color(0xFF8C5B12),
        onTertiary = Color(0xFFFFFFFF),
        background = Color(0xFFF1EFF6),
        onBackground = Color(0xFF191621),
        surface = Color(0xFFF1EFF6),
        onSurface = Color(0xFF191621),
        surfaceVariant = Color(0xFFE7E4EE),
        onSurfaceVariant = Color(0xFF585167),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF9F8FC),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceContainerHigh = Color(0xFFECE9F3),
        surfaceContainerHighest = Color(0xFFE0DCEB),
        outline = Color(0xFF868096),
        outlineVariant = Color(0xFFD1CCDC),
    ),
    darkSemantics = darkSemantics(
        canvas = Color(0xFF0C0B11),
        card = Color(0xFF1C1925),
        cardElevated = Color(0xFF262231),
        cardHighest = Color(0xFF312C3F),
        mutedCaption = Color(0xFFA29CB5),
        swatchPrimary = Color(0xFFCBBBF2),
        subtleBorder = Color(0xFF363147),
    ),
    lightSemantics = lightSemantics(
        canvas = Color(0xFFF1EFF6),
        card = Color(0xFFFFFFFF),
        cardElevated = Color(0xFFECE9F3),
        cardHighest = Color(0xFFE0DCEB),
        mutedCaption = Color(0xFF585167),
        swatchPrimary = Color(0xFF5B4A8A),
        subtleBorder = Color(0xFFD2CCE0),
    ),
)

private val BlushSpec = ThemeSpec(
    preset = ThemePreset.BLUSH,
    darkScheme = darkColorScheme(
        primary = Color(0xFFEDB8B3),
        onPrimary = Color(0xFF311614),
        primaryContainer = Color(0xFF422624),
        onPrimaryContainer = Color(0xFFFADAD7),
        secondary = Color(0xFFD1B7B4),
        onSecondary = Color(0xFF281A18),
        secondaryContainer = Color(0xFF2D2221),
        onSecondaryContainer = Color(0xFFEBDCDA),
        tertiary = Color(0xFFF0C37B),
        onTertiary = Color(0xFF2E1E04),
        background = Color(0xFF0F0B0B),
        onBackground = Color(0xFFF0E8E7),
        surface = Color(0xFF0F0B0B),
        onSurface = Color(0xFFF0E8E7),
        surfaceVariant = Color(0xFF261F1F),
        onSurfaceVariant = Color(0xFFB09D9C),
        surfaceContainerLowest = Color(0xFF0A0707),
        surfaceContainerLow = Color(0xFF171212),
        surfaceContainer = Color(0xFF1F1818),
        surfaceContainerHigh = Color(0xFF2A2121),
        surfaceContainerHighest = Color(0xFF362B2B),
        outline = Color(0xFF4A3B3A),
        outlineVariant = Color(0xFF312625),
    ),
    lightScheme = lightColorScheme(
        primary = Color(0xFF8C4C47),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFF6DCDA),
        onPrimaryContainer = Color(0xFF2D1210),
        secondary = Color(0xFF6B5654),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFEDE2E1),
        onSecondaryContainer = Color(0xFF241716),
        tertiary = Color(0xFF8C5B12),
        onTertiary = Color(0xFFFFFFFF),
        background = Color(0xFFF5EEED),
        onBackground = Color(0xFF1E1615),
        surface = Color(0xFFF5EEED),
        onSurface = Color(0xFF1E1615),
        surfaceVariant = Color(0xFFECE2E0),
        onSurfaceVariant = Color(0xFF665351),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFBF8F7),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceContainerHigh = Color(0xFFF0E7E5),
        surfaceContainerHighest = Color(0xFFE6DAD8),
        outline = Color(0xFF93807E),
        outlineVariant = Color(0xFFD8CAC8),
    ),
    darkSemantics = darkSemantics(
        canvas = Color(0xFF0F0B0B),
        card = Color(0xFF1F1818),
        cardElevated = Color(0xFF2A2121),
        cardHighest = Color(0xFF362B2B),
        mutedCaption = Color(0xFFB09D9C),
        swatchPrimary = Color(0xFFEDB8B3),
        subtleBorder = Color(0xFF3D3030),
    ),
    lightSemantics = lightSemantics(
        canvas = Color(0xFFF5EEED),
        card = Color(0xFFFFFFFF),
        cardElevated = Color(0xFFF0E7E5),
        cardHighest = Color(0xFFE6DAD8),
        mutedCaption = Color(0xFF665351),
        swatchPrimary = Color(0xFF8C4C47),
        subtleBorder = Color(0xFFDCCBC8),
    ),
)

private val ClaySpec = ThemeSpec(
    preset = ThemePreset.CLAY,
    darkScheme = darkColorScheme(
        primary = Color(0xFFE8BE9D),
        onPrimary = Color(0xFF2F1B0C),
        primaryContainer = Color(0xFF422C1D),
        onPrimaryContainer = Color(0xFFF8DFCB),
        secondary = Color(0xFFCEB8A7),
        onSecondary = Color(0xFF271B12),
        secondaryContainer = Color(0xFF2C231E),
        onSecondaryContainer = Color(0xFFEADED4),
        tertiary = Color(0xFF94DFC7),
        onTertiary = Color(0xFF0A211A),
        background = Color(0xFF0F0C0A),
        onBackground = Color(0xFFEEE9E4),
        surface = Color(0xFF0F0C0A),
        onSurface = Color(0xFFEEE9E4),
        surfaceVariant = Color(0xFF261F1B),
        onSurfaceVariant = Color(0xFFAE9F94),
        surfaceContainerLowest = Color(0xFF0A0807),
        surfaceContainerLow = Color(0xFF161310),
        surfaceContainer = Color(0xFF1E1915),
        surfaceContainerHigh = Color(0xFF29221D),
        surfaceContainerHighest = Color(0xFF342C26),
        outline = Color(0xFF4A3F36),
        outlineVariant = Color(0xFF302822),
    ),
    lightScheme = lightColorScheme(
        primary = Color(0xFF855635),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFF5DFCE),
        onPrimaryContainer = Color(0xFF2D180A),
        secondary = Color(0xFF69584C),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFEDE4DC),
        onSecondaryContainer = Color(0xFF231A14),
        tertiary = Color(0xFF226955),
        onTertiary = Color(0xFFFFFFFF),
        background = Color(0xFFF4EFE9),
        onBackground = Color(0xFF1D1712),
        surface = Color(0xFFF4EFE9),
        onSurface = Color(0xFF1D1712),
        surfaceVariant = Color(0xFFEAE1D9),
        onSurfaceVariant = Color(0xFF625347),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFAF7F4),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceContainerHigh = Color(0xFFEEE6DE),
        surfaceContainerHighest = Color(0xFFE3D8CE),
        outline = Color(0xFF8E8074),
        outlineVariant = Color(0xFFD5CAC0),
    ),
    darkSemantics = darkSemantics(
        canvas = Color(0xFF0F0C0A),
        card = Color(0xFF1E1915),
        cardElevated = Color(0xFF29221D),
        cardHighest = Color(0xFF342C26),
        mutedCaption = Color(0xFFAE9F94),
        swatchPrimary = Color(0xFFE8BE9D),
        subtleBorder = Color(0xFF3C322A),
    ),
    lightSemantics = lightSemantics(
        canvas = Color(0xFFF4EFE9),
        card = Color(0xFFFFFFFF),
        cardElevated = Color(0xFFEEE6DE),
        cardHighest = Color(0xFFE3D8CE),
        mutedCaption = Color(0xFF625347),
        swatchPrimary = Color(0xFF855635),
        subtleBorder = Color(0xFFD7CBC0),
    ),
)

private val WallpaperFallbackSpec = ThemeSpec(
    preset = ThemePreset.WALLPAPER,
    darkScheme = darkColorScheme(
        primary = Color(0xFF7ECAD8),
        onPrimary = Color(0xFF0A2229),
        primaryContainer = Color(0xFF1B3B44),
        onPrimaryContainer = Color(0xFFCFF3FA),
        secondary = Color(0xFF9AC5D1),
        onSecondary = Color(0xFF12262C),
        secondaryContainer = Color(0xFF21373E),
        onSecondaryContainer = Color(0xFFD5EAF0),
        tertiary = Color(0xFFB5B9E0),
        onTertiary = Color(0xFF1C203D),
        background = Color(0xFF0B1114),
        onBackground = Color(0xFFE3EDF0),
        surface = Color(0xFF0B1114),
        onSurface = Color(0xFFE3EDF0),
        surfaceVariant = Color(0xFF1B272D),
        onSurfaceVariant = Color(0xFFA9BFC6),
        surfaceContainerLowest = Color(0xFF060A0C),
        surfaceContainerLow = Color(0xFF10181C),
        surfaceContainer = Color(0xFF152025),
        surfaceContainerHigh = Color(0xFF1E2C33),
        surfaceContainerHighest = Color(0xFF283840),
        outline = Color(0xFF4F666E),
        outlineVariant = Color(0xFF283A41),
    ),
    lightScheme = lightColorScheme(
        primary = Color(0xFF1D6675),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFCBEBF2),
        onPrimaryContainer = Color(0xFF092A32),
        secondary = Color(0xFF466972),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD6E9EE),
        onSecondaryContainer = Color(0xFF142A30),
        tertiary = Color(0xFF4C527F),
        onTertiary = Color(0xFFFFFFFF),
        background = Color(0xFFEDF4F6),
        onBackground = Color(0xFF122024),
        surface = Color(0xFFEDF4F6),
        onSurface = Color(0xFF122024),
        surfaceVariant = Color(0xFFDDE8EC),
        onSurfaceVariant = Color(0xFF445860),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF5FAFB),
        surfaceContainer = Color(0xFFE6EFF2),
        surfaceContainerHigh = Color(0xFFDCE7EB),
        surfaceContainerHighest = Color(0xFFD1DFE4),
        outline = Color(0xFF6B8188),
        outlineVariant = Color(0xFFC3D3D8),
    ),
    darkSemantics = darkSemantics(
        canvas = Color(0xFF0B1114),
        card = Color(0xFF152025),
        cardElevated = Color(0xFF1E2C33),
        cardHighest = Color(0xFF283840),
        mutedCaption = Color(0xFF9DB4BC),
        swatchPrimary = Color(0xFF7ECAD8),
        subtleBorder = Color(0xFF2B3F47),
    ),
    lightSemantics = lightSemantics(
        canvas = Color(0xFFEDF4F6),
        card = Color(0xFFFFFFFF),
        cardElevated = Color(0xFFE6EFF2),
        cardHighest = Color(0xFFDCE7EB),
        mutedCaption = Color(0xFF4A6068),
        swatchPrimary = Color(0xFF1D6675),
        subtleBorder = Color(0xFFC5D5DA),
    ),
)

val ThemeRegistry: List<ThemeSpec> = listOf(
    WallpaperFallbackSpec,
    SageSpec,
    PaperSpec,
    InkSpec,
    SkySpec,
    LavenderSpec,
    BlushSpec,
    ClaySpec,
)

fun themeSpecFor(preset: ThemePreset): ThemeSpec =
    ThemeRegistry.firstOrNull { it.preset == preset } ?: SageSpec

fun defaultCardOpacityFor(isDark: Boolean, isAmoled: Boolean): Float = when {
    isDark && isAmoled -> CardOpacityPreset.BALANCED.amoledAlpha
    isDark -> CardOpacityPreset.BALANCED.darkAlpha
    else -> CardOpacityPreset.BALANCED.lightAlpha
}

fun resolveThemePalette(
    preset: ThemePreset,
    isDark: Boolean,
    amoledEnabled: Boolean,
    context: Context,
    surfaceStyle: SurfaceStyle = SurfaceStyle.TONAL,
    accentIntensity: AccentIntensity = AccentIntensity.BALANCED,
    cardOpacity: Float? = null,
): ResolvedHabitatPalette {
    val activeAmoled = isDark && amoledEnabled
    val resolvedOpacity = (cardOpacity ?: defaultCardOpacityFor(isDark, activeAmoled)).coerceIn(0.68f, 1f)

    val baseScheme: ColorScheme
    val baseSemantics: HabitatSemanticColors

    if (preset == ThemePreset.WALLPAPER && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dynamicScheme = if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        baseScheme = dynamicScheme
        baseSemantics = if (isDark) {
            darkSemantics(
                canvas = dynamicScheme.surface,
                card = dynamicScheme.surfaceContainer,
                cardElevated = dynamicScheme.surfaceContainerHigh,
                cardHighest = dynamicScheme.surfaceContainerHighest,
                mutedCaption = dynamicScheme.onSurfaceVariant,
                swatchPrimary = dynamicScheme.primary,
                subtleBorder = dynamicScheme.outlineVariant,
            )
        } else {
            lightSemantics(
                canvas = dynamicScheme.surface,
                card = dynamicScheme.surfaceContainerLowest,
                cardElevated = dynamicScheme.surfaceContainerHigh,
                cardHighest = dynamicScheme.surfaceContainerHighest,
                mutedCaption = dynamicScheme.onSurfaceVariant,
                swatchPrimary = dynamicScheme.primary,
                subtleBorder = dynamicScheme.outlineVariant,
            )
        }
    } else {
        val spec = themeSpecFor(preset)
        baseScheme = if (isDark) spec.darkScheme else spec.lightScheme
        baseSemantics = if (isDark) spec.darkSemantics else spec.lightSemantics
    }

    val blendedContainer = if (accentIntensity.containerBlend > 0f) {
        lerp(baseScheme.primaryContainer, baseScheme.primary, accentIntensity.containerBlend * 0.45f)
    } else {
        baseScheme.primaryContainer
    }

    val tonedScheme = baseScheme.copy(
        primaryContainer = blendedContainer,
    )

    if (activeAmoled) {
        val elevatedCard = if (surfaceStyle == SurfaceStyle.ELEVATED) Color(0xFF1A1A1A) else Color(0xFF121212)
        val highestCard = if (surfaceStyle == SurfaceStyle.ELEVATED) Color(0xFF282828) else Color(0xFF1F1F1F)
        val amoledScheme = tonedScheme.copy(
            background = Color(0xFF000000),
            surface = Color(0xFF000000),
            surfaceContainerLowest = Color(0xFF000000),
            surfaceContainerLow = Color(0xFF080808),
            surfaceContainer = Color(0xFF0D0D0D),
            surfaceContainerHigh = elevatedCard,
            surfaceContainerHighest = highestCard,
            surfaceVariant = elevatedCard,
            outlineVariant = Color(0xFF232323),
        )
        val amoledSemantics = baseSemantics.copy(
            canvas = Color(0xFF000000),
            cardSolid = Color(0xFF0D0D0D),
            card = Color(0xFF0D0D0D).copy(alpha = resolvedOpacity),
            cardElevated = elevatedCard,
            cardHighest = highestCard,
            sheetContainer = Color(0xFF111111).copy(alpha = 0.96f),
            subtleBorder = Color(0xFF232323),
            borderWidth = 0.75.dp,
            accentWash = tonedScheme.primary.copy(alpha = accentIntensity.washAlpha),
        )
        return ResolvedHabitatPalette(amoledScheme, amoledSemantics, isDark = true, isAmoled = true)
    }

    val elevatedStep = when (surfaceStyle) {
        SurfaceStyle.ELEVATED -> if (isDark) lerp(baseSemantics.cardElevated, Color.White, 0.05f) else lerp(baseSemantics.cardElevated, Color.Black, 0.03f)
        else -> baseSemantics.cardElevated
    }
    val highestStep = when (surfaceStyle) {
        SurfaceStyle.ELEVATED -> if (isDark) lerp(baseSemantics.cardHighest, Color.White, 0.07f) else lerp(baseSemantics.cardHighest, Color.Black, 0.05f)
        else -> baseSemantics.cardHighest
    }
    val solidCard = when (surfaceStyle) {
        SurfaceStyle.ELEVATED -> if (isDark) lerp(baseSemantics.cardSolid, Color.White, 0.04f) else baseSemantics.cardSolid
        else -> baseSemantics.cardSolid
    }
    val borderWidth = if (surfaceStyle == SurfaceStyle.HAIRLINE) 0.75.dp else 0.dp
    val sheetColor = if (isDark) {
        elevatedStep.copy(alpha = 0.96f)
    } else {
        baseSemantics.cardSolid.copy(alpha = 0.97f)
    }

    val finalSemantics = baseSemantics.copy(
        cardSolid = solidCard,
        card = solidCard.copy(alpha = resolvedOpacity),
        cardElevated = elevatedStep,
        cardHighest = highestStep,
        sheetContainer = sheetColor,
        borderWidth = borderWidth,
        accentWash = tonedScheme.primary.copy(alpha = accentIntensity.washAlpha),
    )

    return ResolvedHabitatPalette(
        colorScheme = tonedScheme,
        semantics = finalSemantics,
        isDark = isDark,
        isAmoled = false,
    )
}

fun resolveToneAdjustedPalette(
    baseResolved: ResolvedHabitatPalette,
    tone: com.habitat.companion.ui.state.ThemeTone,
    preset: ThemePreset,
    isDark: Boolean,
    effectiveAmoled: Boolean,
    resolvedOpacity: Float,
): ResolvedHabitatPalette {
    val clampedOpacity = resolvedOpacity.coerceIn(0.68f, 1f)
    return when (tone) {
        com.habitat.companion.ui.state.ThemeTone.ABYSSAL_ARCHIVE -> if (isDark) {
            val obsidian = if (effectiveAmoled) Color(0xFF000000) else Color(0xFF040507)
            val bone = Color(0xFFE2DFD7)
            val crimson = Color(0xFFB83232)
            val crimsonBright = Color(0xFFD84B4B)
            val abyssalPrimary = if (preset == ThemePreset.INK) {
                crimsonBright
            } else {
                lerp(crimsonBright, baseResolved.colorScheme.primary, 0.58f)
            }
            val abyssalOnPrimary = AppThemeRandomizer.ensureReadableText(Color(0xFFFFFFFF), abyssalPrimary)
            val abyssalContainer = lerp(Color(0xFF140D0E), abyssalPrimary, 0.24f)
            val abyssalBorder = lerp(Color(0xFF342325), abyssalPrimary, 0.22f)
            baseResolved.copy(
                colorScheme = baseResolved.colorScheme.copy(
                    primary = abyssalPrimary,
                    onPrimary = abyssalOnPrimary,
                    primaryContainer = abyssalContainer,
                    onPrimaryContainer = bone,
                    background = obsidian,
                    surface = obsidian,
                    onBackground = bone,
                    onSurface = bone,
                    surfaceContainer = Color(0xFF0B0C10),
                    surfaceContainerHigh = Color(0xFF13151B),
                    surfaceContainerHighest = Color(0xFF1B1D25),
                    outlineVariant = abyssalBorder,
                ),
                semantics = baseResolved.semantics.copy(
                    canvas = obsidian,
                    cardSolid = Color(0xFF0B0C10),
                    card = Color(0xFF0B0C10).copy(alpha = clampedOpacity),
                    cardElevated = Color(0xFF13151B),
                    cardHighest = Color(0xFF1B1D25),
                    sheetContainer = Color(0xFF0E1015).copy(alpha = 0.98f),
                    subtleBorder = abyssalBorder,
                    borderWidth = 0.85.dp,
                    danger = crimsonBright,
                    dangerContainer = Color(0xFF351114),
                    onDangerContainer = Color(0xFFFFD8D8),
                    accentWash = lerp(crimson, abyssalPrimary, 0.5f).copy(alpha = 0.16f),
                ),
            )
        } else {
            val parchment = Color(0xFFF3EFEA)
            val crimson = Color(0xFF962424)
            val abyssalPrimary = if (preset == ThemePreset.INK) {
                crimson
            } else {
                lerp(crimson, baseResolved.colorScheme.primary, 0.58f)
            }
            val abyssalContainer = lerp(parchment, abyssalPrimary, 0.16f)
            val abyssalBorder = lerp(Color(0xFFCBBFB9), abyssalPrimary, 0.18f)
            baseResolved.copy(
                colorScheme = baseResolved.colorScheme.copy(
                    primary = abyssalPrimary,
                    primaryContainer = abyssalContainer,
                    onPrimaryContainer = AppThemeRandomizer.ensureReadableText(Color(0xFF201010), abyssalContainer),
                    background = parchment,
                    surface = parchment,
                ),
                semantics = baseResolved.semantics.copy(
                    canvas = parchment,
                    card = baseResolved.semantics.cardSolid.copy(alpha = clampedOpacity),
                    subtleBorder = abyssalBorder,
                    borderWidth = 0.85.dp,
                    accentWash = abyssalPrimary.copy(alpha = 0.10f),
                ),
            )
        }
        com.habitat.companion.ui.state.ThemeTone.STANDARD -> if (isDark && preset == ThemePreset.INK && !effectiveAmoled) {
            val stdCanvas = Color(0xFF0E1014)
            baseResolved.copy(
                colorScheme = baseResolved.colorScheme.copy(
                    background = stdCanvas,
                    surface = stdCanvas,
                    primary = Color(0xFFE7ECEA),
                    onPrimary = Color(0xFF101316),
                    primaryContainer = Color(0xFF232931),
                    onPrimaryContainer = Color(0xFFF1F5F4),
                    secondary = Color(0xFF7FD1AE),
                    tertiary = Color(0xFFF0C37B),
                ),
                semantics = baseResolved.semantics.copy(
                    canvas = stdCanvas,
                    cardSolid = Color(0xFF161A20),
                    card = Color(0xFF161A20).copy(alpha = clampedOpacity),
                    cardElevated = Color(0xFF1E232B),
                    cardHighest = Color(0xFF282F39),
                    sheetContainer = Color(0xFF1A1F26).copy(alpha = 0.97f),
                    subtleBorder = Color(0xFF2E3642),
                ),
            )
        } else {
            baseResolved
        }
    }
}

@Immutable
data class HabitatVisualLanguage(
    val tone: com.habitat.companion.ui.state.ThemeTone = com.habitat.companion.ui.state.ThemeTone.STANDARD,
    val cornerDp: Dp = 16.dp,
    val chipCornerDp: Dp = 14.dp,
    val usesMonolithTicks: Boolean = false,
    val usesRazorNavRule: Boolean = false,
    val usesSharpButtons: Boolean = false,
    val letterSpacedHeaders: Boolean = false,
    val glacialMotion: Boolean = false,
    val crimsonGlowColor: Color = Color(0xFFB83232),
    val engravedBorderColor: Color = Color(0xFF2B2223),
)

val LocalHabitatColors = staticCompositionLocalOf { SageSpec.darkSemantics }
val LocalHabitatFeel = staticCompositionLocalOf { HabitatFeel() }
val LocalHabitatVisualLanguage = staticCompositionLocalOf { HabitatVisualLanguage() }
val LocalHabitatAppearance = staticCompositionLocalOf { com.habitat.companion.ui.state.AppearanceConfig() }
val LocalHabitatDensity = staticCompositionLocalOf { com.habitat.companion.ui.state.UiDensity.REGULAR }

object HabitatTheme {
    val colors: HabitatSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalHabitatColors.current

    val feel: HabitatFeel
        @Composable
        @ReadOnlyComposable
        get() = LocalHabitatFeel.current

    val visual: HabitatVisualLanguage
        @Composable
        @ReadOnlyComposable
        get() = LocalHabitatVisualLanguage.current

    val appearance: com.habitat.companion.ui.state.AppearanceConfig
        @Composable
        @ReadOnlyComposable
        get() = LocalHabitatAppearance.current

    val density: com.habitat.companion.ui.state.UiDensity
        @Composable
        @ReadOnlyComposable
        get() = LocalHabitatDensity.current
}

@Composable
fun HabitatCompanionTheme(
    preset: ThemePreset = ThemePreset.INK,
    polarity: ThemePolarity = ThemePolarity.DARK,
    amoledEnabled: Boolean = false,
    tone: com.habitat.companion.ui.state.ThemeTone = com.habitat.companion.ui.state.ThemeTone.STANDARD,
    motionPreset: MotionPreset = MotionPreset.VIBRANT_JIGGLE,
    buttonJiggleTiltEnabled: Boolean = true,
    shapeProfile: ShapeProfile = ShapeProfile.EXPRESSIVE,
    surfaceStyle: SurfaceStyle = SurfaceStyle.TONAL,
    accentIntensity: AccentIntensity = AccentIntensity.BALANCED,
    hapticsLevel: HapticsLevel = HapticsLevel.PUNCHY,
    densityPreset: DensityPreset = DensityPreset.COMFORTABLE,
    cardOpacity: Float? = null,
    appearanceConfig: com.habitat.companion.ui.state.AppearanceConfig = com.habitat.companion.ui.state.AppearanceConfig(),
    customPalette: CustomHexPalette? = null,
    motionTuning: HabitatMotionTuning = HabitatMotionTuning(),
    typographyOverride: androidx.compose.material3.Typography? = null,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (polarity) {
        ThemePolarity.AUTO -> systemDark
        ThemePolarity.DARK -> true
        ThemePolarity.LIGHT -> false
    }
    val effectiveAmoled = isDark && amoledEnabled
    val resolvedOpacity = (cardOpacity ?: defaultCardOpacityFor(isDark, effectiveAmoled)).coerceIn(0.68f, 1f)
    val context = LocalContext.current
    val baseResolved = resolveThemePalette(
        preset = preset,
        isDark = isDark,
        amoledEnabled = effectiveAmoled,
        context = context,
        surfaceStyle = surfaceStyle,
        accentIntensity = accentIntensity,
        cardOpacity = resolvedOpacity,
    )

    // Tone-level 6-dimension surface, border & accent morph (shared with live preview)
    val isAbyssal = tone == com.habitat.companion.ui.state.ThemeTone.ABYSSAL_ARCHIVE
    val resolved = resolveToneAdjustedPalette(
        baseResolved = baseResolved,
        tone = tone,
        preset = preset,
        isDark = isDark,
        effectiveAmoled = effectiveAmoled,
        resolvedOpacity = resolvedOpacity,
    )

    val feel = HabitatFeel(
        motionPreset = motionPreset,
        buttonJiggleTiltEnabled = buttonJiggleTiltEnabled && !isAbyssal,
        shapeProfile = shapeProfile,
        surfaceStyle = surfaceStyle,
        accentIntensity = accentIntensity,
        hapticsLevel = hapticsLevel,
        densityPreset = densityPreset,
        cardOpacity = resolvedOpacity,
        isDark = isDark,
        isAmoled = effectiveAmoled,
    )
    val visualLang = HabitatVisualLanguage(
        tone = tone,
        cornerDp = if (isAbyssal) 2.dp else shapeProfile.cardCorner,
        chipCornerDp = if (isAbyssal) 2.dp else shapeProfile.chipCorner,
        usesMonolithTicks = isAbyssal,
        usesRazorNavRule = isAbyssal,
        usesSharpButtons = isAbyssal,
        letterSpacedHeaders = isAbyssal,
        glacialMotion = isAbyssal,
        crimsonGlowColor = if (isDark) Color(0xFFD84B4B) else Color(0xFF962424),
        engravedBorderColor = if (isDark) Color(0xFF342325) else Color(0xFFCBBFB9),
    )
    // Apply live BossThemeProfile / Randomizer CustomHexPalette override (WCAG >= 4.5:1 text guaranteed)
    val finalResolved = if (customPalette != null) {
        val cCanvas = Color(customPalette.canvasHex)
        val cSurface = Color(customPalette.surfaceHex)
        val cPrimary = Color(customPalette.primaryHex)
        val cSecondary = Color(customPalette.secondaryHex)
        val cText = AppThemeRandomizer.ensureReadableText(Color(customPalette.textHex), cSurface)
        val cElevated = lerp(cSurface, if (customPalette.isLight) Color.Black else Color.White, 0.06f)
        val cHighest = lerp(cSurface, if (customPalette.isLight) Color.Black else Color.White, 0.12f)
        val cOnPrimary = AppThemeRandomizer.ensureReadableText(
            if (customPalette.isLight) Color.White else Color(0xFF0E1014),
            cPrimary,
        )
        val cContainer = lerp(cSurface, cPrimary, 0.24f)
        val cOnContainer = AppThemeRandomizer.ensureReadableText(cText, cContainer)
        resolved.copy(
            colorScheme = resolved.colorScheme.copy(
                primary = cPrimary,
                onPrimary = cOnPrimary,
                primaryContainer = cContainer,
                onPrimaryContainer = cOnContainer,
                secondary = cSecondary,
                background = cCanvas,
                surface = cCanvas,
                onBackground = cText,
                onSurface = cText,
                surfaceContainer = cSurface,
                surfaceContainerHigh = cElevated,
                surfaceContainerHighest = cHighest,
                outlineVariant = lerp(cSurface, cPrimary, 0.22f),
            ),
            semantics = resolved.semantics.copy(
                canvas = cCanvas,
                cardSolid = cSurface,
                card = cSurface.copy(alpha = resolvedOpacity),
                cardElevated = cElevated,
                cardHighest = cHighest,
                sheetContainer = cElevated.copy(alpha = 0.97f),
                subtleBorder = lerp(cSurface, cText, 0.18f),
                mutedCaption = lerp(cText, cSurface, 0.34f),
                swatchPrimary = cPrimary,
                accentWash = cPrimary.copy(alpha = accentIntensity.washAlpha),
            ),
            isDark = !customPalette.isLight,
        )
    } else {
        resolved
    }

    val copyDeck = HabitatCopy.forTone(tone)
    val osAnimatorScale = androidx.compose.runtime.remember(context) {
        readOsAnimatorDurationScale(context)
    }
    val effectiveTuning = motionTuning.copy(osAnimatorScale = osAnimatorScale)
    val motionScheme = if (effectiveTuning.effectiveReduceMotion || effectiveTuning.calibration == MotionCalibration.CALM) {
        androidx.compose.material3.MotionScheme.standard()
    } else {
        androidx.compose.material3.MotionScheme.expressive()
    }

    CompositionLocalProvider(
        LocalHabitatColors provides finalResolved.semantics,
        LocalHabitatFeel provides feel.copy(isDark = finalResolved.isDark),
        LocalHabitatVisualLanguage provides visualLang,
        LocalThemeTone provides tone,
        LocalHabitatCopy provides copyDeck,
        LocalHabitatAppearance provides appearanceConfig,
        LocalHabitatDensity provides appearanceConfig.uiDensity,
        LocalHabitatMotionTuning provides effectiveTuning,
    ) {
        @OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
        MaterialTheme(
            colorScheme = if (effectiveAmoled) {
                finalResolved.colorScheme.copy(
                    background = Color.Black,
                    surface = Color.Black,
                )
            } else {
                finalResolved.colorScheme
            },
            motionScheme = motionScheme,
            typography = typographyOverride ?: HabitatTypography,
            shapes = HabitatShapes,
            content = content,
        )
    }
}

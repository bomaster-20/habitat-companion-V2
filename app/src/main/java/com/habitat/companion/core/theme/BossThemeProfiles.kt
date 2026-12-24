package com.habitat.companion.core.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.habitat.companion.ui.state.BossAudioProfile
import com.habitat.companion.ui.state.BossId
import com.habitat.companion.ui.state.CornerStyle
import com.habitat.companion.ui.state.DotArtMode
import com.habitat.companion.ui.state.DotShape
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.HomeSpotlightMode
import com.habitat.companion.ui.state.ThemeTone

/**
 * 30 curated, visually distinct, WCAG-checked BossThemeProfile skins.
 * Zero 30x black-and-red clones — each boss carries its own atmosphere, frame geometry,
 * stipple ramp, breathing tempo, and audio profile cue.
 */
@Immutable
data class BossThemeProfile(
    val bossId: BossId,
    val themeName: String,
    val themeTone: ThemeTone,
    val canvasHex: Long,
    val surfaceHex: Long,
    val primaryHex: Long,
    val secondaryHex: Long,
    val textHex: Long,
    val cornerStyle: CornerStyle,
    val borderWidthDp: Float,
    val dotShape: DotShape,
    val artRenderMode: DotArtMode,
    val focusArtworkId: FocusArtworkId,
    val homeSpotlightSuggestion: HomeSpotlightMode,
    val breathingTempoMs: Int,
    val audioProfileCue: BossAudioProfile,
    val isLight: Boolean = false,
) {
    val canvas: Color get() = Color(canvasHex)
    val surface: Color get() = Color(surfaceHex)
    val primary: Color get() = Color(primaryHex)
    val secondary: Color get() = Color(secondaryHex)
    val text: Color get() = Color(textHex)

    /** Derived 5-step perceptual luminance Heatmap ramp */
    fun heatmapRampHex(): List<Long> = listOf(
        surfaceHex,
        blendHex(surfaceHex, primaryHex, 0.28f),
        blendHex(surfaceHex, primaryHex, 0.50f),
        blendHex(surfaceHex, primaryHex, 0.74f),
        primaryHex,
    )

    fun toCustomHexPalette(): CustomHexPalette = CustomHexPalette(
        seedCode = "#B%02X".format(bossId.ordinal),
        canvasHex = canvasHex,
        surfaceHex = surfaceHex,
        primaryHex = primaryHex,
        secondaryHex = secondaryHex,
        textHex = textHex,
        isLight = isLight,
    )
}

private fun blendHex(a: Long, b: Long, t: Float): Long {
    val k = t.coerceIn(0f, 1f)
    val ar = ((a shr 16) and 0xFF).toInt()
    val ag = ((a shr 8) and 0xFF).toInt()
    val ab = (a and 0xFF).toInt()
    val br = ((b shr 16) and 0xFF).toInt()
    val bg = ((b shr 8) and 0xFF).toInt()
    val bb = (b and 0xFF).toInt()
    val r = (ar + (br - ar) * k).toInt().coerceIn(0, 255)
    val g = (ag + (bg - ag) * k).toInt().coerceIn(0, 255)
    val bl = (ab + (bb - ab) * k).toInt().coerceIn(0, 255)
    return 0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or bl.toLong()
}

object BossThemeProfiles {
    val all: List<BossThemeProfile> = listOf(
        // 1–5: Cosmic
        BossThemeProfile(
            BossId.EVENT_HORIZON, "Photon Horizon", ThemeTone.ABYSSAL_ARCHIVE,
            0xFF050506L, 0xFF11100FL, 0xFFF2B64EL, 0xFFE2DFD7L, 0xFFF4EFE6L,
            CornerStyle.SHARP_SQUARE, 1.0f, DotShape.PIXEL_SQUARE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.ECLIPSE_APERTURE, HomeSpotlightMode.BOSS_FIRST, 6500, BossAudioProfile.COSMIC_MONOLITH,
        ),
        BossThemeProfile(
            BossId.RINGED_LEVIATHAN, "Cassini Ochre", ThemeTone.STANDARD,
            0xFF0E0B08L, 0xFF1B1610L, 0xFFE8BD74L, 0xFFA6C4CCL, 0xFFF3ECE1L,
            CornerStyle.CHAMFERED, 1.5f, DotShape.CIRCLE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.SILENT_HOURGLASS, HomeSpotlightMode.BALANCED, 5400, BossAudioProfile.COSMIC_MONOLITH,
        ),
        BossThemeProfile(
            BossId.OBELISK_ECLIPSE, "Ivory Monolith", ThemeTone.ABYSSAL_ARCHIVE,
            0xFF060709L, 0xFF13151AL, 0xFFE6E3DAL, 0xFFB8A88AL, 0xFFF5F3EEL,
            CornerStyle.SHARP_SQUARE, 1.5f, DotShape.LED_BAR, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.PALE_SPIRE, HomeSpotlightMode.BOSS_FIRST, 6800, BossAudioProfile.COSMIC_MONOLITH,
        ),
        BossThemeProfile(
            BossId.SUNKEN_CATHEDRAL, "Verdigris Nave", ThemeTone.ABYSSAL_ARCHIVE,
            0xFF060B0CL, 0xFF101B1DL, 0xFF66C8B8L, 0xFFD4AA78L, 0xFFE6F2F0L,
            CornerStyle.CHAMFERED, 1.5f, DotShape.PIXEL_SQUARE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.DROWNED_TRENCH, HomeSpotlightMode.BALANCED, 6200, BossAudioProfile.COSMIC_MONOLITH,
        ),
        BossThemeProfile(
            BossId.VOID_EYE, "Crimson Iris", ThemeTone.ABYSSAL_ARCHIVE,
            0xFF070406L, 0xFF160E12L, 0xFFEB6B6BL, 0xFFE2DFD7L, 0xFFF5EAEAL,
            CornerStyle.SHARP_SQUARE, 2.0f, DotShape.DIAMOND, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.ECLIPSE_APERTURE, HomeSpotlightMode.BOSS_FIRST, 4800, BossAudioProfile.COSMIC_MONOLITH,
        ),

        // 6–10: Beasts
        BossThemeProfile(
            BossId.ABYSSAL_LEVIATHAN, "Hadal Trench", ThemeTone.ABYSSAL_ARCHIVE,
            0xFF04090EL, 0xFF0D1721L, 0xFF5DC4F2L, 0xFF7FD1AEL, 0xFFE5F1FAL,
            CornerStyle.PIXEL_STEPPED, 1.5f, DotShape.PIXEL_SQUARE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.DROWNED_TRENCH, HomeSpotlightMode.BOSS_FIRST, 6400, BossAudioProfile.ABYSSAL_LEVIATHAN,
        ),
        BossThemeProfile(
            BossId.GLASS_JELLYFISH, "Biolume Teal", ThemeTone.STANDARD,
            0xFF050E10L, 0xFF0E1E22L, 0xFF5BE6D8L, 0xFFA4CCF5L, 0xFFE4F8F7L,
            CornerStyle.SOFT_ROUNDED, 1.0f, DotShape.CIRCLE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.ABYSSAL_BEACON, HomeSpotlightMode.FOCUS_FIRST, 5200, BossAudioProfile.ABYSSAL_LEVIATHAN,
        ),
        BossThemeProfile(
            BossId.KRAKEN_MAW, "Kelp Abyss", ThemeTone.STANDARD,
            0xFF060C0AL, 0xFF101D18L, 0xFF52E0A8L, 0xFFEF9E6AL, 0xFFE4F4EDL,
            CornerStyle.PIXEL_STEPPED, 1.5f, DotShape.CIRCLE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.DROWNED_TRENCH, HomeSpotlightMode.BALANCED, 5000, BossAudioProfile.ABYSSAL_LEVIATHAN,
        ),
        BossThemeProfile(
            BossId.HOUND_OF_ASH, "Soot & Ember", ThemeTone.ABYSSAL_ARCHIVE,
            0xFF0A0706L, 0xFF18110EL, 0xFFF27D49L, 0xFFE8BE9DL, 0xFFF6ECE6L,
            CornerStyle.CHAMFERED, 2.0f, DotShape.DIAMOND, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.CINDER_HEARTH, HomeSpotlightMode.BOSS_FIRST, 4400, BossAudioProfile.BEAST_CHITIN,
        ),
        BossThemeProfile(
            BossId.BONE_STAG, "Moss & Ivory", ThemeTone.STANDARD,
            0xFF0B0E0BL, 0xFF161C15L, 0xFFA8D68DL, 0xFFE6E0D0L, 0xFFEDF2E9L,
            CornerStyle.SOFT_ROUNDED, 1.0f, DotShape.CIRCLE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.SILENT_HOURGLASS, HomeSpotlightMode.FOCUS_FIRST, 5600, BossAudioProfile.BEAST_CHITIN,
        ),

        // 11–15: Humanoids
        BossThemeProfile(
            BossId.FALLEN_SERAPH, "Ashen Halo", ThemeTone.ABYSSAL_ARCHIVE,
            0xFF080709L, 0xFF161318L, 0xFFF0D0A8L, 0xFFD96C6CL, 0xFFF5EFEAL,
            CornerStyle.SHARP_SQUARE, 1.5f, DotShape.DIAMOND, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.PALE_SPIRE, HomeSpotlightMode.BOSS_FIRST, 6000, BossAudioProfile.HORROR_WRAITH,
        ),
        BossThemeProfile(
            BossId.COLOSSUS_TITAN, "Basalt Rift", ThemeTone.STANDARD,
            0xFF0C0B0AL, 0xFF1B1815L, 0xFFEA9C66L, 0xFFA9B2B9L, 0xFFF0ECE7L,
            CornerStyle.CHAMFERED, 2.5f, DotShape.PIXEL_SQUARE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.CINDER_HEARTH, HomeSpotlightMode.BALANCED, 5800, BossAudioProfile.COLOSSUS_IRON,
        ),
        BossThemeProfile(
            BossId.ORC_WARLORD, "Iron & Rust", ThemeTone.STANDARD,
            0xFF0E0907L, 0xFF1E1511L, 0xFFE27D52L, 0xFFC5B9A5L, 0xFFF3EAE4L,
            CornerStyle.CHAMFERED, 2.5f, DotShape.LED_BAR, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.SUNKEN_IDOL, HomeSpotlightMode.BOSS_FIRST, 4600, BossAudioProfile.COLOSSUS_IRON,
        ),
        BossThemeProfile(
            BossId.GOBLIN_STALKER, "Sulfur Moss", ThemeTone.STANDARD,
            0xFF080B07L, 0xFF141B11L, 0xFFC8E055L, 0xFF7CD194L, 0xFFEEF3E2L,
            CornerStyle.PIXEL_STEPPED, 1.5f, DotShape.PIXEL_SQUARE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.DROWNED_TRENCH, HomeSpotlightMode.FOCUS_FIRST, 4200, BossAudioProfile.BEAST_CHITIN,
        ),
        BossThemeProfile(
            BossId.HOLLOW_KNIGHT, "Cathedral Steel", ThemeTone.STANDARD,
            0xFF090C11L, 0xFF141B24L, 0xFFA3C7E8L, 0xFFE2DFD7L, 0xFFEBF1F7L,
            CornerStyle.SHARP_SQUARE, 1.5f, DotShape.LED_BAR, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.PALE_SPIRE, HomeSpotlightMode.BALANCED, 5400, BossAudioProfile.COLOSSUS_IRON,
        ),

        // 16–20: Horrors
        BossThemeProfile(
            BossId.THREE_HEADED_HYDRA, "Mire Jade", ThemeTone.ABYSSAL_ARCHIVE,
            0xFF040A08L, 0xFF0E1B16L, 0xFF4BE3A4L, 0xFFE0B454L, 0xFFE2F5ECL,
            CornerStyle.PIXEL_STEPPED, 1.5f, DotShape.DIAMOND, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.ABYSSAL_BEACON, HomeSpotlightMode.BOSS_FIRST, 4900, BossAudioProfile.BEAST_CHITIN,
        ),
        BossThemeProfile(
            BossId.WIDOW_SPIDER, "Obsidian Silk", ThemeTone.ABYSSAL_ARCHIVE,
            0xFF080509L, 0xFF160E18L, 0xFFEA5E84L, 0xFFD9CEE2L, 0xFFF4EBF0L,
            CornerStyle.SHARP_SQUARE, 1.0f, DotShape.PIXEL_SQUARE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.ECLIPSE_APERTURE, HomeSpotlightMode.BOSS_FIRST, 5000, BossAudioProfile.BEAST_CHITIN,
        ),
        BossThemeProfile(
            BossId.PALE_MOTH, "Plum & Silver", ThemeTone.STANDARD,
            0xFF0D0912L, 0xFF1B1424L, 0xFFD0B8F5L, 0xFFE8DCEBL, 0xFFF3EEFAL,
            CornerStyle.SOFT_ROUNDED, 1.0f, DotShape.CIRCLE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.SILENT_HOURGLASS, HomeSpotlightMode.FOCUS_FIRST, 5800, BossAudioProfile.HORROR_WRAITH,
        ),
        BossThemeProfile(
            BossId.IRON_GOLEM, "Kiln Brass", ThemeTone.STANDARD,
            0xFF0D0A06L, 0xFF1D170EL, 0xFFFFCB6BL, 0xFF9EA6ADL, 0xFFF5EFE3L,
            CornerStyle.SHARP_SQUARE, 2.5f, DotShape.PIXEL_SQUARE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.CINDER_HEARTH, HomeSpotlightMode.BALANCED, 5500, BossAudioProfile.COLOSSUS_IRON,
        ),
        BossThemeProfile(
            BossId.CROWNED_IDOL, "Gilded Relic", ThemeTone.ABYSSAL_ARCHIVE,
            0xFF080604L, 0xFF17120CL, 0xFFEBC86EL, 0xFFD65E5EL, 0xFFF6F0E4L,
            CornerStyle.CHAMFERED, 2.0f, DotShape.DIAMOND, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.SUNKEN_IDOL, HomeSpotlightMode.BOSS_FIRST, 6600, BossAudioProfile.HORROR_WRAITH,
        ),

        // 21–30: Extra Enemy Batch 1
        BossThemeProfile(
            BossId.LANTERN_ANGLER, "Bathyal Chartreuse", ThemeTone.ABYSSAL_ARCHIVE,
            0xFF030A0AL, 0xFF0B1A1AL, 0xFFD2F055L, 0xFF4FD6C8L, 0xFFECF7E8L,
            CornerStyle.PIXEL_STEPPED, 1.5f, DotShape.CIRCLE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.ABYSSAL_BEACON, HomeSpotlightMode.BALANCED, 5400, BossAudioProfile.ABYSSAL_LEVIATHAN,
        ),
        BossThemeProfile(
            BossId.DIVING_BELL_HUSK, "Copper Bathysphere", ThemeTone.STANDARD,
            0xFF0A0B0DL, 0xFF161A1EL, 0xFFE29D62L, 0xFF69B5C2L, 0xFFECEEF0L,
            CornerStyle.CHAMFERED, 2.0f, DotShape.CIRCLE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.DROWNED_TRENCH, HomeSpotlightMode.BALANCED, 6000, BossAudioProfile.COLOSSUS_IRON,
        ),
        BossThemeProfile(
            BossId.SHROUDED_REAPER, "Grave Slate", ThemeTone.ABYSSAL_ARCHIVE,
            0xFF060708L, 0xFF121417L, 0xFFD6D9E0L, 0xFF9EA6B8L, 0xFFF0F2F5L,
            CornerStyle.SHARP_SQUARE, 1.0f, DotShape.PIXEL_SQUARE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.PALE_SPIRE, HomeSpotlightMode.BOSS_FIRST, 6700, BossAudioProfile.HORROR_WRAITH,
        ),
        BossThemeProfile(
            BossId.CENTIPEDE_OF_ASH, "Magma Chitin", ThemeTone.ABYSSAL_ARCHIVE,
            0xFF0B0605L, 0xFF1A0F0CL, 0xFFF28B50L, 0xFFD4C4A8L, 0xFFF7ECE6L,
            CornerStyle.PIXEL_STEPPED, 2.0f, DotShape.LED_BAR, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.CINDER_HEARTH, HomeSpotlightMode.BOSS_FIRST, 4500, BossAudioProfile.BEAST_CHITIN,
        ),
        BossThemeProfile(
            BossId.ASTRAL_ORRERY, "Navy & Brass", ThemeTone.STANDARD,
            0xFF070B14L, 0xFF111A2BL, 0xFFE8C66AL, 0xFF7CB4F0L, 0xFFEBF0F8L,
            CornerStyle.CHAMFERED, 1.5f, DotShape.CIRCLE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.ECLIPSE_APERTURE, HomeSpotlightMode.FOCUS_FIRST, 5600, BossAudioProfile.COSMIC_MONOLITH,
        ),
        BossThemeProfile(
            BossId.RIBCAGE_MAW, "Salt & Marrow", ThemeTone.ABYSSAL_ARCHIVE,
            0xFF09090AL, 0xFF171618L, 0xFFEBE4D4L, 0xFFB85C5CL, 0xFFF5F2EBL,
            CornerStyle.SHARP_SQUARE, 1.5f, DotShape.PIXEL_SQUARE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.SUNKEN_IDOL, HomeSpotlightMode.BOSS_FIRST, 6100, BossAudioProfile.BEAST_CHITIN,
        ),
        BossThemeProfile(
            BossId.TIDE_MANTIS, "Coral Reef", ThemeTone.STANDARD,
            0xFF050C0DL, 0xFF0E1D1FL, 0xFF5CE0C6L, 0xFFFF8C78L, 0xFFE8F5F3L,
            CornerStyle.CHAMFERED, 1.5f, DotShape.DIAMOND, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.DROWNED_TRENCH, HomeSpotlightMode.FOCUS_FIRST, 4600, BossAudioProfile.BEAST_CHITIN,
        ),
        BossThemeProfile(
            BossId.CHANDELIER_SIPHON, "Electric Indigo", ThemeTone.STANDARD,
            0xFF070814L, 0xFF121428L, 0xFF8CAEFFL, 0xFF7BE8E0L, 0xFFECEFFCL,
            CornerStyle.SOFT_ROUNDED, 1.0f, DotShape.CIRCLE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.ABYSSAL_BEACON, HomeSpotlightMode.BALANCED, 5300, BossAudioProfile.ABYSSAL_LEVIATHAN,
        ),
        BossThemeProfile(
            BossId.WEEPING_MASK, "Porcelain Cerulean", ThemeTone.STANDARD,
            0xFF090E14L, 0xFF141E29L, 0xFF80CCF5L, 0xFFF2ECE6L, 0xFFEFF4F9L,
            CornerStyle.SOFT_ROUNDED, 1.0f, DotShape.CIRCLE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.SILENT_HOURGLASS, HomeSpotlightMode.FOCUS_FIRST, 6000, BossAudioProfile.HORROR_WRAITH,
        ),
        BossThemeProfile(
            BossId.TWISTED_ROOTS, "Blighted Willow", ThemeTone.ABYSSAL_ARCHIVE,
            0xFF070A06L, 0xFF121810L, 0xFF9CD478L, 0xFFD99864L, 0xFFECF3E8L,
            CornerStyle.PIXEL_STEPPED, 1.5f, DotShape.PIXEL_SQUARE, DotArtMode.STIPPLE_POINT_CLOUD,
            FocusArtworkId.SUNKEN_IDOL, HomeSpotlightMode.BALANCED, 6300, BossAudioProfile.HORROR_WRAITH,
        ),
    )

    fun forBoss(bossId: BossId): BossThemeProfile =
        all.firstOrNull { it.bossId == bossId } ?: all.first()
}

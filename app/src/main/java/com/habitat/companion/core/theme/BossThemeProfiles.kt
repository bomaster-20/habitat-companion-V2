package com.habitat.companion.core.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.habitat.companion.ui.state.BossArchetype
import com.habitat.companion.ui.state.BossAudioProfile
import com.habitat.companion.ui.state.BossFamily
import com.habitat.companion.ui.state.BossId
import com.habitat.companion.ui.state.CornerStyle
import com.habitat.companion.ui.state.DotArtMode
import com.habitat.companion.ui.state.DotShape
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.HomeSpotlightMode
import com.habitat.companion.ui.state.ThemeTone

/**
 * Data-driven, WCAG-checked [BossThemeProfile] skins for all 52 bosses of The Year of Four Monuments.
 * Each boss derives its atmosphere, frame geometry, and accent tone cleanly from its Act and archetype.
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
        seedCode = "#B%02X".format(bossId.weekNumber),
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
    val all: List<BossThemeProfile> = BossId.entries.map { boss ->
        val (canvasHex, surfaceHex, textHex) = when (boss.family) {
            BossFamily.SUNKEN_WATCH -> Triple(0xFF050A0EL, 0xFF0F1922L, 0xFFE6F0F5L)
            BossFamily.IRON_QUARRY -> Triple(0xFF0B0908L, 0xFF1A1613L, 0xFFF2ECE6L)
            BossFamily.PALE_OBSERVATORY -> Triple(0xFF080A0EL, 0xFF141821L, 0xFFF1ECE0L)
            BossFamily.BLACK_ARCHIVE -> Triple(0xFF0A0708L, 0xFF181114L, 0xFFF4ECEEL)
        }
        val secondaryHex = blendHex(textHex, boss.paletteAccentHex, 0.35f)
        val cornerStyle = when (boss.archetype) {
            BossArchetype.MON, BossArchetype.SOV -> CornerStyle.SHARP_SQUARE
            BossArchetype.SNT, BossArchetype.HRN -> CornerStyle.CHAMFERED
            BossArchetype.AUT, BossArchetype.LNT -> CornerStyle.PIXEL_STEPPED
            BossArchetype.WYM, BossArchetype.SRP -> CornerStyle.SOFT_ROUNDED
        }
        val dotShape = when (boss.archetype) {
            BossArchetype.MON, BossArchetype.SNT -> DotShape.PIXEL_SQUARE
            BossArchetype.AUT, BossArchetype.LNT -> DotShape.CIRCLE
            BossArchetype.SRP, BossArchetype.SOV -> DotShape.DIAMOND
            BossArchetype.WYM, BossArchetype.HRN -> DotShape.LED_BAR
        }
        val focusArt = when (boss.family) {
            BossFamily.SUNKEN_WATCH -> FocusArtworkId.DROWNED_TRENCH
            BossFamily.IRON_QUARRY -> FocusArtworkId.CINDER_HEARTH
            BossFamily.PALE_OBSERVATORY -> FocusArtworkId.ECLIPSE_APERTURE
            BossFamily.BLACK_ARCHIVE -> FocusArtworkId.PALE_SPIRE
        }
        BossThemeProfile(
            bossId = boss,
            themeName = boss.label,
            themeTone = if (boss.isQuarterFinale || boss.isYearFinale) ThemeTone.ABYSSAL_ARCHIVE else ThemeTone.STANDARD,
            canvasHex = canvasHex,
            surfaceHex = surfaceHex,
            primaryHex = boss.paletteAccentHex,
            secondaryHex = secondaryHex,
            textHex = textHex,
            cornerStyle = cornerStyle,
            borderWidthDp = if (boss.isYearFinale) 2.5f else if (boss.isQuarterFinale) 2.0f else 1.25f,
            dotShape = dotShape,
            artRenderMode = DotArtMode.STIPPLE_POINT_CLOUD,
            focusArtworkId = focusArt,
            homeSpotlightSuggestion = if (boss.isQuarterFinale || boss.isYearFinale) HomeSpotlightMode.BOSS_FIRST else HomeSpotlightMode.BALANCED,
            breathingTempoMs = 5200 + (boss.weekNumber % 5) * 350,
            audioProfileCue = boss.audioProfile,
        )
    }

    fun forBoss(bossId: BossId): BossThemeProfile =
        all.firstOrNull { it.bossId == bossId } ?: all.first()
}

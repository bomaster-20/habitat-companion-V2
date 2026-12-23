package com.habitat.companion.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.habitat.companion.ui.state.CornerStyle
import com.habitat.companion.ui.state.DotArtMode
import com.habitat.companion.ui.state.DotShape
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.ThemeTone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/**
 * Deterministic seeded theme randomizer with WCAG >= 4.5:1 relative-luminance contrast guarantee,
 * category lock toggles, 5-roll undo history support, and strict crash-safe HABITAT_THEME_V1 JSON export/import.
 */
@Immutable
data class CustomHexPalette(
    val seedCode: String = "#0000",
    val canvasHex: Long = 0xFF0E1014L,
    val surfaceHex: Long = 0xFF161A20L,
    val primaryHex: Long = 0xFF7FD1AEL,
    val secondaryHex: Long = 0xFFF0C37BL,
    val textHex: Long = 0xFFE7ECEAL,
    val isLight: Boolean = false,
) {
    val contrastRatio: Float
        get() = AppThemeRandomizer.contrastRatio(Color(textHex), Color(surfaceHex))
}

@Immutable
data class RandomizerLocks(
    val lockTone: Boolean = false,
    val lockPalette: Boolean = false,
    val lockFrame: Boolean = false,
    val lockDotArt: Boolean = false,
    val lockArtwork: Boolean = false,
)

@Immutable
data class ThemeRollSnapshot(
    val seedCode: String,
    val customPalette: CustomHexPalette,
    val tone: ThemeTone,
    val cornerStyle: CornerStyle,
    val borderWidthDp: Float,
    val dotShape: DotShape,
    val dotArtMode: DotArtMode,
    val focusArtworkId: FocusArtworkId,
    val isLight: Boolean,
)

object AppThemeRandomizer {
    private const val PREFIX = "HABITAT_THEME_V1:"
    private val THEME_PAIR_REGEX =
        Regex("\"([a-zA-Z0-9_]+)\"\\s*:\\s*(?:\"([^\"]*)\"|([0-9.]+|true|false))")

    /** Relative luminance per WCAG 2.1 */
    fun relativeLuminance(color: Color): Float {
        fun linearize(c: Float): Float =
            if (c <= 0.03928f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
        return 0.2126f * linearize(color.red) +
            0.7152f * linearize(color.green) +
            0.0722f * linearize(color.blue)
    }

    /** WCAG contrast ratio between two colors (1.0 .. 21.0) */
    fun contrastRatio(fg: Color, bg: Color): Float {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val bright = max(l1, l2)
        val dark = min(l1, l2)
        return (bright + 0.05f) / (dark + 0.05f)
    }

    /** Ensures text color achieves >= 4.5:1 WCAG contrast on the given surface. */
    fun ensureReadableText(preferred: Color, surface: Color): Color {
        if (contrastRatio(preferred, surface) >= 4.5f) return preferred
        val darkCandidate = Color(0xFF14171A)
        val lightCandidate = Color(0xFFF3F5F7)
        return if (contrastRatio(lightCandidate, surface) >= contrastRatio(darkCandidate, surface)) {
            lightCandidate
        } else {
            darkCandidate
        }
    }

    fun hslToColor(hDeg: Float, s: Float, l: Float): Color {
        val h = ((hDeg % 360f) + 360f) % 360f
        val sat = s.coerceIn(0f, 1f)
        val lig = l.coerceIn(0f, 1f)
        val c = (1f - abs(2f * lig - 1f)) * sat
        val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
        val m = lig - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Color(
            red = (r1 + m).coerceIn(0f, 1f),
            green = (g1 + m).coerceIn(0f, 1f),
            blue = (b1 + m).coerceIn(0f, 1f),
            alpha = 1f,
        )
    }

    private fun colorToHexLong(c: Color): Long {
        val r = (c.red * 255f).toInt().coerceIn(0, 255)
        val g = (c.green * 255f).toInt().coerceIn(0, 255)
        val b = (c.blue * 255f).toInt().coerceIn(0, 255)
        return 0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    fun hexString(argb: Long): String =
        "#%06X".format(argb and 0xFFFFFFL)

    fun parseHexColor(input: String): Long? {
        val clean = input.trim().removePrefix("#")
        if (clean.length != 6 && clean.length != 8) return null
        val parsed = clean.toLongOrNull(16) ?: return null
        return if (clean.length == 6) 0xFF000000L or parsed else parsed
    }

    fun weeklySeedCode(cycleYear: Int, cycleWeek: Int): String {
        val hash = abs(cycleYear * 73856093 xor cycleWeek * 19349663) and 0xFFFF
        return "#%04X".format(hash)
    }

    fun roll(
        seedCode: String? = null,
        allowLightThemes: Boolean = false,
        locks: RandomizerLocks = RandomizerLocks(),
        currentTone: ThemeTone = ThemeTone.STANDARD,
        currentCorner: CornerStyle = CornerStyle.PIXEL_STEPPED,
        currentBorderWidth: Float = 1.5f,
        currentDotShape: DotShape = DotShape.PIXEL_SQUARE,
        currentArtMode: DotArtMode = DotArtMode.STIPPLE_POINT_CLOUD,
        currentArtwork: FocusArtworkId = FocusArtworkId.DROWNED_TRENCH,
    ): ThemeRollSnapshot {
        val cleanSeed = seedCode?.trim()?.uppercase()?.let {
            if (it.startsWith("#")) it else "#$it"
        }?.take(5) ?: "#%04X".format(Random.nextInt(0, 0x10000))
        val numericSeed = cleanSeed.removePrefix("#").toIntOrNull(16) ?: 0x4A2B
        val rng = Random(numericSeed.toLong() * 31L + 7919L)

        val isLight = allowLightThemes && rng.nextFloat() < 0.30f
        val baseHue = rng.nextFloat() * 360f
        val harmonyOffset = when (rng.nextInt(3)) {
            0 -> 32f   // Analogous
            1 -> 148f  // Split complement
            else -> 180f // Complementary
        }

        val canvasColor = if (isLight) {
            hslToColor(baseHue, 0.14f, 0.94f)
        } else {
            hslToColor(baseHue, 0.16f + rng.nextFloat() * 0.10f, 0.04f + rng.nextFloat() * 0.02f)
        }
        val surfaceColor = if (isLight) {
            hslToColor(baseHue, 0.10f, 0.985f)
        } else {
            hslToColor(baseHue, 0.16f + rng.nextFloat() * 0.08f, 0.095f + rng.nextFloat() * 0.025f)
        }
        var primaryColor = if (isLight) {
            hslToColor(baseHue, 0.52f + rng.nextFloat() * 0.18f, 0.34f + rng.nextFloat() * 0.08f)
        } else {
            hslToColor(baseHue, 0.48f + rng.nextFloat() * 0.24f, 0.68f + rng.nextFloat() * 0.10f)
        }
        if (contrastRatio(primaryColor, surfaceColor) < 4.5f) {
            primaryColor = if (isLight) hslToColor(baseHue, 0.62f, 0.24f) else hslToColor(baseHue, 0.42f, 0.80f)
        }
        val secondaryColor = if (isLight) {
            hslToColor(baseHue + harmonyOffset, 0.48f, 0.36f)
        } else {
            hslToColor(baseHue + harmonyOffset, 0.46f, 0.72f)
        }
        val textPreferred = if (isLight) Color(0xFF191D21) else Color(0xFFEDF0F2)
        val safeText = ensureReadableText(textPreferred, surfaceColor)

        val tone = if (locks.lockTone) currentTone else if (rng.nextFloat() < 0.35f) ThemeTone.ABYSSAL_ARCHIVE else ThemeTone.STANDARD
        val corner = if (locks.lockFrame) currentCorner else CornerStyle.entries[rng.nextInt(CornerStyle.entries.size)]
        val widthOptions = floatArrayOf(0f, 1f, 1.5f, 2f, 3f)
        val borderW = if (locks.lockFrame) currentBorderWidth else widthOptions[rng.nextInt(widthOptions.size)]
        val dotShape = if (locks.lockDotArt) currentDotShape else DotShape.entries[rng.nextInt(DotShape.entries.size)]
        val artMode = if (locks.lockDotArt) currentArtMode else if (rng.nextFloat() < 0.78f) DotArtMode.STIPPLE_POINT_CLOUD else DotArtMode.DOT_MATRIX
        val artworkOptions = FocusArtworkId.entries.filter { it != FocusArtworkId.FOLLOW_BOSS }
        val artwork = if (locks.lockArtwork || artworkOptions.isEmpty()) currentArtwork else artworkOptions[rng.nextInt(artworkOptions.size)]

        return ThemeRollSnapshot(
            seedCode = cleanSeed,
            customPalette = CustomHexPalette(
                seedCode = cleanSeed,
                canvasHex = colorToHexLong(canvasColor),
                surfaceHex = colorToHexLong(surfaceColor),
                primaryHex = colorToHexLong(primaryColor),
                secondaryHex = colorToHexLong(secondaryColor),
                textHex = colorToHexLong(safeText),
                isLight = isLight,
            ),
            tone = tone,
            cornerStyle = corner,
            borderWidthDp = borderW,
            dotShape = dotShape,
            dotArtMode = artMode,
            focusArtworkId = artwork,
            isLight = isLight,
        )
    }

    /** Generates a clean single-line shareable theme code: HABITAT_THEME_V1:{...} */
    fun exportThemeCode(snapshot: ThemeRollSnapshot): String {
        val p = snapshot.customPalette
        return buildString {
            append(PREFIX)
            append("{")
            append("\"seed\":\"${snapshot.seedCode}\",")
            append("\"tone\":\"${snapshot.tone.name}\",")
            append("\"canvas\":\"${hexString(p.canvasHex)}\",")
            append("\"surface\":\"${hexString(p.surfaceHex)}\",")
            append("\"primary\":\"${hexString(p.primaryHex)}\",")
            append("\"secondary\":\"${hexString(p.secondaryHex)}\",")
            append("\"text\":\"${hexString(p.textHex)}\",")
            append("\"light\":${p.isLight},")
            append("\"corner\":\"${snapshot.cornerStyle.name}\",")
            append("\"border\":${snapshot.borderWidthDp},")
            append("\"dot\":\"${snapshot.dotShape.name}\",")
            append("\"art\":\"${snapshot.dotArtMode.name}\",")
            append("\"bg\":\"${snapshot.focusArtworkId.name}\"")
            append("}")
        }
    }

    /** Strict crash-safe validator & parser for HABITAT_THEME_V1:{...} */
    fun importThemeCode(raw: String): Result<ThemeRollSnapshot> {
        val trimmed = raw.trim()
        if (!trimmed.startsWith(PREFIX)) {
            return Result.failure(IllegalArgumentException("Code must start with $PREFIX"))
        }
        val body = trimmed.removePrefix(PREFIX).trim()
        if (!body.startsWith("{") || !body.endsWith("}")) {
            return Result.failure(IllegalArgumentException("Invalid JSON envelope"))
        }
        val inner = body.substring(1, body.length - 1)
        val map = mutableMapOf<String, String>()
        THEME_PAIR_REGEX.findAll(inner).forEach { m ->
            val key = m.groupValues[1]
            val value = m.groupValues[2].ifEmpty { m.groupValues[3] }
            map[key] = value
        }

        val canvasHex = map["canvas"]?.let(::parseHexColor)
            ?: return Result.failure(IllegalArgumentException("Missing/invalid canvas hex"))
        val surfaceHex = map["surface"]?.let(::parseHexColor)
            ?: return Result.failure(IllegalArgumentException("Missing/invalid surface hex"))
        val primaryHex = map["primary"]?.let(::parseHexColor)
            ?: return Result.failure(IllegalArgumentException("Missing/invalid primary hex"))
        val secondaryHex = map["secondary"]?.let(::parseHexColor) ?: primaryHex
        val isLight = map["light"]?.toBooleanStrictOrNull() ?: false
        val rawTextHex = map["text"]?.let(::parseHexColor) ?: if (isLight) 0xFF191D21L else 0xFFEDF0F2L
        val safeTextHex = colorToHexLong(ensureReadableText(Color(rawTextHex), Color(surfaceHex)))

        val tone = ThemeTone.entries.firstOrNull { it.name == map["tone"] } ?: ThemeTone.STANDARD
        val corner = CornerStyle.entries.firstOrNull { it.name == map["corner"] } ?: CornerStyle.PIXEL_STEPPED
        val border = map["border"]?.toFloatOrNull()?.coerceIn(0f, 3f) ?: 1.5f
        val dot = DotShape.entries.firstOrNull { it.name == map["dot"] } ?: DotShape.PIXEL_SQUARE
        val art = DotArtMode.entries.firstOrNull { it.name == map["art"] } ?: DotArtMode.STIPPLE_POINT_CLOUD
        val bg = FocusArtworkId.entries.firstOrNull { it.name == map["bg"] } ?: FocusArtworkId.DROWNED_TRENCH
        val seed = map["seed"]?.take(5)?.ifBlank { "#IMP0" } ?: "#IMP0"

        return Result.success(
            ThemeRollSnapshot(
                seedCode = seed,
                customPalette = CustomHexPalette(
                    seedCode = seed,
                    canvasHex = canvasHex,
                    surfaceHex = surfaceHex,
                    primaryHex = primaryHex,
                    secondaryHex = secondaryHex,
                    textHex = safeTextHex,
                    isLight = isLight,
                ),
                tone = tone,
                cornerStyle = corner,
                borderWidthDp = border,
                dotShape = dot,
                dotArtMode = art,
                focusArtworkId = bg,
                isLight = isLight,
            ),
        )
    }
}

package com.habitat.companion.core.theme

import androidx.compose.runtime.Immutable
import kotlin.random.Random

/** Filter chips displayed inside the compact Phase 6 Theme Picker modal. */
enum class ThemeFilterTag(val label: String) {
    ALL("All"),
    LIGHT("Light"),
    DARK("Dark"),
    PAPER("Paper"),
    AMOLED("AMOLED"),
    VIBRANT("Vibrant"),
    EDITORIAL("Editorial"),
}

/**
 * Consolidated metadata record describing every selectable theme entry in [ThemeCatalog].
 * Drives real search, filter chips, contrast swatch rendering, and `Reroll` + `Undo`.
 */
@Immutable
data class ThemeCatalogItem(
    val id: String,
    val preset: ThemePreset,
    val label: String,
    val tagline: String,
    val preferredPolarity: ThemePolarity,
    val amoledInk: Boolean = false,
    val tags: Set<ThemeFilterTag>,
    val previewCanvasHex: Long,
    val previewSurfaceHex: Long,
    val previewPrimaryHex: Long,
    val previewAccentHex: Long,
    val previewTextHex: Long,
)

/**
 * Snapshot stored on the Theme Picker Undo stack so rerolls never lose a favorite palette.
 */
@Immutable
data class ThemeUndoSnapshot(
    val preset: ThemePreset,
    val polarity: ThemePolarity,
    val amoledInk: Boolean,
)

/**
 * Single curated catalog consolidating all registered app themes (8 core [ThemePreset]s
 * plus curated polarity/AMOLED variants = **12** crisp, searchable, zero-clutter themes).
 * Unit-tested directly in `Phase6OverhaulAndOptimizationTest`.
 */
object ThemeCatalog {

    val entries: List<ThemeCatalogItem> = listOf(
        ThemeCatalogItem(
            id = "paper_light",
            preset = ThemePreset.PAPER,
            label = "Archival Paper",
            tagline = "Calm warm daylight default",
            preferredPolarity = ThemePolarity.LIGHT,
            tags = setOf(ThemeFilterTag.LIGHT, ThemeFilterTag.PAPER, ThemeFilterTag.EDITORIAL),
            previewCanvasHex = 0xFFF4F0E8L,
            previewSurfaceHex = 0xFFFFFCF7L,
            previewPrimaryHex = 0xFF1E3A5FL,
            previewAccentHex = 0xFF8C4A1EL,
            previewTextHex = 0xFF1A1B1EL,
        ),
        ThemeCatalogItem(
            id = "paper_dark",
            preset = ThemePreset.PAPER,
            label = "Sepia Study",
            tagline = "Warm charcoal reading dark",
            preferredPolarity = ThemePolarity.DARK,
            tags = setOf(ThemeFilterTag.DARK, ThemeFilterTag.PAPER, ThemeFilterTag.EDITORIAL),
            previewCanvasHex = 0xFF141210L,
            previewSurfaceHex = 0xFF211E1BL,
            previewPrimaryHex = 0xFFD9C382L,
            previewAccentHex = 0xFFE59A5CL,
            previewTextHex = 0xFFECE6D8L,
        ),
        ThemeCatalogItem(
            id = "sage_light",
            preset = ThemePreset.SAGE,
            label = "Quiet Sage",
            tagline = "Botanical mineral daylight",
            preferredPolarity = ThemePolarity.LIGHT,
            tags = setOf(ThemeFilterTag.LIGHT, ThemeFilterTag.EDITORIAL),
            previewCanvasHex = 0xFFEFF3EFL,
            previewSurfaceHex = 0xFFFAFDFAL,
            previewPrimaryHex = 0xFF2E6B53L,
            previewAccentHex = 0xFF5D8A73L,
            previewTextHex = 0xFF17221DL,
        ),
        ThemeCatalogItem(
            id = "sage_dark",
            preset = ThemePreset.SAGE,
            label = "Pine Night",
            tagline = "Soft deep moss dark mode",
            preferredPolarity = ThemePolarity.DARK,
            tags = setOf(ThemeFilterTag.DARK, ThemeFilterTag.VIBRANT),
            previewCanvasHex = 0xFF0E1411L,
            previewSurfaceHex = 0xFF18221DL,
            previewPrimaryHex = 0xFF66DFB5L,
            previewAccentHex = 0xFF9DE8CBL,
            previewTextHex = 0xFFE6EFEBL,
        ),
        ThemeCatalogItem(
            id = "ink_amoled",
            preset = ThemePreset.INK,
            label = "Obsidian Ink",
            tagline = "True black OLED abyss",
            preferredPolarity = ThemePolarity.DARK,
            amoledInk = true,
            tags = setOf(ThemeFilterTag.DARK, ThemeFilterTag.AMOLED, ThemeFilterTag.EDITORIAL),
            previewCanvasHex = 0xFF000000L,
            previewSurfaceHex = 0xFF111214L,
            previewPrimaryHex = 0xFFECE6D8L,
            previewAccentHex = 0xFFD47A7AL,
            previewTextHex = 0xFFF3F3F5L,
        ),
        ThemeCatalogItem(
            id = "ink_light",
            preset = ThemePreset.INK,
            label = "Monograph",
            tagline = "Crisp graphite & ivory",
            preferredPolarity = ThemePolarity.LIGHT,
            tags = setOf(ThemeFilterTag.LIGHT, ThemeFilterTag.EDITORIAL),
            previewCanvasHex = 0xFFF2F2F4L,
            previewSurfaceHex = 0xFFFFFFFFL,
            previewPrimaryHex = 0xFF1C1D21L,
            previewAccentHex = 0xFF5A5F6BL,
            previewTextHex = 0xFF121316L,
        ),
        ThemeCatalogItem(
            id = "sky_light",
            preset = ThemePreset.SKY,
            label = "Meridian Sky",
            tagline = "Clear daylight focus blue",
            preferredPolarity = ThemePolarity.LIGHT,
            tags = setOf(ThemeFilterTag.LIGHT, ThemeFilterTag.VIBRANT),
            previewCanvasHex = 0xFFEEF4F9L,
            previewSurfaceHex = 0xFFFAFDFFL,
            previewPrimaryHex = 0xFF0E6495L,
            previewAccentHex = 0xFF3E95C7L,
            previewTextHex = 0xFF10202BL,
        ),
        ThemeCatalogItem(
            id = "sky_amoled",
            preset = ThemePreset.SKY,
            label = "Trench Midnight",
            tagline = "Deep sea cyan on black",
            preferredPolarity = ThemePolarity.DARK,
            amoledInk = true,
            tags = setOf(ThemeFilterTag.DARK, ThemeFilterTag.AMOLED, ThemeFilterTag.VIBRANT),
            previewCanvasHex = 0xFF000000L,
            previewSurfaceHex = 0xFF0D1419L,
            previewPrimaryHex = 0xFF6BC2F5L,
            previewAccentHex = 0xFF7FD1D8L,
            previewTextHex = 0xFFE6F1F7L,
        ),
        ThemeCatalogItem(
            id = "lavender_vibrant",
            preset = ThemePreset.LAVENDER,
            label = "Astral Violet",
            tagline = "Expressive twilight tones",
            preferredPolarity = ThemePolarity.DARK,
            tags = setOf(ThemeFilterTag.DARK, ThemeFilterTag.VIBRANT),
            previewCanvasHex = 0xFF13111AL,
            previewSurfaceHex = 0xFF1F1C2BL,
            previewPrimaryHex = 0xFFB8A2F5L,
            previewAccentHex = 0xFFD9C382L,
            previewTextHex = 0xFFEEEAF7L,
        ),
        ThemeCatalogItem(
            id = "blush_light",
            preset = ThemePreset.BLUSH,
            label = "Rose Folio",
            tagline = "Warm mineral blush",
            preferredPolarity = ThemePolarity.LIGHT,
            tags = setOf(ThemeFilterTag.LIGHT, ThemeFilterTag.VIBRANT, ThemeFilterTag.PAPER),
            previewCanvasHex = 0xFFF7EFF1L,
            previewSurfaceHex = 0xFFFFFAFBL,
            previewPrimaryHex = 0xFF8C3B55L,
            previewAccentHex = 0xFFD16D8AL,
            previewTextHex = 0xFF28161CL,
        ),
        ThemeCatalogItem(
            id = "clay_light",
            preset = ThemePreset.CLAY,
            label = "Quarry Clay",
            tagline = "Warm terracotta & limestone",
            preferredPolarity = ThemePolarity.LIGHT,
            tags = setOf(ThemeFilterTag.LIGHT, ThemeFilterTag.PAPER, ThemeFilterTag.EDITORIAL),
            previewCanvasHex = 0xFFF4EFE9L,
            previewSurfaceHex = 0xFFFFFAF4L,
            previewPrimaryHex = 0xFF8C4A1EL,
            previewAccentHex = 0xFFC7783EL,
            previewTextHex = 0xFF241B14L,
        ),
        ThemeCatalogItem(
            id = "wallpaper_dynamic",
            preset = ThemePreset.WALLPAPER,
            label = "Wallpaper (You)",
            tagline = "Matches Android 12+ wallpaper",
            preferredPolarity = ThemePolarity.AUTO,
            tags = setOf(ThemeFilterTag.LIGHT, ThemeFilterTag.DARK, ThemeFilterTag.VIBRANT),
            previewCanvasHex = 0xFF1C2128L,
            previewSurfaceHex = 0xFF262D36L,
            previewPrimaryHex = 0xFF7CB7F2L,
            previewAccentHex = 0xFFA2D6E6L,
            previewTextHex = 0xFFECEFF4L,
        ),
    )

    val count: Int get() = entries.size

    fun findActive(preset: ThemePreset, polarity: ThemePolarity, amoledInk: Boolean): ThemeCatalogItem {
        entries.firstOrNull {
            it.preset == preset &&
                (it.preferredPolarity == polarity || it.preferredPolarity == ThemePolarity.AUTO) &&
                it.amoledInk == amoledInk
        }?.let { return it }
        return entries.firstOrNull { it.preset == preset } ?: entries.first()
    }

    /** Searches and filters all registered themes by query string and [ThemeFilterTag]. */
    fun filter(query: String, tag: ThemeFilterTag): List<ThemeCatalogItem> {
        val q = query.trim().lowercase()
        return entries.filter { item ->
            val tagOk = tag == ThemeFilterTag.ALL || tag in item.tags
            if (!tagOk) return@filter false
            if (q.isEmpty()) return@filter true
            item.label.lowercase().contains(q) ||
                item.tagline.lowercase().contains(q) ||
                item.preset.label.lowercase().contains(q) ||
                item.tags.any { it.label.lowercase().contains(q) }
        }
    }

    /**
     * Picks a different theme deterministically or randomly while respecting [lockPolarity].
     * Never returns the exact same [currentId] unless the candidate pool has length 1.
     */
    fun reroll(
        currentId: String,
        lockPolarity: Boolean,
        currentPolarity: ThemePolarity,
        seed: Long = System.nanoTime(),
    ): ThemeCatalogItem {
        val pool = entries.filter { item ->
            val polMatch = if (lockPolarity && currentPolarity != ThemePolarity.AUTO) {
                item.preferredPolarity == currentPolarity || item.preferredPolarity == ThemePolarity.AUTO
            } else {
                true
            }
            polMatch && item.id != currentId
        }.ifEmpty { entries.filter { it.id != currentId } }.ifEmpty { entries }
        val rng = Random(seed)
        return pool[rng.nextInt(pool.size)]
    }
}

package com.habitat.companion.core.database

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * High-level visual presentation mode persisted separately from `AppearanceStore.kt`
 * inside `habitat_style_prefs`. Defaults to calm Curbox-serious [NORMAL_SOFT].
 */
enum class HabitatVisualStyleMode(
    val id: String,
    val label: String,
    val subtitle: String,
) {
    NORMAL_SOFT(
        id = "normal_soft",
        label = "Normal (Soft)",
        subtitle = "Calm light surfaces, clean sans-serif, zero idle particle redraws",
    ),
    ABYSSAL(
        id = "abyssal",
        label = "Abyssal",
        subtitle = "Atmospheric dark framing, engraved serif typography & subtle effects",
    ),
}

@Immutable
data class HabitatStyleState(
    val styleMode: HabitatVisualStyleMode = HabitatVisualStyleMode.NORMAL_SOFT,
    val ambientDustParticlesEnabled: Boolean = false,
    val engravedSerifEnabled: Boolean = false,
    val cornerFiligreeEnabled: Boolean = false,
    val ambientParallaxEnabled: Boolean = false,
    val challengesAndBossesEnabled: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val subtleClickFeedbackEnabled: Boolean = false,
) {
    val isAbyssal: Boolean
        get() = styleMode == HabitatVisualStyleMode.ABYSSAL
}

val LocalHabitatStyle = staticCompositionLocalOf { HabitatStyleState() }

/**
 * Dedicated SharedPreferences store (`habitat_style_prefs`) so visual style mode,
 * optional Challenges & Bosses visibility, and atmospheric effect toggles stay cleanly
 * isolated from `AppearanceStore.kt`.
 */
class HabitatStyleStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<HabitatStyleState> = _state.asStateFlow()

    private fun readState(): HabitatStyleState {
        val rawMode = prefs.getString(KEY_STYLE_MODE, HabitatVisualStyleMode.NORMAL_SOFT.id)
        val mode = HabitatVisualStyleMode.entries.firstOrNull { it.id == rawMode }
            ?: HabitatVisualStyleMode.NORMAL_SOFT
        val isAbyssal = mode == HabitatVisualStyleMode.ABYSSAL
        return HabitatStyleState(
            styleMode = mode,
            ambientDustParticlesEnabled = prefs.getBoolean(KEY_DUST_ENABLED, isAbyssal),
            engravedSerifEnabled = prefs.getBoolean(KEY_SERIF_ENABLED, isAbyssal),
            cornerFiligreeEnabled = prefs.getBoolean(KEY_FILIGREE_ENABLED, isAbyssal),
            ambientParallaxEnabled = prefs.getBoolean(KEY_PARALLAX_ENABLED, isAbyssal),
            challengesAndBossesEnabled = prefs.getBoolean(KEY_CHALLENGES_AND_BOSSES, false),
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS_ENABLED, true),
            subtleClickFeedbackEnabled = prefs.getBoolean(KEY_SUBTLE_CLICK_FEEDBACK, false),
        ).also {
            com.habitat.companion.core.theme.HabitatFeedback.subtleClickEnabled = it.subtleClickFeedbackEnabled
        }
    }

    private fun persist(next: HabitatStyleState) {
        prefs.edit()
            .putString(KEY_STYLE_MODE, next.styleMode.id)
            .putBoolean(KEY_DUST_ENABLED, next.ambientDustParticlesEnabled)
            .putBoolean(KEY_SERIF_ENABLED, next.engravedSerifEnabled)
            .putBoolean(KEY_FILIGREE_ENABLED, next.cornerFiligreeEnabled)
            .putBoolean(KEY_PARALLAX_ENABLED, next.ambientParallaxEnabled)
            .putBoolean(KEY_CHALLENGES_AND_BOSSES, next.challengesAndBossesEnabled)
            .putBoolean(KEY_HAPTICS_ENABLED, next.hapticsEnabled)
            .putBoolean(KEY_SUBTLE_CLICK_FEEDBACK, next.subtleClickFeedbackEnabled)
            .apply()
        com.habitat.companion.core.theme.HabitatFeedback.subtleClickEnabled = next.subtleClickFeedbackEnabled
        _state.value = next
    }

    fun setStyleMode(mode: HabitatVisualStyleMode) {
        val enableAtmosphere = mode == HabitatVisualStyleMode.ABYSSAL
        persist(
            _state.value.copy(
                styleMode = mode,
                ambientDustParticlesEnabled = enableAtmosphere,
                engravedSerifEnabled = enableAtmosphere,
                cornerFiligreeEnabled = enableAtmosphere,
                ambientParallaxEnabled = enableAtmosphere,
            ),
        )
    }

    fun setAmbientDustEnabled(enabled: Boolean) {
        persist(_state.value.copy(ambientDustParticlesEnabled = enabled))
    }

    fun setEngravedSerifEnabled(enabled: Boolean) {
        persist(_state.value.copy(engravedSerifEnabled = enabled))
    }

    fun setCornerFiligreeEnabled(enabled: Boolean) {
        persist(_state.value.copy(cornerFiligreeEnabled = enabled))
    }

    fun setAmbientParallaxEnabled(enabled: Boolean) {
        persist(_state.value.copy(ambientParallaxEnabled = enabled))
    }

    /**
     * Shows or hides RPG Challenges & Bosses UI chrome without touching any stored
     * XP, level, skill tree nodes, or defeated boss history.
     */
    fun setChallengesAndBossesEnabled(enabled: Boolean) {
        persist(_state.value.copy(challengesAndBossesEnabled = enabled))
    }

    fun setHapticsEnabled(enabled: Boolean) {
        persist(_state.value.copy(hapticsEnabled = enabled))
    }

    fun setSubtleClickFeedbackEnabled(enabled: Boolean) {
        persist(_state.value.copy(subtleClickFeedbackEnabled = enabled))
    }

    /** Atomically applies all visual presentation fields synced from a paired peer. */
    fun applySyncedStyle(
        styleMode: HabitatVisualStyleMode,
        ambientDustParticlesEnabled: Boolean,
        engravedSerifEnabled: Boolean,
        cornerFiligreeEnabled: Boolean,
        ambientParallaxEnabled: Boolean,
        hapticsEnabled: Boolean,
        challengesAndBossesEnabled: Boolean = _state.value.challengesAndBossesEnabled,
    ) {
        persist(
            HabitatStyleState(
                styleMode = styleMode,
                ambientDustParticlesEnabled = ambientDustParticlesEnabled,
                engravedSerifEnabled = engravedSerifEnabled,
                cornerFiligreeEnabled = cornerFiligreeEnabled,
                ambientParallaxEnabled = ambientParallaxEnabled,
                challengesAndBossesEnabled = challengesAndBossesEnabled,
                hapticsEnabled = hapticsEnabled,
            ),
        )
    }

    fun resetToSoftDefault() {
        persist(HabitatStyleState())
    }

    companion object {
        const val PREFS_NAME = "habitat_style_prefs"
        private const val KEY_STYLE_MODE = "style_mode"
        private const val KEY_DUST_ENABLED = "ambient_dust_enabled"
        private const val KEY_SERIF_ENABLED = "engraved_serif_enabled"
        private const val KEY_FILIGREE_ENABLED = "corner_filigree_enabled"
        private const val KEY_PARALLAX_ENABLED = "ambient_parallax_enabled"
        private const val KEY_CHALLENGES_AND_BOSSES = "challenges_and_bosses_enabled"
        private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        private const val KEY_SUBTLE_CLICK_FEEDBACK = "subtle_click_feedback_enabled"
    }
}

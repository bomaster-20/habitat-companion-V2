package com.habitat.companion.core.theme

import android.view.HapticFeedbackConstants
import android.view.SoundEffectConstants
import android.view.View
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/**
 * Global reactive gate for tactile feedback backed by `habitat_style_prefs`.
 * When disabled (or when Reduce Motion suppresses motion ticks), every haptic call
 * across Aspect unlocks, boss hits/defeats, pass activations, and proof captures is silenced.
 */
object HabitatHaptics {
    @Volatile
    var enabled: Boolean = true

    fun tick(
        haptics: HapticFeedback,
        strong: Boolean = false,
        reduceMotion: Boolean = false,
    ) {
        if (!enabled || reduceMotion) return
        haptics.performHapticFeedback(
            if (strong) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
        )
    }

    fun playTestTick(
        haptics: HapticFeedback,
        reduceMotion: Boolean = false,
    ) {
        if (reduceMotion) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
}

/**
 * Central tactile & optional system-click feedback engine (Phase 9).
 *
 * Strictly zero bundled chimes/bells/audio files: optional click feedback delegates solely to
 * Android's native `View.playSoundEffect(SoundEffectConstants.CLICK)`, honoring system Silent /
 * Vibrate mode automatically.
 */
object HabitatFeedback {
    @Volatile
    var subtleClickEnabled: Boolean = false

    private fun playSystemClickIfEnabled(view: View?) {
        if (subtleClickEnabled && view != null) {
            runCatching { view.playSoundEffect(SoundEffectConstants.CLICK) }
        }
    }

    /** Crisp 5m ruler detent tick. */
    fun rulerDetent(view: View?, haptics: HapticFeedback, major: Boolean = false, reduceMotion: Boolean = false) {
        if (!HabitatHaptics.enabled || reduceMotion) return
        if (view != null) {
            val constant = if (major) HapticFeedbackConstants.CLOCK_TICK else HapticFeedbackConstants.TEXT_HANDLE_MOVE
            runCatching { view.performHapticFeedback(constant) }
        } else {
            haptics.performHapticFeedback(if (major) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
        }
    }

    /** Light confirmation for primary buttons. */
    fun buttonTap(view: View?, haptics: HapticFeedback, reduceMotion: Boolean = false) {
        playSystemClickIfEnabled(view)
        if (!HabitatHaptics.enabled || reduceMotion) return
        if (view != null) {
            runCatching { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
        } else {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    /** Subtle mechanical flip for switches & chips. */
    fun switchFlip(view: View?, haptics: HapticFeedback, reduceMotion: Boolean = false) {
        playSystemClickIfEnabled(view)
        if (!HabitatHaptics.enabled || reduceMotion) return
        if (view != null) {
            runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
        } else {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    /** Confident confirmation pulse when starting Focus or spending Bum Time. */
    fun focusStartPulse(view: View?, haptics: HapticFeedback, reduceMotion: Boolean = false) {
        playSystemClickIfEnabled(view)
        if (!HabitatHaptics.enabled || reduceMotion) return
        if (view != null) {
            runCatching { view.performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
        } else {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    /** Light playful poke on boss/focus stipple engraving. */
    fun bossPoke(view: View?, haptics: HapticFeedback, reduceMotion: Boolean = false) {
        if (!HabitatHaptics.enabled || reduceMotion) return
        if (view != null) {
            runCatching { view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
        } else {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    /** Distinct heavier strike feedback for boss hit or defeat. */
    fun bossStrike(view: View?, haptics: HapticFeedback, defeat: Boolean = false, reduceMotion: Boolean = false) {
        playSystemClickIfEnabled(view)
        if (!HabitatHaptics.enabled || reduceMotion) return
        if (view != null) {
            val code = if (defeat) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.REJECT
            runCatching { view.performHapticFeedback(code) }
        } else {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    /** Milestone / Frog / Aspect unlock confirmation. */
    fun milestoneRise(view: View?, haptics: HapticFeedback, reduceMotion: Boolean = false) {
        playSystemClickIfEnabled(view)
        if (!HabitatHaptics.enabled || reduceMotion) return
        if (view != null) {
            runCatching { view.performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
        } else {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
}

val LocalHabitatHapticsEnabled = staticCompositionLocalOf { true }

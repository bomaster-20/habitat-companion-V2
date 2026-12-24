package com.habitat.companion.core.theme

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

val LocalHabitatHapticsEnabled = staticCompositionLocalOf { true }

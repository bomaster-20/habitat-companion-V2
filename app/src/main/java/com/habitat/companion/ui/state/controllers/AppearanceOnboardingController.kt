package com.habitat.companion.ui.state.controllers

import com.habitat.companion.curbox.HabitatDiag
import com.habitat.companion.data.AppearanceStore
import com.habitat.companion.data.PersistedAppearanceState
import com.habitat.companion.data.applyTo
import com.habitat.companion.data.toPersistedAppearance
import com.habitat.companion.ui.state.AppIconSwitcher
import com.habitat.companion.ui.state.BrandIconVariant
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.IconApplyResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Coordinates cold-start hydration across DataStore ([AppearanceStore]), style prefs,
 * and onboarding prefs with an explicit [isHydrated] gate and fail-safe timeout so the
 * splash screen never hangs and saved dark/custom themes never flash light PAPER on launch.
 */
class AppearanceOnboardingController(
    private val scope: CoroutineScope,
    private val appearanceStore: AppearanceStore? = null,
    private val appIconSwitcher: AppIconSwitcher? = null,
    private val onApplyPersisted: (PersistedAppearanceState) -> Unit = {},
    private val stateFlowProvider: () -> StateFlow<HabitatUiState>,
    private val failSafeTimeoutMs: Long = HYDRATION_FAILSAFE_MS,
) {
    private val _isHydrated = MutableStateFlow(appearanceStore == null)
    val isHydrated: StateFlow<Boolean> = _isHydrated.asStateFlow()

    @Volatile
    private var appearanceReady = appearanceStore == null
    @Volatile
    private var stylePrefsReady = false
    @Volatile
    private var onboardingPrefsReady = false
    @Volatile
    private var persistArmed = false

    fun startHydration() {
        // Hard fail-safe so launch can never hang indefinitely on splash screen.
        scope.launch {
            delay(failSafeTimeoutMs)
            if (!_isHydrated.value) {
                HabitatDiag.log("HYDRATE", "Fail-safe timeout (${failSafeTimeoutMs}ms) reached; releasing splash gate")
                appearanceReady = true
                stylePrefsReady = true
                onboardingPrefsReady = true
                _isHydrated.value = true
            }
        }

        val store = appearanceStore
        if (store == null) {
            appearanceReady = true
            markStyleAndOnboardingReadyIfUnset()
            return
        }

        scope.launch {
            try {
                val persisted = store.load()
                onApplyPersisted(persisted)
                appearanceReady = true
                persistArmed = true
                evaluateReady()
                var lastSaved = stateFlowProvider().value.toPersistedAppearance()
                stateFlowProvider()
                    .map { it.toPersistedAppearance() }
                    .distinctUntilChanged()
                    .collect { next ->
                        if (!persistArmed || next == lastSaved) return@collect
                        lastSaved = next
                        try {
                            store.save(next)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (t: Throwable) {
                            HabitatDiag.log("HYDRATE", "save failed: ${t.javaClass.simpleName}: ${t.message}")
                        }
                    }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                HabitatDiag.log("HYDRATE", "load failed: ${t.javaClass.simpleName}: ${t.message}")
                appearanceReady = true
                persistArmed = true
                evaluateReady()
            }
        }
    }

    fun markStylePrefsReady() {
        stylePrefsReady = true
        evaluateReady()
    }

    fun markOnboardingPrefsReady() {
        onboardingPrefsReady = true
        evaluateReady()
    }

    fun markExternalStoresReady() {
        stylePrefsReady = true
        onboardingPrefsReady = true
        evaluateReady()
    }

    private fun markStyleAndOnboardingReadyIfUnset() {
        if (!stylePrefsReady) stylePrefsReady = true
        if (!onboardingPrefsReady) onboardingPrefsReady = true
        evaluateReady()
    }

    private fun evaluateReady() {
        if (appearanceReady && stylePrefsReady && onboardingPrefsReady && !_isHydrated.value) {
            _isHydrated.value = true
            HabitatDiag.log("HYDRATE", "All appearance/style/onboarding stores hydrated")
        }
    }

    fun applyAppIcon(variant: BrandIconVariant, applyOnBackground: Boolean = false): IconApplyResult {
        val switcher = appIconSwitcher ?: return IconApplyResult(
            appliedVariant = variant,
            deferredToBackground = applyOnBackground,
            message = "Saved ${variant.label} preference (switcher not attached)",
            isPreviewOnly = false,
        )
        return switcher.applyIcon(variant, applyOnBackground)
    }

    companion object {
        const val HYDRATION_FAILSAFE_MS = 1_500L

        /** Pure helper for unit testing the readiness gate truth table. */
        fun computeHydrated(
            appearanceEmitted: Boolean,
            styleEmitted: Boolean,
            onboardingEmitted: Boolean,
            timedOut: Boolean = false,
        ): Boolean = timedOut || (appearanceEmitted && styleEmitted && onboardingEmitted)
    }
}

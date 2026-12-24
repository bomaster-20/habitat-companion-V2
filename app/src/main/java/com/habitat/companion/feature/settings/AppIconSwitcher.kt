package com.habitat.companion.feature.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.habitat.companion.ui.state.BrandIconVariant

/**
 * Clean abstraction for switching the Android launcher icon across all 9 Curbox-sibling variants.
 * - PreviewAppIconSwitcher (PREVIEW_ONLY): updates in-app preview state immediately.
 * - AndroidAppIconSwitcher (SLICE_1 production): toggles `<activity-alias>` components via
 *   PackageManager with DONT_KILL_APP, enabling the NEW alias FIRST before disabling old aliases,
 *   and supporting deferred ON_STOP swaps so the launcher never kills the app mid-session.
 */
data class IconApplyResult(
    val appliedVariant: BrandIconVariant,
    val deferredToBackground: Boolean,
    val message: String,
    val isPreviewOnly: Boolean,
)

interface AppIconSwitcher {
    fun currentVariant(): BrandIconVariant
    fun applyIcon(variant: BrandIconVariant, applyOnBackground: Boolean = false): IconApplyResult
}

/**
 * PREVIEW_ONLY switcher used inside Habitat Companion Preview.
 */
class PreviewAppIconSwitcher(
    private val initial: BrandIconVariant = BrandIconVariant.H_MATRIX_NODE,
    private val onVariantSelected: (BrandIconVariant) -> Unit = {},
) : AppIconSwitcher {
    private var active: BrandIconVariant = initial

    override fun currentVariant(): BrandIconVariant = active

    override fun applyIcon(variant: BrandIconVariant, applyOnBackground: Boolean): IconApplyResult {
        active = variant
        onVariantSelected(variant)
        val suffix = if (applyOnBackground) " (queued for ON_STOP)" else ""
        return IconApplyResult(
            appliedVariant = variant,
            deferredToBackground = applyOnBackground,
            message = "Applied in preview$suffix · On Android device, launcher refreshes via <activity-alias> (may take 1–3s on Nova / One UI / MagicOS)",
            isPreviewOnly = true,
        )
    }
}

/**
 * Real production Android `<activity-alias>` switcher for SLICE_1.
 * Requires the 9 `<activity-alias>` entries from `AndroidManifest_ICON_ALIASES.xml` in `AndroidManifest.xml`.
 */
class AndroidAppIconSwitcher(
    private val context: Context,
    private val basePackageName: String = context.packageName,
) : AppIconSwitcher {

    @Volatile
    private var pendingVariant: BrandIconVariant? = null

    override fun currentVariant(): BrandIconVariant {
        val pm = context.packageManager
        return BrandIconVariant.entries.firstOrNull { variant ->
            runCatching {
                val cn = ComponentName(basePackageName, "$basePackageName${variant.aliasClassName}")
                pm.getComponentEnabledSetting(cn) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }.getOrDefault(false)
        } ?: BrandIconVariant.H_MATRIX_NODE
    }

    override fun applyIcon(variant: BrandIconVariant, applyOnBackground: Boolean): IconApplyResult {
        if (applyOnBackground) {
            pendingVariant = variant
            return IconApplyResult(
                appliedVariant = variant,
                deferredToBackground = true,
                message = "Queued ${variant.label} icon · will switch cleanly when app moves to background",
                isPreviewOnly = false,
            )
        }
        return commitComponentSwap(variant)
    }

    /** Call from MainActivity.onStop() when `applyOnBackground = true` is enabled. */
    fun flushPendingOnStop(): IconApplyResult? {
        val queued = pendingVariant ?: return null
        pendingVariant = null
        return commitComponentSwap(queued)
    }

    private fun commitComponentSwap(target: BrandIconVariant): IconApplyResult {
        return try {
            val pm = context.packageManager
            val targetComponent = ComponentName(basePackageName, "$basePackageName${target.aliasClassName}")
            // Enable NEW alias FIRST only if not already explicitly enabled.
            val targetState = pm.getComponentEnabledSetting(targetComponent)
            if (targetState != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                pm.setComponentEnabledSetting(
                    targetComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
            // Disable other aliases only when not already explicitly disabled (respecting default manifest state).
            BrandIconVariant.entries.forEach { other ->
                if (other != target) {
                    val otherComponent = ComponentName(basePackageName, "$basePackageName${other.aliasClassName}")
                    val currentState = pm.getComponentEnabledSetting(otherComponent)
                    val isAlreadyDisabled = currentState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                        (currentState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && other != BrandIconVariant.H_MATRIX_NODE)
                    if (!isAlreadyDisabled) {
                        pm.setComponentEnabledSetting(
                            otherComponent,
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP,
                        )
                    }
                }
            }
            IconApplyResult(
                appliedVariant = target,
                deferredToBackground = false,
                message = "${target.label} applied · Launcher may take 1–3s to refresh",
                isPreviewOnly = false,
            )
        } catch (t: Throwable) {
            IconApplyResult(
                appliedVariant = currentVariant(),
                deferredToBackground = false,
                message = "Icon switch skipped (${t.message ?: "alias missing in manifest"})",
                isPreviewOnly = false,
            )
        }
    }
}

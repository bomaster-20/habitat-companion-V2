package com.habitat.companion.core.runtime

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.habitat.companion.core.diag.HabitatDiag

/**
 * Live OEM battery-optimization status & manufacturer-aware guidance for:
 * - Samsung Galaxy S21 FE (One UI: Unrestricted + Never sleeping apps)
 * - Honor Pad 10 PaperMatte (MagicOS: App launch -> Manage manually)
 */
object OemBatteryHelper {

    enum class OemKind(val label: String) {
        SAMSUNG_ONE_UI("Samsung One UI"),
        HONOR_MAGICOS("Honor MagicOS"),
        GENERIC_ANDROID("Android"),
    }

    data class BatteryStatus(
        val ignoringBatteryOptimizations: Boolean,
        val oem: OemKind,
        val instructions: String,
    )

    fun detectOem(): OemKind {
        val mfg = Build.MANUFACTURER.orEmpty().lowercase()
        val brand = Build.BRAND.orEmpty().lowercase()
        return when {
            mfg.contains("samsung") || brand.contains("samsung") -> OemKind.SAMSUNG_ONE_UI
            mfg.contains("honor") || brand.contains("honor") -> OemKind.HONOR_MAGICOS
            else -> OemKind.GENERIC_ANDROID
        }
    }

    fun inspectStatus(context: Context): BatteryStatus {
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoring = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        val oem = detectOem()
        val instructions = when (oem) {
            OemKind.SAMSUNG_ONE_UI ->
                "One UI: App info → Battery → Unrestricted, then Device care → Background usage limits → Never sleeping apps → Habitat."
            OemKind.HONOR_MAGICOS ->
                "MagicOS: Settings → Apps → App launch → Habitat → Manage manually (enable Auto-launch, Secondary launch, Run in background)."
            OemKind.GENERIC_ANDROID ->
                "Disable battery optimization for Habitat Companion so Focus alarms and cross-device sync stay reliable."
        }
        return BatteryStatus(ignoring, oem, instructions)
    }

    /** Safely opens Android's battery optimization settings screen for this app. */
    fun openBatteryOptimizationSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
        for (intent in candidates) {
            try {
                context.startActivity(intent)
                return true
            } catch (t: Throwable) {
                HabitatDiag.log("BATTERY", "Intent ${intent.action} failed: ${t.javaClass.simpleName}")
            }
        }
        return false
    }
}

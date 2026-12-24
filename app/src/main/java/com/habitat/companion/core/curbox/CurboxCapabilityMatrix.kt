package com.habitat.companion.core.curbox

/**
 * Single centralized source of truth for Curbox API version gates.
 * Evaluated once immediately after `apiVersion()` is read on bind.
 * No scattered magic numbers anywhere else in the codebase.
 *
 * Verified against curbox-app/curbox-android `kt-rewrite` (CurboxApiContract.kt, API_VERSION = 7):
 * - v3: REGISTER/REMOVE_UNLOCK_CONDITION + read-only UNLOCK_CONDITIONS list
 * - v4: `ends_at` arg, `focus_group_id` + `focus_ends_at` in FOCUS_ACTIVE/STATUS
 * - v5: USAGE_HISTORY list
 * - v6: ICurboxListener push callbacks + HOST_COMPANION
 * - v7: Pomodoro (`focus_phase`, `pomodoro_*`), SAVE_FOCUS_GROUP, DELETE_FOCUS_GROUP,
 *       FOCUS_GROUP_DETAILS list
 * NOT version-gated (flavor-gated instead): SET_UI_HIDER / UI_HIDER_SCRIPTS — the command
 * fails on Play Store builds; the `UI_HIDER_SCRIPTS` list returning `[]` is the capability probe.
 */
data class CurboxCapabilityMatrix(
    val apiVersion: Int,
    val supportsUnlockConditionsRead: Boolean = apiVersion >= MIN_API_UNLOCK_CONDITIONS,
    val supportsFocusEndsAt: Boolean = apiVersion >= MIN_API_ENDS_AT,
    val supportsUsageHistory: Boolean = apiVersion >= MIN_API_USAGE_HISTORY,
    val supportsListeners: Boolean = apiVersion >= MIN_API_LISTENERS,
    val supportsHostCompanion: Boolean = apiVersion >= MIN_API_LISTENERS, // v6, NOT v7
    val supportsPomodoro: Boolean = apiVersion >= MIN_API_POMODORO,
    val supportsFocusGroupSaveDelete: Boolean = apiVersion >= MIN_API_POMODORO,
    /** Flavor probe result (UI_HIDER_SCRIPTS list non-empty), refreshed after every STATUS pull. */
    val uiHiderToggleAvailable: Boolean = false
) {
    val supportsUiHiderToggle: Boolean get() = uiHiderToggleAvailable
    /** v4/v7-conflated legacy flag kept for callers that only need "exact end time" support. */
    val supportsEndsAtAndPomodoro: Boolean
        get() = supportsFocusEndsAt && supportsPomodoro

    /**
     * Push listener registration needs listener support (v6); `focus_phase` parsing needs
     * Pomodoro support (v7) — previously conflated, now split honestly.
     */
    val supportsListenersAndPhase: Boolean
        get() = supportsListeners && supportsPomodoro

    val rows: List<CapabilityRow>
        get() = listOf(
            CapabilityRow("v$MIN_API_UNLOCK_CONDITIONS", "UNLOCK_CONDITIONS (read-only)", supportsUnlockConditionsRead),
            CapabilityRow("v$MIN_API_ENDS_AT", "focus_ends_at & focus_group_id", supportsFocusEndsAt),
            CapabilityRow("v$MIN_API_USAGE_HISTORY", "USAGE_HISTORY (daily totals)", supportsUsageHistory),
            CapabilityRow("v$MIN_API_LISTENERS", "addListener push & HOST_COMPANION", supportsListeners),
            CapabilityRow("v$MIN_API_POMODORO", "focus_phase, pomodoro_*, SAVE/DELETE_FOCUS_GROUP", supportsPomodoro),
            CapabilityRow("flavor", "UI_HIDER toggle (SET_UI_HIDER)", supportsUiHiderToggle)
        )

    data class CapabilityRow(
        val minVersionLabel: String,
        val label: String,
        val supported: Boolean
    )

    companion object {
        const val MIN_API_UNLOCK_CONDITIONS = 3
        const val MIN_API_ENDS_AT = 4
        const val MIN_API_USAGE_HISTORY = 5
        const val MIN_API_LISTENERS = 6
        const val MIN_API_POMODORO = 7

        val UNKNOWN = CurboxCapabilityMatrix(apiVersion = 0)

        fun forVersion(version: Int): CurboxCapabilityMatrix = CurboxCapabilityMatrix(apiVersion = version)
    }
}

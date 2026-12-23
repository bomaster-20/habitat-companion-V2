package com.habitat.companion.core.curbox

/**
 * Exact public contract constants copied verbatim from `CURBOX_API.md` (API v7).
 * Zero invented commands, query keys, list kinds, or Intent extras.
 */
object CurboxContract {
    const val CURRENT_API_VERSION = 7
    const val MIN_UNLOCK_CONDITION_API_VERSION = 3
    const val MIN_FOCUS_ENDS_AT_API_VERSION = 4
    const val MIN_USAGE_HISTORY_API_VERSION = 5
    const val MIN_LISTENER_API_VERSION = 6
    const val MIN_POMODORO_API_VERSION = 7

    // Public Intent Actions
    const val ACTION_BIND = "neth.iecal.curbox.api.BIND"
    const val ACTION_REQUEST_PERMISSION = "neth.iecal.curbox.api.REQUEST_PERMISSION"
    const val ACTION_CHECK_UNLOCK_CONDITION = "neth.iecal.curbox.api.CHECK_UNLOCK_CONDITION"

    // Known Curbox package names (discovery always uses ACTION_BIND)
    const val PKG_CURBOX_RELEASE = "neth.iecal.curbox"
    const val PKG_CURBOX_DEBUG = "neth.iecal.curbox.debug"

    // Exact execute() commands
    const val CMD_START_FOCUS = "START_FOCUS"
    const val CMD_STOP_FOCUS = "STOP_FOCUS"
    const val CMD_SET_APP_BLOCKER_GROUP = "SET_APP_BLOCKER_GROUP"
    const val CMD_SET_KEYWORD_BLOCKER = "SET_KEYWORD_BLOCKER"
    const val CMD_SET_KEYWORD_GROUP = "SET_KEYWORD_GROUP"
    const val CMD_SET_REEL_BLOCKER = "SET_REEL_BLOCKER"
    const val CMD_SET_UI_HIDER = "SET_UI_HIDER"
    const val CMD_SET_GRAYSCALE_GROUP = "SET_GRAYSCALE_GROUP"
    const val CMD_SET_REEL_COUNTER = "SET_REEL_COUNTER"
    const val CMD_SET_DND = "SET_DND"
    const val CMD_REGISTER_UNLOCK_CONDITION = "REGISTER_UNLOCK_CONDITION"
    const val CMD_REMOVE_UNLOCK_CONDITION = "REMOVE_UNLOCK_CONDITION"

    // Read-only group mapping: Habitat NEVER mutates Curbox focus groups.
    val READ_ONLY_DENYLIST = setOf(
        "SAVE_FOCUS_GROUP",
        "DELETE_FOCUS_GROUP",
    )

    // Exact execute() Bundle keys
    const val ARG_TARGET = "target"
    const val ARG_ENABLE = "enable"
    const val ARG_MINUTES = "minutes"
    const val ARG_ENDS_AT = "ends_at"
    const val ARG_ID = "id"
    const val ARG_LABEL = "label"
    const val ARG_ACTIVITY = "activity"

    // Exact execute() result strings
    const val RESULT_OK = "OK"
    const val RESULT_DENIED = "DENIED"
    const val RESULT_UNKNOWN_COMMAND = "UNKNOWN_COMMAND"
    const val RESULT_FAILED = "FAILED"

    // Exact query() state names (all JSON values are strings)
    const val QUERY_FOCUS_ACTIVE = "FOCUS_ACTIVE"
    const val QUERY_SCREENTIME_TODAY = "SCREENTIME_TODAY"
    const val QUERY_REELS_TODAY = "REELS_TODAY"

    // Exact list() kind names (typed JSON array, except STATUS which is a JSON object)
    const val LIST_STATUS = "STATUS"
    const val LIST_FOCUS_GROUPS = "FOCUS_GROUPS"
    const val LIST_FOCUS_GROUP_DETAILS = "FOCUS_GROUP_DETAILS"
    const val LIST_APP_BLOCKER_GROUPS = "APP_BLOCKER_GROUPS"
    const val LIST_KEYWORD_GROUPS = "KEYWORD_GROUPS"
    const val LIST_GRAYSCALE_GROUPS = "GRAYSCALE_GROUPS"
    const val LIST_AUTO_DND_GROUPS = "AUTO_DND_GROUPS"
    const val LIST_UI_HIDER_SCRIPTS = "UI_HIDER_SCRIPTS"
    const val LIST_UNLOCK_CONDITIONS = "UNLOCK_CONDITIONS"
    const val LIST_USAGE_HISTORY = "USAGE_HISTORY"

    // Exact ICurboxListener.onChanged(what) values
    const val EVENT_FOCUS = "FOCUS"
    const val EVENT_FOCUS_GROUPS = "FOCUS_GROUPS"

    // Exact CHECK_UNLOCK_CONDITION extras & validation
    const val EXTRA_CONDITION_ID = "condition_id"
    const val EXTRA_REQUEST_ID = "request_id"
    val CONDITION_ID_REGEX = Regex("[A-Za-z0-9_.]{1,100}")
    const val MAX_REQUEST_ID_LENGTH = 100

    // Habitat Unlock Requirement Plugin registration identity
    const val HABITAT_CONDITION_ID = "habitat_camera_proof"
    const val HABITAT_CONDITION_LABEL = "Habitat Camera Proof"
    const val HABITAT_CONDITION_ACTIVITY = "com.habitat.companion.core.curbox.CurboxUnlockConditionActivity"

    /** Gentle informational notice for Play Store vs F-Droid/GitHub flavor differences (never an error). */
    fun flavorNotice(versionName: String?): String? {
        val v = versionName?.lowercase().orEmpty()
        return when {
            v.contains("playstore") || v.contains("play") ->
                "Play Store build ($versionName): UI Hider & Grayscale secure-settings toggles are unavailable in this flavor. Focus, app blockers, keywords, reels, and unlock requirements work normally."
            v.contains("fdroid") ->
                "F-Droid build ($versionName): UI Hider & local API available; Curbox cloud sync is disabled in this flavor."
            else -> null
        }
    }
}

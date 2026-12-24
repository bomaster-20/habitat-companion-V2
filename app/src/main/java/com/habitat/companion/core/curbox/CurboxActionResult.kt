package com.habitat.companion.core.curbox

/**
 * Typed result hierarchy for every Curbox mutation command.
 * Eliminates silent boolean swallowing and powers atomic Two-Phase Pass rollback.
 */
sealed interface CurboxActionResult {
    data class Verified(val command: String, val detail: String) : CurboxActionResult
    data class Rejected(val command: String, val code: String, val reason: String) : CurboxActionResult
    data class StateUnchanged(val command: String, val expected: String, val actual: String) : CurboxActionResult
    data object Unbound : CurboxActionResult
    data class Unsupported(val command: String, val minApi: Int) : CurboxActionResult

    val isSuccess: Boolean
        get() = this is Verified

    fun toUserMessage(): String = when (this) {
        is Verified -> detail
        is Rejected -> "Curbox rejected $command ($code): $reason"
        is StateUnchanged -> "Curbox returned OK for $command, but state stayed $actual (expected $expected)"
        is Unbound -> "Curbox is not connected. Open Curbox tab to connect and try again."
        is Unsupported -> "$command requires Curbox API v$minApi+"
    }
}

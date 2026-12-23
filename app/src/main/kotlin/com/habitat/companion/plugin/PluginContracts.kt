package com.habitat.companion.plugin

import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/**
 * Plugin descriptor — persisted locally via kotlinx.serialization.
 * Uses typed PluginStatus and iconKey so the Plugins UI can render distinct
 * Slice 2/3 badges and vector icons cleanly.
 */
@Serializable
data class PluginDescriptor(
    val id: String,
    val name: String,
    val summary: String,
    val version: String = "1.0.0",
    val isEnabled: Boolean = true,
    val configSchema: String = "{}",
    val status: PluginStatus = PluginStatus.ACTIVE,
    val iconKey: String = "extension",
    val author: String = "Habitat",
    val minAppVersion: String = "1.0.0"
) {
    @Serializable
    enum class PluginStatus(val badgeLabel: String?) {
        ACTIVE(null),
        DISABLED("Off"),
        PLANNED_SLICE_2("Slice 2"),
        PLANNED_SLICE_3("Slice 3"),
        ERROR("Error")
    }

    val isPlanned: Boolean
        get() = status == PluginStatus.PLANNED_SLICE_2 || status == PluginStatus.PLANNED_SLICE_3
}

interface EarnProvider {
    val descriptor: PluginDescriptor
    suspend fun onEarnOpportunity(context: EarnContext): EarnOutcome
    val earnDescription: String
}

@Serializable
data class EarnContext(
    val actionType: EarnActionType,
    val baseMinutes: Int,
    val presetId: Long,
    val presetTitle: String,
    val isDailyBoss: Boolean,
    val isGoldenBounty: Boolean,
    val currentStreakDays: Int,
    val currentHp: Int,
    val currentGold: Int,
    val activeCoinBoost: CoinBoostInfo?,
    val timestampMs: Long = System.currentTimeMillis()
) {
    @Serializable
    enum class EarnActionType {
        FOCUS_SESSION_COMPLETED,
        EAT_THE_FROG_COMPLETED,
        PHOTO_PROOF_VERIFIED,
        MCQ_SPRINT_COMPLETED,
        LECTURE_LOG_COMPLETED,
        ANKI_BOUNTY_CLAIMED,
        CALENDAR_AUTO_FOCUS_COMPLETED
    }
}

@Serializable
data class CoinBoostInfo(
    val multiplier: Double,
    val remainingMinutes: Int
)

@Serializable
data class EarnOutcome(
    val goldDelta: Int = 0,
    val xpDelta: Int = 0,
    val hpDelta: Int = 0,
    val debtMinutesDelta: Int = 0,
    val metaJson: String = "{}"
)

interface UnlockGate {
    val descriptor: PluginDescriptor
    suspend fun checkUnlock(context: UnlockContext): UnlockResult
    val gateDescription: String
}

@Serializable
data class UnlockContext(
    val actionType: UnlockActionType,
    val itemId: String,
    val costGold: Int,
    val currentGold: Int,
    val confirmDelaySeconds: Int,
    val userProvidedReason: String? = null
) {
    @Serializable
    enum class UnlockActionType {
        PURCHASE_PASS,
        ACTIVATE_PASS,
        SPEND_GOLD,
        TOGGLE_REST_DAY,
        EAT_THE_FROG_SWAP,
        EAT_THE_FROG_COMPLETE,
        DEVELOPER_SANDBOX_ACTION
    }
}

@Serializable
data class UnlockResult(
    val allowed: Boolean,
    val reason: String? = null,
    val requiredDelayMs: Long = 0,
    val showReasonInput: Boolean = false
) {
    companion object {
        fun allow() = UnlockResult(true)
        fun deny(reason: String, requiredDelayMs: Long = 0, showReasonInput: Boolean = false) =
            UnlockResult(false, reason, requiredDelayMs, showReasonInput)
    }
}

interface RuleTrigger {
    val descriptor: PluginDescriptor
    suspend fun evaluateRules(context: RuleContext): List<RuleAction>
    val triggerDescription: String
}

@Serializable
data class RuleContext(
    val nowMs: Long = System.currentTimeMillis(),
    val dayResetHour: Int,
    val monitoredCalendarIds: Set<String>,
    val lectureKeywords: String,
    val deviceProfile: String
)

@Serializable
sealed class RuleAction {
    @Serializable
    data class StartFocus(val groupId: String, val minutes: Int, val reason: String) : RuleAction()

    @Serializable
    data class EnableBlockerGroup(val groupId: String, val reason: String) : RuleAction()

    @Serializable
    data class DisableBlockerGroup(val groupId: String, val reason: String) : RuleAction()

    @Serializable
    data class ScheduleNotification(val title: String, val body: String, val atMs: Long) : RuleAction()
}

interface PluginRegistry {
    suspend fun register(descriptor: PluginDescriptor)
    suspend fun unregister(pluginId: String)
    suspend fun setEnabled(pluginId: String, enabled: Boolean)
    suspend fun getConfig(pluginId: String): String
    suspend fun setConfig(pluginId: String, configJson: String)
    val pluginsFlow: StateFlow<List<PluginDescriptor>>
}

package com.habitat.companion.feature.tasks

import androidx.compose.runtime.Immutable

enum class TaskItemSource(val label: String) {
    LOCAL("Local"),
    GOOGLE_TASK("Google Task"),
    CALENDAR_EVENT("Event"),
}

enum class TaskFocusPreset(val label: String, val defaultMinutes: Int) {
    WARM_UP("Warm-Up", 15),
    MCQ_SPRINT("MCQ Sprint", 25),
    DEEP_BLOCK("Deep Block", 50),
    CUSTOM("Custom", 30),
}

enum class UnifiedTaskStatus(val label: String) {
    OPEN("Open"),
    COMPLETED("Done"),
    SKIPPED("Skipped"),
}

enum class ProofVerificationState(val label: String) {
    NONE("None"),
    LOCAL_HASH_ONLY("Local Hash"),
    PENDING_AI("Pending AI"),
    AI_VERIFIED("AI Verified"),
    REJECTED("Rejected"),
}

/** Derived proof gate badge for Quests & Focus items (no schema migration required). */
enum class TaskProofGate(val label: String) {
    NONE("None"),
    CAMERA_AI("Photo"),
    ANKI_CHECK("Anki"),
    FOCUS_TIMER("Focus"),
}

enum class AgendaFilterMode(val label: String) {
    ALL("All"),
    SELECTED("Selected"),
    TASKS("Tasks"),
    EVENTS("Events"),
    NEEDS_PROOF("Needs Proof"),
}

enum class AgendaViewMode(val label: String) {
    TIMELINE("Timeline"),
    LIST("List"),
}

/** Primary 4-tab mental model for the rebuilt Unified Agenda screen. */
enum class AgendaTab(val label: String) {
    TODAY("Today"),
    UPCOMING("Upcoming"),
    ANYTIME("Anytime"),
    DONE("Done"),
}

enum class GoogleTasksConnectionStatus(val label: String) {
    CONNECTED("Connected"),
    NOT_CONNECTED("Not Connected"),
    OAUTH_SETUP_NEEDED("OAuth Setup Needed"),
    OFFLINE("Offline"),
    TOKEN_EXPIRED("Token Expired"),
}

@Immutable
data class GoogleTaskListInfo(
    val id: String,
    val title: String,
    val selected: Boolean = true,
)

@Immutable
data class UnifiedTaskItem(
    val id: String,
    val source: TaskItemSource,
    val externalId: String = "",
    val listId: String = "",
    val listTitle: String = "",
    val title: String,
    val notes: String = "",
    val dueLabel: String = "",
    val dueMs: Long? = null,
    val durationMinutes: Int = 25,
    val focusPreset: TaskFocusPreset = TaskFocusPreset.MCQ_SPRINT,
    val includedInHabitat: Boolean = true,
    val status: UnifiedTaskStatus = UnifiedTaskStatus.OPEN,
    val proofPath: String? = null,
    val proofSha256: String? = null,
    val proofVerifiedAtMs: Long? = null,
    val rewardClaimed: Boolean = false,
    val proofRequired: Boolean = false,
    val proofVerificationState: ProofVerificationState = ProofVerificationState.NONE,
    val proofChallengePrompt: String = "",
    val proofAiReason: String = "",
    val proofAiConfidence: Float = 0f,
    val assignedRole: String = "",
    val challengeToken: String = "",
    val proofVerdictJson: String = "",
    val updatedAtMs: Long = 0L,
    val lamportClock: Long = 0L,
    val originDeviceId: String = "",
    val deletedAtMs: Long = 0L,
    // Calendar write link & offline-first Google Tasks metadata (non-destructive v4 columns)
    val linkedCalendarEventId: Long? = null,
    val linkedCalendarKey: String = "",
    val localTimeOfDay: String = "",
    val showOnCalendar: Boolean = false,
    val syncPending: Boolean = false,
    val pendingOp: String = "",
) {
    val isVerified: Boolean
        get() = proofVerificationState == ProofVerificationState.AI_VERIFIED ||
            (!proofRequired && !proofSha256.isNullOrBlank())

    val isAiVerified: Boolean
        get() = proofVerificationState == ProofVerificationState.AI_VERIFIED

    val canCompleteForReward: Boolean
        get() = !proofRequired || isAiVerified

    val proofGate: TaskProofGate
        get() = when {
            title.contains("anki", ignoreCase = true) || notes.contains("anki", ignoreCase = true) -> TaskProofGate.ANKI_CHECK
            proofRequired -> TaskProofGate.CAMERA_AI
            durationMinutes >= 15 && source != TaskItemSource.CALENDAR_EVENT -> TaskProofGate.FOCUS_TIMER
            else -> TaskProofGate.NONE
        }

    /** Daily earn cap category derived from explicit `[CAT:...]` tag or task title/notes keywords. */
    val earnCategory: com.habitat.companion.feature.lockdown.EarnCategory
        get() {
            val tagMatch = CATEGORY_TAG_REGEX.find(notes)?.groupValues?.getOrNull(1)?.uppercase()
            return when (tagMatch) {
                "LAB" -> com.habitat.companion.feature.lockdown.EarnCategory.LAB
                "LECTURE" -> com.habitat.companion.feature.lockdown.EarnCategory.LECTURE
                "ANKI" -> com.habitat.companion.feature.lockdown.EarnCategory.ANKI
                "EXAM", "STUDY", "TASK" -> com.habitat.companion.feature.lockdown.EarnCategory.TASK
                else -> when {
                    title.contains("anki", ignoreCase = true) || notes.contains("anki", ignoreCase = true) ->
                        com.habitat.companion.feature.lockdown.EarnCategory.ANKI
                    LAB_WORD_REGEX.containsMatchIn(title) ->
                        com.habitat.companion.feature.lockdown.EarnCategory.LAB
                    LECTURE_WORD_REGEX.containsMatchIn(title) ->
                        com.habitat.companion.feature.lockdown.EarnCategory.LECTURE
                    else -> com.habitat.companion.feature.lockdown.EarnCategory.TASK
                }
            }
        }

    companion object {
        private val CATEGORY_TAG_REGEX = Regex("""\[CAT:([A-Za-z]+)]""")
        private val LAB_WORD_REGEX = Regex("""\b(lab|practical|osce|clinic)\b""", RegexOption.IGNORE_CASE)
        private val LECTURE_WORD_REGEX = Regex("""\b(lecture|lec|seminar|tutorial)\b""", RegexOption.IGNORE_CASE)
    }
}

@Immutable
data class GoogleTasksSyncState(
    val connected: Boolean = false,
    val accountLabel: String = "",
    val isSyncing: Boolean = false,
    val statusMessage: String = "Not connected — works offline with local tasks.",
    val needsOAuthSetup: Boolean = false,
    val lastSyncedLabel: String = "",
    val lastSyncedEpochMs: Long = 0L,
    val taskLists: List<GoogleTaskListInfo> = emptyList(),
    val status: GoogleTasksConnectionStatus = GoogleTasksConnectionStatus.NOT_CONNECTED,
    val errorDetail: String = "",
)

@Immutable
data class UnifiedTasksSnapshot(
    val items: List<UnifiedTaskItem> = emptyList(),
    val googleState: GoogleTasksSyncState = GoogleTasksSyncState(),
    val filterMode: AgendaFilterMode = AgendaFilterMode.ALL,
    val viewMode: AgendaViewMode = AgendaViewMode.TIMELINE,
)

@Immutable
data class ProofTargetOption(
    val id: String,
    val kind: String,
    val title: String,
    val subtitle: String,
    val rewardGold: Int = 15,
    val rewardXp: Int = 30,
    val alreadyVerified: Boolean = false,
    val proofSha256: String? = null,
    val proofRequired: Boolean = false,
    val verificationState: ProofVerificationState = ProofVerificationState.NONE,
)

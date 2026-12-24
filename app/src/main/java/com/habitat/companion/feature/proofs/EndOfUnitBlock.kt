package com.habitat.companion.feature.proofs

import android.content.Context
import com.habitat.companion.feature.lockdown.EarnCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/** Proof type for untimed **End-of-Unit Block** sessions (ideal for continuous lectures/MCQs on tablets). */
@Serializable
enum class EndOfUnitProofMode(val label: String, val subtitle: String) {
    WORK_SNAPSHOT("Work Snapshot", "Finished notes or lecture slide + anti-cheat hand pose"),
    MCQ_SUMMARY("MCQ Score Summary", "Finished score screen + pose (extracts questions & score)"),
}

/** Lifecycle status of an active untimed End-of-Unit study block. */
@Serializable
enum class EndOfUnitBlockStatus {
    IDLE,
    ACTIVE,
    VERIFYING,
    VERIFIED,
    REJECTED,
}

/** Persisted snapshot of an active continuous **End-of-Unit Block** study session. */
@Serializable
data class EndOfUnitBlockState(
    val blockId: String = "",
    val title: String = "",
    val category: String = EarnCategory.LECTURE.name,
    val proofMode: EndOfUnitProofMode = EndOfUnitProofMode.WORK_SNAPSHOT,
    val startedAtMs: Long = 0L,
    val startSnapshotPath: String? = null,
    val startSnapshotSha256: String? = null,
    val rewardMinutes: Int = 15,
    val status: EndOfUnitBlockStatus = EndOfUnitBlockStatus.IDLE,
    val lastReason: String = "",
    val lastQuestionsAnswered: Int? = null,
    val lastScoreText: String = "",
) {
    /** Strongly-typed [EarnCategory] resolved safely from persisted [category] name. */
    val earnCategory: EarnCategory
        get() = EarnCategory.entries.firstOrNull { it.name == category } ?: EarnCategory.LECTURE

    /** Returns `true` when an untimed block is currently running and awaiting End snapshot proof. */
    val isActive: Boolean
        get() = blockId.isNotBlank() && (status == EndOfUnitBlockStatus.ACTIVE || status == EndOfUnitBlockStatus.REJECTED)
}

/**
 * Pure helper constructing untimed **End-of-Unit Block** proof prompts and validating
 * MCQ summary extractions with zero Bum Time minted before `AI_VERIFIED`.
 */
object EndOfUnitBlockEngine {

    /** Builds the task description sent to `GeminiProofVerifier` for an End-of-Unit snapshot. */
    fun buildVerificationTaskLabel(block: EndOfUnitBlockState): String {
        val hasBaseline = !block.startSnapshotPath.isNullOrBlank()
        return when (block.proofMode) {
            EndOfUnitProofMode.WORK_SNAPSHOT -> {
                val progressNote = if (hasBaseline) {
                    "Compare conceptually against start baseline (verify meaningful progress/completed page)."
                } else {
                    "Verify completed study page, notes, or finished lecture unit."
                }
                "End-of-Unit [${block.earnCategory.label}] ${block.title}. $progressNote"
            }
            EndOfUnitProofMode.MCQ_SUMMARY -> {
                "End-of-Unit MCQ Summary [${block.earnCategory.label}] ${block.title}. " +
                    "Confirm a finished MCQ/quiz summary screen is visible and extract questions_answered and score_text."
            }
        }
    }

    /** Deterministic append-only Time Bank event ID for a verified End-of-Unit block. */
    fun buildEventId(blockId: String): String = "eou_verified_${blockId.trim()}"
}

/**
 * Local durable store for active **End-of-Unit Block** state so continuous tablet study sessions
 * survive backgrounding and process death without forced Pomodoro breaks.
 */
class EndOfUnitBlockStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _state = MutableStateFlow(loadState())
    /** Observable current End-of-Unit Block session state. */
    val state: StateFlow<EndOfUnitBlockState> = _state.asStateFlow()

    /** Starts a fresh untimed End-of-Unit study block with optional Start baseline photo metadata. */
    fun startBlock(
        title: String,
        category: EarnCategory,
        proofMode: EndOfUnitProofMode,
        rewardMinutes: Int = 15,
        startSnapshotPath: String? = null,
        startSnapshotSha256: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): EndOfUnitBlockState {
        val next = EndOfUnitBlockState(
            blockId = "eou_${UUID.randomUUID().toString().take(8)}",
            title = title.trim().ifBlank { "${category.label} Unit" },
            category = category.name,
            proofMode = proofMode,
            startedAtMs = nowMs,
            startSnapshotPath = startSnapshotPath,
            startSnapshotSha256 = startSnapshotSha256,
            rewardMinutes = rewardMinutes.coerceIn(5, 60),
            status = EndOfUnitBlockStatus.ACTIVE,
        )
        updateState(next)
        return next
    }

    /** Attaches an optional timestamped Start baseline snapshot to the running block. */
    fun attachStartSnapshot(filePath: String, sha256: String) {
        val current = _state.value
        if (!current.isActive) return
        updateState(current.copy(startSnapshotPath = filePath, startSnapshotSha256 = sha256))
    }

    /** Updates block state after an End proof verification attempt (never mints Bum Time on rejection/error). */
    fun recordVerificationResult(
        verified: Boolean,
        reason: String,
        questionsAnswered: Int? = null,
        scoreText: String = "",
    ) {
        val current = _state.value
        if (current.blockId.isBlank()) return
        updateState(
            current.copy(
                status = if (verified) EndOfUnitBlockStatus.VERIFIED else EndOfUnitBlockStatus.REJECTED,
                lastReason = reason,
                lastQuestionsAnswered = questionsAnswered,
                lastScoreText = scoreText,
            ),
        )
    }

    /** Clears the active or finished block back to `IDLE`. */
    fun clearBlock() {
        updateState(EndOfUnitBlockState())
    }

    private fun updateState(next: EndOfUnitBlockState) {
        _state.value = next
        runCatching {
            prefs.edit().putString(KEY_STATE_JSON, json.encodeToString(next)).apply()
        }
    }

    private fun loadState(): EndOfUnitBlockState {
        val raw = prefs.getString(KEY_STATE_JSON, null) ?: return EndOfUnitBlockState()
        return runCatching {
            json.decodeFromString<EndOfUnitBlockState>(raw)
        }.getOrDefault(EndOfUnitBlockState())
    }

    companion object {
        private const val PREFS_NAME = "habitat_end_of_unit_prefs"
        private const val KEY_STATE_JSON = "end_of_unit_state_json"
    }
}

package com.habitat.companion.feature.proofs

import androidx.compose.runtime.Immutable
import com.habitat.companion.core.database.HabitatTasksDatabase
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.habitat.companion.feature.tasks.ProofVerificationState
import com.habitat.companion.feature.tasks.UnifiedTaskItem
import com.habitat.companion.feature.tasks.UnifiedTaskStatus

/** Filter applied to the captured proof verification gallery. */
enum class ProofGalleryFilter(val label: String) {
    ALL("All"),
    VERIFIED("Verified"),
    PENDING("Pending"),
    REJECTED("Rejected"),
}

/** UI projection of a stored proof photo paired with its AI verification verdict and retry eligibility. */
@Immutable
data class ProofGalleryItem(
    val targetId: String,
    val targetKind: String,
    val targetTitle: String,
    val filePath: String,
    val sha256: String,
    val byteSize: Long,
    val verifiedAtMs: Long,
    val rewardClaimed: Boolean,
    val verificationState: ProofVerificationState,
    val challengePrompt: String,
    val aiReason: String,
    val aiConfidence: Float,
    val isLinkedTask: Boolean,
) {
    val shortHash: String
        get() = if (sha256.length > 12) "${sha256.take(12)}…" else sha256

    val canRetryAi: Boolean
        get() = filePath.isNotBlank() &&
            isLinkedTask &&
            (verificationState == ProofVerificationState.PENDING_AI ||
                verificationState == ProofVerificationState.REJECTED)

    val confidencePercent: Int
        get() = (aiConfidence.coerceIn(0f, 1f) * 100f).toInt()
}

/** Rollup counts of pending/rejected AI proofs and open proof-gated tasks for attention banners. */
@Immutable
data class AgendaAttentionSummary(
    val pendingCount: Int = 0,
    val rejectedCount: Int = 0,
    val proofRequiredOpenCount: Int = 0,
) {
    val totalProofIssues: Int
        get() = pendingCount + rejectedCount

    val hasAnyIssue: Boolean
        get() = totalProofIssues > 0
}

/** Formatting and filtering helpers shared by the Proof Gallery sheet and Log Hub. */
object ProofGalleryHelpers {
    private val TIMESTAMP_FMT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM d · HH:mm", Locale.getDefault())

    fun formatTimestamp(epochMs: Long): String {
        if (epochMs <= 0L) return "Unknown time"
        return Instant.ofEpochMilli(epochMs)
            .atZone(ZoneId.systemDefault())
            .format(TIMESTAMP_FMT)
    }

    fun summarizeAgendaAttention(items: List<UnifiedTaskItem>): AgendaAttentionSummary {
        var pending = 0
        var rejected = 0
        var reqOpen = 0
        for (item in items) {
            if (item.status == UnifiedTaskStatus.SKIPPED) continue
            when (item.proofVerificationState) {
                ProofVerificationState.PENDING_AI -> pending++
                ProofVerificationState.REJECTED -> rejected++
                else -> {}
            }
            if (item.proofRequired && !item.isAiVerified && item.status == UnifiedTaskStatus.OPEN) {
                reqOpen++
            }
        }
        return AgendaAttentionSummary(
            pendingCount = pending,
            rejectedCount = rejected,
            proofRequiredOpenCount = reqOpen,
        )
    }

    fun buildGalleryItems(
        records: Collection<HabitatTasksDatabase.ProofRecord>,
        tasksById: Map<String, UnifiedTaskItem>,
    ): List<ProofGalleryItem> {
        if (records.isEmpty()) return emptyList()
        val out = ArrayList<ProofGalleryItem>(records.size)
        for (r in records) {
            val task = tasksById[r.targetId]
            out.add(
                ProofGalleryItem(
                    targetId = r.targetId,
                    targetKind = r.targetKind,
                    targetTitle = task?.title?.ifBlank { r.targetTitle } ?: r.targetTitle,
                    filePath = r.filePath,
                    sha256 = r.sha256,
                    byteSize = r.byteSize,
                    verifiedAtMs = r.verifiedAtMs,
                    rewardClaimed = r.rewardClaimed,
                    verificationState = r.verificationState,
                    challengePrompt = r.challengePrompt,
                    aiReason = r.aiReason,
                    aiConfidence = r.aiConfidence,
                    isLinkedTask = task != null,
                ),
            )
        }
        out.sortWith(GALLERY_COMPARATOR)
        return out
    }

    fun filterItems(
        items: List<ProofGalleryItem>,
        filter: ProofGalleryFilter,
    ): List<ProofGalleryItem> = when (filter) {
        ProofGalleryFilter.ALL -> items
        ProofGalleryFilter.VERIFIED -> items.filter {
            it.verificationState == ProofVerificationState.AI_VERIFIED ||
                it.verificationState == ProofVerificationState.LOCAL_HASH_ONLY
        }
        ProofGalleryFilter.PENDING -> items.filter {
            it.verificationState == ProofVerificationState.PENDING_AI
        }
        ProofGalleryFilter.REJECTED -> items.filter {
            it.verificationState == ProofVerificationState.REJECTED
        }
    }

    fun countByFilter(items: List<ProofGalleryItem>): Map<ProofGalleryFilter, Int> {
        var verified = 0
        var pending = 0
        var rejected = 0
        for (item in items) {
            when (item.verificationState) {
                ProofVerificationState.AI_VERIFIED,
                ProofVerificationState.LOCAL_HASH_ONLY,
                -> verified++
                ProofVerificationState.PENDING_AI -> pending++
                ProofVerificationState.REJECTED -> rejected++
                ProofVerificationState.NONE -> {}
            }
        }
        return mapOf(
            ProofGalleryFilter.ALL to items.size,
            ProofGalleryFilter.VERIFIED to verified,
            ProofGalleryFilter.PENDING to pending,
            ProofGalleryFilter.REJECTED to rejected,
        )
    }

    private val GALLERY_COMPARATOR: Comparator<ProofGalleryItem> = compareBy(
        { statePriority(it.verificationState) },
        { -it.verifiedAtMs },
    )

    private fun statePriority(state: ProofVerificationState): Int = when (state) {
        ProofVerificationState.PENDING_AI -> 0
        ProofVerificationState.REJECTED -> 1
        ProofVerificationState.AI_VERIFIED -> 2
        ProofVerificationState.LOCAL_HASH_ONLY -> 3
        ProofVerificationState.NONE -> 4
    }
}

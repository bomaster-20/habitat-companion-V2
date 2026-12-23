package com.habitat.companion

import com.habitat.companion.data.HabitatTasksDatabase
import com.habitat.companion.ui.state.ProofGalleryFilter
import com.habitat.companion.ui.state.ProofGalleryHelpers
import com.habitat.companion.ui.state.ProofGalleryItem
import com.habitat.companion.ui.state.ProofVerificationState
import com.habitat.companion.ui.state.TaskItemSource
import com.habitat.companion.ui.state.UnifiedTaskItem
import com.habitat.companion.ui.state.UnifiedTaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProofAndFlowHelpersTest {

    private fun task(
        id: String,
        title: String = "Task $id",
        status: UnifiedTaskStatus = UnifiedTaskStatus.OPEN,
        proofRequired: Boolean = false,
        proofState: ProofVerificationState = ProofVerificationState.NONE,
        proofPath: String? = null,
    ) = UnifiedTaskItem(
        id = id,
        source = TaskItemSource.LOCAL,
        title = title,
        status = status,
        proofRequired = proofRequired,
        proofVerificationState = proofState,
        proofPath = proofPath,
    )

    private fun record(
        targetId: String,
        title: String = "Record $targetId",
        state: ProofVerificationState,
        verifiedAtMs: Long,
        filePath: String = "/tmp/$targetId.jpg",
        sha256: String = "0123456789abcdef0123456789abcdef",
        confidence: Float = 0.85f,
    ) = HabitatTasksDatabase.ProofRecord(
        targetId = targetId,
        targetKind = "LOCAL",
        targetTitle = title,
        filePath = filePath,
        sha256 = sha256,
        byteSize = 4096L,
        verifiedAtMs = verifiedAtMs,
        rewardClaimed = state == ProofVerificationState.AI_VERIFIED,
        verificationState = state,
        challengePrompt = "Show desk notes",
        aiReason = "Reason for $targetId",
        aiConfidence = confidence,
    )

    @Test
    fun `summarizeAgendaAttention ignores skipped tasks and counts pending rejected and required open`() {
        val items = listOf(
            task("p1", proofRequired = true, proofState = ProofVerificationState.PENDING_AI),
            task("r1", proofRequired = true, proofState = ProofVerificationState.REJECTED),
            task("v1", proofRequired = true, proofState = ProofVerificationState.AI_VERIFIED),
            task("o1", proofRequired = true, proofState = ProofVerificationState.NONE),
            task("d1", status = UnifiedTaskStatus.COMPLETED, proofRequired = true, proofState = ProofVerificationState.NONE),
            task("s1", status = UnifiedTaskStatus.SKIPPED, proofRequired = true, proofState = ProofVerificationState.PENDING_AI),
            task("s2", status = UnifiedTaskStatus.SKIPPED, proofRequired = true, proofState = ProofVerificationState.REJECTED),
        )

        val summary = ProofGalleryHelpers.summarizeAgendaAttention(items)
        assertEquals(1, summary.pendingCount)
        assertEquals(1, summary.rejectedCount)
        assertEquals(2, summary.totalProofIssues)
        assertEquals(3, summary.proofRequiredOpenCount) // p1, r1, o1 (v1 verified, d1 done, s1/s2 skipped)
        assertTrue(summary.hasAnyIssue)
    }

    @Test
    fun `summarizeAgendaAttention returns clean summary when no issues`() {
        val summary = ProofGalleryHelpers.summarizeAgendaAttention(
            listOf(
                task("ok1", proofRequired = false, proofState = ProofVerificationState.NONE),
                task("ok2", proofRequired = true, proofState = ProofVerificationState.AI_VERIFIED),
            ),
        )
        assertEquals(0, summary.totalProofIssues)
        assertEquals(0, summary.proofRequiredOpenCount)
        assertFalse(summary.hasAnyIssue)
    }

    @Test
    fun `buildGalleryItems sorts by review priority then newest timestamp and resolves titles`() {
        val records = listOf(
            record("local_old", state = ProofVerificationState.LOCAL_HASH_ONLY, verifiedAtMs = 500L),
            record("verified_new", state = ProofVerificationState.AI_VERIFIED, verifiedAtMs = 900L),
            record("rejected_mid", state = ProofVerificationState.REJECTED, verifiedAtMs = 300L),
            record("pending_old", state = ProofVerificationState.PENDING_AI, verifiedAtMs = 100L),
            record("pending_new", state = ProofVerificationState.PENDING_AI, verifiedAtMs = 400L),
        )
        val tasksById = mapOf(
            "pending_new" to task("pending_new", title = "Live Task Title"),
            "rejected_mid" to task("rejected_mid", title = "   "),
        )

        val built = ProofGalleryHelpers.buildGalleryItems(records, tasksById)
        assertEquals(
            listOf("pending_new", "pending_old", "rejected_mid", "verified_new", "local_old"),
            built.map { it.targetId },
        )
        assertEquals("Live Task Title", built[0].targetTitle)
        assertTrue(built[0].isLinkedTask)
        assertFalse(built[1].isLinkedTask)
        assertEquals("Record rejected_mid", built[2].targetTitle)
        assertTrue(built[2].isLinkedTask)
    }

    @Test
    fun `filterItems and countByFilter group verified pending and rejected accurately`() {
        val built = ProofGalleryHelpers.buildGalleryItems(
            records = listOf(
                record("p1", state = ProofVerificationState.PENDING_AI, verifiedAtMs = 1L),
                record("r1", state = ProofVerificationState.REJECTED, verifiedAtMs = 2L),
                record("a1", state = ProofVerificationState.AI_VERIFIED, verifiedAtMs = 3L),
                record("l1", state = ProofVerificationState.LOCAL_HASH_ONLY, verifiedAtMs = 4L),
            ),
            tasksById = emptyMap(),
        )

        val counts = ProofGalleryHelpers.countByFilter(built)
        assertEquals(4, counts[ProofGalleryFilter.ALL])
        assertEquals(2, counts[ProofGalleryFilter.VERIFIED])
        assertEquals(1, counts[ProofGalleryFilter.PENDING])
        assertEquals(1, counts[ProofGalleryFilter.REJECTED])

        assertEquals(4, ProofGalleryHelpers.filterItems(built, ProofGalleryFilter.ALL).size)
        assertEquals(listOf("a1", "l1"), ProofGalleryHelpers.filterItems(built, ProofGalleryFilter.VERIFIED).map { it.targetId })
        assertEquals(listOf("p1"), ProofGalleryHelpers.filterItems(built, ProofGalleryFilter.PENDING).map { it.targetId })
        assertEquals(listOf("r1"), ProofGalleryHelpers.filterItems(built, ProofGalleryFilter.REJECTED).map { it.targetId })
    }

    @Test
    fun `ProofGalleryItem computed properties clamp confidence truncate hash and gate retry`() {
        val item = ProofGalleryItem(
            targetId = "t1",
            targetKind = "LOCAL",
            targetTitle = "Desk proof",
            filePath = "/tmp/desk.jpg",
            sha256 = "abcdef1234567890",
            byteSize = 2048L,
            verifiedAtMs = 1_700_000_000_000L,
            rewardClaimed = false,
            verificationState = ProofVerificationState.PENDING_AI,
            challengePrompt = "desk",
            aiReason = "timeout",
            aiConfidence = 1.4f,
            isLinkedTask = true,
        )
        assertEquals("abcdef123456…", item.shortHash)
        assertEquals(100, item.confidencePercent)
        assertTrue(item.canRetryAi)

        val unlinked = item.copy(isLinkedTask = false, aiConfidence = -0.3f, sha256 = "short")
        assertEquals("short", unlinked.shortHash)
        assertEquals(0, unlinked.confidencePercent)
        assertFalse(unlinked.canRetryAi)

        val verified = item.copy(verificationState = ProofVerificationState.AI_VERIFIED)
        assertFalse(verified.canRetryAi)

        val noFile = item.copy(filePath = "")
        assertFalse(noFile.canRetryAi)
    }

    @Test
    fun `formatTimestamp handles zero negative and valid epoch millis`() {
        assertEquals("Unknown time", ProofGalleryHelpers.formatTimestamp(0L))
        assertEquals("Unknown time", ProofGalleryHelpers.formatTimestamp(-5000L))
        val formatted = ProofGalleryHelpers.formatTimestamp(1_700_000_000_000L)
        assertTrue(formatted.isNotBlank())
        assertNotEquals("Unknown time", formatted)
        assertTrue(formatted.contains("·"))
    }
}

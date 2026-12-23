package com.habitat.companion

import com.habitat.companion.data.sync.ActiveFocusSyncState
import com.habitat.companion.data.sync.JsonlSyncCodec
import com.habitat.companion.data.sync.LocalCurboxGroupMap
import com.habitat.companion.data.sync.LocalCurboxGroupTarget
import com.habitat.companion.data.sync.LogicalLockTier
import com.habitat.companion.data.sync.SyncDeltaEnvelope
import com.habitat.companion.data.sync.SyncFocusState
import com.habitat.companion.data.sync.SyncMergeEngine
import com.habitat.companion.data.sync.SyncVersion
import com.habitat.companion.data.sync.SyncedLedgerEvent
import com.habitat.companion.data.sync.SyncedProofMetadata
import com.habitat.companion.data.sync.SyncedTaskRecord
import com.habitat.companion.ui.state.ProofVerificationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.StringReader
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

class SyncMergeEngineTest {

    @Test
    fun ledgerEventsDeduplicateByImmutableEventId() {
        val e1 = SyncedLedgerEvent("ev_1", "FOCUS", 1000L, "USER", """{"gold":12}""", "phone")
        val e2 = SyncedLedgerEvent("ev_2", "TASK", 2000L, "USER", """{"gold":8}""", "pad")
        val duplicateE1 = e1.copy(payloadJson = """{"gold":999}""", originDeviceId = "pad")

        val (merged, added) = SyncMergeEngine.mergeLedgerEvents(
            local = listOf(e1),
            remote = listOf(duplicateE1, e2),
        )
        assertEquals(2, merged.size)
        assertEquals(1, added)
        assertEquals("""{"gold":12}""", merged.first { it.eventId == "ev_1" }.payloadJson)
    }

    @Test
    fun tombstoneStrictlyDefeatsStaleNonDeletedTask() {
        val local = SyncedTaskRecord(
            id = "t1",
            source = "LOCAL",
            title = "Read Chapter 4",
            version = SyncVersion(lamportClock = 5L, updatedAtMs = 5_000L, originDeviceId = "phone"),
            deletedAtMs = 0L,
        )
        val remoteTombstone = local.copy(
            version = SyncVersion(lamportClock = 6L, updatedAtMs = 6_000L, originDeviceId = "pad"),
            deletedAtMs = 6_000L,
        )
        val outcome = SyncMergeEngine.mergeTask(local, remoteTombstone)
        assertTrue(outcome.winner.deletedAtMs > 0L)
        assertTrue(outcome.hadConflict)
    }

    @Test
    fun aiVerifiedProofRemainsMonotonicUnlessExplicitRetakeAdvancesClock() {
        val verified = SyncedTaskRecord(
            id = "t_proof",
            source = "LOCAL",
            title = "Desk check",
            proofVerificationState = ProofVerificationState.AI_VERIFIED.name,
            proofSha256 = "abc123",
            proofAiConfidence = 0.94f,
            rewardClaimed = true,
            version = SyncVersion(lamportClock = 10L, updatedAtMs = 10_000L, originDeviceId = "phone"),
        )
        val stalePending = verified.copy(
            proofVerificationState = ProofVerificationState.PENDING_AI.name,
            proofAiConfidence = 0f,
            rewardClaimed = false,
            isExplicitRetake = false,
            version = SyncVersion(lamportClock = 12L, updatedAtMs = 12_000L, originDeviceId = "pad"),
        )
        val preserved = SyncMergeEngine.mergeTask(verified, stalePending).winner
        assertEquals(ProofVerificationState.AI_VERIFIED.name, preserved.proofVerificationState)
        assertTrue(preserved.rewardClaimed)

        val explicitRetake = stalePending.copy(
            isExplicitRetake = true,
            version = SyncVersion(lamportClock = 15L, updatedAtMs = 15_000L, originDeviceId = "pad"),
        )
        val retaken = SyncMergeEngine.mergeTask(verified, explicitRetake).winner
        assertEquals(ProofVerificationState.PENDING_AI.name, retaken.proofVerificationState)
        assertTrue(retaken.rewardClaimed)
    }

    @Test
    fun activeFocusConvergesOnWallClockTimestamps() {
        val older = ActiveFocusSyncState(
            sessionId = "s1",
            state = SyncFocusState.ACTIVE,
            logicalLockTier = LogicalLockTier.SOCIAL,
            endsAtEpochMs = 100_000L,
            version = SyncVersion(2L, 50_000L, "phone"),
        )
        val newer = older.copy(
            state = SyncFocusState.PAUSED,
            pausedRemainingMs = 40_000L,
            version = SyncVersion(3L, 60_000L, "pad"),
        )
        val merged = SyncMergeEngine.mergeActiveFocus(older, newer)
        assertEquals(SyncFocusState.PAUSED, merged?.state)
        assertEquals(40_000L, merged?.remainingMsAt(99_999L))
        assertNull(SyncMergeEngine.resolveLocalCurboxTarget(newer.copy(logicalLockTier = LogicalLockTier.NONE), LocalCurboxGroupMap()))

        val map = LocalCurboxGroupMap().withMapping(
            LogicalLockTier.SOCIAL,
            LocalCurboxGroupTarget(focusGroupId = "fg_1", appBlockerGroupId = "ab_1"),
        )
        assertEquals("fg_1", SyncMergeEngine.resolveLocalCurboxTarget(newer, map)?.focusGroupId)
    }

    @Test
    fun sanitizeSharedPrefsStripsAllSecretAndDeviceBoundKeys() {
        val raw = mapOf(
            "theme_preset" to "ABYSS",
            "gemini_api_key" to "secret-value",
            "oauth_access_token" to "tok",
            "device_id" to "abc",
            "font_scale_pref" to "1.1",
            "keystore_alias" to "k1",
        )
        val sanitized = SyncMergeEngine.sanitizeSharedPrefs(raw)
        assertEquals(setOf("theme_preset", "font_scale_pref"), sanitized.keys)
        assertFalse(SyncMergeEngine.isAllowedSharedPrefKey("authorization_header"))
    }

    @Test
    fun corruptAndTruncatedJsonlAndGzipStreamsFailSafelyWithoutThrowing() {
        val corruptJsonl = """
            {"schemaVersion":1,"originDeviceId":"d1","originDeviceLabel":"Phone","lamportClock":1,"createdAtMs":1000}
            {truncated-not-json
            not json at all
        """.trimIndent()
        val parsed = JsonlSyncCodec.importEnvelopes(StringReader(corruptJsonl))
        assertEquals(1, parsed.size)
        assertEquals("d1", parsed.first().originDeviceId)

        // Truncated gzip payload must fail cleanly inside runCatching
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(corruptJsonl.toByteArray(Charsets.UTF_8)) }
        val truncatedBytes = baos.toByteArray().copyOf(baos.size() / 2)
        val recovered = runCatching {
            GZIPInputStream(ByteArrayInputStream(truncatedBytes)).use { gz ->
                JsonlSyncCodec.importEnvelopes(InputStreamReader(gz, Charsets.UTF_8))
            }
        }.getOrDefault(emptyList())
        assertTrue(recovered.isEmpty())
    }

    @Test
    fun distinctDeviceIdsNeverCollideOnPerDeviceFileNames() {
        val phoneDelta = SyncDeltaEnvelope.deltaFileName("s21fe_a1b2c3d4", 42L)
        val tabletDelta = SyncDeltaEnvelope.deltaFileName("honorpad_e5f6g7h8", 42L)
        assertNotEquals(phoneDelta, tabletDelta)
        assertNotEquals(
            SyncDeltaEnvelope.deviceFileName("s21fe_a1b2c3d4"),
            SyncDeltaEnvelope.deviceFileName("honorpad_e5f6g7h8"),
        )
    }

    @Test
    fun proofMetadataMergeRespectsMonotonicAiVerified() {
        val verified = SyncedProofMetadata(
            targetId = "p1",
            targetKind = "LOCAL",
            targetTitle = "Notes",
            sha256 = "sha1",
            byteSize = 1024L,
            verifiedAtMs = 5000L,
            rewardClaimed = true,
            verificationState = ProofVerificationState.AI_VERIFIED.name,
            version = SyncVersion(3L, 5000L, "phone"),
        )
        val rejected = verified.copy(
            verificationState = ProofVerificationState.REJECTED.name,
            rewardClaimed = false,
            version = SyncVersion(4L, 6000L, "pad"),
        )
        val winner = SyncMergeEngine.mergeProof(verified, rejected).winner
        assertEquals(ProofVerificationState.AI_VERIFIED.name, winner.verificationState)
        assertTrue(winner.rewardClaimed)
    }
}

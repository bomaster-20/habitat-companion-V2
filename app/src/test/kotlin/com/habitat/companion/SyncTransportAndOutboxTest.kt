package com.habitat.companion

import com.habitat.companion.data.sync.JsonlSyncCodec
import com.habitat.companion.data.sync.SyncDeltaEnvelope
import com.habitat.companion.data.sync.SyncMergeEngine
import com.habitat.companion.data.sync.SyncVersion
import com.habitat.companion.data.sync.SyncedLedgerEvent
import com.habitat.companion.data.sync.SyncedTaskRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringReader
import java.io.StringWriter

class SyncTransportAndOutboxTest {

    @Test
    fun envelopeFileNameSanitizationPreventsPathTraversal() {
        val delta = SyncDeltaEnvelope.deltaFileName("../bad/device:id", 10L)
        assertFalse(delta.contains("/"))
        assertFalse(delta.contains(".."))
        assertTrue(delta.endsWith(".jsonl.gz"))

        val dev = SyncDeltaEnvelope.deviceFileName("phone\\..\\x")
        assertFalse(dev.contains("/"))
        assertFalse(dev.contains("\\"))
        assertTrue(dev.startsWith("device_") && dev.endsWith(".json"))

        val proof = SyncDeltaEnvelope.proofMediaFileName("AABBCC/123")
        assertTrue(proof.startsWith("proof_aabbcc_123") && proof.endsWith(".jpg"))
    }

    @Test
    fun jsonlRoundTripScrubsSecretsAndPreservesRecords() {
        val envelope = SyncDeltaEnvelope(
            originDeviceId = "phone123",
            originDeviceLabel = "Galaxy S21 FE",
            lamportClock = 7L,
            createdAtMs = 10_000L,
            ledgerEvents = listOf(SyncedLedgerEvent("e1", "FOCUS", 10_000L, "USER", "{}", "phone123")),
            tasks = listOf(
                SyncedTaskRecord(
                    id = "t1",
                    source = "LOCAL",
                    title = "Practice MCQs",
                    version = SyncVersion(7L, 10_000L, "phone123"),
                ),
            ),
            sharedPrefsSnapshot = mapOf(
                "theme_preset" to "PAPER",
                "gemini_api_key" to "MUST_NOT_EXPORT",
                "drive_access_token" to "MUST_NOT_EXPORT",
            ),
        )
        val writer = StringWriter()
        JsonlSyncCodec.exportEnvelope(envelope, writer)
        val serialized = writer.toString()
        assertFalse(serialized.contains("MUST_NOT_EXPORT"))

        val decoded = JsonlSyncCodec.importEnvelopes(StringReader(serialized))
        assertEquals(1, decoded.size)
        assertEquals("t1", decoded.first().tasks.single().id)
        assertEquals("e1", decoded.first().ledgerEvents.single().eventId)
        assertEquals(mapOf("theme_preset" to "PAPER"), decoded.first().sharedPrefsSnapshot)
    }

    @Test
    fun compactDeltasMergesMultipleSnapshotsIntoSingleCompactedEnvelope() {
        val d1 = SyncDeltaEnvelope(
            originDeviceId = "phone1",
            originDeviceLabel = "S21 FE",
            lamportClock = 1L,
            createdAtMs = 1000L,
            ledgerEvents = listOf(SyncedLedgerEvent("e1", "TASK", 1000L, "USER", "{}", "phone1")),
            tasks = listOf(
                SyncedTaskRecord(
                    id = "t1",
                    source = "LOCAL",
                    title = "Draft",
                    version = SyncVersion(1L, 1000L, "phone1"),
                ),
            ),
        )
        val d2 = SyncDeltaEnvelope(
            originDeviceId = "pad1",
            originDeviceLabel = "Honor Pad 10",
            lamportClock = 2L,
            createdAtMs = 2000L,
            ledgerEvents = listOf(
                SyncedLedgerEvent("e1", "TASK", 1000L, "USER", "{}", "phone1"),
                SyncedLedgerEvent("e2", "FOCUS", 2000L, "USER", "{}", "pad1"),
            ),
            tasks = listOf(
                SyncedTaskRecord(
                    id = "t1",
                    source = "LOCAL",
                    title = "Final",
                    version = SyncVersion(2L, 2000L, "pad1"),
                ),
            ),
        )
        val compacted = SyncMergeEngine.compactDeltas(
            originDeviceId = "phone1",
            originDeviceLabel = "S21 FE",
            newClock = 3L,
            nowMs = 3000L,
            deltas = listOf(d1, d2),
        )
        assertTrue(compacted.isCompactionSnapshot)
        assertEquals(3L, compacted.lamportClock)
        assertEquals(2, compacted.ledgerEvents.size)
        assertEquals("Final", compacted.tasks.single().title)
    }
}

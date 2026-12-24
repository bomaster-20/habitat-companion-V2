package com.habitat.companion.feature.lockdown

import com.habitat.companion.core.sync.JsonlSyncCodec
import com.habitat.companion.core.sync.LocalCurboxGroupMap
import com.habitat.companion.core.sync.LocalCurboxGroupTarget
import com.habitat.companion.core.sync.LockdownSyncState
import com.habitat.companion.core.sync.LogicalLockTier
import com.habitat.companion.core.sync.SyncDeltaEnvelope
import com.habitat.companion.core.sync.SyncLockdownMode
import com.habitat.companion.core.sync.SyncMergeEngine
import com.habitat.companion.core.sync.SyncVersion
import com.habitat.companion.core.sync.SyncedTimeBankEntry
import com.habitat.companion.feature.proofs.GeminiProofVerifier
import com.habitat.companion.feature.proofs.ProofPluginResult
import com.habitat.companion.feature.proofs.mapGeminiVerdictToPluginResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringReader
import java.io.StringWriter

/**
 * Unit tests verifying Phase 1B Day-1 Core Lockdown Loop invariants:
 * - Append-only TimeBankEntry dedupe merge & double-mint/double-spend prevention
 * - Wall-clock LockdownSyncState LWW convergence & JSONL round-trip compatibility
 * - Tier 1 / Tier 2 Curbox group resolution with single-group fallback
 * - 5m Emergency Override cooldown, penalty, audit preservation, and zero early-relock refund
 * - Essentials Allowlist defaults covering all required core apps
 * - Strict fail-closed GeminiProofVerifier anti-cheat checks (challenge_matched, task_matched, confidence)
 */
class Phase1BLockdownSyncTest {

    @Test
    fun mergeTimeBankEntries_dedupesStrictlyByEventId() {
        val t0 = 1_750_000_000_000L
        val local = listOf(
            SyncedTimeBankEntry("ev_focus_1", "FOCUS_EARNED", 10, label = "25m focus", timestampMs = t0, originDeviceId = "phone"),
            SyncedTimeBankEntry("ev_spend_1", "BUM_TIME_SPENT", -5, label = "Unlock 5m", timestampMs = t0 + 1_000L, originDeviceId = "phone"),
        )
        val remote = listOf(
            // Duplicate eventId with inflated delta must NEVER overwrite or double-mint.
            SyncedTimeBankEntry("ev_focus_1", "FOCUS_EARNED", 999, label = "Spoofed dup", timestampMs = t0, originDeviceId = "tablet"),
            SyncedTimeBankEntry("ev_anki_1", "ANKI_EARNED", 20, label = "Anki 0 due", timestampMs = t0 + 2_000L, originDeviceId = "tablet"),
            SyncedTimeBankEntry("   ", "FOCUS_EARNED", 50, label = "Blank id ignored", timestampMs = t0 + 3_000L, originDeviceId = "tablet"),
        )

        val (merged, added) = SyncMergeEngine.mergeTimeBankEntries(local, remote)
        assertEquals(1, added)
        assertEquals(3, merged.size)
        assertEquals(10, merged.first { it.eventId == "ev_focus_1" }.deltaMinutes)
        assertEquals(25, merged.sumOf { it.deltaMinutes })
    }

    @Test
    fun mergeLockdownState_convergesByLamportClockAndTieBreakers() {
        val now = 1_750_000_100_000L
        val phoneUnlocked = LockdownSyncState(
            mode = SyncLockdownMode.BUM_TIME_ACTIVE,
            sessionId = "bum_a1",
            startedAtEpochMs = now,
            endsAtEpochMs = now + 15 * 60_000L,
            activeTier = LogicalLockTier.TIER_1,
            grantedMinutes = 15,
            version = SyncVersion(lamportClock = 10L, updatedAtMs = now, originDeviceId = "dev_a"),
        )
        val tabletStaleLocked = LockdownSyncState(
            mode = SyncLockdownMode.LOCKED,
            activeTier = LogicalLockTier.TIER_1,
            version = SyncVersion(lamportClock = 9L, updatedAtMs = now + 5_000L, originDeviceId = "dev_b"),
        )
        val tabletNewerRelock = LockdownSyncState(
            mode = SyncLockdownMode.LOCKED,
            sessionId = "bum_a1",
            activeTier = LogicalLockTier.TIER_1,
            version = SyncVersion(lamportClock = 11L, updatedAtMs = now + 1_000L, originDeviceId = "dev_b"),
        )

        assertEquals(phoneUnlocked, SyncMergeEngine.mergeLockdownState(phoneUnlocked, tabletStaleLocked))
        assertEquals(tabletNewerRelock, SyncMergeEngine.mergeLockdownState(phoneUnlocked, tabletNewerRelock))
        assertEquals(15 * 60_000L, phoneUnlocked.remainingMsAt(now))
        assertTrue(phoneUnlocked.isBumTimeActiveAt(now + 1_000L))
        assertTrue(phoneUnlocked.isExpiredAt(now + 15 * 60_000L))
        assertFalse(phoneUnlocked.isBumTimeActiveAt(now + 15 * 60_000L))
    }

    @Test
    fun jsonlSyncCodec_roundTripsTimeBankAndLockdownEnvelope() {
        val now = 1_750_000_200_000L
        val envelope = SyncDeltaEnvelope(
            originDeviceId = "s21fe",
            originDeviceLabel = "Galaxy S21 FE",
            lamportClock = 42L,
            createdAtMs = now,
            timeBankEntries = listOf(
                SyncedTimeBankEntry("ev_1", "EMERGENCY_OVERRIDE", -10, label = "Override", timestampMs = now, originDeviceId = "s21fe"),
            ),
            lockdownState = LockdownSyncState(
                mode = SyncLockdownMode.BUM_TIME_ACTIVE,
                sessionId = "emg_1",
                startedAtEpochMs = now,
                endsAtEpochMs = now + 5 * 60_000L,
                activeTier = LogicalLockTier.TIER_2,
                grantedMinutes = 5,
                isEmergencyOverride = true,
                version = SyncVersion(42L, now, "s21fe"),
            ),
        )
        val writer = StringWriter()
        JsonlSyncCodec.exportEnvelope(envelope, writer)
        val decoded = JsonlSyncCodec.importEnvelopes(StringReader(writer.toString()))
        assertEquals(1, decoded.size)
        assertEquals(1, decoded[0].timeBankEntries.size)
        assertEquals("ev_1", decoded[0].timeBankEntries[0].eventId)
        assertEquals(true, decoded[0].lockdownState?.isEmergencyOverride)
        assertEquals(LogicalLockTier.TIER_2, decoded[0].lockdownState?.activeTier)
    }

    @Test
    fun compactDeltas_preservesDedupedTimeBankAndLatestLockdownState() {
        val now = 1_750_000_300_000L
        val d1 = SyncDeltaEnvelope(
            originDeviceId = "phone",
            originDeviceLabel = "Phone",
            lamportClock = 1L,
            createdAtMs = now,
            timeBankEntries = listOf(
                SyncedTimeBankEntry("tb_1", "FOCUS_EARNED", 10, label = "Focus", timestampMs = now),
            ),
            lockdownState = LockdownSyncState(
                mode = SyncLockdownMode.BUM_TIME_ACTIVE,
                sessionId = "bum_1",
                startedAtEpochMs = now,
                endsAtEpochMs = now + 600_000L,
                version = SyncVersion(1L, now, "phone"),
            ),
        )
        val d2 = SyncDeltaEnvelope(
            originDeviceId = "tablet",
            originDeviceLabel = "Tablet",
            lamportClock = 2L,
            createdAtMs = now + 500L,
            timeBankEntries = listOf(
                SyncedTimeBankEntry("tb_1", "FOCUS_EARNED", 10, label = "Dup", timestampMs = now),
                SyncedTimeBankEntry("tb_2", "BUM_TIME_SPENT", -5, label = "Spend", timestampMs = now + 500L),
            ),
            lockdownState = LockdownSyncState(
                mode = SyncLockdownMode.LOCKED,
                version = SyncVersion(2L, now + 500L, "tablet"),
            ),
        )
        val compacted = SyncMergeEngine.compactDeltas("phone", "Phone", 3L, now + 1_000L, listOf(d2, d1))
        assertEquals(2, compacted.timeBankEntries.size)
        assertEquals(SyncLockdownMode.LOCKED, compacted.lockdownState?.mode)
    }

    @Test
    fun localCurboxGroupMap_supportsTier1Tier2WithSingleGroupFallback() {
        val singleGroup = LocalCurboxGroupMap().withMapping(
            LogicalLockTier.SOCIAL,
            LocalCurboxGroupTarget(appBlockerGroupId = "grp_legacy_social"),
        )
        assertEquals("grp_legacy_social", singleGroup.resolveTierTargets(LogicalLockTier.TIER_1)?.appBlockerGroupId)
        assertEquals("grp_legacy_social", singleGroup.resolveTierTargets(LogicalLockTier.TIER_2)?.appBlockerGroupId)
        assertNull(singleGroup.resolveTierTargets(LogicalLockTier.NONE))
        assertEquals(1, singleGroup.allLockdownTargets().size)

        val tiered = LocalCurboxGroupMap()
            .withMapping(LogicalLockTier.TIER_1, LocalCurboxGroupTarget(appBlockerGroupId = "grp_tier_1"))
            .withMapping(LogicalLockTier.TIER_2, LocalCurboxGroupTarget(appBlockerGroupId = "grp_tier_2"))
        assertEquals("grp_tier_1", tiered.resolveTierTargets(LogicalLockTier.TIER_1)?.appBlockerGroupId)
        assertEquals("grp_tier_2", tiered.resolveTierTargets(LogicalLockTier.TIER_2)?.appBlockerGroupId)
        assertEquals(2, tiered.allLockdownTargets().size)
    }

    @Test
    fun emergencyOverride_enforcesCooldownAndNeverRefundsEarlyRelock() {
        val rules = TimeBankRules(
            emergencyOverrideDurationMinutes = 5,
            emergencyOverrideCooldownMinutes = 120,
            emergencyOverridePenaltyMinutes = 10,
            refundOnEarlyRelock = true,
        )
        val t0 = 1_750_000_400_000L
        assertTrue(TimeBankEngine.canTriggerEmergencyOverride(lastOverrideMs = 0L, nowMs = t0, rules = rules))
        assertFalse(TimeBankEngine.canTriggerEmergencyOverride(lastOverrideMs = t0, nowMs = t0 + 30 * 60_000L, rules = rules))
        assertEquals(
            90 * 60_000L,
            TimeBankEngine.computeEmergencyOverrideCooldownRemainingMs(t0, t0 + 30 * 60_000L, rules),
        )
        assertTrue(TimeBankEngine.canTriggerEmergencyOverride(lastOverrideMs = t0, nowMs = t0 + 120 * 60_000L, rules = rules))

        val overrideWindow = ActiveBumWindow(
            sessionId = "emg_test",
            startedAtMs = t0,
            endsAtMs = t0 + 5 * 60_000L,
            grantedMinutes = 5,
            isEmergencyOverride = true,
        )
        assertEquals(0, TimeBankEngine.computeEarlyRelockRefundMinutes(overrideWindow, t0 + 60_000L, rules))
        assertEquals("emg_window_emg_test", overrideWindow.alarmId())

        val derived = TimeBankEngine.deriveLockdownState(
            nowMs = t0 + 60_000L,
            activeBumWindow = overrideWindow,
            studyFocusActive = false,
            studyFocusTitle = "",
            studyFocusRemainingMs = 0L,
            studyFocusPaused = false,
            studyFocusEarnMinutes = 0,
        )
        assertTrue(derived is LockdownState.BumTimeActive)
        assertTrue((derived as LockdownState.BumTimeActive).isEmergencyOverride)
    }

    @Test
    fun essentialsAllowlist_includesAllRequiredCoreCategories() {
        val ids = DEFAULT_ESSENTIALS_ALLOWLIST.map { it.id }.toSet()
        assertTrue("utilities" in ids)
        assertTrue("uber" in ids)
        assertTrue("banking" in ids)
        assertTrue("whatsapp" in ids)
        assertTrue("messenger" in ids)
        assertTrue("telegram_tablet_laptop" in ids)
        assertTrue(DEFAULT_ESSENTIALS_ALLOWLIST.all { it.enabled })
    }

    @Test
    fun parseVerdictJson_failsClosedOnMissingOrFalseChallengeAndTaskChecks() {
        // Missing challenge_matched must NOT fall back to verified=true
        val missingChallenge = GeminiProofVerifier.parseVerdictJson(
            modelId = "gemini-2.5-flash-lite",
            candidateText = """{"verified":true,"task_matched":true,"confidence":0.95,"reason":"ok"}""",
        )
        assertTrue(missingChallenge is GeminiProofVerifier.Verdict.RetryableError)

        // Missing task_matched must NOT fall back to verified=true
        val missingTask = GeminiProofVerifier.parseVerdictJson(
            modelId = "gemini-2.5-flash-lite",
            candidateText = """{"verified":true,"challenge_matched":true,"confidence":0.95,"reason":"ok"}""",
        )
        assertTrue(missingTask is GeminiProofVerifier.Verdict.RetryableError)

        // False challenge_matched must reject even if verified=true
        val falseChallenge = GeminiProofVerifier.parseVerdictJson(
            modelId = "gemini-2.5-flash-lite",
            candidateText = """{"verified":true,"challenge_matched":false,"task_matched":true,"confidence":0.99,"reason":"wrong hand pose"}""",
        )
        assertTrue(falseChallenge is GeminiProofVerifier.Verdict.Rejected)

        // False task_matched must reject even if verified=true
        val falseTask = GeminiProofVerifier.parseVerdictJson(
            modelId = "gemini-2.5-flash-lite",
            candidateText = """{"verified":true,"challenge_matched":true,"task_matched":false,"confidence":0.99,"reason":"wrong workspace"}""",
        )
        assertTrue(falseTask is GeminiProofVerifier.Verdict.Rejected)

        // Low confidence (< 0.70) must reject even if all booleans are true
        val lowConf = GeminiProofVerifier.parseVerdictJson(
            modelId = "gemini-2.5-flash-lite",
            candidateText = """{"verified":true,"challenge_matched":true,"task_matched":true,"confidence":0.69,"reason":"blurry"}""",
        )
        assertTrue(lowConf is GeminiProofVerifier.Verdict.Rejected)

        // Strict passing verdict >= 0.70 with both flags true succeeds
        val passing = GeminiProofVerifier.parseVerdictJson(
            modelId = "gemini-2.5-flash-lite",
            candidateText = """{"verified":true,"challenge_matched":true,"task_matched":true,"detected_finger_count":3,"confidence":0.82,"reason":"matched"}""",
            expectedFingerCount = 3,
        )
        assertTrue(passing is GeminiProofVerifier.Verdict.Verified)
        val mapped = mapGeminiVerdictToPluginResult(passing, failClosedWithoutKey = true)
        assertNotNull(mapped as? ProofPluginResult.Verified)
    }
}

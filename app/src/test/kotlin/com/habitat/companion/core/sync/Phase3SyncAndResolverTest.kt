package com.habitat.companion.core.sync

import com.habitat.companion.feature.anki.AnkiDeckInfo
import com.habitat.companion.feature.anki.AnkiPrefsState
import com.habitat.companion.feature.anki.AnkiVerifierEngine
import com.habitat.companion.feature.lockdown.EarnCategory
import com.habitat.companion.feature.lockdown.SettingsChangeDelayEngine
import com.habitat.companion.feature.lockdown.TimeBankBucket
import com.habitat.companion.feature.lockdown.TimeBankEngine
import com.habitat.companion.feature.lockdown.TimeBankEntry
import com.habitat.companion.feature.lockdown.TimeBankEventKind
import com.habitat.companion.feature.lockdown.TimeBankRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime
import java.util.Base64

class Phase3SyncAndResolverTest {

    @Test
    fun pairingCodeAlphabetExcludesAmbiguousCharacters() {
        val ambiguous = setOf('0', 'O', '1', 'I', 'l')
        repeat(50) {
            val code = PairingKeyVault.generatePairingCode(8)
            assertEquals(8, code.length)
            assertTrue(code.none { it in ambiguous })
            assertTrue(code.all { it in PairingKeyVault.PAIRING_ALPHABET })
        }
    }

    @Test
    fun pairingVaultEncryptsDecryptsAndEnforces5MinTtlAnd5AttemptLockout() {
        val nowMs = 1_750_000_000_000L
        val manager = PairingVaultSessionManager()
        val session = manager.createSession(
            senderDeviceId = "s21fe",
            senderDeviceLabel = "Galaxy S21 FE",
            geminiApiKey = "AIza-test-key-material-only-in-unit-test",
            nowMs = nowMs,
        )

        assertTrue(session.blob.kdfIterations >= PairingKeyVault.MIN_PBKDF2_ITERATIONS)
        assertEquals(PairingKeyVault.SALT_BYTES, Base64.getDecoder().decode(session.blob.saltB64).size)
        assertEquals(PairingKeyVault.IV_BYTES, Base64.getDecoder().decode(session.blob.ivB64).size)
        assertEquals(nowMs + PairingKeyVault.VAULT_TTL_MS, session.expiresAtMs)

        // Tampered AAD metadata must fail auth
        val tamperedVault = session.blob.copy(expiresAtMs = session.blob.expiresAtMs + 60_000L)
        assertTrue(
            PairingKeyVault.open(tamperedVault, session.pairingCode, nowMs + 1_000L)
                is PairingDecryptResult.InvalidCode,
        )

        // Weak KDF factor must be rejected outright
        val weakKdfVault = session.blob.copy(kdfIterations = 10_000)
        assertTrue(
            PairingKeyVault.open(weakKdfVault, session.pairingCode, nowMs + 1_000L)
                is PairingDecryptResult.InvalidBlob,
        )

        // Expired after 5 minutes
        assertTrue(
            PairingKeyVault.open(
                session.blob,
                session.pairingCode,
                nowMs + PairingKeyVault.VAULT_TTL_MS + 1L,
            ) is PairingDecryptResult.Expired,
        )

        // 4 wrong attempts keep remainingAttempts accurate; 5th locks out & invalidates session
        for (attempt in 1..4) {
            val res = manager.attemptDecrypt(session.blob, "ZZZZ-9999", nowMs + attempt * 1_000L)
            assertTrue(res is PairingDecryptResult.InvalidCode)
            val invalid = res as PairingDecryptResult.InvalidCode
            assertEquals(attempt, invalid.attemptsUsed)
            assertEquals(5 - attempt, invalid.remainingAttempts)
        }
        val lockout = manager.attemptDecrypt(session.blob, "ZZZZ-9999", nowMs + 5_000L)
        assertTrue(lockout is PairingDecryptResult.LockedOut)
        assertNull(manager.currentActiveSession(nowMs + 5_000L))
        assertNotEquals(session.pairingCode, (lockout as PairingDecryptResult.LockedOut).rotatedPairingCode)

        // Even the real code must be rejected once locked out
        val postLockoutWithRealCode = manager.attemptDecrypt(
            session.blob,
            session.pairingCode,
            nowMs + 6_000L,
        )
        assertTrue(postLockoutWithRealCode is PairingDecryptResult.LockedOut)

        // Fresh session opens cleanly with formatted hyphenated code
        val fresh = manager.createSession(
            senderDeviceId = "s21fe",
            senderDeviceLabel = "Galaxy S21 FE",
            geminiApiKey = "test-key-2",
            nowMs = nowMs + 10_000L,
        )
        val formatted = PairingKeyVault.formatForDisplay(fresh.pairingCode)
        val opened = manager.attemptDecrypt(fresh.blob, formatted, nowMs + 11_000L)
        assertTrue(opened is PairingDecryptResult.Success)
        val payload = (opened as PairingDecryptResult.Success).payload
        assertEquals("test-key-2", payload.geminiApiKey)
        assertEquals(fresh.lanSharedKeyB64, payload.lanSharedKeyB64)
        assertNull(manager.currentActiveSession(nowMs + 11_000L))
    }

    @Test
    fun lanSyncCryptoRejectsTamperingReplayAndClockSkew() {
        val keyB64 = PairingKeyVault.generateLanSharedKeyB64()
        val nowMs = 1_750_000_000_000L
        val guard = LanReplayGuard()
        val frame = LanSyncCrypto.encryptFrame(
            sharedKeyB64 = keyB64,
            senderDeviceId = "honorpad",
            plaintext = """{"hello":"world"}""",
            nowMs = nowMs,
        )

        // Valid decrypt succeeds
        val ok = LanSyncCrypto.decryptFrame(keyB64, frame, guard, nowMs + 500L)
        assertTrue(ok is LanDecryptOutcome.Verified)
        assertEquals("""{"hello":"world"}""", (ok as LanDecryptOutcome.Verified).plaintext)

        // Exact replay of same nonce must fail
        val replay = LanSyncCrypto.decryptFrame(keyB64, frame, guard, nowMs + 1_000L)
        assertTrue(replay is LanDecryptOutcome.Rejected)
        assertTrue((replay as LanDecryptOutcome.Rejected).isReplayOrSkew)

        // Tampered senderDeviceId (bound into AAD) must fail auth
        val forgedSender = LanSyncCrypto.encryptFrame(keyB64, "phone", "payload", nowMs)
            .copy(senderDeviceId = "evil")
        val tampered = LanSyncCrypto.decryptFrame(keyB64, forgedSender, LanReplayGuard(), nowMs)
        assertTrue(tampered is LanDecryptOutcome.Rejected)
        assertFalse((tampered as LanDecryptOutcome.Rejected).isReplayOrSkew)

        // > 5m clock skew rejected
        val skewedFrame = LanSyncCrypto.encryptFrame(keyB64, "phone", "payload", nowMs)
        val skewed = LanSyncCrypto.decryptFrame(
            keyB64,
            skewedFrame,
            LanReplayGuard(),
            nowMs + LanReplayGuard.MAX_FRAME_SKEW_MS + 10_000L,
        )
        assertTrue(skewed is LanDecryptOutcome.Rejected)
        assertTrue((skewed as LanDecryptOutcome.Rejected).isReplayOrSkew)
    }

    @Test
    fun postMergeDailyCategoryCapClampingIsDeterministicAndIdempotent() {
        val baseTs = ZonedDateTime.parse("2026-06-15T14:00:00+02:00[Africa/Cairo]").toInstant().toEpochMilli()
        val phoneEarn = SyncedTimeBankEntry(
            eventId = "anki_phone_1",
            kind = "ANKI_EARNED",
            deltaMinutes = 20,
            label = "Anki Phone",
            timestampMs = baseTs,
            originDeviceId = "phone",
            category = "ANKI",
            bucket = TimeBankBucket.TODAY,
        )
        val tabletEarn = SyncedTimeBankEntry(
            eventId = "anki_tablet_1",
            kind = "ANKI_EARNED",
            deltaMinutes = 20,
            label = "Anki Tablet",
            timestampMs = baseTs + 5_000L,
            originDeviceId = "tablet",
            category = "ANKI",
            bucket = TimeBankBucket.TODAY,
        )

        val policy = SyncMergeEngine.SyncCategoryCapPolicy(
            capsByCategory = mapOf("ANKI" to 25),
            timezoneId = "Africa/Cairo",
            rolloverHour = 0,
        )
        val merged = SyncMergeEngine.mergeTimeBankEntries(listOf(phoneEarn), listOf(tabletEarn)).first
        val firstPass = SyncMergeEngine.planPostMergeCapClamping(merged, policy)

        assertEquals(1, firstPass.clampEntries.size)
        val clamp = firstPass.clampEntries.first()
        assertEquals("clamp_anki_tablet_1", clamp.eventId)
        assertEquals("CAP_CLAMPED", clamp.kind)
        assertEquals(-15, clamp.deltaMinutes)
        assertEquals(ConflictAuditKind.CAP_CLAMPED, firstPass.auditRecords.first().kind)

        // Running again over already-clamped list must be an exact no-op
        val combined = SyncMergeEngine.mergeTimeBankEntries(merged, firstPass.clampEntries).first
        val secondPass = SyncMergeEngine.planPostMergeCapClamping(combined, policy)
        assertTrue(secondPass.clampEntries.isEmpty())

        // Verify TimeBankEngine computes exact 25m balance & category sum after clamp
        val featureEntries = combined.map {
            TimeBankEntry(
                eventId = it.eventId,
                kind = TimeBankEventKind.valueOf(it.kind),
                deltaMinutes = it.deltaMinutes,
                goldDelta = it.goldDelta,
                xpDelta = it.xpDelta,
                label = it.label,
                sourceRef = it.sourceRef,
                timestampMs = it.timestampMs,
                category = it.category,
                bucket = it.bucket,
            )
        }
        val rules = TimeBankRules(dailyCapAnkiMinutes = 25, timezoneId = "Africa/Cairo", rolloverHour = 0)
        assertEquals(25, TimeBankEngine.computeBalance(featureEntries))
        assertEquals(25, TimeBankEngine.computeTodayAvailableMinutes(featureEntries, baseTs + 10_000L, rules))
        assertEquals(
            25,
            TimeBankEngine.computeCategoryEarnedToday(featureEntries, baseTs + 10_000L, rules)[EarnCategory.ANKI],
        )
    }

    @Test
    fun clockTamperAndInflatedUnlockWindowAreClampedAndAudited() {
        val nowMs = 1_750_000_000_000L
        val futureOffset = 30 * 60_000L // 30m in the future (> 5m allowed skew)
        val tamperedLock = LockdownSyncState(
            mode = SyncLockdownMode.BUM_TIME_ACTIVE,
            sessionId = "s_hack",
            startedAtEpochMs = nowMs + futureOffset,
            // Also inflated to 180 minutes even though grantedMinutes == 10!
            endsAtEpochMs = nowMs + futureOffset + 180 * 60_000L,
            activeTier = LogicalLockTier.TIER_1,
            grantedMinutes = 10,
            version = SyncVersion(lamportClock = 9L, updatedAtMs = nowMs + futureOffset, originDeviceId = "pad"),
        )
        val rawEnvelope = SyncDeltaEnvelope(
            originDeviceId = "pad",
            originDeviceLabel = "Tablet",
            lamportClock = 9L,
            createdAtMs = nowMs + futureOffset,
            lockdownState = tamperedLock,
            sharedPrefsSnapshot = mapOf(
                "theme_preset" to "PAPER",
                "lan_shared_key_b64" to "secret",
                "pairing_code" to "ABCD2345",
                "vault_secret" to "leak",
            ),
        )

        val sanitized = SyncMergeEngine.sanitizeIncomingEnvelope(rawEnvelope, nowMs = nowMs)
        val cleanLock = requireNotNull(sanitized.envelope.lockdownState)
        assertEquals(nowMs, cleanLock.startedAtEpochMs)
        assertEquals(nowMs + 10 * 60_000L, cleanLock.endsAtEpochMs)
        assertEquals(nowMs, cleanLock.version.updatedAtMs)
        assertEquals(setOf("theme_preset"), sanitized.envelope.sharedPrefsSnapshot.keys)
        assertTrue(sanitized.auditRecords.any { it.kind == ConflictAuditKind.CLOCK_SKEW_CLAMPED })
        assertTrue(sanitized.auditRecords.any { it.kind == ConflictAuditKind.WINDOW_CLAMPED })
    }

    @Test
    fun emergencyOverrideCooldownAndAppearanceStateConvergeCrossDevice() {
        val tOverride = 1_750_000_000_000L
        val mergedEvents = listOf(
            SyncedTimeBankEntry(
                eventId = "emg_1",
                kind = "EMERGENCY_OVERRIDE",
                deltaMinutes = -10,
                label = "Emergency Override",
                timestampMs = tOverride,
                originDeviceId = "phone",
            ),
        )
        val lastOverride = SyncMergeEngine.maxEmergencyOverrideTimestamp(mergedEvents)
        assertEquals(tOverride, lastOverride)
        val rules = TimeBankRules(emergencyOverrideCooldownMinutes = 120)
        assertFalse(TimeBankEngine.canTriggerEmergencyOverride(lastOverride, tOverride + 30 * 60_000L, rules))
        assertTrue(TimeBankEngine.canTriggerEmergencyOverride(lastOverride, tOverride + 121 * 60_000L, rules))

        val olderTheme = SyncedAppearanceState(
            themePreset = "PAPER",
            polarity = "LIGHT",
            version = SyncVersion(lamportClock = 4L, updatedAtMs = tOverride, originDeviceId = "phone"),
        )
        val newerTheme = SyncedAppearanceState(
            themePreset = "AMOLED_INK",
            polarity = "DARK",
            amoledInk = true,
            version = SyncVersion(lamportClock = 5L, updatedAtMs = tOverride + 2_000L, originDeviceId = "tablet"),
        )
        val (winner, changed) = SyncMergeEngine.mergeAppearanceState(olderTheme, newerTheme)
        assertTrue(changed)
        assertEquals("AMOLED_INK", winner?.themePreset)
        assertTrue(winner?.amoledInk == true)
    }

    @Test
    fun carryoversRebootBootCountZeroBankEmergencyAndAnki4AmRollover() {
        // Carryover 3: SettingsChangeDelay reboot safety via bootCount even when elapsed >= queuedElapsed
        val queued = SettingsChangeDelayEngine.enqueueLooserChange(
            pending = emptyList(),
            settingKey = "daily_cap_anki",
            label = "Raise Anki cap",
            newValueJson = "60",
            delaySeconds = 600,
            nowElapsedMs = 50_000L,
            nowWallMs = 1_750_000_000_000L,
            bootCount = 12,
        ).first
        val afterRebootWithHighUptime = SettingsChangeDelayEngine.reconcileOnClock(
            pending = queued,
            nowElapsedMs = 999_999L,
            currentBootCount = 13,
        )
        assertEquals(13, afterRebootWithHighUptime.first().queuedBootCount)
        assertEquals(600_000L, afterRebootWithHighUptime.first().remainingMsAt(999_999L))
        assertFalse(afterRebootWithHighUptime.first().isReadyToApplyAt(999_999L))

        // Carryover 2: Emergency Override -10m on 0m banked clamps cleanly to 0m and sweeps skip <= 0
        val rules = TimeBankRules(timezoneId = "Africa/Cairo", rolloverHour = 0)
        val day1Ts = ZonedDateTime.parse("2026-06-14T15:00:00+02:00[Africa/Cairo]").toInstant().toEpochMilli()
        val day2Ts = ZonedDateTime.parse("2026-06-15T10:00:00+02:00[Africa/Cairo]").toInstant().toEpochMilli()
        val emgPenaltyOnly = listOf(
            TimeBankEntry(
                eventId = "emg_zero_bank",
                kind = TimeBankEventKind.EMERGENCY_OVERRIDE,
                deltaMinutes = -10,
                label = "Emergency Override (-10m)",
                timestampMs = day1Ts,
            ),
        )
        assertEquals(0, TimeBankEngine.computeBalance(emgPenaltyOnly))
        assertEquals(0, TimeBankEngine.computeTodayAvailableMinutes(emgPenaltyOnly, day1Ts + 1_000L, rules))
        assertTrue(TimeBankEngine.planMidnightRolloverSweeps(emgPenaltyOnly, day2Ts, rules).isEmpty())

        // Carryover 4: Anki 4:00 AM rollover boundary shares logical day across midnight (Thu 23:00 vs Fri 00:15)
        val thu2300 = ZonedDateTime.parse("2026-06-18T23:00:00+02:00[Africa/Cairo]").toInstant().toEpochMilli()
        val fri0015 = ZonedDateTime.parse("2026-06-19T00:15:00+02:00[Africa/Cairo]").toInstant().toEpochMilli()
        val ankiPrefs = AnkiPrefsState(
            trackedDeckIds = setOf(1L),
            dailyTarget = 20,
            rolloverHour = 4,
            timezoneId = "Africa/Cairo",
        )
        val decks = listOf(AnkiDeckInfo(1L, "Pharm", 0, 0, 0, nonSuspendedCount = 100))
        val snapThu = AnkiVerifierEngine.evaluateTwoStage(thu2300, ankiPrefs, decks, reviewedTodayUniqueNotes = 25)
        val snapFri0015 = AnkiVerifierEngine.evaluateTwoStage(fri0015, ankiPrefs, decks, reviewedTodayUniqueNotes = 25)
        assertEquals("2026-06-18", snapThu.logicalDayKey)
        assertEquals(snapThu.logicalDayKey, snapFri0015.logicalDayKey)
        assertEquals(snapThu.stage1.eventId, snapFri0015.stage1.eventId)
        assertEquals(snapThu.stage2.eventId, snapFri0015.stage2.eventId)
    }
}

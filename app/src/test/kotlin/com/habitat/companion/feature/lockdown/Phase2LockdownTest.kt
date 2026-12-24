package com.habitat.companion.feature.lockdown

import com.habitat.companion.feature.anki.AnkiDeckInfo
import com.habitat.companion.feature.anki.AnkiPrefsState
import com.habitat.companion.feature.anki.AnkiVerifierEngine
import com.habitat.companion.feature.proofs.EndOfUnitBlockEngine
import com.habitat.companion.feature.proofs.EndOfUnitBlockState
import com.habitat.companion.feature.proofs.EndOfUnitProofMode
import com.habitat.companion.feature.proofs.GeminiProofVerifier
import com.habitat.companion.feature.tasks.ScheduleImportCategory
import com.habitat.companion.feature.tasks.ScheduleImportEngine
import com.habitat.companion.feature.tasks.ScheduleImportParseResult
import com.habitat.companion.feature.tasks.TaskItemSource
import com.habitat.companion.feature.tasks.UnifiedTaskItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class Phase2LockdownTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    private val defaultRules = TimeBankRules()

    @Test
    fun midnightRollover_sweepsUnusedIntoPiggyBankIdempotentlyWithoutDoubleCounting() {
        val dec22Morning = ZonedDateTime.of(2026, 12, 22, 10, 0, 0, 0, cairo).toInstant().toEpochMilli()
        val dec22Evening = ZonedDateTime.of(2026, 12, 22, 21, 0, 0, 0, cairo).toInstant().toEpochMilli()
        val dec23AfterMidnight = ZonedDateTime.of(2026, 12, 23, 0, 5, 0, 0, cairo).toInstant().toEpochMilli()

        val initial = listOf(
            TimeBankEntry("ev_earn_1", TimeBankEventKind.FOCUS_EARNED, 30, label = "Study", timestampMs = dec22Morning, category = EarnCategory.FOCUS.name),
            TimeBankEntry("ev_spend_1", TimeBankEventKind.BUM_TIME_SPENT, -10, label = "Break", timestampMs = dec22Evening),
            TimeBankEntry("ev_today_1", TimeBankEventKind.AI_PROOF_EARNED, 12, label = "Today Proof", timestampMs = dec23AfterMidnight, category = EarnCategory.LAB.name),
        )

        val sweeps = TimeBankEngine.planMidnightRolloverSweeps(initial, dec23AfterMidnight, defaultRules)
        assertEquals(1, sweeps.size)
        assertEquals("rollover_2026-12-22", sweeps.first().eventId)
        assertEquals(20, sweeps.first().deltaMinutes)
        assertEquals(TimeBankBucket.PIGGY_BANK, sweeps.first().bucket)

        val merged = TimeBankEngine.dedupeEvents(initial + sweeps)
        assertEquals(32, TimeBankEngine.computeBalance(merged))
        assertEquals(12, TimeBankEngine.computeTodayAvailableMinutes(merged, dec23AfterMidnight, defaultRules))
        assertEquals(20, TimeBankEngine.computePiggyBankMinutes(merged))

        // Re-running on another device or next resume produces zero duplicate sweeps
        val secondPass = TimeBankEngine.planMidnightRolloverSweeps(merged, dec23AfterMidnight + 60_000L, defaultRules)
        assertTrue(secondPass.isEmpty())
    }

    @Test
    fun weekendPiggyBank_enforcesFriSatEgyptDefaultAndSatSunPreset() {
        val wednesday = ZonedDateTime.of(2026, 12, 23, 14, 0, 0, 0, cairo).toInstant().toEpochMilli()
        val friday = ZonedDateTime.of(2026, 12, 25, 14, 0, 0, 0, cairo).toInstant().toEpochMilli()
        val sunday = ZonedDateTime.of(2026, 12, 27, 14, 0, 0, 0, cairo).toInstant().toEpochMilli()

        assertFalse(TimeBankEngine.isWeekendDay(wednesday, defaultRules))
        assertTrue(TimeBankEngine.isWeekendDay(friday, defaultRules))
        assertFalse(TimeBankEngine.isWeekendDay(sunday, defaultRules))

        val satSunRules = defaultRules.copy(weekendPreset = WeekendPreset.SAT_SUN)
        assertFalse(TimeBankEngine.isWeekendDay(friday, satSunRules))
        assertTrue(TimeBankEngine.isWeekendDay(sunday, satSunRules))
    }

    @Test
    fun activeWindowCrossingMidnight_detectsRolloverForForcedRelock() {
        val beforeMidnight = ZonedDateTime.of(2026, 12, 22, 23, 55, 0, 0, cairo).toInstant().toEpochMilli()
        val afterMidnight = ZonedDateTime.of(2026, 12, 23, 0, 1, 0, 0, cairo).toInstant().toEpochMilli()
        val window = ActiveBumWindow(
            sessionId = "bum_night",
            startedAtMs = beforeMidnight,
            endsAtMs = beforeMidnight + 20 * 60_000L,
            grantedMinutes = 20,
        )
        assertFalse(TimeBankEngine.didWindowCrossRollover(window, beforeMidnight + 60_000L, defaultRules))
        assertTrue(TimeBankEngine.didWindowCrossRollover(window, afterMidnight, defaultRules))
    }

    @Test
    fun rolloverMismatch_habitatMidnightVsAnkiFourAm() {
        val atTwoThirtyAm = ZonedDateTime.of(2026, 12, 23, 2, 30, 0, 0, cairo).toInstant().toEpochMilli()
        assertEquals("2026-12-23", TimeBankEngine.logicalDayKey(atTwoThirtyAm, "Africa/Cairo", rolloverHour = 0))
        assertEquals("2026-12-22", AnkiVerifierEngine.logicalAnkiDayKey(atTwoThirtyAm, "Africa/Cairo", rolloverHour = 4))
    }

    @Test
    fun dailyCategoryCaps_clampExtraBumTimeToZeroWhilePreservingTagDerivation() {
        val now = ZonedDateTime.of(2026, 12, 23, 15, 0, 0, 0, cairo).toInstant().toEpochMilli()
        val events = listOf(
            TimeBankEntry("p1", TimeBankEventKind.AI_PROOF_EARNED, 25, label = "Lab 1", timestampMs = now, category = EarnCategory.LAB.name),
            TimeBankEntry("p2", TimeBankEventKind.AI_PROOF_EARNED, 18, label = "Lec 1", timestampMs = now + 1000L, category = EarnCategory.LECTURE.name),
        )
        val todayTotals = TimeBankEngine.computeCategoryEarnedToday(events, now, defaultRules)
        assertEquals(25, todayTotals[EarnCategory.LAB])
        assertEquals(18, todayTotals[EarnCategory.LECTURE])

        // LAB default cap = 30m -> requesting 15m clamps to 5m; next request clamps to 0m
        assertEquals(5, TimeBankEngine.clampEarnByDailyCap(EarnCategory.LAB, 15, 25, defaultRules))
        assertEquals(0, TimeBankEngine.clampEarnByDailyCap(EarnCategory.LAB, 15, 30, defaultRules))
        // LECTURE default cap = 20m -> requesting 10m clamps to 2m
        assertEquals(2, TimeBankEngine.clampEarnByDailyCap(EarnCategory.LECTURE, 10, 18, defaultRules))

        val taggedLab = UnifiedTaskItem(id = "t1", source = TaskItemSource.LOCAL, title = "Session", notes = "[CAT:LAB] Bench prep")
        val keywordLec = UnifiedTaskItem(id = "t2", source = TaskItemSource.LOCAL, title = "Renal Lecture 4", notes = "")
        val taggedExam = UnifiedTaskItem(id = "t3", source = TaskItemSource.LOCAL, title = "OSCE", notes = "[CAT:EXAM] Final")
        assertEquals(EarnCategory.LAB, taggedLab.earnCategory)
        assertEquals(EarnCategory.LECTURE, keywordLec.earnCategory)
        assertEquals(EarnCategory.TASK, taggedExam.earnCategory)
    }

    @Test
    fun settingsChangeDelay_enforcesMonotonicClockRebootSafetyAndStricterCancellation() {
        val boot0Elapsed = 100_000L
        val (queuedList, pending) = SettingsChangeDelayEngine.enqueueLooserChange(
            pending = emptyList(),
            settingKey = "dailyCapLabMinutes",
            label = "Raise LAB cap 30m -> 45m",
            newValueJson = "45",
            delaySeconds = 600,
            nowElapsedMs = boot0Elapsed,
            nowWallMs = 1_700_000_000_000L,
        )
        assertFalse(pending.isReadyToApplyAt(boot0Elapsed + 599_000L))
        assertEquals(1_000L, pending.remainingMsAt(boot0Elapsed + 599_000L))
        assertTrue(pending.isReadyToApplyAt(boot0Elapsed + 600_000L))

        // Device reboots: elapsedRealtime drops below queuedAtElapsedMs -> restarts conservative wait
        val rebooted = SettingsChangeDelayEngine.reconcileOnClock(queuedList, nowElapsedMs = 5_000L).single()
        assertFalse(rebooted.isReadyToApplyAt(5_000L))
        assertTrue(rebooted.remainingMsAt(5_000L) >= 600_000L)

        // Applying a stricter change immediately cancels pending weaker change for the same key
        assertEquals(SettingsChangeDirection.STRICTER, SettingsChangeDelayEngine.classifyNumeric(30, 20, higherIsStricter = false))
        assertEquals(SettingsChangeDirection.LOOSER, SettingsChangeDelayEngine.classifyNumeric(30, 45, higherIsStricter = false))
        val (afterCancel, cancelledCount) = SettingsChangeDelayEngine.cancelPendingForKey(queuedList, "dailyCapLabMinutes")
        assertEquals(1, cancelledCount)
        assertTrue(afterCancel.isEmpty())
    }

    @Test
    fun ankiTwoStage_awardsStage1AndStage2IndependentlyAndRejectsEmptyDecks() {
        val now = ZonedDateTime.of(2026, 12, 23, 18, 0, 0, 0, cairo).toInstant().toEpochMilli()
        val prefs = AnkiPrefsState(trackedDeckIds = setOf(1L), dailyTarget = 40, bumMinutesPerDailyTarget = 15, bumMinutesPerStage2Clear = 10)
        val deckWithDue = listOf(AnkiDeckInfo(1L, "Physiology", learnCount = 0, reviewCount = 5, newCount = 0, nonSuspendedCount = 100))
        val clearedDeck = listOf(AnkiDeckInfo(1L, "Physiology", learnCount = 0, reviewCount = 0, newCount = 0, nonSuspendedCount = 100))
        val emptyDeck = listOf(AnkiDeckInfo(1L, "Empty", learnCount = 0, reviewCount = 0, newCount = 0, nonSuspendedCount = 0))

        val s1Only = AnkiVerifierEngine.evaluateTwoStage(now, prefs, deckWithDue, reviewedTodayUniqueNotes = 45)
        assertTrue(s1Only.stage1.met)
        assertEquals("anki_daily_2026-12-23", s1Only.stage1.eventId)
        assertEquals(15, s1Only.stage1.rewardMinutes)
        assertFalse(s1Only.stage2.met)
        assertTrue(s1Only.reviewedCountFootnote.contains("rated:1", ignoreCase = true))

        val bothStages = AnkiVerifierEngine.evaluateTwoStage(now, prefs, clearedDeck, reviewedTodayUniqueNotes = 50)
        assertTrue(bothStages.stage1.met)
        assertTrue(bothStages.stage2.met)
        assertEquals("anki_clear_2026-12-23", bothStages.stage2.eventId)
        assertEquals(10, bothStages.stage2.rewardMinutes)

        val rejectedEmpty = AnkiVerifierEngine.evaluateTwoStage(now, prefs, emptyDeck, reviewedTodayUniqueNotes = 50)
        assertFalse(rejectedEmpty.stage1.met)
        assertFalse(rejectedEmpty.stage2.met)
    }

    @Test
    fun endOfUnitBlockAndMcqVerdictParsing_extractQuestionsAndScoreWhileKeepingPoseStrict() {
        val block = EndOfUnitBlockState(
            blockId = "eou_abc123",
            title = "Renal 40 MCQs",
            category = EarnCategory.TASK.name,
            proofMode = EndOfUnitProofMode.MCQ_SUMMARY,
        )
        val prompt = EndOfUnitBlockEngine.buildVerificationTaskLabel(block)
        assertTrue(prompt.contains("questions_answered"))
        assertTrue(prompt.contains("score_text"))

        val okJson = """{"verified":true,"confidence":0.92,"challenge_matched":true,"task_matched":true,"detected_finger_count":2,"questions_answered":40,"score_text":"34/40 (85%)","reason":"Finished summary and two fingers clear","retry_tip":""}"""
        val ok = GeminiProofVerifier.parseVerdictJson("gemini-2.5-flash-lite", okJson, expectedFingerCount = 2)
        assertTrue(ok is GeminiProofVerifier.Verdict.Verified)
        val verified = ok as GeminiProofVerifier.Verdict.Verified
        assertEquals(40, verified.questionsAnswered)
        assertEquals("34/40 (85%)", verified.scoreText)

        // Strict pose enforcement fails when finger count mismatches, unless explicitly disabled
        val badFinger = GeminiProofVerifier.parseVerdictJson("gemini-2.5-flash-lite", okJson, expectedFingerCount = 4, requireChallengePose = true)
        assertTrue(badFinger is GeminiProofVerifier.Verdict.Rejected)
    }

    @Test
    fun scheduleImport_validatesSchemaTagsCategoriesAndRejectsMalformedJson() {
        val validJson = """
            {"items":[
              {"title":"Pathology Wet Lab","category":"LAB","date":"2026-12-24","startTime":"09:00","endTime":"11:00","durationMinutes":120,"notes":"Hall B"},
              {"title":"Cardio Lecture 5","category":"LECTURE","date":"2026-12-24","startTime":"12:00","durationMinutes":60}
            ]}
        """.trimIndent()
        val okRes = ScheduleImportEngine.parseScheduleJson(validJson)
        assertTrue(okRes is ScheduleImportParseResult.Ok)
        val items = (okRes as ScheduleImportParseResult.Ok).items
        assertEquals(2, items.size)
        assertEquals(EarnCategory.LAB, items[0].category.toEarnCategory())
        assertEquals(EarnCategory.LECTURE, items[1].category.toEarnCategory())
        val task = items[0].toUnifiedTaskItem()
        assertTrue(task.notes.startsWith("[CAT:LAB]"))
        assertEquals(EarnCategory.LAB, task.earnCategory)

        val badCat = """{"items":[{"title":"Bad","category":"PARTY","date":"2026-12-24","durationMinutes":30}]}"""
        assertTrue(ScheduleImportEngine.parseScheduleJson(badCat) is ScheduleImportParseResult.Error)

        val badDate = """{"items":[{"title":"Bad Date","category":"STUDY","date":"24-12-2026","durationMinutes":30}]}"""
        assertTrue(ScheduleImportEngine.parseScheduleJson(badDate) is ScheduleImportParseResult.Error)

        assertTrue(ScheduleImportEngine.parseScheduleJson("not json") is ScheduleImportParseResult.Error)
    }
}

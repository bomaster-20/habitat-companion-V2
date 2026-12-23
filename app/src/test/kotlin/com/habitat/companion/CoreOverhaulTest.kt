package com.habitat.companion

import com.habitat.companion.core.shizuku.ShizukuSnapshot
import com.habitat.companion.core.shizuku.ShizukuStatus
import com.habitat.companion.curbox.PillTone
import com.habitat.companion.curbox.SystemApiHub
import com.habitat.companion.curbox.SystemApiSnapshot
import com.habitat.companion.data.AgendaRepository
import com.habitat.companion.data.AgendaTimelineBucket
import com.habitat.companion.data.GeminiProofVerifier
import com.habitat.companion.data.ProofChallengeGenerator
import com.habitat.companion.ui.state.AgendaFilterMode
import com.habitat.companion.ui.state.CalendarEventItem
import com.habitat.companion.ui.state.CalendarRole
import com.habitat.companion.ui.state.CurboxConnectionState
import com.habitat.companion.ui.state.CurboxShizukuState
import com.habitat.companion.ui.state.ProofVerificationState
import com.habitat.companion.ui.state.TaskItemSource
import com.habitat.companion.ui.state.UnifiedTaskItem
import com.habitat.companion.ui.state.UnifiedTaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import kotlin.random.Random

class CoreOverhaulTest {

    // --- ProofChallengeGenerator ---

    @Test
    fun `proof challenge generator enforces strict 2 reroll cap`() {
        val gen = ProofChallengeGenerator(rng = Random(42))
        val initial = gen.startChallenge()
        assertEquals(0, initial.rerollsUsed)
        assertEquals(2, initial.rerollsRemaining)
        assertTrue(initial.canReroll)
        assertTrue(initial.formattedDirective.contains(initial.nonce))

        val r1 = gen.reroll(initial)
        assertEquals(1, r1.rerollsUsed)
        assertEquals(1, r1.rerollsRemaining)
        assertTrue(r1.canReroll)
        assertTrue(r1.prompt != initial.prompt)

        val r2 = gen.reroll(r1)
        assertEquals(2, r2.rerollsUsed)
        assertEquals(0, r2.rerollsRemaining)
        assertFalse(r2.canReroll)
        assertTrue(r2.prompt != r1.prompt)

        // Third reroll MUST return unchanged challenge
        val r3 = gen.reroll(r2)
        assertEquals(r2, r3)
        assertEquals(0, r3.rerollsRemaining)
    }

    // --- GeminiProofVerifier ---

    @Test
    fun `gemini request json enforces strict response schema and inline jpeg`() {
        val raw = GeminiProofVerifier.buildGenerateContentRequestJson(
            taskTitle = "Review Cardiology Notes",
            challengePrompt = "Hold up 3 fingers [ref #AB12]",
            base64Jpeg = "QUJD",
        )
        assertTrue(raw.contains("\"responseMimeType\":\"application/json\""))
        assertTrue(raw.contains("\"challenge_matched\""))
        assertTrue(raw.contains("\"task_matched\""))
        assertTrue(raw.contains("\"verified\""))
        assertTrue(raw.contains("\"confidence\""))
        assertTrue(raw.contains("\"reason\""))
        assertTrue(raw.contains("\"mime_type\":\"image/jpeg\""))
        assertTrue(raw.contains("\"data\":\"QUJD\""))
        assertTrue(raw.contains("Review Cardiology Notes"))
        assertTrue(raw.contains("AB12"))
    }

    @Test
    fun `gemini models parser filters generateContent and prioritizes flash models`() {
        val payload = """
            {
              "models": [
                {"name": "models/text-embedding-004", "displayName": "Embedding", "supportedGenerationMethods": ["embedContent"]},
                {"name": "models/gemini-2.5-pro", "displayName": "Gemini 2.5 Pro", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-2.0-flash-lite", "displayName": "Flash Lite", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-2.5-flash", "displayName": "Gemini 2.5 Flash", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-2.5-flash-tts", "displayName": "TTS", "supportedGenerationMethods": ["generateContent"]}
              ]
            }
        """.trimIndent()
        val models = GeminiProofVerifier.parseModelsJson(payload)
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.0-flash-lite", "gemini-2.5-pro"), models.map { it.id })
    }

    @Test
    fun `gemini verdict parser verifies only when verified challenge and task all match`() {
        val okJson = """{"verified":true,"confidence":1.4,"challenge_matched":true,"task_matched":true,"reason":"3 fingers clearly visible next to notes."}"""
        val ok = GeminiProofVerifier.parseVerdictJson("gemini-2.5-flash", okJson)
        assertTrue(ok is GeminiProofVerifier.Verdict.Verified)
        val verified = ok as GeminiProofVerifier.Verdict.Verified
        assertEquals(1.0f, verified.confidence, 0.001f)
        assertTrue(verified.reason.contains("3 fingers"))

        // If challenge_matched is false, MUST be Rejected even if model says verified=true
        val mismatchJson = """```json
            {"verified":true,"confidence":0.8,"challenge_matched":false,"task_matched":true,"reason":"Wrong finger count."}
            ```""".trimIndent()
        val rej = GeminiProofVerifier.parseVerdictJson("gemini-2.5-flash", mismatchJson)
        assertTrue(rej is GeminiProofVerifier.Verdict.Rejected)
        assertFalse((rej as GeminiProofVerifier.Verdict.Rejected).challengeMatched)
    }

    @Test
    fun `gemini verdict parser handles malformed and missing fields as retryable errors`() {
        val malformed = GeminiProofVerifier.parseVerdictJson("gemini-2.5-flash", "{not-json")
        assertTrue(malformed is GeminiProofVerifier.Verdict.RetryableError)

        val missingFlag = GeminiProofVerifier.parseVerdictJson("gemini-2.5-flash", """{"confidence":0.9,"reason":"hi"}""")
        assertTrue(missingFlag is GeminiProofVerifier.Verdict.RetryableError)

        val envelope = """{"candidates":[{"content":{"parts":[{"text":"{\"verified\":true,\"confidence\":0.92,\"challenge_matched\":true,\"task_matched\":true,\"reason\":\"ok\"}"}]}}]}"""
        val extracted = GeminiProofVerifier.extractCandidateText(envelope)
        assertTrue(GeminiProofVerifier.parseVerdictJson("gemini-2.5-flash", extracted) is GeminiProofVerifier.Verdict.Verified)
    }

    // --- Proof-Gated Done ---

    @Test
    fun `proof gated tasks only allow completion reward when AI_VERIFIED`() {
        val base = UnifiedTaskItem(
            id = "t_proof",
            source = TaskItemSource.LOCAL,
            title = "Complete anatomy chapter",
            proofRequired = true,
        )
        assertFalse(AgendaRepository.canCompleteTaskForReward(base.copy(proofVerificationState = ProofVerificationState.NONE)))
        assertFalse(AgendaRepository.canCompleteTaskForReward(base.copy(proofVerificationState = ProofVerificationState.LOCAL_HASH_ONLY)))
        assertFalse(AgendaRepository.canCompleteTaskForReward(base.copy(proofVerificationState = ProofVerificationState.PENDING_AI)))
        assertFalse(AgendaRepository.canCompleteTaskForReward(base.copy(proofVerificationState = ProofVerificationState.REJECTED)))
        assertTrue(AgendaRepository.canCompleteTaskForReward(base.copy(proofVerificationState = ProofVerificationState.AI_VERIFIED)))

        // Non-proof-required task can complete freely
        val normal = base.copy(proofRequired = false, proofVerificationState = ProofVerificationState.NONE)
        assertTrue(AgendaRepository.canCompleteTaskForReward(normal))
        assertTrue(normal.canCompleteForReward)
    }

    // --- AgendaRepository ---

    @Test
    fun `agenda repository merges without duplicating pinned calendar events and filters modes`() {
        val calPinned = CalendarEventItem(
            id = "ev1",
            title = "Biochemistry Lab",
            calendarId = "cal1",
            timeLabel = "Today 14:00",
            durationMinutes = 60,
            role = CalendarRole.DEEP_STUDY,
            startMs = 1_000L,
        )
        val calFree = CalendarEventItem(
            id = "ev2",
            title = "Study Hall",
            calendarId = "cal1",
            timeLabel = "Today 16:00",
            durationMinutes = 45,
            role = CalendarRole.DEEP_STUDY,
            startMs = 2_000L,
        )
        val pinnedTask = UnifiedTaskItem(
            id = "calev_ev1",
            source = TaskItemSource.CALENDAR_EVENT,
            externalId = "ev1",
            title = "Biochemistry Lab",
            includedInHabitat = true,
        )
        val googleTask = UnifiedTaskItem(
            id = "gt_1",
            source = TaskItemSource.GOOGLE_TASK,
            title = "Flashcards",
            includedInHabitat = true,
        )
        val localTask = UnifiedTaskItem(
            id = "local_1",
            source = TaskItemSource.LOCAL,
            title = "Optional Reading",
            includedInHabitat = false,
        )

        val merged = AgendaRepository.mergeAgendaEntries(
            tasks = listOf(pinnedTask, googleTask, localTask),
            calendarEvents = listOf(calPinned, calFree),
        )
        assertEquals(4, merged.size) // ev1 deduplicated into pinnedTask
        assertEquals(1, merged.count { it.title == "Biochemistry Lab" })

        val onlyTasks = AgendaRepository.filterAgendaEntries(merged, AgendaFilterMode.TASKS)
        assertEquals(2, onlyTasks.size)
        assertEquals(2, AgendaRepository.filterAgendaEntries(merged, AgendaFilterMode.EVENTS).size)
        assertEquals(2, AgendaRepository.filterAgendaEntries(merged, AgendaFilterMode.ALL, includedOnly = true).size)
    }

    @Test
    fun `agenda timeline groups entries into today tomorrow upcoming and anytime`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val todayTs = now + 2 * 3_600_000L
        val tomorrowTs = now + 26 * 3_600_000L
        val upcomingTs = now + 5 * 86_400_000L

        val entries = AgendaRepository.mergeAgendaEntries(
            tasks = listOf(
                UnifiedTaskItem(id = "a", source = TaskItemSource.LOCAL, title = "Today item", dueMs = todayTs),
                UnifiedTaskItem(id = "b", source = TaskItemSource.LOCAL, title = "Tomorrow item", dueMs = tomorrowTs),
                UnifiedTaskItem(id = "c", source = TaskItemSource.LOCAL, title = "Next week item", dueMs = upcomingTs),
                UnifiedTaskItem(id = "d", source = TaskItemSource.LOCAL, title = "No due date", dueMs = null),
            ),
            calendarEvents = emptyList(),
        )
        val groups = AgendaRepository.groupAgendaTimeline(entries, nowMs = now)
        assertEquals(
            listOf(
                AgendaTimelineBucket.TODAY,
                AgendaTimelineBucket.TOMORROW,
                AgendaTimelineBucket.UPCOMING,
                AgendaTimelineBucket.ANYTIME,
            ),
            groups.map { it.bucket },
        )
    }

    // --- SystemApiHub ---

    @Test
    fun `system api hub pill state drives curbox and shizuku independently`() {
        val offlinePill = SystemApiHub.computePillState(
            SystemApiSnapshot(
                connectionState = CurboxConnectionState.DISCONNECTED,
                shizukuSnapshot = ShizukuSnapshot(status = ShizukuStatus.STOPPED, packageInstalled = true),
                shizukuAppInstalled = true,
            ),
        )
        assertEquals(PillTone.OFFLINE, offlinePill.curboxTone)
        assertEquals(PillTone.OFFLINE, offlinePill.shizukuTone)
        assertEquals("SZ", offlinePill.shizukuShortLabel)

        val permPill = SystemApiHub.computePillState(
            SystemApiSnapshot(connectionState = CurboxConnectionState.PERMISSION_NEEDED),
        )
        assertEquals(PillTone.WARN, permPill.curboxTone)
        assertEquals("CB!", permPill.curboxShortLabel)

        val okPill = SystemApiHub.computePillState(
            SystemApiSnapshot(
                connectionState = CurboxConnectionState.CONNECTED_V7,
                apiVersion = 7,
                shizukuSnapshot = ShizukuSnapshot(
                    status = ShizukuStatus.READY,
                    packageInstalled = true,
                    binderAlive = true,
                    uid = 2000,
                ),
            ),
        )
        assertEquals(PillTone.OK, okPill.curboxTone)
        assertEquals(PillTone.OK, okPill.shizukuTone)

        val warnSzPill = SystemApiHub.computePillState(
            SystemApiSnapshot(
                connectionState = CurboxConnectionState.CONNECTED_V7,
                apiVersion = 7,
                shizukuSnapshot = ShizukuSnapshot(
                    status = ShizukuStatus.NEEDS_PERMISSION,
                    packageInstalled = true,
                    binderAlive = true,
                ),
            ),
        )
        assertEquals(PillTone.OK, warnSzPill.curboxTone)
        assertEquals(PillTone.WARN, warnSzPill.shizukuTone)
        assertEquals("SZ!", warnSzPill.shizukuShortLabel)
    }

    @Test
    fun `system api hub auto-bind respects cooldown and records live listener pushes`() {
        var now = 10_000L
        var connects = 0
        val hub = SystemApiHub(
            onRequestConnect = { connects += 1 },
            clockMs = { now },
        )
        hub.onAppForeground()
        hub.onAppForeground() // within cooldown
        assertEquals(1, connects)

        now += 5_000L
        hub.onAppForeground() // past cooldown
        assertEquals(2, connects)

        hub.recordPushEvent("FOCUS_ACTIVE")
        assertTrue(hub.snapshot.value.listenerActive)
        assertEquals("FOCUS_ACTIVE", hub.snapshot.value.lastPushEvent)
        assertTrue(hub.snapshot.value.recentEvents.first().contains("FOCUS_ACTIVE"))
    }
}

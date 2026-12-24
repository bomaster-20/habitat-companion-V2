package com.habitat.companion.core.ledger

import com.habitat.companion.ledger.*
import com.habitat.companion.core.diag.HabitatDiag
import com.habitat.companion.feature.tasks.AgendaRepository
import com.habitat.companion.feature.tasks.AgendaTimelineBucket
import com.habitat.companion.feature.proofs.GeminiProofVerifier
import com.habitat.companion.feature.tasks.GoogleTasksClient
import com.habitat.companion.feature.proofs.ProofChallengeGenerator
import com.habitat.companion.feature.tasks.CalendarEventItem
import com.habitat.companion.feature.tasks.CalendarRole
import com.habitat.companion.ui.state.CameraXProofCaptureRepository
import com.habitat.companion.ui.state.CornerStyle
import com.habitat.companion.ui.state.DotArtMode
import com.habitat.companion.ui.state.DotShape
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.JsonlLedgerSyncRepository
import com.habitat.companion.feature.tasks.TaskItemSource
import com.habitat.companion.ui.state.ThemeTone
import com.habitat.companion.feature.tasks.UnifiedTaskItem
import com.habitat.companion.feature.tasks.UnifiedTaskStatus
import com.habitat.companion.core.theme.AppThemeRandomizer
import com.habitat.companion.core.theme.CustomHexPalette
import com.habitat.companion.core.theme.ThemeRollSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LedgerOptimizationTest {

    @Test
    fun `google tasks query url includes fields selector updatedMin and pageToken`() {
        val baseUrl = GoogleTasksClient.buildTasksQueryUrl(encodedListId = "list%201")
        assertTrue(baseUrl.contains("fields=${GoogleTasksClient.encodeParam(GoogleTasksClient.FIELDS_TASKS)}"))
        assertFalse(baseUrl.contains("updatedMin="))
        assertFalse(baseUrl.contains("pageToken="))

        val deltaUrl = GoogleTasksClient.buildTasksQueryUrl(
            encodedListId = "list%201",
            updatedMinRfc3339 = "2026-12-22T10:00:00Z",
            pageToken = "next+tok",
        )
        assertTrue(deltaUrl.contains("updatedMin=${GoogleTasksClient.encodeParam("2026-12-22T10:00:00Z")}"))
        assertTrue(deltaUrl.contains("pageToken=${GoogleTasksClient.encodeParam("next+tok")}"))
    }

    @Test
    fun `google tasks rfc3339 parser handles Z offset and invalid input`() {
        val utcMs = GoogleTasksClient.parseRfc3339UtcMs("2026-12-22T12:00:00Z")
        val offsetMs = GoogleTasksClient.parseRfc3339UtcMs("2026-12-22T14:00:00+02:00")
        assertNotNull(utcMs)
        assertEquals(utcMs, offsetMs)

        val fallbackMs = GoogleTasksClient.parseRfc3339UtcMs("2026-12-22T12:00:00")
        assertEquals(utcMs, fallbackMs)

        assertNull(GoogleTasksClient.parseRfc3339UtcMs("not-a-timestamp"))
    }

    @Test
    fun `habitat diag ring buffer caps at 100 entries and formats lazily`() {
        HabitatDiag.clear()
        for (i in 1..125) {
            HabitatDiag.log("TEST", "msg-$i")
        }
        val lines = HabitatDiag.currentLinesReversed()
        assertEquals(100, lines.size)
        assertTrue(lines.first().endsWith("[TEST] msg-125"))
        assertTrue(lines.last().endsWith("[TEST] msg-26"))

        val dump = HabitatDiag.dumpText()
        val dumpLines = dump.split('\n')
        assertEquals(100, dumpLines.size)
        assertTrue(dumpLines.first().endsWith("[TEST] msg-26"))
        assertTrue(dumpLines.last().endsWith("[TEST] msg-125"))
        HabitatDiag.clear()
        assertEquals(0, HabitatDiag.currentLinesReversed().size)
    }

    @Test
    fun `bytesToHex formats lowercase hex with leading zeros`() {
        val bytes = byteArrayOf(0x00, 0x0A, 0x7F.toByte(), 0xFF.toByte())
        assertEquals("000a7fff", CameraXProofCaptureRepository.bytesToHex(bytes))
        assertEquals("", CameraXProofCaptureRepository.bytesToHex(ByteArray(0)))
    }

    @Test
    fun `streaming sha256LinesHex matches joined payload hash`() {
        val lines = listOf(
            "{\"id\":\"1\",\"type\":\"FOCUS\"}",
            "{\"id\":\"2\",\"type\":\"PASS\"}",
            "{\"id\":\"3\",\"type\":\"REWARD\"}",
        )
        assertEquals(
            JsonlLedgerSyncRepository.sha256Hex(lines.joinToString("\n")),
            JsonlLedgerSyncRepository.sha256LinesHex(lines.asSequence()),
        )
        assertEquals(
            JsonlLedgerSyncRepository.sha256Hex(""),
            JsonlLedgerSyncRepository.sha256LinesHex(emptySequence()),
        )
    }

    @Test
    fun `theme code export and import round trip with hoisted regex`() {
        val snapshot = ThemeRollSnapshot(
            seedCode = "#A1B2",
            customPalette = CustomHexPalette(
                seedCode = "#A1B2",
                canvasHex = 0xFF101418L,
                surfaceHex = 0xFF181E24L,
                primaryHex = 0xFF7FD1AEL,
                secondaryHex = 0xFFF0C37BL,
                textHex = 0xFFEFF2F5L,
                isLight = false,
            ),
            tone = ThemeTone.STANDARD,
            cornerStyle = CornerStyle.PIXEL_STEPPED,
            borderWidthDp = 1.5f,
            dotShape = DotShape.PIXEL_SQUARE,
            dotArtMode = DotArtMode.STIPPLE_POINT_CLOUD,
            focusArtworkId = FocusArtworkId.DROWNED_TRENCH,
            isLight = false,
        )
        val encoded = AppThemeRandomizer.exportThemeCode(snapshot)
        val parsed = AppThemeRandomizer.importThemeCode(encoded)
        assertTrue(parsed.isSuccess)
        val decoded = parsed.getOrThrow()
        assertEquals("#A1B2", decoded.seedCode)
        assertEquals(0xFF101418L, decoded.customPalette.canvasHex)
        assertEquals(ThemeTone.STANDARD, decoded.tone)
        assertEquals(CornerStyle.PIXEL_STEPPED, decoded.cornerStyle)
    }

    @Test
    fun `gemini model cache ttl and transient retry policy behave strictly`() {
        val t0 = 1_700_000_000_000L
        assertFalse(GeminiProofVerifier.isModelCacheFresh(0L, t0))
        assertTrue(GeminiProofVerifier.isModelCacheFresh(t0, t0 + 1_000L))
        assertTrue(GeminiProofVerifier.isModelCacheFresh(t0, t0 + (23L * 3_600_000L)))
        assertFalse(GeminiProofVerifier.isModelCacheFresh(t0, t0 + (25L * 3_600_000L)))
        assertFalse(GeminiProofVerifier.isModelCacheFresh(t0 + 5_000L, t0))

        assertTrue(GeminiProofVerifier.shouldRetryTransientHttp(429))
        assertTrue(GeminiProofVerifier.shouldRetryTransientHttp(503))
        assertFalse(GeminiProofVerifier.shouldRetryTransientHttp(400))
        assertFalse(GeminiProofVerifier.shouldRetryTransientHttp(401))
        assertFalse(GeminiProofVerifier.shouldRetryTransientHttp(403))
        assertFalse(GeminiProofVerifier.shouldRetryTransientHttp(404))
    }

    @Test
    fun `extractExpectedFingerCount handles numeric and non-numeric poses`() {
        assertEquals(3, GeminiProofVerifier.extractExpectedFingerCount("Hold up 3 fingers beside your completed work."))
        assertEquals(5, GeminiProofVerifier.extractExpectedFingerCount("Hold up an open palm (5 fingers) above your desk."))
        assertNull(GeminiProofVerifier.extractExpectedFingerCount("Give a thumbs-up next to your open notes."))
        assertNull(GeminiProofVerifier.extractExpectedFingerCount("Place a pen diagonally across your work."))
    }

    @Test
    fun `proof challenge generator skips excluded prompt in O(1) without repeats`() {
        val pool = listOf("alpha", "beta")
        val gen = ProofChallengeGenerator(rng = Random(7), pool = pool)
        val first = gen.startChallenge()
        val second = gen.reroll(first)
        assertNotEquals(first.prompt, second.prompt)
        assertEquals(1, second.rerollsUsed)
        val third = gen.reroll(second)
        assertNotEquals(second.prompt, third.prompt)
        assertEquals(2, third.rerollsUsed)
        assertFalse(third.canReroll)
        assertEquals(third, gen.reroll(third))
    }

    @Test
    fun `agenda merge deduplicates pinned events and groups lazily in bucket order`() {
        val now = 1_700_000_000_000L
        val tasks = listOf(
            UnifiedTaskItem(
                id = "calev_ev1",
                source = TaskItemSource.CALENDAR_EVENT,
                externalId = "ev1",
                title = "Pinned Lecture",
                dueMs = now + 1_000L,
                status = UnifiedTaskStatus.OPEN,
            ),
            UnifiedTaskItem(
                id = "local_done",
                source = TaskItemSource.LOCAL,
                title = "Done Task",
                dueMs = now,
                status = UnifiedTaskStatus.COMPLETED,
            ),
        )
        val events = listOf(
            CalendarEventItem("ev1", "Pinned Lecture", "cal1", "10:00", 60, CalendarRole.MANDATORY_CLASS, startMs = now + 1_000L),
            CalendarEventItem("ev2", "Open Study Block", "cal1", "11:00", 45, CalendarRole.DEEP_STUDY, startMs = now + 2_000L),
        )
        val merged = AgendaRepository.mergeAgendaEntries(tasks, events)
        assertEquals(3, merged.size)
        assertEquals(1, merged.count { it.title == "Pinned Lecture" })
        assertEquals(UnifiedTaskStatus.COMPLETED, merged.last().status)

        val groups = AgendaRepository.groupAgendaTimeline(merged, nowMs = now)
        assertEquals(listOf(AgendaTimelineBucket.TODAY), groups.map { it.bucket })
        assertEquals(3, groups.first().entries.size)
    }
}

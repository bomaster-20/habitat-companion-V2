package com.habitat.companion

import com.habitat.companion.core.sync.DEFAULT_LAN_SYNC_PORT
import com.habitat.companion.core.sync.formatLanPairingQrPayload
import com.habitat.companion.core.sync.formatSyncDeltaMessage
import com.habitat.companion.core.sync.parseManualHostPort
import com.habitat.companion.core.theme.ThemeDisplayMode
import com.habitat.companion.feature.anki.AnkiDeckFilter
import com.habitat.companion.feature.anki.AnkiDeckInfo
import com.habitat.companion.feature.anki.ankiCardCountLabel
import com.habitat.companion.feature.anki.ankiDeckCountLabel
import com.habitat.companion.feature.anki.buildAnkiDeckTree
import com.habitat.companion.feature.anki.filterAnkiDecks
import com.habitat.companion.feature.rpg.BossRigMath
import com.habitat.companion.feature.rpg.resolveCurveLineBudget
import com.habitat.companion.feature.rpg.resolveDotBudget
import com.habitat.companion.feature.settings.formatModesSummarySubtitle
import com.habitat.companion.feature.tasks.CalendarEventTemporalStatus
import com.habitat.companion.feature.tasks.classifyCalendarEventStatus
import com.habitat.companion.feature.tasks.formatRelativeStartLabel
import com.habitat.companion.feature.tasks.maskAccountEmail
import com.habitat.companion.ui.components.clampFocusDurationMinutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Phase 9 JVM unit tests covering:
 * - Sync manual host:port parser, fixed deterministic LAN port, QR payload & receipt copy
 * - BossRig 80/10/10 budgets, breathing sine envelope & damped finite poke dispersion
 * - Anki `::` accordion tree, non-double-counted rollups, filters & pluralization
 * - Calendar temporal status classifier, relative countdown label & email privacy masking
 * - Focus duration clamping (`5..240`) & dynamic `5 · Modes & App Icon` summary subtitle
 */
class Phase9SyncArtAnkiCalendarTest {

    @Test
    fun lanSyncDefaultPortIsDeterministicAndNonEphemeral() {
        assertTrue(DEFAULT_LAN_SYNC_PORT in 1024..65535)
        assertEquals(47821, DEFAULT_LAN_SYNC_PORT)
    }

    @Test
    fun parseManualHostPortHandlesValidAndInvalidInputs() {
        val valid = parseManualHostPort("192.168.1.44:47821")
        assertNotNull(valid)
        assertEquals("192.168.1.44", valid?.host)
        assertEquals(47821, valid?.port)

        val defaultPort = parseManualHostPort("10.0.0.12")
        assertNotNull(defaultPort)
        assertEquals("10.0.0.12", defaultPort?.host)
        assertEquals(DEFAULT_LAN_SYNC_PORT, defaultPort?.port)

        assertNull(parseManualHostPort(""))
        assertNull(parseManualHostPort("192.168.1.44:99999"))
        assertNull(parseManualHostPort("192.168.1.44:0"))
        assertNull(parseManualHostPort(":47821"))
    }

    @Test
    fun qrPayloadAndSyncReceiptMessagesAreReadableAndAccurate() {
        val payload = formatLanPairingQrPayload(
            deviceId = "tab-1",
            deviceName = "Honor Pad 10",
            localIp = "192.168.1.25",
            port = 47821,
            code = "482910",
            ttlSeconds = 300,
        )
        assertTrue(payload.contains("Honor Pad 10"))
        assertTrue(payload.contains("482910"))
        assertTrue(payload.contains("192.168.1.25:47821"))

        val noChange = formatSyncDeltaMessage(
            peerLabel = null,
            pulledFiles = 0,
            pushedFiles = 0,
            mergedTasks = 0,
            mergedTimeBank = 0,
            appearanceChanged = false,
            focusChanged = false,
            lockdownChanged = false,
            photosDownloaded = 0,
            photosUploaded = 0,
            conflictsResolved = 0,
        )
        assertEquals("Up to date — no new changes", noChange)

        val mixed = formatSyncDeltaMessage(
            peerLabel = "Honor Pad 10",
            pulledFiles = 1,
            pushedFiles = 1,
            mergedTasks = 2,
            mergedTimeBank = 1,
            appearanceChanged = true,
            focusChanged = false,
            lockdownChanged = false,
            photosDownloaded = 0,
            photosUploaded = 0,
            conflictsResolved = 0,
        )
        assertTrue(mixed.contains("2 tasks"))
        assertTrue(mixed.contains("1 time entry"))
        assertTrue(mixed.contains("1 theme update"))
        assertTrue(mixed.contains("Sent 1 local change"))
    }

    @Test
    fun bossRigBudgetsAndBreathingAndPokeAreBoundedAndFinite() {
        assertEquals(2_200, resolveDotBudget(180).first)
        assertEquals(4_400, resolveDotBudget(400).first)
        assertEquals(7_600, resolveDotBudget(900).first)
        assertEquals(22, resolveCurveLineBudget(180))
        assertEquals(38, resolveCurveLineBudget(400))
        assertEquals(58, resolveCurveLineBudget(900))

        for (step in 0..40) {
            val scale = BossRigMath.evaluateBreathingScale(
                timeSec = step * 0.25f,
                amplitude = 1f,
                reduceMotion = false,
            )
            assertTrue("scale=$scale must be finite", scale.isFinite())
            assertTrue("scale=$scale must stay subtle", scale in 0.96f..1.04f)
        }
        assertEquals(1f, BossRigMath.evaluateBreathingScale(2.2f, amplitude = 1f, reduceMotion = true), 0.0001f)

        // During impulse, poke displaces smoothly; at settle end returns cleanly to (0, 0)
        val mid = BossRigMath.evaluatePokeDisplacement(
            px = 0.62f,
            py = 0.44f,
            tapX = 0.50f,
            tapY = 0.50f,
            progress = 0.2f,
            intensity = 1f,
        )
        assertTrue(mid.first.isFinite() && mid.second.isFinite())
        assertTrue(abs(mid.first) > 0f || abs(mid.second) > 0f)

        val settled = BossRigMath.evaluatePokeDisplacement(
            px = 0.62f,
            py = 0.44f,
            tapX = 0.50f,
            tapY = 0.50f,
            progress = 1f,
            intensity = 1f,
        )
        assertEquals(0f, settled.first, 0.0001f)
        assertEquals(0f, settled.second, 0.0001f)
    }

    @Test
    fun ankiTreePluralizationAndFiltersWorkWithoutDoubleCounting() {
        assertEquals("0 decks", ankiDeckCountLabel(0))
        assertEquals("1 deck", ankiDeckCountLabel(1))
        assertEquals("9 decks", ankiDeckCountLabel(9))
        assertEquals("1 card", ankiCardCountLabel(1))
        assertEquals("12 cards", ankiCardCountLabel(12))

        val decks = listOf(
            AnkiDeckInfo(1L, "Medicine", learnCount = 99, reviewCount = 99, newCount = 99),
            AnkiDeckInfo(2L, "Medicine::Cardiology", learnCount = 2, reviewCount = 5, newCount = 3),
            AnkiDeckInfo(3L, "Medicine::Neurology", learnCount = 0, reviewCount = 4, newCount = 1),
            AnkiDeckInfo(4L, "Languages::Arabic", learnCount = 0, reviewCount = 0, newCount = 0),
        )
        val tree = buildAnkiDeckTree(decks, trackedIds = setOf(2L))
        assertEquals(2, tree.size)
        val med = tree.first { it.segmentLabel == "Medicine" }
        assertTrue(med.isGroup)
        // Must sum leaves only (10 + 5 = 15), NOT double-count parent row (297)
        assertEquals(15, med.dueTotal)
        assertEquals(1, med.trackedCount)
        assertFalse(med.allTracked)

        assertEquals(1, filterAnkiDecks(decks, setOf(2L), "", AnkiDeckFilter.TRACKED).size)
        assertEquals(1, filterAnkiDecks(decks, setOf(2L), "cardio", AnkiDeckFilter.ALL).size)
        assertEquals(3, filterAnkiDecks(decks, setOf(2L), "", AnkiDeckFilter.DUE_NOW).size)
    }

    @Test
    fun calendarStatusLabelsAndEmailMaskingBehaveCorrectly() {
        val now = 1_000_000_000L
        assertEquals(CalendarEventTemporalStatus.DONE, classifyCalendarEventStatus(now - 7_200_000L, now - 3_600_000L, now))
        assertEquals(CalendarEventTemporalStatus.LIVE_NOW, classifyCalendarEventStatus(now - 600_000L, now + 600_000L, now))
        assertEquals(CalendarEventTemporalStatus.UPCOMING, classifyCalendarEventStatus(now + 1_800_000L, now + 3_600_000L, now))
        assertEquals("Live now", formatRelativeStartLabel(now - 600_000L, now + 600_000L, now))
        assertEquals("Starts in 30m", formatRelativeStartLabel(now + 1_800_000L, now + 3_600_000L, now))
        assertEquals("Done", formatRelativeStartLabel(now - 7_200_000L, now - 3_600_000L, now))

        assertEquals("user@example.com", maskAccountEmail("user@example.com", hideEmails = false))
        assertEquals("u•••@example.com", maskAccountEmail("user@example.com", hideEmails = true))
        assertEquals("Account hidden", maskAccountEmail("LocalCalendar", hideEmails = true))
    }

    @Test
    fun focusDurationClampAndModesSummarySubtitleWorkAccurately() {
        assertEquals(5, clampFocusDurationMinutes(1, 5, 240))
        assertEquals(240, clampFocusDurationMinutes(400, 5, 240))
        assertEquals(25, clampFocusDurationMinutes(25, 5, 240))

        val darkLavender = formatModesSummarySubtitle(
            themeLabel = "LAVENDER",
            displayMode = ThemeDisplayMode.DARK_SLATE,
            isDark = true,
            isAbyssal = false,
            bossesEnabled = true,
            iconLabel = "H-Matrix",
        )
        assertEquals("Lavender · Dark · Bosses On · H-Matrix", darkLavender)

        val amoledAbyssal = formatModesSummarySubtitle(
            themeLabel = "OBSIDIAN_INK",
            displayMode = ThemeDisplayMode.PURE_BLACK_AMOLED,
            isDark = true,
            isAbyssal = true,
            bossesEnabled = false,
            iconLabel = "Mono",
        )
        assertEquals("Obsidian Ink · Abyssal · AMOLED · Bosses Off · Mono", amoledAbyssal)
    }
}

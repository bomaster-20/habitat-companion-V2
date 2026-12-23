package com.habitat.companion

import com.habitat.companion.core.anki.AnkiContract
import com.habitat.companion.core.anki.AnkiDeckInfo
import com.habitat.companion.core.anki.AnkiPrefsState
import com.habitat.companion.core.anki.AnkiVerificationMode
import com.habitat.companion.core.anki.AnkiVerifierEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime
import java.time.ZoneId

class AnkiVerificationTest {

    @Test
    fun contractConstants_matchOfficialFlashCardsContract() {
        assertEquals("com.ichi2.anki", AnkiContract.PACKAGE_NAME)
        assertEquals("com.ichi2.anki.flashcards", AnkiContract.AUTHORITY)
        assertEquals("com.ichi2.anki.permission.READ_WRITE_DATABASE", AnkiContract.READ_WRITE_DATABASE_PERMISSION)
        assertEquals("content://com.ichi2.anki.flashcards/decks", AnkiContract.DECKS_URI_STRING)
        assertEquals("deck_count", AnkiContract.Deck.DECK_COUNTS) // singular!
    }

    @Test
    fun parseDeckCountsJson_readsLearnReviewNewOrder() {
        assertEquals(Triple(3, 12, 5), AnkiVerifierEngine.parseDeckCountsJson("[3, 12, 5]"))
        assertEquals(Triple(0, 0, 0), AnkiVerifierEngine.parseDeckCountsJson(""))
        assertEquals(Triple(0, 0, 0), AnkiVerifierEngine.parseDeckCountsJson("not-json"))
        assertEquals(Triple(1, 0, 4), AnkiVerifierEngine.parseDeckCountsJson("[1, -2, 4]"))
    }

    @Test
    fun logicalAnkiDayKey_respectsRolloverHourInCairoTimezone() {
        val zone = ZoneId.of("Africa/Cairo")
        val beforeRollover = ZonedDateTime.of(2026, 12, 23, 3, 59, 0, 0, zone).toInstant().toEpochMilli()
        val atRollover = ZonedDateTime.of(2026, 12, 23, 4, 0, 0, 0, zone).toInstant().toEpochMilli()

        assertEquals("2026-12-22", AnkiVerifierEngine.logicalAnkiDayKey(beforeRollover, "Africa/Cairo", 4))
        assertEquals("2026-12-23", AnkiVerifierEngine.logicalAnkiDayKey(atRollover, "Africa/Cairo", 4))
    }

    @Test
    fun evaluateVerification_rejectsEmptyTrackedDecksAndZeroNonSuspendedCards() {
        val now = 1_700_000_000_000L
        val emptySelection = AnkiVerifierEngine.evaluateVerification(
            nowMs = now,
            prefs = AnkiPrefsState(trackedDeckIds = emptySet(), mode = AnkiVerificationMode.CLEAR_DECKS),
            allDecks = listOf(AnkiDeckInfo(1L, "Physiology", 0, 0, 0, nonSuspendedCount = 40)),
            reviewedToday = 0,
        )
        assertFalse(emptySelection.verified)

        val emptyDeck = AnkiVerifierEngine.evaluateVerification(
            nowMs = now,
            prefs = AnkiPrefsState(trackedDeckIds = setOf(1L), mode = AnkiVerificationMode.CLEAR_DECKS),
            allDecks = listOf(AnkiDeckInfo(1L, "Empty Deck", 0, 0, 0, nonSuspendedCount = 0)),
            reviewedToday = 0,
        )
        assertFalse(emptyDeck.verified)
        assertTrue(emptyDeck.reason.contains("0 active", ignoreCase = true))
    }

    @Test
    fun evaluateVerification_clearDecksAndDailyTarget() {
        val now = 1_700_000_000_000L
        val dueDeck = AnkiDeckInfo(1L, "Pathology", learnCount = 2, reviewCount = 5, newCount = 3, nonSuspendedCount = 120)
        val clearDeck = AnkiDeckInfo(2L, "Pharmacology", learnCount = 0, reviewCount = 0, newCount = 0, nonSuspendedCount = 80)

        val notCleared = AnkiVerifierEngine.evaluateVerification(
            nowMs = now,
            prefs = AnkiPrefsState(trackedDeckIds = setOf(1L, 2L), mode = AnkiVerificationMode.CLEAR_DECKS),
            allDecks = listOf(dueDeck, clearDeck),
            reviewedToday = 10,
        )
        assertFalse(notCleared.verified)
        assertEquals(10, notCleared.totalDueRemaining)

        val cleared = AnkiVerifierEngine.evaluateVerification(
            nowMs = now,
            prefs = AnkiPrefsState(trackedDeckIds = setOf(2L), mode = AnkiVerificationMode.CLEAR_DECKS, bumMinutesPerClear = 25),
            allDecks = listOf(dueDeck, clearDeck),
            reviewedToday = 10,
        )
        assertTrue(cleared.verified)
        assertEquals(25, cleared.earnedBumMinutes)

        val targetMissed = AnkiVerifierEngine.evaluateVerification(
            nowMs = now,
            prefs = AnkiPrefsState(trackedDeckIds = setOf(1L), mode = AnkiVerificationMode.DAILY_TARGET, dailyTarget = 50),
            allDecks = listOf(dueDeck),
            reviewedToday = 32,
        )
        assertFalse(targetMissed.verified)

        val targetHit = AnkiVerifierEngine.evaluateVerification(
            nowMs = now,
            prefs = AnkiPrefsState(trackedDeckIds = setOf(1L), mode = AnkiVerificationMode.DAILY_TARGET, dailyTarget = 50, bumMinutesPerDailyTarget = 18),
            allDecks = listOf(dueDeck),
            reviewedToday = 55,
        )
        assertTrue(targetHit.verified)
        assertEquals(18, targetHit.earnedBumMinutes)
    }

    @Test
    fun escapeDeckSearchQuery_handlesQuotesAndBackslashes() {
        val query = AnkiVerifierEngine.buildNonSuspendedQuery("""Med\ "2026" :: Deck""")
        assertEquals("""deck:"Med\\ \"2026\" :: Deck" -is:suspended""", query)
    }
}

package com.habitat.companion.core.anki

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class AnkiAccessState(val label: String) {
    NOT_INSTALLED("AnkiDroid not installed"),
    PERMISSION_REQUIRED("Permission needed"),
    CONNECTED("Connected"),
    READ_ERROR("Unable to read decks"),
}

enum class AnkiVerificationMode(val label: String, val shortLabel: String) {
    CLEAR_DECKS("Clear due cards", "0 Due"),
    DAILY_TARGET("Daily review target", "Daily Target"),
}

data class AnkiDeckInfo(
    val deckId: Long,
    val name: String,
    val learnCount: Int,
    val reviewCount: Int,
    val newCount: Int,
    val nonSuspendedCount: Int = -1,
) {
    val dueTotal: Int get() = (learnCount + reviewCount + newCount).coerceAtLeast(0)
    val isParentDeck: Boolean get() = name.contains("::")
}

data class AnkiPrefsState(
    val trackedDeckIds: Set<Long> = emptySet(),
    val mode: AnkiVerificationMode = AnkiVerificationMode.CLEAR_DECKS,
    val dailyTarget: Int = 50,
    val rolloverHour: Int = 4,
    val timezoneId: String = DEFAULT_TIMEZONE_ID,
    val bumMinutesPerClear: Int = 20,
    val bumMinutesPerDailyTarget: Int = 15,
    val goldPerVerify: Int = 15,
    val xpPerVerify: Int = 35,
) {
    companion object {
        const val DEFAULT_TIMEZONE_ID = "Africa/Cairo"
    }
}

data class AnkiVerificationSnapshot(
    val timestampMs: Long,
    val logicalDayKey: String,
    val mode: AnkiVerificationMode,
    val trackedDeckIds: Set<Long>,
    val trackedDeckNames: List<String>,
    val totalDueRemaining: Int,
    val totalNonSuspendedCards: Int,
    val reviewedToday: Int,
    val dailyTarget: Int,
    val verified: Boolean,
    val reason: String,
    val earnedBumMinutes: Int = 0,
    val earnedGold: Int = 0,
    val earnedXp: Int = 0,
    val eventId: String = "",
)

/**
 * Pure Kotlin AnkiDroid parsing and verification rules (100% JVM unit-testable).
 */
object AnkiVerifierEngine {

    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }
    private val dayFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    /**
     * Parses `FlashCardsContract.Deck.DECK_COUNTS` JSON array ordered `[learn, review, new]`.
     * Returns `(learn, review, new)` clamped to >= 0, or `(0, 0, 0)` on blank/malformed input.
     */
    fun parseDeckCountsJson(raw: String?): Triple<Int, Int, Int> {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return Triple(0, 0, 0)
        return runCatching {
            val arr = jsonParser.parseToJsonElement(text) as? JsonArray ?: return Triple(0, 0, 0)
            val learn = (arr.getOrNull(0) as? JsonPrimitive)?.intOrNull?.coerceAtLeast(0) ?: 0
            val review = (arr.getOrNull(1) as? JsonPrimitive)?.intOrNull?.coerceAtLeast(0) ?: 0
            val newCards = (arr.getOrNull(2) as? JsonPrimitive)?.intOrNull?.coerceAtLeast(0) ?: 0
            Triple(learn, review, newCards)
        }.getOrDefault(Triple(0, 0, 0))
    }

    /** Escapes deck names safely for Anki browser search syntax (`deck:"..."`). */
    fun escapeDeckSearchQuery(deckName: String): String =
        deckName.replace("\\", "\\\\").replace("\"", "\\\"")

    /** Builds Anki search query for non-suspended cards in a deck. */
    fun buildNonSuspendedQuery(deckName: String): String =
        "deck:\"${escapeDeckSearchQuery(deckName)}\" -is:suspended"

    /** Builds Anki search query for cards reviewed today (`rated:1`), optionally scoped to a deck. */
    fun buildReviewedTodayQuery(deckName: String? = null): String =
        if (deckName.isNullOrBlank()) {
            "rated:1"
        } else {
            "deck:\"${escapeDeckSearchQuery(deckName)}\" rated:1"
        }

    /**
     * Computes logical Anki day key (`YYYY-MM-DD`) applying [rolloverHour] in [timezoneId]
     * (default `Africa/Cairo`, rollover `04:00` matching AnkiDroid's default).
     */
    fun logicalAnkiDayKey(
        nowMs: Long,
        timezoneId: String = AnkiPrefsState.DEFAULT_TIMEZONE_ID,
        rolloverHour: Int = 4,
    ): String {
        val zone = runCatching { ZoneId.of(timezoneId) }
            .getOrElse { ZoneId.of(AnkiPrefsState.DEFAULT_TIMEZONE_ID) }
        val safeRollover = rolloverHour.coerceIn(0, 23)
        val zoned = Instant.ofEpochMilli(nowMs).atZone(zone)
        val logicalDate = if (zoned.hour < safeRollover) zoned.toLocalDate().minusDays(1) else zoned.toLocalDate()
        return logicalDate.format(dayFormatter)
    }

    /**
     * Evaluates strict Anki verification with zero fake passes:
     * - Rejects empty tracked deck list.
     * - Rejects `CLEAR_DECKS` if zero non-suspended cards exist across tracked decks.
     * - Verifies `CLEAR_DECKS` only when `totalDueRemaining == 0`.
     * - Verifies `DAILY_TARGET` only when `dailyTarget > 0 && reviewedToday >= dailyTarget`.
     */
    fun evaluateVerification(
        nowMs: Long,
        prefs: AnkiPrefsState,
        allDecks: List<AnkiDeckInfo>,
        reviewedToday: Int,
        nonSuspendedCountOverride: Int? = null,
    ): AnkiVerificationSnapshot {
        val dayKey = logicalAnkiDayKey(nowMs, prefs.timezoneId, prefs.rolloverHour)
        val tracked = allDecks.filter { it.deckId in prefs.trackedDeckIds }
        val eventId = buildDailyEventId(dayKey, prefs.mode)

        if (prefs.trackedDeckIds.isEmpty() || tracked.isEmpty()) {
            return AnkiVerificationSnapshot(
                timestampMs = nowMs,
                logicalDayKey = dayKey,
                mode = prefs.mode,
                trackedDeckIds = prefs.trackedDeckIds,
                trackedDeckNames = emptyList(),
                totalDueRemaining = 0,
                totalNonSuspendedCards = 0,
                reviewedToday = reviewedToday.coerceAtLeast(0),
                dailyTarget = prefs.dailyTarget,
                verified = false,
                reason = "Select at least one Anki deck to track before verifying.",
                eventId = eventId,
            )
        }

        val totalDue = tracked.sumOf { it.dueTotal }
        val totalNonSuspended = nonSuspendedCountOverride
            ?: tracked.sumOf { if (it.nonSuspendedCount >= 0) it.nonSuspendedCount else 0 }
        val safeReviewed = reviewedToday.coerceAtLeast(0)
        val names = tracked.map { it.name }

        return when (prefs.mode) {
            AnkiVerificationMode.CLEAR_DECKS -> {
                when {
                    totalNonSuspended <= 0 -> AnkiVerificationSnapshot(
                        timestampMs = nowMs,
                        logicalDayKey = dayKey,
                        mode = prefs.mode,
                        trackedDeckIds = prefs.trackedDeckIds,
                        trackedDeckNames = names,
                        totalDueRemaining = totalDue,
                        totalNonSuspendedCards = 0,
                        reviewedToday = safeReviewed,
                        dailyTarget = prefs.dailyTarget,
                        verified = false,
                        reason = "Tracked decks have 0 active (non-suspended) cards. Choose an active deck.",
                        eventId = eventId,
                    )
                    totalDue == 0 -> AnkiVerificationSnapshot(
                        timestampMs = nowMs,
                        logicalDayKey = dayKey,
                        mode = prefs.mode,
                        trackedDeckIds = prefs.trackedDeckIds,
                        trackedDeckNames = names,
                        totalDueRemaining = 0,
                        totalNonSuspendedCards = totalNonSuspended,
                        reviewedToday = safeReviewed,
                        dailyTarget = prefs.dailyTarget,
                        verified = true,
                        reason = "All tracked decks cleared (0 due cards remaining).",
                        earnedBumMinutes = prefs.bumMinutesPerClear.coerceAtLeast(0),
                        earnedGold = prefs.goldPerVerify.coerceAtLeast(0),
                        earnedXp = prefs.xpPerVerify.coerceAtLeast(0),
                        eventId = eventId,
                    )
                    else -> AnkiVerificationSnapshot(
                        timestampMs = nowMs,
                        logicalDayKey = dayKey,
                        mode = prefs.mode,
                        trackedDeckIds = prefs.trackedDeckIds,
                        trackedDeckNames = names,
                        totalDueRemaining = totalDue,
                        totalNonSuspendedCards = totalNonSuspended,
                        reviewedToday = safeReviewed,
                        dailyTarget = prefs.dailyTarget,
                        verified = false,
                        reason = "$totalDue due card(s) remaining across ${tracked.size} tracked deck(s).",
                        eventId = eventId,
                    )
                }
            }
            AnkiVerificationMode.DAILY_TARGET -> {
                val target = prefs.dailyTarget.coerceAtLeast(1)
                if (safeReviewed >= target) {
                    AnkiVerificationSnapshot(
                        timestampMs = nowMs,
                        logicalDayKey = dayKey,
                        mode = prefs.mode,
                        trackedDeckIds = prefs.trackedDeckIds,
                        trackedDeckNames = names,
                        totalDueRemaining = totalDue,
                        totalNonSuspendedCards = totalNonSuspended,
                        reviewedToday = safeReviewed,
                        dailyTarget = target,
                        verified = true,
                        reason = "Daily target reached ($safeReviewed/$target cards reviewed today).",
                        earnedBumMinutes = prefs.bumMinutesPerDailyTarget.coerceAtLeast(0),
                        earnedGold = prefs.goldPerVerify.coerceAtLeast(0),
                        earnedXp = prefs.xpPerVerify.coerceAtLeast(0),
                        eventId = eventId,
                    )
                } else {
                    val left = target - safeReviewed
                    AnkiVerificationSnapshot(
                        timestampMs = nowMs,
                        logicalDayKey = dayKey,
                        mode = prefs.mode,
                        trackedDeckIds = prefs.trackedDeckIds,
                        trackedDeckNames = names,
                        totalDueRemaining = totalDue,
                        totalNonSuspendedCards = totalNonSuspended,
                        reviewedToday = safeReviewed,
                        dailyTarget = target,
                        verified = false,
                        reason = "Reviewed $safeReviewed/$target today ($left more needed).",
                        eventId = eventId,
                    )
                }
            }
        }
    }

    fun buildDailyEventId(logicalDayKey: String, mode: AnkiVerificationMode): String =
        "anki_verify_${mode.name.lowercase()}_$logicalDayKey"

    fun buildBlockEventId(blockId: String): String =
        "anki_block_${blockId.trim()}"
}

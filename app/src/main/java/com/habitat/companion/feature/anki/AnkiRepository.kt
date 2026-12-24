package com.habitat.companion.feature.anki

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import com.habitat.companion.core.diag.HabitatDiag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Read-only AnkiDroid repository querying the official `FlashCardsContract` ContentProvider.
 * Strictly gated behind `checkSelfPermission(READ_WRITE_DATABASE_PERMISSION)` — never crashes
 * if AnkiDroid is missing, permission is denied, or the provider is unavailable.
 */
class AnkiRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _accessState = MutableStateFlow(AnkiAccessState.NOT_INSTALLED)
    val accessState: StateFlow<AnkiAccessState> = _accessState.asStateFlow()

    private val _decks = MutableStateFlow<List<AnkiDeckInfo>>(emptyList())
    val decks: StateFlow<List<AnkiDeckInfo>> = _decks.asStateFlow()

    private val _reviewedToday = MutableStateFlow(0)
    val reviewedToday: StateFlow<Int> = _reviewedToday.asStateFlow()

    private val _prefsState = MutableStateFlow(loadPrefs())
    val prefsState: StateFlow<AnkiPrefsState> = _prefsState.asStateFlow()

    private val _lastSnapshot = MutableStateFlow<AnkiVerificationSnapshot?>(loadLastSnapshot())
    val lastSnapshot: StateFlow<AnkiVerificationSnapshot?> = _lastSnapshot.asStateFlow()

    private val _lastSyncedAtMs = MutableStateFlow(prefs.getLong(KEY_LAST_SYNCED_MS, 0L))
    val lastSyncedAtMs: StateFlow<Long> = _lastSyncedAtMs.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _focusBaselineReviewed = MutableStateFlow(prefs.getInt(KEY_FOCUS_BASELINE_REVIEWED, 0))
    val focusBaselineReviewed: StateFlow<Int> = _focusBaselineReviewed.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    fun isAnkiInstalled(): Boolean = runCatching {
        context.packageManager.getPackageInfo(AnkiContract.PACKAGE_NAME, 0)
        true
    }.getOrDefault(false)

    fun hasAnkiPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            AnkiContract.READ_WRITE_DATABASE_PERMISSION,
        ) == PackageManager.PERMISSION_GRANTED

    /** Re-checks installation, permission, decks, and `rated:1` reviewed count without flashing `0` during refresh. */
    suspend fun refresh(): AnkiAccessState = withContext(Dispatchers.IO) {
        _isRefreshing.value = true
        try {
            if (!isAnkiInstalled()) {
                _accessState.value = AnkiAccessState.NOT_INSTALLED
                _decks.value = emptyList()
                _reviewedToday.value = 0
                _errorMessage.value = null
                return@withContext AnkiAccessState.NOT_INSTALLED
            }
            if (!hasAnkiPermission()) {
                _accessState.value = AnkiAccessState.PERMISSION_REQUIRED
                _errorMessage.value = null
                return@withContext AnkiAccessState.PERMISSION_REQUIRED
            }
            val loadedDecks = queryDecks()
            val reviewed = queryNotesCount(AnkiVerifierEngine.buildReviewedTodayQuery(null))
            val now = System.currentTimeMillis()
            // Anti-flicker: preserve last non-empty snapshot if provider temporarily returns empty while connected
            if (loadedDecks.isNotEmpty() || _decks.value.isEmpty()) {
                _decks.value = loadedDecks
            }
            _reviewedToday.value = reviewed
            _lastSyncedAtMs.value = now
            prefs.edit().putLong(KEY_LAST_SYNCED_MS, now).apply()
            _accessState.value = AnkiAccessState.CONNECTED
            _errorMessage.value = null
            HabitatDiag.log("ANKI", "refreshed decks=${loadedDecks.size} reviewedToday=$reviewed")
            AnkiAccessState.CONNECTED
        } catch (se: SecurityException) {
            _accessState.value = AnkiAccessState.PERMISSION_REQUIRED
            _errorMessage.value = "AnkiDroid permission revoked. Re-grant to read decks."
            HabitatDiag.log("ANKI", "SecurityException: ${se.message}")
            AnkiAccessState.PERMISSION_REQUIRED
        } catch (t: Throwable) {
            _accessState.value = AnkiAccessState.READ_ERROR
            _errorMessage.value = t.message ?: t.javaClass.simpleName
            HabitatDiag.log("ANKI", "refresh error: ${t.javaClass.simpleName}: ${t.message}")
            AnkiAccessState.READ_ERROR
        } finally {
            _isRefreshing.value = false
        }
    }

    fun updatePrefs(transform: (AnkiPrefsState) -> AnkiPrefsState) {
        val next = transform(_prefsState.value)
        _prefsState.value = next
        savePrefs(next)
    }

    fun toggleTrackedDeck(deckId: Long) {
        updatePrefs { current ->
            val updated = if (deckId in current.trackedDeckIds) {
                current.trackedDeckIds - deckId
            } else {
                current.trackedDeckIds + deckId
            }
            current.copy(trackedDeckIds = updated)
        }
    }

    /** Bulk-tracks or untracks an entire `::` deck group cleanly in one persisted update. */
    fun setTrackedDecks(deckIds: Collection<Long>, tracked: Boolean) {
        if (deckIds.isEmpty()) return
        updatePrefs { current ->
            val updated = if (tracked) {
                current.trackedDeckIds + deckIds
            } else {
                current.trackedDeckIds - deckIds.toSet()
            }
            current.copy(trackedDeckIds = updated)
        }
    }

    fun toggleCollapsedGroup(groupPath: String) {
        updatePrefs { current ->
            val updated = if (groupPath in current.collapsedGroupPaths) {
                current.collapsedGroupPaths - groupPath
            } else {
                current.collapsedGroupPaths + groupPath
            }
            current.copy(collapsedGroupPaths = updated)
        }
    }

    fun setCollapsedGroups(paths: Set<String>) {
        updatePrefs { current -> current.copy(collapsedGroupPaths = paths) }
    }

    fun captureFocusBaseline() {
        val current = _reviewedToday.value
        _focusBaselineReviewed.value = current
        prefs.edit().putInt(KEY_FOCUS_BASELINE_REVIEWED, current).apply()
    }

    /**
     * Runs live read-only verification against AnkiDroid's ContentProvider, checking exact
     * non-suspended card count for tracked decks so empty decks can never spoof CLEAR_DECKS.
     */
    suspend fun verifyAndSnapshot(nowMs: Long = System.currentTimeMillis()): AnkiVerificationSnapshot =
        withContext(Dispatchers.IO) {
            val state = refresh()
            val currentPrefs = _prefsState.value
            if (state != AnkiAccessState.CONNECTED) {
                val snap = AnkiVerificationSnapshot(
                    timestampMs = nowMs,
                    logicalDayKey = AnkiVerifierEngine.logicalAnkiDayKey(
                        nowMs,
                        currentPrefs.timezoneId,
                        currentPrefs.rolloverHour,
                    ),
                    mode = currentPrefs.mode,
                    trackedDeckIds = currentPrefs.trackedDeckIds,
                    trackedDeckNames = emptyList(),
                    totalDueRemaining = 0,
                    totalNonSuspendedCards = 0,
                    reviewedToday = 0,
                    dailyTarget = currentPrefs.dailyTarget,
                    verified = false,
                    reason = when (state) {
                        AnkiAccessState.NOT_INSTALLED -> "Install AnkiDroid to verify flashcard decks."
                        AnkiAccessState.PERMISSION_REQUIRED -> "Grant AnkiDroid database permission first."
                        AnkiAccessState.READ_ERROR -> _errorMessage.value ?: "Could not read AnkiDroid."
                        AnkiAccessState.CONNECTED -> "Unavailable."
                    },
                    eventId = "",
                )
                saveLastSnapshot(snap)
                _lastSnapshot.value = snap
                return@withContext snap
            }

            val allDecks = _decks.value
            val tracked = allDecks.filter { it.deckId in currentPrefs.trackedDeckIds }
            var totalNonSuspended = 0
            val enrichedTracked = tracked.map { deck ->
                val count = queryNotesCount(AnkiVerifierEngine.buildNonSuspendedQuery(deck.name))
                totalNonSuspended += count
                deck.copy(nonSuspendedCount = count)
            }
            val mergedDecks = allDecks.map { d ->
                enrichedTracked.firstOrNull { it.deckId == d.deckId } ?: d
            }
            _decks.value = mergedDecks

            val trackedReviewed = if (currentPrefs.mode == AnkiVerificationMode.DAILY_TARGET && tracked.isNotEmpty()) {
                // Count rated:1 within tracked decks if scoped, falling back to global rated:1 when empty
                tracked.sumOf { deck ->
                    queryNotesCount(AnkiVerifierEngine.buildReviewedTodayQuery(deck.name))
                }.coerceAtLeast(_reviewedToday.value.takeIf { tracked.size == allDecks.size } ?: 0)
            } else {
                _reviewedToday.value
            }

            val snap = AnkiVerifierEngine.evaluateVerification(
                nowMs = nowMs,
                prefs = currentPrefs,
                allDecks = mergedDecks,
                reviewedToday = trackedReviewed,
                nonSuspendedCountOverride = totalNonSuspended,
            )
            saveLastSnapshot(snap)
            _lastSnapshot.value = snap
            HabitatDiag.log("ANKI", "verify verified=${snap.verified} mode=${snap.mode} due=${snap.totalDueRemaining} reviewed=${snap.reviewedToday} nonSusp=$totalNonSuspended")
            snap
        }

    /**
     * Read-only two-stage verification evaluating Stage 1 (`anki_daily_`, +15m) and
     * Stage 2 (`anki_clear_`, +10m extra) independently against non-suspended tracked decks.
     */
    suspend fun verifyTwoStage(nowMs: Long = System.currentTimeMillis()): AnkiTwoStageSnapshot =
        withContext(Dispatchers.IO) {
            val state = refresh()
            val currentPrefs = _prefsState.value
            if (state != AnkiAccessState.CONNECTED) {
                val dayKey = AnkiVerifierEngine.logicalAnkiDayKey(nowMs, currentPrefs.timezoneId, currentPrefs.rolloverHour)
                val err = when (state) {
                    AnkiAccessState.NOT_INSTALLED -> "Install AnkiDroid to verify flashcard decks."
                    AnkiAccessState.PERMISSION_REQUIRED -> "Grant AnkiDroid database permission first."
                    AnkiAccessState.READ_ERROR -> _errorMessage.value ?: "Could not read AnkiDroid."
                    AnkiAccessState.CONNECTED -> "Unavailable."
                }
                return@withContext AnkiTwoStageSnapshot(
                    timestampMs = nowMs,
                    logicalDayKey = dayKey,
                    trackedDeckNames = emptyList(),
                    totalDueRemaining = 0,
                    totalNonSuspendedCards = 0,
                    reviewedTodayUniqueNotes = 0,
                    dailyTarget = currentPrefs.dailyTarget,
                    stage1 = AnkiStageResult(1, "Stage 1 · Daily Target", false, AnkiVerifierEngine.buildStage1EventId(dayKey), currentPrefs.bumMinutesPerDailyTarget, err),
                    stage2 = AnkiStageResult(2, "Stage 2 · All Due Cleared", false, AnkiVerifierEngine.buildStage2EventId(dayKey), currentPrefs.bumMinutesPerStage2Clear, err),
                )
            }
            val allDecks = _decks.value
            val tracked = allDecks.filter { it.deckId in currentPrefs.trackedDeckIds }
            var totalNonSuspended = 0
            val enrichedTracked = tracked.map { deck ->
                val count = queryNotesCount(AnkiVerifierEngine.buildNonSuspendedQuery(deck.name))
                totalNonSuspended += count
                deck.copy(nonSuspendedCount = count)
            }
            val mergedDecks = allDecks.map { d ->
                enrichedTracked.firstOrNull { it.deckId == d.deckId } ?: d
            }
            _decks.value = mergedDecks
            val trackedReviewed = if (tracked.isNotEmpty()) {
                tracked.sumOf { deck ->
                    queryNotesCount(AnkiVerifierEngine.buildReviewedTodayQuery(deck.name))
                }.coerceAtLeast(_reviewedToday.value.takeIf { tracked.size == allDecks.size } ?: 0)
            } else {
                _reviewedToday.value
            }
            val twoStage = AnkiVerifierEngine.evaluateTwoStage(
                nowMs = nowMs,
                prefs = currentPrefs,
                allDecks = mergedDecks,
                reviewedTodayUniqueNotes = trackedReviewed,
                nonSuspendedCountOverride = totalNonSuspended,
            )
            HabitatDiag.log("ANKI", "twoStage s1=${twoStage.stage1.met} s2=${twoStage.stage2.met} reviewed=${twoStage.reviewedTodayUniqueNotes} due=${twoStage.totalDueRemaining}")
            twoStage
        }

    private fun queryDecks(): List<AnkiDeckInfo> {
        val uri = Uri.parse(AnkiContract.DECKS_URI_STRING)
        val projection = arrayOf(
            AnkiContract.Deck.DECK_ID,
            AnkiContract.Deck.DECK_NAME,
            AnkiContract.Deck.DECK_COUNTS,
        )
        val out = mutableListOf<AnkiDeckInfo>()
        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(AnkiContract.Deck.DECK_ID)
            val nameIdx = cursor.getColumnIndex(AnkiContract.Deck.DECK_NAME)
            val countIdx = cursor.getColumnIndex(AnkiContract.Deck.DECK_COUNTS)
            if (idIdx < 0 || nameIdx < 0) return emptyList()
            while (cursor.moveToNext()) {
                val deckId = cursor.getLong(idIdx)
                val name = cursor.getString(nameIdx).orEmpty().trim()
                if (name.isEmpty()) continue
                val countsRaw = if (countIdx >= 0) cursor.getString(countIdx) else null
                val (learn, review, newCount) = AnkiVerifierEngine.parseDeckCountsJson(countsRaw)
                out.add(
                    AnkiDeckInfo(
                        deckId = deckId,
                        name = name,
                        learnCount = learn,
                        reviewCount = review,
                        newCount = newCount,
                    ),
                )
            }
        }
        return out.sortedBy { it.name.lowercase() }
    }

    private fun queryNotesCount(selection: String): Int {
        val uri = Uri.parse(AnkiContract.NOTES_URI_STRING)
        val projection = arrayOf(AnkiContract.Note.ID)
        return runCatching {
            context.contentResolver.query(uri, projection, selection, null, null)?.use { cursor ->
                cursor.count
            } ?: 0
        }.getOrDefault(0)
    }

    private fun loadPrefs(): AnkiPrefsState {
        val ids = prefs.getStringSet(KEY_TRACKED_DECK_IDS, emptySet())
            .orEmpty()
            .mapNotNull { it.toLongOrNull() }
            .toSet()
        val mode = runCatching {
            AnkiVerificationMode.valueOf(prefs.getString(KEY_MODE, AnkiVerificationMode.CLEAR_DECKS.name).orEmpty())
        }.getOrDefault(AnkiVerificationMode.CLEAR_DECKS)
        return AnkiPrefsState(
            trackedDeckIds = ids,
            mode = mode,
            dailyTarget = prefs.getInt(KEY_DAILY_TARGET, 50).coerceIn(5, 500),
            rolloverHour = prefs.getInt(KEY_ROLLOVER_HOUR, 4).coerceIn(0, 23),
            timezoneId = prefs.getString(KEY_TIMEZONE_ID, AnkiPrefsState.DEFAULT_TIMEZONE_ID)
                ?.takeIf { it.isNotBlank() } ?: AnkiPrefsState.DEFAULT_TIMEZONE_ID,
            bumMinutesPerClear = prefs.getInt(KEY_BUM_PER_CLEAR, 20).coerceIn(0, 120),
            bumMinutesPerDailyTarget = prefs.getInt(KEY_BUM_PER_TARGET, 15).coerceIn(0, 120),
            bumMinutesPerStage2Clear = prefs.getInt(KEY_BUM_PER_STAGE2_CLEAR, 10).coerceIn(0, 120),
            goldPerVerify = prefs.getInt(KEY_GOLD_PER_VERIFY, 15).coerceIn(0, 200),
            xpPerVerify = prefs.getInt(KEY_XP_PER_VERIFY, 35).coerceIn(0, 500),
            collapsedGroupPaths = prefs.getStringSet(KEY_COLLAPSED_GROUPS, emptySet()).orEmpty().toSet(),
        )
    }

    private fun savePrefs(state: AnkiPrefsState) {
        prefs.edit()
            .putStringSet(KEY_TRACKED_DECK_IDS, state.trackedDeckIds.map { it.toString() }.toSet())
            .putString(KEY_MODE, state.mode.name)
            .putInt(KEY_DAILY_TARGET, state.dailyTarget)
            .putInt(KEY_ROLLOVER_HOUR, state.rolloverHour)
            .putString(KEY_TIMEZONE_ID, state.timezoneId)
            .putInt(KEY_BUM_PER_CLEAR, state.bumMinutesPerClear)
            .putInt(KEY_BUM_PER_TARGET, state.bumMinutesPerDailyTarget)
            .putInt(KEY_BUM_PER_STAGE2_CLEAR, state.bumMinutesPerStage2Clear)
            .putInt(KEY_GOLD_PER_VERIFY, state.goldPerVerify)
            .putInt(KEY_XP_PER_VERIFY, state.xpPerVerify)
            .putStringSet(KEY_COLLAPSED_GROUPS, state.collapsedGroupPaths.toSet())
            .apply()
    }

    @Serializable
    private data class StoredSnapshot(
        val timestampMs: Long,
        val logicalDayKey: String,
        val mode: String,
        val trackedDeckIds: List<Long> = emptyList(),
        val trackedDeckNames: List<String> = emptyList(),
        val totalDueRemaining: Int = 0,
        val totalNonSuspendedCards: Int = 0,
        val reviewedToday: Int = 0,
        val dailyTarget: Int = 50,
        val verified: Boolean = false,
        val reason: String = "",
        val earnedBumMinutes: Int = 0,
        val earnedGold: Int = 0,
        val earnedXp: Int = 0,
        val eventId: String = "",
    )

    private fun saveLastSnapshot(snap: AnkiVerificationSnapshot) {
        val dto = StoredSnapshot(
            timestampMs = snap.timestampMs,
            logicalDayKey = snap.logicalDayKey,
            mode = snap.mode.name,
            trackedDeckIds = snap.trackedDeckIds.toList(),
            trackedDeckNames = snap.trackedDeckNames,
            totalDueRemaining = snap.totalDueRemaining,
            totalNonSuspendedCards = snap.totalNonSuspendedCards,
            reviewedToday = snap.reviewedToday,
            dailyTarget = snap.dailyTarget,
            verified = snap.verified,
            reason = snap.reason,
            earnedBumMinutes = snap.earnedBumMinutes,
            earnedGold = snap.earnedGold,
            earnedXp = snap.earnedXp,
            eventId = snap.eventId,
        )
        runCatching {
            prefs.edit().putString(KEY_LAST_SNAPSHOT_JSON, json.encodeToString(dto)).apply()
        }
    }

    private fun loadLastSnapshot(): AnkiVerificationSnapshot? {
        val raw = prefs.getString(KEY_LAST_SNAPSHOT_JSON, null) ?: return null
        return runCatching {
            val dto = json.decodeFromString<StoredSnapshot>(raw)
            val mode = runCatching { AnkiVerificationMode.valueOf(dto.mode) }
                .getOrDefault(AnkiVerificationMode.CLEAR_DECKS)
            AnkiVerificationSnapshot(
                timestampMs = dto.timestampMs,
                logicalDayKey = dto.logicalDayKey,
                mode = mode,
                trackedDeckIds = dto.trackedDeckIds.toSet(),
                trackedDeckNames = dto.trackedDeckNames,
                totalDueRemaining = dto.totalDueRemaining,
                totalNonSuspendedCards = dto.totalNonSuspendedCards,
                reviewedToday = dto.reviewedToday,
                dailyTarget = dto.dailyTarget,
                verified = dto.verified,
                reason = dto.reason,
                earnedBumMinutes = dto.earnedBumMinutes,
                earnedGold = dto.earnedGold,
                earnedXp = dto.earnedXp,
                eventId = dto.eventId,
            )
        }.getOrNull()
    }

    companion object {
        private const val PREFS_NAME = "habitat_anki_prefs"
        private const val KEY_TRACKED_DECK_IDS = "tracked_deck_ids"
        private const val KEY_MODE = "mode"
        private const val KEY_DAILY_TARGET = "daily_target"
        private const val KEY_ROLLOVER_HOUR = "rollover_hour"
        private const val KEY_TIMEZONE_ID = "timezone_id"
        private const val KEY_BUM_PER_CLEAR = "bum_per_clear"
        private const val KEY_BUM_PER_TARGET = "bum_per_target"
        private const val KEY_BUM_PER_STAGE2_CLEAR = "bum_per_stage2_clear"
        private const val KEY_GOLD_PER_VERIFY = "gold_per_verify"
        private const val KEY_XP_PER_VERIFY = "xp_per_verify"
        private const val KEY_LAST_SYNCED_MS = "last_synced_ms"
        private const val KEY_LAST_SNAPSHOT_JSON = "last_snapshot_json"
        private const val KEY_FOCUS_BASELINE_REVIEWED = "focus_baseline_reviewed"
        private const val KEY_COLLAPSED_GROUPS = "collapsed_group_paths"
    }
}

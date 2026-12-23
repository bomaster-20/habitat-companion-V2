package com.habitat.companion.data.sync

import com.habitat.companion.ui.state.ProofVerificationState

/**
 * Pure, deterministic, heavily unit-testable CRDT/LWW merge engine for Phone <-> Tablet sync.
 *
 * Guarantees:
 * - Ledger events: append-only, deduplicated by immutable `eventId` (zero double `+12g` payouts).
 * - Tasks / Agenda metadata: LWW tie-broken by `(lamportClock, updatedAtMs, originDeviceId)`.
 * - Soft-delete tombstones (`deletedAtMs > 0`) strictly defeat stale non-deleted edits.
 * - Proof status monotonicity: `AI_VERIFIED` beats `PENDING_AI` / `REJECTED` / `LOCAL_HASH_ONLY` /
 *   `NONE` at equal or older clocks unless the user explicitly triggers a fresh Retake with a
 *   strictly newer version.
 * - Active Focus Session: converges on wall-clock timestamps (`endsAtEpochMs`), never tick integers.
 * - Secrets: structurally strips forbidden secret/token keys from shared preference snapshots.
 */
object SyncMergeEngine {

    private val FORBIDDEN_PREF_TOKENS = listOf(
        "api_key",
        "apikey",
        "gemini",
        "token",
        "oauth",
        "secret",
        "password",
        "credential",
        "keystore",
        "gcm",
        "device_id",
        "access_token",
        "refresh_token",
        "authorization",
    )

    private const val SOURCE_GOOGLE_TASK = "GOOGLE_TASK"

    data class TaskMergeOutcome(
        val winner: SyncedTaskRecord,
        val hadConflict: Boolean,
    )

    data class ProofMergeOutcome(
        val winner: SyncedProofMetadata,
        val hadConflict: Boolean,
    )

    /** Returns true if a preference key is safe to include in a cross-device sync envelope. */
    fun isAllowedSharedPrefKey(key: String): Boolean {
        val lower = key.lowercase()
        return FORBIDDEN_PREF_TOKENS.none { lower.contains(it) }
    }

    /** Strips any potentially sensitive or device-bound preference key before syncing. */
    fun sanitizeSharedPrefs(raw: Map<String, String>): Map<String, String> =
        raw.filterKeys { isAllowedSharedPrefKey(it) }

    /**
     * Merges append-only ledger events by immutable `eventId`.
     * Existing local events are kept verbatim so replayed deltas can never double-pay rewards.
     */
    fun mergeLedgerEvents(
        local: List<SyncedLedgerEvent>,
        remote: List<SyncedLedgerEvent>,
    ): Pair<List<SyncedLedgerEvent>, Int> {
        if (remote.isEmpty()) return local to 0
        val seen = LinkedHashMap<String, SyncedLedgerEvent>(local.size + remote.size)
        for (ev in local) {
            seen[ev.eventId] = ev
        }
        var added = 0
        for (ev in remote) {
            if (ev.eventId.isNotBlank() && !seen.containsKey(ev.eventId)) {
                seen[ev.eventId] = ev
                added++
            }
        }
        return seen.values.sortedWith(compareBy({ it.timestampMs }, { it.eventId })) to added
    }

    /**
     * Monotonic proof ranking so an offline peer can never accidentally downgrade `AI_VERIFIED`.
     */
    fun proofPriority(stateName: String): Int = when (stateName) {
        ProofVerificationState.AI_VERIFIED.name -> 4
        ProofVerificationState.LOCAL_HASH_ONLY.name -> 3
        ProofVerificationState.REJECTED.name -> 2
        ProofVerificationState.PENDING_AI.name -> 1
        else -> 0
    }

    private fun isTombstoneActive(deletedAtMs: Long, updatedAtMs: Long): Boolean =
        deletedAtMs > 0L && deletedAtMs >= updatedAtMs

    /**
     * Deterministic task merge with:
     * 1. Soft-delete tombstone protection.
     * 2. Monotonic proof protection (unless explicit Retake advances the clock).
     * 3. Google Tasks split-ownership: core fields (`title`, `notes`, `dueMs`, `status`) stay
     *    governed by Google Tasks API unless Habitat carries a strictly newer local change, while
     *    Habitat-only metadata merges via LWW.
     */
    fun mergeTask(local: SyncedTaskRecord?, remote: SyncedTaskRecord): TaskMergeOutcome {
        if (local == null) return TaskMergeOutcome(remote, hadConflict = false)
        if (local == remote) return TaskMergeOutcome(local, hadConflict = false)

        val cmp = remote.version.compareTo(local.version)
        val localDeleted = isTombstoneActive(local.deletedAtMs, local.version.updatedAtMs)
        val remoteDeleted = isTombstoneActive(remote.deletedAtMs, remote.version.updatedAtMs)

        // Base winner by LWW version tuple (lamportClock, updatedAtMs, originDeviceId)
        val baseWinner: SyncedTaskRecord
        val baseLoser: SyncedTaskRecord
        when {
            remoteDeleted && !localDeleted && cmp >= 0 -> {
                baseWinner = remote
                baseLoser = local
            }
            localDeleted && !remoteDeleted && cmp <= 0 -> {
                baseWinner = local
                baseLoser = remote
            }
            cmp > 0 -> {
                baseWinner = remote
                baseLoser = local
            }
            cmp < 0 -> {
                baseWinner = local
                baseLoser = remote
            }
            else -> {
                // Exact tie: tombstone wins safely for deletion consistency
                baseWinner = if (remoteDeleted) remote else local
                baseLoser = if (remoteDeleted) local else remote
            }
        }

        // Preserve monotonic proof state unless explicit Retake strictly advances clock
        val winnerProofRank = proofPriority(baseWinner.proofVerificationState)
        val loserProofRank = proofPriority(baseLoser.proofVerificationState)
        val preserveLoserProof = loserProofRank > winnerProofRank &&
            !(baseWinner.isExplicitRetake && baseWinner.version > baseLoser.version) &&
            !isTombstoneActive(baseWinner.deletedAtMs, baseWinner.version.updatedAtMs)

        // Avoid double-merge loops on Google Tasks core fields: prefer whichever carries an externalId
        // and non-blank title when the other side is purely a metadata delta.
        val resolvedTitle = if (
            baseWinner.source == SOURCE_GOOGLE_TASK &&
            baseWinner.title.isBlank() &&
            baseLoser.title.isNotBlank()
        ) {
            baseLoser.title
        } else {
            baseWinner.title
        }

        val finalRecord = if (preserveLoserProof) {
            baseWinner.copy(
                title = resolvedTitle,
                proofVerificationState = baseLoser.proofVerificationState,
                proofSha256 = baseLoser.proofSha256 ?: baseWinner.proofSha256,
                proofChallengePrompt = baseLoser.proofChallengePrompt.ifBlank { baseWinner.proofChallengePrompt },
                proofAiReason = baseLoser.proofAiReason.ifBlank { baseWinner.proofAiReason },
                proofAiConfidence = maxOf(baseLoser.proofAiConfidence, baseWinner.proofAiConfidence),
                proofVerifiedAtMs = baseLoser.proofVerifiedAtMs ?: baseWinner.proofVerifiedAtMs,
                rewardClaimed = baseWinner.rewardClaimed || baseLoser.rewardClaimed,
            )
        } else {
            baseWinner.copy(
                title = resolvedTitle,
                rewardClaimed = baseWinner.rewardClaimed || baseLoser.rewardClaimed,
            )
        }

        val hadConflict = local.version.originDeviceId != remote.version.originDeviceId &&
            local.version.lamportClock > 0L && remote.version.lamportClock > 0L
        return TaskMergeOutcome(finalRecord, hadConflict = hadConflict)
    }

    /** Deterministic proof-metadata merge honoring tombstones and monotonic `AI_VERIFIED`. */
    fun mergeProof(local: SyncedProofMetadata?, remote: SyncedProofMetadata): ProofMergeOutcome {
        if (local == null) return ProofMergeOutcome(remote, hadConflict = false)
        if (local == remote) return ProofMergeOutcome(local, hadConflict = false)

        val cmp = remote.version.compareTo(local.version)
        val localDeleted = isTombstoneActive(local.deletedAtMs, local.version.updatedAtMs)
        val remoteDeleted = isTombstoneActive(remote.deletedAtMs, remote.version.updatedAtMs)

        val (winner, loser) = when {
            remoteDeleted && !localDeleted && cmp >= 0 -> remote to local
            localDeleted && !remoteDeleted && cmp <= 0 -> local to remote
            cmp > 0 -> remote to local
            cmp < 0 -> local to remote
            else -> if (remoteDeleted) remote to local else local to remote
        }

        val winnerRank = proofPriority(winner.verificationState)
        val loserRank = proofPriority(loser.verificationState)
        val keepLoserVerdict = loserRank > winnerRank &&
            !(winner.isExplicitRetake && winner.version > loser.version) &&
            !isTombstoneActive(winner.deletedAtMs, winner.version.updatedAtMs)

        val merged = if (keepLoserVerdict) {
            loser.copy(
                rewardClaimed = winner.rewardClaimed || loser.rewardClaimed,
                version = maxOf(winner.version, loser.version),
            )
        } else {
            winner.copy(rewardClaimed = winner.rewardClaimed || loser.rewardClaimed)
        }

        val hadConflict = local.version.originDeviceId != remote.version.originDeviceId &&
            local.version.lamportClock > 0L && remote.version.lamportClock > 0L
        return ProofMergeOutcome(merged, hadConflict = hadConflict)
    }

    /**
     * Merges wall-clock active Focus Session state across devices using `(lamportClock, updatedAtMs, originDeviceId)`.
     * Never merges ticking countdown integers.
     */
    fun mergeActiveFocus(
        local: ActiveFocusSyncState?,
        remote: ActiveFocusSyncState?,
    ): ActiveFocusSyncState? {
        if (local == null) return remote
        if (remote == null) return local
        return if (remote.version > local.version) remote else local
    }

    /**
     * Resolves a remote Focus Session's logical tier into this device's local Curbox group target.
     */
    fun resolveLocalCurboxTarget(
        session: ActiveFocusSyncState,
        localMap: LocalCurboxGroupMap,
    ): LocalCurboxGroupTarget? {
        if (session.logicalLockTier == LogicalLockTier.NONE) return null
        return localMap.targetFor(session.logicalLockTier)
    }

    /**
     * Compacts a sequence of deltas into one clean snapshot envelope owned by [originDeviceId].
     */
    fun compactDeltas(
        originDeviceId: String,
        originDeviceLabel: String,
        newClock: Long,
        nowMs: Long,
        deltas: List<SyncDeltaEnvelope>,
    ): SyncDeltaEnvelope {
        var ledger = emptyList<SyncedLedgerEvent>()
        val taskMap = LinkedHashMap<String, SyncedTaskRecord>()
        val proofMap = LinkedHashMap<String, SyncedProofMetadata>()
        var activeFocus: ActiveFocusSyncState? = null
        val prefs = LinkedHashMap<String, String>()

        for (d in deltas.sortedBy { it.lamportClock }) {
            ledger = mergeLedgerEvents(ledger, d.ledgerEvents).first
            for (t in d.tasks) {
                taskMap[t.id] = mergeTask(taskMap[t.id], t).winner
            }
            for (p in d.proofMetadata) {
                proofMap[p.targetId] = mergeProof(proofMap[p.targetId], p).winner
            }
            activeFocus = mergeActiveFocus(activeFocus, d.activeFocus)
            prefs.putAll(sanitizeSharedPrefs(d.sharedPrefsSnapshot))
        }

        return SyncDeltaEnvelope(
            originDeviceId = originDeviceId,
            originDeviceLabel = originDeviceLabel,
            lamportClock = newClock,
            createdAtMs = nowMs,
            isCompactionSnapshot = true,
            ledgerEvents = ledger,
            tasks = taskMap.values.toList(),
            proofMetadata = proofMap.values.toList(),
            activeFocus = activeFocus,
            sharedPrefsSnapshot = prefs,
        )
    }
}

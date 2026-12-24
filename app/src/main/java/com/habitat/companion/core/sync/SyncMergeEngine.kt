package com.habitat.companion.core.sync

import com.habitat.companion.feature.tasks.ProofVerificationState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Pure, deterministic, 6-layer CRDT/LWW & anti-cheat conflict resolver for Phone <-> Tablet sync.
 *
 * 6 Deterministic Merge & Anti-Cheat Layers:
 * 1. **Immutable Append-Only Ledger & Time Bank (`eventId` dedupe):** Replayed deltas never double-pay.
 * 2. **Post-Merge Daily Category Cap Clamping:** Offline Phone + Tablet earns are sorted by
 *    `(timestampMs, originDeviceId, eventId)` and idempotently clamped via `clamp_<sourceEventId>`
 *    `CAP_CLAMPED` entries when combined totals exceed a category cap.
 * 3. **Soft-Delete Tombstones & Monotonic `AI_VERIFIED` Proofs:** Tombstones defeat stale edits;
 *    verified proof verdicts beat weaker states unless an explicit Retake advances `SyncVersion`.
 * 4. **Wall-Clock Lockdown & Emergency Override Cooldown Propagation:** Converges expired unlock
 *    windows to `LOCKED` and shares `EMERGENCY_OVERRIDE` timestamps cross-device.
 * 5. **Clock-Tamper / Skew Resolver (`MAX_ALLOWED_CLOCK_SKEW_MS = 5m`):** Clamps future-dated
 *    timestamps, neutralizes spoofed `endsAtEpochMs` extensions, and emits transparent audit logs.
 * 6. **Secret Stripping & Synced Theme LWW:** Strips forbidden token/vault/LAN keys from preference
 *    snapshots and converges `SyncedAppearanceState` via Lamport LWW.
 */
object SyncMergeEngine {

    const val MAX_ALLOWED_CLOCK_SKEW_MS = 5 * 60_000L

    private val DAY_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd")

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
        "lan_key",
        "shared_key",
        "pairing",
        "vault",
        "curbox_map",
        "local_curbox",
        "local_curbox_group",
        "group_map",
        "app_blocker_group",
        "focus_group",
        "curbox_tier_1",
        "curbox_tier_2",
        "tier_1_mapping",
        "tier_2_mapping",
        "edge_guard",
        "edgeguard",
    )

    private const val SOURCE_GOOGLE_TASK = "GOOGLE_TASK"

    data class TaskMergeOutcome(
        val winner: SyncedTaskRecord,
        val hadConflict: Boolean,
        val auditRecord: ConflictAuditRecord? = null,
    )

    data class ProofMergeOutcome(
        val winner: SyncedProofMetadata,
        val hadConflict: Boolean,
        val auditRecord: ConflictAuditRecord? = null,
    )

    /** Pure cap policy passed into [planPostMergeCapClamping] without coupling `core/` to `feature/`. */
    data class SyncCategoryCapPolicy(
        val capsByCategory: Map<String, Int>,
        val timezoneId: String = "Africa/Cairo",
        val rolloverHour: Int = 0,
    )

    /** Output of deterministic post-merge daily cap enforcement across offline-merged devices. */
    data class PostMergeCapClampResult(
        val clampEntries: List<SyncedTimeBankEntry>,
        val auditRecords: List<ConflictAuditRecord>,
    )

    /** Output of clock-tamper / skew sanitization on an incoming [SyncDeltaEnvelope]. */
    data class SanitizedEnvelopeResult(
        val envelope: SyncDeltaEnvelope,
        val auditRecords: List<ConflictAuditRecord>,
    )

    /** Returns true if a preference key is safe to include in a cross-device sync envelope. */
    fun isAllowedSharedPrefKey(key: String): Boolean {
        val lower = key.lowercase()
        return FORBIDDEN_PREF_TOKENS.none { lower.contains(it) }
    }

    /** Strips any potentially sensitive or device-bound preference key before syncing. */
    fun sanitizeSharedPrefs(raw: Map<String, String>): Map<String, String> =
        raw.filterKeys { isAllowedSharedPrefKey(it) }

    /** Computes logical `yyyy-MM-dd` day key matching `TimeBankEngine.logicalDayKey`. */
    fun logicalDayKey(
        timestampMs: Long,
        timezoneId: String = "Africa/Cairo",
        rolloverHour: Int = 0,
    ): String {
        val zone = runCatching { ZoneId.of(timezoneId) }.getOrElse { ZoneId.of("Africa/Cairo") }
        val safeHour = rolloverHour.coerceIn(0, 23)
        val zoned = Instant.ofEpochMilli(timestampMs).atZone(zone)
        val logicalDate = if (zoned.hour < safeHour) zoned.toLocalDate().minusDays(1) else zoned.toLocalDate()
        return logicalDate.format(DAY_FORMATTER)
    }

    /** Maps a synced time-bank entry to its earn category token (`LAB`, `LECTURE`, `TASK`, `ANKI`, `FOCUS`, `BOSS`). */
    fun resolveSyncedCategory(entry: SyncedTimeBankEntry): String? {
        if (entry.category.isNotBlank()) return entry.category.uppercase()
        return when (entry.kind) {
            "ANKI_EARNED" -> "ANKI"
            "FOCUS_EARNED" -> "FOCUS"
            "BOSS_DEFEATED" -> "BOSS"
            "AI_PROOF_EARNED" -> "TASK"
            else -> null
        }
    }

    /**
     * Layer 5: Validates a [SyncVersion] against [nowMs] + [maxSkewMs].
     * Any timestamp lying abnormally in the future is clamped back to [nowMs] and logged.
     */
    fun resolveVersionWithClockGuard(
        version: SyncVersion,
        nowMs: Long,
        subject: String,
        maxSkewMs: Long = MAX_ALLOWED_CLOCK_SKEW_MS,
    ): Pair<SyncVersion, ConflictAuditRecord?> {
        if (version.updatedAtMs <= nowMs + maxSkewMs) return version to null
        val clamped = version.copy(updatedAtMs = nowMs)
        val audit = ConflictAuditRecord(
            id = "skew_${version.originDeviceId}_${version.lamportClock}_${subject.hashCode()}",
            kind = ConflictAuditKind.CLOCK_SKEW_CLAMPED,
            summary = "Clamped future clock timestamp on $subject from ${version.originDeviceId.ifBlank { "peer" }}",
            timestampMs = nowMs,
            deviceId = version.originDeviceId,
        )
        return clamped to audit
    }

    /**
     * Layer 4 + 5: Validates [LockdownSyncState] against clock tampering & wall-clock expiry:
     * - Future timestamps beyond `nowMs + 5m` are clamped.
     * - Inflated `endsAtEpochMs` exceeding `startedAtEpochMs + grantedMinutes * 60_000L` is truncated.
     * - Expired `BUM_TIME_ACTIVE` windows are converted back to `LOCKED`.
     */
    fun sanitizeLockdownWindow(
        state: LockdownSyncState,
        nowMs: Long,
        maxSkewMs: Long = MAX_ALLOWED_CLOCK_SKEW_MS,
    ): Pair<LockdownSyncState, List<ConflictAuditRecord>> {
        val audits = mutableListOf<ConflictAuditRecord>()
        var current = state

        val (guardedVersion, versionAudit) = resolveVersionWithClockGuard(
            current.version,
            nowMs,
            subject = "lockdown_${current.sessionId.ifBlank { "state" }}",
            maxSkewMs = maxSkewMs,
        )
        current = current.copy(version = guardedVersion)
        versionAudit?.let { audits.add(it) }

        if (current.startedAtEpochMs > nowMs + maxSkewMs) {
            val delta = current.endsAtEpochMs - current.startedAtEpochMs
            val clampedStart = nowMs
            val clampedEnd = if (delta > 0L) clampedStart + delta else current.endsAtEpochMs
            current = current.copy(startedAtEpochMs = clampedStart, endsAtEpochMs = clampedEnd)
            audits.add(
                ConflictAuditRecord(
                    id = "skew_lock_start_${current.sessionId}_${current.version.lamportClock}",
                    kind = ConflictAuditKind.CLOCK_SKEW_CLAMPED,
                    summary = "Clamped future unlock start time to local wall clock",
                    timestampMs = nowMs,
                    deviceId = current.originDeviceId,
                ),
            )
        }

        if (current.grantedMinutes > 0 && current.startedAtEpochMs > 0L) {
            val maxAllowedEnd = current.startedAtEpochMs + current.grantedMinutes * 60_000L
            if (current.endsAtEpochMs > maxAllowedEnd + 1_000L) {
                current = current.copy(endsAtEpochMs = maxAllowedEnd)
                audits.add(
                    ConflictAuditRecord(
                        id = "win_clamp_${current.sessionId}_${current.version.lamportClock}",
                        kind = ConflictAuditKind.WINDOW_CLAMPED,
                        summary = "Truncated oversized ${current.grantedMinutes}m unlock window to exact wall-clock bound",
                        timestampMs = nowMs,
                        deviceId = current.originDeviceId,
                    ),
                )
            }
        }

        if (current.isExpiredAt(nowMs)) {
            current = current.copy(mode = SyncLockdownMode.LOCKED)
        }
        return current to audits
    }

    /** Sanitizes an incoming [SyncDeltaEnvelope] across all timestamped records before merging. */
    fun sanitizeIncomingEnvelope(
        envelope: SyncDeltaEnvelope,
        nowMs: Long = System.currentTimeMillis(),
        maxSkewMs: Long = MAX_ALLOWED_CLOCK_SKEW_MS,
    ): SanitizedEnvelopeResult {
        val audits = mutableListOf<ConflictAuditRecord>()
        val safeCreatedAt = if (envelope.createdAtMs > nowMs + maxSkewMs) {
            audits.add(
                ConflictAuditRecord(
                    id = "skew_env_${envelope.originDeviceId}_${envelope.lamportClock}",
                    kind = ConflictAuditKind.CLOCK_SKEW_CLAMPED,
                    summary = "Clamped future envelope timestamp from ${envelope.originDeviceLabel.ifBlank { envelope.originDeviceId }}",
                    timestampMs = nowMs,
                    deviceId = envelope.originDeviceId,
                ),
            )
            nowMs
        } else {
            envelope.createdAtMs
        }

        val safeTimeBank = envelope.timeBankEntries.map { entry ->
            if (entry.timestampMs > nowMs + maxSkewMs) {
                audits.add(
                    ConflictAuditRecord(
                        id = "skew_tb_${entry.eventId}",
                        kind = ConflictAuditKind.CLOCK_SKEW_CLAMPED,
                        summary = "Clamped future Time Bank timestamp (${entry.label})",
                        timestampMs = nowMs,
                        deviceId = entry.originDeviceId.ifBlank { envelope.originDeviceId },
                    ),
                )
                entry.copy(timestampMs = nowMs)
            } else {
                entry
            }
        }

        val safeTasks = envelope.tasks.map { t ->
            val (guardedVer, verAudit) = resolveVersionWithClockGuard(
                t.version,
                nowMs,
                subject = "task_${t.id}",
                maxSkewMs = maxSkewMs,
            )
            verAudit?.let { audits.add(it) }
            t.copy(version = guardedVer)
        }

        val safeProofs = envelope.proofMetadata.map { p ->
            val (guardedVer, verAudit) = resolveVersionWithClockGuard(
                p.version,
                nowMs,
                subject = "proof_${p.targetId}",
                maxSkewMs = maxSkewMs,
            )
            verAudit?.let { audits.add(it) }
            p.copy(version = guardedVer)
        }

        val safeFocus = envelope.activeFocus?.let { f ->
            val (guardedVer, verAudit) = resolveVersionWithClockGuard(
                f.version,
                nowMs,
                subject = "focus_${f.sessionId.ifBlank { "current" }}",
                maxSkewMs = maxSkewMs,
            )
            verAudit?.let { audits.add(it) }
            f.copy(version = guardedVer)
        }

        val safeLockdown = envelope.lockdownState?.let { l ->
            val (sanitizedLock, lockAudits) = sanitizeLockdownWindow(l, nowMs, maxSkewMs)
            audits.addAll(lockAudits)
            sanitizedLock
        }

        val safeAppearance = envelope.appearanceState?.let { app ->
            val (guardedVer, verAudit) = resolveVersionWithClockGuard(
                app.version,
                nowMs,
                subject = "appearance",
                maxSkewMs = maxSkewMs,
            )
            verAudit?.let { audits.add(it) }
            app.copy(version = guardedVer)
        }

        val cleaned = envelope.copy(
            createdAtMs = safeCreatedAt,
            timeBankEntries = safeTimeBank,
            tasks = safeTasks,
            proofMetadata = safeProofs,
            activeFocus = safeFocus,
            lockdownState = safeLockdown,
            appearanceState = safeAppearance,
            sharedPrefsSnapshot = sanitizeSharedPrefs(envelope.sharedPrefsSnapshot),
        )
        return SanitizedEnvelopeResult(envelope = cleaned, auditRecords = audits)
    }

    /**
     * Layer 1: Merges append-only ledger events by immutable `eventId`.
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
     * Layer 3: Deterministic task merge with soft-delete tombstones, monotonic `AI_VERIFIED`
     * preservation (unless explicit Retake advances clock), and Google Tasks split-ownership.
     */
    fun mergeTask(local: SyncedTaskRecord?, remote: SyncedTaskRecord): TaskMergeOutcome {
        if (local == null) return TaskMergeOutcome(remote, hadConflict = false)
        if (local == remote) return TaskMergeOutcome(local, hadConflict = false)

        val cmp = remote.version.compareTo(local.version)
        val localDeleted = isTombstoneActive(local.deletedAtMs, local.version.updatedAtMs)
        val remoteDeleted = isTombstoneActive(remote.deletedAtMs, remote.version.updatedAtMs)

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
                baseWinner = if (remoteDeleted) remote else local
                baseLoser = if (remoteDeleted) local else remote
            }
        }

        val winnerProofRank = proofPriority(baseWinner.proofVerificationState)
        val loserProofRank = proofPriority(baseLoser.proofVerificationState)
        val preserveLoserProof = loserProofRank > winnerProofRank &&
            !(baseWinner.isExplicitRetake && baseWinner.version > baseLoser.version) &&
            !isTombstoneActive(baseWinner.deletedAtMs, baseWinner.version.updatedAtMs)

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
        val audit = when {
            preserveLoserProof && baseLoser.proofVerificationState == ProofVerificationState.AI_VERIFIED.name ->
                ConflictAuditRecord(
                    id = "proof_keep_${finalRecord.id}_${finalRecord.version.lamportClock}",
                    kind = ConflictAuditKind.PROOF_PRESERVED,
                    summary = "Preserved AI_VERIFIED proof on '${finalRecord.title.take(36)}' across offline edit",
                    timestampMs = maxOf(local.version.updatedAtMs, remote.version.updatedAtMs),
                    deviceId = baseLoser.version.originDeviceId,
                )
            hadConflict && isTombstoneActive(finalRecord.deletedAtMs, finalRecord.version.updatedAtMs) ->
                ConflictAuditRecord(
                    id = "tombstone_${finalRecord.id}_${finalRecord.deletedAtMs}",
                    kind = ConflictAuditKind.TOMBSTONE_WON,
                    summary = "Soft-delete tombstone won for '${finalRecord.title.take(36)}'",
                    timestampMs = finalRecord.deletedAtMs,
                    deviceId = finalRecord.version.originDeviceId,
                )
            else -> null
        }
        return TaskMergeOutcome(finalRecord, hadConflict = hadConflict, auditRecord = audit)
    }

    /** Layer 3: Deterministic proof-metadata merge honoring tombstones and monotonic `AI_VERIFIED`. */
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
        val audit = if (keepLoserVerdict && loser.verificationState == ProofVerificationState.AI_VERIFIED.name) {
            ConflictAuditRecord(
                id = "proof_meta_${merged.targetId}_${merged.version.lamportClock}",
                kind = ConflictAuditKind.PROOF_PRESERVED,
                summary = "Preserved AI_VERIFIED status for ${merged.targetTitle.ifBlank { merged.targetId }}",
                timestampMs = merged.version.updatedAtMs,
                deviceId = loser.version.originDeviceId,
            )
        } else {
            null
        }
        return ProofMergeOutcome(merged, hadConflict = hadConflict, auditRecord = audit)
    }

    /**
     * Layer 1: Merges append-only Time Bank entries strictly by immutable `eventId`.
     * Existing entries win verbatim so replayed deltas can never double-mint or double-spend minutes.
     */
    fun mergeTimeBankEntries(
        local: List<SyncedTimeBankEntry>,
        remote: List<SyncedTimeBankEntry>,
    ): Pair<List<SyncedTimeBankEntry>, Int> {
        if (remote.isEmpty()) return local to 0
        val seen = LinkedHashMap<String, SyncedTimeBankEntry>(local.size + remote.size)
        for (entry in local) {
            if (entry.eventId.isNotBlank()) seen[entry.eventId] = entry
        }
        var added = 0
        for (entry in remote) {
            if (entry.eventId.isNotBlank() && !seen.containsKey(entry.eventId)) {
                seen[entry.eventId] = entry
                added++
            }
        }
        return seen.values.sortedWith(compareBy({ it.timestampMs }, { it.originDeviceId }, { it.eventId })) to added
    }

    /**
     * Layer 2: Deterministic post-merge daily category cap enforcement.
     *
     * When Phone & Tablet earn offline inside the same category + logical day (e.g., `+20m` + `+20m`
     * against a `25m` daily cap), sorts earns deterministically by `(timestampMs, originDeviceId, eventId)`
     * and generates idempotent `clamp_<sourceEventId>` `CAP_CLAMPED` offset entries so net category
     * total never exceeds the cap on ANY device. Running repeatedly is a strict no-op.
     */
    fun planPostMergeCapClamping(
        events: List<SyncedTimeBankEntry>,
        policy: SyncCategoryCapPolicy,
    ): PostMergeCapClampResult {
        if (events.isEmpty() || policy.capsByCategory.isEmpty()) {
            return PostMergeCapClampResult(emptyList(), emptyList())
        }
        val deduped = LinkedHashMap<String, SyncedTimeBankEntry>(events.size)
        for (ev in events) {
            if (ev.eventId.isNotBlank() && !deduped.containsKey(ev.eventId)) {
                deduped[ev.eventId] = ev
            }
        }
        val existingIds = deduped.keys
        val existingClampsBySource = HashMap<String, Int>()
        for (ev in deduped.values) {
            if (ev.kind == "CAP_CLAMPED" && ev.sourceRef.isNotBlank()) {
                existingClampsBySource[ev.sourceRef] = (existingClampsBySource[ev.sourceRef] ?: 0) + ev.deltaMinutes
            }
        }

        val sortedEarns = deduped.values
            .filter { ev ->
                ev.deltaMinutes > 0 &&
                    ev.kind != "PIGGY_BANK_SWEEP" &&
                    ev.kind != "RE_LOCK_REFUND" &&
                    ev.kind != "SHOP_PURCHASED" &&
                    ev.kind != "CAP_CLAMPED"
            }
            .sortedWith(compareBy({ it.timestampMs }, { it.originDeviceId }, { it.eventId }))

        val runningByDayCat = HashMap<String, Int>()
        val clamps = ArrayList<SyncedTimeBankEntry>()
        val audits = ArrayList<ConflictAuditRecord>()

        for (ev in sortedEarns) {
            val category = resolveSyncedCategory(ev) ?: continue
            val cap = policy.capsByCategory[category] ?: continue
            val dayKey = logicalDayKey(ev.timestampMs, policy.timezoneId, policy.rolloverHour)
            val bucketKey = "${dayKey}::${category}"
            val currentSum = runningByDayCat[bucketKey] ?: 0
            val alreadyClampedDelta = existingClampsBySource[ev.eventId] ?: 0
            val effectiveContribution = (ev.deltaMinutes + alreadyClampedDelta).coerceAtLeast(0)
            val clampId = "clamp_${ev.eventId}"

            if (clampId in existingIds || alreadyClampedDelta < 0) {
                runningByDayCat[bucketKey] = currentSum + effectiveContribution
                continue
            }

            val projected = currentSum + ev.deltaMinutes
            if (projected > cap) {
                val allowed = (cap - currentSum).coerceAtLeast(0)
                val excess = (ev.deltaMinutes - allowed).coerceAtLeast(0)
                if (excess > 0) {
                    val clampEntry = SyncedTimeBankEntry(
                        eventId = clampId,
                        kind = "CAP_CLAMPED",
                        deltaMinutes = -excess,
                        goldDelta = 0,
                        xpDelta = 0,
                        label = "Post-merge $category daily cap (${cap}m) · -${excess}m clamped",
                        sourceRef = ev.eventId,
                        timestampMs = ev.timestampMs + 1L,
                        originDeviceId = "resolver",
                        category = category,
                        bucket = ev.bucket.ifBlank { "TODAY" },
                    )
                    clamps.add(clampEntry)
                    audits.add(
                        ConflictAuditRecord(
                            id = clampId,
                            kind = ConflictAuditKind.CAP_CLAMPED,
                            summary = "Clamped merged $category earn (${ev.label.ifBlank { ev.eventId }}) by -${excess}m to ${cap}m cap",
                            timestampMs = ev.timestampMs + 1L,
                            deviceId = ev.originDeviceId,
                            deltaMinutes = -excess,
                        ),
                    )
                    runningByDayCat[bucketKey] = currentSum + allowed
                } else {
                    runningByDayCat[bucketKey] = projected
                }
            } else {
                runningByDayCat[bucketKey] = projected
            }
        }
        return PostMergeCapClampResult(clamps, audits)
    }

    /**
     * Layer 2b: Enforces non-negative spendable balance after offline multi-device spends merge.
     * Emits idempotent `OVERDRAFT_CLAMPED` events (`overdraft_today_<dayKey>`, `overdraft_piggy_bank`)
     * + [ConflictAuditRecord] whenever merged spends exceed merged earnings (`< 0`), guaranteeing `>= 0`.
     */
    fun planPostMergeOverdraftClamping(
        events: List<SyncedTimeBankEntry>,
        policy: SyncCategoryCapPolicy = SyncCategoryCapPolicy(capsByCategory = emptyMap()),
    ): PostMergeCapClampResult {
        val deduped = mergeTimeBankEntries(emptyList(), events).first
        val existingIds = deduped.mapTo(HashSet()) { it.eventId }
        val clamps = mutableListOf<SyncedTimeBankEntry>()
        val audits = mutableListOf<ConflictAuditRecord>()

        // 1. Check TODAY bucket per logical day (excluding sweeps)
        val byDay = linkedMapOf<String, MutableList<SyncedTimeBankEntry>>()
        val piggyEntries = mutableListOf<SyncedTimeBankEntry>()
        for (ev in deduped) {
            if (ev.kind == "PIGGY_BANK_SWEEP" || ev.bucket == "PIGGY_BANK") {
                piggyEntries.add(ev)
            } else {
                val dayKey = logicalDayKey(ev.timestampMs, policy.timezoneId, policy.rolloverHour)
                byDay.getOrPut(dayKey) { mutableListOf() }.add(ev)
            }
        }

        for ((dayKey, dayEvents) in byDay) {
            val net = dayEvents.sumOf { it.deltaMinutes }
            val clampId = "overdraft_today_$dayKey"
            if (net < 0 && clampId !in existingIds) {
                val deficit = -net
                val maxTs = (dayEvents.maxOfOrNull { it.timestampMs } ?: 0L) + 1L
                val lastSpendDevice = dayEvents.lastOrNull { it.deltaMinutes < 0 }?.originDeviceId ?: "resolver"
                clamps.add(
                    SyncedTimeBankEntry(
                        eventId = clampId,
                        kind = "OVERDRAFT_CLAMPED",
                        deltaMinutes = deficit,
                        goldDelta = 0,
                        xpDelta = 0,
                        label = "Post-merge overdraft clamped ($dayKey: +${deficit}m → 0m)",
                        sourceRef = dayKey,
                        timestampMs = maxTs,
                        originDeviceId = "resolver",
                        category = "",
                        bucket = "TODAY",
                    ),
                )
                audits.add(
                    ConflictAuditRecord(
                        id = clampId,
                        kind = ConflictAuditKind.OVERDRAFT_CLAMPED,
                        summary = "Clamped offline overspend on $dayKey by +${deficit}m to keep Time Bank non-negative",
                        timestampMs = maxTs,
                        deviceId = lastSpendDevice,
                        deltaMinutes = deficit,
                    ),
                )
            }
        }

        // 2. Check PIGGY_BANK bucket net balance
        val piggyNet = piggyEntries.sumOf { it.deltaMinutes }
        val piggyClampId = "overdraft_piggy_bank"
        if (piggyNet < 0 && piggyClampId !in existingIds) {
            val deficit = -piggyNet
            val maxTs = (piggyEntries.maxOfOrNull { it.timestampMs } ?: 0L) + 1L
            val lastSpendDevice = piggyEntries.lastOrNull { it.deltaMinutes < 0 }?.originDeviceId ?: "resolver"
            clamps.add(
                SyncedTimeBankEntry(
                    eventId = piggyClampId,
                    kind = "OVERDRAFT_CLAMPED",
                    deltaMinutes = deficit,
                    goldDelta = 0,
                    xpDelta = 0,
                    label = "Post-merge Piggy Bank overdraft clamped (+${deficit}m → 0m)",
                    sourceRef = "piggy_bank",
                    timestampMs = maxTs,
                    originDeviceId = "resolver",
                    category = "",
                    bucket = "PIGGY_BANK",
                ),
            )
            audits.add(
                ConflictAuditRecord(
                    id = piggyClampId,
                    kind = ConflictAuditKind.OVERDRAFT_CLAMPED,
                    summary = "Clamped offline Piggy Bank overspend by +${deficit}m to 0m",
                    timestampMs = maxTs,
                    deviceId = lastSpendDevice,
                    deltaMinutes = deficit,
                ),
            )
        }

        return PostMergeCapClampResult(clamps, audits)
    }

    /** Layer 4: Extracts the newest `EMERGENCY_OVERRIDE` timestamp across merged devices for cooldown sync. */
    fun maxEmergencyOverrideTimestamp(events: List<SyncedTimeBankEntry>): Long =
        events.filter { it.kind == "EMERGENCY_OVERRIDE" }.maxOfOrNull { it.timestampMs } ?: 0L

    /**
     * Layer 4: Merges wall-clock [LockdownSyncState] envelopes across devices using LWW
     * `(lamportClock, updatedAtMs, originDeviceId)`.
     */
    fun mergeLockdownState(
        local: LockdownSyncState?,
        remote: LockdownSyncState?,
    ): LockdownSyncState? {
        if (local == null) return remote
        if (remote == null) return local
        return if (remote.version > local.version) remote else local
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
     * Layer 6: Merges [SyncedAppearanceState] across Phone & Tablet via Lamport LWW `(version)`.
     * Returns `(winner, changedFromLocal)`.
     */
    fun mergeAppearanceState(
        local: SyncedAppearanceState?,
        remote: SyncedAppearanceState?,
    ): Pair<SyncedAppearanceState?, Boolean> {
        if (local == null) return remote to (remote != null)
        if (remote == null) return local to false
        return if (remote.version > local.version) {
            remote to (remote != local)
        } else {
            local to false
        }
    }

    /**
     * Resolves a remote Focus Session's logical tier into this device's local Curbox group target
     * with Tier 1 / Tier 2 single-group fallback.
     */
    fun resolveLocalCurboxTarget(
        session: ActiveFocusSyncState,
        localMap: LocalCurboxGroupMap,
    ): LocalCurboxGroupTarget? = localMap.resolveTierTargets(session.logicalLockTier)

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
        var timeBank = emptyList<SyncedTimeBankEntry>()
        val taskMap = LinkedHashMap<String, SyncedTaskRecord>()
        val proofMap = LinkedHashMap<String, SyncedProofMetadata>()
        var activeFocus: ActiveFocusSyncState? = null
        var lockdownState: LockdownSyncState? = null
        var appearanceState: SyncedAppearanceState? = null
        val prefs = LinkedHashMap<String, String>()

        for (d in deltas.sortedBy { it.lamportClock }) {
            val cleanDelta = sanitizeIncomingEnvelope(d, nowMs).envelope
            ledger = mergeLedgerEvents(ledger, cleanDelta.ledgerEvents).first
            timeBank = mergeTimeBankEntries(timeBank, cleanDelta.timeBankEntries).first
            for (t in cleanDelta.tasks) {
                taskMap[t.id] = mergeTask(taskMap[t.id], t).winner
            }
            for (p in cleanDelta.proofMetadata) {
                proofMap[p.targetId] = mergeProof(proofMap[p.targetId], p).winner
            }
            activeFocus = mergeActiveFocus(activeFocus, cleanDelta.activeFocus)
            lockdownState = mergeLockdownState(lockdownState, cleanDelta.lockdownState)
            appearanceState = mergeAppearanceState(appearanceState, cleanDelta.appearanceState).first
            prefs.putAll(sanitizeSharedPrefs(cleanDelta.sharedPrefsSnapshot))
        }

        return SyncDeltaEnvelope(
            originDeviceId = originDeviceId,
            originDeviceLabel = originDeviceLabel,
            lamportClock = newClock,
            createdAtMs = nowMs,
            isCompactionSnapshot = true,
            ledgerEvents = ledger,
            timeBankEntries = timeBank,
            tasks = taskMap.values.toList(),
            proofMetadata = proofMap.values.toList(),
            activeFocus = activeFocus,
            lockdownState = lockdownState,
            appearanceState = appearanceState,
            sharedPrefsSnapshot = prefs,
        )
    }
}

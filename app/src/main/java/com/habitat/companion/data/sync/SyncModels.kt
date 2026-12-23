package com.habitat.companion.data.sync

import com.habitat.companion.ui.state.ProofVerificationState
import kotlinx.serialization.Serializable

/**
 * Canonical sync transport options — 100% free, zero billing card required.
 */
enum class SyncTransportKind(val label: String, val subtitle: String) {
    UNSET("Not configured", "Choose a sync method for Phone & Tablet"),
    DRIVE_APPDATA("Google Drive (appDataFolder)", "Private hidden app folder · Works anywhere on cellular & Wi-Fi"),
    SAF_FOLDER("Synced Folder / Syncthing", "100% local cloud-free P2P via Android SAF"),
    MANUAL_JSONL("Manual .jsonl Export / Import", "Use LocalSend or file share whenever you want"),
}

/** Operational health state of the active cross-device sync transport. */
enum class SyncHealthState {
    UNCONFIGURED,
    IDLE_SYNCED,
    SYNCING,
    OFFLINE_PENDING,
    AUTH_NEEDED,
    ERROR,
}

/** Independently toggleable sync data streams inside [SyncDeltaEnvelope]. */
enum class SyncCategory {
    LEDGER,
    AGENDA_TASKS,
    PROGRESSION_BOSS,
    FOCUS_SESSION,
    APPEARANCE_PREFS,
    PROOF_PHOTOS,
}

/** Device-agnostic lock group tiers mapped locally via [LocalCurboxGroupMap]. */
enum class LogicalLockTier(val label: String) {
    NONE("None"),
    SOCIAL("Social"),
    VIDEO("Video"),
    GAMES("Games"),
    STUDY_ALLOWLIST("Study Allowlist"),
}

/** Synchronized lifecycle phase of a cross-device focus session. */
enum class SyncFocusState {
    IDLE,
    ACTIVE,
    PAUSED,
    COMPLETED,
    CANCELLED,
}

/**
 * Total-order version tuple for deterministic Last-Write-Wins (LWW) conflict resolution:
 * compares `(lamportClock, updatedAtMs, originDeviceId)` lexicographically.
 */
@Serializable
data class SyncVersion(
    val lamportClock: Long = 0L,
    val updatedAtMs: Long = 0L,
    val originDeviceId: String = "",
) : Comparable<SyncVersion> {
    override fun compareTo(other: SyncVersion): Int {
        val c1 = lamportClock.compareTo(other.lamportClock)
        if (c1 != 0) return c1
        val c2 = updatedAtMs.compareTo(other.updatedAtMs)
        if (c2 != 0) return c2
        return originDeviceId.compareTo(other.originDeviceId)
    }
}

@Serializable
data class SyncCategoryToggles(
    val ledger: Boolean = true,
    val agendaTasks: Boolean = true,
    val progressionBoss: Boolean = true,
    val focusSession: Boolean = true,
    val appearancePrefs: Boolean = true,
    val proofPhotos: Boolean = true,
    val wifiOnlyProofPhotos: Boolean = true,
)

@Serializable
data class LocalCurboxGroupTarget(
    val focusGroupId: String = "",
    val appBlockerGroupId: String = "",
    val grayscaleGroupId: String = "",
    val keywordGroupId: String = "",
)

/**
 * Per-device mapping from synced logical lock tiers to local Curbox group IDs.
 * Never overwritten by remote devices because group IDs differ per install.
 */
@Serializable
data class LocalCurboxGroupMap(
    val mappings: Map<String, LocalCurboxGroupTarget> = emptyMap(),
) {
    fun targetFor(tier: LogicalLockTier): LocalCurboxGroupTarget? =
        mappings[tier.name]?.takeIf {
            it.focusGroupId.isNotBlank() ||
                it.appBlockerGroupId.isNotBlank() ||
                it.grayscaleGroupId.isNotBlank() ||
                it.keywordGroupId.isNotBlank()
        }

    fun withMapping(tier: LogicalLockTier, target: LocalCurboxGroupTarget): LocalCurboxGroupMap =
        copy(mappings = mappings + (tier.name to target))
}

@Serializable
data class SyncedLedgerEvent(
    val eventId: String,
    val type: String,
    val timestampMs: Long,
    val origin: String,
    val payloadJson: String,
    val originDeviceId: String = "",
)

@Serializable
data class SyncedTaskRecord(
    val id: String,
    val source: String,
    val externalId: String = "",
    val listId: String = "",
    val listTitle: String = "",
    val title: String = "",
    val notes: String = "",
    val dueLabel: String = "",
    val dueMs: Long? = null,
    val durationMinutes: Int = 25,
    val focusPreset: String = "MCQ_SPRINT",
    val includedInHabitat: Boolean = true,
    val status: String = "OPEN",
    val assignedRole: String = "",
    val proofRequired: Boolean = false,
    val proofVerificationState: String = ProofVerificationState.NONE.name,
    val proofSha256: String? = null,
    val proofChallengePrompt: String = "",
    val proofAiReason: String = "",
    val proofAiConfidence: Float = 0f,
    val proofVerifiedAtMs: Long? = null,
    val rewardClaimed: Boolean = false,
    val version: SyncVersion = SyncVersion(),
    val deletedAtMs: Long = 0L,
    /** True when user explicitly started a fresh Retake after a prior verification. */
    val isExplicitRetake: Boolean = false,
)

@Serializable
data class SyncedProofMetadata(
    val targetId: String,
    val targetKind: String,
    val targetTitle: String,
    val sha256: String,
    val byteSize: Long,
    val verifiedAtMs: Long,
    val rewardClaimed: Boolean,
    val verificationState: String,
    val challengePrompt: String = "",
    val aiReason: String = "",
    val aiConfidence: Float = 0f,
    val version: SyncVersion = SyncVersion(),
    val deletedAtMs: Long = 0L,
    val isExplicitRetake: Boolean = false,
)

/**
 * Wall-clock anchored active Focus Session — never syncs ticking countdown integers.
 * Both Galaxy S21 FE and Honor Pad 10 derive the exact same remaining time locally.
 */
@Serializable
data class ActiveFocusSyncState(
    val sessionId: String = "",
    val state: SyncFocusState = SyncFocusState.IDLE,
    val logicalLockTier: LogicalLockTier = LogicalLockTier.NONE,
    val linkedTaskId: String = "",
    val linkedTitle: String = "",
    val startedAtEpochMs: Long = 0L,
    val endsAtEpochMs: Long = 0L,
    val pausedRemainingMs: Long = 0L,
    val version: SyncVersion = SyncVersion(),
) {
    fun remainingMsAt(nowEpochMs: Long): Long = when (state) {
        SyncFocusState.ACTIVE -> (endsAtEpochMs - nowEpochMs).coerceAtLeast(0L)
        SyncFocusState.PAUSED -> pausedRemainingMs.coerceAtLeast(0L)
        SyncFocusState.IDLE, SyncFocusState.COMPLETED, SyncFocusState.CANCELLED -> 0L
    }

    fun isExpiredAt(nowEpochMs: Long): Boolean =
        state == SyncFocusState.ACTIVE && endsAtEpochMs > 0L && nowEpochMs >= endsAtEpochMs
}

/**
 * Per-device owned heartbeat/cursor file (`device_<deviceId>.json`).
 * Written ONLY by its owning device so Drive `appDataFolder` / SAF never has mutable-manifest races.
 */
@Serializable
data class DeviceHeartbeat(
    val deviceId: String,
    val deviceLabel: String,
    val model: String,
    val appVersion: String = "1.0.0",
    val lastSeenMs: Long,
    val latestLamportClock: Long,
    val latestDeltaFile: String = "",
    val activeFocus: ActiveFocusSyncState? = null,
    val availableProofHashes: List<String> = emptyList(),
)

/**
 * Immutable per-device delta file envelope (`delta_<deviceId>_<clock>.jsonl.gz`).
 * Never contains API keys, OAuth tokens, Keystore ciphertext, or per-device hardware secrets.
 */
@Serializable
data class SyncDeltaEnvelope(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val originDeviceId: String,
    val originDeviceLabel: String,
    val lamportClock: Long,
    val createdAtMs: Long,
    val isCompactionSnapshot: Boolean = false,
    val ledgerEvents: List<SyncedLedgerEvent> = emptyList(),
    val tasks: List<SyncedTaskRecord> = emptyList(),
    val proofMetadata: List<SyncedProofMetadata> = emptyList(),
    val activeFocus: ActiveFocusSyncState? = null,
    val sharedPrefsSnapshot: Map<String, String> = emptyMap(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1

        fun deltaFileName(deviceId: String, lamportClock: Long): String {
            val safeId = sanitizeFileToken(deviceId)
            return "delta_${safeId}_${lamportClock}.jsonl.gz"
        }

        fun deviceFileName(deviceId: String): String {
            val safeId = sanitizeFileToken(deviceId)
            return "device_${safeId}.json"
        }

        fun proofMediaFileName(sha256: String): String {
            val safeHash = sanitizeFileToken(sha256.lowercase())
            return "proof_${safeHash}.jpg"
        }

        fun sanitizeFileToken(raw: String): String =
            raw.replace(Regex("[^A-Za-z0-9_-]"), "_").take(64).ifBlank { "unknown" }
    }
}

data class SyncStatusSnapshot(
    val health: SyncHealthState = SyncHealthState.UNCONFIGURED,
    val transport: SyncTransportKind = SyncTransportKind.UNSET,
    val deviceId: String = "",
    val deviceLabel: String = "",
    val pendingOutboxCount: Int = 0,
    val lastSyncedAtMs: Long = 0L,
    val lastMergedCount: Int = 0,
    val lastConflictCount: Int = 0,
    val statusMessage: String = "Sync not configured yet",
    val registeredDevices: List<DeviceHeartbeat> = emptyList(),
    val needsAuthReconnect: Boolean = false,
)

data class SyncRunSummary(
    val ok: Boolean,
    val pulledFiles: Int = 0,
    val pushedFiles: Int = 0,
    val mergedTasks: Int = 0,
    val mergedLedgerEvents: Int = 0,
    val mergedProofs: Int = 0,
    val conflictsResolved: Int = 0,
    val photosDownloaded: Int = 0,
    val photosUploaded: Int = 0,
    val authNeeded: Boolean = false,
    val message: String = "",
)

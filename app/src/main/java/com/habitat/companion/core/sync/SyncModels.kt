package com.habitat.companion.core.sync

import com.habitat.companion.feature.tasks.ProofVerificationState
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
    TIER_1("Tier 1"),
    TIER_2("Tier 2"),
    SOCIAL("Social"),
    VIDEO("Video"),
    GAMES("Games"),
    STUDY_ALLOWLIST("Study Allowlist"),
}

/** High-level synchronized lockdown posture across phone and tablet. */
enum class SyncLockdownMode(val label: String) {
    LOCKED("Locked"),
    STUDY_FOCUS("Study Focus"),
    BUM_TIME_ACTIVE("Bum Time Active"),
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
    val lockdown: Boolean = true,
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
) {
    /** Returns `true` when at least one Curbox group ID is configured on this device. */
    fun hasAnyGroup(): Boolean =
        focusGroupId.isNotBlank() ||
            appBlockerGroupId.isNotBlank() ||
            grayscaleGroupId.isNotBlank() ||
            keywordGroupId.isNotBlank()
}

/**
 * Per-device mapping from synced logical lock tiers to local Curbox group IDs.
 * Never overwritten by remote devices because group IDs differ per install.
 */
@Serializable
data class LocalCurboxGroupMap(
    val mappings: Map<String, LocalCurboxGroupTarget> = emptyMap(),
) {
    fun targetFor(tier: LogicalLockTier): LocalCurboxGroupTarget? =
        mappings[tier.name]?.takeIf { it.hasAnyGroup() }

    /**
     * Resolves a lock tier with graceful single-group fallback:
     * 1. Exact [tier] mapping if configured.
     * 2. Tier 1 <-> Tier 2 peer mapping if only one primary tier exists.
     * 3. Legacy `SOCIAL` / `STUDY_ALLOWLIST` / `VIDEO` / `GAMES` mappings.
     * 4. The sole non-empty mapping if only a single Curbox group is mapped on this device.
     */
    fun resolveTierTargets(tier: LogicalLockTier): LocalCurboxGroupTarget? {
        if (tier == LogicalLockTier.NONE) return null
        targetFor(tier)?.let { return it }
        val fallbackOrder = when (tier) {
            LogicalLockTier.TIER_1 -> listOf(LogicalLockTier.SOCIAL, LogicalLockTier.STUDY_ALLOWLIST, LogicalLockTier.TIER_2)
            LogicalLockTier.TIER_2 -> listOf(LogicalLockTier.TIER_1, LogicalLockTier.VIDEO, LogicalLockTier.GAMES, LogicalLockTier.SOCIAL)
            else -> listOf(LogicalLockTier.TIER_1, LogicalLockTier.TIER_2, LogicalLockTier.SOCIAL)
        }
        for (candidate in fallbackOrder) {
            targetFor(candidate)?.let { return it }
        }
        return mappings.values.firstOrNull { it.hasAnyGroup() }
    }

    /** Returns distinct configured lockdown targets across Tier 1/Tier 2 (or single-group fallback). */
    fun allLockdownTargets(): List<LocalCurboxGroupTarget> {
        val preferred = listOf(LogicalLockTier.TIER_1, LogicalLockTier.TIER_2)
            .mapNotNull { targetFor(it) }
        if (preferred.isNotEmpty()) return preferred.distinct()
        return mappings.values.filter { it.hasAnyGroup() }.distinct()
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

/**
 * Append-only Time Bank entry synced across devices and deduplicated strictly by [eventId].
 * Placed in `core/sync/` so `core/` does not depend on `feature/lockdown/`.
 */
@Serializable
data class SyncedTimeBankEntry(
    val eventId: String,
    val kind: String,
    val deltaMinutes: Int,
    val goldDelta: Int = 0,
    val xpDelta: Int = 0,
    val label: String,
    val sourceRef: String = "",
    val timestampMs: Long,
    val originDeviceId: String = "",
    val category: String = "",
    val bucket: String = "TODAY",
)

/**
 * Wall-clock anchored Lockdown envelope shared between phone and tablet.
 * Carries no ticking countdown integers — every device computes remaining time locally.
 */
@Serializable
data class LockdownSyncState(
    val mode: SyncLockdownMode = SyncLockdownMode.LOCKED,
    val sessionId: String = "",
    val startedAtEpochMs: Long = 0L,
    val endsAtEpochMs: Long = 0L,
    val activeTier: LogicalLockTier = LogicalLockTier.TIER_1,
    val grantedMinutes: Int = 0,
    val isEmergencyOverride: Boolean = false,
    val version: SyncVersion = SyncVersion(),
) {
    /** Monotonic Lamport clock convenience accessor. */
    val lamportClock: Long get() = version.lamportClock

    /** Owning device identifier convenience accessor. */
    val originDeviceId: String get() = version.originDeviceId

    /** Returns non-negative milliseconds remaining for timed unlock states. */
    fun remainingMsAt(nowEpochMs: Long): Long = when (mode) {
        SyncLockdownMode.BUM_TIME_ACTIVE,
        SyncLockdownMode.STUDY_FOCUS -> (endsAtEpochMs - nowEpochMs).coerceAtLeast(0L)
        SyncLockdownMode.LOCKED -> 0L
    }

    /** Returns `true` when an unlocked Bum Time window has elapsed by wall-clock time. */
    fun isExpiredAt(nowEpochMs: Long): Boolean =
        mode == SyncLockdownMode.BUM_TIME_ACTIVE && endsAtEpochMs > 0L && nowEpochMs >= endsAtEpochMs

    /** Returns `true` while an unlocked Bum Time window is currently active. */
    fun isBumTimeActiveAt(nowEpochMs: Long): Boolean =
        mode == SyncLockdownMode.BUM_TIME_ACTIVE && endsAtEpochMs > nowEpochMs
}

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
    val lockdownState: LockdownSyncState? = null,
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
    val timeBankEntries: List<SyncedTimeBankEntry> = emptyList(),
    val tasks: List<SyncedTaskRecord> = emptyList(),
    val proofMetadata: List<SyncedProofMetadata> = emptyList(),
    val activeFocus: ActiveFocusSyncState? = null,
    val lockdownState: LockdownSyncState? = null,
    val appearanceState: SyncedAppearanceState? = null,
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

/**
 * Cross-device LWW theme and visual presentation state synced safely when `appearancePrefs` is enabled.
 * Never carries API keys, OAuth credentials, or per-device hardware secrets.
 */
@Serializable
data class SyncedAppearanceState(
    val themePreset: String = "PAPER",
    val polarity: String = "LIGHT",
    val themeTone: String = "STANDARD",
    val amoledInk: Boolean = false,
    val cardOpacityOverride: Float? = null,
    val customPaletteJson: String? = null,
    val shapeProfile: String = "SOFT",
    val surfaceStyle: String = "TONAL",
    val accentIntensity: String = "SUBTLE",
    val densityPreset: String = "COMFORTABLE",
    val uiDensity: String = "REGULAR",
    val motionPreset: String = "SNAPPY",
    val dotMatrixPattern: String = "OFF",
    val dotMatrixIntensity: String = "SUBTLE",
    val equippedPalette: String = "NOTHING_MONO",
    val equippedRipple: String = "CLASSIC_WAVE",
    val monochromeSettingsIcons: Boolean = false,
    val styleMode: String = "normal_soft",
    val ambientDustParticlesEnabled: Boolean = false,
    val engravedSerifEnabled: Boolean = false,
    val cornerFiligreeEnabled: Boolean = false,
    val ambientParallaxEnabled: Boolean = false,
    val challengesAndBossesEnabled: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val bumTimeShowArt: Boolean = true,
    val homeCardArtSource: String = "ARCHIVAL_FOCUS_ART",
    val homeFocusArtworkId: String = "STARLIGHT_SANCTUM",
    val showBossCardOnHome: Boolean = false,
    val motionCalibration: String = "EXPRESSIVE",
    val bounceIntensity: Float = 0.72f,
    val shapeMorphAmount: Float = 0.72f,
    val colorVibrancy: Float = 0.70f,
    val cornerRoundness: Float = 0.65f,
    // Phase 8 Metrolist-grade synced appearance, layout & physics fields (per-device display prefs stay strictly local)
    val themeDisplayMode: String = "AUTO",
    val paletteStyleMode: String = "EXPRESSIVE",
    val colorsFromArtwork: Boolean = false,
    val materialYouEnabled: Boolean = false,
    val seedHexOverride: String? = null,
    val typographyPairing: String = "EDITORIAL_MIXED",
    val bossArtColorMode: String = "FOLLOW_APP_THEME",
    val actionsAtBottom: Boolean = false,
    val navigationChromeStyle: String = "FLOATING_PILL",
    val floatingLiveFocusBarEnabled: Boolean = true,
    val liveFocusCookieShape: Boolean = true,
    val liveFocusRotateActive: Boolean = true,
    val liveFocusProgressRing: Boolean = true,
    val immersiveHeroEnabled: Boolean = false,
    val homeArtOpacity: Float = 0.50f,
    val cornerShapeFamily: String = "SQUIRCLE",
    val groupedStackGap: String = "TIGHT_2DP",
    val surfaceContrast: String = "OUTLINED_INK",
    val monochromeControls: Boolean = false,
    val sliderStyle: String = "STANDARD",
    val sliderThicknessDp: Float = 4f,
    val particleBurstMode: String = "SUBTLE",
    val transitionStyle: String = "TELEPORT_MORPH",
    val magneticPullDepth: Float = 0.68f,
    val springBounceDamping: Float = 0.48f,
    val transitionSpeed: Float = 1.0f,
    val hapticStrength: String = "CRISP",
    val bossIdleAmplitude: Float = 0.75f,
    val bossHitReactionIntensity: Float = 0.85f,
    val artAnimationsEnabled: Boolean = true,
    // Phase 10 synced visual gesture/transition/physics fields (edgeGuardDp stays STRICTLY per-device!)
    val swipeMainTabsEnabled: Boolean = true,
    val swipeSubTabsEnabled: Boolean = true,
    val tabTransitionStyle: String = "ELASTIC_SLIDE",
    val tabIndicatorStyle: String = "RUBBER_BAND_PILL",
    val tabSwitchSpeed: String = "BALANCED",
    val animateTabOnTap: Boolean = true,
    val wrapAroundTabs: Boolean = false,
    val buttonPhysicsProfile: String = "MAGNETIC_VIBRANT",
    val touchPointRimGlowEnabled: Boolean = true,
    val neighborMagneticRippleEnabled: Boolean = true,
    val lockedShakeEnabled: Boolean = true,
    val homePullDownAction: String = "QUICK_COMMAND",
    val topStripSwipeAction: String = "QUICK_COMMAND",
    val tabDoubleTapAction: String = "SCROLL_TOP_OR_RESET",
    val tabLongPressAction: String = "QUICK_ACTION",
    val bossStageVerticalSwipeEnabled: Boolean = true,
    val taskSwipeRightAction: String = "COMPLETE",
    val taskSwipeLeftAction: String = "DEFER_ONE_DAY",
    val showGestureHints: Boolean = true,
    val swipeResistance: Float = 1.0f,
    val springSnappiness: String = "BALANCED",
    val parallaxDepth: Float = 0.55f,
    val tiltIntensity: Float = 0.70f,
    val buttonPressDepth: Float = 0.94f,
    val reboundBounce: Float = 0.65f,
    val magneticPullDp: Float = 4.0f,
    val vibranceRimGlow: Float = 0.85f,
    val version: SyncVersion = SyncVersion(),
)

/** Classification of deterministic conflict resolutions & anti-cheat clamps applied during merge. */
@Serializable
enum class ConflictAuditKind(val label: String) {
    CAP_CLAMPED("Daily Cap Clamped"),
    OVERDRAFT_CLAMPED("Overdraft Clamped"),
    CLOCK_SKEW_CLAMPED("Clock Tamper Clamped"),
    WINDOW_CLAMPED("Unlock Window Clamped"),
    TOMBSTONE_WON("Tombstone Preserved"),
    PROOF_PRESERVED("AI Proof Preserved"),
}

/** Transparent, user-inspectable conflict resolution audit log entry stored locally in [SyncPrefsStore]. */
@Serializable
data class ConflictAuditRecord(
    val id: String,
    val kind: ConflictAuditKind,
    val summary: String,
    val timestampMs: Long,
    val deviceId: String = "",
    val deltaMinutes: Int = 0,
)

/**
 * Paired peer credential stored strictly inside backup-excluded local preferences (`habitat_sync_prefs`).
 * Strips secrets before any `.jsonl` or Drive export.
 */
@Serializable
data class LanPairedPeer(
    val peerDeviceId: String,
    val peerLabel: String,
    val sharedKeyB64: String,
    val pairedAtMs: Long,
)

/** Runtime state of a peer currently advertising `_habitat-sync._tcp.` on the same LAN. */
data class LanDiscoveredPeer(
    val serviceName: String,
    val deviceId: String,
    val deviceLabel: String,
    val host: String,
    val port: Int,
    val isPaired: Boolean,
    val lastSeenMs: Long,
)

/** Operational status of Layer 1 Instant LAN Sync (`_habitat-sync._tcp.`). */
enum class LanTransportState {
    STOPPED,
    NO_WIFI,
    DISCOVERING,
    PEERS_FOUND,
    SYNCED,
    ISOLATED_OR_UNAVAILABLE,
}

/** Human-readable receipt logged after every sync run (never bare `↑ 0 ↓ 1`). */
@Serializable
data class SyncReceiptEntry(
    val id: String,
    val timestampMs: Long,
    val transportLabel: String,
    val peerSummary: String,
    val deltaSummary: String,
    val ok: Boolean,
)

/** Compact entry inside Google Drive `appDataFolder/devices.json`. */
@Serializable
data class DeviceRegistryEntry(
    val deviceId: String,
    val deviceName: String,
    val model: String = "",
    val vclock: Long = 0L,
    val lastSyncedAtMs: Long = 0L,
)

/** Shared device registry document stored in Google Drive `appDataFolder/devices.json`. */
@Serializable
data class DeviceRegistryDocument(
    val schemaVersion: Int = 1,
    val updatedAtMs: Long = 0L,
    val devices: List<DeviceRegistryEntry> = emptyList(),
)

/** Parsed host:port pair for manual LAN pairing / AP-isolation fallback. */
data class ParsedHostPort(
    val host: String,
    val port: Int,
)

/** Pure-JVM helper parsing manual `IP:Port` (defaults to [defaultPort] when port omitted). */
fun parseManualHostPort(raw: String, defaultPort: Int = DEFAULT_LAN_SYNC_PORT): ParsedHostPort? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val ipv6Match = Regex("^\\[([0-9a-fA-F:]+)](?::(\\d{1,5}))?$").matchEntire(trimmed)
    if (ipv6Match != null) {
        val host = ipv6Match.groupValues[1]
        val port = ipv6Match.groupValues[2].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: defaultPort
        if (port !in 1..65535) return null
        return ParsedHostPort(host = "[$host]", port = port)
    }
    val parts = trimmed.split(":")
    if (parts.size > 2) return null
    val host = parts[0].trim()
    if (host.isEmpty() || host.contains(" ") || host.contains("/") || host.contains("\\")) return null
    val port = if (parts.size == 2) {
        parts[1].trim().toIntOrNull() ?: return null
    } else {
        defaultPort
    }
    if (port !in 1..65535) return null
    return ParsedHostPort(host = host, port = port)
}

/** Deterministic URI payload encoded into the LAN pairing QR card. */
fun formatLanPairingQrPayload(
    deviceId: String,
    deviceName: String,
    localIp: String,
    port: Int,
    code: String,
    ttlSeconds: Int = 300,
): String {
    val safeName = deviceName.replace("&", " ").replace("=", " ").trim()
    val endpoint = if (localIp.isNotBlank() && port > 0) "$localIp:$port" else ""
    return "habitat-pair://v1?id=${deviceId.take(16)}&name=$safeName&ep=$endpoint&code=$code&ttl=$ttlSeconds"
}

/** Builds a plain-English receipt message summarizing what moved during sync (never bare `↑ 0 ↓ 1`). */
fun formatSyncDeltaMessage(
    peerLabel: String?,
    pulledFiles: Int,
    pushedFiles: Int,
    mergedTasks: Int,
    mergedTimeBank: Int,
    appearanceChanged: Boolean,
    focusChanged: Boolean,
    lockdownChanged: Boolean,
    photosDownloaded: Int,
    photosUploaded: Int,
    conflictsResolved: Int,
): String {
    val pulledParts = buildList {
        if (mergedTasks > 0) add("$mergedTasks task${if (mergedTasks == 1) "" else "s"}")
        if (mergedTimeBank > 0) add("$mergedTimeBank time entry${if (mergedTimeBank == 1) "" else "s"}".replace("entrys", "entries"))
        if (appearanceChanged) add("1 theme update")
        if (focusChanged) add("focus timer")
        if (lockdownChanged) add("lock state")
        if (photosDownloaded > 0) add("$photosDownloaded proof photo${if (photosDownloaded == 1) "" else "s"}")
    }
    val pushedParts = buildList {
        if (pushedFiles > 0) add("$pushedFiles local change${if (pushedFiles == 1) "" else "s"}")
        if (photosUploaded > 0) add("$photosUploaded photo${if (photosUploaded == 1) "" else "s"}")
    }
    val peerSuffix = peerLabel?.takeIf { it.isNotBlank() }?.let { " with $it" }.orEmpty()
    val conflictNote = if (conflictsResolved > 0) " · $conflictsResolved conflict${if (conflictsResolved == 1) "" else "s"} resolved" else ""
    return when {
        pulledParts.isEmpty() && pushedParts.isEmpty() && pulledFiles == 0 && pushedFiles == 0 ->
            "Up to date$peerSuffix — no new changes$conflictNote"
        pulledParts.isEmpty() && pulledFiles > 0 && pushedParts.isEmpty() ->
            "Checked $pulledFiles update${if (pulledFiles == 1) "" else "s"}$peerSuffix — already up to date$conflictNote"
        else -> {
            val down = if (pulledParts.isNotEmpty()) {
                "Received ${pulledParts.joinToString(", ")}" + (peerLabel?.takeIf { it.isNotBlank() }?.let { " from $it" }.orEmpty())
            } else {
                null
            }
            val up = if (pushedParts.isNotEmpty()) "Sent ${pushedParts.joinToString(", ")}" else null
            listOfNotNull(down, up).joinToString(" · ") + conflictNote
        }
    }
}

const val DEFAULT_LAN_SYNC_PORT: Int = 47821

data class LanSyncSnapshot(
    val state: LanTransportState = LanTransportState.STOPPED,
    val port: Int = 0,
    val localIp: String = "",
    val scanRemainingSeconds: Int = 0,
    val statusDetail: String = "LAN sync idle",
    val discoveredPeers: List<LanDiscoveredPeer> = emptyList(),
    val pairedPeers: List<LanPairedPeer> = emptyList(),
    val incomingVaultsCount: Int = 0,
)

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
    val recentReceipts: List<SyncReceiptEntry> = emptyList(),
    val needsAuthReconnect: Boolean = false,
)

data class SyncRunSummary(
    val ok: Boolean,
    val pulledFiles: Int = 0,
    val pushedFiles: Int = 0,
    val mergedTasks: Int = 0,
    val mergedLedgerEvents: Int = 0,
    val mergedTimeBankEntries: Int = 0,
    val mergedProofs: Int = 0,
    val conflictsResolved: Int = 0,
    val photosDownloaded: Int = 0,
    val photosUploaded: Int = 0,
    val authNeeded: Boolean = false,
    val message: String = "",
)

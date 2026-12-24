package com.habitat.companion.core.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.habitat.companion.core.diag.HabitatDiag
import com.habitat.companion.core.database.HabitatTasksDatabase
import com.habitat.companion.feature.tasks.ProofVerificationState
import com.habitat.companion.feature.tasks.TaskFocusPreset
import com.habitat.companion.feature.tasks.TaskItemSource
import com.habitat.companion.feature.tasks.UnifiedTaskItem
import com.habitat.companion.feature.tasks.UnifiedTaskStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Local-first sync coordinator orchestrating pull -> deterministic merge -> apply -> push outbox
 * -> per-device heartbeat -> optional Wi-Fi-only proof photo sync -> periodic delta compaction.
 */
class SyncCoordinator(
    private val context: Context,
    private val tasksDb: HabitatTasksDatabase,
    val prefsStore: SyncPrefsStore,
    private val driveTransport: DriveAppDataTransport,
    private val safTransport: SafFolderTransport,
    private val onRemoteFocusUpdated: suspend (ActiveFocusSyncState) -> Unit = {},
    private val onRemoteTimeBankMerged: suspend (List<SyncedTimeBankEntry>) -> Unit = {},
    private val onRemoteLockdownUpdated: suspend (LockdownSyncState) -> Unit = {},
    private val onRemoteAppearanceUpdated: suspend (SyncedAppearanceState) -> Unit = {},
    private val capPolicyProvider: () -> SyncMergeEngine.SyncCategoryCapPolicy = {
        SyncMergeEngine.SyncCategoryCapPolicy(emptyMap())
    },
    private val localTimeBankSnapshotProvider: () -> List<SyncedTimeBankEntry> = { emptyList() },
    private val onTasksChanged: () -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val syncMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _status = MutableStateFlow(buildInitialStatus())
    val status: StateFlow<SyncStatusSnapshot> = _status.asStateFlow()

    private fun buildInitialStatus(): SyncStatusSnapshot {
        val transport = prefsStore.getTransport()
        val authNeeded = transport == SyncTransportKind.DRIVE_APPDATA && prefsStore.isDriveAuthNeeded()
        val pending = runCatching { tasksDb.countOutbox() }.getOrDefault(0)
        val health = when {
            transport == SyncTransportKind.UNSET -> SyncHealthState.UNCONFIGURED
            authNeeded -> SyncHealthState.AUTH_NEEDED
            pending > 0 -> SyncHealthState.OFFLINE_PENDING
            else -> SyncHealthState.IDLE_SYNCED
        }
        return SyncStatusSnapshot(
            health = health,
            transport = transport,
            deviceId = prefsStore.deviceId,
            deviceLabel = prefsStore.getDeviceLabel(),
            pendingOutboxCount = pending,
            lastSyncedAtMs = prefsStore.getLastSyncedAtMs(),
            statusMessage = when (health) {
                SyncHealthState.UNCONFIGURED -> "Tap to choose sync method"
                SyncHealthState.AUTH_NEEDED -> "Reconnect Google Drive"
                SyncHealthState.OFFLINE_PENDING -> "$pending pending change(s)"
                else -> "Ready"
            },
            registeredDevices = prefsStore.getKnownDeviceHeartbeats(),
            recentReceipts = prefsStore.getRecentSyncReceipts(),
            needsAuthReconnect = authNeeded,
        )
    }

    fun refreshStatus() {
        val current = _status.value
        val transport = prefsStore.getTransport()
        val authNeeded = transport == SyncTransportKind.DRIVE_APPDATA && prefsStore.isDriveAuthNeeded()
        val pending = runCatching { tasksDb.countOutbox() }.getOrDefault(0)
        val health = when {
            transport == SyncTransportKind.UNSET -> SyncHealthState.UNCONFIGURED
            authNeeded -> SyncHealthState.AUTH_NEEDED
            pending > 0 && current.health != SyncHealthState.SYNCING -> SyncHealthState.OFFLINE_PENDING
            current.health == SyncHealthState.SYNCING -> SyncHealthState.SYNCING
            else -> SyncHealthState.IDLE_SYNCED
        }
        _status.value = current.copy(
            health = health,
            transport = transport,
            deviceLabel = prefsStore.getDeviceLabel(),
            pendingOutboxCount = pending,
            lastSyncedAtMs = prefsStore.getLastSyncedAtMs(),
            registeredDevices = prefsStore.getKnownDeviceHeartbeats(),
            recentReceipts = prefsStore.getRecentSyncReceipts(),
            needsAuthReconnect = authNeeded,
        )
    }

    fun clearReceipts() {
        prefsStore.clearSyncReceipts()
        _status.value = _status.value.copy(recentReceipts = emptyList())
    }

    private fun activeTransport(): SyncTransport? = when (prefsStore.getTransport()) {
        SyncTransportKind.DRIVE_APPDATA -> driveTransport
        SyncTransportKind.SAF_FOLDER -> safTransport
        SyncTransportKind.UNSET, SyncTransportKind.MANUAL_JSONL -> null
    }

    fun isOnWifi(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    /** Enqueues a local task change into `sync_outbox` for batched background upload. */
    suspend fun enqueueTaskDelta(
        item: UnifiedTaskItem,
        isExplicitRetake: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val clock = prefsStore.nextLamportClock()
        val now = System.currentTimeMillis()
        val record = item.toSyncedRecord(
            clock = clock,
            deviceId = prefsStore.deviceId,
            nowMs = now,
            isExplicitRetake = isExplicitRetake,
        )
        val payload = json.encodeToString(SyncedTaskRecord.serializer(), record)
        tasksDb.enqueueOutbox("TASK", item.id, payload, clock, now)
        refreshStatus()
    }

    /** Enqueues an active wall-clock Focus Session transition (never ticking countdown ints). */
    suspend fun enqueueFocusSessionDelta(session: ActiveFocusSyncState) = withContext(Dispatchers.IO) {
        val clock = prefsStore.nextLamportClock()
        val now = System.currentTimeMillis()
        val stamped = session.copy(
            version = SyncVersion(clock, now, prefsStore.deviceId),
        )
        prefsStore.setActiveFocusSyncState(stamped)
        val payload = json.encodeToString(ActiveFocusSyncState.serializer(), stamped)
        tasksDb.enqueueOutbox("FOCUS", stamped.sessionId.ifBlank { "current" }, payload, clock, now)
        refreshStatus()
    }

    /** Enqueues an append-only [SyncedTimeBankEntry] deduplicated by `eventId`. */
    suspend fun enqueueTimeBankEntry(entry: SyncedTimeBankEntry) = withContext(Dispatchers.IO) {
        if (entry.eventId.isBlank()) return@withContext
        val clock = prefsStore.nextLamportClock()
        val now = System.currentTimeMillis()
        val stamped = if (entry.originDeviceId.isBlank()) entry.copy(originDeviceId = prefsStore.deviceId) else entry
        val payload = json.encodeToString(SyncedTimeBankEntry.serializer(), stamped)
        tasksDb.enqueueOutbox("TIME_BANK", stamped.eventId, payload, clock, now)
        refreshStatus()
    }

    /** Enqueues a wall-clock [LockdownSyncState] transition and updates local persisted state. */
    suspend fun enqueueLockdownStateDelta(state: LockdownSyncState) = withContext(Dispatchers.IO) {
        val clock = prefsStore.nextLamportClock()
        val now = System.currentTimeMillis()
        val stamped = state.copy(
            version = SyncVersion(clock, now, prefsStore.deviceId),
        )
        prefsStore.setLockdownSyncState(stamped)
        val payload = json.encodeToString(LockdownSyncState.serializer(), stamped)
        tasksDb.enqueueOutbox("LOCKDOWN", stamped.sessionId.ifBlank { "lockdown" }, payload, clock, now)
        refreshStatus()
    }

    /** Enqueues a local [SyncedAppearanceState] theme/presentation update via Lamport LWW. */
    suspend fun enqueueAppearanceDelta(state: SyncedAppearanceState) = withContext(Dispatchers.IO) {
        val clock = prefsStore.nextLamportClock()
        val now = System.currentTimeMillis()
        val stamped = state.copy(version = SyncVersion(clock, now, prefsStore.deviceId))
        prefsStore.setSyncedAppearanceState(stamped)
        val payload = json.encodeToString(SyncedAppearanceState.serializer(), stamped)
        tasksDb.enqueueOutbox("APPEARANCE", "appearance", payload, clock, now)
        refreshStatus()
    }

    /** Builds a snapshot/outbox envelope for direct AES-256-GCM LAN peer exchange. */
    suspend fun buildLanSyncEnvelope(): SyncDeltaEnvelope = withContext(Dispatchers.IO) {
        val clock = prefsStore.nextLamportClock()
        val now = System.currentTimeMillis()
        val toggles = prefsStore.getCategoryToggles()
        buildFullSnapshotEnvelope(clock, now, toggles)
    }

    /**
     * Merges a single decrypted remote envelope received over Layer 1 LAN sync using the exact
     * same 6-layer deterministic conflict resolver and post-merge cap clamping as Drive/SAF.
     */
    suspend fun mergeLanEnvelope(remoteEnvelope: SyncDeltaEnvelope): SyncRunSummary = syncMutex.withLock {
        val toggles = prefsStore.getCategoryToggles()
        prefsStore.observeLamportClock(remoteEnvelope.lamportClock)
        val mergeRes = withContext(Dispatchers.IO) {
            applyRemoteEnvelopes(listOf(remoteEnvelope), toggles)
        }
        if (mergeRes.mergedTasks > 0) onTasksChanged()
        val now = System.currentTimeMillis()
        prefsStore.setLastSyncedAtMs(now)
        val pendingLeft = withContext(Dispatchers.IO) { tasksDb.countOutbox() }
        val peerName = remoteEnvelope.originDeviceLabel.ifBlank { null }
        val msg = formatSyncDeltaMessage(
            peerLabel = peerName,
            pulledFiles = 1,
            pushedFiles = 0,
            mergedTasks = mergeRes.mergedTasks,
            mergedTimeBank = mergeRes.mergedTimeBank,
            appearanceChanged = mergeRes.appearanceChanged,
            focusChanged = mergeRes.focusChanged,
            lockdownChanged = mergeRes.lockdownChanged,
            photosDownloaded = 0,
            photosUploaded = 0,
            conflictsResolved = mergeRes.conflicts,
        )
        prefsStore.appendSyncReceipt(
            SyncReceiptEntry(
                id = "lan_$now",
                timestampMs = now,
                transportLabel = "Wi-Fi LAN",
                peerSummary = peerName ?: "Paired device",
                deltaSummary = msg,
                ok = true,
            ),
        )
        _status.value = _status.value.copy(
            health = if (pendingLeft > 0) SyncHealthState.OFFLINE_PENDING else SyncHealthState.IDLE_SYNCED,
            pendingOutboxCount = pendingLeft,
            lastSyncedAtMs = now,
            lastMergedCount = mergeRes.mergedTasks,
            lastConflictCount = mergeRes.conflicts,
            statusMessage = msg,
            recentReceipts = prefsStore.getRecentSyncReceipts(),
        )
        SyncRunSummary(
            ok = true,
            pulledFiles = 1,
            mergedTasks = mergeRes.mergedTasks,
            mergedTimeBankEntries = mergeRes.mergedTimeBank,
            conflictsResolved = mergeRes.conflicts,
            message = msg,
        )
    }

    /** Executes one full pull -> merge -> apply -> push -> heartbeat cycle under mutex. */
    suspend fun syncNow(forceCompaction: Boolean = false): SyncRunSummary = syncMutex.withLock {
        val transport = activeTransport()
        if (transport == null) {
            refreshStatus()
            return@withLock SyncRunSummary(
                ok = false,
                message = "Sync transport not configured.",
            )
        }

        val toggles = prefsStore.getCategoryToggles()
        _status.value = _status.value.copy(
            health = SyncHealthState.SYNCING,
            transport = transport.kind,
            statusMessage = "Syncing via ${transport.kind.label}…",
            needsAuthReconnect = false,
        )

        var pulledFiles = 0
        var pushedFiles = 0
        var mergedTasks = 0
        var mergedTimeBank = 0
        var conflicts = 0
        var photosDownloaded = 0
        var photosUploaded = 0
        var appearanceChanged = false
        var focusChanged = false
        var lockdownChanged = false

        try {
            // 1. Pull peer device heartbeats
            val peerHashes = LinkedHashSet<String>()
            when (val hbRes = transport.listDeviceHeartbeats()) {
                is SyncTransport.Result.AuthNeeded -> return@withLock handleAuthNeeded(hbRes.reason)
                is SyncTransport.Result.Error -> {
                    if (hbRes.isOffline) {
                        return@withLock handleOffline("Offline — queued locally")
                    }
                    HabitatDiag.log("SYNC", "heartbeat list error: ${hbRes.message}")
                }
                is SyncTransport.Result.Ok -> {
                    prefsStore.saveKnownDeviceHeartbeats(hbRes.data.sortedByDescending { it.lastSeenMs })
                    for (dev in hbRes.data) {
                        if (dev.deviceId != prefsStore.deviceId) {
                            prefsStore.observeLamportClock(dev.latestLamportClock)
                            peerHashes.addAll(dev.availableProofHashes)
                            val now = System.currentTimeMillis()
                            val remoteFocus = dev.activeFocus
                            if (toggles.focusSession && remoteFocus != null) {
                                val (safeVer, skewAudit) = SyncMergeEngine.resolveVersionWithClockGuard(
                                    remoteFocus.version,
                                    now,
                                    "hb_focus_${dev.deviceId}",
                                )
                                skewAudit?.let { prefsStore.appendConflictAuditRecords(listOf(it)) }
                                val mergedFocus = SyncMergeEngine.mergeActiveFocus(
                                    prefsStore.getActiveFocusSyncState(),
                                    remoteFocus.copy(version = safeVer),
                                )
                                if (mergedFocus != null && mergedFocus != prefsStore.getActiveFocusSyncState()) {
                                    prefsStore.setActiveFocusSyncState(mergedFocus)
                                    onRemoteFocusUpdated(mergedFocus)
                                    focusChanged = true
                                }
                            }
                            val remoteLockdown = dev.lockdownState
                            if (toggles.lockdown && remoteLockdown != null) {
                                val (sanitizedLock, lockAudits) = SyncMergeEngine.sanitizeLockdownWindow(remoteLockdown, now)
                                if (lockAudits.isNotEmpty()) prefsStore.appendConflictAuditRecords(lockAudits)
                                val mergedLockdown = SyncMergeEngine.mergeLockdownState(
                                    prefsStore.getLockdownSyncState(),
                                    sanitizedLock,
                                )
                                if (mergedLockdown != null && mergedLockdown != prefsStore.getLockdownSyncState()) {
                                    prefsStore.setLockdownSyncState(mergedLockdown)
                                    onRemoteLockdownUpdated(mergedLockdown)
                                    lockdownChanged = true
                                }
                            }
                        }
                    }
                }
            }

            // 2. Pull unseen peer delta files
            val appliedNames = prefsStore.getAppliedDeltaFileNames()
            val newlyApplied = mutableListOf<String>()
            val downloadedDeltas = mutableListOf<SyncDeltaEnvelope>()
            when (val listRes = transport.listDeltaFiles(excludeDeviceId = prefsStore.deviceId)) {
                is SyncTransport.Result.AuthNeeded -> return@withLock handleAuthNeeded(listRes.reason)
                is SyncTransport.Result.Error -> {
                    if (listRes.isOffline) return@withLock handleOffline("Offline — queued locally")
                    return@withLock handleError(listRes.message)
                }
                is SyncTransport.Result.Ok -> {
                    for (name in listRes.data) {
                        if (name in appliedNames) continue
                        when (val dl = transport.downloadDelta(name)) {
                            is SyncTransport.Result.AuthNeeded -> return@withLock handleAuthNeeded(dl.reason)
                            is SyncTransport.Result.Ok -> {
                                downloadedDeltas.add(dl.data)
                                newlyApplied.add(name)
                                pulledFiles++
                                prefsStore.observeLamportClock(dl.data.lamportClock)
                            }
                            is SyncTransport.Result.Error -> {
                                HabitatDiag.log("SYNC", "skip delta $name: ${dl.message}")
                            }
                        }
                    }
                }
            }

            // 3. Apply downloaded deltas deterministically
            if (downloadedDeltas.isNotEmpty()) {
                val mergeRes = withContext(Dispatchers.IO) {
                    applyRemoteEnvelopes(downloadedDeltas, toggles)
                }
                mergedTasks = mergeRes.mergedTasks
                mergedTimeBank = mergeRes.mergedTimeBank
                conflicts = mergeRes.conflicts
                appearanceChanged = appearanceChanged || mergeRes.appearanceChanged
                focusChanged = focusChanged || mergeRes.focusChanged
                lockdownChanged = lockdownChanged || mergeRes.lockdownChanged
                prefsStore.addAppliedDeltaFileNames(newlyApplied)
                if (mergedTasks > 0) onTasksChanged()
            }

            // 4. Push local outbox (or compaction snapshot if due)
            val outboxRows = withContext(Dispatchers.IO) { tasksDb.readOutboxBatch(200) }
            val pushesSinceCompact = prefsStore.getLastPushCountSinceCompaction()
            val shouldCompact = forceCompaction || pushesSinceCompact >= COMPACT_EVERY_N_PUSHES

            if (outboxRows.isNotEmpty() || shouldCompact) {
                val clock = prefsStore.nextLamportClock()
                val now = System.currentTimeMillis()
                val envelope = withContext(Dispatchers.IO) {
                    if (shouldCompact) {
                        buildFullSnapshotEnvelope(clock, now, toggles)
                    } else {
                        buildOutboxEnvelope(outboxRows, clock, now, toggles)
                    }
                }
                val fileName = SyncDeltaEnvelope.deltaFileName(prefsStore.deviceId, clock)
                when (val up = transport.uploadDelta(fileName, envelope)) {
                    is SyncTransport.Result.AuthNeeded -> return@withLock handleAuthNeeded(up.reason)
                    is SyncTransport.Result.Error -> {
                        if (up.isOffline) return@withLock handleOffline("Offline — outbox saved")
                        return@withLock handleError(up.message)
                    }
                    is SyncTransport.Result.Ok -> {
                        pushedFiles++
                        if (outboxRows.isNotEmpty()) {
                            withContext(Dispatchers.IO) {
                                tasksDb.deleteOutboxIds(outboxRows.map { it.outboxId })
                            }
                        }
                        if (shouldCompact) {
                            transport.deleteOwnDeltasOlderThan(prefsStore.deviceId, keepFileName = fileName)
                            prefsStore.setLastPushCountSinceCompaction(0)
                        } else {
                            prefsStore.setLastPushCountSinceCompaction(pushesSinceCompact + 1)
                        }
                        tasksDb.setSyncStateValue("last_delta_file", fileName, now)
                    }
                }
            }

            // 5. Optional Wi-Fi-only Proof Photo sync (content-addressed proof_<sha256>.jpg)
            val allowPhotos = toggles.proofPhotos && (!toggles.wifiOnlyProofPhotos || isOnWifi())
            val proofDir = File(appContext.filesDir, "proofs").apply { mkdirs() }
            val localProofHashes = mutableListOf<String>()
            val proofRecords = withContext(Dispatchers.IO) { tasksDb.getAllProofRecords().values }
            for (rec in proofRecords) {
                if (rec.sha256.isBlank()) continue
                localProofHashes.add(rec.sha256.lowercase())
                if (allowPhotos) {
                    val canonical = File(proofDir, SyncDeltaEnvelope.proofMediaFileName(rec.sha256))
                    val src = if (canonical.exists()) canonical else File(rec.filePath)
                    if (src.exists() && src.isFile) {
                        when (val up = transport.uploadProofPhotoIfMissing(rec.sha256, src)) {
                            is SyncTransport.Result.Ok -> if (up.data) photosUploaded++
                            is SyncTransport.Result.AuthNeeded -> return@withLock handleAuthNeeded(up.reason)
                            is SyncTransport.Result.Error -> HabitatDiag.log("SYNC", "photo up err: ${up.message}")
                        }
                    }
                }
            }
            if (allowPhotos && peerHashes.isNotEmpty()) {
                for (hash in peerHashes) {
                    val dst = File(proofDir, SyncDeltaEnvelope.proofMediaFileName(hash))
                    if (!dst.exists()) {
                        when (val dl = transport.downloadProofPhoto(hash, dst)) {
                            is SyncTransport.Result.Ok -> if (dl.data) photosDownloaded++
                            is SyncTransport.Result.AuthNeeded -> return@withLock handleAuthNeeded(dl.reason)
                            is SyncTransport.Result.Error -> HabitatDiag.log("SYNC", "photo dl err: ${dl.message}")
                        }
                    }
                }
            }

            // 6. Upload own per-device heartbeat (device_<deviceId>.json)
            val now = System.currentTimeMillis()
            val heartbeat = DeviceHeartbeat(
                deviceId = prefsStore.deviceId,
                deviceLabel = prefsStore.getDeviceLabel(),
                model = android.os.Build.MODEL.orEmpty(),
                lastSeenMs = now,
                latestLamportClock = prefsStore.currentLamportClock(),
                latestDeltaFile = withContext(Dispatchers.IO) { tasksDb.getSyncStateValue("last_delta_file").orEmpty() },
                activeFocus = if (toggles.focusSession) prefsStore.getActiveFocusSyncState() else null,
                lockdownState = if (toggles.lockdown) prefsStore.getLockdownSyncState() else null,
                availableProofHashes = localProofHashes.distinct().take(120),
            )
            when (val hbUp = transport.uploadHeartbeat(heartbeat)) {
                is SyncTransport.Result.AuthNeeded -> return@withLock handleAuthNeeded(hbUp.reason)
                is SyncTransport.Result.Error -> HabitatDiag.log("SYNC", "heartbeat up err: ${hbUp.message}")
                is SyncTransport.Result.Ok -> {
                    val peers = prefsStore.getKnownDeviceHeartbeats().filter { it.deviceId != heartbeat.deviceId }
                    prefsStore.saveKnownDeviceHeartbeats((listOf(heartbeat) + peers).sortedByDescending { it.lastSeenMs })
                }
            }

            prefsStore.setLastSyncedAtMs(now)
            val pendingLeft = withContext(Dispatchers.IO) { tasksDb.countOutbox() }
            val allDevices = prefsStore.getKnownDeviceHeartbeats()
            val peerLabel = allDevices
                .firstOrNull { it.deviceId != prefsStore.deviceId }
                ?.deviceLabel
                ?.ifBlank { null }
            val msg = formatSyncDeltaMessage(
                peerLabel = peerLabel,
                pulledFiles = pulledFiles,
                pushedFiles = pushedFiles,
                mergedTasks = mergedTasks,
                mergedTimeBank = mergedTimeBank,
                appearanceChanged = appearanceChanged,
                focusChanged = focusChanged,
                lockdownChanged = lockdownChanged,
                photosDownloaded = photosDownloaded,
                photosUploaded = photosUploaded,
                conflictsResolved = conflicts,
            )
            val receipt = SyncReceiptEntry(
                id = "sync_${now}_${prefsStore.currentLamportClock()}",
                timestampMs = now,
                transportLabel = transport.kind.label,
                peerSummary = peerLabel ?: "Local backup",
                deltaSummary = msg,
                ok = true,
            )
            prefsStore.appendSyncReceipt(receipt)
            _status.value = _status.value.copy(
                health = if (pendingLeft > 0) SyncHealthState.OFFLINE_PENDING else SyncHealthState.IDLE_SYNCED,
                pendingOutboxCount = pendingLeft,
                lastSyncedAtMs = now,
                lastMergedCount = mergedTasks,
                lastConflictCount = conflicts,
                statusMessage = msg,
                registeredDevices = allDevices,
                recentReceipts = prefsStore.getRecentSyncReceipts(),
                needsAuthReconnect = false,
            )
            SyncRunSummary(
                ok = true,
                pulledFiles = pulledFiles,
                pushedFiles = pushedFiles,
                mergedTasks = mergedTasks,
                mergedTimeBankEntries = mergedTimeBank,
                conflictsResolved = conflicts,
                photosDownloaded = photosDownloaded,
                photosUploaded = photosUploaded,
                message = msg,
            )
        } catch (t: Throwable) {
            HabitatDiag.log("SYNC", "syncNow error: ${t.javaClass.simpleName}: ${t.message}")
            handleError(t.message ?: t.javaClass.simpleName)
        }
    }

    private data class EnvelopeApplyResult(
        val mergedTasks: Int,
        val mergedTimeBank: Int,
        val conflicts: Int,
        val appearanceChanged: Boolean = false,
        val focusChanged: Boolean = false,
        val lockdownChanged: Boolean = false,
    )

    private suspend fun applyRemoteEnvelopes(
        envelopes: List<SyncDeltaEnvelope>,
        toggles: SyncCategoryToggles,
    ): EnvelopeApplyResult {
        var mergedTasks = 0
        var mergedTimeBankCount = 0
        var conflicts = 0
        var appearanceChanged = false
        var focusChanged = false
        var lockdownChanged = false
        val now = System.currentTimeMillis()
        val auditRecords = mutableListOf<ConflictAuditRecord>()
        val existingById = tasksDb.getAllTasksIncludingTombstones().associateBy { it.id }.toMutableMap()
        val remoteTimeBank = mutableListOf<SyncedTimeBankEntry>()

        for (rawEnv in envelopes.sortedBy { it.lamportClock }) {
            // Layer 5: Clock-tamper & future-skew sanitization
            val sanitized = SyncMergeEngine.sanitizeIncomingEnvelope(rawEnv, nowMs = now)
            val env = sanitized.envelope
            if (sanitized.auditRecords.isNotEmpty()) {
                auditRecords.addAll(sanitized.auditRecords)
                conflicts += sanitized.auditRecords.size
            }

            if (toggles.agendaTasks) {
                for (remoteTask in env.tasks) {
                    val existing = existingById[remoteTask.id]?.toSyncedRecord()
                    val outcome = SyncMergeEngine.mergeTask(existing, remoteTask)
                    if (outcome.hadConflict) conflicts++
                    outcome.auditRecord?.let { auditRecords.add(it) }
                    if (existing == null || outcome.winner != existing) {
                        val unified = outcome.winner.toUnifiedTaskItem(existingById[remoteTask.id]?.proofPath)
                        tasksDb.upsertTask(unified, updatedAtMs = outcome.winner.version.updatedAtMs)
                        existingById[unified.id] = unified
                        mergedTasks++
                    }
                }
            }
            if (toggles.lockdown && env.timeBankEntries.isNotEmpty()) {
                remoteTimeBank.addAll(env.timeBankEntries)
            }
            if (toggles.focusSession && env.activeFocus != null) {
                val mergedFocus = SyncMergeEngine.mergeActiveFocus(
                    prefsStore.getActiveFocusSyncState(),
                    env.activeFocus,
                )
                if (mergedFocus != null && mergedFocus != prefsStore.getActiveFocusSyncState()) {
                    prefsStore.setActiveFocusSyncState(mergedFocus)
                    onRemoteFocusUpdated(mergedFocus)
                    focusChanged = true
                }
            }
            if (toggles.lockdown && env.lockdownState != null) {
                val mergedLockdown = SyncMergeEngine.mergeLockdownState(
                    prefsStore.getLockdownSyncState(),
                    env.lockdownState,
                )
                if (mergedLockdown != null && mergedLockdown != prefsStore.getLockdownSyncState()) {
                    prefsStore.setLockdownSyncState(mergedLockdown)
                    onRemoteLockdownUpdated(mergedLockdown)
                    lockdownChanged = true
                }
            }
            if (toggles.appearancePrefs && env.appearanceState != null) {
                val (winnerAppearance, changed) = SyncMergeEngine.mergeAppearanceState(
                    prefsStore.getSyncedAppearanceState(),
                    env.appearanceState,
                )
                if (changed && winnerAppearance != null) {
                    prefsStore.setSyncedAppearanceState(winnerAppearance)
                    onRemoteAppearanceUpdated(winnerAppearance)
                    appearanceChanged = true
                }
            }
        }
        if (toggles.lockdown && remoteTimeBank.isNotEmpty()) {
            // Layer 1 + Layer 2: Deduplicate Time Bank entries by eventId & enforce post-merge category caps
            val (mergedEntries, added) = SyncMergeEngine.mergeTimeBankEntries(
                localTimeBankSnapshotProvider(),
                remoteTimeBank,
            )
            val policy = capPolicyProvider()
            val clampResult = SyncMergeEngine.planPostMergeCapClamping(mergedEntries, policy)
            val afterCap = if (clampResult.clampEntries.isNotEmpty()) {
                auditRecords.addAll(clampResult.auditRecords)
                conflicts += clampResult.clampEntries.size
                SyncMergeEngine.mergeTimeBankEntries(mergedEntries, clampResult.clampEntries).first
            } else {
                mergedEntries
            }
            val overdraftResult = SyncMergeEngine.planPostMergeOverdraftClamping(afterCap, policy)
            val finalEntries = if (overdraftResult.clampEntries.isNotEmpty()) {
                auditRecords.addAll(overdraftResult.auditRecords)
                conflicts += overdraftResult.clampEntries.size
                SyncMergeEngine.mergeTimeBankEntries(afterCap, overdraftResult.clampEntries).first
            } else {
                afterCap
            }
            mergedTimeBankCount = added + clampResult.clampEntries.size + overdraftResult.clampEntries.size
            if (mergedTimeBankCount > 0) {
                onRemoteTimeBankMerged(finalEntries)
            }
        }
        if (auditRecords.isNotEmpty()) {
            prefsStore.appendConflictAuditRecords(auditRecords)
        }
        return EnvelopeApplyResult(
            mergedTasks = mergedTasks,
            mergedTimeBank = mergedTimeBankCount,
            conflicts = conflicts,
            appearanceChanged = appearanceChanged,
            focusChanged = focusChanged,
            lockdownChanged = lockdownChanged,
        )
    }

    private fun buildOutboxEnvelope(
        rows: List<HabitatTasksDatabase.OutboxRow>,
        clock: Long,
        nowMs: Long,
        toggles: SyncCategoryToggles,
    ): SyncDeltaEnvelope {
        val tasks = ArrayList<SyncedTaskRecord>()
        var timeBank = emptyList<SyncedTimeBankEntry>()
        var focus: ActiveFocusSyncState? = null
        var lockdown: LockdownSyncState? = null
        var appearance: SyncedAppearanceState? = null
        for (row in rows) {
            when (row.entityType) {
                "TASK" -> if (toggles.agendaTasks) {
                    runCatching { json.decodeFromString(SyncedTaskRecord.serializer(), row.payloadJson) }
                        .onSuccess { tasks.add(it) }
                }
                "TIME_BANK" -> if (toggles.lockdown) {
                    runCatching { json.decodeFromString(SyncedTimeBankEntry.serializer(), row.payloadJson) }
                        .onSuccess { entry -> timeBank = SyncMergeEngine.mergeTimeBankEntries(timeBank, listOf(entry)).first }
                }
                "FOCUS" -> if (toggles.focusSession) {
                    runCatching { json.decodeFromString(ActiveFocusSyncState.serializer(), row.payloadJson) }
                        .onSuccess { focus = SyncMergeEngine.mergeActiveFocus(focus, it) }
                }
                "LOCKDOWN" -> if (toggles.lockdown) {
                    runCatching { json.decodeFromString(LockdownSyncState.serializer(), row.payloadJson) }
                        .onSuccess { lockdown = SyncMergeEngine.mergeLockdownState(lockdown, it) }
                }
                "APPEARANCE" -> if (toggles.appearancePrefs) {
                    runCatching { json.decodeFromString(SyncedAppearanceState.serializer(), row.payloadJson) }
                        .onSuccess { appearance = SyncMergeEngine.mergeAppearanceState(appearance, it).first }
                }
            }
        }
        return SyncDeltaEnvelope(
            originDeviceId = prefsStore.deviceId,
            originDeviceLabel = prefsStore.getDeviceLabel(),
            lamportClock = clock,
            createdAtMs = nowMs,
            timeBankEntries = timeBank,
            tasks = tasks,
            activeFocus = focus,
            lockdownState = lockdown,
            appearanceState = appearance,
        )
    }

    private fun buildFullSnapshotEnvelope(
        clock: Long,
        nowMs: Long,
        toggles: SyncCategoryToggles,
    ): SyncDeltaEnvelope {
        val tasks = if (toggles.agendaTasks) {
            tasksDb.getAllTasksIncludingTombstones().map { it.toSyncedRecord() }
        } else {
            emptyList()
        }
        val proofs = if (toggles.agendaTasks || toggles.proofPhotos) {
            tasksDb.getAllProofRecords().values.map { p ->
                SyncedProofMetadata(
                    targetId = p.targetId,
                    targetKind = p.targetKind,
                    targetTitle = p.targetTitle,
                    sha256 = p.sha256,
                    byteSize = p.byteSize,
                    verifiedAtMs = p.verifiedAtMs,
                    rewardClaimed = p.rewardClaimed,
                    verificationState = p.verificationState.name,
                    challengePrompt = p.challengePrompt,
                    aiReason = p.aiReason,
                    aiConfidence = p.aiConfidence,
                    version = SyncVersion(clock, p.verifiedAtMs, prefsStore.deviceId),
                )
            }
        } else {
            emptyList()
        }
        val timeBankEntries = if (toggles.lockdown) {
            localTimeBankSnapshotProvider()
        } else {
            emptyList()
        }
        return SyncDeltaEnvelope(
            originDeviceId = prefsStore.deviceId,
            originDeviceLabel = prefsStore.getDeviceLabel(),
            lamportClock = clock,
            createdAtMs = nowMs,
            isCompactionSnapshot = true,
            timeBankEntries = timeBankEntries,
            tasks = tasks,
            proofMetadata = proofs,
            activeFocus = if (toggles.focusSession) prefsStore.getActiveFocusSyncState() else null,
            lockdownState = if (toggles.lockdown) prefsStore.getLockdownSyncState() else null,
            appearanceState = if (toggles.appearancePrefs) prefsStore.getSyncedAppearanceState() else null,
        )
    }

    private fun handleAuthNeeded(reason: String): SyncRunSummary {
        _status.value = _status.value.copy(
            health = SyncHealthState.AUTH_NEEDED,
            statusMessage = reason,
            needsAuthReconnect = true,
        )
        return SyncRunSummary(ok = false, authNeeded = true, message = reason)
    }

    private fun handleOffline(message: String): SyncRunSummary {
        val pending = runCatching { tasksDb.countOutbox() }.getOrDefault(0)
        _status.value = _status.value.copy(
            health = SyncHealthState.OFFLINE_PENDING,
            pendingOutboxCount = pending,
            statusMessage = message,
        )
        return SyncRunSummary(ok = false, message = message)
    }

    private fun handleError(message: String): SyncRunSummary {
        val now = System.currentTimeMillis()
        prefsStore.appendSyncReceipt(
            SyncReceiptEntry(
                id = "err_$now",
                timestampMs = now,
                transportLabel = prefsStore.getTransport().label,
                peerSummary = "Sync error",
                deltaSummary = message.take(120),
                ok = false,
            ),
        )
        _status.value = _status.value.copy(
            health = SyncHealthState.ERROR,
            statusMessage = message.take(96),
            recentReceipts = prefsStore.getRecentSyncReceipts(),
        )
        return SyncRunSummary(ok = false, message = message)
    }

    companion object {
        private const val COMPACT_EVERY_N_PUSHES = 20
    }
}

private fun UnifiedTaskItem.toSyncedRecord(
    clock: Long = lamportClock,
    deviceId: String = originDeviceId,
    nowMs: Long = updatedAtMs,
    isExplicitRetake: Boolean = false,
): SyncedTaskRecord = SyncedTaskRecord(
    id = id,
    source = source.name,
    externalId = externalId,
    listId = listId,
    listTitle = listTitle,
    title = title,
    notes = notes,
    dueLabel = dueLabel,
    dueMs = dueMs,
    durationMinutes = durationMinutes,
    focusPreset = focusPreset.name,
    includedInHabitat = includedInHabitat,
    status = status.name,
    assignedRole = assignedRole,
    proofRequired = proofRequired,
    proofVerificationState = proofVerificationState.name,
    proofSha256 = proofSha256,
    proofChallengePrompt = proofChallengePrompt,
    proofAiReason = proofAiReason,
    proofAiConfidence = proofAiConfidence,
    proofVerifiedAtMs = proofVerifiedAtMs,
    rewardClaimed = rewardClaimed,
    version = SyncVersion(lamportClock = clock, updatedAtMs = nowMs, originDeviceId = deviceId),
    deletedAtMs = deletedAtMs,
    isExplicitRetake = isExplicitRetake,
)

private fun SyncedTaskRecord.toUnifiedTaskItem(existingLocalProofPath: String?): UnifiedTaskItem =
    UnifiedTaskItem(
        id = id,
        source = TaskItemSource.entries.firstOrNull { it.name == source } ?: TaskItemSource.LOCAL,
        externalId = externalId,
        listId = listId,
        listTitle = listTitle,
        title = title,
        notes = notes,
        dueLabel = dueLabel,
        dueMs = dueMs,
        durationMinutes = durationMinutes.coerceIn(5, 240),
        focusPreset = TaskFocusPreset.entries.firstOrNull { it.name == focusPreset } ?: TaskFocusPreset.MCQ_SPRINT,
        includedInHabitat = includedInHabitat,
        status = UnifiedTaskStatus.entries.firstOrNull { it.name == status } ?: UnifiedTaskStatus.OPEN,
        proofPath = existingLocalProofPath,
        proofSha256 = proofSha256,
        proofVerifiedAtMs = proofVerifiedAtMs,
        rewardClaimed = rewardClaimed,
        proofRequired = proofRequired,
        proofVerificationState = ProofVerificationState.entries.firstOrNull { it.name == proofVerificationState }
            ?: ProofVerificationState.NONE,
        proofChallengePrompt = proofChallengePrompt,
        proofAiReason = proofAiReason,
        proofAiConfidence = proofAiConfidence,
        assignedRole = assignedRole,
        updatedAtMs = version.updatedAtMs,
        lamportClock = version.lamportClock,
        originDeviceId = version.originDeviceId,
        deletedAtMs = deletedAtMs,
    )

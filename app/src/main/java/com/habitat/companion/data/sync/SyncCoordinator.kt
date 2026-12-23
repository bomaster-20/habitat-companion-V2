package com.habitat.companion.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.habitat.companion.curbox.HabitatDiag
import com.habitat.companion.data.HabitatTasksDatabase
import com.habitat.companion.ui.state.ProofVerificationState
import com.habitat.companion.ui.state.TaskFocusPreset
import com.habitat.companion.ui.state.TaskItemSource
import com.habitat.companion.ui.state.UnifiedTaskItem
import com.habitat.companion.ui.state.UnifiedTaskStatus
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
            needsAuthReconnect = authNeeded,
        )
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
        var conflicts = 0
        var photosDownloaded = 0
        var photosUploaded = 0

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
                            val remoteFocus = dev.activeFocus
                            if (toggles.focusSession && remoteFocus != null) {
                                val mergedFocus = SyncMergeEngine.mergeActiveFocus(
                                    prefsStore.getActiveFocusSyncState(),
                                    remoteFocus,
                                )
                                if (mergedFocus != null && mergedFocus != prefsStore.getActiveFocusSyncState()) {
                                    prefsStore.setActiveFocusSyncState(mergedFocus)
                                    onRemoteFocusUpdated(mergedFocus)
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
                mergedTasks = mergeRes.first
                conflicts = mergeRes.second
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
            val msg = "Synced · ↓$pulledFiles ↑$pushedFiles" +
                if (photosDownloaded + photosUploaded > 0) " · 📷${photosDownloaded + photosUploaded}" else ""
            _status.value = _status.value.copy(
                health = if (pendingLeft > 0) SyncHealthState.OFFLINE_PENDING else SyncHealthState.IDLE_SYNCED,
                pendingOutboxCount = pendingLeft,
                lastSyncedAtMs = now,
                lastMergedCount = mergedTasks,
                lastConflictCount = conflicts,
                statusMessage = msg,
                registeredDevices = prefsStore.getKnownDeviceHeartbeats(),
                needsAuthReconnect = false,
            )
            SyncRunSummary(
                ok = true,
                pulledFiles = pulledFiles,
                pushedFiles = pushedFiles,
                mergedTasks = mergedTasks,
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

    private suspend fun applyRemoteEnvelopes(
        envelopes: List<SyncDeltaEnvelope>,
        toggles: SyncCategoryToggles,
    ): Pair<Int, Int> {
        var mergedTasks = 0
        var conflicts = 0
        val existingById = tasksDb.getAllTasksIncludingTombstones().associateBy { it.id }.toMutableMap()

        for (env in envelopes.sortedBy { it.lamportClock }) {
            if (toggles.agendaTasks) {
                for (remoteTask in env.tasks) {
                    val existing = existingById[remoteTask.id]?.toSyncedRecord()
                    val outcome = SyncMergeEngine.mergeTask(existing, remoteTask)
                    if (outcome.hadConflict) conflicts++
                    if (existing == null || outcome.winner != existing) {
                        val unified = outcome.winner.toUnifiedTaskItem(existingById[remoteTask.id]?.proofPath)
                        tasksDb.upsertTask(unified, updatedAtMs = outcome.winner.version.updatedAtMs)
                        existingById[unified.id] = unified
                        mergedTasks++
                    }
                }
            }
            if (toggles.focusSession && env.activeFocus != null) {
                val mergedFocus = SyncMergeEngine.mergeActiveFocus(
                    prefsStore.getActiveFocusSyncState(),
                    env.activeFocus,
                )
                if (mergedFocus != null && mergedFocus != prefsStore.getActiveFocusSyncState()) {
                    prefsStore.setActiveFocusSyncState(mergedFocus)
                    onRemoteFocusUpdated(mergedFocus)
                }
            }
        }
        return mergedTasks to conflicts
    }

    private fun buildOutboxEnvelope(
        rows: List<HabitatTasksDatabase.OutboxRow>,
        clock: Long,
        nowMs: Long,
        toggles: SyncCategoryToggles,
    ): SyncDeltaEnvelope {
        val tasks = ArrayList<SyncedTaskRecord>()
        var focus: ActiveFocusSyncState? = null
        for (row in rows) {
            when (row.entityType) {
                "TASK" -> if (toggles.agendaTasks) {
                    runCatching { json.decodeFromString(SyncedTaskRecord.serializer(), row.payloadJson) }
                        .onSuccess { tasks.add(it) }
                }
                "FOCUS" -> if (toggles.focusSession) {
                    runCatching { json.decodeFromString(ActiveFocusSyncState.serializer(), row.payloadJson) }
                        .onSuccess { focus = SyncMergeEngine.mergeActiveFocus(focus, it) }
                }
            }
        }
        return SyncDeltaEnvelope(
            originDeviceId = prefsStore.deviceId,
            originDeviceLabel = prefsStore.getDeviceLabel(),
            lamportClock = clock,
            createdAtMs = nowMs,
            tasks = tasks,
            activeFocus = focus,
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
        return SyncDeltaEnvelope(
            originDeviceId = prefsStore.deviceId,
            originDeviceLabel = prefsStore.getDeviceLabel(),
            lamportClock = clock,
            createdAtMs = nowMs,
            isCompactionSnapshot = true,
            tasks = tasks,
            proofMetadata = proofs,
            activeFocus = if (toggles.focusSession) prefsStore.getActiveFocusSyncState() else null,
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
        _status.value = _status.value.copy(
            health = SyncHealthState.ERROR,
            statusMessage = message.take(96),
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

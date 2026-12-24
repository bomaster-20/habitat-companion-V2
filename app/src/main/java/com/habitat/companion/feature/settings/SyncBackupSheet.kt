package com.habitat.companion.feature.settings

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.habitat.companion.app.HabitatCompanionApp
import com.habitat.companion.core.sync.DriveAppDataTransport
import com.habitat.companion.core.sync.LanPairedPeer
import com.habitat.companion.core.sync.PairingDecryptResult
import com.habitat.companion.core.sync.PairingVaultBlob
import com.habitat.companion.core.sync.SyncHealthState
import com.habitat.companion.core.sync.SyncTransport
import com.habitat.companion.core.sync.SyncTransportKind
import com.habitat.companion.core.runtime.OemBatteryHelper
import com.habitat.companion.ui.components.HabitatCard
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.LocalDotMatrixController
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.SectionHeader
import com.habitat.companion.ui.components.sheetShape
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val EXPORT_STAMP_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm", Locale.US)

/**
 * Unified **Sync & Devices** modal sheet combining:
 * - Live sync status, outbox count, and `Sync Now`
 * - First-Run Sync Transport Picker (Drive `appDataFolder`, SAF/Syncthing, Manual `.jsonl`)
 * - Real Google Identity AuthorizationClient flow for `drive.appdata`
 * - Registered devices, category toggles (Wi-Fi-only proof photos default ON)
 * - Per-device Local Curbox Group Map editor & Gemini key isolation notice
 * - OEM battery-optimization status & quick settings launch (Samsung One UI / Honor MagicOS)
 * - Manual `.jsonl` Export / Import with SHA-256 checksum
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncBackupSheet(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    onDismiss: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = semantics.sheetContainer,
        shape = LocalFrameConfig.current.sheetShape(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            SyncDevicesFullContent(
                state = state,
                viewModel = viewModel,
                onClose = onDismiss,
                embeddedInSettingsPane = false,
            )
        }
    }
}

/**
 * Reusable **Sync & Devices** workspace rendered:
 * - Directly **inline** inside the spacious `EXPANDED` tablet Settings right pane (no modal overlay).
 * - Inside [SyncBackupSheet] on `COMPACT` phones.
 */
@Composable
fun SyncDevicesFullContent(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    onClose: (() -> Unit)? = null,
    embeddedInSettingsPane: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val appContainer = remember(context) { (context.applicationContext as HabitatCompanionApp).appContainer }
    val syncCoordinator = appContainer.syncCoordinator
    val syncPrefs = appContainer.syncPrefsStore
    val driveTransport = appContainer.driveAppDataTransport
    val lanEngine = appContainer.lanSyncEngine
    val vaultManager = appContainer.pairingVaultManager
    val geminiVerifier = appContainer.geminiProofVerifier
    val scope = rememberCoroutineScope()

    val semantics = HabitatTheme.colors
    val dotController = LocalDotMatrixController.current
    val pulseTint = MaterialTheme.colorScheme.primary
    val ledgerSha256 by viewModel.ledgerSha256.collectAsStateWithLifecycle()
    val syncFileFeedback by viewModel.syncFileFeedback.collectAsStateWithLifecycle()
    val syncSnapshot by syncCoordinator.status.collectAsStateWithLifecycle()
    val lanSnapshot by lanEngine.snapshot.collectAsStateWithLifecycle()
    val incomingLanVaults by lanEngine.incomingVaults.collectAsStateWithLifecycle()
    val curboxBlockGroups by appContainer.curboxClient.blockGroupsFlow.collectAsStateWithLifecycle()

    var selectedTransport by remember { mutableStateOf(syncPrefs.getTransport()) }
    var categoryToggles by remember { mutableStateOf(syncPrefs.getCategoryToggles()) }
    var localCurboxMap by remember { mutableStateOf(syncPrefs.getLocalCurboxGroupMap()) }
    var localDeviceLabel by remember { mutableStateOf(syncPrefs.getDeviceLabel()) }
    var safFolderUri by remember { mutableStateOf(syncPrefs.getSafFolderUri()) }
    var hasDriveToken by remember { mutableStateOf(!syncPrefs.getDriveAccessToken().isNullOrBlank()) }
    var syncStatusNote by remember { mutableStateOf<String?>(null) }
    var isRunningSync by remember { mutableStateOf(false) }
    var isSyncingLan by remember { mutableStateOf(false) }
    var isPairingBusy by remember { mutableStateOf(false) }
    var showRegisterDialog by remember { mutableStateOf(false) }
    var activePairingSession by remember { mutableStateOf(vaultManager.currentActiveSession()) }
    var driveVaultBlobs by remember { mutableStateOf<List<PairingVaultBlob>>(emptyList()) }
    var pairingFeedback by remember { mutableStateOf<String?>(null) }
    var conflictAuditLog by remember { mutableStateOf(syncPrefs.getConflictAuditLog()) }
    var batteryStatus by remember { mutableStateOf(OemBatteryHelper.inspectStatus(context)) }

    LaunchedEffect(Unit) {
        viewModel.refreshLedgerChecksum()
        syncCoordinator.refreshStatus()
        syncPrefs.markSetupPromptShown()
        lanEngine.startIfOnWifi()
        lanEngine.pruneExpiredIncomingVaults()
        activePairingSession = vaultManager.currentActiveSession()
        conflictAuditLog = syncPrefs.getConflictAuditLog()
        batteryStatus = OemBatteryHelper.inspectStatus(context)
    }

    val driveResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { res ->
        if (activity != null && res.resultCode == Activity.RESULT_OK) {
            driveTransport.handleAuthResultIntent(activity, res.data) { outcome ->
                when (outcome) {
                    is DriveAppDataTransport.InteractiveAuthOutcome.Authorized -> {
                        hasDriveToken = true
                        syncStatusNote = "Google Drive connected."
                        syncCoordinator.refreshStatus()
                    }
                    is DriveAppDataTransport.InteractiveAuthOutcome.SetupNeeded ->
                        syncStatusNote = outcome.message
                    is DriveAppDataTransport.InteractiveAuthOutcome.Failed ->
                        syncStatusNote = outcome.message
                    is DriveAppDataTransport.InteractiveAuthOutcome.NeedsResolution -> Unit
                }
            }
        }
    }

    val safTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            syncPrefs.setSafFolderUri(uri.toString())
            safFolderUri = uri.toString()
            syncStatusNote = "Synced folder linked."
            syncCoordinator.refreshStatus()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-ndjson"),
    ) { uri ->
        if (uri != null) {
            viewModel.exportLedgerToUri(uri)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importLedgerFromUri(uri)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val iconTint = when (syncSnapshot.health) {
                        SyncHealthState.IDLE_SYNCED -> semantics.positive
                        SyncHealthState.SYNCING -> MaterialTheme.colorScheme.primary
                        SyncHealthState.ERROR -> MaterialTheme.colorScheme.error
                        else -> semantics.warning
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(semantics.cardElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = "Sync status",
                            tint = iconTint,
                        )
                    }
                    Column {
                        Text(
                            text = "Sync & Devices",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${syncSnapshot.transport.label} · ${syncSnapshot.pendingOutboxCount} queued",
                            style = HabitatTextTokens.RowSubtitle,
                            color = semantics.mutedCaption,
                        )
                    }
                }
                if (!embeddedInSettingsPane && onClose != null) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close sync sheet")
                    }
                }
            }

            // Live Sync Now Card
            HabitatCard(elevated = true, accentWash = true) {
                Text(
                    text = syncStatusNote ?: syncSnapshot.statusMessage,
                    style = HabitatTextTokens.RowSubtitle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(10.dp))
                HabitatPillButton(
                    onClick = {
                        if (!isRunningSync) {
                            isRunningSync = true
                            scope.launch {
                                val summary = syncCoordinator.syncNow()
                                val receiptText = summary.message.ifBlank {
                                    if (summary.ok) "Up to date — no new changes"
                                    else "Sync deferred"
                                }
                                syncStatusNote = receiptText
                                conflictAuditLog = syncPrefs.getConflictAuditLog()
                                viewModel.emitSnackbar(receiptText)
                                if (summary.ok) {
                                    dotController.triggerNormalized(0.5f, 0.35f, strength = 1.2f, tint = pulseTint, isCascade = false)
                                }
                                isRunningSync = false
                            }
                        }
                    },
                    enabled = !isRunningSync && selectedTransport != SyncTransportKind.UNSET && selectedTransport != SyncTransportKind.MANUAL_JSONL,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sync_now_button"),
                ) {
                    if (isRunningSync) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Text(if (isRunningSync) "Syncing…" else "Sync Now")
                }
            }

            // First-Run / Transport Picker
            SyncTransportPickerSection(
                selected = selectedTransport,
                onSelect = { kind ->
                    selectedTransport = kind
                    syncPrefs.setTransport(kind)
                    syncPrefs.markSetupPromptShown()
                    syncCoordinator.refreshStatus()
                    appContainer.runtimeCoordinator.schedulePeriodicSync()
                },
                driveNeedsAuth = syncSnapshot.needsAuthReconnect,
                hasDriveToken = hasDriveToken,
                safFolderUri = safFolderUri,
                onConnectDrive = {
                    if (activity != null) {
                        driveTransport.requestInteractiveAuth(activity) { outcome ->
                            when (outcome) {
                                is DriveAppDataTransport.InteractiveAuthOutcome.Authorized -> {
                                    hasDriveToken = true
                                    syncStatusNote = "Google Drive connected."
                                    syncCoordinator.refreshStatus()
                                }
                                is DriveAppDataTransport.InteractiveAuthOutcome.NeedsResolution -> {
                                    driveResolutionLauncher.launch(
                                        IntentSenderRequest.Builder(outcome.intentSender).build(),
                                    )
                                }
                                is DriveAppDataTransport.InteractiveAuthOutcome.SetupNeeded ->
                                    syncStatusNote = outcome.message
                                is DriveAppDataTransport.InteractiveAuthOutcome.Failed ->
                                    syncStatusNote = outcome.message
                            }
                        }
                    } else {
                        syncStatusNote = "Open Sync & Devices from the main window to authorize Drive."
                    }
                },
                onPickSafFolder = {
                    safTreeLauncher.launch(null)
                },
            )

            // Registered Devices (with + Register / Pair Device & Rename This Device)
            RegisteredDevicesSection(
                localDeviceId = syncPrefs.deviceId,
                localDeviceLabel = localDeviceLabel,
                localLamportClock = syncPrefs.currentLamportClock(),
                devices = syncSnapshot.registeredDevices,
                onRenameLocalDevice = { newName ->
                    syncPrefs.setDeviceLabel(newName)
                    localDeviceLabel = newName
                    syncCoordinator.refreshStatus()
                    viewModel.emitSnackbar("Renamed device to $newName")
                },
                onOpenRegisterPair = { showRegisterDialog = true },
            )

            // Human-Readable Recent Sync Activity Receipts
            RecentSyncActivitySection(
                receipts = syncSnapshot.recentReceipts,
                onClear = { syncCoordinator.clearReceipts() },
            )

            // Per-Category Switches & Per-Device Gemini Notice
            SyncCategoryTogglesSection(
                toggles = categoryToggles,
                onUpdate = { updated ->
                    categoryToggles = updated
                    syncPrefs.setCategoryToggles(updated)
                },
            )

            // Layer 1 Instant LAN Sync (_habitat-sync._tcp.)
            LanSyncSection(
                snapshot = lanSnapshot,
                isSyncingLan = isSyncingLan,
                onRefreshDiscovery = {
                    lanEngine.stop()
                    lanEngine.startIfOnWifi()
                },
                onSyncPeer = { peer ->
                    if (!isSyncingLan) {
                        isSyncingLan = true
                        scope.launch {
                            lanEngine.syncWithPeer(peer)
                                .onSuccess { sum ->
                                    syncStatusNote = sum.message
                                    conflictAuditLog = syncPrefs.getConflictAuditLog()
                                    dotController.triggerNormalized(0.5f, 0.35f, strength = 1.1f, tint = pulseTint, isCascade = false)
                                }
                                .onFailure { t ->
                                    syncStatusNote = t.message ?: "LAN sync failed — Drive/SAF active"
                                }
                            isSyncingLan = false
                        }
                    }
                },
                onUnpairPeer = { paired ->
                    syncPrefs.removePairedLanPeer(paired.peerDeviceId)
                    lanEngine.refreshPairedPeers()
                    syncStatusNote = "Unpaired ${paired.peerLabel}."
                },
            )

            // Pairing-Code Encrypted Gemini Key & LAN Pairing Vault
            PairingVaultSection(
                hasLocalGeminiKey = geminiVerifier.hasApiKey(),
                activeSession = activePairingSession,
                discoveredPeers = lanSnapshot.discoveredPeers,
                incomingLanVaults = incomingLanVaults,
                driveVaultBlobs = driveVaultBlobs,
                pairingFeedback = pairingFeedback,
                isBusy = isPairingBusy,
                onCreateSession = { includeKey ->
                    val rawKey = if (includeKey) geminiVerifier.getApiKey().orEmpty() else ""
                    val session = vaultManager.createSession(
                        senderDeviceId = syncPrefs.deviceId,
                        senderDeviceLabel = syncPrefs.getDeviceLabel(),
                        geminiApiKey = rawKey,
                    )
                    syncPrefs.savePendingPairingLanKey(session.vaultId, session.lanSharedKeyB64)
                    activePairingSession = session
                    pairingFeedback = "One-time pairing code created (valid for 5 minutes)."
                },
                onSendSessionOverLan = { peer, session ->
                    isPairingBusy = true
                    scope.launch {
                        lanEngine.sendPairingVaultToPeer(peer, session.blob)
                            .onSuccess {
                                syncPrefs.savePairedLanPeer(
                                    LanPairedPeer(
                                        peerDeviceId = peer.deviceId,
                                        peerLabel = peer.deviceLabel,
                                        sharedKeyB64 = session.lanSharedKeyB64,
                                        pairedAtMs = System.currentTimeMillis(),
                                    ),
                                )
                                lanEngine.refreshPairedPeers()
                                pairingFeedback = "Encrypted vault delivered over Wi-Fi LAN to ${peer.deviceLabel}. Enter code on peer."
                            }
                            .onFailure { t ->
                                pairingFeedback = "Direct LAN transfer failed (${t.message}). Try Drive Fallback."
                            }
                        isPairingBusy = false
                    }
                },
                onUploadSessionToDrive = { session ->
                    isPairingBusy = true
                    scope.launch {
                        when (val res = driveTransport.uploadPairingVaultBlob(session.blob)) {
                            is SyncTransport.Result.Ok ->
                                pairingFeedback = "Encrypted vault uploaded to Drive appDataFolder (auto-deletes on pickup or after 5m)."
                            is SyncTransport.Result.AuthNeeded ->
                                pairingFeedback = res.reason
                            is SyncTransport.Result.Error ->
                                pairingFeedback = "Drive upload failed: ${res.message}"
                        }
                        isPairingBusy = false
                    }
                },
                onCancelSession = {
                    activePairingSession?.let { syncPrefs.removePendingPairingLanKey(it.vaultId) }
                    vaultManager.invalidateCurrentSession()
                    activePairingSession = null
                    pairingFeedback = "Pairing session cancelled."
                },
                onFetchDriveVaults = {
                    isPairingBusy = true
                    scope.launch {
                        when (val res = driveTransport.listPairingVaultBlobs()) {
                            is SyncTransport.Result.Ok -> {
                                driveVaultBlobs = res.data
                                pairingFeedback = if (res.data.isEmpty()) {
                                    "No active encrypted Drive vault found."
                                } else {
                                    "Found ${res.data.size} encrypted vault(s) in Drive."
                                }
                            }
                            is SyncTransport.Result.AuthNeeded -> pairingFeedback = res.reason
                            is SyncTransport.Result.Error -> pairingFeedback = "Drive vault check failed: ${res.message}"
                        }
                        isPairingBusy = false
                    }
                },
                onDecryptAndPair = { blob, enteredCode ->
                    isPairingBusy = true
                    scope.launch {
                        when (val res = vaultManager.attemptDecrypt(blob, enteredCode)) {
                            is PairingDecryptResult.Success -> {
                                val payload = res.payload
                                val keyImported = if (payload.geminiApiKey.isNotBlank()) {
                                    geminiVerifier.saveApiKey(payload.geminiApiKey).also { ok ->
                                        if (ok) viewModel.syncGeminiUiState()
                                    }
                                } else {
                                    false
                                }
                                syncPrefs.savePairedLanPeer(
                                    LanPairedPeer(
                                        peerDeviceId = payload.senderDeviceId,
                                        peerLabel = payload.senderDeviceLabel.ifBlank { payload.senderDeviceId.take(8) },
                                        sharedKeyB64 = payload.lanSharedKeyB64,
                                        pairedAtMs = System.currentTimeMillis(),
                                    ),
                                )
                                lanEngine.consumeIncomingVault(blob.vaultId)
                                driveVaultBlobs = driveVaultBlobs.filterNot { it.vaultId == blob.vaultId }
                                driveTransport.deleteDriveFileByName(PairingVaultBlob.fileName(blob.vaultId))
                                lanEngine.refreshPairedPeers()
                                pairingFeedback = if (keyImported) {
                                    "Paired with ${payload.senderDeviceLabel} and saved Gemini key to Android Keystore."
                                } else {
                                    "Paired with ${payload.senderDeviceLabel} for encrypted AES-256-GCM LAN sync."
                                }
                            }
                            is PairingDecryptResult.InvalidCode -> {
                                pairingFeedback = "Wrong pairing code (${res.remainingAttempts}/${res.maxAttempts} attempts left)."
                            }
                            is PairingDecryptResult.LockedOut -> {
                                lanEngine.consumeIncomingVault(blob.vaultId)
                                driveVaultBlobs = driveVaultBlobs.filterNot { it.vaultId == blob.vaultId }
                                pairingFeedback = res.reason
                            }
                            is PairingDecryptResult.Expired -> {
                                lanEngine.consumeIncomingVault(blob.vaultId)
                                driveVaultBlobs = driveVaultBlobs.filterNot { it.vaultId == blob.vaultId }
                                pairingFeedback = res.reason
                            }
                            is PairingDecryptResult.InvalidBlob -> {
                                pairingFeedback = res.reason
                            }
                        }
                        isPairingBusy = false
                    }
                },
            )

            // Conflict & Anti-Cheat Resolver Audit Log
            ConflictAuditSection(
                records = conflictAuditLog,
                onClear = {
                    syncPrefs.clearConflictAuditLog()
                    conflictAuditLog = emptyList()
                },
            )

            // Local Curbox Group Map (Live dropdown pickers + manual fallback)
            LocalCurboxGroupMapSection(
                groupMap = localCurboxMap,
                availableGroups = curboxBlockGroups,
                onRefreshGroups = {
                    scope.launch {
                        appContainer.curboxClient.refresh()
                        syncStatusNote = "Refreshed Curbox groups (${appContainer.curboxClient.blockGroupsFlow.value.size} found)."
                    }
                },
                onSave = { updated ->
                    localCurboxMap = updated
                    syncPrefs.setLocalCurboxGroupMap(updated)
                    syncStatusNote = "Saved local Curbox group map for this device."
                },
            )

            // OEM Battery Reliability
            OemBatteryReliabilityCard(
                status = batteryStatus,
                onOpenSettings = {
                    OemBatteryHelper.openBatteryOptimizationSettings(context)
                },
            )

            // Manual .jsonl Export / Import & SHA-256 Checksum
            SectionHeader(title = "MANUAL .JSONL BACKUP")
            HabitatCard(contentPadding = PaddingValues(14.dp)) {
                val checksumLabel = if (ledgerSha256.isNotEmpty()) {
                    "SHA-256 ${ledgerSha256.take(16)}…"
                } else {
                    "SHA-${state.ledgerChecksumShort}"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Ledger Checksum", style = HabitatTextTokens.RowSubtitle, color = semantics.mutedCaption)
                    Text(
                        text = checksumLabel,
                        style = HabitatTextTokens.MonoCaption,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("ledger_checksum_text"),
                    )
                }
                if (ledgerSha256.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = ledgerSha256,
                        style = HabitatTextTokens.MonoCaption,
                        color = semantics.mutedCaption,
                    )
                }
                syncFileFeedback?.let { feedback ->
                    Spacer(modifier = Modifier.height(10.dp))
                    val statusColor = when {
                        feedback.isBusy -> MaterialTheme.colorScheme.primary
                        feedback.isError -> MaterialTheme.colorScheme.error
                        else -> semantics.positive
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sync_file_status"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (feedback.isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = statusColor,
                            )
                        } else {
                            Icon(
                                imageVector = if (feedback.isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                                contentDescription = if (feedback.isError) "Sync file error" else "Sync file success",
                                tint = statusColor,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = feedback.message,
                            style = HabitatTextTokens.RowSubtitle,
                            color = statusColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                val isBusy = syncFileFeedback?.isBusy == true
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HabitatPillButton(
                        onClick = {
                            if (!isBusy) {
                                val stamp = EXPORT_STAMP_FMT.format(LocalDateTime.now())
                                exportLauncher.launch("habitat-ledger-$stamp.jsonl")
                            }
                        },
                        enabled = !isBusy,
                        containerColor = semantics.cardHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_jsonl_button"),
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Export .jsonl")
                    }
                    HabitatPillButton(
                        onClick = {
                            if (!isBusy) {
                                importLauncher.launch(arrayOf("*/*"))
                            }
                        },
                        enabled = !isBusy,
                        containerColor = semantics.cardHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_jsonl_button"),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Import")
                    }
                }
            }
        }

    if (showRegisterDialog) {
        RegisterPairDeviceDialog(
            localDeviceId = syncPrefs.deviceId,
            localDeviceLabel = localDeviceLabel,
            hasDriveToken = hasDriveToken,
            driveNeedsAuth = syncSnapshot.needsAuthReconnect,
            registeredDevicesCount = syncSnapshot.registeredDevices.size.coerceAtLeast(1),
            lanSnapshot = lanSnapshot,
            hasLocalGeminiKey = geminiVerifier.hasApiKey(),
            activeSession = activePairingSession,
            pairingFeedback = pairingFeedback,
            isBusy = isPairingBusy,
            onConnectDrive = {
                if (activity != null) {
                    driveTransport.requestInteractiveAuth(activity) { outcome ->
                        when (outcome) {
                            is DriveAppDataTransport.InteractiveAuthOutcome.Authorized -> {
                                hasDriveToken = true
                                pairingFeedback = "Google Drive connected with drive.appdata scope."
                                syncCoordinator.refreshStatus()
                            }
                            is DriveAppDataTransport.InteractiveAuthOutcome.NeedsResolution -> {
                                driveResolutionLauncher.launch(
                                    IntentSenderRequest.Builder(outcome.intentSender).build(),
                                )
                            }
                            is DriveAppDataTransport.InteractiveAuthOutcome.SetupNeeded ->
                                pairingFeedback = outcome.message
                            is DriveAppDataTransport.InteractiveAuthOutcome.Failed ->
                                pairingFeedback = outcome.message
                        }
                    }
                }
            },
            onCreateLanSession = { includeKey ->
                val rawKey = if (includeKey) geminiVerifier.getApiKey().orEmpty() else ""
                val session = vaultManager.createSession(
                    senderDeviceId = syncPrefs.deviceId,
                    senderDeviceLabel = localDeviceLabel,
                    geminiApiKey = rawKey,
                )
                syncPrefs.savePendingPairingLanKey(session.vaultId, session.lanSharedKeyB64)
                activePairingSession = session
                pairingFeedback = "6-digit pairing code created (valid for 5 minutes)."
            },
            onSendSessionOverLan = { peer, session ->
                isPairingBusy = true
                scope.launch {
                    lanEngine.sendPairingVaultToPeer(peer, session.blob)
                        .onSuccess {
                            syncPrefs.savePairedLanPeer(
                                LanPairedPeer(
                                    peerDeviceId = peer.deviceId,
                                    peerLabel = peer.deviceLabel,
                                    sharedKeyB64 = session.lanSharedKeyB64,
                                    pairedAtMs = System.currentTimeMillis(),
                                ),
                            )
                            lanEngine.refreshPairedPeers()
                            pairingFeedback = "Pairing vault sent to ${peer.deviceLabel} over Wi-Fi."
                        }
                        .onFailure { t ->
                            pairingFeedback = "Direct LAN send blocked (${t.message}). Try Drive Fallback."
                        }
                    isPairingBusy = false
                }
            },
            onUploadSessionToDrive = { session ->
                isPairingBusy = true
                scope.launch {
                    when (val res = driveTransport.uploadPairingVaultBlob(session.blob)) {
                        is SyncTransport.Result.Ok ->
                            pairingFeedback = "Encrypted vault uploaded to Drive appDataFolder (5m TTL)."
                        is SyncTransport.Result.AuthNeeded -> pairingFeedback = res.reason
                        is SyncTransport.Result.Error -> pairingFeedback = "Drive upload failed: ${res.message}"
                    }
                    isPairingBusy = false
                }
            },
            onConnectManualIp = { rawHostPort ->
                isPairingBusy = true
                scope.launch {
                    lanEngine.connectManualPeer(rawHostPort)
                        .onSuccess { peer ->
                            pairingFeedback = "Reached ${peer.deviceLabel} (${peer.host}:${peer.port})."
                        }
                        .onFailure { t ->
                            pairingFeedback = t.message ?: "Could not reach peer."
                        }
                    isPairingBusy = false
                }
            },
            onRefreshLan = {
                lanEngine.stop()
                lanEngine.startIfOnWifi()
            },
            onDismiss = { showRegisterDialog = false },
        )
    }
}

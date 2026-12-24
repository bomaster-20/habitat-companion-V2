package com.habitat.companion.ui.state

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.ContextCompat
import com.habitat.companion.app.AppContainer
import com.habitat.companion.feature.proofs.camera.ProofFileStore
import com.habitat.companion.core.curbox.CurboxClient
import com.habitat.companion.core.curbox.CurboxFsmSnapshot
import com.habitat.companion.core.curbox.CurboxFsmState
import com.habitat.companion.core.diag.HabitatDiag
import com.habitat.companion.core.database.LedgerDatabase
import com.habitat.companion.ledger.LedgerEvent as DbLedgerEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.Locale

/**
 * Clean Slice-2 repository seams keeping `ICurboxApi` v7, SQLite ledger, `CameraX`, and
 * `.jsonl` / Syncthing sync strictly behind interfaces.
 */

interface CurboxBridge {
    val status: CurboxStatusSnapshot
    val statusFlow: StateFlow<CurboxStatusSnapshot>
        get() = MutableStateFlow(status)
    fun setProfile(profile: CurboxProfile): String
    fun reconnect(): String
    fun triggerBreakGlass(): String
    suspend fun runTestPing(): CurboxPingResult = CurboxPingResult(
        timestampLabel = "offline",
        succeeded = false,
        summary = "Curbox bridge unavailable (offline mode)",
        rawDetails = "No CurboxClient attached.",
    )
}

/** Offline fallback stub — zero Accessibility / Shizuku / Internet permissions required. */
object NoOpCurboxBridge : CurboxBridge {
    override val status: CurboxStatusSnapshot = CurboxStatusSnapshot(
        connectionState = CurboxConnectionState.DISCONNECTED,
        shizukuGranted = false,
        apiVersion = 7,
        activeProfile = CurboxProfile.STUDY,
        safetyExemptApps = SAFETY_EXEMPT_APPS,
        shizukuState = CurboxShizukuState.UNKNOWN_OFFLINE,
        shizukuAppInstalled = false,
    )

    override fun setProfile(profile: CurboxProfile): String =
        "Curbox v7 offline stub · ${profile.label} queued for AIDL bind"

    override fun reconnect(): String =
        "Curbox v7 bind unavailable (offline mode)"

    override fun triggerBreakGlass(): String =
        "Break-glass logged locally · InstaPay Egypt, Banking, Phone & Emergency stay exempt"
}

/**
 * Real Curbox IPC bridge backed by [CurboxClient] and its Mutex-guarded FSM.
 * Note: `ICurboxApi.aidl` exposes no Shizuku field or profile setter; Shizuku is tracked
 * independently via `ShizukuManager`, and the selected profile is persisted locally in
 * `habitat_curbox_prefs` (keeping `AppearanceStore.kt` untouched).
 */
class RealCurboxBridge(
    private val client: CurboxClient,
    private val container: AppContainer,
    context: Context? = null,
) : CurboxBridge {

    private val profilePrefs = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var selectedProfile: CurboxProfile = loadSavedProfile()

    private val _statusFlow = MutableStateFlow(mapSnapshot(client.fsmSnapshotFlow.value))
    override val statusFlow: StateFlow<CurboxStatusSnapshot> = _statusFlow.asStateFlow()

    init {
        container.ioScope.launch {
            merge(
                client.fsmSnapshotFlow,
                client.envInfoFlow,
                client.lastPingResultFlow,
                container.shizukuManager.snapshot,
            ).conflate().collect {
                _statusFlow.value = mapSnapshot(client.fsmSnapshotFlow.value)
            }
        }
    }

    override val status: CurboxStatusSnapshot
        get() = mapSnapshot(client.fsmSnapshotFlow.value)

    private fun mapSnapshot(fsm: CurboxFsmSnapshot): CurboxStatusSnapshot {
        val env = client.envInfoFlow.value
        val verSuffix = (fsm.appVersionName ?: env.curboxVersionName)?.let { " v$it" }.orEmpty()
        val sz = container.shizukuManager.snapshot.value
        val (mappedState, detail, apiVersion, isBinding, errorMsg) = when (fsm.state) {
            CurboxFsmState.READY -> SnapshotFields(
                state = CurboxConnectionState.CONNECTED_V7,
                detail = "Connected to Curbox$verSuffix · API v${fsm.apiVersion}",
                apiVersion = fsm.apiVersion,
            )
            CurboxFsmState.CONNECTED_UNGRANTED -> SnapshotFields(
                state = CurboxConnectionState.PERMISSION_NEEDED,
                detail = "Connected to Curbox$verSuffix · Tap Request Approval to grant access",
                apiVersion = fsm.apiVersion,
            )
            CurboxFsmState.REQUESTING_PERMISSION -> SnapshotFields(
                state = CurboxConnectionState.PERMISSION_NEEDED,
                detail = "Awaiting Curbox approval…",
                apiVersion = fsm.apiVersion,
            )
            CurboxFsmState.BINDING -> SnapshotFields(
                state = CurboxConnectionState.DISCONNECTED,
                detail = "Binding to ${fsm.selectedPackage ?: "Curbox"}… (5s timeout)",
                apiVersion = 0,
                isBinding = true,
            )
            CurboxFsmState.NOT_INSTALLED -> SnapshotFields(
                state = CurboxConnectionState.DISCONNECTED,
                detail = "Curbox is not installed",
                apiVersion = 0,
                errorMessage = fsm.errorMessage,
            )
            CurboxFsmState.ERROR -> SnapshotFields(
                state = CurboxConnectionState.DISCONNECTED,
                detail = fsm.errorMessage ?: "Curbox IPC error",
                apiVersion = fsm.apiVersion,
                errorMessage = fsm.errorMessage,
            )
            CurboxFsmState.DISCONNECTED -> SnapshotFields(
                state = CurboxConnectionState.DISCONNECTED,
                detail = if (env.curboxInstalled) {
                    "Curbox$verSuffix offline"
                } else {
                    "Curbox (neth.iecal.curbox) not detected"
                },
                apiVersion = 0,
            )
        }
        val szCompat = when (sz.status) {
            com.habitat.companion.core.shizuku.ShizukuStatus.READY -> CurboxShizukuState.ACTIVE_IN_CURBOX
            com.habitat.companion.core.shizuku.ShizukuStatus.NEEDS_PERMISSION,
            com.habitat.companion.core.shizuku.ShizukuStatus.DENIED_OPEN_SHIZUKU -> CurboxShizukuState.NOT_GRANTED_IN_CURBOX
            else -> CurboxShizukuState.UNKNOWN_OFFLINE
        }
        return CurboxStatusSnapshot(
            connectionState = mappedState,
            shizukuGranted = sz.isReady,
            apiVersion = apiVersion,
            activeProfile = selectedProfile,
            safetyExemptApps = SAFETY_EXEMPT_APPS,
            statusDetail = detail,
            isBinding = isBinding,
            errorMessage = errorMsg,
            shizukuState = szCompat,
            shizukuAppInstalled = sz.packageInstalled,
            lastPingResult = client.lastPingResultFlow.value,
        )
    }

    private fun loadSavedProfile(): CurboxProfile {
        val id = profilePrefs?.getString(KEY_SELECTED_PROFILE, null) ?: return CurboxProfile.STUDY
        return CurboxProfile.entries.firstOrNull { it.id == id } ?: CurboxProfile.STUDY
    }

    override fun setProfile(profile: CurboxProfile): String {
        selectedProfile = profile
        profilePrefs?.edit()?.putString(KEY_SELECTED_PROFILE, profile.id)?.apply()
        _statusFlow.value = mapSnapshot(client.fsmSnapshotFlow.value)
        return if (client.isConnectedAndGranted()) {
            "Profile ${profile.label} saved locally (Curbox API has no profile setter yet)"
        } else {
            "Curbox unbound — ${profile.label} saved locally until Curbox connects"
        }
    }

    override fun reconnect(): String {
        client.recheck()
        return if (client.isConnectedAndGranted()) {
            "Refreshing Curbox API connection"
        } else {
            "Re-checking Curbox API connection…"
        }
    }

    override suspend fun runTestPing(): CurboxPingResult {
        val result = client.runDiagnosticPing()
        _statusFlow.value = mapSnapshot(client.fsmSnapshotFlow.value)
        return result
    }

    override fun triggerBreakGlass(): String {
        container.applyEvent(
            DbLedgerEvent(
                type = DbLedgerEvent.EventType.DEVELOPER_SANDBOX,
                origin = DbLedgerEvent.ORIGIN_USER,
                metaJson = """{"action":"break_glass","cooldownSec":30}""",
            )
        )
        return "Break-glass logged · InstaPay Egypt, Banking, Phone & Emergency stay exempt"
    }

    private data class SnapshotFields(
        val state: CurboxConnectionState,
        val detail: String,
        val apiVersion: Int,
        val isBinding: Boolean = false,
        val errorMessage: String? = null,
    )

    companion object {
        private const val PREFS_NAME = "habitat_curbox_prefs"
        private const val KEY_SELECTED_PROFILE = "selected_curbox_profile"
        private const val MIN_FULL_API_VERSION = 7
    }
}

val SAFETY_EXEMPT_APPS: List<String> = listOf("InstaPay Egypt", "Banking", "Phone", "Emergency")

/** SQLite-backed append-only ledger repository (no Room / KSP). */
interface LedgerRepository {
    fun getAllEventsDesc(): List<DbLedgerEvent>
    fun getAllEventsAsc(): List<DbLedgerEvent>
    fun appendEvent(event: DbLedgerEvent): Long
    fun clearSandbox(): Int
    fun clearAll()
}

class SqliteLedgerRepository(
    private val db: LedgerDatabase,
    private val deviceIdProvider: () -> String = { "local" },
) : LedgerRepository {

    override fun getAllEventsDesc(): List<DbLedgerEvent> = db.getAllEventsDesc()

    override fun getAllEventsAsc(): List<DbLedgerEvent> = db.getAllEventsAsc()

    override fun appendEvent(event: DbLedgerEvent): Long {
        val stamped = if (event.deviceId == "local") event.copy(deviceId = deviceIdProvider()) else event
        return db.insert(stamped)
    }

    override fun clearSandbox(): Int = db.deleteSandboxEvents()

    override fun clearAll() {
        db.clearAllEvents()
    }
}

data class ProofCaptureResult(
    val sha256: String,
    val filePath: String,
    val byteSize: Long,
    val capturedAtMs: Long,
)

sealed interface ProofCaptureOutcome {
    data class Success(val result: ProofCaptureResult) : ProofCaptureOutcome
    data class Failure(val message: String) : ProofCaptureOutcome
}

interface ProofCaptureRepository {
    val isAvailable: Boolean
    fun capturePlaceholderHash(): String
    fun hasCameraPermission(): Boolean = false
    fun createProofOutputFile(): File? = null
    suspend fun hashProofFile(file: File): ProofCaptureOutcome =
        ProofCaptureOutcome.Failure("CameraX proof repository not attached")
    suspend fun finalizeStrict(file: File): com.habitat.companion.feature.proofs.camera.ProofFinalizeResult =
        com.habitat.companion.feature.proofs.camera.ProofFinalizeResult.Failure(
            stage = com.habitat.companion.feature.proofs.camera.CameraErrorStage.STORAGE,
            message = "CameraX proof repository not attached",
        )
    suspend fun deleteProofFile(filePath: String) {}
}

/** Fallback stub used only when no Android Context is attached (e.g., previews / unit tests). */
object NoOpProofCaptureRepository : ProofCaptureRepository {
    override val isAvailable: Boolean = false
    override fun capturePlaceholderHash(): String = "SLICE_3_CAMERA_STUB"
}

/**
 * Slice 3C: Real local-only CameraX proof capture repository.
 * Stores captures strictly in app-internal files storage (no broad storage permissions),
 * computes a streaming SHA-256 digest of the captured photo, and never uploads images.
 */
class CameraXProofCaptureRepository(
    private val context: Context,
) : ProofCaptureRepository {

    @Volatile
    private var lastCapturedHash: String = ""

    override val isAvailable: Boolean
        get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

    override fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED

    override fun capturePlaceholderHash(): String = lastCapturedHash

    override fun createProofOutputFile(): File? = ProofFileStore.createTempCaptureFile(context)

    override suspend fun finalizeStrict(file: File): com.habitat.companion.feature.proofs.camera.ProofFinalizeResult =
        withContext(Dispatchers.IO) {
            val res = ProofFileStore.finalizeAtomicallyStrict(context, file)
            if (res is com.habitat.companion.feature.proofs.camera.ProofFinalizeResult.Success) {
                lastCapturedHash = res.stored.sha256
            }
            res
        }

    override suspend fun hashProofFile(file: File): ProofCaptureOutcome = withContext(Dispatchers.IO) {
        try {
            when (val res = finalizeStrict(file)) {
                is com.habitat.companion.feature.proofs.camera.ProofFinalizeResult.Success -> {
                    val stored = res.stored
                    ProofCaptureOutcome.Success(
                        ProofCaptureResult(
                            sha256 = stored.sha256,
                            filePath = stored.filePath,
                            byteSize = stored.byteSize,
                            capturedAtMs = stored.capturedAtMs,
                        ),
                    )
                }
                is com.habitat.companion.feature.proofs.camera.ProofFinalizeResult.Failure -> {
                    ProofCaptureOutcome.Failure(res.message)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ProofCaptureOutcome.Failure(t.message ?: "Failed to process captured photo (${t.javaClass.simpleName})")
        }
    }

    override suspend fun deleteProofFile(filePath: String) = withContext(Dispatchers.IO) {
        if (filePath.isBlank()) return@withContext
        try {
            ProofFileStore.deleteManagedFile(context, filePath)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            HabitatDiag.log("PROOF", "deleteProofFile failed: ${t.javaClass.simpleName}: ${t.message}")
        }
        Unit
    }

    companion object {
        private const val IO_BUFFER_BYTES = 32 * 1024
        private val HEX_CHARS = "0123456789abcdef".toCharArray()

        internal fun bytesToHex(bytes: ByteArray): String {
            val chars = CharArray(bytes.size * 2)
            for (i in bytes.indices) {
                val v = bytes[i].toInt() and 0xFF
                chars[i * 2] = HEX_CHARS[v ushr 4]
                chars[i * 2 + 1] = HEX_CHARS[v and 0x0F]
            }
            return String(chars)
        }
    }
}

@Serializable
data class JsonlLedgerHeader(
    val format: String = FORMAT_ID,
    val schemaVersion: Int = DbLedgerEvent.CURRENT_SCHEMA_VERSION,
    val exportedAtMs: Long,
    val eventCount: Int,
    val sha256: String,
) {
    companion object {
        const val FORMAT_ID = "habitat-ledger-jsonl"
    }
}

sealed interface LedgerExportResult {
    data class Success(
        val eventCount: Int,
        val sha256: String,
        val exportedAtMs: Long,
    ) : LedgerExportResult

    data class Failure(val message: String) : LedgerExportResult
}

sealed interface LedgerImportResult {
    data class Success(
        val insertedCount: Int,
        val duplicateCount: Int,
        val totalInFile: Int,
        val sha256: String,
        val checksumVerified: Boolean,
    ) : LedgerImportResult

    data class Failure(val message: String) : LedgerImportResult
}

interface LedgerSyncRepository {
    val isConfigured: Boolean
    fun computeLedgerChecksum(): String
    suspend fun exportToUri(uri: Uri): LedgerExportResult
    suspend fun importFromUri(uri: Uri): LedgerImportResult
    fun exportJsonlStub(checksum: String): String
    fun syncNowStub(): String
}

/** Fallback stub used when no Android Context / SQLite ledger is attached (e.g., previews). */
object NoOpLedgerSyncRepository : LedgerSyncRepository {
    override val isConfigured: Boolean = false
    override fun computeLedgerChecksum(): String = ""
    override suspend fun exportToUri(uri: Uri): LedgerExportResult =
        LedgerExportResult.Failure("Local .jsonl repository not attached")
    override suspend fun importFromUri(uri: Uri): LedgerImportResult =
        LedgerImportResult.Failure("Local .jsonl repository not attached")
    override fun exportJsonlStub(checksum: String): String =
        "Export unavailable (checksum $checksum) · repository not attached"
    override fun syncNowStub(): String =
        "Standalone offline mode · repository not attached"
}

/**
 * Slice 3A: Real local `.jsonl` ledger export/import backed by [LedgerDatabase] and Android's
 * Storage Access Framework (zero extra storage permissions).
 *
 * File format (UTF-8, `\n`-delimited):
 * - Line 1: [JsonlLedgerHeader] with `format`, `schemaVersion`, `exportedAtMs`, `eventCount`,
 *   and lowercase hex `sha256` computed over the canonical event lines joined by `\n`.
 * - Lines 2..N: One serialized [DbLedgerEvent] JSON object per line ordered chronologically.
 *
 * Imports verify `sha256` and `eventCount` before writing anything to SQLite and deduplicate
 * idempotently by event `id` (both within the file and against existing DB rows).
 */
class JsonlLedgerSyncRepository(
    private val context: Context,
    private val db: LedgerDatabase,
    private val onImportCommitted: () -> Unit = {},
) : LedgerSyncRepository {

    override val isConfigured: Boolean = true

    private val lineJson = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    override fun computeLedgerChecksum(): String {
        val events = db.getAllEventsAsc()
        val digest = MessageDigest.getInstance("SHA-256")
        for (i in events.indices) {
            if (i > 0) digest.update(NEWLINE_BYTE)
            digest.update(lineJson.encodeToString(events[i]).toByteArray(StandardCharsets.UTF_8))
        }
        return CameraXProofCaptureRepository.bytesToHex(digest.digest())
    }

    override suspend fun exportToUri(uri: Uri): LedgerExportResult = withContext(Dispatchers.IO) {
        try {
            val events = db.getAllEventsAsc()
            val eventLines = ArrayList<String>(events.size)
            val digest = MessageDigest.getInstance("SHA-256")
            for (i in events.indices) {
                val line = lineJson.encodeToString(events[i])
                eventLines.add(line)
                if (i > 0) digest.update(NEWLINE_BYTE)
                digest.update(line.toByteArray(StandardCharsets.UTF_8))
            }
            val digestHex = CameraXProofCaptureRepository.bytesToHex(digest.digest())
            val exportedAtMs = System.currentTimeMillis()
            val header = JsonlLedgerHeader(
                exportedAtMs = exportedAtMs,
                eventCount = eventLines.size,
                sha256 = digestHex,
            )

            val outputStream = try {
                context.contentResolver.openOutputStream(uri, "wt")
            } catch (_: IllegalArgumentException) {
                context.contentResolver.openOutputStream(uri)
            } ?: return@withContext LedgerExportResult.Failure("Unable to open destination file for writing")

            outputStream.use { stream ->
                BufferedWriter(OutputStreamWriter(stream, StandardCharsets.UTF_8), IO_BUFFER_BYTES).use { writer ->
                    writer.write(lineJson.encodeToString(header))
                    writer.newLine()
                    for (line in eventLines) {
                        writer.write(line)
                        writer.newLine()
                    }
                    writer.flush()
                }
            }

            LedgerExportResult.Success(
                eventCount = eventLines.size,
                sha256 = digestHex,
                exportedAtMs = exportedAtMs,
            )
        } catch (se: SecurityException) {
            LedgerExportResult.Failure("Permission denied for selected file: ${se.message ?: "unknown"}")
        } catch (e: Exception) {
            LedgerExportResult.Failure(e.message ?: "Failed to export .jsonl ledger")
        }
    }

    override suspend fun importFromUri(uri: Uri): LedgerImportResult = withContext(Dispatchers.IO) {
        try {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext LedgerImportResult.Failure("Unable to open selected file for reading")

            var header: JsonlLedgerHeader? = null
            var eventCount = 0
            var totalBytes = 0L
            val digest = MessageDigest.getInstance("SHA-256")
            val decoded = mutableListOf<DbLedgerEvent>()
            var lineNumber = 0
            var firstNonBlankSeen = false

            inputStream.use { stream ->
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8), IO_BUFFER_BYTES).use { reader ->
                    while (true) {
                        val rawLine = reader.readLine() ?: break
                        lineNumber++
                        totalBytes += rawLine.length.toLong() + 1L
                        if (totalBytes > MAX_IMPORT_BYTES) {
                            return@withContext LedgerImportResult.Failure("File exceeds 50 MB safety limit")
                        }
                        if (eventCount >= MAX_IMPORT_LINES) {
                            return@withContext LedgerImportResult.Failure("File exceeds $MAX_IMPORT_LINES line safety limit")
                        }
                        val trimmed = rawLine.trim()
                        if (trimmed.isEmpty()) continue

                        if (!firstNonBlankSeen) {
                            firstNonBlankSeen = true
                            val parsedHeader = parseHeaderIfPresent(trimmed)
                            if (parsedHeader != null) {
                                header = parsedHeader
                                continue
                            }
                        }

                        if (eventCount > 0) digest.update(NEWLINE_BYTE)
                        digest.update(trimmed.toByteArray(StandardCharsets.UTF_8))
                        eventCount++

                        val event = try {
                            lineJson.decodeFromString<DbLedgerEvent>(trimmed)
                        } catch (e: SerializationException) {
                            return@withContext LedgerImportResult.Failure(
                                "Invalid event JSON at line $lineNumber: ${e.message ?: "parse error"}"
                            )
                        }
                        if (event.id.isBlank() || event.typeName.isBlank()) {
                            return@withContext LedgerImportResult.Failure(
                                "Event at line $lineNumber is missing required id or typeName"
                            )
                        }
                        decoded.add(event)
                    }
                }
            }

            if (!firstNonBlankSeen) {
                return@withContext LedgerImportResult.Failure("Selected .jsonl file is empty")
            }

            val computedDigest = CameraXProofCaptureRepository.bytesToHex(digest.digest())
            val parsedHeader = header
            if (parsedHeader != null) {
                if (parsedHeader.eventCount != eventCount) {
                    return@withContext LedgerImportResult.Failure(
                        "Event count mismatch (header=${parsedHeader.eventCount}, found=$eventCount)"
                    )
                }
                if (!hashesEqual(parsedHeader.sha256, computedDigest)) {
                    return@withContext LedgerImportResult.Failure(
                        "SHA-256 checksum mismatch (expected ${parsedHeader.sha256.take(12)}…, got ${computedDigest.take(12)}…)"
                    )
                }
            }

            val uniqueEvents = decoded.distinctBy { it.id }
            val intraFileDuplicates = decoded.size - uniqueEvents.size
            val (inserted, dbDuplicates) = db.insertBatchIdempotent(uniqueEvents)
            if (inserted > 0) {
                onImportCommitted()
            }

            LedgerImportResult.Success(
                insertedCount = inserted,
                duplicateCount = intraFileDuplicates + dbDuplicates,
                totalInFile = decoded.size,
                sha256 = computedDigest,
                checksumVerified = parsedHeader != null,
            )
        } catch (se: SecurityException) {
            LedgerImportResult.Failure("Permission denied for selected file: ${se.message ?: "unknown"}")
        } catch (e: Exception) {
            LedgerImportResult.Failure(e.message ?: "Failed to import .jsonl ledger")
        }
    }

    override fun exportJsonlStub(checksum: String): String =
        "Use Export .jsonl to choose a destination file (SHA-256 ${checksum.take(12)}…)"

    override fun syncNowStub(): String =
        "Local .jsonl export/import active · automatic peer sync lands in a later slice"

    private fun parseHeaderIfPresent(firstLine: String): JsonlLedgerHeader? {
        val element = runCatching { lineJson.parseToJsonElement(firstLine) }.getOrNull() ?: return null
        val obj = element as? JsonObject ?: return null
        val format = obj["format"]?.jsonPrimitive?.contentOrNull ?: return null
        if (format != JsonlLedgerHeader.FORMAT_ID) return null
        return runCatching { lineJson.decodeFromString<JsonlLedgerHeader>(firstLine) }.getOrNull()
    }

    companion object {
        private const val MAX_IMPORT_BYTES = 50L * 1024L * 1024L
        private const val MAX_IMPORT_LINES = 250_000
        private const val IO_BUFFER_BYTES = 32 * 1024
        private val NEWLINE_BYTE = '\n'.code.toByte()

        internal fun sha256Hex(payload: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(payload.toByteArray(StandardCharsets.UTF_8))
            return CameraXProofCaptureRepository.bytesToHex(digest)
        }

        internal fun sha256LinesHex(lines: Sequence<String>): String {
            val digest = MessageDigest.getInstance("SHA-256")
            var index = 0
            for (line in lines) {
                if (index > 0) digest.update(NEWLINE_BYTE)
                digest.update(line.toByteArray(StandardCharsets.UTF_8))
                index++
            }
            return CameraXProofCaptureRepository.bytesToHex(digest.digest())
        }

        private fun hashesEqual(expectedHex: String, actualHex: String): Boolean {
            val a = expectedHex.trim().lowercase(Locale.ROOT).toByteArray(StandardCharsets.UTF_8)
            val b = actualHex.trim().lowercase(Locale.ROOT).toByteArray(StandardCharsets.UTF_8)
            return MessageDigest.isEqual(a, b)
        }
    }
}

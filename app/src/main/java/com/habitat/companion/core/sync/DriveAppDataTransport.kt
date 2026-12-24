package com.habitat.companion.core.sync

import android.app.Activity
import android.content.Context
import android.content.IntentSender
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.habitat.companion.core.diag.HabitatDiag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.coroutines.resume

/**
 * Conflict-free Google Drive `appDataFolder` REST v3 transport.
 *
 * Uses per-device files ONLY (never a shared mutable manifest):
 * - `delta_<deviceId>_<clock>.jsonl.gz` (immutable per-device delta envelopes)
 * - `device_<deviceId>.json` (owned solely by `<deviceId>`)
 * - `proof_<sha256>.jpg` (content-addressed optional photo media)
 *
 * Zero billing card required. Requires enabling **Google Drive API** and adding scope
 * `https://www.googleapis.com/auth/drive.appdata` in the same free Google Cloud project as Tasks.
 */
class DriveAppDataTransport(
    private val context: Context,
    private val prefsStore: SyncPrefsStore,
) : SyncTransport {

    override val kind: SyncTransportKind = SyncTransportKind.DRIVE_APPDATA

    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    sealed interface InteractiveAuthOutcome {
        data class Authorized(val accessToken: String) : InteractiveAuthOutcome
        data class NeedsResolution(val intentSender: IntentSender) : InteractiveAuthOutcome
        data class SetupNeeded(val message: String) : InteractiveAuthOutcome
        data class Failed(val message: String) : InteractiveAuthOutcome
    }

    fun buildAuthRequest(): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
            .build()

    fun requestInteractiveAuth(
        activity: Activity,
        onOutcome: (InteractiveAuthOutcome) -> Unit,
    ) {
        try {
            Identity.getAuthorizationClient(activity)
                .authorize(buildAuthRequest())
                .addOnSuccessListener { result ->
                    handleAuthResult(result, onOutcome)
                }
                .addOnFailureListener { e ->
                    onOutcome(classifyInteractiveFailure(e))
                }
        } catch (t: Throwable) {
            onOutcome(classifyInteractiveFailure(t))
        }
    }

    fun handleAuthResultIntent(
        activity: Activity,
        data: android.content.Intent?,
        onOutcome: (InteractiveAuthOutcome) -> Unit,
    ) {
        try {
            val result = Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
            handleAuthResult(result, onOutcome)
        } catch (t: Throwable) {
            onOutcome(classifyInteractiveFailure(t))
        }
    }

    private fun handleAuthResult(
        result: AuthorizationResult,
        onOutcome: (InteractiveAuthOutcome) -> Unit,
    ) {
        val pending = result.pendingIntent
        if (result.hasResolution() && pending != null) {
            onOutcome(InteractiveAuthOutcome.NeedsResolution(pending.intentSender))
            return
        }
        val token = result.accessToken
        if (!token.isNullOrBlank()) {
            prefsStore.setDriveAccessToken(token)
            prefsStore.setDriveAuthNeeded(false)
            onOutcome(InteractiveAuthOutcome.Authorized(token))
        } else {
            onOutcome(InteractiveAuthOutcome.Failed("Drive authorization returned no access token."))
        }
    }

    private fun classifyInteractiveFailure(t: Throwable): InteractiveAuthOutcome {
        val msg = t.message.orEmpty()
        if (msg.contains("UNREGISTERED_ON_API_CONSOLE", ignoreCase = true) ||
            msg.contains("DEVELOPER_ERROR", ignoreCase = true) ||
            (t is ApiException && t.statusCode == 10)
        ) {
            prefsStore.setDriveAuthNeeded(true)
            return InteractiveAuthOutcome.SetupNeeded(
                "Enable Google Drive API + scope drive.appdata in Google Cloud Console for com.habitat.companion.",
            )
        }
        return InteractiveAuthOutcome.Failed(msg.ifBlank { t.javaClass.simpleName })
    }

    /**
     * Background-safe token lookup (no Activity).
     * If `hasResolution()` is true or setup is missing, returns `null` immediately and flags
     * `drive_auth_needed = true` so WorkManager NEVER loops retries.
     */
    private suspend fun resolveTokenSilently(): SyncTransport.Result<String> {
        prefsStore.getDriveAccessToken()?.let { return SyncTransport.Result.Ok(it) }
        return suspendCancellableCoroutine { cont ->
            try {
                Identity.getAuthorizationClient(appContext)
                    .authorize(buildAuthRequest())
                    .addOnSuccessListener { result ->
                        val token = result.accessToken
                        if (!result.hasResolution() && !token.isNullOrBlank()) {
                            prefsStore.setDriveAccessToken(token)
                            prefsStore.setDriveAuthNeeded(false)
                            if (cont.isActive) cont.resume(SyncTransport.Result.Ok(token))
                        } else {
                            prefsStore.setDriveAuthNeeded(true)
                            if (cont.isActive) {
                                cont.resume(
                                    SyncTransport.Result.AuthNeeded("Reconnect Google Drive to resume sync."),
                                )
                            }
                        }
                    }
                    .addOnFailureListener { e ->
                        prefsStore.setDriveAuthNeeded(true)
                        val msg = e.message.orEmpty()
                        val reason = if (msg.contains("UNREGISTERED_ON_API_CONSOLE", ignoreCase = true) ||
                            (e is ApiException && e.statusCode == 10)
                        ) {
                            "Drive API / OAuth SHA-1 not registered in Cloud Console."
                        } else {
                            "Google Drive sign-in needed."
                        }
                        if (cont.isActive) cont.resume(SyncTransport.Result.AuthNeeded(reason))
                    }
            } catch (t: Throwable) {
                prefsStore.setDriveAuthNeeded(true)
                if (cont.isActive) {
                    cont.resume(SyncTransport.Result.AuthNeeded("Drive auth unavailable: ${t.javaClass.simpleName}"))
                }
            }
        }
    }

    private fun isOnline(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private suspend fun <T> withToken(
        block: suspend (token: String) -> SyncTransport.Result<T>,
    ): SyncTransport.Result<T> = withContext(Dispatchers.IO) {
        if (!isOnline()) {
            return@withContext SyncTransport.Result.Error("Offline", isOffline = true)
        }
        when (val tok = resolveTokenSilently()) {
            is SyncTransport.Result.Ok -> block(tok.data)
            is SyncTransport.Result.AuthNeeded -> tok
            is SyncTransport.Result.Error -> tok
        }
    }

    private suspend fun executeWithBackoff(
        url: String,
        method: String,
        token: String,
        contentType: String? = null,
        bodyBytes: ByteArray? = null,
    ): HttpOutcome {
        var attempt = 0
        while (true) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = method
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    setRequestProperty("Authorization", "Bearer $token")
                    if (contentType != null) setRequestProperty("Content-Type", contentType)
                    if (bodyBytes != null) {
                        doOutput = true
                        setFixedLengthStreamingMode(bodyBytes.size)
                        BufferedOutputStream(outputStream, 16 * 1024).use { out ->
                            out.write(bodyBytes)
                        }
                    }
                }
                val code = conn.responseCode
                if (code in 200..299) {
                    val data = conn.inputStream?.use { BufferedInputStream(it, 16 * 1024).readBytes() }
                        ?: ByteArray(0)
                    return HttpOutcome(code, data, null)
                }
                val errBody = conn.errorStream?.use { it.readBytes().toString(StandardCharsets.UTF_8) }
                if (code == 401 || code == 403) {
                    prefsStore.setDriveAccessToken(null)
                    prefsStore.setDriveAuthNeeded(true)
                    return HttpOutcome(code, ByteArray(0), errBody ?: "Auth rejected ($code)")
                }
                if (shouldRetryHttp(code) && attempt < MAX_RETRIES) {
                    attempt++
                    delay(RETRY_BASE_MS * attempt)
                    continue
                }
                return HttpOutcome(code, ByteArray(0), errBody ?: "HTTP $code")
            } catch (t: Throwable) {
                if (attempt < MAX_RETRIES) {
                    attempt++
                    delay(RETRY_BASE_MS * attempt)
                    continue
                }
                HabitatDiag.log("SYNC", "Drive $method failed: ${t.javaClass.simpleName}: ${t.message}")
                return HttpOutcome(0, ByteArray(0), t.message ?: t.javaClass.simpleName)
            } finally {
                conn?.disconnect()
            }
        }
    }

    private data class HttpOutcome(
        val code: Int,
        val bytes: ByteArray,
        val error: String?,
    )

    private data class DriveFileMeta(val id: String, val name: String)

    private suspend fun listAppDataFiles(
        token: String,
        namePrefix: String? = null,
    ): SyncTransport.Result<List<DriveFileMeta>> {
        val query = buildString {
            append("'appDataFolder' in parents and trashed = false")
            if (!namePrefix.isNullOrBlank()) {
                val safe = namePrefix.replace("'", "")
                append(" and name contains '")
                append(safe)
                append("'")
            }
        }
        val url = buildListFilesUrl(query)
        val res = executeWithBackoff(url, "GET", token)
        if (res.code == 401 || res.code == 403) {
            return SyncTransport.Result.AuthNeeded("Google Drive access expired — reconnect.")
        }
        if (res.code !in 200..299) {
            return SyncTransport.Result.Error("Drive list failed (${res.code}): ${res.error.orEmpty().take(90)}")
        }
        return try {
            val root = JSONObject(res.bytes.toString(StandardCharsets.UTF_8))
            val arr = root.optJSONArray("files")
            val out = ArrayList<DriveFileMeta>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val name = obj.optString("name")
                    if (id.isNotBlank() && name.isNotBlank()) {
                        out.add(DriveFileMeta(id, name))
                    }
                }
            }
            SyncTransport.Result.Ok(out)
        } catch (t: Throwable) {
            SyncTransport.Result.Error("Drive list parse error: ${t.javaClass.simpleName}")
        }
    }

    private suspend fun findFileIdByExactName(token: String, exactName: String): String? {
        val safe = exactName.replace("'", "")
        val url = buildListFilesUrl("'appDataFolder' in parents and name = '$safe' and trashed = false")
        val res = executeWithBackoff(url, "GET", token)
        if (res.code !in 200..299) return null
        return runCatching {
            val arr = JSONObject(res.bytes.toString(StandardCharsets.UTF_8)).optJSONArray("files")
            arr?.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private suspend fun uploadOrUpdateMultipart(
        token: String,
        fileName: String,
        mimeType: String,
        payload: ByteArray,
    ): SyncTransport.Result<Unit> {
        val existingId = findFileIdByExactName(token, fileName)
        val boundary = "habitat_${System.currentTimeMillis()}"
        val metadataJson = if (existingId == null) {
            """{"name":"$fileName","parents":["appDataFolder"]}"""
        } else {
            """{"name":"$fileName"}"""
        }
        val body = ByteArrayOutputStream(payload.size + 512).apply {
            write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadataJson\r\n".toByteArray(StandardCharsets.UTF_8))
            write("--$boundary\r\nContent-Type: $mimeType\r\n\r\n".toByteArray(StandardCharsets.UTF_8))
            write(payload)
            write("\r\n--$boundary--\r\n".toByteArray(StandardCharsets.UTF_8))
        }.toByteArray()

        val url = if (existingId == null) {
            "$UPLOAD_BASE/files?uploadType=multipart&fields=id,name"
        } else {
            "$UPLOAD_BASE/files/$existingId?uploadType=multipart&fields=id,name"
        }
        val method = if (existingId == null) "POST" else "PATCH"
        val res = executeWithBackoff(url, method, token, "multipart/related; boundary=$boundary", body)
        if (res.code == 401 || res.code == 403) {
            return SyncTransport.Result.AuthNeeded("Google Drive access expired — reconnect.")
        }
        if (res.code !in 200..299) {
            return SyncTransport.Result.Error("Drive upload $fileName failed (${res.code})")
        }
        return SyncTransport.Result.Ok(Unit)
    }

    override suspend fun listDeviceHeartbeats(): SyncTransport.Result<List<DeviceHeartbeat>> =
        withToken { token ->
            val filesRes = listAppDataFiles(token, namePrefix = "device_")
            if (filesRes !is SyncTransport.Result.Ok) {
                @Suppress("UNCHECKED_CAST")
                return@withToken filesRes as SyncTransport.Result<List<DeviceHeartbeat>>
            }
            val devices = ArrayList<DeviceHeartbeat>()
            for (meta in filesRes.data) {
                if (!meta.name.startsWith("device_") || !meta.name.endsWith(".json")) continue
                val res = executeWithBackoff("$API_BASE/files/${meta.id}?alt=media", "GET", token)
                if (res.code in 200..299) {
                    runCatching {
                        json.decodeFromString(
                            DeviceHeartbeat.serializer(),
                            res.bytes.toString(StandardCharsets.UTF_8),
                        )
                    }.onSuccess { devices.add(it) }
                }
            }
            SyncTransport.Result.Ok(devices)
        }

    override suspend fun listDeltaFiles(excludeDeviceId: String): SyncTransport.Result<List<String>> =
        withToken { token ->
            val ownPrefix = "delta_${SyncDeltaEnvelope.sanitizeFileToken(excludeDeviceId)}_"
            val filesRes = listAppDataFiles(token, namePrefix = "delta_")
            if (filesRes !is SyncTransport.Result.Ok) {
                @Suppress("UNCHECKED_CAST")
                return@withToken filesRes as SyncTransport.Result<List<String>>
            }
            val filtered = filesRes.data
                .map { it.name }
                .filter { it.startsWith("delta_") && it.endsWith(".jsonl.gz") && !it.startsWith(ownPrefix) }
                .sorted()
            SyncTransport.Result.Ok(filtered)
        }

    override suspend fun uploadDelta(fileName: String, envelope: SyncDeltaEnvelope): SyncTransport.Result<Unit> =
        withToken { token ->
            val compressed = gzipEnvelope(json, envelope)
            uploadOrUpdateMultipart(token, fileName, "application/gzip", compressed)
        }

    override suspend fun downloadDelta(fileName: String): SyncTransport.Result<SyncDeltaEnvelope> =
        withToken { token ->
            val id = findFileIdByExactName(token, fileName)
                ?: return@withToken SyncTransport.Result.Error("Delta not found: $fileName")
            val res = executeWithBackoff("$API_BASE/files/$id?alt=media", "GET", token)
            if (res.code == 401 || res.code == 403) {
                return@withToken SyncTransport.Result.AuthNeeded("Google Drive access expired — reconnect.")
            }
            if (res.code !in 200..299) {
                return@withToken SyncTransport.Result.Error("Drive download failed (${res.code})")
            }
            return@withToken try {
                SyncTransport.Result.Ok(gunzipEnvelope(json, res.bytes))
            } catch (t: Throwable) {
                SyncTransport.Result.Error("Corrupt delta $fileName: ${t.javaClass.simpleName}")
            }
        }

    override suspend fun deleteOwnDeltasOlderThan(deviceId: String, keepFileName: String): SyncTransport.Result<Int> =
        withToken { token ->
            val ownPrefix = "delta_${SyncDeltaEnvelope.sanitizeFileToken(deviceId)}_"
            val filesRes = listAppDataFiles(token, namePrefix = ownPrefix)
            if (filesRes !is SyncTransport.Result.Ok) {
                @Suppress("UNCHECKED_CAST")
                return@withToken filesRes as SyncTransport.Result<Int>
            }
            var deleted = 0
            for (meta in filesRes.data) {
                if (meta.name.startsWith(ownPrefix) && meta.name != keepFileName) {
                    val res = executeWithBackoff("$API_BASE/files/${meta.id}", "DELETE", token)
                    if (res.code in 200..299 || res.code == 204) {
                        deleted++
                    }
                }
            }
            SyncTransport.Result.Ok(deleted)
        }

    override suspend fun uploadHeartbeat(heartbeat: DeviceHeartbeat): SyncTransport.Result<Unit> =
        withToken { token ->
            val payload = json.encodeToString(DeviceHeartbeat.serializer(), heartbeat)
                .toByteArray(StandardCharsets.UTF_8)
            val hbRes = uploadOrUpdateMultipart(
                token,
                SyncDeltaEnvelope.deviceFileName(heartbeat.deviceId),
                "application/json",
                payload,
            )
            if (hbRes is SyncTransport.Result.Ok) {
                runCatching { upsertDeviceRegistryEntryLocked(token, heartbeat) }
            }
            hbRes
        }

    /** Reads the compact shared `devices.json` registry from Drive `appDataFolder`. */
    suspend fun readDeviceRegistry(): SyncTransport.Result<DeviceRegistryDocument> =
        withToken { token ->
            val id = findFileIdByExactName(token, DEVICE_REGISTRY_FILE)
                ?: return@withToken SyncTransport.Result.Ok(DeviceRegistryDocument())
            val res = executeWithBackoff("$API_BASE/files/$id?alt=media", "GET", token)
            if (res.code == 401 || res.code == 403) {
                return@withToken SyncTransport.Result.AuthNeeded("Google Drive access expired — reconnect.")
            }
            if (res.code !in 200..299) {
                return@withToken SyncTransport.Result.Error("Drive registry read failed (${res.code})")
            }
            val doc = runCatching {
                json.decodeFromString(
                    DeviceRegistryDocument.serializer(),
                    res.bytes.toString(StandardCharsets.UTF_8),
                )
            }.getOrElse { DeviceRegistryDocument() }
            SyncTransport.Result.Ok(doc)
        }

    private suspend fun upsertDeviceRegistryEntryLocked(token: String, heartbeat: DeviceHeartbeat) {
        val existingId = findFileIdByExactName(token, DEVICE_REGISTRY_FILE)
        val currentDoc = if (existingId != null) {
            val res = executeWithBackoff("$API_BASE/files/$existingId?alt=media", "GET", token)
            if (res.code in 200..299) {
                runCatching {
                    json.decodeFromString(
                        DeviceRegistryDocument.serializer(),
                        res.bytes.toString(StandardCharsets.UTF_8),
                    )
                }.getOrElse { DeviceRegistryDocument() }
            } else {
                DeviceRegistryDocument()
            }
        } else {
            DeviceRegistryDocument()
        }
        val nextEntry = DeviceRegistryEntry(
            deviceId = heartbeat.deviceId,
            deviceName = heartbeat.deviceLabel.ifBlank { heartbeat.model },
            model = heartbeat.model,
            vclock = heartbeat.latestLamportClock,
            lastSyncedAtMs = heartbeat.lastSeenMs,
        )
        val merged = (listOf(nextEntry) + currentDoc.devices.filterNot { it.deviceId == nextEntry.deviceId })
            .sortedByDescending { it.lastSyncedAtMs }
            .take(24)
        val updated = DeviceRegistryDocument(
            schemaVersion = 1,
            updatedAtMs = heartbeat.lastSeenMs,
            devices = merged,
        )
        val bytes = json.encodeToString(DeviceRegistryDocument.serializer(), updated)
            .toByteArray(StandardCharsets.UTF_8)
        uploadOrUpdateMultipart(token, DEVICE_REGISTRY_FILE, "application/json", bytes)
    }

    override suspend fun uploadProofPhotoIfMissing(sha256: String, file: File): SyncTransport.Result<Boolean> =
        withToken { token ->
            if (!file.exists() || !file.isFile) {
                return@withToken SyncTransport.Result.Ok(false)
            }
            val remoteName = SyncDeltaEnvelope.proofMediaFileName(sha256)
            if (findFileIdByExactName(token, remoteName) != null) {
                return@withToken SyncTransport.Result.Ok(false)
            }
            val bytes = FileInputStream(file).use { it.readBytes() }
            when (val up = uploadOrUpdateMultipart(token, remoteName, "image/jpeg", bytes)) {
                is SyncTransport.Result.Ok -> SyncTransport.Result.Ok(true)
                is SyncTransport.Result.AuthNeeded -> up
                is SyncTransport.Result.Error -> up
            }
        }

    override suspend fun downloadProofPhoto(sha256: String, destination: File): SyncTransport.Result<Boolean> =
        withToken { token ->
            if (destination.exists() && destination.length() > 0L) {
                return@withToken SyncTransport.Result.Ok(false)
            }
            val remoteName = SyncDeltaEnvelope.proofMediaFileName(sha256)
            val id = findFileIdByExactName(token, remoteName)
                ?: return@withToken SyncTransport.Result.Ok(false)
            val res = executeWithBackoff("$API_BASE/files/$id?alt=media", "GET", token)
            if (res.code == 401 || res.code == 403) {
                return@withToken SyncTransport.Result.AuthNeeded("Google Drive access expired — reconnect.")
            }
            if (res.code !in 200..299) {
                return@withToken SyncTransport.Result.Error("Photo download failed (${res.code})")
            }
            val tmp = File(destination.parentFile, "${destination.name}.tmp")
            return@withToken try {
                destination.parentFile?.mkdirs()
                FileOutputStream(tmp).use { it.write(res.bytes) }
                if (!tmp.renameTo(destination)) {
                    tmp.copyTo(destination, overwrite = true)
                    tmp.delete()
                }
                SyncTransport.Result.Ok(true)
            } catch (t: Throwable) {
                tmp.delete()
                SyncTransport.Result.Error("Save photo failed: ${t.javaClass.simpleName}")
            }
        }

    /** Uploads a one-time PBKDF2 + AES-GCM encrypted pairing vault (`vault_<id>.enc.json`) to Drive `appDataFolder`. */
    suspend fun uploadPairingVaultBlob(blob: PairingVaultBlob): SyncTransport.Result<String> =
        withToken { token ->
            val fileName = PairingVaultBlob.fileName(blob.vaultId)
            val payload = json.encodeToString(PairingVaultBlob.serializer(), blob)
                .toByteArray(StandardCharsets.UTF_8)
            when (val res = uploadOrUpdateMultipart(token, fileName, "application/json", payload)) {
                is SyncTransport.Result.Ok -> SyncTransport.Result.Ok(fileName)
                is SyncTransport.Result.AuthNeeded -> res
                is SyncTransport.Result.Error -> res
            }
        }

    /**
     * Lists active remote pairing vault blobs from Drive `appDataFolder`, sweeping any expired blobs
     * (`expiresAtMs < nowMs`) automatically so transient pairing files never linger in Drive.
     */
    suspend fun listPairingVaultBlobs(
        excludeSenderDeviceId: String = prefsStore.deviceId,
        nowMs: Long = System.currentTimeMillis(),
    ): SyncTransport.Result<List<PairingVaultBlob>> =
        withToken { token ->
            val filesRes = listAppDataFiles(token, namePrefix = "vault_")
            if (filesRes !is SyncTransport.Result.Ok) {
                @Suppress("UNCHECKED_CAST")
                return@withToken filesRes as SyncTransport.Result<List<PairingVaultBlob>>
            }
            val active = ArrayList<PairingVaultBlob>()
            for (meta in filesRes.data) {
                if (!meta.name.startsWith("vault_") || !meta.name.endsWith(".enc.json")) continue
                val res = executeWithBackoff("$API_BASE/files/${meta.id}?alt=media", "GET", token)
                if (res.code !in 200..299) continue
                val blob = runCatching {
                    json.decodeFromString(
                        PairingVaultBlob.serializer(),
                        res.bytes.toString(StandardCharsets.UTF_8),
                    )
                }.getOrNull() ?: continue
                if (blob.isExpiredAt(nowMs)) {
                    executeWithBackoff("$API_BASE/files/${meta.id}", "DELETE", token)
                    continue
                }
                if (blob.senderDeviceId != excludeSenderDeviceId) {
                    active.add(blob)
                }
            }
            SyncTransport.Result.Ok(active.sortedByDescending { it.createdAtMs })
        }

    /** Immediately deletes a named file (e.g. a consumed one-time vault blob) from Drive `appDataFolder`. */
    suspend fun deleteDriveFileByName(fileName: String): SyncTransport.Result<Boolean> =
        withToken { token ->
            val id = findFileIdByExactName(token, fileName)
                ?: return@withToken SyncTransport.Result.Ok(false)
            val res = executeWithBackoff("$API_BASE/files/$id", "DELETE", token)
            when {
                res.code == 401 || res.code == 403 ->
                    SyncTransport.Result.AuthNeeded("Google Drive access expired — reconnect.")
                res.code in 200..299 || res.code == 204 || res.code == 404 ->
                    SyncTransport.Result.Ok(true)
                else -> SyncTransport.Result.Error("Drive delete failed (${res.code})")
            }
        }

    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        const val DEVICE_REGISTRY_FILE = "devices.json"
        internal const val API_BASE = "https://www.googleapis.com/drive/v3"
        internal const val UPLOAD_BASE = "https://www.googleapis.com/upload/drive/v3"
        internal const val FIELDS_LIST_FILES = "files(id,name,modifiedTime,size)"
        private const val TIMEOUT_MS = 15_000
        private const val MAX_RETRIES = 2
        private const val RETRY_BASE_MS = 800L

        internal fun shouldRetryHttp(code: Int): Boolean =
            code == 429 || code == 500 || code == 502 || code == 503 || code == 504

        internal fun buildListFilesUrl(query: String): String {
            val encodedQ = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
            val encodedFields = URLEncoder.encode(FIELDS_LIST_FILES, StandardCharsets.UTF_8.name())
            return "$API_BASE/files?spaces=appDataFolder&pageSize=100&q=$encodedQ&fields=$encodedFields"
        }

        internal fun gzipEnvelope(json: Json, envelope: SyncDeltaEnvelope): ByteArray {
            val raw = json.encodeToString(SyncDeltaEnvelope.serializer(), envelope)
                .toByteArray(StandardCharsets.UTF_8)
            val bos = ByteArrayOutputStream(raw.size / 2 + 64)
            GZIPOutputStream(bos).use { gz -> gz.write(raw) }
            return bos.toByteArray()
        }

        internal fun gunzipEnvelope(json: Json, compressed: ByteArray): SyncDeltaEnvelope {
            val raw = GZIPInputStream(ByteArrayInputStream(compressed)).use { gz ->
                gz.readBytes().toString(StandardCharsets.UTF_8)
            }
            return json.decodeFromString(SyncDeltaEnvelope.serializer(), raw)
        }
    }
}

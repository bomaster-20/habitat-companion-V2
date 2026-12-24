package com.habitat.companion.core.sync

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.habitat.companion.core.diag.HabitatDiag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

/**
 * 100% local, cloud-free P2P sync transport backed by an Android SAF directory (ideal for
 * **Syncthing**, Nextcloud local folder, or any folder-sync app).
 *
 * Writes per-device files atomically via `.tmp` -> rename and safely ignores/merges any
 * Syncthing conflict copies (`*.sync-conflict-*`).
 */
class SafFolderTransport(
    private val context: Context,
    private val prefsStore: SyncPrefsStore,
) : SyncTransport {

    override val kind: SyncTransportKind = SyncTransportKind.SAF_FOLDER

    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun resolveRootDir(): DocumentFile? {
        val rawUri = prefsStore.getSafFolderUri() ?: return null
        return runCatching {
            DocumentFile.fromTreeUri(appContext, Uri.parse(rawUri))?.takeIf { it.exists() && it.isDirectory }
        }.getOrNull()
    }

    private fun writeBytesAtomic(
        dir: DocumentFile,
        targetName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Boolean {
        val tmpName = "$targetName.tmp"
        return try {
            dir.findFile(tmpName)?.delete()
            val tmpFile = dir.createFile(mimeType, tmpName) ?: return false
            appContext.contentResolver.openOutputStream(tmpFile.uri, "wt")?.use { out ->
                BufferedOutputStream(out, 16 * 1024).use { it.write(bytes) }
            } ?: run {
                tmpFile.delete()
                return false
            }
            dir.findFile(targetName)?.delete()
            if (!tmpFile.renameTo(targetName)) {
                // Fallback for SAF providers that restrict renameTo across same directory
                val finalFile = dir.createFile(mimeType, targetName) ?: run {
                    tmpFile.delete()
                    return false
                }
                appContext.contentResolver.openOutputStream(finalFile.uri, "wt")?.use { out ->
                    BufferedOutputStream(out, 16 * 1024).use { it.write(bytes) }
                }
                tmpFile.delete()
            }
            true
        } catch (t: Throwable) {
            HabitatDiag.log("SYNC", "SAF atomic write $targetName failed: ${t.javaClass.simpleName}: ${t.message}")
            runCatching { dir.findFile(tmpName)?.delete() }
            false
        }
    }

    override suspend fun listDeviceHeartbeats(): SyncTransport.Result<List<DeviceHeartbeat>> =
        withContext(Dispatchers.IO) {
            val dir = resolveRootDir()
                ?: return@withContext SyncTransport.Result.Error("Synced folder not accessible — re-select folder.")
            val devices = ArrayList<DeviceHeartbeat>()
            for (f in dir.listFiles()) {
                val name = f.name ?: continue
                if (!name.startsWith("device_") || !name.endsWith(".json") || name.endsWith(".tmp")) continue
                val bytes = runCatching {
                    appContext.contentResolver.openInputStream(f.uri)?.use { it.readBytes() }
                }.getOrNull() ?: continue
                runCatching {
                    json.decodeFromString(DeviceHeartbeat.serializer(), bytes.toString(StandardCharsets.UTF_8))
                }.onSuccess { devices.add(it) }
            }
            SyncTransport.Result.Ok(devices)
        }

    override suspend fun listDeltaFiles(excludeDeviceId: String): SyncTransport.Result<List<String>> =
        withContext(Dispatchers.IO) {
            val dir = resolveRootDir()
                ?: return@withContext SyncTransport.Result.Error("Synced folder not accessible.")
            val ownPrefix = "delta_${SyncDeltaEnvelope.sanitizeFileToken(excludeDeviceId)}_"
            val files = dir.listFiles()
                .mapNotNull { it.name }
                .filter { name ->
                    name.startsWith("delta_") &&
                        !name.endsWith(".tmp") &&
                        (name.endsWith(".jsonl.gz") || name.contains(".sync-conflict-")) &&
                        !name.startsWith(ownPrefix)
                }
                .sorted()
            SyncTransport.Result.Ok(files)
        }

    override suspend fun uploadDelta(fileName: String, envelope: SyncDeltaEnvelope): SyncTransport.Result<Unit> =
        withContext(Dispatchers.IO) {
            val dir = resolveRootDir()
                ?: return@withContext SyncTransport.Result.Error("Synced folder not accessible.")
            val gz = DriveAppDataTransport.gzipEnvelope(json, envelope)
            if (writeBytesAtomic(dir, fileName, "application/gzip", gz)) {
                SyncTransport.Result.Ok(Unit)
            } else {
                SyncTransport.Result.Error("Could not write $fileName to synced folder.")
            }
        }

    override suspend fun downloadDelta(fileName: String): SyncTransport.Result<SyncDeltaEnvelope> =
        withContext(Dispatchers.IO) {
            val dir = resolveRootDir()
                ?: return@withContext SyncTransport.Result.Error("Synced folder not accessible.")
            val file = dir.findFile(fileName)
                ?: return@withContext SyncTransport.Result.Error("Delta missing in folder: $fileName")
            val bytes = appContext.contentResolver.openInputStream(file.uri)?.use {
                BufferedInputStream(it, 16 * 1024).readBytes()
            } ?: return@withContext SyncTransport.Result.Error("Cannot read $fileName")
            return@withContext try {
                SyncTransport.Result.Ok(DriveAppDataTransport.gunzipEnvelope(json, bytes))
            } catch (t: Throwable) {
                SyncTransport.Result.Error("Corrupt delta $fileName: ${t.javaClass.simpleName}")
            }
        }

    override suspend fun deleteOwnDeltasOlderThan(deviceId: String, keepFileName: String): SyncTransport.Result<Int> =
        withContext(Dispatchers.IO) {
            val dir = resolveRootDir()
                ?: return@withContext SyncTransport.Result.Error("Synced folder not accessible.")
            val ownPrefix = "delta_${SyncDeltaEnvelope.sanitizeFileToken(deviceId)}_"
            var count = 0
            for (f in dir.listFiles()) {
                val name = f.name ?: continue
                if (name.startsWith(ownPrefix) && name != keepFileName && f.delete()) {
                    count++
                }
            }
            SyncTransport.Result.Ok(count)
        }

    override suspend fun uploadHeartbeat(heartbeat: DeviceHeartbeat): SyncTransport.Result<Unit> =
        withContext(Dispatchers.IO) {
            val dir = resolveRootDir()
                ?: return@withContext SyncTransport.Result.Error("Synced folder not accessible.")
            val bytes = json.encodeToString(DeviceHeartbeat.serializer(), heartbeat)
                .toByteArray(StandardCharsets.UTF_8)
            val name = SyncDeltaEnvelope.deviceFileName(heartbeat.deviceId)
            if (writeBytesAtomic(dir, name, "application/json", bytes)) {
                SyncTransport.Result.Ok(Unit)
            } else {
                SyncTransport.Result.Error("Could not write device heartbeat.")
            }
        }

    override suspend fun uploadProofPhotoIfMissing(sha256: String, file: File): SyncTransport.Result<Boolean> =
        withContext(Dispatchers.IO) {
            val dir = resolveRootDir()
                ?: return@withContext SyncTransport.Result.Error("Synced folder not accessible.")
            if (!file.exists() || !file.isFile) return@withContext SyncTransport.Result.Ok(false)
            val remoteName = SyncDeltaEnvelope.proofMediaFileName(sha256)
            if (dir.findFile(remoteName) != null) return@withContext SyncTransport.Result.Ok(false)
            val bytes = FileInputStream(file).use { it.readBytes() }
            if (writeBytesAtomic(dir, remoteName, "image/jpeg", bytes)) {
                SyncTransport.Result.Ok(true)
            } else {
                SyncTransport.Result.Error("Photo copy failed: $remoteName")
            }
        }

    override suspend fun downloadProofPhoto(sha256: String, destination: File): SyncTransport.Result<Boolean> =
        withContext(Dispatchers.IO) {
            if (destination.exists() && destination.length() > 0L) return@withContext SyncTransport.Result.Ok(false)
            val dir = resolveRootDir()
                ?: return@withContext SyncTransport.Result.Error("Synced folder not accessible.")
            val remoteName = SyncDeltaEnvelope.proofMediaFileName(sha256)
            val src = dir.findFile(remoteName) ?: return@withContext SyncTransport.Result.Ok(false)
            val tmp = File(destination.parentFile, "${destination.name}.tmp")
            return@withContext try {
                destination.parentFile?.mkdirs()
                appContext.contentResolver.openInputStream(src.uri)?.use { input ->
                    FileOutputStream(tmp).use { out ->
                        input.copyTo(out, bufferSize = 16 * 1024)
                    }
                } ?: return@withContext SyncTransport.Result.Ok(false)
                if (!tmp.renameTo(destination)) {
                    tmp.copyTo(destination, overwrite = true)
                    tmp.delete()
                }
                SyncTransport.Result.Ok(true)
            } catch (t: Throwable) {
                tmp.delete()
                SyncTransport.Result.Error("Read photo failed: ${t.javaClass.simpleName}")
            }
        }

    companion object {
        /** Builds a safe atomic temp name without altering conflict markers. */
        fun tempFileNameFor(targetName: String): String = "$targetName.tmp"
    }
}

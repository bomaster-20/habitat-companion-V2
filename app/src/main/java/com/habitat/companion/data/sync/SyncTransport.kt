package com.habitat.companion.data.sync

import java.io.File

/**
 * Pluggable zero-card sync transport contract.
 * All implementations store per-device immutable/owned files only:
 * - `delta_<deviceId>_<clock>.jsonl.gz`
 * - `device_<deviceId>.json`
 * - optional `proof_<sha256>.jpg`
 */
interface SyncTransport {
    val kind: SyncTransportKind

    sealed interface Result<out T> {
        data class Ok<T>(val data: T) : Result<T>
        data class AuthNeeded(val reason: String) : Result<Nothing>
        data class Error(val message: String, val isOffline: Boolean = false) : Result<Nothing>
    }

    suspend fun listDeviceHeartbeats(): Result<List<DeviceHeartbeat>>

    suspend fun listDeltaFiles(excludeDeviceId: String): Result<List<String>>

    suspend fun uploadDelta(fileName: String, envelope: SyncDeltaEnvelope): Result<Unit>

    suspend fun downloadDelta(fileName: String): Result<SyncDeltaEnvelope>

    suspend fun deleteOwnDeltasOlderThan(deviceId: String, keepFileName: String): Result<Int>

    suspend fun uploadHeartbeat(heartbeat: DeviceHeartbeat): Result<Unit>

    suspend fun uploadProofPhotoIfMissing(sha256: String, file: File): Result<Boolean>

    suspend fun downloadProofPhoto(sha256: String, destination: File): Result<Boolean>
}

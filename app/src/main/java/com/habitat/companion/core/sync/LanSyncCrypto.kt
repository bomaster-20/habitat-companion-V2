package com.habitat.companion.core.sync

import kotlinx.serialization.Serializable
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

/**
 * Authenticated & AES-256-GCM encrypted LAN sync frame exchanged over `_habitat-sync._tcp.`.
 * Binds `senderDeviceId | timestampMs | nonceB64` into GCM AAD so spoofing or tampering fails auth tag check.
 */
@Serializable
data class LanEncryptedFrame(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val senderDeviceId: String,
    val timestampMs: Long,
    val nonceB64: String,
    val ivB64: String,
    val ciphertextB64: String,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

/** Result of authenticating and decrypting a [LanEncryptedFrame]. */
sealed interface LanDecryptOutcome {
    data class Verified(val plaintext: String, val senderDeviceId: String) : LanDecryptOutcome
    data class Rejected(val reason: String, val isReplayOrSkew: Boolean = false) : LanDecryptOutcome
}

/**
 * Replay & clock-skew protection window for [LanEncryptedFrame] exchange.
 * Rejects duplicate `(senderDeviceId, nonce)` frames and timestamps skewed > 5 minutes.
 */
class LanReplayGuard(
    private val maxSkewMs: Long = MAX_FRAME_SKEW_MS,
) {
    private val seenNonces = ConcurrentHashMap<String, Long>()

    fun checkAndRecord(
        senderDeviceId: String,
        timestampMs: Long,
        nonceB64: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (senderDeviceId.isBlank() || nonceB64.length < 12) return false
        if (abs(nowMs - timestampMs) > maxSkewMs) return false
        pruneExpired(nowMs)
        val key = "${senderDeviceId}::${nonceB64}"
        val prev = seenNonces.putIfAbsent(key, timestampMs)
        return prev == null
    }

    private fun pruneExpired(nowMs: Long) {
        if (seenNonces.size <= 128) return
        val cutoff = nowMs - maxSkewMs
        val it = seenNonces.entries.iterator()
        while (it.hasNext()) {
            if (it.next().value < cutoff) it.remove()
        }
    }

    companion object {
        const val MAX_FRAME_SKEW_MS = 5 * 60_000L
    }
}

/**
 * Pure-JVM AES-256-GCM framing for Instant LAN Sync (`_habitat-sync._tcp.`).
 * Every LAN frame carries a fresh 12-byte random IV, 128-bit GCM auth tag,
 * and AAD binding `(senderDeviceId, timestampMs, nonce)`.
 */
object LanSyncCrypto {

    private const val AES_KEY_BYTES = 32
    private const val IV_BYTES = 12
    private const val NONCE_BYTES = 16
    private const val GCM_TAG_BITS = 128

    private val secureRandom = SecureRandom()

    fun encryptFrame(
        sharedKeyB64: String,
        senderDeviceId: String,
        plaintext: String,
        nowMs: Long = System.currentTimeMillis(),
    ): LanEncryptedFrame {
        val keyBytes = decodeKey256(sharedKeyB64)
        val nonce = ByteArray(NONCE_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val enc = Base64.getEncoder().withoutPadding()
        val nonceB64 = enc.encodeToString(nonce)
        val aad = buildAad(senderDeviceId, nowMs, nonceB64)
        val inputBytes = plaintext.toByteArray(StandardCharsets.UTF_8)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            val ciphertext = cipher.doFinal(inputBytes)
            LanEncryptedFrame(
                senderDeviceId = senderDeviceId,
                timestampMs = nowMs,
                nonceB64 = nonceB64,
                ivB64 = enc.encodeToString(iv),
                ciphertextB64 = enc.encodeToString(ciphertext),
            )
        } finally {
            keyBytes.fill(0)
            inputBytes.fill(0)
        }
    }

    fun decryptFrame(
        sharedKeyB64: String,
        frame: LanEncryptedFrame,
        replayGuard: LanReplayGuard,
        nowMs: Long = System.currentTimeMillis(),
    ): LanDecryptOutcome {
        val keyBytes = runCatching { decodeKey256(sharedKeyB64) }.getOrNull()
            ?: return LanDecryptOutcome.Rejected("Invalid LAN session key.")
        val iv = runCatching { Base64.getDecoder().decode(frame.ivB64) }.getOrNull()
        val ciphertext = runCatching { Base64.getDecoder().decode(frame.ciphertextB64) }.getOrNull()
        val nonceBytes = runCatching { Base64.getDecoder().decode(frame.nonceB64) }.getOrNull()
        if (iv == null || ciphertext == null || nonceBytes == null ||
            iv.size != IV_BYTES || nonceBytes.size < 12 || ciphertext.size <= 16
        ) {
            keyBytes.fill(0)
            return LanDecryptOutcome.Rejected("Malformed LAN frame envelope.")
        }
        val aad = buildAad(frame.senderDeviceId, frame.timestampMs, frame.nonceB64)
        var plaintextBytes: ByteArray? = null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            plaintextBytes = cipher.doFinal(ciphertext)
            if (!replayGuard.checkAndRecord(frame.senderDeviceId, frame.timestampMs, frame.nonceB64, nowMs)) {
                return LanDecryptOutcome.Rejected(
                    "Rejected replayed or clock-skewed LAN frame.",
                    isReplayOrSkew = true,
                )
            }
            LanDecryptOutcome.Verified(
                plaintext = String(plaintextBytes, StandardCharsets.UTF_8),
                senderDeviceId = frame.senderDeviceId,
            )
        } catch (_: Throwable) {
            LanDecryptOutcome.Rejected("LAN frame authentication failed.")
        } finally {
            keyBytes.fill(0)
            plaintextBytes?.fill(0)
        }
    }

    private fun decodeKey256(keyB64: String): ByteArray {
        val decoded = Base64.getDecoder().decode(keyB64.trim())
        require(decoded.size == AES_KEY_BYTES) {
            "Expected 256-bit LAN key (${AES_KEY_BYTES}B), got ${decoded.size}B."
        }
        return decoded
    }

    private fun buildAad(senderDeviceId: String, timestampMs: Long, nonceB64: String): ByteArray =
        "$senderDeviceId|$timestampMs|$nonceB64".toByteArray(StandardCharsets.UTF_8)
}

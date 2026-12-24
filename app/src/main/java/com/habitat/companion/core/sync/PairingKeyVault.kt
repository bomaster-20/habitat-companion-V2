package com.habitat.companion.core.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Plaintext bundle encrypted inside [PairingVaultBlob] using a one-time pairing code.
 * Never persisted to Drive, SAF, or logs in plaintext — decrypted directly into Android Keystore
 * and local backup-excluded LAN peer prefs.
 */
@Serializable
data class PairingVaultPayload(
    val geminiApiKey: String = "",
    val lanSharedKeyB64: String,
    val senderDeviceId: String,
    val senderDeviceLabel: String,
    val issuedAtMs: Long,
)

/**
 * Self-contained PBKDF2-HMAC-SHA256 + AES-256-GCM encrypted vault envelope (`vault_<vaultId>.enc.json`)
 * safe for transmission over LAN or transient storage in Google Drive `appDataFolder`.
 */
@Serializable
data class PairingVaultBlob(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val vaultId: String,
    val senderDeviceId: String,
    val senderDeviceLabel: String,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val kdfIterations: Int = DEFAULT_PBKDF2_ITERATIONS,
    val saltB64: String,
    val ivB64: String,
    val ciphertextB64: String,
    val purpose: String = PURPOSE_GEMINI_AND_LAN_PAIRING,
) {
    /** Returns `true` when [nowMs] is strictly past [expiresAtMs] or ahead of valid window. */
    fun isExpiredAt(nowMs: Long): Boolean = expiresAtMs <= 0L || nowMs > expiresAtMs

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val DEFAULT_PBKDF2_ITERATIONS = 120_000
        const val PURPOSE_GEMINI_AND_LAN_PAIRING = "HABITAT_GEMINI_LAN_PAIR_V1"

        fun fileName(vaultId: String): String {
            val safe = SyncDeltaEnvelope.sanitizeFileToken(vaultId)
            return "vault_${safe}.enc.json"
        }
    }
}

/**
 * Active sender-side pairing session holding the transient one-time code, expiry, and encrypted blob.
 */
data class ActivePairingSession(
    val vaultId: String,
    val pairingCode: String,
    val blob: PairingVaultBlob,
    val lanSharedKeyB64: String,
    val includesGeminiKey: Boolean,
    val createdAtMs: Long,
    val expiresAtMs: Long,
) {
    fun remainingMsAt(nowMs: Long): Long = (expiresAtMs - nowMs).coerceAtLeast(0L)
}

/** Result of decrypting an encrypted [PairingVaultBlob] with a user-entered pairing code. */
sealed interface PairingDecryptResult {
    data class Success(val payload: PairingVaultPayload) : PairingDecryptResult
    data class InvalidCode(val attemptsUsed: Int, val maxAttempts: Int, val remainingAttempts: Int) : PairingDecryptResult
    data class LockedOut(val attemptsUsed: Int, val rotatedPairingCode: String, val reason: String) : PairingDecryptResult
    data class Expired(val reason: String) : PairingDecryptResult
    data class InvalidBlob(val reason: String) : PairingDecryptResult
}

/**
 * Pure-JVM cryptographic engine for one-time pairing-code encrypted Gemini key + LAN key transfer.
 *
 * Security invariants:
 * - Unambiguous pairing code alphabet excluding `0`, `O`, `1`, `I`, `l`.
 * - Key derivation: `PBKDF2WithHmacSHA256` with `>= 100,000` iterations and `16B` random salt.
 * - Authenticated encryption: `AES/GCM/NoPadding` (`256`-bit key, `12B` random IV, `128-bit` auth tag)
 *   bound with strict AAD (`vaultId|senderDeviceId|createdAtMs|expiresAtMs|kdfIterations|purpose`).
 * - Strict **5-minute TTL** and **max 5 failed attempts** (lockout immediately invalidates session).
 */
object PairingKeyVault {

    /** 32-character unambiguous uppercase/digit alphabet (excludes `0`, `O`, `1`, `I`, `l`). */
    const val PAIRING_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    const val DEFAULT_CODE_LENGTH = 8
    const val MIN_CODE_LENGTH = 6
    const val MAX_CODE_LENGTH = 8
    const val MIN_PBKDF2_ITERATIONS = 100_000
    const val SALT_BYTES = 16
    const val IV_BYTES = 12
    const val AES_KEY_BITS = 256
    const val GCM_TAG_BITS = 128
    const val VAULT_TTL_MS = 5 * 60_000L
    const val MAX_FAILED_ATTEMPTS = 5

    private val secureRandom = SecureRandom()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Generates a cryptographically random 6–8 char code using [PAIRING_ALPHABET]. */
    fun generatePairingCode(length: Int = DEFAULT_CODE_LENGTH): String {
        val safeLen = length.coerceIn(MIN_CODE_LENGTH, MAX_CODE_LENGTH)
        val chars = CharArray(safeLen)
        for (i in 0 until safeLen) {
            chars[i] = PAIRING_ALPHABET[secureRandom.nextInt(PAIRING_ALPHABET.length)]
        }
        return String(chars)
    }

    /** Formats e.g. `ABCD2345` as `ABCD-2345` for clear human reading between screens. */
    fun formatForDisplay(rawCode: String): String {
        val clean = normalizeCode(rawCode)
        return if (clean.length == 8) "${clean.substring(0, 4)}-${clean.substring(4)}" else clean
    }

    /** Normalizes user-entered pairing codes by removing hyphens/spaces and uppercasing. */
    fun normalizeCode(rawCode: String): String =
        rawCode.trim().uppercase().replace("-", "").replace(" ", "")

    /** Generates a random 256-bit symmetric key encoded as Base64 for LAN AES-GCM frames. */
    fun generateLanSharedKeyB64(): String {
        val raw = ByteArray(AES_KEY_BITS / 8)
        secureRandom.nextBytes(raw)
        return try {
            Base64.getEncoder().withoutPadding().encodeToString(raw)
        } finally {
            raw.fill(0)
        }
    }

    /**
     * Encrypts [payload] into a [PairingVaultBlob] using [pairingCode] + `PBKDF2WithHmacSHA256`.
     * Enforces [MIN_PBKDF2_ITERATIONS] (`>= 100,000`) and strict `5m` TTL bounds.
     */
    fun seal(
        payload: PairingVaultPayload,
        pairingCode: String,
        vaultId: String = UUID.randomUUID().toString().replace("-", "").take(16),
        nowMs: Long = payload.issuedAtMs,
        ttlMs: Long = VAULT_TTL_MS,
        iterations: Int = PairingVaultBlob.DEFAULT_PBKDF2_ITERATIONS,
    ): PairingVaultBlob {
        val cleanCode = normalizeCode(pairingCode)
        require(cleanCode.length in MIN_CODE_LENGTH..MAX_CODE_LENGTH) {
            "Pairing code must be $MIN_CODE_LENGTH..$MAX_CODE_LENGTH characters."
        }
        val safeIterations = iterations.coerceAtLeast(MIN_PBKDF2_ITERATIONS)
        val safeTtl = ttlMs.coerceIn(30_000L, VAULT_TTL_MS)
        val expiresAtMs = nowMs + safeTtl

        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val aad = buildAad(
            vaultId = vaultId,
            senderDeviceId = payload.senderDeviceId,
            createdAtMs = nowMs,
            expiresAtMs = expiresAtMs,
            kdfIterations = safeIterations,
            purpose = PairingVaultBlob.PURPOSE_GEMINI_AND_LAN_PAIRING,
        )

        val codeChars = cleanCode.toCharArray()
        var derivedBytes: ByteArray? = null
        val plaintextBytes = json.encodeToString(PairingVaultPayload.serializer(), payload)
            .toByteArray(StandardCharsets.UTF_8)
        return try {
            derivedBytes = deriveAesKeyBytes(codeChars, salt, safeIterations)
            val keySpec = SecretKeySpec(derivedBytes, "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            val ciphertext = cipher.doFinal(plaintextBytes)
            val enc = Base64.getEncoder().withoutPadding()
            PairingVaultBlob(
                vaultId = vaultId,
                senderDeviceId = payload.senderDeviceId,
                senderDeviceLabel = payload.senderDeviceLabel,
                createdAtMs = nowMs,
                expiresAtMs = expiresAtMs,
                kdfIterations = safeIterations,
                saltB64 = enc.encodeToString(salt),
                ivB64 = enc.encodeToString(iv),
                ciphertextB64 = enc.encodeToString(ciphertext),
            )
        } finally {
            codeChars.fill('\u0000')
            derivedBytes?.fill(0)
            plaintextBytes.fill(0)
        }
    }

    /**
     * Stateless decryption helper validating TTL, PBKDF2 work factor, IV/salt sizes, and GCM AAD tag.
     * Use [PairingVaultAttemptTracker] for stateful 5-attempt lockout tracking.
     */
    fun open(
        blob: PairingVaultBlob,
        pairingCode: String,
        nowMs: Long = System.currentTimeMillis(),
    ): PairingDecryptResult {
        if (blob.vaultId.isBlank() || blob.senderDeviceId.isBlank()) {
            return PairingDecryptResult.InvalidBlob("Vault metadata incomplete.")
        }
        if (blob.kdfIterations < MIN_PBKDF2_ITERATIONS) {
            return PairingDecryptResult.InvalidBlob("Rejected weak PBKDF2 iteration count.")
        }
        if (blob.isExpiredAt(nowMs)) {
            return PairingDecryptResult.Expired("Pairing code expired (5 minute limit).")
        }
        if (nowMs + MAX_BACKWARD_SKEW_MS < blob.createdAtMs) {
            return PairingDecryptResult.InvalidBlob("Vault timestamp lies ahead of local clock.")
        }
        val cleanCode = normalizeCode(pairingCode)
        if (cleanCode.length < MIN_CODE_LENGTH) {
            return PairingDecryptResult.InvalidCode(1, MAX_FAILED_ATTEMPTS, MAX_FAILED_ATTEMPTS - 1)
        }

        val salt = runCatching { Base64.getDecoder().decode(blob.saltB64) }.getOrNull()
        val iv = runCatching { Base64.getDecoder().decode(blob.ivB64) }.getOrNull()
        val ciphertext = runCatching { Base64.getDecoder().decode(blob.ciphertextB64) }.getOrNull()
        if (salt == null || iv == null || ciphertext == null || salt.size != SALT_BYTES || iv.size != IV_BYTES || ciphertext.size <= 16) {
            return PairingDecryptResult.InvalidBlob("Malformed vault salt, IV, or ciphertext.")
        }

        val aad = buildAad(
            vaultId = blob.vaultId,
            senderDeviceId = blob.senderDeviceId,
            createdAtMs = blob.createdAtMs,
            expiresAtMs = blob.expiresAtMs,
            kdfIterations = blob.kdfIterations,
            purpose = blob.purpose,
        )
        val codeChars = cleanCode.toCharArray()
        var derivedBytes: ByteArray? = null
        var decrypted: ByteArray? = null
        return try {
            derivedBytes = deriveAesKeyBytes(codeChars, salt, blob.kdfIterations)
            val keySpec = SecretKeySpec(derivedBytes, "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            decrypted = cipher.doFinal(ciphertext)
            val payload = json.decodeFromString(
                PairingVaultPayload.serializer(),
                String(decrypted, StandardCharsets.UTF_8),
            )
            if (payload.senderDeviceId != blob.senderDeviceId || payload.lanSharedKeyB64.isBlank()) {
                return PairingDecryptResult.InvalidBlob("Payload identity mismatch.")
            }
            PairingDecryptResult.Success(payload)
        } catch (_: Throwable) {
            PairingDecryptResult.InvalidCode(1, MAX_FAILED_ATTEMPTS, MAX_FAILED_ATTEMPTS - 1)
        } finally {
            codeChars.fill('\u0000')
            derivedBytes?.fill(0)
            decrypted?.fill(0)
        }
    }

    internal fun deriveAesKeyBytes(
        codeChars: CharArray,
        salt: ByteArray,
        iterations: Int,
    ): ByteArray {
        val spec = PBEKeySpec(codeChars, salt, iterations, AES_KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun buildAad(
        vaultId: String,
        senderDeviceId: String,
        createdAtMs: Long,
        expiresAtMs: Long,
        kdfIterations: Int,
        purpose: String,
    ): ByteArray =
        "$vaultId|$senderDeviceId|$createdAtMs|$expiresAtMs|$kdfIterations|$purpose"
            .toByteArray(StandardCharsets.UTF_8)

    private const val MAX_BACKWARD_SKEW_MS = 5 * 60_000L
}

/**
 * Stateful coordinator managing active pairing sessions, 5-minute expiration, and
 * strict **max 5 failed attempts** lockout with immediate session invalidation & code rotation.
 */
class PairingVaultSessionManager {

    private data class AttemptState(
        var failedCount: Int = 0,
        var invalidated: Boolean = false,
    )

    private val lock = Any()
    private val attemptStates = ConcurrentHashMap<String, AttemptState>()

    @Volatile
    private var activeSession: ActivePairingSession? = null

    /** Creates (or rotates to) a fresh one-time pairing session valid for 5 minutes. */
    fun createSession(
        senderDeviceId: String,
        senderDeviceLabel: String,
        geminiApiKey: String?,
        existingLanSharedKeyB64: String? = null,
        nowMs: Long = System.currentTimeMillis(),
        codeLength: Int = PairingKeyVault.DEFAULT_CODE_LENGTH,
    ): ActivePairingSession {
        val cleanKey = geminiApiKey?.trim().orEmpty()
        val lanKey = existingLanSharedKeyB64?.takeIf { it.isNotBlank() }
            ?: PairingKeyVault.generateLanSharedKeyB64()
        val code = PairingKeyVault.generatePairingCode(codeLength)
        val vaultId = UUID.randomUUID().toString().replace("-", "").take(16)
        val payload = PairingVaultPayload(
            geminiApiKey = cleanKey,
            lanSharedKeyB64 = lanKey,
            senderDeviceId = senderDeviceId,
            senderDeviceLabel = senderDeviceLabel,
            issuedAtMs = nowMs,
        )
        val blob = PairingKeyVault.seal(
            payload = payload,
            pairingCode = code,
            vaultId = vaultId,
            nowMs = nowMs,
        )
        val session = ActivePairingSession(
            vaultId = vaultId,
            pairingCode = code,
            blob = blob,
            lanSharedKeyB64 = lanKey,
            includesGeminiKey = cleanKey.isNotEmpty(),
            createdAtMs = blob.createdAtMs,
            expiresAtMs = blob.expiresAtMs,
        )
        synchronized(lock) {
            activeSession?.let { old -> attemptStates.remove(old.vaultId) }
            activeSession = session
            attemptStates[vaultId] = AttemptState()
        }
        return session
    }

    /** Returns the currently active unexpired session, or clears & returns `null` if expired/locked. */
    fun currentActiveSession(nowMs: Long = System.currentTimeMillis()): ActivePairingSession? {
        synchronized(lock) {
            val current = activeSession ?: return null
            val st = attemptStates[current.vaultId]
            if (current.blob.isExpiredAt(nowMs) || st?.invalidated == true) {
                activeSession = null
                return null
            }
            return current
        }
    }

    /** Invalidates the active session immediately (e.g., on manual cancel or remote pickup). */
    fun invalidateCurrentSession() {
        synchronized(lock) {
            activeSession?.let { attemptStates[it.vaultId]?.invalidated = true }
            activeSession = null
        }
    }

    /**
     * Attempts to decrypt [blob] with [enteredCode] while enforcing max 5 failed attempts.
     * On the 5th failed attempt, the vault is marked invalidated, [activeSession] is destroyed if matching,
     * and a fresh rotated code is returned inside [PairingDecryptResult.LockedOut].
     */
    fun attemptDecrypt(
        blob: PairingVaultBlob,
        enteredCode: String,
        nowMs: Long = System.currentTimeMillis(),
    ): PairingDecryptResult {
        synchronized(lock) {
            val st = attemptStates.getOrPut(blob.vaultId) { AttemptState() }
            if (st.invalidated || st.failedCount >= PairingKeyVault.MAX_FAILED_ATTEMPTS) {
                val rotated = PairingKeyVault.generatePairingCode()
                return PairingDecryptResult.LockedOut(
                    attemptsUsed = st.failedCount,
                    rotatedPairingCode = rotated,
                    reason = "Vault locked after ${PairingKeyVault.MAX_FAILED_ATTEMPTS} failed attempts. Generate a fresh code on the sender.",
                )
            }
            if (blob.isExpiredAt(nowMs)) {
                st.invalidated = true
                if (activeSession?.vaultId == blob.vaultId) activeSession = null
                return PairingDecryptResult.Expired("Pairing vault expired after 5 minutes.")
            }

            return when (val outcome = PairingKeyVault.open(blob, enteredCode, nowMs)) {
                is PairingDecryptResult.Success -> {
                    st.invalidated = true
                    if (activeSession?.vaultId == blob.vaultId) activeSession = null
                    outcome
                }
                is PairingDecryptResult.InvalidCode -> {
                    st.failedCount++
                    if (st.failedCount >= PairingKeyVault.MAX_FAILED_ATTEMPTS) {
                        st.invalidated = true
                        if (activeSession?.vaultId == blob.vaultId) activeSession = null
                        val rotated = PairingKeyVault.generatePairingCode()
                        PairingDecryptResult.LockedOut(
                            attemptsUsed = st.failedCount,
                            rotatedPairingCode = rotated,
                            reason = "Locked after ${PairingKeyVault.MAX_FAILED_ATTEMPTS} failed attempts; session invalidated and code rotated.",
                        )
                    } else {
                        PairingDecryptResult.InvalidCode(
                            attemptsUsed = st.failedCount,
                            maxAttempts = PairingKeyVault.MAX_FAILED_ATTEMPTS,
                            remainingAttempts = (PairingKeyVault.MAX_FAILED_ATTEMPTS - st.failedCount).coerceAtLeast(0),
                        )
                    }
                }
                is PairingDecryptResult.Expired -> {
                    st.invalidated = true
                    if (activeSession?.vaultId == blob.vaultId) activeSession = null
                    outcome
                }
                is PairingDecryptResult.LockedOut,
                is PairingDecryptResult.InvalidBlob -> outcome
            }
        }
    }
}

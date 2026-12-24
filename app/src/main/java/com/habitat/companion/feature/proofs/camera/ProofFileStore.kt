package com.habitat.companion.feature.proofs.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.habitat.companion.core.diag.HabitatDiag
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.security.DigestOutputStream
import java.security.MessageDigest

/**
 * Immutable metadata for a finalized, SHA-256-addressed proof JPEG persisted under `filesDir/proof_captures/`.
 *
 * @property sha256 Lowercase 64-char hex digest matching the canonical filename (`proof_<sha256>.jpg`).
 * @property byteSize Final file size in bytes after EXIF-upright JPEG recompression.
 * @property capturedAtMs Wall-clock capture epoch timestamp in milliseconds.
 */
data class StoredProofFile(
    val sha256: String,
    val filePath: String,
    val byteSize: Long,
    val capturedAtMs: Long,
    val width: Int = 0,
    val height: Int = 0,
    val rotationDegrees: Int = 0,
)

/**
 * Pure affine orientation descriptor derived from EXIF tags, covering rotations and
 * front-camera mirror flips so saved proofs and review bitmaps render upright.
 */
data class ExifTransform(
    val rotateDegrees: Float,
    val flipHorizontal: Boolean,
    val flipVertical: Boolean,
)

/** Outcome of atomic proof finalization; never silently substitutes corrupt or unreadable bytes. */
sealed interface ProofFinalizeResult {
    /** Finalized JPEG written atomically and hashed cleanly. */
    data class Success(val stored: StoredProofFile) : ProofFinalizeResult
    /** Finalization failed at [stage] with a user-facing [message] and diagnostic [detail]. */
    data class Failure(val stage: CameraErrorStage, val message: String, val detail: String = "") : ProofFinalizeResult
}

/**
 * Local-only atomic proof file store with:
 * - Temp captures isolated in `cacheDir/proof_tmp/` (reaping ONLY orphans older than 1 hour!)
 * - EXIF-upright 1600px JPEG q85 optimization (handling rotation AND front-camera flips)
 * - Single-pass streaming SHA-256 -> atomic rename to `filesDir/proof_captures/proof_<sha256>.jpg`
 * - Strict error reporting (never silently substitutes corrupt or unreadable bytes)
 * - Fast downsampled `Bitmap` loader (`<= 1280px`) for guaranteed upright Review rendering
 */
object ProofFileStore {
    const val PROOF_DIR_NAME = "proof_captures"
    const val TEMP_DIR_NAME = "proof_tmp"
    const val STALE_TEMP_MAX_AGE_MS = 60L * 60L * 1000L // 1 hour
    private const val MAX_PROOF_LONG_EDGE = 1600
    private const val MAX_REVIEW_LONG_EDGE = 1280
    private const val PROOF_JPEG_QUALITY = 85
    private const val IO_BUFFER_BYTES = 32 * 1024
    private val HEX_CHARS = "0123456789abcdef".toCharArray()
    private val HASHED_NAME_REGEX = Regex("^proof_[0-9a-f]{64}\\.jpg$")
    private val LEGACY_NAME_REGEX = Regex("^proof_\\d+\\.jpg$")

    /** Pure-JVM EXIF orientation mapping covering rotations and front-camera horizontal/vertical mirrors. */
    fun computeExifTransform(orientation: Int): ExifTransform = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> ExifTransform(90f, false, false)
        ExifInterface.ORIENTATION_ROTATE_180 -> ExifTransform(180f, false, false)
        ExifInterface.ORIENTATION_ROTATE_270 -> ExifTransform(270f, false, false)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> ExifTransform(0f, true, false)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> ExifTransform(0f, false, true)
        ExifInterface.ORIENTATION_TRANSPOSE -> ExifTransform(90f, true, false)
        ExifInterface.ORIENTATION_TRANSVERSE -> ExifTransform(270f, true, false)
        else -> ExifTransform(0f, false, false)
    }

    /** Pure-JVM stale orphan reaper that NEVER deletes active/recent temp capture files. */
    fun reapStaleTempFiles(dir: File, nowMs: Long = System.currentTimeMillis(), maxAgeMs: Long = STALE_TEMP_MAX_AGE_MS): Int {
        if (!dir.exists() || !dir.isDirectory) return 0
        var removed = 0
        val cutoff = nowMs - maxAgeMs
        dir.listFiles { f ->
            f.isFile && (f.name.endsWith(".tmp") || f.name.startsWith("capture_pending_") || f.name.startsWith("stage_"))
        }?.forEach { candidate ->
            if (candidate.lastModified() in 1L..cutoff && candidate.delete()) {
                removed++
            }
        }
        return removed
    }

    fun proofDirectory(context: Context): File {
        val dir = File(context.filesDir, PROOF_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        } else {
            reapStaleTempFiles(dir)
        }
        return dir
    }

    fun tempCaptureDirectory(context: Context): File {
        val dir = File(context.cacheDir, TEMP_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        } else {
            reapStaleTempFiles(dir)
        }
        return dir
    }

    fun createTempCaptureFile(context: Context): File? = try {
        val dir = tempCaptureDirectory(context)
        File(dir, "capture_pending_${System.nanoTime()}.jpg")
    } catch (e: Exception) {
        HabitatDiag.log("PROOF", "createTempCaptureFile failed: ${e.javaClass.simpleName}: ${e.message}")
        null
    }

    /** Backwards-compatible wrapper returning null on failure. */
    suspend fun finalizeAtomically(
        context: Context,
        tempFile: File,
    ): StoredProofFile? = when (val res = finalizeAtomicallyStrict(context, tempFile)) {
        is ProofFinalizeResult.Success -> res.stored
        is ProofFinalizeResult.Failure -> null
    }

    /**
     * Strict finalization reporting exact stage (`CAPTURE`, `DECODE`, `STORAGE`) instead of
     * silently copying corrupt bytes or returning null.
     */
    suspend fun finalizeAtomicallyStrict(
        context: Context,
        tempFile: File,
    ): ProofFinalizeResult = withContext(Dispatchers.IO) {
        try {
            if (!tempFile.exists() || tempFile.length() <= 0L) {
                return@withContext ProofFinalizeResult.Failure(
                    stage = CameraErrorStage.CAPTURE,
                    message = "Captured photo file is missing or empty.",
                    detail = "path=${tempFile.absolutePath} exists=${tempFile.exists()} len=${tempFile.length()}",
                )
            }
            val dir = proofDirectory(context)
            val stagedOut = File(dir, "stage_${System.nanoTime()}.tmp")
            val opt = optimizeToStagedFile(tempFile, stagedOut)
            if (opt == null) {
                stagedOut.delete()
                return@withContext ProofFinalizeResult.Failure(
                    stage = CameraErrorStage.DECODE,
                    message = "Could not decode captured photo. Please retake.",
                    detail = "source=${tempFile.name} bytes=${tempFile.length()}",
                )
            }
            val finalFile = buildHashedProofFile(dir, opt.sha256)
            val target = atomicMove(stagedOut, finalFile)
            if (!target.exists() || target.length() <= 0L) {
                return@withContext ProofFinalizeResult.Failure(
                    stage = CameraErrorStage.STORAGE,
                    message = "Failed to save proof photo to internal storage.",
                    detail = "target=${target.absolutePath}",
                )
            }
            if (tempFile.exists() && tempFile.canonicalFile != target.canonicalFile) {
                tempFile.delete()
            }
            ProofFinalizeResult.Success(
                StoredProofFile(
                    sha256 = opt.sha256,
                    filePath = target.absolutePath,
                    byteSize = target.length(),
                    capturedAtMs = System.currentTimeMillis(),
                    width = opt.width,
                    height = opt.height,
                    rotationDegrees = opt.rotationDegrees,
                ),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            HabitatDiag.log("PROOF", "finalizeAtomicallyStrict failed: ${t.javaClass.simpleName}: ${t.message}")
            ProofFinalizeResult.Failure(
                stage = CameraErrorStage.STORAGE,
                message = "Failed to process captured photo.",
                detail = "${t.javaClass.simpleName}: ${t.message}",
            )
        }
    }

    /** Fast downsampled bitmap decode (`<= 1280px`) from a finalized upright canonical proof JPEG. */
    suspend fun decodeReviewBitmap(filePath: String, maxEdge: Int = MAX_REVIEW_LONG_EDGE): Bitmap? =
        withContext(Dispatchers.IO) {
            if (filePath.isBlank()) return@withContext null
            val file = File(filePath)
            if (!file.exists() || !file.isFile || file.length() <= 0L) return@withContext null
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                val rawMax = maxOf(bounds.outWidth, bounds.outHeight)
                if (rawMax <= 0) return@withContext null
                var sample = 1
                while (rawMax / sample > maxEdge * 2) {
                    sample *= 2
                }
                BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    },
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                HabitatDiag.log("PROOF", "decodeReviewBitmap failed: ${t.javaClass.simpleName}: ${t.message}")
                null
            }
        }

    /** Resolves both content-addressed `proof_<sha256>.jpg` and legacy `proof_<timestamp>.jpg` paths safely. */
    fun isManagedProofFileName(fileName: String): Boolean =
        HASHED_NAME_REGEX.matches(fileName) || LEGACY_NAME_REGEX.matches(fileName)

    fun buildHashedProofFile(dir: File, sha256Hex: String): File {
        val clean = sha256Hex.lowercase().filter { it in '0'..'9' || it in 'a'..'f' }
        require(clean.length == 64) { "Invalid SHA-256 hex digest length: ${clean.length}" }
        return File(dir, "proof_$clean.jpg")
    }

    suspend fun deleteManagedFile(context: Context, filePath: String) = withContext(Dispatchers.IO) {
        if (filePath.isBlank()) return@withContext
        try {
            val file = File(filePath)
            val proofDir = File(context.filesDir, PROOF_DIR_NAME).canonicalFile
            val tmpDir = File(context.cacheDir, TEMP_DIR_NAME).canonicalFile
            val parent = file.canonicalFile.parentFile
            if ((parent == proofDir || parent == tmpDir) && file.exists()) {
                file.delete()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            HabitatDiag.log("PROOF", "deleteManagedFile failed: ${t.javaClass.simpleName}: ${t.message}")
        }
        Unit
    }

    fun bytesToHex(bytes: ByteArray): String {
        val chars = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            chars[i * 2] = HEX_CHARS[v ushr 4]
            chars[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(chars)
    }

    fun sha256FileHex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(IO_BUFFER_BYTES)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return bytesToHex(digest.digest())
    }

    private data class OptimizedOutput(
        val sha256: String,
        val width: Int,
        val height: Int,
        val rotationDegrees: Int,
    )

    private fun optimizeToStagedFile(source: File, stagedOut: File): OptimizedOutput? {
        val orientation = try {
            ExifInterface(source.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        } catch (e: Exception) {
            HabitatDiag.log("PROOF", "EXIF read fallback: ${e.message}")
            ExifInterface.ORIENTATION_NORMAL
        }
        val exifTransform = computeExifTransform(orientation)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        val longEdge = maxOf(rawW, rawH)
        var sampleSize = 1
        while (longEdge / sampleSize > MAX_PROOF_LONG_EDGE * 2) {
            sampleSize *= 2
        }

        val decoded = BitmapFactory.decodeFile(
            source.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: return null

        var transformed: Bitmap? = null
        try {
            val matrix = Matrix()
            val maxDecoded = maxOf(decoded.width, decoded.height)
            if (maxDecoded > MAX_PROOF_LONG_EDGE) {
                val scale = MAX_PROOF_LONG_EDGE.toFloat() / maxDecoded.toFloat()
                matrix.postScale(scale, scale)
            }
            if (exifTransform.rotateDegrees != 0f) {
                matrix.postRotate(exifTransform.rotateDegrees)
            }
            if (exifTransform.flipHorizontal || exifTransform.flipVertical) {
                matrix.postScale(
                    if (exifTransform.flipHorizontal) -1f else 1f,
                    if (exifTransform.flipVertical) -1f else 1f,
                )
            }
            val finalBmp = if (!matrix.isIdentity) {
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            } else {
                decoded
            }
            transformed = finalBmp
            val outW = finalBmp.width
            val outH = finalBmp.height

            val digest = MessageDigest.getInstance("SHA-256")
            DigestOutputStream(BufferedOutputStream(stagedOut.outputStream(), IO_BUFFER_BYTES), digest).use { out ->
                finalBmp.compress(Bitmap.CompressFormat.JPEG, PROOF_JPEG_QUALITY, out)
                out.flush()
            }
            return if (stagedOut.exists() && stagedOut.length() > 0L) {
                OptimizedOutput(
                    sha256 = bytesToHex(digest.digest()),
                    width = outW,
                    height = outH,
                    rotationDegrees = exifTransform.rotateDegrees.toInt(),
                )
            } else {
                stagedOut.delete()
                null
            }
        } finally {
            val t = transformed
            if (t != null && t !== decoded && !t.isRecycled) {
                t.recycle()
            }
            if (!decoded.isRecycled) {
                decoded.recycle()
            }
        }
    }

    private fun atomicMove(source: File, destination: File): File {
        if (destination.exists() && destination.length() > 0L) {
            source.delete()
            return destination
        }
        if (source.renameTo(destination)) {
            return destination
        }
        source.copyTo(destination, overwrite = true)
        source.delete()
        return destination
    }
}

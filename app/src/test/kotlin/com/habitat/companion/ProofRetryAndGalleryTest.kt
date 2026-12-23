package com.habitat.companion

import com.habitat.companion.data.GeminiProofVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ProofRetryAndGalleryTest {

    private fun readProjectFile(relPath: String): String {
        val candidates = listOf(File(relPath), File("../$relPath"))
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relPath from cwd=${File(".").absolutePath}")
    }

    @Test
    fun retryableErrorPreservesHttpStatusCode() {
        val err = GeminiProofVerifier.Verdict.RetryableError("Rate limited", httpStatus = 429)
        assertEquals(429, err.httpStatus)
        val defaultErr = GeminiProofVerifier.Verdict.RetryableError("Offline")
        assertEquals(0, defaultErr.httpStatus)
    }

    @Test
    fun retryAllPendingAiProofsUsesMutexPacingAndEarlyAuthQuotaStop() {
        val src = readProjectFile("app/src/main/java/com/habitat/companion/ui/state/HabitatViewModel.kt")
        assertTrue("Expected retryAllMutex", src.contains("private val retryAllMutex = Mutex()"))
        assertTrue("Expected tryLock guard", src.contains("if (!retryAllMutex.tryLock())"))
        assertTrue("Expected finally unlock", src.contains("retryAllMutex.unlock()"))
        assertTrue("Expected 450L pacing delay", src.contains("delay(450L)"))
        assertTrue("Expected HTTP 401/403/429 halt", src.contains("verdict.httpStatus == 401 || verdict.httpStatus == 403 || verdict.httpStatus == 429"))
    }

    @Test
    fun proofGalleryUsesLruCacheAndLegacyPathFallback() {
        val src = readProjectFile("app/src/main/java/com/habitat/companion/ui/sheets/ProofGallerySheet.kt")
        assertTrue("Expected ProofThumbnailCache", src.contains("ProofThumbnailCache"))
        assertTrue("Expected LruCache usage", src.contains("LruCache<String, ImageBitmap>"))
        assertTrue("Expected resolveReadableProofPath", src.contains("fun resolveReadableProofPath("))
    }
}

package com.habitat.companion

import com.habitat.companion.core.camera.ProofFileStore
import com.habitat.companion.data.GeminiProofVerifier
import com.habitat.companion.plugins.ProofPluginResult
import com.habitat.companion.plugins.mapGeminiVerdictToPluginResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CameraPluginAndStoreTest {

    @Test
    fun proofPlugin_failsClosedWithoutKeyForCurboxUnlock() {
        val noKey = GeminiProofVerifier.Verdict.RetryableError(
            message = "Missing Gemini API key",
            needsApiKey = true,
            httpStatus = 0,
        )

        val unlockResult = mapGeminiVerdictToPluginResult(noKey, failClosedWithoutKey = true)
        assertTrue(unlockResult is ProofPluginResult.Rejected)
        assertEquals("unconfigured", (unlockResult as ProofPluginResult.Rejected).modelId)

        val taskResult = mapGeminiVerdictToPluginResult(noKey, failClosedWithoutKey = false)
        assertTrue(taskResult is ProofPluginResult.PendingOrError)
        assertTrue((taskResult as ProofPluginResult.PendingOrError).needsApiKey)
    }

    @Test
    fun proofPlugin_mapsVerifiedRejectedAndTransientErrors() {
        val verified = mapGeminiVerdictToPluginResult(
            GeminiProofVerifier.Verdict.Verified(
                modelId = "gemini-2.5-flash",
                confidence = 0.94f,
                challengeMatched = true,
                taskMatched = true,
                reason = "Clear proof",
                rawJson = "{}",
            ),
            failClosedWithoutKey = true,
        )
        assertTrue(verified is ProofPluginResult.Verified)
        assertEquals(0.94f, (verified as ProofPluginResult.Verified).confidence, 0.0001f)

        val rejected = mapGeminiVerdictToPluginResult(
            GeminiProofVerifier.Verdict.Rejected(
                modelId = "gemini-2.5-flash",
                confidence = 0.2f,
                challengeMatched = false,
                taskMatched = false,
                reason = "Blurry",
                rawJson = "{}",
                retryTip = "Hold steady",
            ),
            failClosedWithoutKey = true,
        )
        assertTrue(rejected is ProofPluginResult.Rejected)
        assertEquals("Hold steady", (rejected as ProofPluginResult.Rejected).retryTip)

        val transient = mapGeminiVerdictToPluginResult(
            GeminiProofVerifier.Verdict.RetryableError("HTTP 503", needsApiKey = false, httpStatus = 503),
            failClosedWithoutKey = true,
        )
        assertTrue(transient is ProofPluginResult.PendingOrError)
        assertEquals(503, (transient as ProofPluginResult.PendingOrError).httpStatus)
    }

    @Test
    fun proofFileStore_validatesHashedAndLegacyNamesAndRejectsTraversal() {
        val validHash = "a1b2c3d4".repeat(8)
        assertTrue(ProofFileStore.isManagedProofFileName("proof_$validHash.jpg"))
        assertTrue(ProofFileStore.isManagedProofFileName("proof_1730000000000.jpg"))

        assertFalse(ProofFileStore.isManagedProofFileName("../proof_$validHash.jpg"))
        assertFalse(ProofFileStore.isManagedProofFileName("proof_short.jpg"))
        assertFalse(ProofFileStore.isManagedProofFileName("proof_${validHash.uppercase()}.jpg"))
        assertFalse(ProofFileStore.isManagedProofFileName("proof_1234.png"))
        assertFalse(ProofFileStore.isManagedProofFileName("capture_pending_123.tmp"))
    }

    @Test
    fun proofFileStore_buildsHashedFileAndFormatsHex() {
        val dir = File("/tmp/habitat_proofs")
        val upperHex = "0123456789ABCDEF".repeat(4)
        val built = ProofFileStore.buildHashedProofFile(dir, upperHex)
        assertEquals("proof_${upperHex.lowercase()}.jpg", built.name)
        assertEquals("000fff10", ProofFileStore.bytesToHex(byteArrayOf(0x00, 0x0f, 0xff.toByte(), 0x10)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun proofFileStore_rejectsInvalidHashLength() {
        ProofFileStore.buildHashedProofFile(File("/tmp/habitat_proofs"), "deadbeef")
    }
}

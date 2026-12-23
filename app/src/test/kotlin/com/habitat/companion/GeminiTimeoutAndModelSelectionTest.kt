package com.habitat.companion

import com.habitat.companion.data.GeminiProofVerifier
import com.habitat.companion.data.GeminiProofVerifier.GeminiModelOption
import com.habitat.companion.plugins.ProofPluginResult
import com.habitat.companion.plugins.mapGeminiVerdictToPluginResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InterruptedIOException
import java.net.SocketTimeoutException

class GeminiTimeoutAndModelSelectionTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun timeouts_areGenerousEnoughToAvoidPrematureSocketTimeout() {
        assertTrue(GeminiProofVerifier.CONNECT_TIMEOUT_MS >= 15_000)
        assertTrue(GeminiProofVerifier.VERIFY_READ_TIMEOUT_MS >= 60_000)
        assertTrue(GeminiProofVerifier.LIST_MODELS_TIMEOUT_MS >= 15_000)
    }

    @Test
    fun buildThinkingConfigJson_gatesByModelFamily() {
        val flash25 = GeminiProofVerifier.buildThinkingConfigJson("gemini-2.5-flash")
        assertNotNull(flash25)
        assertEquals(0, flash25?.get("thinkingBudget")?.jsonPrimitive?.int)

        val flashLite25 = GeminiProofVerifier.buildThinkingConfigJson("gemini-2.5-flash-lite")
        assertNotNull(flashLite25)
        assertEquals(0, flashLite25?.get("thinkingBudget")?.jsonPrimitive?.int)

        val gemini3 = GeminiProofVerifier.buildThinkingConfigJson("gemini-3-flash-preview")
        assertNotNull(gemini3)
        assertEquals("MINIMAL", gemini3?.get("thinkingLevel")?.jsonPrimitive?.content)

        // Pro / older / unknown models omit thinkingConfig to avoid HTTP 400
        assertNull(GeminiProofVerifier.buildThinkingConfigJson("gemini-2.5-pro"))
        assertNull(GeminiProofVerifier.buildThinkingConfigJson("gemini-1.5-flash"))
        assertNull(GeminiProofVerifier.buildThinkingConfigJson("gemini-unknown-x"))
    }

    @Test
    fun buildMediaResolution_usesHighForFingersAndMediumOtherwise() {
        assertEquals(
            "MEDIA_RESOLUTION_HIGH",
            GeminiProofVerifier.buildMediaResolution("gemini-2.5-flash", expectedFingerCount = 3),
        )
        assertEquals(
            "MEDIA_RESOLUTION_MEDIUM",
            GeminiProofVerifier.buildMediaResolution("gemini-2.5-flash", expectedFingerCount = null),
        )
        assertEquals(
            "MEDIA_RESOLUTION_HIGH",
            GeminiProofVerifier.buildMediaResolution("gemini-3-flash", expectedFingerCount = 2),
        )
        assertNull(GeminiProofVerifier.buildMediaResolution("gemini-1.5-pro", expectedFingerCount = 2))
    }

    @Test
    fun buildGenerateContentRequestJson_includesThinkingAndMediaResolutionFor25Flash() {
        val body = GeminiProofVerifier.buildGenerateContentRequestJson(
            taskTitle = "Read Physiology Ch 3",
            challengePrompt = "Hold up 2 fingers next to your notes",
            base64Jpeg = "AAAA",
            modelId = "gemini-2.5-flash",
        )
        val genCfg = json.parseToJsonElement(body).jsonObject["generationConfig"]?.jsonObject
        assertNotNull(genCfg)
        assertEquals(0, genCfg?.get("thinkingConfig")?.jsonObject?.get("thinkingBudget")?.jsonPrimitive?.int)
        assertEquals("MEDIA_RESOLUTION_HIGH", genCfg?.get("mediaResolution")?.jsonPrimitive?.content)
    }

    @Test
    fun pickFastestFlashModel_prefersFlashLiteAndExcludesFailedModel() {
        val models = listOf(
            GeminiModelOption("gemini-2.5-pro", "Pro"),
            GeminiModelOption("gemini-2.5-flash", "Flash"),
            GeminiModelOption("gemini-2.5-flash-lite", "Flash Lite"),
            GeminiModelOption("gemini-2.0-flash", "2.0 Flash"),
        )
        assertEquals("gemini-2.5-flash-lite", GeminiProofVerifier.pickFastestFlashModel(models))
        assertEquals(
            "gemini-2.5-flash",
            GeminiProofVerifier.pickFastestFlashModel(models, excludeModelId = "gemini-2.5-flash-lite"),
        )
        assertEquals(
            "gemini-2.5-flash-lite",
            GeminiProofVerifier.pickFastestFlashModel(models, excludeModelId = "gemini-2.5-flash"),
        )
        assertNull(
            GeminiProofVerifier.pickFastestFlashModel(listOf(GeminiModelOption("gemini-2.5-pro", "Pro"))),
        )
    }

    @Test
    fun isTimeoutThrowable_andPluginMapping_preserveTimeoutMetadata() {
        assertTrue(GeminiProofVerifier.isTimeoutThrowable(SocketTimeoutException("timeout")))
        assertTrue(GeminiProofVerifier.isTimeoutThrowable(InterruptedIOException("Read timeout")))
        assertFalse(GeminiProofVerifier.isTimeoutThrowable(IllegalStateException("bad json")))

        val verdict = GeminiProofVerifier.Verdict.RetryableError(
            message = "Verification timed out",
            isTimeout = true,
            modelId = "gemini-2.5-flash",
            errorKind = "SocketTimeoutException",
        )
        val mapped = mapGeminiVerdictToPluginResult(verdict, failClosedWithoutKey = false)
        assertTrue(mapped is ProofPluginResult.PendingOrError)
        val err = mapped as ProofPluginResult.PendingOrError
        assertTrue(err.isTimeout)
        assertEquals("gemini-2.5-flash", err.modelId)
        assertEquals("SocketTimeoutException", err.errorKind)
    }
}

package com.habitat.companion.plugins

import com.habitat.companion.data.GeminiProofVerifier
import java.io.File

/**
 * Pluggable proof verification contract shared by Habitat tasks and the Curbox Unlock Requirement plugin.
 */
data class ProofPluginRequest(
    val targetId: String,
    val targetTitle: String,
    val challengePrompt: String,
    val imageFile: File,
    val sha256: String,
)

sealed interface ProofPluginResult {
    data class Verified(
        val modelId: String,
        val confidence: Float,
        val reason: String,
        val rawJson: String,
    ) : ProofPluginResult

    data class Rejected(
        val modelId: String,
        val confidence: Float,
        val reason: String,
        val retryTip: String,
        val rawJson: String,
    ) : ProofPluginResult

    data class PendingOrError(
        val message: String,
        val needsApiKey: Boolean = false,
        val httpStatus: Int = 0,
        val isTimeout: Boolean = false,
        val modelId: String = "",
        val errorKind: String = "",
    ) : ProofPluginResult
}

interface ProofPlugin {
    val pluginId: String
    suspend fun verify(request: ProofPluginRequest): ProofPluginResult
}

/**
 * Adapter mapping a [GeminiProofVerifier.Verdict] cleanly to a [ProofPluginResult].
 * Pure helper so plugin policy is unit-testable without network calls.
 */
fun mapGeminiVerdictToPluginResult(
    verdict: GeminiProofVerifier.Verdict,
    failClosedWithoutKey: Boolean,
): ProofPluginResult = when (verdict) {
    is GeminiProofVerifier.Verdict.Verified -> ProofPluginResult.Verified(
        modelId = verdict.modelId,
        confidence = verdict.confidence,
        reason = verdict.reason,
        rawJson = verdict.rawJson,
    )
    is GeminiProofVerifier.Verdict.Rejected -> ProofPluginResult.Rejected(
        modelId = verdict.modelId,
        confidence = verdict.confidence,
        reason = verdict.reason,
        retryTip = verdict.retryTip,
        rawJson = verdict.rawJson,
    )
    is GeminiProofVerifier.Verdict.RetryableError -> {
        if (failClosedWithoutKey && verdict.needsApiKey) {
            ProofPluginResult.Rejected(
                modelId = "unconfigured",
                confidence = 0f,
                reason = "Gemini API key required for Curbox unlock verification (fail-closed).",
                retryTip = "Open Habitat Companion Settings to add your Gemini API key.",
                rawJson = "",
            )
        } else {
            ProofPluginResult.PendingOrError(
                message = verdict.message,
                needsApiKey = verdict.needsApiKey,
                httpStatus = verdict.httpStatus,
                isTimeout = verdict.isTimeout,
                modelId = verdict.modelId,
                errorKind = verdict.errorKind,
            )
        }
    }
}

/** Proof plugin used inside Habitat's task/quest camera proof sheet. */
class HabitatTaskProofPlugin(
    private val verifier: GeminiProofVerifier,
) : ProofPlugin {
    override val pluginId: String = "habitat_task_proof"

    override suspend fun verify(request: ProofPluginRequest): ProofPluginResult {
        val verdict = verifier.verifyProofImage(
            imageFile = request.imageFile,
            taskTitle = request.targetTitle,
            challengePrompt = request.challengePrompt,
        )
        return mapGeminiVerdictToPluginResult(verdict, failClosedWithoutKey = false)
    }
}

/**
 * Fail-closed proof plugin used when Curbox invokes `CHECK_UNLOCK_CONDITION`.
 * Never returns `Verified` without a passing real Gemini verdict.
 */
class CurboxUnlockProofPlugin(
    private val verifier: GeminiProofVerifier,
) : ProofPlugin {
    override val pluginId: String = "curbox_unlock_proof"

    override suspend fun verify(request: ProofPluginRequest): ProofPluginResult {
        if (!verifier.hasApiKey()) {
            return ProofPluginResult.Rejected(
                modelId = "unconfigured",
                confidence = 0f,
                reason = "Gemini API key is not configured — unlock check fails closed.",
                retryTip = "Add a Gemini API key in Habitat Companion Settings first.",
                rawJson = "",
            )
        }
        val verdict = verifier.verifyProofImage(
            imageFile = request.imageFile,
            taskTitle = request.targetTitle,
            challengePrompt = request.challengePrompt,
        )
        return mapGeminiVerdictToPluginResult(verdict, failClosedWithoutKey = true)
    }
}

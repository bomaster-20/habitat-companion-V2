package com.habitat.companion.feature.proofs

import com.habitat.companion.core.diag.HabitatDiag
import com.habitat.companion.core.database.HabitatTasksDatabase
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.NoOpProofCaptureRepository
import com.habitat.companion.ui.state.ProofCaptureOutcome
import com.habitat.companion.ui.state.ProofCaptureRepository
import com.habitat.companion.feature.tasks.ProofTargetOption
import com.habitat.companion.feature.tasks.ProofVerificationState
import com.habitat.companion.feature.tasks.UnifiedTaskStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Focused controller owning CameraX proof file lifecycle, ProofChallengeGenerator sessions,
 * Gemini key/model configuration, strict AI verification calls, and idempotent DB persistence.
 */
class ProofVerificationController(
    private val proofCaptureRepository: ProofCaptureRepository = NoOpProofCaptureRepository,
    private val tasksDatabase: HabitatTasksDatabase? = null,
    private val geminiProofVerifier: GeminiProofVerifier? = null,
    private val challengeGenerator: ProofChallengeGenerator = ProofChallengeGenerator(),
) {
    val isCameraHardwareAvailable: Boolean
        get() = proofCaptureRepository.isAvailable

    val hasCameraPermission: Boolean
        get() = proofCaptureRepository.hasCameraPermission()

    fun createProofOutputFile(): File? = proofCaptureRepository.createProofOutputFile()

    suspend fun finalizeCapturedProofFile(file: File): ProofCaptureOutcome =
        proofCaptureRepository.hashProofFile(file)

    suspend fun finalizeCapturedPhotoStrict(file: File): com.habitat.companion.feature.proofs.camera.ProofFinalizeResult =
        proofCaptureRepository.finalizeStrict(file)

    suspend fun deleteProofFile(filePath: String) {
        withContext(Dispatchers.IO) {
            proofCaptureRepository.deleteProofFile(filePath)
        }
    }

    fun startChallenge(excludePrompt: String? = null): ProofChallengeGenerator.ChallengeState =
        challengeGenerator.startChallenge(excludePrompt)

    fun rerollChallenge(current: ProofChallengeGenerator.ChallengeState): ProofChallengeGenerator.ChallengeState =
        challengeGenerator.reroll(current)

    fun hasApiKey(): Boolean = geminiProofVerifier?.hasApiKey() == true

    fun maskedApiKey(): String = geminiProofVerifier?.maskedApiKey() ?: "Not set"

    fun selectedModelId(): String =
        geminiProofVerifier?.getSelectedModelId() ?: GeminiProofVerifier.DEFAULT_MODEL_ID

    fun saveApiKey(rawKey: String): Boolean = geminiProofVerifier?.saveApiKey(rawKey) == true

    fun clearApiKey() {
        geminiProofVerifier?.clearApiKey()
    }

    fun saveSelectedModelId(modelId: String) {
        geminiProofVerifier?.saveSelectedModelId(modelId)
    }

    fun isAiVerificationRequired(): Boolean =
        geminiProofVerifier?.isAiVerificationRequired() ?: false

    fun setAiVerificationRequired(required: Boolean) {
        geminiProofVerifier?.setAiVerificationRequired(required)
    }

    suspend fun fetchModels(apiKeyOverride: String? = null): GeminiProofVerifier.ModelsResult {
        val verifier = geminiProofVerifier
            ?: return GeminiProofVerifier.ModelsResult.Error("Gemini verifier unavailable.")
        return verifier.fetchModels(apiKeyOverride)
    }

    suspend fun testKey(apiKeyOverride: String? = null): GeminiProofVerifier.TestKeyResult {
        val verifier = geminiProofVerifier
            ?: return GeminiProofVerifier.TestKeyResult.Error(0, 0L, "Gemini verifier unavailable.")
        return verifier.testKey(apiKeyOverride)
    }

    suspend fun verifyProofImage(
        imageFile: File,
        taskTitle: String,
        challengePrompt: String,
        modelIdOverride: String? = null,
        requireChallengePose: Boolean = true,
    ): GeminiProofVerifier.Verdict {
        val verifier = geminiProofVerifier
            ?: return GeminiProofVerifier.Verdict.RetryableError(
                message = "Gemini verifier unavailable. Save as Pending to verify later.",
                needsApiKey = true,
            )
        return verifier.verifyProofImage(
            imageFile = imageFile,
            taskTitle = taskTitle,
            challengePrompt = challengePrompt,
            modelIdOverride = modelIdOverride,
            requireChallengePose = requireChallengePose,
        )
    }

    suspend fun recordOutcome(
        targetId: String,
        targetKind: String,
        targetTitle: String,
        filePath: String,
        sha256: String,
        byteSize: Long,
        verificationState: ProofVerificationState,
        challengePrompt: String,
        aiReason: String,
        aiConfidence: Float,
        claimReward: Boolean,
        proofVerdictJson: String = "",
    ): Boolean = withContext(Dispatchers.IO) {
        val db = tasksDatabase ?: return@withContext claimReward
        try {
            db.recordProofOutcome(
                targetId = targetId,
                targetKind = targetKind,
                targetTitle = targetTitle,
                filePath = filePath,
                sha256 = sha256,
                byteSize = byteSize,
                verificationState = verificationState,
                challengePrompt = challengePrompt,
                aiReason = aiReason,
                aiConfidence = aiConfidence,
                claimReward = claimReward,
                proofVerdictJson = proofVerdictJson,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            HabitatDiag.log("PROOF", "DB recordProofOutcome failed: ${t.javaClass.simpleName}: ${t.message}")
            false
        }
    }

    suspend fun loadProofGalleryItems(
        currentTasks: List<com.habitat.companion.feature.tasks.UnifiedTaskItem>,
    ): List<com.habitat.companion.feature.proofs.ProofGalleryItem> = withContext(Dispatchers.IO) {
        val db = tasksDatabase ?: return@withContext emptyList()
        try {
            val records = db.getAllProofRecords()
            val byId = currentTasks.associateBy { it.id }
            com.habitat.companion.feature.proofs.ProofGalleryHelpers.buildGalleryItems(records.values, byId)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            HabitatDiag.log("PROOF", "DB getAllProofRecords failed: ${t.javaClass.simpleName}: ${t.message}")
            emptyList()
        }
    }

    fun buildProofTargetOptions(
        state: HabitatUiState,
        currencyUnit: String,
    ): List<ProofTargetOption> {
        val verifiedIds = state.verifiedProofTargetIds
        val list = mutableListOf<ProofTargetOption>()
        val frogTitle = state.frog.title
        if (!frogTitle.isNullOrBlank()) {
            val frogId = "frog_daily"
            list.add(
                ProofTargetOption(
                    id = frogId,
                    kind = "FROG",
                    title = frogTitle,
                    subtitle = if (state.frog.completedToday) "Daily Frog · Done" else "Daily Frog quest",
                    rewardGold = 30 + if (state.frog.isBoss) 15 else 0,
                    rewardXp = if (state.frog.isBoss) 90 else 60,
                    alreadyVerified = frogId in verifiedIds,
                ),
            )
        }
        state.bounties.filter { !it.claimed }.forEach { b ->
            val id = "bounty_${b.id}"
            list.add(
                ProofTargetOption(
                    id = id,
                    kind = "BOUNTY",
                    title = b.title,
                    subtitle = "Bounty · +${b.rewardGold}$currencyUnit",
                    rewardGold = b.rewardGold,
                    rewardXp = b.rewardXp,
                    alreadyVerified = id in verifiedIds,
                ),
            )
        }
        state.unifiedTasksSnapshot.items
            .filter { it.includedInHabitat && it.status != UnifiedTaskStatus.SKIPPED }
            .take(25)
            .forEach { task ->
                list.add(
                    ProofTargetOption(
                        id = task.id,
                        kind = task.source.name,
                        title = task.title,
                        subtitle = "${task.source.label} · ${task.durationMinutes}m" +
                            if (task.proofRequired) " · AI Proof Req" else "",
                        rewardGold = 15,
                        rewardXp = 30,
                        alreadyVerified = task.isVerified || task.id in verifiedIds,
                        proofSha256 = task.proofSha256,
                        proofRequired = task.proofRequired,
                        verificationState = task.proofVerificationState,
                    ),
                )
            }
        return list
    }
}

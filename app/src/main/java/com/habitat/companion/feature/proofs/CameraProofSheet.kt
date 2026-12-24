package com.habitat.companion.feature.proofs

import android.Manifest
import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.habitat.companion.feature.proofs.camera.CameraErrorStage
import com.habitat.companion.feature.proofs.camera.CameraLensFacing
import com.habitat.companion.feature.proofs.camera.CapturedProofPhoto
import com.habitat.companion.feature.proofs.camera.ProofFinalizeResult
import com.habitat.companion.feature.proofs.camera.CameraGeminiConfig
import com.habitat.companion.feature.proofs.camera.CameraProofFullScreenOverlay
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.ProofCaptureResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

/**
 * Delegates directly to the full-screen edge-to-edge [CameraProofFullScreenOverlay] backed by
 * [HabitatViewModel.cameraProofSession] (NOT `ModalBottomSheet`!).
 */
@Composable
fun CameraProofSheet(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    onDismiss: () -> Unit,
    endOfUnitBlock: EndOfUnitBlockState = EndOfUnitBlockState(),
    onEndOfUnitOutcome: ((verified: Boolean, reason: String, questionsAnswered: Int?, scoreText: String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val session = viewModel.cameraProofSession

    val targetOptions = remember(
        state.frog,
        state.bounties,
        state.unifiedTasksSnapshot.items,
        state.verifiedProofTargetIds,
        endOfUnitBlock,
    ) {
        val base = viewModel.buildProofTargetOptions(state)
        if (endOfUnitBlock.isActive) {
            val eouOption = com.habitat.companion.feature.tasks.ProofTargetOption(
                id = endOfUnitBlock.blockId,
                kind = "EOU_${endOfUnitBlock.proofMode.name}",
                title = EndOfUnitBlockEngine.buildVerificationTaskLabel(endOfUnitBlock),
                subtitle = "End-of-Unit · ${endOfUnitBlock.earnCategory.label} · +${endOfUnitBlock.rewardMinutes}m",
                rewardGold = 15,
                rewardXp = 40,
                proofRequired = true,
            )
            listOf(eouOption) + base
        } else {
            base
        }
    }

    val initialOption = remember(state.cameraProofTargetId, targetOptions) {
        state.cameraProofTargetId?.let { id -> targetOptions.firstOrNull { it.id == id } }
            ?: targetOptions.firstOrNull()
    }

    // Start a fresh session once when the overlay opens; preserve user's last lensFacing!
    LaunchedEffect(Unit) {
        val hasPerm = viewModel.hasCameraPermission
        val permanentlyDenied = !hasPerm &&
            activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA).not() &&
            session.meta.value.permStateLabel == "NEEDS_PERMISSION"
        session.openSession(
            targetId = initialOption?.id,
            targetTitle = initialOption?.title ?: "Photo Proof",
            hasHardware = viewModel.isCameraHardwareAvailable,
            hasPermission = hasPerm,
            permanentlyDenied = permanentlyDenied,
        )
    }

    // Cleanly dispose session when overlay leaves composition
    DisposableEffect(Unit) {
        onDispose {
            session.dispose()
        }
    }

    val geminiConfig = CameraGeminiConfig(
        keyConfigured = state.geminiKeyConfigured,
        keyMasked = state.geminiKeyMasked,
        selectedModel = state.geminiSelectedModel,
        availableModels = state.geminiAvailableModels,
        requireAiVerification = state.requireGeminiAiVerification,
        statusMessage = state.geminiStatusMessage,
        onOpenSetup = { viewModel.syncGeminiUiState() },
        onSaveApiKey = { viewModel.saveGeminiApiKey(it) },
        onTestKey = { viewModel.testGeminiApiKey() },
        onRefreshModels = { viewModel.refreshGeminiModels() },
        onSelectModel = { viewModel.selectGeminiModel(it) },
        onToggleRequireAi = { viewModel.setRequireGeminiAiVerification(it) },
    )

    val sessionState by session.uiState.collectAsStateWithLifecycle()
    val failedModel = (sessionState as? com.habitat.companion.feature.proofs.camera.CameraProofUiState.Error)?.failedModelId
        ?.takeIf { it.isNotBlank() }
        ?: state.geminiSelectedModel
    val fasterModelCandidate = remember(state.geminiAvailableModels, failedModel) {
        val options = state.geminiAvailableModels.map { id ->
            GeminiProofVerifier.GeminiModelOption(id = id, displayName = id)
        }
        GeminiProofVerifier.pickFastestFlashModel(
            models = options,
            excludeModelId = failedModel,
        )
    }

    val runVerification: (String?) -> Unit = { modelOverride ->
        val started = session.onStartVerify()
        if (started != null) {
            val (photo, challenge) = started
            val activeSessionId = session.meta.value.sessionId
            val targetId = session.meta.value.selectedTargetId
            val targetTitle = session.meta.value.selectedTargetTitle
            scope.launch {
                try {
                    val verdict = viewModel.runGeminiVerification(
                        imageFile = File(photo.filePath),
                        taskTitle = targetTitle,
                        challengePrompt = challenge.formattedDirective,
                        modelIdOverride = modelOverride,
                    )
                    val captureResult = ProofCaptureResult(
                        sha256 = photo.sha256,
                        filePath = photo.filePath,
                        byteSize = photo.byteSize,
                        capturedAtMs = photo.capturedAtMs,
                    )
                    val pluginResult = mapGeminiVerdictToPluginResult(verdict, failClosedWithoutKey = false)
                    val isEouTarget = endOfUnitBlock.isActive && targetId == endOfUnitBlock.blockId
                    when (verdict) {
                        is GeminiProofVerifier.Verdict.Verified -> {
                            if (isEouTarget) {
                                onEndOfUnitOutcome?.invoke(true, verdict.reason, verdict.questionsAnswered, verdict.scoreText)
                            }
                            val option = targetOptions.firstOrNull { it.id == targetId }
                            val previewReward = "+${option?.rewardGold ?: 12} gold · +${option?.rewardXp ?: 25} XP"
                            session.onVerifyResult(
                                sessionId = activeSessionId,
                                photo = photo,
                                result = pluginResult,
                                rewardMessage = previewReward,
                            )
                            viewModel.recordVerifiedAiProofAndSubmit(
                                result = captureResult,
                                targetId = targetId,
                                challengePrompt = challenge.formattedDirective,
                                verdict = verdict,
                                autoClose = false,
                                requestedBonusMinutesOverride = if (isEouTarget) endOfUnitBlock.rewardMinutes else null,
                                categoryOverride = if (isEouTarget) endOfUnitBlock.earnCategory else null,
                            )
                        }
                        is GeminiProofVerifier.Verdict.Rejected -> {
                            if (isEouTarget) {
                                onEndOfUnitOutcome?.invoke(false, verdict.reason, verdict.questionsAnswered, verdict.scoreText)
                            }
                            viewModel.recordRejectedAiProof(
                                result = captureResult,
                                targetId = targetId,
                                challengePrompt = challenge.formattedDirective,
                                verdict = verdict,
                            )
                            session.onVerifyResult(
                                sessionId = activeSessionId,
                                photo = photo,
                                result = pluginResult,
                            )
                        }
                        is GeminiProofVerifier.Verdict.RetryableError -> {
                            session.onVerifyResult(
                                sessionId = activeSessionId,
                                photo = photo,
                                result = pluginResult,
                            )
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    session.emitError(
                        stage = CameraErrorStage.VERIFY,
                        userMessage = "AI verification failed: ${t.message ?: t.javaClass.simpleName}",
                        technicalDetail = "${t.javaClass.simpleName}: ${t.message}",
                        recoverablePhoto = photo,
                    )
                }
            }
        }
    }

    CameraProofFullScreenOverlay(
        sessionController = session,
        hasCameraHardware = viewModel.isCameraHardwareAvailable,
        targetOptions = targetOptions,
        geminiConfig = geminiConfig,
        fasterModelLabel = fasterModelCandidate,
        onUseFasterModelAndRetry = fasterModelCandidate?.let { nextModel ->
            { _ ->
                viewModel.selectGeminiModel(nextModel)
                runVerification(nextModel)
            }
        },
        onCreateOutputFile = { viewModel.createProofOutputFile() },
        onRawCaptured = { rawFile: File, capturedLens: CameraLensFacing ->
            val activeSessionId = session.meta.value.sessionId
            scope.launch {
                try {
                    when (val finalized = viewModel.finalizeCapturedPhotoStrict(rawFile)) {
                        is ProofFinalizeResult.Success -> {
                            val stored = finalized.stored
                            val photo = CapturedProofPhoto(
                                filePath = stored.filePath,
                                sha256 = stored.sha256,
                                byteSize = stored.byteSize,
                                width = stored.width,
                                height = stored.height,
                                rotationDegrees = stored.rotationDegrees,
                                capturedAtMs = stored.capturedAtMs,
                                lensFacing = capturedLens,
                            )
                            val canVerifyAi = state.geminiKeyConfigured
                            val badge = if (canVerifyAi) {
                                "AI Check via your Gemini key"
                            } else {
                                "Local-only (unverified)"
                            }
                            session.onPhotoProcessed(
                                sessionId = activeSessionId,
                                photo = photo,
                                canVerifyAi = canVerifyAi,
                                privacyBadge = badge,
                            )
                        }
                        is ProofFinalizeResult.Failure -> {
                            viewModel.discardProofFile(rawFile.absolutePath)
                            session.onPhotoProcessFailed(
                                sessionId = activeSessionId,
                                stage = finalized.stage,
                                userMessage = finalized.message,
                                technicalDetail = finalized.detail,
                            )
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    viewModel.discardProofFile(rawFile.absolutePath)
                    session.onPhotoProcessFailed(
                        sessionId = activeSessionId,
                        stage = CameraErrorStage.STORAGE,
                        userMessage = "Failed to process proof photo.",
                        technicalDetail = "${t.javaClass.simpleName}: ${t.message}",
                    )
                }
            }
        },
        onRunAiCheck = { _ ->
            runVerification(null)
        },
        onSavePending = { photo, reason ->
            val captureResult = ProofCaptureResult(
                sha256 = photo.sha256,
                filePath = photo.filePath,
                byteSize = photo.byteSize,
                capturedAtMs = photo.capturedAtMs,
            )
            viewModel.savePendingAiProof(
                result = captureResult,
                targetId = session.meta.value.selectedTargetId,
                challengePrompt = session.meta.value.challenge.formattedDirective,
                reason = reason,
            )
        },
        onSubmitLocal = { photo ->
            val captureResult = ProofCaptureResult(
                sha256 = photo.sha256,
                filePath = photo.filePath,
                byteSize = photo.byteSize,
                capturedAtMs = photo.capturedAtMs,
            )
            viewModel.submitPhotoProof(
                result = captureResult,
                targetId = session.meta.value.selectedTargetId,
            )
        },
        onDoneVerified = {
            onDismiss()
        },
        onSelectTarget = { option ->
            session.onSelectTarget(option.id, option.title)
        },
        onDismiss = {
            session.meta.value.lastPhoto?.let { photo ->
                // Keep files that were already saved as Verified or Rejected; discard unsubmitted drafts only
                val s = session.uiState.value
                if (s !is com.habitat.companion.feature.proofs.camera.CameraProofUiState.Verified &&
                    s !is com.habitat.companion.feature.proofs.camera.CameraProofUiState.Rejected
                ) {
                    viewModel.discardProofFile(photo.filePath)
                }
            }
            onDismiss()
        },
    )
}

package com.habitat.companion.core.curbox

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import com.habitat.companion.app.HabitatCompanionApp
import com.habitat.companion.feature.proofs.camera.CameraErrorStage
import com.habitat.companion.feature.proofs.camera.CameraLensFacing
import com.habitat.companion.feature.proofs.camera.CameraProofSessionController
import com.habitat.companion.feature.proofs.camera.CameraProofUiState
import com.habitat.companion.feature.proofs.camera.CapturedProofPhoto
import com.habitat.companion.feature.proofs.camera.ProofFileStore
import com.habitat.companion.feature.proofs.camera.ProofFinalizeResult
import com.habitat.companion.feature.proofs.CurboxUnlockProofPlugin
import com.habitat.companion.feature.proofs.ProofPluginRequest
import com.habitat.companion.feature.proofs.ProofPluginResult
import com.habitat.companion.feature.proofs.camera.CameraProofFullScreenOverlay
import com.habitat.companion.core.theme.HabitatCompanionTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

/**
 * Activity-scoped [ViewModel] retaining the live [CameraProofSessionController] and verification
 * verdict across configuration changes while Curbox awaits an unlock condition result.
 */
class CurboxUnlockSessionHolder : ViewModel() {
    val session = CameraProofSessionController()
    var initialized = false
    var verifiedPassed = false

    override fun onCleared() {
        session.dispose()
        super.onCleared()
    }
}

/**
 * Curbox Unlock Requirement Plugin Activity mirroring `CURBOX_API.md` & `location-blocker`:
 * - Strict caller verification (`callingPackage == selectedCurboxPackage()`)
 * - Strict action, `condition_id`, and `request_id` validation
 * - Uses the rebuilt full-screen [CameraProofFullScreenOverlay] + [CameraProofSessionController]
 * - Fail-closed: defaults to `RESULT_CANCELED`; echoes `request_id` unchanged on `RESULT_OK`
 *   ONLY after real camera proof verification passes via [CurboxUnlockProofPlugin].
 */
class CurboxUnlockConditionActivity : ComponentActivity() {

    private val sessionHolder: CurboxUnlockSessionHolder by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Always default to fail-closed cancellation.
        setResult(Activity.RESULT_CANCELED)

        val expectedCaller = CurboxClient.readSavedCurboxPackage(this)
        val validation = validateUnlockRequest(
            action = intent.action,
            callingPackage = callingPackage,
            expectedCaller = expectedCaller,
            conditionId = intent.getStringExtra(CurboxContract.EXTRA_CONDITION_ID),
            requestId = intent.getStringExtra(CurboxContract.EXTRA_REQUEST_ID),
        )
        if (validation !is UnlockRequestValidation.Valid) {
            finish()
            return
        }

        val appContainer = (application as HabitatCompanionApp).appContainer
        val plugin = CurboxUnlockProofPlugin(appContainer.geminiProofVerifier)
        val hasHardware = packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        val hasPerm = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        val session = sessionHolder.session

        if (!sessionHolder.initialized) {
            sessionHolder.initialized = true
            val permanentlyDenied = !hasPerm &&
                !ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.CAMERA) &&
                savedInstanceState != null
            session.openSession(
                targetId = validation.conditionId,
                targetTitle = "Curbox Unlock Proof",
                hasHardware = hasHardware,
                hasPermission = hasPerm,
                permanentlyDenied = permanentlyDenied,
            )
        }

        setContent {
            HabitatCompanionTheme {
                CameraProofFullScreenOverlay(
                    sessionController = session,
                    hasCameraHardware = hasHardware,
                    targetOptions = emptyList(),
                    geminiConfig = null,
                    useDialogWrapper = false,
                    onCreateOutputFile = { ProofFileStore.createTempCaptureFile(this@CurboxUnlockConditionActivity) },
                    onRawCaptured = { rawFile: File, capturedLens: CameraLensFacing ->
                        val activeSessionId = session.meta.value.sessionId
                        lifecycleScope.launch {
                            try {
                                when (val finalized = ProofFileStore.finalizeAtomicallyStrict(this@CurboxUnlockConditionActivity, rawFile)) {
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
                                        session.onPhotoProcessed(
                                            sessionId = activeSessionId,
                                            photo = photo,
                                            canVerifyAi = true,
                                            privacyBadge = "AI Check via your Gemini key",
                                        )
                                    }
                                    is ProofFinalizeResult.Failure -> {
                                        ProofFileStore.deleteManagedFile(this@CurboxUnlockConditionActivity, rawFile.absolutePath)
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
                                ProofFileStore.deleteManagedFile(this@CurboxUnlockConditionActivity, rawFile.absolutePath)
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
                        val started = session.onStartVerify() ?: return@CameraProofFullScreenOverlay
                        val (photo, challenge) = started
                        val activeSessionId = session.meta.value.sessionId
                        lifecycleScope.launch {
                            try {
                                val result = plugin.verify(
                                    ProofPluginRequest(
                                        targetId = validation.conditionId,
                                        targetTitle = "Curbox Unlock Check",
                                        challengePrompt = challenge.formattedDirective,
                                        imageFile = File(photo.filePath),
                                        sha256 = photo.sha256,
                                    ),
                                )
                                if (result is ProofPluginResult.Verified) {
                                    sessionHolder.verifiedPassed = true
                                }
                                session.onVerifyResult(
                                    sessionId = activeSessionId,
                                    photo = photo,
                                    result = result,
                                    rewardMessage = if (result is ProofPluginResult.Verified) {
                                        "Unlock approved — tap Done to return to Curbox."
                                    } else {
                                        ""
                                    },
                                )
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (t: Throwable) {
                                session.emitError(
                                    stage = CameraErrorStage.VERIFY,
                                    userMessage = "Unlock verification failed: ${t.message ?: t.javaClass.simpleName}",
                                    technicalDetail = "${t.javaClass.simpleName}: ${t.message}",
                                    recoverablePhoto = photo,
                                )
                            }
                        }
                    },
                    onSavePending = null,
                    onSubmitLocal = null,
                    onDoneVerified = {
                        if (sessionHolder.verifiedPassed && session.uiState.value is CameraProofUiState.Verified) {
                            setResult(
                                Activity.RESULT_OK,
                                Intent().putExtra(
                                    CurboxContract.EXTRA_REQUEST_ID,
                                    validation.requestId,
                                ),
                            )
                        } else {
                            setResult(Activity.RESULT_CANCELED)
                        }
                        finish()
                    },
                    onSelectTarget = {},
                    onDismiss = {
                        setResult(Activity.RESULT_CANCELED)
                        finish()
                    },
                )
            }
        }
    }

    sealed interface UnlockRequestValidation {
        data class Valid(val conditionId: String, val requestId: String) : UnlockRequestValidation
        data class Invalid(val reason: String) : UnlockRequestValidation
    }

    companion object {
        /**
         * Pure caller-verification helper implementing `CURBOX_API.md` verbatim.
         * Never trusts referrer, display names, or caller-supplied package extras.
         */
        fun validateUnlockRequest(
            action: String?,
            callingPackage: String?,
            expectedCaller: String?,
            conditionId: String?,
            requestId: String?,
        ): UnlockRequestValidation {
            if (action != CurboxContract.ACTION_CHECK_UNLOCK_CONDITION) {
                return UnlockRequestValidation.Invalid("invalid_action")
            }
            if (expectedCaller.isNullOrBlank() || callingPackage != expectedCaller) {
                return UnlockRequestValidation.Invalid("caller_mismatch")
            }
            if (conditionId == null || !conditionId.matches(CurboxContract.CONDITION_ID_REGEX)) {
                return UnlockRequestValidation.Invalid("invalid_condition_id")
            }
            if (conditionId != CurboxContract.HABITAT_CONDITION_ID) {
                return UnlockRequestValidation.Invalid("unknown_condition_id")
            }
            if (requestId.isNullOrEmpty() || requestId.length > CurboxContract.MAX_REQUEST_ID_LENGTH) {
                return UnlockRequestValidation.Invalid("invalid_request_id")
            }
            return UnlockRequestValidation.Valid(conditionId = conditionId, requestId = requestId)
        }
    }
}

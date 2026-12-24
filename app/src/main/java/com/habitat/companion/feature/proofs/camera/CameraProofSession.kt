package com.habitat.companion.feature.proofs.camera

import com.habitat.companion.core.diag.HabitatDiag
import com.habitat.companion.feature.proofs.ProofChallengeGenerator
import com.habitat.companion.feature.proofs.ProofPluginResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs

enum class CameraLensFacing(val label: String) {
    BACK("Rear"),
    FRONT("Front"),
    ;

    fun flipped(): CameraLensFacing = if (this == BACK) FRONT else BACK
}

enum class CameraFlashMode(val label: String) {
    OFF("Off"),
    AUTO("Auto"),
    ON("On"),
    ;

    fun next(): CameraFlashMode = when (this) {
        OFF -> AUTO
        AUTO -> ON
        ON -> OFF
    }
}

enum class CameraErrorStage(val label: String) {
    PERMISSION("PERMISSION"),
    BIND("BIND"),
    CAPTURE("CAPTURE"),
    DECODE("DECODE"),
    STORAGE("STORAGE"),
    VERIFY("VERIFY"),
}

data class CapturedProofPhoto(
    val filePath: String,
    val sha256: String,
    val byteSize: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val capturedAtMs: Long,
    val lensFacing: CameraLensFacing,
)

sealed interface CameraProofUiState {
    data object CheckingPermission : CameraProofUiState
    data object NeedsPermission : CameraProofUiState
    data object PermanentlyDenied : CameraProofUiState
    data class NoCameraAvailable(val reason: String) : CameraProofUiState
    data class Initializing(val lensFacing: CameraLensFacing) : CameraProofUiState
    data class SwitchingLens(val targetLens: CameraLensFacing) : CameraProofUiState
    data class PreviewReady(
        val lensFacing: CameraLensFacing,
        val flashMode: CameraFlashMode,
        val hasFlash: Boolean,
        val zoomRatio: Float,
        val minZoom: Float,
        val maxZoom: Float,
        val canFlip: Boolean,
    ) : CameraProofUiState

    data class Capturing(val lensFacing: CameraLensFacing) : CameraProofUiState
    data class ProcessingPhoto(val lensFacing: CameraLensFacing) : CameraProofUiState
    data class ReviewReady(
        val photo: CapturedProofPhoto,
        val challenge: ProofChallengeGenerator.ChallengeState,
        val canVerifyAi: Boolean,
        val privacyBadge: String,
    ) : CameraProofUiState

    data class Verifying(
        val photo: CapturedProofPhoto,
        val challenge: ProofChallengeGenerator.ChallengeState,
    ) : CameraProofUiState

    data class Verified(
        val photo: CapturedProofPhoto,
        val verdict: ProofPluginResult.Verified,
        val rewardMessage: String,
    ) : CameraProofUiState

    data class Rejected(
        val photo: CapturedProofPhoto,
        val verdict: ProofPluginResult.Rejected,
    ) : CameraProofUiState

    data class Error(
        val stage: CameraErrorStage,
        val userMessage: String,
        val technicalDetail: String,
        val recoverablePhoto: CapturedProofPhoto? = null,
        val isTimeout: Boolean = false,
        val failedModelId: String = "",
    ) : CameraProofUiState
}

data class CameraSessionMeta(
    val sessionId: Long = 0L,
    val bindGeneration: Int = 0,
    val isDisposed: Boolean = true,
    val lensFacing: CameraLensFacing = CameraLensFacing.BACK,
    val flashMode: CameraFlashMode = CameraFlashMode.OFF,
    val hasFlash: Boolean = false,
    val canFlip: Boolean = false,
    val selectedTargetId: String? = null,
    val selectedTargetTitle: String = "Photo Proof",
    val challenge: ProofChallengeGenerator.ChallengeState = ProofChallengeGenerator().startChallenge(),
    val lastPhoto: CapturedProofPhoto? = null,
    val permStateLabel: String = "UNKNOWN",
    val lifecycleStateLabel: String = "CREATED",
    val viewfinderMode: String = VIEWFINDER_MODE_LABEL,
    val cameraXVersion: String = CAMERAX_VERSION,
    val lastDiagEvent: String = "idle",
) {
    companion object {
        const val VIEWFINDER_MODE_LABEL = "PreviewView.COMPATIBLE (FILL_CENTER)"
        const val CAMERAX_VERSION = "1.7.0"
    }
}

/**
 * Pure Kotlin single-owner state machine for the Camera & Proof Capture subsystem.
 * Lives OUTSIDE Composables (in ViewModel / Activity holder) so lensFacing, flashMode,
 * targetId, challenge, and captured photo survive recompositions, lens flips, capture,
 * review, rejection, and retake without EVER resetting to BACK.
 */
class CameraProofSessionController(
    private val challengeGenerator: ProofChallengeGenerator = ProofChallengeGenerator(),
    private val diagLogger: (String) -> Unit = { msg -> HabitatDiag.log("CAMERA_FSM", msg) },
) {
    private val _uiState = MutableStateFlow<CameraProofUiState>(CameraProofUiState.CheckingPermission)
    val uiState: StateFlow<CameraProofUiState> = _uiState.asStateFlow()

    private val _meta = MutableStateFlow(CameraSessionMeta())
    val meta: StateFlow<CameraSessionMeta> = _meta.asStateFlow()

    private var sessionCounter = 0L

    /** Starts a fresh camera proof session while preserving the user's preferred [initialLens] (or last lens if unspecified). */
    fun openSession(
        targetId: String?,
        targetTitle: String,
        hasHardware: Boolean,
        hasPermission: Boolean,
        permanentlyDenied: Boolean,
        initialLens: CameraLensFacing = _meta.value.lensFacing,
    ) {
        val nextSessionId = ++sessionCounter
        val challenge = challengeGenerator.startChallenge()
        val permLabel = when {
            hasPermission -> "GRANTED"
            permanentlyDenied -> "PERMANENTLY_DENIED"
            else -> "NEEDS_PERMISSION"
        }
        _meta.value = CameraSessionMeta(
            sessionId = nextSessionId,
            bindGeneration = 0,
            isDisposed = false,
            lensFacing = initialLens,
            flashMode = if (initialLens == CameraLensFacing.FRONT) CameraFlashMode.OFF else _meta.value.flashMode,
            hasFlash = false,
            canFlip = false,
            selectedTargetId = targetId,
            selectedTargetTitle = targetTitle.ifBlank { "Photo Proof" },
            challenge = challenge,
            lastPhoto = null,
            permStateLabel = permLabel,
            lifecycleStateLabel = "OPENED",
            lastDiagEvent = "openSession #$nextSessionId lens=${initialLens.label}",
        )
        val initialState = when {
            !hasHardware -> CameraProofUiState.NoCameraAvailable("No usable camera hardware reported on this device.")
            !hasPermission && permanentlyDenied -> CameraProofUiState.PermanentlyDenied
            !hasPermission -> CameraProofUiState.NeedsPermission
            else -> CameraProofUiState.Initializing(initialLens)
        }
        _uiState.value = initialState
        diagLogger("openSession #$nextSessionId target=${targetId ?: "none"} -> ${initialState::class.simpleName} lens=${initialLens.label}")
    }

    /** Reserves a new bind generation before invoking `ProcessCameraProvider.getInstance(...)`. */
    fun nextBindGeneration(sessionId: Long): Int? {
        val current = _meta.value
        if (current.isDisposed || current.sessionId != sessionId) return null
        val gen = current.bindGeneration + 1
        _meta.update { it.copy(bindGeneration = gen, lastDiagEvent = "bindGen=$gen lens=${it.lensFacing.label}") }
        return gen
    }

    fun isCallbackValid(sessionId: Long, bindGeneration: Int? = null): Boolean {
        val current = _meta.value
        if (current.isDisposed || current.sessionId != sessionId) return false
        if (bindGeneration != null && current.bindGeneration != bindGeneration) return false
        return true
    }

    fun onPermissionEvaluated(
        hasHardware: Boolean,
        hasPermission: Boolean,
        permanentlyDenied: Boolean,
    ) {
        val m = _meta.value
        if (m.isDisposed) return
        val permLabel = when {
            hasPermission -> "GRANTED"
            permanentlyDenied -> "PERMANENTLY_DENIED"
            else -> "NEEDS_PERMISSION"
        }
        _meta.update { it.copy(permStateLabel = permLabel, lastDiagEvent = "perm=$permLabel") }
        val next = when {
            !hasHardware -> CameraProofUiState.NoCameraAvailable("No usable camera hardware reported on this device.")
            !hasPermission && permanentlyDenied -> CameraProofUiState.PermanentlyDenied
            !hasPermission -> CameraProofUiState.NeedsPermission
            else -> CameraProofUiState.Initializing(m.lensFacing)
        }
        _uiState.value = next
        diagLogger("onPermissionEvaluated perm=$permLabel -> ${next::class.simpleName}")
    }

    fun onLifecycleState(label: String) {
        if (_meta.value.isDisposed) return
        _meta.update { it.copy(lifecycleStateLabel = label) }
    }

    fun onSelectTarget(targetId: String?, targetTitle: String) {
        if (_meta.value.isDisposed) return
        _meta.update {
            it.copy(
                selectedTargetId = targetId,
                selectedTargetTitle = targetTitle.ifBlank { "Photo Proof" },
                lastDiagEvent = "target=${targetId ?: "none"}",
            )
        }
    }

    fun onRerollChallenge() {
        val current = _meta.value
        if (current.isDisposed) return
        val nextChallenge = challengeGenerator.reroll(current.challenge)
        _meta.update { it.copy(challenge = nextChallenge, lastDiagEvent = "challenge reroll #${nextChallenge.nonce}") }
        val state = _uiState.value
        if (state is CameraProofUiState.ReviewReady) {
            // Challenge stays locked once a photo is captured — do not mutate ReviewReady challenge!
            return
        }
    }

    fun onCameraBound(
        sessionId: Long,
        bindGeneration: Int,
        actualLens: CameraLensFacing,
        hasFlash: Boolean,
        canFlip: Boolean,
        minZoom: Float,
        maxZoom: Float,
    ): Boolean {
        if (!isCallbackValid(sessionId, bindGeneration)) {
            diagLogger("ignored stale onCameraBound s=$sessionId g=$bindGeneration")
            return false
        }
        val state = _uiState.value
        // NEVER hijack Review/Verifying/Verified/Rejected back into PreviewReady!
        if (state is CameraProofUiState.ReviewReady ||
            state is CameraProofUiState.Verifying ||
            state is CameraProofUiState.Verified ||
            state is CameraProofUiState.Rejected ||
            state is CameraProofUiState.Capturing ||
            state is CameraProofUiState.ProcessingPhoto
        ) {
            diagLogger("ignored onCameraBound during ${state::class.simpleName}")
            return false
        }
        val safeFlash = if (hasFlash) _meta.value.flashMode else CameraFlashMode.OFF
        _meta.update {
            it.copy(
                lensFacing = actualLens,
                flashMode = safeFlash,
                hasFlash = hasFlash,
                canFlip = canFlip,
                lastDiagEvent = "bound lens=${actualLens.label} flash=$hasFlash flip=$canFlip gen=$bindGeneration",
            )
        }
        _uiState.value = CameraProofUiState.PreviewReady(
            lensFacing = actualLens,
            flashMode = safeFlash,
            hasFlash = hasFlash,
            zoomRatio = 1f.coerceIn(minZoom, maxZoom.coerceAtLeast(minZoom)),
            minZoom = minZoom,
            maxZoom = maxZoom.coerceAtLeast(minZoom),
            canFlip = canFlip,
        )
        diagLogger("PreviewReady lens=${actualLens.label} hasFlash=$hasFlash canFlip=$canFlip gen=$bindGeneration")
        return true
    }

    fun onFlipRequested() {
        val currentState = _uiState.value
        if (currentState !is CameraProofUiState.PreviewReady) return
        if (!currentState.canFlip) return
        val nextLens = currentState.lensFacing.flipped()
        _meta.update {
            it.copy(
                lensFacing = nextLens,
                flashMode = if (nextLens == CameraLensFacing.FRONT) CameraFlashMode.OFF else it.flashMode,
                lastDiagEvent = "flip -> ${nextLens.label}",
            )
        }
        _uiState.value = CameraProofUiState.SwitchingLens(nextLens)
        diagLogger("SwitchingLens -> ${nextLens.label}")
    }

    fun onFlashCycled() {
        val currentState = _uiState.value
        if (currentState !is CameraProofUiState.PreviewReady || !currentState.hasFlash) return
        val nextFlash = currentState.flashMode.next()
        _meta.update { it.copy(flashMode = nextFlash, lastDiagEvent = "flash=${nextFlash.label}") }
        _uiState.value = currentState.copy(flashMode = nextFlash)
    }

    fun onZoomChanged(requestedZoom: Float) {
        val currentState = _uiState.value
        if (currentState !is CameraProofUiState.PreviewReady) return
        val clamped = requestedZoom.coerceIn(currentState.minZoom, currentState.maxZoom)
        if (abs(clamped - currentState.zoomRatio) < 0.02f) return
        _uiState.value = currentState.copy(zoomRatio = clamped)
    }

    fun onCaptureStarted(): Boolean {
        val currentState = _uiState.value
        if (currentState !is CameraProofUiState.PreviewReady) return false
        val frozenLens = currentState.lensFacing
        _meta.update { it.copy(lensFacing = frozenLens, lastDiagEvent = "capturing lens=${frozenLens.label}") }
        _uiState.value = CameraProofUiState.Capturing(frozenLens)
        diagLogger("Capturing lens=${frozenLens.label}")
        return true
    }

    fun onRawCaptureSucceeded(sessionId: Long): Boolean {
        if (!isCallbackValid(sessionId)) {
            diagLogger("ignored stale onRawCaptureSucceeded s=$sessionId")
            return false
        }
        val frozenLens = _meta.value.lensFacing
        _meta.update { it.copy(lastDiagEvent = "processing photo lens=${frozenLens.label}") }
        _uiState.value = CameraProofUiState.ProcessingPhoto(frozenLens)
        diagLogger("ProcessingPhoto lens=${frozenLens.label}")
        return true
    }

    fun onPhotoProcessed(
        sessionId: Long,
        photo: CapturedProofPhoto,
        canVerifyAi: Boolean,
        privacyBadge: String,
    ): Boolean {
        if (!isCallbackValid(sessionId)) {
            diagLogger("ignored stale onPhotoProcessed s=$sessionId")
            return false
        }
        // Keep the EXACT lensFacing the photo was captured with!
        val frozenLens = photo.lensFacing
        _meta.update {
            it.copy(
                lensFacing = frozenLens,
                lastPhoto = photo,
                lastDiagEvent = "review ready ${photo.width}x${photo.height} ${photo.byteSize / 1024}KB sha=${photo.sha256.take(8)}",
            )
        }
        _uiState.value = CameraProofUiState.ReviewReady(
            photo = photo,
            challenge = _meta.value.challenge,
            canVerifyAi = canVerifyAi,
            privacyBadge = privacyBadge,
        )
        diagLogger("ReviewReady lens=${frozenLens.label} sha=${photo.sha256.take(8)} ${photo.width}x${photo.height}")
        return true
    }

    fun onPhotoProcessFailed(
        sessionId: Long,
        stage: CameraErrorStage,
        userMessage: String,
        technicalDetail: String,
    ) {
        if (!isCallbackValid(sessionId)) return
        emitError(stage, userMessage, technicalDetail, recoverablePhoto = null)
    }

    fun onBindError(sessionId: Long, bindGeneration: Int, userMessage: String, technicalDetail: String) {
        if (!isCallbackValid(sessionId, bindGeneration)) return
        emitError(CameraErrorStage.BIND, userMessage, technicalDetail, recoverablePhoto = null)
    }

    fun onCaptureError(sessionId: Long, userMessage: String, technicalDetail: String) {
        if (!isCallbackValid(sessionId)) return
        emitError(CameraErrorStage.CAPTURE, userMessage, technicalDetail, recoverablePhoto = null)
    }

    fun onStartVerify(): Pair<CapturedProofPhoto, ProofChallengeGenerator.ChallengeState>? {
        val currentState = _uiState.value
        val photo = when (currentState) {
            is CameraProofUiState.ReviewReady -> currentState.photo
            is CameraProofUiState.Rejected -> currentState.photo
            is CameraProofUiState.Error -> currentState.recoverablePhoto
            else -> null
        } ?: return null
        val challenge = _meta.value.challenge
        _meta.update { it.copy(lastDiagEvent = "verifying sha=${photo.sha256.take(8)}") }
        _uiState.value = CameraProofUiState.Verifying(photo = photo, challenge = challenge)
        diagLogger("Verifying sha=${photo.sha256.take(8)}")
        return photo to challenge
    }

    fun onVerifyResult(
        sessionId: Long,
        photo: CapturedProofPhoto,
        result: ProofPluginResult,
        rewardMessage: String = "",
    ): Boolean {
        if (!isCallbackValid(sessionId)) return false
        when (result) {
            is ProofPluginResult.Verified -> {
                _meta.update { it.copy(lastDiagEvent = "verified conf=${(result.confidence * 100).toInt()}%") }
                _uiState.value = CameraProofUiState.Verified(
                    photo = photo,
                    verdict = result,
                    rewardMessage = rewardMessage.ifBlank { "Proof verified!" },
                )
                diagLogger("Verified conf=${"%.2f".format(result.confidence)}")
            }
            is ProofPluginResult.Rejected -> {
                _meta.update { it.copy(lastDiagEvent = "rejected: ${result.reason.take(40)}") }
                _uiState.value = CameraProofUiState.Rejected(photo = photo, verdict = result)
                diagLogger("Rejected reason=${result.reason}")
            }
            is ProofPluginResult.PendingOrError -> {
                val detail = buildString {
                    if (result.modelId.isNotBlank()) append("model=${result.modelId} ")
                    if (result.errorKind.isNotBlank()) append("kind=${result.errorKind} ")
                    append("http=${result.httpStatus} timeout=${result.isTimeout} needsApiKey=${result.needsApiKey}")
                }.trim()
                emitError(
                    stage = CameraErrorStage.VERIFY,
                    userMessage = result.message,
                    technicalDetail = detail,
                    recoverablePhoto = photo,
                    isTimeout = result.isTimeout,
                    failedModelId = result.modelId,
                )
            }
        }
        return true
    }

    /** Returns to preview preserving the EXACT same [lensFacing] the photo was taken with! */
    fun onRetake() {
        val m = _meta.value
        if (m.isDisposed) return
        val preservedLens = m.lastPhoto?.lensFacing ?: m.lensFacing
        _meta.update {
            it.copy(
                lensFacing = preservedLens,
                lastPhoto = null,
                lastDiagEvent = "retake lens=${preservedLens.label}",
            )
        }
        _uiState.value = CameraProofUiState.Initializing(preservedLens)
        diagLogger("Retake -> Initializing lens=${preservedLens.label} (preserved)")
    }

    fun onRetryFromError() {
        val state = _uiState.value
        if (state !is CameraProofUiState.Error) return
        val m = _meta.value
        if (m.isDisposed) return
        when (state.stage) {
            CameraErrorStage.PERMISSION -> _uiState.value = CameraProofUiState.NeedsPermission
            CameraErrorStage.VERIFY -> {
                val photo = state.recoverablePhoto
                if (photo != null) {
                    _uiState.value = CameraProofUiState.ReviewReady(
                        photo = photo,
                        challenge = m.challenge,
                        canVerifyAi = true,
                        privacyBadge = "AI Check via your Gemini key",
                    )
                } else {
                    onRetake()
                }
            }
            else -> onRetake()
        }
    }

    fun emitError(
        stage: CameraErrorStage,
        userMessage: String,
        technicalDetail: String,
        recoverablePhoto: CapturedProofPhoto?,
        isTimeout: Boolean = false,
        failedModelId: String = "",
    ) {
        _meta.update { it.copy(lastDiagEvent = "ERROR[$stage]: $userMessage") }
        _uiState.value = CameraProofUiState.Error(
            stage = stage,
            userMessage = userMessage,
            technicalDetail = technicalDetail,
            recoverablePhoto = recoverablePhoto,
            isTimeout = isTimeout,
            failedModelId = failedModelId,
        )
        diagLogger("ERROR stage=$stage timeout=$isTimeout model=$failedModelId msg=$userMessage detail=$technicalDetail recoverable=${recoverablePhoto != null}")
    }

    fun formatDiagnosticsReport(): String {
        val m = _meta.value
        val s = _uiState.value
        val photo = m.lastPhoto
        return buildString {
            appendLine("state=${s::class.simpleName}")
            appendLine("viewfinderMode=${m.viewfinderMode}")
            appendLine("cameraXVersion=${m.cameraXVersion}")
            appendLine("lensFacing=${m.lensFacing.label}")
            appendLine("hasFlash=${m.hasFlash} flashMode=${m.flashMode.label}")
            appendLine("permState=${m.permStateLabel}")
            appendLine("lifecycleState=${m.lifecycleStateLabel}")
            appendLine("sessionId=${m.sessionId} bindGeneration=${m.bindGeneration} isDisposed=${m.isDisposed}")
            if (photo != null) {
                appendLine("lastPhoto=${photo.filePath} (${photo.byteSize}B, ${photo.width}x${photo.height}, sha=${photo.sha256.take(8)})")
            } else {
                appendLine("lastPhoto=none")
            }
            appendLine("lastEvent=${m.lastDiagEvent}")
        }.trim()
    }

    fun dispose() {
        val nextGen = _meta.value.bindGeneration + 1
        _meta.update {
            it.copy(
                isDisposed = true,
                bindGeneration = nextGen,
                lifecycleStateLabel = "DISPOSED",
                lastDiagEvent = "disposed",
            )
        }
        diagLogger("dispose sessionId=${_meta.value.sessionId}")
    }
}

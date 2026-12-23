package com.habitat.companion.ui.sheets

import androidx.camera.core.ImageCapture
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.NoPhotography
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.habitat.companion.data.GeminiProofVerifier
import com.habitat.companion.ui.components.CookieBurstBadge
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.habitatMorphPress
import com.habitat.companion.ui.state.ProofCaptureResult
import com.habitat.companion.ui.theme.HabitatTextTokens
import com.habitat.companion.ui.theme.HabitatTheme

internal enum class ProofCaptureStage {
    PERMISSION_REQUIRED,
    CAMERA_UNAVAILABLE,
    VIEWFINDER,
    CAPTURING,
    CAPTURED,
    AI_CHECKING,
    AI_RESULT,
    SUBMITTED,
}

internal enum class ProofFlashMode(val label: String, val cameraXMode: Int) {
    OFF("Flash off", ImageCapture.FLASH_MODE_OFF),
    ON("Flash on", ImageCapture.FLASH_MODE_ON),
    AUTO("Flash auto", ImageCapture.FLASH_MODE_AUTO),
}

@Composable
internal fun ProofStageOverlay(
    stage: ProofCaptureStage,
    statusMessage: String,
    cameraReady: Boolean,
    capturedResult: ProofCaptureResult?,
    geminiSelectedModel: String,
    aiVerdict: GeminiProofVerifier.Verdict?,
) {
    val semantics = HabitatTheme.colors
    val primary = MaterialTheme.colorScheme.primary

    AnimatedContent(targetState = stage, label = "proofStageCenter") { current ->
        when (current) {
            ProofCaptureStage.PERMISSION_REQUIRED -> {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = "Camera permission required",
                        tint = primary,
                        modifier = Modifier.size(34.dp),
                    )
                    Text(
                        text = "Camera permission required",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Text(
                        text = statusMessage.ifBlank {
                            "Allow camera access to capture a local photo proof and compute its SHA-256 hash."
                        },
                        style = HabitatTextTokens.RowSubtitle,
                        color = Color.White.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            ProofCaptureStage.CAMERA_UNAVAILABLE -> {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NoPhotography,
                        contentDescription = "Camera unavailable",
                        tint = semantics.warning,
                        modifier = Modifier.size(34.dp),
                    )
                    Text(
                        text = "Camera unavailable",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Text(
                        text = statusMessage.ifBlank {
                            "This device does not expose a working CameraX camera."
                        },
                        style = HabitatTextTokens.RowSubtitle,
                        color = Color.White.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            ProofCaptureStage.VIEWFINDER -> {
                if (!cameraReady) {
                    CircularProgressIndicator(
                        color = primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            ProofCaptureStage.CAPTURING -> {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = primary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            ProofCaptureStage.CAPTURED -> {
                val res = capturedResult
                val kb = res?.let { (it.byteSize / 1024L).coerceAtLeast(1L) } ?: 0L
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Photo captured",
                        tint = primary,
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        text = "Proof photo captured (${kb} KB)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Text(
                        text = res?.let { "SHA-256: ${it.sha256.take(24)}…" } ?: "",
                        style = HabitatTextTokens.MonoCaption,
                        color = primary,
                        textAlign = TextAlign.Center,
                    )
                    if (res != null) {
                        Text(
                            text = res.sha256,
                            style = HabitatTextTokens.MonoCaption,
                            color = Color.White.copy(alpha = 0.65f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            ProofCaptureStage.AI_CHECKING -> {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(color = primary, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                    Text(
                        text = "Verifying with $geminiSelectedModel…",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            ProofCaptureStage.AI_RESULT -> {
                val (title, detail, tint) = when (aiVerdict) {
                    is GeminiProofVerifier.Verdict.Rejected -> {
                        val confPct = (aiVerdict.confidence * 100f).toInt()
                        val fingerNote = if (aiVerdict.detectedFingerCount >= 0) {
                            " · Fingers: ${aiVerdict.detectedFingerCount}"
                        } else {
                            ""
                        }
                        Triple(
                            "AI Check Rejected ($confPct%$fingerNote)",
                            aiVerdict.reason,
                            semantics.danger,
                        )
                    }
                    is GeminiProofVerifier.Verdict.RetryableError -> Triple(
                        "AI Check Unavailable",
                        aiVerdict.message,
                        semantics.warning,
                    )
                    is GeminiProofVerifier.Verdict.Verified -> Triple(
                        "AI Verified (${(aiVerdict.confidence * 100f).toInt()}%)",
                        aiVerdict.reason,
                        semantics.positive,
                    )
                    null -> Triple("Ready", "", primary)
                }
                val retryTip = (aiVerdict as? GeminiProofVerifier.Verdict.Rejected)?.retryTip.orEmpty()
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (aiVerdict is GeminiProofVerifier.Verdict.Verified) {
                            Icons.Rounded.VerifiedUser
                        } else {
                            Icons.Rounded.ErrorOutline
                        },
                        contentDescription = title,
                        tint = tint,
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = detail,
                        style = HabitatTextTokens.RowSubtitle,
                        color = Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                    )
                    if (retryTip.isNotBlank()) {
                        Text(
                            text = "Tip: $retryTip",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.warning,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            ProofCaptureStage.SUBMITTED -> {
                CookieBurstBadge(
                    containerColor = semantics.positiveContainer,
                    size = 68.dp,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Proof submitted",
                        tint = semantics.onPositiveContainer,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun ProofBottomActions(
    stage: ProofCaptureStage,
    cameraReady: Boolean,
    hasFlashUnit: Boolean,
    flashMode: ProofFlashMode,
    hasMultipleCameras: Boolean,
    isSwitchingLens: Boolean,
    requiresAi: Boolean,
    aiVerdict: GeminiProofVerifier.Verdict?,
    onDismiss: () -> Unit,
    onRequestPermission: () -> Unit,
    onCycleFlash: () -> Unit,
    onCapture: () -> Unit,
    onFlipCamera: () -> Unit,
    onRetake: () -> Unit,
    onRunAiCheck: () -> Unit,
    onSubmitLocal: () -> Unit,
    onSavePending: (reason: String) -> Unit,
) {
    val semantics = HabitatTheme.colors
    val primary = MaterialTheme.colorScheme.primary

    AnimatedContent(targetState = stage, label = "proofActions") { current ->
        when (current) {
            ProofCaptureStage.PERMISSION_REQUIRED -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HabitatPillButton(
                        onClick = onDismiss,
                        containerColor = semantics.cardHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Close", maxLines = 1, softWrap = false)
                    }
                    HabitatPillButton(
                        onClick = onRequestPermission,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("camera_grant_permission_button"),
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Grant Camera", maxLines = 1, softWrap = false)
                    }
                }
            }
            ProofCaptureStage.CAMERA_UNAVAILABLE -> {
                HabitatPillButton(
                    onClick = onDismiss,
                    containerColor = semantics.cardHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("camera_unavailable_close_button"),
                ) {
                    Text("Close", maxLines = 1, softWrap = false)
                }
            }
            ProofCaptureStage.VIEWFINDER -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        if (hasFlashUnit) {
                            IconButton(
                                onClick = onCycleFlash,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (flashMode != ProofFlashMode.OFF) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            semantics.cardHighest
                                        },
                                    )
                                    .testTag("camera_flash_button"),
                            ) {
                                Icon(
                                    imageVector = when (flashMode) {
                                        ProofFlashMode.OFF -> Icons.Rounded.FlashOff
                                        ProofFlashMode.ON -> Icons.Rounded.FlashOn
                                        ProofFlashMode.AUTO -> Icons.Rounded.FlashAuto
                                    },
                                    contentDescription = flashMode.label,
                                    tint = if (flashMode != ProofFlashMode.OFF) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(74.dp)
                            .habitatMorphPress(
                                restingRadius = 37.dp,
                                pressedRadius = 22.dp,
                                backgroundColor = if (cameraReady) MaterialTheme.colorScheme.primary else semantics.cardHighest,
                                strongHaptic = true,
                                onClick = { if (cameraReady) onCapture() },
                            )
                            .border(4.dp, semantics.sheetContainer, CircleShape)
                            .testTag("camera_capture_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = "Capture photo proof",
                            tint = if (cameraReady) MaterialTheme.colorScheme.onPrimary else semantics.mutedCaption,
                            modifier = Modifier.size(28.dp),
                        )
                    }

                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        if (hasMultipleCameras) {
                            IconButton(
                                onClick = onFlipCamera,
                                enabled = !isSwitchingLens,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(semantics.cardHighest)
                                    .testTag("camera_flip_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Cameraswitch,
                                    contentDescription = if (isSwitchingLens) "Switching camera" else "Flip camera",
                                    tint = if (isSwitchingLens) {
                                        semantics.mutedCaption
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
            ProofCaptureStage.CAPTURING -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        color = primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Optimizing & hashing locally…",
                        style = HabitatTextTokens.RowSubtitle,
                        color = semantics.mutedCaption,
                    )
                }
            }
            ProofCaptureStage.CAPTURED -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HabitatPillButton(
                            onClick = onRetake,
                            containerColor = semantics.cardHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("camera_retake_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Retake", maxLines = 1, softWrap = false)
                        }
                        if (requiresAi) {
                            HabitatPillButton(
                                onClick = onRunAiCheck,
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                strongHaptic = true,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .testTag("camera_verify_ai_button"),
                            ) {
                                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Verify with AI", maxLines = 1, softWrap = false)
                            }
                        } else {
                            HabitatPillButton(
                                onClick = onSubmitLocal,
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                strongHaptic = true,
                                modifier = Modifier
                                    .weight(1.3f)
                                    .testTag("camera_submit_proof_button"),
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Submit Proof", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                    if (requiresAi) {
                        HabitatPillButton(
                            onClick = { onSavePending("Saved offline for later AI verification") },
                            containerColor = semantics.cardHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("camera_save_pending_button"),
                        ) {
                            Text("Save as Pending (no reward yet)", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            ProofCaptureStage.AI_CHECKING -> {
                Text(
                    text = "Checking challenge & task match…",
                    style = HabitatTextTokens.RowSubtitle,
                    color = semantics.mutedCaption,
                )
            }
            ProofCaptureStage.AI_RESULT -> {
                val lastReason = when (aiVerdict) {
                    is GeminiProofVerifier.Verdict.Rejected -> aiVerdict.reason
                    is GeminiProofVerifier.Verdict.RetryableError -> aiVerdict.message
                    else -> "Saved pending AI check"
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HabitatPillButton(
                            onClick = onRunAiCheck,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("camera_retry_ai_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry AI Check", maxLines = 1, softWrap = false)
                        }
                        HabitatPillButton(
                            onClick = { onSavePending(lastReason) },
                            containerColor = semantics.warningContainer,
                            contentColor = semantics.onWarningContainer,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("camera_save_pending_retry_button"),
                        ) {
                            Text("Save as Pending", maxLines = 1, softWrap = false)
                        }
                    }
                    HabitatPillButton(
                        onClick = onRetake,
                        containerColor = semantics.cardHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Retake Photo", maxLines = 1, softWrap = false)
                    }
                }
            }
            ProofCaptureStage.SUBMITTED -> {
                Text(
                    text = "SHA-256 verified — saving proof…",
                    style = HabitatTextTokens.RowTitle,
                    color = semantics.positive,
                )
            }
        }
    }
}

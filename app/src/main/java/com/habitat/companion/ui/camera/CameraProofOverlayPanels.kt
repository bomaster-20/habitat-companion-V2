package com.habitat.companion.ui.camera

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.camera.CameraErrorStage
import com.habitat.companion.core.camera.CameraProofUiState
import com.habitat.companion.core.camera.CapturedProofPhoto
import com.habitat.companion.core.camera.ProofFileStore
import com.habitat.companion.data.ProofChallengeGenerator
import com.habitat.companion.ui.theme.HabitatMono

/** Host-provided Gemini configuration hooks for the collapsible setup drawer inside the camera overlay. */
data class CameraGeminiConfig(
    val keyConfigured: Boolean,
    val keyMasked: String,
    val selectedModel: String,
    val availableModels: List<String>,
    val requireAiVerification: Boolean,
    val statusMessage: String,
    val onOpenSetup: () -> Unit,
    val onSaveApiKey: (String) -> Unit,
    val onTestKey: () -> Unit,
    val onRefreshModels: () -> Unit,
    val onSelectModel: (String) -> Unit,
    val onToggleRequireAi: (Boolean) -> Unit,
)

internal fun isHandPoseChallenge(prompt: String): Boolean {
    val lower = prompt.lowercase()
    return lower.contains("finger") ||
        lower.contains("thumb") ||
        lower.contains("palm") ||
        lower.contains("fist") ||
        lower.contains("hand") ||
        lower.contains("peace")
}

internal fun copyTextToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}

@Composable
internal fun CapturedPhotoReviewImage(
    photo: CapturedProofPhoto,
    modifier: Modifier = Modifier,
) {
    var bitmap by remember(photo.sha256, photo.filePath) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(photo.sha256, photo.filePath) { mutableStateOf(false) }

    LaunchedEffect(photo.sha256, photo.filePath) {
        failed = false
        val decoded = ProofFileStore.decodeReviewBitmap(photo.filePath)
        if (decoded != null) {
            bitmap = decoded.asImageBitmap()
        } else {
            failed = true
        }
    }

    Box(
        modifier = modifier
            .background(Color(0xFF0A0D0C))
            .testTag("camera_review_photo_surface"),
        contentAlignment = Alignment.Center,
    ) {
        val ready = bitmap
        when {
            ready != null -> {
                Image(
                    bitmap = ready,
                    contentDescription = "Captured proof photo preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            failed -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = "Preview decode error",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(36.dp),
                    )
                    Text(
                        text = "Unable to decode captured photo preview.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            else -> {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
    }
}

@Composable
internal fun CameraChallengeBar(
    challenge: ProofChallengeGenerator.ChallengeState,
    canReroll: Boolean,
    showFlipHint: Boolean,
    onReroll: () -> Unit,
    onFlipHintClick: (() -> Unit)?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.62f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "LIVE CHALLENGE · #${challenge.nonce}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HabitatMono,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (showFlipHint && onFlipHintClick != null) {
                TextButton(
                    onClick = onFlipHintClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("camera_challenge_flip_hint"),
                ) {
                    Text(
                        text = "Flip",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFFFFD54F),
                    )
                }
            }
            TextButton(
                onClick = onReroll,
                enabled = canReroll && challenge.canReroll,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("camera_reroll_challenge_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = if (canReroll && challenge.canReroll) Color.White else Color.White.copy(alpha = 0.4f),
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = "Reroll (${challenge.rerollsRemaining})",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (canReroll && challenge.canReroll) Color.White else Color.White.copy(alpha = 0.4f),
                    maxLines = 1,
                )
            }
        }
        Text(
            text = challenge.prompt,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
        )
    }
}

@Composable
internal fun CameraPrivacyBadge(
    geminiConfigured: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(
                if (geminiConfigured) Color(0xFF1E3A2F).copy(alpha = 0.88f)
                else Color(0xFF2B2F36).copy(alpha = 0.88f),
            )
            .border(
                0.75.dp,
                if (geminiConfigured) Color(0xFF69F0AE).copy(alpha = 0.5f) else Color.White.copy(alpha = 0.22f),
                CircleShape,
            )
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag("camera_privacy_badge"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = if (geminiConfigured) Icons.Rounded.VerifiedUser else Icons.Rounded.Lock,
            contentDescription = null,
            tint = if (geminiConfigured) Color(0xFF69F0AE) else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = if (geminiConfigured) "AI Check via your Gemini key" else "Local-only (unverified)",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CameraGeminiSetupDrawer(
    config: CameraGeminiConfig,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
) {
    var apiKeyDraft by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable {
                    config.onOpenSetup()
                    onToggleExpanded()
                }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (config.keyConfigured) {
                    "AI Verifier: ${config.selectedModel} (${config.keyMasked})"
                } else {
                    "AI Verifier: No key set (tap to setup)"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = if (config.keyConfigured) Color(0xFF69F0AE) else Color(0xFFFFD54F),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (expanded) "Hide" else "Setup",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF14181C).copy(alpha = 0.96f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    label = { Text("Gemini API key (Keystore AES-GCM)", color = Color.White.copy(alpha = 0.72f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gemini_api_key_input"),
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            config.onSaveApiKey(apiKeyDraft)
                            apiKeyDraft = ""
                        },
                        modifier = Modifier.height(48.dp).testTag("gemini_save_key_button"),
                    ) { Text("Save Key", maxLines = 1) }
                    OutlinedButton(
                        onClick = config.onTestKey,
                        modifier = Modifier.height(48.dp).testTag("gemini_test_key_button"),
                    ) { Text("Test Key", color = Color.White, maxLines = 1) }
                    OutlinedButton(
                        onClick = config.onRefreshModels,
                        modifier = Modifier.height(48.dp),
                    ) { Text("Models", color = Color.White, maxLines = 1) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Require Gemini AI verification",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = config.requireAiVerification,
                        onCheckedChange = config.onToggleRequireAi,
                        modifier = Modifier.testTag("gemini_require_ai_switch"),
                    )
                }
                if (config.availableModels.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        config.availableModels.forEach { modelId ->
                            val active = modelId == config.selectedModel
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.1f))
                                    .clickable { config.onSelectModel(modelId) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = modelId,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else Color.White,
                                )
                            }
                        }
                    }
                }
                if (config.statusMessage.isNotBlank()) {
                    Text(
                        text = config.statusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                }
            }
        }
    }
}

@Composable
internal fun CameraDiagDrawer(
    report: String,
    expanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    AnimatedVisibility(visible = expanded, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0E1216).copy(alpha = 0.94f))
                .border(0.75.dp, Color(0xFF64B5F6).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "CAMERA DIAGNOSTICS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HabitatMono,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color(0xFF64B5F6),
                )
                TextButton(
                    onClick = { copyTextToClipboard(context, "Camera diagnostics", report) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("camera_copy_diag_button"),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Color(0xFF64B5F6), modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy Diag", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64B5F6))
                }
            }
            Text(
                text = report,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = Color.White.copy(alpha = 0.86f),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            )
        }
    }
}

@Composable
internal fun CameraOutcomeCard(
    uiState: CameraProofUiState,
    onRetryAiCheck: () -> Unit,
    onRetake: () -> Unit,
    onDoneVerified: () -> Unit,
    onSavePending: ((String) -> Unit)?,
    onSubmitLocal: (() -> Unit)?,
    onRetryFromError: () -> Unit,
    onCopyError: (String) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
    fasterModelLabel: String? = null,
    onUseFasterModelAndRetry: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(Color(0xFF12161A).copy(alpha = 0.96f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (uiState) {
            is CameraProofUiState.ReviewReady -> {
                val kb = (uiState.photo.byteSize / 1024L).coerceAtLeast(1L)
                Text(
                    text = "Review Proof · ${uiState.photo.lensFacing.label} · ${uiState.photo.width}×${uiState.photo.height} · ${kb} KB",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
                Text(
                    text = "SHA-256: ${uiState.photo.sha256.take(24)}…",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onRetake,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("camera_retake_button"),
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retake", color = Color.White, maxLines = 1)
                    }
                    if (uiState.canVerifyAi) {
                        Button(
                            onClick = onRetryAiCheck,
                            modifier = Modifier.weight(1.4f).height(48.dp).testTag("camera_verify_ai_button"),
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Verify with AI", maxLines = 1)
                        }
                    } else if (onSubmitLocal != null) {
                        Button(
                            onClick = onSubmitLocal,
                            modifier = Modifier.weight(1.4f).height(48.dp).testTag("camera_submit_local_button"),
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Submit Proof", maxLines = 1)
                        }
                    }
                }
                if (!uiState.canVerifyAi && onSavePending != null) {
                    TextButton(
                        onClick = { onSavePending("Gemini API key not configured yet") },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("camera_save_pending_button"),
                    ) {
                        Text("Save as Pending AI Check (no reward yet)", color = Color(0xFFFFD54F))
                    }
                }
            }

            is CameraProofUiState.Verifying -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                    Column {
                        Text("Verifying photo proof…", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                        Text("Checking task evidence and live challenge.", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f))
                    }
                }
            }

            is CameraProofUiState.Verified -> {
                val confPct = (uiState.verdict.confidence * 100f).toInt()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Verified", tint = Color(0xFF69F0AE), modifier = Modifier.size(24.dp))
                    Text(
                        text = "AI Verified ($confPct%)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF69F0AE),
                    )
                }
                Text(
                    text = uiState.verdict.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                )
                Text(
                    text = uiState.rewardMessage,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFFFFD54F),
                )
                Button(
                    onClick = onDoneVerified,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("camera_done_verified_button"),
                ) {
                    Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            is CameraProofUiState.Rejected -> {
                val confPct = (uiState.verdict.confidence * 100f).toInt()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = "Rejected", tint = Color(0xFFFF5252), modifier = Modifier.size(24.dp))
                    Text(
                        text = "AI Rejected ($confPct%) · Zero reward",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFFFF8A80),
                    )
                }
                Text(
                    text = uiState.verdict.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                )
                if (uiState.verdict.retryTip.isNotBlank()) {
                    Text(
                        text = "Tip: ${uiState.verdict.retryTip}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFFD54F),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onRetake,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("camera_retake_button"),
                    ) {
                        Text("Retake", color = Color.White, maxLines = 1)
                    }
                    if (onSavePending != null) {
                        Button(
                            onClick = { onSavePending(uiState.verdict.reason) },
                            modifier = Modifier.weight(1.2f).height(48.dp).testTag("camera_save_pending_button"),
                        ) {
                            Text("Save as Pending", maxLines = 1)
                        }
                    }
                }
            }

            is CameraProofUiState.Error -> {
                var showDetails by remember(uiState.stage, uiState.technicalDetail) { mutableStateOf(false) }
                val errorBlob = "STAGE=${uiState.stage.label}\n${uiState.userMessage}\n${uiState.technicalDetail}"
                val headline = when {
                    uiState.isTimeout -> "Verification timed out"
                    uiState.stage == CameraErrorStage.VERIFY -> "Verification didn't finish"
                    else -> "Camera issue"
                }
                val bodyCopy = when {
                    uiState.isTimeout && uiState.recoverablePhoto != null ->
                        "Your photo is saved — retry without retaking."
                    uiState.stage == CameraErrorStage.VERIFY && uiState.recoverablePhoto != null ->
                        "Your photo is saved — retry without retaking."
                    else -> uiState.userMessage
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = headline,
                            tint = if (uiState.isTimeout) Color(0xFFFFD54F) else Color(0xFFFF8A80),
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = headline,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (uiState.isTimeout) Color(0xFFFFE082) else Color(0xFFFF8A80),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable { showDetails = !showDetails }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("camera_error_details_chip"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Details",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White.copy(alpha = 0.85f),
                        )
                        Icon(
                            imageVector = if (showDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showDetails) "Hide details" else "Show details",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Text(
                    text = bodyCopy,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.9f),
                )
                AnimatedVisibility(visible = showDetails) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Stage: ${uiState.stage.label}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                            color = Color.White.copy(alpha = 0.72f),
                        )
                        if (uiState.userMessage.isNotBlank() && uiState.userMessage != bodyCopy) {
                            Text(
                                text = uiState.userMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.82f),
                            )
                        }
                        if (uiState.technicalDetail.isNotBlank()) {
                            Text(
                                text = uiState.technicalDetail,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                                color = Color.White.copy(alpha = 0.68f),
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(
                            onClick = { onCopyError(errorBlob) },
                            modifier = Modifier.height(48.dp).testTag("camera_copy_error_button"),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Color(0xFF64B5F6), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy Diag", color = Color(0xFF64B5F6))
                        }
                    }
                }
                if (uiState.stage == CameraErrorStage.VERIFY &&
                    uiState.recoverablePhoto != null &&
                    uiState.isTimeout &&
                    onUseFasterModelAndRetry != null
                ) {
                    Button(
                        onClick = onUseFasterModelAndRetry,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("camera_faster_model_retry_button"),
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (!fasterModelLabel.isNullOrBlank()) {
                                "Use Faster Model ($fasterModelLabel) & Retry"
                            } else {
                                "Use Faster Model & Retry"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (uiState.stage == CameraErrorStage.VERIFY && uiState.recoverablePhoto != null) {
                        if (uiState.isTimeout && onUseFasterModelAndRetry != null) {
                            OutlinedButton(
                                onClick = onRetryAiCheck,
                                modifier = Modifier.weight(1.1f).height(48.dp).testTag("camera_retry_ai_button"),
                            ) {
                                Text("Retry AI Check", color = Color.White, maxLines = 1)
                            }
                        } else {
                            Button(
                                onClick = onRetryAiCheck,
                                modifier = Modifier.weight(1.2f).height(48.dp).testTag("camera_retry_ai_button"),
                            ) {
                                Text("Retry AI Check", maxLines = 1)
                            }
                        }
                    } else {
                        Button(
                            onClick = onRetryFromError,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("camera_retry_button"),
                        ) {
                            Text("Retry", maxLines = 1)
                        }
                    }
                    OutlinedButton(
                        onClick = onRetake,
                        modifier = Modifier.weight(0.9f).height(48.dp).testTag("camera_retake_button"),
                    ) {
                        Text("Retake", color = Color.White, maxLines = 1)
                    }
                }
                if (uiState.recoverablePhoto != null && onSavePending != null) {
                    TextButton(
                        onClick = { onSavePending(uiState.userMessage) },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("camera_save_pending_button"),
                    ) {
                        Text("Save as Pending", color = Color(0xFFFFD54F))
                    }
                }
            }

            is CameraProofUiState.NeedsPermission -> {
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("camera_grant_permission_button"),
                ) {
                    Text("Allow Camera Access")
                }
            }

            is CameraProofUiState.PermanentlyDenied -> {
                Button(
                    onClick = onOpenAppSettings,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("camera_open_settings_button"),
                ) {
                    Text("Open App Settings")
                }
            }

            else -> Unit
        }
    }
}

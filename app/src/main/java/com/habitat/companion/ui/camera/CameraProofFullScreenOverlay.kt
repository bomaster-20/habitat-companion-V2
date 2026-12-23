package com.habitat.companion.ui.camera

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.NoPhotography
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.habitat.companion.core.camera.CameraCaptureTrigger
import com.habitat.companion.core.camera.CameraFlashMode
import com.habitat.companion.core.camera.CameraLensFacing
import com.habitat.companion.core.camera.CameraProofSessionController
import com.habitat.companion.core.camera.CameraProofUiState
import com.habitat.companion.core.camera.CameraXViewfinderCapture
import com.habitat.companion.core.camera.CapturedProofPhoto
import com.habitat.companion.ui.state.ProofTargetOption
import com.habitat.companion.ui.theme.HabitatMono
import java.io.File

/**
 * True full-screen edge-to-edge Camera & Proof Capture overlay built on `Dialog`
 * (`usePlatformDefaultWidth = false, decorFitsSystemWindows = false`) — NOT `ModalBottomSheet`.
 *
 * Hosts all 14 [CameraProofUiState] states cleanly with upright `ImageBitmap` photo review,
 * preserved `lensFacing`, explicit error reporting, and collapsible corner Diagnostic Bar.
 */
@Composable
fun CameraProofFullScreenOverlay(
    sessionController: CameraProofSessionController,
    hasCameraHardware: Boolean,
    targetOptions: List<ProofTargetOption>,
    geminiConfig: CameraGeminiConfig?,
    onCreateOutputFile: () -> File?,
    onRawCaptured: (File, CameraLensFacing) -> Unit,
    onRunAiCheck: (CapturedProofPhoto) -> Unit,
    onSavePending: ((CapturedProofPhoto, String) -> Unit)?,
    onSubmitLocal: ((CapturedProofPhoto) -> Unit)?,
    onDoneVerified: () -> Unit,
    onSelectTarget: (ProofTargetOption) -> Unit,
    onDismiss: () -> Unit,
    useDialogWrapper: Boolean = true,
    fasterModelLabel: String? = null,
    onUseFasterModelAndRetry: ((CapturedProofPhoto) -> Unit)? = null,
) {
    val content: @Composable () -> Unit = {
        CameraProofOverlayContent(
            sessionController = sessionController,
            hasCameraHardware = hasCameraHardware,
            targetOptions = targetOptions,
            geminiConfig = geminiConfig,
            onCreateOutputFile = onCreateOutputFile,
            onRawCaptured = onRawCaptured,
            onRunAiCheck = onRunAiCheck,
            onSavePending = onSavePending,
            onSubmitLocal = onSubmitLocal,
            onDoneVerified = onDoneVerified,
            onSelectTarget = onSelectTarget,
            onDismiss = onDismiss,
            fasterModelLabel = fasterModelLabel,
            onUseFasterModelAndRetry = onUseFasterModelAndRetry,
        )
    }

    if (useDialogWrapper) {
        Dialog(
            onDismissRequest = {
                val state = sessionController.uiState.value
                if (state !is CameraProofUiState.Capturing && state !is CameraProofUiState.ProcessingPhoto) {
                    onDismiss()
                }
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
        ) {
            content()
        }
    } else {
        content()
    }
}

@Composable
private fun CameraProofOverlayContent(
    sessionController: CameraProofSessionController,
    hasCameraHardware: Boolean,
    targetOptions: List<ProofTargetOption>,
    geminiConfig: CameraGeminiConfig?,
    onCreateOutputFile: () -> File?,
    onRawCaptured: (File, CameraLensFacing) -> Unit,
    onRunAiCheck: (CapturedProofPhoto) -> Unit,
    onSavePending: ((CapturedProofPhoto, String) -> Unit)?,
    onSubmitLocal: ((CapturedProofPhoto) -> Unit)?,
    onDoneVerified: () -> Unit,
    onSelectTarget: (ProofTargetOption) -> Unit,
    onDismiss: () -> Unit,
    fasterModelLabel: String? = null,
    onUseFasterModelAndRetry: ((CapturedProofPhoto) -> Unit)? = null,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val uiState by sessionController.uiState.collectAsStateWithLifecycle()
    val meta by sessionController.meta.collectAsStateWithLifecycle()

    var captureTrigger by remember { mutableStateOf<CameraCaptureTrigger?>(null) }
    var diagExpanded by remember { mutableStateOf(false) }
    var geminiExpanded by remember { mutableStateOf(false) }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    BackHandler {
        if (uiState is CameraProofUiState.Capturing || uiState is CameraProofUiState.ProcessingPhoto) {
            return@BackHandler
        }
        onDismiss()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionRequestedOnce = true
        val permanentlyDenied = !granted &&
            activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
        sessionController.onPermissionEvaluated(
            hasHardware = hasCameraHardware,
            hasPermission = granted,
            permanentlyDenied = permanentlyDenied,
        )
    }

    val openAppSettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    val recheckPermission: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            sessionController.onPermissionEvaluated(
                hasHardware = hasCameraHardware,
                hasPermission = true,
                permanentlyDenied = false,
            )
        } else {
            val shouldExplain = activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
            if (permissionRequestedOnce && !shouldExplain) {
                sessionController.onPermissionEvaluated(
                    hasHardware = hasCameraHardware,
                    hasPermission = false,
                    permanentlyDenied = true,
                )
            } else {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    val activeReviewPhoto: CapturedProofPhoto? = when (val s = uiState) {
        is CameraProofUiState.ReviewReady -> s.photo
        is CameraProofUiState.Verifying -> s.photo
        is CameraProofUiState.Verified -> s.photo
        is CameraProofUiState.Rejected -> s.photo
        is CameraProofUiState.Error -> s.recoverablePhoto
        else -> null
    }

    val showLiveViewfinder = uiState is CameraProofUiState.Initializing ||
        uiState is CameraProofUiState.SwitchingLens ||
        uiState is CameraProofUiState.PreviewReady ||
        uiState is CameraProofUiState.Capturing ||
        uiState is CameraProofUiState.ProcessingPhoto

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("camera_fullscreen_overlay"),
    ) {
        // --- Layer 1: Live CameraX PreviewView OR Upright Review Photo OR State Surface ---
        when {
            activeReviewPhoto != null -> {
                CapturedPhotoReviewImage(
                    photo = activeReviewPhoto,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            showLiveViewfinder -> {
                CameraXViewfinderCapture(
                    sessionController = sessionController,
                    uiState = uiState,
                    sessionMeta = meta,
                    onCreateOutputFile = onCreateOutputFile,
                    onCaptured = onRawCaptured,
                    onTriggerReady = { trigger -> captureTrigger = trigger },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    when (val s = uiState) {
                        is CameraProofUiState.CheckingPermission -> {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                        is CameraProofUiState.NeedsPermission -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
                                Text("Camera Permission Needed", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = Color.White, textAlign = TextAlign.Center)
                                Text("Allow camera access to capture your local proof photo and compute its SHA-256 hash.", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.78f), textAlign = TextAlign.Center)
                            }
                        }
                        is CameraProofUiState.PermanentlyDenied -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.NoPhotography, contentDescription = null, tint = Color(0xFFFF8A80), modifier = Modifier.size(44.dp))
                                Text("Camera Permission Blocked", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = Color.White, textAlign = TextAlign.Center)
                                Text("Enable Camera permission in Android App Settings to continue.", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.78f), textAlign = TextAlign.Center)
                            }
                        }
                        is CameraProofUiState.NoCameraAvailable -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.NoPhotography, contentDescription = null, tint = Color(0xFFFFD54F), modifier = Modifier.size(44.dp))
                                Text("Camera Unavailable", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = Color.White, textAlign = TextAlign.Center)
                                Text(s.reason, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.78f), textAlign = TextAlign.Center)
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }

        // Translucent busy indicator over viewfinder while initializing/switching/capturing/processing
        if (uiState is CameraProofUiState.Initializing ||
            uiState is CameraProofUiState.SwitchingLens ||
            uiState is CameraProofUiState.Capturing ||
            uiState is CameraProofUiState.ProcessingPhoto
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = when (uiState) {
                            is CameraProofUiState.Initializing -> "Starting ${meta.lensFacing.label.lowercase()} camera…"
                            is CameraProofUiState.SwitchingLens -> "Switching camera…"
                            is CameraProofUiState.Capturing -> "Capturing…"
                            is CameraProofUiState.ProcessingPhoto -> "Processing photo…"
                            else -> ""
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                }
            }
        }

        // --- Layer 2: Top Controls (Close, Target Title, Privacy Badge, Diag Toggle, Switcher, Challenge, Gemini) ---
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onDismiss,
                    enabled = uiState !is CameraProofUiState.Capturing && uiState !is CameraProofUiState.ProcessingPhoto,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .testTag("camera_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close camera",
                        tint = Color.White,
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = meta.selectedTargetTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    CameraPrivacyBadge(geminiConfigured = geminiConfig?.keyConfigured == true)
                }

                IconButton(
                    onClick = { diagExpanded = !diagExpanded },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (diagExpanded) Color(0xFF1E3A5F).copy(alpha = 0.88f)
                            else Color.Black.copy(alpha = 0.55f),
                        )
                        .testTag("camera_diag_toggle_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BugReport,
                        contentDescription = "Toggle camera diagnostics",
                        tint = if (diagExpanded) Color(0xFF64B5F6) else Color.White,
                    )
                }
            }

            if (targetOptions.isNotEmpty() && showLiveViewfinder) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    targetOptions.forEach { option ->
                        val active = option.id == meta.selectedTargetId
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else Color.Black.copy(alpha = 0.55f),
                                )
                                .border(
                                    0.75.dp,
                                    if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.2f),
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable { onSelectTarget(option) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("camera_target_chip_${option.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (option.alreadyVerified) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Already verified",
                                    tint = if (active) MaterialTheme.colorScheme.onPrimary else Color(0xFF69F0AE),
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                            Text(
                                text = option.title,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (active) MaterialTheme.colorScheme.onPrimary else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Challenge bar stays visible during PreviewReady AND ReviewReady
            if (showLiveViewfinder || uiState is CameraProofUiState.ReviewReady) {
                val showFlipHint = uiState is CameraProofUiState.PreviewReady &&
                    meta.lensFacing == CameraLensFacing.BACK &&
                    meta.canFlip &&
                    isHandPoseChallenge(meta.challenge.prompt)
                CameraChallengeBar(
                    challenge = (uiState as? CameraProofUiState.ReviewReady)?.challenge ?: meta.challenge,
                    canReroll = uiState is CameraProofUiState.PreviewReady,
                    showFlipHint = showFlipHint,
                    onReroll = { sessionController.onRerollChallenge() },
                    onFlipHintClick = { sessionController.onFlipRequested() },
                )
            }

            if (geminiConfig != null && (showLiveViewfinder || uiState is CameraProofUiState.ReviewReady)) {
                CameraGeminiSetupDrawer(
                    config = geminiConfig,
                    expanded = geminiExpanded,
                    onToggleExpanded = { geminiExpanded = !geminiExpanded },
                )
            }

            CameraDiagDrawer(
                report = sessionController.formatDiagnosticsReport(),
                expanded = diagExpanded,
            )
        }

        // --- Layer 3: Bottom Shutter Bar OR Outcome/Error Card ---
        val bottomModifier = Modifier
            .fillMaxWidth()
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()

        if (showLiveViewfinder) {
            val preview = uiState as? CameraProofUiState.PreviewReady
            val isBusy = uiState !is CameraProofUiState.PreviewReady
            Row(
                modifier = bottomModifier
                    .background(Color.Black.copy(alpha = 0.58f))
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Flash cycle
                FilledTonalIconButton(
                    onClick = { sessionController.onFlashCycled() },
                    enabled = preview != null && preview.hasFlash,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.White.copy(alpha = 0.16f),
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("camera_flash_button"),
                ) {
                    val flashMode = preview?.flashMode ?: meta.flashMode
                    val icon = when (flashMode) {
                        CameraFlashMode.OFF -> Icons.Rounded.FlashOff
                        CameraFlashMode.AUTO -> Icons.Rounded.FlashAuto
                        CameraFlashMode.ON -> Icons.Rounded.FlashOn
                    }
                    Icon(icon, contentDescription = "Flash mode: ${flashMode.label}")
                }

                // Shutter button
                FilledTonalIconButton(
                    onClick = { captureTrigger?.capture() },
                    enabled = !isBusy && captureTrigger != null,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .size(72.dp)
                        .border(3.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                        .testTag("camera_shutter_button"),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(26.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = "Capture proof photo",
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }

                // Flip Rear / Front camera
                FilledTonalIconButton(
                    onClick = { sessionController.onFlipRequested() },
                    enabled = preview != null && preview.canFlip,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.White.copy(alpha = 0.16f),
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("camera_flip_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cameraswitch,
                        contentDescription = "Switch to ${meta.lensFacing.flipped().label} camera",
                    )
                }
            }
            // Subtle lens indicator tag anchored right above shutter bar
            Text(
                text = "${meta.lensFacing.label.uppercase()} CAMERA · ${meta.viewfinderMode.substringBefore(' ')}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = Color.White.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 104.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
                    .testTag("camera_lens_indicator"),
            )
        } else {
            Box(modifier = bottomModifier) {
                CameraOutcomeCard(
                    uiState = uiState,
                    onRetryAiCheck = {
                        val photo = activeReviewPhoto ?: return@CameraOutcomeCard
                        onRunAiCheck(photo)
                    },
                    onRetake = { sessionController.onRetake() },
                    onDoneVerified = onDoneVerified,
                    onSavePending = onSavePending?.let { cb ->
                        { reason ->
                            val photo = activeReviewPhoto
                            if (photo != null) cb(photo, reason)
                        }
                    },
                    onSubmitLocal = onSubmitLocal?.let { cb ->
                        {
                            val photo = activeReviewPhoto
                            if (photo != null) cb(photo)
                        }
                    },
                    onRetryFromError = { sessionController.onRetryFromError() },
                    onCopyError = { err -> copyTextToClipboard(context, "Camera error", err) },
                    onRequestPermission = recheckPermission,
                    onOpenAppSettings = openAppSettings,
                    fasterModelLabel = fasterModelLabel,
                    onUseFasterModelAndRetry = onUseFasterModelAndRetry?.let { cb ->
                        {
                            val photo = activeReviewPhoto
                            if (photo != null) cb(photo)
                        }
                    },
                )
            }
        }
    }
}

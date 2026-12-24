package com.habitat.companion.feature.proofs.camera

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.Surface
import android.view.ViewGroup
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.habitat.companion.core.diag.HabitatDiag
import kotlinx.coroutines.delay
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Controller handle exposed by [CameraXViewfinderCapture] so the full-screen overlay's
 * shutter button can trigger `takePicture` without holding CameraX internals in UI state.
 */
class CameraCaptureTrigger internal constructor(
    private val action: () -> Unit,
) {
    fun capture() = action()
}

internal fun CameraLensFacing.toSelector(): CameraSelector = when (this) {
    CameraLensFacing.BACK -> CameraSelector.DEFAULT_BACK_CAMERA
    CameraLensFacing.FRONT -> CameraSelector.DEFAULT_FRONT_CAMERA
}

internal fun CameraFlashMode.toCameraXFlash(): Int = when (this) {
    CameraFlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
    CameraFlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
    CameraFlashMode.ON -> ImageCapture.FLASH_MODE_ON
}

/**
 * Official CameraX 1.7.0 capture host built on `PreviewView` with:
 * - `ImplementationMode.COMPATIBLE` + `ScaleType.FILL_CENTER` (eliminates S21 FE SurfaceView blanking)
 * - Single `UseCaseGroup` binding `Preview` + `ImageCapture` (4:3 fallback auto, display targetRotation, ViewPort)
 * - External [CameraProofSessionController] ownership of `lensFacing`, `flashMode`, `zoomRatio`, and lifecycle
 * - Strict `sessionId` + `bindGeneration` + `isDisposed` guards on every async callback
 * - Dedicated single-thread IO executor for `imageCapture.takePicture` shut down on dispose
 * - Tap-to-focus metering reticle + clamped/throttled pinch-to-zoom
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun CameraXViewfinderCapture(
    sessionController: CameraProofSessionController,
    uiState: CameraProofUiState,
    sessionMeta: CameraSessionMeta,
    onCreateOutputFile: () -> File?,
    onCaptured: (File, CameraLensFacing) -> Unit,
    onTriggerReady: (CameraCaptureTrigger?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val primary = MaterialTheme.colorScheme.primary

    val currentCreateFile by rememberUpdatedState(onCreateOutputFile)
    val currentOnCaptured by rememberUpdatedState(onCaptured)
    val currentOnTriggerReady by rememberUpdatedState(onTriggerReady)

    var isDisposed by remember { mutableStateOf(false) }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var focusReticleToken by remember { mutableIntStateOf(0) }
    var shutterFlashVisible by remember { mutableStateOf(false) }

    val ioExecutor = remember { Executors.newSingleThreadExecutor() }

    val shutterFlashAlpha by animateFloatAsState(
        targetValue = if (shutterFlashVisible) 0.72f else 0f,
        animationSpec = tween(durationMillis = if (shutterFlashVisible) 55 else 180),
        label = "shutterFlashAlpha",
    )

    LaunchedEffect(focusReticleToken) {
        if (focusReticleToken > 0) {
            delay(1200L)
            focusPoint = null
        }
    }

    LaunchedEffect(shutterFlashVisible) {
        if (shutterFlashVisible) {
            delay(75L)
            shutterFlashVisible = false
        }
    }

    // Track host lifecycle state in diagnostics bar
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            sessionController.onLifecycleState(event.name)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        sessionController.onLifecycleState(lifecycleOwner.lifecycle.currentState.name)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Keep flash mode synchronized without rebinding CameraX
    LaunchedEffect(sessionMeta.flashMode, sessionMeta.hasFlash, imageCapture) {
        val capture = imageCapture ?: return@LaunchedEffect
        capture.flashMode = if (sessionMeta.hasFlash) {
            sessionMeta.flashMode.toCameraXFlash()
        } else {
            ImageCapture.FLASH_MODE_OFF
        }
    }

    val shouldBind = uiState is CameraProofUiState.Initializing ||
        uiState is CameraProofUiState.SwitchingLens ||
        uiState is CameraProofUiState.PreviewReady

    val requestedLens = when (uiState) {
        is CameraProofUiState.Initializing -> uiState.lensFacing
        is CameraProofUiState.SwitchingLens -> uiState.targetLens
        is CameraProofUiState.PreviewReady -> uiState.lensFacing
        else -> sessionMeta.lensFacing
    }

    // Bind strictly when preview should be active and PreviewView exists; never rebind on unrelated state changes
    LaunchedEffect(sessionMeta.sessionId, requestedLens, previewViewRef, shouldBind) {
        val previewView = previewViewRef ?: return@LaunchedEffect
        if (!shouldBind || isDisposed) return@LaunchedEffect
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED)) return@LaunchedEffect

        // Skip rebinding if already PreviewReady on the exact same lens and active cameraRef
        if (uiState is CameraProofUiState.PreviewReady &&
            cameraRef != null &&
            imageCapture != null &&
            uiState.lensFacing == requestedLens
        ) {
            return@LaunchedEffect
        }

        val sessionId = sessionMeta.sessionId
        val bindGen = sessionController.nextBindGeneration(sessionId) ?: return@LaunchedEffect
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val providerFuture = ProcessCameraProvider.getInstance(context)

        providerFuture.addListener(
            {
                try {
                    val provider = providerFuture.get()
                    if (isDisposed || !sessionController.isCallbackValid(sessionId, bindGen)) {
                        HabitatDiag.log("CAMERA", "discarded stale provider callback s=$sessionId g=$bindGen")
                        return@addListener
                    }
                    cameraProviderRef = provider

                    val hasBack = provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                    val hasFront = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                    if (!hasBack && !hasFront) {
                        sessionController.onBindError(
                            sessionId = sessionId,
                            bindGeneration = bindGen,
                            userMessage = "No usable rear or front camera was found on this device.",
                            technicalDetail = "hasBack=false hasFront=false",
                        )
                        return@addListener
                    }

                    val actualLens = when {
                        requestedLens == CameraLensFacing.FRONT && hasFront -> CameraLensFacing.FRONT
                        requestedLens == CameraLensFacing.BACK && hasBack -> CameraLensFacing.BACK
                        hasBack -> CameraLensFacing.BACK
                        else -> CameraLensFacing.FRONT
                    }
                    val targetSelector = actualLens.toSelector()
                    val rotation = previewView.display?.rotation ?: Surface.ROTATION_0
                    val ratio4x3 = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .build()

                    val preview = Preview.Builder()
                        .setResolutionSelector(ratio4x3)
                        .setTargetRotation(rotation)
                        .build()
                        .also { it.surfaceProvider = previewView.surfaceProvider }

                    val initialFlash = if (actualLens == CameraLensFacing.FRONT) {
                        ImageCapture.FLASH_MODE_OFF
                    } else {
                        sessionMeta.flashMode.toCameraXFlash()
                    }
                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setResolutionSelector(ratio4x3)
                        .setTargetRotation(rotation)
                        .setFlashMode(initialFlash)
                        .build()

                    val groupBuilder = UseCaseGroup.Builder()
                        .addUseCase(preview)
                        .addUseCase(capture)
                    previewView.viewPort?.let { groupBuilder.setViewPort(it) }

                    provider.unbindAll()
                    val boundCamera = provider.bindToLifecycle(
                        lifecycleOwner,
                        targetSelector,
                        groupBuilder.build(),
                    )
                    if (isDisposed || !sessionController.isCallbackValid(sessionId, bindGen)) {
                        runCatching { provider.unbindAll() }
                        return@addListener
                    }

                    cameraRef = boundCamera
                    imageCapture = capture
                    val hasFlash = boundCamera.cameraInfo.hasFlashUnit()
                    if (!hasFlash) {
                        capture.flashMode = ImageCapture.FLASH_MODE_OFF
                    }
                    val zoomState = boundCamera.cameraInfo.zoomState.value
                    val minZoom = zoomState?.minZoomRatio ?: 1f
                    val maxZoom = (zoomState?.maxZoomRatio ?: 1f).coerceAtLeast(minZoom)
                    runCatching { boundCamera.cameraControl.setZoomRatio(1f.coerceIn(minZoom, maxZoom)) }

                    sessionController.onCameraBound(
                        sessionId = sessionId,
                        bindGeneration = bindGen,
                        actualLens = actualLens,
                        hasFlash = hasFlash,
                        canFlip = hasBack && hasFront,
                        minZoom = minZoom,
                        maxZoom = maxZoom,
                    )
                } catch (t: Throwable) {
                    val detail = "${t.javaClass.simpleName}: ${t.message}"
                    HabitatDiag.log("CAMERA", "bind failed: $detail")
                    if (!isDisposed) {
                        cameraRef = null
                        imageCapture = null
                        sessionController.onBindError(
                            sessionId = sessionId,
                            bindGeneration = bindGen,
                            userMessage = "Could not start the ${requestedLens.label.lowercase()} camera.",
                            technicalDetail = detail,
                        )
                    }
                }
            },
            mainExecutor,
        )
    }

    // Wire shutter trigger callback cleanly whenever cameraRef/imageCapture/sessionId change
    LaunchedEffect(cameraRef, imageCapture, previewViewRef, sessionMeta.sessionId) {
        val capture = imageCapture
        if (capture == null || cameraRef == null) {
            currentOnTriggerReady(null)
            return@LaunchedEffect
        }
        val boundSessionId = sessionMeta.sessionId
        val trigger = CameraCaptureTrigger {
            if (isDisposed || !sessionController.isCallbackValid(boundSessionId)) return@CameraCaptureTrigger
            val frozenLens = sessionController.meta.value.lensFacing
            val activeCapture = imageCapture
            if (activeCapture == null) {
                sessionController.onCaptureError(
                    sessionId = boundSessionId,
                    userMessage = "Camera is still initializing. Please try again.",
                    technicalDetail = "imageCapture=null",
                )
                return@CameraCaptureTrigger
            }
            if (!sessionController.onCaptureStarted()) return@CameraCaptureTrigger

            val outputFile = currentCreateFile()
            if (outputFile == null) {
                sessionController.onCaptureError(
                    sessionId = boundSessionId,
                    userMessage = "Unable to allocate temporary file for proof photo.",
                    technicalDetail = "createTempCaptureFile returned null",
                )
                return@CameraCaptureTrigger
            }

            try {
                val rotation = previewViewRef?.display?.rotation ?: Surface.ROTATION_0
                activeCapture.targetRotation = rotation
                shutterFlashVisible = true
                val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()
                val mainExecutor = ContextCompat.getMainExecutor(context)
                activeCapture.takePicture(
                    outputOptions,
                    ioExecutor,
                    object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                            mainExecutor.execute {
                                if (isDisposed || !sessionController.isCallbackValid(boundSessionId)) {
                                    outputFile.delete()
                                    return@execute
                                }
                                if (sessionController.onRawCaptureSucceeded(boundSessionId)) {
                                    currentOnCaptured(outputFile, frozenLens)
                                } else {
                                    outputFile.delete()
                                }
                            }
                        }

                        override fun onError(exception: ImageCaptureException) {
                            val detail = "code=${exception.imageCaptureError}: ${exception.message}"
                            HabitatDiag.log("CAMERA", "takePicture error: $detail")
                            outputFile.delete()
                            mainExecutor.execute {
                                if (!isDisposed && sessionController.isCallbackValid(boundSessionId)) {
                                    sessionController.onCaptureError(
                                        sessionId = boundSessionId,
                                        userMessage = "Photo capture failed: ${exception.message ?: "camera error"}",
                                        technicalDetail = detail,
                                    )
                                }
                            }
                        }
                    },
                )
            } catch (t: Throwable) {
                outputFile.delete()
                val detail = "${t.javaClass.simpleName}: ${t.message}"
                HabitatDiag.log("CAMERA", "triggerCapture exception: $detail")
                if (!isDisposed && sessionController.isCallbackValid(boundSessionId)) {
                    sessionController.onCaptureError(
                        sessionId = boundSessionId,
                        userMessage = "Shutter failed: ${t.message ?: t.javaClass.simpleName}",
                        technicalDetail = detail,
                    )
                }
            }
        }
        currentOnTriggerReady(trigger)
    }

    DisposableEffect(Unit) {
        isDisposed = false
        onDispose {
            isDisposed = true
            currentOnTriggerReady(null)
            runCatching { cameraProviderRef?.unbindAll() }
            cameraProviderRef = null
            cameraRef = null
            imageCapture = null
            previewViewRef = null
            ioExecutor.shutdownNow()
        }
    }

    Box(modifier = modifier.background(Color.Black)) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .testTag("camera_preview_view"),
            factory = { ctx ->
                PreviewView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    // COMPATIBLE uses TextureView under the hood — fixes S21 FE SurfaceView blanking inside Dialogs/overlays
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    previewViewRef = this

                    val scaleDetector = ScaleGestureDetector(
                        ctx,
                        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                            override fun onScale(detector: ScaleGestureDetector): Boolean {
                                val cam = cameraRef ?: return false
                                if (isDisposed) return false
                                val zs = cam.cameraInfo.zoomState.value ?: return false
                                val next = (zs.zoomRatio * detector.scaleFactor)
                                    .coerceIn(zs.minZoomRatio, zs.maxZoomRatio)
                                runCatching { cam.cameraControl.setZoomRatio(next) }
                                sessionController.onZoomChanged(next)
                                return true
                            }
                        },
                    )

                    setOnTouchListener { v, event ->
                        scaleDetector.onTouchEvent(event)
                        if (event.action == MotionEvent.ACTION_UP && !scaleDetector.isInProgress) {
                            val cam = cameraRef
                            if (cam != null && !isDisposed) {
                                val point = meteringPointFactory.createPoint(event.x, event.y)
                                val action = FocusMeteringAction.Builder(point)
                                    .setAutoCancelDuration(2L, TimeUnit.SECONDS)
                                    .build()
                                runCatching { cam.cameraControl.startFocusAndMetering(action) }
                                focusPoint = Offset(event.x, event.y)
                                focusReticleToken += 1
                            }
                            v.performClick()
                        }
                        true
                    }
                }
            },
            update = { pv ->
                if (previewViewRef !== pv) {
                    previewViewRef = pv
                }
            },
        )

        val activeFocus = focusPoint
        if (activeFocus != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = primary.copy(alpha = 0.92f),
                    radius = 28.dp.toPx(),
                    center = activeFocus,
                    style = Stroke(width = 2.dp.toPx()),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.9f),
                    radius = 3.dp.toPx(),
                    center = activeFocus,
                )
            }
        }

        if (shutterFlashAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = shutterFlashAlpha)),
            )
        }

        if (uiState is CameraProofUiState.PreviewReady && uiState.zoomRatio > 1.05f) {
            Text(
                text = String.format("%.1f×", uiState.zoomRatio),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.58f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

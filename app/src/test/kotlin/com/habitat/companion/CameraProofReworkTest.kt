package com.habitat.companion

import android.media.ExifInterface
import com.habitat.companion.core.camera.CameraErrorStage
import com.habitat.companion.core.camera.CameraLensFacing
import com.habitat.companion.core.camera.CameraProofSessionController
import com.habitat.companion.core.camera.CameraProofUiState
import com.habitat.companion.core.camera.CapturedProofPhoto
import com.habitat.companion.core.camera.ProofFileStore
import com.habitat.companion.core.curbox.CurboxContract
import com.habitat.companion.core.curbox.CurboxUnlockConditionActivity
import com.habitat.companion.data.GeminiProofVerifier
import com.habitat.companion.plugins.ProofPluginResult
import com.habitat.companion.plugins.mapGeminiVerdictToPluginResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class CameraProofReworkTest {

    private fun fakePhoto(lens: CameraLensFacing = CameraLensFacing.FRONT): CapturedProofPhoto =
        CapturedProofPhoto(
            filePath = "/tmp/proof_deadbeef.jpg",
            sha256 = "a".repeat(64),
            byteSize = 48_000L,
            width = 1200,
            height = 1600,
            rotationDegrees = 90,
            capturedAtMs = 1_700_000_000_000L,
            lensFacing = lens,
        )

    @Test
    fun fullHappyPathTransitionsCleanly() {
        val logs = mutableListOf<String>()
        val fsm = CameraProofSessionController(diagLogger = { logs.add(it) })

        fsm.openSession(
            targetId = "task_1",
            targetTitle = "Read Chapter 3",
            hasHardware = true,
            hasPermission = false,
            permanentlyDenied = false,
        )
        assertTrue(fsm.uiState.value is CameraProofUiState.NeedsPermission)

        fsm.onPermissionEvaluated(hasHardware = true, hasPermission = true, permanentlyDenied = false)
        assertEquals(CameraProofUiState.Initializing(CameraLensFacing.BACK), fsm.uiState.value)

        val sid = fsm.meta.value.sessionId
        val gen = fsm.nextBindGeneration(sid)
        assertNotNull(gen)
        assertTrue(fsm.onCameraBound(sid, gen ?: -1, CameraLensFacing.BACK, hasFlash = true, canFlip = true, minZoom = 1f, maxZoom = 4f))
        assertTrue(fsm.uiState.value is CameraProofUiState.PreviewReady)

        assertTrue(fsm.onCaptureStarted())
        assertEquals(CameraProofUiState.Capturing(CameraLensFacing.BACK), fsm.uiState.value)

        assertTrue(fsm.onRawCaptureSucceeded(sid))
        assertEquals(CameraProofUiState.ProcessingPhoto(CameraLensFacing.BACK), fsm.uiState.value)

        val photo = fakePhoto(CameraLensFacing.BACK)
        assertTrue(fsm.onPhotoProcessed(sid, photo, canVerifyAi = true, privacyBadge = "AI Check via your Gemini key"))
        assertTrue(fsm.uiState.value is CameraProofUiState.ReviewReady)

        assertNotNull(fsm.onStartVerify())
        assertTrue(fsm.uiState.value is CameraProofUiState.Verifying)

        val verdict = ProofPluginResult.Verified("gemini-2.5-flash", 0.94f, "Clear proof", "{}")
        assertTrue(fsm.onVerifyResult(sid, photo, verdict, "+15 gold"))
        val verified = fsm.uiState.value as CameraProofUiState.Verified
        assertEquals(0.94f, verified.verdict.confidence, 0.001f)
        assertEquals("+15 gold", verified.rewardMessage)
    }

    @Test
    fun s21FeRegressionFrontLensPersistsAcrossCaptureReviewRejectAndRetake() {
        val fsm = CameraProofSessionController(diagLogger = {})
        fsm.openSession("t1", "Study", hasHardware = true, hasPermission = true, permanentlyDenied = false)
        val sid = fsm.meta.value.sessionId
        val g1 = fsm.nextBindGeneration(sid) ?: error("expected gen")
        assertTrue(fsm.onCameraBound(sid, g1, CameraLensFacing.BACK, true, true, 1f, 5f))

        // Flip to FRONT camera
        fsm.onFlipRequested()
        assertEquals(CameraProofUiState.SwitchingLens(CameraLensFacing.FRONT), fsm.uiState.value)
        assertEquals(CameraLensFacing.FRONT, fsm.meta.value.lensFacing)

        val g2 = fsm.nextBindGeneration(sid) ?: error("expected gen2")
        assertTrue(fsm.onCameraBound(sid, g2, CameraLensFacing.FRONT, false, true, 1f, 2f))
        assertEquals(CameraLensFacing.FRONT, (fsm.uiState.value as CameraProofUiState.PreviewReady).lensFacing)

        // Capture -> Processing -> Review -> Verify -> Reject -> Retake
        assertTrue(fsm.onCaptureStarted())
        assertEquals(CameraLensFacing.FRONT, (fsm.uiState.value as CameraProofUiState.Capturing).lensFacing)

        assertTrue(fsm.onRawCaptureSucceeded(sid))
        assertEquals(CameraLensFacing.FRONT, (fsm.uiState.value as CameraProofUiState.ProcessingPhoto).lensFacing)

        val frontPhoto = fakePhoto(CameraLensFacing.FRONT)
        assertTrue(fsm.onPhotoProcessed(sid, frontPhoto, canVerifyAi = true, privacyBadge = "AI"))
        assertEquals(CameraLensFacing.FRONT, (fsm.meta.value.lensFacing))

        assertNotNull(fsm.onStartVerify())
        val rejected = ProofPluginResult.Rejected("gemini-2.5-flash", 0.25f, "Too dark", "Use more light", "{}")
        assertTrue(fsm.onVerifyResult(sid, frontPhoto, rejected))
        assertTrue(fsm.uiState.value is CameraProofUiState.Rejected)
        assertEquals(CameraLensFacing.FRONT, fsm.meta.value.lensFacing)

        // Retake MUST stay on FRONT, never reset to BACK!
        fsm.onRetake()
        assertEquals(CameraProofUiState.Initializing(CameraLensFacing.FRONT), fsm.uiState.value)
        assertEquals(CameraLensFacing.FRONT, fsm.meta.value.lensFacing)
    }

    @Test
    fun allErrorStagesEmitExplicitErrorAndVerifyPreservesRecoverablePhoto() {
        val fsm = CameraProofSessionController(diagLogger = {})
        fsm.openSession("t1", "Desk", hasHardware = true, hasPermission = true, permanentlyDenied = false)
        val sid = fsm.meta.value.sessionId
        val gen = fsm.nextBindGeneration(sid) ?: error("expected gen")

        fsm.onBindError(sid, gen, "Bind failed", "CameraUnavailableException")
        assertEquals(CameraErrorStage.BIND, (fsm.uiState.value as CameraProofUiState.Error).stage)

        fsm.onCaptureError(sid, "Capture failed", "ERROR_CAPTURE_FAILED")
        assertEquals(CameraErrorStage.CAPTURE, (fsm.uiState.value as CameraProofUiState.Error).stage)

        fsm.onPhotoProcessFailed(sid, CameraErrorStage.DECODE, "Bad JPEG", "bounds=0x0")
        assertEquals(CameraErrorStage.DECODE, (fsm.uiState.value as CameraProofUiState.Error).stage)

        fsm.onPhotoProcessFailed(sid, CameraErrorStage.STORAGE, "Disk full", "ENOSPC")
        assertEquals(CameraErrorStage.STORAGE, (fsm.uiState.value as CameraProofUiState.Error).stage)

        val photo = fakePhoto(CameraLensFacing.FRONT)
        fsm.onVerifyResult(sid, photo, ProofPluginResult.PendingOrError("HTTP 503", needsApiKey = false, httpStatus = 503))
        val verifyErr = fsm.uiState.value as CameraProofUiState.Error
        assertEquals(CameraErrorStage.VERIFY, verifyErr.stage)
        assertEquals(photo, verifyErr.recoverablePhoto)

        // Retry from VERIFY error restores ReviewReady with the same photo (no recapture!)
        fsm.onRetryFromError()
        val restored = fsm.uiState.value as CameraProofUiState.ReviewReady
        assertEquals(photo, restored.photo)
    }

    @Test
    fun staleCallbacksAndDisposedSessionsAreIgnored() {
        val fsm = CameraProofSessionController(diagLogger = {})
        fsm.openSession("t1", "Task", hasHardware = true, hasPermission = true, permanentlyDenied = false)
        val sid1 = fsm.meta.value.sessionId
        val g1 = fsm.nextBindGeneration(sid1) ?: error("g1")
        val g2 = fsm.nextBindGeneration(sid1) ?: error("g2")

        // Old bind generation ignored
        assertFalse(fsm.onCameraBound(sid1, g1, CameraLensFacing.BACK, true, true, 1f, 3f))
        assertTrue(fsm.onCameraBound(sid1, g2, CameraLensFacing.BACK, true, true, 1f, 3f))

        // Open new session -> old session callbacks ignored
        fsm.openSession("t2", "Task 2", hasHardware = true, hasPermission = true, permanentlyDenied = false)
        val sid2 = fsm.meta.value.sessionId
        assertFalse(fsm.onRawCaptureSucceeded(sid1))
        assertFalse(fsm.onPhotoProcessed(sid1, fakePhoto(), true, "AI"))

        // Dispose -> all callbacks ignored
        fsm.dispose()
        assertFalse(fsm.isCallbackValid(sid2))
        assertFalse(fsm.onPhotoProcessed(sid2, fakePhoto(), true, "AI"))
    }

    @Test
    fun proofFileStoreReaperPreservesActiveFilesAndDeletesStaleOrphans() {
        val tmpDir = Files.createTempDirectory("proof_reap_test").toFile()
        try {
            val now = 10_000_000_000L
            val activeFile = File(tmpDir, "capture_pending_active.jpg").apply {
                writeBytes(byteArrayOf(1, 2, 3))
                setLastModified(now - 5_000L)
            }
            val staleFile = File(tmpDir, "capture_pending_old.jpg").apply {
                writeBytes(byteArrayOf(4, 5, 6))
                setLastModified(now - ProofFileStore.STALE_TEMP_MAX_AGE_MS - 1_000L)
            }
            val staleTmp = File(tmpDir, "stage_old.tmp").apply {
                writeBytes(byteArrayOf(7, 8, 9))
                setLastModified(now - ProofFileStore.STALE_TEMP_MAX_AGE_MS - 60_000L)
            }
            val canonicalFile = File(tmpDir, "proof_${"b".repeat(64)}.jpg").apply {
                writeBytes(byteArrayOf(10))
                setLastModified(now - ProofFileStore.STALE_TEMP_MAX_AGE_MS - 60_000L)
            }

            val removed = ProofFileStore.reapStaleTempFiles(tmpDir, nowMs = now)
            assertEquals(2, removed)
            assertTrue(activeFile.exists())
            assertFalse(staleFile.exists())
            assertFalse(staleTmp.exists())
            assertTrue(canonicalFile.exists())
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun exifTransformHandlesRotationsAndFrontCameraFlips() {
        val rot90 = ProofFileStore.computeExifTransform(ExifInterface.ORIENTATION_ROTATE_90)
        assertEquals(90f, rot90.rotateDegrees, 0.01f)
        assertFalse(rot90.flipHorizontal)

        val flipH = ProofFileStore.computeExifTransform(ExifInterface.ORIENTATION_FLIP_HORIZONTAL)
        assertEquals(0f, flipH.rotateDegrees, 0.01f)
        assertTrue(flipH.flipHorizontal)

        val transpose = ProofFileStore.computeExifTransform(ExifInterface.ORIENTATION_TRANSPOSE)
        assertEquals(90f, transpose.rotateDegrees, 0.01f)
        assertTrue(transpose.flipHorizontal)

        val transverse = ProofFileStore.computeExifTransform(ExifInterface.ORIENTATION_TRANSVERSE)
        assertEquals(270f, transverse.rotateDegrees, 0.01f)
        assertTrue(transverse.flipHorizontal)
    }

    @Test
    fun fingerCountRegexReturnsNullForNonNumericPosesAndExactCountForNumeric() {
        // Non-numeric poses MUST return null
        assertNull(GeminiProofVerifier.extractExpectedFingerCount("Give a thumbs-up next to your open notes."))
        assertNull(GeminiProofVerifier.extractExpectedFingerCount("Hold your fist beside your completed page."))
        assertNull(GeminiProofVerifier.extractExpectedFingerCount("Hold up an OK hand sign beside your workspace."))
        assertNull(GeminiProofVerifier.extractExpectedFingerCount("Show a flat hand angled next to your study surface."))
        assertNull(GeminiProofVerifier.extractExpectedFingerCount("Show two fingers crossed next to your notes."))
        assertNull(GeminiProofVerifier.extractExpectedFingerCount("Show a peace sign beside your desk."))

        // Numeric prompts MUST extract exact finger count
        assertEquals(3, GeminiProofVerifier.extractExpectedFingerCount("Hold up 3 fingers beside your completed work."))
        assertEquals(2, GeminiProofVerifier.extractExpectedFingerCount("Hold up 2 fingers in a peace sign."))
        assertEquals(1, GeminiProofVerifier.extractExpectedFingerCount("Show 1 raised index finger beside your workspace."))
        assertEquals(5, GeminiProofVerifier.extractExpectedFingerCount("Hold up an open palm (5 fingers) above your desk."))
        assertEquals(4, GeminiProofVerifier.extractExpectedFingerCount("Hold up 4 fingers in front of your study area."))
    }

    @Test
    fun curboxUnlockAndPluginFailClosed() {
        val noKey = GeminiProofVerifier.Verdict.RetryableError("Missing API key", needsApiKey = true)
        val curboxResult = mapGeminiVerdictToPluginResult(noKey, failClosedWithoutKey = true)
        assertTrue(curboxResult is ProofPluginResult.Rejected)

        val valid = CurboxUnlockConditionActivity.validateUnlockRequest(
            action = CurboxContract.ACTION_CHECK_UNLOCK_CONDITION,
            callingPackage = "neth.iecal.curbox",
            expectedCaller = "neth.iecal.curbox",
            conditionId = CurboxContract.HABITAT_CONDITION_ID,
            requestId = "req_123",
        )
        assertTrue(valid is CurboxUnlockConditionActivity.UnlockRequestValidation.Valid)

        val wrongCaller = CurboxUnlockConditionActivity.validateUnlockRequest(
            action = CurboxContract.ACTION_CHECK_UNLOCK_CONDITION,
            callingPackage = "com.evil.app",
            expectedCaller = "neth.iecal.curbox",
            conditionId = CurboxContract.HABITAT_CONDITION_ID,
            requestId = "req_123",
        )
        assertTrue(wrongCaller is CurboxUnlockConditionActivity.UnlockRequestValidation.Invalid)

        val emptyReqId = CurboxUnlockConditionActivity.validateUnlockRequest(
            action = CurboxContract.ACTION_CHECK_UNLOCK_CONDITION,
            callingPackage = "neth.iecal.curbox",
            expectedCaller = "neth.iecal.curbox",
            conditionId = CurboxContract.HABITAT_CONDITION_ID,
            requestId = "",
        )
        assertTrue(emptyReqId is CurboxUnlockConditionActivity.UnlockRequestValidation.Invalid)
    }
}

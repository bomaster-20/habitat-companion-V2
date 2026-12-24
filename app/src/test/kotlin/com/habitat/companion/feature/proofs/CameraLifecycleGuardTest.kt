package com.habitat.companion.feature.proofs

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CameraLifecycleGuardTest {

    private fun readProjectFile(relPath: String): String {
        val candidates = listOf(File(relPath), File("../$relPath"))
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relPath from cwd=${File(".").absolutePath}")
    }

    @Test
    fun cameraProofSheetGuardsBindCallbacksAndDisposesReferences() {
        val captureSrc = readProjectFile("app/src/main/java/com/habitat/companion/feature/proofs/camera/CameraXViewfinderCapture.kt")
        val overlaySrc = readProjectFile("app/src/main/java/com/habitat/companion/feature/proofs/camera/CameraProofFullScreenOverlay.kt")
        val sheetSrc = readProjectFile("app/src/main/java/com/habitat/companion/feature/proofs/CameraProofSheet.kt")
        assertTrue("Expected CameraProofFullScreenOverlay in CameraProofSheet", sheetSrc.contains("CameraProofFullScreenOverlay("))
        assertTrue("Expected CameraXViewfinderCapture in CameraProofFullScreenOverlay", overlaySrc.contains("CameraXViewfinderCapture("))
        assertTrue("Expected PreviewView COMPATIBLE mode", captureSrc.contains("ImplementationMode.COMPATIBLE"))
        assertTrue("Expected isDisposed + isCallbackValid guard after providerFuture.get()", captureSrc.contains("isDisposed || !sessionController.isCallbackValid("))
        assertTrue("Expected previewViewRef cleanup", captureSrc.contains("previewViewRef = null"))
        assertTrue("Expected cameraProviderRef cleanup", captureSrc.contains("cameraProviderRef = null"))
        assertTrue("Expected cameraRef cleanup", captureSrc.contains("cameraRef = null"))
        assertTrue("Expected imageCapture cleanup", captureSrc.contains("imageCapture = null"))
        assertTrue("Expected ioExecutor shutdown on dispose", captureSrc.contains("ioExecutor.shutdownNow()"))
    }

    @Test
    fun focusFgsRoutesStopToConfirmationAndStopsSelfWhenIdle() {
        val src = readProjectFile("app/src/main/java/com/habitat/companion/core/runtime/FocusSessionForegroundService.kt")
        assertTrue("Expected EXTRA_OPEN_FORFEIT_CONFIRM", src.contains("EXTRA_OPEN_FORFEIT_CONFIRM"))
        assertTrue("Expected PendingIntent.getActivity for Stop confirmation", src.contains("PendingIntent.getActivity("))
        assertTrue("Expected stopSelf() when idle", src.contains("stopSelf()"))
        assertTrue("Expected ForegroundServiceStartNotAllowedException catch", src.contains("ForegroundServiceStartNotAllowedException"))
        assertFalse("Notification Stop must not bypass confirmation", src.contains("addAction(0, \"Stop\", stopIntent)"))
    }
}

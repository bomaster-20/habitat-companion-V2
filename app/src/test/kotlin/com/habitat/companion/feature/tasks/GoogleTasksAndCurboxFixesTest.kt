package com.habitat.companion.feature.tasks

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GoogleTasksAndCurboxFixesTest {

    private fun readProjectFile(relPath: String): String {
        val candidates = listOf(File(relPath), File("../$relPath"))
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relPath from cwd=${File(".").absolutePath}")
    }

    @Test
    fun googleTasksClientRequestsDeletedAndHiddenTasks() {
        val src = readProjectFile("app/src/main/java/com/habitat/companion/feature/tasks/GoogleTasksClient.kt")
        assertTrue("Expected showDeleted=true in GoogleTasksClient", src.contains("showDeleted=true"))
        assertTrue("Expected showHidden=true in GoogleTasksClient", src.contains("showHidden=true"))
        assertTrue("Expected showCompleted=true in GoogleTasksClient", src.contains("showCompleted=true"))
    }

    @Test
    fun curboxClientInvalidatesEnvironmentCacheAndUsesOnlyVerifiedCommands() {
        val clientSrc = readProjectFile("app/src/main/java/com/habitat/companion/core/curbox/CurboxClient.kt")
        val contractSrc = readProjectFile("app/src/main/java/com/habitat/companion/core/curbox/CurboxContract.kt")
        assertTrue("Expected invalidateEnvironmentCache helper", clientSrc.contains("fun invalidateEnvironmentCache()"))
        assertTrue("Expected cachedEnvAtMs = 0L reset", clientSrc.contains("cachedEnvAtMs = 0L"))
        assertTrue("Expected applyLogicalTierLock", clientSrc.contains("suspend fun applyLogicalTierLock("))

        // Verify forbidden group mutating commands are never invoked
        assertFalse(clientSrc.contains("executeRaw(\"SAVE_FOCUS_GROUP\""))
        assertFalse(clientSrc.contains("executeRaw(\"DELETE_FOCUS_GROUP\""))
        assertTrue(contractSrc.contains("\"SAVE_FOCUS_GROUP\""))
        assertTrue(contractSrc.contains("\"DELETE_FOCUS_GROUP\""))

        // Verify allowed commands exist in CurboxContract (per CURBOX_API.md v7)
        assertTrue(contractSrc.contains("\"START_FOCUS\""))
        assertTrue(contractSrc.contains("\"STOP_FOCUS\""))
        assertTrue(contractSrc.contains("\"SET_APP_BLOCKER_GROUP\""))
        assertTrue(contractSrc.contains("\"SET_GRAYSCALE_GROUP\""))
        assertTrue(contractSrc.contains("\"SET_KEYWORD_GROUP\""))
        assertTrue(contractSrc.contains("\"REGISTER_UNLOCK_CONDITION\""))
        assertTrue(contractSrc.contains("\"REMOVE_UNLOCK_CONDITION\""))
    }
}

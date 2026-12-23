package com.habitat.companion

import com.google.android.gms.common.api.CommonStatusCodes
import com.habitat.companion.data.GoogleTasksClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

class GoogleTasksProtocolTest {

    @Test
    fun buildTasksQueryUrl_includesRequiredPaginationTombstoneAndFieldParams() {
        val url = GoogleTasksClient.buildTasksQueryUrl(
            encodedListId = "list%201",
            updatedMinRfc3339 = "2026-12-20T00:00:00Z",
            pageToken = "page_abc",
        )
        assertTrue(url.contains("showCompleted=true"))
        assertTrue(url.contains("showHidden=true"))
        assertTrue(url.contains("showDeleted=true"))
        assertTrue(url.contains("maxResults=100"))
        assertTrue(url.contains("fields="))
        assertTrue(url.contains("updatedMin="))
        assertTrue(url.contains("pageToken=page_abc"))
        assertEquals("*", GoogleTasksClient.PATCH_HEADERS["If-Match"])
    }

    @Test
    fun parseDueDateUtc_preservesExactDateInCairoWithZeroShift() {
        val raw = "2026-07-10T00:00:00.000Z"
        val parsed = GoogleTasksClient.parseDueDateUtc(raw)
        assertEquals(LocalDate.of(2026, 7, 10), parsed)
        val formatted = GoogleTasksClient.formatDueDateRfc3339Utc(LocalDate.of(2026, 7, 10))
        assertEquals("2026-07-10T00:00:00Z", formatted)

        // Confirm local Cairo start-of-day stays the exact same calendar date
        val cairo = ZoneId.of("Africa/Cairo")
        val ms = checkNotNull(parsed).atStartOfDay(cairo).toInstant().toEpochMilli()
        assertEquals(parsed, java.time.Instant.ofEpochMilli(ms).atZone(cairo).toLocalDate())
    }

    @Test
    fun executeWithSingleAuthRetry_clearsTokenOnceAndRetriesOnceOn401() = runBlocking {
        val tokensSeen = mutableListOf<String>()
        var refreshCalls = 0
        val result = GoogleTasksClient.executeWithSingleAuthRetry(
            initialToken = "stale-tok",
            call = { token ->
                tokensSeen.add(token)
                if (token == "stale-tok") {
                    GoogleTasksClient.ApiResult.Error("HTTP 401", httpStatus = 401, isAuthExpired = true)
                } else {
                    GoogleTasksClient.ApiResult.Ok("ok-data")
                }
            },
            clearAndRefresh = { stale ->
                refreshCalls++
                assertEquals("stale-tok", stale)
                "fresh-tok"
            },
        )
        assertTrue(result is GoogleTasksClient.ApiResult.Ok)
        assertEquals(1, refreshCalls)
        assertEquals(listOf("stale-tok", "fresh-tok"), tokensSeen)

        // Stops after 1 retry even if second call returns 401
        var secondRefreshCalls = 0
        var secondAttempts = 0
        val failedAgain = GoogleTasksClient.executeWithSingleAuthRetry(
            initialToken = "tok-1",
            call = {
                secondAttempts++
                GoogleTasksClient.ApiResult.Error("HTTP 401", httpStatus = 401, isAuthExpired = true)
            },
            clearAndRefresh = {
                secondRefreshCalls++
                "tok-2"
            },
        )
        assertTrue(failedAgain is GoogleTasksClient.ApiResult.Error)
        assertEquals(1, secondRefreshCalls)
        assertEquals(2, secondAttempts)
    }

    @Test
    fun isOAuthSetupError_handlesUnregisteredCode8AndDeveloperError() {
        assertTrue(GoogleTasksClient.isOAuthSetupError(CommonStatusCodes.DEVELOPER_ERROR, "10:"))
        assertTrue(GoogleTasksClient.isOAuthSetupError(CommonStatusCodes.INTERNAL_ERROR, "INTERNAL_ERROR"))
        assertTrue(GoogleTasksClient.isOAuthSetupError(8, "UNREGISTERED_ON_API_CONSOLE"))
        assertTrue(GoogleTasksClient.isOAuthSetupError(null, "App not registered on API console"))
        assertFalse(GoogleTasksClient.isOAuthSetupError(null, "Network timeout"))
    }

    @Test
    fun clearAuth_neverCallsRevokeAccess() {
        val file = File("src/main/java/com/habitat/companion/data/GoogleTasksClient.kt")
        val src = if (file.exists()) file.readText() else File("app/src/main/java/com/habitat/companion/data/GoogleTasksClient.kt").readText()
        val clearAuthIdx = src.indexOf("fun clearAuth()")
        assertTrue("clearAuth() must exist", clearAuthIdx >= 0)
        val clearAuthBody = src.substring(clearAuthIdx, (clearAuthIdx + 500).coerceAtMost(src.length))
        assertFalse("clearAuth() must NEVER call revokeAccess()", clearAuthBody.contains("revokeAccess("))
        assertTrue("clearAuth() must still clear local connected flag", clearAuthBody.contains("KEY_CONNECTED"))
    }
}

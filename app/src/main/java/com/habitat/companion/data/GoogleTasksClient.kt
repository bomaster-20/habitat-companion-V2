package com.habitat.companion.data

import android.app.Activity
import android.content.Context
import android.content.IntentSender
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.habitat.companion.ui.state.GoogleTaskListInfo
import com.habitat.companion.ui.state.TaskFocusPreset
import com.habitat.companion.ui.state.TaskItemSource
import com.habitat.companion.ui.state.UnifiedTaskItem
import com.habitat.companion.ui.state.UnifiedTaskStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.coroutines.resume

/**
 * Real Google Tasks REST API v1 client powered by Google Identity AuthorizationClient.
 *
 * Guarantees:
 * - Scope: `https://www.googleapis.com/auth/tasks` (never hardcodes client IDs or secrets).
 * - `maxResults=100`, `pageToken` loop (up to 10 pages), `showCompleted=true`, `showHidden=true`,
 *   `showDeleted=true`, `fields=`, and `updatedMin` delta sync.
 * - `PATCH` + `If-Match: *` (never full `PUT`).
 * - Date-only UTC `due` timestamps parsed via [LocalDate] (zero day-shift in `Africa/Cairo`).
 * - Single `clearToken()` + silent retry on HTTP `401`.
 * - Non-destructive disconnect ([clearAuth]) clears ONLY local Tasks auth/state — NEVER calls
 *   `revokeAccess()` so `drive.appdata` sync stays intact.
 */
class GoogleTasksClient(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    sealed interface AuthOutcome {
        data class Authorized(val accessToken: String, val accountLabel: String) : AuthOutcome
        data class NeedsResolution(val intentSender: IntentSender) : AuthOutcome
        data class SetupNeeded(val message: String, val rawCode: Int? = null) : AuthOutcome
        data class Failed(val message: String) : AuthOutcome
    }

    sealed interface ApiResult<out T> {
        data class Ok<T>(val data: T) : ApiResult<T>
        data class Error(
            val message: String,
            val isAuthExpired: Boolean = false,
            val isOffline: Boolean = false,
            val httpStatus: Int = 0,
        ) : ApiResult<Nothing>
    }

    data class FetchTasksBatch(
        val liveItems: List<UnifiedTaskItem>,
        val deletedTaskIds: Set<String>,
    )

    fun getSelectedListIds(): Set<String> =
        prefs.getStringSet(KEY_SELECTED_LIST_IDS, emptySet())?.toSet() ?: emptySet()

    fun hasExplicitListSelection(): Boolean =
        prefs.getBoolean(KEY_HAS_EXPLICIT_LISTS, false)

    fun saveSelectedListIds(ids: Set<String>) {
        prefs.edit()
            .putBoolean(KEY_HAS_EXPLICIT_LISTS, true)
            .putStringSet(KEY_SELECTED_LIST_IDS, ids)
            .apply()
    }

    fun saveAccountConnected(connected: Boolean, label: String = "") {
        prefs.edit()
            .putBoolean(KEY_CONNECTED, connected)
            .putString(KEY_ACCOUNT_LABEL, label)
            .apply()
    }

    fun isMarkedConnected(): Boolean = prefs.getBoolean(KEY_CONNECTED, false)

    fun getSavedAccountLabel(): String = prefs.getString(KEY_ACCOUNT_LABEL, "").orEmpty()

    fun getCachedToken(): String? = prefs.getString(KEY_ACCESS_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun saveCachedToken(token: String?) {
        if (token.isNullOrBlank()) {
            prefs.edit().remove(KEY_ACCESS_TOKEN).apply()
        } else {
            prefs.edit().putString(KEY_ACCESS_TOKEN, token).apply()
        }
    }

    fun getLastSyncedEpochMs(): Long = prefs.getLong(KEY_LAST_SYNCED_EPOCH_MS, 0L)

    fun saveLastSyncedEpochMs(epochMs: Long) {
        prefs.edit().putLong(KEY_LAST_SYNCED_EPOCH_MS, epochMs).apply()
    }

    /**
     * Non-destructive disconnect for Google Tasks ONLY.
     * Clears local Tasks token/account flags without calling `revokeAccess()`, so `drive.appdata`
     * sync permissions remain completely untouched.
     */
    fun clearAuth() {
        val staleToken = getCachedToken()
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .putBoolean(KEY_CONNECTED, false)
            .putString(KEY_ACCOUNT_LABEL, "")
            .apply()
        if (!staleToken.isNullOrBlank()) {
            clearTokenBestEffort(staleToken)
        }
    }

    /** Best-effort invalidation of a single OAuth access token (does NOT revoke app scopes). */
    fun clearTokenBestEffort(token: String) {
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                GoogleAuthUtil.clearToken(context, token)
            }
        }
    }

    /** Suspending silent token clear + re-authorize attempt used once after HTTP `401`. */
    suspend fun clearAndRefreshTokenSilently(staleToken: String): String? {
        withContext(Dispatchers.IO) {
            runCatching { GoogleAuthUtil.clearToken(context, staleToken) }
        }
        return suspendCancellableCoroutine { cont ->
            try {
                val client = Identity.getAuthorizationClient(context)
                client.authorize(buildAuthorizationRequest())
                    .addOnSuccessListener { result ->
                        val fresh = if (!result.hasResolution()) result.accessToken else null
                        if (!fresh.isNullOrBlank()) {
                            saveCachedToken(fresh)
                            cont.resume(fresh)
                        } else {
                            saveCachedToken(null)
                            cont.resume(null)
                        }
                    }
                    .addOnFailureListener {
                        saveCachedToken(null)
                        cont.resume(null)
                    }
            } catch (_: Throwable) {
                saveCachedToken(null)
                cont.resume(null)
            }
        }
    }

    fun buildAuthorizationRequest(): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(TASKS_SCOPE)))
            .build()

    fun requestAuthorization(
        activity: Activity,
        onOutcome: (AuthOutcome) -> Unit,
    ) {
        try {
            val client = Identity.getAuthorizationClient(activity)
            client.authorize(buildAuthorizationRequest())
                .addOnSuccessListener { result ->
                    handleAuthorizationResult(result, onOutcome)
                }
                .addOnFailureListener { e ->
                    onOutcome(classifyAuthFailure(e))
                }
        } catch (t: Throwable) {
            onOutcome(classifyAuthFailure(t))
        }
    }

    fun handleAuthorizationResult(
        result: AuthorizationResult,
        onOutcome: (AuthOutcome) -> Unit,
    ) {
        try {
            val pendingIntent = result.pendingIntent
            if (result.hasResolution() && pendingIntent != null) {
                onOutcome(AuthOutcome.NeedsResolution(pendingIntent.intentSender))
                return
            }
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                val account = result.toGoogleSignInAccount()?.email ?: getSavedAccountLabel().ifBlank { "Google Account" }
                saveCachedToken(token)
                saveAccountConnected(true, account)
                onOutcome(AuthOutcome.Authorized(token, account))
            } else {
                onOutcome(
                    AuthOutcome.SetupNeeded(
                        "No access token returned. Register com.habitat.companion and this APK's SHA-1 in Google Cloud Console (Tasks API enabled).",
                    ),
                )
            }
        } catch (t: Throwable) {
            onOutcome(classifyAuthFailure(t))
        }
    }

    private fun classifyAuthFailure(error: Throwable): AuthOutcome {
        val code = (error as? ApiException)?.statusCode
        val msg = error.message.orEmpty()
        return if (isOAuthSetupError(code, msg)) {
            AuthOutcome.SetupNeeded(
                message = "Google Cloud OAuth setup needed (code ${code ?: "?"}).",
                rawCode = code,
            )
        } else {
            AuthOutcome.Failed("Google sign-in failed: ${msg.ifBlank { error.javaClass.simpleName }}")
        }
    }

    suspend fun fetchTaskLists(accessToken: String): ApiResult<List<GoogleTaskListInfo>> =
        withContext(Dispatchers.IO) {
            val collected = mutableListOf<GoogleTaskListInfo>()
            val hasExplicit = hasExplicitListSelection()
            val selectedIds = getSelectedListIds()
            var pageToken: String? = null
            var pages = 0

            while (pages < MAX_LIST_PAGES) {
                val url = buildTaskListsQueryUrl(pageToken)
                when (val res = executeHttp("GET", url, accessToken, null)) {
                    is ApiResult.Error -> return@withContext res
                    is ApiResult.Ok -> {
                        try {
                            val json = JSONObject(res.data)
                            val arr = json.optJSONArray("items")
                            if (arr != null) {
                                for (idx in 0 until arr.length()) {
                                    val o = arr.optJSONObject(idx) ?: continue
                                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                                    val title = o.optString("title").ifBlank { "Untitled list" }
                                    collected.add(
                                        GoogleTaskListInfo(
                                            id = id,
                                            title = title,
                                            selected = if (hasExplicit) id in selectedIds else true,
                                        ),
                                    )
                                }
                            }
                            pageToken = json.optString("nextPageToken").takeIf { it.isNotBlank() }
                            pages++
                            if (pageToken == null) break
                        } catch (e: Exception) {
                            return@withContext ApiResult.Error("Failed to parse task lists: ${e.message ?: "invalid JSON"}")
                        }
                    }
                }
            }
            ApiResult.Ok(collected)
        }

    suspend fun fetchTasksBatchForList(
        accessToken: String,
        listId: String,
        listTitle: String,
        forceFullSync: Boolean = false,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ApiResult<FetchTasksBatch> = withContext(Dispatchers.IO) {
        val encodedId = encodeParam(listId)
        val updatedMinKey = "$KEY_UPDATED_MIN_PREFIX$listId"
        val prevUpdatedMin = if (forceFullSync) null else prefs.getString(updatedMinKey, null)?.takeIf { it.isNotBlank() }
        val syncStartedUtc = Instant.now().toString()
        val live = mutableListOf<UnifiedTaskItem>()
        val deletedIds = linkedSetOf<String>()
        var pageToken: String? = null
        var pagesFetched = 0

        while (pagesFetched < MAX_TASK_PAGES) {
            val url = buildTasksQueryUrl(encodedId, prevUpdatedMin, pageToken)
            when (val res = executeHttp("GET", url, accessToken, null)) {
                is ApiResult.Error -> return@withContext res
                is ApiResult.Ok -> {
                    try {
                        val json = JSONObject(res.data)
                        val arr = json.optJSONArray("items")
                        if (arr != null) {
                            for (idx in 0 until arr.length()) {
                                val o = arr.optJSONObject(idx) ?: continue
                                val extId = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                                val localId = "gtask_${listId}_$extId"
                                if (o.optBoolean("deleted", false)) {
                                    deletedIds.add(localId)
                                    continue
                                }
                                val title = o.optString("title").trim()
                                if (title.isEmpty()) continue
                                val statusRaw = o.optString("status", "needsAction")
                                val dueRaw = o.optString("due").takeIf { it.isNotBlank() }
                                val dueDate = dueRaw?.let(::parseDueDateUtc)
                                val dueMs = dueDate?.atStartOfDay(zoneId)?.toInstant()?.toEpochMilli()
                                val dueLabel = dueDate?.format(DUE_DISPLAY_FMT).orEmpty()
                                val updatedMs = o.optString("updated").takeIf { it.isNotBlank() }?.let(::parseRfc3339UtcMs) ?: 0L
                                live.add(
                                    UnifiedTaskItem(
                                        id = localId,
                                        source = TaskItemSource.GOOGLE_TASK,
                                        externalId = extId,
                                        listId = listId,
                                        listTitle = listTitle,
                                        title = title,
                                        notes = o.optString("notes").orEmpty(),
                                        dueLabel = dueLabel,
                                        dueMs = dueMs,
                                        durationMinutes = TaskFocusPreset.MCQ_SPRINT.defaultMinutes,
                                        focusPreset = TaskFocusPreset.MCQ_SPRINT,
                                        includedInHabitat = true,
                                        status = if (statusRaw == "completed") UnifiedTaskStatus.COMPLETED else UnifiedTaskStatus.OPEN,
                                        updatedAtMs = updatedMs,
                                    ),
                                )
                            }
                        }
                        pageToken = json.optString("nextPageToken").takeIf { it.isNotBlank() }
                        pagesFetched++
                        if (pageToken == null) break
                    } catch (e: Exception) {
                        return@withContext ApiResult.Error("Failed to parse tasks: ${e.message ?: "invalid JSON"}")
                    }
                }
            }
        }
        prefs.edit().putString(updatedMinKey, syncStartedUtc).apply()
        ApiResult.Ok(FetchTasksBatch(liveItems = live, deletedTaskIds = deletedIds))
    }

    suspend fun fetchTasksForList(
        accessToken: String,
        listId: String,
        listTitle: String,
    ): ApiResult<List<UnifiedTaskItem>> =
        when (val batch = fetchTasksBatchForList(accessToken, listId, listTitle)) {
            is ApiResult.Ok -> ApiResult.Ok(batch.data.liveItems)
            is ApiResult.Error -> batch
        }

    suspend fun createTask(
        accessToken: String,
        listId: String,
        title: String,
        notes: String = "",
        dueDate: LocalDate? = null,
    ): ApiResult<UnifiedTaskItem> = withContext(Dispatchers.IO) {
        val encodedId = encodeParam(listId)
        val payload = JSONObject().apply {
            put("title", title)
            if (notes.isNotBlank()) put("notes", notes)
            if (dueDate != null) put("due", formatDueDateRfc3339Utc(dueDate))
        }.toString()
        val url = "$BASE_URL/lists/$encodedId/tasks?fields=${encodeParam(FIELDS_TASK_SINGLE)}"
        when (val res = executeHttp("POST", url, accessToken, payload)) {
            is ApiResult.Error -> res
            is ApiResult.Ok -> {
                try {
                    val o = JSONObject(res.data)
                    val extId = o.optString("id").ifBlank { System.currentTimeMillis().toString() }
                    ApiResult.Ok(
                        UnifiedTaskItem(
                            id = "gtask_${listId}_$extId",
                            source = TaskItemSource.GOOGLE_TASK,
                            externalId = extId,
                            listId = listId,
                            title = o.optString("title", title),
                            notes = o.optString("notes", notes),
                            dueLabel = dueDate?.format(DUE_DISPLAY_FMT).orEmpty(),
                            dueMs = dueDate?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.toEpochMilli(),
                            status = UnifiedTaskStatus.OPEN,
                        ),
                    )
                } catch (e: Exception) {
                    ApiResult.Error("Failed to parse created task: ${e.message ?: "invalid JSON"}")
                }
            }
        }
    }

    suspend fun patchTaskFields(
        accessToken: String,
        listId: String,
        taskId: String,
        title: String? = null,
        notes: String? = null,
        dueDate: LocalDate? = null,
        clearDue: Boolean = false,
        completed: Boolean? = null,
    ): ApiResult<Unit> = withContext(Dispatchers.IO) {
        val encList = encodeParam(listId)
        val encTask = encodeParam(taskId)
        val payload = JSONObject().apply {
            if (title != null) put("title", title)
            if (notes != null) put("notes", notes)
            when {
                clearDue -> put("due", JSONObject.NULL)
                dueDate != null -> put("due", formatDueDateRfc3339Utc(dueDate))
            }
            if (completed != null) {
                put("status", if (completed) "completed" else "needsAction")
                if (!completed) put("completed", JSONObject.NULL)
            }
        }.toString()
        val url = "$BASE_URL/lists/$encList/tasks/$encTask?fields=${encodeParam("id,status,updated")}"
        when (val res = executeHttp("PATCH", url, accessToken, payload, extraHeaders = PATCH_HEADERS)) {
            is ApiResult.Error -> res
            is ApiResult.Ok -> ApiResult.Ok(Unit)
        }
    }

    suspend fun patchTaskStatus(
        accessToken: String,
        listId: String,
        taskId: String,
        completed: Boolean,
    ): ApiResult<Unit> = patchTaskFields(
        accessToken = accessToken,
        listId = listId,
        taskId = taskId,
        completed = completed,
    )

    suspend fun deleteTask(
        accessToken: String,
        listId: String,
        taskId: String,
    ): ApiResult<Unit> = withContext(Dispatchers.IO) {
        val encList = encodeParam(listId)
        val encTask = encodeParam(taskId)
        val url = "$BASE_URL/lists/$encList/tasks/$encTask"
        when (val res = executeHttp("DELETE", url, accessToken, null)) {
            is ApiResult.Error -> res
            is ApiResult.Ok -> ApiResult.Ok(Unit)
        }
    }

    private fun isNetworkAvailable(): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return@runCatching true
        val network = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    private suspend fun executeHttp(
        method: String,
        urlString: String,
        accessToken: String,
        body: String?,
        extraHeaders: Map<String, String> = emptyMap(),
    ): ApiResult<String> {
        if (!isNetworkAvailable()) {
            return ApiResult.Error("Offline — no active internet connection", isOffline = true)
        }
        var attempt = 0
        var backoffMs = 400L
        while (true) {
            var conn: HttpURLConnection? = null
            var shouldRetry = false
            var result: ApiResult<String> = ApiResult.Error("Network error")
            try {
                val url = URL(urlString)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = method
                    connectTimeout = 8_000
                    readTimeout = 10_000
                    setRequestProperty("Authorization", "Bearer $accessToken")
                    setRequestProperty("Accept", "application/json")
                    for ((k, v) in extraHeaders) {
                        setRequestProperty(k, v)
                    }
                    if (body != null) {
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                        outputStream.use { out ->
                            out.write(body.toByteArray(StandardCharsets.UTF_8))
                            out.flush()
                        }
                    }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.use { input ->
                    BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).readText()
                }.orEmpty()

                when {
                    code in 200..299 -> result = ApiResult.Ok(text)
                    code == 401 -> result = ApiResult.Error("Token expired — tap Reconnect", isAuthExpired = true, httpStatus = 401)
                    code == 403 -> result = ApiResult.Error("Tasks API access denied (403). Enable Google Tasks API in Cloud Console.", httpStatus = 403)
                    (code == 429 || code in 500..599) && attempt < MAX_RETRY_ATTEMPTS -> {
                        shouldRetry = true
                    }
                    else -> result = ApiResult.Error("Tasks API HTTP $code: ${text.take(140).ifBlank { "request failed" }}", httpStatus = code)
                }
            } catch (e: Exception) {
                result = ApiResult.Error("Network error: ${e.message ?: e.javaClass.simpleName}", isOffline = true)
            } finally {
                conn?.disconnect()
            }
            if (!shouldRetry) return result
            attempt++
            delay(backoffMs)
            backoffMs *= 2L
        }
    }

    companion object {
        const val TASKS_SCOPE = "https://www.googleapis.com/auth/tasks"
        const val BASE_URL = "https://tasks.googleapis.com/tasks/v1"
        private const val PREFS_NAME = "habitat_google_tasks_prefs"
        private const val KEY_CONNECTED = "connected"
        private const val KEY_ACCOUNT_LABEL = "account_label"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_HAS_EXPLICIT_LISTS = "has_explicit_lists"
        private const val KEY_SELECTED_LIST_IDS = "selected_list_ids"
        private const val KEY_UPDATED_MIN_PREFIX = "updated_min_"
        private const val KEY_LAST_SYNCED_EPOCH_MS = "last_synced_epoch_ms"
        const val MAX_TASK_PAGES = 10
        private const val MAX_LIST_PAGES = 5
        private const val MAX_RETRY_ATTEMPTS = 2

        internal const val FIELDS_LISTS = "nextPageToken,items(id,title)"
        internal const val FIELDS_TASKS = "nextPageToken,items(id,title,notes,status,due,updated,completed,deleted,hidden,parent,position,etag)"
        internal const val FIELDS_TASK_SINGLE = "id,title,notes,status,due,updated"
        internal val PATCH_HEADERS = mapOf("If-Match" to "*")
        private val FALLBACK_LOCAL_DT_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
        private val DUE_DISPLAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")

        internal fun encodeParam(value: String): String =
            URLEncoder.encode(value, StandardCharsets.UTF_8.name())

        internal fun buildTaskListsQueryUrl(pageToken: String? = null): String = buildString {
            append(BASE_URL)
            append("/users/@me/lists?maxResults=100&fields=")
            append(encodeParam(FIELDS_LISTS))
            if (!pageToken.isNullOrBlank()) {
                append("&pageToken=")
                append(encodeParam(pageToken))
            }
        }

        internal fun buildTasksQueryUrl(
            encodedListId: String,
            updatedMinRfc3339: String? = null,
            pageToken: String? = null,
        ): String = buildString {
            append(BASE_URL)
            append("/lists/")
            append(encodedListId)
            append("/tasks?showCompleted=true&showHidden=true&showDeleted=true&maxResults=100&fields=")
            append(encodeParam(FIELDS_TASKS))
            if (!updatedMinRfc3339.isNullOrBlank()) {
                append("&updatedMin=")
                append(encodeParam(updatedMinRfc3339))
            }
            if (!pageToken.isNullOrBlank()) {
                append("&pageToken=")
                append(encodeParam(pageToken))
            }
        }

        /** Pure-JVM helper: Google Tasks `due` is date-only RFC 3339 UTC; never shift by timezone offset. */
        internal fun parseDueDateUtc(raw: String): LocalDate? {
            if (raw.length >= 10) {
                runCatching { return LocalDate.parse(raw.substring(0, 10)) }
            }
            val ms = parseRfc3339UtcMs(raw) ?: return null
            return Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
        }

        internal fun formatDueDateRfc3339Utc(date: LocalDate): String =
            date.atStartOfDay(ZoneOffset.UTC).toInstant().toString()

        internal fun parseRfc3339UtcMs(raw: String): Long? = try {
            Instant.parse(raw).toEpochMilli()
        } catch (_: Exception) {
            try {
                OffsetDateTime.parse(raw).toInstant().toEpochMilli()
            } catch (_: Exception) {
                try {
                    LocalDateTime.parse(raw.take(19), FALLBACK_LOCAL_DT_FMT).toInstant(ZoneOffset.UTC).toEpochMilli()
                } catch (_: Exception) {
                    null
                }
            }
        }

        internal fun isOAuthSetupError(statusCode: Int?, message: String): Boolean =
            statusCode == CommonStatusCodes.DEVELOPER_ERROR ||
                statusCode == CommonStatusCodes.INTERNAL_ERROR || // code 8 (UNREGISTERED_ON_API_CONSOLE)
                statusCode == 12500 ||
                statusCode == 16 ||
                message.contains("DEVELOPER_ERROR", ignoreCase = true) ||
                message.contains("UNREGISTERED_ON_API_CONSOLE", ignoreCase = true) ||
                message.contains("10:", ignoreCase = true) ||
                message.contains("not registered", ignoreCase = true)

        /** Pure-JVM helper proving `executeWithSingleAuthRetry` clears token once and retries exactly once on 401. */
        internal suspend fun <T> executeWithSingleAuthRetry(
            initialToken: String,
            call: suspend (String) -> ApiResult<T>,
            clearAndRefresh: suspend (String) -> String?,
        ): ApiResult<T> {
            val first = call(initialToken)
            if (first is ApiResult.Error && first.isAuthExpired) {
                val refreshed = clearAndRefresh(initialToken) ?: return first
                return call(refreshed)
            }
            return first
        }
    }
}

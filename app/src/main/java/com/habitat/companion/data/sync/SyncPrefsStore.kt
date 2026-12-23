package com.habitat.companion.data.sync

import android.content.Context
import android.os.Build
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/**
 * Local-only per-device sync configuration and Lamport clock store.
 *
 * Strictly separates:
 * - [SYNC_PREFS_NAME] (`habitat_sync_prefs`): device UUID, label, transport choice, toggles,
 *   local Curbox group map, SAF tree URI, cursor timestamps.
 * - [DRIVE_AUTH_PREFS_NAME] (`habitat_drive_auth_prefs`): OAuth access token cache — ALWAYS
 *   excluded from cloud backup, device transfer, and sync envelopes.
 */
class SyncPrefsStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(SYNC_PREFS_NAME, Context.MODE_PRIVATE)
    private val authPrefs = appContext.getSharedPreferences(DRIVE_AUTH_PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val cachedClock = AtomicLong(prefs.getLong(KEY_LAMPORT_CLOCK, 0L))

    val deviceId: String by lazy {
        prefs.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() } ?: run {
            val generated = UUID.randomUUID().toString().replace("-", "").take(16)
            prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
            generated
        }
    }

    fun getDeviceLabel(): String =
        prefs.getString(KEY_DEVICE_LABEL, null)?.takeIf { it.isNotBlank() }
            ?: defaultDeviceLabel()

    fun setDeviceLabel(label: String) {
        val cleaned = label.trim().take(40).ifBlank { defaultDeviceLabel() }
        prefs.edit().putString(KEY_DEVICE_LABEL, cleaned).apply()
    }

    fun getTransport(): SyncTransportKind {
        val raw = prefs.getString(KEY_TRANSPORT, SyncTransportKind.UNSET.name).orEmpty()
        return SyncTransportKind.entries.firstOrNull { it.name == raw } ?: SyncTransportKind.UNSET
    }

    fun setTransport(kind: SyncTransportKind) {
        prefs.edit().putString(KEY_TRANSPORT, kind.name).apply()
    }

    fun hasSeenSetupPrompt(): Boolean = prefs.getBoolean(KEY_SETUP_PROMPT_SHOWN, false)

    fun markSetupPromptShown() {
        prefs.edit().putBoolean(KEY_SETUP_PROMPT_SHOWN, true).apply()
    }

    fun getCategoryToggles(): SyncCategoryToggles {
        val raw = prefs.getString(KEY_CATEGORY_TOGGLES, null) ?: return SyncCategoryToggles()
        return runCatching { json.decodeFromString(SyncCategoryToggles.serializer(), raw) }
            .getOrDefault(SyncCategoryToggles())
    }

    fun setCategoryToggles(toggles: SyncCategoryToggles) {
        val encoded = json.encodeToString(SyncCategoryToggles.serializer(), toggles)
        prefs.edit().putString(KEY_CATEGORY_TOGGLES, encoded).apply()
    }

    fun getLocalCurboxGroupMap(): LocalCurboxGroupMap {
        val raw = prefs.getString(KEY_LOCAL_CURBOX_MAP, null) ?: return LocalCurboxGroupMap()
        return runCatching { json.decodeFromString(LocalCurboxGroupMap.serializer(), raw) }
            .getOrDefault(LocalCurboxGroupMap())
    }

    fun setLocalCurboxGroupMap(map: LocalCurboxGroupMap) {
        val encoded = json.encodeToString(LocalCurboxGroupMap.serializer(), map)
        prefs.edit().putString(KEY_LOCAL_CURBOX_MAP, encoded).apply()
    }

    fun getSafFolderUri(): String? =
        prefs.getString(KEY_SAF_FOLDER_URI, null)?.takeIf { it.isNotBlank() }

    fun setSafFolderUri(uri: String?) {
        if (uri.isNullOrBlank()) {
            prefs.edit().remove(KEY_SAF_FOLDER_URI).apply()
        } else {
            prefs.edit().putString(KEY_SAF_FOLDER_URI, uri).apply()
        }
    }

    fun getDriveAccessToken(): String? =
        authPrefs.getString(KEY_DRIVE_ACCESS_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun setDriveAccessToken(token: String?) {
        if (token.isNullOrBlank()) {
            authPrefs.edit().remove(KEY_DRIVE_ACCESS_TOKEN).apply()
        } else {
            authPrefs.edit().putString(KEY_DRIVE_ACCESS_TOKEN, token).apply()
        }
    }

    fun clearDriveAuth() {
        authPrefs.edit()
            .remove(KEY_DRIVE_ACCESS_TOKEN)
            .putBoolean(KEY_DRIVE_AUTH_NEEDED, false)
            .apply()
    }

    fun isDriveAuthNeeded(): Boolean = authPrefs.getBoolean(KEY_DRIVE_AUTH_NEEDED, false)

    fun setDriveAuthNeeded(needed: Boolean) {
        authPrefs.edit().putBoolean(KEY_DRIVE_AUTH_NEEDED, needed).apply()
    }

    fun getLastSyncedAtMs(): Long = prefs.getLong(KEY_LAST_SYNCED_MS, 0L)

    fun setLastSyncedAtMs(tsMs: Long) {
        prefs.edit().putLong(KEY_LAST_SYNCED_MS, tsMs).apply()
    }

    fun getLastPushCountSinceCompaction(): Int = prefs.getInt(KEY_PUSHES_SINCE_COMPACT, 0)

    fun setLastPushCountSinceCompaction(count: Int) {
        prefs.edit().putInt(KEY_PUSHES_SINCE_COMPACT, count.coerceAtLeast(0)).apply()
    }

    fun getAppliedDeltaFileNames(): Set<String> =
        prefs.getStringSet(KEY_APPLIED_DELTA_FILES, emptySet())?.toSet() ?: emptySet()

    fun addAppliedDeltaFileNames(names: Collection<String>) {
        if (names.isEmpty()) return
        val updated = (getAppliedDeltaFileNames() + names).toList().takeLast(MAX_APPLIED_NAMES).toSet()
        prefs.edit().putStringSet(KEY_APPLIED_DELTA_FILES, updated).apply()
    }

    fun clearAppliedDeltaFileNames() {
        prefs.edit().remove(KEY_APPLIED_DELTA_FILES).apply()
    }

    fun getKnownDeviceHeartbeats(): List<DeviceHeartbeat> {
        val raw = prefs.getString(KEY_KNOWN_DEVICES_JSON, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<DeviceHeartbeat>>(raw)
        }.getOrDefault(emptyList())
    }

    fun saveKnownDeviceHeartbeats(devices: List<DeviceHeartbeat>) {
        val encoded = json.encodeToString(devices)
        prefs.edit().putString(KEY_KNOWN_DEVICES_JSON, encoded).apply()
    }

    fun getActiveFocusSyncState(): ActiveFocusSyncState? {
        val raw = prefs.getString(KEY_ACTIVE_FOCUS_SYNC, null) ?: return null
        return runCatching {
            json.decodeFromString(ActiveFocusSyncState.serializer(), raw)
        }.getOrNull()
    }

    fun setActiveFocusSyncState(state: ActiveFocusSyncState?) {
        if (state == null) {
            prefs.edit().remove(KEY_ACTIVE_FOCUS_SYNC).apply()
        } else {
            val encoded = json.encodeToString(ActiveFocusSyncState.serializer(), state)
            prefs.edit().putString(KEY_ACTIVE_FOCUS_SYNC, encoded).apply()
        }
    }

    /** Advances the local Lamport clock monotonically and persists it. */
    fun nextLamportClock(): Long {
        val next = cachedClock.incrementAndGet()
        prefs.edit().putLong(KEY_LAMPORT_CLOCK, next).apply()
        return next
    }

    /** Observes a remote Lamport clock so subsequent local edits strictly follow causally. */
    fun observeLamportClock(remoteClock: Long): Long {
        while (true) {
            val current = cachedClock.get()
            val target = maxOf(current, remoteClock)
            if (target == current) return current
            if (cachedClock.compareAndSet(current, target)) {
                prefs.edit().putLong(KEY_LAMPORT_CLOCK, target).apply()
                return target
            }
        }
    }

    fun currentLamportClock(): Long = cachedClock.get()

    companion object {
        const val SYNC_PREFS_NAME = "habitat_sync_prefs"
        const val DRIVE_AUTH_PREFS_NAME = "habitat_drive_auth_prefs"

        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_DEVICE_LABEL = "device_label"
        private const val KEY_TRANSPORT = "sync_transport"
        private const val KEY_SETUP_PROMPT_SHOWN = "setup_prompt_shown"
        private const val KEY_CATEGORY_TOGGLES = "category_toggles_json"
        private const val KEY_LOCAL_CURBOX_MAP = "local_curbox_group_map_json"
        private const val KEY_SAF_FOLDER_URI = "saf_folder_uri"
        private const val KEY_LAST_SYNCED_MS = "last_synced_at_ms"
        private const val KEY_PUSHES_SINCE_COMPACT = "pushes_since_compact"
        private const val KEY_APPLIED_DELTA_FILES = "applied_delta_files"
        private const val KEY_KNOWN_DEVICES_JSON = "known_devices_json"
        private const val KEY_ACTIVE_FOCUS_SYNC = "active_focus_sync_json"
        private const val KEY_LAMPORT_CLOCK = "lamport_clock"

        private const val KEY_DRIVE_ACCESS_TOKEN = "drive_access_token"
        private const val KEY_DRIVE_AUTH_NEEDED = "drive_auth_needed"

        private const val MAX_APPLIED_NAMES = 400

        fun defaultDeviceLabel(): String {
            val model = Build.MODEL.orEmpty().trim()
            val mfg = Build.MANUFACTURER.orEmpty().trim()
            return when {
                model.contains("G990", ignoreCase = true) -> "Galaxy S21 FE"
                model.contains("HONOR", ignoreCase = true) || mfg.equals("honor", ignoreCase = true) ->
                    model.ifBlank { "Honor Tablet" }
                model.isNotBlank() -> model
                else -> "Android Device"
            }
        }
    }
}

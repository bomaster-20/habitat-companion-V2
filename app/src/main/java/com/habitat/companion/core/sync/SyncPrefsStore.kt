package com.habitat.companion.core.sync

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

    /** Reads the last persisted wall-clock [LockdownSyncState] envelope. */
    fun getLockdownSyncState(): LockdownSyncState? {
        val raw = prefs.getString(KEY_LOCKDOWN_SYNC_STATE, null) ?: return null
        return runCatching {
            json.decodeFromString(LockdownSyncState.serializer(), raw)
        }.getOrNull()
    }

    /** Persists the latest wall-clock [LockdownSyncState] envelope locally. */
    fun setLockdownSyncState(state: LockdownSyncState?) {
        if (state == null) {
            prefs.edit().remove(KEY_LOCKDOWN_SYNC_STATE).apply()
        } else {
            val encoded = json.encodeToString(LockdownSyncState.serializer(), state)
            prefs.edit().putString(KEY_LOCKDOWN_SYNC_STATE, encoded).apply()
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

    /** Reads paired LAN peers (stored exclusively in backup-excluded `habitat_sync_prefs`). */
    fun getPairedLanPeers(): List<LanPairedPeer> {
        val raw = prefs.getString(KEY_LAN_PAIRED_PEERS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<LanPairedPeer>>(raw) }
            .getOrDefault(emptyList())
    }

    /** Looks up the paired LAN peer key for [peerDeviceId]. */
    fun getPairedLanPeer(peerDeviceId: String): LanPairedPeer? =
        getPairedLanPeers().firstOrNull { it.peerDeviceId == peerDeviceId }

    /** Saves or updates a paired LAN peer shared key locally (never synced). */
    fun savePairedLanPeer(peer: LanPairedPeer) {
        val updated = (getPairedLanPeers().filterNot { it.peerDeviceId == peer.peerDeviceId } + peer)
            .sortedByDescending { it.pairedAtMs }
        prefs.edit().putString(KEY_LAN_PAIRED_PEERS, json.encodeToString(updated)).apply()
    }

    /** Removes a paired LAN peer locally. */
    fun removePairedLanPeer(peerDeviceId: String) {
        val updated = getPairedLanPeers().filterNot { it.peerDeviceId == peerDeviceId }
        prefs.edit().putString(KEY_LAN_PAIRED_PEERS, json.encodeToString(updated)).apply()
    }

    /** Reads transparent anti-cheat & conflict resolution audit records (newest first). */
    fun getConflictAuditLog(): List<ConflictAuditRecord> {
        val raw = prefs.getString(KEY_CONFLICT_AUDIT_LOG, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<ConflictAuditRecord>>(raw) }
            .getOrDefault(emptyList())
    }

    /** Appends deduplicated conflict audit entries, retaining the newest 100 entries. */
    fun appendConflictAuditRecords(records: List<ConflictAuditRecord>) {
        if (records.isEmpty()) return
        val merged = (records + getConflictAuditLog())
            .distinctBy { it.id }
            .sortedByDescending { it.timestampMs }
            .take(MAX_AUDIT_RECORDS)
        prefs.edit().putString(KEY_CONFLICT_AUDIT_LOG, json.encodeToString(merged)).apply()
    }

    /** Clears stored conflict audit log records. */
    fun clearConflictAuditLog() {
        prefs.edit().remove(KEY_CONFLICT_AUDIT_LOG).apply()
    }

    /** Reads the latest converged [SyncedAppearanceState] snapshot. */
    fun getSyncedAppearanceState(): SyncedAppearanceState? {
        val raw = prefs.getString(KEY_SYNCED_APPEARANCE, null) ?: return null
        return runCatching { json.decodeFromString(SyncedAppearanceState.serializer(), raw) }.getOrNull()
    }

    /** Persists the latest converged [SyncedAppearanceState] snapshot locally. */
    fun setSyncedAppearanceState(state: SyncedAppearanceState?) {
        if (state == null) {
            prefs.edit().remove(KEY_SYNCED_APPEARANCE).apply()
        } else {
            val encoded = json.encodeToString(SyncedAppearanceState.serializer(), state)
            prefs.edit().putString(KEY_SYNCED_APPEARANCE, encoded).apply()
        }
    }

    /** Records an unclaimed outgoing pairing LAN key (backup-excluded) until the peer authenticates via LAN. */
    fun savePendingPairingLanKey(vaultId: String, sharedKeyB64: String) {
        if (vaultId.isBlank() || sharedKeyB64.isBlank()) return
        val map = getPendingPairingLanKeys().toMutableMap()
        map[vaultId] = sharedKeyB64
        // Keep only the newest 3 pending pairing keys
        val trimmed = map.entries.toList().takeLast(3).associate { it.key to it.value }
        prefs.edit().putString(KEY_LAN_PENDING_PAIRING_KEYS, json.encodeToString(trimmed)).apply()
    }

    fun getPendingPairingLanKeys(): Map<String, String> {
        val raw = prefs.getString(KEY_LAN_PENDING_PAIRING_KEYS, null) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
    }

    fun removePendingPairingLanKey(vaultId: String) {
        val map = getPendingPairingLanKeys().toMutableMap()
        if (map.remove(vaultId) != null) {
            prefs.edit().putString(KEY_LAN_PENDING_PAIRING_KEYS, json.encodeToString(map)).apply()
        }
    }

    /** Reads persisted human-readable sync activity receipts (newest first). */
    fun getRecentSyncReceipts(): List<SyncReceiptEntry> {
        val raw = prefs.getString(KEY_SYNC_RECEIPTS_LOG, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<SyncReceiptEntry>>(raw)
        }.getOrDefault(emptyList())
    }

    /** Prepends a new [SyncReceiptEntry] and caps stored history at [MAX_RECEIPT_RECORDS]. */
    fun appendSyncReceipt(entry: SyncReceiptEntry) {
        val merged = (listOf(entry) + getRecentSyncReceipts())
            .distinctBy { it.id }
            .sortedByDescending { it.timestampMs }
            .take(MAX_RECEIPT_RECORDS)
        prefs.edit().putString(KEY_SYNC_RECEIPTS_LOG, json.encodeToString(merged)).apply()
    }

    fun clearSyncReceipts() {
        prefs.edit().remove(KEY_SYNC_RECEIPTS_LOG).apply()
    }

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
        private const val KEY_LOCKDOWN_SYNC_STATE = "lockdown_sync_state_json"
        private const val KEY_LAMPORT_CLOCK = "lamport_clock"
        private const val KEY_LAN_PAIRED_PEERS = "lan_paired_peers_json"
        private const val KEY_LAN_PENDING_PAIRING_KEYS = "lan_pending_pairing_keys_json"
        private const val KEY_CONFLICT_AUDIT_LOG = "conflict_audit_log_json"
        private const val KEY_SYNC_RECEIPTS_LOG = "sync_receipts_log_json"
        private const val KEY_SYNCED_APPEARANCE = "synced_appearance_json"

        private const val KEY_DRIVE_ACCESS_TOKEN = "drive_access_token"
        private const val KEY_DRIVE_AUTH_NEEDED = "drive_auth_needed"

        private const val MAX_APPLIED_NAMES = 400
        private const val MAX_AUDIT_RECORDS = 100
        private const val MAX_RECEIPT_RECORDS = 40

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

# Sync & Security

Habitat Companion synchronizes progression, tasks, focus state, and proof metadata between phone and tablet using **100% free, zero-backend transports**.

---

## 1. Sync Engine & Conflict Resolution (`SyncMergeEngine`)

- **Total-order version tuple (`SyncVersion`):** Every mutable record carries `(lamportClock, updatedAtMs, originDeviceId)` and compares lexicographically. Higher clock wins; ties break deterministically by wall timestamp, then device UUID.
- **Append-only ledger events (`SyncedLedgerEvent`):** Merged strictly by set-union deduplication on `eventId`. Events are never deleted or rewritten during sync, so balances stay consistent regardless of arrival order.
- **Per-device Curbox isolation (`LocalCurboxGroupMap`):** Curbox group IDs differ between phone and tablet installations. Logical lock tiers (`SOCIAL`, `VIDEO`, `GAMES`, `STUDY_ALLOWLIST`) sync cleanly while actual local group IDs are stored per device and **never overwritten** by remote envelopes.
- **Category toggles (`SyncCategoryToggles`):** Independently enable/disable `LEDGER`, `AGENDA_TASKS`, `PROGRESSION_BOSS`, `FOCUS_SESSION`, `APPEARANCE_PREFS`, and `PROOF_PHOTOS` (with a `wifiOnlyProofPhotos` toggle).

---

## 2. Transports & Serialization

| Transport | Class | Details |
| :--- | :--- | :--- |
| **Google Drive (`appDataFolder`)** | `DriveAppDataTransport` | Private hidden app folder scoped to `drive.appdata`. Works on Wi-Fi and cellular. Uses `AuthorizationClient` (`play-services-auth:21.3.0`). |
| **Synced Folder (SAF / Syncthing)** | `SafFolderTransport` | Cloud-free P2P sync into any user-selected Storage Access Framework directory (`DocumentFile`). Ideal for Syncthing. |
| **Manual `.jsonl` Export / Import** | `JsonlSyncCodec` | Portable newline-delimited JSON export/import for LocalSend or manual backups. |

### Background Scheduling (`SyncWorker`)
- Runs periodic background sync via `WorkManager 2.10.0` (`PERIODIC_WORK_NAME = "habitat_periodic_sync"`).
- Note on proof photo path lookup: `ProofFileStore` writes canonical captures to `filesDir/proof_captures/proof_<sha256>.jpg`; `SyncCoordinator` checks `filesDir/proofs/` first and falls back to the stored `filePath` so existing photos remain accessible.

---

## 3. Android Backup & Device-Transfer Exclusions

Both `app/src/main/res/xml/backup_rules.xml` (Auto Backup / API < 31) and `app/src/main/res/xml/data_extraction_rules.xml` (cloud backup & device-to-device transfer / API 31+) explicitly exclude these **4 sensitive SharedPreferences files**:

- `habitat_gemini_prefs.xml`
- `habitat_google_tasks_prefs.xml`
- `habitat_drive_auth_prefs.xml`
- `habitat_sync_prefs.xml`

---

## 4. Sensitive Data Storage Inventory

| Store / File | Type | Contents | Backup Excluded? | Encryption / Protection |
| :--- | :--- | :--- | :--- | :--- |
| `habitat_gemini_prefs.xml` | SharedPreferences | Gemini BYOK API key, selected model, 24h model cache | **Yes** | AES-256-GCM via Android Keystore (`x-goog-api-key` header only) |
| `habitat_google_tasks_prefs.xml` | SharedPreferences | Google Tasks OAuth token cache, connected flag, list IDs, `updatedMin` cursors | **Yes** | Private app storage; non-destructive `clearAuth()` preserves Drive grant |
| `habitat_drive_auth_prefs.xml` | SharedPreferences | Drive `appDataFolder` OAuth token cache, `drive_auth_needed` flag | **Yes** | Private app storage |
| `habitat_sync_prefs.xml` | SharedPreferences | Device UUID, label, transport choice, Lamport clock, `LocalCurboxGroupMap`, SAF URI, heartbeats, active focus sync JSON | **Yes** | Private app storage |
| `habitat_companion_ledger.db` | SQLite (v2) | `ledger_events`, `plugin_configs` | No | App-private sandbox |
| `habitat_tasks_proofs.db` | SQLite (v4) | `habitat_tasks`, `proof_verifications`, `sync_outbox`, `sync_state` | No | App-private sandbox |
| `filesDir/proof_captures/` | Internal files | SHA-256-addressed proof JPEGs (`proof_<sha256>.jpg`) | No | App-private sandbox (never exposed to public Gallery) |
| `cacheDir/proof_tmp/` | Cache files | Short-lived capture temps (orphans > 1 hour reaped) | No (cache) | App-private cache |
| `habitat_companion_prefs` | DataStore | Non-sensitive app preferences | No | App-private sandbox |
| Other `habitat_*_prefs.xml` | SharedPreferences | UI style, Anki/Shizuku/Calendar/Curbox/TimeBank/onboarding flags | No | App-private sandbox |

---

## 5. Planned Security & Sync Enhancements (Roadmap)

> **Planned (Phase 3 — Not Yet Implemented):**
> - Direct **LAN / pairing-code encrypted vault sync** allowing phone and tablet to sync over local Wi-Fi with zero cloud or third-party folder software, authenticated by a short-lived pairing code and end-to-end encrypted payloads.

# Sync & Security

Habitat Companion synchronizes progression, tasks, focus state, and proof metadata between phone and tablet using **100% free, zero-backend transports**.

---

## 1. 6-Layer Sync & Anti-Cheat Conflict Resolver (`SyncMergeEngine`)

1. **Append-only ledger & Time Bank events (`SyncedLedgerEvent`, `SyncedTimeBankEntry`):** Merged strictly by set-union deduplication on immutable `eventId` so replayed deltas can never double-mint or double-spend minutes.
2. **Post-merge daily category cap & overdraft clamping (`planPostMergeCapClamping`, `planPostMergeOverdraftClamping`):** Offline Phone + Tablet earns in the same category/logical day are sorted deterministically by `(timestampMs, originDeviceId, eventId)` with idempotent `clamp_<sourceEventId>` `CAP_CLAMPED` adjustments, while concurrent offline spends exceeding earnings emit idempotent `OVERDRAFT_CLAMPED` adjustments so spendable balances stay `>= 0` and are excluded from `earnedTodayMinutes`. Both emit inspectable `ConflictAuditRecord`s.
3. **Soft-delete tombstones & monotonic `AI_VERIFIED` proofs:** Tombstones beat stale offline edits; stronger `AI_VERIFIED` proof verdicts defeat weaker states unless an explicit user Retake advances `SyncVersion`.
4. **Wall-clock lockdown & Emergency Override cooldown propagation (`LockdownSyncState`):** Merged via LWW `(lamportClock, updatedAtMs, originDeviceId)`, immediately reconciling local `CurboxClient.applyLockdownState()` and propagating `maxEmergencyOverrideTimestamp()` so cross-device Emergency Override cooldowns hold everywhere.
5. **Clock-tamper / skew guard (`MAX_ALLOWED_CLOCK_SKEW_MS = 5m`):** Future timestamps exceeding `nowMs + 5m` and inflated `endsAtEpochMs` windows exceeding `startedAtEpochMs + grantedMinutes * 60_000L` are clamped (`CLOCK_SKEW_CLAMPED`, `WINDOW_CLAMPED`), expired windows collapse to `LOCKED`, and all resolutions are recorded in `ConflictAuditRecord`s inspectable in Settings.
6. **Secret stripping & synced theme LWW (`SyncedAppearanceState`):** `sanitizeSharedPrefs()` strips `api_key`, `gemini`, `token`, `oauth`, `secret`, `password`, `credential`, `keystore`, `gcm`, `device_id`, `lan_key`, `shared_key`, `pairing`, and `vault` tokens; visual appearance converges via Lamport LWW when `APPEARANCE_PREFS` sync is enabled.
- **Per-device Curbox isolation (`LocalCurboxGroupMap`):** Logical lock tiers (`TIER_1`, `TIER_2`, plus legacy tiers with single-group fallback) sync cleanly while local Curbox group IDs are never overwritten by remote envelopes.
- **Category toggles (`SyncCategoryToggles`):** Independently toggle `LEDGER`, `AGENDA_TASKS`, `PROGRESSION_BOSS`, `FOCUS_SESSION`, `LOCKDOWN`, `APPEARANCE_PREFS`, and `PROOF_PHOTOS` (`wifiOnlyProofPhotos`).

---

## 2. Transports, LAN Sync & Encrypted Pairing Key Vault

| Transport / Layer | Class | Details |
| :--- | :--- | :--- |
| **Layer 1: Instant LAN Sync** | `LanSyncEngine`, `LanSyncCrypto`, `LanReplayGuard` | Wi-Fi-gated `NsdManager` discovery (`_habitat-sync._tcp.`) + deterministic **`ServerSocket` port `47821`** (no jumping ephemeral ports), 45s scan countdown, and manual **`IP:Port`** fallback. AES-256-GCM frames (`12B` random IV, `128-bit` GCM tag, bound AAD `senderDeviceId|timestampMs|nonceB64`, `5m` replay/skew guard). Gracefully reports `ISOLATED_OR_UNAVAILABLE` on AP/client-isolated routers and falls back to Drive. |
| **Layer 2: Google Drive (`appDataFolder`)** | `DriveAppDataTransport` | Private hidden app folder scoped to `https://www.googleapis.com/auth/drive.appdata` with compact **`devices.json`** device registry (`deviceId`, `deviceName`, `vclock`, `lastSyncedAtMs`) and plain-English receipts (`formatSyncDeltaMessage`). Works on Wi-Fi and cellular via `AuthorizationClient` (`play-services-auth:21.3.0`). Also carries transient encrypted pairing blobs (`vault_<id>.enc.json`) and sweeps expired ones automatically. |
| **Synced Folder (SAF / Syncthing)** | `SafFolderTransport` | Cloud-free P2P sync into any user-selected Storage Access Framework directory (`DocumentFile`). |
| **Manual `.jsonl` Export / Import** | `JsonlSyncCodec` | Portable newline-delimited JSON export/import for LocalSend or manual backups. |

### Pairing-Code Encrypted Gemini Key Vault (`PairingKeyVault` & `PairingVaultSessionManager`)
- Transfers both your BYOK Gemini API key and a fresh 256-bit LAN symmetric key between phone and tablet with **zero plaintext exposure** on Drive, SAF, or `.jsonl`.
- Generates a 6–8 char code from an unambiguous 32-character alphabet (`PAIRING_ALPHABET`, excluding `0/O/1/I/l`), derives an AES-256-GCM key via `PBKDF2WithHmacSHA256` (`>= 100,000` iterations, `16B` random salt, `12B` random IV, bound AAD), and enforces a strict **5-minute TTL** and **max 5 failed attempts** (lockout destroys the active session and rotates the code).
- Decrypts the Gemini key straight into Android Keystore (`GeminiKeyStore`) and stores paired LAN keys strictly inside backup-excluded `habitat_sync_prefs.xml`.

### Background Scheduling (`SyncWorker`)
- Runs periodic background sync via `WorkManager 2.10.0` (`PERIODIC_WORK_NAME = "habitat_periodic_sync"`), pruning stale finished records (`wm.pruneWork()`) and using `ExistingPeriodicWorkPolicy.UPDATE` so app upgrades rebind cleanly.
- Proof media lookup checks `filesDir/proofs/` first and falls back to each record's canonical `filePath` (`filesDir/proof_captures/proof_<sha256>.jpg`).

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
| `habitat_sync_prefs.xml` | SharedPreferences | Device UUID, label, transport choice, Lamport clock, `LocalCurboxGroupMap`, SAF URI, heartbeats, active focus/`lockdown_sync_state_json`, `synced_appearance_json`, LAN paired keys (`lan_paired_peers_json`), pending pairing keys, conflict audit log | **Yes** | Private app storage (never included in `.jsonl` or Drive backups) |
| `habitat_time_bank_prefs.xml` | SharedPreferences | Time Bank rules, append-only entries (`EMERGENCY_OVERRIDE`, `PIGGY_BANK_SWEEP`, `CAP_CLAMPED`, `OVERDRAFT_CLAMPED`), active Bum window (`sourceBucket`), `essentials_allowlist_json`, `last_emergency_override_ms` | No | App-private sandbox |
| `habitat_change_delay_prefs.xml` | SharedPreferences | Monotonic `SystemClock.elapsedRealtime()` pending rule changes (`pending_changes_json`) with `BOOT_COUNT` + elapsed-time reboot-reset math | No | App-private sandbox |
| `habitat_end_of_unit_prefs.xml` | SharedPreferences | Active untimed End-of-Unit study block state & extracted MCQ summary metrics | No | App-private sandbox |
| `habitat_companion_ledger.db` | SQLite (v2) | `ledger_events`, `plugin_configs` | No | App-private sandbox |
| `habitat_tasks_proofs.db` | SQLite (v4) | `habitat_tasks`, `proof_verifications`, `sync_outbox`, `sync_state` | No | App-private sandbox |
| `filesDir/proof_captures/` | Internal files | SHA-256-addressed proof JPEGs (`proof_<sha256>.jpg`) | No | App-private sandbox (never exposed to public Gallery) |
| `cacheDir/proof_tmp/` | Cache files | Short-lived capture temps (orphans > 1 hour reaped) | No (cache) | App-private cache |
| `cacheDir/schedule_import_tmp/` | Cache files | Short-lived SAF Schedule Import copies (`<= 8 MB`, deleted in `finally`, orphans > 1 hour reaped) | No (cache) | App-private cache |
| `habitat_companion_prefs` | DataStore | Non-sensitive app preferences | No | App-private sandbox |
| Other `habitat_*_prefs.xml` | SharedPreferences | UI style (`NORMAL_SOFT` / `ABYSSAL`, `challengesAndBossesEnabled`), Anki/Shizuku/Calendar/Curbox/onboarding flags | No | App-private sandbox |

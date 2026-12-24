# Troubleshooting

Verified fixes for issues encountered during real-device setup and testing.

---

## Curbox returns `granted=false` after tapping Approve

- **Cause:** `REQUEST_PERMISSION` was not completed inside the selected Curbox package, `Allow other apps` is disabled in Curbox, or the launcher intent lost `callingPackage` (e.g., if `FLAG_ACTIVITY_NEW_TASK` were added).
- **Fix:**
  1. Open Curbox and confirm **Allow other apps** is enabled.
  2. In Habitat Companion → **Settings → System APIs**, confirm the right Curbox package is selected (release vs debug builds can differ).
  3. Trigger **Approve** again and complete the dialog — `CurboxClient.buildPermissionIntent()` omits `FLAG_ACTIVITY_NEW_TASK` so Curbox receives `callingPackage` and rechecks `api.isGranted()` on the live Binder afterward.

---

## `CalendarProvider2 SecurityException` in logs

- **Cause:** Attempting to register a `CalendarContract` `ContentObserver` or query events while `READ_CALENDAR` is revoked.
- **Fix:** Grant **Calendar** permission in Android App Info or inside Habitat Companion → Agenda. `CalendarObserverController` gates every `registerContentObserver` call behind a runtime permission check and halts retries if `SecurityException` occurs.

---

## Google OAuth error `UNREGISTERED_ON_API_CONSOLE`

- **Cause:** The APK's signing keystore **SHA-1** or package name (`com.habitat.companion.mcodot`) does not match an Android OAuth client in your Google Cloud project, or the account is missing from **Test users**.
- **Fix:**
  1. Extract the exact SHA-1 of the installed APK's keystore (`keytool -list -v ...`).
  2. Register an Android OAuth client with package `com.habitat.companion.mcodot` and that SHA-1 in Google Cloud Console.
  3. Add your Google account under **OAuth consent screen → Test users**.
  4. See [docs/SETUP.md](SETUP.md) Section 3.

---

## Gemini verification `SocketTimeoutException` or HTTP `400`

- **SocketTimeoutException:**
  - Confirm you are using a Flash model (`gemini-2.5-flash` or `gemini-3-*`), where Habitat Companion sends `thinkingBudget: 0` / `thinkingLevel: "MINIMAL"` so requests don't stall on default dynamic thinking budgets.
  - Check network reachability (verify timeout is `60s`, model discovery is `15s`).
  - Tap **Retry** on pending proofs in **Log Hub → Proofs** — failed uploads are preserved and retryable.
- **HTTP `400`:**
  - Pro/older/custom models may reject `thinkingConfig` or `mediaResolution`; Habitat Companion omits them for unsupported model families. Switch to a standard Gemini Flash model discovered by **List Models** and verify your API key is valid.

---

## `INSTALL_FAILED_UPDATE_INCOMPATIBLE`

- **Cause:** The APK you are installing is signed with a different keystore than the currently installed copy.
- **Fix:** Either sign with the original keystore, or export a manual `.jsonl` backup from Settings before uninstalling the old copy and installing the new build. Never mix debug keystores from different machines/CI secrets.

---

## Empty or stale AnkiDroid deck counts

- **Cause:** AnkiDroid permission not granted, local AnkiDroid database not yet synced with AnkiWeb, or deck has zero non-suspended cards.
- **Fix:**
  1. Grant AnkiDroid database permission in Habitat Companion → **Quests → Anki**.
  2. Open **AnkiDroid** and run **Sync** so local card counts match your latest reviews.
  3. Empty decks (0 non-suspended cards) are intentionally rejected from auto-claiming `CLEAR_DECKS`.

---

## Older proof photos missing or not syncing across devices

- **Cause:** Captures live inside app-private storage (`filesDir/proof_captures/proof_<sha256>.jpg`). Uninstalling the app deletes them, and `wifiOnlyProofPhotos` pauses photo sync on cellular connections.
- **Fix:** Check **Settings → Sync** to confirm `PROOF_PHOTOS` is enabled and disable `wifiOnlyProofPhotos` if you want cellular sync. Note: `SyncCoordinator` checks `filesDir/proofs/` first and falls back to each record's canonical `filePath`.

---

## Auto re-lock alarms delayed or background sync stops

- **Cause:** Samsung One UI or Honor MagicOS battery optimization killed the background process or deferred exact alarms.
- **Fix:** Set **Battery → Unrestricted** (Samsung) or **App launch → Manual** with all three toggles ON (Honor), exclude **Habitat Companion** and **Curbox** from sleeping apps, and verify **Alarms & reminders** permission is enabled. See [docs/SETUP.md](SETUP.md) Section 9.

---

## `5m Emergency Override` button is disabled or shows cooldown

- **Cause:** An Emergency Override was already triggered within the configured cooldown window (`emergencyOverrideCooldownMinutes`, default `120 min`), including synced `EMERGENCY_OVERRIDE` events from a paired device.
- **Fix:** Wait until the displayed cooldown expires. Early re-locking an Emergency Override window intentionally grants `0` minutes refunded and preserves the immutable `EMERGENCY_OVERRIDE` audit record.

---

## Proof verification returns retryable error (`challenge_matched` / `task_matched`)

- **Cause:** The model omitted or returned a non-boolean value for either mandatory anti-cheat field (`challenge_matched` hand pose or `task_matched` workspace/task content). Habitat Companion fails closed rather than falling back to `verified` so zero Bum Time can be minted on an incomplete verdict.
- **Fix:** Retry the verification from **Log Hub → Proofs**, confirm you are using a Gemini Flash model (`thinkingBudget: 0` / `MINIMAL`), and ensure both your hand pose and study material are clearly framed in good lighting.

---

## Bum Time / Emergency Override hits `0:00` while screen is off

- **Fix:** Confirm **Alarms & reminders** permission (`SCHEDULE_EXACT_ALARM`) and OEM background exemptions are active. `PassReconciler` reconciles `TimeBankStore.activeBumWindow` independently of `OwnedPass` grants on exact alarm, `BOOT_COMPLETED`, app update, time/timezone change, and foreground resume.

---

## Weekend Piggy Bank is locked on weekdays

- **Cause:** Unused positive `TODAY` minutes sweep into `WEEKEND_PIGGY_BANK` at midnight (`12:00 AM` default), and spending from the Piggy Bank is gated to your configured `WeekendPreset` (`FRI_SAT` Fri–Sat by default, or `SAT_SUN`).
- **Fix:** Earn `TODAY` minutes for weekday breaks, or wait until your weekend window opens. Switching `WeekendPreset` from `FRI_SAT` to another preset counts as a looser rule change and is held behind `SettingsChangeDelay`.

---

## Home card artwork looks faint or shows Focus plate instead of Weekly Boss

- **Cause:** **`With Art | Clean`** is completely independent of **Challenges & Bosses**. When **`Home Card Artwork`** is set to **`Current Week Boss`** while **Challenges & Bosses** is OFF, Habitat automatically falls back to **`Archival Focus Art`**.
- **Fix:** Open **Settings → Appearance & Feel → Home Card Artwork**, confirm **With Art** is active, pick **`Archival Focus Art`** (or turn **Challenges & Bosses** ON for **`Current Week Boss`**), and tap **Swap Engraving** to cycle between the 11 Focus plates.

---

## Dismissed tip banner or skipped a Walkthrough Tour step

- **Fix:** Tap **`?`** in the **Settings** header (or scroll to the footer in **Settings**) to **Replay Guided Tour** (`Quick Start`, `Curbox Setup`, `Customize Feel & Art`, or `Bosses & Skill Tree`) or **Reset Dismissed Tips**.


---

## Rule or cap edit stays pending (`SettingsChangeDelay`) or pauses across reboot

- **Cause:** Weakening lockdown rules (raising daily caps, cutting override penalty/cooldown, changing `WeekendPreset`, raising payout rates, or disabling pose check) requires waiting out the configured monotonic cooldown (`SystemClock.elapsedRealtime()`). If the device reboots while a delayed change is queued, monotonic elapsed time resets, so the store conservatively resets the timer or requires re-applying on resume.
- **Fix:** Leave the pending change queued until the countdown hits `Ready`, then tap **Apply**. Stricter edits (e.g., lowering caps or raising penalties) apply immediately and cancel looser pending changes for the same rule key.

---

## Daily category cap reached (`0m` Bum Time minted while XP records)

- **Cause:** Each earn category (`[CAT:LAB]`, `[CAT:LECTURE]`, `[CAT:TASK]`, `Anki`, `Focus`, `Boss`) enforces a daily cap in `TimeBankRules`.
- **Fix:** This is intentional anti-binge behavior — task completion and RPG XP still record normally, while Bum Time minting is clamped (`0m`) for that category until the `12:00 AM` logical-day rollover. Earn from another category or adjust caps via Settings (subject to Change Delay if increased).

---

## AnkiDroid daily progress resets at `4:00 AM` while Habitat rolls over at `12:00 AM`

- **Cause:** Habitat rolls over logical days at `rolloverHour = 0` (`12:00 AM`), whereas AnkiDroid defaults to starting its study day at `4:00 AM`.
- **Fix:** Between `12:00 AM` and `3:59 AM`, AnkiDroid still groups new reviews under the prior Anki day. Either align AnkiDroid's *New day starts at* preference or complete late-night reviews before `12:00 AM`.

---

## Gemini Schedule Import rejects file (`> 8 MB`) or fails schema validation

- **Cause:** `ScheduleImportEngine` caps input images/PDFs at `8 MB` (`schedule_import_tmp/` is cleaned up automatically), blocks empty/non-JSON responses, and rejects items without valid `yyyy-MM-dd` dates or allowed categories.
- **Fix:** Crop screenshots or split large syllabus PDFs under `8 MB`, confirm a valid Gemini Flash model + BYOK key in **Settings → AI Proof**, and retry from **Quests → Import**.

---

## Instant LAN Sync shows `ISOLATED_OR_UNAVAILABLE` on campus/public Wi-Fi

- **Cause:** Many university, dorm, and cafe routers block peer-to-peer mDNS/TCP traffic between clients on the same SSID (AP/client isolation), raising `ConnectException` / `SocketTimeoutException` / `NoRouteToHostException`.
- **Fix:** `LanSyncEngine` degrades gracefully without crashing — simply switch to or leave **Google Drive (`appDataFolder`)** active on cellular or home Wi-Fi, and use **Pairing Key Vault via Drive** instead of local LAN when client isolation is enabled.

---

## Pairing Key Vault locked out or expired

- **Cause:** Encrypted pairing blobs (`vault_<id>.enc.json`) expire strictly after **5 minutes** (`PairingKeyVault.VAULT_TTL_MS`) and permanently invalidate the active session after **5 failed code attempts**.
- **Fix:** Generate a fresh one-time pairing code on the sender device and verify characters (`PAIRING_ALPHABET` already excludes ambiguous `0`, `O`, `1`, `I`, `l`).

---

## Sync shows `CAP_CLAMPED` or `CLOCK_SKEW_CLAMPED` in Conflict Audit Log

- **Cause:** Two devices earned offline inside the same daily category exceeding the configured daily cap (so `planPostMergeCapClamping()` inserted an idempotent `-Xm` `CAP_CLAMPED` offset), or an incoming envelope carried a future timestamp `> 5m` / oversized unlock duration.
- **Fix:** Inspect the transparent **Conflict Audit Log** inside **Settings → Sync & Backup** to verify which device and category triggered the clamp. Everything converges deterministically across both devices.

---

## Aspect Tree feels zoomed off-center or Unlock button stays disabled

- **Cause:** Pan/pinch gestures can move the virtual constellation off the viewport, or a selected node is missing upstream prerequisites or points (`aspect_unlock_button` disables deterministically and `unlockSkillNode()` prevents double-spends).
- **Fix:** Tap **Fit** (`aspect_zoom_fit`) or **Center on Core** (`aspect_zoom_reset`), use the top **Branch Jump** chips, or switch to **List** mode to browse collapsible branches with progress bars. On tablets (`>= 600.dp`), the node inspector stays docked on the right side.

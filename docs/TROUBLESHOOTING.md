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

# Setup Guide

This guide covers end-to-end setup for both **developers building from source** and **users installing on phone + tablet**. Zero paid services or billing cards are required.

---

## 1. Prerequisites (Developers)

- **JDK 21** (CI uses Temurin 21; Gradle compiles to Java 17 bytecode)
- **Android SDK:** `compileSdk 37`, `buildToolsVersion 36.0.0`, `targetSdk 36`, `minSdk 26`
- **Build & Test:**
  ```bash
  ./gradlew :app:testDebugUnitTest      # Run all JVM unit tests
  ./gradlew :app:assembleDebug          # Build debug APK
  ./gradlew :app:minifyReleaseWithR8    # Verify R8 shrink/keep rules
  ```

---

## 2. Signing Keystore & SHA-1

To use Google OAuth (Google Tasks and/or Google Drive `appDataFolder`), Google Cloud Console needs the **package name** and **SHA-1 fingerprint** of the keystore signing your APK.

- **Package name (`applicationId`):** `com.habitat.companion.mcodot`
- **Print SHA-1 from your debug keystore:**
  ```bash
  keytool -list -v -keystore <PATH_TO_KEYSTORE> -alias <KEY_ALIAS> -storepass <PASSWORD>
  ```
- Copy the `SHA1:` value (`<YOUR_KEYSTORE_SHA1>`).
- **CI Builds:** `.github/workflows/android-debug.yml` decodes `${{ secrets.DEBUG_KEYSTORE_BASE64 }}` at build time. Never commit `.jks`, `.keystore`, `debug.keystore`, or `debug.keystore.base64` files.
- **Warning:** Installing a build signed with a *different* keystore over an existing install triggers `INSTALL_FAILED_UPDATE_INCOMPATIBLE`.

---

## 3. Google Cloud Console OAuth (Free — Zero Billing Card)

Required **only** if you want Google Tasks sync and/or Google Drive `appDataFolder` cross-device sync. (SAF/Syncthing and manual `.jsonl` sync work with zero Google setup.)

1. Create a project in [Google Cloud Console](https://console.cloud.google.com/) — **do not attach a billing account**.
2. Enable these APIs under **APIs & Services → Library**:
   - **Google Tasks API**
   - **Google Drive API**
3. Configure **OAuth consent screen**:
   - User type: **External** (Testing mode is completely free).
   - Add scopes:
     - `https://www.googleapis.com/auth/tasks`
     - `https://www.googleapis.com/auth/drive.appdata`
   - Under **Test users**, add every Google account that will sign in (e.g., `<your-email@example.com>`).
4. Under **APIs & Services → Credentials → Create Credentials → OAuth client ID**:
   - Application type: **Android**
   - Package name: `com.habitat.companion.mcodot`
   - SHA-1 certificate fingerprint: `<YOUR_KEYSTORE_SHA1>`
5. Create a separate Android OAuth client for each distinct signing keystore you use (debug vs release).
6. Note: Disconnecting Google Tasks inside Habitat Companion intentionally does **not** call `revokeAccess()`, so Drive `appDataFolder` sync keeps working uninterrupted.

---

## 4. Curbox API v7 Setup & Group ID Mapping

1. Install a Curbox build that exposes **API v7** (`api.BIND` service and `REQUEST_PERMISSION` activity).
   - *Note:* Play Store and open-source/debug Curbox builds may differ in package name or API availability. Habitat Companion scans installed candidates and reports any build missing `api.BIND`.
2. In Curbox, turn on **Reducers → Advanced → Curbox API → Allow other apps** (also guided step-by-step inside Habitat Companion → **Settings → Lock & Curbox**).
3. Open Habitat Companion → **Settings → System APIs**, select your Curbox package if multiple are installed, and tap **Approve / Connect**.
   - Permission approval launches `ACTION_REQUEST_PERMISSION` **without** `FLAG_ACTIVITY_NEW_TASK` so Curbox verifies `callingPackage` and returns the result reliably.
4. *(Optional)* In Curbox, add **Habitat Companion** as an Unlock Requirement Plugin (`CurboxUnlockConditionActivity`) to gate group unlocks behind live camera AI proof.
5. **Map local Curbox group IDs:** Open **Settings → Lock & Curbox** on **each** device and map logical tiers (**`Tier 1`**, **`Tier 2`**, plus legacy `Social`, `Video`, `Games`, `Study Allowlist`) to that device's own Curbox group IDs (Focus / App Blocker / Grayscale / Keyword targets). If a device only defines one group, `resolveTierTargets()` falls back cleanly to that group. Because IDs differ per install, `SyncMergeEngine` explicitly strips and blocks any Curbox/tier mapping keys from cross-device sync envelopes.
6. **Review Essentials Allowlist:** Confirm critical apps (utilities, Uber, banking, WhatsApp, Messenger, tablet/laptop Telegram) stay excluded from Curbox distraction groups using the **Essentials Allowlist Checklist**.
7. **Interactive Walkthrough:** Tap **`?`** in the **Settings** header anytime to launch the 8-step **Quick Start Tour** or optional mini-tours (`Curbox Setup`, `Customize Feel & Art`, `Bosses & Skill Tree`).

---

## 5. Shizuku / Sui Setup (Optional, Independent)

Shizuku API `13.1.5` is tracked completely independently of Curbox (works with both **Shizuku** and **Sui**):

1. Install and start **Shizuku** (via Wireless Debugging or ADB on your device) or **Sui** (rooted).
2. In Habitat Companion → **Settings → System APIs**, tap the Shizuku status/authorize action.
3. Approve Habitat Companion inside the Shizuku permission prompt.

---

## 6. Calendar Permissions (`READ` / `WRITE`)

1. Grant `READ_CALENDAR` (and `WRITE_CALENDAR` if exporting tasks to calendar) when prompted from the Agenda tab or Settings.
2. Habitat Companion registers its `ContentObserver` only after verifying `READ_CALENDAR`, preventing `CalendarProvider2 SecurityException` log spam when denied.
3. `ALL_DAY = 1` events are converted strictly using **UTC midnight** (`ZoneOffset.UTC`), preventing one-day shifts across positive or negative UTC time zones.

---

## 7. AnkiDroid Setup (Read-Only)

1. Install **AnkiDroid** and ensure your collection is synced (see the sync-freshness note in [VERIFICATION.md](VERIFICATION.md)).
2. Open Habitat Companion → **Quests → Anki** (or Settings) and grant the AnkiDroid database permission (`com.ichi2.anki.permission.READ_WRITE_DATABASE`).
3. **Read-only guarantee:** Habitat Companion only reads deck metadata and card counts via `FlashCardsContract` — it never modifies, suspends, or deletes Anki cards.
4. **Rollover note (`4:00 AM` vs `12:00 AM`):** Habitat rolls over `TODAY` → `WEEKEND_PIGGY_BANK` at **`12:00 AM`** (`rolloverHour = 0`), while AnkiDroid's default *New day starts at* setting is **`4:00 AM`**. Between `12:00 AM` and `3:59 AM`, AnkiDroid may still count reviews in the previous Anki day until `4:00 AM`; set AnkiDroid's rollover to match or keep that 4-hour offset in mind.

---

## 8. Gemini API Key (BYOK — Free Tier)

1. Create your own free API key in [Google AI Studio](https://aistudio.google.com/).
2. Open Habitat Companion → **Settings → AI Proof**, paste the key, and tap **Test & Save**.
3. Your key is encrypted with AES-256-GCM using Android Keystore (`habitat_gemini_prefs.xml`), excluded from cloud backups, and sent strictly via the `x-goog-api-key` HTTP header.
4. Habitat Companion discovers available models automatically and caches the list for 24 hours.
5. Once saved, you can also import screenshots or PDFs (`<= 8 MB`) of course schedules from **Quests → Import** (`ScheduleImportSheet`), review/edit every parsed date and `[CAT:*]` category tag, and batch-create tasks + optional calendar events.

---

## 9. OEM Background & Battery Exemptions (Critical for Auto Re-Lock)

Aggressive OEM task killers can delay `PassExpiryReceiver` exact alarms and periodic `SyncWorker` runs. Apply these settings on each device:

### Samsung One UI (Phones & Tablets)
1. **Settings → Apps → Habitat Companion → Battery → Unrestricted**.
2. **Settings → Device care → Battery → Background usage limits → Never auto sleeping apps** → add **Habitat Companion** (and **Curbox**).
3. Ensure **Alarms & reminders** permission is allowed (`SCHEDULE_EXACT_ALARM`).

### Honor MagicOS (Tablets & Phones)
1. **Settings → Apps → Apps → Habitat Companion → Power usage details → App launch**: switch **Manage automatically** **OFF**, then enable **Auto-launch**, **Secondary launch**, and **Run in background**.
2. **Settings → Battery → More battery settings → Stay connected when device sleeps** (recommended for reliable cross-device sync).
3. Open **Recent apps** and swipe down / lock **Habitat Companion** and **Curbox** so clearing recents does not kill active focus sessions.

---

## 10. Instant LAN Sync & One-Time Pairing-Code Key Vault

To pair your Phone and Tablet and share your BYOK Gemini key + LAN encryption key with zero plaintext storage:

1. Connect both devices to the same Wi-Fi network (note: campus/public Wi-Fi with AP client isolation may block multicast discovery — enter the peer's manual **`IP:Port`** using deterministic port **`47821`**, or switch to **Google Drive `appDataFolder`** which works on Wi-Fi and mobile data).
2. Open **Settings → Sync & Devices** (renders inline in the tablet right pane) and tap **`+ Register / Pair Device`**:
   - **Tab 1 — Cloud Sync (Recommended):** Uses Google Drive `appDataFolder` (`https://www.googleapis.com/auth/drive.appdata`) with a compact `devices.json` registry so both devices appear automatically by name. *(If you previously granted only Google Tasks scope or enabled only Tasks API in Google Cloud Console, enable **Google Drive API**, add the `drive.appdata` scope, and re-consent once on each device.)*
   - **Tab 2 — Same Wi-Fi / LAN Pairing:** Generates a **6-digit code + scannable QR payload** (`5m` TTL, PBKDF2-HMAC-SHA256 + AES-256-GCM, optional Gemini API key transfer toggle) on fixed port **`47821`**, plus a manual **`IP:Port`** fallback.
3. For zero-Google cloud-free sync, choose **Synced Folder (SAF / Syncthing)** and point both devices at the same Syncthing-managed folder.
4. Every sync run records a plain-English receipt in **Recent Sync Activity** (e.g., `"Received 2 tasks, 1 theme update from Honor Pad 10"`).


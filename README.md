# Habitat Companion

A self-hosted Android focus companion that turns verified study sessions, AnkiDroid reviews, and AI-checked camera proofs into earned distraction-free unlock time ("Bum Time") across phone and tablet. Zero subscriptions, zero telemetry, 100% free and Bring-Your-Own-Key (BYOK).

![Platform](https://img.shields.io/badge/Android-14--16%20(min%208.0)-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4)
![Cost](https://img.shields.io/badge/Cost-100%25%20Free%20%2F%20BYOK-0F9D58)
![Tests](https://img.shields.io/badge/Unit%20Tests-204%2F204-success)

---

## Core Loop

```mermaid
flowchart LR
    A[Phone + Tablet Locked<br/>via Curbox] --> B[Study Focus / Tasks /<br/>AnkiDroid Reviews]
    B --> C[Verify Proof<br/>Camera AI or AnkiDroid]
    C --> D[Earn Bum Time<br/>& RPG Gold / XP]
    D --> E[Unlock Both Devices<br/>Time Bank Window]
    E --> F[Auto Re-Lock<br/>Alarm + Reconciler]
    F --> A
```

---

## Screenshots

Real device screenshots can be dropped into `docs/assets/` using the filenames below:

| Lock Home | Quests & Anki | Camera Proof | Settings |
| :---: | :---: | :---: | :---: |
| `docs/assets/lock-home.png` | `docs/assets/quests-anki.png` | `docs/assets/camera-proof.png` | `docs/assets/settings.png` |
| *Screenshot pending* | *Screenshot pending* | *Screenshot pending* | *Screenshot pending* |

---

## Implemented Capabilities

Every capability listed below is implemented and verified on disk across 31 test suites (**204/204** passing):

| Capability | Verified Implementation |
| :--- | :--- |
| **App Locking & Focus** | Curbox API v7 AIDL IPC bridge, `ICurboxListener` live push stream, two-phase `PassTransactionEngine` with rollback, `CurboxClient.applyLockdownState()` (Tier 1 / Tier 2 with single-group fallback), `0:00` Bum Time / Emergency Override auto re-lock & `12:00 AM` rollover via `PassAlarmScheduler` + `PassExpiryReceiver` + `PassReconciler`, **Essentials Allowlist Checklist**, active focus foreground service, monotonic **`SettingsChangeDelayStore`** (`30s`–`24h`, `BOOT_COUNT` + elapsed-time reboot guard, "stricter now, looser later") |
| **Time Bank & RPG Economy** | Pure-JVM `TimeBankEngine` (`eventId`-deduplicated mint/spend/bucket-aware early re-lock refund), `12:00 AM` sharp rollover (`Africa/Cairo`), **`WEEKEND_PIGGY_BANK`** (`Fri–Sat` Egypt default / delayed switch to `Sat–Sun`), **Daily Category Earn Caps** (`LAB` `30m`, `LECTURE` `20m`, `TASK` `40m`, `ANKI` `25m`) + post-merge `CAP_CLAMPED` / `OVERDRAFT_CLAMPED` enforcement, **`5m Emergency Override`**, **Vacation / Day-Pass 3-Gate Cross-Check** (Calendar + Tasks + live fail-closed Gemini Risk) with `Mutex` double-tap guard, Home **`Eat the Frog`** & **`Daily Boost`**, Shop, append-only SQLite ledger, opt-in **Challenges & Bosses** (hiding chrome preserves XP/level/skill tree/boss history) |
| **Verification & Anti-Cheat** | CameraX `1.7.0` (`PreviewView.COMPATIBLE`), atomic SHA-256 `proof_captures/proof_<sha256>.jpg`, EXIF flips, Gemini BYOK verifier (`flash-lite`, `15s`/`60s`, `thinkingBudget: 0`, strict boolean `challenge_matched` & `task_matched`, `confidence >= 0.70`, zero Bum Time on `Rejected`/`Pending`/`Error`), untimed **`End-of-Unit Block`** (`WORK_SNAPSHOT` & `MCQ_SUMMARY`), persisted `TaskProofGate`, fail-closed `CurboxUnlockConditionActivity` |
| **Tasks, Calendar & Anki** | Android `CalendarContract` read/write (UTC-midnight `ALL_DAY=1` safe), Google Tasks OAuth (`tasks` scope), read-only two-stage AnkiDroid (`anki_daily_` +`15m`, `anki_clear_` +`10m` extra, empty-deck guard, `rated:1` footnote), BYOK Gemini **Import Schedule** (pasted text or SAF image/PDF, `8 MB` cap, editable preview, `[CAT:...]` tagging, optional Calendar write), `Today | Upcoming | Anytime | Done | Anki` task tabs + Proof Gallery access |
| **Cross-Device Sync & Security** | **6-layer `SyncMergeEngine`** (`eventId` dedupe, post-merge category cap + non-negative overdraft clamping, monotonic `AI_VERIFIED` & tombstones, wall-clock `LockdownSyncState` & Emergency Override cooldown propagation, `5m` clock-tamper/unlock-window clamping with inspectable **Conflict Audit Log**, secret stripping), **Layer 1 Instant LAN Sync** (`NsdManager` `_habitat-sync._tcp.` + AES-256-GCM frames & replay guard), **Pairing-Code Encrypted Gemini Key Vault** (`PBKDF2WithHmacSHA256 >= 100k`, `5m` TTL, `5`-attempt lockout, LAN or Drive `appDataFolder`), Google Drive `appDataFolder`, SAF/Syncthing, manual `.jsonl`, `WorkManager` (`pruneWork()` + `UPDATE`), per-device `LocalCurboxGroupMap` |
| **Privileged API Bridge** | Independent Shizuku API `13.1.5` manager & `ShizukuUserService` (works with Shizuku and Sui) |
| **Theming & Adaptive UI** | Curbox-serious **5-tab shell** (`Home | Tasks | Shop | More | Settings`) defaulting to `PAPER` / `LIGHT` / `NORMAL_SOFT` (no animated dot-matrix background, atmospheric dust gated strictly to opt-in **Abyssal Mode**), two-stage **Tonal-Mask + Weighted Stipple Engraving Engine** (52 curated weekly bosses across 4 Acts + 11 upgraded Focus artworks, bounded `2/4/16` LRU `ImageBitmap` cache, off-thread `Dispatchers.Default` baking, `onTrimMemory()`/`onLowMemory()` eviction, GPU-only tap feedback, **3-mode `WINDOW | HALF_SCREEN | FULL_SCREEN` zoomable showcase** & filterable 52-Week Codex), reworked **Aspect Tree** (cached DAG `Path`/`PathEffect`, polarity-aware `PAPER`/Abyssal accents, 4-state upstream/downstream chain highlight, tier shapes, collapsible branch list, `COMPACT` sheet vs `EXPANDED` side inspector pane, atomic double-tap-safe unlock, boss weakness chip direct jump), Material 3 dynamic/custom themes, **`SyncedAppearanceState`** cross-device theme LWW sync, 9 switchable adaptive launcher icons, `COMPACT` vs `EXPANDED` phone/tablet layouts |

---

## Tech Stack & Requirements

All versions below match `gradle/libs.versions.toml`, `gradle/wrapper/gradle-wrapper.properties`, and `app/build.gradle.kts` exactly:

- **Build:** AGP `9.1.0`, Gradle `9.3.1`, Kotlin `2.2.10`
- **SDK:** `compileSdk 37`, `buildToolsVersion 36.0.0`, `targetSdk 36`, `minSdk 26` (verified primary UX: Android 14–16)
- **JDK:** Build with JDK `21` (Temurin in CI) → compiles to Java `17` bytecode (`JvmTarget.JVM_17`)
- **UI:** Jetpack Compose (`1.9.4`), Material 3 (`1.5.0`), Activity Compose (`1.11.0`), Lifecycle (`2.9.4`), SplashScreen (`1.0.1`)
- **Persistence & Serialization:** SQLite (`LedgerDatabase`, `HabitatTasksDatabase`), DataStore Preferences (`1.1.4`), `kotlinx.serialization.json` (`1.8.1`), Coroutines (`1.10.2`)
- **Camera:** CameraX `1.7.0` (`core`, `camera2`, `lifecycle`, `view`, `compose`, `viewfinder-compose`)
- **System Bridges:** Curbox API `v7` (AIDL), Shizuku API `13.1.5` (`api` + `provider`, compatible with Shizuku & Sui), AnkiDroid `FlashCardsContract` (read-only)
- **Sync & Auth:** WorkManager `2.10.0`, DocumentFile `1.0.1`, Google Identity `play-services-auth:21.3.0` (`tasks` + `drive.appdata`)

> **Curbox Build Note:** Play Store and open-source/GitHub/debug builds of Curbox can differ in package name or API exposure (`api.BIND` / `REQUEST_PERMISSION`). Habitat Companion discovers installed candidate packages and warns when an installed build does not expose the Curbox API v7 service.

---

## Quick Start

### For Users / Friends

1. Install the APK (`com.habitat.companion.mcodot`) on your phone and/or tablet.
2. Open **Curbox**, enable **Allow other apps** (API access), then open Habitat Companion → **Settings → System APIs** to approve the Curbox bridge.
3. Map your device's **local Curbox group IDs** (`Tier 1`, `Tier 2`, plus legacy `Social`, `Video`, `Games`, `Study Allowlist` with single-group fallback) inside Sync/Lock settings — group IDs differ per install and are never overwritten by sync. Review the **Essentials Allowlist Checklist** (utilities, Uber, banking, WhatsApp, Messenger, tablet/laptop Telegram).
4. *(Optional)* Install and start **Shizuku** (or Sui), then authorize Habitat Companion in Shizuku.
5. Grant **Calendar**, **AnkiDroid** (read-only database permission), and **Camera** permissions when prompted.
6. *(Optional)* Add your own free **Gemini API key** in **Settings → AI Proof** (stored encrypted via Android Keystore, sent only via `x-goog-api-key` header).
7. Disable battery optimization and enable unrestricted background run on **Samsung One UI** and **Honor MagicOS** so auto re-lock alarms fire on time. See [docs/SETUP.md](docs/SETUP.md) for step-by-step screenshots/instructions.

### For Developers

```bash
# Requires JDK 21 (builds Java 17 bytecode) and Android SDK 36/37
./gradlew :app:testDebugUnitTest      # Run all JVM unit tests (204 tests)
./gradlew :app:assembleDebug          # Build debug APK
./gradlew :app:minifyReleaseWithR8    # Verify R8 shrinking & keep rules
```

For signing setup, OAuth console configuration (zero billing card required), and device-specific battery guides, see [docs/SETUP.md](docs/SETUP.md).

---

## Repository Structure

Single-module Android project (`settings.gradle.kts` includes `:app`):

```text
.
├── .github/
│   ├── ISSUE_TEMPLATE/bug_report.md
│   ├── PULL_REQUEST_TEMPLATE.md
│   └── workflows/android-debug.yml
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── aidl/neth/iecal/curbox/api/
│       │   │   ├── ICurboxApi.aidl
│       │   │   └── ICurboxListener.aidl
│       │   ├── java/com/habitat/companion/
│       │   │   ├── app/           # HabitatCompanionApp, MainActivity, AppContainer, PassTransactionEngine
│       │   │   ├── core/          # curbox, database, diag, runtime, shizuku, sync, theme
│       │   │   ├── feature/       # anki, lockdown, proofs, rpg, settings, tasks
│       │   │   └── ui/            # components/ (shared widgets & nav chrome), state/ (ViewModel, contracts, HabitatRepositories)
│       │   ├── kotlin/com/habitat/companion/
│       │   │   ├── ledger/        # Pure-JVM ledger models, RpgEngine, PassTargets, DerivedUiState
│       │   │   └── plugin/        # Pure-JVM PluginContracts & PluginRegistry
│       │   └── res/               # drawables, bundled fonts (cinzel, jetbrains_mono), adaptive icons, values, xml backup rules
│       └── test/kotlin/com/habitat/companion/
│           ├── core/              # curbox, database, ledger, shizuku, sync
│           └── feature/           # anki, lockdown, proofs, tasks
├── docs/
│   ├── ARCHITECTURE.md
│   ├── CHANGELOG.md
│   ├── LOCKDOWN_AND_ECONOMY.md
│   ├── PLUGIN_SDK.md
│   ├── SETUP.md
│   ├── SYNC_AND_SECURITY.md
│   ├── TROUBLESHOOTING.md
│   ├── UI_AND_THEMING.md
│   ├── VERIFICATION.md
│   └── assets/.gitkeep
├── gradle/libs.versions.toml
├── CONTRIBUTING.md
├── README.md
└── SECURITY.md
```

---

## Privacy, Backup & Security Summary

- **Zero Telemetry & Zero Subscriptions:** No analytics SDKs, no developer backend, no billing card required.
- **BYOK Gemini Key:** Your personal API key is encrypted with AES-256-GCM via Android Keystore and transmitted solely in the `x-goog-api-key` HTTP header.
- **Backup & Device-Transfer Exclusions:** Both `app/src/main/res/xml/backup_rules.xml` and `app/src/main/res/xml/data_extraction_rules.xml` exclude these 4 sensitive preference files verbatim:
  - `habitat_gemini_prefs.xml`
  - `habitat_google_tasks_prefs.xml`
  - `habitat_drive_auth_prefs.xml`
  - `habitat_sync_prefs.xml`
- **Read-Only AnkiDroid:** Reads deck counts only — never mutates, suspends, or deletes Anki cards.

Read the full data-flow and threat model in [docs/SYNC_AND_SECURITY.md](docs/SYNC_AND_SECURITY.md) and vulnerability reporting guidance in [SECURITY.md](SECURITY.md).

---

## Documentation Index

| Document | Purpose |
| :--- | :--- |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Single-module `core/` + `feature/` layout, Mermaid data-flow, frozen contracts, dispatchers, adaptive layout |
| [docs/LOCKDOWN_AND_ECONOMY.md](docs/LOCKDOWN_AND_ECONOMY.md) | `TimeBankEngine`, `LockdownState`, earn formulas, `TaskProofGate`, daily caps, Piggy Bank & Vacation Day-Pass rules |
| [docs/UI_AND_THEMING.md](docs/UI_AND_THEMING.md) | 5-tab Curbox-serious shell, `ThemeRegistry` presets, cached Boss stipples, opt-in Abyssal/Bosses toggles, icons |
| [docs/SETUP.md](docs/SETUP.md) | Signing keystore, Google Cloud OAuth, Curbox v7, Shizuku, Anki, Gemini BYOK, OEM battery guides |
| [docs/SYNC_AND_SECURITY.md](docs/SYNC_AND_SECURITY.md) | 6-layer `SyncMergeEngine`, Instant LAN sync, pairing key vault, Drive/SAF/`.jsonl`, backup exclusions |
| [docs/VERIFICATION.md](docs/VERIFICATION.md) | CameraX pipeline, SHA-256 atomic storage, EXIF flips, Gemini verifier, fail-closed unlock plugin, Anki |
| [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md) | Verified fixes for common Curbox, Calendar, OAuth, Gemini, APK, Anki, and OEM issues |
| [docs/PLUGIN_SDK.md](docs/PLUGIN_SDK.md) | Current in-module plugin contracts (`PluginContracts.kt`, `ProofPlugin.kt`) |
| [docs/CHANGELOG.md](docs/CHANGELOG.md) | Project changelog (Keep a Changelog format) |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Local dev workflow, KDoc & doc standards, PR checks |
| [SECURITY.md](SECURITY.md) | Security boundaries and private reporting process |

---

## License

**[License pending — choose before public release]**

No `LICENSE` file is committed yet. Before publishing publicly or distributing APKs/binaries, select a license and verify compatibility with upstream dependencies (including Shizuku API and Curbox AIDL integration terms).

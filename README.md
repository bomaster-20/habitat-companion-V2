# Habitat Companion

A self-hosted Android focus companion that turns verified study sessions, AnkiDroid reviews, and AI-checked camera proofs into earned distraction-free unlock time ("Bum Time") across phone and tablet. Zero subscriptions, zero telemetry, 100% free and Bring-Your-Own-Key (BYOK).

![Platform](https://img.shields.io/badge/Android-14--16%20(min%208.0)-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4)
![Cost](https://img.shields.io/badge/Cost-100%25%20Free%20%2F%20BYOK-0F9D58)
![Tests](https://img.shields.io/badge/Unit%20Tests-148%2F148-success)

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

## Features & Roadmap

Only implemented and verified functionality appears under **Implemented Today**. Unbuilt items stay strictly under **Planned**.

| Capability | Implemented Today | Planned (Phases 1B–4) |
| :--- | :--- | :--- |
| **App Locking & Focus** | Curbox API v7 AIDL IPC bridge, `ICurboxListener` live push stream, two-phase `PassTransactionEngine` with rollback, `PassAlarmScheduler` + `PassExpiryReceiver` + `PassReconciler`, active focus foreground service | Expanded automated multi-device focus triggers and schedule-bound lock profiles *(Phase 1B / 2)* |
| **Time Bank & RPG Economy** | Pure-JVM `TimeBankEngine` (`eventId`-deduplicated mint/spend/early re-lock refund), fatigue-adjusted Gold exchange, weekly Bosses, Skill Tree, Shop, append-only SQLite ledger (`habitat_companion_ledger.db`) | Expanded plugin SDK extraction and community earn/gate modules *(Phase 2)* |
| **Verification & Anti-Cheat** | CameraX `1.7.0` (`PreviewView.COMPATIBLE`), atomic SHA-256 `proof_captures/proof_<sha256>.jpg`, EXIF rotation & mirror flip handling, Gemini BYOK verifier (`thinkingBudget: 0` / `MINIMAL`, prompt-injection guard, finger-count regex), fail-closed `CurboxUnlockConditionActivity` | On-device liveness heuristics and richer proof challenge packs *(Phase 2 / 4)* |
| **Tasks, Calendar & Anki** | Android `CalendarContract` read/write (UTC-midnight `ALL_DAY=1` safe, permission-gated observer), Google Tasks OAuth (`tasks` scope, non-destructive disconnect), read-only AnkiDroid `FlashCardsContract` deck/card counts | Deeper two-way scheduling automations *(Phase 2)* |
| **Cross-Device Sync** | `SyncMergeEngine` with Lamport LWW `(lamportClock, updatedAtMs, originDeviceId)`, Google Drive `appDataFolder`, SAF/Syncthing folder transport, manual `.jsonl` export/import, `WorkManager` periodic sync, per-device `LocalCurboxGroupMap` | Direct LAN / pairing-code encrypted vault sync without cloud storage *(Phase 3)* |
| **Privileged API Bridge** | Independent Shizuku API `13.1.5` manager & `ShizukuUserService` (works with Shizuku and Sui) | Additional optional Shizuku-backed system automations *(Phase 4)* |
| **Theming & Adaptive UI** | Material 3 dynamic/custom themes, dot-matrix procedural art, switchable adaptive launcher icons (9 variants), `COMPACT` vs `EXPANDED` phone/tablet layouts | Widget polish and expanded tablet split-view tuning *(Phase 1B / 4)* |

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
3. Map your device's **local Curbox group IDs** (`Social`, `Video`, `Games`, `Study Allowlist`) inside Sync/Lock settings — group IDs differ per install and are never overwritten by sync.
4. *(Optional)* Install and start **Shizuku** (or Sui), then authorize Habitat Companion in Shizuku.
5. Grant **Calendar**, **AnkiDroid** (read-only database permission), and **Camera** permissions when prompted.
6. *(Optional)* Add your own free **Gemini API key** in **Settings → AI Proof** (stored encrypted via Android Keystore, sent only via `x-goog-api-key` header).
7. Disable battery optimization and enable unrestricted background run on **Samsung One UI** and **Honor MagicOS** so auto re-lock alarms fire on time. See [docs/SETUP.md](docs/SETUP.md) for step-by-step screenshots/instructions.

### For Developers

```bash
# Requires JDK 21 (builds Java 17 bytecode) and Android SDK 36/37
./gradlew :app:testDebugUnitTest      # Run all JVM unit tests (148 tests)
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
│       │   │   ├── AppContainer.kt
│       │   │   ├── MainActivity.kt
│       │   │   ├── core/          # anki, calendar, camera, curbox, lockdown, shizuku
│       │   │   ├── curbox/        # alarms, capability matrix, diag, reconciler, SystemApiHub
│       │   │   ├── data/          # SQLite DBs, DataStore, Gemini verifier, Tasks client, sync/
│       │   │   ├── plugins/       # ProofPlugin + CurboxUnlockProofPlugin
│       │   │   ├── runtime/       # Foreground service, coordinator, OEM battery helper, SyncWorker
│       │   │   └── ui/            # audio, camera, components, lockdown, overlays, screens, sheets, state, theme
│       │   ├── kotlin/com/habitat/companion/
│       │   │   ├── ledger/        # Pure-JVM ledger models, RpgEngine, PassTargets, DerivedUiState
│       │   │   └── plugin/        # PluginContracts & PluginRegistry
│       │   └── res/               # drawables, bundled fonts, adaptive icons, values, xml backup rules
│       └── test/kotlin/com/habitat/companion/
├── docs/
│   ├── ARCHITECTURE.md
│   ├── CHANGELOG.md
│   ├── PLUGIN_SDK.md
│   ├── SETUP.md
│   ├── SYNC_AND_SECURITY.md
│   ├── TROUBLESHOOTING.md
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
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Single-module layout, Mermaid data-flow, frozen contracts, dispatchers, adaptive layout |
| [docs/SETUP.md](docs/SETUP.md) | Signing keystore, Google Cloud OAuth, Curbox v7, Shizuku, Anki, Gemini BYOK, OEM battery guides |
| [docs/SYNC_AND_SECURITY.md](docs/SYNC_AND_SECURITY.md) | `SyncMergeEngine`, transports, `.jsonl`, `WorkManager`, backup exclusions, Phase 3 LAN plan |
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

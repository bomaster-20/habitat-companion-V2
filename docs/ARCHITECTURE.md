# Architecture

Habitat Companion is a **single-module** Android Kotlin / Jetpack Compose application (`settings.gradle.kts` includes only `:app`). Source code is organized into logical packages separating pure-JVM domain logic from Android framework adapters, system IPC bridges, persistence, and Compose UI.

---

## Package Layout (`:app`)

```text
app/src/main/
├── aidl/neth/iecal/curbox/api/     # Frozen Curbox API v7 AIDL contracts
│   ├── ICurboxApi.aidl
│   └── ICurboxListener.aidl
├── java/com/habitat/companion/
│   ├── app/                        # HabitatCompanionApp, MainActivity, AppContainer, PassTransactionEngine
│   ├── core/
│   │   ├── curbox/                 # CurboxClient (applyLockdownState Tier 1/2 + fallback), FSM, CurboxUnlockConditionActivity (frozen FQCN), alarms, PassReconciler, SystemApiHub
│   │   ├── database/               # LedgerDatabase (v2), HabitatTasksDatabase (v4), DataStore, AppearanceStore, StylePrefs, SyncedAppearanceMapper
│   │   ├── diag/                   # HabitatDiag diagnostics logger
│   │   ├── runtime/                # FocusSessionForegroundService, coordinator, OemBatteryHelper, SyncWorker
│   │   ├── shizuku/                # Independent Shizuku API 13.1.5 manager & ShizukuUserService
│   │   ├── sync/                   # SyncModels, 6-layer SyncMergeEngine, LanSyncEngine/Crypto, PairingKeyVault, Drive/SAF/.jsonl, coordinator
│   │   └── theme/                  # ThemeSpec (M3 Expressive MotionScheme, 8 presets), typography, HabitatTabTransitions, HabitatButtonPhysics, haptics, copy
│   ├── feature/
│   │   ├── anki/                   # AnkiContract, AnkiModels (two-stage evaluator), AnkiRepository (read-only FlashCardsContract)
│   │   ├── lockdown/               # TimeBankEngine (rollover, Piggy Bank, caps), TimeBankStore, SettingsChangeDelayStore, LockdownPolicyCards, VacationPassCrossCheck, QuestsHub, LogHub
│   │   ├── proofs/                 # CameraX 1.7.0, ProofFileStore, GeminiProofVerifier, EndOfUnitBlockStore, ProofPlugin, overlays, ProofGallerySheet
│   │   ├── rpg/                    # BossScreen, SkillTreeScreen, AspectTreeInspector, ShopScreen, BossGenerator, 30 stipple art builders, audio
│   │   ├── settings/               # SettingsScreen (Master-Detail hub, 6 categories), SettingsDashboard, SettingsSearchCatalog, AppearanceFeelStudio, GesturesMotionStudio, SettingHint, AppIconSwitcher, Sync/System sheets
│   │   └── tasks/                  # Calendar read/write/observer, GoogleTasksClient, AgendaRepository, AgendaScreen, UnifiedTaskModels ([CAT:...]), ScheduleImport / Sheet
│   └── ui/
│       ├── components/             # Shared Compose widgets, HabitatTokens, navigation chrome, dot-matrix/pixel chrome
│       └── state/                  # HabitatContracts, HabitatUiModels (incl. GesturesMotionPrefs), HabitatViewModel, HabitatRepositories
└── kotlin/com/habitat/companion/
    ├── ledger/                     # Pure-JVM LedgerModels, LedgerFolder, RpgEngine, PassTargets, DerivedUiState
    └── plugin/                     # Pure-JVM PluginContracts & PluginRegistry
```

---

## High-Level Data Flow

```mermaid
flowchart TB
    subgraph UI["Jetpack Compose UI (ui/)"]
        Screens["Home / Tasks / Shop / More / Settings"]
        VM["HabitatViewModel + Slice Controllers"]
    end

    subgraph Domain["Pure-JVM Core (kotlin/ + feature/lockdown)"]
        Ledger["LedgerFolder + RpgEngine"]
        TB["TimeBankEngine"]
        SyncMerge["SyncMergeEngine"]
        PassTx["PassTransactionEngine"]
    end

    subgraph Persistence["Local Persistence (data/)"]
        LedgerDB["habitat_companion_ledger.db (v2)"]
        TasksDB["habitat_tasks_proofs.db (v4)"]
        DS["DataStore + SharedPreferences"]
        Files["filesDir/proof_captures/"]
    end

    subgraph Bridges["External & System Bridges"]
        Curbox["Curbox IPC (AIDL v7 + Listener)"]
        Shizuku["Shizuku / Sui (13.1.5)"]
        Anki["AnkiDroid ContentProvider (RO)"]
        Cal["CalendarContract (RW)"]
        Gemini["Gemini REST API (BYOK)"]
        Tasks["Google Tasks API v1"]
        SyncT["LAN NsdManager / Drive appDataFolder / SAF / .jsonl"]
    end

    Screens <--> VM
    VM --> Ledger
    VM --> TB
    VM --> PassTx
    VM <--> LedgerDB
    VM <--> TasksDB
    VM <--> DS
    VM <--> Files
    PassTx <--> Curbox
    VM <--> Shizuku
    VM --> Anki
    VM <--> Cal
    VM --> Gemini
    VM <--> Tasks
    SyncMerge <--> SyncT
    VM <--> SyncMerge
```

---

## Frozen Contracts

Treat the following interfaces as binary/compatibility-frozen unless performing a coordinated cross-app migration:

1. **`app/src/main/aidl/neth/iecal/curbox/api/ICurboxApi.aidl` & `ICurboxListener.aidl`** — Curbox API v7 Binder contracts; renaming methods, reordering parameters, or altering parcelable types breaks IPC.
2. **`CurboxUnlockConditionActivity` intent contract** — Strict `callingPackage`, `action`, `condition_id`, and `request_id` validation echoing `request_id` unchanged on `RESULT_OK`.
3. **Android `applicationId` & `namespace`** — `com.habitat.companion` (`namespace`) and `com.habitat.companion.mcodot` (`applicationId`).
4. **SQLite schema versions & backup exclusions** — `habitat_companion_ledger.db` (v2), `habitat_tasks_proofs.db` (v4), and the 4 excluded XML preference files in `backup_rules.xml` / `data_extraction_rules.xml`.
5. **Append-only `eventId` deduplication** — Ledger and Time Bank entries are never destructively rewritten; balances derive deterministically from deduplicated events.
6. **Per-device exclusions & `GesturesMotionPrefs`** — `LocalCurboxGroupMap` and `edgeGuardDp` (`FORBIDDEN_PREF_TOKENS` includes `"edge_guard"` / `"edgeguard"`) are strictly per-device and excluded from cross-device sync. All 27 Phase 10 gesture/motion fields live inside `@Immutable data class GesturesMotionPrefs` on `HabitatUiState` (with read-only delegating getters) to keep the generated JVM constructor/copy signature well under the 255-argument limit.

---

## Threading & Dispatcher Discipline

- **Main thread (`Dispatchers.Main.immediate`)**: `AppContainer.scope` hosts UI-facing state aggregation and ViewModel updates. Never run Binder IPC, SQLite queries, file I/O, or HTTP calls directly on the main thread.
- **Background I/O (`Dispatchers.IO`)**:
  - `CurboxClient` runs `bindService` follow-ups, `isGranted()` rechecks, listener registration, and snapshots off the main thread.
  - `ProofFileStore` performs EXIF decoding, JPEG recompression, streaming SHA-256 hashing, and atomic file renames on `Dispatchers.IO`.
  - `GeminiProofVerifier`, `GoogleTasksClient`, `DriveAppDataTransport`, and `SafFolderTransport` execute blocking `HttpURLConnection` / SAF calls on `Dispatchers.IO`.
  - `SyncWorker` executes periodic background sync via `CoroutineWorker`.
- **State publication**: Subsystems expose immutable `StateFlow` snapshots (`SystemApiHub.snapshot`, `CalendarObserverController.accessState`, `CurboxClient` flows) collected lifecycle-safely in Compose.

---

## Adaptive Layout Model (`COMPACT` vs `EXPANDED`)

UI adapts cleanly between handheld phones and tablets/foldables using container-derived `WindowSizeTier` and `HabitatResponsiveMetrics` (never hardcoded screen pixels):

- **`COMPACT` (phones):** Bottom navigation bar, single-column scrollable stacks constrained cleanly with `16.dp` horizontal padding (`HabitatTokens.pageHorizontal`).
- **`EXPANDED` (tablets / wide windows):** Side `NavigationRail`, wider `20.dp` horizontal padding (`HabitatTokens.pageHorizontalExpanded`), and centered single-column max width (`HabitatTokens.maxSingleColumnWidth = 680.dp`) or multi-column hub sections where space allows.
- **Touch targets & scaling:** All interactive controls preserve a minimum `48.dp` target (`HabitatTokens.minTouchTarget`) and adapt layouts when `fontScale` is elevated.

---

## Optional Future Scope

- Standalone `:core:plugin-api` / external companion APK loading only if external third-party plugin APKs are introduced later (see [PLUGIN_SDK.md](PLUGIN_SDK.md)).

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
│   ├── AppContainer.kt             # App-scoped DI container + PassTransactionEngine
│   ├── MainActivity.kt             # Single Activity host, launchers, edge-to-edge Compose shell
│   ├── core/
│   │   ├── anki/                   # AnkiDroid FlashCardsContract read-only repository
│   │   ├── calendar/               # SafeCalendarRepository, CalendarWriteEngine, observer controller
│   │   ├── camera/                 # CameraX 1.7.0 viewfinder capture, session FSM, ProofFileStore
│   │   ├── curbox/                 # CurboxClient, CurboxContract, FSM, CurboxUnlockConditionActivity
│   │   ├── lockdown/               # TimeBankEngine (pure JVM) & TimeBankStore
│   │   └── shizuku/                # Independent Shizuku API 13.1.5 manager & ShizukuUserService
│   ├── curbox/                     # Capability matrix, alarms, expiry receiver, reconciler, SystemApiHub
│   ├── data/
│   │   ├── sync/                   # SyncModels, SyncMergeEngine, JsonlSyncCodec, Drive/SAF transports, coordinator
│   │   ├── tasks/                  # SigningInfoHelper
│   │   ├── AgendaRepository.kt
│   │   ├── AppPreferences.kt       # DataStore preferences
│   │   ├── AppearanceStore.kt
│   │   ├── GeminiProofVerifier.kt  # BYOK Gemini REST verifier + Keystore encryption
│   │   ├── GoogleTasksClient.kt    # Google Tasks API v1 + AuthorizationClient OAuth
│   │   ├── HabitatStylePrefs.kt
│   │   ├── HabitatTasksDatabase.kt # SQLite v4 (tasks, proofs, outbox, sync state)
│   │   ├── LedgerDatabase.kt       # SQLite v2 (ledger_events, plugin_configs)
│   │   └── ProofChallengeGenerator.kt
│   ├── plugins/                    # ProofPlugin interface + CurboxUnlockProofPlugin
│   ├── runtime/                    # FocusSessionForegroundService, coordinator, OEM battery helper, SyncWorker
│   └── ui/
│       ├── audio/                  # BossAudioEngine
│       ├── camera/                 # CameraProofFullScreenOverlay & panels
│       ├── components/             # Design tokens, nav chrome, button groups, hints, procedural dot art
│       ├── lockdown/               # LockCommand, QuestsHub, BossHub, LogHub, TimeBankSheet
│       ├── overlays/               # Desk clock, forfeit hold, command palette, receipts, onboarding tour
│       ├── screens/                # Settings, Customization, Boss, SkillTree, Shop, Agenda, Ledger, Plugins
│       ├── sheets/                 # Sync/backup, System API, proof gallery, pass confirm, camera proof
│       ├── state/                  # HabitatViewModel, slice controllers, repositories, UI models
│       └── theme/                  # M3 theme specs, typography, motion physics, haptics
└── kotlin/com/habitat/companion/
    ├── ledger/                     # Pure-JVM LedgerModels, LedgerFolder, RpgEngine, PassTargets, DerivedUiState
    └── plugin/                     # Pure-JVM PluginContracts & PluginRegistry
```

---

## High-Level Data Flow

```mermaid
flowchart TB
    subgraph UI["Jetpack Compose UI (ui/)"]
        Screens["Lock / Quests / Boss / Log / Settings"]
        VM["HabitatViewModel + Slice Controllers"]
    end

    subgraph Domain["Pure-JVM Core (kotlin/ + core/lockdown)"]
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
        SyncT["Drive appDataFolder / SAF / .jsonl"]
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

## Planned Architecture Work (Roadmap)

- **Phase 1B / 2:** Further decomposition of large screens/controllers into smaller units; expanded automated focus rules.
- **Phase 3:** Optional LAN / pairing-code encrypted sync transport (see [SYNC_AND_SECURITY.md](SYNC_AND_SECURITY.md)).
- **Phase 4:** Standalone plugin module extraction if external companion APKs are introduced (see [PLUGIN_SDK.md](PLUGIN_SDK.md)).

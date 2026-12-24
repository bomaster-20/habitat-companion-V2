# Changelog

All notable changes to Habitat Companion are documented in this file. Format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

---

## [Unreleased] — Phase 4: Curbox-Serious 5-Tab Polish, Cached Stipples, Day-Pass Cross-Check & Pre-Publish Audit

### Added
- **5-Tab Curbox-Serious UI Restructure (`app/MainActivity.kt`, `QuestsHubScreen.kt`, `LogHubScreen.kt`, `SettingsScreen.kt`):** Consolidated top-level navigation to **`Home | Tasks | Shop | More | Settings`** (`NavPreset.BALANCED`), removed duplicate full-screen settings overlay state and unused `BossHubScreen.kt`, added `ANYTIME` sub-tab + Proof Gallery button + `contentType` keys in `QuestsHubScreen`, expanded `More` (`Time Bank | Proofs | Skill Tree` + conditional `Challenges`), and embedded Anki, Change Delay, Lock Rules, and Essentials Allowlist cards cleanly under `Settings → General`.
- **Curbox-Serious Defaults & Opt-In Toggles (`core/database/HabitatStylePrefs.kt`, `CustomizationScreen.kt`):** Set calm `PAPER` / `LIGHT` / `STANDARD` / `NORMAL_SOFT` defaults with `challengesAndBossesEnabled = false` and surface `Abyssal Mode` + `Challenges & Bosses` (`toggle_challenges_and_bosses`) toggles inside `Settings → Customization`. Disabling Challenges & Bosses hides boss/challenge chrome while strictly preserving RPG XP, levels, `skillPoints`, `skillTreeNodes`, and `defeatedBossIds`.
- **Dot-Matrix Removal & Cached Boss Stipple Canvas (`feature/rpg/StipplePointCloudCanvas.kt`, `ui/components/DotMatrixBackdrop.kt`):** Removed animated root dot-matrix grid loops, gated `AmbientDustParticlesCanvas` strictly to `Abyssal Mode && dustEnabled && !reduceMotion`, and pre-baked static Boss stipple clouds once per `StippleCacheKey` into offscreen `ImageBitmap` instances.
- **Vacation / Day-Pass 3-Gate Cross-Check & Purchase Guards (`feature/lockdown/VacationPassCrossCheck.kt`, `PassConfirmSheet.kt`, `HabitatViewModel.kt`):** Enforced fail-closed `Calendar` + `Tasks` + live `Gemini Risk` checks with a 3-row live status card + Retry button before allowing `PassType.DAY`, plus atomic `passPurchaseMutex.tryLock()` + `cost > 0 && gold >= cost` guards across passes, consumables, upgrades, and cosmetics.
- **Home Time Bank Summary & Daily Rituals (`feature/lockdown/LockCommandScreen.kt`):** Added top Time Bank summary (`Today Xm · Piggy Ym`), `Start Focus` CTA, and inline `Eat the Frog` / `Daily Boost (+15%)` card.
- **Post-Merge Overdraft Clamping & Tests (`core/sync/SyncMergeEngine.kt`, `Phase4UiAndEconomyTest.kt`):** Added idempotent `OVERDRAFT_CLAMPED` ledger clamping (excluded from `earnedTodayMinutes`), renamed `Phase2LockdownCards.kt` → `LockdownPolicyCards.kt`, updated LAN transport labels, and added 9 Phase 4 unit tests bringing the suite to **`181/181` passing** across **28** test suites (`0` failures), single R8 dex (`6,551,544` bytes), and debug APK (`31,504,951` bytes).

---

## [Unreleased] — Phase 3: Instant LAN Sync, Pairing-Code Gemini Key Vault, Anti-Cheat Conflict Resolver & Synced Themes

### Added
- **Pairing-Code Encrypted Gemini Key Vault (`core/sync/PairingKeyVault.kt` & `DriveAppDataTransport.kt`):** Added `PairingKeyVault` & `PairingVaultSessionManager` using an unambiguous 32-character alphabet (`PAIRING_ALPHABET`, excluding `0/O/1/I/l`), `PBKDF2WithHmacSHA256` (`>= 100,000` iterations, `16B` salt, `12B` random IV, `AES/GCM/NoPadding` 256-bit key with bound AAD), strict **5-minute TTL**, and **max 5 failed attempts** lockout (destroying the active session and rotating codes). Supports both direct LAN `/pair-vault` and Drive `appDataFolder` (`vault_<id>.enc.json` with automatic expired-blob cleanup).
- **Layer 1 Instant LAN Sync (`core/sync/LanSyncCrypto.kt`, `LanSyncEngine.kt`):** Added Wi-Fi-gated `NsdManager` (`_habitat-sync._tcp.`) + coroutine `ServerSocket` (`/health`, `/pair-vault`, `/sync`) transmitting AES-256-GCM frames (`12B` IV, `128-bit` tag, `senderDeviceId|timestampMs|nonceB64` AAD) with `LanReplayGuard` (`5m` skew + nonce replay rejection), automatic peer promotion on first valid authenticated frame, and calm `ISOLATED_OR_UNAVAILABLE` degradation on AP/client isolation.
- **6-Layer Anti-Cheat Conflict Resolver (`core/sync/SyncMergeEngine.kt`, `TimeBankEngine.kt`):** Added deterministic post-merge daily category cap clamping (`planPostMergeCapClamping` emitting idempotent `clamp_<sourceEventId>` `CAP_CLAMPED` records), `5m` clock-tamper & unlock-window clamping (`sanitizeIncomingEnvelope`, `sanitizeLockdownWindow`, `CLOCK_SKEW_CLAMPED` / `WINDOW_CLAMPED`), cross-device `maxEmergencyOverrideTimestamp()` cooldown propagation, expanded `FORBIDDEN_PREF_TOKENS` (`lan_key`, `shared_key`, `pairing`, `vault`), and inspectable `ConflictAuditRecord`s.
- **Synced Themes & Sync UI (`core/database/SyncedAppearanceMapper.kt`, `SyncBackupSheet.kt`, `SyncDevicesSections.kt`):** Added Lamport LWW `SyncedAppearanceState` wired with loop protection to DataStore + `HabitatStylePrefs`, plus `Lockdown & Time Bank` / `Theme & Appearance` toggles, `LanSyncSection`, `PairingVaultSection`, and `ConflictAuditSection`.
- **Targeted Tests:** Added `Phase3SyncAndResolverTest.kt` (7 comprehensive unit tests) bringing the suite to **`172/172` passing** (`0` failures).

### Fixed
- **Phase 2 Carryover Hardening:** Added `wm.pruneWork()` prior to `enqueueUniquePeriodicWork` in `SyncWorker`, persisted `Settings.Global.BOOT_COUNT` inside `SettingsChangeDelayStore` (`reconcileOnClock()`) so rebooting even with matching/higher `elapsedRealtime()` resets loosening delays conservatively, and regression-tested `0m`-bank Emergency Override clamping (`>= 0`) and Anki `4:00 AM` cross-midnight `rated:1` day boundaries.

---

## [Unreleased] — Phase 2: Rollover, Piggy Bank, Daily Caps, Change Delay, Anki 2-Stage, End-of-Unit & Schedule Import

### Added
- **Midnight `12:00 AM` Rollover & Weekend Piggy Bank (`feature/lockdown/TimeBankEngine.kt`):** Added `logicalDayKey()`, `nextRolloverEpochMs()`, `isWeekendDay()`, `didWindowCrossRollover()`, and cross-device idempotent `planMidnightRolloverSweeps()` (`eventId = "rollover_<yyyy-MM-dd>"`), moving unused positive `TODAY` minutes into `WEEKEND_PIGGY_BANK` (`FRI_SAT` default or `SAT_SUN`) while forcing re-lock on rollover boundaries (`PassReconciler` + `SyncWorker`).
- **Daily Category Earn Caps (`[CAT:LAB]`, `[CAT:LECTURE]`, `[CAT:TASK]`, `Anki`, `Focus`, `Boss`):** Added `EarnCategory`, `UnifiedTaskModels.deriveEarnCategory()`, `clampEarnByDailyCap()`, and `CategoryCapBarsCard`. Reaching a daily cap mints `0m` Bum Time while still recording task completion and RPG XP.
- **Anti-Cheese Settings Change Delay (`feature/lockdown/SettingsChangeDelayStore.kt` & `Phase2LockdownCards.kt`):** Stricter edits apply immediately and cancel weaker pending edits; looser rule/cap edits queue behind monotonic `SystemClock.elapsedRealtime()` (`habitat_change_delay_prefs.xml`) with automatic `AppContainer` resume clock checks and reboot safety.
- **Two-Stage Anki Verification (`feature/anki/AnkiRepository.kt` & `QuestsHubScreen.kt`):** Stage 1 Daily Target (`anki_daily_<yyyy-MM-dd>`) tracks studied minutes against `ankiDailyTargetMinutes` (default `15m`); Stage 2 Clear Bonus (`anki_clear_<yyyy-MM-dd>`) checks `dueTotal == 0 && nonSuspendedTotal > 0` (suppressing empty decks) and respects `TimeBankRules.capForCategory(EarnCategory.ANKI)`.
- **End-of-Unit Block Proofs (`feature/proofs/EndOfUnitBlock.kt` & `GeminiProofVerifier.kt`):** Tracks multi-question unit reviews (`habitat_end_of_unit_prefs.xml`), extracts `questions_answered` and `score_text` via Gemini Vision, honors `requireProofPoseCheck`, and routes `Verified`/`Rejected` outcomes through `CameraProofSheet` and `TimeBankStore`.
- **Gemini Syllabus / Schedule Import (`feature/tasks/ScheduleImport.kt` & `ScheduleImportSheet.kt`):** Extracts structured `ScheduleImportItem` drafts from `<= 8 MB` screenshots or PDFs using the BYOK Gemini key (`cacheDir/schedule_import_tmp/` auto-cleaned), lets users inspect/edit/toggle `[CAT:*]` tags, and commits tasks + optional calendar events via `AgendaController`.
- **Targeted Tests:** Added `Phase2LockdownTest.kt` (8 comprehensive unit tests) bringing the suite to **`165/165` passing** across **26** test suites (`0` failures).

### Fixed
- **Phase 1B Carryover Cleanups:** Removed redundant null/true checks (`LockCommandScreen.kt`, `Phase2LockdownCards.kt`), removed unused local `payoutMinutes` in `QuestsHubScreen.kt`, and ensured `SyncWorker` uses `ExistingPeriodicWorkPolicy.UPDATE`.

---

## [Unreleased] — Phase 1B: Day-1 Core Lockdown Loop

### Added
- **Cross-device Time Bank & Lockdown Sync (`core/sync/`):** Added append-only `SyncedTimeBankEntry` (deduplicated strictly by `eventId`) and wall-clock `LockdownSyncState` envelopes (`LOCKED | STUDY_FOCUS | BUM_TIME_ACTIVE`, `startedAtEpochMs`, `endsAtEpochMs`, `activeTier`, `lamportClock`, `originDeviceId`) wired into `SyncModels`, `SyncMergeEngine`, `SyncPrefsStore`, and `SyncCoordinator` (compatible with Drive `appDataFolder`, SAF/Syncthing, and `.jsonl`). Added `SyncCategoryToggles.lockdown`.
- **Tier 1 / Tier 2 Enforcement & Single-Group Fallback (`core/curbox/`):** Added `CurboxClient.applyLockdownState()` and `LocalCurboxGroupMap.resolveTierTargets()` (`exact -> peer -> legacy -> sole non-empty`) triggered immediately on local changes and remote merges. Updated `LocalCurboxGroupMapSection` with wrapping `FlowRow` `48.dp` tier chips.
- **Essentials Allowlist Checklist (`feature/lockdown/`):** Added `DEFAULT_ESSENTIALS_ALLOWLIST` (utilities, Uber, banking, WhatsApp, Messenger, tablet/laptop Telegram) persisted in `habitat_time_bank_prefs` and rendered via `EssentialsAllowlistCard`.
- **`5m Emergency Override` (`feature/lockdown/`):** Added confirmation `AlertDialog`, cooldown gating (`emergencyOverrideCooldownMinutes = 120`), configurable penalty (`emergencyOverridePenaltyMinutes = 10`, `emergencyOverridePenaltyGold = 0`), permanent `EMERGENCY_OVERRIDE` audit entry retention across `> 500` event pruning, distinct active warning state, zero early re-lock refund (`computeEarlyRelockRefundMinutes()` returns `0`), and `0:00` auto re-lock.
- **Targeted Tests:** Added `Phase1BLockdownSyncTest.kt` (8 unit tests) bringing the suite to **`156/156` passing** (`0` failures).

### Fixed
- **Strict Fail-Closed Proof Parsing (`feature/proofs/GeminiProofVerifier.kt`):** Removed `?: verifiedRaw` fallback so missing or non-boolean `challenge_matched` or `task_matched` fields return `Verdict.RetryableError` (zero Bum Time minted on `Rejected`/`Pending`/`Error`).
- **`0:00` Bum Time Re-Lock Reconciliation (`core/curbox/PassReconciler.kt`):** Removed early return when `OwnedPass` plan is empty so `TimeBankStore.activeBumWindow` and Emergency Override windows always reconcile on alarm, `BOOT_COMPLETED`, app update, time/timezone change, and foreground resume.
- **Persisted `TaskProofGate`:** Confirmed `TaskProofGate` derives strictly from persisted SQLite columns in `habitat_tasks_proofs.db` with zero in-memory-only overrides.

---

## [Unreleased] — Phase 1A & Documentation Package

### Added
- **Project-Wide Documentation & GitHub Package:**
  - Added publish-ready `README.md` with Mermaid core-loop diagram, screenshots stub (`docs/assets/`), Implemented vs. Planned roadmap table, exact stack versions, 2-path Quick Start, repo tree, privacy/backup summary, documentation index, and pending license notice.
  - Added structured guides in `docs/`: `ARCHITECTURE.md`, `SETUP.md`, `SYNC_AND_SECURITY.md`, `VERIFICATION.md`, `TROUBLESHOOTING.md`, and `CHANGELOG.md`.
  - Added `CONTRIBUTING.md`, `SECURITY.md`, `.github/PULL_REQUEST_TEMPLATE.md`, and `.github/ISSUE_TEMPLATE/bug_report.md`.
  - Completed Kotlin KDoc coverage across all public-type source files (`99/99`) and clarified `app/proguard-rules.pro` rule descriptions.
- **Core Implemented Platform (Verified on Disk):**
  - Curbox API v7 AIDL bridge (`ICurboxApi`, `ICurboxListener`), `CurboxClient`, FSM, `SystemApiHub`, two-phase `PassTransactionEngine`, exact-alarm auto re-lock (`PassAlarmScheduler`, `PassExpiryReceiver`, `PassReconciler`).
  - Independent Shizuku API `13.1.5` manager and `ShizukuUserService` (Shizuku & Sui compatible).
  - Pure-JVM `TimeBankEngine`, append-only SQLite ledger (`habitat_companion_ledger.db` v2), RPG Bosses / Skill Tree / Shop.
  - CameraX `1.7.0` (`PreviewView.COMPATIBLE`), atomic SHA-256 `ProofFileStore`, EXIF rotation & mirror-flip handling, fail-closed `CurboxUnlockConditionActivity`.
  - BYOK `GeminiProofVerifier` with Keystore AES-256-GCM storage, `x-goog-api-key` header, model-aware `thinkingConfig`/`mediaResolution`, prompt-injection guard, and stacked-adjective `FINGER_COUNT_REGEX`.
  - `CalendarContract` read/write (UTC-midnight `ALL_DAY=1` safe, permission-gated observer), Google Tasks API v1 OAuth (non-destructive disconnect), read-only AnkiDroid `FlashCardsContract` integration.
  - Cross-device sync (`SyncMergeEngine` Lamport LWW, Google Drive `appDataFolder`, SAF/Syncthing, manual `.jsonl`, `WorkManager 2.10.0`, `LocalCurboxGroupMap`).
  - Backup and device-transfer exclusions for `habitat_gemini_prefs.xml`, `habitat_google_tasks_prefs.xml`, `habitat_drive_auth_prefs.xml`, and `habitat_sync_prefs.xml`.
  - Material 3 adaptive phone/tablet UI (`COMPACT` / `EXPANDED`), procedural dot-matrix artwork, and 9 switchable adaptive launcher icons.

### Changed
- Reorganized `:app` into clean single-module `app/`, `core/` (`curbox`, `database`, `diag`, `runtime`, `shizuku`, `sync`, `theme`), `feature/` (`anki`, `lockdown`, `proofs`, `rpg`, `settings`, `tasks`), and shared `ui/` (`components`, `state`) packages while keeping all frozen contracts (`aidl/`, `Launcher*` aliases, `CurboxUnlockConditionActivity` FQCN, DB schemas, and backup XML exclusions) unchanged.
- Renamed `SliceRepositories.kt` → `HabitatRepositories.kt` and mirrored `app/src/test/kotlin/com/habitat/companion/` 1-to-1 into `core/` and `feature/` (renaming `CoreOverhaulTest` → `CurboxCoreEngineTest`, `HardeningVerificationTest` → `HardeningGuardsTest`, `FutureProofArchitectureTest` → `PluginAndPassArchitectureTest`, and `OptimizationHelpersTest` → `LedgerOptimizationTest` with all 148 test assertions preserved).
- Removed 3 proven-dead UI files with zero external references: `WidgetPreviewCards.kt`, `CalendarSettingsCard.kt`, and `CameraProofSubViews.kt`.
- Added inline rationale comments across `AndroidManifest.xml`, `backup_rules.xml`, and `data_extraction_rules.xml`.
- Added `docs/LOCKDOWN_AND_ECONOMY.md` and `docs/UI_AND_THEMING.md`, linked them from `README.md`, and updated all moved paths across `README.md`, `docs/ARCHITECTURE.md`, and `docs/PLUGIN_SDK.md`.
- Reconciled `docs/PLUGIN_SDK.md` to reflect the actual single-module `:app` layout instead of legacy multi-module placeholders.
- Expanded `.gitignore` to cover `debug.keystore`, `debug.keystore.base64`, `.backups/`, `.habitat_backup_*/`, and `*.log`.

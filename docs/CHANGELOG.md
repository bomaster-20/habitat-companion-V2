# Changelog

All notable changes to Habitat Companion are documented in this file. Format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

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
- Reconciled `docs/PLUGIN_SDK.md` to reflect the actual single-module `:app` layout instead of legacy multi-module placeholders.
- Expanded `.gitignore` to cover `debug.keystore`, `debug.keystore.base64`, `.backups/`, `.habitat_backup_*/`, and `*.log`.

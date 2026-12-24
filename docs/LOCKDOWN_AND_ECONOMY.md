# Lockdown & Economy

This guide documents the **implemented** Time Bank, lockdown state machine, Tier 1/2 enforcement, Essentials Allowlist, `5m Emergency Override`, `12:00 AM` rollover & `WEEKEND_PIGGY_BANK`, Daily Category Earn Caps + post-merge `CAP_CLAMPED` / `OVERDRAFT_CLAMPED` reconciliation, monotonic `SettingsChangeDelayStore`, mandatory 3-gate Vacation / Day-Pass cross-check, and proof-gating rules in `feature/lockdown/`.

---

## Implemented Capabilities

### 1. Core Types (`app/src/main/java/com/habitat/companion/feature/lockdown/`)

- **`TimeBankEngine`** *(pure JVM)* — Single source of truth deriving balances and state from `eventId`-deduplicated `TimeBankEntry` events:
  - `TimeBankEventKind`: `FOCUS_EARNED`, `AI_PROOF_EARNED`, `ANKI_EARNED`, `BOSS_DEFEATED`, `SHOP_PURCHASED`, `BUM_TIME_SPENT`, `BUM_TIME_EXPIRED`, `RE_LOCK_REFUND`, `EMERGENCY_OVERRIDE`, `PIGGY_BANK_SWEEP`, `CAP_CLAMPED`, `OVERDRAFT_CLAMPED`.
  - `EarnCategory`: `LAB` (`30m/day`), `LECTURE` (`20m/day`), `TASK` (`40m/day`), `ANKI` (`25m/day`), `FOCUS` (`180m/day`), `BOSS` (`120m/day`).
  - `TimeBankBucket`: `TODAY` (spendable same logical day) vs `PIGGY_BANK` (`WEEKEND_PIGGY_BANK`).
  - `WeekendPreset`: `FRI_SAT` (Egypt default) or `SAT_SUN`.
  - `TimeBankSummary`: includes `todayAvailableMinutes`, `weekendPiggyBankMinutes`, `isWeekendNow`, `categoryEarnedToday`, `bankedMinutes`, `earnedTodayMinutes`, `spentTodayMinutes`, `expiredTodayMinutes`, `lockdownState`, and active Boss/Anki rollups.
- **`TimeBankStore`** — Persists Time Bank rules, append-only entries (permanently retaining all `EMERGENCY_OVERRIDE` audit records across `> 500` pruning), active unlock windows (tracking `sourceBucket`), `essentialsAllowlist`, and `lastEmergencyOverrideAtMs` in `habitat_time_bank_prefs`.
- **`SettingsChangeDelayStore` / `SettingsChangeDelayEngine`** — Persists pending weakening rule mutations in `habitat_change_delay_prefs` using monotonic `SystemClock.elapsedRealtime()` plus `Settings.Global.BOOT_COUNT` so wall-clock jumps or reboots cannot accelerate timers. On device reboot (`nowElapsedMs < queuedAtElapsedMs` or changed `BOOT_COUNT`), remaining waits reset conservatively (`reconcileOnClock()`). Enforces **"stricter now, looser later"**, immediately applying stricter mutations and cancelling weaker queued changes for the same `settingKey`.
- **`LockdownState`** *(sealed interface)*: `Locked`, `StudyFocus`, `BumTimeActive`.

### 2. Baseline Earn Formulas & Daily Caps (`TimeBankRules` defaults)

| Source / Rule | Default Value | Field |
| :--- | :--- | :--- |
| Focus session (per 25 min) | `10 min` Bum Time | `focusMinutesPer25 = 10` |
| AI Camera Photo Proof bonus | `10 min` Bum Time | `aiProofBonusMinutes = 10` |
| AnkiDroid Stage 1 / Stage 2 | `+15 min` (`anki_daily_`) / `+10 min` (`anki_clear_`) | `ankiDailyTargetMinutes`, `ankiClearMinutes` |
| Daily Category Caps (`LAB` / `LECTURE` / `TASK` / `ANKI`) | `30m` / `20m` / `40m` / `25m` | `dailyCap*Minutes` |
| Logical Rollover / Timezone | `0` (`12:00 AM` sharp) / `Africa/Cairo` | `rolloverHour`, `timezoneId` |
| Weekend Piggy Bank days | `Fri–Sat` (switchable to `Sat–Sun` w/ delay) | `weekendPreset` |
| Boss defeat / Gold exchange | `+45m` / `20 Gold / 10 min` | `bossDefeatMinutes`, `goldCostPer10Min` |
| Early re-lock refund flag | `true` (routed back to `sourceBucket`) | `refundOnEarlyRelock = true` |
| Emergency Override | `5m` / `120m` cooldown / `-10m` penalty | `emergencyOverride*` |
| Monotonic Settings Change Delay | `30s` default (presets `30s`, `10m`, `1h`, `24h`) | `settingsChangeDelaySeconds` |
| Mandatory Hand Pose Check | `true` (disabling waits behind Change Delay) | `requireProofPoseCheck` |

### 3. `12:00 AM` Sharp Rollover & `WEEKEND_PIGGY_BANK`

- **Idempotent midnight sweep:** `TimeBankEngine.planMidnightRolloverSweeps()` scans completed prior logical days (`dayKey < todayKey`) in `Africa/Cairo` and generates deterministic `PIGGY_BANK_SWEEP` entries (`eventId = "rollover_<yyyy-MM-dd>"`, `bucket = "PIGGY_BANK"`). `computeBalance()` excludes sweep transfers so lifetime totals never double-count across Phone & Tablet.
- **Midnight forced `LOCKED`:** Any active Bum Time or Emergency Override window crossing the `12:00 AM` rollover is terminated (`didWindowCrossRollover()`), logged, and immediately reconciled to `LOCKED` via `PassReconciler` (`MIDNIGHT_ROLLOVER_ALARM_ID`).
- **Weekend-only pool & bucket-aware refund:** Weekdays strictly block `WEEKEND_PIGGY_BANK` spending (`isWeekendDay()`). Spending from `WEEKEND_PIGGY_BANK` on Fri–Sat (or configured Sat–Sun) sets `ActiveBumWindow.sourceBucket = PIGGY_BANK`, so an early re-lock refunds unused minutes back into `WEEKEND_PIGGY_BANK` rather than `TODAY`.
- **Anki rollover note:** Habitat rolls over at **`12:00 AM`**, whereas AnkiDroid's internal day rolls over at **`4:00 AM`**. Between `00:00` and `03:59`, Habitat tracks today's date (`TimeBankEngine.logicalDayKey`) while `AnkiVerifierEngine.logicalAnkiDayKey` continues using yesterday's key (`rolloverHour = 4`) so reviews are never double-counted or dropped.

### 4. Daily Category Earn Caps & Task Proof Gate (`UnifiedTaskModels.kt`)

- Every task derives its `EarnCategory` from explicit `[CAT:LAB]`, `[CAT:LECTURE]`, `[CAT:EXAM]`, or `[CAT:STUDY]` tags in `notes` (or fallback title keywords) without altering `habitat_tasks_proofs.db` schema v4.
- `TimeBankStore.recordCappedEarnEvent()` clamps extra Bum Time to `0m` once a category's daily cap is hit (appending `"Daily cap reached (X/Ym)"`), while still recording task completion, Gold, XP, and audit history. Live progress bars appear via `CategoryCapBarsCard` inside **Quests → Today** and **Bum Time Bank**.
- **`TaskProofGate`:** Strictly derived from persisted SQLite columns (`ANKI_CHECK`, `CAMERA_AI`, `FOCUS_TIMER`, `NONE`) with zero in-memory-only overrides.

### 5. Tier 1 / Tier 2 Enforcement, Essentials Allowlist & Emergency Override

- **Tier 1 / Tier 2 with single-group fallback (`LocalCurboxGroupMap.resolveTierTargets`):** Unlocks active tier targets during `BUM_TIME_ACTIVE` and falls back (`exact -> peer -> legacy -> sole non-empty`) if only one Curbox group exists.
- **Essentials Allowlist Checklist (`DEFAULT_ESSENTIALS_ALLOWLIST`):** Persisted checklist for utilities, Uber, banking, WhatsApp, Messenger, and tablet/laptop Telegram.
- **`5m Emergency Override`:** Cooldown-gated, penalty-enforced, permanent `EMERGENCY_OVERRIDE` audit record, **zero** early re-lock refund, auto re-lock at `0:00`.

### 6. Pass Transaction & Auto Re-Lock Safety (`app/AppContainer.kt` & `core/curbox/`)

- **`PassTransactionEngine`**, **`PassAlarmScheduler` + `PassExpiryReceiver` + `PassReconciler`**, and append-only SQLite RPG ledger (`habitat_companion_ledger.db`).

- **Post-merge cap & overdraft clamping (`SyncMergeEngine`):** When two offline devices earn or spend simultaneously and merge later, `planPostMergeCapClamping()` emits idempotent `clamp_<sourceEventId>` `CAP_CLAMPED` records so daily caps hold globally, while `planPostMergeOverdraftClamping()` emits idempotent `overdraft_today_<dayKey>` / `overdraft_piggy_bank` `OVERDRAFT_CLAMPED` records so spendable balances stay `>= 0` (excluded from `earnedTodayMinutes`). `sanitizeIncomingEnvelope()` clamps spoofed future timestamps and oversized unlock windows (`WINDOW_CLAMPED`) and propagates Emergency Override cooldowns across devices.

### 7. Mandatory Vacation / Day-Pass Cross-Check & Atomic Purchase Guards (`VacationPassCrossCheck.kt`, `PassConfirmSheet.kt`, `HabitatViewModel.kt`)

- **3-Gate Fail-Closed Day-Pass Cross-Check (`VacationPassCrossCheckEngine`):** Purchasing `PassType.DAY` opens `PassConfirmSheet` with a live 3-gate checklist and Retry control; Day Pass stays blocked until ALL three pass:
  1. **Calendar:** Zero remaining today `MANDATORY_CLASS` or `DEEP_STUDY` events.
  2. **Tasks:** Zero open overdue/today-scheduled or `proofRequired` tasks.
  3. **Gemini Risk:** Live AI check returns `safe_to_grant == true` (missing key, offline, error, or malformed JSON fail-closed as `BLOCKED`).
- **Atomic Double-Tap & Positive-Cost Guards (`HabitatViewModel`):** `passPurchaseMutex.tryLock()` + re-checked `cost > 0 && gold >= cost` invariants protect `confirmPassPurchase`, `buyStreakFreeze`, `buyBountyRerollScroll`, `buyHpPotion`, `buyCoinBoost`, `buyPermanentUpgrade`, and cosmetic unlocks from rapid double-taps or overdrafts.
- **Home Daily Rituals (`LockCommandScreen.kt`):** Compact inline card surfaces **Eat the Frog** priority quest claims/swaps and **Daily Boost (+15%)** directly on Home without forcing RPG chrome into focus workflows.
- **Atomic Aspect Tree Unlock (`ProgressionEconomyController.attemptUnlockNode`):** `HabitatViewModel.unlockSkillNode()` and `resetSkillTree()` serialize validation and mutation under `skillTreeLock` so duplicate rapid taps cannot double-spend points; `SkillTreeCatalog` exposes `BRANCH_ORDER`, `prerequisiteChain()`, `downstreamDependents()`, and `validateDag()` for future Phase 5B boss weakness linking *(Planned)*.

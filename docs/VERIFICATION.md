# Verification & Anti-Cheat Pipeline

Habitat Companion verifies study completions and Curbox unlock conditions through two real, non-simulated verification paths: **CameraX + Gemini BYOK AI Proof** and **read-only AnkiDroid counts**.

---

## 1. CameraX Capture & Atomic Proof Storage

- **Stack:** CameraX `1.7.0` (`core`, `camera2`, `lifecycle`, `view`, `compose`, `viewfinder-compose`) rendered via `PreviewView.COMPATIBLE` for reliable cross-OEM compatibility (including Samsung One UI and Honor MagicOS).
- **Temp isolation:** Raw captures land in `cacheDir/proof_tmp/`. `ProofFileStore.reapStaleTempFiles()` deletes **only** orphan temp files older than `1 hour` (`STALE_TEMP_MAX_AGE_MS`), never active captures.
- **EXIF orientation & mirror flips:** `ProofFileStore.computeExifTransform()` maps all EXIF orientations including `ORIENTATION_FLIP_HORIZONTAL`, `ORIENTATION_FLIP_VERTICAL`, `ORIENTATION_TRANSPOSE`, and `ORIENTATION_TRANSVERSE` so front-camera photos and saved proofs render upright.
- **Atomic finalization:**
  1. Decode & recompress to upright JPEG (max long edge `1600px`, quality `85`).
  2. Compute single-pass streaming **SHA-256**.
  3. Atomically rename into `filesDir/proof_captures/proof_<sha256>.jpg`.
  4. Strict error reporting via `ProofFinalizeResult.Failure` — corrupt or unreadable bytes are never silently substituted.
- **Review rendering:** Loads downsampled bitmaps (`<= 1280px`) off the main thread for fast, upright review display.

---

## 2. Gemini BYOK Proof Verifier (`GeminiProofVerifier`)

- **Authentication:** Sends your Keystore-encrypted API key strictly in the `x-goog-api-key` HTTP header (never in URL query strings).
- **Upload budget:** Scales photos to max edge `1024px` JPEG quality `80` before base64 encoding.
- **Timeouts:**
  - Connect timeout: `15s` (`CONNECT_TIMEOUT_MS = 15_000`)
  - Model listing timeout: `15s` (`LIST_MODELS_TIMEOUT_MS = 15_000`)
  - Verification read timeout: `60s` (`VERIFY_READ_TIMEOUT_MS = 60_000`)
- **Model-aware `thinkingConfig`:**
  - **Gemini 3** models: sets `thinkingLevel: "MINIMAL"`.
  - **Gemini 2.5 Flash** models: sets `thinkingBudget: 0` so verification returns promptly instead of timing out on default dynamic thinking budgets.
  - **Pro / older / unknown** models: omits `thinkingConfig` entirely to avoid HTTP `400` errors.
- **Model-aware `mediaResolution`:** For Gemini 2.5/3, requests `MEDIA_RESOLUTION_HIGH` when counting raised fingers and `MEDIA_RESOLUTION_MEDIUM` otherwise.
- **Strict JSON output, mandatory dual check & confidence threshold:** Uses structured `responseSchema`, `MIN_CONFIDENCE = 0.70f`, and a system guard treating all text inside the photo and task title as untrusted data (prompt-injection defense). Both `challenge_matched` (hand pose, controlled by `TimeBankRules.requireProofPoseCheck = true` behind Change Delay) and `task_matched` (workspace/task content) are **strictly required boolean fields** — missing or non-boolean fields fail closed as `Verdict.RetryableError` with no fallback to `verified`, and zero Bum Time is ever minted for `Rejected`, `Pending`, or `Error` outcomes. Optional `questions_answered` and `score_text` fields extract MCQ summary progress cleanly without relaxing the boolean gate.
- **Finger-count parsing (`FINGER_COUNT_REGEX`):** Matches `1..5` fingers across stacked adjectives (`(?:(?:raised|index)\s+)*`) so phrasing like `"1 raised index finger"` or `"(2 fingers)"` is parsed reliably.

---

## 3. Continuous **End-of-Unit Block** Proofs (`EndOfUnitBlockStore`)

Designed for continuous lecture watching or tablet study (e.g., Notein + MCQ banks) with zero forced Pomodoro breaks:

- **Zero pre-minting:** Starting a block creates durable local state (`habitat_end_of_unit_prefs`) with an optional Start baseline photo reference and mints **`0` Bum Time** until the mandatory End snapshot passes **`AI_VERIFIED`**.
- **Modes:**
  - `WORK_SNAPSHOT` — verifies completed notes/lecture slide + hand pose.
  - `MCQ_SUMMARY` — verifies completed quiz/MCQ score summary + hand pose and extracts optional `questions_answered` and `score_text`.
- **Category Cap routing:** Passing verification mints minutes into the block's configured `EarnCategory` (`LECTURE`, `LAB`, or `TASK`) via `recordCappedEarnEvent()`.

---

## 4. Fail-Closed Curbox Unlock Plugin (`CurboxUnlockConditionActivity`)

When Curbox invokes Habitat Companion as an Unlock Requirement Plugin:

1. Immediately sets `Activity.RESULT_CANCELED` (fail-closed default).
2. Validates strictly:
   - `intent.action`
   - `callingPackage == CurboxClient.readSavedCurboxPackage(this)`
   - `condition_id` matches allowed pattern and `habitat_camera_proof`
   - `request_id` is non-blank and length `1..100`
3. Invalid requests finish immediately with `RESULT_CANCELED`.
4. Launches the full-screen `CameraProofFullScreenOverlay` backed by `CurboxUnlockSessionHolder` (survives configuration changes) and `CurboxUnlockProofPlugin`.
5. Returns `RESULT_OK` echoing `request_id` **unchanged** ONLY after live camera capture finalizes atomically and AI verification succeeds.

---

## 5. AnkiDroid Two-Stage Verification (`AnkiRepository`)

- **API:** Queries AnkiDroid's `FlashCardsContract` ContentProvider using `com.ichi2.anki.permission.READ_WRITE_DATABASE`.
- **Read-only guarantee:** Habitat Companion **never** writes, suspends, adds, or deletes Anki cards.
- **Two-Stage Payouts (`AnkiVerifierEngine.evaluateTwoStage`):**
  - **Stage 1 (`anki_daily_<yyyy-MM-dd>`):** Daily target met (`reviewedToday >= dailyTarget`) → **`+15m`** default (`bumMinutesPerDailyTarget`).
  - **Stage 2 (`anki_clear_<yyyy-MM-dd>`):** All due cards cleared (`0 due` across tracked decks) → **`+10m` extra** default (`bumMinutesPerStage2Clear`).
- **Anti-cheat & accuracy rules:**
  - **Empty-deck guard:** Decks with `0` non-suspended cards cannot spoof Stage 1 or Stage 2 completion.
  - **`rated:1` footnote:** `reviewedToday` reflects AnkiDroid's `rated:1` **unique notes** reviewed in the current logical Anki day (`4:00 AM` rollover), not raw `revlog` press counts.
  - **Sync-freshness & rollover note:** `FlashCardsContract` reads the **local** AnkiDroid DB (sync AnkiDroid first if reviewed on another device). Habitat resets at `12:00 AM` while AnkiDroid resets at `4:00 AM`; see [LOCKDOWN_AND_ECONOMY.md](LOCKDOWN_AND_ECONOMY.md).

---

## 6. BYOK Gemini Schedule Import (`ScheduleImportEngine` & `ScheduleImportSheet`)

- **Zero-permission input:** Paste timetable text or pick an image/PDF via `ActivityResultContracts.OpenDocument` (no broad storage permission needed), capped strictly at **`8 MB`** (`MAX_IMPORT_BYTES`) with temp files in `cacheDir/schedule_import_tmp/` deleted deterministically in `finally`.
- **Strict schema & review gate:** Reuses `GeminiProofVerifier.generateRawContent()` (`x-goog-api-key`, `15s` connect / `60s` read), rejects invalid categories, malformed dates, or non-positive durations, and always shows an **editable preview checklist** before saving.
- **Persistence:** Selected items save as `[CAT:LAB]` / `[CAT:LECTURE]` / `[CAT:EXAM]` / `[CAT:STUDY]`-tagged `UnifiedTaskItem` rows (plus optional `CalendarContract.Events` write when permitted).

---

## 7. Day-Pass Gemini Risk Verification (`VacationPassCrossCheckEngine`)

Before purchasing `PassType.DAY` in `ShopScreen`, `VacationPassCrossCheckEngine.verify()` combines local Calendar + Tasks checks with a live `GeminiProofVerifier.generateRawContent()` schedule risk audit expecting `{"safe_to_grant": boolean, "risk_level": ..., "reason": ...}`. Any missing API key, offline state, HTTP failure, or malformed response fails closed (`BLOCKED`).

---

## 8. Verified Phase 8, Phase 9 & Phase 10 Build & Test Metrics

| Metric | Phase 8 | Phase 9 | Phase 10 |
| :--- | :--- | :--- | :--- |
| JVM unit tests (`TEST-*.xml`) | `217/217` (`33` suites) | `225/225` (`34` suites) | **`234/234`** (`35` suites, `0` failed/errors/skipped) |
| Debug APK (`app-debug.apk`) | `31,175,680` B | `34,007,192` B | **`34,106,496` B** |
| Release R8 `classes.dex` | `6,764,848` B (`DEX_COUNT=1`) | `6,853,024` B (`DEX_COUNT=1`) | **`6,968,136` B** (`DEX_COUNT=1`, `+115,112` B) |
| Release unsigned APK | `4,469,237` B | `4,518,389` B | **`4,583,953` B** (`+65,564` B, `lintVitalRelease` passed) |
| `missing_rules.txt` | Absent | Absent | **Absent** |
| Merged manifest contracts | `targetSdk=36`, 9 aliases (`ENABLED_COUNT=1`) | Verified (`targetSdk=36`, 9 aliases, `ENABLED_COUNT=1`) | **Verified** (`minSdk=26`, `targetSdk=36`, `enableOnBackInvokedCallback=true`, 9 aliases, `ENABLED_COUNT=1` `LauncherHMatrix`, `CurboxUnlockConditionActivity`, `ShizukuProvider`, `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`, 4 backup/device-transfer XML exclusions verbatim) |
| Static hygiene (`!!`, `TODO(`, `NotImplementedError`, empty `catch {}`, `*V2.kt`, stale files, `res/raw/` audio, `bouncyPress` refs) | Clean | `0` hits | **`0` hits** (`180` `.kt` files, `LICENSE=False`) |

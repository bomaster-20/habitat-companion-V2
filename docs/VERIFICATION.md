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
- **Strict JSON output & confidence threshold:** Uses structured `responseSchema`, `MIN_CONFIDENCE = 0.70f`, and a system guard treating all text inside the photo and task title as untrusted data (prompt-injection defense).
- **Finger-count parsing (`FINGER_COUNT_REGEX`):** Matches `1..5` fingers across stacked adjectives (`(?:(?:raised|index)\s+)*`) so phrasing like `"1 raised index finger"` or `"(2 fingers)"` is parsed reliably.

---

## 3. Fail-Closed Curbox Unlock Plugin (`CurboxUnlockConditionActivity`)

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

## 4. AnkiDroid Verification (`AnkiRepository`)

- **API:** Queries AnkiDroid's `FlashCardsContract` ContentProvider using `com.ichi2.anki.permission.READ_WRITE_DATABASE`.
- **Read-only guarantee:** Habitat Companion **never** writes, suspends, adds, or deletes Anki cards.
- **Count format:** Reads `deck_count` JSONArray `[learn, review, new]` per deck.
- **Anti-cheat empty-deck check:** Empty decks (zero non-suspended cards) cannot spoof a `CLEAR_DECKS` completion.
- **Sync-freshness caveat:** `FlashCardsContract` reflects the **local** AnkiDroid database on that device. If you review cards on your phone or desktop, run **Sync** inside AnkiDroid on the target device before refreshing counts in Habitat Companion.

---

## Planned Verification Improvements (Roadmap)

- **Phase 2 / 4:** Expanded challenge prompt variety and optional on-device pre-checks prior to Gemini API upload.

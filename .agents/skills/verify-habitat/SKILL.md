---
name: verify-habitat
description: Runnable build, hygiene, test, R8 single-DEX, consumer grep, and evidence verification contract grounded in Habitat Companion's exact repo paths.
---

# Verify Habitat (Proof Contract)

Every code change must be proven with exact repo outputs — never guess or claim "should work".

## 1. Launch (Exact Build Commands)
Run **one Gradle task per command**:
- `./gradlew :app:compileDebugKotlin`
- `./gradlew :app:assembleDebug`
- `./gradlew :app:assembleRelease`

APK outputs:
- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release: `app/build/outputs/apk/release/app-release-unsigned.apk`

## 2. Doctor (Read-Only Hygiene & Contract Checks)
- **No `missing_rules.txt`**: Confirm `app/build/outputs/mapping/release/missing_rules.txt` does NOT exist after `:app:assembleRelease`.
- **Single-DEX R8 check**: Confirm release APK contains exactly 1 `.dex` entry (`DEX_COUNT=1`):
  `unzip -l app/build/outputs/apk/release/app-release-unsigned.apk | grep -c '\.dex$'`
- **Merged manifest check** (after debug/release build): Verify `minSdk=26`, `targetSdk=36`, `enableOnBackInvokedCallback="true"`, 9 `Launcher*` aliases with `ENABLED_COUNT=1` (`.LauncherHMatrix`), `CurboxUnlockConditionActivity`, `ShizukuProvider`, and `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`.
- **Backup XML check**: Verify 4 exclusions in `app/src/main/res/xml/backup_rules.xml` and `data_extraction_rules.xml` are unchanged.
- **Static hygiene**: Zero `!!`, `TODO(`, `NotImplementedError`, empty `catch {}`, `*V2.kt` files, or root `LICENSE`.

## 3. Drive (4 Solo Gradle Commands + Consumer Greps)
Run each as its own command:
1. `./gradlew :app:compileDebugKotlin`
2. `./gradlew :app:testDebugUnitTest`
3. `./gradlew :app:assembleDebug`
4. `./gradlew :app:assembleRelease`

**Consumer Grep Check (Mandatory for any `AppearanceStore` / UI control change)**:
For every added, edited, or deleted preference field or toggle, grep across `app/src/` to confirm an active **runtime consumer** outside `AppearanceStore.kt`, `HabitatUiModels.kt`, `HabitatViewModel.kt`, `SyncedAppearanceMapper.kt`, and `SyncModels.kt`. If it has no UI/draw/behavior consumer, classify it `[NO-OP]` and do NOT ship it silently.

## 4. Evidence (Required Report Data)
Record exact measured numbers from the current run:
- `TEST-*.xml` totals parsed from `app/build/test-results/testDebugUnitTest/` (passed / total / failed / errors / skipped / suite count).
- `DEX_COUNT` and exact byte size of `classes.dex` and `app-release-unsigned.apk` (plus delta vs previous baseline).
- Debug APK byte size (`app/build/outputs/apk/debug/app-debug.apk`).
- Real `File:Line` call-site proof for every fixed bug or removed field.

## 5. Cleanup & Honest Blind Spots
Explicitly state what JVM tests and headless builds **CANNOT** observe:
- **Live 120Hz frame pacing & touch feel** on target hardware (**Samsung S21 FE**, **Honor Pad 10** — Compose jitter, GPU overdraw, `saveLayer` spikes, thermal throttling).
- **Live OAuth consent & cloud round-trips** (`drive.appdata` and Google Tasks API v1 interactive consent sheets, token expiry/refresh).
- **Live Curbox AIDL IPC v7 & Shizuku/Sui binding** (permission approval dialogs, OEM background killing, `PassExpiryReceiver` wakeups after reboot).
- **Physical CameraX optics & EXIF** (front/rear mirror flips, MagicOS / One UI `PreviewView` quirks).
- **AnkiDroid live `FlashCardsContract`** query timing and `4:00 AM` rollover edge cases on-device.

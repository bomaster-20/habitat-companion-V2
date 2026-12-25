# Habitat Companion — Repository Rules

Always-on engineering constraints for `bomaster-20/habitat-companion-V2`. Read before modifying any file.

## Frozen Contracts (Do Not Break)
- **Curbox AIDL IPC v7**: Never rename, reorder, or alter methods in `app/src/main/aidl/neth/iecal/curbox/api/ICurboxApi.aidl` or `ICurboxListener.aidl`, or break `CurboxClient` / `CurboxUnlockConditionActivity` FQCN contracts.
- **Manifest & Aliases**: Keep all 9 `Launcher*` `<activity-alias>` FQCNs in `app/src/main/AndroidManifest.xml` with **exactly 1 enabled** by default (`.LauncherHMatrix`), `minSdk = 26`, `targetSdk = 36`, `enableOnBackInvokedCallback="true"`, `ShizukuProvider` authority `${applicationId}.shizuku`, and `FocusSessionForegroundService` `specialUse` subtype property.
- **Backup & Exclusions**: Preserve all 4 XML exclusions in `app/src/main/res/xml/backup_rules.xml` and `data_extraction_rules.xml` verbatim.
- **R8 & ProGuard**: Keep `app/proguard-rules.pro` tight (narrow keeps only for AIDL, Shizuku, manifest entry points, `SyncWorker`, `kotlinx.serialization`, Google Auth). No wildcard `-keep class com.habitat.**`.
- **Single-DEX Release**: `app:assembleRelease` (`isMinifyEnabled = true`, `isShrinkResources = true`) MUST emit **`DEX_COUNT=1`** (`classes.dex` only) and leave no `app/build/outputs/mapping/release/missing_rules.txt`.

## Compose & 120Hz Draw-Phase Rules
- Read animated values (`Animatable`, `infiniteTransition`, `PagerState`, scroll/drag offsets) inside `graphicsLayer { }`, `drawWithCache { onDrawBehind { } }`, or `offset { }` — never in Composable body scope unless gated by `derivedStateOf`.
- Never evaluate physics/math helpers twice per frame (once in `graphicsLayer` and again in `Canvas`).
- Avoid `.alpha(< 1f)` on repeating cards/nodes (allocates an offscreen `saveLayer`); pass alpha via color copy or `graphicsLayer { alpha = ... }`.
- Every `LazyColumn` / `LazyRow` `items(...)` call MUST provide both stable `key` and `contentType`.
- Keep per-frame `remember { Path() }`, `Paint`, and `Brush` allocations out of `Canvas` draw lambdas and Composable bodies.
- Always honor **dual reduced motion**: `tuning.effectiveReduceMotion` (`inAppReduceMotion || ANIMATOR_DURATION_SCALE == 0f`) — never check `tuning.reduceMotion` alone.

## Build, Hygiene & File Rules
- **One Gradle task per command** (never chain tasks like `./gradlew clean assembleDebug testDebugUnitTest`).
- **No `*V2.kt` files** and no duplicate suffix clones (`*New.kt`, `*Temp.kt`, `*Copy.kt`). Refactor in place.
- **No `LICENSE` file** in repo root (keep existing repo metadata untouched unless explicitly requested).
- **Zero slop markers**: no `!!`, no `TODO(`, no `NotImplementedError`, no empty `catch {}`, no unused imports, no stale debug logs.
- **Safety**: Do not commit secrets, API keys, or `local.properties`. Never modify `debug.keystore` / `debug.keystore.base64` or signing config paths.
- **No unrequested churn**: No drive-by refactors, dependency bumps, or restyling outside the requested task.
- **Toolchain lock**: Do not upgrade Kotlin (`2.2.10`), AGP (`9.1.0`), Gradle (`9.3.1`), `compileSdk` (`37`), `targetSdk` (`36`), or `minSdk` (`26`) without explicit verification.

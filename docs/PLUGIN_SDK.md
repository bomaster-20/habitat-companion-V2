# Habitat Companion Plugin Contracts

> **Module Layout Note:** Habitat Companion is currently a **single-module** Android project (`:app`). The plugin contracts live in-module rather than in separate Gradle subprojects:
> - Pure-JVM contracts & registry: `app/src/main/kotlin/com/habitat/companion/plugin/PluginContracts.kt`
> - Camera/Curbox proof plugin contract: `app/src/main/java/com/habitat/companion/feature/proofs/ProofPlugin.kt`
>
> Extracting standalone `:core:plugin-api` / external companion APK loading is **Planned (Phase 2 / 4)** and not yet built.

---

## Overview

The in-module plugin architecture defines three pure-Kotlin extension points plus the proof verifier plugin interface:

1. **`EarnProvider`** — Sources of Gold/XP/HP rewards (`app/src/main/kotlin/com/habitat/companion/plugin/PluginContracts.kt`).
2. **`UnlockGate`** — Custom friction or checks before spending/unlocking (`PluginContracts.kt`).
3. **`RuleTrigger`** — Automated schedule/calendar-driven rules (`PluginContracts.kt`).
4. **`ProofPlugin`** — Live proof verification boundary used by `CurboxUnlockProofPlugin` (`app/src/main/java/com/habitat/companion/feature/proofs/ProofPlugin.kt`).

Contracts are plain Kotlin interfaces — no reflection, Hilt, or KSP annotation processing. Plugin metadata and enable/config flags are persisted via `PluginRegistry` and SQLite (`plugin_configs` in `habitat_companion_ledger.db`).

---

## Implemented Proof Plugin (`CurboxUnlockProofPlugin`)

`CurboxUnlockProofPlugin` bridges `CurboxUnlockConditionActivity` to `GeminiProofVerifier`:
- Receives a `ProofPluginRequest` containing the finalized atomic SHA-256 JPEG path and challenge metadata.
- Delegates multimodal verification to `GeminiProofVerifier`.
- Returns a typed `ProofPluginResult` so `CurboxUnlockConditionActivity` remains fail-closed (`RESULT_CANCELED` on any error or rejection).

---

## Pure-JVM Testing

Because `PluginContracts.kt` and `ledger/` reside under `app/src/main/kotlin/` without Android dependencies, unit tests run quickly on the local JVM inside `:app`:

```bash
./gradlew :app:testDebugUnitTest
```

---

## Roadmap (Planned — Phase 2 / 4)

- External companion APK discovery (e.g., explicit `Intent` handshake or `ContentProvider`).
- Extraction into a standalone Gradle API module if third-party plugins are published independently.
- Auto-generated Compose configuration forms driven by Draft-7 `configSchema`.
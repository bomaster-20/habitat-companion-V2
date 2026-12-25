---
name: deslop-kotlin
description: Diff-scoped Kotlin slop cleanup rules for removing dead code, redundant comments, defensive noise, lazy casts, and deep nesting without altering behavior.
---

# Deslop Kotlin (Diff-Scoped Cleanup)

Clean up AI-generated and incremental slop strictly inside the files and lines touched by the current task.

## Scope Guard
- **Diff-scoped only**: Touch only code directly related to the task. Zero drive-by refactors in unrelated working files.
- **Behavior lock**: If a "simplification" breaks or changes any unit test, it changed behavior — STOP and flag it instead of editing the test to fit.

## What to Strip
1. **Useless "what" comments**: Delete comments that merely restate the line below (`// Increment counter`, `// Return true if null`). Keep "why" comments explaining invariants, OEM quirks, frozen IPC contracts, or math formulas.
2. **Dead code & unused imports**: Remove unused imports, unreachable `when`/`else` arms, dead `private` functions/constants, and forwarding shims with zero external callers.
3. **Abnormal defensive `try/catch` & null checks**:
   - Remove `try/catch (t: Throwable)` or `runCatching` on pure internal Kotlin logic that cannot throw checked/system exceptions.
   - Always rethrow `CancellationException` in coroutine code (`catch (ce: CancellationException) { throw ce }`).
   - Keep defensive guards strictly at **untrusted boundaries** (IPC/AIDL, `ContentResolver`, `PackageManager`, disk I/O, JSON/network parsing, CameraX/Shizuku).
   - Remove redundant `?.` / `?:` fallbacks on non-null internal types.
4. **Lazy casts & suppressed safety**: Replace unsafe `as` casts and raw `Any` plumbing with sealed types or typed contracts. Zero `!!`.
5. **Deep nesting**: Flatten >3 levels of `if` / `when` / `let` nesting using guard clauses and early returns (`return`, `continue`, `return@forEach`).
6. **Inconsistent patterns**: Reuse existing repo helpers (`enumOrDefault`, `logicalDayKey`, `remainingMsAt`, `HabitatTheme.colors`) instead of inventing a one-off variant in the same file.

## Output Check
Before finishing a cleanup pass, confirm:
- No public/frozen contract signatures changed.
- Diff is smaller and easier to read than before.
- Every removed branch was provably dead or redundant.

---
name: thermo-nuclear-kotlin
description: Harsh maintainability, architecture, and 120Hz Compose performance audit criteria hunting giant files, spaghetti branching, shallow wrappers, duplicate utilities, code-judo cuts, and lag traps.
---

# Thermo-Nuclear Kotlin Audit

Ruthless, evidence-backed structural and performance audit for Habitat Companion. Every finding MUST cite exact `File:Line` evidence — no vague advice.

## Audit Lenses
1. **Giant Files (> 800–1,000 lines)**:
   - Flag monoliths mixing state, business logic, mapping, and UI (e.g., `HabitatViewModel`, `MainActivity`, `AppContainer`, `HomeScreen`, studio screens).
   - Recommend clean slice boundaries by responsibility (not arbitrary line splitting).
2. **Spaghetti Special-Case Branching**:
   - Hunt giant `when` blocks (>= 8 branches) and sprawling `if / else if` flag chains encoding data that belongs in typed tables, maps, or polymorphic specs.
   - Spot duplicated layout branches (`if (isTwoPane) { LazyColumn(...) } else { LazyColumn(...) }`).
3. **Shallow Wrappers & Deletion Test**:
   - Apply the **Deletion Test**: if deleting a helper, adapter, or forwarding function *concentrates* complexity cleanly at its 1–2 call sites instead of scattering it, mark **Strong Delete**.
   - Flag identity mappers, one-line pass-through methods, and unused `[NO-OP]` preference fields wired through `UiState` -> `ViewModel` -> `AppearanceStore` -> `SyncedAppearanceMapper` -> `SyncModels` with zero runtime consumer.
4. **Duplicate Utilities**:
   - Flag re-implemented helpers duplicating canonical repo utilities (`fromName` companion clones, duplicated `logicalDayKey`, duplicated `remainingMsAt`, repeated `partitionPassTargets` wrappers).
5. **Code-Judo Restructurings**:
   - Look for small data-driven changes (table lookup, single inline reified helper, shared `LazyListScope` builder, single source of truth) that delete dozens or hundreds of lines while preserving exact behavior.
6. **Compose / 120Hz Lag Traps**:
   - **State read phase**: Animation, pager, scroll, or drag floats read in composition scope instead of `graphicsLayer { }`, `drawWithCache { onDrawBehind { } }`, or `offset { }`.
   - **Over-broad collectors**: Root shell collecting 10–20 `StateFlow`s and deriving summaries on every unrelated tick.
   - **Unstable / un-remembered allocations**: Filtering, sorting, mapping, `Brush`, `Stroke`, `Path`, `Offset`, or `List` creation inside Composable bodies or `Canvas` draw lambdas.
   - **Layer & shadow cost**: Unnecessary `.alpha(< 1f)` offscreen `saveLayer`s, redundant nested `clip` + `shadowElevation`, or repeating draw math evaluated twice per frame.
   - **Lazy list hygiene**: Missing `key` or `contentType` on `items(...)`.
   - **Stale `remember` captures**: `remember(keys)` lambdas / `NestedScrollConnection`s capturing mutable state or callbacks omitted from keys.

## Finding Format
Use crisp tables with exact line numbers:
`File:Line | Problem | Deletion-Test Verdict (Strong / Worth Exploring) | Concrete Smaller Design | Risk`
For performance findings:
`File:Line | Exact Compose/Android Anti-Pattern | Affected Screen | Measurable Fix`

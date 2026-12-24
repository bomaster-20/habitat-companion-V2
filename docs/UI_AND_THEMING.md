# UI & Theming

This guide documents the **implemented** Material 3 visual system, 5-tab Curbox-serious navigation shell, opt-in Abyssal & Challenges toggles, cached Boss stipples, typography, launcher aliases, and haptics in `core/theme/`, `ui/components/`, and `feature/`.

---

## Implemented Architecture

### 1. 5-Tab Curbox-Serious Navigation Shell (`app/MainActivity.kt` & `ui/components/HabitatNavChrome.kt`)

- **5 primary tabs (`NavPreset.BALANCED`):**
  1. **`Home`** (`HabitatTabId.FOCUS` → `LockCommandScreen`): Hero timer + Time Bank summary strip (`Today` + `Piggy Bank`) + `Start Focus` CTA, quick duration/lock controls, daily rituals (`Eat the Frog` & `Daily Boost`), and optional Boss card (visible only when **Challenges & Bosses** is ON).
  2. **`Tasks`** (`HabitatTabId.PLUGINS` → `QuestsHubScreen`): Sub-tabs **`Today | Upcoming | Anytime | Done | Anki`**, inline `Import | Proofs | Agenda` action bar, category cap bars, and untimed **End-of-Unit Block** proofs.
  3. **`Shop`** (`HabitatTabId.SHOP` → `ShopScreen`): Hour/Day Passes (Day Pass gated by mandatory 3-gate **Vacation Cross-Check**), Bum Time Gold exchange, consumables, upgrades, and equippable artwork/cosmetics.
  4. **`More`** (`HabitatTabId.LEDGER` → `LogHubScreen`): Consolidated **`Time Bank | Proofs | Skill Tree`** (plus optional **`Challenges`** when enabled).
  5. **`Settings`** (`HabitatTabId.SETTINGS` → `SettingsScreen`): **`General`** (Anki settings, Settings Change Delay, Lock Rules, Essentials Allowlist, Curbox/Shizuku, Sync & Backup, AI Proof) and **`Customization`** (Theme presets, **Abyssal Mode**, **Challenges & Bosses** visibility toggle, Feel & Motion, App Icons).
- **Adaptive layout (`HabitatTokens`):**
  - `COMPACT` phones: bottom navigation bar, `16.dp` horizontal padding.
  - `EXPANDED` tablets/foldables: side `NavigationRail`, `20.dp` horizontal padding, centered single-column max width (`680.dp`) or multi-column Shop/Home panes.
  - All interactive controls maintain `48.dp` minimum touch targets (`HabitatTokens.minTouchTarget`).

### 2. Curbox-Serious Defaults & Opt-In Abyssal / Challenges Toggles (`core/database/HabitatStylePrefs.kt`, `AppearanceStore.kt`)

- **Calm defaults:** Fresh installs start in `ThemePreset.PAPER`, `ThemePolarity.LIGHT`, `ThemeTone.STANDARD`, `HabitatVisualStyleMode.NORMAL_SOFT`, clean sans-serif, `DotMatrixPattern.OFF`, `ambientDustParticlesEnabled = false`, and `challengesAndBossesEnabled = false`.
- **Zero animated dot-matrix backdrop:** Root screens no longer run continuous dot-matrix particle loops (`MorphingDotMatrixCanvas` renders zero animated grid frames), and `AmbientDustParticlesCanvas` runs strictly when `styleState.isAbyssal && styleState.ambientDustParticlesEnabled && !reduceMotion`.
- **Two-Stage Stipple Engraving Engine (`feature/rpg/EngravingMaskEngine.kt`, `EngravingSpecs.kt`, `EngravingBitmapCache.kt`, `StipplePointCloudCanvas.kt`):** All **52 curated weekly bosses** (*The Year of Four Monuments*, 4 × 13-week Acts with double-ring Quarter Finales at Weeks `13/26/39` and triple-ring Year Finale at Week `52`) and **11 Focus artworks** bake off-thread on `Dispatchers.Default` via a tonal-mask SDF + Halton(2,3) weighted stipple + cross-hatch pipeline into a bounded per-LOD LRU `ImageBitmap` cache (`FULL_SCREEN: 2`, `HALF_SCREEN: 4`, `THUMB: 16`) with `onTrimMemory()`/`onLowMemory()` eviction and GPU-only `graphicsLayer` tap feedback. Polarity-aware palettes render copperplate charcoal/obsidian ink on warm paper (`#F4F0E8`) in `PAPER` light and bone-ivory/silver ink on obsidian (`#050608`) in `Abyssal Mode` dark.
- **Non-destructive Challenges & Bosses toggle:** Toggling **Challenges & Bosses** (`toggle_challenges_and_bosses`) OFF hides boss/challenge chrome across `Home` and `More` without ever wiping `xp`, `level`, `skillPoints`, `skillTreeNodes`, or `defeatedBossIds`.
- **Dynamic Material You & 8 Presets (`ThemeSpec.kt`):** `WALLPAPER` (Android 12+ dynamic color with fallback), `SAGE`, `PAPER`, `INK`, `SKY`, `LAVENDER`, `BLUSH`, and `CLAY`.
- **Bundled local fonts (`app/src/main/res/font/`):**
  - `cinzel.ttf` — Display / serif accent typography (opt-in via Abyssal / Engraved Serif).
  - `jetbrains_mono.ttf` — Tabular numerals, timers, hashes, and diagnostic chips.

### 3. Switchable Adaptive Launcher Icons (`AndroidManifest.xml` & `feature/settings/AppIconSwitcher.kt`)

9 `<activity-alias>` entries target `.app.MainActivity` while staying at exact `com.habitat.companion.Launcher*` FQCNs (only **`LauncherHMatrix`** is enabled by default):

`LauncherHMatrix`, `LauncherChamberSpark`, `LauncherHourglassDots`, `LauncherEclipseRing`, `LauncherVoidEye`, `LauncherAbyssalSpire`, `LauncherStippleOrbit`, `LauncherCrownedNode`, `LauncherSeraphSigil`.

### 4. Motion, Haptics & Policy Cards

- **`HabitatHaptics`** (`core/theme/HabitatHaptics.kt`) — Respects both user haptics toggle and effective reduce-motion state.
- **`HabitatMotion`** (`core/theme/HabitatMotion.kt`) — Shared press scale, squash/stretch, and hold-duration constants.
- **Lockdown & Policy Cards (`feature/lockdown/LockdownPolicyCards.kt` & `LockdownSettingsCards.kt`):**
  - `CategoryCapBarsCard`, `WeekendPiggyBankCard`, `SettingsChangeDelayCard`, `EndOfUnitBlockCard`, `EssentialsAllowlistCard`, and `LocalCurboxGroupMapSection` (wrapping `FlowRow` `48.dp` tier chips).

### 5. Reworked Aspect Tree (`feature/rpg/SkillTreeScreen.kt` & `AspectTreeInspector.kt`)

- **Dual-polarity Canvas:** Blueprint hairline grid in `PAPER` light vs faint star-chart dots in `Abyssal Mode` dark, with high-contrast polarity-aware branch accents and zero per-frame `Path`/`PathEffect` allocations.
- **4-State DAG & Tier Shapes:** `LOCKED`, `AVAILABLE`, `UNLOCKED`, and `HIGHLIGHTED` (full transitive upstream + downstream chain on selection) across Ring 0 Starter, Ring 1–2 Core, Ring 3 chamfered Keystone, and Ring 4 double-bordered Apex bridge cards, plus subtle unlock ring-burst animation (suppressed under `reduceMotion`).
- **Adaptive Inspector & Accordion List:** Persistent right-hand inspector pane on `EXPANDED` (`>= 600.dp`) tablets vs `BackHandler`-dismissible bottom sheet on `COMPACT` phones, clickable Prerequisites + Unlocks Paths links, and collapsible branch accordion `List` mode with progress bars.
- **3-Mode Expandable Boss Showcase & 52-Week Codex (`feature/rpg/BossScreen.kt`, `BossShowcaseViews.kt`, `BossShowcaseState.kt`):** ISO-week rotation (`Africa/Cairo`), **`WINDOW` | `HALF_SCREEN` (`COMPACT` sheet / `EXPANDED` split pane) | `FULL_SCREEN` (edge-to-edge `1.0x–3.0x` pinch-zoom/pan, double-tap reset, toggleable HUD, neighbor prefetch)** modes, filterable Codex (`All | Defeated | Current | Upcoming`, `Q1–Q4` chips, locked upcoming silhouettes), read-only `LegacyBossArchive` fallback for the 30 retired pre-5B IDs, and tappable weakness chips jumping straight to the matching reworked Aspect Tree branch (`DEPTH | VEIL | REAPER | CRAFT`).

### 6. Phase 6 Recalibration: Expressive Motion, Theme Gallery, Segmented Settings & Boss Re-Add

- **Expressive Morphing Physics (`core/theme/HabitatShapes.kt`):** Adds `MotionCalibration` (`CALM | EXPRESSIVE | MAXIMUM`), `HabitatMotionTuning` (bounce intensity, shape morph amount, color vibrancy, corner roundness), GPU-only `Modifier.bouncyPress()`, `metrolistGroupShape()`, and `rememberMorphingCorner()`, synced across devices via `AppearanceStore` and `SyncedAppearanceMapper`.
- **Truth-Locked Hero Preview (`feature/lockdown/TimeBankHeroCard.kt`):** Single composable used by both `LockCommandScreen` (when idle) and the collapsible `PinnedCustomizationPreviewBanner` in Settings, supporting `With Art` (`bumTimeShowArt = true`) and `Clean` (`bumTimeShowArt = false`) modes.
- **Consolidated 12-Theme Gallery (`core/theme/ThemeCatalog.kt`, `feature/settings/ThemePickerSheet.kt`):** Searchable, filterable sheet (2 columns on phones, 3–4 on tablets) spanning all 8 `ThemePreset`s with `Reroll`, `Lock Light/Dark`, and `Undo`.
- **Upgraded Adaptive Launcher Icons (`app/src/main/res/drawable/ic_launcher_*_{bg,fg,mono}.xml`):** All 27 adaptive icon XMLs refreshed within the `66dp` safe zone while preserving all 9 `Launcher*` `<activity-alias>` contracts (`LauncherHMatrix` enabled by default).
- **6-Sub-Tab Settings, Reorderable Layouts & 3-Entry-Point Boss Re-Add (`feature/settings/SettingsHubSections.kt`, `LayoutOrderStore.kt`):** Settings organizes controls into **`Customization | Layout | Lock & Curbox | Study & AI | Sync & Backup | Diagnostics`** with live search and a 5-pill Health Strip (`Curbox | Shizuku | Sync | Gemini | Anki`). `LayoutOrderStore` reorders navigation/section layouts while protecting `Settings` from hiding, and `ModuleVisibilityCoordinator` provides 3 explicit 1-tap Boss restore/toggle points (including `More` footer when hidden) without resetting progress.
- **ISO Week 53 Overtime Guard (`BossCatalog.isIsoWeek53Overtime`):** Displays `" · Year-End Overtime"` on `BossScreen` during ISO Week 53 (`Africa/Cairo`).

### 7. Phase 7 Final UI/UX Polish: Independent Artwork, Master-Detail Settings, Hints & Walkthrough

- **Boss-Independent `Bum Time` Artwork (`HabitatContracts.kt`, `TimeBankHeroCard.kt`, `LockCommandScreen.kt`, `AppearanceFeelStudio.kt`):** Decoupled `bumTimeShowArt` (`With Art | Clean`) completely from `challengesAndBossesEnabled`. Added `HomeCardArtSource` (`ARCHIVAL_FOCUS_ART` default using the 11 Focus engraving plates; `CURRENT_WEEK_BOSS` with automatic fallback to `Archival Focus Art` when Bosses are off) and a compact `Swap Engraving` / 11-plate thumbnail strip persisted in `AppearanceStore` and round-tripped via `SyncedAppearanceMapper`. Balanced engraving alpha (`0.54f` dark / `0.42f` light) and gradient scrims so text stays crisp in both `PAPER` light and `Abyssal` dark.
- **Master-Detail `Settings` Dashboard Hub (`SettingsDashboard.kt`, `SettingsSearchCatalog.kt`, `SettingsScreen.kt`):** Replaced the cramped horizontal sub-tab strip with a Search Bar, slim 5-chip live Health Strip (`Curbox | Shizuku | Sync | Gemini | Anki`), 5 grouped category cards, `?` Help button (Walkthrough Tours & Reset Tips), drill-down detail views with `← Back` + `BackHandler`, and a ~38%/62% split pane on `EXPANDED` tablets.
- **Appearance & Feel Studio (`AppearanceFeelStudio.kt`):** Pinned collapsible Live Preview reusing the exact `TimeBankHeroCard` composable plus a `Tap to Feel` feedback button, grouped into 4 calm cards: *Theme & Colors* (with live `Sync theme across devices` toggle), *Home Card Artwork*, *Motion & Feel* (collapsed `Advanced` physics accordion), and *Modes & App Icon* (Abyssal Mode, Challenges & Bosses, 3×3 adaptive icon picker sheet for all 9 `Launcher*` aliases).
- **Inline Hints & Dismissible Tips (`SettingHint.kt`, `HintTipsStore`):** Added 12 plain-English `SettingHintId` topics behind accessible `SettingInfoButton` icons and 1 slim dismissible `ContextTipBanner` per tab (`habitat_hints_prefs`), resettable anytime from Settings Help.
- **Bulletproof Walkthrough Engine (`SpotlightTourController.kt`, `OnboardingPreviewOverlay.kt`):** Rewrote tours around compile-time-safe `enum class WalkthroughTarget` and `TourRoute` bound directly to mounted screens (`LockCommandScreen`, `QuestsHubScreen`, `ShopScreen`, `LogHubScreen`, `SettingsScreen`, `HabitatNavChrome`). Supports an 8-step `QUICK_START` tour plus 3 optional mini-tours (`CURBOX_SETUP`, `CUSTOMIZE_FEEL_ART`, `BOSSES_SKILL_TREE`), `safeDrawingPadding()`, unconditional `BackHandler`, jitter-guarded anchor registration, and a bounded `1,200 ms` anchor wait timeout with auto-skip for missing optional targets.

### 8. Phase 8.5 Refinement: Dot-Stipple Engravings, 120Hz Ruler, Accordion Studio & Layout Fixes

- **Curbox-Grade Dot-Stipple Engravings (`feature/rpg/BossRigRenderer.kt`, `core/theme/HabitatShapes.kt`):** Bakers produce >=90% Halton(2,3) weighted dot-stipple clouds + <=10% whisper contours across 5 articulated layers, paired with `BossArtColorMode` (`FOLLOW_THEME` vs `BOSS_SIGNATURE`) synced across devices via `AppearanceStore` and `SyncedAppearanceMapper`.
- **120Hz Focus Ruler & Selective Wavy Progress (`ui/components/HabitatExpressiveKit.kt`, `LockCommandScreen.kt`, `TimeBankHeroCard.kt`):** Rebuilt `CurboxTickRuler` around snapping `LazyRow` physics with a rolling tappable duration numeral (`5m–180m` + compact presets) and restricted animated `WAVY` progress tracks strictly to active focus/unlock countdowns (`allowWavy = true`).
- **Dropdown-First Accordion Studio & Pruned Controls (`feature/settings/AppearanceFeelStudio.kt`, `SettingsSearchCatalog.kt`):** Reorganized `Appearance & Feel` into 5 collapsible accordion sections powered by M3 `HabitatDropdownRow` pickers beneath the pinned Live Preview, and removed placebo controls (`HomeCardLayoutStyle`, `PreferredRefreshRate`, `displayDensityScale`, `uiEnhancementsEnabled`, and `RAINBOW`/`FRUIT_SALAD` palettes) while falling back legacy synced palette strings cleanly to `EXPRESSIVE`.
- **Layout & Navigation Chrome Polish (`LogHubScreen.kt`, `SkillTreeScreen.kt`, `MainActivity.kt`, `HabitatNavChrome.kt`):** Fixed Time Bank KPI chip spacing, removed intersecting cross-lines over `Root Anchor` in the Skill Tree with higher-contrast zoom controls clear of the bottom dock, suppressed duplicate Settings gear icons when using the Floating Pill dock, added bottom dock fade scrims, and removed noisy nav-tab click particle bursts.

### 9. Phase 10: Fluid Gestures, 8 GPU Tab Transitions, Analytical Button Physics & `Gestures & Motion` Studio

- **Motion Standard (`ThemeSpec.kt`, `HabitatTabTransitions.kt`):** Uses Material 3 Expressive (`MotionScheme.expressive()` / `MotionScheme.standard()`) enforcing the **Spatial vs. Effects spring split** (spatial springs allow controlled overshoot `0.90f` / `0.80f` / `0.62f`; effects springs are strictly critically damped `dampingRatio = 1.0f`). Follows Apple Fluid Interface laws (zero-latency pointer-down, 1:1 grab-offset tracking, mid-flight interruptibility, release velocity handoff, exponential momentum projection, drag-out cancel) with *Things 3* restraint and zero light-translucent stacking.
- **8 GPU Tab Transitions (`TabTransitionStyle`):** `ELASTIC_SLIDE`, `ARCHIVAL_FOLD` (3D journal hinge for PaperMatte), `ECLIPSE_DEPTH_STACK`, `STIPPLE_HORIZON` (Halton dot-curtain echoing boss art), `APERTURE_IRIS`, `TACTILE_CUBE` (`<= 30°`), `PARALLAX_CURTAIN`, and `CROSSFADE` (forced under dual reduced motion: `inAppReduceMotion || OS ANIMATOR_DURATION_SCALE == 0f`).
- **4 Continuous Indicator Morph Styles (`TabIndicatorStyle`):** `RUBBER_BAND_PILL`, `SLIDING_CAPSULE`, `UNDERLINE_GLIDE`, and `INSTANT` driven continuously by `pagerPositionProvider` across `HabitatBottomDock` and both `HabitatNavRail`s.
- **Analytical 120Hz Button Physics (`HabitatButtonPhysics.kt`, replacing deleted `Modifier.bouncyPress`):** Area-preserving squash-stretch, 3D keycap edge-lean, coupled neighbor ripple (`HabitatConnectedGroupScope`), and contact-point rim glow across 4 profiles (`OFF`, `TACTILE_CRISP`, `MAGNETIC_VIBRANT`, `ARCADE_ELASTIC`) × 6 roles (`PRIMARY_CTA`, `CONNECTED_GROUP`, `SECONDARY`, `ICON_FAB`, `CHIP_PILL`, `DESTRUCTIVE`).
- **App-Wide Fluid Gestures & Conflict Arbitration (`LocalChildGestureLock`):** Top-level `HorizontalPager` (`beyondViewportPageCount = 1`) + `habitatEdgeBackGuard(edgeGuardDp)` (per-device, excluded from sync), sub-tab pagers in `QuestsHubScreen` & `LogHubScreen`, Home pull-down (`QUICK_COMMAND | REFRESH_ALL | OFF`), dock double-tap/long-press, configurable task row `SwipeToDismissBox` actions (`defer`, `delete + undo`), vertical Boss stage swipe (`Window / Half / Full`), and lock arbitration for `CurboxTickRuler` (`64.dp` system gesture exclusion), zoomed Boss showcase (`> 1.02f`), and `SkillTreeScreen` canvas.
- **Dedicated `Gestures & Motion` Settings Tab (`GesturesMotionStudio.kt`, `SettingsScreen.kt`):** 6th `SettingsCategoryId` (`GESTURES_MOTION`, `Icons.Rounded.TouchApp`) featuring an OS `"Remove animations"` banner, collapsible pinned `Interactive Sandbox` (mini 3-page pager + morphing dock + live Button Physics Test Pad), per-device `Edge Guard` (`16/28/40dp`), and `Reset Gestures & Motion`. Shared motion/physics controls were moved out of `AppearanceFeelStudio.kt` behind a 1-tap cross-link card.
- **Accessibility & Platform:** WCAG 2.2 `2.5.7` (single-pointer tap alternative for every gesture), `2.5.2` (drag-out cancel), `2.5.8` + `48.dp` targets, RTL mirroring, and Predictive Back (`android:enableOnBackInvokedCallback="true"`).

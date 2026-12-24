# Changelog

All notable changes to Habitat Companion are documented in this file. Format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

---

## [Unreleased] — Phase 10: Fluid Gestures, 8 GPU Tab Transitions, Analytical 120Hz Button Physics & `Gestures & Motion` Studio

### Added
- **GPU Tab Transitions & Fluid Gesture Engine (`core/theme/HabitatTabTransitions.kt`):** Added 8 `TabTransitionStyle` choreographies (`ELASTIC_SLIDE`, `ARCHIVAL_FOLD`, `ECLIPSE_DEPTH_STACK`, `STIPPLE_HORIZON`, `APERTURE_IRIS`, `TACTILE_CUBE`, `PARALLAX_CURTAIN`, `CROSSFADE`), 4 continuous `TabIndicatorStyle` morphs (`RUBBER_BAND_PILL`, `SLIDING_CAPSULE`, `UNDERLINE_GLIDE`, `INSTANT`), M3 Expressive spatial vs. critically damped effects (`dampingRatio = 1.0f`) spring resolvers, momentum projection, `LocalChildGestureLock` conflict arbitration, RTL mirroring, and `Modifier.habitatEdgeBackGuard(edgeGuardDp)`.
- **Analytical 120Hz Button Physics Engine (`core/theme/HabitatButtonPhysics.kt`):** Added area-preserving squash-stretch, 3D edge-lean tilt, coupled neighbor ripple (`HabitatConnectedGroupScope`), and contact-point rim glow across 4 profiles (`OFF`, `TACTILE_CRISP`, `MAGNETIC_VIBRANT`, `ARCADE_ELASTIC`) × 6 roles (`PRIMARY_CTA`, `CONNECTED_GROUP`, `SECONDARY`, `ICON_FAB`, `CHIP_PILL`, `DESTRUCTIVE`).
- **Dedicated `Gestures & Motion` Settings Tab (`feature/settings/GesturesMotionStudio.kt`, `SettingsSearchCatalog.kt`, `SettingsDashboard.kt`, `SettingsScreen.kt`):** Added 6th Settings category (`GESTURES_MOTION`, `Icons.Rounded.TouchApp`) with an OS `"Remove animations"` banner, collapsible pinned `Interactive Sandbox` (mini 3-page pager + morphing pill dock + live Button Physics Test Pad), per-device `Edge Guard` (`16/28/40dp`), and `Reset Gestures & Motion`.
- **App-Wide Fluid Navigation & Gestures (`MainActivity.kt`, `HabitatNavChrome.kt`, `LockCommandScreen.kt`, `QuestsHubScreen.kt`, `LogHubScreen.kt`, `BossShowcaseViews.kt`, `SkillTreeScreen.kt`):** Wired real-time finger-tracking `HorizontalPager`s across top-level and sub-tab screens, continuous `pagerPositionProvider` morph on dock and rails, Home pull-down gesture (`QUICK_COMMAND | REFRESH_ALL | OFF`), dock double-tap/long-press actions, configurable task row `SwipeToDismissBox` actions (`defer`, `delete + undo`), vertical Boss stage swipe, and `CurboxTickRuler` / zoomed Boss / Skill Tree lock arbitration.

### Changed & Fixed
- **Deleted Legacy `Modifier.bouncyPress` (`HabitatShapes.kt`):** Migrated all 5 former callers (`TimeBankHeroCard`, `CurboxSetupWizard`, `SettingsHubSections`, `ThemePickerSheet` ×3) plus `HabitatExpressiveKit` to `Modifier.habitatButtonPhysics`. Zero references remain.
- **M3 Expressive MotionScheme & Dual Reduced Motion (`ThemeSpec.kt`, `AndroidManifest.xml`):** Wired `MotionScheme.expressive()` / `MotionScheme.standard()`, combined `inAppReduceMotion || OS ANIMATOR_DURATION_SCALE == 0f`, and enabled `android:enableOnBackInvokedCallback="true"` on `<application>` and `.app.MainActivity`.
- **JVM 255-Argument Constructor Fix (`HabitatUiModels.kt`, `AppearanceStore.kt`, `HabitatViewModel.kt`, `SyncedAppearanceMapper.kt`, `SyncMergeEngine.kt`):** Grouped all 27 Phase 10 gesture/motion fields into `@Immutable data class GesturesMotionPrefs` with read-only delegating getters on `HabitatUiState` (fixing `ClassFormatError` on `Phase4UiAndEconomyTest`). Added `"edge_guard"` / `"edgeguard"` to `FORBIDDEN_PREF_TOKENS` so `edgeGuardDp` remains strictly per-device.
- **De-duplicated Studio Controls (`AppearanceFeelStudio.kt`):** Moved shared motion/physics toggles out of `Appearance & Feel` behind a 1-tap cross-link to `Gestures & Motion`, leaving only Boss-specific idle/hit physics & particle bursts.

### Verification
- **Tests & Gates (`Phase10GesturesAndTransitionsTest.kt`):** **`234/234` passing** across **`35` suites** (`0` failures/errors/skipped); debug APK **`34,106,496` B**; release R8 `classes.dex` **`6,968,136` B** (`DEX_COUNT=1`, `missing_rules.txt` absent); release unsigned APK **`4,583,953` B** (`lintVitalRelease` passed). Static hygiene clean (`0` hits across `180` `.kt` files).

---

## [Unreleased] — Phase 9: Sync & Device Registration Rebuild, Breathing/Dispersing Boss Art, Anki Accordions, Calendar Overhaul, Focus Tick Ruler & Haptics

### Fixed
- **Devices & Sync UX + Deterministic LAN Port (`SyncDevicesSections.kt`, `SyncBackupSheet.kt`, `SettingsScreen.kt`, `LanSyncEngine.kt`, `DriveAppDataTransport.kt`, `SyncCoordinator.kt`):** Replaced ephemeral jumping LAN ports with fixed deterministic port `47821`, embedded `SyncDevicesFullContent` directly inside the tablet Settings right pane, added a 2-tab `+ Register / Pair Device` flow (Drive `appDataFolder` `devices.json` registry + LAN QR/6-digit code/manual `IP:Port`), replaced opaque `↑ 0 ↓ 1` sync strings with plain-English `formatSyncDeltaMessage()` receipts, and upgraded `LocalCurboxGroupMap` inputs to dropdown pickers.
- **Anki Deck Explorer & Flicker Fix (`AnkiModels.kt`, `AnkiRepository.kt`, `QuestsHubScreen.kt`, `LockCommandScreen.kt`):** Retained last valid deck cache during refresh hiccups to eliminate `9 -> 0` flicker, fixed `"deck(s)"` / `"card(s)"` pluralization, added collapsible `::` deck accordions with non-double-counted rollups, search, filter chips (`All | Tracked | Due Now | Untracked`), bulk group tracking, disabled `Verify` when 0 tracked, and hid `+$ankiPayout` (`"Set up"`) on Home when 0 decks are tracked.
- **Calendar / Agenda UX Overhaul (`CalendarModels.kt`, `AgendaController.kt`, `AgendaScreen.kt`, `AgendaModals.kt`, `AgendaSourcesSheet.kt`, `UnifiedAgendaTasksCard.kt`):** Renamed ambiguous `"Pin"` to `"Pin to Home"` / `"Pinned to Home"`, added `"Set as Frog"`, safe `"Open in Calendar"` snackbar fallback, `(i)` legend, persisted quick calendar source filter chips, `Today` jump, live `NOW` divider, temporal status pills (`Live now`, `Starts in Xm`, `Done`), past dimming, `tnum`, persisted `Hide account emails` privacy toggle, `380.dp` tablet inspector balance, and 52-dot stipple empty state.
- **Appearance Studio, Haptics & Live Polish (`AppearanceFeelStudio.kt`, `HabitatHaptics.kt`, `HabitatStylePrefs.kt`, `SettingsDashboard.kt`, `LockCommandScreen.kt`):** Fixed stale `5 · Modes & App Icon` subtitle via dynamic `formatModesSummarySubtitle()`, changed Settings Health Strip to `FlowRow` to stop `...box` clipping, added `"Pick Frog"` CTA + `(i)` explainer on Home, added `HabitatFeedback` distinct haptics plus optional `SoundEffectConstants.CLICK` tick (zero bundled audio), and removed unbacked `materialYouEnabled`, `colorsFromArtwork`, and `landscapeScaling` UI toggles.

### Changed
- **80/10/10 Breathing & Dot-Dispersing Boss Art (`BossRigRenderer.kt`, `TimeBankHeroCard.kt`):** Tuned Halton(2,3) dot/curve budgets (`2,200 / 4,400 / 7,600` dots; `22 / 38 / 58` curves), added continuous ~4.4s sinusoidal breathing (`evaluateBreathingScale`), damped spring-back radial+curl poke dispersion (`evaluatePokeDisplacement`), and radial scrim overlay behind Home CTA (`"Start Focus · Xm"`).
- **Focus Duration Tick Ruler (`HabitatExpressiveKit.kt`):** Rebuilt `CurboxTickRuler` (`5–240 min`) with bold centered `46.sp` `tnum` readout (tap to type), 120Hz `Animatable` horizontal-drag & tap lane via `drawWithCache`, labeled stops (`15, 30, 60, 90, 120, 180`), capsule thumb, `5m` detent haptics, and single preset row (`15m | 25m | 45m | 60m | 90m`).

### Verification
- **Tests & Gates (`Phase9SyncArtAnkiCalendarTest.kt`):** **`225/225` passing** across **`34` suites** (`0` failures/errors/skipped); debug APK **`34,007,192` B**; release R8 `classes.dex` **`6,853,024` B** (`DEX_COUNT=1`, `missing_rules.txt` absent); release unsigned APK **`4,518,389` B**.

---

## [Unreleased] — Phase 8.5: Dot-Stipple Boss Engravings, 120Hz Focus Ruler, Accordion Appearance Studio & Layout Fixes

### Fixed
- **Time Bank KPI & Home Spacing (`LogHubScreen.kt`, `TimeBankHeroCard.kt`, `LockCommandScreen.kt`):** Fixed overlapping Time Bank summary chips and aligned `TimeBankHeroCard` into a single calm hierarchy with an upper-right engraving clear of the ruler and consistent spacing before the earn list.
- **Skill Tree Guide Lines & Dock Clearance (`SkillTreeScreen.kt`):** Removed horizontal/vertical crosshair lines intersecting `Root Anchor`, boosted floating zoom/fit/reset control contrast, and cleared the bottom navigation dock inset.
- **Duplicate Settings Gear & Nav Scrim (`MainActivity.kt`, `LockdownTopStrip.kt`, `HabitatNavChrome.kt`):** Hid the top-bar Settings gear when the Floating Pill dock already shows its detached circular Settings button, added soft bottom dock fade scrims, and removed nav-tab click particle burst spam.

### Changed
- **Curbox-Grade Dot-Stipple Bosses & Color Mode (`BossRigRenderer.kt`, `HabitatShapes.kt`, `AppearanceStore.kt`, `SyncedAppearanceMapper.kt`):** Upgraded 5-layer engravings to `>= 90%` Halton(2,3) weighted dot-stipple with whisper contours and added `BossArtColorMode` (`Follow App Theme` vs `Boss Signature`).
- **120Hz Focus Ruler & Selective Wavy Progress (`HabitatExpressiveKit.kt`, `LockCommandScreen.kt`, `TimeBankHeroCard.kt`):** Rebuilt `CurboxTickRuler` with snapping `LazyRow` physics and compact preset pills, and restricted wavy progress animation strictly to active countdown bars (`allowWavy = true`).
- **Dropdown-First Accordion Studio & Placebo Pruning (`AppearanceFeelStudio.kt`, `SettingsSearchCatalog.kt`, `HabitatViewModel.kt`):** Reorganized `Appearance & Feel` into 5 collapsible accordion sections using `HabitatDropdownRow` beneath the pinned Live Preview, and pruned dead controls (`HomeCardLayoutStyle`, `PreferredRefreshRate`, `displayDensityScale`, `uiEnhancementsEnabled`, and `RAINBOW`/`FRUIT_SALAD` palettes with safe `EXPRESSIVE` fallback).

### Verification
- **Tests (`Phase8UnifiedOverhaulTest.kt`):** Added coverage for `computeStippleLayerComposition`, `resolveBossArtPalette`, `clampFocusDurationMinutes`/`snapToDurationPreset`, and `PaletteStyleMode` fallback (`218/218` passing across `33` test suites).

---

## [Unreleased] — Phase 8: Whole-App In-Place Overhaul, Living Articulated Boss Rigs, Metrolist Expressive Kit, Particle Bursts & ProfileInstaller 120Hz Polish

### Fixed
- **Bug A — Duplicate Home Hero Card (`LockCommandScreen.kt`, `TimeBankHeroCard.kt`):** Eliminated stacked duplicate idle hero cards by rendering strictly ONE unified `TimeBankHeroCard` when idle (`activeBumWindow == null && state.activeFocus == null`) and reserving `HeroLockBumCard` for active sessions/focus.
- **Bug B — Boss ISO-Week & Overtime Header Consistency (`BossShowcaseState.kt`, `BossScreen.kt`):** Added pure-JVM `resolveBossWeekHeader(...)` clamping ISO Week 53 overtime cleanly onto `w52_year_sovereign` (index `51`) with `" · Year-End Overtime"` and aligning `bossSlotIndex` and `isCurrentWeek` dynamically.
- **Bug C — Engraving Aspect-Ratio Squash (`BossRigRenderer.kt`, `StipplePointCloudCanvas.kt`, `BossShowcaseViews.kt`):** Added `computeSquareFitPlacement()` and locked `Modifier.aspectRatio(1f)` across `WINDOW`, `HALF_SCREEN`, and `FULL_SCREEN` stages.
- **Bug D — Scoped Per-Device Curbox Sync Tokens (`core/sync/SyncMergeEngine.kt`):** Replaced broad `tier_1`/`tier_2` substring blocks with explicit Curbox-scoped keys (`curbox_tier_1`, `curbox_tier_2`, `local_curbox_group`, `tier_1_mapping`, `tier_2_mapping`) while allowing non-Curbox keys (e.g., `reward_tier_1_bonus`).

### Added & Changed
- **Unified Expressive Kit & Bounded Particle Bursts (`ui/components/HabitatExpressiveKit.kt`, `core/theme/HabitatShapes.kt`, `core/theme/HabitatMotion.kt`):** Added `BurstParticlePool` (`MAX_PARTICLES = 24`), `HabitatBurstOverlay`, `HabitatGroupedCard`, `HabitatExpressiveSwitch`, `HabitatConnectedButtonGroup`, `HabitatMorphPrimaryButton`, `HabitatProgressBar` (`Standard | Wavy`), labeled & compact `HabitatDottedSlider` (`2–8dp`), `CurboxTickRuler`, `cookieScallopShape()`, and `teleportMorphTransition(...)`.
- **5-Layer GPU-Animated Boss Rig Renderer (`feature/rpg/BossRigRenderer.kt`, `EngravingBitmapCache.kt`):** Replaced stretched static renders with lifecycle-paused 5-layer articulated calligraphic rigs across all 52 bosses (`8` archetypes) and 11 archival Focus plates with LRU-12 caching evicted cleanly alongside `EngravingBitmapCache.clearAllLocked()`.
- **Deep Customization Studio & Per-Device Display (`feature/settings/AppearanceFeelStudio.kt`, `core/theme/CustomFontVault.kt`, `core/database/SyncedAppearanceMapper.kt`, `MainActivity.kt`):** Rebuilt `Appearance & Feel` with 6 sub-pages (Theme & `#HEX` Colors + AMOLED, Typography & SAF `.ttf`/`.otf` `CustomFontVault`, Layout/Floating-Pill Chrome/Artwork, Motion/Particles/Boss Physics, Per-Device Display & Smoothness `120Hz`/density/landscape, and Modes & 3×3 Icons). Strictly preserves per-device display/font settings across sync.
- **Navigation Chrome & Live Focus Bar (`ui/components/HabitatNavChrome.kt`, `LogHubScreen.kt`, `SettingsScreen.kt`):** Added `NavigationChromeStyle.FLOATING_PILL` (capsule dock + detached circular Settings button) and `FloatingLiveFocusBar` (rotating cookie emblem + progress arc + Pause/Stop). Added `androidx.profileinstaller:1.4.1` for AOT/baseline-profile 120Hz smoothness.

### Verification
- **Tests & Metrics (`Phase8UnifiedOverhaulTest.kt`):** Added 8 new tests bringing total to **`217/217` passing** across **33** suites (`0` failures/errors/skipped); debug APK **`31,175,680` B**; release R8 `classes.dex` **`6,764,848` B** (`DEX_COUNT=1`, `missing_rules.txt` absent); release unsigned APK **`4,469,237` B** (with `baselineProfiles`).

---

## [Unreleased] — Phase 7: Master-Detail Settings, Appearance & Feel Studio, Independent Bum Time Art, Inline Hints & Walkthrough Engine

### Fixed
- **Boss-Independent `Bum Time` Artwork (`HabitatContracts.kt`, `TimeBankHeroCard.kt`, `LockCommandScreen.kt`, `AppearanceStore.kt`, `SyncedAppearanceMapper.kt`):** Decoupled `bumTimeShowArt` (`With Art | Clean`) 100% from `challengesAndBossesEnabled`, added `HomeCardArtSource` (`ARCHIVAL_FOCUS_ART` default using the 11 Focus plates; `CURRENT_WEEK_BOSS` with automatic fallback when Bosses are off), wired `focusArtworkId` through both `Home` and Live Preview identically, and tuned engraving alpha (`0.54f` dark / `0.42f` light) and gradient scrims for crisp legibility in both `PAPER` light and `Abyssal` dark.
- **Per-Device Curbox Sync Guard (`core/sync/SyncMergeEngine.kt`):** Added `curbox_map`, `local_curbox`, `group_map`, `app_blocker_group`, `focus_group`, `tier_1`, and `tier_2` to `FORBIDDEN_PREF_TOKENS` so cross-device theme/motion sync can never overwrite local Curbox group IDs.

### Changed
- **Master-Detail `Settings` Dashboard Hub (`SettingsDashboard.kt`, `SettingsSearchCatalog.kt`, `SettingsScreen.kt`):** Rebuilt Settings around a Search Bar, 5-chip live Health Strip (`Curbox | Shizuku | Sync | Gemini | Anki`), 5 grouped category cards, `?` Help tours/reset sheet, `← Back` + `BackHandler` drill-downs, and a ~38%/62% tablet split pane.
- **Appearance & Feel Studio (`AppearanceFeelStudio.kt`):** Rebuilt Customization with a pinned collapsible Live Preview reusing `TimeBankHeroCard`, a `Tap to Feel` button, and 4 calm cards (*Theme & Colors* with live `Sync theme across devices` toggle, *Home Card Artwork* with `Swap Engraving` + 11-plate strip, *Motion & Feel* with collapsed `Advanced` physics, and *Modes & App Icon* with a 3×3 picker for all 9 `Launcher*` icons).
- **Inline Hints & Bulletproof Walkthrough Engine (`SettingHint.kt`, `SpotlightTourController.kt`, `OnboardingPreviewOverlay.kt`):** Added 12 plain-English `SettingHintId` topics behind `SettingInfoButton` icons and 1 dismissible `ContextTipBanner` per tab (`habitat_hints_prefs`). Rewrote tours around compile-time-safe `enum class WalkthroughTarget` & `TourRoute` on mounted screens (`QUICK_START` 8-step + 3 mini-tours), jitter-guarded registration, `safeDrawingPadding()`, unconditional `BackHandler`, and a bounded `1,200 ms` anchor timeout with auto-skip.

### Verification
- **Tests & Metrics (`Phase7UiSettingsAndWalkthroughTest.kt`):** Added 5 new tests bringing total to **`209/209` passing** across **32** suites (`0` failures/errors/skipped); debug APK **`33,357,174` B**; release R8 `classes.dex` **`6,581,788` B** (`DEX_COUNT=1`, `missing_rules.txt` absent); release unsigned APK **`4,403,701` B**.

---

## [Unreleased] — Phase 6: Expressive Motion, Truth-Locked Preview, Theme Gallery, 9 Upgraded Icons, Segmented Settings, Reorderable Layouts, Boss Re-Add & Guided Curbox Wizard

### Added
- **Expressive Morphing Physics (`core/theme/HabitatShapes.kt`):** Added `MotionCalibration` (`CALM | EXPRESSIVE (default) | MAXIMUM`), `HabitatMotionTuning`, `LocalHabitatMotionTuning`, `metrolistGroupShape()`, and GPU-only `Modifier.bouncyPress()` (squash + spring overshoot + haptic tick, respects `reduceMotion`). Material 3 `1.5.0` confirmed active.
- **Truth-Locked Home / Preview Parity (`feature/lockdown/TimeBankHeroCard.kt`, `LockCommandScreen.kt`, `SettingsHubSections.kt`):** Shared single-source-of-truth `TimeBankHeroCard` identically between `Home` (`With Art | Clean`) and `Settings → Customization`'s pinned collapsible Live Preview (`Show Preview` / `Hide Preview`, `rememberSaveable`). Added persisted & synced `bumTimeShowArt`, `showBossCardOnHome`, `motionCalibration`, `bounceIntensity`, `shapeMorphAmount`, `colorVibrancy`, and `cornerRoundness`.
- **Consolidated Theme Gallery & 9 Upgraded Adaptive Icons (`core/theme/ThemeCatalog.kt`, `feature/settings/ThemePickerSheet.kt`, `res/drawable/ic_launcher_*`):** Consolidated 12 searchable/filterable themes with `Reroll`, `Lock Light/Dark`, `Undo`, `Aa` contrast swatch grid, and cross-device sync (default ON). Upgraded all 27 adaptive icon vector drawables (`9` icons × `bg`/`fg`/`mono`) strictly inside the 66dp safe zone.
- **Segmented 6-Sub-Tab Settings & Reorderable Layouts (`feature/settings/SettingsHubSections.kt`, `LayoutOrderStore.kt`, `SettingsScreen.kt`):** Added `Customization | Layout | Lock & Curbox | Study & AI | Sync & Backup | Diagnostics`, persistent top live Search, 5-pill live Health Strip (`Curbox | Shizuku | Sync | Gemini | Anki`), and reorderable tabs/sections (`Settings` protected, non-hideable).
- **Impossible-to-Lose Boss Menu Re-Add (`ModuleVisibilityCoordinator`, `LogHubScreen.kt`, `SettingsHubSections.kt`):** Unified `challengesAndBossesEnabled` ↔ `LayoutOrderState` with 3 explicit 1-tap restore entry points (inside `More`, `Settings → Customization`, and `Settings → Layout`) preserving all XP, skills, and defeated bosses.
- **Guided 6-Step Curbox Setup Wizard & Drift Inspector (`core/curbox/CurboxSyncHealth.kt`, `feature/settings/CurboxSetupWizard.kt`):** Added `Reducers → Advanced → Curbox API → Allow other apps` step-by-step guidance, live auto-discovered group dropdowns with 1-group fallback, `IN_SYNC | SYNC_MISMATCH | UNBOUND | PERMISSION_NEEDED` drift evaluator, `10s` auto-release round-trip test lock, and redacted diagnostics copy.
- **ISO Week 53 Overtime Guard (`HabitatContracts.kt`, `BossScreen.kt`):** Clamps `2026-12-28`..`2027-01-03` cleanly onto `w52_year_sovereign` labeled `Year-End Overtime`.
- **Performance & Packaging Slimming (`EngravingMaskEngine.kt`, `LedgerDatabase.kt`, `app/build.gradle.kts`):** Switched engraving contour scratch to compact quantized `ByteArray` (75% less transient mask RAM), added non-destructive `idx_ledger_events_type` & `idx_ledger_events_device_ts` indexes, and expanded `META-INF` resource excludes.
- **Tests & Verified Metrics (`Phase6OverhaulAndOptimizationTest.kt`):** Added 8 new tests bringing total to **`204/204` passing** across **31** suites (`0` failures/errors/skipped); debug APK **`32,504,946` bytes**; release APK **`4,469,237` bytes (`4.26 MiB`)** with `isShrinkResources = true`; single R8 dex **`6,754,720` bytes** (`DEX_COUNT=1`, `missing_rules.txt` absent).

---

## [Unreleased] — Phase 5B: 52-Week Boss Roster, Two-Stage Stipple Engraving Engine & 3-Mode Showcase

### Added
- **52 Curated Weekly Bosses (*The Year of Four Monuments*, `HabitatContracts.kt`, `LegacyBossArchive.kt`, `RiteCatalog.kt`, `BossThemeProfiles.kt`):** Replaced all 30 retired pre-Phase-5B bosses with **52 unique bosses** across 4 × 13-week Acts (`SUNKEN_WATCH` Q1, `IRON_QUARRY` Q2, `PALE_OBSERVATORY` Q3, `BLACK_ARCHIVE` Q4), double-ring Quarter Finales (`W13`, `W26`, `W39`), and triple-ring Year-End Finale (`W52`). Every `aspectWeakness` binds strictly to Phase 5A `SkillTreeCatalog.BRANCH_ORDER` IDs (`DEPTH`, `VEIL`, `REAPER`, `CRAFT`). Added read-only `LegacyBossArchive` fallback mapping all 30 retired IDs so older defeats and sync envelopes remain safe.
- **Two-Stage Stipple Engraving Pipeline & Bounded LRU Cache (`EngravingSpecs.kt`, `EngravingMaskEngine.kt`, `EngravingBitmapCache.kt`, `StipplePointCloudCanvas.kt`, `PointCloudProvider.kt`):** Deleted the 5 legacy `feature/rpg/bossart/*.kt` builders and empty `bossart/` directory. Added pure-JVM tonal-mask SDF + Halton(2,3) blue-noise weighted stipple + cross-hatching + edge-boost contours for all 52 bosses and 11 Focus artworks. Bakes off-thread on `Dispatchers.Default` into a bounded per-LOD LRU `ImageBitmap` cache (`FULL_SCREEN: 2`, `HALF_SCREEN: 4`, `THUMB: 16`) with `HabitatCompanionApp.onTrimMemory()` / `onLowMemory()` eviction, lower-LOD instant preview cross-fade, polarity-aware `PAPER` light vs `Abyssal Mode` dark plates, Act corner glyphs, Roman numeral plates, and GPU-only `graphicsLayer` tap feedback.
- **3-Mode Expandable Boss Showcase, Codex & Aspect Tree Jump (`BossShowcaseState.kt`, `BossShowcaseViews.kt`, `BossScreen.kt`, `LogHubScreen.kt`, `SkillTreeScreen.kt`):** Added `WINDOW` inline card, `HALF_SCREEN` (`COMPACT` bottom sheet / `EXPANDED` side-by-side split pane with `BackHandler`), and `FULL_SCREEN` edge-to-edge zoomable gallery (`1.0x–3.0x` pinch/pan, double-tap reset, toggleable minimal HUD, `Prev/Next` wrapping with neighbor thumbnail prefetch), ISO-week rotation (`Africa/Cairo`), filterable 52-Week Codex (`All | Defeated | Current | Upcoming`, `Q1–Q4`, shadowed locked silhouettes), and direct weakness-chip jumping to the matching reworked Aspect Tree branch.
- **Tests & Verified Metrics (`Phase5BBossesAndStippleTest.kt`):** Added 7 new tests bringing total to **`196/196` passing** across **30** test suites (`0` failures/errors/skipped), debug APK **`31,507,143` bytes** (`+1,674` vs Phase 5A), single R8 dex **`6,610,204` bytes** (`+33,112` vs Phase 5A), and `missing_rules.txt` absent.

---

## [Unreleased] — Phase 5A: App-Wide Bug & UI Audit, Carryovers & Aspect Tree Rework

### Added
- **Aspect Tree (Skill Tree) Rework (`feature/rpg/SkillTreeScreen.kt`, `AspectTreeInspector.kt`, `ui/state/HabitatContracts.kt`):**
  - Added polarity-aware high-contrast branch accents for both `PAPER` light (architectural blueprint grid) and `Abyssal Mode` dark (constellation star chart), eliminating hardcoded low-contrast cyan.
  - Pre-allocated cached `Path` and `PathEffect` primitives outside `Canvas` `onDraw` (zero per-frame allocations) and rendered **4 edge states** (`LOCKED`, `AVAILABLE`, `UNLOCKED`, `HIGHLIGHTED` full upstream + downstream chain).
  - Added distinct tier shapes (Ring 0 double-bordered Starter, Ring 1–2 Core, Ring 3 chamfered Keystone, Ring 4 double-bordered Apex bridge), cardinal branch axis labels, unlock ring-burst feedback (respects `reduceMotion`), and `HabitatHaptics` feedback.
  - Switched `EXPANDED` (`>= 600.dp`) tablets to a persistent right-hand inspector pane while keeping `COMPACT` phones on a `BackHandler`-dismissible bottom sheet; added clickable **Unlocks Paths** downstream rows alongside **Prerequisites**.
  - Converted `List` mode to collapsible branch accordions with `LinearProgressIndicator` bars, `contentType = "branch_header"`, and `rememberSaveable` collapse state.
  - Exposed public `SkillTreeCatalog.BRANCH_ORDER`, `prerequisiteChain()`, `downstreamDependents()`, and `validateDag()` helpers for Phase 5B boss weakness linking.
- **Atomic Unlock Guard & Tests (`ProgressionEconomyController.kt`, `HabitatViewModel.kt`, `Phase5ASkillTreeAndAuditTest.kt`):** Added pure `attemptUnlockNode()` sealed outcome serialized by `skillTreeLock` to eliminate rapid-tap double-spends, plus 8 new tests bringing the suite to **`189/189` passing** across **29** test suites (`0` failures), single R8 dex (`6,577,092` bytes), and debug APK (`31,505,469` bytes).

### Fixed
- **App-Wide Audit Fixes:** Fixed frozen Emergency Override cooldown countdown ticker in `LockCommandScreen`; added `maxLines`/`Ellipsis` overflow guards in `LockCommandScreen` and `SettingsScreen`; switched tab/sub-tab/filter/code state to `rememberSaveable` across `MainActivity`, `PassConfirmSheet`, `ProofGallerySheet`, `SettingsScreen`, `SyncDevicesSections`, and `SkillTreeScreen`; added scrolling + IME/nav-bar padding to `TimeBankSheet` and `QuestsHubScreen` two-pane left summary; fixed `PassConfirmSheet` Fast Preview chip `48.dp` target and `SyncDevicesSections` full-row `Switch` accessibility; added `Locale.US` formatting; refreshed `QuestsHubScreen` `todayDate` on midnight rollover; added explicit `key`/`contentType` keys in `QuestsHubScreen`, `ShopScreen`, `SettingsScreen`, `QuickCommandPalette`, and `DurationWheelPicker`.

---

## [Unreleased] — Phase 4: Curbox-Serious 5-Tab Polish, Cached Stipples, Day-Pass Cross-Check & Pre-Publish Audit

### Added
- **5-Tab Curbox-Serious UI Restructure (`app/MainActivity.kt`, `QuestsHubScreen.kt`, `LogHubScreen.kt`, `SettingsScreen.kt`):** Consolidated top-level navigation to **`Home | Tasks | Shop | More | Settings`** (`NavPreset.BALANCED`), removed duplicate full-screen settings overlay state and unused `BossHubScreen.kt`, added `ANYTIME` sub-tab + Proof Gallery button + `contentType` keys in `QuestsHubScreen`, expanded `More` (`Time Bank | Proofs | Skill Tree` + conditional `Challenges`), and embedded Anki, Change Delay, Lock Rules, and Essentials Allowlist cards cleanly under `Settings → General`.
- **Curbox-Serious Defaults & Opt-In Toggles (`core/database/HabitatStylePrefs.kt`, `CustomizationScreen.kt`):** Set calm `PAPER` / `LIGHT` / `STANDARD` / `NORMAL_SOFT` defaults with `challengesAndBossesEnabled = false` and surface `Abyssal Mode` + `Challenges & Bosses` (`toggle_challenges_and_bosses`) toggles inside `Settings → Customization`. Disabling Challenges & Bosses hides boss/challenge chrome while strictly preserving RPG XP, levels, `skillPoints`, `skillTreeNodes`, and `defeatedBossIds`.
- **Dot-Matrix Removal & Cached Boss Stipple Canvas (`feature/rpg/StipplePointCloudCanvas.kt`, `ui/components/DotMatrixBackdrop.kt`):** Removed animated root dot-matrix grid loops, gated `AmbientDustParticlesCanvas` strictly to `Abyssal Mode && dustEnabled && !reduceMotion`, and pre-baked static Boss stipple clouds once per `StippleCacheKey` into offscreen `ImageBitmap` instances.
- **Vacation / Day-Pass 3-Gate Cross-Check & Purchase Guards (`feature/lockdown/VacationPassCrossCheck.kt`, `PassConfirmSheet.kt`, `HabitatViewModel.kt`):** Enforced fail-closed `Calendar` + `Tasks` + live `Gemini Risk` checks with a 3-row live status card + Retry button before allowing `PassType.DAY`, plus atomic `passPurchaseMutex.tryLock()` + `cost > 0 && gold >= cost` guards across passes, consumables, upgrades, and cosmetics.
- **Home Time Bank Summary & Daily Rituals (`feature/lockdown/LockCommandScreen.kt`):** Added top Time Bank summary (`Today Xm · Piggy Ym`), `Start Focus` CTA, and inline `Eat the Frog` / `Daily Boost (+15%)` card.
- **Post-Merge Overdraft Clamping & Tests (`core/sync/SyncMergeEngine.kt`, `Phase4UiAndEconomyTest.kt`):** Added idempotent `OVERDRAFT_CLAMPED` ledger clamping (excluded from `earnedTodayMinutes`), renamed `Phase2LockdownCards.kt` → `LockdownPolicyCards.kt`, updated LAN transport labels, and added 9 Phase 4 unit tests bringing the suite to **`181/181` passing** across **28** test suites (`0` failures), single R8 dex (`6,551,544` bytes), and debug APK (`31,504,951` bytes).

---

## [Unreleased] — Phase 3: Instant LAN Sync, Pairing-Code Gemini Key Vault, Anti-Cheat Conflict Resolver & Synced Themes

### Added
- **Pairing-Code Encrypted Gemini Key Vault (`core/sync/PairingKeyVault.kt` & `DriveAppDataTransport.kt`):** Added `PairingKeyVault` & `PairingVaultSessionManager` using an unambiguous 32-character alphabet (`PAIRING_ALPHABET`, excluding `0/O/1/I/l`), `PBKDF2WithHmacSHA256` (`>= 100,000` iterations, `16B` salt, `12B` random IV, `AES/GCM/NoPadding` 256-bit key with bound AAD), strict **5-minute TTL**, and **max 5 failed attempts** lockout (destroying the active session and rotating codes). Supports both direct LAN `/pair-vault` and Drive `appDataFolder` (`vault_<id>.enc.json` with automatic expired-blob cleanup).
- **Layer 1 Instant LAN Sync (`core/sync/LanSyncCrypto.kt`, `LanSyncEngine.kt`):** Added Wi-Fi-gated `NsdManager` (`_habitat-sync._tcp.`) + coroutine `ServerSocket` (`/health`, `/pair-vault`, `/sync`) transmitting AES-256-GCM frames (`12B` IV, `128-bit` tag, `senderDeviceId|timestampMs|nonceB64` AAD) with `LanReplayGuard` (`5m` skew + nonce replay rejection), automatic peer promotion on first valid authenticated frame, and calm `ISOLATED_OR_UNAVAILABLE` degradation on AP/client isolation.
- **6-Layer Anti-Cheat Conflict Resolver (`core/sync/SyncMergeEngine.kt`, `TimeBankEngine.kt`):** Added deterministic post-merge daily category cap clamping (`planPostMergeCapClamping` emitting idempotent `clamp_<sourceEventId>` `CAP_CLAMPED` records), `5m` clock-tamper & unlock-window clamping (`sanitizeIncomingEnvelope`, `sanitizeLockdownWindow`, `CLOCK_SKEW_CLAMPED` / `WINDOW_CLAMPED`), cross-device `maxEmergencyOverrideTimestamp()` cooldown propagation, expanded `FORBIDDEN_PREF_TOKENS` (`lan_key`, `shared_key`, `pairing`, `vault`), and inspectable `ConflictAuditRecord`s.
- **Synced Themes & Sync UI (`core/database/SyncedAppearanceMapper.kt`, `SyncBackupSheet.kt`, `SyncDevicesSections.kt`):** Added Lamport LWW `SyncedAppearanceState` wired with loop protection to DataStore + `HabitatStylePrefs`, plus `Lockdown & Time Bank` / `Theme & Appearance` toggles, `LanSyncSection`, `PairingVaultSection`, and `ConflictAuditSection`.
- **Targeted Tests:** Added `Phase3SyncAndResolverTest.kt` (7 comprehensive unit tests) bringing the suite to **`172/172` passing** (`0` failures).

### Fixed
- **Phase 2 Carryover Hardening:** Added `wm.pruneWork()` prior to `enqueueUniquePeriodicWork` in `SyncWorker`, persisted `Settings.Global.BOOT_COUNT` inside `SettingsChangeDelayStore` (`reconcileOnClock()`) so rebooting even with matching/higher `elapsedRealtime()` resets loosening delays conservatively, and regression-tested `0m`-bank Emergency Override clamping (`>= 0`) and Anki `4:00 AM` cross-midnight `rated:1` day boundaries.

---

## [Unreleased] — Phase 2: Rollover, Piggy Bank, Daily Caps, Change Delay, Anki 2-Stage, End-of-Unit & Schedule Import

### Added
- **Midnight `12:00 AM` Rollover & Weekend Piggy Bank (`feature/lockdown/TimeBankEngine.kt`):** Added `logicalDayKey()`, `nextRolloverEpochMs()`, `isWeekendDay()`, `didWindowCrossRollover()`, and cross-device idempotent `planMidnightRolloverSweeps()` (`eventId = "rollover_<yyyy-MM-dd>"`), moving unused positive `TODAY` minutes into `WEEKEND_PIGGY_BANK` (`FRI_SAT` default or `SAT_SUN`) while forcing re-lock on rollover boundaries (`PassReconciler` + `SyncWorker`).
- **Daily Category Earn Caps (`[CAT:LAB]`, `[CAT:LECTURE]`, `[CAT:TASK]`, `Anki`, `Focus`, `Boss`):** Added `EarnCategory`, `UnifiedTaskModels.deriveEarnCategory()`, `clampEarnByDailyCap()`, and `CategoryCapBarsCard`. Reaching a daily cap mints `0m` Bum Time while still recording task completion and RPG XP.
- **Anti-Cheese Settings Change Delay (`feature/lockdown/SettingsChangeDelayStore.kt` & `Phase2LockdownCards.kt`):** Stricter edits apply immediately and cancel weaker pending edits; looser rule/cap edits queue behind monotonic `SystemClock.elapsedRealtime()` (`habitat_change_delay_prefs.xml`) with automatic `AppContainer` resume clock checks and reboot safety.
- **Two-Stage Anki Verification (`feature/anki/AnkiRepository.kt` & `QuestsHubScreen.kt`):** Stage 1 Daily Target (`anki_daily_<yyyy-MM-dd>`) tracks studied minutes against `ankiDailyTargetMinutes` (default `15m`); Stage 2 Clear Bonus (`anki_clear_<yyyy-MM-dd>`) checks `dueTotal == 0 && nonSuspendedTotal > 0` (suppressing empty decks) and respects `TimeBankRules.capForCategory(EarnCategory.ANKI)`.
- **End-of-Unit Block Proofs (`feature/proofs/EndOfUnitBlock.kt` & `GeminiProofVerifier.kt`):** Tracks multi-question unit reviews (`habitat_end_of_unit_prefs.xml`), extracts `questions_answered` and `score_text` via Gemini Vision, honors `requireProofPoseCheck`, and routes `Verified`/`Rejected` outcomes through `CameraProofSheet` and `TimeBankStore`.
- **Gemini Syllabus / Schedule Import (`feature/tasks/ScheduleImport.kt` & `ScheduleImportSheet.kt`):** Extracts structured `ScheduleImportItem` drafts from `<= 8 MB` screenshots or PDFs using the BYOK Gemini key (`cacheDir/schedule_import_tmp/` auto-cleaned), lets users inspect/edit/toggle `[CAT:*]` tags, and commits tasks + optional calendar events via `AgendaController`.
- **Targeted Tests:** Added `Phase2LockdownTest.kt` (8 comprehensive unit tests) bringing the suite to **`165/165` passing** across **26** test suites (`0` failures).

### Fixed
- **Phase 1B Carryover Cleanups:** Removed redundant null/true checks (`LockCommandScreen.kt`, `Phase2LockdownCards.kt`), removed unused local `payoutMinutes` in `QuestsHubScreen.kt`, and ensured `SyncWorker` uses `ExistingPeriodicWorkPolicy.UPDATE`.

---

## [Unreleased] — Phase 1B: Day-1 Core Lockdown Loop

### Added
- **Cross-device Time Bank & Lockdown Sync (`core/sync/`):** Added append-only `SyncedTimeBankEntry` (deduplicated strictly by `eventId`) and wall-clock `LockdownSyncState` envelopes (`LOCKED | STUDY_FOCUS | BUM_TIME_ACTIVE`, `startedAtEpochMs`, `endsAtEpochMs`, `activeTier`, `lamportClock`, `originDeviceId`) wired into `SyncModels`, `SyncMergeEngine`, `SyncPrefsStore`, and `SyncCoordinator` (compatible with Drive `appDataFolder`, SAF/Syncthing, and `.jsonl`). Added `SyncCategoryToggles.lockdown`.
- **Tier 1 / Tier 2 Enforcement & Single-Group Fallback (`core/curbox/`):** Added `CurboxClient.applyLockdownState()` and `LocalCurboxGroupMap.resolveTierTargets()` (`exact -> peer -> legacy -> sole non-empty`) triggered immediately on local changes and remote merges. Updated `LocalCurboxGroupMapSection` with wrapping `FlowRow` `48.dp` tier chips.
- **Essentials Allowlist Checklist (`feature/lockdown/`):** Added `DEFAULT_ESSENTIALS_ALLOWLIST` (utilities, Uber, banking, WhatsApp, Messenger, tablet/laptop Telegram) persisted in `habitat_time_bank_prefs` and rendered via `EssentialsAllowlistCard`.
- **`5m Emergency Override` (`feature/lockdown/`):** Added confirmation `AlertDialog`, cooldown gating (`emergencyOverrideCooldownMinutes = 120`), configurable penalty (`emergencyOverridePenaltyMinutes = 10`, `emergencyOverridePenaltyGold = 0`), permanent `EMERGENCY_OVERRIDE` audit entry retention across `> 500` event pruning, distinct active warning state, zero early re-lock refund (`computeEarlyRelockRefundMinutes()` returns `0`), and `0:00` auto re-lock.
- **Targeted Tests:** Added `Phase1BLockdownSyncTest.kt` (8 unit tests) bringing the suite to **`156/156` passing** (`0` failures).

### Fixed
- **Strict Fail-Closed Proof Parsing (`feature/proofs/GeminiProofVerifier.kt`):** Removed `?: verifiedRaw` fallback so missing or non-boolean `challenge_matched` or `task_matched` fields return `Verdict.RetryableError` (zero Bum Time minted on `Rejected`/`Pending`/`Error`).
- **`0:00` Bum Time Re-Lock Reconciliation (`core/curbox/PassReconciler.kt`):** Removed early return when `OwnedPass` plan is empty so `TimeBankStore.activeBumWindow` and Emergency Override windows always reconcile on alarm, `BOOT_COMPLETED`, app update, time/timezone change, and foreground resume.
- **Persisted `TaskProofGate`:** Confirmed `TaskProofGate` derives strictly from persisted SQLite columns in `habitat_tasks_proofs.db` with zero in-memory-only overrides.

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
- Reorganized `:app` into clean single-module `app/`, `core/` (`curbox`, `database`, `diag`, `runtime`, `shizuku`, `sync`, `theme`), `feature/` (`anki`, `lockdown`, `proofs`, `rpg`, `settings`, `tasks`), and shared `ui/` (`components`, `state`) packages while keeping all frozen contracts (`aidl/`, `Launcher*` aliases, `CurboxUnlockConditionActivity` FQCN, DB schemas, and backup XML exclusions) unchanged.
- Renamed `SliceRepositories.kt` → `HabitatRepositories.kt` and mirrored `app/src/test/kotlin/com/habitat/companion/` 1-to-1 into `core/` and `feature/` (renaming `CoreOverhaulTest` → `CurboxCoreEngineTest`, `HardeningVerificationTest` → `HardeningGuardsTest`, `FutureProofArchitectureTest` → `PluginAndPassArchitectureTest`, and `OptimizationHelpersTest` → `LedgerOptimizationTest` with all 148 test assertions preserved).
- Removed 3 proven-dead UI files with zero external references: `WidgetPreviewCards.kt`, `CalendarSettingsCard.kt`, and `CameraProofSubViews.kt`.
- Added inline rationale comments across `AndroidManifest.xml`, `backup_rules.xml`, and `data_extraction_rules.xml`.
- Added `docs/LOCKDOWN_AND_ECONOMY.md` and `docs/UI_AND_THEMING.md`, linked them from `README.md`, and updated all moved paths across `README.md`, `docs/ARCHITECTURE.md`, and `docs/PLUGIN_SDK.md`.
- Reconciled `docs/PLUGIN_SDK.md` to reflect the actual single-module `:app` layout instead of legacy multi-module placeholders.
- Expanded `.gitignore` to cover `debug.keystore`, `debug.keystore.base64`, `.backups/`, `.habitat_backup_*/`, and `*.log`.

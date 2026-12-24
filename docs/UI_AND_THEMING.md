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
- **Cached Boss Stipple Artwork (`feature/rpg/StipplePointCloudCanvas.kt`):** All **30 procedural boss/focus stipple builders** under `feature/rpg/bossart/` pre-bake **once** into an offscreen `ImageBitmap` keyed by `StippleCacheKey`, eliminating continuous idle `withFrameNanos` point-cloud redraws while keeping tap bursts snappy.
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

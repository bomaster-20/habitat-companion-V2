---
name: compose-motion-craft
description: Habitat Companion Jetpack Compose motion, physics, visual restraint, typography, reduced motion, and WCAG 2.2 touch-target engineering rules.
---

# Compose Motion Craft (Habitat)

Motion exists to clarify spatial continuity and tactile feedback at 120Hz — never to decorate routine taps.

## Physics & Timing
- **Spatial springs** (position, size, sheet/tab glide, pager settle): controlled overshoot only (`dampingRatio` `0.62f–0.90f` per `SpringSnappiness`; default balanced `0.80f`).
- **Effects springs** (color, alpha, opacity, highlight borders): critically damped (`dampingRatio = 1.0f`) — never bounce color or opacity.
- **Enter / Exit asymmetry**: Ease-out enters, snappy exits. Never trap the user waiting for an exit animation before accepting input.
- **Interruptible pointer tracking**: Pager glides, drags, and pull-downs follow the finger 1:1 in draw/layer phase (`graphicsLayer { }`, `drawWithCache { onDrawBehind { } }`). Never lock input during settle.
- **Drag-out-to-cancel**: Press/hold controls (forfeit hold, swipe triggers) must cancel cleanly if the pointer exits the target bounds.

## Dual Reduced Motion (Mandatory)
- Gate EVERY animation, spring, infinite rotation, frame clock, and particle burst on **`tuning.effectiveReduceMotion`** (`inAppReduceMotion || ANIMATOR_DURATION_SCALE == 0f`).
- Never check `tuning.reduceMotion` directly in UI code — doing so ignores the OS Accessibility animator scale.
- When `effectiveReduceMotion` is true: stop infinite transitions cleanly, swap spatial transitions to calm instant/crossfade, disable particle bursts, and keep haptics respectful of user settings.

## Visual Craft & Restraint
- **Tabular numerals (`tnum`)**: All live timers, countdowns, durations, gold balances, percentages, and XP counters MUST use `fontFeatureSettings = "tnum"` so digits never jitter horizontally at 1Hz/120Hz.
- **Surface honesty**:
  - **AMOLED / Dark**: Crisp hairline borders (`0.75.dp–1.dp`), true black `#000000` canvas where configured, zero muddy gray drop shadows.
  - **PAPER / Light**: Flat archival ink contrast and restrained grain/rules — avoid stacked glowing shadows.
- **Zero routine-tap particle spam**: Reserve bursts (`burstController.fire`) strictly for meaningful milestones (boss impact, quest verify, unlock, reroll) — never on tab switches, switches, dropdowns, or list row taps.
- **Cut unnecessary animations**: If an animation does not communicate state change, hierarchy, or physical cause-effect, remove it.

## Accessibility (WCAG 2.2)
- Minimum **`48.dp x 48.dp`** interactive touch target on every button, chip, icon toggle, stepper, and clickable row (`Modifier.minimumInteractiveComponentSize()`). Never shrink an `IconButton` below `48.dp`; size only the inner `Icon`.
- Provide **single-tap alternatives** for every gesture-only action (double-tap, pull-down, long-press hold, pinch-to-zoom reset).
- Meaningful `contentDescription` on non-decorative icons and actions; `null` for purely decorative visuals.

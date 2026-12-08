# Center dock button and lockscreen swipe-up design

## Intent
Remove the joystick/thumbstick visuals from the launcher's center dock button, and replace the lock screen's center hold-to-unlock button with a swipe-up gesture so the lower-center thumb zone stays unobstructed for both side-mounted and under-display fingerprint sensors.

## Goals / Non-Goals / Anti-Goals
- **Goals:**
  - Clean circular ring toggle button in `ArcDock` without directional chevrons or inner thumbstick nub.
  - Lock screen without `LockHoldButton`, matching `ArcDock`'s `170.dp` height (`22.dp` top + `84.dp` body + `64.dp` bottom) and supporting swipe-up anywhere on the lock screen to unlock/wake.
- **Non-Goals:** Adding custom biometric UI or changing `LockScreenActivity`'s `ACTION_USER_PRESENT` / `requestDismissKeyguard` flow.
- **Anti-Goals:** Interactive controls or overlays in the lower-center fingerprint sensor zone on the lock screen.

## Approaches
- **Direct in-place update (selected):** Update `ArcDock` and `LockScreenHud` directly and update `LockScreenHudTest` to match. Simple, localized, and preserves existing `LockScreenActivity` and `TerminalDreamService` contracts.
- **Alternative rejected:** Adding a configurable unlock mode toggle (hold vs. swipe). Unnecessary complexity when the goal is a clean fingerprint-friendly swipe-up lock screen.

## Design
1. **`ArcDock.kt` (`dock_sidebar_toggle`):** Keep the `84.dp` circular button, `cardFill` background, and active/inactive outer ring stroke (`palette.accent` vs `palette.inactiveRing`). Remove the four cardinal chevron paths and the `32.dp` inner thumbstick `Canvas`.
2. **`LockScreenHud.kt`:**
   - Remove `LockHoldButton` and unused hold-animation imports/constants (`UNLOCK_HOLD_DURATION_MS`).
   - Keep `LockScreenArcDock` at the same `170.dp` height as `ArcDock` (`padding(top = 22.dp, bottom = 64.dp)` around an `84.dp` centered container) showing `"SWIPE UP TO UNLOCK"` or `"SWIPE UP TO WAKE"`.
   - Attach vertical drag detection (`detectVerticalDragGestures`) to `LockScreenHud`'s root `Box` so dragging upward by at least `72.dp` triggers `onUnlock()`, with subtle upward translation feedback and spring/tween snap-back on early release or `unlockResetNonce` increment.
3. **`LockScreenHudTest.kt`:** Update label assertions (`"SWIPE UP TO UNLOCK"`, `"SWIPE UP TO WAKE"`) and replace the hold-duration test with a swipe-up threshold test (short swipe does not unlock; full upward swipe triggers `onUnlock`).

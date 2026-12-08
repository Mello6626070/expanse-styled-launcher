# Center Dock Button & Lockscreen Swipe-Up Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Remove joystick visuals from the launcher's center dock toggle button and replace the lock screen's center hold-to-unlock button with a fingerprint-friendly swipe-up gesture while keeping the bottom dock `170.dp` tall.

**Architecture:** Two self-contained Compose UI updates: simplify the `Canvas` drawing inside `ArcDock`'s `dock_sidebar_toggle` button, and replace `LockHoldButton` inside `LockScreenHud` with a vertical drag-to-unlock gesture on the root container plus a `170.dp`-tall `LockScreenArcDock` footer. Existing `LockScreenActivity` (`ACTION_USER_PRESENT`, `requestDismissKeyguard`) and `TerminalDreamService` contracts remain unchanged.

**Tech Stack:** Kotlin, Jetpack Compose, Robolectric + Compose UI Test (`./gradlew testDebugUnitTest`).

**Spec:** [docs/superpowers/specs/2026-12-08-dock-button-and-lockscreen-swipe-design.md](docs/superpowers/specs/2026-12-08-dock-button-and-lockscreen-swipe-design.md)

## Global Constraints

- `ArcDock` `dock_sidebar_toggle` remains `84.dp` circular, keeping `testTag("dock_sidebar_toggle")`, `contentDescription = "Toggle sidebar"`, and `onToggleSidebars()`.
- `LockScreenArcDock` matches `ArcDock`'s `170.dp` height (`padding(top = 22.dp, bottom = 64.dp)` around an `84.dp` centered container) with no interactive button in the lower-center fingerprint zone.
- `LockScreenHud` displays `"SWIPE UP TO UNLOCK"` (normal) and `"SWIPE UP TO WAKE"` (dream mode) and triggers `onUnlock()` on an upward swipe of at least `72.dp`.
- `LockScreenHud` preserves `unlockResetNonce: Int` so `LockScreenActivity` can reset drag state if keyguard dismissal is cancelled or errors.

## Review Focus

- Downward swipe or tap on `LockScreenHud` must not trigger `onUnlock()`.
- Releasing an upward swipe shorter than `72.dp` must snap drag offset back to `0f` and not trigger `onUnlock()`.
- Repeated upward swipes within one gesture (dragging past `72.dp`, then continuing to drag before release) must invoke `onUnlock()` at most once per gesture.
- Incrementing `unlockResetNonce` after a keyguard cancel/error must reset any visual drag offset back to `0f` and allow a subsequent swipe-up to unlock.
- `LockScreenArcDock` height must remain `170.dp` (matching `ArcDock`) and `lock_unlock_button` must not exist in the semantic tree.

---

### Task 1: Remove Joystick Visuals from `ArcDock` Center Button

**Files:**
- Modify: `app/src/main/java/com/handterminal/launcher/ui/chrome/ArcDock.kt:219-297`
- Test: `app/src/test/java/com/handterminal/launcher/ui/chrome/OuterChromeTest.kt:237-287`

**Interfaces:**
- Consumes: `ArcDock(sidebarsOpen: Boolean, onToggleSidebars: () -> Unit, modifier: Modifier = Modifier, isCharging: Boolean = false)`
- Produces: Unchanged public signature and `dock_sidebar_toggle` semantics.

- [ ] **Step 1: Inspect `ArcDock` `dock_sidebar_toggle` and `OuterChromeTest` baseline**

Run: `./gradlew testDebugUnitTest --tests "com.handterminal.launcher.ui.chrome.OuterChromeTest"`
Expected: PASS (baseline green before edit).

- [ ] **Step 2: Remove directional chevrons and inner `32.dp` thumbstick `Canvas` in `app/src/main/java/com/handterminal/launcher/ui/chrome/ArcDock.kt`**

Inside `Box(modifier = Modifier.size(84.dp).testTag("dock_sidebar_toggle")...)`:
- Keep the `Canvas(modifier = Modifier.size(84.dp))` with `drawCircle(color = palette.cardFill)` and `drawCircle(color = if (sidebarsOpen) palette.accent else palette.inactiveRing, style = Stroke(width = 1.4.dp.toPx()))`.
- Delete the four directional chevron `drawPath(...)` calls and their coordinate calculations.
- Delete the second `Canvas(modifier = Modifier.size(32.dp))` block (inner thumbstick nub).

- [ ] **Step 3: Run `OuterChromeTest` to verify `dock_sidebar_toggle` still works**

Run: `./gradlew testDebugUnitTest --tests "com.handterminal.launcher.ui.chrome.OuterChromeTest"`
Expected: PASS.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/handterminal/launcher/ui/chrome/ArcDock.kt
git commit -m "ui: remove joystick visuals from center dock button"
```

---

### Task 2: Replace Lock Screen Hold Button with Swipe-Up Gesture and Matching Dock Height

**Files:**
- Modify: `app/src/main/java/com/handterminal/launcher/ui/screens/LockScreenHud.kt:1-181,400-651`
- Test: `app/src/test/java/com/handterminal/launcher/ui/screens/LockScreenHudTest.kt:1-117`

**Interfaces:**
- Consumes: `LockScreenHud(deviceStatus, clockText, dateText, unreadCount, isDreamMode, onUnlock, modifier, scrimAlpha, notchContourEnabled, ambientWashEnabled, alertPulseTrigger, unlockResetNonce)`
- Produces: Unchanged `LockScreenHud` signature; removes `lock_unlock_button` node and `HOLD TO UNLOCK` / `HOLD TO WAKE` text; adds `testTag("lock_screen_hud")` on the root `Box`, `"SWIPE UP TO UNLOCK"` / `"SWIPE UP TO WAKE"` text, and `72.dp` upward drag unlock.

- [ ] **Step 1: Update `LockScreenHudTest` with the new swipe-up assertions and edge-case tests**

In `app/src/test/java/com/handterminal/launcher/ui/screens/LockScreenHudTest.kt`:
- In `rendersMinimalRedactedTelemetryInLockedMode`: assert `"SWIPE UP TO UNLOCK"` is displayed and `onNodeWithTag("lock_unlock_button").assertDoesNotExist()`.
- In `rendersDreamModeTagsAndClearAlerts`: assert `"SWIPE UP TO WAKE"` is displayed.
- Replace `holdToUnlockRequiresFullDuration` with `swipeUpToUnlockRequiresThreshold`:
  - Short upward swipe (`40.dp` up) and downward swipe (`100.dp` down) leave `unlockCount == 0`.
  - Full upward swipe (`120.dp` up) triggers `onUnlock()` once (`unlockCount == 1`).
- Add `unlockResetNonceAllowsRetryAfterCancel`:
  - Swipe up `120.dp` (`unlockCount == 1`), increment `unlockResetNonce`, then swipe up `120.dp` again (`unlockCount == 2`).

- [ ] **Step 2: Run `LockScreenHudTest` to verify it fails**

Run: `./gradlew testDebugUnitTest --tests "com.handterminal.launcher.ui.screens.LockScreenHudTest"`
Expected: FAIL (`"SWIPE UP TO UNLOCK"` not found).

- [ ] **Step 3: Implement swipe-up unlock and `170.dp` `LockScreenArcDock` in `app/src/main/java/com/handterminal/launcher/ui/screens/LockScreenHud.kt`**

- Replace `UNLOCK_HOLD_DURATION_MS = 500` with `UNLOCK_SWIPE_THRESHOLD_DP = 72`.
- In `LockScreenHud`:
  - Track `dragOffsetPx = remember { Animatable(0f) }` (negative values = upward drag, clamped to `[-maxDragPx, 0f]`) and reset it in `LaunchedEffect(unlockResetNonce)` when `unlockResetNonce > 0`.
  - Add `.testTag("lock_screen_hud")` and `.pointerInput(onUnlock) { detectVerticalDragGestures(...) }` on the root `Box`:
    - `onDragStart`: reset `triggered = false`.
    - `onVerticalDrag`: accumulate upward drag into `dragOffsetPx` via `scope.launch { dragOffsetPx.snapTo(...) }`; if `!triggered && -nextOffset >= thresholdPx`, set `triggered = true`, perform haptic feedback (`HapticFeedbackConstants.CONFIRM`), and invoke `onUnlock()`.
    - `onDragEnd` / `onDragCancel`: animate `dragOffsetPx` back to `0f` (`tween(durationMillis = 180)`).
  - Apply subtle upward translation (`offset { IntOffset(0, (dragOffsetPx.value * 0.35f).roundToInt()) }`) on the `Column` inside `LockScreenHud` for visual swipe feedback.
- In `LockScreenArcDock`:
  - Replace the `Column` with a `Box(modifier = Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 64.dp).height(84.dp), contentAlignment = Alignment.Center)` containing `BasicText(text = if (isDreamMode) "SWIPE UP TO WAKE" else "SWIPE UP TO UNLOCK", ...)` so total dock height matches `ArcDock` (`170.dp`) and no center button is rendered.
  - Delete `LockHoldButton` and any unused imports (`LinearEasing`, `CircleShape`, `awaitEachGesture`, `awaitFirstDown`, `waitForUpOrCancellation`, `PointerEventPass`, `Role`, `role`, `LocalHapticFeedback`, `HapticFeedbackType`).

- [ ] **Step 4: Run `LockScreenHudTest` and full unit test suite**

Run: `./gradlew testDebugUnitTest`
Expected: PASS with 0 failures.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/handterminal/launcher/ui/screens/LockScreenHud.kt app/src/test/java/com/handterminal/launcher/ui/screens/LockScreenHudTest.kt
git commit -m "ui: replace lockscreen center button with swipe-up unlock"
```

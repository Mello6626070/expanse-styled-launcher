# Expanse lockscreen and screensaver design specification

Date: 2026-12-01
Target platform: Android 10+ (`minSdk = 29`, `compileSdk = 35`, `targetSdk = 35`)
Stack: Native Kotlin, Jetpack Compose, Jetpack DataStore, Android KeyguardManager, Android DreamService

## Overview and goals

This specification adds an Expanse hand-terminal lockscreen subsystem that works both as a keyguard companion on screen wake and as an Android Screensaver (`DreamService`) while docked or charging.

Core goals:
- Reuse `TerminalTheme`, `ChamferFrameOverlay`, `ChamferCard`, and `ArcDock` geometry so the lockscreen shares the launcher's OLED `#08090B` and battery-reactive cyan/amber/crimson visual language.
- Display minimal redacted telemetry (time, date, battery state, network summary, next alarm, and unread alert count without notification previews).
- Unlock or exit solely by holding the centered bottom thumbstick button for 500ms.
- Isolate lockscreen lifecycle from `MainActivity` (`singleTask`, `clearTaskOnLaunch="true"`) so Android's Home task stack and secure keyguard stay intact.

## Visual design and `LockScreenHud` layout

Create `app/src/main/java/com/handterminal/launcher/ui/screens/LockScreenHud.kt` hosting the shared Compose UI rendered by both `LockScreenActivity` and `TerminalDreamService`.

### Frame and status bar

- Wrap the root `Box` in `TerminalTheme(batteryPercent = deviceStatus.batteryPercent)`.
- Apply the OLED base surface fill (`palette.baseSurface.copy(alpha = scrimAlpha)`) and `ChamferFrameOverlay` with `notchContourEnabled`, `ambientWashEnabled`, `isCharging = deviceStatus.isCharging`, and `alertPulseTrigger` (incremented when a new non-ongoing notification arrives while locked).
- Render a compact top status row modeled on `TopStatusBar` in `app/src/main/java/com/handterminal/launcher/ui/chrome/TopStatusBar.kt`:
  - Left side: battery fill bar and percentage (`XX%`).
  - Right side: network label, signal bars, and a bracketed host badge (`[LOCKED]` for keyguard companion mode, `[DOCKED]` for `DreamService` mode). Omit the duplicate small clock because the center HUD displays the primary clock.

### Center minimal telemetry stack

Center a vertical column (max width constrained to match launcher cards, `10.dp` vertical spacing) containing two `ChamferCard` blocks:

1. **Clock and date card**:
   - Header: `TERMINAL // STANDBY` (or `SCREENSAVER // DOCKED` when `isDreamMode` is true), with trailing `CHG` indicator in `palette.highlight` while charging.
   - Clock: `JetBrainsMonoFontFamily` bold `56.sp` tabular digits (`HH:mm`).
   - Date: `ChakraPetchFontFamily` `EEE dd MMM yyyy` uppercase in `palette.secondaryText`.
2. **Telemetry card**:
   - Header: `TELEMETRY` with trailing `REDACTED` label in `palette.secondaryText`.
   - Four `BracketReadoutRow` lines:
     - `BAT`: `[XX% · CHARGING]` or `[XX% · STANDBY]`
     - `NET`: `[OFFLINE]` or `[<networkSummary> · <signalBars>/4]`
     - `ALM`: `[<nextAlarm>]` when non-null, or `[NONE]` when null
     - `ALERTS`: `[<unreadCount> PENDING]` when `unreadCount > 0`, or `[CLEAR]` when `0`. Never render notification titles, app names, or message bodies.

When `isDreamMode` is true, apply an OLED burn-in drift offset (`Modifier.offset`) that shifts the center column smoothly by up to `8.dp` on X and Y every 60 seconds.

### Bottom hold-to-unlock dock (`LockScreenArcDock`)

Create `LockScreenArcDock` alongside `LockScreenHud` (reusing the chamfered bridge deck path, `16.dp` shoulder chamfer, `2.dp` arch peak, and charging radial glow from `ArcDock` in `app/src/main/java/com/handterminal/launcher/ui/chrome/ArcDock.kt`).

- Render only the single centered `68.dp` circular thumbstick ring in the lower thumb zone, with no side shortcut buttons and no directional drag actions.
- Display a `HOLD TO UNLOCK` mono label (`HOLD TO WAKE` in dream mode) centered above the ring.
- **Hold gesture state machine**:
  - Pressing down starts a 500ms progress animation (`0f` to `1f`) and triggers a light haptic tick.
  - A radial progress arc (`palette.highlight`, `3.dp` stroke) sweeps around the `68.dp` ring perimeter while held.
  - Reaching `1f` triggers confirm haptic feedback and invokes `onUnlock()`.
  - Lifting the finger or canceling the pointer before `1f` cancels the hold and animates the progress arc back to `0f`.

## Lifecycle, keyguard integration, and `DreamService` hosts

### `LockScreenActivity`

Create `app/src/main/java/com/handterminal/launcher/LockScreenActivity.kt`:
- Manifest attributes in `app/src/main/AndroidManifest.xml`:
  - `android:exported="false"`
  - `android:launchMode="singleInstance"`
  - `android:taskAffinity=""`
  - `android:excludeFromRecents="true"`
  - `android:showOnLockScreen="true"`
- Calls `setShowWhenLocked(true)` and `setTurnScreenOn(false)` in `onCreate()`, applies edge-to-edge layout cutout flags and hidden system bars matching `MainActivity.configureImmersiveHudWindow()`, and disables Back dismissal via `OnBackPressedCallback`.
- Starts a local `DeviceStatusMonitor` on `onStart()` and calls `stop()` on `onStop()`.
- Observes `SettingsStore(applicationContext).settings` and `NotificationBridge.notifications` (computing `unreadCount = notifications.size` and incrementing `alertPulseTrigger` on new non-ongoing keys).
- Registers a receiver for `Intent.ACTION_USER_PRESENT` while active so direct biometric or smart-lock unlock finishes `LockScreenActivity` immediately without requiring a second hold.
- **Unlock handler**:
  - Checks `KeyguardManager.isKeyguardLocked`.
  - If unlocked or `KeyguardManager` is unavailable, calls `finish()`.
  - If locked, calls `KeyguardManager.requestDismissKeyguard(this, callback)`. `onDismissSucceeded()` calls `finish()`. `onDismissCancelled()` and `onDismissError()` reset the hold progress ring and keep `LockScreenActivity` visible.

### `LockScreenMonitorService`

Create `app/src/main/java/com/handterminal/launcher/data/system/LockScreenMonitorService.kt`:
- Foreground `Service` declared in `AndroidManifest.xml` with `android:exported="false"` and `android:foregroundServiceType="specialUse"`, accompanied by `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="lockscreen_companion" />`.
- Permissions in `AndroidManifest.xml`:
  - `android.permission.FOREGROUND_SERVICE`
  - `android.permission.FOREGROUND_SERVICE_SPECIAL_USE`
  - `android.permission.SYSTEM_ALERT_WINDOW`
  - `android.permission.POST_NOTIFICATIONS`
- Creates a low-importance notification channel (`lockscreen_companion`) and posts a silent ongoing notification (`[TERMINAL LOCKSCREEN ARMED]`).
- Dynamically registers a `BroadcastReceiver` in `onCreate()` (unregistered in `onDestroy()`) for `Intent.ACTION_SCREEN_OFF`.
- On `ACTION_SCREEN_OFF`, launches `LockScreenActivity` (`FLAG_ACTIVITY_NEW_TASK or FLAG_ACTIVITY_SINGLE_TOP`) only when all guards pass:
  - `lockScreenEnabled` is true in persisted settings.
  - `Settings.canDrawOverlays(context)` is true.
  - `TerminalDreamService.isDreaming.value` is false.
  - No voice or VoIP call is active (`AudioManager.mode` is neither `MODE_IN_CALL` nor `MODE_IN_COMMUNICATION`, and `TelecomManager.isInCall` is false when `READ_PHONE_STATE` is available or caught safely).

### `TerminalDreamService`

Create `app/src/main/java/com/handterminal/launcher/data/system/TerminalDreamService.kt`:
- Extends `android.service.dreams.DreamService`, declared in `AndroidManifest.xml` with `android:exported="true"`, `android:permission="android.permission.BIND_DREAM_SERVICE"`, and intent filter `android.service.dreams.DreamService`.
- Sets `isInteractive = true`, `isFullscreen = true`, and `isScreenBright = false` in `onAttachedToWindow()`.
- Hosts a `ComposeView` backed by a lightweight `LifecycleOwner` and `SavedStateRegistryOwner` (`LifecycleRegistry` + `SavedStateRegistryController`) attached to the dream window decor view before `setContentView`.
- Drives lifecycle transitions (`CREATED` -> `STARTED` -> `RESUMED` in `onDreamingStarted()`, down to `DESTROYED` in `onDetachedFromWindow()`), manages a `DeviceStatusMonitor`, and tracks `TerminalDreamService.isDreaming` (`StateFlow<Boolean>`).
- Renders `LockScreenHud(isDreamMode = true, onUnlock = { finish() })`.

## Settings, permissions, and edge cases

### Domain model and DataStore persistence

- Update `LauncherSettings` in `app/src/main/java/com/handterminal/launcher/domain/model/TerminalModels.kt` to add `val lockScreenEnabled: Boolean = false`.
- Update `SettingsStore` in `app/src/main/java/com/handterminal/launcher/data/prefs/SettingsStore.kt` to read/write `LOCK_SCREEN_ENABLED` boolean preference and add `suspend fun setLockScreenEnabled(enabled: Boolean)`.
- Add `fun onSetLockScreenEnabled(enabled: Boolean)` in `LauncherViewModel` and `fun syncLockScreenMonitor(enabled: Boolean)` in `MainActivity.onStart()` (and when `lockScreenEnabled` updates) to start or stop `LockScreenMonitorService`. Starting from `MainActivity` avoids Android 14+ `BOOT_COMPLETED` foreground service restrictions for `specialUse`.

### `SettingsScreen` and `QuickToggleController`

- Add helper methods in `app/src/main/java/com/handterminal/launcher/data/system/QuickToggleController.kt`:
  - `hasOverlayAccess(): Boolean` (`Settings.canDrawOverlays(context)`)
  - `openOverlayAccess()` (`Settings.ACTION_MANAGE_OVERLAY_PERMISSION` for app package)
  - `openDreamSettings()` (`Settings.ACTION_DREAM_SETTINGS`)
- Add a `LOCKSCREEN & STANDBY` `ChamferCard` in `app/src/main/java/com/handterminal/launcher/ui/screens/SettingsScreen.kt`:
  - `KEYGUARD COMPANION` toggle (`ON` / `OFF`). If toggled `ON` while overlay access is not granted, persist `lockScreenEnabled = true` and immediately call `openOverlayAccess()`, while the `OVERLAY ACCESS` row displays `[GRANT]` until enabled.
  - `OVERLAY ACCESS` status badge and action chip (`[GRANTED]` or `[GRANT]`).
  - `SCREENSAVER` chip opening Android Screen saver settings.
  - `PREVIEW LOCKSCREEN` chip launching `LockScreenActivity` directly.

### Edge cases

- **Double-tap Home lock**: Existing `LauncherViewModel.onDoubleTapLockScreen()` continues calling `TerminalAccessibilityService.lockScreen()`. When `lockScreenEnabled` is true, locking the display triggers `ACTION_SCREEN_OFF` and brings up `LockScreenActivity` on wake.
- **Missing `POST_NOTIFICATIONS` on Android 13+**: `LockScreenMonitorService` still runs as a foreground service; if notification permission is missing, the system hides the notification in the foreground services task manager without crashing.
- **Missing overlay permission**: `LockScreenMonitorService` checks `Settings.canDrawOverlays(context)` before `startActivity` so Android 10+ background activity launch restrictions never cause exceptions.

## Verification and testing plan

1. **`SettingsStoreTest`**:
   - Assert default `lockScreenEnabled == false`.
   - Assert `setLockScreenEnabled(true)` persists and round-trips through `settings`.
2. **`LockScreenHudTest` (Robolectric + ComposeTestRule)**:
   - Verify clock, date, battery readout, network summary, next alarm, and `[LOCKED]` vs `[DOCKED]` tag render.
   - Verify notification content privacy: given a `NotificationItem` with title `"Secret Sender"` and text `"Private code 1234"`, assert `"Secret Sender"` and `"Private code 1234"` do not appear anywhere in the semantic tree, and `[1 PENDING]` renders instead.
   - Verify hold-to-unlock gesture: pressing and releasing at 250ms does not call `onUnlock`; holding >= 500ms invokes `onUnlock`.
3. **`LockScreenActivityTest` (Robolectric)**:
   - Verify Back press does not finish `LockScreenActivity`.
   - Verify broadcasting `Intent.ACTION_USER_PRESENT` finishes `LockScreenActivity`.
4. **Build and lint verification**:
   - Run `./gradlew testDebugUnitTest lintDebug assembleDebug` and verify zero errors.

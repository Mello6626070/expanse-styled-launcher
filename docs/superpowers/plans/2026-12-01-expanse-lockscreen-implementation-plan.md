# Expanse lockscreen and screensaver implementation plan

Date: 2026-12-01
Source specification: `docs/superpowers/specs/2026-12-01-expanse-lockscreen-design.md`
Application ID and base package: `com.handterminal.launcher`

## Environment baseline

Run Gradle builds, lint checks, and unit tests using JDK 21:
- Command prefix: `mise x java@21 -- ./gradlew ...`
- Android SDK targets: `minSdk = 29`, `compileSdk = 35`, `targetSdk = 35`

## Task 1. Settings model, DataStore persistence, and QuickToggleController helpers

Add `lockScreenEnabled` to `LauncherSettings`, persist it in `SettingsStore`, and add overlay and screensaver settings launchers to `QuickToggleController`.

### Files to modify

- `app/src/main/java/com/handterminal/launcher/domain/model/TerminalModels.kt`
- `app/src/main/java/com/handterminal/launcher/data/prefs/SettingsStore.kt`
- `app/src/main/java/com/handterminal/launcher/data/system/QuickToggleController.kt`
- `app/src/test/java/com/handterminal/launcher/data/prefs/SettingsStoreTest.kt`

### Implementation steps

1. Update `SettingsStoreTest.kt` first (Red phase):
   - Assert default `LauncherSettings().lockScreenEnabled` is `false`.
   - Assert calling `settingsStore.setLockScreenEnabled(true)` persists `true` across reads of `settingsStore.settings`.
2. Update `TerminalModels.kt` and `SettingsStore.kt` (Green phase):
   - Add `val lockScreenEnabled: Boolean = false` to `LauncherSettings`.
   - Add `KEY_LOCK_SCREEN_ENABLED = booleanPreferencesKey("lock_screen_enabled")` in `SettingsStore`.
   - Decode `KEY_LOCK_SCREEN_ENABLED` in `settings` Flow mapping and add `suspend fun setLockScreenEnabled(enabled: Boolean)`.
3. Update `QuickToggleController.kt`:
   - Add `fun hasOverlayAccess(): Boolean` returning `Settings.canDrawOverlays(context)`.
   - Add `fun openOverlayAccess()` launching `Settings.ACTION_MANAGE_OVERLAY_PERMISSION` with `Uri.fromParts("package", context.packageName, null)` (with fallback to `openSystemSettings()`).
   - Add `fun openDreamSettings()` calling `launchSettingsAction(Settings.ACTION_DREAM_SETTINGS)`.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest --tests "*SettingsStoreTest*"`.
Expected output: all `SettingsStoreTest` cases pass with exit code `0`.

## Task 2. Shared LockScreenHud and LockScreenArcDock composables

Build the shared Expanse-styled lockscreen HUD and 500ms hold-to-unlock bottom button, backed by Compose UI tests verifying redacted alert display and hold completion behavior.

### Files to create

- `app/src/main/java/com/handterminal/launcher/ui/screens/LockScreenHud.kt`
- `app/src/test/java/com/handterminal/launcher/ui/screens/LockScreenHudTest.kt`

### Implementation steps

1. Create `LockScreenHudTest.kt` first (Red phase):
   - Verify clock (`"17:16"`), date (`"TUE 01 DEC 2026"`), battery (`"84%"`), network summary (`"WIFI"`), next alarm (`"[07:00]"` and `"[NONE]"` when null), and host tag (`"[LOCKED]"` vs `"[DOCKED]"`) render.
   - Verify notification privacy: pass a `NotificationItem` list containing title `"Secret Sender"` and text `"Private code 1234"`, assert `"Secret Sender"` and `"Private code 1234"` do not exist in the UI tree, and assert `"[1 PENDING]"` renders (and `"[CLEAR]"` when empty).
   - Verify hold-to-unlock gesture on `testTag("lock_unlock_button")`: press down and release after 250ms and assert `onUnlock` is not invoked; press down and advance clock >= 500ms and assert `onUnlock` is invoked once.
2. Create `LockScreenHud.kt` (Green phase):
   - Wrap content in `TerminalTheme(batteryPercent = deviceStatus.batteryPercent)`.
   - Render `palette.baseSurface.copy(alpha = scrimAlpha)` background, `ChamferFrameOverlay`, and a compact top bar (battery fill gauge + percentage, network/signal bars, and `[LOCKED]` or `[DOCKED]` tag).
   - Render the center stack inside `ChamferCard` panels (`TERMINAL // STANDBY` or `SCREENSAVER // DOCKED` clock card with `56.sp` tabular `JetBrainsMono` clock, plus `TELEMETRY` card with `BAT`, `NET`, `ALM`, and redacted `ALERTS` `BracketReadoutRow` lines).
   - Apply periodic 60-second OLED pixel drift offset (`<= 8.dp` on X/Y) when `isDreamMode` is true.
   - Implement `LockScreenArcDock` reusing the chamfered bridge deck path and charging glow from `ArcDock.kt`, hosting a single centered `68.dp` `testTag("lock_unlock_button")` ring with a 500ms hold progress `Animatable`, light press haptic, confirm unlock haptic, and smooth reset on early release.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest --tests "*LockScreenHudTest*"`.
Expected output: all `LockScreenHudTest` cases pass with exit code `0`.

## Task 3. LockScreenActivity keyguard companion

Create `LockScreenActivity` in its own `singleInstance` task over the keyguard, handling `requestDismissKeyguard`, `ACTION_USER_PRESENT` auto-close, Back suppression, and lifecycle-scoped `DeviceStatusMonitor`.

### Files to create or modify

- Create `app/src/main/java/com/handterminal/launcher/LockScreenActivity.kt`
- Modify `app/src/main/AndroidManifest.xml`
- Create `app/src/test/java/com/handterminal/launcher/LockScreenActivityTest.kt`

### Implementation steps

1. Create `LockScreenActivityTest.kt` first (Red phase):
   - Launch `LockScreenActivity` via Robolectric `ActivityController`.
   - Trigger `onBackPressedDispatcher.onBackPressed()` and assert `!activity.isFinishing`.
   - Send `Intent(Intent.ACTION_USER_PRESENT)` to the registered receiver via `Shadows.shadowOf(application)` and assert `activity.isFinishing`.
2. Update `AndroidManifest.xml`:
   - Register `.LockScreenActivity` with `android:exported="false"`, `android:launchMode="singleInstance"`, `android:taskAffinity=""`, `android:excludeFromRecents="true"`, `android:showOnLockScreen="true"`, and `android:theme="@style/Theme.HandTerminal"`.
3. Create `LockScreenActivity.kt` (Green phase):
   - Configure `setShowWhenLocked(true)`, `setTurnScreenOn(false)`, edge-to-edge layout cutout flags, hidden system bars, and Back press suppression.
   - Manage `DeviceStatusMonitor` start/stop in `onStart()`/`onStop()`, update clock every 15 seconds while started, collect `SettingsStore(applicationContext).settings` and `NotificationBridge.notifications`, and track `alertPulseTrigger` on new non-ongoing notification keys.
   - Register/unregister `ACTION_USER_PRESENT` receiver in `onStart()`/`onStop()` to call `finish()` when the OS unlocks via biometrics or smart lock.
   - Implement `handleUnlockRequest()` checking `KeyguardManager.isKeyguardLocked`: call `finish()` immediately if unlocked, otherwise call `keyguardManager.requestDismissKeyguard(this, callback)` finishing on `onDismissSucceeded()` and incrementing an `unlockResetNonce` on `onDismissCancelled()` / `onDismissError()`.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest --tests "*LockScreenActivityTest*"`.
Expected output: all `LockScreenActivityTest` cases pass with exit code `0`.

## Task 4. LockScreenMonitorService wake trigger and TerminalDreamService screensaver

Add the foreground wake monitor service (`specialUse` FGS) and the Android Screensaver (`DreamService`) host sharing `LockScreenHud`.

### Files to create or modify

- Create `app/src/main/java/com/handterminal/launcher/data/system/LockScreenMonitorService.kt`
- Create `app/src/main/java/com/handterminal/launcher/data/system/TerminalDreamService.kt`
- Modify `app/src/main/AndroidManifest.xml`
- Create `app/src/test/java/com/handterminal/launcher/data/system/LockScreenMonitorServiceTest.kt`

### Implementation steps

1. Create `LockScreenMonitorServiceTest.kt` first (Red phase):
   - Test pure launch-guard helper `shouldLaunchLockScreenOnScreenOff(enabled, canDrawOverlays, isDreaming, isInCall)` returning `true` only when `enabled && canDrawOverlays && !isDreaming && !isInCall`.
2. Update `AndroidManifest.xml`:
   - Add permissions `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `SYSTEM_ALERT_WINDOW`, and `POST_NOTIFICATIONS`.
   - Register `.data.system.LockScreenMonitorService` with `android:exported="false"`, `android:foregroundServiceType="specialUse"`, and `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="lockscreen_companion" />`.
   - Register `.data.system.TerminalDreamService` with `android:exported="true"`, `android:label="@string/app_name"`, `android:permission="android.permission.BIND_DREAM_SERVICE"`, and `android.service.dreams.DreamService` intent filter.
3. Create `LockScreenMonitorService.kt` (Green phase):
   - Create `lockscreen_companion` low-importance notification channel and call `startForeground` with a silent ongoing notification (`[TERMINAL LOCKSCREEN ARMED]`).
   - Collect `SettingsStore(applicationContext).settings` to keep current `lockScreenEnabled` cached, and stop self if disabled.
   - Register `ACTION_SCREEN_OFF` receiver in `onCreate()` (unregistered in `onDestroy()`). On screen off, evaluate `shouldLaunchLockScreenOnScreenOff` using `Settings.canDrawOverlays(this)`, `TerminalDreamService.isDreaming.value`, `AudioManager.mode`, and safe `TelecomManager.isInCall` check; start `LockScreenActivity` with `FLAG_ACTIVITY_NEW_TASK or FLAG_ACTIVITY_SINGLE_TOP` when true.
   - Provide `companion object { fun sync(context: Context, enabled: Boolean) }` starting foreground service when `enabled` and calling `stopService` when `false`.
4. Create `TerminalDreamService.kt`:
   - Expose `companion object { val isDreaming: StateFlow<Boolean> }`.
   - Implement `LifecycleOwner` and `SavedStateRegistryOwner` (`LifecycleRegistry` + `SavedStateRegistryController`) attached via `setViewTreeLifecycleOwner` and `setViewTreeSavedStateRegistryOwner` on the `ComposeView`.
   - Configure `isInteractive = true`, `isFullscreen = true`, `isScreenBright = false` in `onAttachedToWindow()`, start/stop `DeviceStatusMonitor` with dream lifecycle, and render `LockScreenHud(isDreamMode = true, onUnlock = { finish() })`.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest --tests "*LockScreenMonitorServiceTest*"`.
Expected output: all `LockScreenMonitorServiceTest` cases pass with exit code `0`.

## Task 5. ViewModel, MainActivity, and SettingsScreen wiring

Wire `lockScreenEnabled`, overlay access status, `DreamService` settings shortcut, and `PREVIEW LOCKSCREEN` launch into `LauncherViewModel`, `MainActivity`, `CenterScreenHost`, and `SettingsScreen`.

### Files to modify

- `app/src/main/java/com/handterminal/launcher/ui/LauncherViewModel.kt`
- `app/src/main/java/com/handterminal/launcher/ui/CenterScreenHost.kt`
- `app/src/main/java/com/handterminal/launcher/ui/screens/SettingsScreen.kt`
- `app/src/main/java/com/handterminal/launcher/MainActivity.kt`

### Implementation steps

1. Update `LauncherViewModel.kt`:
   - Add `fun onSetLockScreenEnabled(enabled: Boolean)` updating `settingsStore.setLockScreenEnabled(enabled)` and requesting foreground monitor sync.
   - Track overlay permission availability in a `StateFlow<Boolean>` (`overlayAccessGranted`) refreshed in `refreshPermissions()`.
2. Update `CenterScreenHost.kt` and `MainActivity.kt`:
   - Add `onSetLockScreenEnabled`, `onRequestOverlayAccess`, `onOpenDreamSettings`, and `onPreviewLockScreen` callbacks to `LauncherCallbacks` and forward them to `SettingsScreen`.
   - In `MainActivity`, call `LockScreenMonitorService.sync(this, uiState.settings.lockScreenEnabled)` in `onStart()` and via `LaunchedEffect(uiState.settings.lockScreenEnabled)`.
   - When `onSetLockScreenEnabled(true)` runs without `Settings.canDrawOverlays(this)`, persist `true` and open `quickToggleController.openOverlayAccess()`.
   - Launch `LockScreenActivity` for `onPreviewLockScreen`.
3. Update `SettingsScreen.kt`:
   - Add a `LOCKSCREEN & STANDBY` `ChamferCard` above `PERMISSIONS & SYSTEM` with `KEYGUARD COMPANION` toggle (`ON` / `OFF`), `OVERLAY ACCESS` `SettingsActionRow` (`[GRANTED]` / `[GRANT]`), `SCREENSAVER` row (`[OPEN]`), and `PREVIEW LOCKSCREEN` row (`[LAUNCH]`).

### Verification

Run the full test suite, Android lint, and debug APK build:
`mise x java@21 -- ./gradlew testDebugUnitTest lintDebug assembleDebug`
Expected output: all unit and Compose UI tests pass, `lintDebug` passes without errors, and `assembleDebug` exits with code `0`.

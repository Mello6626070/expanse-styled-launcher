# Hand-terminal Android launcher implementation plan

Date, 2026-11-28
Source specification, `docs/superpowers/specs/2026-11-28-hand-terminal-launcher-design.md`
Application ID and base package, `com.handterminal.launcher`

## Environment baseline

Verify builds and tests against the installed local toolchain before starting each task:
- Android SDK path: `/home/mello/Android/Sdk` (`platforms/android-35` and `build-tools/35.0.0`), stored in gitignored `local.properties`.
- Android SDK targets: `minSdk = 29`, `compileSdk = 35`, `targetSdk = 35`.
- Java toolchain: JDK 21 via `mise x java@21 -- ./gradlew ...`. System default Java 27 breaks AGP 8.x daemon execution.
- Gradle wrapper version: `8.11.1`, paired with AGP `8.8.0`, Kotlin `2.1.10` (`org.jetbrains.kotlin.plugin.compose` and `org.jetbrains.kotlin.plugin.serialization`), and Compose BOM `2025.02.00`.
- Wrapper bootstrap constraint: `mise` ships `gradle 9.9.1`, which conflicts with AGP `8.8.0` if run against an AGP build file. Task 1 generates `./gradlew` at version `8.11.1` against an empty `settings.gradle.kts` before adding any AGP plugin declarations.

## Dependency versions (`gradle/libs.versions.toml`)

Pin every Gradle plugin and runtime library in a single version catalog:
- Plugins: `agp = "8.8.0"`, `kotlin = "2.1.10"`.
- Compose BOM and UI: `composeBom = "2025.02.00"`, `activityCompose = "1.10.0"`, `lifecycle = "2.8.7"`, `coreKtx = "1.15.0"`.
- Data and networking: `datastore = "1.1.2"`, `coroutines = "1.10.1"`, `serializationJson = "1.8.0"`, `okhttp = "4.12.0"`.
- Maps: `maplibre = "11.13.0"` (`org.maplibre.gl:android-sdk-opengl:11.13.0` for broad Android 10+ and emulator OpenGL ES support).
- Testing: `junit = "4.13.2"`, `robolectric = "4.14.1"`, `okhttpMockWebServer = "4.12.0"`, `coroutinesTest = "1.10.1"`, `androidx.compose.ui:ui-test-junit4`, and `androidx.compose.ui:ui-test-manifest`.

## Task 1. Project scaffold, Gradle wrapper, bundled fonts, and manifest

Create the single-module Android application skeleton (`app/`) that compiles cleanly under JDK 21 and SDK 35.

### Files to create

- `.gitignore`
- `local.properties` (untracked, containing `sdk.dir=/home/mello/Android/Sdk`)
- `gradle.properties`
- `settings.gradle.kts`
- `build.gradle.kts`
- `gradle/libs.versions.toml`
- `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties`
- `app/build.gradle.kts`
- `app/proguard-rules.pro`
- `app/src/main/res/font/` (`chakra_petch_regular.ttf`, `chakra_petch_medium.ttf`, `chakra_petch_semibold.ttf`, `chakra_petch_bold.ttf`, `jetbrains_mono_regular.ttf`, `jetbrains_mono_medium.ttf`, `jetbrains_mono_semibold.ttf`, `jetbrains_mono_bold.ttf`)
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/values/themes.xml`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/handterminal/launcher/MainActivity.kt`

### Implementation steps

1. Write a minimal `settings.gradle.kts` with `rootProject.name = "HandTerminalLauncher"` and bootstrap the wrapper first so Gradle `8.11.1` handles all AGP steps:
   - Run `mise x java@21 gradle@9.9.1 -- gradle wrapper --gradle-version 8.11.1`.
2. Add `.gitignore` (ignoring `.gradle/`, `build/`, `app/build/`, `local.properties`, `.idea/`, `*.iml`, and `.kotlin/`) and write `local.properties` with `sdk.dir=/home/mello/Android/Sdk`.
3. Write `gradle.properties` enabling AndroidX, non-transitive R classes, Kotlin official code style, and `org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8`.
4. Populate `gradle/libs.versions.toml`, update `settings.gradle.kts` (`google()`, `mavenCentral()`, `include(":app")`), and write root `build.gradle.kts` with `apply false` plugin aliases.
5. Configure `app/build.gradle.kts` with `namespace = "com.handterminal.launcher"`, `compileSdk = 35`, `minSdk = 29`, `targetSdk = 35`, Java 17 compatibility, `compose = true`, `isIncludeAndroidResources = true` inside `testOptions.unitTests`, and all version catalog dependencies.
6. Bundle the eight `Chakra Petch` and `JetBrains Mono` `.ttf` weights under `app/src/main/res/font/`.
7. Write `themes.xml` (`Theme.HandTerminal` inheriting `@android:style/Theme.Wallpaper.NoTitleBar` with `windowDrawsSystemBarBackgrounds = true` and transparent system bars) and `strings.xml`.
8. Write `app/src/main/AndroidManifest.xml` declaring `QUERY_ALL_PACKAGES`, `INTERNET`, `ACCESS_NETWORK_STATE`, `BLUETOOTH_CONNECT`, `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`, `WRITE_SETTINGS`, `ACCESS_NOTIFICATION_POLICY`, and a single `MainActivity` with `launchMode="singleTask"`, `clearTaskOnLaunch="true"`, `stateNotNeeded="true"`, `CATEGORY_HOME`, and `CATEGORY_DEFAULT`.
9. Create a minimal edge-to-edge `MainActivity.kt` stub so the debug APK builds immediately.

### Verification

Run `mise x java@21 -- ./gradlew assembleDebug`.
Expected output, exit code `0` and `app/build/outputs/apk/debug/app-debug.apk` written on disk.

## Task 2. Pure domain models and 5-way `ThumbstickReducer`

Build all immutable launcher state models and deterministic thumbstick focus routing in pure Kotlin with zero Android framework imports, driven test-first.

### Files to create

- `app/src/main/java/com/handterminal/launcher/domain/model/TerminalModels.kt`
- `app/src/main/java/com/handterminal/launcher/domain/ThumbstickReducer.kt`
- `app/src/test/java/com/handterminal/launcher/domain/ThumbstickReducerTest.kt`

### Implementation steps

1. Define enums and immutable data classes in `TerminalModels.kt`:
   - Enums: `TerminalThemeId` (`AMBER`, `CRIMSON`, `CYAN`), `ScreenView` (`HOME`, `MAP`, `WEATHER`, `DRAWER`, `NOTIFICATIONS`, `CONTROLS`), `FocusZone` (`RAIL`, `CONTENT`), `IconMode` (`MONOCHROME_RING`, `ICON_PACK`, `ORIGINAL_COLOR`), `NotificationFilter` (`ALL`, `APPS`, `SYSTEM`), `VolumeChannel` (`MEDIA`, `RING`), `SoundMode` (`SOUND`, `VIBRATE`, `SILENT`), and `ThumbstickDirection` (`UP`, `DOWN`, `LEFT`, `RIGHT`).
   - Models: `DockAction` (`LaunchApp(packageName, activityName, label)` vs `OpenScreen(screen)`), `AppEntry`, `AppShortcutItem`, `NotificationItem`, `MediaState`, `DeviceStatus`, `HourlyForecast`, `DailyForecast`, `WeatherSnapshot`, `ControlsState` (`brightnessPercent`, `autoBrightness`, `volumePercent`, `volumeChannel`, `internetSummary`, `bluetoothSummary`, `flashlightOn`, `flashlightAvailable`, `dndEnabled`, `soundMode`, `autoRotate`, `permissionMissing` flags), `LauncherSettings`, and `LauncherUiState` (including `railFocusIdx`, `focusZone`, `sidebarsOpen`, `drawerFocusIdx`, `notificationFocusIdx`, `notificationFilter`, `controlsFocusIdx`, `mapZoomLevel`, `mapGridEnabled`, `homeMapBackdrop`).
   - Events and side effects: sealed `ThumbstickEvent` (`Move(direction)`, `Tap`, `HoldToggleSidebars`, `FocusLeftRail`, `SelectScreen(screen)`, `Back`) and sealed `ThumbstickEffect` (`None`, `LaunchApp(app)`, `OpenUrlOrMaps`, `DismissNotification(key)`, `RefreshWeather`, `ToggleMediaPlayPause`, `MediaNext`, `MediaPrevious`, `ToggleDeviceCard`, `RecenterMap`, `AdjustBrightness(percent)`, `ToggleAutoBrightness`, `AdjustVolume(percent)`, `CycleVolumeChannel`, `OpenInternetPanel`, `OpenBluetoothPanel`, `ToggleFlashlight`, `ToggleDnd`, `CycleSoundMode`, `ToggleAutoRotate`, `HapticDetent`).
2. Write `ThumbstickReducerTest.kt` first (Red phase) asserting every navigation rule:
   - `RAIL` Up/Down wraps or clamps cleanly across all six screens (`0..5`) and updates `activeScreen` immediately.
   - `RAIL` Right or Tap shifts `focusZone` to `CONTENT` without altering `activeScreen`.
   - `RAIL` Left keeps `focusZone = RAIL`.
   - `DRAWER` `CONTENT` navigation moves by `-4`, `+4`, `-1`, `+1` bounded by `filteredApps.size`; Left from column 0 (`drawerFocusIdx % 4 == 0`) or from an empty list returns to `RAIL` with `railFocusIdx = 3`; Tap emits `LaunchApp`.
   - `NOTIFICATIONS` `CONTENT` navigation steps through filtered notifications; Right cycles `ALL`, `APPS`, `SYSTEM`; Left returns to `RAIL` with `railFocusIdx = 4`; Tap emits `DismissNotification`.
   - `CONTROLS` `CONTENT` navigation moves across rows `0..7` (row 0 Brightness slider, row 1 Volume slider, row 2 Internet, row 3 Bluetooth, row 4 Flashlight, row 5 Do Not Disturb, row 6 Sound Mode, row 7 Auto-Rotate); Right increases rows 0 or 1 by `10` (capped at `100`); Left decreases rows 0 or 1 by `10`, and returns to `RAIL` (`railFocusIdx = 5`) when already at `0%` or when on rows `2..7`; Tap emits the matching toggle, channel cycle, or panel effect.
   - `HOME` `CONTENT` Left returns to `RAIL`, Up/Down step tracks (`MediaPrevious`/`MediaNext`) when media is active or toggle `Device` card when media is absent, and Tap triggers `ToggleMediaPlayPause`.
   - `MAP` `CONTENT` Left returns to `RAIL`, Up/Down adjust `mapZoomLevel` within `0.7f..2.4f`, Right toggles `mapGridEnabled`, Tap emits `RecenterMap`.
   - `WEATHER` `CONTENT` Left returns to `RAIL`, Up/Down/Right/Tap emit `RefreshWeather`.
   - `HoldToggleSidebars` toggles `sidebarsOpen`; any transition back to `RAIL` sets `sidebarsOpen = true`; `Back` drops `CONTENT` to `RAIL` first and secondary screen to `HOME` second.
3. Verify the test suite fails to compile before writing `ThumbstickReducer.kt`, then implement `ThumbstickReducer.reduce(state, event)` as a pure function returning `Pair<LauncherUiState, List<ThumbstickEffect>>` until all tests pass.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest --tests "*ThumbstickReducerTest*"`.
Expected output, all `ThumbstickReducerTest` cases pass with exit code `0`.

## Task 3. Matte OLED theme and outer HUD chrome

Build the non-Material custom Compose theme tokens, cached chamfered frame canvas, outer bars, and interactive 5-way dock widget.

### Files to create

- `app/src/main/java/com/handterminal/launcher/ui/theme/TerminalTheme.kt`
- `app/src/main/java/com/handterminal/launcher/ui/chrome/ChamferFrameOverlay.kt`
- `app/src/main/java/com/handterminal/launcher/ui/chrome/ChamferCard.kt`
- `app/src/main/java/com/handterminal/launcher/ui/chrome/TopStatusBar.kt`
- `app/src/main/java/com/handterminal/launcher/ui/chrome/LeftRail.kt`
- `app/src/main/java/com/handterminal/launcher/ui/chrome/VerticalEdgeTicker.kt`
- `app/src/main/java/com/handterminal/launcher/ui/chrome/ArcDock.kt`
- `app/src/main/java/com/handterminal/launcher/ui/LauncherShell.kt`

### Implementation steps

1. Implement `TerminalTheme.kt` holding `TerminalPalette` (`baseSurface = #08090B`, `cardFill = rgba(15,17,21,0.80)`, `hairlineBorder = #2B303A`, `inactiveRing = rgba(236,238,242,0.42)`, `primaryText = #ECEEF2`, `secondaryText = #9AA3B0`), preset accent sets for Amber (`#D49B42`, `#E6C386`, `#D95C50`), Crimson (`#C64B52`, `#E09499`, `#D49142`), and Cyan (`#509EC2`, `#97CBE3`, `#D49142`), and `CompositionLocal` `LocalTerminalPalette` plus `LocalTerminalTypography` wrapping the bundled `Chakra Petch` and `JetBrains Mono` font families.
2. Build `ChamferFrameOverlay.kt` using `Modifier.drawWithCache` to construct the `1.35dp` outer `Path` with `45-degree` corner chamfers, subtle left/right edge step indents, optional `WindowInsets.displayCutout.boundingRects` top notch contour (falling back to a flat top segment when absent or disabled), and a toggleable `16%` peak radial ambient wash centered at the lower dock.
3. Build `ChamferCard.kt` drawing clipped `45-degree` chamfered card containers with `cardFill`, `1dp` `hairlineBorder` (tinted to `accent` when `focused = true`), and an optional uppercase `Chakra Petch` header bar.
4. Build `TopStatusBar.kt` with a battery fill bar and `[XX%]` readout on the left, paired with three geometric signal, network, and power glyphs, a solid square marker, and a `JetBrains Mono` clock on the right. Omit any device model string and any transient action toast banner.
5. Build `LeftRail.kt` (`52dp` animated width column) holding only the six `38dp` circular view-switcher buttons (`Home`, `Map`, `Weather`, `App Drawer`, `Notifications` with unread count pip, `Controls`) and a right-edge active caret pip when `focusZone == RAIL`.
6. Build `VerticalEdgeTicker.kt` (`20dp` animated width strip) rendering the rotated `DATE // TEMP COND // PRESSURE` readout and solid square marker; tapping toggles `ScreenView.WEATHER`.
7. Build `ArcDock.kt` with `~56dp` bottom clearance, two `44dp` outer circular shortcut rings (`Left`/`Right` dock slots), and the central `54dp` 5-way thumbstick ring (`^`, `v`, `<`, `>` micro-chevrons, `14dp` hold deadzone, `360ms` sweep progress arc, `16dp` radial detent threshold, `420ms` initial auto-repeat delay, `260ms` repeat interval, and `HapticFeedbackType.TextHandleMove` / platform `KEYBOARD_TAP`).
8. Compose `LauncherShell.kt` combining backdrop slot, `ChamferFrameOverlay`, `TopStatusBar`, animated `LeftRail` + center slot + `VerticalEdgeTicker`, and `ArcDock`.

### Verification

Wire `LauncherShell` into `MainActivity.kt` with placeholder center cards and run `mise x java@21 -- ./gradlew assembleDebug`.
Expected output, exit code `0` with all chrome components compiled cleanly.

## Task 4. Preferences DataStore and App Drawer pipeline

Implement persisted user settings, XML icon pack parsing, background monochrome icon generation, app repository updates via `LauncherApps`, and the `App Drawer` UI.

### Files to create

- `app/src/main/java/com/handterminal/launcher/data/prefs/SettingsStore.kt`
- `app/src/main/java/com/handterminal/launcher/data/apps/IconPackParser.kt`
- `app/src/main/java/com/handterminal/launcher/data/apps/IconProcessor.kt`
- `app/src/main/java/com/handterminal/launcher/data/apps/AppRepository.kt`
- `app/src/main/java/com/handterminal/launcher/ui/screens/AppDrawerScreen.kt`
- `app/src/test/java/com/handterminal/launcher/data/prefs/SettingsStoreTest.kt`
- `app/src/test/java/com/handterminal/launcher/data/apps/IconPackParserTest.kt`

### Implementation steps

1. Write `SettingsStoreTest.kt` (using Robolectric + temporary `PreferenceDataStoreFactory` file) testing default values, theme persistence, `backdropScrim` clamping to `0.45f..1.0f`, left/right dock button mapping, hidden app package set updates, icon mode + pack selection, and weather unit/city persistence.
2. Write `IconPackParserTest.kt` testing `ComponentInfo{pkg/cls}` extraction from standard, partial, nested-entity, and malformed `appfilter.xml` streams without throwing.
3. Implement `SettingsStore.kt` and `IconPackParser.kt` so both test suites pass.
4. Implement `IconProcessor.kt` backed by a `16 MB` `LruCache<String, ImageBitmap>` running off the main thread on `Dispatchers.Default`:
   - `MONOCHROME_RING`: uses `AdaptiveIconDrawable.monochrome` on API 33+, otherwise builds an alpha/luminance silhouette from the foreground drawable tinted to `#ECEEF2` inside a `42dp` ring.
   - `ICON_PACK`: resolves mapped drawable name from the selected pack's `Resources` with optional monochrome tint and falls back to `MONOCHROME_RING` when unmapped or malformed.
   - `ORIGINAL_COLOR`: renders unmodified drawable inside the `42dp` ring.
5. Implement `AppRepository.kt` using `LauncherApps.getActivityList(null, Process.myUserHandle())`, incremental `LauncherApps.Callback` updates (`onPackageAdded`, `onPackageRemoved`, `onPackageChanged`, `onShortcutsChanged`), `getShortcuts(ShortcutQuery)`, and safe launch (`startMainActivity` catching `ActivityNotFoundException` and `SecurityException` to trigger incremental refresh).
6. Implement `AppDrawerScreen.kt` matching the design specification: `< HOME` chip, live `SEARCH APPS...` `BasicTextField`, compact settings gear icon (`OPEN SETTINGS`) placed next to the search field, 4-column `LazyVerticalGrid` honoring `drawerFocusIdx` outline when `focusZone == CONTENT`, right-edge `A-Z` fast-scroll scrubber, and a long-press modal chamfered sheet offering dock pinning (`LEFT DOCK`, `RIGHT DOCK`), dynamic shortcuts, hide toggle, App Info intent, and `ACTION_DELETE` uninstall for non-system packages.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest --tests "*SettingsStoreTest*" --tests "*IconPackParserTest*"`.
Expected output, all persistence and XML parser tests pass with exit code `0`.

## Task 5. Telemetry, Notification Listener, Media bridge, and Home / Notifications screens

Connect live device status sensors, system notifications, `MediaSession` transport/waveform state, and build the `Home` and `Notifications` screens.

### Files to create or modify

- `app/src/main/java/com/handterminal/launcher/data/telemetry/DeviceStatusMonitor.kt`
- `app/src/main/java/com/handterminal/launcher/data/comms/NotificationBridge.kt`
- `app/src/main/java/com/handterminal/launcher/data/comms/TerminalNotificationListener.kt`
- `app/src/main/java/com/handterminal/launcher/ui/screens/HomeScreen.kt`
- `app/src/main/java/com/handterminal/launcher/ui/screens/NotificationsScreen.kt`
- `app/src/main/AndroidManifest.xml` (declare `TerminalNotificationListener`)

### Implementation steps

1. Implement `DeviceStatusMonitor.kt` with start and stop lifecycle methods. It registers an `ACTION_BATTERY_CHANGED` receiver, `ConnectivityManager.NetworkCallback`, `AlarmManager.nextAlarmClock`, and a `5000ms` foreground-only coroutine ticker sampling `StatFs` internal storage and `ActivityManager.MemoryInfo` while emitting `Build.MODEL`. It stops all receivers and polling on stop.
2. Implement `NotificationBridge.kt` as a singleton flow bridge updated by `TerminalNotificationListener` (`NotificationListenerService`), separating posted `StatusBarNotification` entries into `APPS` vs `SYSTEM` (`FLAG_ONGOING_EVENT` or OS/system UIDs), handling `cancelNotification(key)` and `cancelAllNotifications()`, and tracking active `MediaController` state via `MediaSessionManager.OnActiveSessionsChangedListener` (`title`, `artist`, `isPlaying`, `skipToPrevious`, `play`/`pause`, `skipToNext`).
3. Register `TerminalNotificationListener` in `AndroidManifest.xml` with `BIND_NOTIFICATION_LISTENER_SERVICE` and `NotificationListenerService` intent filter.
4. Build `HomeScreen.kt`:
   - Clock and date chamfered card (`HH:mm`, `DAY DD MMM YYYY`, `[ALM HH:mm]`, active network tag).
   - Collapsible `DEVICE // <MODEL>` chamfered card with right-aligned bracketed rows for `BATTERY`, `NETWORK`, `STORAGE`, and `MEMORY`.
   - `NOTIFICATIONS` summary card listing up to 3 notifications with single-row `CLR` buttons and `EXPAND >`, or an inline `[GRANT ACCESS]` card row when notification listener permission is missing.
   - Dynamic `Active Media` card displayed whenever a session exists, driving a monochrome bar waveform with subtle theme-accent peak tips purely from `isPlaying` (without requesting `RECORD_AUDIO`).
   - Touch gestures on empty space: swipe up opens `App Drawer` and requests search focus, swipe down triggers `TerminalAccessibilityService.expandNotifications()` when connected or switches to `Notifications`, and double-tap triggers `TerminalAccessibilityService.lockScreen()` when connected.
5. Build `NotificationsScreen.kt`: `ALL` / `APPS` / `SYSTEM` filter strip, `CLEAR ALL` button, full scrollable notification cards with thumbstick highlight outline, tap-to-open `PendingIntent`, per-row `CLR`, and inline `[GRANT ACCESS]` prompt when permission is absent.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest assembleDebug`.
Expected output, unit tests and debug APK build pass with exit code `0`.

## Task 6. Weather repository, Weather screen, and MapLibre Map screen

Implement free Open-Meteo weather fetching with 30-minute caching, full-screen `Weather`, and the dark `Map` view plus optional `Home` map backdrop.

### Files to create

- `app/src/main/java/com/handterminal/launcher/data/weather/OpenMeteoDto.kt`
- `app/src/main/java/com/handterminal/launcher/data/weather/WeatherRepository.kt`
- `app/src/main/java/com/handterminal/launcher/ui/screens/WeatherScreen.kt`
- `app/src/main/java/com/handterminal/launcher/data/map/MapStyleConfig.kt`
- `app/src/main/java/com/handterminal/launcher/data/map/LocationProvider.kt`
- `app/src/main/java/com/handterminal/launcher/ui/screens/MapScreen.kt`
- `app/src/test/java/com/handterminal/launcher/data/weather/WeatherRepositoryTest.kt`

### Implementation steps

1. Write `WeatherRepositoryTest.kt` using OkHttp `MockWebServer` and a fake/temporary `SettingsStore` to test:
   - Decoding Open-Meteo current, hourly (5 entries), daily (5 entries), and geocoding payloads.
   - Reusing cached `WeatherSnapshot` within the `30-minute` TTL without issuing an HTTP request.
   - Serving the stale snapshot tagged with an age marker (such as `CACHED 2H AGO`) when Open-Meteo fails or the device is offline.
   - Switching output units cleanly between Celsius and Fahrenheit.
2. Implement `OpenMeteoDto.kt` (`@Serializable`) and `WeatherRepository.kt` injecting base URLs and clock provider for testability.
3. Build `WeatherScreen.kt`: current temperature and condition badge, feels-like and daily high/low, 2x2 grid (`WIND`, `HUMIDITY`, `PRESSURE`, `UV INDEX`), horizontal 5-hour strip, 5-day min/max range bars, `REFRESH` trigger, and manual city input / `[GRANT LOCATION]` fallback when GPS is denied.
4. Implement `MapStyleConfig.kt` pointing MapLibre to OpenFreeMap's zero-key dark style (`https://tiles.openfreemap.org/styles/dark`) plus `OfflineManager` tile cache configuration, and `LocationProvider.kt` wrapping `LocationManager` (`ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION`) with clean null fallback when denied.
5. Build `MapScreen.kt` hosting a lifecycle-bound MapLibre `MapView` (`onStart`/`onResume`/`onPause`/`onStop`/`onDestroy` synced to `LifecycleEventObserver`, paused on `ON_STOP`), zoom controls (`0.7x`..`2.4x`), drag-to-pan, recenter button, Canvas coordinate grid overlay, center GPS reticle, live coordinate + street/area footer, `OPEN IN MAPS >` (`geo:lat,lon`), and an offline dark grid fallback when network tiles are unavailable. Integrate the optional low-opacity map backdrop behind the `Home` scrim.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest --tests "*WeatherRepositoryTest*" && mise x java@21 -- ./gradlew assembleDebug`.
Expected output, all `WeatherRepositoryTest` tests and APK build succeed with exit code `0`.

## Task 7. Controls screen, Settings screen, Accessibility service, and full wiring

Implement real Android quick settings controllers, optional gesture accessibility actions, `Controls` and `Settings` screens, and full `LauncherViewModel` wiring.

### Files to create or modify

- `app/src/main/java/com/handterminal/launcher/data/system/QuickToggleController.kt`
- `app/src/main/java/com/handterminal/launcher/data/system/TerminalAccessibilityService.kt`
- `app/src/main/res/xml/accessibility_service_config.xml`
- `app/src/main/java/com/handterminal/launcher/ui/screens/ControlsScreen.kt`
- `app/src/main/java/com/handterminal/launcher/ui/screens/SettingsScreen.kt`
- `app/src/main/java/com/handterminal/launcher/ui/LauncherViewModel.kt`
- `app/src/main/java/com/handterminal/launcher/MainActivity.kt`
- `app/src/main/AndroidManifest.xml` (register `TerminalAccessibilityService`)

### Implementation steps

1. Implement `QuickToggleController.kt`:
   - `WRITE_SETTINGS` guarded screen brightness (`Settings.System.SCREEN_BRIGHTNESS` `0..255`), auto-brightness (`SCREEN_BRIGHTNESS_MODE`), and auto-rotate (`ACCELEROMETER_ROTATION`).
   - `AudioManager` media/ring volume adjustment and ringer mode cycling (`RINGER_MODE_NORMAL`, `RINGER_MODE_VIBRATE`, `RINGER_MODE_SILENT`).
   - `CameraManager.setTorchMode` gated by `PackageManager.FEATURE_CAMERA_FLASH` availability and `TorchCallback`.
   - `NotificationManager.setInterruptionFilter` gated by `isNotificationPolicyAccessGranted`.
   - Live Internet status summary (active Wi-Fi SSID when granted or mobile capability) + launcher helper for `Settings.Panel.ACTION_INTERNET_CONNECTIVITY`.
   - Live Bluetooth status and connected audio device name gated by `BLUETOOTH_CONNECT` on Android 12+ + launcher helper for `BluetoothAdapter.ACTION_REQUEST_ENABLE` or `Settings.ACTION_BLUETOOTH_SETTINGS`.
2. Implement `TerminalAccessibilityService.kt` (`GLOBAL_ACTION_LOCK_SCREEN`, `GLOBAL_ACTION_NOTIFICATIONS` via weak companion reference) plus `accessibility_service_config.xml`, and register it in `AndroidManifest.xml` with `BIND_ACCESSIBILITY_SERVICE`.
3. Build `ControlsScreen.kt` exposing rows `0..7` aligned 1:1 with `ThumbstickReducer` (`BRIGHTNESS` slider + `[AUTO]`, `VOLUME` slider + `[MEDIA]`/`[RING]`, `INTERNET`, `BLUETOOTH`, `FLASHLIGHT`, `DO NOT DISTURB`, `SOUND MODE`, `AUTO-ROTATE`) and inline `[GRANT ACCESS]` fallback rows whenever an optional grant (`WRITE_SETTINGS`, Notification Policy, `BLUETOOTH_CONNECT`) is missing.
4. Build `SettingsScreen.kt` accessible from the App Drawer header gear button: theme selector (`Amber`, `Crimson`, `Cyan`), backdrop scrim slider (`45%` to `100%`), notch contour toggle, bottom ambient wash toggle, Home map backdrop toggle, icon mode (`Monochrome Ring`, `Icon Pack`, `Original Color`) + installed pack picker, left/right dock button picker, hidden apps manager, temperature unit (`C`/`F`) + manual weather city field, and optional system permissions hub (`Notification Access`, `Do Not Disturb`, `Modify Settings`, `Bluetooth`, `Location`, `Accessibility`, `Set Default Launcher`).
5. Implement `LauncherViewModel.kt` merging repository flows into `StateFlow<LauncherUiState>`, handling every `ThumbstickEffect`, clearing/refreshing on settings change, and cancelling/pausing active sampling cleanly.
6. Finalize `MainActivity.kt` collecting `uiState` with `collectAsStateWithLifecycle()`, forwarding `OnBackPressedCallback` into `ThumbstickEvent.Back`, pausing telemetry, waveform animation, and `MapView` on `ON_STOP`, and requesting search focus when swipe-up triggers `App Drawer`.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest assembleDebug`.
Expected output, all unit tests pass and debug APK builds with exit code `0`.

## Task 8. Headless Compose UI tests and final verification

Verify every screen, palette, sidebar state, search interaction, and permission fallback in headless Compose UI tests alongside Android lint and release-ready compilation.

### Files to create

- `app/src/test/java/com/handterminal/launcher/ui/LauncherShellUiTest.kt`

### Implementation steps

1. Write `LauncherShellUiTest.kt` running with `@RunWith(RobolectricTestRunner::class)` and `createComposeRule()`:
   - Render `LauncherShell` across all six `ScreenView` entries (`HOME`, `MAP`, `WEATHER`, `DRAWER`, `NOTIFICATIONS`, `CONTROLS`) and verify expected headings and bracketed labels (`DEVICE //`, `NOTIFICATIONS`, `WEATHER`, `CONTROLS`, `APP DRAWER`, `MAP`).
   - Verify no banned sci-fi copy, no top-bar device model label, and no transient action toast banner appear anywhere in the semantic tree.
   - Switch between `AMBER`, `CRIMSON`, and `CYAN` themes without composition errors.
   - Verify collapsed vs expanded `sidebarsOpen` toggles left-rail and right-ticker visibility tags cleanly.
   - Type into `SEARCH APPS...` inside `AppDrawerScreen` and assert live grid filtering.
   - Assert `[GRANT ACCESS]` cards render cleanly on `NotificationsScreen` and `ControlsScreen` when permission flags are false.
2. Inspect `git status` and ensure no untracked temporary files or build outputs escape `.gitignore`.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest lintDebug assembleDebug`.
Expected output, exit code `0` with all JVM unit tests, Compose UI tests, Android lint checks, and debug APK assembly passing.

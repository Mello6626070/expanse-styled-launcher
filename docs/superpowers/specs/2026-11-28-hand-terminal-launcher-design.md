# Hand-terminal Android launcher design specification

Date: 2026-11-28
Target platform: Android 10+ (`minSdk = 29`, `compileSdk = 35`, `targetSdk = 35`)
Stack: Native Kotlin, Jetpack Compose, Material-independent custom HUD components, Jetpack DataStore, MapLibre Android, Open-Meteo REST API

## Overview and goals

This specification defines a daily-driver Android home launcher styled after handheld glass-terminal hardware while keeping everyday clarity, speed, and matte OLED legibility. The design avoids sci-fi roleplay, bright hologram bloom, and speculative widgets, focusing instead on fast app access, one-handed 5-way thumbstick navigation, live device telemetry, an interactive dark street map, full-screen weather, and real phone controls.

Core goals:
- Serve as a reliable `CATEGORY_HOME` daily launcher on Android 10 through Android 15+.
- Support effortless one-handed control from the raised bottom center 5-way thumbstick without covering the screen with a floating cursor.
- Present a natural matte OLED visual hierarchy where neutral graphite surfaces carry content and muted color accents mark only active framing and state.
- Degrade cleanly when optional system permissions (Notification Listener, Location, Modify System Settings, Bluetooth Connect, Accessibility) are not yet granted.

## Visual design and matte OLED palette

### Backdrop and perimeter frame

The launcher activity runs under `Theme.Wallpaper.NoTitleBar` with edge-to-edge insets so the user's static or live Android wallpaper renders behind the interface. A dark tint scrim (`45%` to `100%` opacity, default `72%`) keeps foreground typography readable. On `Home`, an optional dark monochrome street map backdrop sits behind the scrim and toggles cleanly to a dark minimalist grid.

Around the viewport perimeter, a `1.35dp` vector bezel draws `45-degree` chamfered corners, subtle vertical step indents on the side edges, and a top contour that follows `WindowInsets.displayCutout.boundingRects` when present (falling back to a flat top edge when no cutout exists or when notch contour is disabled). A subtle bottom ambient wash (`16%` peak radial opacity, toggleable in settings) warms the lower dock area without neon bloom.

### Color tokens

Neutral surfaces and typography stay consistent across all themes:
- Surface base: `#08090B`
- Card fill: `rgba(15, 17, 21, 0.80)`
- Structural hairline border: `#2B303A`
- Inactive circular ring outline: `rgba(236, 238, 242, 0.42)`
- Primary text: `#ECEEF2`
- Secondary label text: `#9AA3B0`

Three desaturated color presets tint only the perimeter chamfer frame, active view and toggle indicators, unread notification count badges, battery fill bar, media peak tips, and selection outlines:
- Amber (default): `#D49B42` accent, `#E6C386` highlight, `#D95C50` alert.
- Crimson: `#C64B52` accent, `#E09499` highlight, `#D49142` alert.
- Cyan: `#509EC2` accent, `#97CBE3` highlight, `#D95C50` alert.

### Typography and app icons

Bundled fonts ensure identical rendering offline:
- `Chakra Petch`: uppercase section titles and compact UI headers.
- `JetBrains Mono`: tabular numerals, timestamps, hardware readouts, coordinates, and search input.

App icons inside `App Drawer` support three selectable modes in settings:
1. Monochrome Ring (default): extracts the Android 13+ monochrome adaptive icon layer when present, or renders a luminance silhouette from the app's foreground drawable tinted to primary off-white inside a `42dp` circular hairline ring.
2. Icon Pack: loads installed third-party `appfilter.xml` icon packs with optional theme tinting.
3. Original Color: renders the unmodified adaptive or legacy app icon inside a circular hairline ring for immediate visual recognition.

## Screen layout and six center views

### Outer shell

The portrait viewport divides into four persistent zones:
1. Top status bar: compact battery bar and percentage readout (`[84%]`) on the left, paired with three geometric status glyphs (network, signal, power), a small solid square marker, and the clock on the right. The device model name does not appear in the top bar, and no transient action toast banner pops up during navigation or launches.
2. Left collapsible sidebar (`52dp` column): six `38dp` circular screen-switcher rings (`Home`, `Map`, `Weather`, `App Drawer`, `Notifications` with live unread count pip, and `Controls`). No app shortcuts and no Flashlight or Do Not Disturb toggles live on the left rail.
3. Right collapsible edge ticker (`20dp` strip): vertical rotated date and weather readout (`FRI 27 NOV // 25C CLEAR // 1014 HPA`) with a square marker. Tapping it opens or closes `Weather`.
4. Raised 3-circle curved arc dock (`~56dp` bottom clearance for thumb reach and Android gesture navigation, with no utility toolbar above it):
   - Left and right outer rings (`44dp`): user-configurable to any installed app or launcher action (defaults: `Phone`, `Camera`).
   - Center ring (`54dp`): hardware-style 5-way thumbstick with subtle directional micro-chevrons (`^`, `v`, `<`, `>`) and a `360ms` circular hold arc.

### Center viewport screens

The center column expands to full width inside the bezel whenever both sidebars collapse and hosts six screens:

1. Home:
   - Clock and date chamfered card showing time, date, next scheduled alarm (`[ALM 07:00]`), and active network tag.
   - Collapsible `DEVICE // <MODEL>` status card with right-aligned bracketed readouts (`BATTERY`, `NETWORK`, `STORAGE`, `MEMORY`).
   - `NOTIFICATIONS` summary card showing up to three active notifications with per-row dismiss and an `EXPAND >` link to `Notifications`.
   - Dynamic `Active Media` card shown when a `MediaSession` is active, displaying track metadata, previous/play-pause/next buttons, and a monochrome bar waveform with subtle accent peak tips.
2. Map:
   - Interactive MapLibre dark monochrome vector street map supporting drag-to-pan, pinch/button zoom (`0.7x` to `2.4x`), recenter, coordinate grid toggle, live lat/lon and street area readout, and `OPEN IN MAPS >` to launch the default maps app.
3. Weather:
   - Full-screen forecast displaying current temperature, condition label, feels-like and daily high/low, a 2x2 metrics grid (`WIND`, `HUMIDITY`, `PRESSURE`, `UV INDEX`), a 5-hour forecast strip, a 5-day temperature range outlook, and a `REFRESH` trigger.
4. App Drawer:
   - Header bar with `< HOME`, live `SEARCH APPS...` input, and a compact settings gear icon (`LauncherSettings`) beside the search field.
   - Alphabetical 4-column app grid with an A-Z right-edge quick scrubber.
   - Long-press action sheet on any app tile: pin to left or right bottom dock button, list dynamic Android app shortcuts (`LauncherApps.getShortcuts()`), hide from drawer, open system App Info, or uninstall user-installed apps.
5. Notifications:
   - Filter strip (`ALL`, `APPS`, `SYSTEM`), `CLEAR ALL`, and full chamfered notification cards with tap-to-open and single-item `CLR` dismissal.
6. Controls:
   - Display and audio card: `BRIGHTNESS` slider (`0%` to `100%`) with `[AUTO]` toggle, and `VOLUME` slider with `[MEDIA]` / `[RING]` channel switcher.
   - Connectivity card: `INTERNET` row (live Wi-Fi SSID or mobile generation readout) opening Android's inline `Settings.Panel.ACTION_INTERNET_CONNECTIVITY`, and `BLUETOOTH` row (live state and connected audio device readout) opening the Bluetooth panel or settings.
   - Quick toggles 2x2 grid: `FLASHLIGHT`, `DO NOT DISTURB`, `SOUND MODE` (`SOUND` / `VIBRATE` / `SILENT`), and `AUTO-ROTATE`.

## Navigation, 5-way thumbstick, and touchscreen gestures

### 5-way thumbstick focus handoff

The center dock ring drives a deterministic `ThumbstickReducer` separating focus into two zones: `RAIL` (left sidebar) and `CONTENT` (the active center screen). Pushing past a `16dp` radial detent triggers an immediate step with haptic feedback (`KEYBOARD_TAP`), followed by auto-repeat (`420ms` initial delay, `260ms` interval) while held tilted.

Rail focus (`focusZone = RAIL`, default):
- Left rail shows the active ring highlighted in the theme accent with a right-edge caret pip.
- Push Up or Down: steps through the 6 left-rail screen slots (`Home`, `Map`, `Weather`, `App Drawer`, `Notifications`, `Controls`) and switches the active center screen immediately.
- Push Right or short Tap: hands focus into the active center screen (`focusZone = CONTENT`).
- Push Left: keeps focus on the rail.

Content focus (`focusZone = CONTENT`):
- `App Drawer`: Up/Down move row by row (`-4` / `+4`), Right moves forward (`+1`), Left moves backward (`-1`), and pushing Left from column 0 (`index % 4 == 0`) or an empty grid returns focus to the left rail (`railFocusIdx = 3`). Short Tap launches the highlighted app.
- `Notifications`: Up/Down step through notifications, Right cycles `ALL` / `APPS` / `SYSTEM`, Left returns focus to the left rail (`railFocusIdx = 4`), and Short Tap dismisses the highlighted notification.
- `Controls`: Up/Down move across the 8 interactive rows (`0..7`), Left/Right adjust Brightness or Volume sliders by `10%` (pushing Left at `0%` returns to the rail), pushing Left on rows `2..7` returns to the rail (`railFocusIdx = 5`), and Short Tap toggles or opens the focused control or panel.
- `Home`: Left returns to the rail, Up/Down step media tracks (or toggle Device Status when media is hidden), and Short Tap plays or pauses media.
- `Map`: Left returns to the rail, Up/Down zoom in and out, Right toggles the coordinate grid, and Short Tap recenters on current GPS coordinates.
- `Weather`: Left returns to the rail, and Up/Down/Right/Tap refresh forecast data.

Sidebar collapse and auto-reveal:
- Holding the center nub within the `14dp` deadzone for `360ms` fills the circular hold arc and toggles both sidebars (`sidebarsOpen`) in or out.
- Returning focus to the left rail (`focusLeftRail`) while sidebars are collapsed opens the sidebars automatically so navigation remains visible.

### Direct touchscreen gestures

- Swipe up on `Home`: opens `App Drawer` and focuses the search input.
- Swipe down on `Home`: expands the Android notification shade when Accessibility access is enabled, or switches to `Notifications` when disabled.
- Double-tap empty space on `Home`: locks the screen via `TerminalAccessibilityService` (`GLOBAL_ACTION_LOCK_SCREEN`) when enabled.
- System Back gesture: steps from `CONTENT` focus back to `RAIL` focus, or from any secondary view back to `Home`.

## System architecture, packages, and permissions

### Package boundaries

The project uses a single Gradle module (`app/`) with strict separation between pure domain logic, system data sources, and Compose rendering:
- `domain/`: pure Kotlin state models (`LauncherUiState`, `AppEntry`, `NotificationItem`, `MediaState`, `DeviceStatus`, `WeatherSnapshot`, `ControlsState`) and `ThumbstickReducer` with zero Android dependencies.
- `ui/theme/` and `ui/chrome/`: `TerminalPalette` (`Amber`, `Crimson`, `Cyan`), typography, cached `DrawScope` `ChamferFrameOverlay`, `ChamferCard`, `LeftRail`, `VerticalEdgeTicker`, and `ArcDock`.
- `ui/screens/`: `HomeScreen`, `MapScreen`, `WeatherScreen`, `AppDrawerScreen`, `NotificationsScreen`, `ControlsScreen`, and `SettingsScreen`.
- `data/apps/`: `AppRepository` (`LauncherApps` + `LauncherApps.Callback`), `IconPackParser` (`appfilter.xml`), and `IconProcessor` (API 33+ monochrome adaptive layer or foreground luminance silhouette tinting with a `16 MB` `LruCache`).
- `data/telemetry/`: `DeviceStatusMonitor` (`ACTION_BATTERY_CHANGED`, `ConnectivityManager.NetworkCallback`, foreground-only `StatFs` and `ActivityManager.MemoryInfo` sampling).
- `data/comms/`: `TerminalNotificationListener` (`NotificationListenerService` + `MediaSessionManager`) bridging active notifications and media playback into `StateFlow`.
- `data/map/`: MapLibre Android setup using an offline-friendly dark monochrome vector style backed by OpenFreeMap free tiles (zero API key required) and local tile cache.
- `data/weather/`: `WeatherRepository` calling Open-Meteo forecast and geocoding endpoints via `OkHttp` and `kotlinx.serialization`, persisted in DataStore with a `30-minute` TTL.
- `data/system/` and `data/prefs/`: `QuickToggleController`, optional `TerminalAccessibilityService`, and `SettingsStore` backed by Jetpack Preferences DataStore.

### Activity lifecycle and state flow

`MainActivity` declares `CATEGORY_HOME`, `CATEGORY_DEFAULT`, `launchMode="singleTask"`, `Theme.Wallpaper.NoTitleBar`, and edge-to-edge window handling. `LauncherViewModel` combines repository flows into a single immutable `LauncherUiState` collected in Compose via `collectAsStateWithLifecycle()`.

When `MainActivity` reaches `ON_STOP` (screen off or user switches to another app), hardware polling, waveform animation, and `MapView` rendering pause completely with zero background wake locks.

### Permissions and platform boundaries

No runtime permission blocks opening or using the launcher:
- Install-time: `QUERY_ALL_PACKAGES` (required for home app discovery), `INTERNET`, and `ACCESS_NETWORK_STATE`. Flashlight uses `CameraManager.setTorchMode` without camera permission.
- Progressive optional grants (requested inline from `Settings` or the specific feature card):
  - Notification Listener access: powers `Notifications`, unread rail pip, and `Active Media` transport controls.
  - Notification Policy access: powers the `DO NOT DISTURB` toggle.
  - Modify System Settings (`WRITE_SETTINGS`): powers Brightness, Auto-Brightness, and Auto-Rotate.
  - `BLUETOOTH_CONNECT` (Android 12+): reads connected Bluetooth audio device names.
  - Location (`ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION`): centers `Map` on GPS position and resolves local weather (manual city entry works without location).
  - Accessibility service: powers double-tap sleep and swipe-down system notification shade.
- OS-gated radio controls: Android restricts non-system apps from silently toggling Wi-Fi (Android 10+) and Bluetooth (Android 13+), so tapping `INTERNET` or `BLUETOOTH` in `Controls` launches Android's inline `Settings.Panel` or Bluetooth settings while displaying live connection state.
- Media waveform boundary: Android's `Visualizer` API requires `RECORD_AUDIO` and fails on protected audio streams, so `Active Media` drives its monochrome bar animation from `MediaSession` playback state (playing vs paused) without requesting microphone permission.

## Error handling, performance, and testing strategy

### Graceful degradation

- Missing permissions: any control or screen lacking an optional grant renders an inline `[GRANT ACCESS]` card row rather than crashing or showing startup dialogs.
- Offline state: `WeatherRepository` displays the last cached DataStore snapshot with an age tag (such as `CACHED 2H AGO`) when Open-Meteo is unreachable. `MapScreen` serves cached MapLibre tiles and drops back to a dark coordinate grid for uncached areas.
- App and icon edge cases: malformed `appfilter.xml` icon pack entries fall back to monochrome silhouette tinting. Launching a freshly uninstalled app catches `ActivityNotFoundException` or `SecurityException` and triggers an incremental refresh. Devices without camera flash disable the Flashlight tile cleanly.

### Performance targets

- All chamfered perimeter paths and radial washes compile inside Compose `drawWithCache` to avoid per-frame allocations during scrolling or thumbstick animation.
- App icon processing runs off the main thread on `Dispatchers.Default` and updates incrementally via `LauncherApps.Callback` rather than rescanning packages on every home return.

### Verification and test plan

1. Pure JVM unit tests (`app/src/test/`):
   - `ThumbstickReducerTest`: covers Rail vs Content focus handoff, 4-column `App Drawer` grid math, `Notifications` stepping and filtering, `Controls` slider steps and panel states, `360ms` hold sidebar toggle, and automatic sidebar reveal.
   - `IconPackParserTest`: validates standard, partial, and malformed `appfilter.xml` inputs.
   - `WeatherRepositoryTest`: tests Open-Meteo JSON decoding, 30-minute TTL cache reuse, offline fallback, and C/F conversion.
   - `SettingsStoreTest`: tests theme persistence, dock button mapping, hidden apps, and scrim bounds.
2. Compose UI tests (`androidTest` / Robolectric): verifies all six center views across `Amber`, `Crimson`, and `Cyan`, collapsed vs expanded sidebars, live search filtering, and missing-permission UI states.
3. Build and lint check: `./gradlew testDebugUnitTest assembleDebug` verified against JDK 21 and Android SDK 35.

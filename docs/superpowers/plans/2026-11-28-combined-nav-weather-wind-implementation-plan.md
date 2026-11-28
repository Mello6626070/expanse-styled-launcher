# Combined navigation, weather, and wind map implementation plan

Date, 2026-11-28
Source specification, `docs/superpowers/specs/2026-11-28-combined-nav-weather-wind-design.md`
Application ID and base package, `com.handterminal.launcher`

## Environment baseline

Run Gradle builds and tests using JDK 21:
- Command prefix: `mise x java@21 -- ./gradlew ...`
- Android SDK targets: `minSdk = 29`, `compileSdk = 35`, `targetSdk = 35`

## Task 1. Domain models, SettingsStore migration, and ThumbstickReducer

Merge `ScreenView.MAP` and `ScreenView.WEATHER` into `ScreenView.NAV`, add wind and drawer fields to the domain models, migrate stored dock bindings, and update thumbstick focus routing.

### Files to modify

- `app/src/main/java/com/handterminal/launcher/domain/model/TerminalModels.kt`
- `app/src/main/java/com/handterminal/launcher/data/prefs/SettingsStore.kt`
- `app/src/main/java/com/handterminal/launcher/domain/ThumbstickReducer.kt`
- `app/src/test/java/com/handterminal/launcher/domain/ThumbstickReducerTest.kt`
- `app/src/test/java/com/handterminal/launcher/data/prefs/SettingsStoreTest.kt`

### Implementation steps

1. Update `ThumbstickReducerTest.kt` and `SettingsStoreTest.kt` first (Red phase):
   - Assert `ScreenView.entries` has 5 entries (`HOME`, `NAV`, `DRAWER`, `NOTIFICATIONS`, `CONTROLS`) and rail wrapping traverses indices `0..4`.
   - Replace separate `MAP` and `WEATHER` content assertions with `ScreenView.NAV` assertions: `UP`/`DOWN` adjust `mapZoomLevel` (`0.7f..2.4f`) when `weatherDrawerOpen` is false, `RIGHT` toggles `weatherDrawerOpen`, `LEFT` closes `weatherDrawerOpen` first when open or returns to `FocusZone.RAIL` when closed, `Tap` emits `RecenterMap` when drawer is closed or `RefreshWeather` when drawer is open, and `Back` closes `weatherDrawerOpen` before returning to rail or `ScreenView.HOME`.
   - Assert `SettingsStore.decodeDockAction` migrates legacy `"MAP"` and `"WEATHER"` strings to `ScreenView.NAV`.
2. Update `TerminalModels.kt`:
   - Replace `MAP` and `WEATHER` in `ScreenView` with `NAV`.
   - Add `windKmh: Double = 0.0` and `windDirectionDegrees: Double = 0.0` to `HourlyForecast`.
   - Add `windDirectionDegrees: Double = 0.0`, `windGustsKmh: Double = 0.0`, `latitude: Double? = null`, and `longitude: Double? = null` to `WeatherSnapshot`.
   - Add `windLayerEnabled: Boolean = true` and `weatherDrawerOpen: Boolean = false` to `LauncherUiState`.
3. Update `SettingsStore.kt`:
   - Update `decodeDockAction` so `"MAP"` and `"WEATHER"` resolve to `ScreenView.NAV` before falling back to `decodeEnum`.
4. Update `ThumbstickReducer.kt`:
   - Replace `reduceMapContent` and `reduceWeatherContent` with `reduceNavContent` implementing the updated zoom, drawer, tap, and back rules.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest --tests "*ThumbstickReducerTest*" --tests "*SettingsStoreTest*"`.
Expected output, all `ThumbstickReducerTest` and `SettingsStoreTest` cases pass with exit code `0`.

## Task 2. Open-Meteo wind direction, gusts, and repository cache

Extend Open-Meteo API queries, JSON DTOs, and DataStore payload serialization to capture wind direction, wind gusts, hourly wind data, and station coordinates.

### Files to modify

- `app/src/main/java/com/handterminal/launcher/data/weather/OpenMeteoDto.kt`
- `app/src/main/java/com/handterminal/launcher/data/weather/WeatherRepository.kt`
- `app/src/test/java/com/handterminal/launcher/data/weather/WeatherRepositoryTest.kt`

### Implementation steps

1. Update `WeatherRepositoryTest.kt` first (Red phase):
   - Add `wind_direction_10m` and `wind_gusts_10m` to mock current JSON responses and `wind_speed_10m`/`wind_direction_10m` to mock hourly JSON responses.
   - Assert decoded `WeatherSnapshot` populates `windDirectionDegrees`, `windGustsKmh`, `latitude`, `longitude`, and hourly wind fields, and persists them across cache reloads.
2. Update `OpenMeteoDto.kt`:
   - Add `@SerialName("wind_direction_10m") val windDirection10m: Double = 0.0` and `@SerialName("wind_gusts_10m") val windGusts10m: Double? = null` to `CurrentWeatherDto`.
   - Add `@SerialName("wind_speed_10m") val windSpeed10m: List<Double> = emptyList()` and `@SerialName("wind_direction_10m") val windDirection10m: List<Double> = emptyList()` to `HourlyWeatherDto`.
   - Add matching fields to `CachedHourlyDto` and `CachedWeatherPayload`, passing them in `toSnapshot()`.
3. Update `WeatherRepository.kt`:
   - Request `wind_direction_10m` and `wind_gusts_10m` in `current`, plus `wind_speed_10m` and `wind_direction_10m` in `hourly`.
   - Store resolved `latitude` and `longitude` into `CachedWeatherPayload` inside `buildCachedPayload`.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest --tests "*WeatherRepositoryTest*"`.
Expected output, all `WeatherRepositoryTest` cases pass with exit code `0`.

## Task 3. Live GPS tracking flow and ViewModel integration

Keep live phone coordinates streaming while `ScreenView.NAV` is open, manage `windLayerEnabled` and `weatherDrawerOpen` state transitions, and wire updated callbacks.

### Files to modify

- `app/src/main/java/com/handterminal/launcher/data/map/LocationProvider.kt`
- `app/src/main/java/com/handterminal/launcher/ui/LauncherViewModel.kt`
- `app/src/main/java/com/handterminal/launcher/ui/CenterScreenHost.kt`
- `app/src/main/java/com/handterminal/launcher/MainActivity.kt`

### Implementation steps

1. Update `LocationProvider.kt`:
   - Add `observeLocationUpdates(minTimeMs: Long = 5_000L, minDistanceMeters: Float = 10f): Flow<LocationFix>` backed by `callbackFlow`, `LocationManagerCompat.requestLocationUpdates`, and `LocationListenerCompat`, removing updates cleanly inside `awaitClose`.
2. Update `LauncherViewModel.kt`:
   - Collect `observeLocationUpdates()` inside `viewModelScope` whenever `uiState.activeScreen == ScreenView.NAV` and `locationPermissionGranted` is true, updating `_locationFix`.
   - Trigger `onRecenterMap()` and `refreshLocationAndWeather(forceWeather = false)` when `activeScreen` switches to `ScreenView.NAV`.
   - Update `onRecenterMap()` to reset `mapZoomLevel` to `1.0f` and fetch a fresh fix.
   - Add `onToggleWindLayer()` and `onToggleWeatherDrawer(open: Boolean? = null)`.
   - Update `onToggleWeatherTicker()` to open `ScreenView.NAV` with `weatherDrawerOpen = true`, or return to `ScreenView.HOME` if `ScreenView.NAV` with `weatherDrawerOpen == true` is already active.
   - Add `onResetManualCity()` to clear `manualWeatherCity` in `SettingsStore` and refresh weather from GPS coordinates.
   - Propagate `windLayerEnabled` and `weatherDrawerOpen` in the `navState` update block inside `dispatch()`.
3. Update `LauncherCallbacks` in `CenterScreenHost.kt` and callback wiring in `MainActivity.kt`:
   - Add `onToggleWindLayer`, `onToggleWeatherDrawer`, and `onResetManualCity`.

### Verification

Run `mise x java@21 -- ./gradlew compileDebugKotlin`.
Expected output, exit code `0` with no compilation errors.

## Task 4. Chrome updates and unified NavScreen with wind overlay

Update `LeftRail` and `ArcDock` for 5 screens, lock the map camera to the phone's position, build `WindParticleOverlay`, `WindRoseHud`, the floating atmospheric pill, and the collapsible atmospheric drawer, and remove `WeatherScreen.kt`.

### Files to modify or delete

- Modify `app/src/main/java/com/handterminal/launcher/ui/chrome/LeftRail.kt`
- Modify `app/src/main/java/com/handterminal/launcher/ui/chrome/ArcDock.kt`
- Modify `app/src/main/java/com/handterminal/launcher/ui/screens/MapScreen.kt`
- Modify `app/src/main/java/com/handterminal/launcher/ui/CenterScreenHost.kt`
- Delete `app/src/main/java/com/handterminal/launcher/ui/screens/WeatherScreen.kt`

### Implementation steps

1. Update `LeftRail.kt` and `ArcDock.kt`:
   - Map `ScreenView.NAV` to `"Nav"` in `LeftRail` and `"NAV"` in `ArcDock`, and draw a single unified navigation and radar glyph for `ScreenView.NAV`.
2. Update `MapScreen.kt`:
   - Rename the screen entry point to `NavScreen` (retaining `HomeMapBackdrop` in the same file).
   - Update the top header to display `NAV [1.0X]` plus `-`, `+`, `GRID`, `WIND`, and `CENTER` chips.
   - Lock `MapLibreViewHost` to the phone center: set `isScrollGesturesEnabled = false`, `isDoubleTapGesturesEnabled = false`, and keep `map.uiSettings.focalPoint` updated to the center of `MapView` via `OnLayoutChangeListener`.
   - Remove drag panning from `OfflineCoordinateGrid` (`panOffsetX = 0f`, `panOffsetY = 0f`).
   - Add `WindParticleOverlay`: non-clickable `Canvas` animating 56 particles across normalized `[0..1]` viewport space using `withInfiniteAnimationFrameNanos` (paused when `isWaveformPaused` is true), advancing along `(windDirectionDegrees + 180.0) % 360.0` with speed and trail length scaled to `windKmh`.
   - Add `WindRoseHud`: `72.dp` top-right circular radar widget showing N/E/S/W ticks, a rotated wind arrow, bearing readout (`045° NE`), wind speed, and gusts (or `-- KM/H` when weather is null).
   - Add a top-left floating chamfered weather pill showing current temperature, condition label, and stale age badge if offline; tapping toggles `weatherDrawerOpen`.
   - Add an `ATMOS` chip beside `OPEN IN MAPS >` in the compact footer card.
   - Add an `AnimatedVisibility` chamfered drawer anchored to the lower viewport (`heightIn(max = ...)` capped at 55% of viewport height) holding current temperature, feels-like, daily high/low, `REFRESH`, the 2x2 metrics grid (`WIND` with direction and gusts, `HUMIDITY`, `PRESSURE`, `UV INDEX`), the 5-hour strip with hourly wind speed, 5-day range bars, `MANUAL STATION` input with `APPLY` and `USE GPS`, and `GrantAccessRow` when location permission is missing.
3. Update `CenterScreenHost.kt` to route `ScreenView.NAV` to `NavScreen` (passing `isWaveformPaused`) and delete `WeatherScreen.kt`.

### Verification

Run `mise x java@21 -- ./gradlew assembleDebug`.
Expected output, exit code `0` and debug APK built without errors.

## Task 5. Chrome and UI test updates and full verification

Update UI tests for the 5-button rail, `ScreenView.NAV`, wind HUD controls, and collapsible atmospheric drawer, then run the full test and lint suite.

### Files to modify

- `app/src/test/java/com/handterminal/launcher/ui/chrome/OuterChromeTest.kt`
- `app/src/test/java/com/handterminal/launcher/ui/LauncherShellUiTest.kt`

### Implementation steps

1. Update `OuterChromeTest.kt`:
   - Assert 5 rail buttons and verify clicking `"Nav"` emits `ThumbstickEvent.SelectScreen(ScreenView.NAV)`.
2. Update `LauncherShellUiTest.kt`:
   - Replace separate `ScreenView.MAP` and `ScreenView.WEATHER` checks with `ScreenView.NAV` coverage.
   - Verify `NAV`, `WIND`, `ATMOS`, and `OPEN IN MAPS >` render on `ScreenView.NAV`.
   - Verify `WindRoseHud` displays bearing and wind speed when `WeatherSnapshot` is populated.
   - Verify tapping `ATMOS` (or the weather pill) expands the atmospheric drawer containing `5H STRIP`, `5D OUTLOOK`, and `MANUAL STATION`.

### Verification

Run `mise x java@21 -- ./gradlew testDebugUnitTest lintDebug`.
Expected output, all unit tests and Android Lint checks pass with exit code `0`.

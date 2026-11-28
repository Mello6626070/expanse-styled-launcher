# Combined navigation, weather, and wind map design specification

Date: 2026-11-28
Target platform: Android 10+ (`minSdk = 29`, `compileSdk = 35`, `targetSdk = 35`)
Stack: Native Kotlin, Jetpack Compose, MapLibre Android SDK 11.8.2, Open-Meteo REST API, Jetpack DataStore

## Overview and goals

This specification defines the merger of the existing Map and Weather screens into a single center-locked navigation and atmospheric radar screen (`ScreenView.NAV`). The combined screen keeps the phone's live GPS location locked at the center of the map viewport, overlays animated wind flow streaks and a tactical wind rose directly onto the dark street map, and moves full atmospheric telemetry into a floating summary pill and collapsible chamfered drawer.

Core goals:
- Replace separate Map and Weather screens with one cohesive `NAV` view, reducing the left navigation rail from 6 buttons to 5.
- Lock the phone's GPS coordinates at the map center during panning attempts, zoom actions, and live movement.
- Render animated wind particle streaks and a corner tactical wind rose from Open-Meteo `wind_direction_10m`, `wind_speed_10m`, and `wind_gusts_10m` data without requiring extra third-party tile keys.
- Preserve all existing weather features (5-hour strip, 5-day range bars, metrics grid, manual city station, unit switching, offline DataStore cache) inside an expandable bottom drawer.

## Navigation and state architecture

### Screen enum and rail layout

- Update `ScreenView` in `app/src/main/java/com/handterminal/launcher/domain/model/TerminalModels.kt` to 5 entries: `HOME`, `NAV`, `DRAWER`, `NOTIFICATIONS`, `CONTROLS`.
- Update `LeftRail` (`app/src/main/java/com/handterminal/launcher/ui/chrome/LeftRail.kt`) and `ArcDock` (`app/src/main/java/com/handterminal/launcher/ui/chrome/ArcDock.kt`) to render the 5 screens and label `ScreenView.NAV` as `"Nav"` / `"NAV"`.
- Update `SettingsStore.decodeDockAction` (`app/src/main/java/com/handterminal/launcher/data/prefs/SettingsStore.kt`) so legacy persisted `"MAP"` and `"WEATHER"` strings map cleanly to `ScreenView.NAV` instead of falling back to `ScreenView.HOME`.
- Update `LauncherViewModel.onToggleWeatherTicker` (`app/src/main/java/com/handterminal/launcher/ui/LauncherViewModel.kt`) so tapping `VerticalEdgeTicker` switches to `ScreenView.NAV` with `weatherDrawerOpen = true`, or returns to `ScreenView.HOME` when `ScreenView.NAV` is already active with the drawer open.

### Domain models and UI state

Extend `WeatherSnapshot` in `TerminalModels.kt` and `CachedWeatherPayload` in `OpenMeteoDto.kt`:
- `windDirectionDegrees: Double = 0.0` (meteorological bearing in degrees, 0 to 360)
- `windGustsKmh: Double = 0.0`
- `latitude: Double? = null`
- `longitude: Double? = null`

Extend `HourlyForecast` and `CachedHourlyDto`:
- `windKmh: Double = 0.0`
- `windDirectionDegrees: Double = 0.0`

Add screen overlay flags to `LauncherUiState`:
- `windLayerEnabled: Boolean = true`
- `weatherDrawerOpen: Boolean = false`

### Open-Meteo data flow

Update `WeatherRepository.fetchForecast` (`app/src/main/java/com/handterminal/launcher/data/weather/WeatherRepository.kt`):
- Add `wind_direction_10m` and `wind_gusts_10m` to the `current` query parameter.
- Add `wind_speed_10m` and `wind_direction_10m` to the `hourly` query parameter.
- Populate `latitude` and `longitude` on `CachedWeatherPayload` from the resolved GPS fix or geocoded city result.
- When `LauncherViewModel` navigates to `ScreenView.NAV`, trigger `onRecenterMap()` if `_locationFix.value == null` and trigger `refreshLocationAndWeather()` if weather data is missing or stale.

### Thumbstick routing

Replace `reduceMapContent` and `reduceWeatherContent` in `ThumbstickReducer` (`app/src/main/java/com/handterminal/launcher/domain/ThumbstickReducer.kt`) with `reduceNavContent`:
- `Move(UP)` and `Move(DOWN)`: step `mapZoomLevel` (`0.7x` to `2.4x` in `0.2x` increments) when `weatherDrawerOpen` is false.
- `Move(RIGHT)`: toggle `weatherDrawerOpen`.
- `Move(LEFT)`: close `weatherDrawerOpen` if true, otherwise return focus to `FocusZone.RAIL`.
- `Tap`: emit `RecenterMap` when `weatherDrawerOpen` is false, or `RefreshWeather` when `weatherDrawerOpen` is true.
- `Back`: close `weatherDrawerOpen` first if true before returning to rail or `ScreenView.HOME`.

## Center-locked map and wind visualization UI

### Center-locked GPS tracking

Keep the phone's position locked at the center reticle at all times:
- In `LocationProvider` (`app/src/main/java/com/handterminal/launcher/data/map/LocationProvider.kt`), add `observeLocationUpdates(): Flow<LocationFix>` backed by `callbackFlow` and `LocationManagerCompat.requestLocationUpdates` with a 5-second minimum interval and 10-meter minimum distance across active providers.
- Collect `observeLocationUpdates()` in `LauncherViewModel` while `activeScreen == ScreenView.NAV` and location permission is granted, updating `_locationFix`.
- In `MapLibreViewHost` (`app/src/main/java/com/handterminal/launcher/ui/screens/MapScreen.kt`), set `map.uiSettings.isScrollGesturesEnabled = false` and `map.uiSettings.isDoubleTapGesturesEnabled = false`. Keep `isZoomGesturesEnabled = true` and update `map.uiSettings.focalPoint` to the center pixel of `MapView` via a layout listener so pinch gestures scale around the center reticle without drifting off target.
- In `OfflineCoordinateGrid`, remove drag panning (`panOffsetX = 0f`, `panOffsetY = 0f`) so the offline fallback grid also remains centered.
- Keep the `CENTER` chip in the header to trigger an immediate `getFreshFix()` lookup and reset `mapZoomLevel` to `1.0f`.
- Entering a manual city inside the atmospheric drawer fetches weather and wind data for that city while keeping the map camera centered on the phone's GPS coordinates.

### Header and viewport overlays

Consolidate `MapScreen` and `WeatherScreen` into one `NavScreen` composable (`MapScreen.kt` updated and `WeatherScreen.kt` removed, routed from `CenterScreenHost.kt`):
- Header row: `NAV [1.0X]` title and zoom readout on the left, with `-`, `+`, `GRID`, `WIND`, and `CENTER` `TerminalChip` controls on the right.
- Base layer: `MapLibreViewHost` (or `OfflineCoordinateGrid` fallback) filling `weight(1f)`.
- Reticle layer: `MapReticleGridOverlay` rendered when `mapGridEnabled` is true, plus the fixed center GPS target circle.
- Wind particle flow layer (`WindParticleOverlay`): non-clickable Compose `Canvas` over the map viewport when `windLayerEnabled` is true and `weather != null`. Touch events pass straight to MapLibre underneath.
  - Maintain 56 particle streaks across normalized `[0..1]` viewport coordinates, animated via `withInfiniteAnimationFrameNanos` (paused whenever `isWaveformPaused` is true).
  - Convert meteorological `windDirectionDegrees` (where wind blows from) to screen travel angle `(windDirectionDegrees + 180.0) % 360.0`.
  - Scale particle velocity and streak length to `windKmh` (gentle drift below 5 km/h, faster elongated streaks up to 60+ km/h), drawn in `palette.accent` with fading alpha tails.
- Corner tactical wind rose (`WindRoseHud`): `72.dp` circular HUD widget pinned top-right inside the viewport, drawing N/E/S/W ticks, a rotated arrow indicating wind direction, compass bearing (for example `045° NE`), wind speed, and gust speed.
- Floating atmospheric summary pill: translucent `ChamferShape(6.dp)` card pinned top-left inside the viewport showing current temperature, condition label, and stale badge if offline. Tapping the pill toggles `weatherDrawerOpen`.

### Compact footer and collapsible atmospheric drawer

- Footer bar below the viewport displays `areaLabel`, formatted coordinates, `OPEN IN MAPS >`, and an `ATMOS` chip toggling `weatherDrawerOpen`.
- When `weatherDrawerOpen` is true, an `AnimatedVisibility` chamfered drawer slides up over the lower section of the viewport (max height capped at 55% of the viewport so the centered map and wind rose stay visible above).
- Inside the scrollable drawer:
  - Current block: temperature readout, feels-like temperature, daily high/low, condition badge, and `REFRESH` button.
  - 2x2 metrics grid: `WIND` (speed, bearing, gusts), `HUMIDITY`, `PRESSURE`, and `UV INDEX`.
  - 5-hour horizontal strip: hour label, temperature, condition, and wind speed per hour.
  - 5-day outlook: day label, low/high temps, and proportional range bar.
  - `MANUAL STATION`: city input field and `APPLY` button, plus `USE GPS` reset button when a manual city is active.
  - `GrantAccessRow` when location permission is missing.

## Error handling and offline behavior

- Missing location permission: center map on `MapStyleConfig.DEFAULT_LATITUDE` and `DEFAULT_LONGITUDE`, show `OFFLINE GRID` or default area label, and show `GrantAccessRow` in the atmospheric drawer.
- Open-Meteo network failure: fall back to the cached DataStore snapshot with `[CACHED ... AGO]` shown on the floating weather pill and drawer header. If no cache exists, hide `WindParticleOverlay`, show `-- KM/H` in `WindRoseHud`, and display `NO ATMOSPHERIC DATA` inside the drawer.
- Unavailable MapLibre GL or map tiles: render `OfflineCoordinateGrid` with `WindParticleOverlay`, `WindRoseHud`, and the floating weather pill remaining fully functional on top.

## Testing strategy

- `ThumbstickReducerTest.kt`: update rail index tests for 5 `ScreenView` entries, replace separate map/weather tests with `reduceNavContent` coverage (zoom, drawer toggle, `LEFT` closing drawer before returning to rail, `Tap` dispatch).
- `SettingsStoreTest.kt`: verify `DockAction.OpenScreen` migrates stored `"MAP"` and `"WEATHER"` strings to `ScreenView.NAV`.
- `WeatherRepositoryTest.kt`: verify decoding, caching, and offline fallback for `wind_direction_10m`, `wind_gusts_10m`, hourly wind fields, and resolved station coordinates.
- `OuterChromeTest.kt` and `LauncherShellUiTest.kt`: update rail button count assertions (5 items) and verify `ScreenView.NAV` rendering, `WIND` toggle chip, `WindRoseHud` bearing/speed text, and `ATMOS` drawer expansion/collapse.

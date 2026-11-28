# Expanse hand terminal launcher

An Android home launcher built with Jetpack Compose. The design follows the sci-fi aesthetic of hand terminals from *The Expanse*.

## Overview

The launcher replaces standard home screens with a single-screen HUD interface. It runs on OLED black backgrounds (`#05080A`) with amber telemetry accents (`#E68A2E`) and chamfered angular bezels.

### Key components

- Arc dock and thumbstick: radial 5-way control pad for single-handed navigation.
- System HUD: battery, network status, RAM, CPU load, and timestamp.
- Application drawer: searchable app list with package filtering and launch shortcuts.
- Map module: MapLibre Android integration with real-time GPS location tracking and compass bearing.
- Weather module: hourly and 5-day forecasts via Open-Meteo.
- Controls screen: volume, brightness, flashlight, Wi-Fi, and Bluetooth toggles.
- Notifications feed: Android NotificationListenerService integration for alerts.

## Requirements

- Android 10+ (API level 29 minimum, API 35 target).
- JDK 21.
- Android SDK 35 with build-tools 35.0.0.

## Building

Build the debug APK using the Gradle wrapper:

```bash
./gradlew assembleDebug
```

Run test suites:

```bash
./gradlew testDebugUnitTest lintDebug
```

Install directly to an adb-connected device:

```bash
./gradlew installDebug
```

## Architecture

- Language: Kotlin 2.1
- UI: Jetpack Compose with Material 3
- Asynchronous tasks: Kotlin Coroutines and StateFlow
- Maps: MapLibre Android SDK 11.8.2
- HTTP client: Ktor 3.0.3 with OkHttp engine and Kotlinx Serialization
- Testing: JUnit 4, Robolectric, and Compose UI testing

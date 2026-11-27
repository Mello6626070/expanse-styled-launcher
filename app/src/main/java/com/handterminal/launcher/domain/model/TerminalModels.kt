package com.handterminal.launcher.domain.model

/** Theme accent presets for the matte OLED HUD. */
enum class TerminalThemeId {
    AMBER,
    CRIMSON,
    CYAN,
}

/** Six center viewport screens ordered to match left-rail focus indices 0..5. */
enum class ScreenView {
    HOME,
    MAP,
    WEATHER,
    DRAWER,
    NOTIFICATIONS,
    CONTROLS,
}

/** Active input target for the 5-way thumbstick. */
enum class FocusZone {
    RAIL,
    CONTENT,
}

/** Rendering mode for app icons inside App Drawer. */
enum class IconMode {
    MONOCHROME_RING,
    ICON_PACK,
    ORIGINAL_COLOR,
}

/** Category filter for the Notifications screen. */
enum class NotificationFilter {
    ALL,
    APPS,
    SYSTEM,
}

/** Adjustable audio stream on Controls row 1. */
enum class VolumeChannel {
    MEDIA,
    RING,
}

/** Device ringer modes cycled on Controls row 6. */
enum class SoundMode {
    SOUND,
    VIBRATE,
    SILENT,
}

/** Cardinal directions emitted by the 5-way thumbstick. */
enum class ThumbstickDirection {
    UP,
    DOWN,
    LEFT,
    RIGHT,
}

/** Configurable action bound to the left or right ArcDock ring. */
sealed interface DockAction {
    data class LaunchApp(
        val packageName: String,
        val activityName: String = "",
        val label: String,
    ) : DockAction

    data class OpenScreen(
        val screen: ScreenView,
    ) : DockAction
}

/** Pure domain summary of a dynamic Android app shortcut. */
data class AppShortcutItem(
    val id: String,
    val packageName: String,
    val shortLabel: String,
    val longLabel: String = shortLabel,
)

/** Pure domain representation of a launchable application entry. */
data class AppEntry(
    val packageName: String,
    val activityName: String = "",
    val label: String,
    val isSystemApp: Boolean = false,
    val shortcuts: List<AppShortcutItem> = emptyList(),
)

/** Active system or app notification surfaced by NotificationListenerService. */
data class NotificationItem(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val timestampMs: Long = 0L,
    val isSystem: Boolean = false,
    val isOngoing: Boolean = false,
)

/** Active MediaSession metadata and playback flag. */
data class MediaState(
    val title: String,
    val artist: String,
    val packageName: String = "",
    val isPlaying: Boolean = false,
)

/** Live hardware and network telemetry displayed on Home and TopStatusBar. */
data class DeviceStatus(
    val modelName: String = "",
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val networkSummary: String = "OFFLINE",
    val signalBars: Int = 0,
    val storageSummary: String = "--",
    val memorySummary: String = "--",
    val nextAlarm: String? = null,
    val expanded: Boolean = true,
)

/** Hourly forecast entry rendered in WeatherScreen's 5-hour strip. */
data class HourlyForecast(
    val timeLabel: String,
    val temperatureC: Double,
    val conditionCode: Int = 0,
    val conditionLabel: String = "",
)

/** Daily forecast entry rendered in WeatherScreen's 5-day outlook. */
data class DailyForecast(
    val dayLabel: String,
    val minTempC: Double,
    val maxTempC: Double,
    val conditionCode: Int = 0,
    val conditionLabel: String = "",
)

/** Weather snapshot decoded from Open-Meteo and cached in DataStore. */
data class WeatherSnapshot(
    val locationLabel: String = "",
    val temperatureC: Double = 0.0,
    val feelsLikeC: Double = 0.0,
    val highTempC: Double = 0.0,
    val lowTempC: Double = 0.0,
    val conditionCode: Int = 0,
    val conditionLabel: String = "CLEAR",
    val windKmh: Double = 0.0,
    val humidityPercent: Int = 0,
    val pressureHpa: Int = 1013,
    val uvIndex: Double = 0.0,
    val hourly: List<HourlyForecast> = emptyList(),
    val daily: List<DailyForecast> = emptyList(),
    val fetchedAtMillis: Long = 0L,
    val isStale: Boolean = false,
    val staleAgeLabel: String? = null,
)

/** Live quick-settings state and optional permission flags for ControlsScreen. */
data class ControlsState(
    val brightnessPercent: Int = 50,
    val autoBrightness: Boolean = false,
    val volumePercent: Int = 50,
    val volumeChannel: VolumeChannel = VolumeChannel.MEDIA,
    val internetSummary: String = "OFFLINE",
    val bluetoothSummary: String = "OFF",
    val flashlightOn: Boolean = false,
    val flashlightAvailable: Boolean = true,
    val dndEnabled: Boolean = false,
    val soundMode: SoundMode = SoundMode.SOUND,
    val autoRotate: Boolean = true,
    val writeSettingsPermissionMissing: Boolean = false,
    val dndPermissionMissing: Boolean = false,
    val bluetoothPermissionMissing: Boolean = false,
)

/** Persisted user preferences backed by Jetpack DataStore. */
data class LauncherSettings(
    val themeId: TerminalThemeId = TerminalThemeId.AMBER,
    val backdropScrim: Float = 0.72f,
    val notchContourEnabled: Boolean = true,
    val ambientWashEnabled: Boolean = true,
    val homeMapBackdrop: Boolean = false,
    val iconMode: IconMode = IconMode.MONOCHROME_RING,
    val iconPackPackage: String? = null,
    val iconPackMonochromeTint: Boolean = false,
    val leftDockAction: DockAction = DockAction.LaunchApp(packageName = "", activityName = "", label = "PHONE"),
    val rightDockAction: DockAction = DockAction.LaunchApp(packageName = "", activityName = "", label = "CAMERA"),
    val hiddenPackages: Set<String> = emptySet(),
    val useFahrenheit: Boolean = false,
    val manualWeatherCity: String = "",
)

/** Immutable top-level UI state consumed by LauncherShell and all center screens. */
data class LauncherUiState(
    val activeScreen: ScreenView = ScreenView.HOME,
    val railFocusIdx: Int = 0,
    val focusZone: FocusZone = FocusZone.RAIL,
    val sidebarsOpen: Boolean = true,
    val drawerFocusIdx: Int = 0,
    val drawerSearchQuery: String = "",
    val apps: List<AppEntry> = emptyList(),
    val filteredApps: List<AppEntry> = apps,
    val notifications: List<NotificationItem> = emptyList(),
    val notificationFocusIdx: Int = 0,
    val notificationFilter: NotificationFilter = NotificationFilter.ALL,
    val notificationAccessGranted: Boolean = true,
    val controlsFocusIdx: Int = 0,
    val controls: ControlsState = ControlsState(),
    val deviceStatus: DeviceStatus = DeviceStatus(),
    val media: MediaState? = null,
    val weather: WeatherSnapshot? = null,
    val mapZoomLevel: Float = 1.0f,
    val mapGridEnabled: Boolean = false,
    val homeMapBackdrop: Boolean = false,
    val locationPermissionGranted: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val settings: LauncherSettings = LauncherSettings(),
) {
    val filteredNotifications: List<NotificationItem>
        get() = when (notificationFilter) {
            NotificationFilter.ALL -> notifications
            NotificationFilter.APPS -> notifications.filter { !it.isSystem }
            NotificationFilter.SYSTEM -> notifications.filter { it.isSystem }
        }
}

/** User navigation and input events routed through ThumbstickReducer. */
sealed interface ThumbstickEvent {
    data class Move(val direction: ThumbstickDirection) : ThumbstickEvent
    data object Tap : ThumbstickEvent
    data object HoldToggleSidebars : ThumbstickEvent
    data object FocusLeftRail : ThumbstickEvent
    data class SelectScreen(val screen: ScreenView) : ThumbstickEvent
    data object Back : ThumbstickEvent
}

/** Side effects emitted by ThumbstickReducer for platform execution. */
sealed interface ThumbstickEffect {
    data object None : ThumbstickEffect
    data class LaunchApp(val app: AppEntry) : ThumbstickEffect
    data object OpenUrlOrMaps : ThumbstickEffect
    data class DismissNotification(val key: String) : ThumbstickEffect
    data object RefreshWeather : ThumbstickEffect
    data object ToggleMediaPlayPause : ThumbstickEffect
    data object MediaNext : ThumbstickEffect
    data object MediaPrevious : ThumbstickEffect
    data object ToggleDeviceCard : ThumbstickEffect
    data object RecenterMap : ThumbstickEffect
    data class AdjustBrightness(val percent: Int) : ThumbstickEffect
    data object ToggleAutoBrightness : ThumbstickEffect
    data class AdjustVolume(val percent: Int) : ThumbstickEffect
    data object CycleVolumeChannel : ThumbstickEffect
    data object OpenInternetPanel : ThumbstickEffect
    data object OpenBluetoothPanel : ThumbstickEffect
    data object ToggleFlashlight : ThumbstickEffect
    data object ToggleDnd : ThumbstickEffect
    data object CycleSoundMode : ThumbstickEffect
    data object ToggleAutoRotate : ThumbstickEffect
    data object HapticDetent : ThumbstickEffect
}

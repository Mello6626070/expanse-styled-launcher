package com.handterminal.launcher.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import com.handterminal.launcher.data.apps.IconPackInfo
import com.handterminal.launcher.data.map.LocationFix
import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.AppShortcutItem
import com.handterminal.launcher.domain.model.DockAction
import com.handterminal.launcher.domain.model.IconMode
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.NotificationFilter
import com.handterminal.launcher.domain.model.NotificationItem
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.domain.model.TerminalThemeId
import com.handterminal.launcher.domain.model.ThumbstickEvent
import com.handterminal.launcher.ui.screens.AppDrawerScreen
import com.handterminal.launcher.ui.screens.ControlsScreen
import com.handterminal.launcher.ui.screens.HomeScreen
import com.handterminal.launcher.ui.screens.MapScreen
import com.handterminal.launcher.ui.screens.NotificationsScreen
import com.handterminal.launcher.ui.screens.SettingsScreen
import com.handterminal.launcher.ui.screens.WeatherScreen

/** Callback bundle connecting center screen interactions to [LauncherViewModel] and [MainActivity]. */
data class LauncherCallbacks(
    val onEvent: (ThumbstickEvent) -> Unit = {},
    val onSearchQueryChange: (String) -> Unit = {},
    val onSearchFocusHandled: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onCloseSettings: () -> Unit = {},
    val onLaunchApp: (AppEntry) -> Unit = {},
    val onPinLeftDock: (AppEntry) -> Unit = {},
    val onPinRightDock: (AppEntry) -> Unit = {},
    val onLaunchShortcut: (AppShortcutItem) -> Unit = {},
    val onToggleHidePackage: (String) -> Unit = {},
    val onOpenAppInfo: (AppEntry) -> Unit = {},
    val onUninstallApp: (AppEntry) -> Unit = {},
    val onToggleDeviceCard: () -> Unit = {},
    val onDismissNotification: (String) -> Unit = {},
    val onClearAllNotifications: () -> Unit = {},
    val onOpenNotification: (NotificationItem) -> Unit = {},
    val onSelectNotificationFilter: (NotificationFilter) -> Unit = {},
    val onMediaPrevious: () -> Unit = {},
    val onMediaPlayPause: () -> Unit = {},
    val onMediaNext: () -> Unit = {},
    val onSwipeUpOpenDrawer: () -> Unit = {},
    val onSwipeDownNotifications: () -> Unit = {},
    val onDoubleTapLockScreen: () -> Unit = {},
    val onRefreshWeather: () -> Unit = {},
    val onApplyManualCity: (String) -> Unit = {},
    val onMapZoomIn: () -> Unit = {},
    val onMapZoomOut: () -> Unit = {},
    val onToggleMapGrid: () -> Unit = {},
    val onRecenterMap: () -> Unit = {},
    val onOpenInMaps: (Double, Double) -> Unit = { _, _ -> },
    val onBrightnessChange: (Int) -> Unit = {},
    val onToggleAutoBrightness: () -> Unit = {},
    val onVolumeChange: (Int) -> Unit = {},
    val onCycleVolumeChannel: () -> Unit = {},
    val onOpenInternetPanel: () -> Unit = {},
    val onOpenBluetoothPanel: () -> Unit = {},
    val onToggleFlashlight: () -> Unit = {},
    val onToggleDnd: () -> Unit = {},
    val onCycleSoundMode: () -> Unit = {},
    val onToggleAutoRotate: () -> Unit = {},
    val onSelectTheme: (TerminalThemeId) -> Unit = {},
    val onBackdropScrimChange: (Float) -> Unit = {},
    val onToggleNotchContour: (Boolean) -> Unit = {},
    val onToggleAmbientWash: (Boolean) -> Unit = {},
    val onToggleHomeMapBackdrop: (Boolean) -> Unit = {},
    val onSelectIconMode: (IconMode) -> Unit = {},
    val onSelectIconPack: (String?) -> Unit = {},
    val onToggleIconPackMonoTint: (Boolean) -> Unit = {},
    val onSetLeftDockAction: (DockAction) -> Unit = {},
    val onSetRightDockAction: (DockAction) -> Unit = {},
    val onSetUseFahrenheit: (Boolean) -> Unit = {},
    val onRequestNotificationAccess: () -> Unit = {},
    val onRequestWriteSettings: () -> Unit = {},
    val onRequestDndAccess: () -> Unit = {},
    val onRequestBluetoothAccess: () -> Unit = {},
    val onRequestLocationAccess: () -> Unit = {},
    val onRequestAccessibilityAccess: () -> Unit = {},
    val onOpenDefaultLauncher: () -> Unit = {},
    val getCachedIcon: (AppEntry) -> ImageBitmap? = { null },
    val loadIcon: suspend (AppEntry) -> ImageBitmap? = { null },
)

/** Routes the center viewport slot to [SettingsScreen] or the active [ScreenView]. */
@Composable
fun CenterScreenHost(
    uiState: LauncherUiState,
    clockText: String,
    dateText: String,
    settingsOpen: Boolean,
    installedIconPacks: List<IconPackInfo>,
    locationFix: LocationFix?,
    recenterNonce: Int,
    requestSearchFocus: Boolean,
    isWaveformPaused: Boolean,
    callbacks: LauncherCallbacks,
    modifier: Modifier = Modifier,
) {
    if (settingsOpen) {
        SettingsScreen(
            uiState = uiState,
            installedIconPacks = installedIconPacks,
            onClose = callbacks.onCloseSettings,
            onSelectTheme = callbacks.onSelectTheme,
            onBackdropScrimChange = callbacks.onBackdropScrimChange,
            onToggleNotchContour = callbacks.onToggleNotchContour,
            onToggleAmbientWash = callbacks.onToggleAmbientWash,
            onToggleHomeMapBackdrop = callbacks.onToggleHomeMapBackdrop,
            onSelectIconMode = callbacks.onSelectIconMode,
            onSelectIconPack = callbacks.onSelectIconPack,
            onToggleIconPackMonoTint = callbacks.onToggleIconPackMonoTint,
            onSetLeftDockAction = callbacks.onSetLeftDockAction,
            onSetRightDockAction = callbacks.onSetRightDockAction,
            onUnhidePackage = callbacks.onToggleHidePackage,
            onSetUseFahrenheit = callbacks.onSetUseFahrenheit,
            onSetManualWeatherCity = callbacks.onApplyManualCity,
            onRequestNotificationAccess = callbacks.onRequestNotificationAccess,
            onRequestDndAccess = callbacks.onRequestDndAccess,
            onRequestWriteSettings = callbacks.onRequestWriteSettings,
            onRequestBluetoothAccess = callbacks.onRequestBluetoothAccess,
            onRequestLocationAccess = callbacks.onRequestLocationAccess,
            onRequestAccessibilityAccess = callbacks.onRequestAccessibilityAccess,
            onOpenDefaultLauncher = callbacks.onOpenDefaultLauncher,
            modifier = modifier,
        )
        return
    }

    when (uiState.activeScreen) {
        ScreenView.HOME -> HomeScreen(
            uiState = uiState,
            clockText = clockText,
            dateText = dateText,
            isWaveformPaused = isWaveformPaused,
            onToggleDeviceCard = callbacks.onToggleDeviceCard,
            onExpandNotifications = { callbacks.onEvent(ThumbstickEvent.SelectScreen(ScreenView.NOTIFICATIONS)) },
            onDismissNotification = callbacks.onDismissNotification,
            onOpenNotification = callbacks.onOpenNotification,
            onRequestNotificationAccess = callbacks.onRequestNotificationAccess,
            onMediaPrevious = callbacks.onMediaPrevious,
            onMediaPlayPause = callbacks.onMediaPlayPause,
            onMediaNext = callbacks.onMediaNext,
            onSwipeUpOpenDrawer = callbacks.onSwipeUpOpenDrawer,
            onSwipeDownNotifications = callbacks.onSwipeDownNotifications,
            onDoubleTapLockScreen = callbacks.onDoubleTapLockScreen,
            modifier = modifier,
        )

        ScreenView.MAP -> MapScreen(
            uiState = uiState,
            locationFix = locationFix,
            recenterNonce = recenterNonce,
            onZoomIn = callbacks.onMapZoomIn,
            onZoomOut = callbacks.onMapZoomOut,
            onToggleGrid = callbacks.onToggleMapGrid,
            onRecenter = callbacks.onRecenterMap,
            onOpenInMaps = callbacks.onOpenInMaps,
            onRequestLocationAccess = callbacks.onRequestLocationAccess,
            modifier = modifier,
        )

        ScreenView.WEATHER -> WeatherScreen(
            uiState = uiState,
            onRefresh = callbacks.onRefreshWeather,
            onApplyManualCity = callbacks.onApplyManualCity,
            onRequestLocationAccess = callbacks.onRequestLocationAccess,
            modifier = modifier,
        )

        ScreenView.DRAWER -> AppDrawerScreen(
            uiState = uiState,
            onSearchQueryChange = callbacks.onSearchQueryChange,
            onNavigateHome = { callbacks.onEvent(ThumbstickEvent.SelectScreen(ScreenView.HOME)) },
            onOpenSettings = callbacks.onOpenSettings,
            onLaunchApp = callbacks.onLaunchApp,
            onPinLeftDock = callbacks.onPinLeftDock,
            onPinRightDock = callbacks.onPinRightDock,
            onLaunchShortcut = callbacks.onLaunchShortcut,
            onToggleHideApp = { app -> callbacks.onToggleHidePackage(app.packageName) },
            onOpenAppInfo = callbacks.onOpenAppInfo,
            onUninstallApp = callbacks.onUninstallApp,
            requestSearchFocus = requestSearchFocus,
            onSearchFocusHandled = callbacks.onSearchFocusHandled,
            getCachedIcon = callbacks.getCachedIcon,
            loadIcon = callbacks.loadIcon,
            modifier = modifier,
        )

        ScreenView.NOTIFICATIONS -> NotificationsScreen(
            uiState = uiState,
            onSelectFilter = callbacks.onSelectNotificationFilter,
            onDismissNotification = callbacks.onDismissNotification,
            onClearAllNotifications = callbacks.onClearAllNotifications,
            onOpenNotification = callbacks.onOpenNotification,
            onRequestNotificationAccess = callbacks.onRequestNotificationAccess,
            modifier = modifier,
        )

        ScreenView.CONTROLS -> ControlsScreen(
            uiState = uiState,
            onBrightnessChange = callbacks.onBrightnessChange,
            onToggleAutoBrightness = callbacks.onToggleAutoBrightness,
            onVolumeChange = callbacks.onVolumeChange,
            onCycleVolumeChannel = callbacks.onCycleVolumeChannel,
            onOpenInternetPanel = callbacks.onOpenInternetPanel,
            onOpenBluetoothPanel = callbacks.onOpenBluetoothPanel,
            onToggleFlashlight = callbacks.onToggleFlashlight,
            onToggleDnd = callbacks.onToggleDnd,
            onCycleSoundMode = callbacks.onCycleSoundMode,
            onToggleAutoRotate = callbacks.onToggleAutoRotate,
            onRequestWriteSettings = callbacks.onRequestWriteSettings,
            onRequestDndAccess = callbacks.onRequestDndAccess,
            onRequestBluetoothAccess = callbacks.onRequestBluetoothAccess,
            modifier = modifier,
        )
    }
}

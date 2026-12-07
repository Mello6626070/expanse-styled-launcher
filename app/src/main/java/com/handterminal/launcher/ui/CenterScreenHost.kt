package com.handterminal.launcher.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import com.handterminal.launcher.data.apps.IconPackInfo
import com.handterminal.launcher.data.map.LocationFix
import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.AppShortcutItem
import com.handterminal.launcher.domain.model.CategoryModule
import com.handterminal.launcher.domain.model.DefaultCategories
import com.handterminal.launcher.domain.model.DockAction
import com.handterminal.launcher.domain.model.IconMode
import com.handterminal.launcher.domain.model.LauncherTool
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.NotificationFilter
import com.handterminal.launcher.domain.model.NotificationItem
import com.handterminal.launcher.domain.model.ThumbstickEvent
import com.handterminal.launcher.ui.screens.AppDrawerScreen
import com.handterminal.launcher.ui.screens.CategoryEditorScreen
import com.handterminal.launcher.ui.screens.CategoryWorkspaceScreen
import com.handterminal.launcher.ui.screens.ControlsScreen
import com.handterminal.launcher.ui.screens.NavScreen
import com.handterminal.launcher.ui.screens.NotificationsScreen
import com.handterminal.launcher.ui.screens.SettingsScreen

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
    val onReplyNotification: (String, String) -> Boolean = { _, _ -> true },
    val onSelectNotificationFilter: (NotificationFilter) -> Unit = {},
    val onMediaPrevious: () -> Unit = {},
    val onMediaPlayPause: () -> Unit = {},
    val onMediaNext: () -> Unit = {},
    val onSwipeUpOpenDrawer: () -> Unit = {},
    val onOpenNotificationsTool: () -> Unit = {},
    val onOpenCategoryEditorTool: () -> Unit = {},
    val onSaveCategories: (List<com.handterminal.launcher.domain.model.LauncherCategory>) -> Unit = {},
    val onSetAppCategories: (String, Set<String>) -> Unit = { _, _ -> },
    val onUpdateScratchpad: (String) -> Unit = {},
    val onAddBookmark: (String, String) -> Unit = { _, _ -> },
    val onRemoveBookmark: (String) -> Unit = {},
    val onOpenWebQuery: (String) -> Unit = {},
    val onToggleFocusTimer: () -> Unit = {},
    val onResetFocusTimer: () -> Unit = {},
    val onSetFocusTimerMinutes: (Int) -> Unit = {},
    val onDoubleTapLockScreen: () -> Unit = {},
    val onRefreshWeather: () -> Unit = {},
    val onApplyManualCity: (String) -> Unit = {},
    val onResetManualCity: () -> Unit = {},
    val onToggleWindLayer: () -> Unit = {},
    val onToggleWeatherDrawer: () -> Unit = {},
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
    val onCycleScreenTimeout: () -> Unit = {},
    val onOpenLocationSettings: () -> Unit = {},
    val onOpenBatterySaverSettings: () -> Unit = {},
    val onOpenAirplaneSettings: () -> Unit = {},
    val onOpenHotspotSettings: () -> Unit = {},
    val onOpenDisplaySettings: () -> Unit = {},
    val onOpenSystemSettings: () -> Unit = {},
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
    val onSetLockScreenEnabled: (Boolean) -> Unit = {},
    val onRequestOverlayAccess: () -> Unit = {},
    val onOpenDreamSettings: () -> Unit = {},
    val onPreviewLockScreen: () -> Unit = {},
    val onRequestNotificationAccess: () -> Unit = {},
    val onRequestWriteSettings: () -> Unit = {},
    val onRequestDndAccess: () -> Unit = {},
    val onRequestBluetoothAccess: () -> Unit = {},
    val onRequestLocationAccess: () -> Unit = {},
    val onRequestAccessibilityAccess: () -> Unit = {},
    val onRequestAudioVisualizerAccess: () -> Unit = {},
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
    overlayAccessGranted: Boolean = false,
) {
    if (settingsOpen) {
        SettingsScreen(
            uiState = uiState,
            installedIconPacks = installedIconPacks,
            onClose = callbacks.onCloseSettings,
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
            overlayAccessGranted = overlayAccessGranted,
            onSetLockScreenEnabled = callbacks.onSetLockScreenEnabled,
            onRequestOverlayAccess = callbacks.onRequestOverlayAccess,
            onOpenDreamSettings = callbacks.onOpenDreamSettings,
            onPreviewLockScreen = callbacks.onPreviewLockScreen,
            modifier = modifier,
        )
        return
    }

    val activeCategory = uiState.settings.categories.firstOrNull { it.id == uiState.activeCategoryId }
        ?: uiState.settings.categories.firstOrNull()
        ?: DefaultCategories.defaults().first()

    when (uiState.activeToolOverlay) {
        LauncherTool.ALL_APPS -> AppDrawerScreen(
            uiState = uiState,
            onSearchQueryChange = callbacks.onSearchQueryChange,
            onNavigateHome = { callbacks.onEvent(ThumbstickEvent.CloseTool) },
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
            onSetAppCategories = callbacks.onSetAppCategories,
            getCachedIcon = callbacks.getCachedIcon,
            loadIcon = callbacks.loadIcon,
            modifier = modifier,
        )

        LauncherTool.NOTIFICATIONS -> NotificationsScreen(
            uiState = uiState,
            onSelectFilter = callbacks.onSelectNotificationFilter,
            onDismissNotification = callbacks.onDismissNotification,
            onClearAllNotifications = callbacks.onClearAllNotifications,
            onOpenNotification = callbacks.onOpenNotification,
            onReplyNotification = callbacks.onReplyNotification,
            onRequestNotificationAccess = callbacks.onRequestNotificationAccess,
            modifier = modifier,
        )

        LauncherTool.CONTROLS -> ControlsScreen(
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
            onCycleScreenTimeout = callbacks.onCycleScreenTimeout,
            onOpenLocationSettings = callbacks.onOpenLocationSettings,
            onOpenBatterySaverSettings = callbacks.onOpenBatterySaverSettings,
            onOpenAirplaneSettings = callbacks.onOpenAirplaneSettings,
            onOpenHotspotSettings = callbacks.onOpenHotspotSettings,
            onOpenDisplaySettings = callbacks.onOpenDisplaySettings,
            onOpenSystemSettings = callbacks.onOpenSystemSettings,
            onRequestWriteSettings = callbacks.onRequestWriteSettings,
            onRequestDndAccess = callbacks.onRequestDndAccess,
            onRequestBluetoothAccess = callbacks.onRequestBluetoothAccess,
            modifier = modifier,
        )

        LauncherTool.SETTINGS -> SettingsScreen(
            uiState = uiState,
            installedIconPacks = installedIconPacks,
            onClose = { callbacks.onEvent(ThumbstickEvent.CloseTool) },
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
            overlayAccessGranted = overlayAccessGranted,
            onSetLockScreenEnabled = callbacks.onSetLockScreenEnabled,
            onRequestOverlayAccess = callbacks.onRequestOverlayAccess,
            onOpenDreamSettings = callbacks.onOpenDreamSettings,
            onPreviewLockScreen = callbacks.onPreviewLockScreen,
            modifier = modifier,
        )

        LauncherTool.CATEGORY_EDITOR -> CategoryEditorScreen(
            categories = uiState.settings.categories,
            onSaveCategories = callbacks.onSaveCategories,
            onClose = { callbacks.onEvent(ThumbstickEvent.CloseTool) },
            modifier = modifier,
        )

        LauncherTool.FOCUS_TIMER,
        LauncherTool.SCRATCHPAD,
        LauncherTool.WEB_SEARCH,
        LauncherTool.STORAGE_VIEW,
        -> {
            val inlineModule = when (uiState.activeToolOverlay) {
                LauncherTool.FOCUS_TIMER -> CategoryModule.FOCUS_TIMER
                LauncherTool.SCRATCHPAD -> CategoryModule.SCRATCHPAD
                LauncherTool.WEB_SEARCH -> CategoryModule.WEB_SEARCH_BOOKMARKS
                LauncherTool.STORAGE_VIEW -> CategoryModule.STORAGE_SUMMARY
                else -> CategoryModule.CATEGORY_APPS
            }
            CategoryWorkspaceScreen(
                category = activeCategory.copy(
                    label = uiState.activeToolOverlay.name.replace('_', ' '),
                    modules = listOf(inlineModule),
                ),
                uiState = uiState,
                clockText = clockText,
                dateText = dateText,
                onToggleDeviceCard = callbacks.onToggleDeviceCard,
                onExpandNotifications = callbacks.onOpenNotificationsTool,
                onDismissNotification = callbacks.onDismissNotification,
                onOpenNotification = callbacks.onOpenNotification,
                onReplyNotification = callbacks.onReplyNotification,
                onRequestNotificationAccess = callbacks.onRequestNotificationAccess,
                onRequestAudioVisualizerAccess = callbacks.onRequestAudioVisualizerAccess,
                onMediaPrevious = callbacks.onMediaPrevious,
                onMediaPlayPause = callbacks.onMediaPlayPause,
                onMediaNext = callbacks.onMediaNext,
                onVolumeChange = callbacks.onVolumeChange,
                onToggleFocusTimer = callbacks.onToggleFocusTimer,
                onResetFocusTimer = callbacks.onResetFocusTimer,
                onSetFocusTimerMinutes = callbacks.onSetFocusTimerMinutes,
                onUpdateScratchpad = callbacks.onUpdateScratchpad,
                onOpenWebQuery = callbacks.onOpenWebQuery,
                onAddBookmark = callbacks.onAddBookmark,
                onRemoveBookmark = callbacks.onRemoveBookmark,
                onOpenTool = { callbacks.onEvent(ThumbstickEvent.OpenTool(it)) },
                onLaunchApp = callbacks.onLaunchApp,
                onSetAppCategories = callbacks.onSetAppCategories,
                getCachedIcon = callbacks.getCachedIcon,
                loadIcon = callbacks.loadIcon,
                modifier = modifier,
            )
        }

        LauncherTool.NAV_MAP -> NavScreen(
            uiState = uiState,
            locationFix = locationFix,
            recenterNonce = recenterNonce,
            isWaveformPaused = isWaveformPaused,
            onToggleGrid = callbacks.onToggleMapGrid,
            onToggleWindLayer = callbacks.onToggleWindLayer,
            onToggleWeatherDrawer = callbacks.onToggleWeatherDrawer,
            onRecenter = callbacks.onRecenterMap,
            onRefreshWeather = callbacks.onRefreshWeather,
            onApplyManualCity = callbacks.onApplyManualCity,
            onResetManualCity = callbacks.onResetManualCity,
            onOpenInMaps = callbacks.onOpenInMaps,
            onRequestLocationAccess = callbacks.onRequestLocationAccess,
            modifier = modifier,
        )

        LauncherTool.WEATHER_DRAWER,
        null,
        -> {
            if (CategoryModule.NAV_MAP in activeCategory.modules) {
                NavScreen(
                    uiState = uiState,
                    locationFix = locationFix,
                    recenterNonce = recenterNonce,
                    isWaveformPaused = isWaveformPaused,
                    onToggleGrid = callbacks.onToggleMapGrid,
                    onToggleWindLayer = callbacks.onToggleWindLayer,
                    onToggleWeatherDrawer = callbacks.onToggleWeatherDrawer,
                    onRecenter = callbacks.onRecenterMap,
                    onRefreshWeather = callbacks.onRefreshWeather,
                    onApplyManualCity = callbacks.onApplyManualCity,
                    onResetManualCity = callbacks.onResetManualCity,
                    onOpenInMaps = callbacks.onOpenInMaps,
                    onRequestLocationAccess = callbacks.onRequestLocationAccess,
                    modifier = modifier,
                )
            } else if (CategoryModule.ALL_APPS in activeCategory.modules) {
                AppDrawerScreen(
                    uiState = uiState,
                    onSearchQueryChange = callbacks.onSearchQueryChange,
                    onNavigateHome = { callbacks.onEvent(ThumbstickEvent.CloseTool) },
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
                    onSetAppCategories = callbacks.onSetAppCategories,
                    showBackButton = false,
                    getCachedIcon = callbacks.getCachedIcon,
                    loadIcon = callbacks.loadIcon,
                    modifier = modifier,
                )
            } else {
                CategoryWorkspaceScreen(
                    category = activeCategory,
                    uiState = uiState,
                    clockText = clockText,
                    dateText = dateText,
                    onToggleDeviceCard = callbacks.onToggleDeviceCard,
                    onExpandNotifications = callbacks.onOpenNotificationsTool,
                    onDismissNotification = callbacks.onDismissNotification,
                    onOpenNotification = callbacks.onOpenNotification,
                    onReplyNotification = callbacks.onReplyNotification,
                    onRequestNotificationAccess = callbacks.onRequestNotificationAccess,
                    onRequestAudioVisualizerAccess = callbacks.onRequestAudioVisualizerAccess,
                    onMediaPrevious = callbacks.onMediaPrevious,
                    onMediaPlayPause = callbacks.onMediaPlayPause,
                    onMediaNext = callbacks.onMediaNext,
                    onVolumeChange = callbacks.onVolumeChange,
                    onToggleFocusTimer = callbacks.onToggleFocusTimer,
                    onResetFocusTimer = callbacks.onResetFocusTimer,
                    onSetFocusTimerMinutes = callbacks.onSetFocusTimerMinutes,
                    onUpdateScratchpad = callbacks.onUpdateScratchpad,
                    onOpenWebQuery = callbacks.onOpenWebQuery,
                    onAddBookmark = callbacks.onAddBookmark,
                    onRemoveBookmark = callbacks.onRemoveBookmark,
                    onOpenTool = { callbacks.onEvent(ThumbstickEvent.OpenTool(it)) },
                    onLaunchApp = callbacks.onLaunchApp,
                    onSetAppCategories = callbacks.onSetAppCategories,
                    getCachedIcon = callbacks.getCachedIcon,
                    loadIcon = callbacks.loadIcon,
                    isWaveformPaused = isWaveformPaused,
                    locationFix = locationFix,
                    onOpenInMaps = callbacks.onOpenInMaps,
                    modifier = modifier,
                )
            }
        }
    }
}

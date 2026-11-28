package com.handterminal.launcher.ui

import android.app.Application
import android.content.Intent
import android.provider.MediaStore
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.handterminal.launcher.data.apps.AppRepository
import com.handterminal.launcher.data.apps.IconPackInfo
import com.handterminal.launcher.data.apps.IconPackParser
import com.handterminal.launcher.data.apps.IconProcessor
import com.handterminal.launcher.data.comms.NotificationBridge
import com.handterminal.launcher.data.map.LocationFix
import com.handterminal.launcher.data.map.LocationProvider
import com.handterminal.launcher.data.map.MapStyleConfig
import com.handterminal.launcher.data.prefs.SettingsStore
import com.handterminal.launcher.data.system.QuickToggleController
import com.handterminal.launcher.data.system.TerminalAccessibilityService
import com.handterminal.launcher.data.telemetry.DeviceStatusMonitor
import com.handterminal.launcher.data.weather.WeatherRepository
import com.handterminal.launcher.domain.ThumbstickReducer
import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.AppShortcutItem
import com.handterminal.launcher.domain.model.ControlsState
import com.handterminal.launcher.domain.model.DeviceStatus
import com.handterminal.launcher.domain.model.DockAction
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.IconMode
import com.handterminal.launcher.domain.model.LauncherSettings
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.MediaState
import com.handterminal.launcher.domain.model.NotificationFilter
import com.handterminal.launcher.domain.model.NotificationItem
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.domain.model.TerminalThemeId
import com.handterminal.launcher.domain.model.ThumbstickDirection
import com.handterminal.launcher.domain.model.ThumbstickEffect
import com.handterminal.launcher.domain.model.ThumbstickEvent
import com.handterminal.launcher.domain.model.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Coordinates launcher repositories, thumbstick state reduction, side-effect execution,
 * permission status sampling, and foreground/background lifecycle transitions.
 */
class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    val settingsStore = SettingsStore(appContext)
    val appRepository = AppRepository(appContext)
    val iconProcessor = IconProcessor(appContext)
    val deviceStatusMonitor = DeviceStatusMonitor(appContext)
    val weatherRepository = WeatherRepository(settingsStore)
    val locationProvider = LocationProvider(appContext)
    val quickToggleController = QuickToggleController(appContext)

    private val navState = MutableStateFlow(LauncherUiState())
    private val notificationGranted = MutableStateFlow(
        NotificationBridge.isNotificationAccessGranted(appContext),
    )
    private val locationGranted = MutableStateFlow(locationProvider.hasLocationPermission())
    private val accessibilityGranted = MutableStateFlow(
        TerminalAccessibilityService.isEnabled(appContext),
    )

    private val _settingsOpen = MutableStateFlow(false)
    val settingsOpen: StateFlow<Boolean> = _settingsOpen.asStateFlow()

    private val _installedIconPacks = MutableStateFlow<List<IconPackInfo>>(emptyList())
    val installedIconPacks: StateFlow<List<IconPackInfo>> = _installedIconPacks.asStateFlow()

    private val _locationFix = MutableStateFlow<LocationFix?>(null)
    val locationFix: StateFlow<LocationFix?> = _locationFix.asStateFlow()

    private val _recenterNonce = MutableStateFlow(0)
    val recenterNonce: StateFlow<Int> = _recenterNonce.asStateFlow()

    private val _requestSearchFocus = MutableStateFlow(false)
    val requestSearchFocus: StateFlow<Boolean> = _requestSearchFocus.asStateFlow()

    private val _isForeground = MutableStateFlow(true)
    val isForeground: StateFlow<Boolean> = _isForeground.asStateFlow()

    private val systemFlow = combine(
        deviceStatusMonitor.deviceStatus,
        NotificationBridge.notifications,
        NotificationBridge.mediaState,
        quickToggleController.controlsState,
        weatherRepository.weather,
    ) { device, notifications, media, controls, weather ->
        SystemBundle(device, notifications, media, controls, weather)
    }

    private val permissionAndConfigFlow = combine(
        settingsStore.settings,
        appRepository.apps,
        notificationGranted,
        locationGranted,
        combine(
            accessibilityGranted,
            TerminalAccessibilityService.connected,
        ) { enabled, connected -> enabled || connected },
    ) { settings, apps, notifOk, locOk, a11yOk ->
        ConfigBundle(settings, apps, notifOk, locOk, a11yOk)
    }

    /** Single immutable UI state collected by [MainActivity] with lifecycle awareness. */
    val uiState: StateFlow<LauncherUiState> = combine(
        navState,
        systemFlow,
        permissionAndConfigFlow,
    ) { nav, sys, cfg ->
        val filtered = AppRepository.filterApps(
            apps = cfg.apps,
            hiddenPackages = cfg.settings.hiddenPackages,
            query = nav.drawerSearchQuery,
        )
        val clampedDrawerIdx = if (filtered.isEmpty()) {
            0
        } else {
            nav.drawerFocusIdx.coerceIn(0, filtered.lastIndex)
        }
        val filteredNotifs = when (nav.notificationFilter) {
            NotificationFilter.ALL -> sys.notifications
            NotificationFilter.APPS -> sys.notifications.filter { !it.isSystem }
            NotificationFilter.SYSTEM -> sys.notifications.filter { it.isSystem }
        }
        val clampedNotifIdx = if (filteredNotifs.isEmpty()) {
            0
        } else {
            nav.notificationFocusIdx.coerceIn(0, filteredNotifs.lastIndex)
        }
        nav.copy(
            drawerFocusIdx = clampedDrawerIdx,
            apps = cfg.apps,
            filteredApps = filtered,
            notifications = sys.notifications,
            notificationFocusIdx = clampedNotifIdx,
            notificationAccessGranted = cfg.notifOk,
            controls = sys.controls,
            deviceStatus = sys.device.copy(expanded = nav.deviceStatus.expanded),
            media = sys.media,
            weather = sys.weather,
            homeMapBackdrop = cfg.settings.homeMapBackdrop,
            locationPermissionGranted = cfg.locOk,
            accessibilityEnabled = cfg.a11yOk,
            settings = cfg.settings,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = LauncherUiState(),
    )

    init {
        appRepository.start()
        viewModelScope.launch {
            weatherRepository.loadInitialCache()
            refreshLocationAndWeather(forceWeather = false)
        }
        viewModelScope.launch(Dispatchers.Default) {
            _installedIconPacks.value = IconPackParser.discoverIconPacks(appContext.packageManager)
        }
    }

    /** Resumes live hardware telemetry and refreshes permissions when Activity starts. */
    fun onForegroundStart() {
        _isForeground.value = true
        deviceStatusMonitor.start()
        quickToggleController.start()
        refreshPermissions()
        viewModelScope.launch {
            refreshLocationAndWeather(forceWeather = false)
        }
    }

    /** Pauses hardware polling and waveform animation when Activity reaches `ON_STOP`. */
    fun onBackgroundStop() {
        _isForeground.value = false
        deviceStatusMonitor.stop()
        quickToggleController.stop()
    }

    /** Re-samples optional permission flags after returning from system settings or runtime dialogs. */
    fun refreshPermissions() {
        notificationGranted.value = NotificationBridge.isNotificationAccessGranted(appContext)
        locationGranted.value = locationProvider.hasLocationPermission()
        accessibilityGranted.value = TerminalAccessibilityService.isEnabled(appContext)
        quickToggleController.refresh()
    }

    /** Routes a [ThumbstickEvent] through [ThumbstickReducer] and runs emitted side effects. */
    fun dispatch(event: ThumbstickEvent) {
        if (_settingsOpen.value) {
            if (event == ThumbstickEvent.Back) {
                _settingsOpen.value = false
            }
            return
        }
        val currentSnapshot = uiState.value
        val (nextState, effects) = ThumbstickReducer.reduce(currentSnapshot, event)
        navState.update {
            it.copy(
                activeScreen = nextState.activeScreen,
                railFocusIdx = nextState.railFocusIdx,
                focusZone = nextState.focusZone,
                sidebarsOpen = nextState.sidebarsOpen,
                drawerFocusIdx = nextState.drawerFocusIdx,
                notificationFocusIdx = nextState.notificationFocusIdx,
                notificationFilter = nextState.notificationFilter,
                controlsFocusIdx = nextState.controlsFocusIdx,
                deviceStatus = it.deviceStatus.copy(expanded = nextState.deviceStatus.expanded),
                mapZoomLevel = nextState.mapZoomLevel,
                mapGridEnabled = nextState.mapGridEnabled,
            )
        }
        effects.forEach(::handleEffect)
        if (nextState.activeScreen == ScreenView.MAP && _locationFix.value == null) {
            onRecenterMap()
        }
    }

    /** Handles Android Back gesture: closes Settings first, otherwise routes to [ThumbstickEvent.Back]. */
    fun onBackPressed() {
        if (_settingsOpen.value) {
            _settingsOpen.value = false
            return
        }
        dispatch(ThumbstickEvent.Back)
    }

    fun onSearchQueryChange(query: String) {
        navState.update { it.copy(drawerSearchQuery = query, drawerFocusIdx = 0) }
    }

    fun onSearchFocusHandled() {
        _requestSearchFocus.value = false
    }

    fun onOpenSettings() {
        viewModelScope.launch(Dispatchers.Default) {
            _installedIconPacks.value = IconPackParser.discoverIconPacks(appContext.packageManager)
        }
        refreshPermissions()
        _settingsOpen.value = true
    }

    fun onCloseSettings() {
        _settingsOpen.value = false
    }

    fun onLaunchApp(app: AppEntry) {
        appRepository.launchApp(app)
    }

    fun onLaunchShortcut(shortcut: AppShortcutItem) {
        appRepository.launchShortcut(shortcut)
    }

    fun onOpenAppInfo(app: AppEntry) {
        appRepository.openAppInfo(app.packageName)
    }

    fun onUninstallApp(app: AppEntry) {
        appRepository.uninstallApp(app.packageName)
    }

    fun onPinLeftDock(app: AppEntry) {
        viewModelScope.launch {
            settingsStore.setLeftDockAction(
                DockAction.LaunchApp(
                    packageName = app.packageName,
                    activityName = app.activityName,
                    label = app.label.uppercase(),
                ),
            )
        }
    }

    fun onPinRightDock(app: AppEntry) {
        viewModelScope.launch {
            settingsStore.setRightDockAction(
                DockAction.LaunchApp(
                    packageName = app.packageName,
                    activityName = app.activityName,
                    label = app.label.uppercase(),
                ),
            )
        }
    }

    fun onToggleHidePackage(packageName: String) {
        viewModelScope.launch { settingsStore.toggleHiddenPackage(packageName) }
    }

    fun onLeftDockClick() {
        executeDockAction(uiState.value.settings.leftDockAction, defaultKind = "PHONE")
    }

    fun onRightDockClick() {
        executeDockAction(uiState.value.settings.rightDockAction, defaultKind = "CAMERA")
    }

    fun onToggleWeatherTicker() {
        val target = if (uiState.value.activeScreen == ScreenView.WEATHER) {
            ScreenView.HOME
        } else {
            ScreenView.WEATHER
        }
        dispatch(ThumbstickEvent.SelectScreen(target))
    }

    fun onSwipeUpOpenDrawer() {
        dispatch(ThumbstickEvent.SelectScreen(ScreenView.DRAWER))
        navState.update { it.copy(focusZone = FocusZone.CONTENT) }
        _requestSearchFocus.value = true
    }

    fun onSwipeDownNotifications() {
        if (!TerminalAccessibilityService.expandNotifications()) {
            dispatch(ThumbstickEvent.SelectScreen(ScreenView.NOTIFICATIONS))
        }
    }

    fun onDoubleTapLockScreen() {
        TerminalAccessibilityService.lockScreen()
    }

    fun onToggleDeviceCard() {
        navState.update {
            it.copy(deviceStatus = it.deviceStatus.copy(expanded = !it.deviceStatus.expanded))
        }
    }

    fun onSelectNotificationFilter(filter: NotificationFilter) {
        navState.update { it.copy(notificationFilter = filter, notificationFocusIdx = 0) }
    }

    fun onDismissNotification(key: String) {
        NotificationBridge.dismissNotification(key)
    }

    fun onClearAllNotifications() {
        NotificationBridge.clearAllNotifications()
    }

    fun onOpenNotification(item: NotificationItem) {
        NotificationBridge.openNotification(item.key)
    }

    fun onMediaPrevious() = NotificationBridge.mediaPrevious()

    fun onMediaPlayPause() = NotificationBridge.toggleMediaPlayPause()

    fun onMediaNext() = NotificationBridge.mediaNext()

    fun onRefreshWeather(force: Boolean = true) {
        viewModelScope.launch {
            refreshLocationAndWeather(forceWeather = force)
        }
    }

    fun onApplyManualCity(city: String) {
        viewModelScope.launch {
            settingsStore.setManualWeatherCity(city)
            refreshLocationAndWeather(forceWeather = true, cityOverride = city)
        }
    }

    fun onMapZoomStep(delta: Float) {
        navState.update {
            it.copy(mapZoomLevel = (it.mapZoomLevel + delta).coerceIn(0.7f, 2.4f))
        }
    }

    fun onToggleMapGrid() {
        navState.update { it.copy(mapGridEnabled = !it.mapGridEnabled) }
    }

    fun onRecenterMap() {
        _recenterNonce.update { it + 1 }
        viewModelScope.launch {
            locationGranted.value = locationProvider.hasLocationPermission()
            if (!locationGranted.value) return@launch
            locationProvider.getLastKnownFix()?.let { _locationFix.value = it }
            locationProvider.getFreshFix()?.let { _locationFix.value = it }
        }
    }

    fun onOpenInMaps(lat: Double, lon: Double) {
        MapStyleConfig.openInExternalMaps(appContext, lat, lon)
    }

    fun onSelectTheme(themeId: TerminalThemeId) {
        viewModelScope.launch { settingsStore.setThemeId(themeId) }
    }

    fun onBackdropScrimChange(scrim: Float) {
        viewModelScope.launch { settingsStore.setBackdropScrim(scrim) }
    }

    fun onToggleNotchContour(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setNotchContourEnabled(enabled) }
    }

    fun onToggleAmbientWash(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAmbientWashEnabled(enabled) }
    }

    fun onToggleHomeMapBackdrop(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setHomeMapBackdrop(enabled) }
    }

    fun onSelectIconMode(mode: IconMode) {
        viewModelScope.launch {
            settingsStore.setIconMode(mode)
            iconProcessor.clearCache()
        }
    }

    fun onSelectIconPack(packageName: String?) {
        viewModelScope.launch {
            settingsStore.setIconPackPackage(packageName)
            iconProcessor.clearCache()
        }
    }

    fun onToggleIconPackMonoTint(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setIconPackMonochromeTint(enabled)
            iconProcessor.clearCache()
        }
    }

    fun onSetLeftDockAction(action: DockAction) {
        viewModelScope.launch { settingsStore.setLeftDockAction(action) }
    }

    fun onSetRightDockAction(action: DockAction) {
        viewModelScope.launch { settingsStore.setRightDockAction(action) }
    }

    fun onSetUseFahrenheit(useFahrenheit: Boolean) {
        viewModelScope.launch { settingsStore.setUseFahrenheit(useFahrenheit) }
    }

    fun getCachedIcon(app: AppEntry): ImageBitmap? =
        iconProcessor.getCachedIcon(app, uiState.value.settings)

    suspend fun loadIcon(app: AppEntry): ImageBitmap? =
        iconProcessor.loadIcon(app, uiState.value.settings)

    private fun handleEffect(effect: ThumbstickEffect) {
        when (effect) {
            ThumbstickEffect.None,
            ThumbstickEffect.HapticDetent,
            -> Unit

            is ThumbstickEffect.LaunchApp -> appRepository.launchApp(effect.app)
            ThumbstickEffect.OpenUrlOrMaps -> {
                val fix = _locationFix.value
                MapStyleConfig.openInExternalMaps(
                    appContext,
                    fix?.latitude ?: MapStyleConfig.DEFAULT_LATITUDE,
                    fix?.longitude ?: MapStyleConfig.DEFAULT_LONGITUDE,
                )
            }

            is ThumbstickEffect.DismissNotification -> NotificationBridge.dismissNotification(effect.key)
            ThumbstickEffect.RefreshWeather -> onRefreshWeather(force = true)
            ThumbstickEffect.ToggleMediaPlayPause -> NotificationBridge.toggleMediaPlayPause()
            ThumbstickEffect.MediaNext -> NotificationBridge.mediaNext()
            ThumbstickEffect.MediaPrevious -> NotificationBridge.mediaPrevious()
            ThumbstickEffect.ToggleDeviceCard -> Unit
            ThumbstickEffect.RecenterMap -> onRecenterMap()
            is ThumbstickEffect.AdjustBrightness -> quickToggleController.setBrightnessPercent(effect.percent)
            ThumbstickEffect.ToggleAutoBrightness -> quickToggleController.toggleAutoBrightness()
            is ThumbstickEffect.AdjustVolume -> quickToggleController.setVolumePercent(effect.percent)
            ThumbstickEffect.CycleVolumeChannel -> quickToggleController.cycleVolumeChannel()
            ThumbstickEffect.OpenInternetPanel -> quickToggleController.openInternetPanel()
            ThumbstickEffect.OpenBluetoothPanel -> quickToggleController.openBluetoothPanel()
            ThumbstickEffect.ToggleFlashlight -> quickToggleController.toggleFlashlight()
            ThumbstickEffect.ToggleDnd -> quickToggleController.toggleDnd()
            ThumbstickEffect.CycleSoundMode -> quickToggleController.cycleSoundMode()
            ThumbstickEffect.ToggleAutoRotate -> quickToggleController.toggleAutoRotate()
        }
    }

    private fun executeDockAction(action: DockAction, defaultKind: String) {
        when (action) {
            is DockAction.OpenScreen -> dispatch(ThumbstickEvent.SelectScreen(action.screen))
            is DockAction.LaunchApp -> {
                if (action.packageName.isNotBlank()) {
                    appRepository.launchApp(
                        AppEntry(
                            packageName = action.packageName,
                            activityName = action.activityName,
                            label = action.label,
                        ),
                    )
                } else {
                    val intent = when (defaultKind) {
                        "CAMERA" -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                        else -> Intent(Intent.ACTION_DIAL)
                    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { appContext.startActivity(intent) }
                }
            }
        }
    }

    private suspend fun refreshLocationAndWeather(
        forceWeather: Boolean,
        cityOverride: String? = null,
    ) {
        val hasLocation = locationProvider.hasLocationPermission()
        locationGranted.value = hasLocation
        var fix = if (hasLocation) locationProvider.getLastKnownFix() else null
        if (fix != null) {
            _locationFix.value = fix
        } else if (hasLocation) {
            fix = locationProvider.getFreshFix()
            if (fix != null) {
                _locationFix.value = fix
            }
        }
        val city = (cityOverride ?: uiState.value.settings.manualWeatherCity).trim()
        weatherRepository.getWeather(
            latitude = fix?.latitude,
            longitude = fix?.longitude,
            cityQuery = city,
            locationNameHint = fix?.areaLabel,
            forceRefresh = forceWeather,
        )
    }

    override fun onCleared() {
        deviceStatusMonitor.stop()
        quickToggleController.stop()
        appRepository.stop()
        super.onCleared()
    }

    private data class SystemBundle(
        val device: DeviceStatus,
        val notifications: List<NotificationItem>,
        val media: MediaState?,
        val controls: ControlsState,
        val weather: WeatherSnapshot?,
    )

    private data class ConfigBundle(
        val settings: LauncherSettings,
        val apps: List<AppEntry>,
        val notifOk: Boolean,
        val locOk: Boolean,
        val a11yOk: Boolean,
    )
}

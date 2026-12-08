package com.handterminal.launcher.ui

import android.app.Application
import android.content.Intent
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.handterminal.launcher.data.apps.AppRepository
import com.handterminal.launcher.data.apps.IconPackInfo
import com.handterminal.launcher.data.apps.IconPackParser
import com.handterminal.launcher.data.apps.IconProcessor
import com.handterminal.launcher.data.comms.AudioVisualizerMonitor
import com.handterminal.launcher.data.comms.NotificationBridge
import com.handterminal.launcher.data.map.LocationFix
import com.handterminal.launcher.data.map.LocationProvider
import com.handterminal.launcher.data.map.MapStyleConfig
import com.handterminal.launcher.data.prefs.SettingsStore
import com.handterminal.launcher.data.system.QuickToggleController
import com.handterminal.launcher.data.system.TerminalAccessibilityService
import com.handterminal.launcher.data.telemetry.DeviceStatusMonitor
import com.handterminal.launcher.data.weather.WeatherRepository
import com.handterminal.launcher.domain.CategoryWorkspaceResolver
import com.handterminal.launcher.domain.ThumbstickReducer
import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.AppShortcutItem
import com.handterminal.launcher.domain.model.ControlsState
import com.handterminal.launcher.domain.model.DefaultCategories
import com.handterminal.launcher.domain.model.DeviceStatus
import com.handterminal.launcher.domain.model.DockAction
import com.handterminal.launcher.domain.model.FocusTimerState
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.IconMode
import com.handterminal.launcher.domain.model.LauncherCategory
import com.handterminal.launcher.domain.model.LauncherSettings
import com.handterminal.launcher.domain.model.LauncherTool
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.MediaState
import com.handterminal.launcher.domain.model.NotificationFilter
import com.handterminal.launcher.domain.model.NotificationItem
import com.handterminal.launcher.domain.model.RailItem
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.domain.model.ThumbstickDirection
import com.handterminal.launcher.domain.model.ThumbstickEffect
import com.handterminal.launcher.domain.model.ThumbstickEvent
import com.handterminal.launcher.domain.model.WebBookmark
import com.handterminal.launcher.domain.model.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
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
    val audioVisualizerMonitor = AudioVisualizerMonitor(appContext)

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

    private val _overlayAccessGranted = MutableStateFlow(quickToggleController.hasOverlayAccess())
    val overlayAccessGranted: StateFlow<Boolean> = _overlayAccessGranted.asStateFlow()

    private val _focusTimer = MutableStateFlow(FocusTimerState())
    private var focusTimerJob: Job? = null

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

    private var lastApps: List<AppEntry>? = null
    private var lastHidden: Set<String>? = null
    private var lastQuery: String? = null
    private var cachedFilteredApps: List<AppEntry> = emptyList()
    private var prewarmedIcons = false

    private fun getFilteredApps(
        apps: List<AppEntry>,
        hiddenPackages: Set<String>,
        query: String,
    ): List<AppEntry> {
        if (apps === lastApps && hiddenPackages == lastHidden && query == lastQuery) {
            return cachedFilteredApps
        }
        val result = AppRepository.filterApps(
            apps = apps,
            hiddenPackages = hiddenPackages,
            query = query,
        )
        lastApps = apps
        lastHidden = hiddenPackages
        lastQuery = query
        cachedFilteredApps = result
        return result
    }

    /** Single immutable UI state collected by [MainActivity] with lifecycle awareness. */
    val uiState: StateFlow<LauncherUiState> = combine(
        navState,
        systemFlow,
        permissionAndConfigFlow,
        _focusTimer,
        combine(audioVisualizerMonitor.bands, audioVisualizerMonitor.hasPermission) { bands, visOk ->
            bands to visOk
        },
    ) { nav, sys, cfg, timer, (visBands, visOk) ->
        val filtered = getFilteredApps(
            apps = cfg.apps,
            hiddenPackages = cfg.settings.hiddenPackages,
            query = nav.drawerSearchQuery,
        )
        val workspace = CategoryWorkspaceResolver.resolve(
            activeCategoryId = nav.activeCategoryId,
            settings = cfg.settings,
            apps = cfg.apps,
            notifications = sys.notifications,
        )
        val drawerPool = if (
            nav.activeToolOverlay == LauncherTool.ALL_APPS ||
            workspace.activeCategory.id == DefaultCategories.ALL_APPS_ID
        ) {
            filtered
        } else {
            workspace.categoryApps
        }
        val clampedDrawerIdx = if (drawerPool.isEmpty()) {
            0
        } else {
            nav.drawerFocusIdx.coerceIn(0, drawerPool.lastIndex)
        }
        val clampedRailIdx = if (workspace.resolvedRailItems.isEmpty()) {
            0
        } else {
            nav.railFocusIdx.coerceIn(0, workspace.resolvedRailItems.lastIndex)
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
            activeCategoryId = workspace.activeCategory.id,
            railFocusIdx = clampedRailIdx,
            drawerFocusIdx = clampedDrawerIdx,
            apps = cfg.apps,
            filteredApps = filtered,
            categoryApps = workspace.categoryApps,
            resolvedRailItems = workspace.resolvedRailItems,
            notifications = sys.notifications,
            categoryNotifications = workspace.categoryNotifications,
            notificationFocusIdx = clampedNotifIdx,
            notificationAccessGranted = cfg.notifOk,
            controls = sys.controls,
            deviceStatus = sys.device.copy(expanded = nav.deviceStatus.expanded),
            media = sys.media,
            weather = sys.weather,
            homeMapBackdrop = cfg.settings.homeMapBackdrop,
            locationPermissionGranted = cfg.locOk,
            accessibilityEnabled = cfg.a11yOk,
            visualizerBands = visBands,
            audioVisualizerPermissionGranted = visOk,
            focusTimer = timer,
            settings = cfg.settings,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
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
        viewModelScope.launch(Dispatchers.Default) {
            appRepository.apps.collect { appList ->
                if (appList.isNotEmpty() && !prewarmedIcons) {
                    prewarmedIcons = true
                    iconProcessor.prewarmIcons(appList, settingsStore.settings.first())
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            MapStyleConfig.ensureInitialized(appContext)
        }
        observeNavLocationStream()
        observeAudioVisualizer()
    }

    private fun observeAudioVisualizer() {
        viewModelScope.launch {
            combine(
                _isForeground,
                NotificationBridge.mediaState,
                audioVisualizerMonitor.hasPermission,
            ) { foreground, media, hasPerm ->
                foreground && media?.isPlaying == true && hasPerm
            }.distinctUntilChanged().collect { shouldRun ->
                if (shouldRun) {
                    audioVisualizerMonitor.start()
                } else {
                    audioVisualizerMonitor.stop()
                }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeNavLocationStream() {
        viewModelScope.launch {
            combine(
                _isForeground,
                navState.map { isNavMapActive(it.activeCategoryId, it.activeToolOverlay) }.distinctUntilChanged(),
                locationGranted,
            ) { foreground, onNav, hasPermission ->
                foreground && onNav && hasPermission
            }.distinctUntilChanged()
                .flatMapLatest { active ->
                    if (active) locationProvider.observeLocationUpdates() else emptyFlow()
                }
                .collect { fix ->
                    _locationFix.value = fix
                }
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
        audioVisualizerMonitor.stop()
    }

    /** Releases icon and bitmap caches when the OS signals memory trim thresholds. */
    fun onTrimMemory(level: Int) {
        iconProcessor.trimMemory(level)
    }

    /** Re-samples optional permission flags after returning from system settings or runtime dialogs. */
    fun refreshPermissions() {
        notificationGranted.value = NotificationBridge.isNotificationAccessGranted(appContext)
        NotificationBridge.ensureListenerBound(appContext)
        audioVisualizerMonitor.refreshPermission()
        locationGranted.value = locationProvider.hasLocationPermission()
        accessibilityGranted.value = TerminalAccessibilityService.isEnabled(appContext)
        _overlayAccessGranted.value = quickToggleController.hasOverlayAccess()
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
                activeCategoryId = nextState.activeCategoryId,
                activeToolOverlay = nextState.activeToolOverlay,
                railFocusIdx = nextState.railFocusIdx,
                focusZone = nextState.focusZone,
                sidebarsOpen = nextState.sidebarsOpen,
                drawerFocusIdx = nextState.drawerFocusIdx,
                notificationFocusIdx = nextState.notificationFocusIdx,
                notificationFilter = nextState.notificationFilter,
                controlsFocusIdx = nextState.controlsFocusIdx,
                deviceStatus = it.deviceStatus.copy(expanded = nextState.deviceStatus.expanded),
                mapGridEnabled = nextState.mapGridEnabled,
                windLayerEnabled = nextState.windLayerEnabled,
                weatherDrawerOpen = nextState.weatherDrawerOpen,
            )
        }
        effects.forEach(::handleEffect)
        if (isNavMapActive(nextState.activeCategoryId, nextState.activeToolOverlay)) {
            if (_locationFix.value == null) {
                onRecenterMap()
            }
            val currentWeather = weatherRepository.weather.value
            if (currentWeather == null || currentWeather.isStale) {
                onRefreshWeather(force = false)
            }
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
        val current = uiState.value
        val activeCategory = current.settings.categories.firstOrNull { it.id == current.activeCategoryId }
        executeDockAction(activeCategory?.leftDockOverride ?: current.settings.leftDockAction, defaultKind = "PHONE")
    }

    fun onRightDockClick() {
        val current = uiState.value
        val activeCategory = current.settings.categories.firstOrNull { it.id == current.activeCategoryId }
        executeDockAction(activeCategory?.rightDockOverride ?: current.settings.rightDockAction, defaultKind = "CAMERA")
    }

    fun onToggleWeatherTicker() {
        val current = uiState.value
        if (current.activeToolOverlay == LauncherTool.NAV_MAP && current.weatherDrawerOpen) {
            navState.update { it.copy(weatherDrawerOpen = false, activeToolOverlay = null) }
            dispatch(ThumbstickEvent.SelectCategory(DefaultCategories.HOME_ID))
        } else {
            navState.update { it.copy(weatherDrawerOpen = true) }
            dispatch(ThumbstickEvent.OpenTool(LauncherTool.WEATHER_DRAWER))
        }
    }

    fun onSwipeUpOpenDrawer() {
        dispatch(ThumbstickEvent.OpenTool(LauncherTool.ALL_APPS))
        _requestSearchFocus.value = true
    }

    fun onOpenNotificationsTool() {
        dispatch(ThumbstickEvent.OpenTool(LauncherTool.NOTIFICATIONS))
    }

    fun onOpenAllAppsTool() {
        dispatch(ThumbstickEvent.OpenTool(LauncherTool.ALL_APPS))
        _requestSearchFocus.value = true
    }

    fun onOpenCategoryEditorTool() {
        dispatch(ThumbstickEvent.OpenTool(LauncherTool.CATEGORY_EDITOR))
    }

    fun onActivateRailItem(item: RailItem) {
        dispatch(ThumbstickEvent.ActivateRailItem(item))
    }

    fun onSaveCategories(categories: List<LauncherCategory>) {
        val normalized = categories.map { cat ->
            if (cat.id == DefaultCategories.HOME_ID) cat.copy(visible = true) else cat
        }
        viewModelScope.launch { settingsStore.saveCategories(normalized) }
    }

    fun onSetAppCategories(packageName: String, categoryIds: Set<String>) {
        viewModelScope.launch { settingsStore.setAppCategories(packageName, categoryIds) }
    }

    fun onUpdateScratchpad(text: String) {
        viewModelScope.launch { settingsStore.setScratchpadText(text) }
    }

    fun onAddBookmark(label: String, url: String) {
        val trimmedLabel = label.trim()
        val trimmedUrl = url.trim()
        if (trimmedLabel.isBlank() || trimmedUrl.isBlank()) return
        val normalizedUrl = if ("://" in trimmedUrl) trimmedUrl else "https://$trimmedUrl"
        val current = uiState.value.settings.webBookmarks
        val updated = current + WebBookmark(
            id = "bm_${System.currentTimeMillis()}",
            label = trimmedLabel,
            url = normalizedUrl,
        )
        viewModelScope.launch { settingsStore.saveWebBookmarks(updated) }
    }

    fun onRemoveBookmark(id: String) {
        val updated = uiState.value.settings.webBookmarks.filterNot { it.id == id }
        viewModelScope.launch { settingsStore.saveWebBookmarks(updated) }
    }

    fun onOpenWebQuery(queryOrUrl: String) {
        val trimmed = queryOrUrl.trim()
        if (trimmed.isBlank()) return
        val uri = when {
            "://" in trimmed -> trimmed
            '.' in trimmed && ' ' !in trimmed -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${android.net.Uri.encode(trimmed)}"
        }
        appRepository.runCustomIntent(uri)
    }

    fun onToggleFocusTimer() {
        val next = CategoryWorkspaceResolver.toggleTimer(_focusTimer.value)
        _focusTimer.value = next
        if (next.isRunning) {
            startFocusTicker()
        } else {
            focusTimerJob?.cancel()
            focusTimerJob = null
        }
    }

    fun onResetFocusTimer() {
        focusTimerJob?.cancel()
        focusTimerJob = null
        _focusTimer.value = CategoryWorkspaceResolver.resetTimer(_focusTimer.value)
    }

    fun onSetFocusTimerMinutes(minutes: Int) {
        focusTimerJob?.cancel()
        focusTimerJob = null
        _focusTimer.value = CategoryWorkspaceResolver.setTimerMinutes(minutes)
    }

    fun onToggleDndManual() {
        navState.update { it.copy(dndManagedByCategory = false) }
        quickToggleController.toggleDnd()
    }

    private fun startFocusTicker() {
        focusTimerJob?.cancel()
        focusTimerJob = viewModelScope.launch {
            while (isActive && _focusTimer.value.isRunning) {
                delay(1_000L)
                val next = CategoryWorkspaceResolver.tickTimer(_focusTimer.value)
                _focusTimer.value = next
                if (!next.isRunning) break
            }
        }
    }

    private fun syncCategoryAutoDnd(categoryId: String) {
        val current = uiState.value
        val target = current.settings.categories.firstOrNull { it.id == categoryId } ?: return
        val transition = CategoryWorkspaceResolver.onCategoryChanged(
            targetCategory = target,
            currentDndEnabled = current.controls.dndEnabled,
            dndPermissionMissing = current.controls.dndPermissionMissing,
            dndManagedByCategory = current.dndManagedByCategory,
            dndPreCategoryEnabled = current.dndPreCategoryEnabled,
        )
        navState.update {
            it.copy(
                dndManagedByCategory = transition.dndManagedByCategory,
                dndPreCategoryEnabled = transition.dndPreCategoryEnabled,
            )
        }
        if (transition.shouldToggleSystemDnd) {
            quickToggleController.toggleDnd()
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
        val opened = NotificationBridge.openNotification(
            key = item.key,
            context = appContext,
            packageName = item.packageName,
        )
        if (!opened) {
            val launchIntent = appContext.packageManager.getLaunchIntentForPackage(item.packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { appContext.startActivity(launchIntent) }
            }
        }
        if (item.autoCancel) {
            onDismissNotification(item.key)
        }
    }

    fun onReplyNotification(key: String, message: String): Boolean {
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return false
        val sent = NotificationBridge.sendReply(appContext, key, trimmed)
        if (!sent) {
            Toast.makeText(appContext, "Reply could not be sent", Toast.LENGTH_SHORT).show()
        }
        return sent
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

    fun onResetManualCity() {
        viewModelScope.launch {
            settingsStore.setManualWeatherCity("")
            refreshLocationAndWeather(forceWeather = true, cityOverride = "")
        }
    }

    fun onToggleWindLayer() {
        navState.update { it.copy(windLayerEnabled = !it.windLayerEnabled) }
    }

    fun onToggleWeatherDrawer(open: Boolean? = null) {
        navState.update { it.copy(weatherDrawerOpen = open ?: !it.weatherDrawerOpen) }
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

    fun onSetLockScreenEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setLockScreenEnabled(enabled)
        }
        com.handterminal.launcher.data.system.LockScreenMonitorService.sync(appContext, enabled)
        if (enabled && !quickToggleController.hasOverlayAccess()) {
            quickToggleController.openOverlayAccess()
        }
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
            ThumbstickEffect.ToggleDnd -> onToggleDndManual()
            ThumbstickEffect.CycleSoundMode -> quickToggleController.cycleSoundMode()
            ThumbstickEffect.ToggleAutoRotate -> quickToggleController.toggleAutoRotate()
            is ThumbstickEffect.LaunchShortcut ->
                appRepository.launchShortcut(AppShortcutItem(effect.shortcutId, effect.packageName, ""))
            is ThumbstickEffect.RunIntent ->
                appRepository.runCustomIntent(effect.uriOrAction, effect.packageName)
            is ThumbstickEffect.OpenTool -> {
                if (effect.tool == LauncherTool.ALL_APPS) {
                    _requestSearchFocus.value = true
                }
            }
            is ThumbstickEffect.CategoryChanged -> syncCategoryAutoDnd(effect.categoryId)
        }
    }

    private fun executeDockAction(action: DockAction, defaultKind: String) {
        when (action) {
            is DockAction.OpenScreen -> dispatch(ThumbstickEvent.SelectScreen(action.screen))
            is DockAction.OpenTool -> dispatch(ThumbstickEvent.OpenTool(action.tool))
            is DockAction.OpenCategory -> dispatch(ThumbstickEvent.SelectCategory(action.categoryId))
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
        audioVisualizerMonitor.stop()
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

    companion object {
        internal fun isNavMapActive(
            activeCategoryId: String,
            activeToolOverlay: LauncherTool?,
        ): Boolean = activeCategoryId == DefaultCategories.NAV_ID || activeToolOverlay == LauncherTool.NAV_MAP
    }
}

package com.handterminal.launcher

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.ui.CenterScreenHost
import com.handterminal.launcher.ui.LauncherCallbacks
import com.handterminal.launcher.ui.LauncherShell
import com.handterminal.launcher.ui.LauncherViewModel
import com.handterminal.launcher.ui.chrome.formatEdgeTickerText
import com.handterminal.launcher.ui.screens.HomeMapBackdrop
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshPermissions()
        viewModel.onRecenterMap()
        viewModel.onRefreshWeather(force = false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureImmersiveHudWindow()

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    viewModel.onBackPressed()
                }
            },
        )

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val settingsOpen by viewModel.settingsOpen.collectAsStateWithLifecycle()
            val iconPacks by viewModel.installedIconPacks.collectAsStateWithLifecycle()
            val locationFix by viewModel.locationFix.collectAsStateWithLifecycle()
            val recenterNonce by viewModel.recenterNonce.collectAsStateWithLifecycle()
            val requestSearchFocus by viewModel.requestSearchFocus.collectAsStateWithLifecycle()
            val isForeground by viewModel.isForeground.collectAsStateWithLifecycle()
            val overlayAccessGranted by viewModel.overlayAccessGranted.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.settings.lockScreenEnabled) {
                com.handterminal.launcher.data.system.LockScreenMonitorService.sync(
                    this@MainActivity,
                    uiState.settings.lockScreenEnabled,
                )
            }

            var now by remember { mutableStateOf(LocalDateTime.now()) }
            LaunchedEffect(isForeground) {
                while (isForeground) {
                    now = LocalDateTime.now()
                    delay(15_000L)
                }
            }

            val clockText = remember(now) {
                now.format(CLOCK_FORMATTER)
            }
            val dateText = remember(now) {
                now.format(FULL_DATE_FORMATTER).uppercase(Locale.US)
            }
            val tickerDate = remember(now) {
                now.format(TICKER_DATE_FORMATTER).uppercase(Locale.US)
            }
            val tickerText = formatEdgeTickerText(
                dateLabel = tickerDate,
                weather = uiState.weather,
                useFahrenheit = uiState.settings.useFahrenheit,
            )

            val callbacks = remember(viewModel) {
                LauncherCallbacks(
                    onEvent = viewModel::dispatch,
                    onSearchQueryChange = viewModel::onSearchQueryChange,
                    onSearchFocusHandled = viewModel::onSearchFocusHandled,
                    onOpenSettings = viewModel::onOpenSettings,
                    onCloseSettings = viewModel::onCloseSettings,
                    onLaunchApp = viewModel::onLaunchApp,
                    onPinLeftDock = viewModel::onPinLeftDock,
                    onPinRightDock = viewModel::onPinRightDock,
                    onLaunchShortcut = viewModel::onLaunchShortcut,
                    onToggleHidePackage = viewModel::onToggleHidePackage,
                    onOpenAppInfo = viewModel::onOpenAppInfo,
                    onUninstallApp = viewModel::onUninstallApp,
                    onToggleDeviceCard = viewModel::onToggleDeviceCard,
                    onDismissNotification = viewModel::onDismissNotification,
                    onClearAllNotifications = viewModel::onClearAllNotifications,
                    onOpenNotification = viewModel::onOpenNotification,
                    onReplyNotification = viewModel::onReplyNotification,
                    onSelectNotificationFilter = viewModel::onSelectNotificationFilter,
                    onMediaPrevious = viewModel::onMediaPrevious,
                    onMediaPlayPause = viewModel::onMediaPlayPause,
                    onMediaNext = viewModel::onMediaNext,
                    onSwipeUpOpenDrawer = viewModel::onSwipeUpOpenDrawer,
                    onOpenNotificationsTool = viewModel::onOpenNotificationsTool,
                    onOpenCategoryEditorTool = viewModel::onOpenCategoryEditorTool,
                    onSaveCategories = viewModel::onSaveCategories,
                    onSetAppCategories = viewModel::onSetAppCategories,
                    onUpdateScratchpad = viewModel::onUpdateScratchpad,
                    onAddBookmark = viewModel::onAddBookmark,
                    onRemoveBookmark = viewModel::onRemoveBookmark,
                    onOpenWebQuery = viewModel::onOpenWebQuery,
                    onToggleFocusTimer = viewModel::onToggleFocusTimer,
                    onResetFocusTimer = viewModel::onResetFocusTimer,
                    onSetFocusTimerMinutes = viewModel::onSetFocusTimerMinutes,
                    onDoubleTapLockScreen = viewModel::onDoubleTapLockScreen,
                    onRefreshWeather = { viewModel.onRefreshWeather(force = true) },
                    onApplyManualCity = viewModel::onApplyManualCity,
                    onResetManualCity = viewModel::onResetManualCity,
                    onToggleWindLayer = viewModel::onToggleWindLayer,
                    onToggleWeatherDrawer = { viewModel.onToggleWeatherDrawer() },
                    onToggleMapGrid = viewModel::onToggleMapGrid,
                    onRecenterMap = viewModel::onRecenterMap,
                    onOpenInMaps = viewModel::onOpenInMaps,
                    onBrightnessChange = viewModel.quickToggleController::setBrightnessPercent,
                    onToggleAutoBrightness = viewModel.quickToggleController::toggleAutoBrightness,
                    onVolumeChange = viewModel.quickToggleController::setVolumePercent,
                    onCycleVolumeChannel = viewModel.quickToggleController::cycleVolumeChannel,
                    onOpenInternetPanel = viewModel.quickToggleController::openInternetPanel,
                    onOpenBluetoothPanel = viewModel.quickToggleController::openBluetoothPanel,
                    onToggleFlashlight = viewModel.quickToggleController::toggleFlashlight,
                    onToggleDnd = viewModel::onToggleDndManual,
                    onCycleSoundMode = viewModel.quickToggleController::cycleSoundMode,
                    onToggleAutoRotate = viewModel.quickToggleController::toggleAutoRotate,
                    onCycleScreenTimeout = viewModel.quickToggleController::cycleScreenTimeout,
                    onOpenLocationSettings = viewModel.quickToggleController::openLocationSettings,
                    onOpenBatterySaverSettings = viewModel.quickToggleController::openBatterySaverSettings,
                    onOpenAirplaneSettings = viewModel.quickToggleController::openAirplaneSettings,
                    onOpenHotspotSettings = viewModel.quickToggleController::openHotspotSettings,
                    onOpenDisplaySettings = viewModel.quickToggleController::openDisplaySettings,
                    onOpenSystemSettings = viewModel.quickToggleController::openSystemSettings,
                    onBackdropScrimChange = viewModel::onBackdropScrimChange,
                    onToggleNotchContour = viewModel::onToggleNotchContour,
                    onToggleAmbientWash = viewModel::onToggleAmbientWash,
                    onToggleHomeMapBackdrop = viewModel::onToggleHomeMapBackdrop,
                    onSelectIconMode = viewModel::onSelectIconMode,
                    onSelectIconPack = viewModel::onSelectIconPack,
                    onToggleIconPackMonoTint = viewModel::onToggleIconPackMonoTint,
                    onSetLeftDockAction = viewModel::onSetLeftDockAction,
                    onSetRightDockAction = viewModel::onSetRightDockAction,
                    onSetUseFahrenheit = viewModel::onSetUseFahrenheit,
                    onSetLockScreenEnabled = viewModel::onSetLockScreenEnabled,
                    onRequestOverlayAccess = viewModel.quickToggleController::openOverlayAccess,
                    onOpenDreamSettings = viewModel.quickToggleController::openDreamSettings,
                    onPreviewLockScreen = {
                        startActivity(Intent(this@MainActivity, LockScreenActivity::class.java))
                    },
                    onRequestNotificationAccess = viewModel.quickToggleController::openNotificationListenerAccess,
                    onRequestWriteSettings = viewModel.quickToggleController::openWriteSettingsAccess,
                    onRequestDndAccess = viewModel.quickToggleController::openDndPolicyAccess,
                    onRequestBluetoothAccess = ::requestBluetoothPermission,
                    onRequestLocationAccess = ::requestLocationPermissions,
                    onRequestAccessibilityAccess = viewModel.quickToggleController::openAccessibilitySettings,
                    onRequestAudioVisualizerAccess = ::requestAudioVisualizerPermission,
                    onOpenDefaultLauncher = viewModel.quickToggleController::openDefaultLauncherSettings,
                    getCachedIcon = viewModel::getCachedIcon,
                    loadIcon = viewModel::loadIcon,
                )
            }

            LauncherShell(
                uiState = uiState,
                clockText = clockText,
                tickerText = tickerText,
                onEvent = viewModel::dispatch,
                onLeftDockClick = viewModel::onLeftDockClick,
                onRightDockClick = viewModel::onRightDockClick,
                onToggleWeatherTicker = viewModel::onToggleWeatherTicker,
                getCachedIcon = viewModel::getCachedIcon,
                loadIcon = viewModel::loadIcon,
                backdropContent = {
                    if (uiState.activeCategoryId == com.handterminal.launcher.domain.model.DefaultCategories.HOME_ID && uiState.homeMapBackdrop && !settingsOpen) {
                        HomeMapBackdrop(locationFix = locationFix)
                    }
                },
            ) { contentModifier ->
                CenterScreenHost(
                    uiState = uiState,
                    clockText = clockText,
                    dateText = dateText,
                    settingsOpen = settingsOpen,
                    installedIconPacks = iconPacks,
                    locationFix = locationFix,
                    recenterNonce = recenterNonce,
                    requestSearchFocus = requestSearchFocus,
                    isWaveformPaused = !isForeground,
                    callbacks = callbacks,
                    overlayAccessGranted = overlayAccessGranted,
                    modifier = contentModifier,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onForegroundStart()
    }

    override fun onResume() {
        super.onResume()
        configureImmersiveHudWindow()
        viewModel.refreshPermissions()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            configureImmersiveHudWindow()
        }
    }

    private fun configureImmersiveHudWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        } else {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onStop() {
        viewModel.onBackgroundStop()
        super.onStop()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        viewModel.onTrimMemory(level)
    }

    private fun requestBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
        } else {
            viewModel.quickToggleController.openBluetoothPanel()
        }
    }

    private fun requestLocationPermissions() {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
    }

    private fun requestAudioVisualizerPermission() {
        permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
    }

    companion object {
        private val CLOCK_FORMATTER = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
        private val FULL_DATE_FORMATTER = DateTimeFormatter.ofPattern("EEE dd MMM yyyy", Locale.US)
        private val TICKER_DATE_FORMATTER = DateTimeFormatter.ofPattern("EEE dd MMM", Locale.US)
    }
}

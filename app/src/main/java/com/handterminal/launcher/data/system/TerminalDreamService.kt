package com.handterminal.launcher.data.system

import android.service.dreams.DreamService
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.handterminal.launcher.data.comms.NotificationBridge
import com.handterminal.launcher.data.prefs.SettingsStore
import com.handterminal.launcher.data.telemetry.DeviceStatusMonitor
import com.handterminal.launcher.domain.model.LauncherSettings
import com.handterminal.launcher.ui.screens.LockScreenHud
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Android Screensaver ([DreamService]) rendering [LockScreenHud] in OLED-drift docked mode.
 */
class TerminalDreamService : DreamService(), LifecycleOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private var statusMonitor: DeviceStatusMonitor? = null
    private lateinit var settingsStore: SettingsStore

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        settingsStore = SettingsStore(applicationContext)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = true
        isFullscreen = true
        isScreenBright = false

        val monitor = DeviceStatusMonitor(applicationContext)
        statusMonitor = monitor

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(this@TerminalDreamService)
            setViewTreeSavedStateRegistryOwner(this@TerminalDreamService)
            setContent {
                val deviceStatus by monitor.deviceStatus.collectAsStateWithLifecycle()
                val settings by settingsStore.settings.collectAsStateWithLifecycle(
                    initialValue = LauncherSettings(),
                )
                val notifications by NotificationBridge.notifications.collectAsStateWithLifecycle()

                var now by remember { mutableStateOf(LocalDateTime.now()) }
                LaunchedEffect(Unit) {
                    while (true) {
                        now = LocalDateTime.now()
                        delay(15_000L)
                    }
                }

                var alertPulseTrigger by remember { mutableIntStateOf(0) }
                var hasSeenInitial by remember { mutableStateOf(false) }
                var previousKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
                LaunchedEffect(notifications) {
                    val currentKeys = notifications.map { it.key }.toSet()
                    if (!hasSeenInitial) {
                        hasSeenInitial = true
                    } else {
                        val hasNewAlert = notifications.any { !it.isOngoing && it.key !in previousKeys }
                        if (hasNewAlert) {
                            alertPulseTrigger++
                        }
                    }
                    previousKeys = currentKeys
                }

                val clockText = remember(now) { now.format(CLOCK_FORMATTER) }
                val dateText = remember(now) {
                    now.format(FULL_DATE_FORMATTER).uppercase(Locale.US)
                }

                LockScreenHud(
                    deviceStatus = deviceStatus,
                    clockText = clockText,
                    dateText = dateText,
                    unreadCount = notifications.size,
                    isDreamMode = true,
                    onUnlock = { finish() },
                    scrimAlpha = settings.backdropScrim,
                    notchContourEnabled = settings.notchContourEnabled,
                    ambientWashEnabled = settings.ambientWashEnabled,
                    alertPulseTrigger = alertPulseTrigger,
                )
            }
        }

        window.decorView.setViewTreeLifecycleOwner(this)
        window.decorView.setViewTreeSavedStateRegistryOwner(this)
        setContentView(composeView)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        _isDreaming.value = true
        statusMonitor?.start()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onDreamingStopped() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        statusMonitor?.stop()
        _isDreaming.value = false
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        statusMonitor?.stop()
        statusMonitor = null
        _isDreaming.value = false
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDetachedFromWindow()
    }

    companion object {
        private val CLOCK_FORMATTER = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
        private val FULL_DATE_FORMATTER = DateTimeFormatter.ofPattern("EEE dd MMM yyyy", Locale.US)

        private val _isDreaming = MutableStateFlow(false)
        val isDreaming: StateFlow<Boolean> = _isDreaming.asStateFlow()
    }
}

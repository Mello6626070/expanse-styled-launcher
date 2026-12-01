package com.handterminal.launcher

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.handterminal.launcher.data.comms.NotificationBridge
import com.handterminal.launcher.data.prefs.SettingsStore
import com.handterminal.launcher.data.telemetry.DeviceStatusMonitor
import com.handterminal.launcher.domain.model.LauncherSettings
import com.handterminal.launcher.ui.screens.LockScreenHud
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Keyguard companion activity rendered over the lock screen (`setShowWhenLocked(true)`),
 * isolated in its own `singleInstance` task so `MainActivity` home stack remains unaffected.
 */
class LockScreenActivity : ComponentActivity() {

    private lateinit var statusMonitor: DeviceStatusMonitor
    private lateinit var settingsStore: SettingsStore
    private var receiverRegistered = false
    private val unlockResetNonceState = mutableIntStateOf(0)

    private val userPresentReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_USER_PRESENT && !isFinishing) {
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(false)
        enableEdgeToEdge()
        configureImmersiveHudWindow()

        statusMonitor = DeviceStatusMonitor(applicationContext)
        settingsStore = SettingsStore(applicationContext)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = Unit
            },
        )

        setContent {
            val deviceStatus by statusMonitor.deviceStatus.collectAsStateWithLifecycle()
            val settings by settingsStore.settings.collectAsStateWithLifecycle(
                initialValue = LauncherSettings(),
            )
            val notifications by NotificationBridge.notifications.collectAsStateWithLifecycle()
            val resetNonce by unlockResetNonceState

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
                isDreamMode = false,
                onUnlock = ::handleUnlockRequest,
                scrimAlpha = settings.backdropScrim,
                notchContourEnabled = settings.notchContourEnabled,
                ambientWashEnabled = settings.ambientWashEnabled,
                alertPulseTrigger = alertPulseTrigger,
                unlockResetNonce = resetNonce,
            )
        }
    }

    override fun onStart() {
        super.onStart()
        statusMonitor.start()
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                this,
                userPresentReceiver,
                IntentFilter(Intent.ACTION_USER_PRESENT),
                ContextCompat.RECEIVER_EXPORTED,
            )
            receiverRegistered = true
        }
    }

    override fun onResume() {
        super.onResume()
        configureImmersiveHudWindow()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            configureImmersiveHudWindow()
        }
    }

    override fun onStop() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(userPresentReceiver) }
            receiverRegistered = false
        }
        statusMonitor.stop()
        super.onStop()
    }

    private fun handleUnlockRequest() {
        if (isFinishing) return
        val keyguardManager = getSystemService(KeyguardManager::class.java)
        if (keyguardManager == null || !keyguardManager.isKeyguardLocked) {
            finish()
            return
        }
        keyguardManager.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    if (!isFinishing) {
                        finish()
                    }
                }

                override fun onDismissCancelled() {
                    unlockResetNonceState.intValue++
                }

                override fun onDismissError() {
                    unlockResetNonceState.intValue++
                }
            },
        )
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

    companion object {
        private val CLOCK_FORMATTER = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
        private val FULL_DATE_FORMATTER = DateTimeFormatter.ofPattern("EEE dd MMM yyyy", Locale.US)
    }
}

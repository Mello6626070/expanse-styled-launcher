package com.handterminal.launcher.data.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.handterminal.launcher.LockScreenActivity
import com.handterminal.launcher.MainActivity
import com.handterminal.launcher.R
import com.handterminal.launcher.data.prefs.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Pure guard determining whether `ACTION_SCREEN_OFF` should stage [LockScreenActivity]. */
fun shouldLaunchLockScreenOnScreenOff(
    enabled: Boolean,
    canDrawOverlays: Boolean,
    isDreaming: Boolean,
    isInCall: Boolean,
): Boolean = enabled && canDrawOverlays && !isDreaming && !isInCall

/**
 * Opt-in foreground service listening for [Intent.ACTION_SCREEN_OFF] to stage [LockScreenActivity]
 * over the system keyguard without polling.
 */
class LockScreenMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var settingsStore: SettingsStore
    private var lockScreenEnabled = true
    private var receiverRegistered = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_SCREEN_OFF) return
            val canLaunch = shouldLaunchLockScreenOnScreenOff(
                enabled = lockScreenEnabled,
                canDrawOverlays = Settings.canDrawOverlays(this@LockScreenMonitorService),
                isDreaming = TerminalDreamService.isDreaming.value,
                isInCall = isVoiceCallActive(),
            )
            if (canLaunch) {
                val lockIntent = Intent(this@LockScreenMonitorService, LockScreenActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                runCatching { startActivity(lockIntent) }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        settingsStore = SettingsStore(applicationContext)
        ensureChannel()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), fgsType)

        serviceScope.launch {
            settingsStore.settings.collect { settings ->
                lockScreenEnabled = settings.lockScreenEnabled
                if (!settings.lockScreenEnabled) {
                    stopSelf()
                }
            }
        }

        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_EXPORTED,
        )
        receiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            receiverRegistered = false
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun isVoiceCallActive(): Boolean {
        val audioManager = getSystemService(AudioManager::class.java)
        val mode = audioManager?.mode ?: AudioManager.MODE_NORMAL
        if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION) {
            return true
        }
        val telecomManager = getSystemService(TelecomManager::class.java)
        return runCatching {
            @Suppress("MissingPermission")
            telecomManager?.isInCall == true
        }.getOrDefault(false)
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Lockscreen companion",
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openHomeIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("[TERMINAL LOCKSCREEN ARMED]")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openHomeIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "lockscreen_companion"
        private const val NOTIFICATION_ID = 4102

        /** Starts or stops [LockScreenMonitorService] to match [enabled]. */
        fun sync(context: Context, enabled: Boolean) {
            val intent = Intent(context, LockScreenMonitorService::class.java)
            if (enabled) {
                runCatching { ContextCompat.startForegroundService(context, intent) }
            } else {
                runCatching { context.stopService(intent) }
            }
        }
    }
}

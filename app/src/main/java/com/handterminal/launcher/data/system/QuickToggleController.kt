package com.handterminal.launcher.data.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.handterminal.launcher.domain.model.ControlsState
import com.handterminal.launcher.domain.model.SoundMode
import com.handterminal.launcher.domain.model.VolumeChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

/**
 * Interfaces with Android system services to sample and mutate brightness, volume, internet/BT
 * summaries, flashlight torch, DND interruption filter, ringer sound mode, and auto-rotate.
 */
class QuickToggleController(
    private val context: Context,
) {
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val cameraManager =
        context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

    private val _controlsState = MutableStateFlow(ControlsState())
    val controlsState: StateFlow<ControlsState> = _controlsState.asStateFlow()

    private var torchCameraId: String? = null
    private var torchRegistered = false
    private var connectedBtAudioName: String? = null

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchCameraId) {
                _controlsState.update { it.copy(flashlightOn = enabled) }
            }
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == torchCameraId) {
                _controlsState.update { it.copy(flashlightOn = false) }
            }
        }
    }

    /** Registers camera torch callback and samples all live quick-settings state. */
    fun start() {
        torchCameraId = findFlashCameraId()
        val hasFlash = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) &&
            torchCameraId != null
        _controlsState.update { it.copy(flashlightAvailable = hasFlash) }

        if (hasFlash && !torchRegistered) {
            runCatching {
                cameraManager?.registerTorchCallback(
                    torchCallback,
                    Handler(Looper.getMainLooper()),
                )
                torchRegistered = true
            }
        }
        refresh()
    }

    /** Unregisters system callbacks when the launcher leaves the foreground. */
    fun stop() {
        if (torchRegistered) {
            runCatching { cameraManager?.unregisterTorchCallback(torchCallback) }
            torchRegistered = false
        }
    }

    /** Re-reads current system brightness, volume, DND, ringer, rotation, and radio summaries. */
    fun refresh() {
        val canWrite = Settings.System.canWrite(context)
        val brightnessRaw = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        }.getOrDefault(128)
        val brightnessPct = ((brightnessRaw.coerceIn(0, 255) / 255f) * 100f).roundToInt()

        val autoBrightness = runCatching {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
            ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        }.getOrDefault(false)

        val autoRotate = runCatching {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                1,
            ) == 1
        }.getOrDefault(true)

        val timeoutMs = runCatching {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_OFF_TIMEOUT,
                30_000,
            )
        }.getOrDefault(30_000)

        val channel = _controlsState.value.volumeChannel
        val volumePct = readVolumePercent(channel)

        val dndGranted = runCatching {
            notificationManager?.isNotificationPolicyAccessGranted == true
        }.getOrDefault(false)
        val dndEnabled = if (dndGranted) {
            val filter = runCatching {
                notificationManager?.currentInterruptionFilter
            }.getOrNull()
            filter != null && filter != NotificationManager.INTERRUPTION_FILTER_ALL
        } else {
            false
        }

        val soundMode = when (runCatching { audioManager?.ringerMode }.getOrNull()) {
            AudioManager.RINGER_MODE_VIBRATE -> SoundMode.VIBRATE
            AudioManager.RINGER_MODE_SILENT -> SoundMode.SILENT
            else -> SoundMode.SOUND
        }

        val internetSummary = sampleInternetSummary()
        val btGranted = hasBluetoothConnectPermission()
        val btSummary = sampleBluetoothSummary(btGranted)

        _controlsState.update {
            it.copy(
                brightnessPercent = brightnessPct,
                autoBrightness = autoBrightness,
                volumePercent = volumePct,
                internetSummary = internetSummary,
                bluetoothSummary = btSummary,
                dndEnabled = dndEnabled,
                soundMode = soundMode,
                autoRotate = autoRotate,
                screenTimeoutLabel = formatTimeoutLabel(timeoutMs),
                writeSettingsPermissionMissing = !canWrite,
                dndPermissionMissing = !dndGranted,
                bluetoothPermissionMissing = !btGranted,
            )
        }
    }

    /** Updates screen brightness when `WRITE_SETTINGS` is granted. */
    fun setBrightnessPercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        if (!Settings.System.canWrite(context)) {
            _controlsState.update { it.copy(writeSettingsPermissionMissing = true) }
            return
        }
        val sysValue = ((clamped / 100f) * 255f).roundToInt().coerceIn(0, 255)
        runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
            )
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                sysValue,
            )
        }
        _controlsState.update {
            it.copy(
                brightnessPercent = clamped,
                autoBrightness = false,
                writeSettingsPermissionMissing = false,
            )
        }
    }

    /** Toggles adaptive/auto brightness when `WRITE_SETTINGS` is granted. */
    fun toggleAutoBrightness() {
        if (!Settings.System.canWrite(context)) {
            _controlsState.update { it.copy(writeSettingsPermissionMissing = true) }
            return
        }
        val next = !_controlsState.value.autoBrightness
        val mode = if (next) {
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        } else {
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        }
        runCatching {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, mode)
        }
        _controlsState.update {
            it.copy(autoBrightness = next, writeSettingsPermissionMissing = false)
        }
    }

    /** Sets volume on the active [VolumeChannel] (`MEDIA` or `RING`). */
    fun setVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        val am = audioManager ?: return
        val stream = streamFor(_controlsState.value.volumeChannel)
        val maxVol = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        val target = ((clamped / 100f) * maxVol).roundToInt().coerceIn(0, maxVol)
        runCatching { am.setStreamVolume(stream, target, 0) }
        _controlsState.update { it.copy(volumePercent = clamped) }
    }

    /** Switches between `MEDIA` and `RING` volume channels and refreshes slider percentage. */
    fun cycleVolumeChannel() {
        val nextChannel = if (_controlsState.value.volumeChannel == VolumeChannel.MEDIA) {
            VolumeChannel.RING
        } else {
            VolumeChannel.MEDIA
        }
        val nextPct = readVolumePercent(nextChannel)
        _controlsState.update {
            it.copy(volumeChannel = nextChannel, volumePercent = nextPct)
        }
    }

    /** Toggles rear camera torch when flash hardware is present. */
    fun toggleFlashlight() {
        val id = torchCameraId ?: findFlashCameraId()?.also { torchCameraId = it } ?: return
        val next = !_controlsState.value.flashlightOn
        runCatching {
            cameraManager?.setTorchMode(id, next)
            _controlsState.update { it.copy(flashlightOn = next) }
        }
    }

    /** Toggles Do Not Disturb interruption filter when Notification Policy access is granted. */
    fun toggleDnd() {
        val nm = notificationManager ?: return
        if (!nm.isNotificationPolicyAccessGranted) {
            _controlsState.update { it.copy(dndPermissionMissing = true) }
            return
        }
        val next = !_controlsState.value.dndEnabled
        val filter = if (next) {
            NotificationManager.INTERRUPTION_FILTER_PRIORITY
        } else {
            NotificationManager.INTERRUPTION_FILTER_ALL
        }
        runCatching {
            nm.setInterruptionFilter(filter)
            _controlsState.update { it.copy(dndEnabled = next, dndPermissionMissing = false) }
        }
    }

    /** Cycles ringer mode across `SOUND`, `VIBRATE`, and `SILENT`. */
    fun cycleSoundMode() {
        val am = audioManager ?: return
        val modes = SoundMode.entries
        val nextMode = modes[(_controlsState.value.soundMode.ordinal + 1) % modes.size]
        val ringerValue = when (nextMode) {
            SoundMode.SOUND -> AudioManager.RINGER_MODE_NORMAL
            SoundMode.VIBRATE -> AudioManager.RINGER_MODE_VIBRATE
            SoundMode.SILENT -> AudioManager.RINGER_MODE_SILENT
        }
        val succeeded = runCatching {
            am.ringerMode = ringerValue
        }.isSuccess
        if (succeeded) {
            _controlsState.update { it.copy(soundMode = nextMode) }
        } else if (nextMode == SoundMode.SILENT) {
            // Fall back to SOUND when DND policy access blocks SILENT
            runCatching { am.ringerMode = AudioManager.RINGER_MODE_NORMAL }
            _controlsState.update { it.copy(soundMode = SoundMode.SOUND) }
        }
    }

    /** Toggles display auto-rotate when `WRITE_SETTINGS` is granted. */
    fun toggleAutoRotate() {
        if (!Settings.System.canWrite(context)) {
            _controlsState.update { it.copy(writeSettingsPermissionMissing = true) }
            return
        }
        val next = !_controlsState.value.autoRotate
        runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                if (next) 1 else 0,
            )
        }
        _controlsState.update {
            it.copy(autoRotate = next, writeSettingsPermissionMissing = false)
        }
    }

    /** Cycles screen sleep timeout across 15s, 30s, 1m, 2m, and 5m. */
    fun cycleScreenTimeout() {
        if (!Settings.System.canWrite(context)) {
            _controlsState.update { it.copy(writeSettingsPermissionMissing = true) }
            return
        }
        val currentMs = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 30_000)
        }.getOrDefault(30_000)
        val presets = listOf(15_000, 30_000, 60_000, 120_000, 300_000)
        val nextIdx = (presets.indexOfFirst { it >= currentMs }.let { if (it < 0) 0 else it + 1 }) % presets.size
        val nextMs = presets[nextIdx]
        runCatching {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, nextMs)
        }
        _controlsState.update {
            it.copy(screenTimeoutLabel = formatTimeoutLabel(nextMs), writeSettingsPermissionMissing = false)
        }
    }

    fun openLocationSettings() = launchSettingsAction(Settings.ACTION_LOCATION_SOURCE_SETTINGS)

    fun openBatterySaverSettings() = launchSettingsAction(Settings.ACTION_BATTERY_SAVER_SETTINGS)

    fun openAirplaneSettings() = launchSettingsAction(Settings.ACTION_AIRPLANE_MODE_SETTINGS)

    fun openHotspotSettings() {
        val tether = Intent().apply {
            setClassName("com.android.settings", "com.android.settings.TetherSettings")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!runCatching { context.startActivity(tether); true }.getOrDefault(false)) {
            launchSettingsAction(Settings.ACTION_WIRELESS_SETTINGS)
        }
    }

    fun openDisplaySettings() = launchSettingsAction(Settings.ACTION_DISPLAY_SETTINGS)

    fun openSystemSettings() = launchSettingsAction(Settings.ACTION_SETTINGS)

    private fun launchSettingsAction(action: String) {
        runCatching {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun formatTimeoutLabel(ms: Int): String = when {
        ms >= 60_000 -> "${ms / 60_000}M"
        else -> "${(ms / 1000).coerceAtLeast(1)}S"
    }

    /** Opens Android's inline Internet connectivity panel, falling back to Wi-Fi settings. */
    fun openInternetPanel() {
        val panelIntent = Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = runCatching {
            context.startActivity(panelIntent)
            true
        }.getOrDefault(false)
        if (!launched) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    /** Opens Bluetooth settings or prompts to enable Bluetooth when disabled. */
    @SuppressLint("MissingPermission")
    fun openBluetoothPanel() {
        val adapter = bluetoothManager?.adapter
        if (hasBluetoothConnectPermission() && adapter != null && !adapter.isEnabled) {
            val enableIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(enableIntent); true }.getOrDefault(false)) {
                return
            }
        }
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun hasBluetoothConnectPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun openWriteSettingsAccess() {
        val intent = Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openDndPolicyAccess() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openNotificationListenerAccess() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun hasOverlayAccess(): Boolean = Settings.canDrawOverlays(context)

    fun openOverlayAccess() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (!launched) {
            openSystemSettings()
        }
    }

    fun openDreamSettings() = launchSettingsAction(Settings.ACTION_DREAM_SETTINGS)

    fun openDefaultLauncherSettings() {
        val homeSettings = Intent(Settings.ACTION_HOME_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = runCatching {
            context.startActivity(homeSettings)
            true
        }.getOrDefault(false)
        if (!launched) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    private fun readVolumePercent(channel: VolumeChannel): Int {
        val am = audioManager ?: return 50
        val stream = streamFor(channel)
        val maxVol = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        val current = am.getStreamVolume(stream).coerceIn(0, maxVol)
        return ((current / maxVol.toFloat()) * 100f).roundToInt()
    }

    private fun streamFor(channel: VolumeChannel): Int = when (channel) {
        VolumeChannel.MEDIA -> AudioManager.STREAM_MUSIC
        VolumeChannel.RING -> AudioManager.STREAM_RING
    }

    private fun findFlashCameraId(): String? {
        val cm = cameraManager ?: return null
        return runCatching {
            cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facingBack = chars.get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_BACK
                hasFlash && facingBack
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun sampleInternetSummary(): String {
        val cm = connectivityManager ?: return "OFFLINE"
        val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
            ?: return "OFFLINE"
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return "OFFLINE"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                val wifiInfo = caps.transportInfo as? WifiInfo
                val ssid = wifiInfo?.ssid?.removeSurrounding("\"")?.trim()
                if (!ssid.isNullOrBlank() && ssid != "<unknown ssid>") {
                    "WI-FI · ${ssid.uppercase()}"
                } else {
                    "WI-FI"
                }
            }

            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR DATA"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
            else -> "ONLINE"
        }
    }

    @SuppressLint("MissingPermission")
    private fun sampleBluetoothSummary(permitted: Boolean): String {
        if (!permitted) return "GRANT REQUIRED"
        val adapter = bluetoothManager?.adapter ?: return "UNAVAILABLE"
        if (!adapter.isEnabled) {
            connectedBtAudioName = null
            return "OFF"
        }

        val a2dpConnected = runCatching {
            adapter.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothAdapter.STATE_CONNECTED
        }.getOrDefault(false)
        val headsetConnected = runCatching {
            adapter.getProfileConnectionState(BluetoothProfile.HEADSET) == BluetoothAdapter.STATE_CONNECTED
        }.getOrDefault(false)

        if (a2dpConnected || headsetConnected) {
            queryConnectedAudioDeviceName(adapter)
            return connectedBtAudioName?.let { "ON · ${it.uppercase()}" } ?: "ON · AUDIO CONNECTED"
        }
        connectedBtAudioName = null
        return "ON"
    }

    @SuppressLint("MissingPermission")
    private fun queryConnectedAudioDeviceName(adapter: BluetoothAdapter) {
        runCatching {
            adapter.getProfileProxy(
                context.applicationContext,
                object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                        val name = runCatching {
                            proxy.connectedDevices.firstOrNull()?.name
                        }.getOrNull()
                        if (!name.isNullOrBlank()) {
                            connectedBtAudioName = name
                            _controlsState.update { it.copy(bluetoothSummary = "ON · ${name.uppercase()}") }
                        }
                        runCatching { adapter.closeProfileProxy(profile, proxy) }
                    }

                    override fun onServiceDisconnected(profile: Int) = Unit
                },
                BluetoothProfile.A2DP,
            )
        }
    }
}

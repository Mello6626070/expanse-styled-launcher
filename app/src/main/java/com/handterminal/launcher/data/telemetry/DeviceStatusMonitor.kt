package com.handterminal.launcher.data.telemetry

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.handterminal.launcher.domain.model.DeviceStatus
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Samples live battery, network, next alarm, storage, and memory telemetry while the launcher is
 * in the foreground, pausing all receivers and tickers on [stop].
 */
class DeviceStatusMonitor(
    private val context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val tickerIntervalMs: Long = DEFAULT_TICK_INTERVAL_MS,
) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val alarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    private val activityManager =
        context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    private val telephonyManager =
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    private val _deviceStatus = MutableStateFlow(
        DeviceStatus(modelName = Build.MODEL.orEmpty()),
    )

    /** Reactive stream of hardware and network status for Home and TopStatusBar. */
    val deviceStatus: StateFlow<DeviceStatus> = _deviceStatus.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var pollingJob: Job? = null
    private var started = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                applyBatteryIntent(intent)
            }
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshNetwork()
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities,
        ) {
            applyNetworkCapabilities(networkCapabilities)
        }

        override fun onLost(network: Network) {
            refreshNetwork()
        }
    }

    /** Starts battery/network listeners and the foreground-only storage/memory ticker. */
    fun start() {
        if (started) return
        started = true

        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val stickyBattery = runCatching {
            ContextCompat.registerReceiver(
                context,
                batteryReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
        }.getOrNull()
        if (stickyBattery != null) {
            applyBatteryIntent(stickyBattery)
        }

        runCatching {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
        }

        refreshNow()

        pollingJob?.cancel()
        pollingJob = scope.launch {
            while (isActive) {
                delay(tickerIntervalMs)
                sampleStorageMemoryAndAlarm()
            }
        }
    }

    /** Unregisters system callbacks and cancels foreground telemetry polling. */
    fun stop() {
        if (!started) return
        started = false
        pollingJob?.cancel()
        pollingJob = null
        runCatching { context.unregisterReceiver(batteryReceiver) }
        runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
    }

    /** Toggles expanded state of the Home DEVICE card. */
    fun setDeviceCardExpanded(expanded: Boolean) {
        _deviceStatus.update { it.copy(expanded = expanded) }
    }

    /** Forces an immediate snapshot of network, storage, memory, and next alarm. */
    fun refreshNow() {
        refreshNetwork()
        sampleStorageMemoryAndAlarm()
    }

    private fun applyBatteryIntent(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val percent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale.toFloat()).toInt().coerceIn(0, 100)
        } else {
            _deviceStatus.value.batteryPercent
        }
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        _deviceStatus.update {
            it.copy(
                modelName = Build.MODEL.orEmpty(),
                batteryPercent = percent,
                isCharging = charging,
            )
        }
    }

    private fun refreshNetwork() {
        val cm = connectivityManager
        if (cm == null) {
            _deviceStatus.update { it.copy(networkSummary = "OFFLINE", signalBars = 0) }
            return
        }
        val caps = runCatching {
            cm.getNetworkCapabilities(cm.activeNetwork)
        }.getOrNull()
        applyNetworkCapabilities(caps)
    }

    private fun applyNetworkCapabilities(caps: NetworkCapabilities?) {
        if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            _deviceStatus.update { it.copy(networkSummary = "OFFLINE", signalBars = 0) }
            return
        }

        val summary = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WI-FI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> resolveCellularLabel()
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETH"
            else -> "ONLINE"
        }

        val rssi = caps.signalStrength
        val bars = when {
            rssi != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED && rssi < 0 -> when {
                rssi >= -55 -> 4
                rssi >= -68 -> 3
                rssi >= -80 -> 2
                else -> 1
            }

            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 4
            else -> 3
        }

        _deviceStatus.update { it.copy(networkSummary = summary, signalBars = bars) }
    }

    @SuppressLint("MissingPermission")
    private fun resolveCellularLabel(): String {
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState) return "CELL"
        val networkType = runCatching { telephonyManager?.dataNetworkType }.getOrNull() ?: return "CELL"
        return when (networkType) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G"
            TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
            TelephonyManager.NETWORK_TYPE_HSPAP,
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_UMTS,
            -> "3G"
            else -> "CELL"
        }
    }

    private fun sampleStorageMemoryAndAlarm() {
        val storage = runCatching {
            val stats = StatFs(Environment.getDataDirectory().path)
            val total = stats.totalBytes.coerceAtLeast(1L)
            val used = (total - stats.availableBytes).coerceAtLeast(0L)
            "${formatGigabytes(used)}/${formatGigabytes(total)} GB"
        }.getOrDefault("--")

        val memory = runCatching {
            val info = ActivityManager.MemoryInfo()
            activityManager?.getMemoryInfo(info)
            if (info.totalMem > 0L) {
                val used = (info.totalMem - info.availMem).coerceAtLeast(0L)
                "${formatDecimalGigabytes(used)}/${formatDecimalGigabytes(info.totalMem)} GB"
            } else {
                "--"
            }
        }.getOrDefault("--")

        val nextAlarm = runCatching {
            alarmManager?.nextAlarmClock?.triggerTime?.let { triggerMs ->
                Instant.ofEpochMilli(triggerMs)
                    .atZone(ZoneId.systemDefault())
                    .format(ALARM_TIME_FORMATTER)
            }
        }.getOrNull()

        _deviceStatus.update {
            it.copy(
                modelName = Build.MODEL.orEmpty(),
                storageSummary = storage,
                memorySummary = memory,
                nextAlarm = nextAlarm,
            )
        }
    }

    companion object {
        private const val DEFAULT_TICK_INTERVAL_MS = 5_000L
        private const val BYTES_PER_GB = 1024.0 * 1024.0 * 1024.0
        private val ALARM_TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

        private fun formatGigabytes(bytes: Long): String =
            String.format(Locale.US, "%.0f", bytes / BYTES_PER_GB)

        private fun formatDecimalGigabytes(bytes: Long): String =
            String.format(Locale.US, "%.1f", bytes / BYTES_PER_GB)
    }
}

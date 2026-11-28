package com.handterminal.launcher.data.telemetry

import android.app.ActivityManager
import android.app.Application
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import com.handterminal.launcher.data.comms.NotificationBridge
import com.handterminal.launcher.domain.model.MediaState
import com.handterminal.launcher.domain.model.NotificationItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowStatFs

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DeviceStatusAndNotificationBridgeTest {

    private lateinit var context: Application

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        NotificationBridge.reset()
        ShadowStatFs.reset()
    }

    @After
    fun tearDown() {
        NotificationBridge.reset()
        ShadowStatFs.reset()
    }

    @Test
    fun deviceStatusMonitorSamplesModelStorageMemoryAndBatteryAndStopsCleanly() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val gb = 1024L * 1024L * 1024L
        ShadowStatFs.registerStats(Environment.getDataDirectory().path, 128, 64, 64)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        Shadows.shadowOf(am).setMemoryInfo(
            ActivityManager.MemoryInfo().apply {
                totalMem = 8L * gb
                availMem = 3L * gb
            },
        )

        val batteryIntent = Intent(Intent.ACTION_BATTERY_CHANGED).apply {
            putExtra(BatteryManager.EXTRA_LEVEL, 84)
            putExtra(BatteryManager.EXTRA_SCALE, 100)
            putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_CHARGING)
        }
        @Suppress("DEPRECATION")
        context.sendStickyBroadcast(batteryIntent)

        val monitor = DeviceStatusMonitor(
            context = context,
            dispatcher = dispatcher,
            tickerIntervalMs = 5_000L,
        )

        try {
            monitor.start()
            runCurrent()

            val status = monitor.deviceStatus.value
            assertEquals(Build.MODEL.orEmpty(), status.modelName)
            assertEquals(84, status.batteryPercent)
            assertTrue(status.isCharging)
            assertTrue(status.storageSummary != "--")
            assertEquals("5.0/8.0 GB", status.memorySummary)

            // Verify stop cancels coroutine polling and can be restarted cleanly
            monitor.stop()
            advanceTimeBy(15_000L)
            runCurrent()

            monitor.start()
            runCurrent()
            assertNotNull(monitor.deviceStatus.value)
        } finally {
            monitor.stop()
        }
    }

    @Test
    fun notificationBridgeClassifiesAppsVsSystemAndTracksMediaAndDismissals() {
        assertFalse(
            NotificationBridge.isSystemNotification(
                packageName = "org.thoughtcrime.securesms",
                flags = 0,
                uid = Process.FIRST_APPLICATION_UID + 10,
            ),
        )
        assertTrue(
            NotificationBridge.isSystemNotification(
                packageName = "com.spotify.music",
                flags = Notification.FLAG_ONGOING_EVENT,
                uid = Process.FIRST_APPLICATION_UID + 20,
            ),
        )
        assertTrue(
            NotificationBridge.isSystemNotification(
                packageName = "android",
                flags = 0,
                uid = Process.SYSTEM_UID,
            ),
        )

        val appItem = NotificationItem(
            key = "k1",
            packageName = "com.example.chat",
            appLabel = "Signal",
            title = "Alex",
            text = "Docking complete",
            timestampMs = 1000L,
            isSystem = false,
        )
        val sysItem = NotificationItem(
            key = "k2",
            packageName = "android",
            appLabel = "Android System",
            title = "USB debugging",
            text = "Connected",
            timestampMs = 2000L,
            isSystem = true,
            isOngoing = true,
        )

        NotificationBridge.updateActiveNotifications(listOf(appItem, sysItem))
        assertEquals(2, NotificationBridge.notifications.value.size)

        var dismissedKey: String? = null
        var clearedAll = false
        NotificationBridge.setActionHandlersForTest(
            onCancel = { dismissedKey = it },
            onCancelAll = { clearedAll = true },
        )

        NotificationBridge.dismissNotification("k1")
        assertEquals("k1", dismissedKey)
        assertEquals(listOf("k2"), NotificationBridge.notifications.value.map { it.key })

        NotificationBridge.clearAllNotifications()
        assertTrue(clearedAll)
        assertTrue(NotificationBridge.notifications.value.isEmpty())

        var toggled = false
        var skippedNext = false
        var skippedPrev = false
        NotificationBridge.updateMediaState(
            MediaState(title = "Track One", artist = "Artist", isPlaying = true),
        )
        NotificationBridge.setMediaHandlersForTest(
            onPlayPause = { toggled = true },
            onNext = { skippedNext = true },
            onPrevious = { skippedPrev = true },
        )
        assertEquals("Track One", NotificationBridge.mediaState.value?.title)
        NotificationBridge.toggleMediaPlayPause()
        NotificationBridge.mediaNext()
        NotificationBridge.mediaPrevious()
        assertTrue(toggled && skippedNext && skippedPrev)

        NotificationBridge.updateMediaState(null)
        assertNull(NotificationBridge.mediaState.value)
    }
}

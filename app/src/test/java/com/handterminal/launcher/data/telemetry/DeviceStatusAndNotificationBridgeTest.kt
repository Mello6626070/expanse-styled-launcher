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
import android.app.PendingIntent
import android.app.RemoteInput
import com.handterminal.launcher.data.comms.NotificationBridge
import com.handterminal.launcher.data.comms.NotificationReplyAction
import com.handterminal.launcher.data.comms.TerminalNotificationListener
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
import org.junit.Assert.assertSame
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
        val initialList = NotificationBridge.notifications.value
        NotificationBridge.updateActiveNotifications(listOf(appItem, sysItem))
        assertSame(initialList, NotificationBridge.notifications.value)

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

    @Test
    fun notificationBridgeOpenNotificationAndReplyHandlers() {
        var openedKey: String? = null
        var repliedKey: String? = null
        var repliedMsg: String? = null

        NotificationBridge.setOpenHandlerForTest { key ->
            openedKey = key
            true
        }
        NotificationBridge.setReplyHandlerForTest { key, text ->
            repliedKey = key
            repliedMsg = text
            true
        }

        val openSuccess = NotificationBridge.openNotification("k1", context, "com.example.chat")
        assertTrue(openSuccess)
        assertEquals("k1", openedKey)

        val replySuccess = NotificationBridge.sendReply(context, "k1", "Acknowledged")
        assertTrue(replySuccess)
        assertEquals("k1", repliedKey)
        assertEquals("Acknowledged", repliedMsg)
    }

    @Test
    @Suppress("DEPRECATION")
    fun terminalNotificationListenerFindReplyActionDetectsRemoteInput() {
        val listener = TerminalNotificationListener()
        val emptyNotification = Notification()
        assertNull(listener.findReplyAction(emptyNotification))

        val remoteInput = RemoteInput.Builder("reply_key")
            .setLabel("Reply")
            .build()
        val intent = Intent("com.example.REPLY")
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val action = Notification.Action.Builder(0, "Reply", pendingIntent)
            .addRemoteInput(remoteInput)
            .build()

        val notificationWithAction = Notification.Builder(context)
            .setContentTitle("Chat")
            .setContentText("Incoming message")
            .addAction(action)
            .build()

        val replyPair = listener.findReplyAction(notificationWithAction)
        assertNotNull(replyPair)
        assertEquals("reply_key", replyPair?.second?.resultKey)
    }

    @Test
    fun sendReplyDispatchesRemoteInputResultsToMutablePendingIntent() {
        val remoteInput = RemoteInput.Builder("reply_key")
            .setLabel("Reply")
            .build()
        val baseIntent = Intent("com.example.REPLY").setPackage(context.packageName)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pendingIntent = PendingIntent.getBroadcast(context, 42, baseIntent, flags)
        val item = NotificationItem(
            key = "msg-1",
            packageName = "com.example.chat",
            appLabel = "Chat",
            title = "Alex",
            text = "Hello",
            canReply = true,
        )
        NotificationBridge.updateActiveNotifications(
            items = listOf(item),
            replies = mapOf(
                "msg-1" to NotificationReplyAction(
                    actionIntent = pendingIntent,
                    remoteInputs = listOf(remoteInput),
                    resultKey = "reply_key",
                ),
            ),
        )

        val sent = NotificationBridge.sendReply(context, "msg-1", "On my way")
        assertTrue(sent)

        val broadcasts = Shadows.shadowOf(context).broadcastIntents
        val delivered = broadcasts.lastOrNull { it.action == "com.example.REPLY" }
        assertNotNull(delivered)
        val results = RemoteInput.getResultsFromIntent(delivered)
        assertNotNull(results)
        assertEquals("On my way", results?.getCharSequence("reply_key")?.toString())
    }
}

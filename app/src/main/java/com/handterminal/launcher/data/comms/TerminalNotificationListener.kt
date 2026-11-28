package com.handterminal.launcher.data.comms

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.handterminal.launcher.domain.model.NotificationItem
import java.util.concurrent.ConcurrentHashMap

/**
 * System [NotificationListenerService] feeding live notifications and active [MediaController]
 * playback sessions into [NotificationBridge].
 */
class TerminalNotificationListener : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private var trackedController: MediaController? = null
    private val appLabelCache = ConcurrentHashMap<String, String>()

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            NotificationBridge.updateMediaController(trackedController)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            NotificationBridge.updateMediaController(trackedController)
        }

        override fun onSessionDestroyed() {
            refreshMediaSessions()
        }
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        applyMediaControllers(controllers.orEmpty())
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationBridge.attachListener(this)
        syncNotifications()

        mediaSessionManager = getSystemService(MediaSessionManager::class.java)
        val component = ComponentName(this, TerminalNotificationListener::class.java)
        runCatching {
            mediaSessionManager?.addOnActiveSessionsChangedListener(sessionsListener, component)
        }
        refreshMediaSessions()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        trackedController?.unregisterCallback(controllerCallback)
        trackedController = null
        runCatching {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsListener)
        }
        NotificationBridge.detachListener(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        syncNotifications()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        syncNotifications()
    }

    private fun syncNotifications() {
        val active = runCatching { activeNotifications }.getOrNull().orEmpty()
        val intents = HashMap<String, PendingIntent>(active.size)
        val items = active.mapNotNull { sbn ->
            if (sbn.packageName == packageName) return@mapNotNull null
            val notification = sbn.notification ?: return@mapNotNull null
            if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) {
                return@mapNotNull null
            }

            val extras = notification.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = (
                extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)
                    ?: extras?.getCharSequence(Notification.EXTRA_TEXT)
                )?.toString().orEmpty()

            if (title.isBlank() && text.isBlank()) return@mapNotNull null

            notification.contentIntent?.let { intents[sbn.key] = it }

            val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
            val isSystem = NotificationBridge.isSystemNotification(
                packageName = sbn.packageName,
                flags = notification.flags,
                uid = sbn.uid,
            )

            NotificationItem(
                key = sbn.key,
                packageName = sbn.packageName,
                appLabel = resolveAppLabel(sbn.packageName),
                title = title.ifBlank { resolveAppLabel(sbn.packageName) },
                text = text,
                timestampMs = sbn.postTime,
                isSystem = isSystem,
                isOngoing = isOngoing,
            )
        }
        NotificationBridge.updateActiveNotifications(items, intents)
    }

    private fun refreshMediaSessions() {
        val component = ComponentName(this, TerminalNotificationListener::class.java)
        val controllers = runCatching {
            mediaSessionManager?.getActiveSessions(component)
        }.getOrNull().orEmpty()
        applyMediaControllers(controllers)
    }

    private fun applyMediaControllers(controllers: List<MediaController>) {
        val preferred = controllers.firstOrNull { controller ->
            val state = controller.playbackState?.state
            state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
        } ?: controllers.firstOrNull()

        if (trackedController?.sessionToken != preferred?.sessionToken) {
            trackedController?.unregisterCallback(controllerCallback)
            trackedController = preferred
            trackedController?.registerCallback(controllerCallback)
        }
        NotificationBridge.updateMediaController(preferred)
    }

    private fun resolveAppLabel(pkg: String): String {
        appLabelCache[pkg]?.let { return it }
        val resolved = runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(pkg).ifBlank { pkg }
        appLabelCache[pkg] = resolved
        return resolved
    }
}

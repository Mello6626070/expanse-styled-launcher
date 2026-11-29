package com.handterminal.launcher.data.comms

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.handterminal.launcher.domain.model.NotificationItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * System [NotificationListenerService] feeding live notifications and active [MediaController]
 * playback sessions into [NotificationBridge].
 */
class TerminalNotificationListener : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private var trackedController: MediaController? = null
    private val appLabelCache = ConcurrentHashMap<String, String>()
    private var scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var syncJob: Job? = null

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
        scope.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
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
        syncJob?.cancel()
        scope.cancel()
        trackedController?.unregisterCallback(controllerCallback)
        trackedController = null
        runCatching {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsListener)
        }
        NotificationBridge.detachListener(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        scheduleSyncNotifications()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        scheduleSyncNotifications()
    }

    private fun scheduleSyncNotifications() {
        if (syncJob?.isActive == true) return
        syncJob = scope.launch {
            delay(100L)
            syncNotifications()
        }
    }

    private fun syncNotifications() {
        val active = runCatching { activeNotifications }.getOrNull().orEmpty()
        val intents = HashMap<String, PendingIntent>(active.size)
        val replies = HashMap<String, NotificationReplyAction>(active.size)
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
            val autoCancel = (notification.flags and Notification.FLAG_AUTO_CANCEL) != 0
            val isSystem = NotificationBridge.isSystemNotification(
                packageName = sbn.packageName,
                flags = notification.flags,
                uid = sbn.uid,
            )

            val replyPair = findReplyAction(notification)
            val canReply = replyPair != null
            if (replyPair != null) {
                val (action, remoteInput) = replyPair
                replies[sbn.key] = NotificationReplyAction(
                    actionIntent = action.actionIntent,
                    remoteInputs = action.remoteInputs?.toList().orEmpty().ifEmpty { listOf(remoteInput) },
                    resultKey = remoteInput.resultKey,
                )
            } else if (notification.category == Notification.CATEGORY_MESSAGE) {
                Log.d("TerminalNotifListener", "No RemoteInput action found for message pkg=${sbn.packageName} actions=${notification.actions?.size ?: 0}")
            }

            NotificationItem(
                key = sbn.key,
                packageName = sbn.packageName,
                appLabel = resolveAppLabel(sbn.packageName),
                title = title.ifBlank { resolveAppLabel(sbn.packageName) },
                text = text,
                timestampMs = sbn.postTime,
                isSystem = isSystem,
                isOngoing = isOngoing,
                autoCancel = autoCancel,
                canReply = canReply,
                replyLabel = replyPair?.first?.title?.toString()?.ifBlank { "REPLY" } ?: "REPLY",
            )
        }
        NotificationBridge.updateActiveNotifications(items, intents, replies)
    }

    internal fun findReplyAction(notification: Notification): Pair<Notification.Action, RemoteInput>? {
        findReplyInActions(notification.actions)?.let { return it }
        val wearableActions = Notification.WearableExtender(notification).actions
        if (wearableActions.isNotEmpty()) {
            return findReplyInActions(wearableActions.toTypedArray())
        }
        return null
    }

    private fun findReplyInActions(actions: Array<Notification.Action>?): Pair<Notification.Action, RemoteInput>? {
        if (actions == null) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            for (action in actions) {
                if (action.actionIntent == null) continue
                if (action.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY) {
                    val input = action.remoteInputs?.firstOrNull { it.allowFreeFormInput && it.resultKey.isNotBlank() }
                        ?: action.remoteInputs?.firstOrNull { it.resultKey.isNotBlank() }
                    if (input != null) return action to input
                }
            }
        }
        for (action in actions) {
            if (action.actionIntent == null) continue
            val input = action.remoteInputs?.firstOrNull { it.allowFreeFormInput && it.resultKey.isNotBlank() }
            if (input != null) return action to input
        }
        for (action in actions) {
            if (action.actionIntent == null) continue
            val input = action.remoteInputs?.firstOrNull { it.resultKey.isNotBlank() }
            if (input != null) return action to input
        }
        return null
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

package com.handterminal.launcher.data.comms

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.util.Log
import com.handterminal.launcher.domain.model.MediaState
import com.handterminal.launcher.domain.model.NotificationItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/** Stored pending action and remote input metadata needed to reply to a notification. */
data class NotificationReplyAction(
    val actionIntent: PendingIntent,
    val remoteInputs: List<RemoteInput>,
    val resultKey: String,
)

/**
 * Singleton state bridge populated by [TerminalNotificationListener] for active notifications,
 * content intents, and active [MediaController] transport sessions.
 */
object NotificationBridge {
    private const val TAG = "NotificationBridge"
    private val _notifications = MutableStateFlow<List<NotificationItem>>(emptyList())
    val notifications: StateFlow<List<NotificationItem>> = _notifications.asStateFlow()

    private val _mediaState = MutableStateFlow<MediaState?>(null)
    val mediaState: StateFlow<MediaState?> = _mediaState.asStateFlow()

    private val _listenerConnected = MutableStateFlow(false)
    val listenerConnected: StateFlow<Boolean> = _listenerConnected.asStateFlow()

    private val contentIntents = ConcurrentHashMap<String, PendingIntent>()
    private val replyActions = ConcurrentHashMap<String, NotificationReplyAction>()
    private var activeListener: TerminalNotificationListener? = null
    private var activeMediaController: MediaController? = null

    private var testCancelHandler: ((String) -> Unit)? = null
    private var testCancelAllHandler: (() -> Unit)? = null
    private var testPlayPauseHandler: (() -> Unit)? = null
    private var testNextHandler: (() -> Unit)? = null
    private var testPreviousHandler: (() -> Unit)? = null
    private var testOpenHandler: ((String) -> Boolean)? = null
    private var testReplyHandler: ((String, String) -> Boolean)? = null

    /** Returns true when Notification Listener access is enabled for [TerminalNotificationListener]. */
    fun isNotificationAccessGranted(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners",
        ).orEmpty()
        if (enabled.isBlank()) return false
        val component = ComponentName(context, TerminalNotificationListener::class.java)
        return enabled.split(':').any { token ->
            token.equals(component.flattenToString(), ignoreCase = true) ||
                token.equals(component.flattenToShortString(), ignoreCase = true)
        }
    }

    /**
     * Requests system rebind for [TerminalNotificationListener] when permission is granted
     * but the listener is not yet connected, and samples active media sessions as fallback.
     */
    fun ensureListenerBound(context: Context) {
        if (!isNotificationAccessGranted(context)) return
        val component = ComponentName(context, TerminalNotificationListener::class.java)
        if (!_listenerConnected.value) {
            runCatching { NotificationListenerService.requestRebind(component) }
            val msm = context.getSystemService(MediaSessionManager::class.java)
            val controllers = runCatching { msm?.getActiveSessions(component) }.getOrNull().orEmpty()
            if (controllers.isNotEmpty()) {
                val preferred = controllers.firstOrNull {
                    val s = it.playbackState?.state
                    s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING
                } ?: controllers.firstOrNull()
                updateMediaController(preferred)
            }
        }
    }

    /** Classifies notifications into SYSTEM vs APPS categories. */
    fun isSystemNotification(packageName: String, flags: Int, uid: Int): Boolean {
        if ((flags and Notification.FLAG_ONGOING_EVENT) != 0) return true
        if (packageName == "android" || packageName.startsWith("com.android.systemui")) return true
        return uid in 0 until Process.FIRST_APPLICATION_UID
    }

    internal fun attachListener(listener: TerminalNotificationListener) {
        activeListener = listener
        _listenerConnected.value = true
    }

    internal fun detachListener(listener: TerminalNotificationListener) {
        if (activeListener === listener) {
            activeListener = null
            _listenerConnected.value = false
            activeMediaController = null
            _mediaState.value = null
        }
    }

    /** Replaces the active notification snapshot and prunes stale [PendingIntent] references. */
    fun updateActiveNotifications(
        items: List<NotificationItem>,
        intents: Map<String, PendingIntent> = emptyMap(),
        replies: Map<String, NotificationReplyAction> = emptyMap(),
    ) {
        val sorted = items.sortedByDescending { it.timestampMs }
        val current = _notifications.value
        if (current.size == sorted.size && current == sorted) {
            contentIntents.putAll(intents)
            replyActions.putAll(replies)
            return
        }
        _notifications.value = sorted
        val activeKeys = sorted.mapTo(HashSet(sorted.size)) { it.key }
        contentIntents.keys.retainAll(activeKeys)
        replyActions.keys.retainAll(activeKeys)
        intents.forEach { (key, intent) -> contentIntents[key] = intent }
        replies.forEach { (key, reply) -> replyActions[key] = reply }
    }

    /** Updates tracked [MediaState] and active [MediaController] reference. */
    fun updateMediaController(controller: MediaController?) {
        activeMediaController = controller
        _mediaState.value = controller?.let(::extractMediaState)
    }

    /** Updates tracked [MediaState] directly (used by controller callbacks and tests). */
    fun updateMediaState(state: MediaState?) {
        _mediaState.value = state
    }

    /** Dismisses a single notification by [key] when permitted. */
    fun dismissNotification(key: String) {
        testCancelHandler?.invoke(key)
        runCatching { activeListener?.cancelNotification(key) }
        contentIntents.remove(key)
        replyActions.remove(key)
        _notifications.value = _notifications.value.filterNot { it.key == key }
    }

    /** Dismisses all dismissible notifications via the bound listener. */
    fun clearAllNotifications() {
        testCancelAllHandler?.invoke()
        runCatching { activeListener?.cancelAllNotifications() }
        contentIntents.clear()
        replyActions.clear()
        _notifications.value = emptyList()
    }

    /** Fires the stored [PendingIntent] for [key] if present, or launches the target app. */
    fun openNotification(
        key: String,
        context: Context? = null,
        packageName: String? = null,
    ): Boolean {
        testOpenHandler?.let { return it.invoke(key) }
        val pendingIntent = contentIntents[key]
        var launched = false
        if (pendingIntent != null) {
            launched = runCatching {
                val senderContext = activeListener ?: context
                if (senderContext != null) {
                    val options = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && pendingIntent.isActivity) {
                        ActivityOptions.makeBasic()
                            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                            .toBundle()
                    } else {
                        null
                    }
                    if (options != null) {
                        pendingIntent.send(senderContext, 0, null, null, null, null, options)
                    } else {
                        pendingIntent.send()
                    }
                } else {
                    pendingIntent.send()
                }
                true
            }.onFailure { err ->
                Log.w(TAG, "openNotification pendingIntent failed for key=$key", err)
            }.getOrDefault(false)
        }
        if (!launched && context != null && !packageName.isNullOrBlank()) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                launched = runCatching {
                    context.startActivity(launchIntent)
                    true
                }.onFailure { err ->
                    Log.w(TAG, "openNotification fallback launch failed for pkg=$packageName", err)
                }.getOrDefault(false)
            }
        }
        return launched
    }

    /** Delivers [replyText] to the notification's [RemoteInput] action. */
    fun sendReply(
        context: Context,
        key: String,
        replyText: String,
    ): Boolean {
        testReplyHandler?.let { return it.invoke(key, replyText) }
        val replyAction = replyActions[key]
        if (replyAction == null) {
            Log.w(TAG, "sendReply missing reply action for key=$key")
            return false
        }
        val senderContext = activeListener ?: context
        return runCatching {
            val intent = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            val bundle = Bundle()
            bundle.putCharSequence(replyAction.resultKey, replyText)
            RemoteInput.addResultsToIntent(replyAction.remoteInputs.toTypedArray(), intent, bundle)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                RemoteInput.setResultsSource(intent, RemoteInput.SOURCE_FREE_FORM_INPUT)
            }
            val pendingIntent = replyAction.actionIntent
            val isActivity = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && pendingIntent.isActivity
            val options = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && isActivity) {
                ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                    .toBundle()
            } else {
                null
            }
            if (options != null) {
                pendingIntent.send(senderContext, 0, intent, null, null, null, options)
            } else {
                pendingIntent.send(senderContext, 0, intent)
            }
            Log.d(TAG, "sendReply dispatched for key=$key resultKey=${replyAction.resultKey}")
            true
        }.onFailure { err ->
            Log.e(TAG, "sendReply failed for key=$key", err)
        }.getOrDefault(false)
    }

    /** Sends play or pause transport control to the active media session. */
    fun toggleMediaPlayPause() {
        testPlayPauseHandler?.let {
            it.invoke()
            return
        }
        val controller = activeMediaController ?: return
        val controls = controller.transportControls
        val isPlaying = isControllerPlaying(controller)
        if (isPlaying) {
            controls.pause()
        } else {
            controls.play()
        }
    }

    /** Skips to the next track on the active media session. */
    fun mediaNext() {
        testNextHandler?.let {
            it.invoke()
            return
        }
        activeMediaController?.transportControls?.skipToNext()
    }

    /** Skips to the previous track on the active media session. */
    fun mediaPrevious() {
        testPreviousHandler?.let {
            it.invoke()
            return
        }
        activeMediaController?.transportControls?.skipToPrevious()
    }

    internal fun extractMediaState(controller: MediaController): MediaState? {
        val metadata = controller.metadata
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: ""
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        if (title.isBlank() && artist.isBlank()) return null
        return MediaState(
            title = title.ifBlank { controller.packageName },
            artist = artist,
            packageName = controller.packageName,
            isPlaying = isControllerPlaying(controller),
        )
    }

    private fun isControllerPlaying(controller: MediaController): Boolean {
        val state = controller.playbackState?.state ?: return false
        return state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
    }

    internal fun setActionHandlersForTest(
        onCancel: (String) -> Unit,
        onCancelAll: () -> Unit,
    ) {
        testCancelHandler = onCancel
        testCancelAllHandler = onCancelAll
    }

    internal fun setOpenHandlerForTest(onOpen: (String) -> Boolean) {
        testOpenHandler = onOpen
    }

    internal fun setReplyHandlerForTest(onReply: (String, String) -> Boolean) {
        testReplyHandler = onReply
    }

    internal fun setMediaHandlersForTest(
        onPlayPause: () -> Unit,
        onNext: () -> Unit,
        onPrevious: () -> Unit,
    ) {
        testPlayPauseHandler = onPlayPause
        testNextHandler = onNext
        testPreviousHandler = onPrevious
    }

    internal fun reset() {
        _notifications.value = emptyList()
        _mediaState.value = null
        _listenerConnected.value = false
        contentIntents.clear()
        replyActions.clear()
        activeListener = null
        activeMediaController = null
        testCancelHandler = null
        testCancelAllHandler = null
        testPlayPauseHandler = null
        testNextHandler = null
        testPreviousHandler = null
        testOpenHandler = null
        testReplyHandler = null
    }
}

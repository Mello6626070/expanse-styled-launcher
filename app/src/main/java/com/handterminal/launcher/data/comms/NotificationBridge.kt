package com.handterminal.launcher.data.comms

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Process
import android.provider.Settings
import com.handterminal.launcher.domain.model.MediaState
import com.handterminal.launcher.domain.model.NotificationItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Singleton state bridge populated by [TerminalNotificationListener] for active notifications,
 * content intents, and active [MediaController] transport sessions.
 */
object NotificationBridge {
    private val _notifications = MutableStateFlow<List<NotificationItem>>(emptyList())
    val notifications: StateFlow<List<NotificationItem>> = _notifications.asStateFlow()

    private val _mediaState = MutableStateFlow<MediaState?>(null)
    val mediaState: StateFlow<MediaState?> = _mediaState.asStateFlow()

    private val _listenerConnected = MutableStateFlow(false)
    val listenerConnected: StateFlow<Boolean> = _listenerConnected.asStateFlow()

    private val contentIntents = ConcurrentHashMap<String, PendingIntent>()
    private var activeListener: TerminalNotificationListener? = null
    private var activeMediaController: MediaController? = null

    private var testCancelHandler: ((String) -> Unit)? = null
    private var testCancelAllHandler: (() -> Unit)? = null
    private var testPlayPauseHandler: (() -> Unit)? = null
    private var testNextHandler: (() -> Unit)? = null
    private var testPreviousHandler: (() -> Unit)? = null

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
    ) {
        _notifications.value = items.sortedByDescending { it.timestampMs }
        val activeKeys = items.mapTo(HashSet(items.size)) { it.key }
        contentIntents.keys.retainAll(activeKeys)
        intents.forEach { (key, intent) -> contentIntents[key] = intent }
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
        _notifications.value = _notifications.value.filterNot { it.key == key }
    }

    /** Dismisses all dismissible notifications via the bound listener. */
    fun clearAllNotifications() {
        testCancelAllHandler?.invoke()
        runCatching { activeListener?.cancelAllNotifications() }
        contentIntents.clear()
        _notifications.value = emptyList()
    }

    /** Fires the stored [PendingIntent] for [key] if present. */
    fun openNotification(key: String): Boolean {
        val pendingIntent = contentIntents[key] ?: return false
        return runCatching {
            pendingIntent.send()
            true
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
        activeListener = null
        activeMediaController = null
        testCancelHandler = null
        testCancelAllHandler = null
        testPlayPauseHandler = null
        testNextHandler = null
        testPreviousHandler = null
    }
}

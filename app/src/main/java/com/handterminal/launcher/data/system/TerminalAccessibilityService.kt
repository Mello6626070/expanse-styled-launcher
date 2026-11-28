package com.handterminal.launcher.data.system

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

/**
 * Optional accessibility service powering double-tap screen lock and swipe-down notification
 * shade expansion without requesting device admin privileges.
 */
class TerminalAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        _connected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        if (instanceRef?.get() === this) {
            instanceRef = null
            _connected.value = false
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instanceRef?.get() === this) {
            instanceRef = null
            _connected.value = false
        }
        super.onDestroy()
    }

    companion object {
        private var instanceRef: WeakReference<TerminalAccessibilityService>? = null
        private val _connected = MutableStateFlow(false)

        /** Emits true while the system accessibility service is bound. */
        val connected: StateFlow<Boolean> = _connected.asStateFlow()

        /** Performs global screen lock when connected; returns false if unavailable. */
        fun lockScreen(): Boolean {
            val service = instanceRef?.get() ?: return false
            return runCatching {
                service.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            }.getOrDefault(false)
        }

        /** Expands the Android notification shade when connected; returns false if unavailable. */
        fun expandNotifications(): Boolean {
            val service = instanceRef?.get() ?: return false
            return runCatching {
                service.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            }.getOrDefault(false)
        }

        /** Checks whether this service is enabled in system Accessibility settings. */
        fun isEnabled(context: Context): Boolean {
            if (_connected.value) return true
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ).orEmpty()
            if (enabled.isBlank()) return false
            val component = ComponentName(context, TerminalAccessibilityService::class.java)
            return enabled.split(':').any { token ->
                token.equals(component.flattenToString(), ignoreCase = true) ||
                    token.equals(component.flattenToShortString(), ignoreCase = true)
            }
        }
    }
}

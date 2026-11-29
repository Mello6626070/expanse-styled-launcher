package com.handterminal.launcher.data.apps

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.provider.Settings
import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.AppShortcutItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Discovers launchable applications via [LauncherApps], maintains incremental updates through
 * [LauncherApps.Callback], queries dynamic app shortcuts, and executes safe app launches.
 */
class AppRepository(
    private val context: Context,
    private val launcherApps: LauncherApps = context.getSystemService(LauncherApps::class.java),
    private val userHandle: UserHandle = Process.myUserHandle(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val startMainActivityAction: (ComponentName, UserHandle, Rect?) -> Unit = { component, user, bounds ->
        launcherApps.startMainActivity(component, user, bounds, null)
    },
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val stateMutex = Mutex()
    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    private var started = false

    /** Alphabetically sorted list of launchable apps on the active user profile. */
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            if (user == userHandle) {
                scope.launch { removePackage(packageName) }
            }
        }

        override fun onPackageAdded(packageName: String, user: UserHandle) {
            if (user == userHandle) {
                scope.launch { refreshPackage(packageName) }
            }
        }

        override fun onPackageChanged(packageName: String, user: UserHandle) {
            if (user == userHandle) {
                scope.launch { refreshPackage(packageName) }
            }
        }

        override fun onPackagesAvailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean,
        ) {
            if (user == userHandle) {
                scope.launch {
                    packageNames.forEach { refreshPackage(it) }
                }
            }
        }

        override fun onPackagesUnavailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean,
        ) {
            if (user == userHandle && !replacing) {
                scope.launch {
                    packageNames.forEach { removePackage(it) }
                }
            }
        }

        override fun onShortcutsChanged(
            packageName: String,
            shortcuts: MutableList<ShortcutInfo>,
            user: UserHandle,
        ) {
            if (user == userHandle) {
                scope.launch {
                    updatePackageShortcuts(packageName, shortcuts.map(::toShortcutItem))
                }
            }
        }
    }

    /** Registers [LauncherApps.Callback] and performs the initial app scan. */
    fun start() {
        if (!started) {
            started = true
            runCatching {
                launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
            }
        }
        scope.launch { refreshAll() }
    }

    /** Unregisters [LauncherApps.Callback] and cancels pending repository work. */
    fun stop() {
        if (started) {
            started = false
            runCatching { launcherApps.unregisterCallback(callback) }
        }
        scope.cancel()
    }

    /** Reloads the full activity list from [LauncherApps]. */
    suspend fun refreshAll() {
        val activities = runCatching {
            launcherApps.getActivityList(null, userHandle)
        }.getOrDefault(emptyList())

        val entries = activities
            .filter { it.applicationInfo.packageName != context.packageName }
            .map { info ->
                val pkg = info.applicationInfo.packageName
                toAppEntry(info, queryShortcuts(pkg))
            }
            .sortedBy { it.label.lowercase() }

        stateMutex.withLock {
            _apps.value = entries
        }
    }

    /** Incrementally refreshes activities and shortcuts for [packageName] only. */
    suspend fun refreshPackage(packageName: String) {
        if (packageName == context.packageName) return
        val pkgActivities = runCatching {
            launcherApps.getActivityList(packageName, userHandle)
        }.getOrDefault(emptyList())

        val shortcuts = if (pkgActivities.isNotEmpty()) queryShortcuts(packageName) else emptyList()
        val replacements = pkgActivities.map { toAppEntry(it, shortcuts) }

        stateMutex.withLock {
            val retained = _apps.value.filterNot { it.packageName == packageName }
            _apps.value = (retained + replacements).sortedBy { it.label.lowercase() }
        }
    }

    /** Removes all entries belonging to [packageName] without rescanning installed packages. */
    suspend fun removePackage(packageName: String) {
        stateMutex.withLock {
            _apps.value = _apps.value.filterNot { it.packageName == packageName }
        }
    }

    /** Updates cached shortcuts for [packageName] directly from a callback payload. */
    suspend fun updatePackageShortcuts(
        packageName: String,
        shortcuts: List<AppShortcutItem>,
    ) {
        val capped = shortcuts.take(MAX_SHORTCUTS_PER_APP)
        stateMutex.withLock {
            _apps.value = _apps.value.map { entry ->
                if (entry.packageName == packageName) entry.copy(shortcuts = capped) else entry
            }
        }
    }

    /** Queries dynamic, manifest, and pinned shortcuts for [packageName] when permitted. */
    fun queryShortcuts(packageName: String): List<AppShortcutItem> {
        val hasPermission = runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)
        if (!hasPermission) return emptyList()

        val query = LauncherApps.ShortcutQuery()
            .setPackage(packageName)
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
            )

        return runCatching {
            launcherApps.getShortcuts(query, userHandle)
                .orEmpty()
                .sortedBy { it.rank }
                .take(MAX_SHORTCUTS_PER_APP)
                .map(::toShortcutItem)
        }.getOrDefault(emptyList())
    }

    /**
     * Launches [app] via [LauncherApps.startMainActivity].
     * Catches [ActivityNotFoundException] and [SecurityException] to trigger an incremental refresh.
     */
    fun launchApp(
        app: AppEntry,
        sourceBounds: Rect? = null,
    ): Boolean {
        val component = if (app.activityName.isNotBlank()) {
            ComponentName(app.packageName, app.activityName)
        } else {
            val fallback = context.packageManager
                .getLaunchIntentForPackage(app.packageName)
                ?.component
            fallback ?: return false
        }

        return try {
            startMainActivityAction(component, userHandle, sourceBounds)
            true
        } catch (_: ActivityNotFoundException) {
            scope.launch { refreshPackage(app.packageName) }
            false
        } catch (_: SecurityException) {
            scope.launch { refreshPackage(app.packageName) }
            false
        } catch (_: IllegalArgumentException) {
            scope.launch { refreshPackage(app.packageName) }
            false
        }
    }

    /** Launches a dynamic or pinned [shortcut] safely. */
    fun launchShortcut(shortcut: AppShortcutItem): Boolean = try {
        launcherApps.startShortcut(shortcut.packageName, shortcut.id, null, null, userHandle)
        true
    } catch (_: ActivityNotFoundException) {
        scope.launch { refreshPackage(shortcut.packageName) }
        false
    } catch (_: SecurityException) {
        false
    } catch (_: IllegalStateException) {
        false
    }

    /** Launches a URI, deep link, or explicit Android action/package safely. */
    fun runCustomIntent(uriOrAction: String, packageName: String = ""): Boolean {
        val trimmed = uriOrAction.trim()
        if (trimmed.isBlank()) return false
        val intent = if ("://" in trimmed) {
            Intent(Intent.ACTION_VIEW, Uri.parse(trimmed))
        } else {
            Intent(trimmed)
        }.apply {
            if (packageName.isNotBlank()) setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** Opens system App Info details for [packageName]. */
    fun openAppInfo(packageName: String) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /** Requests system uninstall confirmation for a non-system [packageName]. */
    fun uninstallApp(packageName: String) {
        val intent = Intent(
            Intent.ACTION_DELETE,
            Uri.fromParts("package", packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    private fun toAppEntry(
        info: LauncherActivityInfo,
        shortcuts: List<AppShortcutItem>,
    ): AppEntry {
        val appInfo = info.applicationInfo
        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
            (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
        return AppEntry(
            packageName = appInfo.packageName,
            activityName = info.componentName.className,
            label = info.label?.toString()?.ifBlank { appInfo.packageName } ?: appInfo.packageName,
            isSystemApp = isSystem,
            systemCategory = appInfo.category,
            shortcuts = shortcuts,
        )
    }

    private fun toShortcutItem(info: ShortcutInfo): AppShortcutItem {
        val short = info.shortLabel?.toString().orEmpty().ifBlank { info.id }
        val long = info.longLabel?.toString().orEmpty().ifBlank { short }
        return AppShortcutItem(
            id = info.id,
            packageName = info.`package`,
            shortLabel = short,
            longLabel = long,
        )
    }

    companion object {
        const val MAX_SHORTCUTS_PER_APP = 5

        /** Excludes [hiddenPackages], applies case-insensitive label search, and preserves A-Z order. */
        fun filterApps(
            apps: List<AppEntry>,
            hiddenPackages: Set<String>,
            query: String,
        ): List<AppEntry> {
            val trimmed = query.trim()
            return apps
                .asSequence()
                .filter { it.packageName !in hiddenPackages }
                .filter { trimmed.isEmpty() || it.label.contains(trimmed, ignoreCase = true) }
                .sortedBy { it.label.lowercase() }
                .toList()
        }
    }
}

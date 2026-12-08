package com.handterminal.launcher.domain.model

/** Provides the 6 default category workspaces and default web bookmarks. */
object DefaultCategories {

    const val HOME_ID = "home"
    const val COMMS_ID = "comms"
    const val NET_ID = "net"
    const val MEDIA_ID = "media"
    const val SYSTEM_ID = "system"
    const val ALL_APPS_ID = "all_apps"

    /** Legacy category IDs retained until classifier migration completes. */
    const val NAV_ID = "nav"
    const val WEB_ID = "web"
    const val SOCIAL_ID = "social"
    const val FILES_ID = "files"
    const val FINANCE_ID = "finance"

    private val appCategoryIds = setOf(
        COMMS_ID,
        NET_ID,
        MEDIA_ID,
        SYSTEM_ID,
    )

    private val removedLegacyIds = setOf("web", "social", "files", NAV_ID, "finance")
    private val legacyDefaultIds = setOf(
        HOME_ID,
        COMMS_ID,
        "web",
        "social",
        MEDIA_ID,
        "files",
        NAV_ID,
        "finance",
        SYSTEM_ID,
        ALL_APPS_ID,
    )

    fun defaults(): List<LauncherCategory> = listOf(
        LauncherCategory(
            id = HOME_ID,
            label = "HOME",
            iconKey = "home",
            modules = listOf(
                CategoryModule.CLOCK_HEADER,
                CategoryModule.DEVICE_TELEMETRY,
                CategoryModule.PRIORITY_ALERTS,
                CategoryModule.ACTIVE_MEDIA,
            ),
            railItems = emptyList(),
        ),
        LauncherCategory(
            id = COMMS_ID,
            label = "COMMS",
            iconKey = "comms",
            modules = listOf(
                CategoryModule.CATEGORY_NOTIFICATIONS,
                CategoryModule.CATEGORY_APPS,
            ),
            railItems = emptyList(),
        ),
        LauncherCategory(
            id = NET_ID,
            label = "NET",
            iconKey = "web",
            modules = listOf(
                CategoryModule.WEB_SEARCH_BOOKMARKS,
                CategoryModule.CATEGORY_NOTIFICATIONS,
                CategoryModule.CATEGORY_APPS,
            ),
            railItems = emptyList(),
        ),
        LauncherCategory(
            id = MEDIA_ID,
            label = "MEDIA",
            iconKey = "media",
            modules = listOf(
                CategoryModule.ACTIVE_MEDIA,
                CategoryModule.MEDIA_VOLUME,
                CategoryModule.CATEGORY_APPS,
            ),
            railItems = emptyList(),
        ),
        LauncherCategory(
            id = SYSTEM_ID,
            label = "SYS",
            iconKey = "system",
            modules = listOf(
                CategoryModule.HARDWARE_CONTROLS,
                CategoryModule.CATEGORY_APPS,
            ),
            railItems = emptyList(),
        ),
        LauncherCategory(
            id = ALL_APPS_ID,
            label = "APPS",
            iconKey = "all_apps",
            modules = listOf(
                CategoryModule.ALL_APPS,
            ),
            railItems = emptyList(),
        ),
    )

    /**
     * Upgrades persisted legacy category lists: unmodified 10-category defaults collapse to the
     * 6-category defaults, while custom user categories are preserved with `CATEGORY_APPS` and `all_apps`.
     */
    fun migrateLegacyCategories(saved: List<LauncherCategory>): List<LauncherCategory> {
        if (saved.isNotEmpty() && saved.all { it.id in legacyDefaultIds } && saved.any { it.id in removedLegacyIds }) {
            return defaults()
        }
        val migrated = saved.map { cat ->
            var modules = cat.modules
            if (cat.id == NAV_ID && CategoryModule.NAV_MAP in modules && CategoryModule.NAV_PREVIEW !in modules) {
                modules = modules.map { if (it == CategoryModule.NAV_MAP) CategoryModule.NAV_PREVIEW else it }
            }
            if (cat.id in appCategoryIds && CategoryModule.CATEGORY_APPS !in modules) {
                modules = modules + CategoryModule.CATEGORY_APPS
            }
            if (modules == cat.modules) cat else cat.copy(modules = modules)
        }
        return if (migrated.any { it.id == ALL_APPS_ID }) {
            migrated
        } else {
            migrated + defaults().first { it.id == ALL_APPS_ID }
        }
    }

    fun defaultBookmarks(): List<WebBookmark> = listOf(
        WebBookmark(id = "github", label = "GitHub", url = "https://github.com"),
        WebBookmark(id = "docs", label = "Kotlin Docs", url = "https://kotlinlang.org/docs/home.html"),
    )
}

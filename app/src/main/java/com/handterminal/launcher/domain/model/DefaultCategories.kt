package com.handterminal.launcher.domain.model

/** Provides the 9 default category workspaces and default web bookmarks. */
object DefaultCategories {

    const val HOME_ID = "home"
    const val COMMS_ID = "comms"
    const val SOCIAL_ID = "social"
    const val MEDIA_ID = "media"
    const val WEB_ID = "web"
    const val FILES_ID = "files"
    const val NAV_ID = "nav"
    const val SYSTEM_ID = "system"
    const val FINANCE_ID = "finance"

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
                CategoryModule.PINNED_APPS,
            ),
            railItems = listOf(
                RailItem.OpenTool(LauncherTool.ALL_APPS, "APPS"),
                RailItem.OpenTool(LauncherTool.CONTROLS, "CTRL"),
                RailItem.OpenTool(LauncherTool.SCRATCHPAD, "NOTE"),
                RailItem.OpenTool(LauncherTool.SETTINGS, "SET"),
            ),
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
            id = SOCIAL_ID,
            label = "SOCIAL",
            iconKey = "social",
            modules = listOf(
                CategoryModule.CATEGORY_NOTIFICATIONS,
                CategoryModule.CATEGORY_APPS,
            ),
            railItems = listOf(
                RailItem.OpenTool(LauncherTool.FOCUS_TIMER, "TIMER"),
            ),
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
            railItems = listOf(
                RailItem.OpenTool(LauncherTool.CONTROLS, "VOL"),
            ),
        ),
        LauncherCategory(
            id = WEB_ID,
            label = "WEB",
            iconKey = "web",
            modules = listOf(
                CategoryModule.WEB_SEARCH_BOOKMARKS,
                CategoryModule.CATEGORY_APPS,
            ),
            railItems = listOf(
                RailItem.OpenTool(LauncherTool.WEB_SEARCH, "FIND"),
            ),
        ),
        LauncherCategory(
            id = FILES_ID,
            label = "FILES",
            iconKey = "files",
            modules = listOf(
                CategoryModule.STORAGE_SUMMARY,
                CategoryModule.CATEGORY_APPS,
            ),
            railItems = listOf(
                RailItem.OpenTool(LauncherTool.STORAGE_VIEW, "DISK"),
            ),
        ),
        LauncherCategory(
            id = NAV_ID,
            label = "NAV",
            iconKey = "nav",
            modules = listOf(
                CategoryModule.NAV_MAP,
            ),
            railItems = listOf(
                RailItem.OpenTool(LauncherTool.WEATHER_DRAWER, "ATMOS"),
            ),
        ),
        LauncherCategory(
            id = SYSTEM_ID,
            label = "SYS",
            iconKey = "system",
            modules = listOf(
                CategoryModule.HARDWARE_CONTROLS,
                CategoryModule.CATEGORY_APPS,
            ),
            railItems = listOf(
                RailItem.OpenTool(LauncherTool.CONTROLS, "CTRL"),
                RailItem.OpenTool(LauncherTool.ALL_APPS, "APPS"),
                RailItem.OpenTool(LauncherTool.CATEGORY_EDITOR, "CATS"),
                RailItem.OpenTool(LauncherTool.SETTINGS, "SET"),
            ),
        ),
        LauncherCategory(
            id = FINANCE_ID,
            label = "LIFE",
            iconKey = "finance",
            modules = listOf(
                CategoryModule.PRIORITY_ALERTS,
                CategoryModule.CATEGORY_APPS,
            ),
            railItems = emptyList(),
        ),
    )

    fun defaultBookmarks(): List<WebBookmark> = listOf(
        WebBookmark(id = "github", label = "GitHub", url = "https://github.com"),
        WebBookmark(id = "docs", label = "Kotlin Docs", url = "https://kotlinlang.org/docs/home.html"),
    )
}

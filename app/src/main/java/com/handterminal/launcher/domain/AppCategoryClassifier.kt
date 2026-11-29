package com.handterminal.launcher.domain

import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.DefaultCategories
import com.handterminal.launcher.domain.model.LauncherCategory
import com.handterminal.launcher.domain.model.RailItem

/**
 * Pure domain classifier mapping installed [AppEntry] items into workspace categories using
 * Android `ApplicationInfo.category` metadata, package/label heuristics, and manual overrides.
 */
object AppCategoryClassifier {

    private const val SYS_CATEGORY_AUDIO = 0
    private const val SYS_CATEGORY_VIDEO = 1
    private const val SYS_CATEGORY_IMAGE = 2
    private const val SYS_CATEGORY_SOCIAL = 3
    private const val SYS_CATEGORY_NEWS = 4
    private const val SYS_CATEGORY_MAPS = 5
    private const val SYS_CATEGORY_MAPS_ALT = 6
    private const val SYS_CATEGORY_PRODUCTIVITY = 7

    private const val MAX_AUTO_RAIL_APPS = 5

    private val commsKeywords = listOf(
        "dialer", "phone", "contacts", "mms", "messaging", "messages", "sms",
        "whatsapp", "telegram", "discord", "signal", "slack", "teams", "gmail", "mail", "outlook",
    )
    private val socialKeywords = listOf(
        "reddit", "instagram", "twitter", "x.com", "tiktok", "musically", "facebook",
        "threads", "bluesky", "bsky", "snapchat", "mastodon", "linkedin",
    )
    private val mediaKeywords = listOf(
        "youtube", "spotify", "music", "vlc", "mxtech", "podcast", "plex", "twitch",
        "soundcloud", "audible", "jellyfin", "netflix", "tidal",
    )
    private val webKeywords = listOf(
        "chrome", "firefox", "fennec", "brave", "opera", "edge", "browser", "duckduckgo",
        "vivaldi", "kiwi", "tor", "webview",
    )
    private val filesKeywords = listOf(
        "files", "documentsui", "drive", "dropbox", "onedrive", "syncthing", "nextcloud",
        "solidexplorer", "mixplorer", "zarchiver", "rar", "pdf", "acrobat",
    )
    private val navKeywords = listOf(
        "maps", "waze", "osmand", "transit", "moovit", "uber", "lyft", "grab", "weather",
    )
    private val financeKeywords = listOf(
        "wallet", "pay", "bank", "chase", "paypal", "venmo", "revolut", "wise", "cash",
        "calendar", "health", "fit", "strava", "garmin",
    )
    private val systemKeywords = listOf(
        "settings", "termux", "calculator", "clock", "deskclock", "camera", "gallery",
    )

    /** Returns the category IDs [app] belongs to, honoring [overrides] when present. */
    fun categoriesFor(
        app: AppEntry,
        overrides: Map<String, Set<String>> = emptyMap(),
    ): Set<String> {
        overrides[app.packageName]?.let { return it }

        val pkg = app.packageName.lowercase()
        val label = app.label.lowercase()
        val matched = linkedSetOf<String>()

        if (matchesAny(pkg, label, commsKeywords)) matched += DefaultCategories.COMMS_ID
        if (matchesAny(pkg, label, socialKeywords)) matched += DefaultCategories.SOCIAL_ID
        if (matchesAny(pkg, label, mediaKeywords)) matched += DefaultCategories.MEDIA_ID
        if (matchesAny(pkg, label, webKeywords)) matched += DefaultCategories.WEB_ID
        if (matchesAny(pkg, label, filesKeywords)) matched += DefaultCategories.FILES_ID
        if (matchesAny(pkg, label, navKeywords)) matched += DefaultCategories.NAV_ID
        if (matchesAny(pkg, label, financeKeywords)) matched += DefaultCategories.FINANCE_ID
        if (matchesAny(pkg, label, systemKeywords)) matched += DefaultCategories.SYSTEM_ID

        when (app.systemCategory) {
            SYS_CATEGORY_AUDIO, SYS_CATEGORY_VIDEO, SYS_CATEGORY_IMAGE ->
                matched += DefaultCategories.MEDIA_ID
            SYS_CATEGORY_SOCIAL -> if (DefaultCategories.COMMS_ID !in matched) {
                matched += DefaultCategories.SOCIAL_ID
            }
            SYS_CATEGORY_NEWS -> matched += DefaultCategories.WEB_ID
            SYS_CATEGORY_MAPS, SYS_CATEGORY_MAPS_ALT -> matched += DefaultCategories.NAV_ID
            SYS_CATEGORY_PRODUCTIVITY -> if (matched.isEmpty()) {
                matched += DefaultCategories.FILES_ID
            }
        }

        if (matched.isEmpty() && app.isSystemApp) {
            matched += DefaultCategories.SYSTEM_ID
        }
        return matched
    }

    /** Returns all [apps] belonging to [categoryId]. */
    fun appsForCategory(
        categoryId: String,
        apps: List<AppEntry>,
        overrides: Map<String, Set<String>> = emptyMap(),
    ): List<AppEntry> {
        if (categoryId == DefaultCategories.HOME_ID) return apps
        return apps.filter { categoryId in categoriesFor(it, overrides) }
    }

    /**
     * Resolves the dynamic left-sidebar [RailItem] list for [category] by keeping pinned items
     * and filling auto-matched category apps when no explicit `LaunchApp` pins exist.
     */
    fun resolveRailItems(
        category: LauncherCategory,
        apps: List<AppEntry>,
        overrides: Map<String, Set<String>> = emptyMap(),
    ): List<RailItem> {
        val base = category.railItems.filter { item ->
            when (item) {
                is RailItem.LaunchApp -> apps.any { it.packageName == item.packageName }
                else -> true
            }
        }
        if (category.id == DefaultCategories.HOME_ID || category.id == DefaultCategories.SYSTEM_ID) {
            return base
        }
        val hasExplicitApps = base.any { it is RailItem.LaunchApp }
        if (hasExplicitApps) return base

        val matchingApps = appsForCategory(category.id, apps, overrides)
            .take(MAX_AUTO_RAIL_APPS)
            .map { app ->
                RailItem.LaunchApp(
                    packageName = app.packageName,
                    activityName = app.activityName,
                    label = app.label,
                )
            }
        return base + matchingApps
    }

    private fun matchesAny(pkg: String, label: String, keywords: List<String>): Boolean {
        return keywords.any { kw -> kw in pkg || kw in label }
    }
}

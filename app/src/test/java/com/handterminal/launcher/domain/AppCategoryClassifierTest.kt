package com.handterminal.launcher.domain

import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.DefaultCategories
import com.handterminal.launcher.domain.model.LauncherCategory
import com.handterminal.launcher.domain.model.RailItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCategoryClassifierTest {

    @Test
    fun classifiesAppsIntoSixCategoryModel() {
        val discord = AppEntry(packageName = "com.discord", label = "Discord", systemCategory = 4) // CATEGORY_SOCIAL
        val reddit = AppEntry(packageName = "com.reddit.frontpage", label = "Reddit", systemCategory = 4)
        val firefox = AppEntry(packageName = "org.mozilla.firefox", label = "Firefox")
        val youtube = AppEntry(packageName = "com.google.android.youtube", label = "YouTube", systemCategory = 2) // CATEGORY_VIDEO
        val spotify = AppEntry(packageName = "com.spotify.music", label = "Spotify", systemCategory = 1) // CATEGORY_AUDIO
        val game = AppEntry(packageName = "com.mojang.minecraftpe", label = "Minecraft", systemCategory = 0) // CATEGORY_GAME
        val settings = AppEntry(packageName = "com.android.settings", label = "Settings")
        val files = AppEntry(packageName = "com.google.android.apps.nbu.files", label = "Files")
        val maps = AppEntry(packageName = "com.google.android.apps.maps", label = "Maps", systemCategory = 6) // CATEGORY_MAPS
        val bank = AppEntry(packageName = "com.chase.sig.android", label = "Chase Bank")

        assertEquals(setOf(DefaultCategories.COMMS_ID), AppCategoryClassifier.categoriesFor(discord))
        assertEquals(setOf(DefaultCategories.NET_ID), AppCategoryClassifier.categoriesFor(reddit))
        assertEquals(setOf(DefaultCategories.NET_ID), AppCategoryClassifier.categoriesFor(firefox))
        assertEquals(setOf(DefaultCategories.MEDIA_ID), AppCategoryClassifier.categoriesFor(youtube))
        assertEquals(setOf(DefaultCategories.MEDIA_ID), AppCategoryClassifier.categoriesFor(spotify))
        assertEquals(setOf(DefaultCategories.MEDIA_ID), AppCategoryClassifier.categoriesFor(game))
        assertEquals(setOf(DefaultCategories.SYSTEM_ID), AppCategoryClassifier.categoriesFor(settings))
        assertTrue(AppCategoryClassifier.categoriesFor(files).isEmpty())
        assertTrue(AppCategoryClassifier.categoriesFor(maps).isEmpty())
        assertTrue(AppCategoryClassifier.categoriesFor(bank).isEmpty())
    }

    @Test
    fun manualOverridesReplaceClassifierOutputAndSupportMultiCategory() {
        val app = AppEntry(packageName = "com.termux", label = "Termux")
        val overrides = mapOf("com.termux" to setOf("net", "system", "custom_dev"))

        val categories = AppCategoryClassifier.categoriesFor(app, overrides)
        assertEquals(setOf("net", "system", "custom_dev"), categories)
    }

    @Test
    fun defaultCategoriesContainSixApprovedCategories() {
        val defaults = DefaultCategories.defaults()
        assertEquals(
            listOf("home", "comms", "net", "media", "system", "all_apps"),
            defaults.map(LauncherCategory::id),
        )
    }

    @Test
    fun resolveRailItemsAppendsAllMatchingCategoryAppsAfterPinnedTools() {
        val media = DefaultCategories.defaults().first { it.id == "media" }
            .copy(railItems = listOf(RailItem.OpenTool(com.handterminal.launcher.domain.model.LauncherTool.CONTROLS, "VOL")))
        val apps = (1..7).map { idx ->
            AppEntry(packageName = "com.spotify.music$idx", label = "Music $idx", systemCategory = 1)
        }

        val resolved = AppCategoryClassifier.resolveRailItems(media, apps, emptyMap())
        assertTrue(resolved.first() is RailItem.OpenTool)
        assertEquals(7, resolved.count { it is RailItem.LaunchApp })

        val system = DefaultCategories.defaults().first { it.id == "system" }
        val sysApps = listOf(AppEntry(packageName = "com.android.settings", label = "Settings"))
        val sysResolved = AppCategoryClassifier.resolveRailItems(system, sysApps, emptyMap())
        assertTrue(sysResolved.any { it is RailItem.LaunchApp && it.packageName == "com.android.settings" })

        val home = DefaultCategories.defaults().first { it.id == "home" }
        val homeResolved = AppCategoryClassifier.resolveRailItems(home, apps + sysApps, emptyMap())
        assertEquals(0, homeResolved.count { it is RailItem.LaunchApp })
    }
}

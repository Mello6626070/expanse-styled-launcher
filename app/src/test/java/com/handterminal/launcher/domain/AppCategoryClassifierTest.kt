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
    fun classifiesAppsBySystemCategoryAndPackageHeuristics() {
        val discord = AppEntry(packageName = "com.discord", label = "Discord", systemCategory = 3) // CATEGORY_SOCIAL
        val youtube = AppEntry(packageName = "com.google.android.youtube", label = "YouTube", systemCategory = 1) // CATEGORY_VIDEO
        val spotify = AppEntry(packageName = "com.spotify.music", label = "Spotify", systemCategory = 0) // CATEGORY_AUDIO
        val firefox = AppEntry(packageName = "org.mozilla.firefox", label = "Firefox")
        val files = AppEntry(packageName = "com.google.android.apps.nbu.files", label = "Files")
        val maps = AppEntry(packageName = "com.google.android.apps.maps", label = "Maps", systemCategory = 6) // CATEGORY_MAPS
        val bank = AppEntry(packageName = "com.chase.sig.android", label = "Chase Bank")

        assertTrue("comms" in AppCategoryClassifier.categoriesFor(discord))
        assertTrue("media" in AppCategoryClassifier.categoriesFor(youtube))
        assertTrue("media" in AppCategoryClassifier.categoriesFor(spotify))
        assertTrue("web" in AppCategoryClassifier.categoriesFor(firefox))
        assertTrue("files" in AppCategoryClassifier.categoriesFor(files))
        assertTrue("nav" in AppCategoryClassifier.categoriesFor(maps))
        assertTrue("finance" in AppCategoryClassifier.categoriesFor(bank))
    }

    @Test
    fun manualOverridesReplaceClassifierOutputAndSupportMultiCategory() {
        val app = AppEntry(packageName = "com.termux", label = "Termux")
        val overrides = mapOf("com.termux" to setOf("files", "system", "custom_dev"))

        val categories = AppCategoryClassifier.categoriesFor(app, overrides)
        assertEquals(setOf("files", "system", "custom_dev"), categories)
    }

    @Test
    fun defaultCategoriesContainTenApprovedCategories() {
        val defaults = DefaultCategories.defaults()
        assertEquals(
            listOf("home", "comms", "web", "social", "media", "files", "nav", "finance", "system", "all_apps"),
            defaults.map(LauncherCategory::id),
        )
    }

    @Test
    fun resolveRailItemsAppendsAllMatchingCategoryAppsAfterPinnedTools() {
        val media = DefaultCategories.defaults().first { it.id == "media" }
            .copy(railItems = listOf(RailItem.OpenTool(com.handterminal.launcher.domain.model.LauncherTool.CONTROLS, "VOL")))
        val apps = (1..7).map { idx ->
            AppEntry(packageName = "com.spotify.music$idx", label = "Music $idx", systemCategory = 0)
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

package com.handterminal.launcher.domain

import com.handterminal.launcher.domain.model.CategoryModule
import com.handterminal.launcher.domain.model.DefaultCategories
import com.handterminal.launcher.domain.model.LauncherCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultCategoriesTest {
    @Test
    fun defaultsFollowExactSixCategoryOrderWithExpectedModules() {
        val ids = DefaultCategories.defaults().map { it.id }
        assertEquals(
            listOf("home", "comms", "net", "media", "system", "all_apps"),
            ids,
        )
        val home = DefaultCategories.defaults().first { it.id == DefaultCategories.HOME_ID }
        assertFalse(CategoryModule.CATEGORY_APPS in home.modules)
        assertFalse(CategoryModule.PINNED_APPS in home.modules)

        val net = DefaultCategories.defaults().first { it.id == DefaultCategories.NET_ID }
        assertEquals("NET", net.label)
        assertEquals("web", net.iconKey)
        assertTrue(CategoryModule.WEB_SEARCH_BOOKMARKS in net.modules)
        assertTrue(CategoryModule.CATEGORY_NOTIFICATIONS in net.modules)
        assertTrue(CategoryModule.CATEGORY_APPS in net.modules)

        val allApps = DefaultCategories.defaults().first { it.id == DefaultCategories.ALL_APPS_ID }
        assertEquals("APPS", allApps.label)
        assertTrue(CategoryModule.ALL_APPS in allApps.modules)
    }

    @Test
    fun migrateLegacyCategoriesAppendsAllAppsAndCategoryAppsModule() {
        val legacy = listOf(
            DefaultCategories.defaults().first { it.id == DefaultCategories.COMMS_ID }
                .copy(modules = listOf(CategoryModule.CATEGORY_NOTIFICATIONS)),
        )
        val migrated = DefaultCategories.migrateLegacyCategories(legacy)
        assertTrue(migrated.any { it.id == DefaultCategories.ALL_APPS_ID })
        val comms = migrated.first { it.id == DefaultCategories.COMMS_ID }
        assertTrue(CategoryModule.CATEGORY_APPS in comms.modules)
    }

    @Test
    fun migrateLegacyCategoriesCollapsesUnmodifiedTenDefaultsAndPreservesCustom() {
        val legacyTenIds = listOf("home", "comms", "web", "social", "media", "files", "nav", "finance", "system", "all_apps")
        val legacyTen = legacyTenIds.map { id ->
            LauncherCategory(id = id, label = id.uppercase(), iconKey = id, modules = emptyList())
        }
        assertEquals(
            listOf("home", "comms", "net", "media", "system", "all_apps"),
            DefaultCategories.migrateLegacyCategories(legacyTen).map { it.id },
        )

        val withCustom = legacyTen + LauncherCategory(id = "custom_1", label = "WORK", iconKey = "files")
        val migratedCustom = DefaultCategories.migrateLegacyCategories(withCustom)
        assertTrue(migratedCustom.any { it.id == "custom_1" })
        assertTrue(migratedCustom.any { it.id == DefaultCategories.ALL_APPS_ID })
    }
}

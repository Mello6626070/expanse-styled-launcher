package com.handterminal.launcher.domain

import com.handterminal.launcher.domain.model.CategoryModule
import com.handterminal.launcher.domain.model.DefaultCategories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultCategoriesTest {
    @Test
    fun defaultsFollowExactTenCategoryOrderWithExpectedModules() {
        val ids = DefaultCategories.defaults().map { it.id }
        assertEquals(
            listOf("home", "comms", "web", "social", "media", "files", "nav", "finance", "system", "all_apps"),
            ids,
        )
        val home = DefaultCategories.defaults().first { it.id == DefaultCategories.HOME_ID }
        assertFalse(CategoryModule.CATEGORY_APPS in home.modules)
        assertFalse(CategoryModule.PINNED_APPS in home.modules)

        val nav = DefaultCategories.defaults().first { it.id == DefaultCategories.NAV_ID }
        assertTrue(CategoryModule.NAV_PREVIEW in nav.modules)
        assertTrue(CategoryModule.CATEGORY_APPS in nav.modules)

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
}

package com.handterminal.launcher.data.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.handterminal.launcher.domain.model.CategoryModule
import com.handterminal.launcher.domain.model.DefaultCategories
import com.handterminal.launcher.domain.model.DockAction
import com.handterminal.launcher.domain.model.IconMode
import com.handterminal.launcher.domain.model.LauncherCategory
import com.handterminal.launcher.domain.model.LauncherSettings
import com.handterminal.launcher.domain.model.LauncherTool
import com.handterminal.launcher.domain.model.RailItem
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.domain.model.WebBookmark
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var storeScope: CoroutineScope
    private lateinit var settingsStore: SettingsStore

    @Before
    fun setUp() {
        storeScope = CoroutineScope(Dispatchers.IO + Job())
        val dataStoreFile = tempFolder.newFile("test_launcher_settings.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = storeScope,
            produceFile = { dataStoreFile },
        )
        settingsStore = SettingsStore(dataStore)
    }

    @After
    fun tearDown() {
        storeScope.cancel()
    }

    @Test
    fun emitsExpectedDefaultsWhenEmpty() = runTest {
        val defaults = settingsStore.settings.first()
        assertEquals(LauncherSettings(), defaults)
        assertEquals(0.72f, defaults.backdropScrim, 0.001f)
        assertFalse(defaults.notchContourEnabled)
        assertTrue(defaults.ambientWashEnabled)
        assertFalse(defaults.homeMapBackdrop)
        assertEquals(IconMode.MONOCHROME_RING, defaults.iconMode)
        assertNull(defaults.iconPackPackage)
        assertFalse(defaults.iconPackMonochromeTint)
        assertEquals(emptySet<String>(), defaults.hiddenPackages)
        assertFalse(defaults.useFahrenheit)
        assertEquals("", defaults.manualWeatherCity)
        assertFalse(defaults.lockScreenEnabled)
    }

    @Test
    fun persistsLockScreenEnabled() = runTest {
        settingsStore.setLockScreenEnabled(true)
        assertTrue(settingsStore.settings.first().lockScreenEnabled)

        settingsStore.setLockScreenEnabled(false)
        assertFalse(settingsStore.settings.first().lockScreenEnabled)
    }

    @Test
    fun persistsVisualFlags() = runTest {
        settingsStore.setNotchContourEnabled(false)
        settingsStore.setAmbientWashEnabled(false)
        settingsStore.setHomeMapBackdrop(true)

        val updated = settingsStore.settings.first()
        assertFalse(updated.notchContourEnabled)
        assertFalse(updated.ambientWashEnabled)
        assertTrue(updated.homeMapBackdrop)
    }

    @Test
    fun clampsBackdropScrimWithinRange() = runTest {
        settingsStore.setBackdropScrim(0.10f)
        assertEquals(0.45f, settingsStore.settings.first().backdropScrim, 0.001f)

        settingsStore.setBackdropScrim(1.45f)
        assertEquals(1.0f, settingsStore.settings.first().backdropScrim, 0.001f)

        settingsStore.setBackdropScrim(0.84f)
        assertEquals(0.84f, settingsStore.settings.first().backdropScrim, 0.001f)
    }

    @Test
    fun persistsLeftAndRightDockActions() = runTest {
        val leftApp = DockAction.LaunchApp(
            packageName = "com.example.dialer",
            activityName = "com.example.dialer.DialerActivity",
            label = "DIALER",
        )
        val rightCategory = DockAction.OpenCategory(DefaultCategories.NAV_ID)

        settingsStore.setLeftDockAction(leftApp)
        settingsStore.setRightDockAction(rightCategory)

        val updated = settingsStore.settings.first()
        assertEquals(leftApp, updated.leftDockAction)
        assertEquals(rightCategory, updated.rightDockAction)
    }

    @Test
    fun migratesLegacyMapAndWeatherDockScreensToNav() = runTest {
        val dataStoreFile = tempFolder.newFile("legacy_dock_settings.preferences_pb")
        val legacyDataStore = PreferenceDataStoreFactory.create(
            scope = storeScope,
            produceFile = { dataStoreFile },
        )
        legacyDataStore.edit { prefs ->
            prefs[stringPreferencesKey("left_dock_action")] =
                """{"kind":"screen","screen":"MAP"}"""
            prefs[stringPreferencesKey("right_dock_action")] =
                """{"kind":"screen","screen":"WEATHER"}"""
        }
        val legacyStore = SettingsStore(legacyDataStore)
        val settings = legacyStore.settings.first()
        assertEquals(DockAction.OpenCategory(DefaultCategories.NAV_ID), settings.leftDockAction)
        assertEquals(DockAction.OpenCategory(DefaultCategories.NAV_ID), settings.rightDockAction)
    }

    @Test
    fun persistsCategoriesAppOverridesScratchpadAndBookmarks() = runTest {
        val custom = LauncherCategory(
            id = "custom_lab",
            label = "LAB",
            iconKey = "custom",
            visible = true,
            autoDnd = true,
            leftDockOverride = DockAction.OpenTool(LauncherTool.SCRATCHPAD),
            rightDockOverride = DockAction.OpenCategory(DefaultCategories.HOME_ID),
            modules = listOf(CategoryModule.FOCUS_TIMER, CategoryModule.SCRATCHPAD, CategoryModule.CATEGORY_APPS),
            railItems = listOf(
                RailItem.OpenTool(LauncherTool.FOCUS_TIMER, "TIMER"),
                RailItem.RunIntent("SCRIPT", "termux://run", "com.termux"),
            ),
        )
        settingsStore.saveCategories(DefaultCategories.defaults() + custom)
        settingsStore.setAppCategories("com.termux", setOf("custom_lab", "system"))
        settingsStore.setScratchpadText("Dijkstra weights")
        settingsStore.saveWebBookmarks(listOf(WebBookmark("u1", "Docs", "https://example.com")))

        val updated = settingsStore.settings.first()
        assertEquals(11, updated.categories.size)
        assertEquals(custom, updated.categories.last())
        assertEquals(setOf("custom_lab", "system"), updated.appCategoryOverrides["com.termux"])
        assertEquals("Dijkstra weights", updated.scratchpadText)
        assertEquals(listOf(WebBookmark("u1", "Docs", "https://example.com")), updated.webBookmarks)
    }

    @Test
    fun fallsBackToDefaultsWhenCategoriesJsonIsCorrupt() = runTest {
        val corruptFile = tempFolder.newFile("corrupt_categories.preferences_pb")
        val corruptDs = PreferenceDataStoreFactory.create(
            scope = storeScope,
            produceFile = { corruptFile },
        )
        corruptDs.edit { prefs ->
            prefs[stringPreferencesKey("categories_json")] = "{not-valid-json"
        }
        val corruptStore = SettingsStore(corruptDs)
        assertEquals(DefaultCategories.defaults(), corruptStore.settings.first().categories)
    }

    @Test
    fun migratesPersistedLegacyNineCategoriesWithoutLosingOverrides() = runTest {
        val legacyFile = tempFolder.newFile("legacy_nine_categories.preferences_pb")
        val legacyDs = PreferenceDataStoreFactory.create(
            scope = storeScope,
            produceFile = { legacyFile },
        )
        legacyDs.edit { prefs ->
            prefs[stringPreferencesKey("categories_json")] =
                """[{"id":"comms","label":"COMMS","iconKey":"comms","modules":["CATEGORY_NOTIFICATIONS"]},{"id":"nav","label":"NAV","iconKey":"nav","modules":["NAV_MAP"]}]"""
            prefs[androidx.datastore.preferences.core.stringSetPreferencesKey("hidden_packages")] = setOf("com.hidden.app")
            prefs[stringPreferencesKey("app_category_overrides_json")] = """{"com.termux":["files","system"]}"""
        }
        val legacyStore = SettingsStore(legacyDs)
        val loaded = legacyStore.settings.first()
        assertTrue(loaded.categories.any { it.id == DefaultCategories.ALL_APPS_ID })
        assertTrue(CategoryModule.CATEGORY_APPS in loaded.categories.first { it.id == DefaultCategories.COMMS_ID }.modules)
        assertTrue(CategoryModule.NAV_PREVIEW in loaded.categories.first { it.id == DefaultCategories.NAV_ID }.modules)
        assertEquals(setOf("com.hidden.app"), loaded.hiddenPackages)
        assertEquals(setOf("files", "system"), loaded.appCategoryOverrides["com.termux"])
    }

    @Test
    fun updatesHiddenPackagesSet() = runTest {
        settingsStore.setHiddenPackages(setOf("com.one", "com.two"))
        assertEquals(setOf("com.one", "com.two"), settingsStore.settings.first().hiddenPackages)

        settingsStore.toggleHiddenPackage("com.two")
        assertEquals(setOf("com.one"), settingsStore.settings.first().hiddenPackages)

        settingsStore.toggleHiddenPackage("com.three")
        assertEquals(setOf("com.one", "com.three"), settingsStore.settings.first().hiddenPackages)
    }

    @Test
    fun persistsIconModeAndPackSelection() = runTest {
        settingsStore.setIconMode(IconMode.ICON_PACK)
        settingsStore.setIconPackPackage("com.example.iconpack")
        settingsStore.setIconPackMonochromeTint(true)

        val updated = settingsStore.settings.first()
        assertEquals(IconMode.ICON_PACK, updated.iconMode)
        assertEquals("com.example.iconpack", updated.iconPackPackage)
        assertTrue(updated.iconPackMonochromeTint)

        settingsStore.setIconPackPackage(null)
        assertNull(settingsStore.settings.first().iconPackPackage)
    }

    @Test
    fun persistsWeatherUnitAndManualCity() = runTest {
        settingsStore.setUseFahrenheit(true)
        settingsStore.setManualWeatherCity("Tokyo")

        val updated = settingsStore.settings.first()
        assertTrue(updated.useFahrenheit)
        assertEquals("Tokyo", updated.manualWeatherCity)
    }
}

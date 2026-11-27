package com.handterminal.launcher.data.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.handterminal.launcher.domain.model.DockAction
import com.handterminal.launcher.domain.model.IconMode
import com.handterminal.launcher.domain.model.LauncherSettings
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.domain.model.TerminalThemeId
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
        assertEquals(TerminalThemeId.AMBER, defaults.themeId)
        assertEquals(0.72f, defaults.backdropScrim, 0.001f)
        assertTrue(defaults.notchContourEnabled)
        assertTrue(defaults.ambientWashEnabled)
        assertFalse(defaults.homeMapBackdrop)
        assertEquals(IconMode.MONOCHROME_RING, defaults.iconMode)
        assertNull(defaults.iconPackPackage)
        assertFalse(defaults.iconPackMonochromeTint)
        assertEquals(emptySet<String>(), defaults.hiddenPackages)
        assertFalse(defaults.useFahrenheit)
        assertEquals("", defaults.manualWeatherCity)
    }

    @Test
    fun persistsThemeAndVisualFlags() = runTest {
        settingsStore.setThemeId(TerminalThemeId.CYAN)
        settingsStore.setNotchContourEnabled(false)
        settingsStore.setAmbientWashEnabled(false)
        settingsStore.setHomeMapBackdrop(true)

        val updated = settingsStore.settings.first()
        assertEquals(TerminalThemeId.CYAN, updated.themeId)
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
        val rightScreen = DockAction.OpenScreen(ScreenView.MAP)

        settingsStore.setLeftDockAction(leftApp)
        settingsStore.setRightDockAction(rightScreen)

        val updated = settingsStore.settings.first()
        assertEquals(leftApp, updated.leftDockAction)
        assertEquals(rightScreen, updated.rightDockAction)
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

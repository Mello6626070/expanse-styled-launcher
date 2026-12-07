package com.handterminal.launcher.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.handterminal.launcher.data.apps.AppRepository
import com.handterminal.launcher.data.apps.IconPackInfo
import com.handterminal.launcher.data.map.LocationFix
import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.ControlsState
import com.handterminal.launcher.domain.model.DailyForecast
import com.handterminal.launcher.domain.model.DefaultCategories
import com.handterminal.launcher.domain.model.DeviceStatus
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.HourlyForecast
import com.handterminal.launcher.domain.model.LauncherSettings
import com.handterminal.launcher.domain.model.LauncherTool
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.WeatherSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h915dp")
class LauncherShellUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleApps = listOf(
        AppEntry(packageName = "com.example.alpha", activityName = "Main", label = "Alpha"),
        AppEntry(packageName = "com.example.camera", activityName = "Main", label = "Camera"),
        AppEntry(packageName = "com.example.terminal", activityName = "Main", label = "Terminal"),
    )

    private val sampleWeather = WeatherSnapshot(
        locationLabel = "CERES BASE",
        temperatureC = 22.0,
        feelsLikeC = 21.0,
        highTempC = 25.0,
        lowTempC = 17.0,
        conditionLabel = "CLEAR",
        windKmh = 14.0,
        windDirectionDegrees = 225.0,
        windGustsKmh = 26.0,
        humidityPercent = 45,
        pressureHpa = 1014,
        uvIndex = 3.5,
        hourly = listOf(
            HourlyForecast("12:00", 22.0, 0, "CLEAR", windKmh = 14.0, windDirectionDegrees = 225.0),
            HourlyForecast("13:00", 23.0, 0, "CLEAR", windKmh = 16.0, windDirectionDegrees = 230.0),
        ),
        daily = listOf(
            DailyForecast("SAT", 17.0, 25.0, 0, "CLEAR"),
            DailyForecast("SUN", 16.0, 24.0, 1, "CLEAR"),
        ),
    )

    @Test
    fun rendersAllFiveScreensAcrossThemesAndSidebarsWithoutBannedCopy() {
        var currentState by mutableStateOf(
            LauncherUiState(
                activeCategoryId = DefaultCategories.HOME_ID,
                sidebarsOpen = true,
                apps = sampleApps,
                filteredApps = sampleApps,
                categoryApps = sampleApps,
                weather = sampleWeather,
                deviceStatus = DeviceStatus(
                    modelName = "Pixel 9 Pro",
                    batteryPercent = 84,
                    networkSummary = "5G",
                    storageSummary = "64/128 GB",
                    memorySummary = "4.2/8.0 GB",
                    nextAlarm = "07:00",
                ),
                settings = LauncherSettings(),
            ),
        )
        var settingsOpen by mutableStateOf(false)

        composeRule.setContent {
            LauncherShell(
                uiState = currentState,
                clockText = "08:25",
                tickerText = "SAT 28 NOV · 22C CLEAR · 1014 HPA",
                onEvent = {},
                onLeftDockClick = {},
                onRightDockClick = {},
                onToggleWeatherTicker = {},
            ) { contentModifier ->
                CenterScreenHost(
                    uiState = currentState,
                    clockText = "08:25",
                    dateText = "SAT 28 NOV 2026",
                    settingsOpen = settingsOpen,
                    installedIconPacks = listOf(IconPackInfo("com.pack.mono", "Mono Pack")),
                    locationFix = LocationFix(52.52, 13.41, "ALEXANDERPLATZ, BERLIN"),
                    recenterNonce = 0,
                    requestSearchFocus = false,
                    isWaveformPaused = false,
                    callbacks = LauncherCallbacks(
                        onSearchQueryChange = { query ->
                            currentState = currentState.copy(
                                drawerSearchQuery = query,
                                filteredApps = AppRepository.filterApps(sampleApps, emptySet(), query),
                            )
                        },
                        onToggleWindLayer = {
                            currentState = currentState.copy(windLayerEnabled = !currentState.windLayerEnabled)
                        },
                        onToggleWeatherDrawer = {
                            currentState = currentState.copy(weatherDrawerOpen = !currentState.weatherDrawerOpen)
                        },
                        onOpenSettings = { settingsOpen = true },
                        onCloseSettings = { settingsOpen = false },
                    ),
                    modifier = contentModifier,
                )
            }
        }

        // HOME
        composeRule.onNodeWithText("DEVICE · PIXEL 9 PRO").assertIsDisplayed()
        composeRule.onNodeWithText("NOTIFICATIONS").assertIsDisplayed()
        composeRule.onNodeWithText("HOME APPS (3)").assertDoesNotExist()
        composeRule.onNodeWithTag("left_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("vertical_edge_ticker").assertIsDisplayed()
        composeRule.onNodeWithTag("category_strip").assertDoesNotExist()

        // Switch through categories and tool overlays, verifying no top-bar model label or banned sci-fi copy
        val bannedTerms = listOf("HOLOGRAM", "QUANTUM", "EPSTEIN", "NEURAL LINK", "LAUNCHING...")

        currentState = currentState.copy(
            activeCategoryId = DefaultCategories.MEDIA_ID,
        )
        composeRule.onNodeWithText("ACTIVE MEDIA").assertIsDisplayed()
        composeRule.onNodeWithText("MEDIA APPS").assertIsDisplayed()

        currentState = currentState.copy(activeCategoryId = DefaultCategories.WEB_ID)
        composeRule.onNodeWithText("WEB SEARCH & LINKS").assertIsDisplayed()

        currentState = currentState.copy(activeCategoryId = DefaultCategories.FILES_ID)
        composeRule.onNodeWithText("STORAGE").assertIsDisplayed()

        currentState = currentState.copy(
            activeCategoryId = DefaultCategories.FILES_ID,
            categoryApps = emptyList(),
        )
        composeRule.onNodeWithText("NO APPS ASSIGNED").assertIsDisplayed()

        currentState = currentState.copy(
            activeCategoryId = DefaultCategories.ALL_APPS_ID,
            activeToolOverlay = null,
        )
        composeRule.onNodeWithText("APP DRAWER").assertIsDisplayed()
        composeRule.onNodeWithTag("drawer_home_chip").assertDoesNotExist()
        composeRule.onNodeWithTag("left_rail").assertIsDisplayed()

        currentState = currentState.copy(
            activeCategoryId = DefaultCategories.NAV_ID,
            deviceStatus = currentState.deviceStatus.copy(batteryPercent = 18),
        )
        composeRule.onNodeWithText("NAV · MAP").assertIsDisplayed()
        composeRule.onNodeWithText("OPEN MAP >").assertIsDisplayed()
        composeRule.onNodeWithText("WEATHER").assertIsDisplayed()
        composeRule.onNodeWithText("ATMOS >").assertIsDisplayed()
        composeRule.onNodeWithText("NAV APPS").performScrollTo().assertIsDisplayed()

        currentState = currentState.copy(
            activeToolOverlay = LauncherTool.NAV_MAP,
        )
        composeRule.onAllNodesWithText("NAV")[0].assertIsDisplayed()
        composeRule.onNodeWithTag("map_zoom_in").assertDoesNotExist()
        composeRule.onNodeWithTag("map_zoom_out").assertDoesNotExist()
        composeRule.onNodeWithText("OPEN IN MAPS >").assertIsDisplayed()
        composeRule.onNodeWithTag("wind_rose_hud").assertIsDisplayed()
        composeRule.onNodeWithText("225° SW 14").assertIsDisplayed()
        composeRule.onNodeWithText("G26 KM/H").assertIsDisplayed()
        composeRule.onNodeWithTag("wind_particle_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("Pixel 9 Pro").assertDoesNotExist()
        composeRule.onNodeWithText("PIXEL 9 PRO").assertDoesNotExist()

        composeRule.onNodeWithTag("nav_wind_toggle").performClick()
        composeRule.onNodeWithTag("wind_particle_overlay").assertDoesNotExist()

        currentState = currentState.copy(
            deviceStatus = currentState.deviceStatus.copy(batteryPercent = 92),
        )
        composeRule.onNodeWithTag("nav_atmos_toggle").performClick()
        composeRule.onNodeWithTag("nav_weather_drawer").assertIsDisplayed()
        composeRule.onNodeWithText("ATMOSPHERIC TELEMETRY").assertIsDisplayed()
        composeRule.onAllNodesWithText("CERES BASE")[0].assertIsDisplayed()
        composeRule.onAllNodesWithText("CERES BASE")[1].assertIsDisplayed()
        composeRule.onNodeWithText("5H STRIP").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("5D OUTLOOK").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("MANUAL STATION").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nav_atmos_toggle").performClick()
        composeRule.onNodeWithTag("nav_weather_drawer").assertDoesNotExist()

        currentState = currentState.copy(activeToolOverlay = LauncherTool.CONTROLS)
        composeRule.onNodeWithText("CONTROLS").assertIsDisplayed()
        composeRule.onNodeWithText("FLASHLIGHT").performScrollTo().assertIsDisplayed()

        currentState = currentState.copy(activeToolOverlay = LauncherTool.NOTIFICATIONS)
        composeRule.onNodeWithText("NOTIFICATIONS").assertIsDisplayed()
        composeRule.onNodeWithText("CLEAR ALL").assertIsDisplayed()

        currentState = currentState.copy(activeToolOverlay = LauncherTool.CATEGORY_EDITOR)
        composeRule.onNodeWithTag("category_editor_screen").assertIsDisplayed()

        currentState = currentState.copy(
            activeToolOverlay = LauncherTool.ALL_APPS,
            focusZone = FocusZone.CONTENT,
        )
        composeRule.onNodeWithText("APP DRAWER").assertIsDisplayed()
        composeRule.onNodeWithText("SEARCH APPS...").assertIsDisplayed()
        composeRule.onNodeWithTag("drawer_search_input").performTextInput("term")
        composeRule.onNodeWithText("Terminal").assertIsDisplayed()
        composeRule.onNodeWithText("Alpha").assertDoesNotExist()

        // Collapsed sidebars hide rail, category strip, and right ticker
        currentState = currentState.copy(sidebarsOpen = false)
        composeRule.onNodeWithTag("left_rail").assertDoesNotExist()
        composeRule.onNodeWithTag("category_strip").assertDoesNotExist()
        composeRule.onNodeWithTag("vertical_edge_ticker").assertDoesNotExist()

        // Settings gear opens SettingsScreen
        composeRule.onNodeWithContentDescription("OPEN SETTINGS").performClick()
        composeRule.onNodeWithText("SETTINGS").assertIsDisplayed()
        composeRule.onNodeWithText("APPEARANCE").assertIsDisplayed()
        composeRule.onNodeWithText("PERMISSIONS & SYSTEM").performScrollTo().assertIsDisplayed()

        bannedTerms.forEach { term ->
            assertEquals(0, composeRule.onAllNodesWithText(term, substring = true).fetchSemanticsNodes().size)
        }
    }

    @Test
    fun missingOptionalPermissionsShowInlineGrantAccessRowsOnNotificationsAndControls() {
        var state by mutableStateOf(
            LauncherUiState(
                activeToolOverlay = LauncherTool.NOTIFICATIONS,
                notificationAccessGranted = false,
                controls = ControlsState(
                    writeSettingsPermissionMissing = true,
                    dndPermissionMissing = true,
                    bluetoothPermissionMissing = true,
                ),
            ),
        )
        var notifGrantClicked = false
        var writeGrantClicked = false

        composeRule.setContent {
            LauncherShell(
                uiState = state,
                clockText = "08:30",
                tickerText = "SAT 28 NOV · --C NO DATA · ---- HPA",
                onEvent = {},
                onLeftDockClick = {},
                onRightDockClick = {},
                onToggleWeatherTicker = {},
            ) { contentModifier ->
                CenterScreenHost(
                    uiState = state,
                    clockText = "08:30",
                    dateText = "SAT 28 NOV 2026",
                    settingsOpen = false,
                    installedIconPacks = emptyList(),
                    locationFix = null,
                    recenterNonce = 0,
                    requestSearchFocus = false,
                    isWaveformPaused = true,
                    callbacks = LauncherCallbacks(
                        onRequestNotificationAccess = { notifGrantClicked = true },
                        onRequestWriteSettings = { writeGrantClicked = true },
                    ),
                    modifier = contentModifier,
                )
            }
        }

        composeRule.onNodeWithText("[GRANT ACCESS]").assertIsDisplayed().performClick()
        assertTrue(notifGrantClicked)

        state = state.copy(activeToolOverlay = LauncherTool.CONTROLS)
        val grantNodes = composeRule.onAllNodesWithText("[GRANT ACCESS]").fetchSemanticsNodes()
        assertEquals(3, grantNodes.size)
        composeRule.onAllNodesWithText("[GRANT ACCESS]")[0].performClick()
        assertTrue(writeGrantClicked)
    }
}

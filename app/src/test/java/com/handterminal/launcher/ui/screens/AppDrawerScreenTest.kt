package com.handterminal.launcher.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.handterminal.launcher.data.apps.AppRepository
import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.AppShortcutItem
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.ui.theme.TerminalTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppDrawerScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleApps = listOf(
        AppEntry(
            packageName = "com.example.alpha",
            activityName = "Main",
            label = "Alpha",
            isSystemApp = false,
            shortcuts = listOf(
                AppShortcutItem("sc1", "com.example.alpha", "New Note"),
            ),
        ),
        AppEntry(
            packageName = "com.example.calc",
            activityName = "Main",
            label = "Calculator",
            isSystemApp = true,
        ),
        AppEntry(
            packageName = "com.example.maps",
            activityName = "Main",
            label = "Maps",
            isSystemApp = true,
        ),
        AppEntry(
            packageName = "com.example.zulu",
            activityName = "Main",
            label = "Zulu",
            isSystemApp = false,
        ),
    )

    @Test
    fun drawerRendersHeaderSearchSettingsAndFiltersGridLive() {
        var homeClicked = false
        var settingsClicked = false
        var queryState by mutableStateOf("")

        composeRule.setContent {
            val filtered = AppRepository.filterApps(sampleApps, emptySet(), queryState)
            TerminalTheme {
                AppDrawerScreen(
                    uiState = LauncherUiState(
                        activeScreen = ScreenView.DRAWER,
                        focusZone = FocusZone.CONTENT,
                        drawerFocusIdx = 1,
                        drawerSearchQuery = queryState,
                        apps = sampleApps,
                        filteredApps = filtered,
                    ),
                    onSearchQueryChange = { queryState = it },
                    onNavigateHome = { homeClicked = true },
                    onOpenSettings = { settingsClicked = true },
                    onLaunchApp = {},
                    onPinLeftDock = {},
                    onPinRightDock = {},
                    onLaunchShortcut = {},
                    onToggleHideApp = {},
                    onOpenAppInfo = {},
                    onUninstallApp = {},
                )
            }
        }

        composeRule.onNodeWithText("< HOME").assertIsDisplayed()
        composeRule.onNodeWithText("APP DRAWER").assertIsDisplayed()
        composeRule.onNodeWithText("SEARCH APPS...").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("OPEN SETTINGS").assertIsDisplayed()
        composeRule.onNodeWithTag("drawer_az_scrubber").assertIsDisplayed()

        // Focused item index 1 ("Calculator") is selected when focusZone == CONTENT
        composeRule.onNodeWithText("Calculator").assertIsSelected()

        composeRule.onNodeWithTag("drawer_search_input").performTextInput("zul")
        composeRule.onNodeWithText("Zulu").assertIsDisplayed()
        composeRule.onNodeWithText("Alpha").assertDoesNotExist()

        composeRule.onNodeWithText("< HOME").performClick()
        composeRule.onNodeWithContentDescription("OPEN SETTINGS").performClick()
        assertTrue(homeClicked)
        assertTrue(settingsClicked)
    }

    @Test
    fun tapLaunchesAndLongPressOpensActionSheetWithShortcutsDockPinningAndConditionalUninstall() {
        var launchedApp: AppEntry? = null
        var pinnedLeft: AppEntry? = null
        var shortcutLaunched: AppShortcutItem? = null
        var hiddenToggled: AppEntry? = null
        var appInfoRequested: AppEntry? = null
        var uninstallRequested: AppEntry? = null

        composeRule.setContent {
            TerminalTheme {
                AppDrawerScreen(
                    uiState = LauncherUiState(
                        activeScreen = ScreenView.DRAWER,
                        apps = sampleApps,
                        filteredApps = sampleApps,
                    ),
                    onSearchQueryChange = {},
                    onNavigateHome = {},
                    onOpenSettings = {},
                    onLaunchApp = { launchedApp = it },
                    onPinLeftDock = { pinnedLeft = it },
                    onPinRightDock = {},
                    onLaunchShortcut = { shortcutLaunched = it },
                    onToggleHideApp = { hiddenToggled = it },
                    onOpenAppInfo = { appInfoRequested = it },
                    onUninstallApp = { uninstallRequested = it },
                )
            }
        }

        // Direct tap launches the app
        composeRule.onNodeWithText("Alpha").performClick()
        assertEquals("com.example.alpha", launchedApp?.packageName)

        fun longPressTile(label: String) {
            composeRule.onNodeWithText(label).performTouchInput {
                longClick(position = center, durationMillis = 1000L)
            }
            composeRule.waitForIdle()
        }

        // User app ("Alpha") shows shortcuts and UNINSTALL
        longPressTile("Alpha")
        composeRule.onNodeWithTag("app_action_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("LEFT DOCK").assertIsDisplayed()
        composeRule.onNodeWithText("RIGHT DOCK").assertIsDisplayed()
        composeRule.onNodeWithText("NEW NOTE").assertIsDisplayed()
        composeRule.onNodeWithText("HIDE FROM DRAWER").assertIsDisplayed()
        composeRule.onNodeWithText("APP INFO").assertIsDisplayed()
        composeRule.onNodeWithText("UNINSTALL").assertIsDisplayed()

        composeRule.onNodeWithText("NEW NOTE").performClick()
        assertEquals("sc1", shortcutLaunched?.id)

        longPressTile("Alpha")
        composeRule.onNodeWithText("LEFT DOCK").performClick()
        assertEquals("com.example.alpha", pinnedLeft?.packageName)

        longPressTile("Alpha")
        composeRule.onNodeWithText("HIDE FROM DRAWER").performClick()
        assertEquals("com.example.alpha", hiddenToggled?.packageName)

        longPressTile("Alpha")
        composeRule.onNodeWithText("APP INFO").performClick()
        assertEquals("com.example.alpha", appInfoRequested?.packageName)

        longPressTile("Alpha")
        composeRule.onNodeWithText("UNINSTALL").performClick()
        assertEquals("com.example.alpha", uninstallRequested?.packageName)

        // System app ("Calculator") omits UNINSTALL
        longPressTile("Calculator")
        composeRule.onNodeWithTag("app_action_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("UNINSTALL").assertDoesNotExist()
        composeRule.onNodeWithText("CLOSE").performClick()
        composeRule.onNodeWithTag("app_action_sheet").assertDoesNotExist()
    }

    @Test
    fun findScrollIndexForLetterResolvesExactAndFallbackSections() {
        assertEquals(0, findScrollIndexForLetter(sampleApps, 'A'))
        assertEquals(1, findScrollIndexForLetter(sampleApps, 'B'))
        assertEquals(2, findScrollIndexForLetter(sampleApps, 'M'))
        assertEquals(3, findScrollIndexForLetter(sampleApps, 'Z'))
        assertEquals(null, findScrollIndexForLetter(emptyList(), 'A'))
    }
}

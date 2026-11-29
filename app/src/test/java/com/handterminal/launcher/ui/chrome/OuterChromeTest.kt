package com.handterminal.launcher.ui.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import com.handterminal.launcher.domain.model.DeviceStatus
import com.handterminal.launcher.domain.model.DockAction
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherSettings
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.domain.model.TerminalThemeId
import com.handterminal.launcher.domain.model.ThumbstickDirection
import com.handterminal.launcher.domain.model.ThumbstickEvent
import com.handterminal.launcher.domain.model.WeatherSnapshot
import com.handterminal.launcher.ui.LauncherShell
import com.handterminal.launcher.ui.theme.TerminalTheme
import com.handterminal.launcher.ui.theme.terminalPaletteFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OuterChromeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun themePalettesMatchMatteOledTokens() {
        val amber = terminalPaletteFor(TerminalThemeId.AMBER)
        assertEquals(Color(0xFF08090B), amber.baseSurface)
        assertEquals(Color(0xCC0F1115), amber.cardFill)
        assertEquals(Color(0xFF2B303A), amber.hairlineBorder)
        assertEquals(Color(0x6BECEEF2), amber.inactiveRing)
        assertEquals(Color(0xFFECEEF2), amber.primaryText)
        assertEquals(Color(0xFF9AA3B0), amber.secondaryText)
        assertEquals(Color(0xFFD49B42), amber.accent)
        assertEquals(Color(0xFFE6C386), amber.highlight)
        assertEquals(Color(0xFFD95C50), amber.alert)

        val crimson = terminalPaletteFor(TerminalThemeId.CRIMSON)
        assertEquals(Color(0xFFC64B52), crimson.accent)
        assertEquals(Color(0xFFE09499), crimson.highlight)
        assertEquals(Color(0xFFD49142), crimson.alert)

        val cyan = terminalPaletteFor(TerminalThemeId.CYAN)
        assertEquals(Color(0xFF509EC2), cyan.accent)
        assertEquals(Color(0xFF97CBE3), cyan.highlight)
        assertEquals(Color(0xFFD95C50), cyan.alert)
    }

    @Test
    fun chamferFramePathBuildsFlatAndCutoutContoursWithinViewportBounds() {
        val flatPath = buildChamferFramePath(
            width = 1080f,
            height = 2400f,
            chamferPx = 24f,
            stepIndentPx = 120f,
            stepDepthPx = 8f,
            cutoutRects = emptyList(),
        )
        val flatBounds = flatPath.getBounds()
        assertFalse(flatBounds.isEmpty)
        assertEquals(0f, flatBounds.left, 1f)
        assertEquals(1080f, flatBounds.right, 1f)
        assertEquals(0f, flatBounds.top, 1f)
        assertEquals(2400f, flatBounds.bottom, 1f)

        val notchedPath = buildChamferFramePath(
            width = 1080f,
            height = 2400f,
            chamferPx = 24f,
            stepIndentPx = 120f,
            stepDepthPx = 8f,
            cutoutRects = listOf(Rect(left = 460f, top = 0f, right = 620f, bottom = 72f)),
        )
        val notchedBounds = notchedPath.getBounds()
        assertFalse(notchedBounds.isEmpty)
        assertEquals(0f, notchedBounds.top, 1f)
        assertEquals(2400f, notchedBounds.bottom, 1f)
    }

    @Test
    fun thumbstickDirectionClassifierRespectsRadialThresholdAndQuadrants() {
        val threshold = 48f
        assertNull(classifyThumbstickDirection(dx = 10f, dy = -10f, thresholdPx = threshold))
        assertNull(classifyThumbstickDirection(dx = 30f, dy = 30f, thresholdPx = threshold))

        assertEquals(
            ThumbstickDirection.UP,
            classifyThumbstickDirection(dx = 5f, dy = -60f, thresholdPx = threshold),
        )
        assertEquals(
            ThumbstickDirection.DOWN,
            classifyThumbstickDirection(dx = -8f, dy = 64f, thresholdPx = threshold),
        )
        assertEquals(
            ThumbstickDirection.LEFT,
            classifyThumbstickDirection(dx = -58f, dy = 12f, thresholdPx = threshold),
        )
        assertEquals(
            ThumbstickDirection.RIGHT,
            classifyThumbstickDirection(dx = 72f, dy = -15f, thresholdPx = threshold),
        )
    }

    @Test
    fun edgeTickerFormatsDateWeatherAndPressure() {
        val snapshot = WeatherSnapshot(
            temperatureC = 25.4,
            conditionLabel = "CLEAR",
            pressureHpa = 1014,
        )
        assertEquals(
            "FRI 27 NOV · 25C CLEAR · 1014 HPA",
            formatEdgeTickerText(dateLabel = "FRI 27 NOV", weather = snapshot, useFahrenheit = false),
        )
        assertEquals(
            "FRI 27 NOV · 78F CLEAR · 1014 HPA",
            formatEdgeTickerText(dateLabel = "FRI 27 NOV", weather = snapshot, useFahrenheit = true),
        )
        assertEquals(
            "FRI 27 NOV · --C NO DATA · ---- HPA",
            formatEdgeTickerText(dateLabel = "FRI 27 NOV", weather = null, useFahrenheit = false),
        )
    }

    @Test
    fun launcherShellRendersChromeAndRoutesInteractions() {
        val events = mutableListOf<ThumbstickEvent>()
        var leftDockTapped = false
        var rightDockTapped = false
        var weatherTickerTapped = false

        val uiState = LauncherUiState(
            activeCategoryId = com.handterminal.launcher.domain.model.DefaultCategories.HOME_ID,
            resolvedRailItems = listOf(
                com.handterminal.launcher.domain.model.RailItem.OpenTool(
                    com.handterminal.launcher.domain.model.LauncherTool.ALL_APPS,
                    "APPS",
                ),
                com.handterminal.launcher.domain.model.RailItem.LaunchApp(
                    packageName = "com.example.note",
                    label = "Note",
                ),
            ),
            railFocusIdx = 0,
            focusZone = FocusZone.RAIL,
            sidebarsOpen = true,
            deviceStatus = DeviceStatus(
                modelName = "Pixel 9 Pro",
                batteryPercent = 84,
                networkSummary = "5G",
                signalBars = 3,
            ),
            settings = LauncherSettings(
                themeId = TerminalThemeId.CYAN,
                leftDockAction = DockAction.LaunchApp(packageName = "com.dialer", label = "PHONE"),
                rightDockAction = DockAction.LaunchApp(packageName = "com.camera", label = "CAMERA"),
            ),
        )

        composeRule.setContent {
            LauncherShell(
                uiState = uiState,
                clockText = "00:29",
                tickerText = "FRI 27 NOV · 25C CLEAR · 1014 HPA",
                onEvent = { events.add(it) },
                onLeftDockClick = { leftDockTapped = true },
                onRightDockClick = { rightDockTapped = true },
                onToggleWeatherTicker = { weatherTickerTapped = true },
            ) { contentModifier ->
                Box(modifier = contentModifier.fillMaxSize()) {
                    ChamferCard(title = "SYSTEM", focused = true) {
                        BasicText(
                            text = "READY",
                            style = TerminalTheme.typography.body,
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("[84%]").assertIsDisplayed()
        composeRule.onNodeWithText("00:29").assertIsDisplayed()
        composeRule.onNodeWithText("Pixel 9 Pro").assertDoesNotExist()
        composeRule.onNodeWithText("SYSTEM").assertIsDisplayed()
        composeRule.onNodeWithText("READY").assertIsDisplayed()

        composeRule.onNodeWithTag("left_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("vertical_edge_ticker").assertIsDisplayed()
        composeRule.onNodeWithTag("category_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("top_alerts_badge").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("APPS").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Note").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Category COMMS").performClick()
        assertTrue(events.contains(ThumbstickEvent.SelectCategory("comms")))

        composeRule.onNodeWithTag("top_alerts_badge").performClick()
        assertTrue(events.contains(ThumbstickEvent.OpenTool(com.handterminal.launcher.domain.model.LauncherTool.NOTIFICATIONS)))

        composeRule.onNodeWithTag("category_strip")
            .performScrollToNode(hasContentDescription("Edit categories"))
        composeRule.onNodeWithContentDescription("Edit categories").performClick()
        assertTrue(events.contains(ThumbstickEvent.OpenTool(com.handterminal.launcher.domain.model.LauncherTool.CATEGORY_EDITOR)))

        composeRule.onNodeWithTag("vertical_edge_ticker").performClick()
        assertTrue(weatherTickerTapped)

        composeRule.onNodeWithTag("dock_left_ring").assertDoesNotExist()
        composeRule.onNodeWithTag("dock_right_ring").assertDoesNotExist()

        composeRule.onNodeWithTag("thumbstick_nub").performClick()
        assertTrue(events.contains(ThumbstickEvent.Tap))

        composeRule.onNodeWithTag("thumbstick_nub").performClick()
        assertTrue(events.contains(ThumbstickEvent.SelectCategory(com.handterminal.launcher.domain.model.DefaultCategories.HOME_ID)))
    }

    @Test
    fun launcherShellHidesSidebarsWhenCollapsed() {
        val collapsedState = LauncherUiState(
            sidebarsOpen = false,
            settings = LauncherSettings(themeId = TerminalThemeId.CRIMSON),
        )

        composeRule.setContent {
            LauncherShell(
                uiState = collapsedState,
                clockText = "12:00",
                tickerText = "FRI 27 NOV · 25C CLEAR · 1014 HPA",
                onEvent = {},
                onLeftDockClick = {},
                onRightDockClick = {},
                onToggleWeatherTicker = {},
            ) { contentModifier ->
                Box(modifier = contentModifier.fillMaxSize())
            }
        }

        composeRule.onNodeWithTag("left_rail").assertDoesNotExist()
        composeRule.onNodeWithTag("vertical_edge_ticker").assertDoesNotExist()
        composeRule.onNodeWithTag("category_strip").assertDoesNotExist()
    }

    @Test
    fun thumbstickDetentDragAndDeadzoneHoldEmitExpectedEvents() {
        val events = mutableListOf<ThumbstickEvent>()

        composeRule.setContent {
            LauncherShell(
                uiState = LauncherUiState(),
                clockText = "00:30",
                tickerText = "FRI 27 NOV · 25C CLEAR · 1014 HPA",
                onEvent = { events.add(it) },
                onLeftDockClick = {},
                onRightDockClick = {},
                onToggleWeatherTicker = {},
            ) { contentModifier ->
                Box(modifier = contentModifier.fillMaxSize())
            }
        }

        // Directional drag past 16dp detent emits Move(RIGHT) without Tap
        composeRule.onNodeWithTag("thumbstick_nub").performTouchInput {
            down(center)
            moveBy(Offset(x = 80f, y = 0f), delayMillis = 20L)
            up()
        }
        assertTrue(events.contains(ThumbstickEvent.Move(ThumbstickDirection.RIGHT)))
        assertFalse(events.contains(ThumbstickEvent.Tap))

        events.clear()

        // Stationary hold inside 14dp deadzone for >= 360ms emits HoldToggleSidebars
        composeRule.onNodeWithTag("thumbstick_nub").performTouchInput {
            down(center)
            advanceEventTime(420L)
            up()
        }
        composeRule.waitForIdle()
        assertTrue(events.contains(ThumbstickEvent.HoldToggleSidebars))
        assertFalse(events.contains(ThumbstickEvent.Tap))
    }

    @Test
    fun chargingStateRendersGlowingPerimeterAndBattery() {
        val chargingState = LauncherUiState(
            deviceStatus = DeviceStatus(
                batteryPercent = 92,
                isCharging = true,
                networkSummary = "WIFI",
                signalBars = 4,
            ),
        )

        composeRule.setContent {
            LauncherShell(
                uiState = chargingState,
                clockText = "14:45",
                tickerText = "SAT 28 NOV · 28C CLEAR",
                onEvent = {},
                onLeftDockClick = {},
                onRightDockClick = {},
                onToggleWeatherTicker = {},
            ) { contentModifier ->
                Box(modifier = contentModifier.fillMaxSize())
            }
        }

        composeRule.onNodeWithText("[92%]").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Power glyph").assertIsDisplayed()
    }
}

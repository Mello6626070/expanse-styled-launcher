package com.handterminal.launcher.ui.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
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
import com.handterminal.launcher.domain.model.ThumbstickDirection
import com.handterminal.launcher.domain.model.ThumbstickEvent
import com.handterminal.launcher.domain.model.WeatherSnapshot
import com.handterminal.launcher.ui.LauncherShell
import com.handterminal.launcher.ui.theme.TerminalTheme
import com.handterminal.launcher.ui.theme.terminalPaletteForBattery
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
    fun batteryReactivePaletteInterpolatesAcrossThresholds() {
        val full = terminalPaletteForBattery(100)
        assertEquals(Color(0xFF08090B), full.baseSurface)
        assertEquals(Color(0xCC0F1115), full.cardFill)
        assertEquals(Color(0xFF2B303A), full.hairlineBorder)
        assertEquals(Color(0x6BECEEF2), full.inactiveRing)
        assertEquals(Color(0xFFECEEF2), full.primaryText)
        assertEquals(Color(0xFF9AA3B0), full.secondaryText)
        assertEquals(Color(0xFF509EC2), full.accent)
        assertEquals(Color(0xFF97CBE3), full.highlight)
        assertEquals(Color(0xFFD95C50), full.alert)

        val mid = terminalPaletteForBattery(50)
        assertEquals(Color(0xFFD49B42), mid.accent)
        assertEquals(Color(0xFFE6C386), mid.highlight)

        val lowThreshold = terminalPaletteForBattery(20)
        assertEquals(Color(0xFFC64B52), lowThreshold.accent)
        assertEquals(Color(0xFFE09499), lowThreshold.highlight)

        val critical = terminalPaletteForBattery(5)
        assertEquals(lowThreshold.accent, critical.accent)
        assertEquals(lowThreshold.highlight, critical.highlight)

        val blendedHigh = terminalPaletteForBattery(75)
        assertTrue(blendedHigh.accent != full.accent && blendedHigh.accent != mid.accent)

        val blendedMidLow = terminalPaletteForBattery(35)
        assertTrue(blendedMidLow.accent != mid.accent && blendedMidLow.accent != lowThreshold.accent)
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
        composeRule.onNodeWithTag("category_strip").assertDoesNotExist()
        composeRule.onNodeWithTag("top_alerts_badge").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Category HOME").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Category APPS").assertExists()

        composeRule.onNodeWithContentDescription("Category COMMS").performClick()
        assertTrue(events.contains(ThumbstickEvent.SelectCategory("comms")))

        composeRule.onNodeWithTag("top_alerts_badge").performClick()
        assertTrue(events.contains(ThumbstickEvent.OpenTool(com.handterminal.launcher.domain.model.LauncherTool.NOTIFICATIONS)))

        composeRule.onNodeWithTag("vertical_edge_ticker").performClick()
        assertTrue(weatherTickerTapped)

        composeRule.onNodeWithTag("dock_left_ring").assertDoesNotExist()
        composeRule.onNodeWithTag("dock_right_ring").assertDoesNotExist()

        composeRule.onNodeWithTag("dock_sidebar_toggle").performClick()
        assertTrue(events.contains(ThumbstickEvent.HoldToggleSidebars))
    }

    @Test
    fun launcherShellHidesSidebarsWhenCollapsed() {
        val collapsedState = LauncherUiState(
            sidebarsOpen = false,
            settings = LauncherSettings(),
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
    fun sidebarToggleButtonEmitsHoldToggleSidebars() {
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

        composeRule.onNodeWithTag("dock_sidebar_toggle").performClick()
        assertTrue(events.contains(ThumbstickEvent.HoldToggleSidebars))
    }

    @Test
    fun topStatusBarKeepsLeftAndRightClustersClearOfCenterZone() {
        composeRule.setContent {
            TerminalTheme(batteryPercent = 84) {
                Box(modifier = Modifier.width(360.dp)) {
                    TopStatusBar(
                        deviceStatus = DeviceStatus(batteryPercent = 84, networkSummary = "5G", signalBars = 4),
                        clockText = "00:29",
                        unreadCount = 3,
                    )
                }
            }
        }

        val batteryBounds = composeRule.onNodeWithText("[84%]").fetchSemanticsNode().boundsInRoot
        val alertsBounds = composeRule.onNodeWithTag("top_alerts_badge").fetchSemanticsNode().boundsInRoot
        val clockBounds = composeRule.onNodeWithText("00:29").fetchSemanticsNode().boundsInRoot
        val centerGap = alertsBounds.left - batteryBounds.right
        assertTrue("Center cutout gap should be at least 120px, was $centerGap", centerGap >= 120f)
        assertTrue("Clock ($clockBounds) should sit right of alerts ($alertsBounds)", clockBounds.left >= alertsBounds.right)
        assertTrue("Battery readout should stay anchored near left edge, was ${batteryBounds.left}", batteryBounds.left < 75f)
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
        composeRule.onNodeWithContentDescription("Signal glyph").assertIsDisplayed()
    }

    @Test
    fun newNonOngoingAlertTriggersEdgeFlash() {
        val uiState = androidx.compose.runtime.mutableStateOf(
            LauncherUiState(
                deviceStatus = DeviceStatus(batteryPercent = 45),
                notifications = emptyList(),
            ),
        )

        composeRule.setContent {
            LauncherShell(
                uiState = uiState.value,
                clockText = "02:15",
                tickerText = "MON 30 NOV · 22C CLEAR",
                onEvent = {},
                onLeftDockClick = {},
                onRightDockClick = {},
                onToggleWeatherTicker = {},
            ) { contentModifier ->
                Box(modifier = contentModifier.fillMaxSize())
            }
        }

        uiState.value = uiState.value.copy(
            notifications = listOf(
                com.handterminal.launcher.domain.model.NotificationItem(
                    key = "alert-1",
                    packageName = "com.example.comms",
                    appLabel = "COMMS",
                    title = "Incoming",
                    text = "Telemetry ping",
                    isOngoing = false,
                ),
            ),
        )
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1100L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_alerts_badge").assertIsDisplayed()
    }
}

package com.handterminal.launcher.domain

import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.ControlsState
import com.handterminal.launcher.domain.model.DefaultCategories
import com.handterminal.launcher.domain.model.DeviceStatus
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherTool
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.MediaState
import com.handterminal.launcher.domain.model.NotificationFilter
import com.handterminal.launcher.domain.model.NotificationItem
import com.handterminal.launcher.domain.model.RailItem
import com.handterminal.launcher.domain.model.ThumbstickDirection
import com.handterminal.launcher.domain.model.ThumbstickEffect
import com.handterminal.launcher.domain.model.ThumbstickEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbstickReducerTest {

    private fun sampleApps(count: Int): List<AppEntry> =
        (0 until count).map { idx ->
            AppEntry(
                packageName = "com.example.app$idx",
                activityName = "MainActivity",
                label = "App $idx",
            )
        }

    private fun sampleNotifications(): List<NotificationItem> = listOf(
        NotificationItem(
            key = "app-1",
            packageName = "com.chat.app",
            appLabel = "Chat",
            title = "Message",
            text = "Ping",
            isSystem = false,
        ),
        NotificationItem(
            key = "sys-1",
            packageName = "android",
            appLabel = "System",
            title = "USB",
            text = "Charging",
            isSystem = true,
        ),
        NotificationItem(
            key = "app-2",
            packageName = "com.mail.app",
            appLabel = "Mail",
            title = "Inbox",
            text = "Update",
            isSystem = false,
        ),
    )

    @Test
    fun railNavigatesCategoriesAndSwitchesImmediately() {
        val state = LauncherUiState(
            activeCategoryId = DefaultCategories.HOME_ID,
            railFocusIdx = 0,
            focusZone = FocusZone.RAIL,
        )

        val (downState, downFx) = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.DOWN))
        assertEquals(DefaultCategories.COMMS_ID, downState.activeCategoryId)
        assertEquals(FocusZone.RAIL, downState.focusZone)
        assertTrue(downFx.contains(ThumbstickEffect.CategoryChanged(DefaultCategories.COMMS_ID)))

        val (upWrapped, upFx) = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.UP))
        assertEquals(DefaultCategories.ALL_APPS_ID, upWrapped.activeCategoryId)
        assertEquals(FocusZone.RAIL, upWrapped.focusZone)
        assertTrue(upFx.contains(ThumbstickEffect.CategoryChanged(DefaultCategories.ALL_APPS_ID)))
    }

    @Test
    fun railRightEntersContentAndLeftReturnsToRail() {
        val base = LauncherUiState(
            activeCategoryId = DefaultCategories.NAV_ID,
            resolvedRailItems = emptyList(),
            railFocusIdx = 0,
            focusZone = FocusZone.RAIL,
        )

        val (leftState, leftEffects) = ThumbstickReducer.reduce(base, ThumbstickEvent.Move(ThumbstickDirection.LEFT))
        assertEquals(FocusZone.RAIL, leftState.focusZone)
        assertTrue(leftEffects.isEmpty())

        val (rightState, rightEffects) = ThumbstickReducer.reduce(base, ThumbstickEvent.Move(ThumbstickDirection.RIGHT))
        assertEquals(FocusZone.CONTENT, rightState.focusZone)
        assertTrue(rightEffects.contains(ThumbstickEffect.HapticDetent))

        val (returned, _) = ThumbstickReducer.reduce(rightState, ThumbstickEvent.Back)
        assertEquals(FocusZone.RAIL, returned.focusZone)
    }

    @Test
    fun railUpDownWithEmptyVisibleCategoriesDoesNotCrash() {
        val emptySettings = com.handterminal.launcher.domain.model.LauncherSettings(categories = emptyList())
        val base = LauncherUiState(settings = emptySettings, focusZone = FocusZone.RAIL)
        val (downState, downFx) = ThumbstickReducer.reduce(base, ThumbstickEvent.Move(ThumbstickDirection.DOWN))
        assertEquals(base, downState)
        assertTrue(downFx.isEmpty())
    }

    @Test
    fun allAppsCategoryNavigatesFilteredAppsInContent() {
        val apps = sampleApps(6)
        val state = LauncherUiState(
            activeCategoryId = DefaultCategories.ALL_APPS_ID,
            activeToolOverlay = null,
            focusZone = FocusZone.CONTENT,
            drawerFocusIdx = 0,
            apps = apps,
            filteredApps = apps,
        )
        val (moved, _) = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.RIGHT))
        assertEquals(1, moved.drawerFocusIdx)

        val (_, launchFx) = ThumbstickReducer.reduce(moved, ThumbstickEvent.Tap)
        assertTrue(launchFx.contains(ThumbstickEffect.LaunchApp(apps[1])))
    }

    @Test
    fun weatherDrawerToolOpensNavMapOverlay() {
        val state = LauncherUiState(activeCategoryId = DefaultCategories.HOME_ID)
        val (opened, _) = ThumbstickReducer.reduce(state, ThumbstickEvent.OpenTool(LauncherTool.WEATHER_DRAWER))
        assertEquals(LauncherTool.NAV_MAP, opened.activeToolOverlay)
        assertTrue(opened.weatherDrawerOpen)
    }

    @Test
    fun drawerNavigationMovesInFourColumnGridBoundedByFilteredApps() {
        val apps = sampleApps(10)
        var state = LauncherUiState(
            activeCategoryId = DefaultCategories.HOME_ID,
            activeToolOverlay = LauncherTool.ALL_APPS,
            resolvedRailItems = listOf(RailItem.OpenTool(LauncherTool.ALL_APPS, "APPS")),
            railFocusIdx = 0,
            focusZone = FocusZone.CONTENT,
            drawerFocusIdx = 0,
            apps = apps,
            filteredApps = apps,
        )

        state = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.RIGHT)).first
        assertEquals(1, state.drawerFocusIdx)

        state = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.DOWN)).first
        assertEquals(5, state.drawerFocusIdx)

        state = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.DOWN)).first
        assertEquals(9, state.drawerFocusIdx)

        // Down from last row stays bounded
        state = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.DOWN)).first
        assertEquals(9, state.drawerFocusIdx)

        // Right from last item stays bounded
        state = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.RIGHT)).first
        assertEquals(9, state.drawerFocusIdx)

        state = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.UP)).first
        assertEquals(5, state.drawerFocusIdx)

        state = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.LEFT)).first
        assertEquals(4, state.drawerFocusIdx)

        // Up from row 0 stays in same column
        val row0Col1 = state.copy(drawerFocusIdx = 1)
        val (upAtTop, _) = ThumbstickReducer.reduce(row0Col1, ThumbstickEvent.Move(ThumbstickDirection.UP))
        assertEquals(1, upAtTop.drawerFocusIdx)
    }

    @Test
    fun drawerLeftFromColumnZeroOrEmptyListReturnsToRailAndTapLaunchesApp() {
        val apps = sampleApps(6)
        val col0State = LauncherUiState(
            activeCategoryId = DefaultCategories.HOME_ID,
            activeToolOverlay = LauncherTool.ALL_APPS,
            resolvedRailItems = listOf(
                RailItem.OpenTool(LauncherTool.ALL_APPS, "APPS"),
                RailItem.OpenTool(LauncherTool.CONTROLS, "CTRL"),
                RailItem.OpenTool(LauncherTool.SETTINGS, "SET"),
            ),
            railFocusIdx = 2,
            focusZone = FocusZone.CONTENT,
            sidebarsOpen = false,
            drawerFocusIdx = 4,
            filteredApps = apps,
        )

        val (backFromCol0, _) = ThumbstickReducer.reduce(col0State, ThumbstickEvent.Move(ThumbstickDirection.LEFT))
        assertEquals(FocusZone.RAIL, backFromCol0.focusZone)
        assertEquals(0, backFromCol0.railFocusIdx)
        assertTrue(backFromCol0.sidebarsOpen)

        val emptyState = col0State.copy(drawerFocusIdx = 0, filteredApps = emptyList())
        val (backFromEmpty, _) = ThumbstickReducer.reduce(emptyState, ThumbstickEvent.Move(ThumbstickDirection.LEFT))
        assertEquals(FocusZone.RAIL, backFromEmpty.focusZone)
        assertEquals(0, backFromEmpty.railFocusIdx)
        assertTrue(backFromEmpty.sidebarsOpen)

        val launchState = col0State.copy(drawerFocusIdx = 5)
        val (_, launchEffects) = ThumbstickReducer.reduce(launchState, ThumbstickEvent.Tap)
        assertTrue(launchEffects.contains(ThumbstickEffect.LaunchApp(apps[5])))
    }

    @Test
    fun notificationsSteppingFilteringRailReturnAndTapDismiss() {
        val items = sampleNotifications()
        var state = LauncherUiState(
            activeCategoryId = DefaultCategories.HOME_ID,
            activeToolOverlay = LauncherTool.NOTIFICATIONS,
            resolvedRailItems = List(4) { RailItem.OpenTool(LauncherTool.ALL_APPS, "ITEM $it") },
            railFocusIdx = 3,
            focusZone = FocusZone.CONTENT,
            sidebarsOpen = false,
            notifications = items,
            notificationFocusIdx = 0,
            notificationFilter = NotificationFilter.ALL,
        )

        state = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.DOWN)).first
        assertEquals(1, state.notificationFocusIdx)

        state = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.UP)).first
        assertEquals(0, state.notificationFocusIdx)

        // Right cycles ALL -> APPS -> SYSTEM -> ALL
        state = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.RIGHT)).first
        assertEquals(NotificationFilter.APPS, state.notificationFilter)
        assertEquals(2, state.filteredNotifications.size)

        state = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.RIGHT)).first
        assertEquals(NotificationFilter.SYSTEM, state.notificationFilter)
        assertEquals(1, state.filteredNotifications.size)

        val (_, dismissEffects) = ThumbstickReducer.reduce(state, ThumbstickEvent.Tap)
        assertTrue(dismissEffects.contains(ThumbstickEffect.DismissNotification("sys-1")))

        state = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.RIGHT)).first
        assertEquals(NotificationFilter.ALL, state.notificationFilter)

        val (backToRail, _) = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.LEFT))
        assertEquals(FocusZone.RAIL, backToRail.focusZone)
        assertEquals(0, backToRail.railFocusIdx)
        assertTrue(backToRail.sidebarsOpen)
    }

    @Test
    fun controlsNavigationSlidersRailReturnAndAllEightTapEffects() {
        var state = LauncherUiState(
            activeCategoryId = DefaultCategories.SYSTEM_ID,
            activeToolOverlay = LauncherTool.CONTROLS,
            resolvedRailItems = List(5) { RailItem.OpenTool(LauncherTool.CONTROLS, "ITEM $it") },
            railFocusIdx = 4,
            focusZone = FocusZone.CONTENT,
            sidebarsOpen = false,
            controlsFocusIdx = 0,
            controls = ControlsState(brightnessPercent = 95, volumePercent = 10),
        )

        // Row 0 Brightness: Right increases by 10 capped at 100
        val (brightUp, brightUpFx) = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.RIGHT))
        assertEquals(100, brightUp.controls.brightnessPercent)
        assertTrue(brightUpFx.contains(ThumbstickEffect.AdjustBrightness(100)))

        // Row 1 Volume: Left decreases by 10, then Left at 0% returns to RAIL
        state = brightUp.copy(controlsFocusIdx = 1)
        val (volDown, volDownFx) = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.LEFT))
        assertEquals(0, volDown.controls.volumePercent)
        assertEquals(FocusZone.CONTENT, volDown.focusZone)
        assertTrue(volDownFx.contains(ThumbstickEffect.AdjustVolume(0)))

        val (volLeftAtZero, _) = ThumbstickReducer.reduce(volDown, ThumbstickEvent.Move(ThumbstickDirection.LEFT))
        assertEquals(FocusZone.RAIL, volLeftAtZero.focusZone)
        assertEquals(4, volLeftAtZero.railFocusIdx)
        assertTrue(volLeftAtZero.sidebarsOpen)

        // Left from rows 2..7 returns immediately to RAIL (railFocusIdx = 4 for SYSTEM_ID)
        for (row in 2..7) {
            val rowState = state.copy(controlsFocusIdx = row, focusZone = FocusZone.CONTENT, sidebarsOpen = false)
            val (returned, _) = ThumbstickReducer.reduce(rowState, ThumbstickEvent.Move(ThumbstickDirection.LEFT))
            assertEquals("Row $row should return to RAIL", FocusZone.RAIL, returned.focusZone)
            assertEquals(4, returned.railFocusIdx)
            assertTrue(returned.sidebarsOpen)
        }

        // Up/Down bounded across rows 0..7
        var walk = state.copy(controlsFocusIdx = 0)
        walk = ThumbstickReducer.reduce(walk, ThumbstickEvent.Move(ThumbstickDirection.UP)).first
        assertEquals(0, walk.controlsFocusIdx)
        repeat(10) {
            walk = ThumbstickReducer.reduce(walk, ThumbstickEvent.Move(ThumbstickDirection.DOWN)).first
        }
        assertEquals(7, walk.controlsFocusIdx)

        // Tap effects for rows 0..7
        val expectedTapEffects = listOf(
            ThumbstickEffect.ToggleAutoBrightness,
            ThumbstickEffect.CycleVolumeChannel,
            ThumbstickEffect.OpenInternetPanel,
            ThumbstickEffect.OpenBluetoothPanel,
            ThumbstickEffect.ToggleFlashlight,
            ThumbstickEffect.ToggleDnd,
            ThumbstickEffect.CycleSoundMode,
            ThumbstickEffect.ToggleAutoRotate,
        )
        expectedTapEffects.forEachIndexed { row, expected ->
            val (_, fx) = ThumbstickReducer.reduce(state.copy(controlsFocusIdx = row), ThumbstickEvent.Tap)
            assertTrue("Row $row expected $expected in $fx", fx.contains(expected))
        }
    }

    @Test
    fun homeContentRoutesMediaControlsWhenPresentOrTogglesDeviceCardWhenAbsent() {
        val withMedia = LauncherUiState(
            activeCategoryId = DefaultCategories.HOME_ID,
            resolvedRailItems = listOf(RailItem.OpenTool(LauncherTool.ALL_APPS, "APPS")),
            railFocusIdx = 0,
            focusZone = FocusZone.CONTENT,
            sidebarsOpen = false,
            media = MediaState(title = "Track", artist = "Artist", isPlaying = true),
        )

        val (_, prevFx) = ThumbstickReducer.reduce(withMedia, ThumbstickEvent.Move(ThumbstickDirection.UP))
        assertTrue(prevFx.contains(ThumbstickEffect.MediaPrevious))

        val (_, nextFx) = ThumbstickReducer.reduce(withMedia, ThumbstickEvent.Move(ThumbstickDirection.DOWN))
        assertTrue(nextFx.contains(ThumbstickEffect.MediaNext))

        val (_, playPauseFx) = ThumbstickReducer.reduce(withMedia, ThumbstickEvent.Tap)
        assertTrue(playPauseFx.contains(ThumbstickEffect.ToggleMediaPlayPause))

        val withoutMedia = withMedia.copy(media = null, deviceStatus = DeviceStatus(expanded = true))
        val (collapsedState, toggleFx) = ThumbstickReducer.reduce(withoutMedia, ThumbstickEvent.Move(ThumbstickDirection.DOWN))
        assertFalse(collapsedState.deviceStatus.expanded)
        assertTrue(toggleFx.contains(ThumbstickEffect.ToggleDeviceCard))

        val (backRail, _) = ThumbstickReducer.reduce(withMedia, ThumbstickEvent.Move(ThumbstickDirection.LEFT))
        assertEquals(FocusZone.RAIL, backRail.focusZone)
        assertEquals(0, backRail.railFocusIdx)
        assertTrue(backRail.sidebarsOpen)
    }

    @Test
    fun navContentTogglesWeatherDrawerAndRoutesTapAndBack() {
        val state = LauncherUiState(
            activeCategoryId = DefaultCategories.NAV_ID,
            resolvedRailItems = listOf(
                RailItem.OpenTool(LauncherTool.WEATHER_DRAWER, "ATMOS"),
                RailItem.LaunchApp("com.maps", label = "Maps"),
            ),
            railFocusIdx = 1,
            activeToolOverlay = LauncherTool.NAV_MAP,
            focusZone = FocusZone.CONTENT,
            sidebarsOpen = false,
            weatherDrawerOpen = false,
        )

        val (upState, upFx) = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.UP))
        assertEquals(state, upState)
        assertTrue(upFx.isEmpty())

        val (downState, downFx) = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.DOWN))
        assertEquals(state, downState)
        assertTrue(downFx.isEmpty())

        val (_, recenterFx) = ThumbstickReducer.reduce(state, ThumbstickEvent.Tap)
        assertTrue(recenterFx.contains(ThumbstickEffect.RecenterMap))

        // Right opens atmospheric drawer; Tap refreshes weather while open
        val (drawerOpenState, drawerFx) = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.RIGHT))
        assertTrue(drawerOpenState.weatherDrawerOpen)
        assertTrue(drawerFx.contains(ThumbstickEffect.HapticDetent))

        val (_, refreshFx) = ThumbstickReducer.reduce(drawerOpenState, ThumbstickEvent.Tap)
        assertTrue(refreshFx.contains(ThumbstickEffect.RefreshWeather))

        // Left closes drawer first without leaving CONTENT, then second Left returns to RAIL
        val (drawerClosedState, _) = ThumbstickReducer.reduce(drawerOpenState, ThumbstickEvent.Move(ThumbstickDirection.LEFT))
        assertFalse(drawerClosedState.weatherDrawerOpen)
        assertEquals(FocusZone.CONTENT, drawerClosedState.focusZone)

        val (backRail, _) = ThumbstickReducer.reduce(drawerClosedState, ThumbstickEvent.Move(ThumbstickDirection.LEFT))
        assertEquals(FocusZone.RAIL, backRail.focusZone)
        assertEquals(0, backRail.railFocusIdx)
        assertTrue(backRail.sidebarsOpen)

        // Back closes drawer before exiting CONTENT
        val (backClosedDrawer, _) = ThumbstickReducer.reduce(drawerOpenState, ThumbstickEvent.Back)
        assertFalse(backClosedDrawer.weatherDrawerOpen)
        assertEquals(FocusZone.CONTENT, backClosedDrawer.focusZone)
    }

    @Test
    fun legacyNavScreenAndWeatherDrawerOpenNavMapWithoutNavCategory() {
        val start = LauncherUiState(activeCategoryId = DefaultCategories.HOME_ID)
        val (navState, navFx) = ThumbstickReducer.reduce(start, ThumbstickEvent.SelectScreen(ScreenView.NAV))
        assertEquals(LauncherTool.NAV_MAP, navState.activeToolOverlay)
        assertEquals(DefaultCategories.HOME_ID, navState.activeCategoryId)
        assertTrue(navFx.contains(ThumbstickEffect.OpenTool(LauncherTool.NAV_MAP)))

        val (weatherState, _) = ThumbstickReducer.reduce(start, ThumbstickEvent.OpenTool(LauncherTool.WEATHER_DRAWER))
        assertEquals(LauncherTool.NAV_MAP, weatherState.activeToolOverlay)
        assertTrue(weatherState.weatherDrawerOpen)
        assertEquals(DefaultCategories.HOME_ID, weatherState.activeCategoryId)
    }

    @Test
    fun holdTogglesSidebarsFocusLeftRailRevealsSidebarsAndBackStepsOutCleanly() {
        val start = LauncherUiState(
            activeCategoryId = DefaultCategories.COMMS_ID,
            activeToolOverlay = LauncherTool.ALL_APPS,
            resolvedRailItems = List(3) { RailItem.OpenTool(LauncherTool.ALL_APPS, "ITEM $it") },
            railFocusIdx = 2,
            focusZone = FocusZone.CONTENT,
            sidebarsOpen = true,
        )

        val (hiddenSidebars, _) = ThumbstickReducer.reduce(start, ThumbstickEvent.HoldToggleSidebars)
        assertFalse(hiddenSidebars.sidebarsOpen)

        val (shownSidebars, _) = ThumbstickReducer.reduce(hiddenSidebars, ThumbstickEvent.HoldToggleSidebars)
        assertTrue(shownSidebars.sidebarsOpen)

        val (focusedRail, _) = ThumbstickReducer.reduce(hiddenSidebars, ThumbstickEvent.FocusLeftRail)
        assertEquals(FocusZone.RAIL, focusedRail.focusZone)
        assertEquals(1, focusedRail.railFocusIdx)
        assertTrue(focusedRail.sidebarsOpen)

        // Back 1: closes activeToolOverlay first
        val (backClosedTool, _) = ThumbstickReducer.reduce(hiddenSidebars, ThumbstickEvent.Back)
        assertEquals(null, backClosedTool.activeToolOverlay)
        assertEquals(FocusZone.CONTENT, backClosedTool.focusZone)

        // Back 2: CONTENT -> RAIL (and reveals sidebars)
        val (backToRail, _) = ThumbstickReducer.reduce(backClosedTool, ThumbstickEvent.Back)
        assertEquals(FocusZone.RAIL, backToRail.focusZone)
        assertEquals(DefaultCategories.COMMS_ID, backToRail.activeCategoryId)
        assertTrue(backToRail.sidebarsOpen)

        // Back 3: secondary category -> HOME
        val (backToHome, _) = ThumbstickReducer.reduce(backToRail, ThumbstickEvent.Back)
        assertEquals(DefaultCategories.HOME_ID, backToHome.activeCategoryId)
        assertEquals(0, backToHome.railFocusIdx)
        assertEquals(FocusZone.RAIL, backToHome.focusZone)

        // Back 4 at HOME + RAIL: no-op
        val (backAtHome, backFx) = ThumbstickReducer.reduce(backToHome, ThumbstickEvent.Back)
        assertEquals(backToHome, backAtHome)
        assertTrue(backFx.isEmpty())
    }
}

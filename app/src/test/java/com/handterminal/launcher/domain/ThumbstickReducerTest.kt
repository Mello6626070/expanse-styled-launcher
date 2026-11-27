package com.handterminal.launcher.domain

import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.ControlsState
import com.handterminal.launcher.domain.model.DeviceStatus
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.MediaState
import com.handterminal.launcher.domain.model.NotificationFilter
import com.handterminal.launcher.domain.model.NotificationItem
import com.handterminal.launcher.domain.model.ScreenView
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
    fun railUpAndDownWrapAcrossAllSixScreensAndUpdateActiveScreenImmediately() {
        var state = LauncherUiState()

        val (down1, effects1) = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.DOWN))
        assertEquals(1, down1.railFocusIdx)
        assertEquals(ScreenView.MAP, down1.activeScreen)
        assertTrue(effects1.contains(ThumbstickEffect.HapticDetent))

        state = down1.copy(railFocusIdx = 5, activeScreen = ScreenView.CONTROLS)
        val (wrappedDown, _) = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.DOWN))
        assertEquals(0, wrappedDown.railFocusIdx)
        assertEquals(ScreenView.HOME, wrappedDown.activeScreen)

        val (wrappedUp, _) = ThumbstickReducer.reduce(wrappedDown, ThumbstickEvent.Move(ThumbstickDirection.UP))
        assertEquals(5, wrappedUp.railFocusIdx)
        assertEquals(ScreenView.CONTROLS, wrappedUp.activeScreen)
    }

    @Test
    fun railRightAndTapEnterContentWithoutAlteringActiveScreenAndLeftStaysOnRail() {
        val base = LauncherUiState(
            activeScreen = ScreenView.WEATHER,
            railFocusIdx = 2,
            focusZone = FocusZone.RAIL,
        )

        val (leftState, leftEffects) = ThumbstickReducer.reduce(base, ThumbstickEvent.Move(ThumbstickDirection.LEFT))
        assertEquals(FocusZone.RAIL, leftState.focusZone)
        assertEquals(ScreenView.WEATHER, leftState.activeScreen)
        assertTrue(leftEffects.isEmpty())

        val (rightState, rightEffects) = ThumbstickReducer.reduce(base, ThumbstickEvent.Move(ThumbstickDirection.RIGHT))
        assertEquals(FocusZone.CONTENT, rightState.focusZone)
        assertEquals(ScreenView.WEATHER, rightState.activeScreen)
        assertTrue(rightEffects.contains(ThumbstickEffect.HapticDetent))

        val (tapState, tapEffects) = ThumbstickReducer.reduce(base, ThumbstickEvent.Tap)
        assertEquals(FocusZone.CONTENT, tapState.focusZone)
        assertEquals(ScreenView.WEATHER, tapState.activeScreen)
        assertTrue(tapEffects.contains(ThumbstickEffect.HapticDetent))
    }

    @Test
    fun drawerNavigationMovesInFourColumnGridBoundedByFilteredApps() {
        val apps = sampleApps(10)
        var state = LauncherUiState(
            activeScreen = ScreenView.DRAWER,
            railFocusIdx = 3,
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
            activeScreen = ScreenView.DRAWER,
            railFocusIdx = 3,
            focusZone = FocusZone.CONTENT,
            sidebarsOpen = false,
            drawerFocusIdx = 4,
            filteredApps = apps,
        )

        val (backFromCol0, _) = ThumbstickReducer.reduce(col0State, ThumbstickEvent.Move(ThumbstickDirection.LEFT))
        assertEquals(FocusZone.RAIL, backFromCol0.focusZone)
        assertEquals(3, backFromCol0.railFocusIdx)
        assertTrue(backFromCol0.sidebarsOpen)

        val emptyState = col0State.copy(drawerFocusIdx = 0, filteredApps = emptyList())
        val (backFromEmpty, _) = ThumbstickReducer.reduce(emptyState, ThumbstickEvent.Move(ThumbstickDirection.LEFT))
        assertEquals(FocusZone.RAIL, backFromEmpty.focusZone)
        assertEquals(3, backFromEmpty.railFocusIdx)
        assertTrue(backFromEmpty.sidebarsOpen)

        val launchState = col0State.copy(drawerFocusIdx = 5)
        val (_, launchEffects) = ThumbstickReducer.reduce(launchState, ThumbstickEvent.Tap)
        assertTrue(launchEffects.contains(ThumbstickEffect.LaunchApp(apps[5])))
    }

    @Test
    fun notificationsSteppingFilteringRailReturnAndTapDismiss() {
        val items = sampleNotifications()
        var state = LauncherUiState(
            activeScreen = ScreenView.NOTIFICATIONS,
            railFocusIdx = 4,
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
        assertEquals(4, backToRail.railFocusIdx)
        assertTrue(backToRail.sidebarsOpen)
    }

    @Test
    fun controlsNavigationSlidersRailReturnAndAllEightTapEffects() {
        var state = LauncherUiState(
            activeScreen = ScreenView.CONTROLS,
            railFocusIdx = 5,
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
        assertEquals(5, volLeftAtZero.railFocusIdx)
        assertTrue(volLeftAtZero.sidebarsOpen)

        // Left from rows 2..7 returns immediately to RAIL (railFocusIdx = 5)
        for (row in 2..7) {
            val rowState = state.copy(controlsFocusIdx = row, focusZone = FocusZone.CONTENT, sidebarsOpen = false)
            val (returned, _) = ThumbstickReducer.reduce(rowState, ThumbstickEvent.Move(ThumbstickDirection.LEFT))
            assertEquals("Row $row should return to RAIL", FocusZone.RAIL, returned.focusZone)
            assertEquals(5, returned.railFocusIdx)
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
            activeScreen = ScreenView.HOME,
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
    fun mapContentAdjustsZoomWithinBoundsTogglesGridAndRecenters() {
        var state = LauncherUiState(
            activeScreen = ScreenView.MAP,
            railFocusIdx = 1,
            focusZone = FocusZone.CONTENT,
            sidebarsOpen = false,
            mapZoomLevel = 1.0f,
            mapGridEnabled = false,
        )

        repeat(20) {
            state = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.UP)).first
        }
        assertTrue(state.mapZoomLevel <= 2.4f)
        assertEquals(2.4f, state.mapZoomLevel, 0.001f)

        repeat(20) {
            state = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.DOWN)).first
        }
        assertTrue(state.mapZoomLevel >= 0.7f)
        assertEquals(0.7f, state.mapZoomLevel, 0.001f)

        val (gridOn, _) = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.RIGHT))
        assertTrue(gridOn.mapGridEnabled)

        val (_, recenterFx) = ThumbstickReducer.reduce(gridOn, ThumbstickEvent.Tap)
        assertTrue(recenterFx.contains(ThumbstickEffect.RecenterMap))

        val (backRail, _) = ThumbstickReducer.reduce(gridOn, ThumbstickEvent.Move(ThumbstickDirection.LEFT))
        assertEquals(FocusZone.RAIL, backRail.focusZone)
        assertEquals(1, backRail.railFocusIdx)
        assertTrue(backRail.sidebarsOpen)
    }

    @Test
    fun weatherContentEmitsRefreshOnUpDownRightTapAndReturnsToRailOnLeft() {
        val state = LauncherUiState(
            activeScreen = ScreenView.WEATHER,
            railFocusIdx = 2,
            focusZone = FocusZone.CONTENT,
            sidebarsOpen = false,
        )

        listOf(
            ThumbstickEvent.Move(ThumbstickDirection.UP),
            ThumbstickEvent.Move(ThumbstickDirection.DOWN),
            ThumbstickEvent.Move(ThumbstickDirection.RIGHT),
            ThumbstickEvent.Tap,
        ).forEach { event ->
            val (_, fx) = ThumbstickReducer.reduce(state, event)
            assertTrue("Expected RefreshWeather for $event", fx.contains(ThumbstickEffect.RefreshWeather))
        }

        val (backRail, _) = ThumbstickReducer.reduce(state, ThumbstickEvent.Move(ThumbstickDirection.LEFT))
        assertEquals(FocusZone.RAIL, backRail.focusZone)
        assertEquals(2, backRail.railFocusIdx)
        assertTrue(backRail.sidebarsOpen)
    }

    @Test
    fun holdTogglesSidebarsFocusLeftRailRevealsSidebarsAndBackStepsOutCleanly() {
        val start = LauncherUiState(
            activeScreen = ScreenView.DRAWER,
            railFocusIdx = 3,
            focusZone = FocusZone.CONTENT,
            sidebarsOpen = true,
        )

        val (hiddenSidebars, _) = ThumbstickReducer.reduce(start, ThumbstickEvent.HoldToggleSidebars)
        assertFalse(hiddenSidebars.sidebarsOpen)

        val (shownSidebars, _) = ThumbstickReducer.reduce(hiddenSidebars, ThumbstickEvent.HoldToggleSidebars)
        assertTrue(shownSidebars.sidebarsOpen)

        val (focusedRail, _) = ThumbstickReducer.reduce(hiddenSidebars, ThumbstickEvent.FocusLeftRail)
        assertEquals(FocusZone.RAIL, focusedRail.focusZone)
        assertEquals(3, focusedRail.railFocusIdx)
        assertTrue(focusedRail.sidebarsOpen)

        // Back 1: CONTENT -> RAIL (and reveals sidebars)
        val (backToRail, _) = ThumbstickReducer.reduce(hiddenSidebars, ThumbstickEvent.Back)
        assertEquals(FocusZone.RAIL, backToRail.focusZone)
        assertEquals(ScreenView.DRAWER, backToRail.activeScreen)
        assertTrue(backToRail.sidebarsOpen)

        // Back 2: secondary screen -> HOME
        val (backToHome, _) = ThumbstickReducer.reduce(backToRail, ThumbstickEvent.Back)
        assertEquals(ScreenView.HOME, backToHome.activeScreen)
        assertEquals(0, backToHome.railFocusIdx)
        assertEquals(FocusZone.RAIL, backToHome.focusZone)

        // Back 3 at HOME + RAIL: no-op
        val (backAtHome, backFx) = ThumbstickReducer.reduce(backToHome, ThumbstickEvent.Back)
        assertEquals(backToHome, backAtHome)
        assertTrue(backFx.isEmpty())
    }
}

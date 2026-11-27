package com.handterminal.launcher.domain

import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.NotificationFilter
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.domain.model.ThumbstickDirection
import com.handterminal.launcher.domain.model.ThumbstickEffect
import com.handterminal.launcher.domain.model.ThumbstickEvent
import kotlin.math.roundToInt

/** Pure state reducer for 5-way thumbstick focus routing and screen navigation. */
object ThumbstickReducer {

    private const val DRAWER_COLUMNS = 4
    private const val CONTROLS_MAX_ROW = 7
    private const val SLIDER_STEP = 10
    private const val MAP_ZOOM_MIN = 0.7f
    private const val MAP_ZOOM_MAX = 2.4f
    private const val MAP_ZOOM_STEP = 0.2f

    private val controlsTapEffects = listOf(
        ThumbstickEffect.ToggleAutoBrightness,
        ThumbstickEffect.CycleVolumeChannel,
        ThumbstickEffect.OpenInternetPanel,
        ThumbstickEffect.OpenBluetoothPanel,
        ThumbstickEffect.ToggleFlashlight,
        ThumbstickEffect.ToggleDnd,
        ThumbstickEffect.CycleSoundMode,
        ThumbstickEffect.ToggleAutoRotate,
    )

    /** Applies [event] to [state] and returns the updated state paired with side effects. */
    fun reduce(
        state: LauncherUiState,
        event: ThumbstickEvent,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> = when (event) {
        ThumbstickEvent.HoldToggleSidebars ->
            state.copy(sidebarsOpen = !state.sidebarsOpen) to listOf(ThumbstickEffect.HapticDetent)

        ThumbstickEvent.FocusLeftRail ->
            returnToRail(state)

        is ThumbstickEvent.SelectScreen ->
            state.copy(
                activeScreen = event.screen,
                railFocusIdx = event.screen.ordinal,
            ) to listOf(ThumbstickEffect.HapticDetent)

        ThumbstickEvent.Back -> reduceBack(state)
        is ThumbstickEvent.Move, ThumbstickEvent.Tap -> reduceDirectionalOrTap(state, event)
    }

    private fun reduceBack(state: LauncherUiState): Pair<LauncherUiState, List<ThumbstickEffect>> {
        if (state.focusZone == FocusZone.CONTENT) {
            return returnToRail(state)
        }
        if (state.activeScreen != ScreenView.HOME) {
            return state.copy(
                activeScreen = ScreenView.HOME,
                railFocusIdx = ScreenView.HOME.ordinal,
                focusZone = FocusZone.RAIL,
                sidebarsOpen = true,
            ) to listOf(ThumbstickEffect.HapticDetent)
        }
        return state to emptyList()
    }

    private fun reduceDirectionalOrTap(
        state: LauncherUiState,
        event: ThumbstickEvent,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> {
        if (state.focusZone == FocusZone.RAIL) {
            return reduceRail(state, event)
        }
        return when (state.activeScreen) {
            ScreenView.HOME -> reduceHomeContent(state, event)
            ScreenView.MAP -> reduceMapContent(state, event)
            ScreenView.WEATHER -> reduceWeatherContent(state, event)
            ScreenView.DRAWER -> reduceDrawerContent(state, event)
            ScreenView.NOTIFICATIONS -> reduceNotificationsContent(state, event)
            ScreenView.CONTROLS -> reduceControlsContent(state, event)
        }
    }

    private fun reduceRail(
        state: LauncherUiState,
        event: ThumbstickEvent,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> {
        val screenCount = ScreenView.entries.size
        return when (event) {
            is ThumbstickEvent.Move -> when (event.direction) {
                ThumbstickDirection.UP -> stepRail(state, (state.railFocusIdx - 1 + screenCount) % screenCount)
                ThumbstickDirection.DOWN -> stepRail(state, (state.railFocusIdx + 1) % screenCount)
                ThumbstickDirection.RIGHT -> enterContent(state)
                ThumbstickDirection.LEFT -> state to emptyList()
            }

            ThumbstickEvent.Tap -> enterContent(state)
            else -> state to emptyList()
        }
    }

    private fun stepRail(
        state: LauncherUiState,
        nextIdx: Int,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> =
        state.copy(
            railFocusIdx = nextIdx,
            activeScreen = ScreenView.entries[nextIdx],
        ) to listOf(ThumbstickEffect.HapticDetent)

    private fun enterContent(state: LauncherUiState): Pair<LauncherUiState, List<ThumbstickEffect>> {
        val clampedDrawer = if (state.filteredApps.isEmpty()) 0 else state.drawerFocusIdx.coerceIn(0, state.filteredApps.lastIndex)
        val clampedNotif = if (state.filteredNotifications.isEmpty()) 0 else state.notificationFocusIdx.coerceIn(0, state.filteredNotifications.lastIndex)
        return state.copy(
            focusZone = FocusZone.CONTENT,
            drawerFocusIdx = clampedDrawer,
            notificationFocusIdx = clampedNotif,
            controlsFocusIdx = state.controlsFocusIdx.coerceIn(0, CONTROLS_MAX_ROW),
        ) to listOf(ThumbstickEffect.HapticDetent)
    }

    private fun reduceDrawerContent(
        state: LauncherUiState,
        event: ThumbstickEvent,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> {
        val apps = state.filteredApps
        if (apps.isEmpty()) {
            return if (event == ThumbstickEvent.Move(ThumbstickDirection.LEFT)) {
                returnToRail(state)
            } else {
                state to emptyList()
            }
        }

        val idx = state.drawerFocusIdx.coerceIn(0, apps.lastIndex)
        return when (event) {
            ThumbstickEvent.Tap ->
                state to listOf(ThumbstickEffect.LaunchApp(apps[idx]), ThumbstickEffect.HapticDetent)

            is ThumbstickEvent.Move -> when (event.direction) {
                ThumbstickDirection.LEFT -> {
                    if (idx % DRAWER_COLUMNS == 0) {
                        returnToRail(state)
                    } else {
                        state.copy(drawerFocusIdx = idx - 1) to listOf(ThumbstickEffect.HapticDetent)
                    }
                }

                ThumbstickDirection.RIGHT -> {
                    if (idx + 1 <= apps.lastIndex) {
                        state.copy(drawerFocusIdx = idx + 1) to listOf(ThumbstickEffect.HapticDetent)
                    } else {
                        state to emptyList()
                    }
                }

                ThumbstickDirection.UP -> {
                    if (idx - DRAWER_COLUMNS >= 0) {
                        state.copy(drawerFocusIdx = idx - DRAWER_COLUMNS) to listOf(ThumbstickEffect.HapticDetent)
                    } else {
                        state to emptyList()
                    }
                }

                ThumbstickDirection.DOWN -> {
                    val lastRow = apps.lastIndex / DRAWER_COLUMNS
                    val currentRow = idx / DRAWER_COLUMNS
                    val nextIdx = when {
                        idx + DRAWER_COLUMNS <= apps.lastIndex -> idx + DRAWER_COLUMNS
                        currentRow < lastRow -> apps.lastIndex
                        else -> idx
                    }
                    if (nextIdx != idx) {
                        state.copy(drawerFocusIdx = nextIdx) to listOf(ThumbstickEffect.HapticDetent)
                    } else {
                        state to emptyList()
                    }
                }
            }

            else -> state to emptyList()
        }
    }

    private fun reduceNotificationsContent(
        state: LauncherUiState,
        event: ThumbstickEvent,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> {
        val items = state.filteredNotifications
        return when (event) {
            ThumbstickEvent.Tap -> {
                if (items.isEmpty()) return state to emptyList()
                val idx = state.notificationFocusIdx.coerceIn(0, items.lastIndex)
                state to listOf(
                    ThumbstickEffect.DismissNotification(items[idx].key),
                    ThumbstickEffect.HapticDetent,
                )
            }

            is ThumbstickEvent.Move -> when (event.direction) {
                ThumbstickDirection.LEFT -> returnToRail(state)
                ThumbstickDirection.RIGHT -> {
                    val filters = NotificationFilter.entries
                    val nextFilter = filters[(state.notificationFilter.ordinal + 1) % filters.size]
                    state.copy(
                        notificationFilter = nextFilter,
                        notificationFocusIdx = 0,
                    ) to listOf(ThumbstickEffect.HapticDetent)
                }

                ThumbstickDirection.UP -> {
                    if (items.isEmpty()) return state to emptyList()
                    val idx = state.notificationFocusIdx.coerceIn(0, items.lastIndex)
                    if (idx > 0) {
                        state.copy(notificationFocusIdx = idx - 1) to listOf(ThumbstickEffect.HapticDetent)
                    } else {
                        state to emptyList()
                    }
                }

                ThumbstickDirection.DOWN -> {
                    if (items.isEmpty()) return state to emptyList()
                    val idx = state.notificationFocusIdx.coerceIn(0, items.lastIndex)
                    if (idx < items.lastIndex) {
                        state.copy(notificationFocusIdx = idx + 1) to listOf(ThumbstickEffect.HapticDetent)
                    } else {
                        state to emptyList()
                    }
                }
            }

            else -> state to emptyList()
        }
    }

    private fun reduceControlsContent(
        state: LauncherUiState,
        event: ThumbstickEvent,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> {
        val row = state.controlsFocusIdx.coerceIn(0, CONTROLS_MAX_ROW)
        return when (event) {
            ThumbstickEvent.Tap ->
                state to listOf(controlsTapEffects[row], ThumbstickEffect.HapticDetent)

            is ThumbstickEvent.Move -> when (event.direction) {
                ThumbstickDirection.UP -> {
                    if (row > 0) {
                        state.copy(controlsFocusIdx = row - 1) to listOf(ThumbstickEffect.HapticDetent)
                    } else {
                        state to emptyList()
                    }
                }

                ThumbstickDirection.DOWN -> {
                    if (row < CONTROLS_MAX_ROW) {
                        state.copy(controlsFocusIdx = row + 1) to listOf(ThumbstickEffect.HapticDetent)
                    } else {
                        state to emptyList()
                    }
                }

                ThumbstickDirection.RIGHT -> adjustControlsSlider(state, row, SLIDER_STEP)
                ThumbstickDirection.LEFT -> {
                    when {
                        row == 0 && state.controls.brightnessPercent > 0 ->
                            adjustControlsSlider(state, row, -SLIDER_STEP)
                        row == 1 && state.controls.volumePercent > 0 ->
                            adjustControlsSlider(state, row, -SLIDER_STEP)
                        else -> returnToRail(state)
                    }
                }
            }

            else -> state to emptyList()
        }
    }

    private fun adjustControlsSlider(
        state: LauncherUiState,
        row: Int,
        delta: Int,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> = when (row) {
        0 -> {
            val next = (state.controls.brightnessPercent + delta).coerceIn(0, 100)
            if (next != state.controls.brightnessPercent) {
                state.copy(controls = state.controls.copy(brightnessPercent = next)) to
                    listOf(ThumbstickEffect.AdjustBrightness(next), ThumbstickEffect.HapticDetent)
            } else {
                state to emptyList()
            }
        }

        1 -> {
            val next = (state.controls.volumePercent + delta).coerceIn(0, 100)
            if (next != state.controls.volumePercent) {
                state.copy(controls = state.controls.copy(volumePercent = next)) to
                    listOf(ThumbstickEffect.AdjustVolume(next), ThumbstickEffect.HapticDetent)
            } else {
                state to emptyList()
            }
        }

        else -> state to emptyList()
    }

    private fun reduceHomeContent(
        state: LauncherUiState,
        event: ThumbstickEvent,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> = when (event) {
        ThumbstickEvent.Tap ->
            state to listOf(ThumbstickEffect.ToggleMediaPlayPause, ThumbstickEffect.HapticDetent)

        is ThumbstickEvent.Move -> when (event.direction) {
            ThumbstickDirection.LEFT -> returnToRail(state)
            ThumbstickDirection.UP -> {
                if (state.media != null) {
                    state to listOf(ThumbstickEffect.MediaPrevious, ThumbstickEffect.HapticDetent)
                } else {
                    toggleDeviceCard(state)
                }
            }

            ThumbstickDirection.DOWN -> {
                if (state.media != null) {
                    state to listOf(ThumbstickEffect.MediaNext, ThumbstickEffect.HapticDetent)
                } else {
                    toggleDeviceCard(state)
                }
            }

            ThumbstickDirection.RIGHT -> state to emptyList()
        }

        else -> state to emptyList()
    }

    private fun toggleDeviceCard(state: LauncherUiState): Pair<LauncherUiState, List<ThumbstickEffect>> =
        state.copy(
            deviceStatus = state.deviceStatus.copy(expanded = !state.deviceStatus.expanded),
        ) to listOf(ThumbstickEffect.ToggleDeviceCard, ThumbstickEffect.HapticDetent)

    private fun reduceMapContent(
        state: LauncherUiState,
        event: ThumbstickEvent,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> = when (event) {
        ThumbstickEvent.Tap ->
            state to listOf(ThumbstickEffect.RecenterMap, ThumbstickEffect.HapticDetent)

        is ThumbstickEvent.Move -> when (event.direction) {
            ThumbstickDirection.LEFT -> returnToRail(state)
            ThumbstickDirection.UP -> stepMapZoom(state, MAP_ZOOM_STEP)
            ThumbstickDirection.DOWN -> stepMapZoom(state, -MAP_ZOOM_STEP)
            ThumbstickDirection.RIGHT ->
                state.copy(mapGridEnabled = !state.mapGridEnabled) to listOf(ThumbstickEffect.HapticDetent)
        }

        else -> state to emptyList()
    }

    private fun stepMapZoom(
        state: LauncherUiState,
        delta: Float,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> {
        val next = (((state.mapZoomLevel + delta) * 100f).roundToInt() / 100f)
            .coerceIn(MAP_ZOOM_MIN, MAP_ZOOM_MAX)
        return if (next != state.mapZoomLevel) {
            state.copy(mapZoomLevel = next) to listOf(ThumbstickEffect.HapticDetent)
        } else {
            state to emptyList()
        }
    }

    private fun reduceWeatherContent(
        state: LauncherUiState,
        event: ThumbstickEvent,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> = when (event) {
        ThumbstickEvent.Tap ->
            state to listOf(ThumbstickEffect.RefreshWeather, ThumbstickEffect.HapticDetent)

        is ThumbstickEvent.Move -> when (event.direction) {
            ThumbstickDirection.LEFT -> returnToRail(state)
            ThumbstickDirection.UP,
            ThumbstickDirection.DOWN,
            ThumbstickDirection.RIGHT,
            -> state to listOf(ThumbstickEffect.RefreshWeather, ThumbstickEffect.HapticDetent)
        }

        else -> state to emptyList()
    }

    private fun returnToRail(state: LauncherUiState): Pair<LauncherUiState, List<ThumbstickEffect>> =
        state.copy(
            focusZone = FocusZone.RAIL,
            railFocusIdx = state.activeScreen.ordinal,
            sidebarsOpen = true,
        ) to listOf(ThumbstickEffect.HapticDetent)
}

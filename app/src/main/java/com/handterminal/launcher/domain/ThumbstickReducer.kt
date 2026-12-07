package com.handterminal.launcher.domain

import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.DefaultCategories
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherTool
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.NotificationFilter
import com.handterminal.launcher.domain.model.RailItem
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.domain.model.ThumbstickDirection
import com.handterminal.launcher.domain.model.ThumbstickEffect
import com.handterminal.launcher.domain.model.ThumbstickEvent

/** Pure state reducer for 5-way thumbstick focus routing, category strip switching, and tool overlays. */
object ThumbstickReducer {

    private const val DRAWER_COLUMNS = 4
    private const val CONTROLS_MAX_ROW = 7
    private const val SLIDER_STEP = 10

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
            selectLegacyScreen(state, event.screen)

        is ThumbstickEvent.SelectCategory ->
            selectCategory(state, event.categoryId)

        is ThumbstickEvent.OpenTool ->
            openTool(state, event.tool)

        ThumbstickEvent.CloseTool ->
            state.copy(activeToolOverlay = null) to listOf(ThumbstickEffect.HapticDetent)

        is ThumbstickEvent.ActivateRailItem ->
            activateRailItem(state, event.item)

        ThumbstickEvent.Back -> reduceBack(state)
        is ThumbstickEvent.Move, ThumbstickEvent.Tap -> reduceDirectionalOrTap(state, event)
    }

    private fun selectLegacyScreen(
        state: LauncherUiState,
        screen: ScreenView,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> = when (screen) {
        ScreenView.HOME -> selectCategory(state, DefaultCategories.HOME_ID)
        ScreenView.NAV -> selectCategory(state, DefaultCategories.NAV_ID)
        ScreenView.DRAWER -> openTool(state, LauncherTool.ALL_APPS)
        ScreenView.NOTIFICATIONS -> openTool(state, LauncherTool.NOTIFICATIONS)
        ScreenView.CONTROLS -> openTool(state, LauncherTool.CONTROLS)
    }

    private fun selectCategory(
        state: LauncherUiState,
        categoryId: String,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> {
        val visible = visibleCategories(state)
        val target = visible.firstOrNull { it.id == categoryId }?.id
            ?: state.settings.categories.firstOrNull { it.id == categoryId }?.id
            ?: DefaultCategories.HOME_ID
        val changed = target != state.activeCategoryId
        val next = state.copy(
            activeCategoryId = target,
            activeToolOverlay = null,
            railFocusIdx = 0,
            weatherDrawerOpen = if (target == DefaultCategories.NAV_ID) state.weatherDrawerOpen else false,
        )
        val effects = buildList {
            if (changed) add(ThumbstickEffect.CategoryChanged(target))
            add(ThumbstickEffect.HapticDetent)
        }
        return next to effects
    }

    private fun openTool(
        state: LauncherUiState,
        tool: LauncherTool,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> {
        if (tool == LauncherTool.WEATHER_DRAWER) {
            val toggled = if (state.activeCategoryId == DefaultCategories.NAV_ID) {
                !state.weatherDrawerOpen
            } else {
                true
            }
            return state.copy(
                activeCategoryId = DefaultCategories.NAV_ID,
                activeToolOverlay = null,
                weatherDrawerOpen = toggled,
                focusZone = FocusZone.CONTENT,
            ) to listOf(
                ThumbstickEffect.CategoryChanged(DefaultCategories.NAV_ID),
                ThumbstickEffect.HapticDetent,
            )
        }
        return state.copy(
            activeToolOverlay = tool,
            focusZone = FocusZone.CONTENT,
        ) to listOf(ThumbstickEffect.OpenTool(tool), ThumbstickEffect.HapticDetent)
    }

    private fun activateRailItem(
        state: LauncherUiState,
        item: RailItem,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> = when (item) {
        is RailItem.OpenTool -> {
            if (state.activeToolOverlay == item.tool) {
                state.copy(activeToolOverlay = null) to listOf(ThumbstickEffect.HapticDetent)
            } else {
                openTool(state, item.tool)
            }
        }

        is RailItem.LaunchApp ->
            state to listOf(
                ThumbstickEffect.LaunchApp(
                    AppEntry(
                        packageName = item.packageName,
                        activityName = item.activityName,
                        label = item.label,
                    ),
                ),
                ThumbstickEffect.HapticDetent,
            )

        is RailItem.LaunchShortcut ->
            state to listOf(
                ThumbstickEffect.LaunchShortcut(item.packageName, item.shortcutId),
                ThumbstickEffect.HapticDetent,
            )

        is RailItem.RunIntent ->
            state to listOf(
                ThumbstickEffect.RunIntent(item.uriOrAction, item.packageName),
                ThumbstickEffect.HapticDetent,
            )
    }

    private fun reduceBack(state: LauncherUiState): Pair<LauncherUiState, List<ThumbstickEffect>> {
        if (state.activeCategoryId == DefaultCategories.NAV_ID && state.weatherDrawerOpen) {
            return state.copy(weatherDrawerOpen = false) to listOf(ThumbstickEffect.HapticDetent)
        }
        if (state.activeToolOverlay != null) {
            return state.copy(activeToolOverlay = null) to listOf(ThumbstickEffect.HapticDetent)
        }
        if (state.focusZone == FocusZone.CONTENT) {
            return returnToRail(state)
        }
        if (state.focusZone == FocusZone.CATEGORY_STRIP) {
            if (state.resolvedRailItems.isNotEmpty()) {
                return state.copy(focusZone = FocusZone.RAIL) to listOf(ThumbstickEffect.HapticDetent)
            }
            if (state.activeCategoryId != DefaultCategories.HOME_ID) {
                return selectCategory(state, DefaultCategories.HOME_ID)
            }
            return state to emptyList()
        }
        if (state.activeCategoryId != DefaultCategories.HOME_ID) {
            val (homeState, effects) = selectCategory(state, DefaultCategories.HOME_ID)
            return homeState.copy(
                focusZone = FocusZone.RAIL,
                sidebarsOpen = true,
            ) to effects
        }
        return state to emptyList()
    }

    private fun reduceDirectionalOrTap(
        state: LauncherUiState,
        event: ThumbstickEvent,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> = when (state.focusZone) {
        FocusZone.RAIL -> reduceRail(state, event)
        FocusZone.CATEGORY_STRIP -> reduceCategoryStrip(state, event)
        FocusZone.CONTENT -> reduceContent(state, event)
    }

    private fun reduceRail(
        state: LauncherUiState,
        event: ThumbstickEvent,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> {
        val items = state.resolvedRailItems
        if (items.isEmpty()) {
            return when (event) {
                is ThumbstickEvent.Move -> when (event.direction) {
                    ThumbstickDirection.RIGHT, ThumbstickDirection.UP -> enterContent(state)
                    ThumbstickDirection.DOWN ->
                        state.copy(focusZone = FocusZone.CATEGORY_STRIP) to listOf(ThumbstickEffect.HapticDetent)
                    ThumbstickDirection.LEFT -> state to emptyList()
                }
                ThumbstickEvent.Tap -> enterContent(state)
                else -> state to emptyList()
            }
        }

        val idx = state.railFocusIdx.coerceIn(0, items.lastIndex)
        return when (event) {
            is ThumbstickEvent.Move -> when (event.direction) {
                ThumbstickDirection.UP -> {
                    val prev = (idx - 1 + items.size) % items.size
                    state.copy(railFocusIdx = prev) to listOf(ThumbstickEffect.HapticDetent)
                }

                ThumbstickDirection.DOWN -> {
                    if (idx < items.lastIndex) {
                        state.copy(railFocusIdx = idx + 1) to listOf(ThumbstickEffect.HapticDetent)
                    } else {
                        state.copy(focusZone = FocusZone.CATEGORY_STRIP) to listOf(ThumbstickEffect.HapticDetent)
                    }
                }

                ThumbstickDirection.RIGHT -> enterContent(state)
                ThumbstickDirection.LEFT -> state to emptyList()
            }

            ThumbstickEvent.Tap -> activateRailItem(state, items[idx])
            else -> state to emptyList()
        }
    }

    private fun reduceCategoryStrip(
        state: LauncherUiState,
        event: ThumbstickEvent,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> {
        val categories = visibleCategories(state)
        if (categories.isEmpty()) return state to emptyList()
        val currentIdx = categories.indexOfFirst { it.id == state.activeCategoryId }.coerceAtLeast(0)

        return when (event) {
            is ThumbstickEvent.Move -> when (event.direction) {
                ThumbstickDirection.LEFT -> {
                    val nextIdx = (currentIdx - 1 + categories.size) % categories.size
                    selectCategory(state, categories[nextIdx].id)
                }

                ThumbstickDirection.RIGHT -> {
                    val nextIdx = (currentIdx + 1) % categories.size
                    selectCategory(state, categories[nextIdx].id)
                }

                ThumbstickDirection.UP -> returnToRail(state)
                ThumbstickDirection.DOWN -> state to emptyList()
            }

            ThumbstickEvent.Tap -> enterContent(state)
            else -> state to emptyList()
        }
    }

    private fun reduceContent(
        state: LauncherUiState,
        event: ThumbstickEvent,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> {
        return when (state.activeToolOverlay) {
            LauncherTool.ALL_APPS -> reduceDrawerContent(state, state.filteredApps, event)
            LauncherTool.NOTIFICATIONS -> reduceNotificationsContent(state, state.filteredNotifications, event)
            LauncherTool.CONTROLS -> reduceControlsContent(state, event)
            LauncherTool.SETTINGS,
            LauncherTool.CATEGORY_EDITOR,
            LauncherTool.FOCUS_TIMER,
            LauncherTool.SCRATCHPAD,
            LauncherTool.WEB_SEARCH,
            LauncherTool.STORAGE_VIEW,
            LauncherTool.WEATHER_DRAWER,
            LauncherTool.NAV_MAP,
            -> if (event == ThumbstickEvent.Move(ThumbstickDirection.LEFT)) {
                returnToRail(state)
            } else {
                state to emptyList()
            }

            null -> when (state.activeCategoryId) {
                DefaultCategories.HOME_ID -> reduceHomeContent(state, event)
                DefaultCategories.NAV_ID -> reduceNavContent(state, event)
                DefaultCategories.SYSTEM_ID -> reduceControlsContent(state, event)
                else -> reduceDrawerContent(state, state.categoryApps, event)
            }
        }
    }

    private fun enterContent(state: LauncherUiState): Pair<LauncherUiState, List<ThumbstickEffect>> {
        val appList = if (state.activeToolOverlay == LauncherTool.ALL_APPS) state.filteredApps else state.categoryApps
        val clampedDrawer = if (appList.isEmpty()) 0 else state.drawerFocusIdx.coerceIn(0, appList.lastIndex)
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
        apps: List<AppEntry>,
        event: ThumbstickEvent,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> {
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
        items: List<com.handterminal.launcher.domain.model.NotificationItem>,
        event: ThumbstickEvent,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> {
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

    private fun reduceNavContent(
        state: LauncherUiState,
        event: ThumbstickEvent,
    ): Pair<LauncherUiState, List<ThumbstickEffect>> = when (event) {
        ThumbstickEvent.Tap -> {
            val effect = if (state.weatherDrawerOpen) {
                ThumbstickEffect.RefreshWeather
            } else {
                ThumbstickEffect.RecenterMap
            }
            state to listOf(effect, ThumbstickEffect.HapticDetent)
        }

        is ThumbstickEvent.Move -> when (event.direction) {
            ThumbstickDirection.LEFT -> {
                if (state.weatherDrawerOpen) {
                    state.copy(weatherDrawerOpen = false) to listOf(ThumbstickEffect.HapticDetent)
                } else {
                    returnToRail(state)
                }
            }

            ThumbstickDirection.UP,
            ThumbstickDirection.DOWN,
            -> state to emptyList()

            ThumbstickDirection.RIGHT ->
                state.copy(weatherDrawerOpen = !state.weatherDrawerOpen) to listOf(ThumbstickEffect.HapticDetent)
        }

        else -> state to emptyList()
    }

    private fun returnToRail(state: LauncherUiState): Pair<LauncherUiState, List<ThumbstickEffect>> {
        val nextZone = if (state.resolvedRailItems.isEmpty()) FocusZone.CATEGORY_STRIP else FocusZone.RAIL
        val clampedIdx = if (state.resolvedRailItems.isEmpty()) {
            0
        } else {
            state.railFocusIdx.coerceIn(0, state.resolvedRailItems.lastIndex)
        }
        return state.copy(
            focusZone = nextZone,
            railFocusIdx = clampedIdx,
            sidebarsOpen = true,
        ) to listOf(ThumbstickEffect.HapticDetent)
    }

    private fun visibleCategories(state: LauncherUiState) =
        state.settings.categories.filter { it.visible }.ifEmpty { state.settings.categories }
}

package com.handterminal.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.DefaultCategories
import com.handterminal.launcher.domain.model.LauncherTool
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.ThumbstickEvent
import com.handterminal.launcher.ui.chrome.ArcDock
import com.handterminal.launcher.ui.chrome.CategoryStrip
import com.handterminal.launcher.ui.chrome.ChamferFrameOverlay
import com.handterminal.launcher.ui.chrome.LeftRail
import com.handterminal.launcher.ui.chrome.TopStatusBar
import com.handterminal.launcher.ui.chrome.VerticalEdgeTicker
import com.handterminal.launcher.ui.theme.TerminalTheme

/**
 * Top-level HUD frame combining the wallpaper/map backdrop slot, tint scrim, chamfered perimeter
 * overlay, top status bar, collapsible left rail and right vertical ticker, center screen slot,
 * and raised 3-circle bottom arc dock.
 */
@Composable
fun LauncherShell(
    uiState: LauncherUiState,
    clockText: String,
    tickerText: String,
    onEvent: (ThumbstickEvent) -> Unit,
    onLeftDockClick: () -> Unit,
    onRightDockClick: () -> Unit,
    onToggleWeatherTicker: () -> Unit,
    modifier: Modifier = Modifier,
    getCachedIcon: (AppEntry) -> ImageBitmap? = { null },
    loadIcon: suspend (AppEntry) -> ImageBitmap? = { null },
    backdropContent: @Composable () -> Unit = {},
    centerContent: @Composable (Modifier) -> Unit,
) {
    val activeCategory = uiState.settings.categories.firstOrNull { it.id == uiState.activeCategoryId }
        ?: uiState.settings.categories.firstOrNull()
        ?: DefaultCategories.defaults().first()

    var alertPulseTrigger by remember { mutableIntStateOf(0) }
    var hasSeenInitialNotifications by remember { mutableStateOf(false) }
    var previousNotificationKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(uiState.notifications) {
        val currentKeys = uiState.notifications.map { it.key }.toSet()
        if (!hasSeenInitialNotifications) {
            hasSeenInitialNotifications = true
        } else {
            val hasNewAlert = uiState.notifications.any { !it.isOngoing && it.key !in previousNotificationKeys }
            if (hasNewAlert) {
                alertPulseTrigger++
            }
        }
        previousNotificationKeys = currentKeys
    }

    TerminalTheme(batteryPercent = uiState.deviceStatus.batteryPercent) {
        val palette = TerminalTheme.palette
        val scrimAlpha = uiState.settings.backdropScrim.coerceIn(0.45f, 1.0f)

        Box(modifier = modifier.fillMaxSize()) {
            backdropContent()

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.baseSurface.copy(alpha = scrimAlpha)),
            )

            ChamferFrameOverlay(
                notchContourEnabled = uiState.settings.notchContourEnabled,
                ambientWashEnabled = uiState.settings.ambientWashEnabled,
                isCharging = uiState.deviceStatus.isCharging,
                alertPulseTrigger = alertPulseTrigger,
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 8.dp),
            ) {
                TopStatusBar(
                    deviceStatus = uiState.deviceStatus,
                    clockText = clockText,
                    unreadCount = uiState.notifications.size,
                    onOpenNotifications = {
                        onEvent(ThumbstickEvent.OpenTool(LauncherTool.NOTIFICATIONS))
                    },
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    LeftRail(
                        railItems = uiState.resolvedRailItems,
                        railFocusIdx = uiState.railFocusIdx,
                        activeToolOverlay = uiState.activeToolOverlay,
                        focusZone = uiState.focusZone,
                        unreadCount = uiState.notifications.size,
                        sidebarsOpen = uiState.sidebarsOpen,
                        onActivateRailItem = { item ->
                            onEvent(ThumbstickEvent.ActivateRailItem(item))
                        },
                        apps = uiState.apps,
                        getCachedIcon = getCachedIcon,
                        loadIcon = loadIcon,
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        centerContent(
                            Modifier
                                .fillMaxSize()
                                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 10.dp),
                        )

                        val fadeHeight = 18.dp
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(fadeHeight)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            palette.baseSurface.copy(alpha = scrimAlpha),
                                        ),
                                    ),
                                ),
                        )
                    }

                    VerticalEdgeTicker(
                        tickerText = tickerText,
                        sidebarsOpen = uiState.sidebarsOpen,
                        onToggleWeather = onToggleWeatherTicker,
                    )
                }

                CategoryStrip(
                    categories = uiState.settings.categories,
                    activeCategoryId = activeCategory.id,
                    focusZone = uiState.focusZone,
                    sidebarsOpen = uiState.sidebarsOpen,
                    onSelectCategory = { categoryId ->
                        onEvent(ThumbstickEvent.SelectCategory(categoryId))
                    },
                    onEditCategories = {
                        onEvent(ThumbstickEvent.OpenTool(LauncherTool.CATEGORY_EDITOR))
                    },
                )

                ArcDock(
                    leftAction = activeCategory.leftDockOverride ?: uiState.settings.leftDockAction,
                    rightAction = activeCategory.rightDockOverride ?: uiState.settings.rightDockAction,
                    onEvent = onEvent,
                    onLeftDockClick = onLeftDockClick,
                    onRightDockClick = onRightDockClick,
                    isCharging = uiState.deviceStatus.isCharging,
                )
            }
        }
    }
}

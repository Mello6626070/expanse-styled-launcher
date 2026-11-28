package com.handterminal.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.ThumbstickEvent
import com.handterminal.launcher.ui.chrome.ArcDock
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
    backdropContent: @Composable () -> Unit = {},
    centerContent: @Composable (Modifier) -> Unit,
) {
    TerminalTheme(themeId = uiState.settings.themeId) {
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
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 8.dp),
            ) {
                TopStatusBar(
                    deviceStatus = uiState.deviceStatus,
                    clockText = clockText,
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    LeftRail(
                        activeScreen = uiState.activeScreen,
                        focusZone = uiState.focusZone,
                        unreadCount = uiState.notifications.size,
                        sidebarsOpen = uiState.sidebarsOpen,
                        onSelectScreen = { screen ->
                            onEvent(ThumbstickEvent.SelectScreen(screen))
                        },
                    )

                    centerContent(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                val fadeHeightPx = 18.dp.toPx()
                                if (size.height > fadeHeightPx) {
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(Color.Black, Color.Transparent),
                                            startY = size.height - fadeHeightPx,
                                            endY = size.height,
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                            }
                            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 10.dp),
                    )

                    VerticalEdgeTicker(
                        tickerText = tickerText,
                        sidebarsOpen = uiState.sidebarsOpen,
                        onToggleWeather = onToggleWeatherTicker,
                    )
                }

                ArcDock(
                    leftAction = uiState.settings.leftDockAction,
                    rightAction = uiState.settings.rightDockAction,
                    onEvent = onEvent,
                    onLeftDockClick = onLeftDockClick,
                    onRightDockClick = onRightDockClick,
                )
            }
        }
    }
}

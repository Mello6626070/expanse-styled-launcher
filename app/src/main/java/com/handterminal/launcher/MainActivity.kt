package com.handterminal.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.handterminal.launcher.domain.ThumbstickReducer
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.domain.model.ThumbstickEvent
import com.handterminal.launcher.ui.LauncherShell
import com.handterminal.launcher.ui.chrome.ChamferCard
import com.handterminal.launcher.ui.chrome.formatEdgeTickerText
import com.handterminal.launcher.ui.theme.TerminalTheme
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var uiState by remember { mutableStateOf(LauncherUiState()) }
            val now = remember { LocalDateTime.now() }
            val clockText = remember(now) {
                now.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
            }
            val dateLabel = remember(now) {
                now.format(DateTimeFormatter.ofPattern("EEE dd MMM", Locale.US)).uppercase(Locale.US)
            }
            val tickerText = formatEdgeTickerText(
                dateLabel = dateLabel,
                weather = uiState.weather,
                useFahrenheit = uiState.settings.useFahrenheit,
            )

            LauncherShell(
                uiState = uiState,
                clockText = clockText,
                tickerText = tickerText,
                onEvent = { event ->
                    uiState = ThumbstickReducer.reduce(uiState, event).first
                },
                onLeftDockClick = {
                    uiState = ThumbstickReducer.reduce(
                        uiState,
                        ThumbstickEvent.SelectScreen(ScreenView.CONTROLS),
                    ).first
                },
                onRightDockClick = {
                    uiState = ThumbstickReducer.reduce(
                        uiState,
                        ThumbstickEvent.SelectScreen(ScreenView.DRAWER),
                    ).first
                },
                onToggleWeatherTicker = {
                    val target = if (uiState.activeScreen == ScreenView.WEATHER) {
                        ScreenView.HOME
                    } else {
                        ScreenView.WEATHER
                    }
                    uiState = ThumbstickReducer.reduce(
                        uiState,
                        ThumbstickEvent.SelectScreen(target),
                    ).first
                },
            ) { contentModifier ->
                PlaceholderCenterViewport(
                    uiState = uiState,
                    modifier = contentModifier,
                )
            }
        }
    }
}

@Composable
private fun PlaceholderCenterViewport(
    uiState: LauncherUiState,
    modifier: Modifier = Modifier,
) {
    val typography = TerminalTheme.typography
    val palette = TerminalTheme.palette
    val contentFocused = uiState.focusZone == FocusZone.CONTENT

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ChamferCard(
            modifier = Modifier.fillMaxWidth(),
            title = uiState.activeScreen.name,
            focused = contentFocused,
        ) {
            BasicText(
                text = "FOCUS // ${uiState.focusZone.name}",
                style = typography.monoValue.copy(
                    color = if (contentFocused) palette.accent else palette.primaryText,
                ),
            )
            BasicText(
                text = "SIDEBARS // ${if (uiState.sidebarsOpen) "OPEN" else "COLLAPSED"}",
                style = typography.monoLabel,
            )
        }
    }
}

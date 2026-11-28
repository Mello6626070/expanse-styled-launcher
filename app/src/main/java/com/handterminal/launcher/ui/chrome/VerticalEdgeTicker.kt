package com.handterminal.launcher.ui.chrome

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.handterminal.launcher.domain.model.WeatherSnapshot
import com.handterminal.launcher.ui.theme.TerminalTheme
import kotlin.math.roundToInt

/** Formats the right-edge vertical telemetry readout as `DATE // TEMP COND // PRESSURE`. */
fun formatEdgeTickerText(
    dateLabel: String,
    weather: WeatherSnapshot?,
    useFahrenheit: Boolean,
): String {
    val upperDate = dateLabel.trim().uppercase()
    if (weather == null) {
        val unit = if (useFahrenheit) "F" else "C"
        return "$upperDate // --$unit NO DATA // ---- HPA"
    }
    val tempValue = if (useFahrenheit) {
        (weather.temperatureC * 9.0 / 5.0 + 32.0).roundToInt()
    } else {
        weather.temperatureC.roundToInt()
    }
    val unit = if (useFahrenheit) "F" else "C"
    val condition = weather.conditionLabel.ifBlank { "CLEAR" }.uppercase()
    return "$upperDate // $tempValue$unit $condition // ${weather.pressureHpa} HPA"
}

/**
 * 20dp collapsible right-edge ticker displaying rotated `DATE // TEMP COND // PRESSURE` telemetry
 * and a solid square marker; tapping toggles the Weather screen.
 */
@Composable
fun VerticalEdgeTicker(
    tickerText: String,
    sidebarsOpen: Boolean,
    onToggleWeather: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography

    AnimatedVisibility(
        visible = sidebarsOpen,
        enter = expandHorizontally(expandFrom = Alignment.End) + fadeIn(),
        exit = shrinkHorizontally(shrinkTowards = Alignment.End) + fadeOut(),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .testTag("vertical_edge_ticker")
                .width(20.dp)
                .fillMaxHeight()
                .semantics { contentDescription = "Weather ticker" }
                .clickable(role = Role.Button, onClick = onToggleWeather)
                .padding(top = 24.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top,
        ) {
            Canvas(modifier = Modifier.size(5.dp)) {
                drawRect(color = palette.accent)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .layout { measurable, constraints ->
                        val swapped = Constraints(
                            minWidth = 0,
                            maxWidth = constraints.maxHeight,
                            minHeight = 0,
                            maxHeight = constraints.maxWidth,
                        )
                        val placeable = measurable.measure(swapped)
                        val width = placeable.height.coerceAtLeast(constraints.minWidth)
                        val height = placeable.width.coerceAtMost(constraints.maxHeight)
                        layout(width, height) {
                            placeable.placeWithLayer(
                                x = (width - placeable.width) / 2,
                                y = (height - placeable.height) / 2,
                            ) {
                                rotationZ = -90f
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = tickerText,
                    style = typography.ticker.copy(color = palette.secondaryText),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

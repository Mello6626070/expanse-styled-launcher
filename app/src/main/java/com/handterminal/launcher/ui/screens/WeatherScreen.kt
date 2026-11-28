package com.handterminal.launcher.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.handterminal.launcher.data.weather.WeatherRepository
import com.handterminal.launcher.domain.model.DailyForecast
import com.handterminal.launcher.domain.model.FocusZone
import com.handterminal.launcher.domain.model.LauncherUiState
import com.handterminal.launcher.domain.model.WeatherSnapshot
import com.handterminal.launcher.ui.chrome.ChamferCard
import com.handterminal.launcher.ui.chrome.ChamferShape
import com.handterminal.launcher.ui.chrome.GrantAccessRow
import com.handterminal.launcher.ui.chrome.TerminalChip
import com.handterminal.launcher.ui.theme.TerminalTheme
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Full-screen Weather forecast view showing current temperature, condition, feels-like,
 * daily high/low, 2x2 metrics grid, 5-hour strip, 5-day range outlook, refresh trigger, and
 * manual city / location grant fallback.
 */
@Composable
fun WeatherScreen(
    uiState: LauncherUiState,
    onRefresh: () -> Unit,
    onApplyManualCity: (String) -> Unit,
    onRequestLocationAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val useF = uiState.settings.useFahrenheit
    val unit = WeatherRepository.tempUnitSuffix(useF)
    val contentFocused = uiState.focusZone == FocusZone.CONTENT
    val snapshot = uiState.weather
    var cityInput by remember(uiState.settings.manualWeatherCity) {
        mutableStateOf(uiState.settings.manualWeatherCity)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                BasicText(
                    text = "WEATHER",
                    style = typography.sectionHeader.copy(color = palette.primaryText),
                )
                val subtitle = snapshot?.locationLabel?.takeIf { it.isNotBlank() }
                    ?: uiState.settings.manualWeatherCity.takeIf { it.isNotBlank() }?.uppercase()
                    ?: "NO LOCATION"
                BasicText(
                    text = subtitle,
                    style = typography.monoLabel.copy(color = palette.accent),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                snapshot?.staleAgeLabel?.takeIf { snapshot.isStale }?.let { badge ->
                    BasicText(
                        text = "[$badge]",
                        style = typography.monoLabel.copy(color = palette.alert),
                    )
                }
                TerminalChip(
                    label = "REFRESH",
                    onClick = onRefresh,
                    active = contentFocused,
                    modifier = Modifier.testTag("weather_refresh_button"),
                )
            }
        }

        if (snapshot == null) {
            ChamferCard(
                modifier = Modifier.fillMaxWidth(),
                title = "ATMOSPHERIC DATA",
                focused = contentFocused,
            ) {
                BasicText(
                    text = "NO FORECAST LOADED. ENTER A CITY OR ENABLE LOCATION.",
                    style = typography.monoLabel,
                )
                if (!uiState.locationPermissionGranted) {
                    Spacer(modifier = Modifier.height(8.dp))
                    GrantAccessRow(
                        message = "GPS WEATHER SYNC UNAVAILABLE",
                        onGrantClick = onRequestLocationAccess,
                    )
                }
            }
        } else {
            WeatherSnapshotContent(
                snapshot = snapshot,
                useFahrenheit = useF,
                unit = unit,
                focused = contentFocused,
            )
            if (!uiState.locationPermissionGranted && uiState.settings.manualWeatherCity.isBlank()) {
                GrantAccessRow(
                    message = "LOCATION ACCESS FOR LOCAL FORECAST",
                    onGrantClick = onRequestLocationAccess,
                )
            }
        }

        // Manual city override
        ChamferCard(
            modifier = Modifier.fillMaxWidth(),
            title = "MANUAL STATION",
        ) {
            val inputShape = remember { ChamferShape(6.dp) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(palette.baseSurface.copy(alpha = 0.72f), inputShape)
                        .border(1.dp, palette.hairlineBorder, inputShape)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (cityInput.isEmpty()) {
                        BasicText(
                            text = "CITY NAME...",
                            style = typography.monoLabel,
                        )
                    }
                    BasicTextField(
                        value = cityInput,
                        onValueChange = { cityInput = it },
                        singleLine = true,
                        textStyle = typography.monoValue,
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("weather_city_input"),
                    )
                }
                TerminalChip(
                    label = "APPLY",
                    onClick = { onApplyManualCity(cityInput) },
                    active = cityInput.isNotBlank(),
                )
            }
        }
    }
}

@Composable
private fun WeatherSnapshotContent(
    snapshot: WeatherSnapshot,
    useFahrenheit: Boolean,
    unit: String,
    focused: Boolean,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography

    val currentTemp = WeatherRepository.displayTemp(snapshot.temperatureC, useFahrenheit)
    val feelsLike = WeatherRepository.displayTemp(snapshot.feelsLikeC, useFahrenheit)
    val high = WeatherRepository.displayTemp(snapshot.highTempC, useFahrenheit)
    val low = WeatherRepository.displayTemp(snapshot.lowTempC, useFahrenheit)

    ChamferCard(
        modifier = Modifier.fillMaxWidth(),
        title = "CURRENT",
        focused = focused,
        headerTrailing = {
            BasicText(
                text = "[${snapshot.conditionLabel}]",
                style = typography.monoValue.copy(color = palette.accent),
            )
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            BasicText(
                text = "$currentTemp°$unit",
                style = typography.clockDisplay.copy(fontSize = 42.sp, lineHeight = 46.sp),
            )
            Column(horizontalAlignment = Alignment.End) {
                BasicText(
                    text = "FEELS [$feelsLike°$unit]",
                    style = typography.monoLabel,
                )
                BasicText(
                    text = "HI $high° / LO $low°",
                    style = typography.monoValue.copy(color = palette.primaryText),
                )
            }
        }
    }

    // 2x2 metrics grid: WIND, HUMIDITY, PRESSURE, UV INDEX
    ChamferCard(
        modifier = Modifier.fillMaxWidth(),
        title = "METRICS",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetricTile(
                    label = "WIND",
                    value = "${snapshot.windKmh.roundToInt()} KM/H",
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "HUMIDITY",
                    value = "${snapshot.humidityPercent}%",
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetricTile(
                    label = "PRESSURE",
                    value = "${snapshot.pressureHpa} HPA",
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "UV INDEX",
                    value = String.format(Locale.US, "%.1f", snapshot.uvIndex),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    // 5-hour strip
    if (snapshot.hourly.isNotEmpty()) {
        ChamferCard(
            modifier = Modifier.fillMaxWidth(),
            title = "5H STRIP",
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                snapshot.hourly.take(5).forEach { hour ->
                    val temp = WeatherRepository.displayTemp(hour.temperatureC, useFahrenheit)
                    val shape = remember { ChamferShape(6.dp) }
                    Column(
                        modifier = Modifier
                            .width(64.dp)
                            .background(palette.baseSurface.copy(alpha = 0.65f), shape)
                            .border(1.dp, palette.hairlineBorder, shape)
                            .padding(vertical = 6.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        BasicText(text = hour.timeLabel, style = typography.monoLabel)
                        BasicText(
                            text = "$temp°$unit",
                            style = typography.monoValue.copy(color = palette.accent),
                        )
                        BasicText(
                            text = hour.conditionLabel.take(6),
                            style = typography.ticker,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    // 5-day outlook with range bars
    if (snapshot.daily.isNotEmpty()) {
        val days = snapshot.daily.take(5)
        val overallMin = days.minOf { it.minTempC }
        val overallMax = days.maxOf { it.maxTempC }
        val span = (overallMax - overallMin).coerceAtLeast(1.0)

        ChamferCard(
            modifier = Modifier.fillMaxWidth(),
            title = "5D OUTLOOK",
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                days.forEach { day ->
                    DailyRangeRow(
                        day = day,
                        overallMin = overallMin,
                        span = span,
                        useFahrenheit = useFahrenheit,
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val shape = remember { ChamferShape(6.dp) }

    Column(
        modifier = modifier
            .background(palette.baseSurface.copy(alpha = 0.65f), shape)
            .border(1.dp, palette.hairlineBorder, shape)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        BasicText(text = label, style = typography.monoLabel)
        BasicText(text = value, style = typography.monoValue)
    }
}

@Composable
private fun DailyRangeRow(
    day: DailyForecast,
    overallMin: Double,
    span: Double,
    useFahrenheit: Boolean,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val low = WeatherRepository.displayTemp(day.minTempC, useFahrenheit)
    val high = WeatherRepository.displayTemp(day.maxTempC, useFahrenheit)
    val startFraction = ((day.minTempC - overallMin) / span).toFloat().coerceIn(0f, 1f)
    val endFraction = ((day.maxTempC - overallMin) / span).toFloat().coerceIn(startFraction, 1f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = day.dayLabel,
            style = typography.monoValue,
            modifier = Modifier.width(38.dp),
        )
        BasicText(
            text = "$low°",
            style = typography.monoLabel,
            modifier = Modifier.width(30.dp),
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(6.dp),
        ) {
            drawRect(
                color = palette.hairlineBorder,
                topLeft = Offset.Zero,
                size = size,
            )
            val barLeft = size.width * startFraction
            val barWidth = (size.width * (endFraction - startFraction)).coerceAtLeast(4.dp.toPx())
            drawRect(
                color = palette.accent,
                topLeft = Offset(barLeft, 0f),
                size = Size(barWidth.coerceAtMost(size.width - barLeft), size.height),
            )
        }
        BasicText(
            text = "$high°",
            style = typography.monoValue.copy(color = palette.primaryText),
            modifier = Modifier.width(34.dp),
        )
    }
}

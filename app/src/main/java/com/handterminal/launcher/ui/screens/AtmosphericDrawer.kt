package com.handterminal.launcher.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.handterminal.launcher.data.weather.WeatherRepository
import com.handterminal.launcher.domain.model.DailyForecast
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
 * Translucent chamfered weather summary pill pinned to the top-left of the map viewport.
 * Tapping expands or collapses the full atmospheric telemetry drawer.
 */
@Composable
fun AtmosphericSummaryPill(
    snapshot: WeatherSnapshot?,
    useFahrenheit: Boolean,
    drawerOpen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val shape = remember { ChamferShape(6.dp) }
    val unit = WeatherRepository.tempUnitSuffix(useFahrenheit)
    val borderColor = if (drawerOpen) palette.accent else palette.hairlineBorder

    Column(
        modifier = modifier
            .background(palette.baseSurface.copy(alpha = 0.84f), shape)
            .border(1.dp, borderColor, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp)
            .testTag("nav_weather_pill"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (snapshot == null) {
            BasicText(
                text = "--°$unit · NO DATA",
                style = typography.monoValue,
                maxLines = 1,
                softWrap = false,
            )
            BasicText(
                text = if (drawerOpen) "HIDE ATMOS" else "OPEN ATMOS",
                style = typography.ticker.copy(color = palette.accent),
                maxLines = 1,
                softWrap = false,
            )
        } else {
            val currentTemp = WeatherRepository.displayTemp(snapshot.temperatureC, useFahrenheit)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "$currentTemp°$unit",
                    style = typography.monoValue.copy(color = palette.accent),
                    maxLines = 1,
                    softWrap = false,
                )
                BasicText(
                    text = snapshot.conditionLabel,
                    style = typography.monoLabel.copy(color = palette.primaryText),
                    maxLines = 1,
                    softWrap = false,
                )
            }
            val locationLine = snapshot.locationLabel.takeIf { it.isNotBlank() } ?: "LOCAL"
            val staleText = snapshot.staleAgeLabel?.takeIf { snapshot.isStale }?.let { " [$it]" } ?: ""
            BasicText(
                text = "$locationLine$staleText",
                style = typography.ticker.copy(
                    color = if (snapshot.isStale) palette.alert else palette.secondaryText,
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Scrollable atmospheric telemetry drawer displaying current readings, 2x2 metrics grid,
 * 5-hour wind and temperature strip, 5-day range outlook, and manual weather station controls.
 */
@Composable
fun AtmosphericDrawer(
    uiState: LauncherUiState,
    focused: Boolean,
    onRefresh: () -> Unit,
    onApplyManualCity: (String) -> Unit,
    onResetManualCity: () -> Unit,
    onRequestLocationAccess: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TerminalTheme.palette
    val typography = TerminalTheme.typography
    val useF = uiState.settings.useFahrenheit
    val unit = WeatherRepository.tempUnitSuffix(useF)
    val snapshot = uiState.weather
    var cityInput by remember(uiState.settings.manualWeatherCity) {
        mutableStateOf(uiState.settings.manualWeatherCity)
    }

    ChamferCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("nav_weather_drawer"),
        title = "ATMOSPHERIC TELEMETRY",
        focused = focused,
        headerTrailing = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TerminalChip(
                    label = "REFRESH",
                    onClick = onRefresh,
                    active = focused,
                    modifier = Modifier.testTag("weather_refresh_button"),
                )
                TerminalChip(
                    label = "HIDE",
                    onClick = onClose,
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (snapshot == null) {
                BasicText(
                    text = "NO ATMOSPHERIC DATA. ENTER A CITY OR ENABLE LOCATION.",
                    style = typography.monoLabel,
                )
            } else {
                val currentTemp = WeatherRepository.displayTemp(snapshot.temperatureC, useF)
                val feelsLike = WeatherRepository.displayTemp(snapshot.feelsLikeC, useF)
                val high = WeatherRepository.displayTemp(snapshot.highTempC, useF)
                val low = WeatherRepository.displayTemp(snapshot.lowTempC, useF)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column {
                        BasicText(
                            text = snapshot.locationLabel.ifBlank { "LOCAL STATION" },
                            style = typography.monoLabel.copy(color = palette.accent),
                            maxLines = 1,
                            softWrap = false,
                        )
                        BasicText(
                            text = "$currentTemp°$unit",
                            style = typography.clockDisplay.copy(fontSize = 34.sp, lineHeight = 38.sp),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        BasicText(
                            text = "[${snapshot.conditionLabel}]",
                            style = typography.monoValue.copy(color = palette.accent),
                            maxLines = 1,
                            softWrap = false,
                        )
                        BasicText(
                            text = "FEELS [$feelsLike°$unit]",
                            style = typography.monoLabel,
                            maxLines = 1,
                            softWrap = false,
                        )
                        BasicText(
                            text = "HI $high° / LO $low°",
                            style = typography.monoValue.copy(color = palette.primaryText),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                // 2x2 metrics grid: WIND, HUMIDITY, PRESSURE, UV INDEX
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val windVal = buildString {
                            append("${snapshot.windKmh.roundToInt()} KM/H ")
                            append(formatCompassBearing(snapshot.windDirectionDegrees))
                            if (snapshot.windGustsKmh > snapshot.windKmh + 1.0) {
                                append(" G${snapshot.windGustsKmh.roundToInt()}")
                            }
                        }
                        MetricTile(
                            label = "WIND",
                            value = windVal,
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

                // 5-hour strip with temperature and hourly wind speed
                if (snapshot.hourly.isNotEmpty()) {
                    BasicText(text = "5H STRIP", style = typography.monoLabel)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        snapshot.hourly.take(5).forEach { hour ->
                            val temp = WeatherRepository.displayTemp(hour.temperatureC, useF)
                            val shape = remember { ChamferShape(6.dp) }
                            Column(
                                modifier = Modifier
                                    .widthIn(min = 76.dp)
                                    .background(palette.baseSurface.copy(alpha = 0.65f), shape)
                                    .border(1.dp, palette.hairlineBorder, shape)
                                    .padding(vertical = 6.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                BasicText(
                                    text = hour.timeLabel,
                                    style = typography.monoLabel,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                BasicText(
                                    text = "$temp°$unit",
                                    style = typography.monoValue.copy(color = palette.accent),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                BasicText(
                                    text = "${hour.windKmh.roundToInt()} KM/H",
                                    style = typography.ticker.copy(color = palette.primaryText),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                BasicText(
                                    text = hour.conditionLabel,
                                    style = typography.ticker.copy(textAlign = TextAlign.Center),
                                    maxLines = 2,
                                    softWrap = true,
                                )
                            }
                        }
                    }
                }

                // 5-day outlook with range bars
                if (snapshot.daily.isNotEmpty()) {
                    BasicText(text = "5D OUTLOOK", style = typography.monoLabel)
                    val days = snapshot.daily.take(5)
                    val overallMin = days.minOf { it.minTempC }
                    val overallMax = days.maxOf { it.maxTempC }
                    val span = (overallMax - overallMin).coerceAtLeast(1.0)

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        days.forEach { day ->
                            DailyRangeRow(
                                day = day,
                                overallMin = overallMin,
                                span = span,
                                useFahrenheit = useF,
                            )
                        }
                    }
                }
            }

            if (!uiState.locationPermissionGranted && uiState.settings.manualWeatherCity.isBlank()) {
                GrantAccessRow(
                    message = "LOCATION ACCESS FOR LOCAL FORECAST",
                    onGrantClick = onRequestLocationAccess,
                )
            }

            // Manual station override
            BasicText(text = "MANUAL STATION", style = typography.monoLabel)
            val inputShape = remember { ChamferShape(6.dp) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                if (uiState.settings.manualWeatherCity.isNotBlank()) {
                    TerminalChip(
                        label = "USE GPS",
                        onClick = onResetManualCity,
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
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
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.widthIn(min = 38.dp),
        )
        BasicText(
            text = "$low°",
            style = typography.monoLabel,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.widthIn(min = 34.dp),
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
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.widthIn(min = 34.dp),
        )
    }
}

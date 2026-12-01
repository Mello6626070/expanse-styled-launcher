package com.handterminal.launcher.data.weather

import com.handterminal.launcher.domain.model.DailyForecast
import com.handterminal.launcher.domain.model.HourlyForecast
import com.handterminal.launcher.domain.model.WeatherSnapshot
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GeocodingResponseDto(
    val results: List<GeocodingResultDto> = emptyList(),
)

@Serializable
data class GeocodingResultDto(
    val name: String = "",
    @SerialName("country_code") val countryCode: String? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
)

@Serializable
data class OpenMeteoForecastDto(
    val current: CurrentWeatherDto? = null,
    val hourly: HourlyWeatherDto? = null,
    val daily: DailyWeatherDto? = null,
)

@Serializable
data class CurrentWeatherDto(
    val time: String = "",
    @SerialName("temperature_2m") val temperature2m: Double = 0.0,
    @SerialName("apparent_temperature") val apparentTemperature: Double? = null,
    @SerialName("relative_humidity_2m") val relativeHumidity2m: Int = 0,
    @SerialName("pressure_msl") val pressureMsl: Double = 1013.0,
    @SerialName("weather_code") val weatherCode: Int = 0,
    @SerialName("wind_speed_10m") val windSpeed10m: Double = 0.0,
    @SerialName("wind_direction_10m") val windDirection10m: Double = 0.0,
    @SerialName("wind_gusts_10m") val windGusts10m: Double? = null,
    @SerialName("uv_index") val uvIndex: Double? = null,
)

@Serializable
data class HourlyWeatherDto(
    val time: List<String> = emptyList(),
    @SerialName("temperature_2m") val temperature2m: List<Double> = emptyList(),
    @SerialName("weather_code") val weatherCode: List<Int> = emptyList(),
    @SerialName("wind_speed_10m") val windSpeed10m: List<Double> = emptyList(),
    @SerialName("wind_direction_10m") val windDirection10m: List<Double> = emptyList(),
)

@Serializable
data class DailyWeatherDto(
    val time: List<String> = emptyList(),
    @SerialName("temperature_2m_max") val temperature2mMax: List<Double> = emptyList(),
    @SerialName("temperature_2m_min") val temperature2mMin: List<Double> = emptyList(),
    @SerialName("weather_code") val weatherCode: List<Int> = emptyList(),
)

@Serializable
data class CachedHourlyDto(
    val timeLabel: String,
    val temperatureC: Double,
    val conditionCode: Int,
    val conditionLabel: String,
    val windKmh: Double = 0.0,
    val windDirectionDegrees: Double = 0.0,
)

@Serializable
data class CachedDailyDto(
    val dayLabel: String,
    val minTempC: Double,
    val maxTempC: Double,
    val conditionCode: Int,
    val conditionLabel: String,
)

@Serializable
data class CachedWeatherPayload(
    val schemaVersion: Int = 0,
    val queryKey: String,
    val locationLabel: String,
    val temperatureC: Double,
    val feelsLikeC: Double,
    val highTempC: Double,
    val lowTempC: Double,
    val conditionCode: Int,
    val conditionLabel: String,
    val windKmh: Double,
    val windDirectionDegrees: Double = 0.0,
    val windGustsKmh: Double = 0.0,
    val humidityPercent: Int,
    val pressureHpa: Int,
    val uvIndex: Double,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val hourly: List<CachedHourlyDto> = emptyList(),
    val daily: List<CachedDailyDto> = emptyList(),
    val fetchedAtMillis: Long,
) {
    fun toSnapshot(isStale: Boolean = false, staleAgeLabel: String? = null): WeatherSnapshot =
        WeatherSnapshot(
            locationLabel = locationLabel,
            temperatureC = temperatureC,
            feelsLikeC = feelsLikeC,
            highTempC = highTempC,
            lowTempC = lowTempC,
            conditionCode = conditionCode,
            conditionLabel = conditionLabel,
            windKmh = windKmh,
            windDirectionDegrees = windDirectionDegrees,
            windGustsKmh = windGustsKmh,
            humidityPercent = humidityPercent,
            pressureHpa = pressureHpa,
            uvIndex = uvIndex,
            latitude = latitude,
            longitude = longitude,
            hourly = hourly.map {
                HourlyForecast(
                    timeLabel = it.timeLabel,
                    temperatureC = it.temperatureC,
                    conditionCode = it.conditionCode,
                    conditionLabel = it.conditionLabel,
                    windKmh = it.windKmh,
                    windDirectionDegrees = it.windDirectionDegrees,
                )
            },
            daily = daily.map {
                DailyForecast(
                    dayLabel = it.dayLabel,
                    minTempC = it.minTempC,
                    maxTempC = it.maxTempC,
                    conditionCode = it.conditionCode,
                    conditionLabel = it.conditionLabel,
                )
            },
            fetchedAtMillis = fetchedAtMillis,
            isStale = isStale,
            staleAgeLabel = staleAgeLabel,
        )
}

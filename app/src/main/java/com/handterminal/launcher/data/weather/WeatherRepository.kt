package com.handterminal.launcher.data.weather

import com.handterminal.launcher.data.prefs.SettingsStore
import com.handterminal.launcher.domain.model.WeatherSnapshot
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Fetches weather forecasts and city coordinates from Open-Meteo with a 30-minute DataStore
 * cache and graceful stale fallback when offline.
 */
class WeatherRepository(
    private val settingsStore: SettingsStore,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build(),
    private val forecastBaseUrl: String = DEFAULT_FORECAST_URL,
    private val geocodingBaseUrl: String = DEFAULT_GEOCODING_URL,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _weather = MutableStateFlow<WeatherSnapshot?>(null)

    /** Latest fresh or stale cached weather snapshot. */
    val weather: StateFlow<WeatherSnapshot?> = _weather.asStateFlow()

    /** Hydrates the initial in-memory snapshot from DataStore if previously persisted. */
    suspend fun loadInitialCache() {
        val cached = readCachedPayload() ?: return
        val ageMs = (clockMillis() - cached.fetchedAtMillis).coerceAtLeast(0L)
        val stale = ageMs >= CACHE_TTL_MS
        _weather.value = cached.toSnapshot(
            isStale = stale,
            staleAgeLabel = if (stale) formatStaleAge(ageMs) else null,
        )
    }

    /**
     * Resolves weather for [cityQuery] (when non-blank) or GPS [latitude]/[longitude],
     * honoring the 30-minute TTL cache unless [forceRefresh] is true and falling back to
     * stale cached data on network failure.
     */
    suspend fun getWeather(
        latitude: Double?,
        longitude: Double?,
        cityQuery: String = "",
        locationNameHint: String? = null,
        forceRefresh: Boolean = false,
    ): WeatherSnapshot? {
        val normalizedCity = cityQuery.trim()
        val queryKey = if (normalizedCity.isNotEmpty()) {
            "city:${normalizedCity.lowercase(Locale.US)}"
        } else {
            "gps"
        }

        val cached = readCachedPayload()
        val now = clockMillis()

        if (!forceRefresh && cached != null) {
            val ageMs = (now - cached.fetchedAtMillis).coerceAtLeast(0L)
            val cacheMatchesQuery = cached.queryKey == queryKey ||
                (normalizedCity.isEmpty() && cached.queryKey == "gps")
            if (cached.schemaVersion == CACHE_SCHEMA_VERSION && cacheMatchesQuery && ageMs < CACHE_TTL_MS) {
                val fresh = cached.toSnapshot(isStale = false, staleAgeLabel = null)
                _weather.value = fresh
                return fresh
            }
        }

        val resolvedResult = withContext(ioDispatcher) {
            runCatching {
                val (lat, lon, resolvedLabel) = if (normalizedCity.isNotEmpty()) {
                    geocodeCity(normalizedCity)
                } else if (latitude != null && longitude != null) {
                    val label = locationNameHint?.takeIf { it.isNotBlank() }
                        ?: String.format(Locale.US, "%.2f, %.2f", latitude, longitude)
                    Triple(latitude, longitude, label.uppercase(Locale.US))
                } else {
                    throw IllegalStateException("No location coordinates or manual city")
                }

                val forecast = fetchForecast(lat, lon)
                buildCachedPayload(
                    queryKey = queryKey,
                    locationLabel = resolvedLabel,
                    latitude = lat,
                    longitude = lon,
                    dto = forecast,
                    fetchedAtMillis = now,
                )
            }
        }

        return resolvedResult.fold(
            onSuccess = { payload ->
                settingsStore.setCachedWeatherJson(json.encodeToString(payload))
                val snapshot = payload.toSnapshot(isStale = false, staleAgeLabel = null)
                _weather.value = snapshot
                snapshot
            },
            onFailure = {
                if (cached != null) {
                    val ageMs = (now - cached.fetchedAtMillis).coerceAtLeast(0L)
                    val stale = cached.toSnapshot(
                        isStale = true,
                        staleAgeLabel = formatStaleAge(ageMs),
                    )
                    _weather.value = stale
                    stale
                } else {
                    null
                }
            },
        )
    }

    private fun geocodeCity(city: String): Triple<Double, Double, String> {
        val url = geocodingBaseUrl.toHttpUrl().newBuilder()
            .addPathSegments("v1/search")
            .addQueryParameter("name", city)
            .addQueryParameter("count", "1")
            .addQueryParameter("language", "en")
            .addQueryParameter("format", "json")
            .build()

        val body = executeGet(url.toString())
        val dto = json.decodeFromString<GeocodingResponseDto>(body)
        val first = dto.results.firstOrNull()
            ?: throw IOException("No geocoding results for $city")
        val label = buildString {
            append(first.name.uppercase(Locale.US))
            first.countryCode?.takeIf { it.isNotBlank() }?.let { code ->
                append(", ")
                append(code.uppercase(Locale.US))
            }
        }
        return Triple(first.latitude, first.longitude, label)
    }

    private fun fetchForecast(lat: Double, lon: Double): OpenMeteoForecastDto {
        val url = forecastBaseUrl.toHttpUrl().newBuilder()
            .addPathSegments("v1/forecast")
            .addQueryParameter("latitude", lat.toString())
            .addQueryParameter("longitude", lon.toString())
            .addQueryParameter(
                "current",
                "temperature_2m,apparent_temperature,relative_humidity_2m,pressure_msl,weather_code,wind_speed_10m,wind_direction_10m,wind_gusts_10m,uv_index",
            )
            .addQueryParameter("hourly", "temperature_2m,weather_code,wind_speed_10m,wind_direction_10m")
            .addQueryParameter("daily", "temperature_2m_max,temperature_2m_min,weather_code")
            .addQueryParameter("forecast_days", "5")
            .addQueryParameter("timezone", "auto")
            .build()

        val body = executeGet(url.toString())
        return json.decodeFromString<OpenMeteoForecastDto>(body)
    }

    private fun executeGet(url: String): String {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            return response.body?.string() ?: throw IOException("Empty response body")
        }
    }

    private fun buildCachedPayload(
        queryKey: String,
        locationLabel: String,
        latitude: Double,
        longitude: Double,
        dto: OpenMeteoForecastDto,
        fetchedAtMillis: Long,
    ): CachedWeatherPayload {
        val current = dto.current ?: throw IOException("Missing current weather block")
        val hourlyTimes = dto.hourly?.time.orEmpty()
        val hourlyTemps = dto.hourly?.temperature2m.orEmpty()
        val hourlyCodes = dto.hourly?.weatherCode.orEmpty()
        val hourlyWindSpeeds = dto.hourly?.windSpeed10m.orEmpty()
        val hourlyWindDirs = dto.hourly?.windDirection10m.orEmpty()

        val currentHourPrefix = current.time.take(13)
        val startHourIdx = hourlyTimes.indexOfFirst { it.startsWith(currentHourPrefix) }
            .takeIf { it >= 0 } ?: 0

        val hourlyList = (startHourIdx until minOf(startHourIdx + 5, hourlyTimes.size)).map { idx ->
            val rawTime = hourlyTimes[idx]
            val timeLabel = rawTime.substringAfter('T', rawTime).take(5)
            val code = hourlyCodes.getOrElse(idx) { current.weatherCode }
            CachedHourlyDto(
                timeLabel = timeLabel,
                temperatureC = hourlyTemps.getOrElse(idx) { current.temperature2m },
                conditionCode = code,
                conditionLabel = wmoConditionLabel(code),
                windKmh = hourlyWindSpeeds.getOrElse(idx) { current.windSpeed10m },
                windDirectionDegrees = hourlyWindDirs.getOrElse(idx) { current.windDirection10m },
            )
        }

        val dailyTimes = dto.daily?.time.orEmpty()
        val dailyMax = dto.daily?.temperature2mMax.orEmpty()
        val dailyMin = dto.daily?.temperature2mMin.orEmpty()
        val dailyCodes = dto.daily?.weatherCode.orEmpty()

        val dailyList = (0 until minOf(5, dailyTimes.size)).map { idx ->
            val code = dailyCodes.getOrElse(idx) { current.weatherCode }
            CachedDailyDto(
                dayLabel = formatDayLabel(dailyTimes[idx]),
                minTempC = dailyMin.getOrElse(idx) { current.temperature2m },
                maxTempC = dailyMax.getOrElse(idx) { current.temperature2m },
                conditionCode = code,
                conditionLabel = wmoConditionLabel(code),
            )
        }

        val todayHigh = dailyList.firstOrNull()?.maxTempC ?: current.temperature2m
        val todayLow = dailyList.firstOrNull()?.minTempC ?: current.temperature2m

        return CachedWeatherPayload(
            schemaVersion = CACHE_SCHEMA_VERSION,
            queryKey = queryKey,
            locationLabel = locationLabel,
            temperatureC = current.temperature2m,
            feelsLikeC = current.apparentTemperature ?: current.temperature2m,
            highTempC = todayHigh,
            lowTempC = todayLow,
            conditionCode = current.weatherCode,
            conditionLabel = wmoConditionLabel(current.weatherCode),
            windKmh = current.windSpeed10m,
            windDirectionDegrees = current.windDirection10m,
            windGustsKmh = current.windGusts10m ?: current.windSpeed10m,
            humidityPercent = current.relativeHumidity2m,
            pressureHpa = current.pressureMsl.roundToInt(),
            uvIndex = current.uvIndex ?: 0.0,
            latitude = latitude,
            longitude = longitude,
            hourly = hourlyList,
            daily = dailyList,
            fetchedAtMillis = fetchedAtMillis,
        )
    }

    private suspend fun readCachedPayload(): CachedWeatherPayload? {
        val raw = settingsStore.cachedWeatherJson.first() ?: return null
        return runCatching { json.decodeFromString<CachedWeatherPayload>(raw) }.getOrNull()
    }

    companion object {
        const val CACHE_TTL_MS = 30 * 60 * 1000L
        const val CACHE_SCHEMA_VERSION = 2
        private const val DEFAULT_FORECAST_URL = "https://api.open-meteo.com"
        private const val DEFAULT_GEOCODING_URL = "https://geocoding-api.open-meteo.com"

        /** Converts Celsius to rounded display integer in Celsius or Fahrenheit. */
        fun displayTemp(tempC: Double, useFahrenheit: Boolean): Int =
            if (useFahrenheit) {
                (tempC * 9.0 / 5.0 + 32.0).roundToInt()
            } else {
                tempC.roundToInt()
            }

        /** Formats unit suffix (`C` or `F`). */
        fun tempUnitSuffix(useFahrenheit: Boolean): String = if (useFahrenheit) "F" else "C"

        /** Formats elapsed cache age as `CACHED 2H AGO` or `CACHED 45M AGO`. */
        fun formatStaleAge(ageMs: Long): String {
            val totalMinutes = (ageMs / 60_000L).coerceAtLeast(0L)
            return when {
                totalMinutes >= 60L -> "CACHED ${totalMinutes / 60L}H AGO"
                totalMinutes >= 1L -> "CACHED ${totalMinutes}M AGO"
                else -> "CACHED <1M AGO"
            }
        }

        private fun formatDayLabel(isoDate: String): String = runCatching {
            LocalDate.parse(isoDate)
                .dayOfWeek
                .getDisplayName(TextStyle.SHORT, Locale.US)
                .uppercase(Locale.US)
        }.getOrDefault(isoDate.takeLast(5))

        /** Maps Open-Meteo WMO weather interpretation codes to terse HUD labels. */
        fun wmoConditionLabel(code: Int): String = when (code) {
            0 -> "CLEAR"
            1 -> "MOSTLY CLEAR"
            2 -> "PARTLY CLOUDY"
            3 -> "OVERCAST"
            45, 48 -> "FOG"
            51, 53, 55, 56, 57 -> "DRIZZLE"
            61, 63, 65, 66, 67 -> "RAIN"
            71, 73, 75, 77, 85, 86 -> "SNOW"
            80, 81, 82 -> "SHOWERS"
            95, 96, 99 -> "STORM"
            else -> "CLOUDY"
        }
    }
}

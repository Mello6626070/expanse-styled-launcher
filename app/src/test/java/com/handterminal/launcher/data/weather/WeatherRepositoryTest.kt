package com.handterminal.launcher.data.weather

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.handterminal.launcher.data.prefs.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WeatherRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var scope: CoroutineScope
    private lateinit var settingsStore: SettingsStore

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(tempFolder.root, "weather_test.preferences_pb") },
        )
        settingsStore = SettingsStore(dataStore)
    }

    @After
    fun tearDown() {
        server.shutdown()
        scope.cancel()
    }

    @Test
    fun decodesOpenMeteoAndReusesCacheWithinTtlAndFallsBackWhenOffline() = runTest {
        var nowMillis = 1_700_000_000_000L
        val baseUrl = server.url("/").toString().trimEnd('/')

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(GEOCODING_PAYLOAD),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(FORECAST_PAYLOAD),
        )

        val repo = WeatherRepository(
            settingsStore = settingsStore,
            forecastBaseUrl = baseUrl,
            geocodingBaseUrl = baseUrl,
            clockMillis = { nowMillis },
        )

        val fresh = repo.getWeather(
            latitude = null,
            longitude = null,
            cityQuery = "Berlin",
        )
        assertNotNull(fresh)
        fresh!!
        assertEquals("BERLIN, DE", fresh.locationLabel)
        assertEquals(21.4, fresh.temperatureC, 0.01)
        assertEquals(19.8, fresh.feelsLikeC, 0.01)
        assertEquals(24.0, fresh.highTempC, 0.01)
        assertEquals(14.0, fresh.lowTempC, 0.01)
        assertEquals("CLEAR", fresh.conditionLabel)
        assertEquals(12.5, fresh.windKmh, 0.01)
        assertEquals(225.0, fresh.windDirectionDegrees, 0.01)
        assertEquals(24.8, fresh.windGustsKmh, 0.01)
        assertEquals(52.52, fresh.latitude!!, 0.001)
        assertEquals(13.41, fresh.longitude!!, 0.001)
        assertEquals(58, fresh.humidityPercent)
        assertEquals(1016, fresh.pressureHpa)
        assertEquals(4.2, fresh.uvIndex, 0.01)
        assertEquals(5, fresh.hourly.size)
        assertEquals(12.5, fresh.hourly[0].windKmh, 0.01)
        assertEquals(225.0, fresh.hourly[0].windDirectionDegrees, 0.01)
        assertEquals(5, fresh.daily.size)
        assertFalse(fresh.isStale)
        assertEquals(2, server.requestCount)
        server.takeRequest()
        val forecastRequest = server.takeRequest()
        assertTrue(forecastRequest.path!!.contains("wind_direction_10m"))
        assertTrue(forecastRequest.path!!.contains("wind_gusts_10m"))

        // Within 30-minute TTL: returns cached snapshot without issuing an HTTP call
        nowMillis += 10 * 60_000L
        val cached = repo.getWeather(
            latitude = null,
            longitude = null,
            cityQuery = "Berlin",
        )
        assertNotNull(cached)
        assertEquals(2, server.requestCount)
        assertFalse(cached!!.isStale)
        assertEquals(225.0, cached.windDirectionDegrees, 0.01)

        // Past TTL (2 hours later) with server error: returns stale snapshot tagged CACHED 2H AGO
        nowMillis += 110 * 60_000L
        server.enqueue(MockResponse().setResponseCode(503))
        val stale = repo.getWeather(
            latitude = null,
            longitude = null,
            cityQuery = "Berlin",
        )
        assertNotNull(stale)
        assertTrue(stale!!.isStale)
        assertEquals("CACHED 2H AGO", stale.staleAgeLabel)
        assertEquals(21.4, stale.temperatureC, 0.01)
        assertEquals(225.0, stale.windDirectionDegrees, 0.01)
        assertEquals(24.8, stale.windGustsKmh, 0.01)
    }

    @Test
    fun legacyCacheWithoutSchemaVersionRefreshesEvenWithinTtl() = runTest {
        val nowMillis = 1_700_000_000_000L
        val baseUrl = server.url("/").toString().trimEnd('/')
        val legacyJson = """
            {"queryKey":"gps","locationLabel":"OLD CACHE","temperatureC":30.0,"feelsLikeC":32.0,"highTempC":31.0,"lowTempC":25.0,"conditionCode":0,"conditionLabel":"CLEAR","windKmh":19.7,"humidityPercent":66,"pressureHpa":1015,"uvIndex":6.7,"fetchedAtMillis":${nowMillis - 60_000L}}
        """.trimIndent()
        settingsStore.setCachedWeatherJson(legacyJson)

        server.enqueue(MockResponse().setResponseCode(200).setBody(FORECAST_PAYLOAD))
        val repo = WeatherRepository(
            settingsStore = settingsStore,
            forecastBaseUrl = baseUrl,
            geocodingBaseUrl = baseUrl,
            clockMillis = { nowMillis },
        )

        val updated = repo.getWeather(latitude = 13.93, longitude = 121.61)
        assertNotNull(updated)
        assertEquals(225.0, updated!!.windDirectionDegrees, 0.01)
        assertEquals(24.8, updated.windGustsKmh, 0.01)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun convertsTemperatureBetweenCelsiusAndFahrenheit() {
        assertEquals(25, WeatherRepository.displayTemp(25.4, useFahrenheit = false))
        assertEquals(78, WeatherRepository.displayTemp(25.4, useFahrenheit = true))
        assertEquals(32, WeatherRepository.displayTemp(0.0, useFahrenheit = true))
    }

    companion object {
        private val GEOCODING_PAYLOAD = """
            {
              "results": [
                {
                  "name": "Berlin",
                  "country_code": "DE",
                  "latitude": 52.52,
                  "longitude": 13.41
                }
              ]
            }
        """.trimIndent()

        private val FORECAST_PAYLOAD = """
            {
              "current": {
                "time": "2026-11-28T12:00",
                "temperature_2m": 21.4,
                "apparent_temperature": 19.8,
                "relative_humidity_2m": 58,
                "pressure_msl": 1016.2,
                "weather_code": 0,
                "wind_speed_10m": 12.5,
                "wind_direction_10m": 225.0,
                "wind_gusts_10m": 24.8,
                "uv_index": 4.2
              },
              "hourly": {
                "time": [
                  "2026-11-28T12:00",
                  "2026-11-28T13:00",
                  "2026-11-28T14:00",
                  "2026-11-28T15:00",
                  "2026-11-28T16:00",
                  "2026-11-28T17:00"
                ],
                "temperature_2m": [21.4, 22.1, 23.0, 22.5, 20.8, 19.0],
                "weather_code": [0, 1, 2, 2, 3, 61],
                "wind_speed_10m": [12.5, 14.0, 15.2, 13.8, 11.0, 9.5],
                "wind_direction_10m": [225.0, 230.0, 240.0, 235.0, 220.0, 210.0]
              },
              "daily": {
                "time": [
                  "2026-11-28",
                  "2026-11-29",
                  "2026-11-30",
                  "2026-12-01",
                  "2026-12-02"
                ],
                "temperature_2m_max": [24.0, 22.0, 19.5, 18.0, 20.0],
                "temperature_2m_min": [14.0, 12.5, 11.0, 10.0, 11.5],
                "weather_code": [0, 2, 61, 3, 1]
              }
            }
        """.trimIndent()
    }
}

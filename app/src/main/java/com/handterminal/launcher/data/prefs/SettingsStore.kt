package com.handterminal.launcher.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.handterminal.launcher.domain.model.DockAction
import com.handterminal.launcher.domain.model.IconMode
import com.handterminal.launcher.domain.model.LauncherSettings
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.domain.model.TerminalThemeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.launcherSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "hand_terminal_settings",
)

/** Persists [LauncherSettings] and cached metadata in Jetpack Preferences DataStore. */
class SettingsStore(
    private val dataStore: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.launcherSettingsDataStore)

    private val defaults = LauncherSettings()
    private val json = Json { ignoreUnknownKeys = true }

    /** Reactive stream of persisted [LauncherSettings] with safe defaults. */
    val settings: Flow<LauncherSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            LauncherSettings(
                themeId = decodeEnum(prefs[KEY_THEME_ID], defaults.themeId),
                backdropScrim = (prefs[KEY_BACKDROP_SCRIM] ?: defaults.backdropScrim)
                    .coerceIn(MIN_BACKDROP_SCRIM, MAX_BACKDROP_SCRIM),
                notchContourEnabled = prefs[KEY_NOTCH_CONTOUR] ?: defaults.notchContourEnabled,
                ambientWashEnabled = prefs[KEY_AMBIENT_WASH] ?: defaults.ambientWashEnabled,
                homeMapBackdrop = prefs[KEY_HOME_MAP_BACKDROP] ?: defaults.homeMapBackdrop,
                iconMode = decodeEnum(prefs[KEY_ICON_MODE], defaults.iconMode),
                iconPackPackage = prefs[KEY_ICON_PACK_PACKAGE],
                iconPackMonochromeTint = prefs[KEY_ICON_PACK_MONO_TINT] ?: defaults.iconPackMonochromeTint,
                leftDockAction = decodeDockAction(prefs[KEY_LEFT_DOCK_ACTION], defaults.leftDockAction),
                rightDockAction = decodeDockAction(prefs[KEY_RIGHT_DOCK_ACTION], defaults.rightDockAction),
                hiddenPackages = prefs[KEY_HIDDEN_PACKAGES] ?: defaults.hiddenPackages,
                useFahrenheit = prefs[KEY_USE_FAHRENHEIT] ?: defaults.useFahrenheit,
                manualWeatherCity = prefs[KEY_MANUAL_WEATHER_CITY] ?: defaults.manualWeatherCity,
            )
        }

    /** Cached JSON payload for offline weather snapshot reuse. */
    val cachedWeatherJson: Flow<String?> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs -> prefs[KEY_WEATHER_CACHE_JSON] }

    suspend fun setThemeId(themeId: TerminalThemeId) {
        dataStore.edit { it[KEY_THEME_ID] = themeId.name }
    }

    suspend fun setBackdropScrim(scrim: Float) {
        dataStore.edit {
            it[KEY_BACKDROP_SCRIM] = scrim.coerceIn(MIN_BACKDROP_SCRIM, MAX_BACKDROP_SCRIM)
        }
    }

    suspend fun setNotchContourEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_NOTCH_CONTOUR] = enabled }
    }

    suspend fun setAmbientWashEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_AMBIENT_WASH] = enabled }
    }

    suspend fun setHomeMapBackdrop(enabled: Boolean) {
        dataStore.edit { it[KEY_HOME_MAP_BACKDROP] = enabled }
    }

    suspend fun setIconMode(mode: IconMode) {
        dataStore.edit { it[KEY_ICON_MODE] = mode.name }
    }

    suspend fun setIconPackPackage(packageName: String?) {
        dataStore.edit { prefs ->
            if (packageName.isNullOrBlank()) {
                prefs.remove(KEY_ICON_PACK_PACKAGE)
            } else {
                prefs[KEY_ICON_PACK_PACKAGE] = packageName
            }
        }
    }

    suspend fun setIconPackMonochromeTint(enabled: Boolean) {
        dataStore.edit { it[KEY_ICON_PACK_MONO_TINT] = enabled }
    }

    suspend fun setLeftDockAction(action: DockAction) {
        dataStore.edit { it[KEY_LEFT_DOCK_ACTION] = encodeDockAction(action) }
    }

    suspend fun setRightDockAction(action: DockAction) {
        dataStore.edit { it[KEY_RIGHT_DOCK_ACTION] = encodeDockAction(action) }
    }

    suspend fun setHiddenPackages(packages: Set<String>) {
        dataStore.edit { it[KEY_HIDDEN_PACKAGES] = packages }
    }

    suspend fun toggleHiddenPackage(packageName: String) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_HIDDEN_PACKAGES] ?: emptySet()
            prefs[KEY_HIDDEN_PACKAGES] = if (packageName in current) {
                current - packageName
            } else {
                current + packageName
            }
        }
    }

    suspend fun setUseFahrenheit(useFahrenheit: Boolean) {
        dataStore.edit { it[KEY_USE_FAHRENHEIT] = useFahrenheit }
    }

    suspend fun setManualWeatherCity(city: String) {
        dataStore.edit { it[KEY_MANUAL_WEATHER_CITY] = city.trim() }
    }

    suspend fun setCachedWeatherJson(payload: String?) {
        dataStore.edit { prefs ->
            if (payload == null) {
                prefs.remove(KEY_WEATHER_CACHE_JSON)
            } else {
                prefs[KEY_WEATHER_CACHE_JSON] = payload
            }
        }
    }

    private fun encodeDockAction(action: DockAction): String {
        val dto = when (action) {
            is DockAction.LaunchApp -> StoredDockAction(
                kind = "app",
                packageName = action.packageName,
                activityName = action.activityName,
                label = action.label,
            )

            is DockAction.OpenScreen -> StoredDockAction(
                kind = "screen",
                screen = action.screen.name,
            )
        }
        return json.encodeToString(dto)
    }

    private fun decodeDockAction(raw: String?, fallback: DockAction): DockAction {
        if (raw.isNullOrBlank()) return fallback
        return runCatching {
            val dto = json.decodeFromString<StoredDockAction>(raw)
            when (dto.kind) {
                "screen" -> DockAction.OpenScreen(
                    screen = decodeEnum(dto.screen, ScreenView.HOME),
                )

                "app" -> DockAction.LaunchApp(
                    packageName = dto.packageName.orEmpty(),
                    activityName = dto.activityName.orEmpty(),
                    label = dto.label.orEmpty(),
                )

                else -> fallback
            }
        }.getOrDefault(fallback)
    }

    private inline fun <reified T : Enum<T>> decodeEnum(raw: String?, fallback: T): T {
        if (raw.isNullOrBlank()) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }

    @Serializable
    private data class StoredDockAction(
        val kind: String,
        val packageName: String? = null,
        val activityName: String? = null,
        val label: String? = null,
        val screen: String? = null,
    )

    companion object {
        const val MIN_BACKDROP_SCRIM = 0.45f
        const val MAX_BACKDROP_SCRIM = 1.0f

        private val KEY_THEME_ID = stringPreferencesKey("theme_id")
        private val KEY_BACKDROP_SCRIM = floatPreferencesKey("backdrop_scrim")
        private val KEY_NOTCH_CONTOUR = booleanPreferencesKey("notch_contour_enabled")
        private val KEY_AMBIENT_WASH = booleanPreferencesKey("ambient_wash_enabled")
        private val KEY_HOME_MAP_BACKDROP = booleanPreferencesKey("home_map_backdrop")
        private val KEY_ICON_MODE = stringPreferencesKey("icon_mode")
        private val KEY_ICON_PACK_PACKAGE = stringPreferencesKey("icon_pack_package")
        private val KEY_ICON_PACK_MONO_TINT = booleanPreferencesKey("icon_pack_monochrome_tint")
        private val KEY_LEFT_DOCK_ACTION = stringPreferencesKey("left_dock_action")
        private val KEY_RIGHT_DOCK_ACTION = stringPreferencesKey("right_dock_action")
        private val KEY_HIDDEN_PACKAGES = stringSetPreferencesKey("hidden_packages")
        private val KEY_USE_FAHRENHEIT = booleanPreferencesKey("use_fahrenheit")
        private val KEY_MANUAL_WEATHER_CITY = stringPreferencesKey("manual_weather_city")
        private val KEY_WEATHER_CACHE_JSON = stringPreferencesKey("weather_cache_json")
    }
}

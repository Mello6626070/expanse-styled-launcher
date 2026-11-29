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
import com.handterminal.launcher.domain.model.CategoryModule
import com.handterminal.launcher.domain.model.DefaultCategories
import com.handterminal.launcher.domain.model.DockAction
import com.handterminal.launcher.domain.model.IconMode
import com.handterminal.launcher.domain.model.LauncherCategory
import com.handterminal.launcher.domain.model.LauncherSettings
import com.handterminal.launcher.domain.model.LauncherTool
import com.handterminal.launcher.domain.model.RailItem
import com.handterminal.launcher.domain.model.ScreenView
import com.handterminal.launcher.domain.model.TerminalThemeId
import com.handterminal.launcher.domain.model.WebBookmark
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
                categories = decodeCategories(prefs[KEY_CATEGORIES_JSON]),
                appCategoryOverrides = decodeAppCategoryOverrides(prefs[KEY_APP_CATEGORY_OVERRIDES_JSON]),
                scratchpadText = prefs[KEY_SCRATCHPAD_TEXT] ?: defaults.scratchpadText,
                webBookmarks = decodeWebBookmarks(prefs[KEY_WEB_BOOKMARKS_JSON]),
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

    suspend fun saveCategories(categories: List<LauncherCategory>) {
        val dtos = categories.map(::toStoredCategory)
        dataStore.edit { it[KEY_CATEGORIES_JSON] = json.encodeToString(dtos) }
    }

    suspend fun setAppCategories(packageName: String, categoryIds: Set<String>) {
        dataStore.edit { prefs ->
            val current = decodeAppCategoryOverrides(prefs[KEY_APP_CATEGORY_OVERRIDES_JSON]).toMutableMap()
            current[packageName] = categoryIds
            val serialized = current.mapValues { (_, set) -> set.toList() }
            prefs[KEY_APP_CATEGORY_OVERRIDES_JSON] = json.encodeToString(serialized)
        }
    }

    suspend fun setScratchpadText(text: String) {
        dataStore.edit { it[KEY_SCRATCHPAD_TEXT] = text }
    }

    suspend fun saveWebBookmarks(bookmarks: List<WebBookmark>) {
        val dtos = bookmarks.map { StoredWebBookmark(it.id, it.label, it.url) }
        dataStore.edit { it[KEY_WEB_BOOKMARKS_JSON] = json.encodeToString(dtos) }
    }

    private fun encodeDockAction(action: DockAction): String {
        return json.encodeToString(toStoredDockAction(action))
    }

    private fun toStoredDockAction(action: DockAction): StoredDockAction = when (action) {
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

        is DockAction.OpenTool -> StoredDockAction(
            kind = "tool",
            tool = action.tool.name,
        )

        is DockAction.OpenCategory -> StoredDockAction(
            kind = "category",
            categoryId = action.categoryId,
        )
    }

    private fun decodeDockAction(raw: String?, fallback: DockAction): DockAction {
        if (raw.isNullOrBlank()) return fallback
        return runCatching {
            fromStoredDockAction(json.decodeFromString<StoredDockAction>(raw), fallback)
        }.getOrDefault(fallback)
    }

    private fun fromStoredDockAction(dto: StoredDockAction, fallback: DockAction): DockAction = when (dto.kind) {
        "screen" -> when (dto.screen) {
            "HOME" -> DockAction.OpenCategory(DefaultCategories.HOME_ID)
            "NAV", "MAP", "WEATHER" -> DockAction.OpenCategory(DefaultCategories.NAV_ID)
            "DRAWER" -> DockAction.OpenTool(LauncherTool.ALL_APPS)
            "NOTIFICATIONS" -> DockAction.OpenTool(LauncherTool.NOTIFICATIONS)
            "CONTROLS" -> DockAction.OpenTool(LauncherTool.CONTROLS)
            else -> DockAction.OpenCategory(DefaultCategories.HOME_ID)
        }

        "tool" -> {
            val tool = decodeEnum(dto.tool, LauncherTool.ALL_APPS)
            DockAction.OpenTool(tool)
        }

        "category" -> DockAction.OpenCategory(dto.categoryId.orEmpty().ifBlank { DefaultCategories.HOME_ID })

        "app" -> DockAction.LaunchApp(
            packageName = dto.packageName.orEmpty(),
            activityName = dto.activityName.orEmpty(),
            label = dto.label.orEmpty(),
        )

        else -> fallback
    }

    private fun decodeCategories(raw: String?): List<LauncherCategory> {
        if (raw.isNullOrBlank()) return defaults.categories
        return runCatching {
            val dtos = json.decodeFromString<List<StoredCategory>>(raw)
            val decoded = dtos.mapNotNull(::fromStoredCategory)
            decoded.ifEmpty { defaults.categories }
        }.getOrDefault(defaults.categories)
    }

    private fun decodeAppCategoryOverrides(raw: String?): Map<String, Set<String>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, List<String>>>(raw)
                .mapValues { (_, ids) -> ids.toSet() }
        }.getOrDefault(emptyMap())
    }

    private fun decodeWebBookmarks(raw: String?): List<WebBookmark> {
        if (raw.isNullOrBlank()) return defaults.webBookmarks
        return runCatching {
            json.decodeFromString<List<StoredWebBookmark>>(raw)
                .map { WebBookmark(id = it.id, label = it.label, url = it.url) }
        }.getOrDefault(defaults.webBookmarks)
    }

    private fun toStoredCategory(cat: LauncherCategory): StoredCategory = StoredCategory(
        id = cat.id,
        label = cat.label,
        iconKey = cat.iconKey,
        visible = cat.visible,
        themeOverride = cat.themeOverride?.name,
        autoDnd = cat.autoDnd,
        leftDockOverride = cat.leftDockOverride?.let(::toStoredDockAction),
        rightDockOverride = cat.rightDockOverride?.let(::toStoredDockAction),
        modules = cat.modules.map { it.name },
        railItems = cat.railItems.map(::toStoredRailItem),
    )

    private fun fromStoredCategory(dto: StoredCategory): LauncherCategory? {
        if (dto.id.isBlank()) return null
        return LauncherCategory(
            id = dto.id,
            label = dto.label.ifBlank { dto.id.uppercase() },
            iconKey = dto.iconKey.ifBlank { "custom" },
            visible = if (dto.id == DefaultCategories.HOME_ID) true else dto.visible,
            themeOverride = dto.themeOverride?.let { raw -> runCatching { TerminalThemeId.valueOf(raw) }.getOrNull() },
            autoDnd = dto.autoDnd,
            leftDockOverride = dto.leftDockOverride?.let { fromStoredDockAction(it, defaults.leftDockAction) },
            rightDockOverride = dto.rightDockOverride?.let { fromStoredDockAction(it, defaults.rightDockAction) },
            modules = dto.modules.mapNotNull { raw -> runCatching { CategoryModule.valueOf(raw) }.getOrNull() },
            railItems = dto.railItems.mapNotNull(::fromStoredRailItem),
        )
    }

    private fun toStoredRailItem(item: RailItem): StoredRailItem = when (item) {
        is RailItem.LaunchApp -> StoredRailItem(
            kind = "app",
            label = item.label,
            packageName = item.packageName,
            activityName = item.activityName,
        )

        is RailItem.OpenTool -> StoredRailItem(
            kind = "tool",
            label = item.label,
            tool = item.tool.name,
        )

        is RailItem.LaunchShortcut -> StoredRailItem(
            kind = "shortcut",
            label = item.label,
            packageName = item.packageName,
            shortcutId = item.shortcutId,
        )

        is RailItem.RunIntent -> StoredRailItem(
            kind = "intent",
            label = item.label,
            uriOrAction = item.uriOrAction,
            packageName = item.packageName,
        )
    }

    private fun fromStoredRailItem(dto: StoredRailItem): RailItem? = when (dto.kind) {
        "app" -> RailItem.LaunchApp(
            packageName = dto.packageName.orEmpty(),
            activityName = dto.activityName.orEmpty(),
            label = dto.label,
        )

        "tool" -> {
            val tool = dto.tool?.let { raw -> runCatching { LauncherTool.valueOf(raw) }.getOrNull() }
            tool?.let { RailItem.OpenTool(tool = it, label = dto.label) }
        }

        "shortcut" -> RailItem.LaunchShortcut(
            packageName = dto.packageName.orEmpty(),
            shortcutId = dto.shortcutId.orEmpty(),
            label = dto.label,
        )

        "intent" -> RailItem.RunIntent(
            label = dto.label,
            uriOrAction = dto.uriOrAction.orEmpty(),
            packageName = dto.packageName.orEmpty(),
        )

        else -> null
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
        val tool: String? = null,
        val categoryId: String? = null,
    )

    @Serializable
    private data class StoredRailItem(
        val kind: String,
        val label: String,
        val packageName: String? = null,
        val activityName: String? = null,
        val tool: String? = null,
        val shortcutId: String? = null,
        val uriOrAction: String? = null,
    )

    @Serializable
    private data class StoredCategory(
        val id: String,
        val label: String,
        val iconKey: String,
        val visible: Boolean = true,
        val themeOverride: String? = null,
        val autoDnd: Boolean = false,
        val leftDockOverride: StoredDockAction? = null,
        val rightDockOverride: StoredDockAction? = null,
        val modules: List<String> = emptyList(),
        val railItems: List<StoredRailItem> = emptyList(),
    )

    @Serializable
    private data class StoredWebBookmark(
        val id: String,
        val label: String,
        val url: String,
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
        private val KEY_CATEGORIES_JSON = stringPreferencesKey("categories_json")
        private val KEY_APP_CATEGORY_OVERRIDES_JSON = stringPreferencesKey("app_category_overrides_json")
        private val KEY_SCRATCHPAD_TEXT = stringPreferencesKey("scratchpad_text")
        private val KEY_WEB_BOOKMARKS_JSON = stringPreferencesKey("web_bookmarks_json")
    }
}

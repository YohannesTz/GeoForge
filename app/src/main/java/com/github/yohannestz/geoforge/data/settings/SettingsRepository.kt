package com.github.yohannestz.geoforge.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val PROVIDER = stringPreferencesKey("map_provider")
        val OSM_STYLE = stringPreferencesKey("osm_style")
        val GOOGLE_KEY = stringPreferencesKey("google_api_key")
        val GOOGLE_TYPE = stringPreferencesKey("google_map_type")
        val INTERVAL = longPreferencesKey("update_interval_ms")
        val ACCURACY = floatPreferencesKey("accuracy_m")
        val FLOATING = booleanPreferencesKey("floating_window")
        val RESOLUTION = stringPreferencesKey("route_resolution")
        val ASKED_BACKGROUND = booleanPreferencesKey("asked_background")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            themeMode = p[Keys.THEME].toEnum(ThemeMode.SYSTEM),
            mapProvider = p[Keys.PROVIDER].toEnum(MapProvider.OSM),
            osmStyle = p[Keys.OSM_STYLE].toEnum(OsmStyle.CLEAN),
            googleApiKey = p[Keys.GOOGLE_KEY].orEmpty(),
            googleMapType = p[Keys.GOOGLE_TYPE].toEnum(GoogleMapType.ROADMAP),
            updateIntervalMs = p[Keys.INTERVAL] ?: 1000L,
            accuracyMeters = p[Keys.ACCURACY] ?: 5f,
            floatingWindow = p[Keys.FLOATING] ?: true,
            routeResolution = p[Keys.RESOLUTION].toEnum(RouteResolution.STANDARD),
            askedBackground = p[Keys.ASKED_BACKGROUND] ?: false,
        )
    }.distinctUntilChanged()

    suspend fun current(): AppSettings = settings.first()

    suspend fun setThemeMode(value: ThemeMode) = edit { it[Keys.THEME] = value.name }
    suspend fun setMapProvider(value: MapProvider) = edit { it[Keys.PROVIDER] = value.name }
    suspend fun setOsmStyle(value: OsmStyle) = edit { it[Keys.OSM_STYLE] = value.name }
    suspend fun setGoogleApiKey(value: String) = edit { it[Keys.GOOGLE_KEY] = value.trim() }
    suspend fun setGoogleMapType(value: GoogleMapType) = edit { it[Keys.GOOGLE_TYPE] = value.name }
    suspend fun setUpdateInterval(value: Long) = edit { it[Keys.INTERVAL] = value }
    suspend fun setAccuracy(value: Float) = edit { it[Keys.ACCURACY] = value }
    suspend fun setFloatingWindow(value: Boolean) = edit { it[Keys.FLOATING] = value }
    suspend fun setRouteResolution(value: RouteResolution) = edit { it[Keys.RESOLUTION] = value.name }
    suspend fun setAskedBackground() = edit { it[Keys.ASKED_BACKGROUND] = true }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }

    private inline fun <reified T : Enum<T>> String?.toEnum(default: T): T =
        this?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default
}

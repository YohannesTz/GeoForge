package com.github.yohannestz.geoforge

import android.app.Application
import android.content.Context
import com.github.yohannestz.geoforge.data.routing.RoutingService
import com.github.yohannestz.geoforge.data.search.GeocodingService
import com.github.yohannestz.geoforge.data.settings.SettingsRepository
import com.github.yohannestz.geoforge.map.GoogleTileSessionManager
import com.github.yohannestz.geoforge.mock.AppVisibility
import com.github.yohannestz.geoforge.data.net.Http
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil

/** Manual DI container: the app is small enough that a framework would be overhead. */
class AppContainer(context: Context) {
    val settings = SettingsRepository(context)
    val routing = RoutingService()
    val geocoding = GeocodingService()
    val googleTiles = GoogleTileSessionManager()
}

class GeoForgeApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        AppVisibility.install()
        MapLibre.getInstance(this)
        // Same client (and User-Agent) as the rest of the app, as tile usage policies require.
        HttpRequestUtil.setOkHttpClient(Http.client)
    }
}

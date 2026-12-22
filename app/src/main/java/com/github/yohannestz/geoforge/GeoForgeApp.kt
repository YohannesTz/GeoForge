package com.github.yohannestz.geoforge

import android.app.Application
import android.content.Context
import com.github.yohannestz.geoforge.data.routing.RoutingService
import com.github.yohannestz.geoforge.data.search.GeocodingService
import com.github.yohannestz.geoforge.data.settings.SettingsRepository
import com.github.yohannestz.geoforge.map.GoogleTileSessionManager
import org.osmdroid.config.Configuration
import java.io.File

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
        Configuration.getInstance().apply {
            load(this@GeoForgeApp, getSharedPreferences("osmdroid", MODE_PRIVATE))
            userAgentValue = BuildConfig.APPLICATION_ID
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(osmdroidBasePath, "tiles")
            tileFileSystemCacheMaxBytes = 200L * 1024 * 1024
            tileFileSystemCacheTrimBytes = 160L * 1024 * 1024
        }
    }
}

package com.github.yohannestz.geoforge.data.settings

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class MapProvider { OSM, GOOGLE }

enum class OsmStyle(val label: String) {
    CLEAN("Clean"),
    STANDARD("Standard"),
    TOPO("Topographic"),
}

enum class GoogleMapType(val label: String) {
    ROADMAP("Roadmap"),
    SATELLITE("Satellite"),
    HYBRID("Hybrid"),
    TERRAIN("Terrain"),
}

/** How densely route fixes are sent: spacing along the route, or one per update interval. */
enum class RouteResolution(val label: String, val spacingMeters: Double?, val hint: String) {
    STANDARD("Standard", null, "One fix per update interval"),
    HIGH("High", 5.0, "A fix every ~5 m"),
    MAX("Max", 1.0, "A fix every ~1 m, up to 10 a second"),
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val mapProvider: MapProvider = MapProvider.OSM,
    val osmStyle: OsmStyle = OsmStyle.CLEAN,
    val googleApiKey: String = "",
    val googleMapType: GoogleMapType = GoogleMapType.ROADMAP,
    val updateIntervalMs: Long = 1000L,
    val accuracyMeters: Float = 5f,
    val routeResolution: RouteResolution = RouteResolution.STANDARD,
    /** Show a floating progress card over other apps while a simulation runs. */
    val floatingWindow: Boolean = true,
    /** The one-time "keep running in the background" prompt has been shown. */
    val askedBackground: Boolean = false,
) {
    /** Google services are only used when selected *and* a key is present. */
    val useGoogle: Boolean get() = mapProvider == MapProvider.GOOGLE && googleApiKey.isNotBlank()
}

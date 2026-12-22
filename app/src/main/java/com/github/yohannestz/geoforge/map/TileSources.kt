package com.github.yohannestz.geoforge.map

import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourcePolicy
import org.osmdroid.util.MapTileIndex

/**
 * Generic XYZ tile source. [template] uses {s} (subdomain / base url), {z}, {x}, {y}.
 * Tiles are declared as 256px; @2x tiles are drawn into the same bounds, so they stay crisp
 * on high-density screens.
 */
class XyzTileSource(
    name: String,
    private val template: String,
    private val subdomains: List<String> = listOf(""),
    maxZoom: Int = 20,
    val attribution: String,
    policy: TileSourcePolicy = TileSourcePolicy(),
) : OnlineTileSourceBase(name, 0, maxZoom, 256, ".png", arrayOf(""), attribution, policy) {

    override fun getTileURLString(pMapTileIndex: Long): String {
        val x = MapTileIndex.getX(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        val sub = subdomains[((x + y) and Int.MAX_VALUE) % subdomains.size]
        return template
            .replace("{s}", sub)
            .replace("{z}", MapTileIndex.getZoom(pMapTileIndex).toString())
            .replace("{x}", x.toString())
            .replace("{y}", y.toString())
    }
}

object TileSources {
    private const val OSM_ATTRIBUTION = "© OpenStreetMap contributors"

    val osmStandard = XyzTileSource(
        name = "osm-standard",
        template = "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
        maxZoom = 19,
        attribution = OSM_ATTRIBUTION,
        policy = TileSourcePolicy(
            2,
            TileSourcePolicy.FLAG_NO_BULK or TileSourcePolicy.FLAG_NO_PREVENTIVE or
                TileSourcePolicy.FLAG_USER_AGENT_MEANINGFUL or TileSourcePolicy.FLAG_USER_AGENT_NORMALIZED,
        ),
    )

    val topo = XyzTileSource(
        name = "opentopomap",
        template = "https://{s}.tile.opentopomap.org/{z}/{x}/{y}.png",
        subdomains = listOf("a", "b", "c"),
        maxZoom = 17,
        attribution = "$OSM_ATTRIBUTION © OpenTopoMap (CC-BY-SA)",
    )

    fun google(session: String, apiKey: String, name: String) = XyzTileSource(
        name = name,
        template = "https://tile.googleapis.com/v1/2dtiles/{z}/{x}/{y}?session=$session&key=$apiKey",
        maxZoom = 22,
        attribution = "© Google",
    )
}

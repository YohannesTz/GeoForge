package com.github.yohannestz.geoforge.map

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject

/**
 * A MapLibre style to load: either a bundled/remote style [uri] or an inline [json] document.
 * [id] identifies the style so the map only reloads when it actually changes.
 */
data class MapStyleSpec(
    val id: String,
    val attribution: String,
    val uri: String? = null,
    val json: String? = null,
)

object MapStyles {
    private const val OSM = "© OpenStreetMap"

    /**
     * Vector "Clean" style: Gebeta's osm-bright light theme on OpenFreeMap (OpenMapTiles schema).
     * The dark variant is derived from it by tools/make_styles.py.
     */
    fun clean(dark: Boolean) = MapStyleSpec(
        id = if (dark) "clean-dark" else "clean-light",
        attribution = "© OpenStreetMap · OpenFreeMap · OpenMapTiles",
        uri = if (dark) "asset://styles/dark.json" else "asset://styles/light.json",
    )

    fun standard(dark: Boolean) = raster(
        id = "osm-standard",
        tiles = listOf("https://tile.openstreetmap.org/{z}/{x}/{y}.png"),
        maxZoom = 19,
        attribution = OSM,
        dark = dark,
    )

    fun topo(dark: Boolean) = raster(
        id = "opentopomap",
        tiles = listOf("a", "b", "c").map { "https://$it.tile.opentopomap.org/{z}/{x}/{y}.png" },
        maxZoom = 17,
        attribution = "$OSM © OpenTopoMap (CC-BY-SA)",
        dark = dark,
    )

    fun google(session: String, apiKey: String, name: String, dark: Boolean) = raster(
        id = name,
        tiles = listOf("https://tile.googleapis.com/v1/2dtiles/{z}/{x}/{y}?session=$session&key=$apiKey"),
        maxZoom = 22,
        attribution = "© Google",
        dark = dark,
    )

    private fun raster(id: String, tiles: List<String>, maxZoom: Int, attribution: String, dark: Boolean): MapStyleSpec {
        val json = buildJsonObject {
            put("version", 8)
            putJsonObject("sources") {
                putJsonObject("raster") {
                    put("type", "raster")
                    putJsonArray("tiles") { tiles.forEach { add(it) } }
                    put("tileSize", 256)
                    put("maxzoom", maxZoom)
                }
            }
            putJsonArray("layers") {
                addJsonObject {
                    put("id", "background")
                    put("type", "background")
                    putJsonObject("paint") { put("background-color", if (dark) "#1b1b1b" else "#eeeeee") }
                }
                addJsonObject {
                    put("id", "raster")
                    put("type", "raster")
                    put("source", "raster")
                }
            }
        }
        return MapStyleSpec(id = "$id-${if (dark) "d" else "l"}", attribution = attribution, json = json.toString())
    }
}

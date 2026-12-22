package com.github.yohannestz.geoforge.map

import com.github.yohannestz.geoforge.data.net.Http
import com.github.yohannestz.geoforge.data.settings.GoogleMapType
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.util.Locale

/**
 * Google Map Tiles API: tiles need a session token created with the user's API key.
 * The key is entered at runtime in Settings, which is why GeoForge renders Google tiles
 * through MapLibre as a raster source instead of the Maps SDK (the SDK only reads a key from the manifest).
 */
class GoogleTileSessionManager {

    private data class CacheKey(val apiKey: String, val type: GoogleMapType, val dark: Boolean)
    private data class Session(val token: String, val expiresAtMs: Long)

    private val mutex = Mutex()
    private val cache = HashMap<CacheKey, Session>()

    suspend fun session(apiKey: String, type: GoogleMapType, dark: Boolean): String = mutex.withLock {
        val key = CacheKey(apiKey, type, dark && type == GoogleMapType.ROADMAP)
        cache[key]?.takeIf { it.expiresAtMs - System.currentTimeMillis() > 60 * 60 * 1000 }
            ?.let { return it.token }
        val session = create(key)
        cache[key] = session
        session.token
    }

    private suspend fun create(key: CacheKey): Session {
        val locale = Locale.getDefault()
        val body = buildJsonObject {
            put(
                "mapType",
                when (key.type) {
                    GoogleMapType.ROADMAP -> "roadmap"
                    GoogleMapType.SATELLITE, GoogleMapType.HYBRID -> "satellite"
                    GoogleMapType.TERRAIN -> "terrain"
                },
            )
            put("language", locale.toLanguageTag())
            put("region", locale.country.ifBlank { "US" })
            put("scale", "scaleFactor2x")
            put("highDpi", true)
            if (key.type == GoogleMapType.HYBRID || key.type == GoogleMapType.TERRAIN) {
                putJsonArray("layerTypes") { add("layerRoadmap") }
            }
            if (key.dark) put("styles", Http.json.parseToJsonElement(NIGHT_STYLE) as JsonArray)
        }
        val root = Http.postJson(
            "https://tile.googleapis.com/v1/createSession?key=${key.apiKey}",
            body,
        ).jsonObject
        val token = root["session"]?.jsonPrimitive?.contentOrNull ?: error("No session returned")
        val expiry = root["expiry"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
            ?.times(1000) ?: (System.currentTimeMillis() + 24 * 60 * 60 * 1000L)
        return Session(token, expiry)
    }

    private companion object {
        const val NIGHT_STYLE = """[
          {"elementType":"geometry","stylers":[{"color":"#1d2427"}]},
          {"elementType":"labels.text.fill","stylers":[{"color":"#8a9aa0"}]},
          {"elementType":"labels.text.stroke","stylers":[{"color":"#1d2427"}]},
          {"featureType":"administrative","elementType":"geometry","stylers":[{"color":"#3c4a50"}]},
          {"featureType":"poi","elementType":"geometry","stylers":[{"color":"#232c30"}]},
          {"featureType":"poi.park","elementType":"geometry","stylers":[{"color":"#1f3330"}]},
          {"featureType":"road","elementType":"geometry","stylers":[{"color":"#2f3b40"}]},
          {"featureType":"road","elementType":"geometry.stroke","stylers":[{"color":"#1a2124"}]},
          {"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#3d4c52"}]},
          {"featureType":"road","elementType":"labels.text.fill","stylers":[{"color":"#9aa9ae"}]},
          {"featureType":"transit","elementType":"geometry","stylers":[{"color":"#263034"}]},
          {"featureType":"water","elementType":"geometry","stylers":[{"color":"#0f1b22"}]},
          {"featureType":"water","elementType":"labels.text.fill","stylers":[{"color":"#4e6670"}]}
        ]"""
    }
}

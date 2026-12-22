package com.github.yohannestz.geoforge.data.search

import com.github.yohannestz.geoforge.core.LatLng
import com.github.yohannestz.geoforge.data.net.Http
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder
import java.util.Locale

data class Place(val title: String, val subtitle: String, val location: LatLng)

class GeocodingService {

    private val language: String get() = Locale.getDefault().toLanguageTag()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Nominatim search (OpenStreetMap). Usage policy: ≤1 request/s, identifying User-Agent. */
    suspend fun searchOsm(query: String, near: LatLng? = null): List<Place> {
        // A viewbox (not bounded) makes Nominatim prefer places around the visible map.
        val bias = near?.let {
            "&viewbox=${it.longitude - BIAS_DEG},${it.latitude + BIAS_DEG},${it.longitude + BIAS_DEG},${it.latitude - BIAS_DEG}"
        }.orEmpty()
        val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=8" +
            "&accept-language=${enc(language)}&q=${enc(query)}$bias"
        return Http.getJson(url).jsonArray.map { item ->
            val o = item.jsonObject
            val display = o["display_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val name = o["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val title = name ?: display.substringBefore(",")
            Place(
                title = title,
                subtitle = display.removePrefix(title).removePrefix(",").trim(),
                location = LatLng(
                    o["lat"]!!.jsonPrimitive.content.toDouble(),
                    o["lon"]!!.jsonPrimitive.content.toDouble(),
                ),
            )
        }
    }

    suspend fun reverseOsm(p: LatLng): String? {
        val url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=17" +
            "&accept-language=${enc(language)}&lat=${p.latitude}&lon=${p.longitude}"
        return Http.getJson(url).jsonObject["display_name"]?.jsonPrimitive?.contentOrNull
    }

    /** Google Geocoding API. Requires the Geocoding API to be enabled for the key. */
    suspend fun searchGoogle(query: String, apiKey: String, near: LatLng? = null): List<Place> {
        val bias = near?.let {
            val box = "${it.latitude - BIAS_DEG},${it.longitude - BIAS_DEG}|${it.latitude + BIAS_DEG},${it.longitude + BIAS_DEG}"
            "&bounds=${enc(box)}"
        }.orEmpty()
        val url = "https://maps.googleapis.com/maps/api/geocode/json?language=${enc(language)}" +
            "&address=${enc(query)}&key=${enc(apiKey)}$bias"
        return parseGoogle(Http.getJson(url).jsonObject)
    }

    suspend fun reverseGoogle(p: LatLng, apiKey: String): String? {
        val url = "https://maps.googleapis.com/maps/api/geocode/json?language=${enc(language)}" +
            "&latlng=${p.latitude},${p.longitude}&key=${enc(apiKey)}"
        return parseGoogle(Http.getJson(url).jsonObject).firstOrNull()
            ?.let { listOf(it.title, it.subtitle).filter(String::isNotBlank).joinToString(", ") }
    }

    private fun parseGoogle(root: kotlinx.serialization.json.JsonObject): List<Place> {
        val status = root["status"]?.jsonPrimitive?.contentOrNull
        if (status == "ZERO_RESULTS") return emptyList()
        if (status != "OK") {
            error(root["error_message"]?.jsonPrimitive?.contentOrNull ?: "Geocoding failed ($status)")
        }
        return root["results"]!!.jsonArray.map { item ->
            val o = item.jsonObject
            val address = o["formatted_address"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val loc = o["geometry"]!!.jsonObject["location"]!!.jsonObject
            Place(
                title = address.substringBefore(","),
                subtitle = address.substringAfter(",", "").trim(),
                location = LatLng(loc["lat"]!!.jsonPrimitive.double, loc["lng"]!!.jsonPrimitive.double),
            )
        }
    }

    private companion object {
        /** Half-size in degrees (~50 km) of the area searches are biased towards. */
        const val BIAS_DEG = 0.5
    }
}

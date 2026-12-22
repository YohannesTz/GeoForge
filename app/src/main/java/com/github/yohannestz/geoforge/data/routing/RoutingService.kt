package com.github.yohannestz.geoforge.data.routing

import com.github.yohannestz.geoforge.core.Geo
import com.github.yohannestz.geoforge.core.LatLng
import com.github.yohannestz.geoforge.core.PolylineCodec
import android.util.Log
import com.github.yohannestz.geoforge.data.net.Http
import com.github.yohannestz.geoforge.data.net.HttpException
import java.io.IOException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

enum class TravelMode(val label: String, val defaultSpeedKmh: Float) {
    WALK("Walk", 5f),
    CYCLE("Cycle", 18f),
    DRIVE("Drive", 50f),
}

data class RouteResult(
    val points: List<LatLng>,
    val distanceMeters: Double,
    /** Provider's own estimate; null for straight-line routes. */
    val providerDurationSeconds: Double?,
    val source: String,
)

class RoutingService {

    /** Straight segments between the waypoints, no network needed. */
    fun straight(waypoints: List<LatLng>): RouteResult =
        RouteResult(waypoints, Geo.pathLength(waypoints), null, "Straight line")

    /**
     * Road-following route via the public OSRM instances run by FOSSGIS (car / bike / foot).
     * Driving falls back to the OSRM project's demo server when FOSSGIS can't be reached.
     */
    suspend fun osrm(waypoints: List<LatLng>, mode: TravelMode): RouteResult {
        require(waypoints.size >= 2)
        val profile = when (mode) {
            TravelMode.WALK -> "routed-foot"
            TravelMode.CYCLE -> "routed-bike"
            TravelMode.DRIVE -> "routed-car"
        }
        val coords = waypoints.joinToString(";") { "${it.longitude},${it.latitude}" }
        val query = "?overview=full&geometries=geojson&steps=false"
        val primary = "https://routing.openstreetmap.de/$profile/route/v1/driving/$coords$query"
        val root = try {
            Http.getJson(primary).jsonObject
        } catch (e: IOException) {
            if (mode != TravelMode.DRIVE || (e is HttpException && e.code in 400..499 && e.code != 429)) throw e
            Log.w(TAG, "FOSSGIS OSRM failed (${e.message}); trying the OSRM demo server")
            Http.getJson("https://router.project-osrm.org/route/v1/driving/$coords$query").jsonObject
        }
        val code = root["code"]?.jsonPrimitive?.content
        if (code != "Ok") error(root["message"]?.jsonPrimitive?.content ?: "No route found ($code)")
        val route = root["routes"]!!.jsonArray.first().jsonObject
        val points = route["geometry"]!!.jsonObject["coordinates"]!!.jsonArray.map {
            val pair = it.jsonArray
            LatLng(pair[1].jsonPrimitive.double, pair[0].jsonPrimitive.double)
        }
        return RouteResult(
            points = points,
            distanceMeters = route["distance"]!!.jsonPrimitive.double,
            providerDurationSeconds = route["duration"]?.jsonPrimitive?.double,
            source = "OSRM",
        )
    }

    /** Google Routes API (computeRoutes). Requires the Routes API to be enabled for the key. */
    suspend fun google(waypoints: List<LatLng>, mode: TravelMode, apiKey: String): RouteResult {
        require(waypoints.size >= 2)
        val body = buildJsonObject {
            put("origin", googleWaypoint(waypoints.first()))
            put("destination", googleWaypoint(waypoints.last()))
            if (waypoints.size > 2) {
                putJsonArray("intermediates") {
                    waypoints.subList(1, waypoints.size - 1).forEach { add(googleWaypoint(it)) }
                }
            }
            put(
                "travelMode",
                when (mode) {
                    TravelMode.WALK -> "WALK"
                    TravelMode.CYCLE -> "BICYCLE"
                    TravelMode.DRIVE -> "DRIVE"
                },
            )
            put("polylineQuality", "HIGH_QUALITY")
        }
        val root = Http.postJson(
            url = "https://routes.googleapis.com/directions/v2:computeRoutes",
            body = body,
            headers = mapOf(
                "X-Goog-Api-Key" to apiKey,
                "X-Goog-FieldMask" to "routes.distanceMeters,routes.duration,routes.polyline.encodedPolyline",
            ),
        ).jsonObject
        val route = root["routes"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: error("Google found no route between these points")
        val encoded = route["polyline"]!!.jsonObject["encodedPolyline"]!!.jsonPrimitive.content
        return RouteResult(
            points = PolylineCodec.decode(encoded),
            distanceMeters = route["distanceMeters"]?.jsonPrimitive?.double ?: 0.0,
            providerDurationSeconds = route["duration"]?.jsonPrimitive?.content
                ?.removeSuffix("s")?.toDoubleOrNull(),
            source = "Google",
        )
    }
}

private fun googleWaypoint(p: LatLng): JsonObject = buildJsonObject {
    putJsonObject("location") {
        putJsonObject("latLng") {
            put("latitude", p.latitude)
            put("longitude", p.longitude)
        }
    }
}

private const val TAG = "GeoForge/Routing"

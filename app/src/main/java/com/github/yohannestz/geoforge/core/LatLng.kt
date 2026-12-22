package com.github.yohannestz.geoforge.core

import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLng(val latitude: Double, val longitude: Double) {
    fun format(decimals: Int = 5): String =
        String.format(Locale.US, "%.${decimals}f, %.${decimals}f", latitude, longitude)

    companion object {
        private val COORDINATE_REGEX =
            Regex("""^\s*(-?\d{1,2}(?:\.\d+)?)\s*[,\s]\s*(-?\d{1,3}(?:\.\d+)?)\s*$""")

        /** Parses "lat, lng" (or "lat lng"); returns null when the text is not a valid coordinate. */
        fun parse(text: String): LatLng? {
            val match = COORDINATE_REGEX.matchEntire(text) ?: return null
            val lat = match.groupValues[1].toDoubleOrNull() ?: return null
            val lng = match.groupValues[2].toDoubleOrNull() ?: return null
            if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
            return LatLng(lat, lng)
        }
    }
}

object Geo {
    private const val EARTH_RADIUS_M = 6_371_008.8

    fun distanceMeters(a: LatLng, b: LatLng): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLat = lat2 - lat1
        val dLng = Math.toRadians(b.longitude - a.longitude)
        val h = sin(dLat / 2).let { it * it } +
            cos(lat1) * cos(lat2) * sin(dLng / 2).let { it * it }
        return 2 * EARTH_RADIUS_M * atan2(sqrt(h), sqrt(1 - h))
    }

    /** Initial bearing from [a] to [b] in degrees, 0..360. */
    fun bearingDegrees(a: LatLng, b: LatLng): Float {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLng = Math.toRadians(b.longitude - a.longitude)
        val y = sin(dLng) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
        return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
    }

    /** Linear interpolation; accurate enough for the short segments of a routed path. */
    fun lerp(a: LatLng, b: LatLng, t: Double): LatLng =
        LatLng(
            a.latitude + (b.latitude - a.latitude) * t,
            a.longitude + (b.longitude - a.longitude) * t,
        )

    fun pathLength(points: List<LatLng>): Double =
        points.zipWithNext { a, b -> distanceMeters(a, b) }.sum()
}

object Format {
    fun distance(meters: Double): String = when {
        meters < 1000 -> "${meters.toInt()} m"
        meters < 100_000 -> String.format(Locale.getDefault(), "%.1f km", meters / 1000)
        else -> "${(meters / 1000).toInt()} km"
    }

    fun duration(seconds: Double): String {
        val total = seconds.toLong().coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return when {
            h > 0 -> "${h}h ${m}m"
            m > 0 -> "${m}m ${s}s"
            else -> "${s}s"
        }
    }
}

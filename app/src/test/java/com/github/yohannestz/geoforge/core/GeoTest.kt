package com.github.yohannestz.geoforge.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeoTest {

    @Test
    fun distance_oneDegreeLatitude_isAbout111km() {
        val d = Geo.distanceMeters(LatLng(0.0, 0.0), LatLng(1.0, 0.0))
        assertEquals(111_195.0, d, 50.0)
    }

    @Test
    fun bearing_cardinalDirections() {
        val o = LatLng(0.0, 0.0)
        assertEquals(0f, Geo.bearingDegrees(o, LatLng(1.0, 0.0)), 0.01f)
        assertEquals(90f, Geo.bearingDegrees(o, LatLng(0.0, 1.0)), 0.01f)
        assertEquals(180f, Geo.bearingDegrees(o, LatLng(-1.0, 0.0)), 0.01f)
        assertEquals(270f, Geo.bearingDegrees(o, LatLng(0.0, -1.0)), 0.01f)
    }

    @Test
    fun routePath_samplesAlongSegments() {
        val path = RoutePath(listOf(LatLng(0.0, 0.0), LatLng(0.0, 0.01), LatLng(0.01, 0.01)))
        val half = path.lengthMeters / 2
        val s = path.sampleAt(half)
        // Two equal-length legs: the midpoint is the corner.
        assertEquals(0.0, s.position.latitude, 1e-4)
        assertEquals(0.01, s.position.longitude, 1e-4)

        val start = path.sampleAt(-5.0)
        assertEquals(LatLng(0.0, 0.0), start.position)
        assertEquals(90f, start.bearing, 0.1f)

        val end = path.sampleAt(path.lengthMeters + 100)
        assertEquals(0.01, end.position.latitude, 1e-9)
        assertEquals(0f, end.bearing, 0.1f)
    }

    @Test
    fun routePath_splitKeepsBothHalvesConnected() {
        val path = RoutePath(listOf(LatLng(0.0, 0.0), LatLng(0.0, 0.01), LatLng(0.01, 0.01)))
        val (before, after) = path.splitAt(path.lengthMeters / 4)
        assertEquals(before.last(), after.first())
        assertEquals(LatLng(0.0, 0.0), before.first())
        assertEquals(LatLng(0.01, 0.01), after.last())
    }

    @Test
    fun routePath_dropsConsecutiveDuplicates() {
        val path = RoutePath(listOf(LatLng(1.0, 1.0), LatLng(1.0, 1.0), LatLng(1.0, 1.001)))
        assertEquals(2, path.points.size)
    }

    @Test
    fun polyline_decodesGoogleReferenceExample() {
        val points = PolylineCodec.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, points.size)
        assertEquals(LatLng(38.5, -120.2), points[0])
        assertEquals(LatLng(40.7, -120.95), points[1])
        assertEquals(LatLng(43.252, -126.453), points[2])
    }

    @Test
    fun parse_coordinates() {
        assertEquals(LatLng(9.0192, 38.7525), LatLng.parse("9.0192, 38.7525"))
        assertEquals(LatLng(-33.8, 151.2), LatLng.parse(" -33.8 151.2 "))
        assertNull(LatLng.parse("Addis Ababa"))
        assertNull(LatLng.parse("95, 10"))
    }
}

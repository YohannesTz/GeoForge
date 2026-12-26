package com.github.yohannestz.geoforge.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class GeoTest {

    private static List<LatLng> l(LatLng... p) { return Arrays.asList(p); }

    @Test
    public void distance_oneDegreeLatitude_isAbout111km() {
        assertEquals(111_195.0, Geo.distanceMeters(new LatLng(0, 0), new LatLng(1, 0)), 50.0);
    }

    @Test
    public void bearing_cardinalDirections() {
        LatLng o = new LatLng(0, 0);
        assertEquals(0f, Geo.bearingDegrees(o, new LatLng(1, 0)), 0.01f);
        assertEquals(90f, Geo.bearingDegrees(o, new LatLng(0, 1)), 0.01f);
        assertEquals(180f, Geo.bearingDegrees(o, new LatLng(-1, 0)), 0.01f);
        assertEquals(270f, Geo.bearingDegrees(o, new LatLng(0, -1)), 0.01f);
    }

    @Test
    public void routePath_samplesAlongSegments() {
        RoutePath path = new RoutePath(l(new LatLng(0, 0), new LatLng(0, 0.01), new LatLng(0.01, 0.01)));
        RoutePath.Sample s = path.sampleAt(path.lengthMeters() / 2);
        // Two equal-length legs: the midpoint is the corner.
        assertEquals(0.0, s.position.latitude, 1e-4);
        assertEquals(0.01, s.position.longitude, 1e-4);

        RoutePath.Sample start = path.sampleAt(-5.0);
        assertEquals(new LatLng(0, 0), start.position);
        assertEquals(90f, start.bearing, 0.1f);

        RoutePath.Sample end = path.sampleAt(path.lengthMeters() + 100);
        assertEquals(0.01, end.position.latitude, 1e-9);
        assertEquals(0f, end.bearing, 0.1f);
    }

    @Test
    public void routePath_splitKeepsBothHalvesConnected() {
        RoutePath path = new RoutePath(l(new LatLng(0, 0), new LatLng(0, 0.01), new LatLng(0.01, 0.01)));
        RoutePath.Split split = path.splitAt(path.lengthMeters() / 4);
        assertEquals(split.before.get(split.before.size() - 1), split.after.get(0));
        assertEquals(new LatLng(0, 0), split.before.get(0));
        assertEquals(new LatLng(0.01, 0.01), split.after.get(split.after.size() - 1));
    }

    @Test
    public void routePath_dropsConsecutiveDuplicates() {
        RoutePath path = new RoutePath(l(new LatLng(1, 1), new LatLng(1, 1), new LatLng(1, 1.001)));
        assertEquals(2, path.points.size());
    }

    @Test
    public void polyline_decodesGoogleReferenceExample() {
        List<LatLng> points = PolylineCodec.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@");
        assertEquals(3, points.size());
        assertEquals(new LatLng(38.5, -120.2), points.get(0));
        assertEquals(new LatLng(40.7, -120.95), points.get(1));
        assertEquals(new LatLng(43.252, -126.453), points.get(2));
    }

    @Test
    public void parse_coordinates() {
        assertEquals(new LatLng(9.0192, 38.7525), LatLng.parse("9.0192, 38.7525"));
        assertEquals(new LatLng(-33.8, 151.2), LatLng.parse(" -33.8 151.2 "));
        assertNull(LatLng.parse("Addis Ababa"));
        assertNull(LatLng.parse("95, 10"));
    }
}

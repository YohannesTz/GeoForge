package com.github.yohannestz.geoforge.core;

import java.util.List;

/** Great-circle helpers. */
public final class Geo {
    private static final double EARTH_RADIUS_M = 6_371_008.8;

    public static double distanceMeters(LatLng a, LatLng b) {
        double lat1 = Math.toRadians(a.latitude), lat2 = Math.toRadians(b.latitude);
        double sLat = Math.sin((lat2 - lat1) / 2), sLng = Math.sin(Math.toRadians(b.longitude - a.longitude) / 2);
        double h = sLat * sLat + Math.cos(lat1) * Math.cos(lat2) * sLng * sLng;
        return 2 * EARTH_RADIUS_M * Math.atan2(Math.sqrt(h), Math.sqrt(1 - h));
    }

    /** Initial bearing from a to b in degrees, 0..360. */
    public static float bearingDegrees(LatLng a, LatLng b) {
        double lat1 = Math.toRadians(a.latitude), lat2 = Math.toRadians(b.latitude);
        double dLng = Math.toRadians(b.longitude - a.longitude);
        double y = Math.sin(dLng) * Math.cos(lat2);
        double x = Math.cos(lat1) * Math.sin(lat2) - Math.sin(lat1) * Math.cos(lat2) * Math.cos(dLng);
        return (float) ((Math.toDegrees(Math.atan2(y, x)) + 360.0) % 360.0);
    }

    /** Linear interpolation; accurate enough for the short segments of a routed path. */
    public static LatLng lerp(LatLng a, LatLng b, double t) {
        return new LatLng(a.latitude + (b.latitude - a.latitude) * t, a.longitude + (b.longitude - a.longitude) * t);
    }

    public static double pathLength(List<LatLng> points) {
        double sum = 0;
        for (int i = 1; i < points.size(); i++) sum += distanceMeters(points.get(i - 1), points.get(i));
        return sum;
    }

    private Geo() {}
}

package com.github.yohannestz.geoforge.data.routing;

import com.github.yohannestz.geoforge.core.LatLng;

import java.util.List;

public final class RouteResult {
    public final List<LatLng> points;
    public final double distanceMeters;
    /** Provider's own estimate; null for straight-line routes. */
    public final Double providerDurationSeconds;
    public final String source;

    public RouteResult(List<LatLng> points, double distanceMeters, Double providerDurationSeconds, String source) {
        this.points = points;
        this.distanceMeters = distanceMeters;
        this.providerDurationSeconds = providerDurationSeconds;
        this.source = source;
    }
}

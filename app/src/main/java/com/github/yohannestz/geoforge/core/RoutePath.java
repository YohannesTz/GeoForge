package com.github.yohannestz.geoforge.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A polyline with precomputed cumulative distances, so a position at any travelled distance is found in O(log n). */
public final class RoutePath {
    public final List<LatLng> points;
    private final double[] cumulative;

    public static final class Sample {
        public final LatLng position;
        public final float bearing;

        Sample(LatLng position, float bearing) {
            this.position = position;
            this.bearing = bearing;
        }
    }

    /** The travelled part and the remaining part; they share the cut point. */
    public static final class Split {
        public final List<LatLng> before, after;

        Split(List<LatLng> before, List<LatLng> after) {
            this.before = before;
            this.after = after;
        }
    }

    public RoutePath(List<LatLng> input) {
        List<LatLng> list = new ArrayList<>(input.size());
        for (LatLng p : input) if (list.isEmpty() || !list.get(list.size() - 1).equals(p)) list.add(p);
        if (list.isEmpty()) throw new IllegalArgumentException("RoutePath needs at least one point");
        points = Collections.unmodifiableList(list);
        cumulative = new double[list.size()];
        for (int i = 1; i < list.size(); i++) cumulative[i] = cumulative[i - 1] + Geo.distanceMeters(list.get(i - 1), list.get(i));
    }

    public double lengthMeters() { return cumulative[cumulative.length - 1]; }

    public Sample sampleAt(double distanceMeters) {
        if (points.size() == 1) return new Sample(points.get(0), 0f);
        double d = clamp(distanceMeters);
        int lo = segmentIndex(d);
        LatLng a = points.get(lo), b = points.get(lo + 1);
        double segment = cumulative[lo + 1] - cumulative[lo];
        double t = segment <= 0 ? 0 : (d - cumulative[lo]) / segment;
        return new Sample(Geo.lerp(a, b, t), Geo.bearingDegrees(a, b));
    }

    /** Splits the path at a travelled distance into the travelled part and the remaining part. */
    public Split splitAt(double distanceMeters) {
        if (points.size() == 1) return new Split(points, points);
        double d = clamp(distanceMeters);
        int idx = segmentIndex(d);
        LatLng cut = sampleAt(d).position;
        List<LatLng> before = new ArrayList<>(points.subList(0, idx + 1));
        before.add(cut);
        List<LatLng> after = new ArrayList<>(points.size() - idx);
        after.add(cut);
        after.addAll(points.subList(idx + 1, points.size()));
        return new Split(before, after);
    }

    private double clamp(double d) { return Math.max(0, Math.min(lengthMeters(), d)); }

    private int segmentIndex(double d) {
        int lo = 0, hi = points.size() - 2;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (cumulative[mid] <= d) lo = mid; else hi = mid - 1;
        }
        return lo;
    }
}

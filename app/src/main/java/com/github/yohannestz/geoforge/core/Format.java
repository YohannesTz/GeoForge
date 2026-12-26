package com.github.yohannestz.geoforge.core;

import java.util.Locale;

/** Human-readable distances and durations. */
public final class Format {
    public static String distance(double meters) {
        if (meters < 1000) return (int) meters + " m";
        if (meters < 100_000) return String.format(Locale.getDefault(), "%.1f km", meters / 1000);
        return (int) (meters / 1000) + " km";
    }

    public static String duration(double seconds) {
        long total = Math.max(0, (long) seconds);
        long h = total / 3600, m = total % 3600 / 60, s = total % 60;
        if (h > 0) return h + "h " + m + "m";
        if (m > 0) return m + "m " + s + "s";
        return s + "s";
    }

    private Format() {}
}

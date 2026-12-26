package com.github.yohannestz.geoforge.core;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** An immutable WGS84 coordinate. */
public final class LatLng {
    private static final Pattern COORDINATE =
            Pattern.compile("^\\s*(-?\\d{1,2}(?:\\.\\d+)?)\\s*[,\\s]\\s*(-?\\d{1,3}(?:\\.\\d+)?)\\s*$");

    public final double latitude;
    public final double longitude;

    public LatLng(double latitude, double longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public String format() { return format(5); }

    public String format(int decimals) {
        String f = "%." + decimals + "f";
        return String.format(Locale.US, f + ", " + f, latitude, longitude);
    }

    /** Parses "lat, lng" (or "lat lng"); returns null when the text is not a valid coordinate. */
    public static LatLng parse(String text) {
        Matcher m = COORDINATE.matcher(text);
        if (!m.matches()) return null;
        try {
            double lat = Double.parseDouble(m.group(1));
            double lng = Double.parseDouble(m.group(2));
            if (lat < -90 || lat > 90 || lng < -180 || lng > 180) return null;
            return new LatLng(lat, lng);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LatLng)) return false;
        LatLng p = (LatLng) o;
        return Double.compare(latitude, p.latitude) == 0 && Double.compare(longitude, p.longitude) == 0;
    }

    @Override
    public int hashCode() { return 31 * Double.hashCode(latitude) + Double.hashCode(longitude); }

    @Override
    public String toString() { return "LatLng(" + latitude + ", " + longitude + ")"; }
}

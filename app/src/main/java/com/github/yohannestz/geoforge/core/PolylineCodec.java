package com.github.yohannestz.geoforge.core;

import java.util.ArrayList;
import java.util.List;

/** Decoder for Google's encoded polyline algorithm format. */
public final class PolylineCodec {
    public static List<LatLng> decode(String encoded) { return decode(encoded, 5); }

    public static List<LatLng> decode(String encoded, int precision) {
        double factor = Math.pow(10, precision);
        List<LatLng> result = new ArrayList<>();
        int[] index = {0};
        long lat = 0, lng = 0;
        while (index[0] < encoded.length()) {
            lat += next(encoded, index);
            lng += next(encoded, index);
            result.add(new LatLng(lat / factor, lng / factor));
        }
        return result;
    }

    private static long next(String s, int[] index) {
        int shift = 0, chunk;
        long value = 0;
        do {
            chunk = s.charAt(index[0]++) - 63;
            value |= (long) (chunk & 0x1f) << shift;
            shift += 5;
        } while (chunk >= 0x20 && index[0] < s.length());
        return (value & 1) != 0 ? ~(value >> 1) : value >> 1;
    }

    private PolylineCodec() {}
}

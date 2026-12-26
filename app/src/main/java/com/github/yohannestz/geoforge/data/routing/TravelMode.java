package com.github.yohannestz.geoforge.data.routing;

public enum TravelMode {
    WALK("Walk", 5f),
    CYCLE("Cycle", 18f),
    DRIVE("Drive", 50f);

    public final String label;
    public final float defaultSpeedKmh;

    TravelMode(String label, float defaultSpeedKmh) {
        this.label = label;
        this.defaultSpeedKmh = defaultSpeedKmh;
    }
}

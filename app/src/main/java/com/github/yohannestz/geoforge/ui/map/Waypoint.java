package com.github.yohannestz.geoforge.ui.map;

import com.github.yohannestz.geoforge.core.LatLng;

public final class Waypoint {
    public final long id;
    public final LatLng location;
    public final String label;
    public final boolean isMyLocation;

    public Waypoint(long id, LatLng location, String label, boolean isMyLocation) {
        this.id = id;
        this.location = location;
        this.label = label;
        this.isMyLocation = isMyLocation;
    }

    Waypoint withLabel(String l) { return new Waypoint(id, location, l, isMyLocation); }
}

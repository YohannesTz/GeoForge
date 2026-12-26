package com.github.yohannestz.geoforge.map;

import com.github.yohannestz.geoforge.core.LatLng;

public final class CameraPos {
    public final LatLng center;
    public final double zoom;

    public CameraPos(LatLng center, double zoom) {
        this.center = center;
        this.zoom = zoom;
    }
}

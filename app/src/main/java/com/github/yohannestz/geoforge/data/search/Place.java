package com.github.yohannestz.geoforge.data.search;

import com.github.yohannestz.geoforge.core.LatLng;

public final class Place {
    public final String title, subtitle;
    public final LatLng location;

    public Place(String title, String subtitle, LatLng location) {
        this.title = title;
        this.subtitle = subtitle;
        this.location = location;
    }
}

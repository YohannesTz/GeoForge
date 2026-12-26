package com.github.yohannestz.geoforge.map;

/** A MapLibre style to load: a bundled/remote style uri or an inline json document. id changes only when the style does. */
public final class MapStyleSpec {
    public final String id, attribution, uri, json;

    MapStyleSpec(String id, String attribution, String uri, String json) {
        this.id = id;
        this.attribution = attribution;
        this.uri = uri;
        this.json = json;
    }
}

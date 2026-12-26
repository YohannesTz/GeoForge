package com.github.yohannestz.geoforge.map;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class MapStyles {
    private static final String OSM = "© OpenStreetMap";

    /** Vector "Clean" style: Gebeta's osm-bright theme on OpenFreeMap; the dark variant comes from tools/make_styles.py. */
    public static MapStyleSpec clean(boolean dark) {
        return new MapStyleSpec(dark ? "clean-dark" : "clean-light", "© OpenStreetMap · OpenFreeMap · OpenMapTiles",
                dark ? "asset://styles/dark.json" : "asset://styles/light.json", null);
    }

    public static MapStyleSpec standard(boolean dark) {
        return raster("osm-standard", new String[]{"https://tile.openstreetmap.org/{z}/{x}/{y}.png"}, 19, OSM, dark);
    }

    public static MapStyleSpec topo(boolean dark) {
        String[] tiles = new String[3];
        String[] hosts = {"a", "b", "c"};
        for (int i = 0; i < 3; i++) tiles[i] = "https://" + hosts[i] + ".tile.opentopomap.org/{z}/{x}/{y}.png";
        return raster("opentopomap", tiles, 17, OSM + " © OpenTopoMap (CC-BY-SA)", dark);
    }

    public static MapStyleSpec google(String session, String apiKey, String name, boolean dark) {
        return raster(name, new String[]{"https://tile.googleapis.com/v1/2dtiles/{z}/{x}/{y}?session=" + session + "&key=" + apiKey},
                22, "© Google", dark);
    }

    private static MapStyleSpec raster(String id, String[] tiles, int maxZoom, String attribution, boolean dark) {
        try {
            JSONArray tileList = new JSONArray();
            for (String t : tiles) tileList.put(t);
            JSONObject source = new JSONObject().put("type", "raster").put("tiles", tileList).put("tileSize", 256).put("maxzoom", maxZoom);
            JSONArray layers = new JSONArray()
                    .put(new JSONObject().put("id", "background").put("type", "background")
                            .put("paint", new JSONObject().put("background-color", dark ? "#1b1b1b" : "#eeeeee")))
                    .put(new JSONObject().put("id", "raster").put("type", "raster").put("source", "raster"));
            JSONObject style = new JSONObject().put("version", 8).put("sources", new JSONObject().put("raster", source)).put("layers", layers);
            return new MapStyleSpec(id + "-" + (dark ? "d" : "l"), attribution, null, style.toString());
        } catch (JSONException e) {
            throw new AssertionError(e);
        }
    }

    private MapStyles() {}
}

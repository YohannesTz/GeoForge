package com.github.yohannestz.geoforge.map;

import com.github.yohannestz.geoforge.data.net.Http;
import com.github.yohannestz.geoforge.data.settings.Options.GoogleMapType;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Google Map Tiles API: tiles need a session token created with the user's API key. The key is entered at runtime in
 * Settings, which is why GeoForge renders Google tiles through MapLibre as a raster source instead of the Maps SDK.
 * Blocking: call it through Bg.
 */
public final class GoogleTileSessionManager {
    private static final String NIGHT_STYLE = "["
            + "{\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#1d2427\"}]},"
            + "{\"elementType\":\"labels.text.fill\",\"stylers\":[{\"color\":\"#8a9aa0\"}]},"
            + "{\"elementType\":\"labels.text.stroke\",\"stylers\":[{\"color\":\"#1d2427\"}]},"
            + "{\"featureType\":\"administrative\",\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#3c4a50\"}]},"
            + "{\"featureType\":\"poi\",\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#232c30\"}]},"
            + "{\"featureType\":\"poi.park\",\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#1f3330\"}]},"
            + "{\"featureType\":\"road\",\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#2f3b40\"}]},"
            + "{\"featureType\":\"road\",\"elementType\":\"geometry.stroke\",\"stylers\":[{\"color\":\"#1a2124\"}]},"
            + "{\"featureType\":\"road.highway\",\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#3d4c52\"}]},"
            + "{\"featureType\":\"road\",\"elementType\":\"labels.text.fill\",\"stylers\":[{\"color\":\"#9aa9ae\"}]},"
            + "{\"featureType\":\"transit\",\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#263034\"}]},"
            + "{\"featureType\":\"water\",\"elementType\":\"geometry\",\"stylers\":[{\"color\":\"#0f1b22\"}]},"
            + "{\"featureType\":\"water\",\"elementType\":\"labels.text.fill\",\"stylers\":[{\"color\":\"#4e6670\"}]}"
            + "]";

    private static final class Session {
        final String token;
        final long expiresAtMs;

        Session(String token, long expiresAtMs) {
            this.token = token;
            this.expiresAtMs = expiresAtMs;
        }
    }

    private final Map<String, Session> cache = new HashMap<>();

    public synchronized String session(String apiKey, GoogleMapType type, boolean dark) throws IOException, JSONException {
        boolean night = dark && type == GoogleMapType.ROADMAP;
        String key = apiKey + "|" + type + "|" + night;
        Session cached = cache.get(key);
        if (cached != null && cached.expiresAtMs - System.currentTimeMillis() > 60 * 60 * 1000) return cached.token;
        Session s = create(apiKey, type, night);
        cache.put(key, s);
        return s.token;
    }

    private static Session create(String apiKey, GoogleMapType type, boolean night) throws IOException, JSONException {
        Locale locale = Locale.getDefault();
        String mapType = type == GoogleMapType.ROADMAP ? "roadmap" : type == GoogleMapType.TERRAIN ? "terrain" : "satellite";
        JSONObject body = new JSONObject()
                .put("mapType", mapType)
                .put("language", locale.toLanguageTag())
                .put("region", locale.getCountry().isEmpty() ? "US" : locale.getCountry())
                .put("scale", "scaleFactor2x")
                .put("highDpi", true);
        if (type == GoogleMapType.HYBRID || type == GoogleMapType.TERRAIN) body.put("layerTypes", new JSONArray().put("layerRoadmap"));
        if (night) body.put("styles", new JSONArray(NIGHT_STYLE));
        JSONObject root = (JSONObject) Http.postJson("https://tile.googleapis.com/v1/createSession?key=" + apiKey, body,
                Collections.emptyMap());
        String token = root.optString("session", "");
        if (token.isEmpty()) throw new IllegalStateException("No session returned");
        long expiry;
        try {
            expiry = Long.parseLong(root.optString("expiry", "")) * 1000;
        } catch (NumberFormatException e) {
            expiry = System.currentTimeMillis() + 24 * 60 * 60 * 1000L;
        }
        return new Session(token, expiry);
    }
}

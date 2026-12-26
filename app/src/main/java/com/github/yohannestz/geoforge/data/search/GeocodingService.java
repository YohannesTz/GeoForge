package com.github.yohannestz.geoforge.data.search;

import com.github.yohannestz.geoforge.core.LatLng;
import com.github.yohannestz.geoforge.data.net.Http;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Place search and reverse geocoding. The calls block: run them through Bg. */
public final class GeocodingService {
    /** Half-size in degrees (~50 km) of the area searches are biased towards. */
    private static final double BIAS_DEG = 0.5;

    private static String language() { return Locale.getDefault().toLanguageTag(); }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }

    /** Nominatim search (OpenStreetMap). Usage policy: at most 1 request/s, identifying User-Agent. */
    public List<Place> searchOsm(String query, LatLng near) throws IOException, JSONException {
        // A viewbox (not bounded) makes Nominatim prefer places around the visible map.
        String bias = near == null ? "" : "&viewbox=" + (near.longitude - BIAS_DEG) + "," + (near.latitude + BIAS_DEG) + ","
                + (near.longitude + BIAS_DEG) + "," + (near.latitude - BIAS_DEG);
        String url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=8&accept-language=" + enc(language())
                + "&q=" + enc(query) + bias;
        JSONArray items = (JSONArray) Http.getJson(url);
        List<Place> out = new ArrayList<>(items.length());
        for (int i = 0; i < items.length(); i++) {
            JSONObject o = items.getJSONObject(i);
            String display = o.optString("display_name", "");
            String name = o.optString("name", "").trim();
            String title = !name.isEmpty() ? name : before(display, ",");
            String subtitle = display.startsWith(title) ? display.substring(title.length()) : display;
            if (subtitle.startsWith(",")) subtitle = subtitle.substring(1);
            out.add(new Place(title, subtitle.trim(),
                    new LatLng(Double.parseDouble(o.getString("lat")), Double.parseDouble(o.getString("lon")))));
        }
        return out;
    }

    public String reverseOsm(LatLng p) throws IOException {
        String url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=17&accept-language=" + enc(language())
                + "&lat=" + p.latitude + "&lon=" + p.longitude;
        String name = ((JSONObject) Http.getJson(url)).optString("display_name", "");
        return name.isEmpty() ? null : name;
    }

    /** Google Geocoding API. Requires the Geocoding API to be enabled for the key. */
    public List<Place> searchGoogle(String query, String apiKey, LatLng near) throws IOException, JSONException {
        String bias = near == null ? "" : "&bounds=" + enc((near.latitude - BIAS_DEG) + "," + (near.longitude - BIAS_DEG) + "|"
                + (near.latitude + BIAS_DEG) + "," + (near.longitude + BIAS_DEG));
        String url = "https://maps.googleapis.com/maps/api/geocode/json?language=" + enc(language()) + "&address=" + enc(query)
                + "&key=" + enc(apiKey) + bias;
        return parseGoogle((JSONObject) Http.getJson(url));
    }

    public String reverseGoogle(LatLng p, String apiKey) throws IOException, JSONException {
        String url = "https://maps.googleapis.com/maps/api/geocode/json?language=" + enc(language()) + "&latlng=" + p.latitude
                + "," + p.longitude + "&key=" + enc(apiKey);
        List<Place> places = parseGoogle((JSONObject) Http.getJson(url));
        if (places.isEmpty()) return null;
        Place first = places.get(0);
        return first.subtitle.isEmpty() ? first.title : first.title + ", " + first.subtitle;
    }

    private static List<Place> parseGoogle(JSONObject root) throws JSONException {
        String status = root.optString("status");
        if ("ZERO_RESULTS".equals(status)) return new ArrayList<>();
        if (!"OK".equals(status)) throw new IllegalStateException(root.optString("error_message", "Geocoding failed (" + status + ")"));
        JSONArray results = root.getJSONArray("results");
        List<Place> out = new ArrayList<>(results.length());
        for (int i = 0; i < results.length(); i++) {
            JSONObject o = results.getJSONObject(i);
            String address = o.optString("formatted_address", "");
            JSONObject loc = o.getJSONObject("geometry").getJSONObject("location");
            int comma = address.indexOf(',');
            out.add(new Place(before(address, ","), comma < 0 ? "" : address.substring(comma + 1).trim(),
                    new LatLng(loc.getDouble("lat"), loc.getDouble("lng"))));
        }
        return out;
    }

    private static String before(String s, String delimiter) {
        int i = s.indexOf(delimiter);
        return i < 0 ? s : s.substring(0, i);
    }
}

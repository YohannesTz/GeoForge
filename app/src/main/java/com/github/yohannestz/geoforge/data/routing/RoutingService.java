package com.github.yohannestz.geoforge.data.routing;

import android.util.Log;

import com.github.yohannestz.geoforge.core.Geo;
import com.github.yohannestz.geoforge.core.LatLng;
import com.github.yohannestz.geoforge.core.PolylineCodec;
import com.github.yohannestz.geoforge.data.net.Http;
import com.github.yohannestz.geoforge.data.net.HttpException;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Routes between waypoints. The network calls block: run them through Bg. */
public final class RoutingService {
    private static final String TAG = "GeoForge/Routing";

    /** Straight segments between the waypoints, no network needed. */
    public RouteResult straight(List<LatLng> waypoints) {
        return new RouteResult(waypoints, Geo.pathLength(waypoints), null, "Straight line");
    }

    /**
     * Road-following route via the public OSRM instances run by FOSSGIS (car / bike / foot).
     * Driving falls back to the OSRM project's demo server when FOSSGIS can't be reached.
     */
    public RouteResult osrm(List<LatLng> waypoints, TravelMode mode) throws IOException, JSONException {
        if (waypoints.size() < 2) throw new IllegalArgumentException("Need two points");
        String profile = mode == TravelMode.WALK ? "routed-foot" : mode == TravelMode.CYCLE ? "routed-bike" : "routed-car";
        StringBuilder coords = new StringBuilder();
        for (LatLng p : waypoints) {
            if (coords.length() > 0) coords.append(';');
            coords.append(p.longitude).append(',').append(p.latitude);
        }
        String query = "?overview=full&geometries=geojson&steps=false";
        JSONObject root;
        try {
            root = (JSONObject) Http.getJson("https://routing.openstreetmap.de/" + profile + "/route/v1/driving/" + coords + query);
        } catch (IOException e) {
            boolean clientError = e instanceof HttpException && ((HttpException) e).code >= 400 && ((HttpException) e).code < 500
                    && ((HttpException) e).code != 429;
            if (mode != TravelMode.DRIVE || clientError) throw e;
            Log.w(TAG, "FOSSGIS OSRM failed (" + e.getMessage() + "); trying the OSRM demo server");
            root = (JSONObject) Http.getJson("https://router.project-osrm.org/route/v1/driving/" + coords + query);
        }
        String code = root.optString("code");
        if (!"Ok".equals(code)) throw new IllegalStateException(root.optString("message", "No route found (" + code + ")"));
        JSONObject route = root.getJSONArray("routes").getJSONObject(0);
        JSONArray coordinates = route.getJSONObject("geometry").getJSONArray("coordinates");
        List<LatLng> points = new ArrayList<>(coordinates.length());
        for (int i = 0; i < coordinates.length(); i++) {
            JSONArray pair = coordinates.getJSONArray(i);
            points.add(new LatLng(pair.getDouble(1), pair.getDouble(0)));
        }
        Double duration = route.has("duration") ? route.getDouble("duration") : null;
        return new RouteResult(points, route.getDouble("distance"), duration, "OSRM");
    }

    /** Google Routes API (computeRoutes). Requires the Routes API to be enabled for the key. */
    public RouteResult google(List<LatLng> waypoints, TravelMode mode, String apiKey) throws IOException, JSONException {
        if (waypoints.size() < 2) throw new IllegalArgumentException("Need two points");
        JSONObject body = new JSONObject();
        body.put("origin", googleWaypoint(waypoints.get(0)));
        body.put("destination", googleWaypoint(waypoints.get(waypoints.size() - 1)));
        if (waypoints.size() > 2) {
            JSONArray mid = new JSONArray();
            for (LatLng p : waypoints.subList(1, waypoints.size() - 1)) mid.put(googleWaypoint(p));
            body.put("intermediates", mid);
        }
        body.put("travelMode", mode == TravelMode.WALK ? "WALK" : mode == TravelMode.CYCLE ? "BICYCLE" : "DRIVE");
        body.put("polylineQuality", "HIGH_QUALITY");
        Map<String, String> headers = new HashMap<>();
        headers.put("X-Goog-Api-Key", apiKey);
        headers.put("X-Goog-FieldMask", "routes.distanceMeters,routes.duration,routes.polyline.encodedPolyline");
        JSONObject root = (JSONObject) Http.postJson("https://routes.googleapis.com/directions/v2:computeRoutes", body, headers);
        JSONArray routes = root.optJSONArray("routes");
        if (routes == null || routes.length() == 0) throw new IllegalStateException("Google found no route between these points");
        JSONObject route = routes.getJSONObject(0);
        String encoded = route.getJSONObject("polyline").getString("encodedPolyline");
        Double duration = null;
        String d = route.optString("duration", "");
        if (d.endsWith("s")) d = d.substring(0, d.length() - 1);
        try {
            if (!d.isEmpty()) duration = Double.parseDouble(d);
        } catch (NumberFormatException ignored) {
        }
        return new RouteResult(PolylineCodec.decode(encoded), route.optDouble("distanceMeters", 0.0), duration, "Google");
    }

    private static JSONObject googleWaypoint(LatLng p) throws JSONException {
        JSONObject latLng = new JSONObject().put("latitude", p.latitude).put("longitude", p.longitude);
        return new JSONObject().put("location", new JSONObject().put("latLng", latLng));
    }
}

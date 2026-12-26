package com.github.yohannestz.geoforge.ui.map;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.github.yohannestz.geoforge.GeoForgeApp;
import com.github.yohannestz.geoforge.core.Bg;
import com.github.yohannestz.geoforge.core.LatLng;
import com.github.yohannestz.geoforge.core.RoutePath;
import com.github.yohannestz.geoforge.data.net.HttpException;
import com.github.yohannestz.geoforge.data.routing.RouteResult;
import com.github.yohannestz.geoforge.data.routing.RoutingService;
import com.github.yohannestz.geoforge.data.routing.TravelMode;
import com.github.yohannestz.geoforge.data.search.GeocodingService;
import com.github.yohannestz.geoforge.data.search.Place;
import com.github.yohannestz.geoforge.data.settings.AppSettings;
import com.github.yohannestz.geoforge.data.settings.Options.GoogleMapType;
import com.github.yohannestz.geoforge.data.settings.Options.OsmStyle;
import com.github.yohannestz.geoforge.data.settings.Options.RouteResolution;
import com.github.yohannestz.geoforge.data.settings.Settings;
import com.github.yohannestz.geoforge.map.CameraPos;
import com.github.yohannestz.geoforge.map.GoogleTileSessionManager;
import com.github.yohannestz.geoforge.map.MapStyleSpec;
import com.github.yohannestz.geoforge.map.MapStyles;
import com.github.yohannestz.geoforge.mock.LoopMode;
import com.github.yohannestz.geoforge.mock.MockLocationEngine;
import com.github.yohannestz.geoforge.mock.SimulationController;
import com.github.yohannestz.geoforge.mock.SimulationPlan;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * The map screen's state and logic (the Compose MapViewModel). Main thread only. Lives in the Application, so it
 * survives rotation; the screen attaches a View to receive renders, messages and camera moves.
 */
public final class MapController {
    private static final String TAG = "GeoForge/Map";
    public static final int MAX_WAYPOINTS = 12;
    private static final int ROUTE_TRIES = 3;
    private static final int NAV_ENTER_MS = 800;
    public static final float MIN_SPEED_KMH = 1f, MAX_SPEED_KMH = 200f;

    public enum PlanMode { POINT, ROUTE }

    /** Where the device's real location sits in the route. It is used at most once. */
    public enum MyLocationRole { START, END }

    public interface View {
        void render();
        void message(String text);
        void centerOn(LatLng target, Double zoom);
        void track(LatLng target, int durationMs);
        void fit(List<LatLng> points);
        void style(MapStyleSpec spec);
    }

    private final Context app;
    private final Settings settings;
    private final RoutingService routing = new RoutingService();
    private final GeocodingService geocoding = new GeocodingService();
    private final GoogleTileSessionManager googleTiles = new GoogleTileSessionManager();
    private View view;

    // region state (read by the screen)

    public PlanMode mode = PlanMode.POINT;
    public LatLng point;
    public String pointLabel;
    public List<Waypoint> waypoints = Collections.emptyList();
    /** Non-null when the real location is in waypoints: first item for START, last for END. */
    public MyLocationRole myLocationRole;
    public boolean fetchingMyLocation;
    public TravelMode travelMode = TravelMode.DRIVE;
    public float speedKmh = TravelMode.DRIVE.defaultSpeedKmh;
    public boolean followRoads = true;
    /** Last loop choice from the Start dialog, offered again next time. */
    public LoopMode loopMode = LoopMode.STOP;
    public RouteResult route;
    public boolean routeLoading;
    /** 1-based try of the current route request; above 1 means it is retrying. */
    public int routeAttempt;
    /** Road routing failed after all retries and route is the straight-line fallback. */
    public boolean routeFailed;
    public String query = "";
    public List<Place> results = Collections.emptyList();
    public boolean searching;
    public boolean followPosition = true;
    /** Camera locked on the indicator at a fixed zoom, gliding with it. Implies followPosition. */
    public boolean navigationView;
    private static final long LOCATION_TIMEOUT_MS = 8000;
    public boolean locating;
    public boolean hasLocationPermission = true, isMockApp = true;
    public MapStyleSpec tiles;
    public CameraPos camera = new CameraPos(new LatLng(9.0192, 38.7525), 12.0);

    // endregion

    private boolean dark, hasCenteredOnUser;
    private long nextId = 1, lastFixAt;
    private volatile int routeGen;
    private int searchGen, reverseGen, myLocationGen, tilesGen;
    private String tileKey;
    private RouteResolution pendingResolution;
    private List<LatLng> cachedPoints;
    private RoutePath cachedPath;
    private final Runnable routeDebounce = this::computeScheduledRoute;
    private final Runnable searchDebounce = this::runSearch;

    public MapController(Context app) {
        this.app = app.getApplicationContext();
        settings = Settings.get(app);
        settings.listen(s -> resolveTiles());
        SimulationController.listenErrors(this::message);
    }

    public static MapController get(Context c) { return ((GeoForgeApp) c.getApplicationContext()).map(); }

    public void attach(View v) {
        view = v;
        if (tiles != null) v.style(tiles);
        v.render();
    }

    public void detach(View v) { if (view == v) view = null; }

    private void changed() { if (view != null) view.render(); }

    private void message(String m) { if (view != null) view.message(m); }

    // region derived

    public boolean canStart() {
        return mode == PlanMode.POINT ? point != null : waypoints.size() >= 2 && !routeLoading;
    }

    /** A starting point is set (the real location as END alone doesn't count). */
    public boolean hasStart() { return waypoints.size() >= 2 || waypoints.size() == 1 && myLocationRole != MyLocationRole.END; }

    public boolean hasDestination() { return waypoints.size() >= 2 || myLocationRole == MyLocationRole.END; }

    public boolean setupReady() { return hasLocationPermission && isMockApp; }

    public RouteResolution routeResolution() { return settings.current().routeResolution; }

    public static float stepSpeed(float current, boolean up) {
        // 1 km/h steps up to 10, then snap to the 5 km/h grid.
        float next = up ? current < 10f ? current + 1f : ((float) Math.floor(current / 5f) + 1f) * 5f
                : current <= 10f ? current - 1f : ((float) Math.ceil(current / 5f) - 1f) * 5f;
        return Math.max(MIN_SPEED_KMH, Math.min(MAX_SPEED_KMH, next));
    }

    public RoutePath routePathFor(List<LatLng> points) {
        if (cachedPoints == points && cachedPath != null) return cachedPath;
        cachedPath = new RoutePath(points);
        cachedPoints = points;
        return cachedPath;
    }

    // endregion

    // region setup, theme and camera

    public void setDarkTheme(boolean dark) {
        this.dark = dark;
        resolveTiles();
    }

    public void refreshSetup() {
        boolean granted = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        hasLocationPermission = granted;
        isMockApp = MockLocationEngine.isSelectedMockApp(app);
        changed();
        if (granted && !hasCenteredOnUser && !SimulationController.state().isActive()) {
            hasCenteredOnUser = true;
            centerOnUser(true);
        }
    }

    public void saveCamera(CameraPos c) { camera = c; }

    public void centerOnUser(boolean initial) {
        LatLng sim = SimulationController.state().position;
        if (sim != null) {
            followPosition = true;
            changed();
            if (view != null) view.centerOn(sim, 16.0);
            return;
        }
        locating = true;
        changed();
        currentLocation(false, location -> {
            locating = false;
            changed();
            if (location != null) {
                if (view != null) view.centerOn(location, initial ? 14.0 : 16.0);
            } else if (!initial) {
                message("Couldn't get your location");
            }
        });
    }

    /** The device's fix. With realOnly, positions GeoForge (or another app) is mocking are ignored. */
    @SuppressLint("MissingPermission")
    private void currentLocation(boolean realOnly, Consumer<LatLng> done) {
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            done.accept(null);
            return;
        }
        FusedLocationProviderClient client = LocationServices.getFusedLocationProviderClient(app);
        boolean[] finished = {false};
        CancellationTokenSource cancel = new CancellationTokenSource();
        Runnable fallback = () -> client.getLastLocation().addOnCompleteListener(t2 -> {
            if (finished[0]) return;
            finished[0] = true;
            Location last = t2.isSuccessful() ? t2.getResult() : null;
            done.accept(last == null || realOnly && isMocked(last) ? null : new LatLng(last.getLatitude(), last.getLongitude()));
        });
        // A fresh fix can stall for minutes while the fused provider is throttled; settle for the last one then.
        Runnable timeout = () -> {
            if (finished[0]) return;
            cancel.cancel();
            fallback.run();
        };
        Bg.MAIN.postDelayed(timeout, LOCATION_TIMEOUT_MS);
        client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cancel.getToken()).addOnCompleteListener(t -> {
            if (finished[0]) return;
            Bg.MAIN.removeCallbacks(timeout);
            Location fix = t.isSuccessful() ? t.getResult() : null;
            if (fix != null && !(realOnly && isMocked(fix))) {
                finished[0] = true;
                done.accept(new LatLng(fix.getLatitude(), fix.getLongitude()));
                return;
            }
            fallback.run();
        });
    }

    @SuppressWarnings("deprecation")
    private static boolean isMocked(Location l) { return Build.VERSION.SDK_INT >= 31 ? l.isMock() : l.isFromMockProvider(); }

    public void toggleFollow() {
        boolean wasNavigating = navigationView;
        followPosition = !followPosition || wasNavigating;
        navigationView = false;
        changed();
        LatLng pos = SimulationController.state().position;
        if (followPosition && pos != null && view != null) view.centerOn(pos, null);
    }

    public void toggleNavigationView() {
        navigationView = !navigationView;
        followPosition = true;
        changed();
        LatLng pos = SimulationController.state().position;
        if (pos == null || view == null) return;
        lastFixAt = 0;
        if (navigationView) view.track(pos, NAV_ENTER_MS); else view.centerOn(pos, null);
    }

    /** Dragging the map ends tracking, so the centred marker never shows a false position. */
    public void onUserGesture() {
        if (!navigationView) return;
        navigationView = false;
        changed();
    }

    /** Leave the tracking view when a trip ends, however it was stopped. */
    public void onSimulationEnded() {
        if (!navigationView) return;
        navigationView = false;
        changed();
        if (view != null) view.centerOn(camera.center, null);
    }

    /** Called on each simulation tick by the screen. */
    public void onSimulationPosition(LatLng position) {
        if (view == null) return;
        if (navigationView) {
            // Glide for as long as the last gap between fixes, so the camera arrives as the next one does.
            long now = SystemClock.elapsedRealtime();
            long gap = lastFixAt == 0 ? NAV_ENTER_MS : now - lastFixAt;
            lastFixAt = now;
            view.track(position, (int) Math.max(100, Math.min(2000, gap)));
            return;
        }
        if (followPosition) view.centerOn(position, null);
    }

    // endregion

    // region planning

    public void setMode(PlanMode m) {
        mode = m;
        changed();
    }

    public void onMapTap(LatLng location) {
        if (SimulationController.state().isActive()) return;
        if (mode == PlanMode.POINT) setPoint(location, null); else addWaypoint(location, null);
    }

    private void setPoint(LatLng location, String label) {
        point = location;
        pointLabel = label;
        changed();
        int gen = ++reverseGen;
        if (label != null) return;
        reverseName(location, name -> {
            if (gen == reverseGen && location.equals(point)) {
                pointLabel = name;
                changed();
            }
        });
    }

    private void reverseName(LatLng p, Consumer<String> done) {
        AppSettings s = settings.current();
        Bg.run(() -> s.useGoogle() ? geocoding.reverseGoogle(p, s.googleApiKey) : geocoding.reverseOsm(p), (name, e) -> {
            if (name != null) done.accept(name);
        });
    }

    public void clearPoint() {
        reverseGen++;
        point = null;
        pointLabel = null;
        changed();
    }

    private void addWaypoint(LatLng location, String label) {
        if (waypoints.size() >= MAX_WAYPOINTS) {
            message("Up to " + MAX_WAYPOINTS + " stops are supported");
            return;
        }
        long id = nextId++;
        Waypoint wp = new Waypoint(id, location, label, false);
        List<Waypoint> list = new ArrayList<>(waypoints);
        // New stops go before the real location when it is the destination.
        if (myLocationRole == MyLocationRole.END) list.add(list.size() - 1, wp); else list.add(wp);
        waypoints = list;
        scheduleRoute();
        if (label == null) {
            // Name the stop in the background; the row shows coordinates until then.
            reverseName(location, name -> {
                List<Waypoint> named = new ArrayList<>(waypoints);
                for (int i = 0; i < named.size(); i++) if (named.get(i).id == id) named.set(i, named.get(i).withLabel(name));
                waypoints = named;
                changed();
            });
        }
    }

    public void removeWaypoint(long id) {
        List<Waypoint> list = new ArrayList<>(waypoints);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == id) {
                if (list.get(i).isMyLocation) myLocationRole = null;
                list.remove(i);
                break;
            }
        }
        waypoints = list;
        scheduleRoute();
    }

    public void reverseWaypoints() {
        List<Waypoint> list = new ArrayList<>(waypoints);
        Collections.reverse(list);
        waypoints = list;
        if (myLocationRole != null) myLocationRole = myLocationRole == MyLocationRole.START ? MyLocationRole.END : MyLocationRole.START;
        scheduleRoute();
    }

    public void clearWaypoints() {
        routeGen++;
        myLocationGen++;
        Bg.MAIN.removeCallbacks(routeDebounce);
        waypoints = Collections.emptyList();
        myLocationRole = null;
        fetchingMyLocation = false;
        route = null;
        routeLoading = false;
        changed();
    }

    /**
     * Use the real location as the starting point or the destination. It can only be one of them: choosing the other
     * role moves it, choosing the same role again removes it.
     */
    public void toggleMyLocation(MyLocationRole role) {
        if (SimulationController.state().isActive()) return;
        Waypoint existing = null;
        for (Waypoint w : waypoints) if (w.isMyLocation) existing = w;
        if (myLocationRole == role && existing != null) {
            removeWaypoint(existing.id);
            return;
        }
        if (existing != null) {
            placeMyLocation(existing, role);
            return;
        }
        if (waypoints.size() >= MAX_WAYPOINTS) {
            message("Up to " + MAX_WAYPOINTS + " stops are supported");
            return;
        }
        int gen = ++myLocationGen;
        fetchingMyLocation = true;
        changed();
        currentLocation(true, location -> {
            if (gen != myLocationGen) return;
            fetchingMyLocation = false;
            changed();
            if (location == null) {
                message("Couldn't get your real location. Is GPS on?");
                return;
            }
            // Another tap may have added it meanwhile.
            for (Waypoint w : waypoints) if (w.isMyLocation) return;
            placeMyLocation(new Waypoint(nextId++, location, "My location", true), role);
        });
    }

    private void placeMyLocation(Waypoint me, MyLocationRole role) {
        List<Waypoint> list = new ArrayList<>();
        for (Waypoint w : waypoints) if (!w.isMyLocation) list.add(w);
        if (role == MyLocationRole.START) list.add(0, me); else list.add(me);
        waypoints = list;
        myLocationRole = role;
        scheduleRoute();
    }

    public void setTravelMode(TravelMode m) {
        travelMode = m;
        speedKmh = m.defaultSpeedKmh;
        if (SimulationController.state().isActive()) {
            SimulationController.setSpeed(m.defaultSpeedKmh);
            changed();
        } else {
            scheduleRoute();
        }
    }

    public void setSpeed(float kmh) {
        speedKmh = kmh;
        changed();
        if (SimulationController.state().isActive()) SimulationController.setSpeed(kmh);
    }

    public void setFollowRoads(boolean v) {
        followRoads = v;
        scheduleRoute();
    }

    public void setLoopMode(LoopMode m) { loopMode = m; }

    /** The choice used by the next start; also saved for next time. */
    public void setRouteResolution(RouteResolution r) {
        pendingResolution = r;
        settings.setRouteResolution(r);
    }

    private void scheduleRoute() {
        routeGen++;
        Bg.MAIN.removeCallbacks(routeDebounce);
        if (waypoints.size() < 2) {
            route = null;
            routeLoading = false;
            changed();
            return;
        }
        routeLoading = true;
        changed();
        Bg.MAIN.postDelayed(routeDebounce, 350);
    }

    private void computeScheduledRoute() { computeRoute(points(), null); }

    private List<LatLng> points() {
        List<LatLng> p = new ArrayList<>(waypoints.size());
        for (Waypoint w : waypoints) p.add(w.location);
        return p;
    }

    /** Fetch the route again, e.g. after it fell back to straight lines. */
    public void retryRoute() { scheduleRoute(); }

    private interface Call<T> { T run() throws Exception; }

    /** Thrown when routing gave up and fell back to straight lines; carries the user-facing message. */
    private static final class Fallback {
        final RouteResult result;
        final List<String> messages = new ArrayList<>();
        boolean failed;

        Fallback(RouteResult result) { this.result = result; }
    }

    /**
     * Runs call up to ROUTE_TRIES times on the background thread, waiting a little longer after each failure. Network
     * errors and server hiccups are retried; "no route" answers (IllegalStateException) and 4xx (except 429) are not.
     */
    private <T> T withRetries(int gen, Call<T> call) throws Exception {
        for (int attempt = 1; ; attempt++) {
            int a = attempt;
            Bg.MAIN.post(() -> {
                if (gen == routeGen) {
                    routeAttempt = a;
                    changed();
                }
            });
            try {
                return call.run();
            } catch (IllegalStateException e) {
                throw e; // the provider answered, but with no usable route
            } catch (HttpException e) {
                if (e.code >= 400 && e.code < 500 && e.code != 429 || attempt >= ROUTE_TRIES) throw e;
                Log.w(TAG, "Route try " + attempt + " failed: HTTP " + e.code + " " + e.getMessage());
            } catch (Exception e) {
                Log.w(TAG, "Route try " + attempt + " failed: " + e.getClass().getSimpleName() + ": " + e.getMessage());
                if (attempt >= ROUTE_TRIES) throw e;
            }
            Thread.sleep(1000L * attempt);
            if (gen != routeGen) throw new InterruptedException("Superseded");
        }
    }

    private void computeRoute(List<LatLng> pts, Consumer<RouteResult> then) {
        int gen = ++routeGen;
        routeLoading = true;
        changed();
        AppSettings s = settings.current();
        boolean roads = followRoads;
        TravelMode m = travelMode;
        Bg.run(() -> {
            if (!roads) return new Fallback(routing.straight(pts));
            try {
                if (s.useGoogle()) {
                    try {
                        return new Fallback(withRetries(gen, () -> routing.google(pts, m, s.googleApiKey)));
                    } catch (InterruptedException e) {
                        throw e;
                    } catch (Exception e) {
                        Fallback f = new Fallback(withRetries(gen, () -> routing.osrm(pts, m)));
                        f.messages.add("Google Routes failed (" + e.getMessage() + "). Using OSRM.");
                        return f;
                    }
                }
                return new Fallback(withRetries(gen, () -> routing.osrm(pts, m)));
            } catch (InterruptedException e) {
                throw e;
            } catch (Exception e) {
                Log.e(TAG, "Routing failed, using straight lines", e);
                Fallback f = new Fallback(routing.straight(pts));
                f.failed = true;
                f.messages.add("Routing failed (" + (e.getMessage() != null ? e.getMessage() : "network error")
                        + "). Using straight lines; tap Retry to try again.");
                return f;
            }
        }, (f, error) -> {
            if (gen != routeGen || f == null) return;
            for (String msg : f.messages) message(msg);
            route = f.result;
            routeLoading = false;
            routeAttempt = 0;
            routeFailed = f.failed;
            changed();
            if (!SimulationController.state().isActive() && view != null) view.fit(f.result.points);
            if (then != null) then.accept(f.result);
        });
    }

    // endregion

    // region search

    public void onQueryChange(String q) {
        query = q;
        searchGen++;
        Bg.MAIN.removeCallbacks(searchDebounce);
        if (q.trim().isEmpty()) {
            results = Collections.emptyList();
            searching = false;
            changed();
            return;
        }
        LatLng coord = LatLng.parse(q);
        if (coord != null) {
            results = Collections.singletonList(new Place(coord.format(6), "Coordinates", coord));
            searching = false;
            changed();
            return;
        }
        changed();
        if (q.trim().length() >= 3) Bg.MAIN.postDelayed(searchDebounce, 500);
    }

    private void runSearch() {
        int gen = ++searchGen;
        String q = query;
        LatLng near = camera.center;
        searching = true;
        changed();
        AppSettings s = settings.current();
        List<String> notes = new ArrayList<>();
        Bg.run(() -> {
            if (s.useGoogle()) {
                try {
                    return geocoding.searchGoogle(q, s.googleApiKey, near);
                } catch (Exception e) {
                    notes.add("Google search failed (" + e.getMessage() + "). Using OpenStreetMap.");
                }
            }
            return geocoding.searchOsm(q, near);
        }, (list, e) -> {
            if (gen != searchGen) return;
            for (String n : notes) message(n);
            if (e != null) message("Search failed: " + (e.getMessage() != null ? e.getMessage() : "network error"));
            results = list != null ? list : Collections.emptyList();
            searching = false;
            changed();
        });
    }

    public void selectPlace(Place place) {
        searchGen++;
        Bg.MAIN.removeCallbacks(searchDebounce);
        query = "";
        results = Collections.emptyList();
        searching = false;
        changed();
        if (view != null) view.centerOn(place.location, 15.0);
        if (SimulationController.state().isActive()) return;
        boolean coords = "Coordinates".equals(place.subtitle);
        if (mode == PlanMode.POINT) {
            // Raw coordinates get a reverse-geocoded name instead of echoing the numbers.
            setPoint(place.location, coords ? null : place.subtitle.trim().isEmpty() ? place.title : place.title + ", " + place.subtitle);
        } else {
            addWaypoint(place.location, coords ? null : place.title);
        }
    }

    // endregion

    // region simulation

    public void start(Context context) {
        if (mode == PlanMode.POINT) {
            if (point == null) return;
            SimulationController.start(context, new SimulationPlan.Point(point, pointLabel));
            followPosition = true;
            changed();
            if (view != null) view.centerOn(point, 16.0);
            return;
        }
        Bg.MAIN.removeCallbacks(routeDebounce);
        List<LatLng> pts = points();
        if (pts.size() < 2) return;
        Consumer<RouteResult> go = r -> {
            RouteResolution res = pendingResolution != null ? pendingResolution : routeResolution();
            SimulationController.start(context, new SimulationPlan.Route(r.points, speedKmh, loopMode, res.spacingMeters));
            followPosition = true;
            changed();
            if (view != null) view.centerOn(r.points.get(0), 16.0);
        };
        if (route != null && !routeLoading) go.accept(route); else computeRoute(pts, go);
    }

    public void stop(Context context) { SimulationController.stop(context); }

    public void togglePause() { SimulationController.togglePause(); }

    // endregion

    // region tiles

    private void resolveTiles() {
        AppSettings s = settings.current();
        boolean google = s.useGoogle();
        String key = google + "|" + s.googleApiKey + "|" + s.googleMapType + "|" + s.osmStyle + "|" + dark;
        if (key.equals(tileKey)) return;
        tileKey = key;
        int gen = ++tilesGen;
        boolean d = dark;
        if (!google) {
            setTiles(osm(s.osmStyle, d));
            return;
        }
        GoogleMapType type = s.googleMapType;
        String apiKey = s.googleApiKey;
        Bg.run(() -> googleTiles.session(apiKey, type, d), (session, e) -> {
            if (gen != tilesGen) return;
            if (session != null) {
                String name = "google-" + type.name().toLowerCase(java.util.Locale.ROOT) + (d && type == GoogleMapType.ROADMAP ? "-dark" : "");
                setTiles(MapStyles.google(session, apiKey, name, d));
            } else {
                message("Google Maps tiles unavailable (" + (e != null ? e.getMessage() : "") + "). Showing OpenStreetMap.");
                setTiles(osm(s.osmStyle, d));
            }
        });
    }

    private static MapStyleSpec osm(OsmStyle style, boolean dark) {
        switch (style) {
            case STANDARD: return MapStyles.standard(dark);
            case TOPO: return MapStyles.topo(dark);
            default: return MapStyles.clean(dark);
        }
    }

    private void setTiles(MapStyleSpec spec) {
        tiles = spec;
        if (view != null) {
            view.style(spec);
            view.render();
        }
    }

    // endregion
}

package com.github.yohannestz.geoforge.map;

import com.github.yohannestz.geoforge.core.Bg;

import android.content.Context;
import android.widget.FrameLayout;

import com.github.yohannestz.geoforge.core.LatLng;

import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapLibreMapOptions;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.expressions.Expression;
import org.maplibre.android.style.layers.Layer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.Property;
import org.maplibre.android.style.layers.PropertyFactory;
import org.maplibre.android.style.layers.SymbolLayer;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.LineString;
import org.maplibre.geojson.Point;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * MapLibre map. Vector (Clean) and raster (Standard, Topo, Google) styles share one renderer; the route and markers are
 * GeoJSON layers drawn on top of whichever style is loaded. Each overlay has its own setter, so a simulation tick only
 * touches the position marker and the travelled line, never the route or the markers.
 */
public final class GeoMap extends FrameLayout {
    private static final String SRC_ROUTE = "gf-route", SRC_TRAVELED = "gf-traveled", SRC_MARKERS = "gf-markers",
            SRC_POSITION = "gf-position", LAYER_POSITION = "gf-position", LAYER_CASING = "gf-route-casing",
            LAYER_ROUTE = "gf-route-line", LAYER_TRAVELED = "gf-traveled-line", LAYER_MARKERS = "gf-markers",
            PROP_ICON = "icon", PROP_ANCHOR = "anchor", PROP_Z = "z", PROP_BEARING = "bearing";
    private static final double TRACK_ZOOM = 17.0;

    public interface TapListener { void onTap(LatLng p); }

    private final MapView view;
    private final MarkerIcons icons;
    private MapLibreMap map;
    private Style loaded;
    private String styleId;
    private MapStyleSpec pendingStyle;
    private Runnable pendingCamera;
    private int bottomInset;

    private TapListener onTap = p -> {};
    private Consumer<CameraPos> onCameraIdle = c -> {};
    private Runnable onUserGesture = () -> {};

    // What is drawn. Kept so a style change can redraw everything.
    private int ink, inner, accent, routeColor, casing, traveledColor;
    private boolean colorsSet;
    private LatLng point;
    private List<LatLng> waypoints = Collections.emptyList(), route = Collections.emptyList(), traveled = Collections.emptyList();
    private boolean loneIsDestination, positionAtCenter;
    private LatLng position;
    private Float bearing;

    public GeoMap(Context c, CameraPos initial) {
        super(c);
        icons = new MarkerIcons(c);
        MapLibreMapOptions options = MapLibreMapOptions.createFromAttributes(c)
                .camera(new CameraPosition.Builder().target(ml(initial.center)).zoom(initial.zoom).build())
                .minZoomPreference(2.0)
                .maxZoomPreference(20.0)
                .logoEnabled(false)
                .attributionEnabled(false)
                .compassEnabled(false);
        view = new MapView(c, options);
        view.onCreate(null);
        addView(view, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        // A style that fails (e.g. a network hiccup on first launch) is retried.
        view.addOnDidFailLoadingMapListener(e -> postDelayed(this::retryStyle, 1500));
        view.getMapAsync(this::onMap);
    }

    private void onMap(MapLibreMap m) {
        m.getUiSettings().setLogoEnabled(false);
        m.getUiSettings().setAttributionEnabled(false);
        m.getUiSettings().setCompassEnabled(false);
        m.getUiSettings().setRotateGesturesEnabled(false);
        m.getUiSettings().setTiltGesturesEnabled(false);
        m.addOnCameraIdleListener(() -> {
            CameraPos c = camera();
            if (c != null) onCameraIdle.accept(c);
        });
        // Keeps the tracked marker on the camera centre during every animation frame.
        m.addOnCameraMoveListener(() -> { if (positionAtCenter) drawPosition(); });
        m.addOnCameraMoveStartedListener(reason -> {
            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) onUserGesture.run();
        });
        m.addOnMapClickListener(p -> {
            onTap.onTap(new LatLng(p.getLatitude(), p.getLongitude()));
            return true;
        });
        map = m;
        if (pendingStyle != null) applyStyle(pendingStyle);
        if (pendingCamera != null) {
            pendingCamera.run();
            pendingCamera = null;
        }
    }

    // region lifecycle

    public void onStart() { view.onStart(); }
    public void onResume() { view.onResume(); }
    public void onPause() { view.onPause(); }
    public void onStop() { view.onStop(); }
    public void onDestroy() { view.onDestroy(); }
    public void onLowMemory() { view.onLowMemory(); }

    // endregion

    public void setOnTap(TapListener l) { onTap = l; }
    public void setOnCameraIdle(Consumer<CameraPos> l) { onCameraIdle = l; }
    public void setOnUserGesture(Runnable l) { onUserGesture = l; }

    /** Height in px of UI covering the bottom of the map; the camera centre is lifted above it. */
    public void setBottomInset(int px) { bottomInset = px; }

    public CameraPos camera() {
        if (map == null) return null;
        CameraPosition c = map.getCameraPosition();
        return c.target == null ? null : new CameraPos(new LatLng(c.target.getLatitude(), c.target.getLongitude()), c.zoom);
    }

    // region style

    public void setStyle(MapStyleSpec spec) {
        if (spec == null) return;
        pendingStyle = spec;
        if (map != null && !spec.id.equals(styleId)) applyStyle(spec);
    }

    private void retryStyle() {
        if (pendingStyle == null || map == null) return;
        styleId = null;
        applyStyle(pendingStyle);
    }

    private void applyStyle(MapStyleSpec spec) {
        styleId = spec.id;
        loaded = null;
        Style.Builder b = spec.uri != null ? new Style.Builder().fromUri(spec.uri) : new Style.Builder().fromJson(spec.json);
        map.setStyle(b, style -> {
            if (!spec.id.equals(styleId)) return;
            install(style);
            loaded = style;
            drawColors();
            drawLines();
            drawMarkers();
            drawPosition();
            // Let the new style draw a frame before anyone waiting for it looks.
            if (styleReady != null) {
                Runnable r = styleReady;
                styleReady = null;
                Bg.MAIN.postDelayed(r, 120);
            }
        });
    }

    private Runnable styleReady;

    /** Runs once the next style finishes loading (or at once if none is loading). */
    public void onStyleReady(Runnable r) {
        if (map == null || loaded != null && (pendingStyle == null || pendingStyle.id.equals(styleId))) {
            Bg.MAIN.post(r);
            return;
        }
        styleReady = r;
    }

    /** Forgets a waiting onStyleReady callback. */
    public void cancelStyleReady() { styleReady = null; }

    private static LineLayer line(String id, String source, float width) {
        return new LineLayer(id, source).withProperties(
                PropertyFactory.lineWidth(width),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND));
    }

    private void install(Style style) {
        style.addSource(new GeoJsonSource(SRC_ROUTE));
        style.addSource(new GeoJsonSource(SRC_TRAVELED));
        style.addSource(new GeoJsonSource(SRC_MARKERS));
        style.addSource(new GeoJsonSource(SRC_POSITION));
        style.addLayer(line(LAYER_CASING, SRC_ROUTE, 9f));
        style.addLayer(line(LAYER_ROUTE, SRC_ROUTE, 5f));
        style.addLayer(line(LAYER_TRAVELED, SRC_TRAVELED, 5f));
        style.addLayer(new SymbolLayer(LAYER_MARKERS, SRC_MARKERS).withProperties(
                PropertyFactory.iconImage(Expression.get(PROP_ICON)),
                PropertyFactory.iconAnchor(Expression.get(PROP_ANCHOR)),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
                PropertyFactory.symbolSortKey(Expression.get(PROP_Z))));
        // Its own source and layer: it changes every tick (or every frame while tracking). One bitmap, rotated by the map.
        style.addLayer(new SymbolLayer(LAYER_POSITION, SRC_POSITION).withProperties(
                PropertyFactory.iconImage(Expression.get(PROP_ICON)),
                PropertyFactory.iconAnchor(Property.ICON_ANCHOR_CENTER),
                PropertyFactory.iconRotate(Expression.get(PROP_BEARING)),
                PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true)));
    }

    // endregion

    // region content

    public void setColors(int ink, int inner, int accent, int route, int casing, int traveled) {
        if (colorsSet && this.ink == ink && this.inner == inner && this.accent == accent && routeColor == route
                && this.casing == casing && traveledColor == traveled) return;
        this.ink = ink;
        this.inner = inner;
        this.accent = accent;
        routeColor = route;
        this.casing = casing;
        traveledColor = traveled;
        colorsSet = true;
        drawColors();
        drawMarkers();
        drawPosition();
    }

    /** The planned pin (teleport) and the route's stops. A lone stop can be drawn as the destination. */
    public void setMarkers(LatLng point, List<LatLng> waypoints, boolean loneIsDestination) {
        this.point = point;
        this.waypoints = waypoints;
        this.loneIsDestination = loneIsDestination;
        drawMarkers();
    }

    public void setRoute(List<LatLng> route) {
        if (route == this.route) return;
        this.route = route;
        drawLine(SRC_ROUTE, route);
    }

    public void setTraveled(List<LatLng> traveled) {
        this.traveled = traveled;
        drawLine(SRC_TRAVELED, traveled);
    }

    /** The simulated position; null hides it. A non-null bearing shows a heading arrow. */
    public void setPosition(LatLng position, Float bearing) {
        this.position = position;
        this.bearing = bearing;
        drawPosition();
    }

    /**
     * Draw the position marker at the camera's centre instead of at the position, updated every frame, so it stays exactly
     * centred while the camera glides along during tracking.
     */
    public void setPositionAtCenter(boolean on) {
        if (positionAtCenter == on) return;
        positionAtCenter = on;
        drawPosition();
    }

    private void drawColors() {
        if (loaded == null || !colorsSet) return;
        setLineColor(LAYER_CASING, casing);
        setLineColor(LAYER_ROUTE, routeColor);
        setLineColor(LAYER_TRAVELED, traveledColor);
    }

    private void setLineColor(String layer, int color) {
        Layer l = loaded.getLayer(layer);
        if (l != null) l.setProperties(PropertyFactory.lineColor(color));
    }

    private void drawLines() {
        drawLine(SRC_ROUTE, route);
        drawLine(SRC_TRAVELED, traveled);
    }

    private void drawLine(String source, List<LatLng> points) {
        if (loaded == null) return;
        GeoJsonSource s = loaded.getSourceAs(source);
        if (s == null) return;
        if (points.size() < 2) {
            s.setGeoJson(FeatureCollection.fromFeatures(new ArrayList<>()));
            return;
        }
        List<Point> pts = new ArrayList<>(points.size());
        for (LatLng p : points) pts.add(Point.fromLngLat(p.longitude, p.latitude));
        s.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(pts)));
    }

    private void drawMarkers() {
        if (loaded == null || !colorsSet) return;
        List<Feature> features = new ArrayList<>(waypoints.size() + 1);
        int last = waypoints.size() - 1;
        for (int i = 0; i <= last; i++) {
            MarkerIcons.Icon icon = i == last && (last > 0 || loneIsDestination) ? icons.destination(ink, inner)
                    : i == 0 ? icons.start(ink, inner) : icons.badge(ink, String.valueOf(i));
            features.add(marker(waypoints.get(i), icon, Property.ICON_ANCHOR_CENTER, i));
        }
        if (point != null) features.add(marker(point, icons.pin(ink), Property.ICON_ANCHOR_BOTTOM, 100));
        GeoJsonSource s = loaded.getSourceAs(SRC_MARKERS);
        if (s != null) s.setGeoJson(FeatureCollection.fromFeatures(features));
    }

    private Feature marker(LatLng at, MarkerIcons.Icon icon, String anchor, int z) {
        if (loaded.getImage(icon.name) == null) loaded.addImage(icon.name, icon.bitmap);
        Feature f = Feature.fromGeometry(Point.fromLngLat(at.longitude, at.latitude));
        f.addStringProperty(PROP_ICON, icon.name);
        f.addStringProperty(PROP_ANCHOR, anchor);
        f.addNumberProperty(PROP_Z, z);
        return f;
    }

    private void drawPosition() {
        if (loaded == null || !colorsSet) return;
        GeoJsonSource s = loaded.getSourceAs(SRC_POSITION);
        if (s == null) return;
        LatLng at = position;
        if (positionAtCenter && position != null && map != null && map.getCameraPosition().target != null) {
            org.maplibre.android.geometry.LatLng t = map.getCameraPosition().target;
            at = new LatLng(t.getLatitude(), t.getLongitude());
        }
        if (at == null) {
            s.setGeoJson(FeatureCollection.fromFeatures(new ArrayList<>()));
            return;
        }
        MarkerIcons.Icon icon = icons.position(accent, bearing != null);
        if (loaded.getImage(icon.name) == null) loaded.addImage(icon.name, icon.bitmap);
        Feature f = Feature.fromGeometry(Point.fromLngLat(at.longitude, at.latitude));
        f.addStringProperty(PROP_ICON, icon.name);
        f.addNumberProperty(PROP_BEARING, bearing != null ? bearing : 0f);
        s.setGeoJson(f);
    }

    // endregion

    // region camera

    private void whenReady(Runnable r) {
        if (map != null) r.run(); else pendingCamera = r;
    }

    /** Always north-up and flat. Without a zoom it keeps the current one, capped at 16. */
    public void centerOn(LatLng target, Double zoom) {
        whenReady(() -> {
            CameraPosition cam = new CameraPosition.Builder()
                    .target(ml(target))
                    .zoom(zoom != null ? zoom : Math.min(16.0, map.getCameraPosition().zoom))
                    .bearing(0.0)
                    .tilt(0.0)
                    .padding(0.0, 0.0, 0.0, bottomInset)
                    .build();
            map.animateCamera(CameraUpdateFactory.newCameraPosition(cam), zoom != null ? 700 : 450);
        });
    }

    /**
     * Tracking: centre on target at a fixed zoom, north-up and flat, gliding linearly over durationMs (the time between
     * fixes) so consecutive fixes join into one motion.
     */
    public void track(LatLng target, int durationMs) {
        whenReady(() -> {
            CameraPosition cam = new CameraPosition.Builder()
                    .target(ml(target))
                    .zoom(TRACK_ZOOM)
                    .bearing(0.0)
                    .tilt(0.0)
                    .padding(0.0, 0.0, 0.0, bottomInset)
                    .build();
            map.easeCamera(CameraUpdateFactory.newCameraPosition(cam), durationMs, false);
        });
    }

    public void fit(List<LatLng> points) {
        if (points.size() < 2) return;
        whenReady(() -> {
            LatLngBounds.Builder b = new LatLngBounds.Builder();
            for (LatLng p : points) b.include(ml(p));
            float d = getResources().getDisplayMetrics().density;
            int side = (int) (64 * d), top = (int) (110 * d);
            CameraPosition fitted = map.getCameraForLatLngBounds(b.build(), new int[]{side, top, side, bottomInset + side});
            if (fitted == null || fitted.target == null) return;
            CameraPosition cam = new CameraPosition.Builder().target(fitted.target).zoom(fitted.zoom)
                    .padding(0.0, 0.0, 0.0, bottomInset).build();
            map.animateCamera(CameraUpdateFactory.newCameraPosition(cam), 700);
        });
    }

    // endregion

    private static org.maplibre.android.geometry.LatLng ml(LatLng p) {
        return new org.maplibre.android.geometry.LatLng(p.latitude, p.longitude);
    }
}

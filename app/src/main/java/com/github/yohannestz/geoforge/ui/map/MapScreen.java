package com.github.yohannestz.geoforge.ui.map;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.github.yohannestz.geoforge.R;
import com.github.yohannestz.geoforge.core.LatLng;
import com.github.yohannestz.geoforge.core.RoutePath;
import com.github.yohannestz.geoforge.data.settings.Options.ThemeMode;
import com.github.yohannestz.geoforge.data.settings.Settings;
import com.github.yohannestz.geoforge.map.GeoMap;
import com.github.yohannestz.geoforge.map.MapStyleSpec;
import com.github.yohannestz.geoforge.mock.BackgroundAccess;
import com.github.yohannestz.geoforge.mock.SimulationController;
import com.github.yohannestz.geoforge.mock.SimulationPlan;
import com.github.yohannestz.geoforge.mock.SimulationState;
import com.github.yohannestz.geoforge.ui.map.MapController.MyLocationRole;
import com.github.yohannestz.geoforge.ui.map.MapController.PlanMode;
import com.github.yohannestz.geoforge.ui.views.Menu;
import com.github.yohannestz.geoforge.ui.views.Motion;
import com.github.yohannestz.geoforge.ui.views.Overlays;
import com.github.yohannestz.geoforge.ui.views.RoundButton;
import com.github.yohannestz.geoforge.ui.views.Snack;
import com.github.yohannestz.geoforge.ui.views.ThemeReveal;
import com.github.yohannestz.geoforge.ui.views.Ui;

import org.telegram.ui.Components.CubicBezierInterpolator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * The map with the planner or trip sheet. The map view is created once; the chrome around it (buttons, sheet) is
 * rebuilt when the theme changes. Simulation ticks update only the trip panel and the map's position overlays.
 */
public final class MapScreen extends FrameLayout implements MapController.View {
    public interface Host {
        Overlays overlays();
        void openSettings();
        void requestPermissions();
    }

    private final Activity act;
    private final Host host;
    private final MapController vm;
    private final GeoMap map;
    private final Consumer<SimulationState> simListener = this::onSim;

    // Chrome, rebuilt on theme change
    private FrameLayout chrome;
    private RoundButton themeButton, track, follow, myLocation;
    private View banner;
    private TextView bannerText, bannerAction, attribution;
    private LinearLayout bottom;
    private Sheet sheet;
    private PlannerPanel planner;
    private TripPanel trip;
    private Snack snack;
    private boolean tripShown;

    private int topInset, bottomInset, imeInset;
    private boolean imeChanged;
    private int lastBottomTop = -1;
    private Runnable backgroundRefresh;
    private SimulationState lastSim = SimulationState.IDLE;

    public MapScreen(Activity act, Host host) {
        super(act);
        this.act = act;
        this.host = host;
        vm = MapController.get(act);
        setClipChildren(false);
        map = new GeoMap(act, vm.camera);
        addView(map, new LayoutParams(Ui.MATCH, Ui.MATCH));
        map.setOnTap(vm::onMapTap);
        map.setOnCameraIdle(vm::saveCamera);
        map.setOnUserGesture(vm::onUserGesture);
        buildChrome();
        vm.attach(this);
        SimulationController.listen(simListener);
    }

    // region lifecycle

    public void onStart() { map.onStart(); }

    public void onResume() {
        map.onResume();
        vm.refreshSetup();
        if (backgroundRefresh != null) backgroundRefresh.run();
    }

    public void onPause() { map.onPause(); }
    public void onStop() { map.onStop(); }
    public void onLowMemory() { map.onLowMemory(); }

    public void onDestroy() {
        CameraSave.save(vm, map);
        SimulationController.unlisten(simListener);
        vm.detach(this);
        map.onDestroy();
    }

    private static final class CameraSave {
        static void save(MapController vm, GeoMap map) {
            if (map.camera() != null) vm.saveCamera(map.camera());
        }
    }

    public void setInsets(int top, int bottom, int ime) {
        imeChanged = ime != imeInset;
        topInset = top;
        bottomInset = bottom;
        imeInset = ime;
        applyInsets();
    }

    private void applyInsets() {
        if (chrome == null) return;
        View topBox = chrome.getChildAt(0);
        topBox.setPadding(Ui.dp(16), topInset + Ui.dp(8), Ui.dp(16), Ui.dp(8));
        bottom.setPadding(0, 0, 0, imeInset > 0 ? Math.max(0, imeInset - bottomInset) : 0);
        sheet.setNavInset(bottomInset);
    }

    // endregion

    /** Fades the buttons and sheet over the map in or out, for screens that show the bare map behind them. */
    public void setChromeShown(boolean shown) {
        chromeHidden = !shown;
        chrome.animate().cancel();
        chrome.animate().alpha(shown ? 1 : 0).setDuration(Motion.rich() ? 250 : 0)
                .withEndAction(() -> chrome.setVisibility(chromeHidden ? INVISIBLE : VISIBLE)).start();
        if (shown) chrome.setVisibility(VISIBLE);
    }

    private boolean chromeHidden;

    /** Runs once the map's style for the current theme has loaded. */
    public void onMapStyleReady(Runnable r) { map.onStyleReady(r); }

    /** Called after the theme colours change: rebuilds everything but the map. */
    public void rebuild() {
        removeView(chrome);
        buildChrome();
        if (chromeHidden) {
            chrome.setAlpha(0);
            chrome.setVisibility(INVISIBLE);
        }
        tripShown = false;
        render();
        onSim(SimulationController.state());
    }

    private void buildChrome() {
        Context c = getContext();
        chrome = new FrameLayout(c);
        chrome.setClipChildren(false);
        addView(chrome, new LayoutParams(Ui.MATCH, Ui.MATCH));

        // Top: menu and theme buttons, setup banner
        LinearLayout topBox = Ui.column(c);
        topBox.setClipChildren(false);
        topBox.setClipToPadding(false);
        LinearLayout topRow = Ui.row(c);
        topRow.setClipChildren(false);
        topRow.addView(new RoundButton(c, R.drawable.ic_menu, "Settings", v -> host.openSettings()), Ui.lp(48, 48));
        topRow.addView(Ui.space(c), Ui.lp(0, 1, 1, 0, 0, 0, 0));
        themeButton = new RoundButton(c, R.drawable.ic_brightness_auto, "Theme", v -> openThemeMenu());
        topRow.addView(themeButton, Ui.lp(48, 48));
        topBox.addView(topRow, Ui.wide(0));
        banner = buildBanner(c);
        banner.setVisibility(GONE);
        topBox.addView(banner, Ui.wide(12));
        chrome.addView(topBox, new LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.TOP));

        // Bottom: snackbar, attribution and map buttons, sheet
        bottom = Ui.column(c);
        bottom.setClipChildren(false);
        snack = new Snack(c);
        bottom.addView(snack, Ui.wide(0));
        LinearLayout controls = Ui.row(c);
        controls.setGravity(Gravity.BOTTOM);
        controls.setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(16), Ui.dp(12));
        controls.setClipChildren(false);
        controls.setClipToPadding(false);
        attribution = Ui.text(c, "", 10, Ui.alpha(Ui.onSurface, 0.75f), Ui.SEMIBOLD);
        attribution.setSingleLine(true);
        attribution.setBackground(Ui.round(Ui.alpha(Ui.surface, 0.7f), 6));
        attribution.setPadding(Ui.dp(6), Ui.dp(2), Ui.dp(6), Ui.dp(2));
        FrameLayout attrBox = new FrameLayout(c);
        attrBox.addView(attribution, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM | Gravity.START));
        controls.addView(attrBox, Ui.lp(0, Ui.WRAP, 1, 0, 0, 0, 0));
        LinearLayout buttons = Ui.column(c);
        buttons.setGravity(Gravity.END);
        buttons.setClipChildren(false);
        buttons.setClipToPadding(false);
        track = new RoundButton(c, R.drawable.ic_center_focus_strong, "Track position", v -> vm.toggleNavigationView());
        track.setVisibility(GONE);
        buttons.addView(track, Ui.lp(48, 48, 0, 0, 0, 0, 12));
        follow = new RoundButton(c, R.drawable.ic_navigation, "Follow position", v -> vm.toggleFollow());
        follow.setVisibility(GONE);
        buttons.addView(follow, Ui.lp(48, 48, 0, 0, 0, 0, 12));
        myLocation = new RoundButton(c, R.drawable.ic_my_location, "My location", v -> vm.centerOnUser(false));
        buttons.addView(myLocation, Ui.lp(48, 48));
        controls.addView(buttons);
        bottom.addView(controls, Ui.wide(0));

        sheet = new Sheet(c);
        planner = new PlannerPanel(c, vm, this::onStartPressed);
        trip = new TripPanel(c, vm);
        sheet.content.addView(planner);
        bottom.addView(sheet, Ui.wide(0));
        chrome.addView(bottom, new LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM));

        // The sheet's height decides where the camera centres; height changes slide instead of jumping.
        bottom.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            map.setBottomInset(sheet.getHeight());
            if (lastBottomTop >= 0 && t != lastBottomTop && !imeChanged && Motion.rich() && ot == lastBottomTop) {
                bottom.setTranslationY(bottom.getTranslationY() + (lastBottomTop - t));
                // A layout pass at the end: the window's opaque region (kept for the map's SurfaceView) is only
                // recomputed on layout, and a stale one cuts off the bottom of the sheet.
                bottom.animate().translationY(0).setDuration(240).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                        .withEndAction(bottom::requestLayout).start();
            }
            imeChanged = false;
            lastBottomTop = t;
        });
        lastBottomTop = -1;
        applyInsets();
        map.setColors(Ui.onSurface, Ui.surface, Ui.accent, Ui.mapRoute, Ui.mapCasing, Ui.muted);
    }

    private View buildBanner(Context c) {
        LinearLayout b = Ui.row(c);
        b.setBackground(Ui.round(Ui.surface, 16));
        b.setElevation(Ui.dp(6));
        b.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(8), Ui.dp(8));
        b.addView(Ui.icon(c, R.drawable.ic_warning_amber, Ui.destination, 24));
        bannerText = Ui.subtitle2(c, "");
        b.addView(bannerText, Ui.lp(0, Ui.WRAP, 1, 12, 0, 8, 0));
        bannerAction = Ui.text(c, "", 16, Ui.onSurface, Ui.BOLD);
        bannerAction.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        bannerAction.setBackground(Ui.ripple(Ui.round(Color.TRANSPARENT, 8), 8));
        bannerAction.setOnClickListener(v -> {
            if (!vm.hasLocationPermission) host.requestPermissions(); else MapDialogs.mockSetup(getContext(), host.overlays());
        });
        b.addView(bannerAction);
        return b;
    }

    private void openThemeMenu() {
        ThemeMode current = Settings.get(getContext()).current().themeMode;
        Menu m = new Menu(getContext(), host.overlays(), topInset + Ui.dp(8 + 48), Ui.dp(16));
        for (ThemeMode mode : ThemeMode.values()) {
            m.item(themeIcon(mode), themeLabel(mode), mode == current, () -> {
                // Let the menu fade out first so the picture of the old theme doesn't include it.
                ThemeReveal.from(themeButton);
                postDelayed(() -> Settings.get(getContext()).setThemeMode(mode), 140);
            });
        }
        m.show();
    }

    static int themeIcon(ThemeMode m) {
        return m == ThemeMode.LIGHT ? R.drawable.ic_light_mode : m == ThemeMode.DARK ? R.drawable.ic_dark_mode : R.drawable.ic_brightness_auto;
    }

    static String themeLabel(ThemeMode m) { return m == ThemeMode.LIGHT ? "Light" : m == ThemeMode.DARK ? "Dark" : "System"; }

    // region start flow

    private void onStartPressed() {
        if (vm.mode == PlanMode.ROUTE) {
            MapDialogs.loopMode(getContext(), host.overlays(), vm.loopMode, vm.routeResolution(), (mode, res) -> {
                vm.setLoopMode(mode);
                vm.setRouteResolution(res);
                startWithChecks();
            });
        } else {
            startWithChecks();
        }
    }

    private void startWithChecks() {
        Context c = getContext();
        if (!vm.hasLocationPermission) {
            host.requestPermissions();
        } else if (!vm.isMockApp) {
            MapDialogs.mockSetup(c, host.overlays());
        } else if (!Settings.get(c).current().askedBackground
                && (!BackgroundAccess.isIgnoringBatteryOptimizations(c) || !BackgroundAccess.canDrawOverlays(c))) {
            backgroundRefresh = MapDialogs.background(c, host.overlays(), () -> {
                backgroundRefresh = null;
                Settings.get(c).setAskedBackground();
                vm.start(act);
            });
        } else {
            vm.start(act);
        }
    }

    // endregion

    // region MapController.View

    @Override
    public void render() {
        ThemeMode mode = Settings.get(getContext()).current().themeMode;
        themeButton.setIcon(themeIcon(mode));
        themeButton.setContentDescription("Theme: " + themeLabel(mode));
        boolean ready = vm.setupReady();
        if (ready != (banner.getVisibility() == GONE)) banner.setVisibility(ready ? GONE : VISIBLE);
        if (!ready) {
            bannerText.setText(!vm.hasLocationPermission ? "Location permission is needed" : "Set GeoForge as your mock location app");
            bannerAction.setText(!vm.hasLocationPermission ? "Allow" : "Set up");
        }
        String attr = vm.tiles != null ? vm.tiles.attribution : "";
        attribution.setVisibility(attr.isEmpty() ? INVISIBLE : VISIBLE);
        if (!attr.contentEquals(attribution.getText())) attribution.setText(attr);
        myLocation.setBusy(vm.locating);
        SimulationState sim = SimulationController.state();
        updateButtons(sim);
        if (!sim.isActive()) {
            planner.render();
            drawPlan();
        } else {
            map.setPositionAtCenter(vm.navigationView);
        }
    }

    @Override public void message(String text) { snack.show(text); }
    @Override public void centerOn(LatLng target, Double zoom) { map.centerOn(target, zoom); }
    @Override public void track(LatLng target, int durationMs) { map.track(target, durationMs); }
    @Override public void fit(List<LatLng> points) { map.fit(points); }
    @Override public void style(MapStyleSpec spec) { map.setStyle(spec); }

    // endregion

    private void updateButtons(SimulationState sim) {
        boolean route = sim.isActive() && sim.plan instanceof SimulationPlan.Route;
        track.show(route);
        track.setActive(vm.navigationView);
        track.setContentDescription(vm.navigationView ? "Stop tracking" : "Track position");
        follow.show(sim.isActive());
        follow.setActive(vm.followPosition && !vm.navigationView);
        follow.setContentDescription(vm.followPosition ? "Stop following" : "Follow position");
    }

    /** Draws the plan (no trip running): the teleport pin, or the stops and fetched route. */
    private void drawPlan() {
        map.setPositionAtCenter(false);
        map.setPosition(null, null);
        map.setTraveled(Collections.emptyList());
        if (vm.mode == PlanMode.POINT) {
            map.setMarkers(vm.point, Collections.emptyList(), false);
            map.setRoute(Collections.emptyList());
        } else {
            List<LatLng> pts = new ArrayList<>(vm.waypoints.size());
            for (Waypoint w : vm.waypoints) pts.add(w.location);
            map.setMarkers(null, pts, vm.myLocationRole == MyLocationRole.END);
            map.setRoute(vm.route != null ? vm.route.points : Collections.emptyList());
        }
    }

    private void onSim(SimulationState sim) {
        SimulationState prev = lastSim;
        lastSim = sim;
        if (sim.isActive() != tripShown) swapPanel(sim.isActive());
        if (!sim.isActive()) {
            if (prev.isActive()) {
                vm.onSimulationEnded();
                render();
            }
            return;
        }
        trip.render(sim);
        updateButtons(sim);
        SimulationPlan plan = sim.plan;
        if (plan instanceof SimulationPlan.Route) {
            List<LatLng> pts = ((SimulationPlan.Route) plan).points;
            if (prev.plan != plan) map.setMarkers(null, endpoints(pts), false);
            RoutePath path = vm.routePathFor(pts);
            RoutePath.Split split = path.splitAt(sim.traveledMeters);
            // Heading back on a Reverse loop, the part still to drive is the first half.
            map.setRoute(sim.reversing ? split.before : split.after);
            map.setTraveled(sim.reversing ? split.after : split.before);
            map.setPositionAtCenter(vm.navigationView);
            map.setPosition(sim.position, sim.bearing);
        } else if (plan instanceof SimulationPlan.Point) {
            if (prev.plan != plan) {
                map.setMarkers(null, Collections.emptyList(), false);
                map.setRoute(Collections.emptyList());
                map.setTraveled(Collections.emptyList());
            }
            map.setPositionAtCenter(false);
            map.setPosition(sim.position != null ? sim.position : ((SimulationPlan.Point) plan).position, null);
        }
        if (sim.position != null && (prev.position == null || !prev.position.equals(sim.position))) vm.onSimulationPosition(sim.position);
    }

    private static List<LatLng> endpoints(List<LatLng> pts) {
        List<LatLng> e = new ArrayList<>(2);
        e.add(pts.get(0));
        e.add(pts.get(pts.size() - 1));
        return e;
    }

    /** Planner and trip panels swap with a short fade and rise. */
    private void swapPanel(boolean toTrip) {
        tripShown = toTrip;
        View in = toTrip ? trip : planner;
        sheet.content.removeAllViews();
        sheet.content.addView(in);
        sheet.scrollToTop();
        if (Motion.rich()) {
            in.setAlpha(0);
            in.setTranslationY(Ui.dp(24));
            in.animate().alpha(1).translationY(0).setDuration(260).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
        }
    }

    /**
     * The bottom sheet: rounded top, drag handle, scrolling content capped at 55% of the screen. Its background also
     * fills below its bounds, so sliding to a new height never shows the map underneath.
     */
    private static final class Sheet extends LinearLayout {
        final FrameLayout content;
        private final ScrollView scroll;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape = new Path();
        private final RectF rect = new RectF();
        private int navInset;

        Sheet(Context c) {
            super(c);
            setOrientation(VERTICAL);
            setWillNotDraw(false);
            setElevation(Ui.dp(16));
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View v, Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight() + Ui.dp(24), Ui.dp(24));
                }
            });
            View handle = new View(c);
            handle.setBackground(Ui.round(Ui.fillStrong, 2));
            LinearLayout.LayoutParams hp = Ui.lp(40, 4, 0, 0, 10, 0, 0);
            hp.gravity = Gravity.CENTER_HORIZONTAL;
            addView(handle, hp);
            scroll = new ScrollView(c) {
                @Override
                protected void onMeasure(int w, int h) {
                    int max = (int) (getResources().getDisplayMetrics().heightPixels * 0.55f);
                    super.onMeasure(w, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST));
                }
            };
            scroll.setOverScrollMode(OVER_SCROLL_NEVER);
            scroll.setVerticalScrollBarEnabled(false);
            content = new FrameLayout(c);
            content.setPadding(Ui.dp(20), Ui.dp(14), Ui.dp(20), Ui.dp(16));
            scroll.addView(content, new ScrollView.LayoutParams(Ui.MATCH, Ui.WRAP));
            addView(scroll, new LayoutParams(Ui.MATCH, Ui.WRAP));
        }

        void setNavInset(int px) {
            navInset = px;
            setPadding(0, 0, 0, px);
        }

        void scrollToTop() { scroll.scrollTo(0, 0); }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            float r = Ui.dp(24), extra = getResources().getDisplayMetrics().heightPixels;
            shape.rewind();
            rect.set(0, 0, w, h + extra);
            shape.addRoundRect(rect, new float[]{r, r, r, r, 0, 0, 0, 0}, Path.Direction.CW);
        }

        @Override
        protected void onDraw(Canvas c) {
            paint.setColor(Ui.surface);
            c.drawPath(shape, paint);
        }
    }

    @SuppressWarnings("unused")
    private static void unused(ViewGroup g) {}
}

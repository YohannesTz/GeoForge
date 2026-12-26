package com.github.yohannestz.geoforge.ui.map;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.github.yohannestz.geoforge.R;
import com.github.yohannestz.geoforge.core.Format;
import com.github.yohannestz.geoforge.core.LatLng;
import com.github.yohannestz.geoforge.data.routing.TravelMode;
import com.github.yohannestz.geoforge.data.search.Place;
import com.github.yohannestz.geoforge.ui.map.MapController.MyLocationRole;
import com.github.yohannestz.geoforge.ui.map.MapController.PlanMode;
import com.github.yohannestz.geoforge.ui.views.Button;
import com.github.yohannestz.geoforge.ui.views.Parts;
import com.github.yohannestz.geoforge.ui.views.ProgressLine;
import com.github.yohannestz.geoforge.ui.views.Segments;
import com.github.yohannestz.geoforge.ui.views.Stepper;
import com.github.yohannestz.geoforge.ui.views.Ui;

import java.util.List;

/** Where to go: teleport point or route with stops, travel mode, speed. Built once; render() updates what changed. */
final class PlannerPanel extends LinearLayout {
    private final MapController vm;
    private final Runnable onStart;

    private final TextView title;
    private final Segments tabs;
    private final EditText search;
    private final ImageView searchIcon, clear;
    private final ProgressBar searchSpinner;
    private final LinearLayout resultsBox, body, pointBox, routeBox, stopsBox;
    private final TextView myLocationLabel, routeStatus;
    private final Button asStart, asEnd, followRoads, retry, start;
    private final Parts.Option[] modes = new Parts.Option[TravelMode.values().length];
    private final Stepper speed;
    private final LinearLayout loadingRow, failedRow;
    private final ProgressLine loadingBar;
    private final TextView loadingText, failedText;

    private boolean settingQuery;
    private List<Place> shownResults;
    private boolean shownSearching;
    private LatLng shownPoint;
    private String shownPointLabel;
    private List<Waypoint> shownStops;
    private MyLocationRole shownRole;
    private boolean firstRender = true;

    PlannerPanel(Context c, MapController vm, Runnable onStart) {
        super(c);
        this.vm = vm;
        this.onStart = onStart;
        setOrientation(VERTICAL);

        title = Ui.h5(c, "");
        addView(title);
        tabs = new Segments(c, new String[]{"Teleport", "Route"}, 0, i -> vm.setMode(i == 0 ? PlanMode.POINT : PlanMode.ROUTE));
        addView(tabs, Ui.wide(16));

        // Search field
        LinearLayout field = Ui.row(c);
        field.setBackground(Ui.round(Ui.fill, 12));
        field.setPadding(Ui.dp(16), 0, Ui.dp(4), 0);
        FrameLayout iconBox = new FrameLayout(c);
        searchIcon = Ui.icon(c, R.drawable.ic_search, Ui.onSurface, 22);
        iconBox.addView(searchIcon, new FrameLayout.LayoutParams(Ui.dp(22), Ui.dp(22), Gravity.CENTER));
        searchSpinner = new ProgressBar(c);
        searchSpinner.setIndeterminateTintList(ColorStateList.valueOf(Ui.onSurface));
        searchSpinner.setVisibility(GONE);
        iconBox.addView(searchSpinner, new FrameLayout.LayoutParams(Ui.dp(18), Ui.dp(18), Gravity.CENTER));
        field.addView(iconBox, Ui.lp(22, 22));
        search = new EditText(c);
        search.setBackground(null);
        search.setPadding(0, 0, 0, 0);
        search.setSingleLine(true);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        search.setTypeface(Ui.SEMIBOLD);
        search.setTextColor(Ui.onSurface);
        search.setHintTextColor(Ui.muted);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((v, a, e) -> {
            Ui.hideKeyboard(v);
            v.clearFocus();
            return true;
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable s) { if (!settingQuery) vm.onQueryChange(s.toString()); }
        });
        field.addView(search, Ui.lp(0, Ui.MATCH, 1, 12, 0, 12, 0));
        clear = Ui.iconButton(c, R.drawable.ic_close, Ui.onSurface, 20, "Clear search", v -> {
            vm.onQueryChange("");
            Ui.hideKeyboard(search);
            search.clearFocus();
        });
        field.addView(clear, Ui.lp(48, 48));
        addView(field, Ui.lp(Ui.MATCH, 52, 0, 0, 12, 0, 0));

        resultsBox = Ui.column(c);
        resultsBox.setMinimumHeight(Ui.dp(120));
        resultsBox.setPadding(0, Ui.dp(8), 0, 0);
        addView(resultsBox, Ui.wide(0));

        body = Ui.column(c);
        addView(body, Ui.wide(16));
        pointBox = Ui.column(c);
        body.addView(pointBox, Ui.wide(0));

        // Route planner
        routeBox = Ui.column(c);
        body.addView(routeBox, Ui.wide(0));
        stopsBox = Ui.column(c);
        routeBox.addView(stopsBox, Ui.wide(0));
        LinearLayout meRow = Ui.row(c);
        myLocationLabel = Ui.caption(c, "Use my real location");
        meRow.addView(myLocationLabel, Ui.lp(0, Ui.WRAP, 1, 0, 0, 8, 0));
        asStart = Button.pill(c, "As start", R.drawable.ic_my_location, false, v -> vm.toggleMyLocation(MyLocationRole.START));
        asEnd = Button.pill(c, "As destination", R.drawable.ic_my_location, false, v -> vm.toggleMyLocation(MyLocationRole.END));
        meRow.addView(asStart);
        meRow.addView(asEnd, Ui.lp(Ui.WRAP, Ui.WRAP, 0, 8, 0, 0, 0));
        routeBox.addView(meRow, Ui.wide(14));
        routeBox.addView(Ui.subtitle1(c, "Travel as"), Ui.wide(20));
        int i = 0;
        for (TravelMode m : TravelMode.values()) {
            Parts.Option o = new Parts.Option(c, modeIcon(m), m.label, "", v -> vm.setTravelMode(m));
            modes[i] = o;
            routeBox.addView(o, Ui.wide(i == 0 ? 10 : 8));
            i++;
        }
        LinearLayout speedRow = Ui.row(c);
        LinearLayout speedTexts = Ui.column(c);
        speedTexts.addView(Ui.subtitle1(c, "Speed"));
        speedTexts.addView(Ui.caption(c, "Adjustable while moving"), Ui.wide(2));
        speedRow.addView(speedTexts, Ui.lp(0, Ui.WRAP, 1, 0, 0, 0, 0));
        speed = new Stepper(c, () -> vm.setSpeed(MapController.stepSpeed(vm.speedKmh, false)),
                () -> vm.setSpeed(MapController.stepSpeed(vm.speedKmh, true)));
        speedRow.addView(speed);
        routeBox.addView(speedRow, Ui.wide(16));
        LinearLayout pills = Ui.row(c);
        followRoads = Button.pill(c, "Follow roads", R.drawable.ic_alt_route, true, v -> vm.setFollowRoads(!vm.followRoads));
        pills.addView(followRoads);
        routeBox.addView(pills, Ui.wide(14));

        loadingRow = Ui.row(c);
        loadingBar = new ProgressLine(c, 4);
        loadingBar.setIndeterminate(true);
        loadingRow.addView(loadingBar, Ui.lp(0, Ui.WRAP, 1, 0, 0, 12, 0));
        loadingText = Ui.caption(c, "Finding route…");
        loadingRow.addView(loadingText);
        routeBox.addView(loadingRow, Ui.wide(14));
        failedRow = Ui.row(c);
        failedText = Ui.caption(c, "");
        failedRow.addView(failedText, Ui.lp(0, Ui.WRAP, 1, 0, 0, 8, 0));
        retry = Button.pill(c, "Retry", R.drawable.ic_refresh, false, v -> vm.retryRoute());
        failedRow.addView(retry);
        routeBox.addView(failedRow, Ui.wide(14));
        routeStatus = Ui.caption(c, "");
        routeBox.addView(routeStatus, Ui.wide(14));

        start = Button.primary(c, "Teleport here", R.drawable.ic_play_arrow, v -> onStart.run());
        addView(start, Ui.lp(Ui.MATCH, 56, 0, 0, 20, 0, 0));
    }

    private static int modeIcon(TravelMode m) {
        return m == TravelMode.WALK ? R.drawable.ic_directions_walk : m == TravelMode.CYCLE ? R.drawable.ic_directions_bike
                : R.drawable.ic_directions_car;
    }

    private static void setText(TextView t, String s) { if (!s.contentEquals(t.getText())) t.setText(s); }

    private static void show(View v, boolean on) {
        int vis = on ? VISIBLE : GONE;
        if (v.getVisibility() != vis) v.setVisibility(vis);
    }

    void render() {
        Context c = getContext();
        boolean point = vm.mode == PlanMode.POINT;
        setText(title, point ? "Where do you want to be?" : "Plan your route");
        tabs.select(point ? 0 : 1, !firstRender);
        firstRender = false;
        search.setHint(point ? "Where to?" : !vm.hasStart() ? "Search for a starting point"
                : !vm.hasDestination() ? "Search for a destination" : "Add a stop");
        if (!vm.query.contentEquals(search.getText())) {
            settingQuery = true;
            search.setText(vm.query);
            search.setSelection(vm.query.length());
            settingQuery = false;
        }
        show(searchSpinner, vm.searching);
        searchIcon.setVisibility(vm.searching ? INVISIBLE : VISIBLE);
        show(clear, !vm.query.isEmpty());

        boolean searchingMode = !vm.query.trim().isEmpty();
        show(resultsBox, searchingMode);
        show(body, !searchingMode);
        show(start, !searchingMode);
        if (searchingMode) {
            if (vm.results != shownResults || vm.searching != shownSearching) renderResults(c);
            return;
        }
        shownResults = null;

        show(pointBox, point);
        show(routeBox, !point);
        if (point) {
            if (vm.point != shownPoint || !java.util.Objects.equals(vm.pointLabel, shownPointLabel) || pointBox.getChildCount() == 0) {
                renderPoint(c);
            }
        } else {
            renderRoute(c);
        }
        start.setText(point ? "Teleport here" : "Start route");
        start.setEnabled(vm.canStart());
    }

    private void renderResults(Context c) {
        shownResults = vm.results;
        shownSearching = vm.searching;
        resultsBox.removeAllViews();
        if (vm.results.isEmpty() && !vm.searching) {
            TextView t = Ui.body2(c, "Type at least 3 letters, or paste “lat, lng”");
            t.setTextColor(Ui.muted);
            resultsBox.addView(t, Ui.lp(Ui.MATCH, Ui.WRAP, 0, 0, 16, 0, 16));
        }
        for (int i = 0; i < vm.results.size(); i++) {
            Place p = vm.results.get(i);
            LinearLayout row = Ui.row(c);
            row.setPadding(0, Ui.dp(12), 0, Ui.dp(12));
            row.setBackground(Ui.ripple(Ui.round(Color.TRANSPARENT, 0), 8));
            row.addView(Ui.badgeIcon(c, R.drawable.ic_place, Ui.fill, Ui.onSurface, 40, 20, -1), Ui.lp(40, 40));
            LinearLayout texts = Ui.column(c);
            TextView t = Ui.subtitle1(c, p.title);
            Ui.lines(t, 1);
            texts.addView(t);
            if (!p.subtitle.trim().isEmpty()) {
                TextView s = Ui.body2(c, p.subtitle);
                s.setTextColor(Ui.muted);
                Ui.lines(s, 1);
                texts.addView(s, Ui.wide(2));
            }
            row.addView(texts, Ui.lp(0, Ui.WRAP, 1, 14, 0, 0, 0));
            row.setOnClickListener(v -> {
                Ui.hideKeyboard(search);
                search.clearFocus();
                vm.selectPlace(p);
            });
            resultsBox.addView(row, Ui.wide(0));
            if (i < vm.results.size() - 1) {
                View d = new View(c);
                d.setBackgroundColor(Ui.divider);
                resultsBox.addView(d, Ui.lp(Ui.MATCH, 1, 0, 54, 0, 0, 0));
            }
        }
    }

    private void renderPoint(Context c) {
        shownPoint = vm.point;
        shownPointLabel = vm.pointLabel;
        pointBox.removeAllViews();
        if (vm.point == null) {
            pointBox.addView(Parts.hint(c, "Tap anywhere on the map to drop a pin"), Ui.wide(0));
            return;
        }
        LatLng p = vm.point;
        LinearLayout row = Ui.row(c);
        row.setBackground(Ui.outline(Ui.surface, Ui.divider, 1, 14));
        row.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(4), Ui.dp(12));
        row.addView(Ui.badgeIcon(c, R.drawable.ic_place, Ui.primary, Ui.onPrimary, 40, 20, -1), Ui.lp(40, 40));
        LinearLayout texts = Ui.column(c);
        TextView name = Ui.subtitle1(c, vm.pointLabel != null ? vm.pointLabel : "Dropped pin");
        Ui.lines(name, 2);
        texts.addView(name);
        texts.addView(Ui.mono(c, p.format(6), 12, Ui.muted), Ui.wide(4));
        row.addView(texts, Ui.lp(0, Ui.WRAP, 1, 14, 0, 0, 0));
        row.addView(Ui.iconButton(c, R.drawable.ic_content_copy, Ui.muted, 18, "Copy coordinates",
                v -> Parts.copy(c, "Coordinates", p.format(6))), Ui.lp(48, 48));
        row.addView(Ui.iconButton(c, R.drawable.ic_close, Ui.onSurface, 20, "Clear pin", v -> vm.clearPoint()), Ui.lp(48, 48));
        pointBox.addView(row, Ui.wide(0));
    }

    private void renderRoute(Context c) {
        if (vm.waypoints != shownStops || vm.myLocationRole != shownRole || stopsBox.getChildCount() == 0) renderStops(c);
        setText(myLocationLabel, vm.fetchingMyLocation ? "Finding your location…" : "Use my real location");
        asStart.setPillSelected(vm.myLocationRole == MyLocationRole.START);
        asEnd.setPillSelected(vm.myLocationRole == MyLocationRole.END);
        int i = 0;
        for (TravelMode m : TravelMode.values()) {
            boolean selected = vm.travelMode == m;
            float kmh = selected ? vm.speedKmh : m.defaultSpeedKmh;
            String eta = vm.route != null ? Format.duration(vm.route.distanceMeters / (kmh / 3.6)) : null;
            modes[i++].set(selected, Math.round(kmh) + " km/h", eta);
        }
        speed.setValue(Math.round(vm.speedKmh) + " km/h");
        followRoads.setPillSelected(vm.followRoads);
        show(loadingRow, vm.routeLoading);
        show(failedRow, !vm.routeLoading && vm.route != null && vm.routeFailed);
        show(routeStatus, !vm.routeLoading && vm.route != null && !vm.routeFailed);
        if (vm.routeLoading) setText(loadingText, vm.routeAttempt > 1 ? "Retrying (" + vm.routeAttempt + "/3)…" : "Finding route…");
        if (vm.route != null) {
            setText(failedText, "Couldn't reach the routing service · " + Format.distance(vm.route.distanceMeters) + " straight line");
            setText(routeStatus, Format.distance(vm.route.distanceMeters) + " · via " + vm.route.source);
        }
    }

    private void renderStops(Context c) {
        shownStops = vm.waypoints;
        shownRole = vm.myLocationRole;
        stopsBox.removeAllViews();
        List<Waypoint> stops = vm.waypoints;
        if (stops.isEmpty()) {
            stopsBox.addView(Parts.hint(c, "Search or tap the map to set a starting point, then a destination"), Ui.wide(0));
            return;
        }
        LinearLayout header = Ui.row(c);
        header.addView(Ui.subtitle1(c, "Stops"), Ui.lp(0, Ui.WRAP, 1, 0, 0, 0, 0));
        if (stops.size() >= 2) {
            header.addView(Ui.iconButton(c, R.drawable.ic_swap_vert, Ui.onSurface, 24, "Reverse route", v -> vm.reverseWaypoints()),
                    Ui.lp(48, 48));
        }
        TextView clearAll = Ui.subtitle2(c, "Clear");
        clearAll.setPadding(Ui.dp(10), Ui.dp(8), Ui.dp(10), Ui.dp(8));
        clearAll.setBackground(Ui.ripple(Ui.round(Color.TRANSPARENT, 100), 100));
        clearAll.setOnClickListener(v -> vm.clearWaypoints());
        header.addView(clearAll);
        stopsBox.addView(header, Ui.lp(Ui.MATCH, 48));
        int last = stops.size() - 1;
        for (int i = 0; i <= last; i++) {
            Waypoint wp = stops.get(i);
            // The last row is the destination once there are two points, or when the real location was picked as
            // the destination on its own.
            boolean end = i == last && (last > 0 || vm.myLocationRole == MyLocationRole.END);
            int kind = end ? TimelineMarker.END : i == 0 ? TimelineMarker.START : TimelineMarker.STOP;
            LinearLayout row = Ui.row(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TimelineMarker marker = new TimelineMarker(c, kind, i > 0, i < last);
            row.addView(marker, new LinearLayout.LayoutParams(Ui.dp(24), Ui.MATCH));
            LinearLayout card = Ui.row(c);
            card.setBackground(Ui.round(Ui.fill, 10));
            card.setMinimumHeight(Ui.dp(44));
            card.setPadding(Ui.dp(14), Ui.dp(6), 0, Ui.dp(6));
            LinearLayout texts = Ui.column(c);
            texts.addView(Ui.caption(c, end ? "Destination" : i == 0 ? "Starting point" : "Stop " + i));
            if (wp.label != null) {
                TextView name = Ui.body2(c, wp.label);
                Ui.lines(name, 1);
                texts.addView(name, Ui.wide(2));
                texts.addView(Ui.mono(c, wp.location.format(5), 12, Ui.muted), Ui.wide(2));
            } else {
                texts.addView(Ui.mono(c, wp.location.format(5), 14, Ui.onSurface), Ui.wide(2));
            }
            card.addView(texts, Ui.lp(0, Ui.WRAP, 1, 0, 0, 0, 0));
            long id = wp.id;
            card.addView(Ui.iconButton(c, R.drawable.ic_close, Ui.muted, 18, "Remove", v -> vm.removeWaypoint(id)), Ui.lp(48, 48));
            row.addView(card, Ui.lp(0, Ui.WRAP, 1, 12, 4, 0, 4));
            stopsBox.addView(row, Ui.wide(0));
        }
    }

    /** The timeline column: dotted line in, the marker (dot = start, ring = stop, square = end), dotted line out. */
    private static final class TimelineMarker extends View {
        static final int START = 0, STOP = 1, END = 2;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int kind;
        private final boolean above, below;

        TimelineMarker(Context c, int kind, boolean above, boolean below) {
            super(c);
            this.kind = kind;
            this.above = above;
            this.below = below;
        }

        @Override
        protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, half = Ui.dpf(kind == STOP ? 5 : 7);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.muted);
            if (above) dots(c, cx, 0, cy - half);
            if (below) dots(c, cx, cy + half, getHeight());
            paint.setColor(Ui.onSurface);
            if (kind == START) {
                c.drawCircle(cx, cy, half, paint);
                paint.setColor(Ui.surface);
                c.drawCircle(cx, cy, Ui.dpf(2.5f), paint);
            } else if (kind == END) {
                c.drawRect(cx - half, cy - half, cx + half, cy + half, paint);
                paint.setColor(Ui.surface);
                float s = Ui.dpf(2.5f);
                c.drawRect(cx - s, cy - s, cx + s, cy + s, paint);
            } else {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Ui.dpf(2));
                c.drawCircle(cx, cy, half - Ui.dpf(1), paint);
            }
        }

        /** Three short dashes spread evenly between top and bottom. */
        private void dots(Canvas c, float cx, float top, float bottom) {
            float w = Ui.dpf(1), h = Ui.dpf(3), gap = (bottom - top - 3 * h) / 4;
            for (int i = 0; i < 3; i++) {
                float y = top + gap * (i + 1) + h * i;
                c.drawRect(cx - w, y, cx + w, y + h, paint);
            }
        }
    }
}

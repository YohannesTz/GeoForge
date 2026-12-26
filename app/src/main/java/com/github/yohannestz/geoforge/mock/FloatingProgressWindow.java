package com.github.yohannestz.geoforge.mock;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.widget.FrameLayout;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.github.yohannestz.geoforge.MainActivity;
import com.github.yohannestz.geoforge.R;
import com.github.yohannestz.geoforge.core.Format;
import com.github.yohannestz.geoforge.core.LatLng;
import com.github.yohannestz.geoforge.map.MapStyleSpec;
import com.github.yohannestz.geoforge.map.MapStyles;
import com.github.yohannestz.geoforge.data.settings.Options.ThemeMode;
import com.github.yohannestz.geoforge.ui.views.ProgressLine;
import com.github.yohannestz.geoforge.ui.views.PulseDot;
import com.github.yohannestz.geoforge.ui.views.Ui;

import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.maps.Style;
import org.maplibre.android.snapshotter.MapSnapshotter;

import java.util.List;
import java.util.function.Consumer;

/**
 * A card drawn over other apps ("Display over other apps") that shows the running simulation, so progress is visible
 * while testing a location-tracking app. Nearly full width; a map snapshot around the mocked position fills the top and
 * fades into the card's colour behind the text and buttons. Drag it up or down. Main thread only.
 */
final class FloatingProgressWindow {
    private final Context context;
    private final Runnable onTogglePause, onStop;
    private final WindowManager windowManager;
    private final WindowManager.LayoutParams params;
    private final Consumer<SimulationState> listener = this::render;
    private View view;
    private PulseDot dot;
    private TextView status, title, detail;
    private ProgressLine progress;
    private ImageView pause;
    private boolean dark;
    private ImageView mapImage;
    private MapSnapshotter snapshotter;
    private LatLng shotCenter;
    private long shotAt;
    private boolean shooting;
    private SimulationPlan shotPlan;

    /** Card height, and the share of it the map takes; the dot sits in the middle of the map part. */
    private static final int CARD_DP = 228;
    private static final float MAP_SHARE = 0.66f;
    private static final double ZOOM = 15;
    FloatingProgressWindow(Context context, Runnable onTogglePause, Runnable onStop) {
        this.context = context;
        this.onTogglePause = onTogglePause;
        this.onStop = onStop;
        windowManager = context.getSystemService(WindowManager.class);
        params = new WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 0;
        params.y = Ui.dp(72);
    }

    void show(ThemeMode mode) {
        boolean d = Ui.isDark(context, mode);
        if (view != null && d == dark) return;
        hide();
        if (!BackgroundAccess.canDrawOverlays(context)) return;
        dark = d;
        // The overlay uses the theme's colours; the app applies the same palette when it is in front.
        Ui.apply(d);
        View card = build();
        try {
            windowManager.addView(card, params);
            view = card;
            SimulationController.listen(listener);
        } catch (Exception ignored) {
        }
    }

    void hide() {
        if (view == null) return;
        SimulationController.unlisten(listener);
        if (snapshotter != null) snapshotter.cancel();
        snapshotter = null;
        shooting = false;
        shotCenter = null;
        shotPlan = null;
        try {
            windowManager.removeView(view);
        } catch (Exception ignored) {
        }
        view = null;
    }

    @SuppressLint("ClickableViewAccessibility")
    private View build() {
        Context c = context;
        int cardH = Ui.dp(CARD_DP), mapH = Math.round(cardH * MAP_SHARE);
        FrameLayout card = new FrameLayout(c);
        GradientDrawable bg = Ui.round(Ui.surface, 24);
        card.setBackground(bg);
        card.setClipToOutline(true);
        card.setElevation(Ui.dp(10));

        // The map, with the position dot in its middle, then the fade from the map to the card colour.
        FrameLayout mapBox = new FrameLayout(c);
        mapImage = new ImageView(c);
        mapImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        mapImage.setBackgroundColor(Ui.fill);
        mapBox.addView(mapImage, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        PulseDot marker = new PulseDot(c, 12);
        marker.set(Ui.accent, true);
        mapBox.addView(marker, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.CENTER));
        card.addView(mapBox, new FrameLayout.LayoutParams(Ui.MATCH, mapH, Gravity.TOP));
        View fade = new View(c);
        fade.setBackground(new Fade(Ui.surface, MAP_SHARE));
        card.addView(fade, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // Over the map: the status in a small pill.
        LinearLayout pill = Ui.row(c);
        pill.setBackground(Ui.round(Ui.alpha(Ui.surface, 0.88f), 14));
        pill.setPadding(Ui.dp(10), Ui.dp(5), Ui.dp(12), Ui.dp(5));
        dot = new PulseDot(c, 8);
        pill.addView(dot);
        status = Ui.overline(c, "");
        status.setTextColor(Ui.onSurface);
        pill.addView(status, Ui.lp(Ui.WRAP, Ui.WRAP, 0, 8, 0, 0, 0));
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.TOP | Gravity.START);
        pp.setMargins(Ui.dp(14), Ui.dp(14), 0, 0);
        card.addView(pill, pp);

        // Below: what is happening, the buttons and the progress.
        LinearLayout info = Ui.column(c);
        info.setPadding(Ui.dp(18), 0, Ui.dp(14), Ui.dp(16));
        LinearLayout row = Ui.row(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout texts = Ui.column(c);
        title = Ui.text(c, "", 20, Ui.onSurface, Ui.BOLD);
        Ui.lines(title, 1);
        texts.addView(title);
        detail = Ui.text(c, "", 14, Ui.muted, Ui.SEMIBOLD);
        Ui.lines(detail, 1);
        texts.addView(detail, Ui.wide(2));
        row.addView(texts, Ui.lp(0, Ui.WRAP, 1, 0, 0, 0, 0));
        pause = mini(c, R.drawable.ic_pause, Ui.fill, Ui.onSurface, "Pause", onTogglePause);
        row.addView(pause, Ui.lp(44, 44, 0, 8, 0, 0, 0));
        row.addView(mini(c, R.drawable.ic_close, Ui.error, 0xFFFFFFFF, "Stop", onStop), Ui.lp(44, 44, 0, 10, 0, 0, 0));
        info.addView(row);
        progress = new ProgressLine(c, 4);
        info.addView(progress, Ui.lp(Ui.MATCH, Ui.WRAP, 0, 0, 12, 4, 0));
        card.addView(info, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM));

        LinearLayout frame = new LinearLayout(c);
        frame.setPadding(Ui.dp(12), Ui.dp(12), Ui.dp(12), Ui.dp(16));
        frame.setClipToPadding(false);
        frame.addView(card, new LinearLayout.LayoutParams(Ui.MATCH, cardH));
        int slop = ViewConfiguration.get(c).getScaledTouchSlop();
        float[] down = new float[4];
        boolean[] dragging = {false};
        card.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    down[0] = e.getRawX();
                    down[1] = e.getRawY();
                    down[2] = params.x;
                    down[3] = params.y;
                    dragging[0] = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - down[0], dy = e.getRawY() - down[1];
                    if (!dragging[0] && Math.hypot(dx, dy) > slop) dragging[0] = true;
                    if (dragging[0]) {
                        params.y = Math.max(0, Math.round(down[3] + dy));
                        try {
                            windowManager.updateViewLayout(frame, params);
                        } catch (Exception ignored) {
                        }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!dragging[0]) openApp();
                    return true;
                default:
                    return true;
            }
        });
        return frame;
    }

    private static ImageView mini(Context c, int icon, int bg, int fg, String description, Runnable action) {
        ImageView v = Ui.badgeIcon(c, icon, bg, fg, 36, 20, -1);
        v.setBackground(Ui.rippleCircle(Ui.circle(bg)));
        v.setContentDescription(description);
        v.setOnClickListener(x -> action.run());
        return v;
    }

    private void openApp() {
        context.startActivity(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    private void render(SimulationState s) {
        if (view == null) return;
        boolean route = s.plan instanceof SimulationPlan.Route;
        boolean live = s.status == SimStatus.RUNNING || s.status == SimStatus.STARTING;
        dot.set(live ? Ui.accent : Ui.muted, live);
        status.setText(s.status == SimStatus.PAUSED ? "PAUSED" : s.status == SimStatus.ARRIVED ? "ARRIVED" : "GEOFORGE · LIVE");
        String t;
        if (!route) {
            String label = s.plan instanceof SimulationPlan.Point ? ((SimulationPlan.Point) s.plan).label : null;
            t = label != null ? label : s.position != null ? s.position.format(5) : "Teleported";
        } else {
            t = s.status == SimStatus.ARRIVED ? "You've arrived" : Format.distance(s.remainingMeters()) + " left";
        }
        if (!t.contentEquals(title.getText())) title.setText(t);
        detail.setVisibility(route ? View.VISIBLE : View.GONE);
        progress.setVisibility(route ? View.VISIBLE : View.GONE);
        if (route) {
            String d = Math.round(s.speedKmh) + " km/h · " + Format.duration(s.etaSeconds());
            if (!d.contentEquals(detail.getText())) detail.setText(d);
            progress.setProgress(s.progress());
        }
        boolean canPause = route && s.status != SimStatus.ARRIVED;
        pause.setVisibility(canPause ? View.VISIBLE : View.GONE);
        pause.setImageResource(s.status == SimStatus.PAUSED ? R.drawable.ic_play_arrow : R.drawable.ic_pause);
        pause.setContentDescription(s.status == SimStatus.PAUSED ? "Resume" : "Pause");
        maybeShoot(s);
    }

    /** Renders a new map picture when the position has moved far enough, at most every few seconds. */
    private void maybeShoot(SimulationState s) {
        LatLng p = s.position != null ? s.position
                : s.plan instanceof SimulationPlan.Point ? ((SimulationPlan.Point) s.plan).position : null;
        if (p == null || shooting || mapImage == null || mapImage.getWidth() == 0) return;
        long now = SystemClock.elapsedRealtime();
        boolean moved = shotCenter == null || shotPlan != s.plan || distanceMeters(shotCenter, p) > 15;
        if (!moved || shotCenter != null && shotPlan == s.plan && now - shotAt < 2500) return;
        shooting = true;
        shotCenter = p;
        shotPlan = s.plan;
        shotAt = now;
        List<LatLng> route = s.plan instanceof SimulationPlan.Route ? ((SimulationPlan.Route) s.plan).points : null;
        float density = context.getResources().getDisplayMetrics().density;
        int wDp = Math.round(mapImage.getWidth() / density), hDp = Math.round(mapImage.getHeight() / density);
        MapStyleSpec spec = MapStyles.clean(dark);
        Style.Builder style = spec.uri != null ? new Style.Builder().fromUri(spec.uri) : new Style.Builder().fromJson(spec.json);
        MapSnapshotter.Options o = new MapSnapshotter.Options(wDp, hDp)
                .withStyleBuilder(style)
                .withCameraPosition(new CameraPosition.Builder()
                        .target(new org.maplibre.android.geometry.LatLng(p.latitude, p.longitude)).zoom(ZOOM).build())
                .withPixelRatio(density)
                .withLogo(false)
                .withAttribution(false);
        MapSnapshotter shot = new MapSnapshotter(context, o);
        snapshotter = shot;
        shot.start(snap -> {
            if (snapshotter != shot) return;
            shooting = false;
            Bitmap b = snap.getBitmap().copy(Bitmap.Config.ARGB_8888, true);
            if (route != null) drawRoute(b, route, p, density);
            boolean first = mapImage.getDrawable() == null;
            mapImage.setImageBitmap(b);
            if (first) {
                mapImage.setAlpha(0f);
                mapImage.animate().alpha(1f).setDuration(250).start();
            }
        }, error -> {
            if (snapshotter == shot) shooting = false;
        });
    }

    /** Draws the route over a picture centred on {@code center} at {@link #ZOOM}, by web-mercator projection. */
    private static void drawRoute(Bitmap b, List<LatLng> route, LatLng center, float density) {
        double world = 512 * Math.pow(2, ZOOM) * density;
        double cx = mercX(center.longitude) * world, cy = mercY(center.latitude) * world;
        Path path = new Path();
        for (int i = 0; i < route.size(); i++) {
            LatLng q = route.get(i);
            float x = (float) (mercX(q.longitude) * world - cx + b.getWidth() / 2.0);
            float y = (float) (mercY(q.latitude) * world - cy + b.getHeight() / 2.0);
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        Canvas c = new Canvas(b);
        paint.setColor(Ui.mapCasing);
        paint.setStrokeWidth(7 * density);
        c.drawPath(path, paint);
        paint.setColor(Ui.mapRoute);
        paint.setStrokeWidth(4 * density);
        c.drawPath(path, paint);
    }

    private static double mercX(double lng) { return (lng + 180) / 360; }

    private static double mercY(double lat) {
        double s = Math.sin(Math.toRadians(lat));
        return 0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI);
    }

    private static double distanceMeters(LatLng a, LatLng b) {
        double dLat = Math.toRadians(b.latitude - a.latitude), dLng = Math.toRadians(b.longitude - a.longitude);
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(a.latitude)) * Math.cos(Math.toRadians(b.latitude)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * 6371000 * Math.asin(Math.sqrt(h));
    }

    /** Clear over the map's upper part, then deepening into the card colour, solid where the map ends. */
    private static final class Fade extends Drawable {
        private final Paint paint = new Paint();
        private final int color;
        private final float mapShare;

        Fade(int color, float mapShare) {
            this.color = color;
            this.mapShare = mapShare;
        }

        @Override
        protected void onBoundsChange(android.graphics.Rect r) {
            int[] colors = {Ui.alpha(color, 0f), Ui.alpha(color, 0f), Ui.alpha(color, 0.7f), color};
            float[] stops = {0, mapShare * 0.62f, mapShare * 0.9f, mapShare};
            paint.setShader(new LinearGradient(0, r.top, 0, r.bottom, colors, stops, Shader.TileMode.CLAMP));
        }

        @Override public void draw(Canvas c) { c.drawRect(getBounds(), paint); }
        @Override public void setAlpha(int a) { paint.setAlpha(a); }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { paint.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}

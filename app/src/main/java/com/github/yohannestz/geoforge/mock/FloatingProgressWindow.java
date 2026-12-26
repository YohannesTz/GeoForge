package com.github.yohannestz.geoforge.mock;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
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
import com.github.yohannestz.geoforge.data.settings.Options.ThemeMode;
import com.github.yohannestz.geoforge.ui.views.ProgressLine;
import com.github.yohannestz.geoforge.ui.views.PulseDot;
import com.github.yohannestz.geoforge.ui.views.Ui;

import java.util.function.Consumer;

/**
 * A small draggable card drawn over other apps ("Display over other apps") that shows the running simulation, so
 * progress is visible while testing a location-tracking app. Main thread only.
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

    FloatingProgressWindow(Context context, Runnable onTogglePause, Runnable onStop) {
        this.context = context;
        this.onTogglePause = onTogglePause;
        this.onStop = onStop;
        windowManager = context.getSystemService(WindowManager.class);
        params = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = Ui.dp(12);
        params.y = Ui.dp(120);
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
        try {
            windowManager.removeView(view);
        } catch (Exception ignored) {
        }
        view = null;
    }

    @SuppressLint("ClickableViewAccessibility")
    private View build() {
        Context c = context;
        LinearLayout card = Ui.column(c);
        card.setBackground(Ui.round(Ui.surface, 18));
        card.setElevation(Ui.dp(10));
        card.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(14), Ui.dp(14));
        LinearLayout top = Ui.row(c);
        dot = new PulseDot(c, 8);
        top.addView(dot);
        status = Ui.overline(c, "");
        top.addView(status, Ui.lp(0, Ui.WRAP, 1, 8, 0, 0, 0));
        card.addView(top);
        title = Ui.text(c, "", 16, Ui.onSurface, Ui.BOLD);
        Ui.lines(title, 2);
        card.addView(title, Ui.wide(6));
        detail = Ui.caption(c, "");
        card.addView(detail, Ui.wide(2));
        progress = new ProgressLine(c, 4);
        card.addView(progress, Ui.wide(10));
        LinearLayout buttons = Ui.row(c);
        pause = mini(c, R.drawable.ic_pause, Ui.fill, Ui.onSurface, "Pause", onTogglePause);
        buttons.addView(pause, Ui.lp(36, 36, 0, 0, 0, 8, 0));
        buttons.addView(mini(c, R.drawable.ic_close, Ui.error, 0xFFFFFFFF, "Stop", onStop), Ui.lp(36, 36));
        card.addView(buttons, Ui.wide(12));

        LinearLayout frame = new LinearLayout(c);
        frame.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(16));
        frame.addView(card, new LinearLayout.LayoutParams(Ui.dp(220), Ui.WRAP));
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
                        params.x = Math.max(0, Math.round(down[2] + dx));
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
    }
}

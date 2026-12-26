package com.github.yohannestz.geoforge.ui.map;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.github.yohannestz.geoforge.R;
import com.github.yohannestz.geoforge.data.settings.Options.RouteResolution;
import com.github.yohannestz.geoforge.mock.BackgroundAccess;
import com.github.yohannestz.geoforge.mock.LoopMode;
import com.github.yohannestz.geoforge.ui.views.Button;
import com.github.yohannestz.geoforge.ui.views.Overlays;
import com.github.yohannestz.geoforge.ui.views.Parts;
import com.github.yohannestz.geoforge.ui.views.Popup;
import com.github.yohannestz.geoforge.ui.views.Segments;
import com.github.yohannestz.geoforge.ui.views.Ui;

import java.util.function.BiConsumer;

final class MapDialogs {
    /** Asked on "Start route": what to do at the destination, and how dense the fixes are. */
    static void loopMode(Context c, Overlays host, LoopMode initial, RouteResolution initialResolution,
                         BiConsumer<LoopMode, RouteResolution> onPlay) {
        Popup p = new Popup(c, host, "Start route", 24);
        LoopMode[] selected = {initial};
        RouteResolution[] resolution = {initialResolution};
        p.body.addView(Ui.subtitle1(c, "At the destination"));
        LoopMode[] modes = LoopMode.values();
        Parts.Option[] options = new Parts.Option[modes.length];
        for (int i = 0; i < modes.length; i++) {
            LoopMode m = modes[i];
            int icon = m == LoopMode.STOP ? R.drawable.ic_flag : m == LoopMode.REVERSE ? R.drawable.ic_swap_horiz : R.drawable.ic_replay;
            String sub = m == LoopMode.STOP ? "Stay at the destination" : m == LoopMode.REVERSE ? "Drive back to the start, and repeat"
                    : "Jump back to the start, and repeat";
            options[i] = new Parts.Option(c, icon, m.label, sub, v -> {
                selected[0] = m;
                for (int j = 0; j < modes.length; j++) {
                    options[j].set(modes[j] == m, j == 0 ? "Stay at the destination" : j == 1 ? "Drive back to the start, and repeat"
                            : "Jump back to the start, and repeat", null);
                }
            });
            options[i].set(m == initial, sub, null);
            p.body.addView(options[i], Ui.wide(8));
        }
        p.body.addView(Ui.subtitle1(c, "Resolution"), Ui.wide(16));
        RouteResolution[] all = RouteResolution.values();
        String[] names = new String[all.length];
        for (int i = 0; i < all.length; i++) names[i] = all[i].label;
        TextView hint = Ui.caption(c, initialResolution.hint);
        Segments tabs = new Segments(c, names, initialResolution.ordinal(), i -> {
            resolution[0] = all[i];
            hint.setText(all[i].hint);
        });
        p.body.addView(tabs, Ui.wide(8));
        p.body.addView(hint, Ui.wide(8));
        p.buttons.addView(Button.colored(c, "Cancel", 0, Ui.fill, Ui.onSurface, v -> p.dismiss()), Ui.lp(0, 56, 1, 0, 0, 10, 0));
        p.buttons.addView(Button.primary(c, "Start", R.drawable.ic_play_arrow, v -> {
            p.dismiss();
            onPlay.accept(selected[0], resolution[0]);
        }), Ui.lp(0, 56, 1, 0, 0, 0, 0));
        p.show();
    }

    /**
     * One-time prompt before the first simulation: battery optimization exemption (keeps mocking alive in the
     * background) and "Display over other apps" (floating progress window). Rows refresh when the app resumes.
     */
    static Runnable background(Context c, Overlays host, Runnable onDone) {
        Popup p = new Popup(c, host, "Keep forging in the background", 24);
        boolean[] done = {false};
        p.onDismiss(() -> {
            if (!done[0]) {
                done[0] = true;
                onDone.run();
            }
        });
        p.body.addView(Ui.body2(c, "Testing a tracking app means GeoForge has to keep running while you use other apps."));
        PermissionRow battery = new PermissionRow(c, "Run in the background", "Turns off battery optimization for GeoForge",
                () -> BackgroundAccess.requestIgnoreBatteryOptimizations(c));
        PermissionRow overlay = new PermissionRow(c, "Floating progress window", "Display over other apps",
                () -> BackgroundAccess.requestOverlay(c));
        p.body.addView(battery, Ui.wide(12));
        p.body.addView(overlay, Ui.wide(12));
        Runnable refresh = () -> {
            battery.set(BackgroundAccess.isIgnoringBatteryOptimizations(c));
            overlay.set(BackgroundAccess.canDrawOverlays(c));
        };
        refresh.run();
        p.buttons.addView(Button.primary(c, "Start", R.drawable.ic_play_arrow, v -> p.dismiss()), Ui.lp(0, 56, 1, 0, 0, 0, 0));
        p.show();
        return refresh;
    }

    private static final class PermissionRow extends LinearLayout {
        private final TextView allow;
        private final ImageView check;
        private final Runnable request;
        private boolean granted;

        PermissionRow(Context c, String title, String subtitle, Runnable request) {
            super(c);
            this.request = request;
            setGravity(android.view.Gravity.CENTER_VERTICAL);
            setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
            setBackground(Ui.ripple(Ui.round(Ui.fill, 12), 12));
            LinearLayout texts = Ui.column(c);
            texts.addView(Ui.subtitle2(c, title));
            texts.addView(Ui.caption(c, subtitle), Ui.wide(2));
            addView(texts, Ui.lp(0, Ui.WRAP, 1, 0, 0, 8, 0));
            allow = Ui.text(c, "Allow", 16, Ui.onSurface, Ui.BOLD);
            addView(allow);
            check = Ui.icon(c, R.drawable.ic_check_circle, Ui.accent, 24);
            check.setContentDescription("Allowed");
            addView(check);
            setOnClickListener(v -> { if (!granted) request.run(); });
        }

        void set(boolean granted) {
            this.granted = granted;
            allow.setVisibility(granted ? GONE : VISIBLE);
            check.setVisibility(granted ? VISIBLE : GONE);
            setClickable(!granted);
        }
    }

    static void mockSetup(Context c, Overlays host) {
        Popup p = new Popup(c, host, "Enable mock locations", 20);
        p.body.addView(Ui.body2(c, "Android only accepts fake locations from the app chosen in Developer options."));
        step(c, p.body, 1, "Settings → About phone → tap Build number 7 times.");
        step(c, p.body, 2, "Developer options → Select mock location app.");
        step(c, p.body, 3, "Choose GeoForge, then come back.");
        p.body.addView(Button.primary(c, "Open Developer options", 0, v -> {
            p.dismiss();
            Parts.openDeveloperOptions(c);
        }), Ui.lp(Ui.MATCH, 56, 0, 0, 14, 0, 0));
        TextView later = Ui.text(c, "Later", 16, Ui.muted, Ui.BOLD);
        later.setGravity(android.view.Gravity.CENTER);
        later.setPadding(Ui.dp(16), Ui.dp(10), Ui.dp(16), Ui.dp(10));
        later.setBackground(Ui.ripple(Ui.round(Color.TRANSPARENT, 8), 8));
        later.setOnClickListener(v -> p.dismiss());
        p.buttons.setGravity(android.view.Gravity.CENTER);
        p.buttons.addView(later);
        p.show();
    }

    private static void step(Context c, LinearLayout into, int n, String text) {
        LinearLayout row = new LinearLayout(c);
        TextView num = Ui.subtitle2(c, String.valueOf(n));
        num.setTextColor(Ui.accent);
        row.addView(num, Ui.lp(20, Ui.WRAP));
        row.addView(Ui.body2(c, text), Ui.lp(0, Ui.WRAP, 1, 0, 0, 0, 0));
        into.addView(row, Ui.wide(10));
    }

    private MapDialogs() {}
}

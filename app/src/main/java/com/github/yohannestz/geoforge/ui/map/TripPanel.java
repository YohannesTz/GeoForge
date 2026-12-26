package com.github.yohannestz.geoforge.ui.map;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.github.yohannestz.geoforge.R;
import com.github.yohannestz.geoforge.core.Format;
import com.github.yohannestz.geoforge.mock.LoopMode;
import com.github.yohannestz.geoforge.mock.SimStatus;
import com.github.yohannestz.geoforge.mock.SimulationPlan;
import com.github.yohannestz.geoforge.mock.SimulationState;
import com.github.yohannestz.geoforge.ui.views.Button;
import com.github.yohannestz.geoforge.ui.views.Parts;
import com.github.yohannestz.geoforge.ui.views.ProgressLine;
import com.github.yohannestz.geoforge.ui.views.PulseDot;
import com.github.yohannestz.geoforge.ui.views.Stepper;
import com.github.yohannestz.geoforge.ui.views.Ui;

/** The running trip (RunningPanel). Updated on every simulation tick, so it only touches text that changed. */
final class TripPanel extends LinearLayout {
    private final PulseDot dot;
    private final TextView status, title, subtitle, eta, etaLabel, coords;
    private final LinearLayout etaBox, routeBox;
    private final ProgressLine progress;
    private final Parts.Stat traveled, left, speedStat;
    private final Stepper stepper;
    private final Button pause, stop;

    TripPanel(Context c, MapController vm) {
        super(c);
        setOrientation(VERTICAL);
        LinearLayout statusRow = Ui.row(c);
        dot = new PulseDot(c, 8);
        statusRow.addView(dot);
        status = Ui.overline(c, "");
        statusRow.addView(status, Ui.lp(Ui.WRAP, Ui.WRAP, 0, 4, 0, 0, 0));
        addView(statusRow);

        LinearLayout head = Ui.row(c);
        head.setGravity(Gravity.BOTTOM);
        LinearLayout titles = Ui.column(c);
        title = Ui.h5(c, "");
        titles.addView(title);
        subtitle = Ui.body2(c, "");
        subtitle.setTextColor(Ui.muted);
        Ui.lines(subtitle, 2);
        titles.addView(subtitle, Ui.wide(4));
        head.addView(titles, Ui.lp(0, Ui.WRAP, 1, 0, 0, 8, 0));
        etaBox = Ui.column(c);
        etaBox.setGravity(Gravity.END);
        eta = Ui.h5(c, "");
        etaBox.addView(eta);
        etaLabel = Ui.caption(c, "to destination");
        etaBox.addView(etaLabel, Ui.lp(Ui.WRAP, Ui.WRAP, 0, 0, 4, 0, 0));
        head.addView(etaBox);
        addView(head, Ui.wide(4));

        coords = Ui.mono(c, "", 12, Ui.muted);
        addView(coords, Ui.wide(8));

        routeBox = Ui.column(c);
        progress = new ProgressLine(c, 6);
        routeBox.addView(progress, Ui.wide(16));
        LinearLayout stats = Ui.row(c);
        stats.setBackground(Ui.round(Ui.fill, 14));
        stats.setPadding(0, Ui.dp(12), 0, Ui.dp(12));
        traveled = new Parts.Stat(c, R.drawable.ic_alt_route, "Traveled");
        left = new Parts.Stat(c, R.drawable.ic_flag, "Left");
        speedStat = new Parts.Stat(c, R.drawable.ic_speed, "Speed");
        stats.addView(traveled, Ui.lp(0, Ui.WRAP, 1, 0, 0, 0, 0));
        stats.addView(Parts.vDivider(c), new LinearLayout.LayoutParams(1, Ui.MATCH));
        stats.addView(left, Ui.lp(0, Ui.WRAP, 1, 0, 0, 0, 0));
        stats.addView(Parts.vDivider(c), new LinearLayout.LayoutParams(1, Ui.MATCH));
        stats.addView(speedStat, Ui.lp(0, Ui.WRAP, 1, 0, 0, 0, 0));
        routeBox.addView(stats, Ui.wide(16));
        LinearLayout speedRow = Ui.row(c);
        speedRow.addView(Ui.icon(c, R.drawable.ic_timer, Ui.muted, 20));
        speedRow.addView(Ui.subtitle2(c, "Change speed"), Ui.lp(0, Ui.WRAP, 1, 10, 0, 0, 0));
        stepper = new Stepper(c, () -> vm.setSpeed(MapController.stepSpeed(SimState.speed(), false)),
                () -> vm.setSpeed(MapController.stepSpeed(SimState.speed(), true)));
        speedRow.addView(stepper);
        routeBox.addView(speedRow, Ui.wide(12));
        addView(routeBox, Ui.wide(0));

        LinearLayout buttons = Ui.row(c);
        pause = Button.colored(c, "Pause", R.drawable.ic_pause, Ui.fill, Ui.onSurface, v -> vm.togglePause());
        buttons.addView(pause, Ui.lp(0, 56, 1, 0, 0, 10, 0));
        stop = Button.colored(c, "End trip", R.drawable.ic_stop, Ui.error, Ui.onError, v -> vm.stop(getContext()));
        buttons.addView(stop, Ui.lp(0, 56, 1, 0, 0, 0, 0));
        addView(buttons, Ui.wide(20));
    }

    /** The speed the steppers start from: the live one. */
    private static final class SimState {
        static float speed() { return com.github.yohannestz.geoforge.mock.SimulationController.state().speedKmh; }
    }

    private static void setText(TextView t, String s) { if (!s.contentEquals(t.getText())) t.setText(s); }

    private static void show(View v, boolean on) {
        int vis = on ? VISIBLE : GONE;
        if (v.getVisibility() != vis) v.setVisibility(vis);
    }

    void render(SimulationState sim) {
        SimulationPlan plan = sim.plan;
        boolean route = plan instanceof SimulationPlan.Route;
        boolean arrived = sim.status == SimStatus.ARRIVED, paused = sim.status == SimStatus.PAUSED;
        dot.set(paused ? Ui.muted : arrived ? Ui.destination : Ui.accent, sim.status == SimStatus.RUNNING);
        setText(status, sim.status == SimStatus.STARTING ? "STARTING" : paused ? "PAUSED" : arrived ? "ARRIVED" : "LIVE");
        setText(title, plan instanceof SimulationPlan.Point ? "You're here now" : arrived ? "You've arrived"
                : paused ? "Trip paused" : "On the move");
        String sub = null;
        if (plan instanceof SimulationPlan.Point && ((SimulationPlan.Point) plan).label != null) sub = ((SimulationPlan.Point) plan).label;
        else if (arrived) sub = "Holding the final position";
        else if (route && sim.reversing) sub = "Heading back to the start";
        else if (route && ((SimulationPlan.Route) plan).loopMode != LoopMode.STOP && sim.laps > 0) sub = "Lap " + (sim.laps + 1);
        show(subtitle, sub != null);
        if (sub != null) setText(subtitle, sub);

        show(etaBox, route && !arrived);
        if (route && !arrived) {
            setText(eta, sim.speedKmh > 0 ? Format.duration(sim.etaSeconds()) : "—");
            setText(etaLabel, sim.reversing ? "to start" : "to destination");
        }
        show(routeBox, route);
        show(coords, !route && sim.position != null);
        if (route) {
            progress.setProgress(sim.progress());
            traveled.set(Format.distance(sim.totalMeters - sim.remainingMeters()));
            left.set(Format.distance(sim.remainingMeters()));
            String kmh = Math.round(sim.speedKmh) + " km/h";
            speedStat.set(kmh);
            stepper.setValue(kmh);
        } else if (sim.position != null) {
            setText(coords, sim.position.format(6));
        }
        show(pause, route && !arrived);
        pause.setEnabled(sim.status != SimStatus.STARTING);
        pause.setText(paused ? "Resume" : "Pause");
        pause.setIcon(paused ? R.drawable.ic_play_arrow : R.drawable.ic_pause);
        stop.setText(route ? "End trip" : "Stop");
    }
}

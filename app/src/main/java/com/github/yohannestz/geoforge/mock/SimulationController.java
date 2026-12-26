package com.github.yohannestz.geoforge.mock;

import android.content.Context;
import android.content.Intent;

import androidx.core.content.ContextCompat;

import com.github.yohannestz.geoforge.core.Bg;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Process-wide bridge between the UI and MockLocationService. The service publishes state; the UI sends commands.
 * Pause and speed changes are read live by the service loop. Listeners are called on the main thread.
 */
public final class SimulationController {
    private static final CopyOnWriteArrayList<Consumer<SimulationState>> listeners = new CopyOnWriteArrayList<>();
    private static final CopyOnWriteArrayList<Consumer<String>> errorListeners = new CopyOnWriteArrayList<>();
    private static volatile SimulationState state = SimulationState.IDLE;

    static volatile SimulationPlan pendingPlan;
    static volatile boolean paused;
    static volatile float speedKmh;

    public static SimulationState state() { return state; }

    /** Calls l now and on every change. */
    public static void listen(Consumer<SimulationState> l) {
        listeners.add(l);
        l.accept(state);
    }

    public static void unlisten(Consumer<SimulationState> l) { listeners.remove(l); }

    public static void listenErrors(Consumer<String> l) { errorListeners.add(l); }

    public static void unlistenErrors(Consumer<String> l) { errorListeners.remove(l); }

    public static void start(Context context, SimulationPlan plan) {
        pendingPlan = plan;
        paused = false;
        speedKmh = plan instanceof SimulationPlan.Route ? ((SimulationPlan.Route) plan).speedKmh : 0f;
        publish(SimulationState.of(SimStatus.STARTING, plan));
        ContextCompat.startForegroundService(context,
                new Intent(context, MockLocationService.class).setAction(MockLocationService.ACTION_START));
    }

    public static void stop(Context context) {
        if (!state.isActive()) return;
        context.startService(new Intent(context, MockLocationService.class).setAction(MockLocationService.ACTION_STOP));
    }

    public static void togglePause() { paused = !paused; }

    public static void setSpeed(float kmh) {
        speedKmh = kmh;
        publish(state.withSpeed(kmh));
    }

    static void publish(SimulationState s) {
        state = s;
        Bg.MAIN.post(() -> {
            // A newer state may already be out; listeners always get the latest.
            if (state != s) return;
            for (Consumer<SimulationState> l : listeners) l.accept(s);
        });
    }

    static void reportError(String message) {
        Bg.MAIN.post(() -> { for (Consumer<String> l : errorListeners) l.accept(message); });
    }

    private SimulationController() {}
}

package com.github.yohannestz.geoforge.mock;

import com.github.yohannestz.geoforge.core.LatLng;

/** An immutable snapshot of the running simulation. */
public final class SimulationState {
    public static final SimulationState IDLE = new SimulationState(SimStatus.IDLE, null, null, 0f, 0, 0, 0f, 0, false);

    public final SimStatus status;
    public final SimulationPlan plan;
    public final LatLng position;
    public final float bearing;
    public final double traveledMeters, totalMeters;
    public final float speedKmh;
    public final int laps;
    /** True on a REVERSE leg heading back to the start; traveledMeters then shrinks. */
    public final boolean reversing;

    public SimulationState(SimStatus status, SimulationPlan plan, LatLng position, float bearing, double traveledMeters,
                           double totalMeters, float speedKmh, int laps, boolean reversing) {
        this.status = status;
        this.plan = plan;
        this.position = position;
        this.bearing = bearing;
        this.traveledMeters = traveledMeters;
        this.totalMeters = totalMeters;
        this.speedKmh = speedKmh;
        this.laps = laps;
        this.reversing = reversing;
    }

    static SimulationState of(SimStatus status, SimulationPlan plan) {
        return new SimulationState(status, plan, null, 0f, 0, 0, 0f, 0, false);
    }

    SimulationState withSpeed(float kmh) {
        return new SimulationState(status, plan, position, bearing, traveledMeters, totalMeters, kmh, laps, reversing);
    }

    public boolean isActive() { return status != SimStatus.IDLE; }

    public boolean isRoute() { return plan instanceof SimulationPlan.Route; }

    /** Distance covered on the current leg. */
    private double legMeters() { return reversing ? totalMeters - traveledMeters : traveledMeters; }

    public float progress() { return totalMeters <= 0 ? 0f : (float) Math.max(0, Math.min(1, legMeters() / totalMeters)); }

    public double remainingMeters() { return Math.max(0, totalMeters - legMeters()); }

    /** Seconds left at the current speed; 0 when stopped. */
    public double etaSeconds() { return speedKmh > 0 ? remainingMeters() / (speedKmh / 3.6) : 0; }
}

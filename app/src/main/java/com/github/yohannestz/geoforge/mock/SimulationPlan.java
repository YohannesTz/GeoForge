package com.github.yohannestz.geoforge.mock;

import com.github.yohannestz.geoforge.core.LatLng;

import java.util.List;

/** What to simulate: one fixed point, or a path driven at a speed. */
public abstract class SimulationPlan {
    private SimulationPlan() {}

    public static final class Point extends SimulationPlan {
        public final LatLng position;
        public final String label;

        public Point(LatLng position, String label) {
            this.position = position;
            this.label = label;
        }
    }

    public static final class Route extends SimulationPlan {
        public final List<LatLng> points;
        public final float speedKmh;
        public final LoopMode loopMode;
        /** Distance between fixes while moving; null sends one per update interval. */
        public final Double spacingMeters;

        public Route(List<LatLng> points, float speedKmh, LoopMode loopMode, Double spacingMeters) {
            this.points = points;
            this.speedKmh = speedKmh;
            this.loopMode = loopMode;
            this.spacingMeters = spacingMeters;
        }
    }
}

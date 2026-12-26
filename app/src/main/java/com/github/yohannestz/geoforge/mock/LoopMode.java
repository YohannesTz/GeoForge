package com.github.yohannestz.geoforge.mock;

/** What happens at the end of a route. */
public enum LoopMode {
    /** Stay at the destination. */
    STOP("Stop"),
    /** Turn around and drive back, forever (ping-pong). */
    REVERSE("Reverse"),
    /** Jump back to the start and drive it again. */
    RESTART("Restart");

    public final String label;

    LoopMode(String label) { this.label = label; }
}

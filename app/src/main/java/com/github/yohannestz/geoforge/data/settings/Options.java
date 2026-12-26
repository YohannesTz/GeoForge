package com.github.yohannestz.geoforge.data.settings;

/** The choices settings can hold. Stored by enum name, as the Compose version did. */
public final class Options {
    public enum ThemeMode { SYSTEM, LIGHT, DARK }

    public enum MapProvider { OSM, GOOGLE }

    public enum OsmStyle {
        CLEAN("Clean"), STANDARD("Standard"), TOPO("Topographic");

        public final String label;

        OsmStyle(String label) { this.label = label; }
    }

    public enum GoogleMapType {
        ROADMAP("Roadmap"), SATELLITE("Satellite"), HYBRID("Hybrid"), TERRAIN("Terrain");

        public final String label;

        GoogleMapType(String label) { this.label = label; }
    }

    /** How densely route fixes are sent: spacing along the route, or one per update interval. */
    public enum RouteResolution {
        STANDARD("Standard", null, "One fix per update interval"),
        HIGH("High", 5.0, "A fix every ~5 m"),
        MAX("Max", 1.0, "A fix every ~1 m, up to 10 a second");

        public final String label, hint;
        public final Double spacingMeters;

        RouteResolution(String label, Double spacingMeters, String hint) {
            this.label = label;
            this.spacingMeters = spacingMeters;
            this.hint = hint;
        }
    }

    static <T extends Enum<T>> T parse(Class<T> type, String name, T fallback) {
        if (name == null) return fallback;
        for (T v : type.getEnumConstants()) if (v.name().equals(name)) return v;
        return fallback;
    }

    private Options() {}
}

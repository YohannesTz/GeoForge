package com.github.yohannestz.geoforge.data.settings;

import com.github.yohannestz.geoforge.data.settings.Options.GoogleMapType;
import com.github.yohannestz.geoforge.data.settings.Options.MapProvider;
import com.github.yohannestz.geoforge.data.settings.Options.OsmStyle;
import com.github.yohannestz.geoforge.data.settings.Options.RouteResolution;
import com.github.yohannestz.geoforge.data.settings.Options.ThemeMode;

/** An immutable snapshot of the settings. */
public final class AppSettings {
    public final ThemeMode themeMode;
    public final MapProvider mapProvider;
    public final OsmStyle osmStyle;
    public final String googleApiKey;
    public final GoogleMapType googleMapType;
    public final long updateIntervalMs;
    public final float accuracyMeters;
    public final RouteResolution routeResolution;
    /** Show a floating progress card over other apps while a simulation runs. */
    public final boolean floatingWindow;
    /** The one-time "keep running in the background" prompt has been shown. */
    public final boolean askedBackground;

    AppSettings(ThemeMode themeMode, MapProvider mapProvider, OsmStyle osmStyle, String googleApiKey, GoogleMapType googleMapType,
                long updateIntervalMs, float accuracyMeters, RouteResolution routeResolution, boolean floatingWindow,
                boolean askedBackground) {
        this.themeMode = themeMode;
        this.mapProvider = mapProvider;
        this.osmStyle = osmStyle;
        this.googleApiKey = googleApiKey;
        this.googleMapType = googleMapType;
        this.updateIntervalMs = updateIntervalMs;
        this.accuracyMeters = accuracyMeters;
        this.routeResolution = routeResolution;
        this.floatingWindow = floatingWindow;
        this.askedBackground = askedBackground;
    }

    /** Google services are only used when selected and a key is present. */
    public boolean useGoogle() { return mapProvider == MapProvider.GOOGLE && !googleApiKey.trim().isEmpty(); }
}

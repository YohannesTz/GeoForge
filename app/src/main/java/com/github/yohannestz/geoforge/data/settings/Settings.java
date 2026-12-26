package com.github.yohannestz.geoforge.data.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.github.yohannestz.geoforge.core.Bg;
import com.github.yohannestz.geoforge.data.settings.Options.GoogleMapType;
import com.github.yohannestz.geoforge.data.settings.Options.MapProvider;
import com.github.yohannestz.geoforge.data.settings.Options.OsmStyle;
import com.github.yohannestz.geoforge.data.settings.Options.RouteResolution;
import com.github.yohannestz.geoforge.data.settings.Options.ThemeMode;

import java.io.File;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The app's settings, kept in SharedPreferences under the same key names the Compose version used in DataStore.
 * The first run after the update imports the old DataStore file once, so nothing (the Google key included) is lost.
 */
public final class Settings {
    private static final String TAG = "GeoForge/Settings";
    private static final String THEME = "theme_mode", PROVIDER = "map_provider", OSM_STYLE = "osm_style",
            GOOGLE_KEY = "google_api_key", GOOGLE_TYPE = "google_map_type", INTERVAL = "update_interval_ms",
            ACCURACY = "accuracy_m", FLOATING = "floating_window", RESOLUTION = "route_resolution",
            ASKED_BACKGROUND = "asked_background", IMPORTED = "_imported_datastore";

    private static Settings instance;

    private final SharedPreferences prefs;
    private final CopyOnWriteArrayList<Consumer<AppSettings>> listeners = new CopyOnWriteArrayList<>();
    private volatile AppSettings current;

    public static synchronized Settings get(Context c) {
        if (instance == null) instance = new Settings(c.getApplicationContext());
        return instance;
    }

    private Settings(Context c) {
        prefs = c.getSharedPreferences("settings", Context.MODE_PRIVATE);
        if (!prefs.getBoolean(IMPORTED, false)) importDataStore(c);
        current = read();
    }

    public AppSettings current() { return current; }

    /** Calls l now and on every change, on the main thread. */
    public void listen(Consumer<AppSettings> l) {
        listeners.add(l);
        l.accept(current);
    }

    public void unlisten(Consumer<AppSettings> l) { listeners.remove(l); }

    public void setThemeMode(ThemeMode v) { edit(prefs.edit().putString(THEME, v.name())); }
    public void setMapProvider(MapProvider v) { edit(prefs.edit().putString(PROVIDER, v.name())); }
    public void setOsmStyle(OsmStyle v) { edit(prefs.edit().putString(OSM_STYLE, v.name())); }
    public void setGoogleApiKey(String v) { edit(prefs.edit().putString(GOOGLE_KEY, v.trim())); }
    public void setGoogleMapType(GoogleMapType v) { edit(prefs.edit().putString(GOOGLE_TYPE, v.name())); }
    public void setUpdateInterval(long v) { edit(prefs.edit().putLong(INTERVAL, v)); }
    public void setAccuracy(float v) { edit(prefs.edit().putFloat(ACCURACY, v)); }
    public void setFloatingWindow(boolean v) { edit(prefs.edit().putBoolean(FLOATING, v)); }
    public void setRouteResolution(RouteResolution v) { edit(prefs.edit().putString(RESOLUTION, v.name())); }
    public void setAskedBackground() { edit(prefs.edit().putBoolean(ASKED_BACKGROUND, true)); }

    private void edit(SharedPreferences.Editor e) {
        e.apply();
        AppSettings next = read();
        current = next;
        Runnable notify = () -> { for (Consumer<AppSettings> l : listeners) l.accept(next); };
        if (Thread.currentThread() == Bg.MAIN.getLooper().getThread()) notify.run(); else Bg.MAIN.post(notify);
    }

    private AppSettings read() {
        return new AppSettings(
                Options.parse(ThemeMode.class, prefs.getString(THEME, null), ThemeMode.SYSTEM),
                Options.parse(MapProvider.class, prefs.getString(PROVIDER, null), MapProvider.OSM),
                Options.parse(OsmStyle.class, prefs.getString(OSM_STYLE, null), OsmStyle.CLEAN),
                prefs.getString(GOOGLE_KEY, ""),
                Options.parse(GoogleMapType.class, prefs.getString(GOOGLE_TYPE, null), GoogleMapType.ROADMAP),
                prefs.getLong(INTERVAL, 1000L),
                prefs.getFloat(ACCURACY, 5f),
                Options.parse(RouteResolution.class, prefs.getString(RESOLUTION, null), RouteResolution.STANDARD),
                prefs.getBoolean(FLOATING, true),
                prefs.getBoolean(ASKED_BACKGROUND, false));
    }

    private void importDataStore(Context c) {
        SharedPreferences.Editor e = prefs.edit();
        File file = new File(c.getFilesDir(), "datastore/settings.preferences_pb");
        if (file.exists()) {
            try {
                for (Map.Entry<String, Object> kv : DataStoreFile.read(file).entrySet()) {
                    Object v = kv.getValue();
                    if (v instanceof String) e.putString(kv.getKey(), (String) v);
                    else if (v instanceof Boolean) e.putBoolean(kv.getKey(), (Boolean) v);
                    else if (v instanceof Float) e.putFloat(kv.getKey(), (Float) v);
                    else if (v instanceof Long) e.putLong(kv.getKey(), (Long) v);
                    else if (v instanceof Integer) e.putInt(kv.getKey(), (Integer) v);
                }
                Log.i(TAG, "Imported settings from DataStore");
            } catch (Exception ex) {
                Log.w(TAG, "Could not import DataStore settings", ex);
            }
        }
        e.putBoolean(IMPORTED, true).commit();
    }
}

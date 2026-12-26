package com.github.yohannestz.geoforge;

import android.app.Application;

import com.github.yohannestz.geoforge.data.net.Http;
import com.github.yohannestz.geoforge.data.settings.Settings;
import com.github.yohannestz.geoforge.mock.AppVisibility;
import com.github.yohannestz.geoforge.ui.map.MapController;

import org.maplibre.android.MapLibre;
import org.maplibre.android.module.http.HttpRequestUtil;

public final class GeoForgeApp extends Application {
    private MapController map;

    @Override
    public void onCreate() {
        super.onCreate();
        Settings.get(this);
        AppVisibility.install(this);
        MapLibre.getInstance(this);
        // Same client (and User-Agent) as the rest of the app, as tile usage policies require.
        HttpRequestUtil.setOkHttpClient(Http.CLIENT);
    }

    /** The map screen's state, kept for the life of the process so it survives rotation. */
    public MapController map() {
        if (map == null) map = new MapController(this);
        return map;
    }
}

package com.github.yohannestz.geoforge;

import android.Manifest;
import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;

import com.github.yohannestz.geoforge.data.settings.AppSettings;
import com.github.yohannestz.geoforge.data.settings.Settings;
import com.github.yohannestz.geoforge.ui.map.MapController;
import com.github.yohannestz.geoforge.ui.map.MapScreen;
import com.github.yohannestz.geoforge.ui.settings.SettingsPage;
import com.github.yohannestz.geoforge.ui.views.Motion;
import com.github.yohannestz.geoforge.ui.views.Overlays;
import com.github.yohannestz.geoforge.ui.views.ThemeReveal;
import com.github.yohannestz.geoforge.ui.update.UpdateScreen;
import com.github.yohannestz.geoforge.update.Release;
import com.github.yohannestz.geoforge.update.UpdateChecker;
import com.github.yohannestz.geoforge.mock.SimulationController;
import com.github.yohannestz.geoforge.ui.views.Ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The one activity: the map screen, with settings and dialogs drawn over it in the same window. */
public final class MainActivity extends Activity implements MapScreen.Host {
    private static final int PERMISSIONS = 1;

    private FrameLayout root;
    private MapScreen mapScreen;
    private Overlays overlays;
    private SettingsPage settingsPage;
    private UpdateScreen updateScreen;
    private boolean dark, askedPermissions;
    private int top, bottom, ime;
    private final Consumer<AppSettings> themeListener = s -> applyTheme(false);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) askedPermissions = savedInstanceState.getBoolean("askedPermissions");
        Motion.refresh(this);
        Settings settings = Settings.get(this);
        dark = Ui.isDark(this, settings.current().themeMode);
        Ui.apply(dark);
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            getWindow().setStatusBarContrastEnforced(false);
            getWindow().setNavigationBarContrastEnforced(false);
        }
        root = new FrameLayout(this);
        root.setClipChildren(false);
        root.setBackgroundColor(Ui.background);
        mapScreen = new MapScreen(this, this);
        root.addView(mapScreen, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        FrameLayout overlayHost = new FrameLayout(this);
        root.addView(overlayHost, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        overlays = new Overlays(overlayHost);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            top = insets.getInsets(WindowInsets.Type.statusBars()).top;
            bottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
            ime = insets.getInsets(WindowInsets.Type.ime()).bottom;
            mapScreen.setInsets(top, bottom, ime);
            if (settingsPage != null) settingsPage.setInsets(top, Math.max(bottom, ime));
            if (updateScreen != null) updateScreen.setInsets(top, bottom);
            return insets;
        });
        setContentView(root);
        systemBars();
        settings.listen(themeListener);
        // Look for a new release once the map is up, so the check never slows the start.
        root.postDelayed(() -> UpdateChecker.checkOnce(this, this::showUpdate), 1500);
    }

    /** Follows the theme setting, and the system's when it is System. Rebuilds the views but keeps the map. */
    private void applyTheme(boolean force) {
        boolean d = Ui.isDark(this, Settings.get(this).current().themeMode);
        if (d == dark && !force) {
            ThemeReveal.clearOrigin();
            mapScreen.render();
            return;
        }
        dark = d;
        ThemeReveal.run(this, root, ready -> {
            Ui.apply(d);
            root.setBackgroundColor(Ui.background);
            MapController.get(this).setDarkTheme(d);
            mapScreen.rebuild();
            if (settingsPage != null && settingsPage.isAttachedToWindow()) settingsPage.rebuild();
            systemBars();
            mapScreen.onMapStyleReady(ready);
        });
    }

    private void systemBars() {
        MapController.get(this).setDarkTheme(dark);
        WindowInsetsController c = getWindow().getInsetsController();
        if (c == null) return;
        int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        c.setSystemBarsAppearance(dark ? 0 : light, light);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyTheme(false);
    }

    @Override protected void onStart() { super.onStart(); mapScreen.onStart(); }

    @Override
    protected void onResume() {
        super.onResume();
        applyTheme(false);
        mapScreen.onResume();
        if (settingsPage != null) settingsPage.onResume();
        if (updateScreen != null && updateScreen.isAttachedToWindow()) updateScreen.onResume();
        if (!askedPermissions && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            askedPermissions = true;
            requestPermissions();
        }
    }

    @Override protected void onPause() { mapScreen.onPause(); super.onPause(); }
    @Override protected void onStop() { mapScreen.onStop(); super.onStop(); }
    @Override public void onLowMemory() { super.onLowMemory(); mapScreen.onLowMemory(); }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("askedPermissions", askedPermissions);
    }

    @Override
    protected void onDestroy() {
        Settings.get(this).unlisten(themeListener);
        mapScreen.onDestroy();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (overlays.onBack()) return;
        super.onBackPressed();
    }

    /** Shows the update screen, unless a trip is running: then it waits for the next start. */
    private void showUpdate(Release release) {
        if (isFinishing() || isDestroyed() || SimulationController.state().isActive()) return;
        updateScreen = new UpdateScreen(this, overlays, release);
        updateScreen.setInsets(top, bottom);
        updateScreen.setOnClosed(() -> mapScreen.setChromeShown(true));
        mapScreen.setChromeShown(false);
        updateScreen.show();
    }

    // region MapScreen.Host

    @Override public Overlays overlays() { return overlays; }

    @Override
    public void openSettings() {
        if (settingsPage != null && settingsPage.isAttachedToWindow()) return;
        settingsPage = new SettingsPage(this, overlays);
        settingsPage.setInsets(top, Math.max(bottom, ime));
        settingsPage.show();
    }

    @Override
    public void requestPermissions() {
        List<String> p = new ArrayList<>();
        p.add(Manifest.permission.ACCESS_FINE_LOCATION);
        p.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= 33) p.add(Manifest.permission.POST_NOTIFICATIONS);
        requestPermissions(p.toArray(new String[0]), PERMISSIONS);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        MapController.get(this).refreshSetup();
    }

    // endregion

    @SuppressWarnings("unused")
    private static void keep(View v) {}
}

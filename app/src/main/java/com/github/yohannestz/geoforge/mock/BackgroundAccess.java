package com.github.yohannestz.geoforge.mock;

import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.Settings;

/**
 * What keeps mocking alive while GeoForge is in the background.
 *
 * Background location ("Allow all the time") is not needed: mock locations are pushed by a foreground service started
 * while the app is visible. What does stop it is battery optimization (aggressive on Xiaomi/MIUI, Samsung, etc.),
 * so we ask to be exempted.
 */
public final class BackgroundAccess {
    public static boolean isIgnoringBatteryOptimizations(Context c) {
        return c.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(c.getPackageName());
    }

    /** Shows the system "Let app always run in background?" dialog. */
    @SuppressLint("BatteryLife") // Core function: the simulation must keep running with the screen off.
    public static void requestIgnoreBatteryOptimizations(Context c) {
        Intent direct = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + c.getPackageName()));
        if (!start(c, direct)) start(c, new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
    }

    public static boolean canDrawOverlays(Context c) { return Settings.canDrawOverlays(c); }

    /** Opens the "Display over other apps" permission screen for GeoForge. */
    public static void requestOverlay(Context c) {
        start(c, new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.getPackageName())));
    }

    /** App info screen: where OEM extras live (MIUI Autostart, battery saver "No restrictions"). */
    public static void openAppDetails(Context c) {
        start(c, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.getPackageName())));
    }

    private static boolean start(Context c, Intent intent) {
        try {
            c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        }
    }

    private BackgroundAccess() {}
}

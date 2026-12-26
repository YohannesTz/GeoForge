package com.github.yohannestz.geoforge.mock;

import android.annotation.SuppressLint;
import android.app.AppOpsManager;
import android.content.Context;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationManager;
import android.location.provider.ProviderProperties;
import android.os.Build;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;

import com.github.yohannestz.geoforge.core.LatLng;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;

import java.util.ArrayList;
import java.util.List;

/**
 * Pushes fake locations into the platform GPS / network (and fused, API 31+) providers and into Google Play services'
 * fused provider, so both kinds of client apps see them.
 */
public final class MockLocationEngine {
    private static final String TAG = "MockLocationEngine";

    private final Context context;
    private final LocationManager locationManager;
    private final FusedLocationProviderClient fusedClient;
    private final List<String> activeProviders = new ArrayList<>();
    private final List<String> candidates = new ArrayList<>();
    private boolean fusedMockEnabled;

    public MockLocationEngine(Context context) {
        this.context = context;
        locationManager = context.getSystemService(LocationManager.class);
        fusedClient = LocationServices.getFusedLocationProviderClient(context);
        candidates.add(LocationManager.GPS_PROVIDER);
        candidates.add(LocationManager.NETWORK_PROVIDER);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) candidates.add(LocationManager.FUSED_PROVIDER);
    }

    @SuppressLint("MissingPermission")
    public synchronized void start() {
        if (!isSelectedMockApp(context)) throw new MockLocationNotAllowedException();
        stop();
        for (String provider : candidates) {
            try {
                try {
                    locationManager.removeTestProvider(provider);
                } catch (Exception ignored) {
                }
                addTestProvider(provider);
                locationManager.setTestProviderEnabled(provider, true);
                activeProviders.add(provider);
            } catch (SecurityException e) {
                stop();
                throw new MockLocationNotAllowedException();
            } catch (Exception e) {
                Log.w(TAG, "Could not mock provider " + provider, e);
            }
        }
        if (activeProviders.isEmpty()) throw new IllegalStateException("No location provider could be mocked");
        try {
            fusedClient.setMockMode(true);
            fusedMockEnabled = true;
        } catch (Exception e) {
            Log.w(TAG, "Fused mock mode unavailable", e);
        }
    }

    @SuppressWarnings("deprecation")
    private void addTestProvider(String provider) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            locationManager.addTestProvider(provider, new ProviderProperties.Builder()
                    .setHasAltitudeSupport(true)
                    .setHasSpeedSupport(true)
                    .setHasBearingSupport(true)
                    .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                    .setAccuracy(ProviderProperties.ACCURACY_FINE)
                    .build());
        } else {
            locationManager.addTestProvider(provider, false, false, false, false, true, true, true,
                    Criteria.POWER_LOW, Criteria.ACCURACY_FINE);
        }
    }

    @SuppressLint("MissingPermission")
    public synchronized void push(LatLng position, float bearing, float speedMps, float accuracy) {
        for (String provider : activeProviders) {
            try {
                locationManager.setTestProviderLocation(provider, build(provider, position, bearing, speedMps, accuracy));
            } catch (SecurityException e) {
                throw new MockLocationNotAllowedException();
            } catch (Exception e) {
                Log.w(TAG, "Push to " + provider + " failed", e);
            }
        }
        if (fusedMockEnabled) {
            try {
                fusedClient.setMockLocation(build("fused", position, bearing, speedMps, accuracy));
            } catch (Exception ignored) {
            }
        }
    }

    public synchronized void stop() {
        for (String provider : activeProviders) {
            try {
                locationManager.setTestProviderEnabled(provider, false);
            } catch (Exception ignored) {
            }
            try {
                locationManager.removeTestProvider(provider);
            } catch (Exception ignored) {
            }
        }
        activeProviders.clear();
        if (fusedMockEnabled) {
            try {
                fusedClient.setMockMode(false);
            } catch (Exception ignored) {
            }
            fusedMockEnabled = false;
        }
    }

    private static Location build(String provider, LatLng p, float bearing, float speedMps, float accuracy) {
        Location l = new Location(provider);
        l.setLatitude(p.latitude);
        l.setLongitude(p.longitude);
        l.setAltitude(2.0);
        l.setAccuracy(accuracy);
        l.setBearing(bearing);
        l.setSpeed(speedMps);
        l.setTime(System.currentTimeMillis());
        l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        l.setBearingAccuracyDegrees(1f);
        l.setVerticalAccuracyMeters(accuracy);
        l.setSpeedAccuracyMetersPerSecond(0.5f);
        return l;
    }

    /** True when the user picked this app under Developer options, Select mock location app. */
    @SuppressWarnings("deprecation")
    public static boolean isSelectedMockApp(Context context) {
        AppOpsManager appOps = context.getSystemService(AppOpsManager.class);
        int mode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), context.getPackageName())
                : appOps.checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), context.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }
}

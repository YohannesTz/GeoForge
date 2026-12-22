package com.github.yohannestz.geoforge.mock

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.github.yohannestz.geoforge.core.LatLng
import com.google.android.gms.location.LocationServices

class MockLocationNotAllowedException :
    SecurityException("GeoForge is not selected as the mock location app in Developer options")

/**
 * Pushes fake locations into the platform GPS / network (and fused, API 31+) providers
 * and into Google Play services' fused provider, so both kinds of client apps see them.
 */
class MockLocationEngine(private val context: Context) {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val fusedClient = LocationServices.getFusedLocationProviderClient(context)
    private val activeProviders = mutableListOf<String>()
    private var fusedMockEnabled = false

    private val candidateProviders: List<String> = buildList {
        add(LocationManager.GPS_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    fun start() {
        if (!isSelectedMockApp(context)) throw MockLocationNotAllowedException()
        stop()
        for (provider in candidateProviders) {
            try {
                runCatching { locationManager.removeTestProvider(provider) }
                addTestProvider(provider)
                locationManager.setTestProviderEnabled(provider, true)
                activeProviders += provider
            } catch (e: SecurityException) {
                stop()
                throw MockLocationNotAllowedException()
            } catch (e: Exception) {
                Log.w(TAG, "Could not mock provider $provider", e)
            }
        }
        if (activeProviders.isEmpty()) error("No location provider could be mocked")
        runCatching { fusedClient.setMockMode(true) }
            .onSuccess { fusedMockEnabled = true }
            .onFailure { Log.w(TAG, "Fused mock mode unavailable", it) }
    }

    @Suppress("DEPRECATION")
    private fun addTestProvider(provider: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            locationManager.addTestProvider(
                provider,
                ProviderProperties.Builder()
                    .setHasAltitudeSupport(true)
                    .setHasSpeedSupport(true)
                    .setHasBearingSupport(true)
                    .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                    .setAccuracy(ProviderProperties.ACCURACY_FINE)
                    .build(),
            )
        } else {
            locationManager.addTestProvider(
                provider, false, false, false, false, true, true, true,
                android.location.Criteria.POWER_LOW, android.location.Criteria.ACCURACY_FINE,
            )
        }
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    fun push(position: LatLng, bearing: Float, speedMps: Float, accuracy: Float) {
        for (provider in activeProviders) {
            try {
                locationManager.setTestProviderLocation(provider, buildLocation(provider, position, bearing, speedMps, accuracy))
            } catch (e: SecurityException) {
                throw MockLocationNotAllowedException()
            } catch (e: Exception) {
                Log.w(TAG, "Push to $provider failed", e)
            }
        }
        if (fusedMockEnabled) {
            runCatching {
                fusedClient.setMockLocation(buildLocation("fused", position, bearing, speedMps, accuracy))
            }
        }
    }

    @Synchronized
    fun stop() {
        for (provider in activeProviders) {
            runCatching { locationManager.setTestProviderEnabled(provider, false) }
            runCatching { locationManager.removeTestProvider(provider) }
        }
        activeProviders.clear()
        if (fusedMockEnabled) {
            runCatching { fusedClient.setMockMode(false) }
            fusedMockEnabled = false
        }
    }

    private fun buildLocation(
        provider: String,
        position: LatLng,
        bearing: Float,
        speedMps: Float,
        accuracy: Float,
    ) = Location(provider).apply {
        latitude = position.latitude
        longitude = position.longitude
        altitude = 2.0
        this.accuracy = accuracy
        this.bearing = bearing
        speed = speedMps
        time = System.currentTimeMillis()
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        bearingAccuracyDegrees = 1f
        verticalAccuracyMeters = accuracy
        speedAccuracyMetersPerSecond = 0.5f
    }

    companion object {
        private const val TAG = "MockLocationEngine"

        /** True when the user picked this app under Developer options → Select mock location app. */
        fun isSelectedMockApp(context: Context): Boolean {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), context.packageName)
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), context.packageName)
            }
            return mode == AppOpsManager.MODE_ALLOWED
        }
    }
}

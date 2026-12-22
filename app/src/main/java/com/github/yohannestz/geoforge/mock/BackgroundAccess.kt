package com.github.yohannestz.geoforge.mock

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * What keeps mocking alive while GeoForge is in the background.
 *
 * Background location ("Allow all the time") is not needed: mock locations are pushed by a
 * foreground service started while the app is visible. What does stop it is battery
 * optimization (aggressive on Xiaomi/MIUI, Samsung, etc.), so we ask to be exempted.
 */
object BackgroundAccess {

    fun isIgnoringBatteryOptimizations(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    /** Shows the system "Let app always run in background?" dialog. */
    @SuppressLint("BatteryLife") // Core function: the simulation must keep running with the screen off.
    fun requestIgnoreBatteryOptimizations(context: Context) {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
        if (!start(context, direct)) start(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    /** Opens the "Display over other apps" permission screen for GeoForge. */
    fun requestOverlay(context: Context) {
        start(context, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
    }

    /** App info screen: where OEM extras live (MIUI Autostart, battery saver "No restrictions"). */
    fun openAppDetails(context: Context) {
        start(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
    }

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

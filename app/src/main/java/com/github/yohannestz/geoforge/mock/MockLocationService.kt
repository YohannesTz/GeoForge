package com.github.yohannestz.geoforge.mock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.github.yohannestz.geoforge.GeoForgeApp
import com.github.yohannestz.geoforge.MainActivity
import com.github.yohannestz.geoforge.R
import com.github.yohannestz.geoforge.core.Format
import com.github.yohannestz.geoforge.core.RoutePath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MockLocationService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private lateinit var engine: MockLocationEngine
    private var lastNotificationKey: String? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var overlayJob: Job? = null
    private lateinit var floating: FloatingProgressWindow

    override fun onCreate() {
        super.onCreate()
        engine = MockLocationEngine(this)
        createChannel()
        floating = FloatingProgressWindow(
            this,
            onTogglePause = { SimulationController.togglePause() },
            onStop = { shutdown() },
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val plan = SimulationController.pendingPlan
                if (plan == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                goForeground(plan)
                acquireWakeLock()
                watchOverlay()
                run(plan)
            }
            ACTION_PAUSE -> SimulationController.togglePause()
            ACTION_STOP -> shutdown()
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun goForeground(plan: SimulationPlan) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(SimulationState(SimStatus.STARTING, plan)), type)
    }

    private fun run(plan: SimulationPlan) {
        job?.cancel()
        job = scope.launch {
            val settings = (application as GeoForgeApp).container.settings.current()
            try {
                engine.start()
            } catch (e: Exception) {
                fail(e)
                return@launch
            }

            val path = (plan as? SimulationPlan.Route)?.let { RoutePath(it.points) }
            val total = path?.lengthMeters ?: 0.0
            var traveled = 0.0
            var laps = 0
            var arrived = false
            var reversing = false
            var last = SystemClock.elapsedRealtime()

            while (isActive) {
                val now = SystemClock.elapsedRealtime()
                val dt = (now - last) / 1000.0
                last = now
                val paused = SimulationController.paused
                val speedKmh = SimulationController.speedKmh

                val state = try {
                    when (plan) {
                        is SimulationPlan.Point -> {
                            engine.push(plan.position, 0f, 0f, settings.accuracyMeters)
                            SimulationState(SimStatus.RUNNING, plan, plan.position)
                        }
                        is SimulationPlan.Route -> {
                            val route = path!!
                            if (!paused && !arrived) {
                                val step = speedKmh / 3.6 * dt
                                traveled += if (reversing) -step else step
                            }
                            when {
                                total <= 0 -> { traveled = 0.0; arrived = true }
                                !reversing && traveled >= total -> when (plan.loopMode) {
                                    LoopMode.STOP -> { traveled = total; arrived = true }
                                    LoopMode.RESTART -> { traveled %= total; laps++ }
                                    LoopMode.REVERSE -> { traveled = total - (traveled - total); reversing = true; laps++ }
                                }
                                reversing && traveled <= 0 -> {
                                    traveled = -traveled
                                    reversing = false
                                    laps++
                                }
                            }
                            traveled = traveled.coerceIn(0.0, total.coerceAtLeast(0.0))
                            val sample = route.sampleAt(traveled)
                            val bearing = if (reversing) (sample.bearing + 180f) % 360f else sample.bearing
                            val moving = !paused && !arrived
                            engine.push(
                                sample.position,
                                bearing,
                                if (moving) speedKmh / 3.6f else 0f,
                                settings.accuracyMeters,
                            )
                            SimulationState(
                                status = when {
                                    arrived -> SimStatus.ARRIVED
                                    paused -> SimStatus.PAUSED
                                    else -> SimStatus.RUNNING
                                },
                                plan = plan,
                                position = sample.position,
                                bearing = bearing,
                                traveledMeters = traveled,
                                totalMeters = total,
                                speedKmh = speedKmh,
                                laps = laps,
                                reversing = reversing,
                            )
                        }
                    }
                } catch (e: SecurityException) {
                    fail(e)
                    return@launch
                }
                if (!isActive) break
                SimulationController.publish(state)
                updateNotification(state)
                delay(nextTickMs(plan, state, settings.updateIntervalMs))
            }
        }
    }

    private fun fail(e: Exception) {
        SimulationController.reportError(e.message ?: "Could not mock location")
        scope.launch(Dispatchers.Main) { shutdown() }
    }

    /** Keeps the CPU awake so updates stay on schedule with the screen off. */
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GeoForge:simulation")
            .apply {
                setReferenceCounted(false)
                acquire(12 * 60 * 60 * 1000L) // safety cap; released on stop
            }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    /** Shows the floating card while GeoForge itself is in the background. */
    private fun watchOverlay() {
        overlayJob?.cancel()
        val settingsFlow = (application as GeoForgeApp).container.settings.settings
        overlayJob = scope.launch(Dispatchers.Main) {
            combine(settingsFlow, AppVisibility.inForeground) { s, fg -> s to fg }.collect { (s, fg) ->
                if (s.floatingWindow && !fg) floating.show(s.themeMode) else floating.hide()
            }
        }
    }

    private fun shutdown() {
        overlayJob?.cancel()
        overlayJob = null
        floating.hide()
        releaseWakeLock()
        job?.cancel()
        job = null
        engine.stop()
        SimulationController.publish(SimulationState())
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        overlayJob?.cancel()
        floating.hide()
        releaseWakeLock()
        job?.cancel()
        engine.stop()
        if (SimulationController.state.value.isActive) SimulationController.publish(SimulationState())
        scope.cancel()
        super.onDestroy()
    }

    private fun updateNotification(state: SimulationState) {
        // Only refresh when the visible text changes, at most every ~10 m of progress.
        val key = "${state.status}-${(state.traveledMeters / 10).toInt()}"
        if (key == lastNotificationKey) return
        lastNotificationKey = key
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(state))
    }

    private fun buildNotification(state: SimulationState): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        fun action(action: String, code: Int) = PendingIntent.getService(
            this, code,
            Intent(this, MockLocationService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val (title, text) = when (val plan = state.plan) {
            is SimulationPlan.Point -> "Location mocked" to (plan.label ?: plan.position.format())
            is SimulationPlan.Route -> when (state.status) {
                SimStatus.ARRIVED -> "Arrived at destination" to "Holding final position"
                SimStatus.PAUSED -> "Route paused" to "${Format.distance(state.remainingMeters)} remaining"
                else -> "Following route" to
                    "${state.speedKmh.toInt()} km/h · ${Format.distance(state.remainingMeters)} remaining"
            }
            null -> "GeoForge" to "Starting…"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_location)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .apply {
                if (state.plan is SimulationPlan.Route && state.status != SimStatus.ARRIVED) {
                    setProgress(1000, (state.progress * 1000).toInt(), false)
                    addAction(
                        0,
                        if (state.status == SimStatus.PAUSED) "Resume" else "Pause",
                        action(ACTION_PAUSE, 1),
                    )
                }
            }
            .addAction(0, "Stop", action(ACTION_STOP, 2))
            .build()
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { description = getString(R.string.notification_channel_description) }
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_START = "geoforge.action.START"
        const val ACTION_STOP = "geoforge.action.STOP"
        const val ACTION_PAUSE = "geoforge.action.PAUSE"
        private const val CHANNEL_ID = "simulation"
        private const val NOTIFICATION_ID = 42
        private const val MIN_TICK_MS = 100L
    }

    /**
     * With a route resolution, tick often enough that consecutive fixes are about
     * [SimulationPlan.Route.spacingMeters] apart, but never slower than the update interval
     * and never faster than [MIN_TICK_MS].
     */
    private fun nextTickMs(plan: SimulationPlan, state: SimulationState, intervalMs: Long): Long {
        val spacing = (plan as? SimulationPlan.Route)?.spacingMeters ?: return intervalMs
        if (state.status != SimStatus.RUNNING || state.speedKmh <= 0f) return intervalMs
        val ms = (spacing / (state.speedKmh / 3.6) * 1000).toLong()
        return ms.coerceIn(MIN_TICK_MS, intervalMs.coerceAtLeast(MIN_TICK_MS))
    }
}

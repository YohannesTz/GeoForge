package com.github.yohannestz.geoforge.mock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.Process;
import android.os.SystemClock;

import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;

import com.github.yohannestz.geoforge.R;
import com.github.yohannestz.geoforge.core.Bg;
import com.github.yohannestz.geoforge.core.Format;
import com.github.yohannestz.geoforge.core.RoutePath;
import com.github.yohannestz.geoforge.data.settings.AppSettings;
import com.github.yohannestz.geoforge.data.settings.Settings;
import com.github.yohannestz.geoforge.MainActivity;

import java.util.function.Consumer;

/** Foreground service that pushes the simulated position on its own thread. */
public final class MockLocationService extends Service {
    public static final String ACTION_START = "geoforge.action.START";
    public static final String ACTION_STOP = "geoforge.action.STOP";
    public static final String ACTION_PAUSE = "geoforge.action.PAUSE";
    private static final String CHANNEL_ID = "simulation";
    private static final int NOTIFICATION_ID = 42;
    private static final long MIN_TICK_MS = 100;

    private HandlerThread thread;
    private Handler loop;
    private MockLocationEngine engine;
    private FloatingProgressWindow floating;
    private PowerManager.WakeLock wakeLock;
    private String lastNotificationKey;
    private Tick tick;

    private final Consumer<AppSettings> settingsListener = s -> updateOverlay();
    private final Consumer<Boolean> visibilityListener = fg -> updateOverlay();
    private boolean watching;

    @Override
    public void onCreate() {
        super.onCreate();
        engine = new MockLocationEngine(this);
        createChannel();
        floating = new FloatingProgressWindow(this, SimulationController::togglePause, this::shutdown);
        thread = new HandlerThread("geoforge-sim", Process.THREAD_PRIORITY_FOREGROUND);
        thread.start();
        loop = new Handler(thread.getLooper());
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_START.equals(action)) {
            SimulationPlan plan = SimulationController.pendingPlan;
            if (plan == null) {
                stopSelf();
                return START_NOT_STICKY;
            }
            int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ? ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION : 0;
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(SimulationState.of(SimStatus.STARTING, plan)), type);
            acquireWakeLock();
            watchOverlay();
            run(plan);
        } else if (ACTION_PAUSE.equals(action)) {
            SimulationController.togglePause();
        } else if (ACTION_STOP.equals(action)) {
            shutdown();
        } else {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void run(SimulationPlan plan) {
        if (tick != null) tick.cancelled = true;
        loop.removeCallbacksAndMessages(null);
        tick = new Tick(plan, Settings.get(this).current());
        loop.post(tick);
    }

    /** One step of the simulation; reposts itself until cancelled. Runs on the simulation thread. */
    private final class Tick implements Runnable {
        final SimulationPlan plan;
        final AppSettings settings;
        final RoutePath path;
        final double total;
        volatile boolean cancelled;
        boolean started, arrived, reversing;
        double traveled;
        int laps;
        long last = SystemClock.elapsedRealtime();

        Tick(SimulationPlan plan, AppSettings settings) {
            this.plan = plan;
            this.settings = settings;
            path = plan instanceof SimulationPlan.Route ? new RoutePath(((SimulationPlan.Route) plan).points) : null;
            total = path == null ? 0 : path.lengthMeters();
        }

        @Override
        public void run() {
            if (cancelled) return;
            if (!started) {
                started = true;
                try {
                    engine.start();
                } catch (Exception e) {
                    fail(e);
                    return;
                }
                last = SystemClock.elapsedRealtime();
            }
            long now = SystemClock.elapsedRealtime();
            double dt = (now - last) / 1000.0;
            last = now;
            boolean paused = SimulationController.paused;
            float speedKmh = SimulationController.speedKmh;
            SimulationState state;
            try {
                if (plan instanceof SimulationPlan.Point) {
                    SimulationPlan.Point p = (SimulationPlan.Point) plan;
                    engine.push(p.position, 0f, 0f, settings.accuracyMeters);
                    state = new SimulationState(SimStatus.RUNNING, plan, p.position, 0f, 0, 0, 0f, 0, false);
                } else {
                    SimulationPlan.Route route = (SimulationPlan.Route) plan;
                    if (!paused && !arrived) {
                        double step = speedKmh / 3.6 * dt;
                        traveled += reversing ? -step : step;
                    }
                    if (total <= 0) {
                        traveled = 0;
                        arrived = true;
                    } else if (!reversing && traveled >= total) {
                        switch (route.loopMode) {
                            case STOP: traveled = total; arrived = true; break;
                            case RESTART: traveled %= total; laps++; break;
                            case REVERSE: traveled = total - (traveled - total); reversing = true; laps++; break;
                        }
                    } else if (reversing && traveled <= 0) {
                        traveled = -traveled;
                        reversing = false;
                        laps++;
                    }
                    traveled = Math.max(0, Math.min(Math.max(0, total), traveled));
                    RoutePath.Sample sample = path.sampleAt(traveled);
                    float bearing = reversing ? (sample.bearing + 180f) % 360f : sample.bearing;
                    boolean moving = !paused && !arrived;
                    engine.push(sample.position, bearing, moving ? speedKmh / 3.6f : 0f, settings.accuracyMeters);
                    SimStatus status = arrived ? SimStatus.ARRIVED : paused ? SimStatus.PAUSED : SimStatus.RUNNING;
                    state = new SimulationState(status, plan, sample.position, bearing, traveled, total, speedKmh, laps, reversing);
                }
            } catch (SecurityException e) {
                fail(e);
                return;
            }
            if (cancelled) return;
            SimulationController.publish(state);
            updateNotification(state);
            loop.postDelayed(this, nextTickMs(plan, state, settings.updateIntervalMs));
        }
    }

    /**
     * With a route resolution, tick often enough that consecutive fixes are about spacingMeters apart, but never slower
     * than the update interval and never faster than MIN_TICK_MS.
     */
    private static long nextTickMs(SimulationPlan plan, SimulationState state, long intervalMs) {
        if (!(plan instanceof SimulationPlan.Route)) return intervalMs;
        Double spacing = ((SimulationPlan.Route) plan).spacingMeters;
        if (spacing == null || state.status != SimStatus.RUNNING || state.speedKmh <= 0f) return intervalMs;
        long ms = (long) (spacing / (state.speedKmh / 3.6) * 1000);
        return Math.max(MIN_TICK_MS, Math.min(Math.max(MIN_TICK_MS, intervalMs), ms));
    }

    private void fail(Exception e) {
        SimulationController.reportError(e.getMessage() != null ? e.getMessage() : "Could not mock location");
        Bg.MAIN.post(this::shutdown);
    }

    /** Keeps the CPU awake so updates stay on schedule with the screen off. */
    private void acquireWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) return;
        wakeLock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GeoForge:simulation");
        wakeLock.setReferenceCounted(false);
        wakeLock.acquire(12 * 60 * 60 * 1000L); // safety cap; released on stop
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        wakeLock = null;
    }

    /** Shows the floating card while GeoForge itself is in the background. */
    private void watchOverlay() {
        if (watching) return;
        watching = true;
        Settings.get(this).listen(settingsListener);
        AppVisibility.listen(visibilityListener);
    }

    private void unwatchOverlay() {
        if (!watching) return;
        watching = false;
        Settings.get(this).unlisten(settingsListener);
        AppVisibility.unlisten(visibilityListener);
    }

    private void updateOverlay() {
        AppSettings s = Settings.get(this).current();
        if (watching && s.floatingWindow && !AppVisibility.inForeground()) floating.show(s.themeMode); else floating.hide();
    }

    private void shutdown() {
        unwatchOverlay();
        floating.hide();
        releaseWakeLock();
        stopLoop();
        SimulationController.publish(SimulationState.IDLE);
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    /** Cancels the tick and stops the providers on the simulation thread, after any push in flight. */
    private void stopLoop() {
        if (tick != null) tick.cancelled = true;
        tick = null;
        loop.removeCallbacksAndMessages(null);
        loop.post(engine::stop);
    }

    @Override
    public void onDestroy() {
        unwatchOverlay();
        floating.hide();
        releaseWakeLock();
        stopLoop();
        thread.quitSafely();
        if (SimulationController.state().isActive()) SimulationController.publish(SimulationState.IDLE);
        super.onDestroy();
    }

    private void updateNotification(SimulationState state) {
        // Only refresh when the visible text changes, at most every ~10 m of progress.
        String key = state.status + "-" + (int) (state.traveledMeters / 10);
        if (key.equals(lastNotificationKey)) return;
        lastNotificationKey = key;
        getSystemService(NotificationManager.class).notify(NOTIFICATION_ID, buildNotification(state));
    }

    private PendingIntent action(String action, int code) {
        return PendingIntent.getService(this, code, new Intent(this, MockLocationService.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification buildNotification(SimulationState state) {
        PendingIntent openApp = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String title, text;
        if (state.plan instanceof SimulationPlan.Point) {
            SimulationPlan.Point p = (SimulationPlan.Point) state.plan;
            title = "Location mocked";
            text = p.label != null ? p.label : p.position.format();
        } else if (state.plan instanceof SimulationPlan.Route) {
            if (state.status == SimStatus.ARRIVED) {
                title = "Arrived at destination";
                text = "Holding final position";
            } else if (state.status == SimStatus.PAUSED) {
                title = "Route paused";
                text = Format.distance(state.remainingMeters()) + " remaining";
            } else {
                title = "Following route";
                text = (int) state.speedKmh + " km/h · " + Format.distance(state.remainingMeters()) + " remaining";
            }
        } else {
            title = "GeoForge";
            text = "Starting…";
        }
        NotificationCompat.Builder b = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_location)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(openApp)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE);
        if (state.plan instanceof SimulationPlan.Route && state.status != SimStatus.ARRIVED) {
            b.setProgress(1000, (int) (state.progress() * 1000), false);
            b.addAction(0, state.status == SimStatus.PAUSED ? "Resume" : "Pause", action(ACTION_PAUSE, 1));
        }
        return b.addAction(0, "Stop", action(ACTION_STOP, 2)).build();
    }

    private void createChannel() {
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(getString(R.string.notification_channel_description));
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }
}

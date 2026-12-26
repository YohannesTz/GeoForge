package com.github.yohannestz.geoforge.core;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** One background pool for network and disk work, and the main-thread handler results come back on. */
public final class Bg {
    public static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "geoforge-bg");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    public interface Job<T> { T run() throws Exception; }
    public interface Done<T> { void done(T value, Exception error); }

    /** Runs job off the main thread and delivers its result (or error) on the main thread. */
    public static <T> Future<?> run(Job<T> job, Done<T> done) {
        return POOL.submit(() -> {
            T value = null;
            Exception error = null;
            try {
                value = job.run();
            } catch (Exception e) {
                error = e;
            }
            if (Thread.currentThread().isInterrupted()) return;
            T v = value;
            Exception err = error;
            MAIN.post(() -> done.done(v, err));
        });
    }

    public static void execute(Runnable r) { POOL.execute(r); }

    private Bg() {}
}

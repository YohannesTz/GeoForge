package com.github.yohannestz.geoforge.ui.views;

import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.content.Context;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;

import org.telegram.ui.Components.CubicBezierInterpolator;

/**
 * How much movement this phone gets. Battery saver, or a phone with little RAM or few cores, counts as LOW:
 * shorter, plainer transitions. Everything else animates fully.
 */
public final class Motion {
    public static final int LOW = 0, AVERAGE = 1, HIGH = 2;
    public static int level = AVERAGE;

    public static void refresh(Context c) {
        ActivityManager am = c.getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo mem = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mem);
        long gb = mem.totalMem / (1024L * 1024 * 1024);
        int cores = Runtime.getRuntime().availableProcessors();
        level = am.isLowRamDevice() || gb < 3 || cores <= 4 ? LOW : gb >= 6 && cores >= 8 ? HIGH : AVERAGE;
        if (c.getSystemService(PowerManager.class).isPowerSaveMode()) level = LOW;
    }

    public static boolean rich() { return level >= AVERAGE && ValueAnimator.areAnimatorsEnabled(); }
    public static long ms(long v) { return rich() ? v : v * 2 / 3; }

    /** Eases to its latest target while the view draws. Retargeting starts from the current value, so it never jumps. */
    public static final class Value {
        private final View view;
        private final long duration;
        private float from, target, value;
        private long start;

        public Value(View view, long duration, float initial) {
            this.view = view;
            this.duration = duration;
            from = target = value = initial;
        }

        public void snap(float v) { from = target = value = v; }

        public float to(float v) {
            if (!rich()) return from = target = value = v;
            long now = SystemClock.uptimeMillis();
            if (v != target) {
                from = value;
                target = v;
                start = now;
            }
            if (value != target) {
                float t = Math.min(1, (now - start) / (float) duration);
                value = t >= 1 ? target : from + (target - from) * CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(t);
                view.postInvalidateOnAnimation();
            }
            return value;
        }
    }

    private Motion() {}
}

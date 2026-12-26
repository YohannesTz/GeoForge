/*
 * Reduced from Telegram for Android, licensed under GNU GPL v. 2 or later. See LICENSE.
 * Copyright Nikolai Kudashov, 2013-2018.
 */
package org.telegram.messenger;

import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;

public final class AndroidUtilities {
    public static final float density = Resources.getSystem().getDisplayMetrics().density;
    public static final Point displaySize = new Point(Resources.getSystem().getDisplayMetrics().widthPixels, Resources.getSystem().getDisplayMetrics().heightPixels);
    public static final RectF rectTmp = new RectF();
    public static final float touchSlop = dp(8);
    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    public static int dp(float value) { return value == 0 ? 0 : (int) Math.ceil(density * value); }
    public static int dpr(float value) { return value == 0 ? 0 : Math.round(density * value); }
    public static float dpf2(float value) { return density * value; }
    public static float lerp(float a, float b, float f) { return a + f * (b - a); }
    public static int lerp(int a, int b, float f) { return (int) (a + f * (b - a)); }
    public static Typeface getTypeface(String asset) { return medium; }
    public static void runOnUIThread(Runnable r) { handler.post(r); }
    public static void runOnUIThread(Runnable r, long delay) { handler.postDelayed(r, delay); }
    public static void cancelRunOnUIThread(Runnable r) { handler.removeCallbacks(r); }

    public static int getOffsetColor(int color1, int color2, float offset, float alpha) {
        int r = (int) lerp((float) Color.red(color1), Color.red(color2), offset), g = (int) lerp((float) Color.green(color1), Color.green(color2), offset);
        int b = (int) lerp((float) Color.blue(color1), Color.blue(color2), offset), a = (int) lerp((float) Color.alpha(color1), Color.alpha(color2), offset);
        return Color.argb((int) (a * alpha), r, g, b);
    }

    private AndroidUtilities() {}
}

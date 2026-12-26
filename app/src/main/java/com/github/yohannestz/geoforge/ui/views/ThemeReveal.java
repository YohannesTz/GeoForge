package com.github.yohannestz.geoforge.ui.views;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;

import org.telegram.ui.Components.CubicBezierInterpolator;

import java.util.function.Consumer;

/**
 * Telegram-style theme switch. A picture of the window in the old theme is laid over the rebuilt UI and a growing
 * circle is cut out of it from where the change was made. The picture is taken with PixelCopy because the map is a
 * GL surface that View.draw cannot capture, and the circle is cut from the picture (not revealed on the new UI) because
 * a SurfaceView ignores its parents' clipping.
 */
public final class ThemeReveal extends View {
    private static float originX = -1, originY = -1;

    /** Marks where the next theme change comes from: the centre of this view. */
    public static void from(View v) { from(v, 0.5f); }

    /** Marks where the next theme change comes from: a point across this view (0 left, 1 right), vertically centred. */
    public static void from(View v, float across) {
        int[] at = new int[2];
        v.getLocationInWindow(at);
        originX = at[0] + v.getWidth() * across;
        originY = at[1] + v.getHeight() / 2f;
    }

    /** Whether a theme change was marked; clears the mark. */
    private static boolean takeOrigin(float[] out) {
        if (originX < 0) return false;
        out[0] = originX;
        out[1] = originY;
        originX = originY = -1;
        return true;
    }

    public static void clearOrigin() { originX = originY = -1; }

    /**
     * Runs rebuild under a reveal when a change was marked and motion is on; otherwise just rebuilds. rebuild gets a
     * callback to call once the new UI is ready to be shown (for the map: its new style has loaded).
     */
    public static void run(Activity act, ViewGroup root, Consumer<Runnable> rebuild) {
        float[] at = new float[2];
        boolean marked = takeOrigin(at);
        int w = root.getWidth(), h = root.getHeight();
        if (!marked || !Motion.rich() || w == 0 || h == 0) {
            rebuild.accept(() -> {});
            return;
        }
        Bitmap shot;
        try {
            shot = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        } catch (OutOfMemoryError e) {
            rebuild.accept(() -> {});
            return;
        }
        Handler main = new Handler(Looper.getMainLooper());
        Consumer<Bitmap> show = picture -> {
            if (picture == null || !root.isAttachedToWindow()) {
                if (picture != null) picture.recycle();
                rebuild.accept(() -> {});
                return;
            }
            ThemeReveal cover = new ThemeReveal(act, picture, at[0], at[1]);
            root.addView(cover, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            boolean[] started = {false};
            Runnable go = () -> {
                if (started[0]) return;
                started[0] = true;
                cover.start(root);
            };
            // Never wait on the map for long: a slow style just appears under the circle.
            root.postDelayed(go, 700);
            rebuild.accept(go);
            cover.bringToFront();
        };
        try {
            PixelCopy.request(act.getWindow(), shot, result -> {
                if (result != PixelCopy.SUCCESS) {
                    shot.recycle();
                    show.accept(null);
                    return;
                }
                // The window picture has a hole where the map's SurfaceView is; copy that surface and put it under.
                SurfaceView surface = findSurface(root);
                if (surface == null || surface.getWidth() == 0 || !surface.getHolder().getSurface().isValid()) {
                    show.accept(shot);
                    return;
                }
                Bitmap map;
                try {
                    map = Bitmap.createBitmap(surface.getWidth(), surface.getHeight(), Bitmap.Config.ARGB_8888);
                } catch (OutOfMemoryError e) {
                    show.accept(shot);
                    return;
                }
                PixelCopy.request(surface, map, r2 -> {
                    if (r2 == PixelCopy.SUCCESS) {
                        int[] mapAt = new int[2], rootAt = new int[2];
                        surface.getLocationInWindow(mapAt);
                        root.getLocationInWindow(rootAt);
                        Bitmap both = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                        Canvas c = new Canvas(both);
                        c.drawBitmap(map, mapAt[0] - rootAt[0], mapAt[1] - rootAt[1], null);
                        c.drawBitmap(shot, 0, 0, null);
                        shot.recycle();
                        map.recycle();
                        show.accept(both);
                    } else {
                        map.recycle();
                        show.accept(shot);
                    }
                }, main);
            }, main);
        } catch (IllegalArgumentException e) {
            shot.recycle();
            rebuild.accept(() -> {});
        }
    }

    private static SurfaceView findSurface(View v) {
        if (v instanceof SurfaceView) return v.getVisibility() == VISIBLE ? (SurfaceView) v : null;
        if (!(v instanceof ViewGroup)) return null;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            SurfaceView s = findSurface(g.getChildAt(i));
            if (s != null) return s;
        }
        return null;
    }

    private final Bitmap shot;
    private final float x, y, maxR;
    private final Path hole = new Path();
    private float r;

    private ThemeReveal(Context c, Bitmap shot, float x, float y) {
        super(c);
        this.shot = shot;
        this.x = x;
        this.y = y;
        int w = shot.getWidth(), h = shot.getHeight();
        maxR = (float) Math.hypot(Math.max(x, w - x), Math.max(y, h - y));
        setClickable(true); // swallow taps while it runs
    }

    private void start(ViewGroup root) {
        ValueAnimator a = ValueAnimator.ofFloat(0, maxR).setDuration(Motion.ms(450));
        a.setInterpolator(CubicBezierInterpolator.EASE_BOTH);
        a.addUpdateListener(v -> {
            r = (float) v.getAnimatedValue();
            invalidate();
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator z) {
                root.removeView(ThemeReveal.this);
                shot.recycle();
            }
        });
        a.start();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (shot.isRecycled()) return;
        c.save();
        if (r > 0) {
            hole.rewind();
            hole.addCircle(x, y, r, Path.Direction.CW);
            c.clipOutPath(hole);
        }
        c.drawBitmap(shot, 0, 0, null);
        c.restore();
    }
}

package com.github.yohannestz.geoforge.ui.update;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

import com.github.yohannestz.geoforge.ui.views.Motion;
import com.github.yohannestz.geoforge.ui.views.Ui;

import org.telegram.ui.Components.CubicBezierInterpolator;

/**
 * The picture on the update screen, drawn like Telegram's intro: a dark disc with a rocket in flight inside it, stars
 * streaming past, and a ring that fills with the download. When the download is done the rocket launches out of the
 * disc and a new one glides back in. Slow phones get a still rocket.
 */
final class RocketArt extends View {
    private static final float DISC = 70, RING = 82;
    private static final int STARS = 14, LINES = 7;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path(), clip = new Path();
    private final RectF oval = new RectF();
    private final boolean moving = Motion.rich() && ValueAnimator.areAnimatorsEnabled();
    private final int disc = Ui.dark ? 0xFF262626 : 0xFF111111, faint = Ui.dark ? 0xFF3D3D3D : 0xFFDCDCDC;
    private final float[] starX = new float[STARS], starY = new float[STARS], starPhase = new float[STARS];
    private final float[] lineX = new float[LINES], lineLen = new float[LINES], lineSeed = new float[LINES];

    /** -1 idle, else download progress 0..1. */
    private float progress = -1, shownProgress;
    private boolean busy;
    /** Launch: 0 at rest, 1 gone out of the top, then a new rocket returns. */
    private long launchedAt = -1;
    private float speed = 1, travel;
    private long last;

    RocketArt(Context c) {
        super(c);
        setMinimumHeight(Ui.dp(200));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        // Fixed, hand-spread positions around the disc, so the picture is the same every time.
        java.util.Random r = new java.util.Random(7);
        for (int i = 0; i < STARS; i++) {
            double a = (i + r.nextFloat() * 0.6f) / STARS * Math.PI * 2;
            float d = 98 + r.nextFloat() * 32;
            starX[i] = (float) Math.cos(a) * d * 1.15f;
            starY[i] = (float) Math.sin(a) * d * 0.85f;
            starPhase[i] = r.nextFloat();
        }
        for (int i = 0; i < LINES; i++) {
            lineX[i] = -50 + 100f * i / (LINES - 1) + (r.nextFloat() - 0.5f) * 10;
            lineLen[i] = 10 + r.nextFloat() * 14;
            lineSeed[i] = r.nextFloat();
        }
        last = SystemClock.uptimeMillis();
    }

    /** Download progress 0..1, or -1 when not downloading. */
    void setProgress(float p) {
        progress = p;
        busy = p >= 0;
        invalidate();
    }

    /** Sends the rocket up and out of the disc; a new one returns. */
    void launch() {
        launchedAt = SystemClock.uptimeMillis();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float dt = Math.min(64, now - last) / 1000f;
        last = now;
        float t = (now % 100_000) / 1000f;
        // Speed eases towards the target: faster while downloading, fastest during the launch.
        float target = launchedAt >= 0 ? 6 : busy ? 3.2f : 1;
        speed += (target - speed) * Math.min(1, dt * 3);
        travel += speed * dt;
        if (progress >= 0) shownProgress += (progress - shownProgress) * Math.min(1, dt * 8);

        float scale = Math.min(1.25f, Math.min(getWidth() / (float) Ui.dp(300), getHeight() / (float) Ui.dp(230)))
                * getResources().getDisplayMetrics().density;
        c.save();
        c.translate(getWidth() / 2f, getHeight() / 2f);
        c.scale(scale, scale);

        drawStars(c, moving ? t : 0);
        drawRing(c);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(disc);
        c.drawCircle(0, 0, DISC, paint);

        // Inside the disc: the rocket's sky.
        c.save();
        clip.rewind();
        clip.addCircle(0, 0, DISC, Path.Direction.CW);
        c.clipPath(clip);
        drawSpeedLines(c);
        float launch = launchedAt < 0 ? 0 : (now - launchedAt) / (float) Motion.ms(1400);
        float y, x = 0, tilt = 0;
        if (launch > 0 && launch < 0.45f) {
            // Out of the top with a little dip first.
            float k = launch / 0.45f;
            y = -CubicBezierInterpolator.EASE_IN.getInterpolation(k) * 200 + (float) Math.sin(k * Math.PI) * 6;
        } else if (launch >= 0.45f && launch < 1) {
            // A new rocket rises in from below.
            float k = (launch - 0.45f) / 0.55f;
            y = (1 - CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(k)) * 170;
        } else {
            if (launch >= 1) launchedAt = -1;
            y = moving ? (float) Math.sin(t * 2.2) * 3.5f : 0;
            if (busy && moving) {
                x = (float) Math.sin(t * 47) * 0.9f;
                y += (float) Math.cos(t * 53) * 0.7f;
            }
            tilt = moving ? (float) Math.sin(t * 1.3) * 2.5f : 0;
        }
        c.save();
        c.translate(x, y);
        c.rotate(tilt);
        drawRocket(c, moving ? t : 0.4f, launch > 0 && launch < 1 ? 1.7f : busy ? 1.35f : 1);
        c.restore();
        c.restore();

        c.restore();
        if (moving) postInvalidateOnAnimation();
        else if (launchedAt >= 0 && launch < 1) postInvalidateOnAnimation();
    }

    private void drawStars(Canvas c, float t) {
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < STARS; i++) {
            float twinkle = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin((t * 1.6f + starPhase[i]) * Math.PI * 2));
            paint.setColor(Ui.alpha(i % 3 == 0 ? Ui.accent : Ui.onSurface, (i % 3 == 0 ? 0.8f : 0.28f) * twinkle));
            float r = i % 4 == 0 ? 3 : 2;
            if (i % 5 == 0) {
                // A few four-point sparkles.
                float s = 5 * twinkle + 2;
                paint.setStrokeWidth(1.6f);
                paint.setStyle(Paint.Style.STROKE);
                c.drawLine(starX[i] - s, starY[i], starX[i] + s, starY[i], paint);
                c.drawLine(starX[i], starY[i] - s, starX[i], starY[i] + s, paint);
                paint.setStyle(Paint.Style.FILL);
            } else {
                c.drawCircle(starX[i], starY[i], r, paint);
            }
        }
    }

    private void drawRing(Canvas c) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4);
        paint.setColor(faint);
        float show = busy || launchedAt >= 0 ? 1 : 0;
        if (show == 0) return;
        c.drawCircle(0, 0, RING, paint);
        paint.setColor(Ui.accent);
        oval.set(-RING, -RING, RING, RING);
        float sweep = launchedAt >= 0 ? 360 : progress < 0 ? 0 : 360 * Ui.clamp(shownProgress);
        if (sweep > 0) c.drawArc(oval, -90, sweep, false, paint);
    }

    /** Short white streaks falling past the rocket, which make it look like it's climbing. */
    private void drawSpeedLines(Canvas c) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.4f);
        for (int i = 0; i < LINES; i++) {
            float span = 2 * DISC + 40, y = ((travel * 70 + lineSeed[i] * span) % span) - DISC - 20;
            float len = lineLen[i] * (0.6f + speed * 0.4f);
            paint.setColor(Ui.alpha(0xFFFFFFFF, 0.16f + 0.05f * Math.min(4, speed)));
            c.drawLine(lineX[i], y, lineX[i], y + len, paint);
        }
    }

    private void drawRocket(Canvas c, float t, float flameScale) {
        // Flame first, under the body: two flickering teardrops.
        float flicker = 1 + 0.12f * (float) Math.sin(t * 31) + 0.08f * (float) Math.sin(t * 17 + 1);
        float len = 22 * flameScale * flicker;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFF8A1F);
        flame(c, 9.5f, len);
        paint.setColor(0xFFFFD34D);
        flame(c, 5.5f, len * 0.62f);

        // Fins.
        paint.setColor(Ui.accent);
        path.rewind();
        path.moveTo(-12, 4);
        path.cubicTo(-22, 10, -24, 20, -23, 27);
        path.lineTo(-12, 21);
        path.close();
        path.moveTo(12, 4);
        path.cubicTo(22, 10, 24, 20, 23, 27);
        path.lineTo(12, 21);
        path.close();
        c.drawPath(path, paint);

        // Body: a pointed capsule.
        paint.setColor(0xFFFFFFFF);
        path.rewind();
        path.moveTo(0, -40);
        path.cubicTo(13, -30, 15, -12, 13, 21);
        path.lineTo(-13, 21);
        path.cubicTo(-15, -12, -13, -30, 0, -40);
        path.close();
        c.drawPath(path, paint);
        // Nose band.
        paint.setColor(Ui.accent);
        path.rewind();
        path.moveTo(0, -40);
        path.cubicTo(6, -35.5f, 9.6f, -30, 11.4f, -24);
        path.lineTo(-11.4f, -24);
        path.cubicTo(-9.6f, -30, -6, -35.5f, 0, -40);
        path.close();
        c.drawPath(path, paint);
        // Nozzle.
        paint.setColor(0xFFBDBDBD);
        c.drawRoundRect(-8, 20, 8, 25, 2, 2, paint);
        // Window.
        paint.setColor(disc);
        c.drawCircle(0, -6, 6.5f, paint);
        paint.setColor(Ui.alpha(0xFFFFFFFF, 0.9f));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.4f);
        c.drawCircle(0, -6, 6.5f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.alpha(0xFFFFFFFF, 0.55f));
        c.drawCircle(-2, -8, 1.8f, paint);
    }

    private void flame(Canvas c, float half, float len) {
        path.rewind();
        path.moveTo(-half, 23);
        path.cubicTo(-half, 23 + len * 0.45f, -half * 0.3f, 23 + len * 0.8f, 0, 23 + len);
        path.cubicTo(half * 0.3f, 23 + len * 0.8f, half, 23 + len * 0.45f, half, 23);
        path.close();
        c.drawPath(path, paint);
    }
}

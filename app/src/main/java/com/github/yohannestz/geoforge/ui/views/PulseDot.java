package com.github.yohannestz.geoforge.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** A dot with a ring that grows and fades, like a live indicator. Only animates while shown and live. */
public final class PulseDot extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float sizeDp;
    private int color;
    private boolean animate;

    public PulseDot(Context c, float sizeDp) {
        super(c);
        this.sizeDp = sizeDp;
    }

    public void set(int color, boolean animate) {
        if (this.color == color && this.animate == animate) return;
        this.color = color;
        this.animate = animate;
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        int s = Ui.dp(sizeDp * 2.4f);
        setMeasuredDimension(s, s);
    }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Ui.dpf(sizeDp) / 2;
        if (animate && Motion.rich()) {
            float t = (SystemClock.uptimeMillis() % 1100) / 1100f;
            paint.setColor(Ui.alpha(color, 0.45f * (1 - t)));
            c.drawCircle(cx, cy, r * (1 + 1.2f * t), paint);
            postInvalidateOnAnimation();
        }
        paint.setColor(color);
        c.drawCircle(cx, cy, r, paint);
    }
}

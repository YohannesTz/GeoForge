package com.github.yohannestz.geoforge.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** A rounded progress bar: determinate (eases to each new value) or indeterminate (a sliding segment). */
public final class ProgressLine extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Motion.Value shown;
    private final float heightDp;
    private float progress;
    private boolean indeterminate;

    public ProgressLine(Context c, float heightDp) {
        super(c);
        this.heightDp = heightDp;
        shown = new Motion.Value(this, 400, 0);
    }

    public void setIndeterminate(boolean on) {
        if (indeterminate == on) return;
        indeterminate = on;
        invalidate();
    }

    public void setProgress(float p) {
        if (progress == p) return;
        progress = p;
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(heightDp));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), r = h / 2;
        paint.setColor(Ui.fill);
        c.drawRoundRect(0, 0, w, h, r, r, paint);
        paint.setColor(Ui.accent);
        if (indeterminate) {
            float t = (SystemClock.uptimeMillis() % 1400) / 1400f, seg = w * 0.35f, x = -seg + (w + seg) * t;
            c.save();
            c.clipRect(0, 0, w, h);
            c.drawRoundRect(Math.max(0, x), 0, Math.min(w, x + seg), h, r, r, paint);
            c.restore();
            postInvalidateOnAnimation();
        } else {
            float p = shown.to(progress);
            if (p > 0) c.drawRoundRect(0, 0, Math.max(h, w * p), h, r, r, paint);
        }
    }
}

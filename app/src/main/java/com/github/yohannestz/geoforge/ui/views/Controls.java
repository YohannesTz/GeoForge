package com.github.yohannestz.geoforge.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.function.IntConsumer;

/** Material 2 style radio button, switch and slider, each one small view drawn in onDraw. */
public final class Controls {
    public static final class Radio extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Motion.Value dot;
        private boolean checked;

        public Radio(Context c, boolean checked) {
            super(c);
            this.checked = checked;
            dot = new Motion.Value(this, 200, checked ? 1 : 0);
        }

        public void setChecked(boolean on) {
            if (checked == on) return;
            checked = on;
            invalidate();
        }

        @Override
        protected void onMeasure(int w, int h) { setMeasuredDimension(Ui.dp(20), Ui.dp(20)); }

        @Override
        protected void onDraw(Canvas c) {
            float t = dot.to(checked ? 1 : 0), m = getWidth() / 2f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dpf(2));
            paint.setColor(Ui.blend(Ui.alpha(Ui.onSurface, 0.6f), Ui.onSurface, t));
            c.drawCircle(m, m, Ui.dpf(9), paint);
            if (t > 0) {
                paint.setStyle(Paint.Style.FILL);
                c.drawCircle(m, m, Ui.dpf(5) * t, paint);
            }
        }
    }

    public static final class Switch extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Motion.Value pos;
        private boolean checked;

        public Switch(Context c, boolean checked) {
            super(c);
            this.checked = checked;
            pos = new Motion.Value(this, 200, checked ? 1 : 0);
        }

        public void setChecked(boolean on) {
            if (checked == on) return;
            checked = on;
            invalidate();
        }

        @Override
        protected void onMeasure(int w, int h) { setMeasuredDimension(Ui.dp(48), Ui.dp(32)); }

        @Override
        protected void onDraw(Canvas c) {
            float t = pos.to(checked ? 1 : 0), cy = getHeight() / 2f, left = Ui.dpf(10), right = getWidth() - Ui.dpf(10);
            paint.setColor(Ui.blend(Ui.fillStrong, Ui.alpha(Ui.accent, 0.54f), t));
            c.drawRoundRect(left - Ui.dpf(7), cy - Ui.dpf(7), right + Ui.dpf(7), cy + Ui.dpf(7), Ui.dpf(7), Ui.dpf(7), paint);
            float x = Ui.lerp(left, right, t);
            paint.setShadowLayer(Ui.dpf(1.5f), 0, Ui.dpf(1), 0x40000000);
            paint.setColor(Ui.blend(Ui.dark ? 0xFFBDBDBD : 0xFFFAFAFA, Ui.accent, t));
            c.drawCircle(x, cy, Ui.dpf(10), paint);
            paint.clearShadowLayer();
        }
    }

    /** Integer slider; onChange while dragging, onDone when let go. */
    public static final class Slider extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int min, max;
        private final IntConsumer onChange, onDone;
        private int value;

        public Slider(Context c, int min, int max, int value, IntConsumer onChange, IntConsumer onDone) {
            super(c);
            this.min = min;
            this.max = max;
            this.value = value;
            this.onChange = onChange;
            this.onDone = onDone;
        }

        @Override
        protected void onMeasure(int w, int h) { setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(48)); }

        private float left() { return Ui.dpf(10); }
        private float right() { return getWidth() - Ui.dpf(10); }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
            float t = Ui.clamp((e.getX() - left()) / (right() - left()));
            int v = Math.round(min + t * (max - min));
            if (v != value) {
                value = v;
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                onChange.accept(v);
                invalidate();
            }
            if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) onDone.accept(value);
            return true;
        }

        @Override
        protected void onDraw(Canvas c) {
            float cy = getHeight() / 2f, t = (value - min) / (float) (max - min), x = Ui.lerp(left(), right(), t);
            paint.setColor(Ui.fillStrong);
            c.drawRoundRect(left(), cy - Ui.dpf(2), right(), cy + Ui.dpf(2), Ui.dpf(2), Ui.dpf(2), paint);
            paint.setColor(Ui.onSurface);
            c.drawRoundRect(left(), cy - Ui.dpf(2), x, cy + Ui.dpf(2), Ui.dpf(2), Ui.dpf(2), paint);
            c.drawCircle(x, cy, Ui.dpf(10), paint);
        }
    }

    private Controls() {}
}

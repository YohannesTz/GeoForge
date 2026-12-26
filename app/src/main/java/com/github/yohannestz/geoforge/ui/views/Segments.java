package com.github.yohannestz.geoforge.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.function.IntConsumer;

/**
 * Segmented control: grey track with one opaque white pill that slides between options. Track, pill and labels are drawn
 * by this one view, so there is no ripple or shadow to show through a half-transparent tab.
 */
public final class Segments extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String[] names;
    private final IntConsumer onPick;
    private final Motion.Value thumb;
    private int selected;

    public Segments(Context c, String[] names, int selected, IntConsumer onPick) {
        super(c);
        this.names = names;
        this.selected = selected;
        this.onPick = onPick;
        thumb = new Motion.Value(this, 280, selected);
        label.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14, getResources().getDisplayMetrics()));
        label.setTypeface(Ui.SEMIBOLD);
        label.setTextAlign(Paint.Align.CENTER);
        setClickable(true);
        setFocusable(true);
    }

    public int selected() { return selected; }

    /** Changes the selection without calling back; animates unless snap. */
    public void select(int index, boolean animate) {
        selected = index;
        if (!animate) thumb.snap(index);
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(48));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_UP) {
            float pad = Ui.dp(4), w = (getWidth() - 2 * pad) / names.length;
            int at = (int) Math.max(0, Math.min(names.length - 1, (e.getX() - pad) / w));
            if (at != selected) {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                selected = at;
                invalidate();
                onPick.accept(at);
            }
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        float pad = Ui.dp(4), w = (getWidth() - 2 * pad) / names.length, t = thumb.to(selected), x = pad + w * t;
        paint.setColor(Ui.fill);
        c.drawRoundRect(0, 0, getWidth(), getHeight(), Ui.dp(12), Ui.dp(12), paint);
        if (!Ui.dark) paint.setShadowLayer(Ui.dp(1), 0, Ui.dp(0.5f), 0x26000000);
        paint.setColor(Ui.tabSelected);
        c.drawRoundRect(x, pad, x + w, getHeight() - pad, Ui.dp(9), Ui.dp(9), paint);
        paint.clearShadowLayer();
        float baseline = getHeight() / 2f - (label.descent() + label.ascent()) / 2;
        for (int i = 0; i < names.length; i++) {
            // Text colour follows the pill: full ink under it, muted elsewhere.
            float under = Math.max(0, 1 - Math.abs(t - i));
            label.setColor(Ui.blend(Ui.muted, Ui.onSurface, under));
            c.drawText(names[i], pad + w * i + w / 2, baseline, label);
        }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setText(names[selected]);
    }
}

package com.github.yohannestz.geoforge.ui.views;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.ui.Components.CubicBezierInterpolator;

/** A centred dialog card (the Compose AlertDialog): title, content, buttons. Tapping outside or back dismisses. */
public final class Popup extends FrameLayout implements Overlays.Overlay {
    public final LinearLayout body;
    public final LinearLayout buttons;
    private final Overlays host;
    private final LinearLayout card;
    private Runnable onDismiss = () -> {};
    private boolean closing;

    public Popup(Context c, Overlays host, String title, float radiusDp) {
        super(c);
        this.host = host;
        setClickable(true);
        setBackgroundColor(0x52000000);
        card = Ui.column(c);
        card.setBackground(Ui.round(Ui.surface, radiusDp));
        card.setElevation(Ui.dp(24));
        card.setClickable(true);
        TextView t = Ui.h6(c, title);
        if (title.isEmpty()) t.setVisibility(GONE);
        card.addView(t, Ui.lp(Ui.MATCH, Ui.WRAP, 0, 24, 24, 24, 0));
        body = Ui.column(c);
        ScrollView scroll = new ScrollView(c);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(false);
        scroll.addView(body);
        LinearLayout.LayoutParams sp = Ui.lp(Ui.MATCH, 0, 1, 24, title.isEmpty() ? 24 : 16, 24, 0);
        sp.height = Ui.WRAP;
        card.addView(scroll, sp);
        buttons = Ui.row(c);
        card.addView(buttons, Ui.lp(Ui.MATCH, Ui.WRAP, 0, 16, 16, 16, 16));
        LayoutParams p = new LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.CENTER);
        p.setMargins(Ui.dp(28), Ui.dp(48), Ui.dp(28), Ui.dp(48));
        addView(card, p);
        setOnClickListener(v -> dismiss());
    }

    public Popup onDismiss(Runnable r) {
        onDismiss = r;
        return this;
    }

    public void show() {
        host.push(this);
        if (!Motion.rich()) return;
        setBackgroundColor(Color.TRANSPARENT);
        card.setAlpha(0);
        card.setScaleX(0.92f);
        card.setScaleY(0.92f);
        card.animate().alpha(1).scaleX(1).scaleY(1).setDuration(220).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                .withLayer().start();
        fadeScrim(0, 1, 200, null);
    }

    public void dismiss() {
        if (closing) return;
        closing = true;
        Ui.hideKeyboard(this);
        Runnable end = () -> {
            host.remove(this);
            onDismiss.run();
        };
        if (!Motion.rich()) {
            end.run();
            return;
        }
        card.animate().alpha(0).scaleX(0.96f).scaleY(0.96f).setDuration(150).withLayer().start();
        fadeScrim(1, 0, 150, end);
    }

    private void fadeScrim(float from, float to, long ms, Runnable end) {
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(from, to).setDuration(ms);
        a.addUpdateListener(v -> setBackgroundColor(Ui.alpha(0x52000000, (float) v.getAnimatedValue())));
        if (end != null) a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator x) { end.run(); }
        });
        a.start();
    }

    @Override public View view() { return this; }

    @Override
    public boolean onBack() {
        dismiss();
        return true;
    }
}

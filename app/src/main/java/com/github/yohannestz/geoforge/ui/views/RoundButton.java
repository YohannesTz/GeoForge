package com.github.yohannestz.geoforge.ui.views;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Outline;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ProgressBar;

/** Round floating map button: white (dark grey) with a shadow, black (white) when active; can show a spinner. */
public final class RoundButton extends FrameLayout {
    private final ImageView icon;
    private final android.graphics.drawable.GradientDrawable bg;
    private ProgressBar spinner;
    private boolean active;
    private int shownBg;
    private ValueAnimator anim;

    public RoundButton(Context c, int iconRes, String description, OnClickListener l) {
        super(c);
        bg = Ui.circle(Ui.surface);
        shownBg = Ui.surface;
        setBackground(Ui.rippleCircle(bg));
        setElevation(Ui.dp(6));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
        });
        setClipToOutline(true);
        icon = new ImageView(c);
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(Ui.onSurface));
        addView(icon, new LayoutParams(Ui.dp(22), Ui.dp(22), Gravity.CENTER));
        setContentDescription(description);
        setOnClickListener(l);
    }

    public void setIcon(int res) { icon.setImageResource(res); }

    public void setActive(boolean on) {
        if (active == on) return;
        active = on;
        int to = on ? Ui.primary : Ui.surface, from = shownBg;
        icon.setImageTintList(ColorStateList.valueOf(on ? Ui.onPrimary : Ui.onSurface));
        if (anim != null) anim.cancel();
        if (!isAttachedToWindow() || !Motion.rich()) {
            shownBg = to;
            bg.setColor(to);
            return;
        }
        anim = ValueAnimator.ofFloat(0, 1).setDuration(200);
        anim.addUpdateListener(a -> {
            shownBg = Ui.blend(from, to, (float) a.getAnimatedValue());
            bg.setColor(shownBg);
        });
        anim.start();
    }

    public void setBusy(boolean busy) {
        if (busy && spinner == null) {
            spinner = new ProgressBar(getContext());
            spinner.setIndeterminate(true);
            spinner.setIndeterminateTintList(ColorStateList.valueOf(Ui.onSurface));
            addView(spinner, new LayoutParams(Ui.dp(20), Ui.dp(20), Gravity.CENTER));
        }
        if (spinner != null) spinner.setVisibility(busy ? VISIBLE : GONE);
        icon.setVisibility(busy ? INVISIBLE : VISIBLE);
    }

    /** Fades and scales in or out, then hides. */
    public void show(boolean visible) {
        if (visible == (getVisibility() == VISIBLE && getTag() == null)) return;
        animate().cancel();
        if (visible) {
            setTag(null);
            if (getVisibility() != VISIBLE) {
                setAlpha(0);
                setScaleX(0.6f);
                setScaleY(0.6f);
                setVisibility(VISIBLE);
            }
            animate().alpha(1).scaleX(1).scaleY(1).setDuration(Motion.ms(200)).start();
        } else {
            setTag("hiding");
            animate().alpha(0).scaleX(0.6f).scaleY(0.6f).setDuration(Motion.ms(150)).withEndAction(() -> {
                setVisibility(GONE);
                setTag(null);
            }).start();
        }
    }
}

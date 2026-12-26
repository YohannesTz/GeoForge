package com.github.yohannestz.geoforge.ui.views;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * GeoForge's buttons: the full-width 56dp call-to-action (PrimaryButton) and the small round pill (TogglePill).
 * Colour changes animate; disabled buttons turn grey.
 */
public final class Button extends LinearLayout {
    private final ImageView icon;
    private final TextView label;
    private final GradientDrawable bg;
    private int container, content;
    private int shownBg, shownFg, iconRes;
    private ValueAnimator anim;

    private Button(Context c, String text, int iconRes, int container, int content, boolean pill) {
        super(c);
        this.container = container;
        this.content = content;
        setGravity(Gravity.CENTER);
        bg = Ui.round(container, pill ? 100 : 12);
        setBackground(Ui.ripple(bg, pill ? 100 : 12));
        icon = new ImageView(c);
        icon.setVisibility(iconRes == 0 ? GONE : VISIBLE);
        if (iconRes != 0) icon.setImageResource(iconRes);
        this.iconRes = iconRes;
        float iconDp = pill ? 18 : 20;
        addView(icon, Ui.lp((int) iconDp, (int) iconDp, 0, 0, 0, pill ? 8 : 10, 0));
        label = pill ? Ui.subtitle2(c, text) : Ui.text(c, text, 16, content, Ui.BOLD);
        label.setSingleLine(true);
        addView(label, Ui.lp(Ui.WRAP, Ui.WRAP));
        if (pill) setPadding(Ui.dp(14), Ui.dp(9), Ui.dp(14), Ui.dp(9));
        shownBg = container;
        shownFg = content;
        paint(container, content);
    }

    /** Full-width black (white in dark) call-to-action, 56dp tall. */
    public static Button primary(Context c, String text, int iconRes, OnClickListener l) {
        return colored(c, text, iconRes, Ui.primary, Ui.onPrimary, l);
    }

    public static Button colored(Context c, String text, int iconRes, int container, int content, OnClickListener l) {
        Button b = new Button(c, text, iconRes, container, content, false);
        b.setOnClickListener(l);
        b.setMinimumHeight(Ui.dp(56));
        return b;
    }

    /** Selectable pill for options such as "Follow roads". */
    public static Button pill(Context c, String text, int iconRes, boolean selected, OnClickListener l) {
        Button b = new Button(c, text, iconRes, selected ? Ui.primary : Ui.fill, selected ? Ui.onPrimary : Ui.onSurface, true);
        b.setOnClickListener(l);
        return b;
    }

    public void setText(String text) { if (!text.contentEquals(label.getText())) label.setText(text); }

    public void setIcon(int res) {
        if (res == iconRes) return;
        iconRes = res;
        icon.setImageResource(res);
        icon.setVisibility(VISIBLE);
    }

    public void setPillSelected(boolean selected) {
        setColors(selected ? Ui.primary : Ui.fill, selected ? Ui.onPrimary : Ui.onSurface);
    }

    public void setColors(int container, int content) {
        this.container = container;
        this.content = content;
        update();
    }

    @Override
    public void setEnabled(boolean enabled) {
        if (enabled == isEnabled()) return;
        super.setEnabled(enabled);
        update();
    }

    private void update() {
        int toBg = isEnabled() ? container : Ui.fillStrong, toFg = isEnabled() ? content : Ui.muted;
        if (toBg == shownBg && toFg == shownFg) return;
        if (anim != null) anim.cancel();
        int fromBg = shownBg, fromFg = shownFg;
        if (!isAttachedToWindow() || !Motion.rich()) {
            paint(toBg, toFg);
            return;
        }
        anim = ValueAnimator.ofFloat(0, 1).setDuration(180);
        anim.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            paint(Ui.blend(fromBg, toBg, t), Ui.blend(fromFg, toFg, t));
        });
        anim.start();
    }

    private void paint(int bgColor, int fg) {
        shownBg = bgColor;
        shownFg = fg;
        bg.setColor(bgColor);
        label.setTextColor(fg);
        icon.setImageTintList(ColorStateList.valueOf(fg));
    }
}

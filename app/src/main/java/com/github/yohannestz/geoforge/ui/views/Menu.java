package com.github.yohannestz.geoforge.ui.views;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.github.yohannestz.geoforge.R;

import org.telegram.ui.Components.CubicBezierInterpolator;

/** A small dropdown card anchored to a corner (the Compose DropdownMenu). */
public final class Menu extends FrameLayout implements Overlays.Overlay {
    private final Overlays host;
    private final LinearLayout card;
    private boolean closing;

    public Menu(Context c, Overlays host, int topPx, int endPx) {
        super(c);
        this.host = host;
        setClickable(true);
        setBackgroundColor(Color.TRANSPARENT);
        card = Ui.column(c);
        card.setBackground(Ui.round(Ui.surface, 8));
        card.setElevation(Ui.dp(8));
        card.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
        LayoutParams p = new LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.TOP | Gravity.END);
        p.topMargin = topPx;
        p.setMarginEnd(endPx);
        addView(card, p);
        setOnClickListener(v -> dismiss());
    }

    public Menu item(int iconRes, String label, boolean checked, Runnable action) {
        Context c = getContext();
        LinearLayout row = Ui.row(c);
        row.setPadding(Ui.dp(16), 0, Ui.dp(16), 0);
        row.setMinimumHeight(Ui.dp(48));
        row.setBackground(Ui.ripple(Ui.round(Color.TRANSPARENT, 0), 0));
        row.addView(Ui.icon(c, iconRes, Ui.onSurface, 20));
        TextView t = Ui.subtitle2(c, label);
        row.addView(t, Ui.lp(96, Ui.WRAP, 0, 14, 0, 0, 0));
        ImageView check = Ui.icon(c, R.drawable.ic_check, Ui.accent, 18);
        check.setVisibility(checked ? VISIBLE : INVISIBLE);
        check.setContentDescription(checked ? "Selected" : null);
        row.addView(check);
        row.setOnClickListener(v -> {
            action.run();
            dismiss();
        });
        card.addView(row, Ui.lp(Ui.WRAP, Ui.WRAP));
        return this;
    }

    public void show() {
        host.push(this);
        if (!Motion.rich()) return;
        card.setPivotX(Ui.dp(180));
        card.setPivotY(0);
        card.setAlpha(0);
        card.setScaleX(0.85f);
        card.setScaleY(0.85f);
        card.animate().alpha(1).scaleX(1).scaleY(1).setDuration(180).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
    }

    public void dismiss() {
        if (closing) return;
        closing = true;
        if (!Motion.rich()) {
            host.remove(this);
            return;
        }
        card.animate().alpha(0).setDuration(120).withEndAction(() -> host.remove(this)).start();
    }

    @Override public View view() { return this; }

    @Override
    public boolean onBack() {
        dismiss();
        return true;
    }
}

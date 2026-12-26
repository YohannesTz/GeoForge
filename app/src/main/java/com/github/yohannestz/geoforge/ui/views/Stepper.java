package com.github.yohannestz.geoforge.ui.views;

import android.content.Context;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.github.yohannestz.geoforge.R;

/** − value + stepper. */
public final class Stepper extends LinearLayout {
    private final TextView value;

    public Stepper(Context c, Runnable onMinus, Runnable onPlus) {
        super(c);
        setGravity(Gravity.CENTER_VERTICAL);
        addView(step(c, R.drawable.ic_remove, "Slower", onMinus), Ui.lp(40, 40));
        value = Ui.subtitle1(c, "");
        value.setGravity(Gravity.CENTER);
        addView(value, Ui.lp(84, Ui.WRAP, 0, 4, 0, 4, 0));
        addView(step(c, R.drawable.ic_add, "Faster", onPlus), Ui.lp(40, 40));
    }

    private static ImageView step(Context c, int icon, String description, Runnable r) {
        ImageView v = Ui.badgeIcon(c, icon, Ui.fill, Ui.onSurface, 40, 20, -1);
        v.setBackground(Ui.rippleCircle(Ui.circle(Ui.fill)));
        v.setContentDescription(description);
        v.setOnClickListener(x -> r.run());
        return v;
    }

    public void setValue(String s) {
        if (!s.contentEquals(value.getText())) value.setText(s);
    }
}

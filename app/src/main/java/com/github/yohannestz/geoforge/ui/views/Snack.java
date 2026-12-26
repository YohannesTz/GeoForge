package com.github.yohannestz.geoforge.ui.views;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayDeque;

/** One message at a time in a dark rounded bar (the Compose Snackbar), queued, each shown about four seconds. */
public final class Snack extends FrameLayout {
    private final TextView text;
    private final ArrayDeque<String> queue = new ArrayDeque<>();
    private boolean showing;
    private final Runnable hide = this::hideNow;

    public Snack(Context c) {
        super(c);
        text = Ui.body2(c, "");
        text.setTextColor(Ui.onPrimary);
        text.setLineSpacing(Ui.dp(2), 1);
        text.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));
        text.setBackground(Ui.round(Ui.primary, 12));
        text.setElevation(Ui.dp(6));
        LayoutParams p = new LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM);
        p.setMargins(Ui.dp(16), Ui.dp(4), Ui.dp(16), Ui.dp(4));
        addView(text, p);
        setVisibility(GONE);
        text.setOnClickListener(v -> hideNow());
    }

    public void show(String message) {
        queue.add(message);
        if (!showing) next();
    }

    private void next() {
        String m = queue.poll();
        if (m == null) {
            showing = false;
            setVisibility(GONE);
            return;
        }
        showing = true;
        text.setText(m);
        setVisibility(VISIBLE);
        text.setAlpha(0);
        text.setTranslationY(Ui.dp(12));
        text.animate().alpha(1).translationY(0).setDuration(Motion.ms(200)).start();
        postDelayed(hide, Math.max(4000, m.length() * 50L));
    }

    private void hideNow() {
        removeCallbacks(hide);
        text.animate().alpha(0).setDuration(Motion.ms(150)).withEndAction(this::next).start();
    }

    @Override
    public View focusSearch(View focused, int direction) { return null; }
}

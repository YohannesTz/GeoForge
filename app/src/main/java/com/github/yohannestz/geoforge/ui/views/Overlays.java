package com.github.yohannestz.geoforge.ui.views;

import android.view.View;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * Dialogs, menus and pages drawn in the activity's own window (no Dialog window, so they open without delay).
 * The top one gets the back press.
 */
public final class Overlays {
    public interface Overlay {
        View view();
        /** @return true if the back press was used */
        boolean onBack();
    }

    private final FrameLayout host;
    private final List<Overlay> stack = new ArrayList<>();

    public Overlays(FrameLayout host) { this.host = host; }

    public void push(Overlay o) {
        stack.add(o);
        host.addView(o.view(), new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
    }

    public void remove(Overlay o) {
        stack.remove(o);
        host.removeView(o.view());
    }

    public boolean onBack() {
        for (int i = stack.size() - 1; i >= 0; i--) if (stack.get(i).onBack()) return true;
        return false;
    }

    public boolean isEmpty() { return stack.isEmpty(); }
}

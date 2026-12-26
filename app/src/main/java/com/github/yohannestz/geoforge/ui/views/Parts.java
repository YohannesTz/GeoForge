package com.github.yohannestz.geoforge.ui.views;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.github.yohannestz.geoforge.R;

/** Small composite pieces shared by the panels and dialogs. */
public final class Parts {
    /** Selectable card with an icon box, title, subtitle and optional trailing text (TravelOption). */
    public static final class Option extends LinearLayout {
        private final ImageView icon;
        private final TextView title, subtitle, trailing;
        private boolean selected;

        public Option(Context c, int iconRes, String title, String subtitle, OnClickListener l) {
            super(c);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(Ui.dp(14), Ui.dp(10), Ui.dp(14), Ui.dp(10));
            icon = Ui.badgeIcon(c, iconRes, Ui.fill, Ui.onSurface, 40, 22, 10);
            addView(icon, Ui.lp(40, 40));
            LinearLayout texts = Ui.column(c);
            this.title = Ui.subtitle1(c, title);
            this.subtitle = Ui.caption(c, subtitle);
            texts.addView(this.title);
            texts.addView(this.subtitle, Ui.wide(2));
            addView(texts, Ui.lp(0, Ui.WRAP, 1, 14, 0, 8, 0));
            trailing = Ui.subtitle1(c, "");
            trailing.setVisibility(GONE);
            addView(trailing);
            setOnClickListener(l);
            paint();
        }

        public void set(boolean selected, String subtitle, String trailing) {
            if (!subtitle.contentEquals(this.subtitle.getText())) this.subtitle.setText(subtitle);
            this.trailing.setVisibility(trailing == null ? GONE : VISIBLE);
            if (trailing != null && !trailing.contentEquals(this.trailing.getText())) this.trailing.setText(trailing);
            if (this.selected != selected) {
                this.selected = selected;
                paint();
            }
        }

        private void paint() {
            setBackground(Ui.ripple(Ui.outline(selected ? Ui.fill : Ui.surface, selected ? Ui.primary : Ui.divider,
                    selected ? 2 : 1, 14), 14));
            icon.setBackground(Ui.round(selected ? Ui.primary : Ui.fill, 10));
            icon.setImageTintList(android.content.res.ColorStateList.valueOf(selected ? Ui.onPrimary : Ui.onSurface));
            setSelected(selected);
        }
    }

    /** Outlined hint row with a touch icon. */
    public static View hint(Context c, String text) {
        LinearLayout row = Ui.row(c);
        row.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(16));
        row.setBackground(Ui.outline(Ui.surface, Ui.divider, 1, 14));
        row.addView(Ui.icon(c, R.drawable.ic_touch_app, Ui.muted, 24));
        TextView t = Ui.body2(c, text);
        t.setTextColor(Ui.muted);
        row.addView(t, Ui.lp(0, Ui.WRAP, 1, 14, 0, 0, 0));
        return row;
    }

    /** One stat in the trip panel's grey strip: icon, value, label. */
    public static final class Stat extends LinearLayout {
        private final TextView value;

        public Stat(Context c, int iconRes, String label) {
            super(c);
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_HORIZONTAL);
            addView(Ui.icon(c, iconRes, Ui.muted, 18));
            value = Ui.subtitle1(c, "");
            addView(value, Ui.lp(Ui.WRAP, Ui.WRAP, 0, 0, 4, 0, 0));
            addView(Ui.caption(c, label), Ui.lp(Ui.WRAP, Ui.WRAP, 0, 0, 2, 0, 0));
        }

        public void set(String v) { if (!v.contentEquals(value.getText())) value.setText(v); }
    }

    public static View vDivider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(Ui.divider);
        return v;
    }

    public static void copy(Context c, String label, String text) {
        c.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(label, text));
    }

    /** Opens Developer options; when they are not enabled yet, opens About phone and says how to unlock them. */
    public static void openDeveloperOptions(Context c) {
        boolean enabled = Settings.Global.getInt(c.getContentResolver(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1;
        Intent intent;
        if (enabled) {
            intent = new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
        } else {
            Toast.makeText(c, "Tap “Build number” 7 times to enable Developer options", Toast.LENGTH_LONG).show();
            intent = new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS);
        }
        try {
            c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            c.startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }

    private Parts() {}
}

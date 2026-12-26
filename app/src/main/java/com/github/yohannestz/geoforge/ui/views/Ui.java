package com.github.yohannestz.geoforge.ui.views;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.github.yohannestz.geoforge.data.settings.Options.ThemeMode;

/**
 * GeoForge's look, from the Compose Theme.kt: ink-black primary, one green accent, quiet greys, bold type.
 * Colours are static and set once per theme in apply(); views read them when built.
 */
public final class Ui {
    public static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    public static final Typeface SEMIBOLD = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    public static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    public static final Typeface MONO = Typeface.MONOSPACE;
    public static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT, MATCH = ViewGroup.LayoutParams.MATCH_PARENT;

    public static boolean dark;
    // Material 2 colours
    public static int primary, onPrimary, background, surface, onSurface, error, onError;
    // Extended colours
    public static int fill, fillStrong, tabSelected, divider, muted, destination, accent, onAccent, mapRoute, mapCasing, scrim;

    public static boolean isDark(Context c, ThemeMode mode) {
        if (mode == ThemeMode.DARK) return true;
        if (mode == ThemeMode.LIGHT) return false;
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    public static void apply(boolean isDark) {
        dark = isDark;
        if (!isDark) {
            primary = 0xFF111111; onPrimary = Color.WHITE; background = 0xFFF3F3F3; surface = Color.WHITE; onSurface = 0xFF111111;
            error = 0xFFE11900; onError = Color.WHITE;
            fill = 0xFFF1F1F1; fillStrong = 0xFFE4E4E4; tabSelected = Color.WHITE; divider = 0xFFE8E8E8; muted = 0xFF6B6B6B;
            destination = 0xFFFF5A36; accent = 0xFF1DB954; onAccent = Color.WHITE; mapRoute = 0xFF111111; mapCasing = Color.WHITE;
            scrim = 0x14000000;
        } else {
            primary = Color.WHITE; onPrimary = 0xFF111111; background = 0xFF0B0B0B; surface = 0xFF1A1A1A; onSurface = 0xFFF2F2F2;
            error = 0xFFFF6B57; onError = 0xFF111111;
            fill = 0xFF262626; fillStrong = 0xFF333333; tabSelected = 0xFF3D3D3D; divider = 0xFF2A2A2A; muted = 0xFFA0A0A0;
            destination = 0xFFFF7A5C; accent = 0xFF2BD86A; onAccent = 0xFF111111; mapRoute = Color.WHITE; mapCasing = 0xFF111111;
            scrim = 0x33000000;
        }
    }

    public static int dp(float v) { return Math.round(v * Resources.getSystem().getDisplayMetrics().density); }
    public static float dpf(float v) { return v * Resources.getSystem().getDisplayMetrics().density; }
    public static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    public static float clamp(float v) { return Math.max(0, Math.min(1, v)); }

    public static int alpha(int color, float a) {
        return Color.argb(Math.round(Color.alpha(color) * a), Color.red(color), Color.green(color), Color.blue(color));
    }

    public static int blend(int a, int b, float t) {
        return Color.argb((int) lerp(Color.alpha(a), Color.alpha(b), t), (int) lerp(Color.red(a), Color.red(b), t),
                (int) lerp(Color.green(a), Color.green(b), t), (int) lerp(Color.blue(a), Color.blue(b), t));
    }

    // region drawables

    public static GradientDrawable round(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    public static GradientDrawable outline(int fillColor, int strokeColor, float strokeDp, float radiusDp) {
        GradientDrawable d = round(fillColor, radiusDp);
        d.setStroke(dp(strokeDp), strokeColor);
        return d;
    }

    public static GradientDrawable circle(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    /** Pressed feedback clipped to a rounded rectangle. */
    public static Drawable ripple(Drawable content, float radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(alpha(onSurface, 0.10f)), content, round(Color.WHITE, radiusDp));
    }

    public static Drawable rippleCircle(Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(alpha(onSurface, 0.10f)), content, circle(Color.WHITE));
    }

    // endregion

    // region text

    public static TextView text(Context c, CharSequence s, float sizeSp, int color, Typeface face) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        t.setTextColor(color);
        t.setTypeface(face);
        t.setIncludeFontPadding(false);
        return t;
    }

    public static TextView h5(Context c, CharSequence s) {
        TextView t = text(c, s, 24, onSurface, BOLD);
        t.setLetterSpacing(-0.3f / 24);
        return t;
    }

    public static TextView h6(Context c, CharSequence s) {
        TextView t = text(c, s, 20, onSurface, BOLD);
        t.setLetterSpacing(-0.2f / 20);
        return t;
    }

    public static TextView subtitle1(Context c, CharSequence s) { return text(c, s, 16, onSurface, SEMIBOLD); }
    public static TextView subtitle2(Context c, CharSequence s) { return text(c, s, 14, onSurface, SEMIBOLD); }
    public static TextView body1(Context c, CharSequence s) { return text(c, s, 16, onSurface, REGULAR); }
    public static TextView body2(Context c, CharSequence s) { return text(c, s, 14, onSurface, REGULAR); }
    public static TextView caption(Context c, CharSequence s) { return text(c, s, 12, muted, SEMIBOLD); }

    public static TextView overline(Context c, CharSequence s) {
        TextView t = text(c, s, 11, muted, BOLD);
        t.setLetterSpacing(1f / 11);
        return t;
    }

    public static TextView mono(Context c, CharSequence s, float sizeSp, int color) { return text(c, s, sizeSp, color, MONO); }

    public static void lines(TextView t, int max) {
        t.setMaxLines(max);
        t.setEllipsize(TextUtils.TruncateAt.END);
    }

    // endregion

    // region layout

    public static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** Width/height in dp (or WRAP/MATCH), weight, margins in dp. */
    public static LinearLayout.LayoutParams lp(int w, int h, float weight, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w > 0 ? dp(w) : w, h > 0 ? dp(h) : h, weight);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) { return lp(w, h, 0, 0, 0, 0, 0); }

    public static LinearLayout.LayoutParams wide(int topDp) { return lp(MATCH, WRAP, 0, 0, topDp, 0, 0); }

    public static View space(Context c) { return new View(c); }

    // endregion

    // region icons

    public static ImageView icon(Context c, int res, int color, float sizeDp) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(color));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return v;
    }

    /** A 48dp borderless icon button, like Compose's IconButton. */
    public static ImageView iconButton(Context c, int res, int color, float iconDp, String description, View.OnClickListener l) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(color));
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int pad = dp((48 - iconDp) / 2);
        v.setPadding(pad, pad, pad, pad);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(alpha(onSurface, 0.12f)), null, null));
        v.setContentDescription(description);
        v.setOnClickListener(l);
        return v;
    }

    /** An icon inside a filled circle or rounded square. */
    public static ImageView badgeIcon(Context c, int res, int bg, int fg, float boxDp, float iconDp, float radiusDp) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(fg));
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int pad = dp((boxDp - iconDp) / 2);
        v.setPadding(pad, pad, pad, pad);
        v.setBackground(radiusDp < 0 ? circle(bg) : round(bg, radiusDp));
        return v;
    }

    // endregion

    public static void hideKeyboard(View v) {
        v.getContext().getSystemService(InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    private Ui() {}
}

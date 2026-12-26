package com.github.yohannestz.geoforge.map;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Programmatically drawn, theme-coloured marker icons (no bitmap assets). Each name is unique per look. */
final class MarkerIcons {
    static final class Icon {
        final String name;
        final Bitmap bitmap;

        Icon(String name, Bitmap bitmap) {
            this.name = name;
            this.bitmap = bitmap;
        }
    }

    private final float density;
    private final Map<String, Icon> cache = new HashMap<>();

    MarkerIcons(Context context) { density = context.getResources().getDisplayMetrics().density; }

    private float dp(float v) { return v * density; }

    private Icon icon(String name, float wDp, float hDp, Consumer<Canvas> draw) {
        Icon cached = cache.get(name);
        if (cached != null) return cached;
        Bitmap bmp = Bitmap.createBitmap(Math.round(dp(wDp)), Math.round(dp(hDp)), Bitmap.Config.ARGB_8888);
        draw.accept(new Canvas(bmp));
        Icon icon = new Icon("gf-" + name, bmp);
        cache.put(name, icon);
        return icon;
    }

    private static Paint paint(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        return p;
    }

    private static Paint stroke(int color, float width) {
        Paint p = paint(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        return p;
    }

    /** Classic drop pin; anchor at bottom-centre. */
    Icon pin(int color) {
        return icon("pin-" + color, 36, 48, c -> {
            float cx = dp(18), cy = dp(17), r = dp(14);
            c.drawOval(cx - dp(6), dp(44), cx + dp(6), dp(48), paint(Color.argb(60, 0, 0, 0)));
            Path body = new Path();
            body.addCircle(cx, cy, r, Path.Direction.CW);
            body.moveTo(cx - r * 0.62f, cy + r * 0.78f);
            body.lineTo(cx, dp(46));
            body.lineTo(cx + r * 0.62f, cy + r * 0.78f);
            body.close();
            c.drawPath(body, paint(color));
            c.drawPath(body, stroke(Color.WHITE, dp(2)));
            c.drawCircle(cx, cy, dp(5.5f), paint(Color.WHITE));
        });
    }

    /** Pickup-style start: filled circle with a hollow centre; anchor at centre. */
    Icon start(int color, int inner) {
        return icon("start-" + color + "-" + inner, 26, 26, c -> {
            float m = dp(13);
            c.drawCircle(m, m, dp(12), paint(Color.argb(45, 0, 0, 0)));
            c.drawCircle(m, m, dp(11), paint(color));
            c.drawCircle(m, m, dp(4), paint(inner));
        });
    }

    /** Destination: filled square with a hollow centre; anchor at centre. */
    Icon destination(int color, int inner) {
        return icon("dest-" + color + "-" + inner, 26, 26, c -> {
            float pad = dp(2), m = dp(13);
            c.drawRect(pad - dp(1), pad - dp(1), dp(25), dp(25), paint(Color.argb(45, 0, 0, 0)));
            c.drawRect(pad, pad, dp(24), dp(24), paint(color));
            c.drawRect(m - dp(4), m - dp(4), m + dp(4), m + dp(4), paint(inner));
        });
    }

    /** Round badge with a short label (1, 2…); anchor at centre. */
    Icon badge(int color, String label) {
        return icon("badge-" + color + "-" + label, 28, 28, c -> {
            float m = dp(14);
            c.drawCircle(m, m, dp(12.5f), paint(Color.argb(50, 0, 0, 0)));
            c.drawCircle(m, m, dp(11.5f), paint(color));
            c.drawCircle(m, m, dp(11.5f), stroke(Color.WHITE, dp(2.5f)));
            Paint text = paint(Color.WHITE);
            text.setTextSize(dp(label.length() > 1 ? 10 : 12));
            text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            text.setTextAlign(Paint.Align.CENTER);
            c.drawText(label, m, m - (text.descent() + text.ascent()) / 2, text);
        });
    }

    /** Simulated position: halo and dot, with a heading arrow pointing north; the layer rotates it. */
    Icon position(int color, boolean arrow) {
        return icon("pos-" + color + "-" + arrow, 56, 56, c -> {
            float m = dp(28);
            Paint halo = paint(color);
            halo.setAlpha(46);
            c.drawCircle(m, m, dp(24), halo);
            if (arrow) {
                Path p = new Path();
                p.moveTo(m, m - dp(22));
                p.lineTo(m - dp(8), m - dp(9));
                p.lineTo(m + dp(8), m - dp(9));
                p.close();
                c.drawPath(p, paint(color));
            }
            c.drawCircle(m, m, dp(11), paint(Color.WHITE));
            c.drawCircle(m, m, dp(8), paint(color));
        });
    }
}

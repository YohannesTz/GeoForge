package com.github.yohannestz.geoforge.ui.update;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.github.yohannestz.geoforge.BuildConfig;
import com.github.yohannestz.geoforge.core.Bg;
import com.github.yohannestz.geoforge.update.ApkDownloader;
import com.github.yohannestz.geoforge.update.Release;
import com.github.yohannestz.geoforge.update.UpdateChecker;
import com.github.yohannestz.geoforge.ui.views.Motion;
import com.github.yohannestz.geoforge.ui.views.Overlays;
import com.github.yohannestz.geoforge.ui.views.Ui;

import org.telegram.ui.Components.CubicBezierInterpolator;

import java.io.File;
import java.util.List;
import java.util.Locale;

/**
 * "Update available", laid out like an onboarding page: the rocket, the new version, what's new, one wide button.
 * The button downloads the APK (the ring round the rocket fills), the rocket launches, and Android's installer opens.
 */
@SuppressLint("ViewConstructor")
public final class UpdateScreen extends FrameLayout implements Overlays.Overlay {
    private enum State { IDLE, DOWNLOADING, READY, FAILED }

    private final Overlays host;
    private final Release release;
    private final ApkDownloader downloader;
    private final RocketArt art;
    private final ProgressButton button;
    private final TextView status, later;
    private final LinearLayout column;
    private State state = State.IDLE;
    private File apk;
    /** Waiting for the user to allow "Install unknown apps" in Settings. */
    private boolean awaitingPermission;
    private boolean closing;
    private Runnable onClosed;

    public UpdateScreen(Context c, Overlays host, Release release) {
        super(c);
        this.host = host;
        this.release = release;
        downloader = new ApkDownloader(c);
        // The map stays in view behind the rocket and fades into the background where the text and buttons are.
        setBackground(new Fade(Ui.surface));
        setClickable(true);

        column = Ui.column(c);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        art = new RocketArt(c);
        column.addView(art, Ui.lp(Ui.MATCH, 0, 1, 0, 24, 0, 8));

        TextView title = Ui.text(c, "Update available", 26, Ui.onSurface, Ui.BOLD);
        title.setGravity(Gravity.CENTER);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        column.addView(title, Ui.lp(Ui.MATCH, Ui.WRAP, 0, 32, 0, 32, 10));
        TextView sub = Ui.text(c, "GeoForge " + release.version + " is ready to install. You have " + BuildConfig.VERSION_NAME + ".",
                16, Ui.muted, Ui.REGULAR);
        sub.setGravity(Gravity.CENTER);
        sub.setLineSpacing(Ui.dp(3), 1);
        column.addView(sub, Ui.lp(Ui.MATCH, Ui.WRAP, 0, 32, 0, 32, 0));

        View notes = buildNotes(c);
        if (notes != null) column.addView(notes, Ui.lp(Ui.MATCH, Ui.WRAP, 0, 20, 20, 20, 0));

        status = Ui.text(c, "", 14, Ui.muted, Ui.SEMIBOLD);
        status.setGravity(Gravity.CENTER);
        column.addView(status, Ui.lp(Ui.MATCH, Ui.WRAP, 0, 24, 16, 24, 0));

        button = new ProgressButton(c);
        button.setOnClickListener(v -> onButton());
        column.addView(button, Ui.lp(Ui.MATCH, 56, 0, 16, 12, 16, 0));
        later = Ui.text(c, "Later", 15, Ui.muted, Ui.BOLD);
        later.setGravity(Gravity.CENTER);
        later.setMinHeight(Ui.dp(48));
        later.setPadding(Ui.dp(24), 0, Ui.dp(24), 0);
        later.setBackground(Ui.ripple(Ui.round(Color.TRANSPARENT, 12), 12));
        later.setOnClickListener(v -> onLater());
        column.addView(later, Ui.lp(Ui.WRAP, Ui.WRAP, 0, 0, 4, 0, 8));

        ScrollView scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        scroll.addView(column, new LayoutParams(Ui.MATCH, Ui.WRAP));
        addView(scroll, new LayoutParams(Ui.MATCH, Ui.MATCH));
        render();
    }

    private View buildNotes(Context c) {
        List<String> lines = release.noteLines();
        if (lines.isEmpty()) return null;
        LinearLayout card = Ui.column(c);
        card.setBackground(Ui.round(Ui.fill, 18));
        card.setPadding(Ui.dp(18), Ui.dp(14), Ui.dp(18), Ui.dp(16));
        card.addView(Ui.overline(c, "WHAT'S NEW"));
        int shown = 0;
        for (String line : lines) {
            if (shown++ == 8) {
                TextView more = Ui.text(c, "More on GitHub", 14, Ui.onSurface, Ui.BOLD);
                more.setPadding(0, Ui.dp(8), 0, Ui.dp(2));
                more.setOnClickListener(v -> open(release.pageUrl));
                card.addView(more);
                break;
            }
            TextView t = Ui.body2(c, line);
            t.setLineSpacing(Ui.dp(2), 1);
            card.addView(t, Ui.wide(8));
        }
        return card;
    }

    /** Runs when the screen starts to close. */
    public void setOnClosed(Runnable r) { onClosed = r; }

    public void setInsets(int top, int bottom) { column.setPadding(0, top, 0, bottom); }

    public void show() {
        host.push(this);
        if (!Motion.rich()) return;
        setAlpha(0);
        setTranslationY(Ui.dp(40));
        // Start once laid out; the end action pins the final place even if the animation is cut short.
        post(() -> animate().alpha(1).translationY(0).setDuration(380).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                .withEndAction(() -> {
                    setAlpha(1);
                    setTranslationY(0);
                    // The window's opaque region is only recomputed on layout; refresh it at the final place.
                    requestLayout();
                }).start());
    }

    private void close() {
        if (closing) return;
        closing = true;
        downloader.cancel();
        if (onClosed != null) onClosed.run();
        if (!Motion.rich()) {
            host.remove(this);
            return;
        }
        animate().alpha(0).translationY(Ui.dp(40)).setDuration(220).withEndAction(() -> host.remove(this)).start();
    }

    @Override public View view() { return this; }

    @Override
    public boolean onBack() {
        if (state == State.DOWNLOADING) {
            downloader.cancel();
            state = State.IDLE;
            art.setProgress(-1);
            render();
            return true;
        }
        onLater();
        return true;
    }

    /** After returning from Settings: carry on with the install if it is now allowed. */
    public void onResume() {
        if (awaitingPermission && ApkDownloader.canInstall(getContext())) {
            awaitingPermission = false;
            install();
        }
    }

    private void onLater() {
        UpdateChecker.snooze(getContext(), release.version);
        close();
    }

    private void onButton() {
        switch (state) {
            case IDLE:
            case FAILED:
                startDownload();
                break;
            case READY:
                install();
                break;
            default:
                break;
        }
    }

    private void startDownload() {
        state = State.DOWNLOADING;
        button.setProgress(0);
        art.setProgress(0);
        render();
        downloader.start(release, new ApkDownloader.Listener() {
            @Override
            public void onProgress(float f) {
                if (state != State.DOWNLOADING) return;
                button.setProgress(f);
                art.setProgress(Math.max(0, f));
                render();
            }

            @Override
            public void onDone(File file) {
                apk = file;
                state = State.READY;
                art.setProgress(1);
                art.launch();
                render();
                // Let the rocket get away before the installer covers the screen.
                Bg.MAIN.postDelayed(UpdateScreen.this::install, Motion.ms(900));
            }

            @Override
            public void onError(String message) {
                state = State.FAILED;
                art.setProgress(-1);
                status.setText(message);
                render();
            }
        });
    }

    private void install() {
        if (apk == null || closing || !isAttachedToWindow()) return;
        Context c = getContext();
        if (!ApkDownloader.canInstall(c)) {
            awaitingPermission = true;
            status.setText("Allow GeoForge to install apps, then come back");
            status.setVisibility(VISIBLE);
            ApkDownloader.openInstallPermission(c);
            return;
        }
        try {
            ApkDownloader.install(c, apk);
        } catch (Exception e) {
            status.setText("Couldn't open the installer");
        }
    }

    private void render() {
        switch (state) {
            case IDLE:
                button.setLabel(release.apkSize > 0 ? "Update · " + size(release.apkSize) : "Update");
                button.setShimmer(true);
                status.setVisibility(GONE);
                later.setVisibility(VISIBLE);
                break;
            case DOWNLOADING:
                float p = button.progress;
                button.setLabel(p < 0 ? "Downloading…" : "Downloading… " + Math.round(p * 100) + "%");
                button.setShimmer(false);
                status.setVisibility(VISIBLE);
                status.setText(release.apkSize > 0 ? size((long) (Math.max(0, p) * release.apkSize)) + " of " + size(release.apkSize) : "");
                later.setVisibility(INVISIBLE);
                break;
            case READY:
                button.setLabel("Install");
                button.setProgress(-1);
                button.setShimmer(true);
                status.setVisibility(awaitingPermission && !TextUtils.isEmpty(status.getText()) ? VISIBLE : GONE);
                later.setVisibility(VISIBLE);
                break;
            case FAILED:
                button.setLabel("Try again");
                button.setProgress(-1);
                button.setShimmer(false);
                status.setVisibility(VISIBLE);
                later.setVisibility(VISIBLE);
                break;
        }
    }

    private static String size(long bytes) {
        return String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0);
    }

    private void open(String url) {
        if (TextUtils.isEmpty(url)) return;
        try {
            getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception ignored) {
        }
    }

    /** The wide button: fills from the left while downloading, with Telegram's light sweeping over it when idle. */
    private static final class ProgressButton extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Shimmer shimmer = new Shimmer();
        private String label = "";
        private float progress = -1, shown;
        private boolean shine;

        ProgressButton(Context c) {
            super(c);
            text.setTypeface(Ui.BOLD);
            text.setTextSize(Ui.dpf(16));
            text.setTextAlign(Paint.Align.CENTER);
            setBackground(Ui.ripple(Ui.round(Color.TRANSPARENT, 12), 12));
            setFocusable(true);
        }

        void setLabel(String s) {
            if (s.equals(label)) return;
            label = s;
            setContentDescription(s);
            invalidate();
        }

        void setProgress(float p) {
            progress = p;
            invalidate();
        }

        void setShimmer(boolean on) {
            shine = on && Motion.rich();
            setForeground(shine ? shimmer : null);
        }

        @Override
        protected void onDraw(Canvas c) {
            float r = Ui.dpf(12), w = getWidth(), h = getHeight();
            rect.set(0, 0, w, h);
            paint.setColor(Ui.primary);
            c.drawRoundRect(rect, r, r, paint);
            if (progress >= 0) {
                shown += (progress - shown) * 0.25f;
                c.save();
                c.clipRect(0, 0, w * Ui.clamp(shown), h);
                paint.setColor(Ui.accent);
                c.drawRoundRect(rect, r, r, paint);
                c.restore();
                if (Math.abs(progress - shown) > 0.002f) postInvalidateOnAnimation();
            } else {
                shown = 0;
            }
            // The label is white over the green fill and the usual colour over the rest, split at the fill's edge.
            float y = h / 2f - (text.descent() + text.ascent()) / 2f, edge = progress >= 0 ? w * Ui.clamp(shown) : 0;
            c.save();
            c.clipRect(edge, 0, w, h);
            text.setColor(Ui.onPrimary);
            c.drawText(label, w / 2f, y, text);
            c.restore();
            if (edge > 0) {
                c.save();
                c.clipRect(0, 0, edge, h);
                text.setColor(0xFFFFFFFF);
                c.drawText(label, w / 2f, y, text);
                c.restore();
            }
        }
    }

    /** Top to bottom: the map lightly dimmed, then the background colour, solid from a little above the middle. */
    private static final class Fade extends Drawable {
        private final Paint paint = new Paint();
        private final int color;

        Fade(int color) { this.color = color; }

        @Override
        protected void onBoundsChange(android.graphics.Rect b) {
            int[] colors = {Ui.alpha(color, 0.12f), Ui.alpha(color, 0.5f), Ui.alpha(color, 0.94f), color};
            float[] stops = {0, 0.22f, 0.4f, 0.5f};
            paint.setShader(new LinearGradient(0, b.top, 0, b.bottom, colors, stops, Shader.TileMode.CLAMP));
        }

        @Override public void draw(Canvas c) { c.drawRect(getBounds(), paint); }
        @Override public void setAlpha(int a) { paint.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) { paint.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** The light that sweeps over Telegram's start button. */
    private static final class Shimmer extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix matrix = new Matrix();
        private final float size = Ui.dpf(160);
        private final LinearGradient light;

        Shimmer() {
            int shine = Ui.dark ? 0x24000000 : 0x40FFFFFF, none = shine & 0xFFFFFF;
            light = new LinearGradient(0, 0, size, 0, new int[]{none, shine, none}, null, Shader.TileMode.CLAMP);
            paint.setShader(light);
        }

        @Override
        public void draw(Canvas c) {
            float t = (SystemClock.uptimeMillis() % 2800) / 1400f, w = getBounds().width();
            if (t < 1) {
                matrix.setTranslate((w + size) * t - size, 0);
                light.setLocalMatrix(matrix);
                c.drawRoundRect(0, 0, w, getBounds().height(), Ui.dpf(12), Ui.dpf(12), paint);
            }
            invalidateSelf();
        }

        @Override public void setAlpha(int a) { paint.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) { paint.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}

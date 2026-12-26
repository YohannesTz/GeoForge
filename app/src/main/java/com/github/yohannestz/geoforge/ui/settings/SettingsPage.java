package com.github.yohannestz.geoforge.ui.settings;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.PasswordTransformationMethod;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import com.github.yohannestz.geoforge.BuildConfig;
import com.github.yohannestz.geoforge.R;
import com.github.yohannestz.geoforge.core.Bg;
import com.github.yohannestz.geoforge.data.settings.AppSettings;
import com.github.yohannestz.geoforge.data.settings.Options.GoogleMapType;
import com.github.yohannestz.geoforge.data.settings.Options.MapProvider;
import com.github.yohannestz.geoforge.data.settings.Options.OsmStyle;
import com.github.yohannestz.geoforge.data.settings.Options.ThemeMode;
import com.github.yohannestz.geoforge.data.settings.Settings;
import com.github.yohannestz.geoforge.map.GoogleTileSessionManager;
import com.github.yohannestz.geoforge.mock.BackgroundAccess;
import com.github.yohannestz.geoforge.mock.MockLocationEngine;
import com.github.yohannestz.geoforge.ui.views.Button;
import com.github.yohannestz.geoforge.ui.views.Controls;
import com.github.yohannestz.geoforge.ui.views.Motion;
import com.github.yohannestz.geoforge.ui.views.Overlays;
import com.github.yohannestz.geoforge.ui.views.Parts;
import com.github.yohannestz.geoforge.ui.views.Popup;
import com.github.yohannestz.geoforge.ui.views.Segments;
import com.github.yohannestz.geoforge.ui.views.ThemeReveal;
import com.github.yohannestz.geoforge.ui.views.Ui;

import org.telegram.ui.Components.CubicBezierInterpolator;

import java.util.function.Consumer;

/** Settings, as a page that slides over the map. Rebuilt when the theme changes. */
public final class SettingsPage extends FrameLayout implements Overlays.Overlay {
    private static final String DEVELOPER_GITHUB = "https://github.com/yohannesTz";
    private static final String SOURCE_URL = "https://github.com/yohannesTz/Geoforge";
    private static final long[] INTERVALS = {500L, 1000L, 2000L};

    private final Overlays host;
    private final Settings settings;
    private final Consumer<AppSettings> listener = s -> render();
    private final GoogleTileSessionManager tiles = new GoogleTileSessionManager();
    private ScrollView scroll;
    private int topInset, bottomInset;
    private boolean closing;

    // Bound views
    private Segments theme, osmStyle, googleType, interval;
    private Controls.Radio osmRadio, googleRadio;
    private View osmBox, googleBox;
    private EditText key;
    private Button save, test;
    private LinearLayout keyStatus;
    private TextView keyNote, accuracyValue;
    private NavRow battery, mock;
    private TextView floatingSub;
    private Controls.Switch floatingSwitch;
    private boolean keyVisible;
    private int keyTest; // 0 idle, 1 running, 2 ok, 3 failed
    private String keyError = "";

    public SettingsPage(Context c, Overlays host) {
        super(c);
        this.host = host;
        settings = Settings.get(c);
        setClickable(true);
        build();
    }

    public void show() {
        host.push(this);
        settings.listen(listener);
        if (!Motion.rich()) return;
        setAlpha(0);
        setTranslationX(getResources().getDisplayMetrics().widthPixels / 4f);
        animate().alpha(1).translationX(0).setDuration(300).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).withLayer().start();
    }

    public void close() {
        if (closing) return;
        closing = true;
        Ui.hideKeyboard(this);
        settings.unlisten(listener);
        if (!Motion.rich()) {
            host.remove(this);
            return;
        }
        animate().alpha(0).translationX(getResources().getDisplayMetrics().widthPixels / 4f).setDuration(220).withLayer()
                .withEndAction(() -> host.remove(this)).start();
    }

    @Override public View view() { return this; }

    @Override
    public boolean onBack() {
        close();
        return true;
    }

    public void setInsets(int top, int bottom) {
        topInset = top;
        bottomInset = bottom;
        if (scroll != null) scroll.getChildAt(0).setPadding(0, top, 0, bottom + Ui.dp(32));
    }

    /** Called after the theme colours change. */
    public void rebuild() {
        int y = scroll.getScrollY();
        removeAllViews();
        build();
        render();
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    public void onResume() { render(); }

    private void build() {
        Context c = getContext();
        setBackgroundColor(Ui.background);
        scroll = new ScrollView(c);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout page = Ui.column(c);
        page.setPadding(0, topInset, 0, bottomInset + Ui.dp(32));
        scroll.addView(page);
        addView(scroll, new LayoutParams(Ui.MATCH, Ui.MATCH));

        page.addView(Ui.iconButton(c, R.drawable.ic_arrow_back, Ui.onSurface, 24, "Back", v -> close()), Ui.lp(48, 48, 0, 8, 8, 0, 0));
        TextView title = Ui.text(c, "Settings", 32, Ui.onSurface, Ui.BOLD);
        title.setLetterSpacing(-0.5f / 32);
        page.addView(title, Ui.lp(Ui.WRAP, Ui.WRAP, 0, 20, 4, 0, 20));
        AppSettings s = settings.current();

        // Appearance
        LinearLayout appearance = section(c, page, "Appearance", true);
        LinearLayout pad = padded(c, appearance);
        pad.addView(label(c, "Theme"));
        theme = new Segments(c, new String[]{"System", "Light", "Dark"}, s.themeMode.ordinal(),
                i -> {
                    ThemeReveal.from(theme, (i + 0.5f) / 3f);
                    settings.setThemeMode(ThemeMode.values()[i]);
                });
        pad.addView(theme, Ui.wide(0));

        // Map provider
        LinearLayout provider = section(c, page, "Map provider", false);
        osmRadio = new Controls.Radio(c, s.mapProvider == MapProvider.OSM);
        provider.addView(radioItem(c, osmRadio, "OpenStreetMap", "Free. Routing by OSRM, search by Nominatim",
                () -> settings.setMapProvider(MapProvider.OSM)), Ui.wide(0));
        provider.addView(divider(c, 56), Ui.lp(Ui.MATCH, 1, 0, 56, 0, 0, 0));
        googleRadio = new Controls.Radio(c, s.mapProvider == MapProvider.GOOGLE);
        provider.addView(radioItem(c, googleRadio, "Google Maps", "Your own API key for tiles, routing and search",
                () -> settings.setMapProvider(MapProvider.GOOGLE)), Ui.wide(0));
        LinearLayout osm = padded(c, provider);
        osmBox = osm;
        osm.addView(label(c, "Map style"));
        String[] styles = new String[OsmStyle.values().length];
        for (int i = 0; i < styles.length; i++) styles[i] = OsmStyle.values()[i].label;
        osmStyle = new Segments(c, styles, s.osmStyle.ordinal(), i -> settings.setOsmStyle(OsmStyle.values()[i]));
        osm.addView(osmStyle, Ui.wide(0));
        googleBox = buildGoogle(c, padded(c, provider), s);

        // Simulation
        LinearLayout sim = padded(c, section(c, page, "Simulation", false));
        sim.addView(label(c, "Update interval"));
        int sel = 1;
        for (int i = 0; i < INTERVALS.length; i++) if (INTERVALS[i] == s.updateIntervalMs) sel = i;
        interval = new Segments(c, new String[]{"500 ms", "1 s", "2 s"}, sel, i -> settings.setUpdateInterval(INTERVALS[i]));
        sim.addView(interval, Ui.wide(0));
        LinearLayout accRow = Ui.row(c);
        accRow.addView(Ui.subtitle1(c, "Reported accuracy"), Ui.lp(0, Ui.WRAP, 1, 0, 0, 0, 0));
        accuracyValue = Ui.subtitle1(c, Math.round(s.accuracyMeters) + " m");
        accRow.addView(accuracyValue);
        sim.addView(accRow, Ui.wide(16));
        sim.addView(new Controls.Slider(c, 1, 50, Math.round(s.accuracyMeters), v -> accuracyValue.setText(v + " m"),
                v -> settings.setAccuracy(v)), Ui.wide(0));

        // Background
        LinearLayout bg = section(c, page, "Background", false);
        battery = new NavRow(c, 0, "", "", () -> {
            if (BackgroundAccess.isIgnoringBatteryOptimizations(c)) BackgroundAccess.openAppDetails(c);
            else BackgroundAccess.requestIgnoreBatteryOptimizations(c);
        });
        bg.addView(battery, Ui.wide(0));
        bg.addView(divider(c, 70), Ui.lp(Ui.MATCH, 1, 0, 70, 0, 0, 0));
        LinearLayout floating = Ui.row(c);
        floating.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));
        floating.setBackground(Ui.ripple(Ui.round(Color.TRANSPARENT, 0), 0));
        floating.addView(Ui.badgeIcon(c, R.drawable.ic_picture_in_picture_alt, Ui.fill, Ui.onSurface, 40, 24, -1), Ui.lp(40, 40));
        LinearLayout ft = Ui.column(c);
        ft.addView(Ui.subtitle1(c, "Floating progress window"));
        floatingSub = Ui.body2(c, "");
        floatingSub.setTextColor(Ui.muted);
        ft.addView(floatingSub, Ui.wide(2));
        floating.addView(ft, Ui.lp(0, Ui.WRAP, 1, 14, 0, 8, 0));
        floatingSwitch = new Controls.Switch(c, false);
        floating.addView(floatingSwitch);
        floating.setOnClickListener(v -> {
            boolean canOverlay = BackgroundAccess.canDrawOverlays(c);
            boolean enable = !(settings.current().floatingWindow && canOverlay);
            settings.setFloatingWindow(enable);
            if (enable && !canOverlay) BackgroundAccess.requestOverlay(c);
        });
        bg.addView(floating, Ui.wide(0));
        bg.addView(divider(c, 70), Ui.lp(Ui.MATCH, 1, 0, 70, 0, 0, 0));
        bg.addView(new NavRow(c, R.drawable.ic_tune, "App battery settings",
                "On Xiaomi, Samsung and others also allow Autostart / “No restrictions”", () -> BackgroundAccess.openAppDetails(c)), Ui.wide(0));

        // Mock location
        LinearLayout mockSection = section(c, page, "Mock location", false);
        mock = new NavRow(c, 0, "", "Developer options → Select mock location app", () -> Parts.openDeveloperOptions(c));
        mockSection.addView(mock, Ui.wide(0));

        // About
        LinearLayout about = section(c, page, "About", false);
        about.addView(new NavRow(c, R.drawable.ic_info, "About GeoForge", "Version " + BuildConfig.VERSION_NAME + " · developer & source",
                this::showAbout), Ui.wide(0));
    }

    private View buildGoogle(Context c, LinearLayout box, AppSettings s) {
        // Outlined key field with a label in the border, key icon and show/hide.
        FrameLayout field = new FrameLayout(c);
        LinearLayout inner = Ui.row(c);
        inner.setBackground(Ui.outline(Color.TRANSPARENT, Ui.alpha(Ui.onSurface, 0.38f), 1, 12));
        inner.setPadding(Ui.dp(12), 0, 0, 0);
        inner.addView(Ui.icon(c, R.drawable.ic_key, Ui.muted, 24));
        key = new EditText(c);
        key.setBackground(null);
        key.setSingleLine(true);
        key.setTypeface(Ui.MONO);
        key.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        key.setTextColor(Ui.onSurface);
        key.setHintTextColor(Ui.muted);
        key.setHint("Google Maps API key");
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        key.setTransformationMethod(PasswordTransformationMethod.getInstance());
        key.setText(s.googleApiKey);
        key.setPadding(Ui.dp(12), 0, 0, 0);
        key.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence x, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable e) { updateKeyButtons(); }
        });
        key.setOnFocusChangeListener((v, f) -> inner.setBackground(Ui.outline(Color.TRANSPARENT,
                f ? Ui.onSurface : Ui.alpha(Ui.onSurface, 0.38f), f ? 2 : 1, 12)));
        inner.addView(key, Ui.lp(0, Ui.MATCH, 1, 0, 0, 0, 0));
        ImageView eye = Ui.iconButton(c, R.drawable.ic_visibility, Ui.muted, 24, "Show key", null);
        eye.setOnClickListener(v -> {
            keyVisible = !keyVisible;
            key.setTransformationMethod(keyVisible ? null : PasswordTransformationMethod.getInstance());
            key.setSelection(key.length());
            eye.setImageResource(keyVisible ? R.drawable.ic_visibility_off : R.drawable.ic_visibility);
            eye.setContentDescription(keyVisible ? "Hide key" : "Show key");
        });
        inner.addView(eye, Ui.lp(48, 48));
        FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(Ui.MATCH, Ui.dp(56));
        ip.topMargin = Ui.dp(8);
        field.addView(inner, ip);
        TextView floatLabel = Ui.caption(c, "Google Maps API key");
        floatLabel.setBackgroundColor(Ui.surface);
        floatLabel.setPadding(Ui.dp(4), 0, Ui.dp(4), 0);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
        lp.leftMargin = Ui.dp(12);
        field.addView(floatLabel, lp);
        box.addView(field, Ui.wide(0));

        LinearLayout buttons = Ui.row(c);
        save = Button.primary(c, "Save", 0, v -> {
            settings.setGoogleApiKey(key.getText().toString());
            keyTest = 0;
            render();
        });
        test = Button.colored(c, "Test key", 0, Ui.fill, Ui.onSurface, v -> testKey());
        buttons.addView(save, Ui.lp(0, 56, 1, 0, 0, 10, 0));
        buttons.addView(test, Ui.lp(0, 56, 1, 0, 0, 0, 0));
        box.addView(buttons, Ui.wide(12));
        keyStatus = Ui.row(c);
        box.addView(keyStatus, Ui.wide(10));
        keyNote = Ui.caption(c, "");
        box.addView(keyNote, Ui.wide(10));
        box.addView(label(c, "Map type"));
        String[] types = new String[GoogleMapType.values().length];
        for (int i = 0; i < types.length; i++) types[i] = GoogleMapType.values()[i].label;
        googleType = new Segments(c, types, s.googleMapType.ordinal(), i -> settings.setGoogleMapType(GoogleMapType.values()[i]));
        box.addView(googleType, Ui.wide(0));
        return box;
    }

    /** Validates the key by creating a Map Tiles session: the same call the map makes. */
    private void testKey() {
        String k = key.getText().toString().trim();
        keyTest = 1;
        render();
        Bg.run(() -> tiles.session(k, GoogleMapType.ROADMAP, false), (session, e) -> {
            keyTest = session != null ? 2 : 3;
            keyError = e != null && e.getMessage() != null ? e.getMessage() : "Request failed";
            render();
        });
    }

    private void updateKeyButtons() {
        String k = key.getText().toString();
        save.setEnabled(!k.trim().equals(settings.current().googleApiKey));
        test.setEnabled(!k.trim().isEmpty() && keyTest != 1);
    }

    private void render() {
        if (closing) return;
        Context c = getContext();
        AppSettings s = settings.current();
        theme.select(s.themeMode.ordinal(), true);
        osmRadio.setChecked(s.mapProvider == MapProvider.OSM);
        googleRadio.setChecked(s.mapProvider == MapProvider.GOOGLE);
        osmBox.setVisibility(s.mapProvider == MapProvider.OSM ? VISIBLE : GONE);
        googleBox.setVisibility(s.mapProvider == MapProvider.GOOGLE ? VISIBLE : GONE);
        osmStyle.select(s.osmStyle.ordinal(), true);
        googleType.select(s.googleMapType.ordinal(), true);
        updateKeyButtons();
        keyStatus.removeAllViews();
        keyStatus.setVisibility(keyTest == 0 ? GONE : VISIBLE);
        if (keyTest == 1) {
            ProgressBar p = new ProgressBar(c);
            p.setIndeterminateTintList(ColorStateList.valueOf(Ui.onSurface));
            keyStatus.addView(p, Ui.lp(16, 16));
            keyStatus.addView(Ui.body2(c, "Checking key…"), Ui.lp(Ui.WRAP, Ui.WRAP, 0, 8, 0, 0, 0));
        } else if (keyTest >= 2) {
            boolean ok = keyTest == 2;
            int color = ok ? Ui.accent : Ui.error;
            keyStatus.addView(Ui.icon(c, ok ? R.drawable.ic_check_circle : R.drawable.ic_error_outline, color, 18));
            TextView t = Ui.body2(c, ok ? "Key works with Map Tiles API" : keyError);
            t.setTextColor(color);
            keyStatus.addView(t, Ui.lp(0, Ui.WRAP, 1, 8, 0, 0, 0));
        }
        keyNote.setText("Enable Map Tiles API, Routes API and Geocoding API for this key. It's stored only on this device."
                + (s.googleApiKey.trim().isEmpty() ? " Until a key is saved, OpenStreetMap is used." : ""));
        int sel = 1;
        for (int i = 0; i < INTERVALS.length; i++) if (INTERVALS[i] == s.updateIntervalMs) sel = i;
        interval.select(sel, true);

        boolean unrestricted = BackgroundAccess.isIgnoringBatteryOptimizations(c);
        battery.set(unrestricted ? R.drawable.ic_check_circle : R.drawable.ic_battery_alert, unrestricted ? Ui.accent : Ui.error,
                unrestricted ? "Runs in the background" : "Battery optimization is on",
                unrestricted ? "Mocking keeps going with the screen off" : "Tap to allow GeoForge to keep running in the background");
        boolean canOverlay = BackgroundAccess.canDrawOverlays(c);
        floatingSub.setText(!s.floatingWindow ? "Off" : !canOverlay ? "Needs “Display over other apps”. Tap to allow"
                : "Shows trip progress over other apps");
        floatingSwitch.setChecked(s.floatingWindow && canOverlay);
        boolean isMock = MockLocationEngine.isSelectedMockApp(c);
        mock.set(isMock ? R.drawable.ic_check_circle : R.drawable.ic_error_outline, isMock ? Ui.accent : Ui.error,
                isMock ? "GeoForge is the mock location app" : "Not selected as mock location app", null);
    }

    private void showAbout() {
        Context c = getContext();
        Popup p = new Popup(c, host, "", 24);
        LinearLayout b = p.body;
        b.setGravity(Gravity.CENTER_HORIZONTAL);
        b.addView(Ui.badgeIcon(c, R.drawable.ic_place, Ui.primary, Ui.onPrimary, 64, 34, 18), Ui.lp(64, 64));
        b.addView(Ui.h5(c, "GeoForge"), Ui.lp(Ui.WRAP, Ui.WRAP, 0, 0, 14, 0, 0));
        b.addView(Ui.caption(c, "Version " + BuildConfig.VERSION_NAME), Ui.lp(Ui.WRAP, Ui.WRAP, 0, 0, 4, 0, 0));
        TextView blurb = Ui.body2(c, "An ad-free GPS mocking tool. No ads, no tracking, no account.");
        blurb.setGravity(Gravity.CENTER);
        b.addView(blurb, Ui.lp(Ui.MATCH, Ui.WRAP, 0, 0, 12, 0, 0));
        b.addView(Button.primary(c, "Developer on GitHub", R.drawable.ic_person, v -> open(DEVELOPER_GITHUB)), Ui.lp(Ui.MATCH, 56, 0, 0, 20, 0, 0));
        b.addView(Button.colored(c, "Source code", R.drawable.ic_code, Ui.fill, Ui.onSurface, v -> open(SOURCE_URL)),
                Ui.lp(Ui.MATCH, 56, 0, 0, 10, 0, 0));
        TextView close = Ui.text(c, "Close", 16, Ui.muted, Ui.BOLD);
        close.setPadding(Ui.dp(16), Ui.dp(10), Ui.dp(16), Ui.dp(10));
        close.setBackground(Ui.ripple(Ui.round(Color.TRANSPARENT, 8), 8));
        close.setOnClickListener(v -> p.dismiss());
        p.buttons.setGravity(Gravity.CENTER);
        p.buttons.addView(close);
        p.show();
    }

    private void open(String url) {
        try {
            getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception ignored) {
        }
    }

    // region building blocks

    private static LinearLayout section(Context c, LinearLayout page, String title, boolean first) {
        TextView t = Ui.overline(c, title.toUpperCase(java.util.Locale.ROOT));
        page.addView(t, Ui.lp(Ui.WRAP, Ui.WRAP, 0, 20, first ? 0 : 24, 0, 8));
        LinearLayout card = Ui.column(c);
        card.setBackground(Ui.round(Ui.surface, 18));
        card.setPadding(0, Ui.dp(6), 0, Ui.dp(6));
        card.setClipToOutline(true);
        page.addView(card, Ui.lp(Ui.MATCH, Ui.WRAP, 0, 16, 0, 16, 0));
        return card;
    }

    private static LinearLayout padded(Context c, LinearLayout into) {
        LinearLayout p = Ui.column(c);
        p.setPadding(Ui.dp(16), Ui.dp(10), Ui.dp(16), Ui.dp(10));
        into.addView(p, Ui.wide(0));
        return p;
    }

    private static TextView label(Context c, String text) {
        TextView t = Ui.subtitle2(c, text);
        t.setTextColor(Ui.muted);
        t.setPadding(0, Ui.dp(6), 0, Ui.dp(10));
        return t;
    }

    private static View divider(Context c, int startDp) {
        View d = new View(c);
        d.setBackgroundColor(Ui.divider);
        return d;
    }

    private static View radioItem(Context c, Controls.Radio radio, String title, String subtitle, Runnable onClick) {
        LinearLayout row = Ui.row(c);
        row.setPadding(Ui.dp(16), Ui.dp(18), Ui.dp(16), Ui.dp(18));
        row.setBackground(Ui.ripple(Ui.round(Color.TRANSPARENT, 0), 0));
        row.addView(radio);
        LinearLayout texts = Ui.column(c);
        texts.addView(Ui.subtitle1(c, title));
        TextView sub = Ui.body2(c, subtitle);
        sub.setTextColor(Ui.muted);
        texts.addView(sub, Ui.wide(2));
        row.addView(texts, Ui.lp(0, Ui.WRAP, 1, 20, 0, 0, 0));
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    /** Leading icon in a grey circle, title, subtitle, chevron. */
    private static final class NavRow extends LinearLayout {
        private final ImageView icon;
        private final TextView title, subtitle;

        NavRow(Context c, int iconRes, String title, String subtitle, Runnable onClick) {
            super(c);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));
            setBackground(Ui.ripple(Ui.round(Color.TRANSPARENT, 0), 0));
            icon = Ui.badgeIcon(c, iconRes == 0 ? R.drawable.ic_info : iconRes, Ui.fill, Ui.onSurface, 40, 24, -1);
            addView(icon, Ui.lp(40, 40));
            LinearLayout texts = Ui.column(c);
            this.title = Ui.subtitle1(c, title);
            texts.addView(this.title);
            this.subtitle = Ui.body2(c, subtitle);
            this.subtitle.setTextColor(Ui.muted);
            texts.addView(this.subtitle, Ui.wide(2));
            addView(texts, Ui.lp(0, Ui.WRAP, 1, 14, 0, 8, 0));
            addView(Ui.icon(c, R.drawable.ic_keyboard_arrow_right, Ui.muted, 24));
            setOnClickListener(v -> onClick.run());
        }

        void set(int iconRes, int tint, String title, String subtitle) {
            icon.setImageResource(iconRes);
            icon.setImageTintList(ColorStateList.valueOf(tint));
            this.title.setText(title);
            if (subtitle != null) this.subtitle.setText(subtitle);
        }
    }

    // endregion
}

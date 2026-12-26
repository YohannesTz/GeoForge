package com.github.yohannestz.geoforge.update;

import android.content.Context;
import android.content.SharedPreferences;

import com.github.yohannestz.geoforge.BuildConfig;
import com.github.yohannestz.geoforge.core.Bg;
import com.github.yohannestz.geoforge.data.net.Http;

import org.json.JSONObject;

import java.util.Collections;
import java.util.function.Consumer;

/**
 * Asks GitHub for the newest release once per app start. Anything goes wrong (offline, no release yet, rate limit) and
 * it stays quiet: an update check must never get in the way of mocking a location.
 */
public final class UpdateChecker {
    private static final long SNOOZE_MS = 24 * 60 * 60 * 1000L;
    private static boolean checked;

    /** Calls found on the main thread with a release newer than this build, unless "Later" was chosen for it lately. */
    public static void checkOnce(Context context, Consumer<Release> found) {
        if (checked) return;
        checked = true;
        Context app = context.getApplicationContext();
        Bg.run(() -> {
            Object json = Http.getJson(BuildConfig.UPDATE_FEED, Collections.singletonMap("Accept", "application/vnd.github+json"));
            return json instanceof JSONObject ? Release.parse((JSONObject) json) : null;
        }, (release, error) -> {
            if (release == null || Release.compare(release.version, BuildConfig.VERSION_NAME) <= 0) return;
            if (snoozed(app, release.version)) return;
            found.accept(release);
        });
    }

    /** "Later": don't offer this version again for a day. */
    public static void snooze(Context c, String version) {
        prefs(c).edit().putString("snoozed_version", version).putLong("snoozed_at", System.currentTimeMillis()).apply();
    }

    private static boolean snoozed(Context c, String version) {
        SharedPreferences p = prefs(c);
        return version.equals(p.getString("snoozed_version", null))
                && System.currentTimeMillis() - p.getLong("snoozed_at", 0) < SNOOZE_MS;
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("updates", Context.MODE_PRIVATE); }

    private UpdateChecker() {}
}

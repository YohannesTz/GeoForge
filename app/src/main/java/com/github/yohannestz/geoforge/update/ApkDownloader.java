package com.github.yohannestz.geoforge.update;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.core.content.FileProvider;

import com.github.yohannestz.geoforge.core.Bg;
import com.github.yohannestz.geoforge.data.net.Http;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Downloads a release's APK into the cache, checks that it really is a newer GeoForge, and hands it to the installer. */
public final class ApkDownloader {
    public interface Listener {
        /** 0..1, or -1 when the size is unknown. */
        void onProgress(float fraction);
        void onDone(File apk);
        void onError(String message);
    }

    private final Context context;
    private volatile boolean cancelled;

    public ApkDownloader(Context context) { this.context = context.getApplicationContext(); }

    public void cancel() { cancelled = true; }

    public void start(Release release, Listener listener) {
        cancelled = false;
        File dir = new File(context.getCacheDir(), "updates");
        File apk = new File(dir, "GeoForge-" + release.version + ".apk");
        Bg.execute(() -> {
            try {
                // A finished download from earlier is reused if it still checks out.
                if (!(apk.exists() && (release.apkSize <= 0 || apk.length() == release.apkSize) && verify(apk) == null)) {
                    download(release, dir, apk, listener);
                }
                String problem = verify(apk);
                if (problem != null) {
                    //noinspection ResultOfMethodCallIgnored
                    apk.delete();
                    throw new IOException(problem);
                }
                Bg.MAIN.post(() -> { if (!cancelled) listener.onDone(apk); });
            } catch (Exception e) {
                if (cancelled) return;
                String msg = e.getMessage() != null ? e.getMessage() : "Download failed";
                Bg.MAIN.post(() -> listener.onError(msg));
            }
        });
    }

    private void download(Release release, File dir, File apk, Listener listener) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("No room to save the update");
        // Old downloads only take space.
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) //noinspection ResultOfMethodCallIgnored
            f.delete();
        File part = new File(dir, apk.getName() + ".part");
        Request request = new Request.Builder().url(release.apkUrl).build();
        try (Response response = Http.CLIENT.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) throw new IOException("Download failed (HTTP " + response.code() + ")");
            long total = body.contentLength() > 0 ? body.contentLength() : release.apkSize;
            long done = 0, lastPost = 0;
            byte[] buf = new byte[64 * 1024];
            try (InputStream in = body.byteStream(); OutputStream out = new FileOutputStream(part)) {
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (cancelled) throw new IOException("Cancelled");
                    out.write(buf, 0, n);
                    done += n;
                    long now = System.currentTimeMillis();
                    if (now - lastPost > 50) {
                        lastPost = now;
                        float f = total > 0 ? Math.min(1f, done / (float) total) : -1f;
                        Bg.MAIN.post(() -> { if (!cancelled) listener.onProgress(f); });
                    }
                }
            }
            if (total > 0 && done != total) throw new IOException("The download was cut short");
        }
        if (!part.renameTo(apk)) throw new IOException("Couldn't save the update");
        Bg.MAIN.post(() -> { if (!cancelled) listener.onProgress(1f); });
    }

    /** Null when the file is a GeoForge APK newer than this build; otherwise what is wrong with it. */
    private String verify(File apk) {
        PackageManager pm = context.getPackageManager();
        PackageInfo info = pm.getPackageArchiveInfo(apk.getPath(), 0);
        if (info == null) return "The downloaded file isn't a valid app";
        if (!context.getPackageName().equals(info.packageName)) return "The downloaded app isn't GeoForge";
        try {
            PackageInfo self = pm.getPackageInfo(context.getPackageName(), 0);
            if (version(info) <= version(self)) return "The download isn't newer than this version";
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        return null;
    }

    @SuppressWarnings("deprecation")
    private static long version(PackageInfo p) { return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode; }

    /** Whether Android lets GeoForge open the installer ("Install unknown apps"). */
    public static boolean canInstall(Context c) { return c.getPackageManager().canRequestPackageInstalls(); }

    /** Opens the "Install unknown apps" switch for GeoForge. */
    public static void openInstallPermission(Context c) {
        try {
            c.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.getPackageName())));
        } catch (Exception e) {
            c.startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
        }
    }

    /** Hands the APK to Android's installer, which asks the user to confirm. Android itself refuses an APK not signed like this one. */
    public static void install(Context c, File apk) {
        Uri uri = FileProvider.getUriForFile(c, c.getPackageName() + ".updates", apk);
        Intent i = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(i);
    }
}

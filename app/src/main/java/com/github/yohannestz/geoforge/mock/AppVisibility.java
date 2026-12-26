package com.github.yohannestz.geoforge.mock;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Whether any GeoForge activity is visible, process-wide, for the floating window. Main thread only. */
public final class AppVisibility {
    private static final CopyOnWriteArrayList<Consumer<Boolean>> listeners = new CopyOnWriteArrayList<>();
    private static int started;
    private static boolean foreground = true;

    public static void install(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityStarted(Activity a) { if (++started == 1) set(true); }
            @Override public void onActivityStopped(Activity a) { if (--started == 0 && !a.isChangingConfigurations()) set(false); }
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityResumed(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
    }

    public static boolean inForeground() { return foreground; }

    public static void listen(Consumer<Boolean> l) {
        listeners.add(l);
        l.accept(foreground);
    }

    public static void unlisten(Consumer<Boolean> l) { listeners.remove(l); }

    private static void set(boolean v) {
        if (foreground == v) return;
        foreground = v;
        for (Consumer<Boolean> l : listeners) l.accept(v);
    }

    private AppVisibility() {}
}

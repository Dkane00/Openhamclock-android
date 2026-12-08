package io.github.dkane00.openhamclock;

import android.app.UiModeManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;

/** The app's saved settings, with sensible defaults for TVs and for phones/tablets. */
final class Prefs {
    private static final String FILE = "settings";
    private static final String KEY_URL = "server_url";
    private static final String KEY_FIRST_RUN = "first_run";
    private static final String KEY_KEEP_ON = "keep_screen_on";
    private static final String KEY_FULLSCREEN = "fullscreen";
    private static final String KEY_BOOT = "start_at_boot";
    private static final String KEY_ZOOM = "page_zoom";

    static final int ZOOM_MIN = 50;
    static final int ZOOM_MAX = 200;
    static final int ZOOM_STEP = 5;

    private final Context context;
    private final SharedPreferences sp;

    Prefs(Context context) {
        this.context = context.getApplicationContext();
        this.sp = this.context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /** True on Android TV, Google TV and Fire TV. */
    static boolean isTv(Context context) {
        UiModeManager ui = (UiModeManager) context.getSystemService(Context.UI_MODE_SERVICE);
        if (ui != null && ui.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION) {
            return true;
        }
        PackageManager pm = context.getPackageManager();
        return pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
                || pm.hasSystemFeature("amazon.hardware.fire_tv");
    }

    String url() {
        return sp.getString(KEY_URL, context.getString(R.string.default_server_url));
    }

    boolean isFirstRun() {
        return sp.getBoolean(KEY_FIRST_RUN, true);
    }

    void markFirstRunDone() {
        sp.edit().putBoolean(KEY_FIRST_RUN, false).apply();
    }

    boolean keepScreenOn() {
        return sp.getBoolean(KEY_KEEP_ON, true);
    }

    boolean fullscreen() {
        return sp.getBoolean(KEY_FULLSCREEN, true);
    }

    /** Defaults to on for TVs (a shack display), off for phones and tablets. */
    boolean startAtBoot() {
        return sp.getBoolean(KEY_BOOT, isTv(context));
    }

    /**
     * Page size in percent: 100 = normal, smaller fits more on screen. TVs default to 75%,
     * because a 1080p TV gives web pages only 960 px of width at 100%.
     */
    int zoom() {
        return clampZoom(sp.getInt(KEY_ZOOM, isTv(context) ? 75 : 100));
    }

    static int clampZoom(int z) {
        return Math.max(ZOOM_MIN, Math.min(ZOOM_MAX, z));
    }

    void save(String url, boolean keepOn, boolean fullscreen, boolean boot, int zoom) {
        sp.edit()
                .putString(KEY_URL, url)
                .putBoolean(KEY_KEEP_ON, keepOn)
                .putBoolean(KEY_FULLSCREEN, fullscreen)
                .putBoolean(KEY_BOOT, boot)
                .putInt(KEY_ZOOM, clampZoom(zoom))
                .putBoolean(KEY_FIRST_RUN, false)
                .apply();
    }
}

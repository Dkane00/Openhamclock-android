package io.github.dkane00.openhamclock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;

/** Opens the dashboard after the device starts, if "Open when the device starts" is on. */
public class BootReceiver extends BroadcastReceiver {

    /**
     * Some devices (e.g. the NVIDIA Shield) also send "boot completed" to an app right after it
     * is installed or updated, sometimes several times. Only act if the device really started
     * a short while ago.
     */
    private static final long RECENT_BOOT_MS = 5 * 60 * 1000L;

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !"android.intent.action.QUICKBOOT_POWERON".equals(action)) {
            return;
        }
        long upMs = SystemClock.elapsedRealtime();
        Log.i("OpenHamClock", "BootReceiver: " + action + ", device up " + (upMs / 1000) + " s");
        if (upMs > RECENT_BOOT_MS || MainActivity.isOpen()) {
            return;
        }
        if (!new Prefs(context).startAtBoot()) {
            return;
        }
        try {
            Intent launch = new Intent(context, MainActivity.class);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(launch);
        } catch (RuntimeException e) {
            // Android 10+ phones block this unless "Display over other apps" is allowed.
            Log.w("OpenHamClock", "Could not open at boot", e);
        }
    }
}

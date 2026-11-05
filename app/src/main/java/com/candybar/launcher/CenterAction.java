package com.candybar.launcher;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.io.BufferedReader;
import java.io.FileReader;

/**
 * What a long press on the centre (mic) key does. The framework launches
 * com.zmifi.phoneai/.MainActivity on that press; our stub in that package forwards it here.
 */
public final class CenterAction {
    public static final String ACTION_LONG_PRESS = "com.candybar.launcher.CENTER_LONG";
    public static final String TASKS = "tasks", TORCH = "torch", APP = "app", CAMERA = "camera", SETTINGS = "candybar_settings", NONE = "none";
    public static final String[] ALL = {TASKS, TORCH, APP, CAMERA, SETTINGS, NONE};

    private static final String PREF = "center_action", PREF_APP = "center_app";
    private static final String TORCH_LED = "/sys/class/leds/torch-light0/brightness";
    // Broadcasts the stock PhoneWindowManager listens to (it drives the torch LED itself).
    private static final String TORCH_ON = "action.intent.phoneai.flashtorch.open";
    private static final String TORCH_OFF = "action.intent.phoneai.flashtorch.close";

    /**
     * While the key is held the framework restarts the stub on every key repeat (~20/s).
     * Treat a burst as one press: act only after a quiet gap, and keep extending the burst.
     */
    private static final long BURST_GAP_MS = 800;
    private static long lastTrigger;

    private CenterAction() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("candybar", Context.MODE_PRIVATE); }

    public static String current(Context c) { return prefs(c).getString(PREF, TASKS); }

    public static ComponentName app(Context c) {
        String s = prefs(c).getString(PREF_APP, null);
        return s == null ? null : ComponentName.unflattenFromString(s);
    }

    public static void set(Context c, String action, ComponentName app) {
        SharedPreferences.Editor e = prefs(c).edit().putString(PREF, action);
        if (app != null) e.putString(PREF_APP, app.flattenToString());
        e.apply();
    }

    /** Label for the settings list; "app" shows the chosen app's name. */
    public static String label(Context c, String action, AppRepo repo) {
        if (APP.equals(action)) {
            ComponentName cn = app(c);
            if (cn != null) for (AppEntry e : repo.apps()) {
                if (cn.equals(e.component)) return I18n.t("center_app") + ": " + e.label;
            }
            return I18n.t("center_app");
        }
        return I18n.t("center_" + action);
    }

    /** Called for every forwarded trigger; performs the action once per long press. */
    public static void onTrigger(Context c) {
        long now = android.os.SystemClock.uptimeMillis();
        boolean newPress = now - lastTrigger > BURST_GAP_MS;
        lastTrigger = now;
        if (newPress) perform(c);
    }

    public static void perform(Context c) {
        String a = current(c);
        if (TASKS.equals(a)) {
            start(c, new Intent(Intent.ACTION_MAIN).setClassName(c, "com.simple.launcher.Launcher")
                    .putExtra(LauncherActivity.EXTRA_OPEN, LauncherActivity.OPEN_TASKS));
        } else if (TORCH.equals(a)) {
            toggleTorch(c);
        } else if (APP.equals(a)) {
            ComponentName cn = app(c);
            if (cn != null) start(c, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn));
        } else if (CAMERA.equals(a)) {
            start(c, new Intent(c, CameraActivity.class));
        } else if (SETTINGS.equals(a)) {
            start(c, new Intent(Intent.ACTION_MAIN).setClassName(c, "com.simple.launcher.Launcher")
                    .putExtra(LauncherActivity.EXTRA_OPEN, LauncherActivity.OPEN_SETTINGS));
        }
    }

    public static void toggleTorch(Context c) { c.sendBroadcast(new Intent(torchOn() ? TORCH_OFF : TORCH_ON)); }

    public static boolean torchOn() {
        try (BufferedReader r = new BufferedReader(new FileReader(TORCH_LED))) {
            String s = r.readLine();
            return s != null && Integer.parseInt(s.trim()) > 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static void start(Context c, Intent i) {
        try {
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
        } catch (Exception ignored) { }
    }

    /** Receives the long-press forwarded by the phoneai stub. */
    public static final class Receiver extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) { onTrigger(c); }
    }
}

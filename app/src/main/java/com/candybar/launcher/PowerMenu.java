package com.candybar.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.WindowManager;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Our own power-key menu in place of the stock one (GlobalActions: huge rows, the sound row only after scrolling,
 * no matching look). The stock menu belongs to the framework, so it can't be restyled: when the power key is
 * held, PhoneWindowManager broadcasts CLOSE_SYSTEM_DIALOGS with reason "globalactions" and opens its dialog;
 * we catch that broadcast (CandybarService keeps the receiver), close the stock dialog with our own
 * CLOSE_SYSTEM_DIALOGS (it closes itself for any other reason) and show this menu instead.
 *
 * The menu is an overlay window (TYPE_SYSTEM_ALERT), not an activity: it sits above the stock dialog's layer, so
 * the stock dialog doesn't show through while it closes, and no task switch happens: whatever app was in front
 * stays there (an activity started from a service lands on top of home, and closing it went back to standby).
 * Drawn by the current interface's popup (S60 / SE / Maemo) over the dimmed screen.
 *
 * Items: Switch off, Restart, Screenshot, Sound profile (cycles, menu stays), Airplane mode (toggles, menu stays),
 * Lock keypad. Power actions run as root (svc power shutdown / reboot: the framework's clean shutdown).
 */
public final class PowerMenu {
    private static final String REASON_STOCK = "globalactions", REASON_OURS = "candybar_power";
    private static final int OFF = 0, RESTART = 1, SHOT = 2, SOUND = 3, AIRPLANE = 4, LOCK = 5;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static PopupView view;   // the menu on screen, or null
    private static Shell shell;
    private static String shellKey;

    private PowerMenu() { }

    /** Registered by CandybarService (always running), so it works over any app. */
    static BroadcastReceiver register(Context c) {
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override public void onReceive(Context ctx, Intent i) {
                if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) { hide(ctx); return; }
                String reason = i.getStringExtra("reason");
                if (REASON_STOCK.equals(reason)) {
                    Log.i("CANDYBAR", "power menu: replacing the stock one");
                    show(ctx, OFF);
                    // the stock dialog may still be on its way up: close it now and twice more a little later
                    closeStock(ctx, 0);
                    closeStock(ctx, 150);
                    closeStock(ctx, 500);
                } else if (!REASON_OURS.equals(reason)) {
                    hide(ctx);   // home key, recents, an incoming call's UI...: the menu goes away like a system dialog
                }
            }
        };
        IntentFilter f = new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        c.registerReceiver(r, f);
        return r;
    }

    private static void closeStock(final Context c, long delayMs) {
        UI.postDelayed(new Runnable() {
            @Override public void run() {
                c.sendBroadcast(new Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS).putExtra("reason", REASON_OURS));
            }
        }, delayMs);
    }

    // ---------------------------------------------------------------- window

    private static WindowManager wm(Context c) { return (WindowManager) c.getSystemService(Context.WINDOW_SERVICE); }

    /** The interface the launcher shows now (created again only when it changed). */
    private static Shell shell(Context c) {
        SharedPreferences prefs = c.getSharedPreferences("candybar", Context.MODE_PRIVATE);
        I18n.setLang(prefs.getString("lang", "tr".equals(Locale.getDefault().getLanguage()) ? I18n.TR : I18n.EN));
        String id = prefs.getString("shell", Shells.S60);
        String key = id + "/" + prefs.getString("skin_" + id, "");
        if (shell == null || !key.equals(shellKey)) {
            shell = Shells.create(c, id);
            shell.setSkin(prefs.getString("skin_" + id, shell.skinIds()[0]));
            shellKey = key;
        }
        return shell;
    }

    static void show(final Context c, int selected) {
        final Context app = c.getApplicationContext();
        hide(app);
        Popup popup = new Popup(items(app), new Popup.OnPick() {
            @Override public void onPick(int i) { pick(app, i); }
        }).select(selected);
        final PopupView[] self = new PopupView[1];
        PopupView v = new PopupView(app, shell(app), popup, new PopupView.OnClose() {
            // a toggle has already put a new menu in place: only this window goes
            @Override public void onClose() { if (view == self[0]) hide(app); }
        }).dim(0x80000000);
        self[0] = v;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.setTitle("CandybarPowerMenu");
        try {
            wm(app).addView(v, lp);
            view = v;
            v.requestFocus();
        } catch (Exception e) {
            Log.w("CANDYBAR", "power menu window", e);
        }
    }

    static void hide(Context c) {
        PopupView v = view;
        view = null;
        if (v != null) try { wm(c.getApplicationContext()).removeView(v); } catch (Exception ignored) { }
    }

    // ---------------------------------------------------------------- items

    private static String[] items(Context c) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        int mode = am.getRingerMode();
        String profile = mode == AudioManager.RINGER_MODE_SILENT ? I18n.t("set_silent")
                : mode == AudioManager.RINGER_MODE_VIBRATE ? I18n.t("set_vibrate") : I18n.t("set_normal");
        return new String[]{
                I18n.t("power_off"), I18n.t("power_restart"), I18n.t("power_screenshot"),
                I18n.t("quick_sound_profile") + ": " + profile,
                I18n.t("set_airplane") + ": " + (airplane(c) ? I18n.t("on") : I18n.t("off")),
                I18n.t("power_lock")};
    }

    private static boolean airplane(Context c) {
        return android.provider.Settings.Global.getInt(c.getContentResolver(), android.provider.Settings.Global.AIRPLANE_MODE_ON, 0) == 1;
    }

    /** Runs before the menu closes (PopupView closes it after the pick); toggles open a fresh one. */
    private static void pick(final Context c, int i) {
        switch (i) {
            case OFF: background("svc power shutdown"); break;
            case RESTART: background("svc power reboot"); break;
            case SHOT:
                UI.postDelayed(new Runnable() {   // after the menu and the dim are gone
                    @Override public void run() { screenshot(c); }
                }, 600);
                break;
            case SOUND: {
                AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                int m = am.getRingerMode();
                am.setRingerMode(m == AudioManager.RINGER_MODE_NORMAL ? AudioManager.RINGER_MODE_VIBRATE
                        : m == AudioManager.RINGER_MODE_VIBRATE ? AudioManager.RINGER_MODE_SILENT : AudioManager.RINGER_MODE_NORMAL);
                show(c, SOUND);
                break;
            }
            case AIRPLANE: {
                final int v = airplane(c) ? 0 : 1;
                new Thread(new Runnable() {
                    @Override public void run() {
                        RootFs.run("settings put global airplane_mode_on " + v
                                + "; am broadcast -a android.intent.action.AIRPLANE_MODE --ez state " + (v == 1));
                        UI.post(new Runnable() { @Override public void run() { show(c, AIRPLANE); } });
                    }
                }).start();
                break;
            }
            case LOCK:
                c.startActivity(new Intent(c, com.simple.launcher.Launcher.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("candybar.lock", true));
                break;
            default: break;
        }
    }

    private static void background(final String cmd) {
        new Thread(new Runnable() { @Override public void run() { RootFs.run(cmd); } }).start();
    }

    private static void screenshot(Context c) {
        final String name = "Screenshot_" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".png";
        final String dir = "/data/media/0/Pictures/Screenshots";
        final String path = android.os.Environment.getExternalStorageDirectory() + "/Pictures/Screenshots/" + name;
        final Context app = c.getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                // media files belong to media_rw (1023); KitKat's toolbox chown has no -R
                String file = dir + "/" + name;
                RootFs.run("mkdir -p " + dir + " && screencap -p " + file + " && chown 1023:1023 " + dir + " " + file
                        + " && chmod 775 " + dir + " && chmod 664 " + file);
                MediaScan.file(app, new java.io.File(path));
                UI.post(new Runnable() {
                    @Override public void run() { android.widget.Toast.makeText(app, I18n.t("power_shot_saved"), android.widget.Toast.LENGTH_SHORT).show(); }
                });
            }
        }).start();
    }
}

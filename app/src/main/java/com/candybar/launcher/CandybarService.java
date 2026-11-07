package com.candybar.launcher;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

import java.io.BufferedReader;
import java.io.FileReader;

/**
 * Always-on background service:
 *  - hotspot slider: the stock framework only enables the AP by launching the MiFi app, which we
 *    disable, so we watch /sys/mifi_key/state ourselves and drive the Wi-Fi AP;
 *  - hotspot idle: turns the hotspot off after a while without clients.
 */
public final class CandybarService extends Service {
    static final String PREF_AP_IDLE = "ap_idle_min";
    /** Minutes without clients before the hotspot turns itself off; 0 = never. */
    static final int AP_IDLE_DEFAULT = 10;
    private static final String ACTION_AP_CHECK = "com.candybar.launcher.AP_IDLE_CHECK";
    private static final long AP_CHECK_MS = 60000;
    private long apIdleSince;
    private static final String AP_STATE_CHANGED = "android.net.wifi.WIFI_AP_STATE_CHANGED";
    private static final int AP_ENABLED = 13;
    private static final String SLIDER = "/sys/mifi_key/state";
    private static final long POLL_MS = 1000;

    private WifiManager wm;
    private final Handler handler = new Handler();
    private int lastSlider = -1;
    private boolean polling;
    /** Replaces the stock power-key menu (see PowerMenu). */
    private BroadcastReceiver powerMenu;

    /** (Re)start the service so it picks up preference changes. */
    public static void start(Context c) { c.startService(new Intent(c, CandybarService.class)); }

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            checkSlider();
            if (polling) handler.postDelayed(this, POLL_MS);
        }
    };

    /** Hotspot on/off from anywhere (slider, Settings, system): new session, idle check. */
    private final BroadcastReceiver ap = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            // 13 = WIFI_AP_STATE_ENABLED: a new hotspot session (data counters start from here)
            // the replayed (sticky) state when the service (re)starts isn't a new session if one is recorded
            if (i.getIntExtra("wifi_state", 0) == 13
                    && !(isInitialStickyBroadcast() && HotspotInfo.sessionStartMs(c) > 0)) HotspotInfo.sessionStart(c);
            scheduleApCheck();
        }
    };

    public static int apIdleMinutes(Context c) {
        return c.getSharedPreferences("candybar", MODE_PRIVATE).getInt(PREF_AP_IDLE, AP_IDLE_DEFAULT);
    }

    /**
     * While the AP is on, check once a minute (AlarmManager wakes the CPU) whether any client is connected;
     * after apIdleMinutes() with none, turn the hotspot off and give station Wi-Fi back.
     */
    private void scheduleApCheck() {
        android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
        android.app.PendingIntent pi = android.app.PendingIntent.getService(this, 1,
                new Intent(this, CandybarService.class).setAction(ACTION_AP_CHECK), 0);
        am.cancel(pi);
        // runs whenever the hotspot is on: the idle check (if enabled)
        if (!Hotspot.isEnabled(wm)) {
            apIdleSince = 0;
            return;
        }
        if (apIdleSince == 0) apIdleSince = android.os.SystemClock.elapsedRealtime();
        am.set(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, android.os.SystemClock.elapsedRealtime() + AP_CHECK_MS, pi);
    }

    private void checkApIdle() {
        if (!Hotspot.isEnabled(wm)) { apIdleSince = 0; return; }
        if (apIdleMinutes(this) <= 0) { scheduleApCheck(); return; }
        long now = android.os.SystemClock.elapsedRealtime();
        int clients = StatusInfo.countApClients();
        if (clients > 0 || apIdleSince == 0) apIdleSince = now;
        long idleMin = (now - apIdleSince) / 60000;
        Log.i("CANDYBAR", "hotspot clients=" + clients + " idle=" + idleMin + "min");
        if (idleMin >= apIdleMinutes(this)) {
            Log.i("CANDYBAR", "hotspot idle " + idleMin + " min, turning it off");
            apIdleSince = 0;
            Hotspot.switchTo(this, false);
            return;
        }
        scheduleApCheck();
    }

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) setPolling(false);
            else setPolling(true);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        allowSmsWrites(this);
        wm = (WifiManager) getSystemService(WIFI_SERVICE);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screen, f);
        registerReceiver(ap, new IntentFilter(AP_STATE_CHANGED));
        powerMenu = PowerMenu.register(this);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        setPolling(pm.isScreenOn());
        checkSlider(); // apply the slider position at boot
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_AP_CHECK.equals(intent.getAction())) {
            checkApIdle();
            return START_STICKY;
        }
        scheduleApCheck();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        setPolling(false);
        unregisterReceiver(screen);
        unregisterReceiver(ap);
        unregisterReceiver(powerMenu);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private void setPolling(boolean on) {
        if (on == polling) return;
        polling = on;
        handler.removeCallbacks(poll);
        if (on) handler.post(poll);
    }

    private static int readSlider() {
        try (BufferedReader r = new BufferedReader(new FileReader(SLIDER))) {
            String s = r.readLine();
            return s == null ? -1 : Integer.parseInt(s.trim());
        } catch (Exception e) {
            return -1;
        }
    }

    private void checkSlider() {
        int s = readSlider();
        if (s < 0 || s == lastSlider) return;
        boolean first = lastSlider < 0;
        lastSlider = s;
        boolean apOn = Hotspot.isEnabled(wm);
        Log.i("CANDYBAR", "slider=" + s + " apOn=" + apOn);
        if (s == 1 && !apOn) Hotspot.switchTo(this, true);
        else if (s == 0 && apOn && !first) Hotspot.switchTo(this, false); // gives station Wi-Fi back
    }

    /** Starts the service on boot and right after this APK is updated. */
    public static final class Starter extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) { start(c); }
    }

    /**
     * KitKat lets only the default SMS app write to the SMS provider (WRITE_SMS app-op). We keep the stock
     * app as default and allow ourselves the op instead (hidden API; UPDATE_APP_OPS_STATS, a system perm).
     */
    static void allowSmsWrites(android.content.Context ctx) {
        try {
            android.app.AppOpsManager ops = (android.app.AppOpsManager) ctx.getSystemService(android.content.Context.APP_OPS_SERVICE);
            int op = android.app.AppOpsManager.class.getField("OP_WRITE_SMS").getInt(null);
            android.app.AppOpsManager.class.getMethod("setMode", int.class, int.class, String.class, int.class)
                    .invoke(ops, op, android.os.Process.myUid(), ctx.getPackageName(), android.app.AppOpsManager.MODE_ALLOWED);
        } catch (Throwable t) {
            android.util.Log.w("CANDYBAR", "cannot allow WRITE_SMS op", t);
        }
    }
}

package com.candybar.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.telephony.PhoneStateListener;
import android.telephony.ServiceState;
import android.telephony.SignalStrength;
import android.telephony.TelephonyManager;

import java.io.BufferedReader;
import java.io.FileReader;
import java.lang.reflect.Method;

/** Signal / battery / operator / clock state that themes draw in their own status bar. */
public final class StatusInfo {
    public interface Listener { void onStatusChanged(); }

    public int signalLevel = 0;      // 0..4 (Android levels)
    public boolean inService = false;
    public int batteryPercent = 100;
    public boolean charging = false;
    /** Plugged in and the charger reports the battery full (no charging animation then). */
    public boolean full = false;

    /** 4G calling (VoLTE) available, shown as "HD" in the status bars (unless turned off in Settings). */
    public boolean hdVoice() { return CandybarNotifications.hdVoice && showHd; }

    /** Settings > Appearance: network speed in the status bar, the HD label. */
    public static final String PREF_SPEED = "show_speed", PREF_HD = "show_hd";
    public boolean showSpeed = true, showHd = true;
    /** Current download / upload speed, bytes per second (all interfaces). */
    public long rxRate, txRate;
    private long lastRx = -1, lastTx, lastT;
    private final android.os.Handler ticker = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean ticking;

    /**
     * Every 2 s while the hotspot is on or the speed shows: the hotspot device count (a new device used to
     * take up to a minute to appear) and the speed. Redraws only when something shown changed.
     */
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!ticking) return;
            boolean changed = false;
            android.os.PowerManager pm = (android.os.PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            if (pm.isScreenOn()) {
                if (apOn) {
                    int n = countApClients();
                    if (n != apClients) { apClients = n; changed = true; }
                    changed = true;   // session data grows
                }
                if (showSpeed) {
                    long rx = android.net.TrafficStats.getTotalRxBytes(), tx = android.net.TrafficStats.getTotalTxBytes();
                    long t = android.os.SystemClock.elapsedRealtime();
                    if (lastRx >= 0 && t > lastT) {
                        long r = (rx - lastRx) * 1000 / (t - lastT), w = (tx - lastTx) * 1000 / (t - lastT);
                        if (r != rxRate || w != txRate) { rxRate = Math.max(0, r); txRate = Math.max(0, w); changed = true; }
                    }
                    lastRx = rx; lastTx = tx; lastT = t;
                }
            } else {
                lastRx = -1;
            }
            if (changed) listener.onStatusChanged();
            ticker.postDelayed(this, 2000);
        }
    };

    /** Re-read the two switches (Settings changes them) and start / stop the ticker. */
    public void applyPrefs() {
        android.content.SharedPreferences p = ctx.getSharedPreferences("candybar", Context.MODE_PRIVATE);
        showSpeed = p.getBoolean(PREF_SPEED, true);
        showHd = p.getBoolean(PREF_HD, true);
        if (!showSpeed) { rxRate = txRate = 0; lastRx = -1; }
        if (!ticking) { ticking = true; ticker.post(tick); }
    }

    /** "1.2M", "45K", "850B" for the status bars. */
    public static String rate(long bps) {
        if (bps < 1000) return bps + "B";
        if (bps < 1000 * 1000) return (bps / 1024) + "K";
        return String.format(java.util.Locale.US, "%.1fM", bps / 1048576f);
    }

    /** "Hotspot: name · 1 device · 12.4 MB" for the standby screens. */
    public String hotspotLine() {
        long[] b = HotspotInfo.sessionBytes(ctx);
        return I18n.t("hotspot") + (apSsid != null ? ": " + apSsid : "") + " \u00B7 " + apClients + " " + I18n.t("devices")
                + " \u00B7 " + HotspotInfo.size(b[0] + b[1]);
    }
    public String operator = "";

    public boolean wifiOn = false;
    public String wifiSsid = null;     // null when not connected
    public boolean apOn = false;
    public String apSsid = null;
    public int apClients = 0;
    public String mobileType = null;   // "2G"/"3G"/"4G" when mobile data is connected
    /** The mobile data switch (on even while Android keeps it disconnected because Wi-Fi is in use). */
    public boolean mobileDataOn = false;

    private final Context ctx;
    private final Listener listener;
    private final TelephonyManager tm;
    private final WifiManager wm;
    private final ConnectivityManager cm;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) {
                int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 100);
                int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                batteryPercent = scale > 0 ? level * 100 / scale : level;
                int st = i.getIntExtra(BatteryManager.EXTRA_STATUS, 0);
                charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
                full = st == BatteryManager.BATTERY_STATUS_FULL || (charging && batteryPercent >= 100);
            }
            else if (!Intent.ACTION_TIME_TICK.equals(i.getAction())) refreshNetwork();
            if (Intent.ACTION_TIME_TICK.equals(i.getAction()) && apOn) apClients = countApClients();
            listener.onStatusChanged(); // also covers TIME_TICK / TIME_CHANGED
        }
    };

    private final PhoneStateListener phoneListener = new PhoneStateListener() {
        @Override public void onSignalStrengthsChanged(SignalStrength s) {
            signalLevel = levelOf(s);
            listener.onStatusChanged();
        }

        @Override public void onServiceStateChanged(ServiceState ss) {
            inService = ss.getState() == ServiceState.STATE_IN_SERVICE;
            String op = ss.getOperatorAlphaLong();
            if (op == null || op.length() == 0) op = ss.getOperatorAlphaShort();
            operator = op == null ? "" : op;
            refreshNetwork();
            listener.onStatusChanged();
        }
    };

    public StatusInfo(Context ctx, Listener listener) {
        this.ctx = ctx;
        this.listener = listener;
        this.tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
        this.wm = (WifiManager) ctx.getSystemService(Context.WIFI_SERVICE);
        this.cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    public void start() {
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        f.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
        f.addAction(WIFI_AP_STATE_CHANGED);
        f.addAction(TETHER_STATE_CHANGED);
        ctx.registerReceiver(receiver, f);
        refreshNetwork();
        applyPrefs();
        if (tm != null) {
            String op = tm.getNetworkOperatorName();
            if (op != null) operator = op;
            tm.listen(phoneListener, PhoneStateListener.LISTEN_SIGNAL_STRENGTHS | PhoneStateListener.LISTEN_SERVICE_STATE);
        }
    }

    public void stop() {
        ticking = false;
        ticker.removeCallbacks(tick);
        try { ctx.unregisterReceiver(receiver); } catch (IllegalArgumentException ignored) { }
        if (tm != null) tm.listen(phoneListener, PhoneStateListener.LISTEN_NONE);
    }

    private static final String WIFI_AP_STATE_CHANGED = "android.net.wifi.WIFI_AP_STATE_CHANGED";
    private static final String TETHER_STATE_CHANGED = "android.net.conn.TETHER_STATE_CHANGED";

    public void refreshNetwork() {
        if (wm != null) {
            wifiOn = wm.isWifiEnabled();
            wifiSsid = null;
            NetworkInfo ni = cm != null ? cm.getNetworkInfo(ConnectivityManager.TYPE_WIFI) : null;
            if (wifiOn && ni != null && ni.isConnected()) {
                WifiInfo info = wm.getConnectionInfo();
                String ssid = info != null ? info.getSSID() : null;
                if (ssid != null && ssid.length() > 0 && !"<unknown ssid>".equals(ssid) && !"0x".equals(ssid)) {
                    wifiSsid = ssid.startsWith("\"") && ssid.endsWith("\"") && ssid.length() > 1
                            ? ssid.substring(1, ssid.length() - 1) : ssid;
                }
            }
            apOn = Hotspot.isEnabled(wm);
            WifiConfiguration ap = apOn ? Hotspot.config(wm) : null;
            apSsid = ap != null ? ap.SSID : null;
            apClients = apOn ? countApClients() : 0;
        }
        mobileType = null;
        NetworkInfo mi = cm != null ? cm.getNetworkInfo(ConnectivityManager.TYPE_MOBILE) : null;
        if (mi != null && mi.isConnected() && tm != null) mobileType = generation(tm.getNetworkType());
        mobileDataOn = SetPages.mobileData(ctx);
    }

    /**
     * The mobile data line for standby screens. Android disconnects mobile data while Wi-Fi is connected, so
     * "on but idle" isn't "no mobile data": say why it's not in use.
     */
    public String mobileLine() {
        if (mobileType != null) return I18n.t("mobile_data") + ": " + mobileType;
        if (!mobileDataOn) return I18n.t("mobile_disabled");
        if (!inService) return I18n.t("no_service");
        if (wifiSsid != null) return I18n.t("mobile_wifi_used");
        return I18n.t("mobile_connecting");
    }

    /** Hotspot clients = complete ARP entries (flags 0x2) not on the mobile (rmnet) uplink. */
    static int countApClients() {
        int n = 0;
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/net/arp"))) {
            String line = r.readLine(); // header
            while ((line = r.readLine()) != null) {
                String[] c = line.trim().split("\\s+");
                if (c.length >= 6 && "0x2".equals(c[2]) && !c[5].startsWith("rmnet")) n++;
            }
        } catch (Exception ignored) { }
        return n;
    }

    private static String generation(int type) {
        switch (type) {
            case TelephonyManager.NETWORK_TYPE_GPRS:
            case TelephonyManager.NETWORK_TYPE_EDGE:
            case TelephonyManager.NETWORK_TYPE_CDMA:
            case TelephonyManager.NETWORK_TYPE_1xRTT:
            case TelephonyManager.NETWORK_TYPE_IDEN:
                return "2G";
            case TelephonyManager.NETWORK_TYPE_LTE:
                return "4G";
            case TelephonyManager.NETWORK_TYPE_UNKNOWN:
                return "?";
            default:
                return "3G";
        }
    }

    /** SignalStrength.getLevel() is hidden on API 19, so call it reflectively; fall back to GSM asu. */
    private static int levelOf(SignalStrength s) {
        try {
            Method m = SignalStrength.class.getMethod("getLevel");
            return (Integer) m.invoke(s);
        } catch (Exception e) {
            int asu = s.getGsmSignalStrength();
            if (asu <= 2 || asu == 99) return 0;
            if (asu >= 12) return 4;
            if (asu >= 8) return 3;
            if (asu >= 5) return 2;
            return 1;
        }
    }
}

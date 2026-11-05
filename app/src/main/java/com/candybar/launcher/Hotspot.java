package com.candybar.launcher;

import android.content.Context;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Method;

/** Wi-Fi AP controls. These WifiManager methods are hidden on API 19, so go through reflection. */
public final class Hotspot {
    private static final String PREF_WIFI_BEFORE_AP = "wifi_before_ap";

    private Hotspot() { }

    public static boolean isEnabled(WifiManager wm) {
        try {
            Method m = WifiManager.class.getMethod("isWifiApEnabled");
            return (Boolean) m.invoke(wm);
        } catch (Exception e) {
            return false;
        }
    }

    public static WifiConfiguration config(WifiManager wm) {
        try {
            Method m = WifiManager.class.getMethod("getWifiApConfiguration");
            return (WifiConfiguration) m.invoke(wm);
        } catch (Exception e) {
            return null;
        }
    }

    /** Turns the AP on/off with its saved configuration. Station Wi-Fi is switched off first, as Android requires. */
    public static boolean setEnabled(WifiManager wm, boolean on) {
        return setEnabled(wm, null, on);
    }

    private static boolean setEnabled(WifiManager wm, WifiConfiguration cfg, boolean on) {
        try {
            if (on && wm.isWifiEnabled()) wm.setWifiEnabled(false);
            Method m = WifiManager.class.getMethod("setWifiApEnabled", WifiConfiguration.class, boolean.class);
            return (Boolean) m.invoke(wm, cfg, on);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * User-facing switch (slider or Candybar Ayarları): remembers whether station Wi-Fi was on, and gives it
     * back when the AP goes off.
     */
    public static void switchTo(Context ctx, boolean on) {
        final WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        android.content.SharedPreferences prefs = ctx.getSharedPreferences("candybar", Context.MODE_PRIVATE);
        if (on) {
            if (isEnabled(wm)) return;
            prefs.edit().putBoolean(PREF_WIFI_BEFORE_AP, wm.isWifiEnabled()).apply();
            setEnabled(wm, true);
        } else {
            if (!isEnabled(wm)) return;
            setEnabled(wm, false);
            if (prefs.getBoolean(PREF_WIFI_BEFORE_AP, true)) {
                new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                    @Override public void run() { wm.setWifiEnabled(true); }
                }, 1500);
            }
        }
    }

    /**
     * Saves a new SSID and/or WPA2 password (null = keep). Keeps the rest of the stored config.
     * A running AP is restarted so the change applies.
     * @return false if the system refused.
     */
    public static boolean configure(Context ctx, String ssid, String password) {
        WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        WifiConfiguration cfg = config(wm);
        if (cfg == null) cfg = new WifiConfiguration();
        if (ssid != null) cfg.SSID = ssid;
        if (password != null) {
            cfg.preSharedKey = password;
            cfg.allowedKeyManagement.clear();
            // WifiConfiguration.KeyMgmt.WPA2_PSK is hidden on API 19 (value 4); open network when no password
            cfg.allowedKeyManagement.set(password.length() == 0 ? WifiConfiguration.KeyMgmt.NONE : 4);
        }
        try {
            Method m = WifiManager.class.getMethod("setWifiApConfiguration", WifiConfiguration.class);
            boolean ok = (Boolean) m.invoke(wm, cfg);
            if (ok && isEnabled(wm)) {
                setEnabled(wm, null, false);
                setEnabled(wm, cfg, true);
            }
            return ok;
        } catch (Exception e) {
            android.util.Log.w("CANDYBAR", "setWifiApConfiguration failed", e);
            return false;
        }
    }

    /** True if the AP config has a password (WPA/WPA2). */
    public static boolean secured(WifiConfiguration cfg) {
        return cfg != null && cfg.preSharedKey != null && cfg.preSharedKey.length() > 0;
    }
}

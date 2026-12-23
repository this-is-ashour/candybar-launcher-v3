package com.candybar.launcher;

import android.content.Context;
import android.provider.Settings;

import java.util.Calendar;
import java.util.Locale;

/**
 * Time-of-day formatting that honours the system 12/24-hour setting ({@code Settings.System.TIME_12_24}),
 * which our Settings toggle writes. Before this, every clock in the launcher was hard-coded to 24-hour, so the
 * "24-hour format" switch had no visible effect. {@link #init} is called once (app context); the format methods
 * then work without threading a Context through every draw call.
 */
public final class TimeFmt {
    private static Context app;

    private TimeFmt() { }

    /** Remember the app context so the formatters can read the setting. Safe to call repeatedly. */
    public static void init(Context c) {
        if (app == null && c != null) app = c.getApplicationContext();
    }

    /** True for 24-hour. A missing setting (or "24") means 24-hour, matching the Settings default. */
    public static boolean is24() {
        if (app == null) return true;
        try {
            String v = Settings.System.getString(app.getContentResolver(), Settings.System.TIME_12_24);
            return !"12".equals(v);
        } catch (Exception e) {
            return true;
        }
    }

    /** "HH:MM" or "H:MM AM/PM" per the setting. */
    public static String hhmm(Calendar c) {
        if (is24())
            return String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        int h = c.get(Calendar.HOUR);
        if (h == 0) h = 12;
        String ap = c.get(Calendar.AM_PM) == Calendar.AM ? "AM" : "PM";
        return h + ":" + String.format(Locale.US, "%02d", c.get(Calendar.MINUTE)) + " " + ap;
    }

    public static String hhmm(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return hhmm(c);
    }

    /** Hour/minute already split out (e.g. alarms, which store them separately). */
    public static String hhmm(int hour, int minute) {
        if (is24())
            return String.format(Locale.US, "%02d:%02d", hour, minute);
        int h = hour % 12;
        if (h == 0) h = 12;
        String ap = hour < 12 ? "AM" : "PM";
        return h + ":" + String.format(Locale.US, "%02d", minute) + " " + ap;
    }
}

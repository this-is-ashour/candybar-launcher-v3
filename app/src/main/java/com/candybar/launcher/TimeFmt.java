package com.candybar.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.provider.Settings;
import android.text.TextPaint;

import java.util.Calendar;
import java.util.Locale;

/** Every clock in the launcher is formatted here, so all of them follow Settings > "24-hour format". */
public final class TimeFmt {
    private static boolean h24 = true;

    private TimeFmt() { }

    /** Re-read the system setting (start, resume, after the switch in Settings, TIME_SET broadcast). */
    public static void refresh(Context c) {
        h24 = !"12".equals(Settings.System.getString(c.getContentResolver(), Settings.System.TIME_12_24));
    }

    public static boolean is24() { return h24; }

    public static void set24(Context c, boolean on) {
        Settings.System.putString(c.getContentResolver(), Settings.System.TIME_12_24, on ? "24" : "12");
        h24 = on;
    }

    /** "13:05", or "1:05" in 12-hour format (add {@link #suffix}). */
    public static String digits(int hour, int minute) {
        if (h24) return String.format(Locale.US, "%02d:%02d", hour, minute);
        int h = hour % 12;
        return String.format(Locale.US, "%d:%02d", h == 0 ? 12 : h, minute);
    }

    /** "AM" / "PM" in the launcher's language; empty in 24-hour format. */
    public static String suffix(int hour) { return h24 ? "" : I18n.t(hour < 12 ? "am" : "pm"); }

    /** "13:05" or "1:05 PM". */
    public static String hm(int hour, int minute) {
        return h24 ? digits(hour, minute) : digits(hour, minute) + " " + suffix(hour);
    }

    public static String hm(Calendar c) { return hm(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)); }

    public static String hm(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return hm(c);
    }

    public static String now() { return hm(Calendar.getInstance()); }

    /** "Tu 22.12.2026". */
    public static String date(Calendar c) {
        return I18n.day(c.get(Calendar.DAY_OF_WEEK)) + " " + String.format(Locale.US, "%02d.%02d.%04d",
                c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR));
    }

    /**
     * A big clock centred on cx: digits in the paint's font and size, a small AM / PM after them. {@code shadow} = 0
     * draws none. Shrinks to fit maxW.
     */
    public static void big(Canvas c, TextPaint tp, Calendar cal, float cx, float base, float maxW, int color, int shadow) {
        int h = cal.get(Calendar.HOUR_OF_DAY);
        String d = digits(h, cal.get(Calendar.MINUTE)), s = suffix(h);
        float size = tp.getTextSize();
        android.graphics.Typeface face = tp.getTypeface();
        float dw = tp.measureText(d), sw = 0, small = Math.max(10, size * 0.36f), gap = size * 0.1f;
        if (!s.isEmpty()) {
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(small);
            sw = tp.measureText(s) + gap;
        }
        float total = dw + sw, k = Math.min(1f, maxW / total);
        float x = cx - total * k / 2f;
        for (int pass = shadow == 0 ? 1 : 0; pass < 2; pass++) {
            float off = pass == 0 ? Math.max(1f, size / 24f) : 0;
            tp.setColor(pass == 0 ? shadow : color);
            tp.setTypeface(face);
            tp.setTextSize(size * k);
            c.drawText(d, x + off, base + off, tp);
            if (!s.isEmpty()) {
                tp.setTypeface(Fonts.NORMAL);
                tp.setTextSize(small * k);
                c.drawText(s, x + (dw + gap) * k + off, base + off, tp);
            }
        }
        tp.setTypeface(face);
        tp.setTextSize(size);
    }
}

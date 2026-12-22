package com.candybar.launcher;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Look-and-feel options shared by the launcher and its activities. Each activity can be the first thing the process
 * starts (alarm, browser link), so all of them call {@link #init} before drawing.
 */
public final class Ui {
    /** Standby layout ({@link Standby}), menu layout ({@link MenuViews}), screen change effect, UI font. */
    static final String PREF_STANDBY = "standby_style", PREF_MENU = "menu_view", PREF_EFFECT = "theme_effect", PREF_FONT = "ui_font";
    /** Standby clock: digital / analogue / none, its size, the date line, the user's own text. */
    static final String PREF_CLOCK = "standby_clock", PREF_CLOCK_SIZE = "standby_clock_size", PREF_DATE = "standby_date",
            PREF_TEXT = "standby_text";
    /** Info rows on standby, one switch each: row_notif, row_music, row_alarm, row_net, row_mobile. */
    static final String PREF_ROW = "row_";

    private Ui() { }

    public static SharedPreferences prefs(Context c) { return c.getSharedPreferences("candybar", Context.MODE_PRIVATE); }

    static String get(Context c, String key, String def) { return prefs(c).getString(key, def); }

    static void set(Context c, String key, String value) { prefs(c).edit().putString(key, value).apply(); }

    static boolean on(Context c, String key) { return prefs(c).getBoolean(key, true); }

    static void setOn(Context c, String key, boolean v) { prefs(c).edit().putBoolean(key, v).apply(); }

    /** The language to start with: the phone's, when we have it. */
    static String defaultLang() {
        String l = java.util.Locale.getDefault().getLanguage();
        return I18n.TR.equals(l) || I18n.AR.equals(l) ? l : I18n.EN;
    }

    /** Language, fonts and clock format from the settings. */
    public static void init(Context c) {
        I18n.setLang(get(c, "lang", defaultLang()));
        Fonts.use(c, get(c, PREF_FONT, Fonts.NATIVE));
        TimeFmt.refresh(c);
    }
}

package com.candybar.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The S60 standby's shortcut bar, chosen by the user (Settings > Appearance > Standby shortcuts). Stored as a
 * comma separated list of keys: an internal action ("candybar.messages"), an activity ("pkg/.Activity") or a package.
 */
public final class StandbyShortcuts {
    public static final int COUNT = 6;
    private static final String PREF = "standby_shortcuts";
    /** Phone, Messages, Contacts, Notes, Camera, Web. */
    private static final List<String> DEFAULT = Arrays.asList("com.android.dialer", AppRepo.ACTION_MESSAGES,
            "com.android.contacts", "com.example.android.notepad", "com.borqs.camera", AppRepo.ACTION_BROWSER);

    private StandbyShortcuts() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("candybar", Context.MODE_PRIVATE); }

    static List<String> keys(Context c) {
        String s = prefs(c).getString(PREF, null);
        if (s == null) return new ArrayList<>(DEFAULT);
        List<String> l = new ArrayList<>(Arrays.asList(s.split(",", -1)));
        while (l.size() < COUNT) l.add("");
        return l.subList(0, COUNT);
    }

    /** The key that identifies a menu entry. */
    static String key(AppEntry e) {
        return e.action != null ? e.action : e.component.flattenToShortString();
    }

    /** The entry for a key (activity, action, or the package's first entry), or null if it isn't installed. */
    static AppEntry find(List<AppEntry> apps, String key) {
        if (key == null || key.isEmpty()) return null;
        AppEntry byPkg = null;
        for (AppEntry e : apps) {
            if (key.equals(key(e))) return e;
            if (byPkg == null && key.equals(e.packageName())) byPkg = e;
        }
        return byPkg;
    }

    /** The shortcuts to show, in order (slots whose app is missing are skipped). */
    public static List<AppEntry> resolve(Context c, AppRepo repo) {
        List<AppEntry> out = new ArrayList<>();
        for (String k : keys(c)) {
            AppEntry e = find(repo.apps(), k);
            if (e != null) out.add(e);
        }
        return out;
    }

    public static void set(Context c, int slot, AppEntry e) {
        List<String> l = new ArrayList<>(keys(c));
        l.set(slot, e == null ? "" : key(e));
        prefs(c).edit().putString(PREF, android.text.TextUtils.join(",", l)).apply();
    }

    public static void reset(Context c) { prefs(c).edit().remove(PREF).apply(); }
}

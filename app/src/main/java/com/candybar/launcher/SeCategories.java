package com.candybar.launcher;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Sony Ericsson main menu: a fixed 3x4 "desktop" of categories (W810i layout). Apps are sorted into
 * categories by package / activity; anything unknown goes to "Uygulamalar". A category holding a
 * single app opens it directly, like the phone's Camera or Messaging entries.
 */
public final class SeCategories {
    /** Desktop order (left-to-right, top-to-bottom); also the icon keys in assets/se/icons. */
    public static final String[] IDS = {
            "internet", "fun", "camera",
            "messaging", "media", "files",
            "contacts", "apps", "calls",
            "organizer", "settings", "alarms"};
    public static final String DEFAULT = "apps";

    /** Package or activity class -> category. Activity class wins (shared packages). */
    private static final Map<String, String> MAP = new HashMap<>();

    static {
        put("internet", "com.android.browser");
        put("internet", "com.opera.mini.native");
        put("internet", AppRepo.ACTION_BROWSER);
        put("fun", "com.star.anyfun");
        put("camera", "com.borqs.camera");
        put("messaging", "com.android.mms");
        put("messaging", AppRepo.ACTION_MESSAGES);
        put("media", "com.android.music", "com.android.music.VideoBrowserActivity");
        put("files", "com.android.qrdfileexplorer", "com.android.gallery3d", "com.android.documentsui",
                "com.android.providers.downloads.ui");
        put("contacts", "com.android.contacts");
        put("calls", "com.android.dialer");
        put("organizer", "com.android.calendar", "com.android.calculator2", "com.example.android.notepad",
                "com.android.soundrecorder", "com.android.recorder", "qualcomm.android.LEDFlashlight");
        put("settings", "com.android.settings", "com.featurephone.quicksettings", "com.android.stk",
                "com.android.multisimsettings", "io.github.sspanak.tt9", "com.shortendesign.k9keyboard",
                AppRepo.ACTION_CANDYBAR_SETTINGS);
        put("alarms", "com.android.deskclock");
    }

    private static void put(String cat, String... keys) {
        for (String k : keys) MAP.put(k, cat);
    }

    private SeCategories() { }

    public static String categoryOf(AppEntry e) {
        if (e.action != null && e.action.startsWith(J2me.ACTION_PREFIX)) return "fun";   // Java games
        if (e.action != null) {
            String c = MAP.get(e.action);
            return c != null ? c : DEFAULT;
        }
        String c = MAP.get(e.component.getClassName());
        if (c == null) c = MAP.get(e.component.getPackageName());
        return c != null ? c : DEFAULT;
    }

    /** Apps of one category, in AppRepo order. */
    public static List<AppEntry> appsIn(String cat, List<AppEntry> all) {
        List<AppEntry> out = new ArrayList<>();
        for (AppEntry e : all) if (cat.equals(categoryOf(e))) out.add(e);
        return out;
    }

    public static String name(String cat) { return I18n.t("se_" + cat); }
}

package com.candybar.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The N95's main menu: up to twelve fixed places (applications and folders), everything else sorted into the folders
 * Tools, Applications, Office and Games. Unknown apps go to Applications. The user can reorder items (Options > Move)
 * and move them between folders; folders the user made (LockedFolders, shared with the other interfaces) come after
 * the built-in items.
 */
public final class N95Menu {
    /** The main menu itself. */
    static final String ROOT = "root";
    static final String TOOLS = "tools", APPS = "apps", OFFICE = "office", GAMES = "games";
    static final String[] FOLDERS = {TOOLS, APPS, OFFICE, GAMES};

    static final String FOLDER_ACTION = "n95.folder:", MULTIMEDIA = "n95.multimedia";

    /** Options > Change view / Icon animation; Settings > Active standby. */
    static final String PREF_LIST = "n95_menu_list", PREF_ANIM = "n95_icon_anim", PREF_ACTIVE = "n95_active_standby";
    private static final String PREF_ORDER = "n95_order_", PREF_PLACE = "n95_place";

    private static final String VIDEOS = "com.android.music.VideoBrowserActivity";
    /** Built-in order: actions, activities or packages. */
    private static final Map<String, List<String>> ORDER = new HashMap<>();
    /** Action, activity or package -> folder. */
    private static final Map<String, String> PLACE = new HashMap<>();

    static {
        ORDER.put(ROOT, Arrays.asList("com.android.contacts", "com.android.mms", "com.android.calendar",
                "com.android.music", "com.android.gallery3d", "com.android.dialer",
                "com.borqs.camera", AppRepo.ACTION_BROWSER, FOLDER_ACTION + GAMES,
                FOLDER_ACTION + TOOLS, FOLDER_ACTION + APPS, FOLDER_ACTION + OFFICE));
        ORDER.put(TOOLS, Arrays.asList(AppRepo.ACTION_CANDYBAR_SETTINGS, "com.android.qrdfileexplorer"));
        ORDER.put(APPS, Arrays.asList("com.android.deskclock", VIDEOS, "com.codeaurora.fmrecording",
                "com.android.soundrecorder", "com.android.recorder", MULTIMEDIA));
        ORDER.put(OFFICE, Arrays.asList("com.android.calculator2", "com.example.android.notepad"));
        ORDER.put(GAMES, Collections.<String>emptyList());

        put(ROOT, "com.android.contacts", "com.android.mms", AppRepo.ACTION_MESSAGES, "com.android.calendar",
                "com.android.music", "com.android.gallery3d", "com.android.dialer", "com.borqs.camera", AppRepo.ACTION_BROWSER);
        put(TOOLS, AppRepo.ACTION_CANDYBAR_SETTINGS, "com.android.settings", "com.featurephone.quicksettings",
                "com.android.qrdfileexplorer", "com.android.documentsui", "com.android.stk", "com.android.multisimsettings",
                "io.github.sspanak.tt9", "com.shortendesign.k9keyboard", "eu.chainfire.supersu", "com.android.music.fx",
                "com.android.providers.downloads.ui");
        put(APPS, VIDEOS);   // shares the music player's package
        put(OFFICE, "com.android.calculator2", "com.example.android.notepad");
        put(GAMES, "com.star.anyfun");
    }

    private static void put(String folder, String... keys) { for (String k : keys) PLACE.put(k, folder); }

    private N95Menu() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("candybar", Context.MODE_PRIVATE); }

    static boolean flag(Context c, String pref, boolean def) { return prefs(c).getBoolean(pref, def); }

    static void setFlag(Context c, String pref, boolean on) { prefs(c).edit().putBoolean(pref, on).apply(); }

    // ---------------------------------------------------------------- entries

    /** Identifies an entry in the saved order. */
    static String key(AppEntry e) { return StandbyShortcuts.key(e); }

    /** Built-in folder an entry opens, or null. */
    static String builtInFolder(AppEntry e) {
        return e.action != null && e.action.startsWith(FOLDER_ACTION) ? e.action.substring(FOLDER_ACTION.length()) : null;
    }

    /** Folder made by the user that an entry opens, or null. */
    static String userFolder(AppEntry e) {
        return e.action != null && e.action.startsWith(AppRepo.FOLDER_PREFIX)
                ? e.action.substring(AppRepo.FOLDER_PREFIX.length()) : null;
    }

    static String folderName(String folder) { return I18n.t(ROOT.equals(folder) ? "menu" : "n95_folder_" + folder); }

    private static AppEntry folderEntry(String folder) {
        return new AppEntry(folderName(folder), null, FOLDER_ACTION.replace(':', '.') + folder, null, FOLDER_ACTION + folder);
    }

    private static AppEntry multimedia() { return new AppEntry(I18n.t("n95_multimedia"), null, MULTIMEDIA, null, MULTIMEDIA); }

    /** What the built-in tables know an entry by: its action, its activity if that is listed, else its package. */
    private static String builtInKey(AppEntry e) {
        if (e.action != null) return e.action;
        String cls = e.component.getClassName();
        return PLACE.containsKey(cls) ? cls : e.packageName();
    }

    /** Where an entry lives: the user's choice, else the built-in place, else Applications. */
    private static String placeOf(Map<String, String> saved, AppEntry e) {
        if (userFolder(e) != null) return ROOT;
        String f = saved.get(key(e));
        if (f == null && e.action != null && e.action.startsWith(J2me.ACTION_PREFIX)) f = GAMES;
        if (f == null && e.action != null && e.action.startsWith(Games.ACTION)) f = GAMES;
        if (f == null) f = PLACE.get(builtInKey(e));
        return f != null ? f : APPS;
    }

    /** The user's own placements, stored as a set of "key=folder". */
    private static Map<String, String> saved(Context c) {
        Map<String, String> m = new HashMap<>();
        for (String s : prefs(c).getStringSet(PREF_PLACE, Collections.<String>emptySet())) {
            int i = s.lastIndexOf('=');
            if (i > 0) m.put(s.substring(0, i), s.substring(i + 1));
        }
        return m;
    }

    static void place(Context c, AppEntry e, String folder) {
        Map<String, String> m = saved(c);
        m.put(key(e), folder);
        Set<String> out = new HashSet<>();
        for (Map.Entry<String, String> x : m.entrySet()) out.add(x.getKey() + "=" + x.getValue());
        prefs(c).edit().putStringSet(PREF_PLACE, out).apply();
    }

    // ---------------------------------------------------------------- contents

    /** The items of the main menu ({@link #ROOT}) or of a built-in folder, in the user's order. */
    static List<AppEntry> items(Context c, AppRepo repo, String folder) {
        Map<String, String> saved = saved(c);
        List<AppEntry> all = new ArrayList<>(repo.apps()), out = new ArrayList<>(), own = new ArrayList<>();
        all.add(multimedia());
        boolean games = false;
        for (AppEntry e : all) {
            String at = placeOf(saved, e);
            if (GAMES.equals(at)) games = true;
            if (folder.equals(at)) (userFolder(e) != null ? own : out).add(e);
        }
        if (ROOT.equals(folder)) {
            for (String f : FOLDERS) if (games || !GAMES.equals(f)) out.add(folderEntry(f));   // no empty Games folder
        }
        out.addAll(own);
        String order = prefs(c).getString(PREF_ORDER + folder, null);
        sort(out, order == null ? ORDER.get(folder) : Arrays.asList(order.split("\n")), order == null);
        return out;
    }

    /** Listed items first, in that order; the rest keep their order after them. */
    private static void sort(List<AppEntry> items, List<String> order, boolean builtIn) {
        final Map<AppEntry, Integer> rank = new HashMap<>();
        for (AppEntry e : items) {
            String k = !builtIn ? key(e) : AppRepo.ACTION_MESSAGES.equals(e.action) ? AppRepo.SMS_ICON_KEY : builtInKey(e);
            int r = order.indexOf(k);
            rank.put(e, r < 0 ? Integer.MAX_VALUE : r);
        }
        Collections.sort(items, new Comparator<AppEntry>() {
            @Override public int compare(AppEntry a, AppEntry b) { return Integer.compare(rank.get(a), rank.get(b)); }
        });
    }

    static void saveOrder(Context c, String folder, List<AppEntry> items) {
        StringBuilder sb = new StringBuilder();
        for (AppEntry e : items) sb.append(sb.length() == 0 ? "" : "\n").append(key(e));
        prefs(c).edit().putString(PREF_ORDER + folder, sb.toString()).apply();
    }

    /** Multimedia menu: what is installed of these, in this order. */
    static List<AppEntry> multimediaItems(AppRepo repo) {
        String[] keys = {"com.android.music", "com.android.gallery3d", "com.borqs.camera", VIDEOS, "com.codeaurora.fmrecording",
                AppRepo.ACTION_BROWSER, "com.android.contacts", AppRepo.ACTION_MESSAGES, "com.android.mms"};
        List<AppEntry> out = new ArrayList<>();
        for (String k : keys) {
            for (AppEntry e : repo.apps()) {
                if (k.equals(builtInKey(e))) { out.add(e); break; }
            }
        }
        return out;
    }
}

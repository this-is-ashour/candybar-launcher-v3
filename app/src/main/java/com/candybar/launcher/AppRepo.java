package com.candybar.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.util.Log;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Flat list of every launchable app (folders at the top, apps inside folders hidden), favourites first. */
public final class AppRepo {
    /** Packages pinned to the top of the menu, in this order. */
    private static final List<String> PINNED = Arrays.asList(
            "com.android.dialer", "com.android.contacts", "com.android.mms", "com.android.browser", "com.opera.mini.native",
            "com.android.gallery3d", "com.borqs.camera", "com.android.music", "com.android.calendar",
            "com.android.deskclock", "com.android.calculator2", "com.android.qrdfileexplorer",
            "com.android.settings");

    /** Display-name overrides by activity class (stock labels are odd or Chinese). */
    private static final Map<String, String> LABELS = new HashMap<>();
    static {
        LABELS.put("com.star.anyfun.module.ui.TetrisActivity", "Tetris");
        LABELS.put("com.star.anyfun.module.ui.SnakeActivity", "Snake");
        LABELS.put("com.miui.virtualsim.ui.MainActivity", "Mi Roaming");
        LABELS.put("com.zmifi.mifi.LuncherActivity", "MiFi");
    }

    public static final String ACTION_CANDYBAR_SETTINGS = "candybar.settings";
    /** Our own Messaging (we are the default SMS app; the stock com.android.mms is disabled). */
    public static final String ACTION_MESSAGES = "candybar.messages";
    public static final String SMS_ICON_KEY = "com.android.mms";
    /** Our keypad web browser (BrowserActivity); icon key = the stock browser's. */
    public static final String ACTION_BROWSER = "candybar.browser", BROWSER_ICON_KEY = "com.android.browser";
    /** A folder in the main menu: action = FOLDER_PREFIX + folder name. */
    public static final String FOLDER_PREFIX = "candybar.folder:", FOLDER_ICON_KEY = "candybar.folder";

    /** J2ME stamp at the last reload: a game installed meanwhile triggers a menu reload on resume. */
    long gamesStamp;

    private final Context ctx;
    private List<AppEntry> apps = new ArrayList<>();
    /** Every app, including the ones hidden inside folders (folder screens read from this). */
    private List<AppEntry> all = new ArrayList<>();
    private Map<String, String> shellLabels = new HashMap<>();

    public AppRepo(Context ctx) { this.ctx = ctx; }

    /** Per-interface names by activity or package (set when the interface changes; call {@link #reload()} after). */
    public void setShellLabels(Map<String, String> labels) { shellLabels = labels; }

    public List<AppEntry> apps() { return apps; }

    public List<AppEntry> all() { return all; }

    public void reload() {
        PackageManager pm = ctx.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> infos = pm.queryIntentActivities(main, 0);
        List<AppEntry> list = new ArrayList<>();
        for (ResolveInfo ri : infos) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(ctx.getPackageName())) continue;
            // our Settings replaces the stock one in the menu (still reachable as "Advanced" inside it)
            if (pkg.equals("com.android.settings") && ri.activityInfo.name.equals("com.android.settings.Settings")) continue;
            if (pkg.equals(J2me.PKG)) {   // each Java game is its own menu entry, with its own icon
                gamesStamp = J2me.stamp();
                for (J2me.Game g : J2me.installed()) {
                    list.add(new AppEntry(g.label, null, J2me.ACTION_PREFIX + g.dir,
                            g.icon == null ? null : new android.graphics.drawable.BitmapDrawable(ctx.getResources(), g.icon),
                            J2me.ACTION_PREFIX + g.dir));
                }
                continue;
            }
            ComponentName cn = new ComponentName(pkg, ri.activityInfo.name);
            String label = shellLabels.containsKey(cn.getClassName()) ? shellLabels.get(cn.getClassName())
                    : shellLabels.containsKey(pkg) ? shellLabels.get(pkg)
                    : LABELS.containsKey(cn.getClassName()) ? LABELS.get(cn.getClassName())
                    : String.valueOf(ri.loadLabel(pm));
            Log.i("CANDYBAR", "app " + cn.flattenToShortString() + " = " + label);
            list.add(new AppEntry(label, cn, pkg, ri.loadIcon(pm), null));
        }
        boolean stockSms = false;
        for (AppEntry e : list) if (SMS_ICON_KEY.equals(e.packageName())) stockSms = true;
        if (!stockSms) list.add(new AppEntry(shellLabels.containsKey(ACTION_MESSAGES) ? shellLabels.get(ACTION_MESSAGES)
                : I18n.t("messages"), null, SMS_ICON_KEY, null, ACTION_MESSAGES));
        list.add(new AppEntry(shellLabels.containsKey(ACTION_BROWSER) ? shellLabels.get(ACTION_BROWSER) : "Web", null,
                BROWSER_ICON_KEY, null, ACTION_BROWSER));
        for (String id : Games.IDS)   // our built-in classic games
            list.add(new AppEntry(Games.label(id), null, Games.ACTION + id, null, Games.ACTION + id));

        final Collator coll = Collator.getInstance(new Locale("tr"));
        Collections.sort(list, new Comparator<AppEntry>() {
            @Override public int compare(AppEntry a, AppEntry b) {
                int pa = rank(a.packageName() != null ? a.packageName() : a.iconKey);
                int pb = rank(b.packageName() != null ? b.packageName() : b.iconKey);
                if (pa != pb) return pa - pb;
                return coll.compare(a.label, b.label);
            }
        });

        all = new ArrayList<>(list);

        // apps inside folders leave the main menu
        Set<String> hidden = LockedFolders.hidden(ctx);
        Iterator<AppEntry> it = list.iterator();
        while (it.hasNext()) {
            AppEntry e = it.next();
            if (e.component != null && hidden.contains(e.packageName())) it.remove();
        }

        list.add(new AppEntry(I18n.t("set_title"), null, "candybar.settings", null, ACTION_CANDYBAR_SETTINGS));

        // folders go on top of the menu, in name order
        List<String> folders = LockedFolders.names(ctx);
        for (int i = folders.size() - 1; i >= 0; i--) {
            String f = folders.get(i);
            list.add(0, new AppEntry(f, null, FOLDER_ICON_KEY, folderIcon(), FOLDER_PREFIX + f));
        }

        apps = list;
    }

    private android.graphics.drawable.Drawable folderIcon() {
        return ctx.getResources().getDrawable(android.R.drawable.ic_menu_agenda);
    }

    private static int rank(String pkg) {
        int i = PINNED.indexOf(pkg);
        return i < 0 ? Integer.MAX_VALUE : i;
    }

    public boolean launch(AppEntry e) {
        if (e.component == null) return false;
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(e.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            ctx.startActivity(i);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }
}

package com.candybar.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Folders in the app menu. Apps inside a folder are hidden from the main menu; a folder can have a PIN. */
public final class LockedFolders {
    private static final String NAMES = "folder_names";

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("candybar", Context.MODE_PRIVATE);
    }

    public static List<String> names(Context ctx) {
        List<String> l = new ArrayList<>(prefs(ctx).getStringSet(NAMES, new HashSet<String>()));
        Collections.sort(l);
        return l;
    }

    public static boolean exists(Context ctx, String name) {
        return names(ctx).contains(name);
    }

    public static void create(Context ctx, String name) {
        Set<String> s = new HashSet<>(names(ctx));
        s.add(name);
        prefs(ctx).edit().putStringSet(NAMES, s).apply();
    }

    public static void rename(Context ctx, String oldName, String newName) {
        Set<String> names = new HashSet<>(names(ctx));
        names.remove(oldName);
        names.add(newName);
        String pin = pin(ctx, oldName);
        Set<String> pkgs = packages(ctx, oldName);
        SharedPreferences.Editor ed = prefs(ctx).edit();
        ed.putStringSet(NAMES, names);
        ed.remove("pkg_" + oldName).remove("pin_" + oldName);
        ed.putStringSet("pkg_" + newName, pkgs);
        if (!pin.isEmpty()) ed.putString("pin_" + newName, pin);
        ed.apply();
    }

    public static void delete(Context ctx, String name) {
        Set<String> s = new HashSet<>(names(ctx));
        s.remove(name);
        prefs(ctx).edit().putStringSet(NAMES, s)
                .remove("pkg_" + name).remove("pin_" + name).apply();
    }

    /** Empty string = no PIN. */
    public static String pin(Context ctx, String name) {
        return prefs(ctx).getString("pin_" + name, "");
    }

    /** Empty PIN removes the lock. */
    public static void setPin(Context ctx, String name, String pin) {
        SharedPreferences.Editor ed = prefs(ctx).edit();
        if (pin.isEmpty()) ed.remove("pin_" + name);
        else ed.putString("pin_" + name, pin);
        ed.apply();
    }

    public static Set<String> packages(Context ctx, String name) {
        return new HashSet<>(prefs(ctx).getStringSet("pkg_" + name, new HashSet<String>()));
    }

    private static void savePackages(Context ctx, String name, Set<String> pkgs) {
        prefs(ctx).edit().putStringSet("pkg_" + name, pkgs).apply();
    }

    /** An app lives in one folder at most: it is removed from any other folder first. */
    public static void addApp(Context ctx, String folder, String pkg) {
        for (String n : names(ctx)) {
            Set<String> p = packages(ctx, n);
            if (p.remove(pkg)) savePackages(ctx, n, p);
        }
        Set<String> p = packages(ctx, folder);
        p.add(pkg);
        savePackages(ctx, folder, p);
    }

    public static void removeApp(Context ctx, String folder, String pkg) {
        Set<String> p = packages(ctx, folder);
        p.remove(pkg);
        savePackages(ctx, folder, p);
    }

    /** Every package that sits inside some folder (these are hidden from the main menu). */
    public static Set<String> hidden(Context ctx) {
        Set<String> all = new HashSet<>();
        for (String n : names(ctx)) all.addAll(packages(ctx, n));
        return all;
    }

    /** The apps inside one folder, in the normal menu order. */
    public static List<AppEntry> apps(Context ctx, AppRepo repo, String folder) {
        Set<String> p = packages(ctx, folder);
        List<AppEntry> out = new ArrayList<>();
        for (AppEntry e : repo.all()) {
            if (e.component != null && p.contains(e.packageName())) out.add(e);
        }
        return out;
    }
}

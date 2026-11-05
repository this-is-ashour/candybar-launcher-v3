package com.candybar.launcher;

import android.content.Context;

/** Registry of interfaces (Arayüz). Add a new shell here and to {@link #IDS}. */
public final class Shells {
    public static final String S60 = "s60", SE = "se", MAEMO = "maemo";
    public static final String[] IDS = {S60, SE, MAEMO};

    private Shells() { }

    public static Shell create(Context ctx, String id) {
        if (SE.equals(id)) return new SeShell(ctx);
        if (MAEMO.equals(id)) return new MaemoShell(ctx);
        return new S60Shell(ctx);
    }

    public static String name(String id) {
        return I18n.t("shell_" + id);
    }
}

package com.candybar.launcher;

import android.content.Context;

/** Registry of launcher interfaces (Arayüz). */
public final class Shells {
    public static final String S60 = "s60";
    public static final String N95 = "n95";
    public static final String SE = "se";
    public static final String MAEMO = "maemo";

    public static final String[] IDS = {N95, S60, SE, MAEMO, "era_mono", "era_mid", "era_prime", "era_anna"};

    private Shells() { }

    public static Shell create(Context ctx, String id) {
        TimeFmt.init(ctx);
        Fonts.use(ctx, N95.equals(id));
        RetroShell.Era era = RetroShell.find(id);
        if (era != null) return new RetroShell(ctx, era);
        if (N95.equals(id)) return new N95Shell(ctx);
        if (SE.equals(id)) return new SeShell(ctx);
        if (MAEMO.equals(id)) return new MaemoShell(ctx);
        return new S60Shell(ctx);
    }

    public static String name(String id) {
        RetroShell.Era era = RetroShell.find(id);
        if (era != null) return era.name;
        return I18n.t("shell_" + id);
    }
}

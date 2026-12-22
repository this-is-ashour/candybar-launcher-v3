package com.candybar.launcher;

import android.content.Context;
import android.graphics.Typeface;

/**
 * The stock MI LanTing default font mis-spaces Turkish letters (ü, ş, ğ, ı); load Roboto directly. The N95 interface
 * uses a narrow font like the phone's own (Fira Sans Condensed, skins/n95/fonts); {@link #use} switches between them.
 */
public final class Fonts {
    private static final Typeface[] ROBOTO = {load("/system/fonts/Roboto-Regular.ttf", Typeface.NORMAL),
            load("/system/fonts/Roboto-Bold.ttf", Typeface.BOLD), load("/system/fonts/Roboto-Light.ttf", Typeface.NORMAL)};
    /** Loaded the first time the N95 interface is used. */
    private static Typeface[] narrow;

    public static Typeface NORMAL = ROBOTO[0], BOLD = ROBOTO[1], LIGHT = ROBOTO[2];
    public static final Typeface CONDENSED_BOLD = load("/system/fonts/RobotoCondensed-Bold.ttf", Typeface.BOLD);

    private Fonts() { }

    /** The fonts of the interface about to be shown (called when one is created). */
    static void use(Context ctx, boolean n95) {
        if (n95 && narrow == null) {
            narrow = new Typeface[]{asset(ctx, "Regular", ROBOTO[0]), asset(ctx, "SemiBold", ROBOTO[1]), asset(ctx, "Light", ROBOTO[2])};
        }
        Typeface[] f = n95 ? narrow : ROBOTO;
        NORMAL = f[0];
        BOLD = f[1];
        LIGHT = f[2];
    }

    private static Typeface asset(Context ctx, String weight, Typeface fallback) {
        try {
            return Typeface.createFromAsset(ctx.getAssets(), "n95/fonts/FiraSansCondensed-" + weight + ".ttf");
        } catch (Exception e) {
            return fallback;
        }
    }

    private static Typeface load(String path, int style) {
        try {
            return Typeface.createFromFile(path);
        } catch (Exception e) {
            return Typeface.create(Typeface.SANS_SERIF, style);
        }
    }
}

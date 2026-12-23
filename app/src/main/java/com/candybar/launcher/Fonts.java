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

    /** User-chosen font family for the non-N95 interfaces (pref "font"); cached per name. */
    private static final java.util.Map<String, Typeface[]> FAMILIES = new java.util.HashMap<>();
    public static final String[] FAMILY_IDS = {"default", "condensed", "system"};

    private Fonts() { }

    /** The fonts of the interface about to be shown (called when one is created). */
    static void use(Context ctx, boolean n95) {
        if (n95) {   // the N95 interface keeps its own narrow font (do not touch its look)
            if (narrow == null) {
                narrow = new Typeface[]{asset(ctx, "Regular", ROBOTO[0]), asset(ctx, "SemiBold", ROBOTO[1]), asset(ctx, "Light", ROBOTO[2])};
            }
            NORMAL = narrow[0];
            BOLD = narrow[1];
            LIGHT = narrow[2];
            return;
        }
        String fam = ctx.getSharedPreferences("candybar", Context.MODE_PRIVATE).getString("font", "default");
        Typeface[] f = FAMILIES.get(fam);
        if (f == null) FAMILIES.put(fam, f = family(fam));
        NORMAL = f[0];
        BOLD = f[1];
        LIGHT = f[2];
    }

    /** Re-apply the current interface's fonts after the user changed the family in Settings. */
    public static void reapply(Context ctx, boolean n95) { use(ctx, n95); }

    /** The normal/bold/light triple for a family id; missing files fall back to the default sans. */
    private static Typeface[] family(String id) {
        switch (id) {
            case "condensed":
                return new Typeface[]{load("/system/fonts/RobotoCondensed-Regular.ttf", Typeface.NORMAL),
                        load("/system/fonts/RobotoCondensed-Bold.ttf", Typeface.BOLD),
                        load("/system/fonts/RobotoCondensed-Light.ttf", Typeface.NORMAL)};
            case "system":
                return new Typeface[]{Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL),
                        Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD),
                        Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)};
            default:
                return ROBOTO;
        }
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

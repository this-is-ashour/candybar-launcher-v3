package com.candybar.launcher;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;

/**
 * The UI fonts. "native" is the bundled Candybar Sans (scripts/build-fonts.py), close to the sans Nokia used and with
 * Arabic in the same file; "system" is the phone's Roboto. Roboto is loaded by path, because the stock MI LanTing
 * default mis-spaces Turkish letters (ü, ş, ğ, ı).
 */
public final class Fonts {
    public static final String NATIVE = "native", SYSTEM = "system";
    static final String[] ALL = {NATIVE, SYSTEM};

    /**
     * Flags for text paints: subpixel positions keep letter spacing even at 10-13 px, where rounding each letter to a
     * whole pixel is visible on this screen.
     */
    public static final int TEXT = Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG;

    public static Typeface BOLD, NORMAL, LIGHT, CONDENSED_BOLD;
    private static String current;

    static { system(); }

    private Fonts() { }

    /** Switch the UI font; screens read the fields on every draw. */
    public static void use(Context ctx, String id) {
        if (id.equals(current)) return;
        if (SYSTEM.equals(id)) { system(); return; }
        try {
            Typeface n = asset(ctx, "regular"), b = asset(ctx, "bold"), l = asset(ctx, "light"), cb = asset(ctx, "condensed");
            NORMAL = n;
            BOLD = b;
            LIGHT = l;
            CONDENSED_BOLD = cb;
            current = NATIVE;
        } catch (RuntimeException e) {   // createFromAsset throws this when the file can't be read
            android.util.Log.w("CANDYBAR", "bundled fonts failed to load", e);
            system();
        }
    }

    public static String current() { return current; }

    private static void system() {
        BOLD = load("/system/fonts/Roboto-Bold.ttf", Typeface.BOLD);
        NORMAL = load("/system/fonts/Roboto-Regular.ttf", Typeface.NORMAL);
        LIGHT = load("/system/fonts/Roboto-Light.ttf", Typeface.NORMAL);
        CONDENSED_BOLD = load("/system/fonts/RobotoCondensed-Bold.ttf", Typeface.BOLD);
        current = SYSTEM;
    }

    private static Typeface asset(Context ctx, String name) {
        return Typeface.createFromAsset(ctx.getAssets(), "fonts/candybar-" + name + ".ttf");
    }

    private static Typeface load(String path, int style) {
        try {
            return Typeface.createFromFile(path);
        } catch (Exception e) {
            return Typeface.create(Typeface.SANS_SERIF, style);
        }
    }
}

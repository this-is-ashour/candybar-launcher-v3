package com.candybar.launcher;

import android.graphics.Typeface;

/** The stock MI LanTing default font mis-spaces Turkish letters (ü, ş, ğ, ı); load Roboto directly. */
public final class Fonts {
    public static final Typeface BOLD = load("/system/fonts/Roboto-Bold.ttf", Typeface.BOLD);
    public static final Typeface NORMAL = load("/system/fonts/Roboto-Regular.ttf", Typeface.NORMAL);
    public static final Typeface LIGHT = load("/system/fonts/Roboto-Light.ttf", Typeface.NORMAL);
    public static final Typeface CONDENSED_BOLD = load("/system/fonts/RobotoCondensed-Bold.ttf", Typeface.BOLD);

    private Fonts() { }

    private static Typeface load(String path, int style) {
        try {
            return Typeface.createFromFile(path);
        } catch (Exception e) {
            return Typeface.create(Typeface.SANS_SERIF, style);
        }
    }
}

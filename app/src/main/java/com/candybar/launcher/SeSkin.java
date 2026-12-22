package com.candybar.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * A Sony Ericsson theme ("Tema") read from a real SE Theme.xml (Themes Creator format, 2004-2006):
 * {@code <Element Color="0xRRGGBB"/>} and {@code <Element_image Source="file.png"/>}.
 * Images were drawn for 176x220 screens; the shell scales them.
 */
public final class SeSkin {
    /** Theme folders under assets/se/themes, display names. W810i and K750 are ours, the rest are original SE themes. */
    public static final String[] IDS = {"w810i", "k750", "walkman", "spinnin", "female_lines", "gold_record", "floroflow", "floom"};
    private static final String[] NAMES = {"W810i Walkman", "K750 Cyber-shot", "Walkman (2006)", "Spinnin", "Female lines", "Gold record",
            "Floroflow", "Floom"};

    public final String id;
    private final Context ctx;
    private final Map<String, Integer> colors = new HashMap<>();
    private final Map<String, String> images = new HashMap<>();
    private final Map<String, Bitmap> bitmaps = new HashMap<>();

    /**
     * The themes built into this APK. W810i and K750 are always there; the original SE themes only when the build
     * had the third-party icon pack (see README, "Building").
     */
    public static String[] available(Context ctx) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String id : IDS) {
            try {
                String[] f = ctx.getAssets().list("se/themes/" + id);
                if (f != null && f.length > 0) out.add(id);
            } catch (Exception ignored) { }
        }
        if (out.isEmpty()) out.add(IDS[0]);   // built without assets: plain colours instead of a crash
        return out.toArray(new String[0]);
    }

    public static String name(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return NAMES[i];
        return id;
    }

    public SeSkin(Context ctx, String id) {
        this.ctx = ctx;
        this.id = id;
        load();
    }

    private String dir() { return "se/themes/" + id; }

    private void load() {
        try {
            String xml = null;
            for (String f : ctx.getAssets().list(dir())) {
                if (f.toLowerCase().endsWith(".xml")) { xml = f; break; }
            }
            if (xml == null) return;
            try (InputStream in = ctx.getAssets().open(dir() + "/" + xml)) {
                XmlPullParser x = Xml.newPullParser();
                x.setInput(in, null);
                for (int ev = x.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = x.next()) {
                    if (ev != XmlPullParser.START_TAG) continue;
                    String name = x.getName().toLowerCase();
                    String color = x.getAttributeValue(null, "Color");
                    String source = x.getAttributeValue(null, "Source");
                    if (color != null) {
                        try {
                            colors.put(name, 0xFF000000 | Integer.parseInt(color.trim().replace("0x", ""), 16));
                        } catch (NumberFormatException ignored) { }
                    }
                    if (source != null && !source.toLowerCase().endsWith(".swf")) images.put(name, source);
                }
            }
        } catch (Exception e) {
            android.util.Log.w("CANDYBAR", "SE theme " + id + " failed to load", e);
        }
    }

    /** First defined colour among the given element names, else {@code def}. */
    public int color(int def, String... names) {
        for (String n : names) {
            Integer c = colors.get(n.toLowerCase());
            if (c != null) return c;
        }
        return def;
    }

    /**
     * Pixels to push the standby wallpaper down so its artwork sits under our clock and date
     * (the original phones drew a smaller clock in the top corner).
     */
    public int standbyShift() { return "walkman".equals(id) ? 60 : 0; }

    public boolean hasColor(String name) { return colors.containsKey(name.toLowerCase()); }

    /** First image that exists among the given element names, else null. */
    public Bitmap image(String... names) {
        for (String n : names) {
            String src = images.get(n.toLowerCase());
            if (src == null) continue;
            Bitmap b = bitmaps.get(src);
            if (b == null && !bitmaps.containsKey(src)) {
                try (InputStream in = ctx.getAssets().open(dir() + "/" + src)) {
                    b = BitmapFactory.decodeStream(in);
                } catch (Exception ignored) { }
                bitmaps.put(src, b);
            }
            if (b != null) return b;
        }
        return null;
    }
}

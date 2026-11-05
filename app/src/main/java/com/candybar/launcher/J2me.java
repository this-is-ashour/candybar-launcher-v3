package com.candybar.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Environment;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Java (J2ME) games through J2ME Loader (ru.playsoftware.j2meloader, a system app so MousePointer shows no cursor).
 * Every installed game (/sdcard/J2ME-Loader/converted/&lt;MIDlet-Name&gt;) is its own menu entry with its own icon.
 * Before a game's first start it gets the "ZMI" profile (templates/ZMI/config.json: no touch keypad, no touch input,
 * softkeys mapped, W810i platform), so it starts straight away instead of on the emulator's settings screen.
 * New games: open a .jar in the file manager → J2ME Loader's installer; the menu picks it up on the next resume.
 */
public final class J2me {
    public static final String PKG = "ru.playsoftware.j2meloader";
    /** Menu entry action for an installed game: ACTION_PREFIX + folder name. */
    public static final String ACTION_PREFIX = "candybar.j2me:";
    private static final String CONFIG_ACTIVITY = PKG + ".config.ConfigActivity";

    public static final class Game {
        /** Folder name (= MIDlet-Name, the start key) and the label shown in the menu (MIDlet-1's name). */
        public final String dir, label;
        public final Bitmap icon;

        Game(String dir, String label, Bitmap icon) {
            this.dir = dir;
            this.label = label;
            this.icon = icon;
        }
    }

    private J2me() { }

    public static boolean available(Context c) {
        try { c.getPackageManager().getPackageInfo(PKG, 0); return true; } catch (Exception e) { return false; }
    }

    private static File home() { return new File(Environment.getExternalStorageDirectory(), "J2ME-Loader"); }

    private static File converted() { return new File(home(), "converted"); }

    /** Installed games with their icons. */
    public static List<Game> installed() {
        List<Game> out = new ArrayList<>();
        File[] dirs = converted().listFiles();
        if (dirs != null) for (File d : dirs) {
            if (!new File(d, "converted.dex").exists()) continue;
            Bitmap icon = null;
            File f = new File(d, "icon.png");
            if (f.exists()) try { icon = BitmapFactory.decodeFile(f.getPath()); } catch (Exception ignored) { }
            out.add(new Game(d.getName(), label(new File(d, "converted.dex.conf"), d.getName()), icon));
        }
        return out;
    }

    /**
     * Menu label: the MIDlet's own name from "MIDlet-1: Name, icon, class" (MIDlet-Name often carries a
     * re-uploader's tag, e.g. "Bounce Tales by some.blogspot.com"); the folder name otherwise.
     */
    private static String label(File conf, String fallback) {
        try (InputStream in = new FileInputStream(conf)) {
            byte[] b = new byte[(int) Math.min(conf.length(), 16384)];
            int n = in.read(b);
            for (String line : new String(b, 0, Math.max(0, n), "UTF-8").split("\r?\n")) {
                if (!line.startsWith("MIDlet-1:")) continue;
                String name = line.substring(9).split(",")[0].trim();
                if (!name.isEmpty()) return name;
            }
        } catch (Exception ignored) { }
        return fallback;
    }

    /** Changes when a game is installed or removed (menu reload check). */
    public static long stamp() {
        File d = converted();
        String[] l = d.list();
        return d.lastModified() * 31 + (l == null ? 0 : l.length);
    }

    /** Starts an installed game; the first time it gets our ZMI profile so the emulator's settings screen is skipped. */
    public static Intent startIntent(String dirName) {
        File dir = new File(converted(), dirName);
        File cfgDir = new File(new File(home(), "configs"), dirName);
        File cfg = new File(cfgDir, "config.json"), tpl = new File(home(), "templates/ZMI/config.json");
        if (!cfg.exists() && tpl.exists()) {
            cfgDir.mkdirs();
            copy(tpl, cfg);
            // the profile says W810i; Nokia games check for a Nokia phone and quit otherwise (Bounce Tales)
            if (nokia(new File(dir, "converted.dex.conf"))) replaceIn(cfg, W810I, NOKIA);
        }
        // clear J2ME Loader's task: a leftover installer window or app list would otherwise come up instead
        return new Intent(Intent.ACTION_VIEW, Uri.parse(dir.getPath()))
                .setComponent(new ComponentName(PKG, CONFIG_ACTIVITY))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra("midletName", dirName);
    }

    private static final String W810I = "SonyEricssonW810i/R4EA031", NOKIA = "Nokia6300/07.21";

    /** A Nokia game: Nokia vendor or a Nokia-* manifest attribute (e.g. "Nokia-Platform: Nokia*"). */
    private static boolean nokia(File conf) {
        try (InputStream in = new FileInputStream(conf)) {
            byte[] b = new byte[(int) Math.min(conf.length(), 16384)];
            int n = in.read(b);
            for (String line : new String(b, 0, Math.max(0, n), "UTF-8").split("\r?\n")) {
                if (line.startsWith("Nokia-") || (line.startsWith("MIDlet-Vendor:") && line.contains("Nokia"))) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    private static void replaceIn(File f, String from, String to) {
        try {
            byte[] b = new byte[(int) f.length()];
            try (InputStream in = new FileInputStream(f)) { int off = 0, n; while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n; }
            String s = new String(b, "UTF-8").replace(from, to);
            try (OutputStream out = new FileOutputStream(f)) { out.write(s.getBytes("UTF-8")); }
        } catch (Exception e) {
            Log.w("CANDYBAR", "config edit failed", e);
        }
    }

    private static void copy(File from, File to) {
        try (InputStream in = new FileInputStream(from); OutputStream out = new FileOutputStream(to)) {
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
        } catch (Exception e) {
            Log.w("CANDYBAR", "config copy failed", e);
        }
    }
}

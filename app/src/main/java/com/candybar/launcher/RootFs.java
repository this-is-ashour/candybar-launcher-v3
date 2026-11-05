package com.candybar.launcher;

import android.util.Log;

import java.io.File;

/**
 * File operations through su, for the SD card: KitKat only lets apps holding WRITE_MEDIA_STORAGE write to
 * secondary storage. The launcher has root (SuperSU), so writes that fail normally are retried here.
 * Paths are single-quoted for the shell; only busybox basics are used.
 */
final class RootFs {
    private static final String BB = "/system/xbin/busybox";

    private RootFs() { }

    static String q(File f) { return "'" + f.getAbsolutePath().replace("'", "'\\''") + "'"; }

    /** Runs a shell command as root; true on exit status 0. Call from a background thread for big copies. */
    static boolean run(String cmd) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
            int rc = p.waitFor();
            if (rc != 0) Log.w("CANDYBAR", "root fs rc=" + rc + ": " + cmd);
            return rc == 0;
        } catch (Exception e) {
            Log.w("CANDYBAR", "root fs failed: " + cmd, e);
            return false;
        }
    }

    /** Runs a shell command as root and returns its standard output ("" on failure). Background thread. */
    static String out(String cmd) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            java.io.InputStream in = p.getInputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            p.waitFor();
            return b.toString("UTF-8");
        } catch (Exception e) {
            Log.w("CANDYBAR", "root out failed: " + cmd, e);
            return "";
        }
    }

    static boolean copy(File src, File dst) { return run(BB + " cp -a " + q(src) + " " + q(dst)); }

    static boolean move(File src, File dst) { return run(BB + " mv " + q(src) + " " + q(dst)); }

    static boolean delete(File f) { return run(BB + " rm -rf " + q(f)); }

    static boolean mkdir(File d) { return run(BB + " mkdir " + q(d)); }
}

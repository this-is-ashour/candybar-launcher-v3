package com.candybar.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Per-app custom icons picked from the device (PNG or any image).
 * The picked image is scaled to ICON_SIZE and copied into the app's
 * private storage, so the original file can be deleted safely.
 */
public final class CustomIcons {

    public static final int REQUEST_PICK = 4721;

    private static final int ICON_SIZE = 96;
    private static final String DIR = "custom_icons";
    private static final Map<String, Bitmap> CACHE = new HashMap<String, Bitmap>();
    private static String pendingKey;

    private CustomIcons() {}

    /** System picker for an image. Start it with startActivityForResult(intent, REQUEST_PICK). */
    public static Intent pickIntent(String key) {
        pendingKey = key;
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        return i;
    }

    /** Call from Activity.onActivityResult. Returns true if the request was ours. */
    public static boolean handleResult(Context ctx, int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_PICK) return false;
        String key = pendingKey;
        pendingKey = null;
        if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null && key != null) {
            set(ctx, key, data.getData());
        }
        return true;
    }

    /** Copies the picked image into private storage for this key. */
    public static boolean set(Context ctx, String key, Uri uri) {
        if (ctx == null || key == null || uri == null) return false;
        InputStream in = null;
        try {
            in = ctx.getContentResolver().openInputStream(uri);
            if (in == null) return false;
            Bitmap src = BitmapFactory.decodeStream(in);
            if (src == null) return false;
            Bitmap scaled = Bitmap.createScaledBitmap(src, ICON_SIZE, ICON_SIZE, true);

            File f = fileFor(ctx, key);
            f.getParentFile().mkdirs();
            OutputStream out = new FileOutputStream(f);
            try {
                scaled.compress(Bitmap.CompressFormat.PNG, 100, out);
            } finally {
                out.close();
            }
            CACHE.put(key, BitmapFactory.decodeFile(f.getAbsolutePath()));
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (in != null) {
                try { in.close(); } catch (Exception ignored) {}
            }
        }
    }

    /** Returns the custom icon for this key, or null if none is set. */
    public static Bitmap load(Context ctx, String key) {
        if (ctx == null || key == null) return null;
        if (CACHE.containsKey(key)) return CACHE.get(key);
        Bitmap b = null;
        File f = fileFor(ctx, key);
        if (f.exists()) b = BitmapFactory.decodeFile(f.getAbsolutePath());
        CACHE.put(key, b);
        return b;
    }

    public static boolean has(Context ctx, String key) {
        return load(ctx, key) != null;
    }

    /** Removes the custom icon so the app goes back to its normal icon. */
    public static void reset(Context ctx, String key) {
        if (ctx == null || key == null) return;
        fileFor(ctx, key).delete();
        CACHE.put(key, null);
    }

    private static File fileFor(Context ctx, String key) {
        String safe = key.replaceAll("[^a-zA-Z0-9._-]", "_");
        return new File(new File(ctx.getFilesDir(), DIR), safe + ".png");
    }
}

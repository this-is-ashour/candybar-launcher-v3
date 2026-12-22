package com.candybar.launcher;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.provider.MediaStore;
import android.util.Log;
import android.util.LruCache;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Gallery data: albums (media store buckets), photos and videos, thumbnails and screen-sized images (cached). */
public final class Gallery {
    public static final class Item {
        public final long id;             // media store id, -1 for a plain file
        public final String path;
        public final boolean video;
        public final int orientation;     // degrees
        public final long date, size, duration;
        public final int width, height;

        Item(long id, String path, boolean video, int orientation, long date, long size, int width, int height, long duration) {
            this.id = id;
            this.path = path;
            this.video = video;
            this.orientation = orientation;
            this.date = date;
            this.size = size;
            this.width = width;
            this.height = height;
            this.duration = duration;
        }

        public String name() { return new File(path).getName(); }

        public Uri uri() {
            if (id < 0) return Uri.fromFile(new File(path));
            return ContentUris.withAppendedId(video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    : MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
        }

        String key() { return (video ? "v" : "i") + (id >= 0 ? id : path); }
    }

    public static final class Album {
        public final String name, folder;
        public final List<Item> items;

        Album(String name, String folder, List<Item> items) {
            this.name = name;
            this.folder = folder;
            this.items = items;
        }
    }

    private Gallery() { }

    /** All photos and videos, newest first. */
    public static List<Item> all(Context c) {
        if (Demo.on) return Demo.gallery();
        List<Item> out = new ArrayList<>();
        query(c, false, out);
        query(c, true, out);
        java.util.Collections.sort(out, new Comparator<Item>() {
            @Override public int compare(Item a, Item b) { return Long.compare(b.date, a.date); }
        });
        return out;
    }

    private static void query(Context c, boolean video, List<Item> out) {
        Uri u = video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        String[] proj = video
                ? new String[]{"_id", "_data", "datetaken", "date_modified", "_size", "width", "height", "duration"}
                : new String[]{"_id", "_data", "datetaken", "date_modified", "_size", "width", "height", "orientation"};
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(u, proj, null, null, null);
            while (cur != null && cur.moveToNext()) {
                String path = cur.getString(1);
                if (path == null || !new File(path).exists()) continue;
                long taken = cur.getLong(2);
                long date = taken > 0 ? taken : cur.getLong(3) * 1000L;
                out.add(new Item(cur.getLong(0), path, video, video ? 0 : cur.getInt(7), date, cur.getLong(4),
                        cur.getInt(5), cur.getInt(6), video ? cur.getLong(7) : 0));
            }
        } catch (Exception e) {
            Log.w("CANDYBAR", "gallery query", e);
        } finally {
            if (cur != null) cur.close();
        }
    }

    /** Albums by folder, the one with the newest item first. */
    public static List<Album> albums(List<Item> all) {
        Map<String, List<Item>> m = new LinkedHashMap<>();
        for (Item it : all) {
            String folder = new File(it.path).getParent();
            List<Item> l = m.get(folder);
            if (l == null) m.put(folder, l = new ArrayList<>());
            l.add(it);
        }
        List<Album> out = new ArrayList<>();
        for (Map.Entry<String, List<Item>> e : m.entrySet()) {
            out.add(new Album(albumName(e.getKey()), e.getKey(), e.getValue()));
        }
        return out;
    }

    private static String albumName(String folder) {
        String n = new File(folder).getName();
        if (n.equals("ZMI_Photo") || n.equals("Camera")) return I18n.t("gallery_camera");
        if (n.equals("Screenshots")) return I18n.t("gallery_screenshots");
        if (n.equals("Download")) return I18n.t("gallery_downloads");
        return n;
    }

    /** Images (and videos) in a folder, for the file manager's viewer; newest first. */
    public static List<Item> folder(File dir) {
        List<Item> out = new ArrayList<>();
        File[] l = dir.listFiles();
        if (l == null) return out;
        for (File f : l) {
            if (!isImage(f) && !isVideo(f)) continue;
            out.add(new Item(-1, f.getPath(), isVideo(f), isVideo(f) ? 0 : exifRotation(f.getPath()), f.lastModified(),
                    f.length(), 0, 0, 0));
        }
        java.util.Collections.sort(out, new Comparator<Item>() {
            @Override public int compare(Item a, Item b) { return Long.compare(b.date, a.date); }
        });
        return out;
    }

    public static boolean isImage(File f) {
        return Arrays.asList("jpg", "jpeg", "png", "gif", "bmp", "webp").contains(FilesScreen.ext(f));
    }

    public static boolean isVideo(File f) {
        return Arrays.asList("mp4", "3gp", "3gpp", "mkv", "webm", "avi").contains(FilesScreen.ext(f));
    }

    private static int exifRotation(String path) {
        try {
            int o = new ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            return o == ExifInterface.ORIENTATION_ROTATE_90 ? 90 : o == ExifInterface.ORIENTATION_ROTATE_180 ? 180
                    : o == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    // ---------------------------------------------------------------- bitmaps

    /** Decoded bitmaps: thumbnails ("t" keys) and screen images ("s" keys), ~6 MB. */
    private static final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(6 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private static final ExecutorService loader = Executors.newSingleThreadExecutor();
    private static final java.util.Set<String> pending = new java.util.HashSet<>();

    /** A square-ish thumbnail, or null while it loads in the background ({@code done} runs on the loader thread). */
    public static Bitmap thumb(final Context c, final Item it, final Runnable done) {
        return get(c, "t" + it.key(), it, true, done);
    }

    /** The picture fitted to about twice the screen (for zoom), rotated upright; null while loading. */
    public static Bitmap screen(final Context c, final Item it, final Runnable done) {
        return get(c, "s" + it.key(), it, false, done);
    }

    private static Bitmap get(final Context c, final String key, final Item it, final boolean thumb, final Runnable done) {
        Bitmap b = cache.get(key);
        if (b != null) return b;
        synchronized (pending) {
            if (!pending.add(key)) return null;
        }
        loader.execute(new Runnable() {
            @Override public void run() {
                Bitmap bm = null;
                try {
                    bm = thumb ? loadThumb(c, it) : loadScreen(it);
                } catch (Throwable t) {
                    Log.w("CANDYBAR", "gallery decode " + it.path, t);
                }
                if (bm != null) cache.put(key, bm);
                synchronized (pending) { pending.remove(key); }
                if (done != null) done.run();
            }
        });
        return null;
    }

    private static Bitmap loadThumb(Context c, Item it) {
        Bitmap b = null;
        if (it.id >= 0) {
            b = it.video
                    ? MediaStore.Video.Thumbnails.getThumbnail(c.getContentResolver(), it.id, MediaStore.Video.Thumbnails.MICRO_KIND, null)
                    : MediaStore.Images.Thumbnails.getThumbnail(c.getContentResolver(), it.id, MediaStore.Images.Thumbnails.MICRO_KIND, null);
        } else if (it.video) {
            b = android.media.ThumbnailUtils.createVideoThumbnail(it.path, MediaStore.Video.Thumbnails.MICRO_KIND);
        }
        if (b == null && !it.video) b = decode(it.path, 160);
        return b == null ? null : rotate(b, it.video ? 0 : it.orientation);
    }

    /** The picture at screen size, decoded on the spot (not cached). */
    static Bitmap picture(Item it) { return loadScreen(it); }

    private static Bitmap loadScreen(Item it) {
        if (it.video) return null;
        return rotate(decode(it.path, 640), it.orientation);
    }

    /** Decodes with a power-of-two sample so the longer side is at least {@code target}. */
    private static Bitmap decode(String path, int target) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        int longer = Math.max(o.outWidth, o.outHeight), s = 1;
        while (longer / (s * 2) >= target) s *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = s;
        o.inPreferredConfig = Bitmap.Config.RGB_565;
        return BitmapFactory.decodeFile(path, o);
    }

    private static Bitmap rotate(Bitmap b, int deg) {
        if (b == null || deg % 360 == 0) return b;
        Matrix m = new Matrix();
        m.postRotate(deg);
        Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        if (r != b) b.recycle();
        return r;
    }

    public static void forget(Item it) {
        cache.remove("t" + it.key());
        cache.remove("s" + it.key());
    }

    /** Deletes the file and its media store row; the SD card needs root (KitKat). */
    public static boolean delete(Context c, Item it) {
        File f = new File(it.path);
        try {
            if (it.id >= 0) c.getContentResolver().delete(it.uri(), null, null);
        } catch (Exception e) {
            Log.w("CANDYBAR", "gallery delete row", e);
        }
        if (f.exists() && !f.delete()) RootFs.delete(f);
        forget(it);
        return !f.exists();
    }

    public static String size(long bytes) {
        return bytes >= 1048576 ? String.format(Locale.US, "%.1f MB", bytes / 1048576f) : (bytes / 1024) + " KB";
    }
}

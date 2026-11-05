package com.candybar.launcher;

import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.MediaStore;
import android.util.Log;

import java.io.File;
import java.io.InputStream;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Music library from the media store (music files, plus everything audio when no music is tagged). */
public final class MusicLib {
    public static final class Track {
        public final long id, albumId;
        public final String title, artist, album, path;
        public final long duration;

        Track(long id, String title, String artist, String album, long albumId, String path, long duration) {
            this.id = id;
            this.title = title == null || title.isEmpty() ? new File(path).getName() : title;
            this.artist = artist == null || artist.equals(MediaStore.UNKNOWN_STRING) ? I18n.t("music_unknown_artist") : artist;
            this.album = album == null ? "" : album;
            this.albumId = albumId;
            this.path = path;
            this.duration = duration;
        }

        public String folder() { return new File(path).getParent(); }
    }

    private MusicLib() { }

    /** All tracks, alphabetical by title. Ringtones/notifications are left out unless nothing else exists. */
    public static List<Track> tracks(Context c) {
        List<Track> music = query(c, MediaStore.Audio.Media.IS_MUSIC + " != 0");
        List<Track> out = music.isEmpty() ? query(c, null) : music;
        final Collator coll = Collator.getInstance(new Locale("tr"));
        java.util.Collections.sort(out, new Comparator<Track>() {
            @Override public int compare(Track a, Track b) { return coll.compare(a.title, b.title); }
        });
        return out;
    }

    private static List<Track> query(Context c, String where) {
        List<Track> out = new ArrayList<>();
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, new String[]{
                    MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DATA,
                    MediaStore.Audio.Media.DURATION}, where, null, null);
            while (cur != null && cur.moveToNext()) {
                String path = cur.getString(5);
                if (path == null) continue;
                out.add(new Track(cur.getLong(0), cur.getString(1), cur.getString(2), cur.getString(3), cur.getLong(4), path,
                        cur.getLong(6)));
            }
        } catch (Exception e) {
            Log.w("CANDYBAR", "music query failed", e);
        } finally {
            if (cur != null) cur.close();
        }
        return out;
    }

    /** Groups tracks by a key (artist, album or folder) keeping the first-seen order sorted by key. */
    public static Map<String, List<Track>> group(List<Track> tracks, int by) {
        Map<String, List<Track>> m = new LinkedHashMap<>();
        List<String> keys = new ArrayList<>();
        Map<String, List<Track>> tmp = new HashMap<>();
        for (Track t : tracks) {
            String k = by == 0 ? t.artist : by == 1 ? (t.album.isEmpty() ? "?" : t.album) : t.folder();
            List<Track> l = tmp.get(k);
            if (l == null) { tmp.put(k, l = new ArrayList<>()); keys.add(k); }
            l.add(t);
        }
        final Collator coll = Collator.getInstance(new Locale("tr"));
        java.util.Collections.sort(keys, new Comparator<String>() {
            @Override public int compare(String a, String b) { return coll.compare(a, b); }
        });
        for (String k : keys) m.put(k, tmp.get(k));
        return m;
    }

    private static final Map<Long, Bitmap> art = new HashMap<>();

    /** Album cover (cached, scaled to ~120 px), or null. */
    public static Bitmap albumArt(Context c, long albumId) {
        if (albumId <= 0) return null;
        if (art.containsKey(albumId)) return art.get(albumId);
        Bitmap b = null;
        Uri u = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId);
        try (InputStream in = c.getContentResolver().openInputStream(u)) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 2;
            b = BitmapFactory.decodeStream(in, null, o);
        } catch (Exception ignored) { }
        art.put(albumId, b);
        return b;
    }

    /**
     * Rescan the storage. Files copied by some tools (e.g. an SSH server app) are private to its uid and unreadable for the
     * media scanner and players, so first hand them to media_rw with group-readable permissions (root).
     */
    public static void rescan(final Context c, final Runnable done) {
        new Thread(new Runnable() {
            @Override public void run() {
                RootFs.run("/system/xbin/busybox find /data/media/0 ! -user 1023 -exec /system/xbin/busybox chown 1023:1023 {} + ;"
                        + " /system/xbin/busybox find /data/media/0 -type f ! -perm -0040 -exec /system/xbin/busybox chmod 664 {} +");
                // full rescan of the primary storage (protected broadcast: sent as root)
                RootFs.run("am broadcast -a android.intent.action.MEDIA_MOUNTED -d file:///storage/emulated/0");
                try { Thread.sleep(4000); } catch (InterruptedException ignored) { }
                art.clear();
                if (done != null) done.run();
            }
        }).start();
    }
}

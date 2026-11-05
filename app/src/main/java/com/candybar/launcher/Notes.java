package com.candybar.launcher;

import android.os.Environment;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Notes are plain UTF-8 text files in /sdcard/Notes (readable from a computer and in the file manager).
 * The first non-empty line is the title; the list is ordered by last change.
 */
public final class Notes {
    public static final class Note {
        public final File file;
        public final String text;

        Note(File file, String text) {
            this.file = file;
            this.text = text;
        }

        public String title() {
            for (String l : text.split("\n")) if (!l.trim().isEmpty()) return l.trim();
            return "";
        }

        /** The text after the title line, on one line. */
        public String preview() {
            String t = text.trim();
            int nl = t.indexOf('\n');
            return nl < 0 ? "" : t.substring(nl + 1).trim().replaceAll("\\s+", " ");
        }

        public long modified() { return file.lastModified(); }
    }

    private Notes() { }

    public static File dir() { return new File(Environment.getExternalStorageDirectory(), "Notes"); }

    public static List<Note> all() {
        if (Demo.on) return Demo.notes();
        List<Note> out = new ArrayList<>();
        File[] l = dir().listFiles();
        if (l == null) return out;
        Arrays.sort(l, new Comparator<File>() {
            @Override public int compare(File a, File b) { return Long.compare(b.lastModified(), a.lastModified()); }
        });
        for (File f : l) {
            if (f.isFile() && f.getName().toLowerCase(Locale.US).endsWith(".txt")) out.add(new Note(f, read(f)));
        }
        return out;
    }

    public static String read(File f) {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return b.toString("UTF-8").replace("\r\n", "\n");
        } catch (Exception e) {
            return "";
        }
    }

    /** A new file name for a note (yyyyMMdd-HHmmss.txt, unique). */
    public static File newFile() {
        String base = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        File f = new File(dir(), base + ".txt");
        for (int i = 2; f.exists(); i++) f = new File(dir(), base + "-" + i + ".txt");
        return f;
    }

    /** Writes the note; empty text deletes it. Returns false on failure. */
    public static boolean save(File f, String text) {
        if (text.trim().isEmpty()) {
            if (f.exists()) f.delete();
            return true;
        }
        dir().mkdirs();
        try (OutputStream out = new FileOutputStream(f)) {
            out.write(text.getBytes("UTF-8"));
            return true;
        } catch (Exception e) {
            Log.w("CANDYBAR", "note save", e);
            return false;
        }
    }

    public static boolean delete(File f) { return !f.exists() || f.delete(); }
}

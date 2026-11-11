package com.candybar.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import com.candybar.launcher.contacts.PhoneBook;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Demo data for screenshots (user guide): made-up contacts, conversations, calls, notes and generated placeholder
 * photos instead of the phone's own. Only test scripts turn it on (debug build, "candybar.demo" extra); it lasts until
 * turned off or the process restarts. Nothing is written to the phone's providers.
 */
public final class Demo {
    public static volatile boolean on;
    private static File dir;

    private Demo() { }

    private static final String[][] PEOPLE = {   // name, number, label
            {"Ayşe Yılmaz", "+905550000101", "Mobile"},
            {"Barış Demir", "+905550000102", "Mobile"},
            {"Can Öztürk", "+905550000103", "Home"},
            {"Deniz Kaya", "+905550000104", "Mobile"},
            {"Elif Şahin", "+905550000105", "Work"},
            {"Ferhat Aydın", "+905550000106", "Mobile"},
            {"Gizem Çelik", "+905550000107", "Mobile"},
            {"Hakan Arslan", "+905550000108", "Home"},
    };

    static void set(Context c, boolean enable) {
        on = enable;
        if (!enable) return;
        dir = new File(c.getCacheDir(), "demo");
        new Thread(new Runnable() {
            @Override public void run() { prepareFiles(); }
        }).start();
    }

    // ---------------------------------------------------------------- data

    public static List<PhoneBook.Person> persons() {
        List<PhoneBook.Person> out = new ArrayList<>();
        for (int i = 0; i < PEOPLE.length; i++) {
            PhoneBook.Person p = new PhoneBook.Person(-100 - i, PEOPLE[i][0]);
            p.numbers.add(PEOPLE[i][1]);
            p.numberLabels.add(PEOPLE[i][2]);
            out.add(p);
        }
        return out;
    }

    static List<ContactPickerScreen.Entry> entries() {
        List<ContactPickerScreen.Entry> out = new ArrayList<>();
        for (int i = 0; i < PEOPLE.length; i++) {
            String[] p = PEOPLE[i];
            out.add(new ContactPickerScreen.Entry(-100 - i, p[0], p[1], p[2], T9.digits(p[1])));
        }
        return out;
    }

    static List<Sms.Thread> threads() {
        long now = System.currentTimeMillis();
        String[][] t = {   // name / address, snippet, minutes ago, outgoing, unread
                {"0", "Akşam 8'de buluşuyoruz, unutma!", "12", "0", "1"},
                {"1", "Sen: Tamamdır, yarın görüşürüz.", "95", "1", "0"},
                {"OPERATOR", "Paketinizin %80'ini kullandınız.", "300", "0", "0"},
                {"2", "Fotoğrafları gönderdim, bakarsın.", "1500", "0", "0"},
                {"3", "Sen: Doğum günün kutlu olsun!", "3000", "1", "0"},
                {"KARGO", "Gönderiniz yola çıktı. Takip no: 0000000000", "6000", "0", "0"},
        };
        List<Sms.Thread> out = new ArrayList<>();
        for (int i = 0; i < t.length; i++) {
            boolean person = t[i][0].length() == 1;
            String[] p = person ? PEOPLE[Integer.parseInt(t[i][0])] : null;
            Sms.Thread th = new Sms.Thread(-100 - i, person ? p[1] : t[i][0]);
            th.name = person ? p[0] : null;
            th.snippet = t[i][1].startsWith("Sen: ") ? t[i][1].substring(5) : t[i][1];
            th.date = now - Long.parseLong(t[i][2]) * 60000L;
            th.lastOutgoing = "1".equals(t[i][3]);
            th.unread = Integer.parseInt(t[i][4]);
            th.count = 3 + i;
            out.add(th);
        }
        return out;
    }

    static List<Calls.Entry> calls() {
        long now = System.currentTimeMillis();
        int[][] c = {   // person (-1 = unknown number), type, minutes ago, seconds, count
                {0, Calls.IN, 20, 184, 1}, {3, Calls.OUT, 75, 62, 1}, {-1, Calls.MISSED, 240, 0, 2},
                {1, Calls.OUT, 1400, 305, 1}, {5, Calls.IN, 2900, 41, 1}, {2, Calls.MISSED, 4400, 0, 1},
        };
        List<Calls.Entry> out = new ArrayList<>();
        for (int[] e : c) {
            String[] p = e[0] >= 0 ? PEOPLE[e[0]] : null;
            Calls.Entry en = new Calls.Entry(p != null ? p[1] : "02120000000", p != null ? p[0] : null, e[1],
                    now - e[2] * 60000L, e[3]);
            en.count = e[4];
            out.add(en);
        }
        return out;
    }

    static List<Notes.Note> notes() {
        List<Notes.Note> out = new ArrayList<>();
        File[] l = new File(dir, "notes").listFiles();
        if (l == null) return out;
        java.util.Arrays.sort(l, new java.util.Comparator<File>() {
            @Override public int compare(File a, File b) { return Long.compare(b.lastModified(), a.lastModified()); }
        });
        for (File f : l) out.add(new Notes.Note(f, Notes.read(f)));
        return out;
    }

    static List<Gallery.Item> gallery() {
        List<Gallery.Item> out = new ArrayList<>();
        for (String album : new String[]{"Camera", "Screenshots"}) {
            File[] l = new File(dir, album).listFiles();
            if (l == null) continue;
            java.util.Arrays.sort(l);
            for (File f : l) out.add(new Gallery.Item(-1, f.getPath(), false, 0, f.lastModified(), f.length(), 640, 480, 0));
        }
        // sample videos (pushed by the screenshot script to cache/demo/Videos, world-readable for the media server)
        File[] v = new File(dir, "Videos").listFiles();
        if (v != null) for (File f : v) {
            long ms = 0;
            android.media.MediaMetadataRetriever r = new android.media.MediaMetadataRetriever();
            try {
                r.setDataSource(f.getPath());
                ms = Long.parseLong(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));
            } catch (Exception ignored) {
            } finally {
                try { r.release(); } catch (Exception ignored) { }
            }
            out.add(new Gallery.Item(-1, f.getPath(), true, 0, f.lastModified(), f.length(), 320, 240, ms));
        }
        java.util.Collections.sort(out, new java.util.Comparator<Gallery.Item>() {
            @Override public int compare(Gallery.Item x, Gallery.Item y) { return Long.compare(y.date, x.date); }
        });
        return out;
    }

    // ---------------------------------------------------------------- files

    /** Writes the demo notes and draws the placeholder photos (once). */
    private static void prepareFiles() {
        long now = System.currentTimeMillis();
        String[][] notes = {
                {"Alışveriş listesi\nSüt, ekmek, yumurta\nKahve\nPil (AA)", "30"},
                {"Toplantı notları\nPazartesi 10:00 proje sunumu.\nSlaytları perşembeye kadar bitir.", "600"},
                {"Kitap önerileri\nSimyacı\nKürk Mantolu Madonna", "4000"},
        };
        File nd = new File(dir, "notes");
        nd.mkdirs();
        for (int i = 0; i < notes.length; i++) {
            File f = new File(nd, "demo" + i + ".txt");
            write(f, notes[i][0].getBytes());
            f.setLastModified(now - Long.parseLong(notes[i][1]) * 60000L);
        }
        int[][] colors = {
                {0xFF1E88E5, 0xFF80DEEA}, {0xFFF4511E, 0xFFFFD54F}, {0xFF43A047, 0xFFC5E1A5}, {0xFF8E24AA, 0xFFF48FB1},
                {0xFF00897B, 0xFF4DD0E1}, {0xFFFB8C00, 0xFFFFF59D}, {0xFF3949AB, 0xFFB39DDB}, {0xFF6D4C41, 0xFFFFCC80},
        };
        for (int i = 0; i < colors.length; i++) {
            String album = i < 6 ? "Camera" : "Screenshots";
            File d = new File(dir, album);
            d.mkdirs();
            File f = new File(d, String.format(java.util.Locale.US, "IMG_%02d.jpg", i));
            if (f.exists()) continue;
            Bitmap b = placeholder(640, 480, colors[i][0], colors[i][1], i);
            try (OutputStream o = new FileOutputStream(f)) {
                b.compress(Bitmap.CompressFormat.JPEG, 85, o);
            } catch (Exception ignored) { }
            b.recycle();
            f.setLastModified(now - i * 3600000L);
        }
    }

    /** A landscape-like placeholder: sky gradient, a sun and two hills. */
    private static Bitmap placeholder(int w, int h, int c0, int c1, int seed) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, h, c1, c0, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        float sx = w * (0.25f + 0.1f * (seed % 5)), sy = h * 0.32f;
        p.setShader(new RadialGradient(sx, sy, h * 0.16f, 0xFFFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(sx, sy, h * 0.16f, p);
        p.setShader(null);
        p.setColor((c0 & 0x00FFFFFF) | 0xB0000000);
        c.drawCircle(w * 0.2f, h * 1.25f, h * 0.65f, p);
        p.setColor((c0 & 0x00FFFFFF) | 0xFF000000);
        c.drawCircle(w * 0.85f, h * 1.35f, h * 0.7f, p);
        return b;
    }

    private static void write(File f, byte[] data) {
        try (OutputStream o = new FileOutputStream(f)) {
            o.write(data);
        } catch (Exception ignored) { }
    }
}

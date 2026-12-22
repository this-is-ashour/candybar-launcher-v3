package com.candybar.launcher;

import android.content.ContentValues;
import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Key sounds and ringing tones in the style of old Nokia phones. Everything is synthesised here; no recordings or
 * tunes of Nokia are included. Key sounds use the system stream, so the Silent and Vibrate profiles mute them.
 */
final class KeySounds {
    static final String PREF = "key_sound", PREF_VOLUME = "key_sound_volume", OFF = "off";
    /** beep: Series 40 key tone; click: S60's short tick; tones: a different note on every number key. */
    static final String[] ALL = {OFF, "click", "beep", "tones"};
    private static final int RATE = 22050;

    /** What a key does decides its sound. */
    static final int KEY = 0, SELECT = 1, BACK = 2;

    private static final AudioTrack[] tracks = new AudioTrack[13];
    private static String loaded = "";

    private KeySounds() { }

    static String current(Context c) { return Ui.get(c, PREF, "click"); }

    static int volume(Context c) { return Ui.prefs(c).getInt(PREF_VOLUME, 2); }

    static void setVolume(Context c, int v) { Ui.prefs(c).edit().putInt(PREF_VOLUME, v).apply(); }

    /** @param digit 0..9 for a number key, else -1 */
    static void play(Context c, int kind, int digit) {
        String s = current(c);
        int vol = volume(c);
        if (OFF.equals(s) || vol == 0) return;
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am == null || am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) return;
        if (!loaded.equals(s + vol)) {
            for (int i = 0; i < tracks.length; i++) {
                if (tracks[i] != null) tracks[i].release();
                tracks[i] = null;
            }
            loaded = s + vol;
        }
        int slot = digit >= 0 && "tones".equals(s) ? 3 + digit : kind;
        try {
            AudioTrack t = tracks[slot];
            if (t == null) t = tracks[slot] = track(sample(s, slot, vol / 3f));
            else {
                t.stop();
                t.reloadStaticData();
            }
            t.play();
        } catch (IllegalStateException e) {   // no audio track free: a missing click is no reason to fail the key
            android.util.Log.w("CANDYBAR", "key sound", e);
            tracks[slot] = null;
        }
    }

    private static AudioTrack track(short[] pcm) {
        AudioTrack t = new AudioTrack(AudioManager.STREAM_SYSTEM, RATE, AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT, pcm.length * 2, AudioTrack.MODE_STATIC);
        t.write(pcm, 0, pcm.length);
        return t;
    }

    static short[] sample(String set, int slot, float vol) {
        if ("click".equals(set)) {   // 12 ms, falling pitch; lower for "back"
            double f = slot == BACK ? 900 : slot == SELECT ? 1900 : 1500;
            short[] o = new short[RATE * 25 / 1000];
            double ph = 0;
            for (int i = 0; i < o.length; i++) {
                double t = i / (double) RATE;
                ph += 2 * Math.PI * f * (1 - t * 14) / RATE;
                o[i] = (short) (Math.sin(ph) * Math.exp(-t * 320) * 26000 * vol);
            }
            return o;
        }
        if (slot >= 3) {             // C major from C6, one note per digit
            int[] semi = {-1, 0, 2, 4, 5, 7, 9, 11, 12, 14};
            return note(1046.5 * Math.pow(2, semi[slot - 3] / 12.0), 90, vol * 0.8f);
        }
        return note(slot == BACK ? 988 : slot == SELECT ? 1760 : 1318, slot == SELECT ? 70 : 55, vol * 0.8f);
    }

    /** One note of a buzzer-like voice: a few odd harmonics, soft attack and release. */
    private static short[] note(double f, int ms, float vol) {
        short[] o = new short[RATE * ms / 1000];
        int fade = Math.min(o.length / 3, RATE * 6 / 1000);
        for (int i = 0; i < o.length; i++) {
            double a = 2 * Math.PI * f * i / RATE, v = Math.sin(a);
            if (f * 3 < RATE / 2) v += Math.sin(3 * a) / 4;
            if (f * 5 < RATE / 2) v += Math.sin(5 * a) / 9;
            double env = Math.min(1, Math.min(i, o.length - 1 - i) / (double) fade);
            o[i] = (short) (v * env * 19000 * vol);
        }
        return o;
    }

    // ---------------------------------------------------------------- ringing and message tones

    /** Name, "r" ringing tone / "n" message tone, tempo (ms per 1/16), notes: semitone from A4 : length, "-" is a rest. */
    private static final String[][] TONES = {
            {"Candybar Classic", "r", "62", "15:2 19:2 22:2 27:4 -:2 22:2 27:2 31:6 -:2 29:2 27:2 24:2 22:4 -:2 19:2 22:2 15:6 -:8"},
            {"Candybar Bounce", "r", "70", "12:1 -:1 12:1 -:1 19:2 16:2 12:2 -:2 14:1 -:1 14:1 -:1 21:2 17:2 14:2 -:2 16:2 19:2 24:4 23:2 19:2 24:4 -:8"},
            {"Candybar Ring Ring", "r", "40", "19:1 24:1 19:1 24:1 19:1 24:1 19:1 24:1 19:1 24:1 19:1 24:1 -:8 19:1 24:1 19:1 24:1 19:1 24:1 19:1 24:1 19:1 24:1 19:1 24:1 -:24"},
            {"Candybar Message", "n", "55", "24:2 -:1 24:2 -:1 31:4"},
            {"Candybar SMS", "n", "60", "22:1 -:1 22:1 -:1 22:1 -:3 22:3 -:1 22:3 -:3 22:1 -:1 22:1 -:1 22:1"},   // "SMS" in Morse
    };

    static short[] tune(String notes, int unit) {
        String[] ns = notes.split(" ");
        int total = 0, at = 0;
        for (String n : ns) total += RATE * unit * Integer.parseInt(n.substring(n.indexOf(':') + 1)) / 1000;
        short[] out = new short[total];
        for (String n : ns) {
            int len = Integer.parseInt(n.substring(n.indexOf(':') + 1)), samples = RATE * unit * len / 1000;
            if (n.charAt(0) != '-') {
                short[] s = note(440 * Math.pow(2, Integer.parseInt(n.substring(0, n.indexOf(':'))) / 12.0), unit * len, 0.9f);
                System.arraycopy(s, 0, out, at, Math.min(s.length, samples));
            }
            at += samples;
        }
        return out;
    }

    /** Writes the tones to the phone's storage and adds them to the system's ringtone lists. */
    static boolean install(Context c) {
        if (!Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) return false;
        for (String[] t : TONES) {
            boolean ring = "r".equals(t[1]);
            File dir = Environment.getExternalStoragePublicDirectory(ring ? Environment.DIRECTORY_RINGTONES : Environment.DIRECTORY_NOTIFICATIONS);
            File f = new File(dir, t[0] + ".wav");
            if (!dir.isDirectory() && !dir.mkdirs()) return false;
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(wav(tune(t[3], Integer.parseInt(t[2]))));
            } catch (IOException e) {
                return false;
            }
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DATA, f.getPath());
            v.put(MediaStore.MediaColumns.TITLE, t[0]);
            v.put(MediaStore.MediaColumns.SIZE, f.length());
            v.put(MediaStore.MediaColumns.MIME_TYPE, "audio/x-wav");
            v.put(MediaStore.Audio.Media.IS_RINGTONE, ring);
            v.put(MediaStore.Audio.Media.IS_NOTIFICATION, !ring);
            v.put(MediaStore.Audio.Media.IS_ALARM, ring);
            v.put(MediaStore.Audio.Media.IS_MUSIC, false);
            Uri all = MediaStore.Audio.Media.getContentUriForPath(f.getPath());
            // update an entry from an earlier run in place: a tone that is in use keeps its id
            if (c.getContentResolver().update(all, v, MediaStore.MediaColumns.DATA + "=?", new String[]{f.getPath()}) == 0
                    && c.getContentResolver().insert(all, v) == null) return false;
        }
        return true;
    }

    static byte[] wav(short[] pcm) {
        ByteBuffer b = ByteBuffer.allocate(44 + pcm.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        b.put(new byte[]{'R', 'I', 'F', 'F'}).putInt(36 + pcm.length * 2).put(new byte[]{'W', 'A', 'V', 'E', 'f', 'm', 't', ' '});
        b.putInt(16).putShort((short) 1).putShort((short) 1).putInt(RATE).putInt(RATE * 2).putShort((short) 2).putShort((short) 16);
        b.put(new byte[]{'d', 'a', 't', 'a'}).putInt(pcm.length * 2);
        for (short s : pcm) b.putShort(s);
        return b.array();
    }
}

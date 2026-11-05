package com.candybar.launcher;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.media.MediaMetadataRetriever;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Environment;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Microphone recording into /sdcard/Recordings: AAC 44.1 kHz (.m4a, "high") or AMR-NB (.amr, "voice", tiny).
 * One recording at a time; static so it survives leaving the screen. Holds a partial wake lock and audio focus
 * (music pauses) while recording.
 */
public final class Recorder {
    private static MediaRecorder rec;
    private static File current;
    private static long startedAt;
    private static PowerManager.WakeLock wake;
    private static final AudioManager.OnAudioFocusChangeListener focus = new AudioManager.OnAudioFocusChangeListener() {
        @Override public void onAudioFocusChange(int change) { }
    };

    private Recorder() { }

    public static File dir() { return new File(Environment.getExternalStorageDirectory(), "Recordings"); }

    public static boolean recording() { return rec != null; }
    public static File current() { return current; }
    public static long elapsedMs() { return rec == null ? 0 : SystemClock.elapsedRealtime() - startedAt; }

    /** 0..1 input level since the last call. */
    public static float level() {
        if (rec == null) return 0;
        try {
            int a = rec.getMaxAmplitude();   // 0..32767
            return a <= 0 ? 0 : (float) Math.min(1, Math.log10(a) / Math.log10(32767));
        } catch (Exception e) {
            return 0;
        }
    }

    public static boolean highQuality(Context c) {
        return c.getSharedPreferences("candybar", Context.MODE_PRIVATE).getBoolean("rec_hq", true);
    }

    public static void setHighQuality(Context c, boolean hq) {
        c.getSharedPreferences("candybar", Context.MODE_PRIVATE).edit().putBoolean("rec_hq", hq).apply();
    }

    public static boolean start(Context c) {
        if (rec != null) return true;
        boolean hq = highQuality(c);
        dir().mkdirs();
        String name = I18n.t("rec_file_prefix") + "_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        File f = new File(dir(), name + (hq ? ".m4a" : ".amr"));
        MediaRecorder r = new MediaRecorder();
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC);
            if (hq) {
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                r.setAudioSamplingRate(44100);
                r.setAudioEncodingBitRate(96000);
                r.setAudioChannels(1);
            } else {
                r.setOutputFormat(MediaRecorder.OutputFormat.AMR_NB);
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB);
            }
            r.setOutputFile(f.getPath());
            r.prepare();
            ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE))
                    .requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
            r.start();
        } catch (Exception e) {
            Log.w("CANDYBAR", "record start", e);
            r.release();
            f.delete();
            return false;
        }
        rec = r;
        current = f;
        startedAt = SystemClock.elapsedRealtime();
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "candybar:rec");
        wake.acquire(4 * 3600 * 1000L);
        return true;
    }

    /** Stops and keeps the file (scanned into the media store); returns it, or null if nothing usable was recorded. */
    public static File stop(Context c) {
        if (rec == null) return null;
        File f = current;
        boolean ok = true;
        try {
            rec.stop();
        } catch (Exception e) {   // stopped right after start: no valid data
            ok = false;
        }
        rec.release();
        rec = null;
        if (wake != null && wake.isHeld()) wake.release();
        ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).abandonAudioFocus(focus);
        if (!ok) {
            f.delete();
            return null;
        }
        MediaScan.file(c, f);
        return f;
    }

    /** Recordings, newest first. */
    public static List<File> list() {
        File[] l = dir().listFiles();
        List<File> out = new ArrayList<>();
        if (l == null) return out;
        Arrays.sort(l, new Comparator<File>() {
            @Override public int compare(File a, File b) { return Long.compare(b.lastModified(), a.lastModified()); }
        });
        for (File f : l) if (f.isFile() && !(rec != null && f.equals(current))) out.add(f);   // not the one being written
        return out;
    }

    /** Length in ms (0 if unknown). */
    public static long duration(File f) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(f.getPath());
            String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return d == null ? 0 : Long.parseLong(d);
        } catch (Exception e) {
            return 0;
        } finally {
            try { r.release(); } catch (Exception ignored) { }
        }
    }
}

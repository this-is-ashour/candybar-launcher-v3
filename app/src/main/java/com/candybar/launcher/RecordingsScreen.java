package com.candybar.launcher;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.text.TextPaint;
import android.text.TextUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Recordings: name, date, length; centre plays / pauses (progress on the row). Options: play, rename, send, delete. */
public final class RecordingsScreen extends Screen {
    /** One MediaPlayer for previews, with audio focus (music pauses). */
    static final class Player implements AudioManager.OnAudioFocusChangeListener {
        private final ScreenView host;
        private MediaPlayer mp;
        private File file;

        Player(ScreenView host) { this.host = host; }

        boolean playing() { return mp != null && mp.isPlaying(); }
        File file() { return mp == null ? null : file; }
        int position() { try { return mp == null ? 0 : mp.getCurrentPosition(); } catch (Exception e) { return 0; } }
        int duration() { try { return mp == null ? 0 : mp.getDuration(); } catch (Exception e) { return 0; } }

        void play(File f) {
            stop();
            try {
                mp = new MediaPlayer();
                mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
                mp.setDataSource(f.getPath());
                mp.prepare();
                mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                    @Override public void onCompletion(MediaPlayer m) { stop(); host.invalidate(); }
                });
                am().requestAudioFocus(this, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
                mp.start();
                file = f;
            } catch (Exception e) {
                stop();
                host.toast(I18n.t("rec_play_failed"));
            }
            host.invalidate();
        }

        void toggle(File f) {
            if (mp != null && f.equals(file)) {
                if (mp.isPlaying()) mp.pause(); else mp.start();
            } else {
                play(f);
            }
            host.invalidate();
        }

        void stop() {
            if (mp != null) {
                try { mp.release(); } catch (Exception ignored) { }
                mp = null;
                am().abandonAudioFocus(this);
            }
            file = null;
        }

        private AudioManager am() { return (AudioManager) host.getContext().getSystemService(Context.AUDIO_SERVICE); }

        @Override public void onAudioFocusChange(int change) {
            if (change < 0 && mp != null && mp.isPlaying()) { mp.pause(); host.postInvalidate(); }
        }
    }

    private static final int ROW = 38;
    private final TextPaint tp = new TextPaint(Fonts.TEXT);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Player player;
    private final Map<File, Long> durations = new HashMap<>();
    private List<File> files = new ArrayList<>();
    private int selected = 0, first = 0;

    public RecordingsScreen(ScreenView host) {
        super(host);
        player = new Player(host);
    }

    @Override public String title() { return I18n.t("rec_list"); }
    @Override public String leftSoftkey() { return files.isEmpty() ? null : I18n.t("options"); }
    @Override public String centerSoftkey() {
        if (files.isEmpty()) return null;
        return player.playing() && files.get(selected).equals(player.file()) ? I18n.t("music_pause") : I18n.t("music_play");
    }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onShow() { reload(); }
    @Override public void onResume() { reload(); }
    @Override public void onHide() { player.stop(); }

    private void reload() {
        files = Recorder.list();
        if (selected >= files.size()) selected = Math.max(0, files.size() - 1);
        host.invalidate();
    }

    private long duration(File f) {
        Long d = durations.get(f);
        if (d == null) durations.put(f, d = Recorder.duration(f));
        return d;
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        int n = files.size();
        switch (key) {
            case Keys.UP: if (n > 0) selected = (selected - 1 + n) % n; return true;
            case Keys.DOWN: if (n > 0) selected = (selected + 1) % n; return true;
            case Keys.SELECT: if (n > 0) player.toggle(files.get(selected)); return true;
            case Keys.LSK: if (n > 0) options(files.get(selected)); return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }

    private void options(final File f) {
        String[] items = {I18n.t("music_play"), I18n.t("rec_rename"), I18n.t("gallery_send_bt"), I18n.t("files_delete")};
        host.showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                if (i == 0) player.play(f);
                else if (i == 1) rename(f);
                else if (i == 2) host.startSafe(new Intent(Intent.ACTION_SEND).setType("audio/*")
                        .putExtra(Intent.EXTRA_STREAM, Uri.fromFile(f)).setPackage("com.android.bluetooth"));
                else confirmDelete(f);
            }
        }));
    }

    private void rename(final File f) {
        String name = f.getName(), base = name.contains(".") ? name.substring(0, name.lastIndexOf('.')) : name;
        final String ext = name.contains(".") ? name.substring(name.lastIndexOf('.')) : "";
        TextPrompt.show(host.getContext(), I18n.t("rec_rename"), base, false, new TextPrompt.OnText() {
            @Override public void onText(String text) {
                String t = text.trim().replaceAll("[/\\\\:*?\"<>|]", "_");
                if (t.isEmpty()) return;
                File to = new File(f.getParentFile(), t + ext);
                if (to.exists() || !f.renameTo(to)) { host.toast(I18n.t("save_failed")); return; }
                if (f.equals(player.file())) player.stop();
                MediaScan.file(host.getContext(), to);
                reload();
            }
        });
    }

    private void confirmDelete(final File f) {
        host.showPopup(new Popup(new String[]{I18n.t("rec_delete_q"), I18n.t("cancel")}, new Popup.OnPick() {
            @Override public void onPick(int i) {
                if (i != 0) return;
                if (f.equals(player.file())) player.stop();
                try {   // drop the media store row too
                    host.getContext().getContentResolver().delete(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                            android.provider.MediaStore.Audio.Media.DATA + "=?", new String[]{f.getPath()});
                } catch (Exception ignored) { }
                if (f.exists() && !f.delete()) { host.toast(I18n.t("save_failed")); return; }
                host.toast(I18n.t("rec_deleted"));
                reload();
            }
        }));
    }

    @Override
    public void draw(Canvas c, Rect a) {
        Shell sh = host.shell();
        sh.drawListBackground(c, new Rect(0, 0, c.getWidth(), c.getHeight()), a);
        Shell.BubbleStyle st = sh.bubbleStyle();
        if (files.isEmpty()) {
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(12);
            tp.setColor(sh.listSubText(false));
            String t = I18n.t("rec_none");
            c.drawText(t, a.left + (a.width() - tp.measureText(t)) / 2f, a.top + a.height() / 2f, tp);
            return;
        }
        int rows = Math.max(1, a.height() / ROW);
        if (selected < first) first = selected;
        if (selected >= first + rows) first = selected - rows + 1;
        boolean anim = false;
        for (int k = 0; k < rows && first + k < files.size(); k++) {
            int i = first + k;
            File f = files.get(i);
            float t = a.top + k * ROW;
            boolean s = i == selected, cur = f.equals(player.file());
            if (s) {
                rf.set(a.left + 2, t + 1, a.right - 2, t + ROW - 1);
                sh.drawListHighlight(c, rf);
            } else if (k > 0) {
                p.setColor(sh.listSubText(false) & 0x30FFFFFF);
                c.drawRect(a.left + 8, t, a.right - 8, t + 1, p);
            }
            int ic = s ? sh.listText(true) : cur ? st.focus : sh.listSubText(false);
            if (cur && player.playing()) { pause(c, a.left + 15, t + ROW / 2f, ic); anim = true; }
            else play(c, a.left + 15, t + ROW / 2f, ic);
            String len = MusicDraw.time(cur ? player.duration() : duration(f));
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(10);
            tp.setColor(sh.listSubText(s));
            float lw = tp.measureText(len);
            c.drawText(len, a.right - 8 - lw, t + 15, tp);
            float x = a.left + 30;
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(12);
            tp.setColor(sh.listText(s));
            c.drawText(TextUtils.ellipsize(f.getName(), tp, a.right - 14 - lw - x, TextUtils.TruncateAt.MIDDLE).toString(), x, t + 16, tp);
            if (cur && player.duration() > 0) {   // progress
                float fr = player.position() / (float) player.duration();
                p.setColor(sh.listSubText(s) & 0x50FFFFFF);
                c.drawRect(x, t + 25, a.right - 8, t + 28, p);
                p.setColor(s ? sh.listText(true) : st.focus);
                c.drawRect(x, t + 25, x + (a.right - 8 - x) * fr, t + 28, p);
            } else {
                tp.setTypeface(Fonts.NORMAL);
                tp.setTextSize(10);
                tp.setColor(sh.listSubText(s));
                c.drawText(PhotoScreen.date(f.lastModified()) + " · " + Gallery.size(f.length()), x, t + 31, tp);
            }
        }
        if (anim) host.postInvalidateDelayed(250);
    }

    private void play(Canvas c, float cx, float cy, int col) {
        p.setColor(col);
        Path tri = new Path();
        tri.moveTo(cx - 4, cy - 6);
        tri.lineTo(cx + 6, cy);
        tri.lineTo(cx - 4, cy + 6);
        tri.close();
        RtlCanvas.keep(c, cx);
        c.drawPath(tri, p);
        c.restore();
    }

    private void pause(Canvas c, float cx, float cy, int col) {
        p.setColor(col);
        c.drawRect(cx - 5, cy - 6, cx - 1.5f, cy + 6, p);
        c.drawRect(cx + 1.5f, cy - 6, cx + 5, cy + 6, p);
    }
}

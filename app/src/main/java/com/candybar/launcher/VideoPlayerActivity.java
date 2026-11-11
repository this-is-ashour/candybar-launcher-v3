package com.candybar.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.VideoView;

import java.io.File;

/**
 * Full-screen video player for the keypad. Centre: play / pause (from the start again after the end). Left / right
 * and 4 / 6: 10 s back / forward. Up / down: volume. Right softkey (or End): back.
 * An info bar like the photo viewer's (name and position on top, a progress line and the interface's softkeys
 * at the bottom) shows on every key and fades 3 s later while playing; paused it stays.
 * Opened by the Videos list, the Gallery and the file manager, and for any video/* VIEW intent.
 */
public final class VideoPlayerActivity extends Activity {
    private static final String EXTRA_PATH = "path";
    private static final int SEEK_MS = 10000, BAR_MS = 3000;

    public static Intent intent(Context c, String path) {
        return new Intent(c, VideoPlayerActivity.class).putExtra(EXTRA_PATH, path);
    }

    private VideoView video;
    private Overlay overlay;
    private Shell shell;
    private String name = "";
    private boolean ended;
    private long barUntil, volumeUntil;
    private int resumeAt = -1;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        SharedPreferences prefs = getSharedPreferences("candybar", MODE_PRIVATE);
        I18n.setLang(prefs.getString("lang", I18n.TR));
        shell = Shells.create(this, prefs.getString("shell", Shells.S60));
        shell.setSkin(prefs.getString("skin_" + shell.id(), shell.skinIds()[0]));

        Uri uri;
        String path = getIntent().getStringExtra(EXTRA_PATH);
        if (path != null) uri = Uri.fromFile(new File(path));
        else uri = getIntent().getData();
        if (uri == null) { finish(); return; }
        name = displayName(uri);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        video = new VideoView(this);
        root.addView(video, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));   // VideoView keeps the aspect ratio
        overlay = new Overlay(this);
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        video.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            @Override public void onPrepared(MediaPlayer mp) {
                if (resumeAt > 0) { video.seekTo(resumeAt); resumeAt = -1; }
                video.start();
                showBar();
            }
        });
        video.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override public void onCompletion(MediaPlayer mp) { ended = true; showBar(); }
        });
        video.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override public boolean onError(MediaPlayer mp, int what, int extra) {
                android.util.Log.w("CANDYBAR", "video error " + what + "/" + extra + " " + name);
                android.widget.Toast.makeText(VideoPlayerActivity.this, I18n.t("video_failed"), android.widget.Toast.LENGTH_SHORT).show();
                finish();
                return true;
            }
        });
        video.setVideoURI(uri);
        showBar();
    }

    private String displayName(Uri uri) {
        String n = uri.getLastPathSegment();
        if ("content".equals(uri.getScheme())) {
            try (android.database.Cursor c = getContentResolver().query(uri, new String[]{android.provider.MediaStore.MediaColumns.DATA}, null, null, null)) {
                if (c != null && c.moveToFirst() && c.getString(0) != null) n = new File(c.getString(0)).getName();
            } catch (Exception ignored) { }
        }
        if (n == null) return "";
        int dot = n.lastIndexOf('.');
        return dot > 0 ? n.substring(0, dot) : n;
    }

    @Override
    protected void onPause() {
        super.onPause();
        // screen off, a call, home: stop here and come back paused at the same place
        if (video != null) {
            resumeAt = video.getCurrentPosition();
            video.pause();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        showBar();
    }

    // ---------------------------------------------------------------- keys

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) volume(code == KeyEvent.KEYCODE_VOLUME_UP);
            return true;
        }
        int key = Keys.map(code);
        if (key == Keys.NONE) return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            switch (key) {   // these repeat while held
                case Keys.LEFT: seek(-SEEK_MS); return true;
                case Keys.RIGHT: seek(SEEK_MS); return true;
                case Keys.UP: volume(true); return true;
                case Keys.DOWN: volume(false); return true;
                case Keys.DIGIT:
                    if (code == KeyEvent.KEYCODE_4) seek(-SEEK_MS);
                    else if (code == KeyEvent.KEYCODE_6) seek(SEEK_MS);
                    else showBar();
                    return true;
                default: return true;   // the rest acts on key-up
            }
        }
        if (e.getAction() != KeyEvent.ACTION_UP || e.isCanceled()) return true;
        switch (key) {
            case Keys.SELECT: toggle(); return true;
            case Keys.RSK: case Keys.END: finish(); return true;
            default: showBar(); return true;
        }
    }

    private void toggle() {
        if (video.isPlaying()) {
            video.pause();
        } else {
            if (ended) { video.seekTo(0); ended = false; }
            video.start();
        }
        showBar();
    }

    private void seek(int ms) {
        int d = video.getDuration();
        if (d <= 0) return;
        int to = Math.max(0, Math.min(d - 500, video.getCurrentPosition() + ms));
        video.seekTo(to);
        ended = false;
        showBar();
    }

    private void volume(boolean up) {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, up ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
        volumeUntil = System.currentTimeMillis() + 1500;
        showBar();
    }

    private void showBar() {
        barUntil = System.currentTimeMillis() + BAR_MS;
        if (overlay != null) overlay.invalidate();
    }

    // ---------------------------------------------------------------- drawing

    /** Name and position on top, progress and softkeys at the bottom, the volume level in the middle. */
    private final class Overlay extends View {
        private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        Overlay(Context c) { super(c); }

        @Override
        protected void onDraw(Canvas c) {
            long now = System.currentTimeMillis();
            boolean playing = video.isPlaying();
            boolean bar = !playing || now < barUntil;
            int w = getWidth(), h = getHeight();
            if (bar) {
                // top: name over a dark fade
                p.setShader(new LinearGradient(0, 0, 0, 34, 0xC0000000, 0x00000000, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, 34, p);
                p.setShader(null);
                tp.setTypeface(Fonts.BOLD);
                tp.setTextSize(12);
                tp.setColor(0xFFFFFFFF);
                c.drawText(TextUtils.ellipsize(name, tp, w - 12, TextUtils.TruncateAt.END).toString(), 6, 16, tp);

                // bottom: times and a progress line above the softkeys
                int pos = Math.max(0, video.getCurrentPosition()), dur = Math.max(0, video.getDuration());
                int softTop = shell.content(w, h, false).bottom;
                float lineY = softTop - 10;
                p.setShader(new LinearGradient(0, lineY - 26, 0, softTop, 0x00000000, 0xC0000000, Shader.TileMode.CLAMP));
                c.drawRect(0, lineY - 26, w, softTop, p);
                p.setShader(null);
                tp.setTypeface(Fonts.NORMAL);
                tp.setTextSize(10);
                String a = MusicDraw.time(pos), b = MusicDraw.time(dur);
                c.drawText(a, 6, lineY - 5, tp);
                c.drawText(b, w - 6 - tp.measureText(b), lineY - 5, tp);
                rf.set(6, lineY, w - 6, lineY + 3);
                p.setColor(0x60FFFFFF);
                c.drawRoundRect(rf, 1.5f, 1.5f, p);
                if (dur > 0) {
                    rf.right = 6 + (w - 12) * Math.min(1f, pos / (float) dur);
                    p.setColor(shell.bubbleStyle().focus);
                    c.drawRoundRect(rf, 1.5f, 1.5f, p);
                }
                shell.drawSoftkeys(c, w, h, null, playing ? I18n.t("music_pause") : I18n.t("music_play"), I18n.t("back"));
            }
            if (now < volumeUntil) {   // volume level, centred
                AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                String v = I18n.t("video_volume") + " " + am.getStreamVolume(AudioManager.STREAM_MUSIC)
                        + "/" + am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                tp.setTypeface(Fonts.BOLD);
                tp.setTextSize(13);
                float tw = tp.measureText(v);
                rf.set((w - tw) / 2f - 10, h / 2f - 16, (w + tw) / 2f + 10, h / 2f + 8);
                p.setColor(0xB0000000);
                c.drawRoundRect(rf, 8, 8, p);
                tp.setColor(0xFFFFFFFF);
                c.drawText(v, (w - tw) / 2f, h / 2f + 1, tp);
            }
            // redraw while something moves: the running time, the bar's timeout, the volume pill (paused: nothing)
            if ((playing && bar) || now < volumeUntil) postInvalidateDelayed(250);
        }
    }
}

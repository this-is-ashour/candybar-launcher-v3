package com.candybar.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Vibrator;
import android.text.TextPaint;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import java.util.Calendar;
import java.util.Locale;

/**
 * Ringing alarm / finished timer, over the lock screen, in the current interface's look. Left softkey or
 * centre: stop. Right softkey: snooze (alarms). Sound rises over 20 s; after 5 minutes it snoozes itself.
 */
public final class AlarmActivity extends Activity {
    private static final long AUTO_SNOOZE_MS = 5 * 60 * 1000;

    private Shell shell;
    private String kind;
    private Alarms.Alarm alarm;
    private MediaPlayer player;
    private Vibrator vibrator;
    private final Handler handler = new Handler();
    private boolean done;
    private float volume = 0.15f;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        SharedPreferences prefs = getSharedPreferences("candybar", Context.MODE_PRIVATE);
        I18n.setLang(prefs.getString("lang", I18n.TR));
        shell = Shells.create(this, prefs.getString("shell", Shells.S60));
        shell.setSkin(prefs.getString("skin_" + shell.id(), shell.skinIds()[0]));
        kind = getIntent().getStringExtra("kind");
        alarm = Alarms.KIND_TIMER.equals(kind) ? null : Alarms.get(this, getIntent().getIntExtra("id", 0));
        setContentView(new Face(this));
        Alarms.releaseRingLock();
        start();
        handler.postDelayed(new Runnable() {
            @Override public void run() { if (alarm != null) snooze(); else stop(); }
        }, AUTO_SNOOZE_MS);
    }

    private void start() {
        Uri uri = alarm != null && alarm.tone != null ? Uri.parse(alarm.tone) : RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
        try {
            player = new MediaPlayer();
            player.setAudioStreamType(AudioManager.STREAM_ALARM);
            player.setDataSource(this, uri);
            player.setLooping(true);
            player.prepare();
            player.setVolume(volume, volume);
            player.start();
            handler.postDelayed(rise, 2000);
        } catch (Exception e) {
            android.util.Log.w("CANDYBAR", "alarm sound failed", e);
        }
        if (alarm == null || alarm.vibrate) {
            vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            vibrator.vibrate(new long[]{0, 600, 600}, 0);
        }
    }

    /** Volume rises from 15 % to full over ~20 s. */
    private final Runnable rise = new Runnable() {
        @Override public void run() {
            if (player == null) return;
            volume = Math.min(1f, volume + 0.1f);
            player.setVolume(volume, volume);
            if (volume < 1f) handler.postDelayed(this, 2000);
        }
    };

    private void silence() {
        handler.removeCallbacksAndMessages(null);
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) { }
            player.release();
            player = null;
        }
        if (vibrator != null) vibrator.cancel();
    }

    private void stop() {
        if (done) return;
        done = true;
        silence();
        finish();
    }

    private void snooze() {
        if (done || alarm == null) return;
        done = true;
        silence();
        Alarms.snooze(this, alarm);
        android.widget.Toast.makeText(this, I18n.t("alarm_snoozed") + " " + alarm.snooze + " " + I18n.t("set_min"),
                android.widget.Toast.LENGTH_SHORT).show();
        finish();
    }

    @Override
    protected void onDestroy() {
        silence();
        super.onDestroy();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int key = Keys.map(e.getKeyCode());
        if (e.getKeyCode() == KeyEvent.KEYCODE_VOLUME_UP || e.getKeyCode() == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (e.getAction() == KeyEvent.ACTION_UP) { if (alarm != null) snooze(); else stop(); }
            return true;
        }
        if (key == Keys.NONE) return super.dispatchKeyEvent(e);
        if (e.getAction() != KeyEvent.ACTION_UP) return true;
        if (key == Keys.LSK || key == Keys.SELECT || key == Keys.END) stop();
        else if (key == Keys.RSK && alarm != null) snooze();
        return true;
    }

    /** Big time, label, bell; softkeys Stop / Snooze. */
    private final class Face extends View {
        private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Face(Context c) {
            super(c);
            setKeepScreenOn(true);
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            Rect all = new Rect(0, 0, w, h);
            shell.drawListBackground(c, all, all);
            int accent = shell.bubbleStyle().focus;
            float t = (System.currentTimeMillis() / 400) % 2 == 0 ? 0 : 3;   // bell sways
            bell(c, w / 2f + (t == 0 ? -2 : 2), h * 0.22f, accent);
            Calendar cal = Calendar.getInstance();
            String time = String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));
            tp.setTypeface(Fonts.LIGHT);
            tp.setTextSize(52);
            tp.setColor(shell.listText(false));
            c.drawText(time, (w - tp.measureText(time)) / 2f, h * 0.55f, tp);
            String title = alarm == null ? I18n.t("timer_done") : alarm.label.isEmpty() ? I18n.t("alarm_title") : alarm.label;
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(16);
            tp.setColor(accent);
            c.drawText(title, (w - tp.measureText(title)) / 2f, h * 0.67f, tp);
            shell.drawSoftkeys(c, w, h, I18n.t("alarm_stop"), null, alarm != null ? I18n.t("alarm_snooze") : null);
            postInvalidateDelayed(400);
        }

        private void bell(Canvas c, float cx, float cy, int col) {
            p.setColor(col);
            Path path = new Path();
            path.moveTo(cx - 18, cy + 14);
            path.quadTo(cx - 16, cy - 18, cx, cy - 20);
            path.quadTo(cx + 16, cy - 18, cx + 18, cy + 14);
            path.close();
            c.drawPath(path, p);
            c.drawRect(cx - 22, cy + 12, cx + 22, cy + 17, p);
            c.drawCircle(cx, cy + 21, 5, p);
        }
    }
}

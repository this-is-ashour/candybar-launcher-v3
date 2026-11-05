package com.candybar.launcher;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Background music playback: a queue of tracks on one MediaPlayer, shuffle and repeat, audio focus (calls),
 * pause when the headset is unplugged, headset button. Runs in the foreground while playing.
 * The UI talks to it through static methods and listens via {@link Listener}.
 */
public final class MusicService extends Service implements MediaPlayer.OnCompletionListener, MediaPlayer.OnErrorListener {
    public interface Listener { void onMusicChanged(); }

    public static final int REPEAT_OFF = 0, REPEAT_ALL = 1, REPEAT_ONE = 2;
    private static final String ACTION_CMD = "com.candybar.launcher.MUSIC";

    // state shared with the UI (main thread only)
    static final List<MusicLib.Track> queue = new ArrayList<>();
    static final List<Integer> order = new ArrayList<>();   // play order (indices into queue), shuffled or not
    static int pos = -1;                                     // index into order
    static boolean shuffle;
    static int repeat = REPEAT_ALL;
    static boolean playing;
    private static final List<Listener> listeners = new ArrayList<>();
    private static MusicService instance;
    private static MediaPlayer player;

    public static void addListener(Listener l) { if (!listeners.contains(l)) listeners.add(l); }
    public static void removeListener(Listener l) { listeners.remove(l); }

    private static void fire() { for (Listener l : new ArrayList<>(listeners)) l.onMusicChanged(); }

    public static MusicLib.Track current() {
        return pos >= 0 && pos < order.size() && order.get(pos) < queue.size() ? queue.get(order.get(pos)) : null;
    }

    /** Standby line: "Title – Artist" (+ "paused"), or null when nothing is loaded. */
    public static String standbyText() {
        MusicLib.Track t = current();
        if (t == null) return null;
        return t.title + " \u2013 " + t.artist + (playing ? "" : " (" + I18n.t("music_paused") + ")");
    }

    public static int positionMs() {
        try { return player != null ? player.getCurrentPosition() : 0; } catch (Exception e) { return 0; }
    }

    public static int durationMs() {
        try { return player != null ? player.getDuration() : 0; } catch (Exception e) { return 0; }
    }

    // ---------------------------------------------------------------- commands from the UI

    /** Replace the queue and start at {@code start}. */
    public static void play(Context c, List<MusicLib.Track> tracks, int start) {
        queue.clear();
        queue.addAll(tracks);
        buildOrder(start);
        pos = 0;
        cmd(c, "start");
    }

    public static void toggle(Context c) { cmd(c, playing ? "pause" : "resume"); }
    public static void next(Context c) { cmd(c, "next"); }
    public static void prev(Context c) { cmd(c, "prev"); }
    public static void stop(Context c) { cmd(c, "stop"); }

    public static void seek(int ms) {
        if (player != null) try { player.seekTo(Math.max(0, ms)); } catch (Exception ignored) { }
        fire();
    }

    public static void setShuffle(boolean on) {
        shuffle = on;
        int cur = pos >= 0 && pos < order.size() ? order.get(pos) : 0;
        buildOrder(cur);
        pos = 0;
        fire();
    }

    public static void cycleRepeat() {
        repeat = (repeat + 1) % 3;
        fire();
    }

    /** Play order starting with queue index {@code first}; the rest in order or shuffled. */
    private static void buildOrder(int first) {
        order.clear();
        for (int i = 0; i < queue.size(); i++) if (i != first) order.add(i);
        if (shuffle) Collections.shuffle(order, new Random());
        if (first >= 0 && first < queue.size()) order.add(0, first);
    }

    private static void cmd(Context c, String what) {
        c.startService(new Intent(c, MusicService.class).setAction(ACTION_CMD).putExtra("cmd", what));
    }

    // ---------------------------------------------------------------- service

    private AudioManager am;
    private boolean pausedByFocus;

    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { if (playing) pause(); }   // headset unplugged
    };

    private final AudioManager.OnAudioFocusChangeListener focus = new AudioManager.OnAudioFocusChangeListener() {
        @Override public void onAudioFocusChange(int change) {
            if (change == AudioManager.AUDIOFOCUS_LOSS) { pause(); }
            else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) { if (playing) { pause(); pausedByFocus = true; } }
            else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) { if (player != null) player.setVolume(0.3f, 0.3f); }
            else if (change == AudioManager.AUDIOFOCUS_GAIN) {
                if (player != null) player.setVolume(1f, 1f);
                if (pausedByFocus) { pausedByFocus = false; resume(); }
            }
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        registerReceiver(noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
        am.registerMediaButtonEventReceiver(new ComponentName(this, MediaButton.class));
    }

    @Override public void onDestroy() {
        unregisterReceiver(noisy);
        am.unregisterMediaButtonEventReceiver(new ComponentName(this, MediaButton.class));
        am.abandonAudioFocus(focus);
        release();
        instance = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String c = intent == null ? null : intent.getStringExtra("cmd");
        if ("start".equals(c)) startCurrent();
        else if ("pause".equals(c)) pause();
        else if ("resume".equals(c)) resume();
        else if ("next".equals(c)) advance(1, true);
        else if ("prev".equals(c)) {
            if (positionMs() > 3000) seek(0);   // like most players: restart, then previous
            else advance(-1, true);
        } else if ("stop".equals(c)) { stopAll(); queue.clear(); order.clear(); pos = -1; fire(); return START_NOT_STICKY; }
        return START_NOT_STICKY;
    }

    private void release() {
        if (player != null) {
            try { player.release(); } catch (Exception ignored) { }
            player = null;
        }
    }

    private void startCurrent() {
        MusicLib.Track t = current();
        release();
        if (t == null) { stopAll(); return; }
        try {
            player = new MediaPlayer();
            player.setAudioStreamType(AudioManager.STREAM_MUSIC);
            player.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
            player.setOnCompletionListener(this);
            player.setOnErrorListener(this);
            player.setDataSource(t.path);
            player.prepare();
            if (am.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
                    != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) Log.w("CANDYBAR", "no audio focus");
            player.start();
            playing = true;
            foreground(t);
        } catch (Exception e) {
            Log.w("CANDYBAR", "can't play " + t.path, e);
            playing = false;
            // unreadable file (e.g. copied over SSH with private permissions): skip it
            advance(1, false);
            return;
        }
        fire();
    }

    private void pause() {
        if (player != null) try { player.pause(); } catch (Exception ignored) { }
        playing = false;
        stopForeground(false);
        fire();
    }

    private void resume() {
        if (player == null) { startCurrent(); return; }
        am.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        player.start();
        playing = true;
        foreground(current());
        fire();
    }

    /** Next / previous in play order, honouring repeat. {@code user}: a key press (repeat-one doesn't hold). */
    private void advance(int dir, boolean user) {
        if (order.isEmpty()) { stopAll(); return; }
        if (!user && repeat == REPEAT_ONE) { startCurrent(); return; }
        int p = pos + dir;
        if (p >= order.size()) {
            if (repeat == REPEAT_OFF && !user) { pos = order.size() - 1; release(); playing = false; stopForeground(true); fire(); return; }
            p = 0;
        }
        if (p < 0) p = order.size() - 1;
        pos = p;
        startCurrent();
    }

    private void stopAll() {
        release();
        playing = false;
        am.abandonAudioFocus(focus);
        stopForeground(true);
        fire();
        stopSelf();
    }

    @Override public void onCompletion(MediaPlayer mp) { advance(1, false); }

    @Override public boolean onError(MediaPlayer mp, int what, int extra) {
        Log.w("CANDYBAR", "player error " + what + "/" + extra);
        advance(1, false);
        return true;
    }

    private void foreground(MusicLib.Track t) {
        if (t == null) return;
        Intent open = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .setComponent(new ComponentName(this, "com.simple.launcher.Launcher"))
                .putExtra(LauncherActivity.EXTRA_OPEN, "music").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Notification n = new Notification.Builder(this)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(t.title)
                .setContentText(t.artist)
                .setContentIntent(PendingIntent.getActivity(this, 2, open, PendingIntent.FLAG_UPDATE_CURRENT))
                .setOngoing(true)
                .build();
        startForeground(7, n);
    }

    /** Headset button: play/pause; double-click style next isn't needed on this phone. */
    public static final class MediaButton extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            KeyEvent e = i.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
            if (e == null || e.getAction() != KeyEvent.ACTION_UP) return;
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_HEADSETHOOK:
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: toggle(c); break;
                case KeyEvent.KEYCODE_MEDIA_NEXT: next(c); break;
                case KeyEvent.KEYCODE_MEDIA_PREVIOUS: prev(c); break;
                default: break;
            }
        }
    }
}

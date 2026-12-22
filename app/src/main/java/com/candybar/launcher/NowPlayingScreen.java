package com.candybar.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.media.AudioManager;
import android.view.KeyEvent;

/**
 * Now playing, drawn by the shell (S60/Maemo: shared layout in shell colours; Sony Ericsson: Walkman player).
 * Centre play/pause, left/right previous/next, up/down volume, 4/6 seek -/+10 s, Options shuffle/repeat/library/stop.
 */
public final class NowPlayingScreen extends Screen implements MusicService.Listener {
    private long volumeShownUntil;

    public NowPlayingScreen(ScreenView host) { super(host); }

    private Context ctx() { return host.getContext(); }

    /** Previous / next keep their sides in every language, like the keys on a player. */
    @Override public boolean mirrors() { return false; }
    @Override public String title() { return I18n.t("music_now_playing"); }
    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String centerSoftkey() { return MusicService.playing ? I18n.t("music_pause") : I18n.t("music_play"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    /** Sony Ericsson's Walkman player owns the whole screen. */
    @Override public boolean fullScreen() { return host.shell().nowPlayingFullScreen(); }

    @Override public void onShow() { MusicService.addListener(this); }
    @Override public void onResume() { MusicService.addListener(this); }
    @Override public void onHide() { MusicService.removeListener(this); }
    @Override public void onMusicChanged() { host.invalidate(); }

    @Override
    public void draw(Canvas c, Rect content) {
        MusicLib.Track t = MusicService.current();
        AudioManager am = (AudioManager) ctx().getSystemService(Context.AUDIO_SERVICE);
        int vol = -1, max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if (System.currentTimeMillis() < volumeShownUntil) vol = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        Shell.NowPlaying np = new Shell.NowPlaying();
        np.title = t == null ? I18n.t("music_nothing") : t.title;
        np.artist = t == null ? "" : t.artist;
        np.album = t == null ? "" : t.album;
        np.art = t == null ? null : MusicLib.albumArt(ctx(), t.albumId);
        np.position = MusicService.positionMs();
        np.duration = Math.max(MusicService.durationMs(), t == null ? 0 : (int) t.duration);
        np.playing = MusicService.playing;
        np.shuffle = MusicService.shuffle;
        np.repeat = MusicService.repeat;
        np.index = MusicService.pos + 1;
        np.count = MusicService.order.size();
        np.volume = vol;
        np.volumeMax = max;
        boolean pop = host.popupOpen();
        np.left = pop ? I18n.t("select") : leftSoftkey();
        np.center = pop ? null : centerSoftkey();
        np.right = pop ? I18n.t("cancel") : rightSoftkey();
        np.status = host.status();
        host.shell().drawNowPlaying(c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, np);
        if (MusicService.playing || vol >= 0) host.postInvalidateDelayed(500);
    }

    private void volume(int dir) {
        AudioManager am = (AudioManager) ctx().getSystemService(Context.AUDIO_SERVICE);
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
        volumeShownUntil = System.currentTimeMillis() + 1500;
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        Context c = ctx();
        switch (key) {
            case Keys.SELECT: MusicService.toggle(c); return true;
            case Keys.LEFT: MusicService.prev(c); return true;
            case Keys.RIGHT: MusicService.next(c); return true;
            case Keys.UP: volume(1); return true;
            case Keys.DOWN: volume(-1); return true;
            case Keys.DIGIT:
                if (keyCode == KeyEvent.KEYCODE_4) MusicService.seek(MusicService.positionMs() - 10000);
                else if (keyCode == KeyEvent.KEYCODE_6) MusicService.seek(MusicService.positionMs() + 10000);
                return true;
            case Keys.LSK: options(); return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }

    private void options() {
        final String[] repeatNames = {I18n.t("music_repeat_off"), I18n.t("music_repeat_all"), I18n.t("music_repeat_one")};
        final String[] items = {
                (MusicService.shuffle ? I18n.t("music_shuffle_off") : I18n.t("music_shuffle_on")),
                I18n.t("music_repeat") + ": " + repeatNames[MusicService.repeat],
                I18n.t("music_library"),
                I18n.t("music_stop")};
        host.showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                switch (i) {
                    case 0: MusicService.setShuffle(!MusicService.shuffle); break;
                    case 1: MusicService.cycleRepeat(); host.toast(I18n.t("music_repeat") + ": " + repeatNames[MusicService.repeat]); break;
                    case 2: host.pop(); if (!(host.topScreen() instanceof MusicScreen)) host.push(MusicScreen.root(host)); break;
                    default: MusicService.stop(ctx()); host.pop(); break;
                }
            }
        }));
    }
}

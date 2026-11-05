package com.candybar.launcher;

import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.net.Uri;
import android.view.KeyEvent;

/** Sony Ericsson standby: wallpaper, operator, big clock, date. Centre key / left softkey open the menu. */
public final class SeStandbyScreen extends Screen implements MusicService.Listener {
    public SeStandbyScreen(ScreenView host) { super(host); }

    @Override public void onShow() { MusicService.addListener(this); }
    @Override public void onResume() { MusicService.addListener(this); }
    @Override public void onHide() { MusicService.removeListener(this); }
    @Override public void onMusicChanged() { host.invalidate(); }

    @Override public String leftSoftkey() { return I18n.t("menu"); }
    @Override public String rightSoftkey() { return I18n.t("contacts"); }

    @Override
    public void draw(Canvas c, Rect content) {
        ((SeShell) host.shell()).drawStandby(c, new Rect(0, 0, c.getWidth(), c.getHeight()), host.status());
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        switch (key) {
            case Keys.SELECT:
            case Keys.LSK:
                host.push(new SeDesktopScreen(host));
                return true;
            case Keys.DOWN:
                host.showNotifications();
                return true;
            // while a song is loaded (track line on standby): up = Walkman, left/right = previous/next
            case Keys.UP:
                if (MusicService.current() != null) host.openMusic();
                return true;
            case Keys.LEFT:
                if (MusicService.current() != null) MusicService.prev(host.getContext());
                return true;
            case Keys.RIGHT:
                if (MusicService.current() != null) MusicService.next(host.getContext());
                return true;
            case Keys.RSK:
                host.openContacts();
                return true;
            case Keys.CALL:
                host.openCallLog();
                return true;
            case Keys.DIGIT:
            case Keys.STAR:
            case Keys.POUND: {
                String ch = key == Keys.STAR ? "*" : key == Keys.POUND ? "#"
                        : String.valueOf(keyCode - KeyEvent.KEYCODE_0);
                host.openDialer(ch);
                return true;
            }
            default:
                return false;
        }
    }
}

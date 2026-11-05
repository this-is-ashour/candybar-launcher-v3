package com.candybar.launcher;

import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.net.Uri;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Maemo 5 desktop: a few small app shortcuts in the top-left corner plus two widgets (clock,
 * connection) on the wallpaper, like the N900 home view. Focus order: shortcuts, clock, connection.
 */
public final class MaemoHomeScreen extends Screen implements MusicService.Listener {
    static final int SHORTCUTS = 3;
    static final int CLOCK = SHORTCUTS, NOTIF = SHORTCUTS + 1, NET = SHORTCUTS + 2, MUSIC = SHORTCUTS + 3;
    private int selected = 0;

    public MaemoHomeScreen(ScreenView host) { super(host); }

    private List<AppEntry> shortcuts() {
        List<AppEntry> out = new ArrayList<>();
        for (AppEntry e : host.repo().apps()) {
            if (e.component == null && !AppRepo.ACTION_MESSAGES.equals(e.action) && !AppRepo.ACTION_BROWSER.equals(e.action)) continue;
            out.add(e);
            if (out.size() == SHORTCUTS) break;
        }
        return out;
    }

    @Override public String leftSoftkey() { return I18n.t("menu"); }
    @Override public String rightSoftkey() { return I18n.t("contacts"); }

    /** Widgets in focus order; the notifications widget exists only while there are notifications. */
    private int[] widgets() {
        List<Integer> w = new ArrayList<>();
        if (MusicService.current() != null) w.add(MUSIC);   // media widget, left of the clock
        w.add(CLOCK);
        if (!CandybarNotifications.items().isEmpty()) w.add(NOTIF);
        w.add(NET);
        int[] out = new int[w.size()];
        for (int i = 0; i < out.length; i++) out[i] = w.get(i);
        return out;
    }

    @Override public void onShow() { MusicService.addListener(this); }
    @Override public void onResume() { MusicService.addListener(this); }
    @Override public void onHide() { MusicService.removeListener(this); }
    @Override public void onMusicChanged() { host.invalidate(); }

    /** Focus index -> slot: shortcuts are 0..n-1, then the widgets. */
    private int count(int n) { return n + widgets().length; }
    private int slot(int i, int n) { return i < n ? i : widgets()[i - n]; }

    @Override
    public void draw(Canvas c, Rect content) {
        List<AppEntry> sc = shortcuts();
        int n = sc.size();
        if (selected >= count(n)) selected = count(n) - 1;
        ((MaemoShell) host.shell()).drawHome(c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, sc,
                slot(selected, n), host.status());
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        List<AppEntry> sc = shortcuts();
        int n = sc.size(), total = count(n);
        switch (key) {
            case Keys.LEFT: selected = (selected + total - 1) % total; return true;
            case Keys.RIGHT: selected = (selected + 1) % total; return true;
            case Keys.UP: selected = selected < n ? selected : selected == n ? 0 : selected - 1; return true;
            case Keys.DOWN: selected = selected < n ? n : Math.min(total - 1, selected + 1); return true;
            case Keys.SELECT: {
                int s = slot(selected, n);
                if (s == CLOCK) host.launchPackage("com.android.deskclock");
                else if (s == MUSIC) host.openMusic();
                else if (s == NOTIF) host.showNotifications();
                else if (s == NET) host.openWifiSettings();
                else host.launch(sc.get(selected));
                return true;
            }
            case Keys.LSK:
                host.push(new MaemoMenuScreen(host));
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

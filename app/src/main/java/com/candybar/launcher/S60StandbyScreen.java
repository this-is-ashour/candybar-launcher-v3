package com.candybar.launcher;

import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.net.Uri;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;

/** S60 idle screen: operator, clock, active-standby shortcut bar, connectivity rows. */
public final class S60StandbyScreen extends Screen implements MusicService.Listener {
    private static final int SHORTCUTS = 6;
    static final int ROW_NOTIF = 0, ROW_NET = 1, ROW_MOBILE = 2, ROW_ALARM = 3, ROW_MUSIC = 4;
    private int selected = 0;
    /** -1: shortcut bar focused; otherwise index into {@link #rows()}. */
    private int row = -1;

    /** Info rows under the bar; the notification row only appears when there is something to show. */
    private int[] rows() {
        java.util.List<Integer> r = new java.util.ArrayList<>();
        if (!CandybarNotifications.items().isEmpty()) r.add(ROW_NOTIF);
        if (MusicService.current() != null) r.add(ROW_MUSIC);
        Object[] up = Alarms.upcoming(host.getContext());
        if (up != null && (Long) up[1] - System.currentTimeMillis() < 24 * 3600000L) r.add(ROW_ALARM);
        r.add(ROW_NET);
        r.add(ROW_MOBILE);
        int[] out = new int[r.size()];
        for (int i = 0; i < out.length; i++) out[i] = r.get(i);
        return out;
    }

    public S60StandbyScreen(ScreenView host) { super(host); }

    /** The user's shortcuts (Settings > Appearance > Standby shortcuts). */
    private List<AppEntry> shortcuts() { return StandbyShortcuts.resolve(host.getContext(), host.repo()); }

    @Override public String leftSoftkey() { return I18n.t("menu"); }
    @Override public String rightSoftkey() { return I18n.t("contacts"); }

    @Override public void onShow() { row = -1; MusicService.addListener(this); }
    @Override public void onResume() { MusicService.addListener(this); }
    @Override public void onHide() { MusicService.removeListener(this); }
    @Override public void onMusicChanged() { host.invalidate(); }

    private boolean onMusicRow(int[] rows) { return row >= 0 && rows[row] == ROW_MUSIC; }

    @Override
    public void draw(Canvas c, Rect content) {
        List<AppEntry> sc = shortcuts();
        if (selected >= sc.size()) selected = Math.max(0, sc.size() - 1);
        int[] rows = rows();
        if (row >= rows.length) row = rows.length - 1;
        ((S60Shell) host.shell()).drawStandby(c, content, host.status(), sc, selected, rows, row);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        List<AppEntry> sc = shortcuts();
        int[] rows = rows();
        if (row >= rows.length) row = rows.length - 1;
        switch (key) {
            case Keys.LEFT:
                if (onMusicRow(rows)) { MusicService.prev(host.getContext()); return true; }
                if (!sc.isEmpty()) { row = -1; selected = (selected - 1 + sc.size()) % sc.size(); }
                return true;
            case Keys.RIGHT:
                if (onMusicRow(rows)) { MusicService.next(host.getContext()); return true; }
                if (!sc.isEmpty()) { row = -1; selected = (selected + 1) % sc.size(); }
                return true;
            case Keys.DOWN:
                if (row < rows.length - 1) row++;
                return true;
            case Keys.UP:
                if (row >= 0) row--;
                return true;
            case Keys.SELECT:
                if (row >= 0) {
                    int r = rows[row];
                    if (r == ROW_NOTIF) host.showNotifications();
                    else if (r == ROW_ALARM) host.push(new ClockScreen(host));
                    else if (r == ROW_MUSIC) host.openMusic();
                    else if (r == ROW_NET) host.openWifiSettings();
                    else host.openMobileSettings();
                } else if (selected < sc.size()) {
                    host.launch(sc.get(selected));
                }
                return true;
            case Keys.LSK:
                host.push(new S60MenuScreen(host));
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

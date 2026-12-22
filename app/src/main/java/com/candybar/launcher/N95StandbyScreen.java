package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Authentic Nokia N95 (Symbian OS v9.2 / S60 3rd Edition FP1) Active Standby Screen.
 * Features:
 * - Operator + Profile Header banner ("[General]")
 * - 6-App Active Standby Horizontal Shortcut Ribbon
 * - S60 Plugin Rows: WLAN scanning, Calendar/Agenda, Music Player, To-Do/Notifications
 * - Digital clock with S60 font metrics
 */
public final class N95StandbyScreen extends Screen implements MusicService.Listener {

    public static final int ROW_TOOLBAR = -1;
    public static final int ROW_WLAN = 0;
    public static final int ROW_CALENDAR = 1;
    public static final int ROW_MUSIC = 2;
    public static final int ROW_NOTIF = 3;

    private int selectedShortcut = 0;
    private int selectedRow = ROW_TOOLBAR;

    public N95StandbyScreen(ScreenView host) {
        super(host);
    }

    private List<AppEntry> shortcuts() {
        return StandbyShortcuts.resolve(host.getContext(), host.repo());
    }

    private int[] activeRows() {
        List<Integer> list = new ArrayList<>();
        list.add(ROW_WLAN);
        list.add(ROW_CALENDAR);
        if (MusicService.current() != null) list.add(ROW_MUSIC);
        if (!CandybarNotifications.items().isEmpty()) list.add(ROW_NOTIF);
        int[] out = new int[list.size()];
        for (int i = 0; i < list.size(); i++) out[i] = list.get(i);
        return out;
    }

    @Override public String leftSoftkey() { return I18n.t("menu"); }
    @Override public String rightSoftkey() { return I18n.t("contacts"); }

    @Override public void onShow() {
        selectedRow = ROW_TOOLBAR;
        MusicService.addListener(this);
    }

    @Override public void onResume() {
        MusicService.addListener(this);
    }

    @Override public void onHide() {
        MusicService.removeListener(this);
    }

    @Override public void onMusicChanged() {
        host.invalidate();
    }

    @Override
    public void draw(Canvas c, Rect content) {
        List<AppEntry> sc = shortcuts();
        if (selectedShortcut >= sc.size()) selectedShortcut = Math.max(0, sc.size() - 1);
        int[] rows = activeRows();
        if (selectedRow >= rows.length) selectedRow = rows.length - 1;

        if (host.shell() instanceof N95Shell) {
            ((N95Shell) host.shell()).drawN95Standby(c, content, host.status(), sc, selectedShortcut, rows, selectedRow);
        }
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        List<AppEntry> sc = shortcuts();
        int[] rows = activeRows();

        switch (key) {
            case Keys.LEFT:
                if (selectedRow == ROW_TOOLBAR) {
                    if (!sc.isEmpty()) {
                        selectedShortcut = (selectedShortcut - 1 + sc.size()) % sc.size();
                    }
                } else if (selectedRow >= 0 && selectedRow < rows.length && rows[selectedRow] == ROW_MUSIC) {
                    MusicService.prev(host.getContext());
                }
                return true;

            case Keys.RIGHT:
                if (selectedRow == ROW_TOOLBAR) {
                    if (!sc.isEmpty()) {
                        selectedShortcut = (selectedShortcut + 1) % sc.size();
                    }
                } else if (selectedRow >= 0 && selectedRow < rows.length && rows[selectedRow] == ROW_MUSIC) {
                    MusicService.next(host.getContext());
                }
                return true;

            case Keys.UP:
                if (selectedRow > ROW_TOOLBAR) {
                    selectedRow--;
                }
                return true;

            case Keys.DOWN:
                if (selectedRow < rows.length - 1) {
                    selectedRow++;
                }
                return true;

            case Keys.SELECT:
                if (selectedRow == ROW_TOOLBAR) {
                    if (selectedShortcut >= 0 && selectedShortcut < sc.size()) {
                        host.launch(sc.get(selectedShortcut));
                    }
                } else if (selectedRow >= 0 && selectedRow < rows.length) {
                    int r = rows[selectedRow];
                    if (r == ROW_WLAN) host.openWifiSettings();
                    else if (r == ROW_CALENDAR) host.push(new ClockScreen(host));
                    else if (r == ROW_MUSIC) host.openMusic();
                    else if (r == ROW_NOTIF) host.showNotifications();
                }
                return true;

            case Keys.LSK:
                host.push(new N95MenuScreen(host));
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

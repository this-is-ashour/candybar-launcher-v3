package com.candybar.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;

import java.util.List;

/** Active standby of S60 and the N95: shortcut bar, info rows and clock. The shell draws it. */
public final class ActiveStandbyScreen extends Screen implements MusicService.Listener {
    /** A shell that has this standby. */
    interface Look {
        void drawStandby(Canvas c, Rect a, StatusInfo s, List<AppEntry> shortcuts, int selected, int[] rows, int rowFocus);

        /** Info rows in this shell's order ({@link Standby}). */
        int[] rowOrder();
    }

    private int selected = 0;
    /** -1: shortcut bar focused; otherwise index into {@link #rows()}. */
    private int row = -1;

    public ActiveStandbyScreen(ScreenView host) { super(host); }

    private int[] rows() { return Standby.rows(host.getContext(), ((Look) host.shell()).rowOrder()); }

    /** The user's shortcuts (Settings > Home screen > Shortcuts). */
    private List<AppEntry> shortcuts() { return StandbyShortcuts.resolve(host.getContext(), host.repo()); }

    @Override public String leftSoftkey() { return I18n.t("menu"); }
    @Override public String rightSoftkey() { return Standby.label(host, Standby.RIGHT_SOFTKEY); }

    @Override public void onShow() { row = -1; MusicService.addListener(this); }
    @Override public void onResume() { MusicService.addListener(this); }
    @Override public void onHide() { MusicService.removeListener(this); }
    @Override public void onMusicChanged() { host.invalidate(); }

    @Override
    public void draw(Canvas c, Rect content) {
        List<AppEntry> sc = shortcuts();
        if (selected >= sc.size()) selected = Math.max(0, sc.size() - 1);
        int[] rows = rows();
        if (row >= rows.length) row = rows.length - 1;
        ((Look) host.shell()).drawStandby(c, content, host.status(), sc, selected, rows, row);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        Context ctx = host.getContext();
        List<AppEntry> sc = shortcuts();
        int[] rows = rows();
        if (row >= rows.length) row = rows.length - 1;
        boolean music = row >= 0 && rows[row] == Standby.MUSIC;
        switch (key) {
            case Keys.LEFT:
            case Keys.RIGHT: {
                int d = key == Keys.LEFT ? -1 : 1;
                if (music && d < 0) MusicService.prev(ctx);
                else if (music) MusicService.next(ctx);
                else if (!sc.isEmpty()) { row = -1; selected = (selected + d + sc.size()) % sc.size(); }
                return true;
            }
            case Keys.DOWN:
                if (row < rows.length - 1) row++;
                return true;
            case Keys.UP:
                if (row >= 0) row--;
                return true;
            case Keys.SELECT:
                if (row >= 0) Standby.openRow(host, rows[row]);
                else if (selected < sc.size()) host.launch(sc.get(selected));
                return true;
            case Keys.LSK:
                host.push(host.shell().createMenu(host));
                return true;
            default:
                return Standby.key(host, key, keyCode);
        }
    }
}

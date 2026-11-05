package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Rect;

import java.util.List;

/** Maemo application menu: black 3-column grid of every app. */
public final class MaemoMenuScreen extends Screen {
    private int selected = 0, firstRow = 0;

    public MaemoMenuScreen(ScreenView host) { super(host); }

    @Override public String title() { return I18n.t("maemo_apps"); }
    @Override public String leftSoftkey() { return I18n.t("open"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override
    public void draw(Canvas c, Rect content) {
        MaemoShell sh = (MaemoShell) host.shell();
        List<AppEntry> apps = host.repo().apps();
        if (selected >= apps.size()) selected = Math.max(0, apps.size() - 1);
        int rows = sh.menuRows(content), row = selected / MaemoShell.MENU_COLS;
        if (row < firstRow) firstRow = row;
        if (row >= firstRow + rows) firstRow = row - rows + 1;
        sh.drawMenu(c, content, apps, selected, firstRow);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        List<AppEntry> apps = host.repo().apps();
        int n = apps.size(), cols = MaemoShell.MENU_COLS;
        if (n == 0) return false;
        switch (key) {
            case Keys.LEFT: selected = (selected + n - 1) % n; return true;
            case Keys.RIGHT: selected = (selected + 1) % n; return true;
            case Keys.UP: if (selected - cols >= 0) selected -= cols; return true;
            case Keys.DOWN:
                if (selected + cols < n) selected += cols;
                else if (selected / cols < (n - 1) / cols) selected = n - 1;
                return true;
            case Keys.SELECT:
            case Keys.LSK: {
                AppEntry e = apps.get(selected);
                if (AppRepo.ACTION_CANDYBAR_SETTINGS.equals(e.action)) host.showSettings();
                else host.launch(e);
                return true;
            }
            case Keys.RSK:
                host.pop();
                return true;
            default:
                return false;
        }
    }
}

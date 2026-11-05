package com.candybar.launcher;

import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.net.Uri;
import android.provider.Settings;

import java.util.List;

/** S60 main menu: 3-column icon grid of every app (Tools folder flattened). */
public final class S60MenuScreen extends Screen {
    private int selected = 0;
    private int firstRow = 0;
    private int visibleRows = 4;

    public S60MenuScreen(ScreenView host) { super(host); }

    @Override public String title() { return I18n.t("menu"); }
    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String rightSoftkey() { return I18n.t("exit"); }

    @Override
    public void draw(Canvas c, Rect content) {
        S60Shell th = (S60Shell) host.shell();
        List<AppEntry> apps = host.repo().apps();
        if (selected >= apps.size()) selected = Math.max(0, apps.size() - 1);
        visibleRows = th.gridRows(content);
        int row = selected / th.gridColumns();
        if (row < firstRow) firstRow = row;
        if (row >= firstRow + visibleRows) firstRow = row - visibleRows + 1;
        th.drawMenu(c, content, apps, selected, firstRow);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        List<AppEntry> apps = host.repo().apps();
        int n = apps.size();
        if (n == 0) return false;
        int cols = ((S60Shell) host.shell()).gridColumns();
        switch (key) {
            case Keys.LEFT:
                selected = (selected - 1 + n) % n;
                return true;
            case Keys.RIGHT:
                selected = (selected + 1) % n;
                return true;
            case Keys.UP:
                if (selected - cols >= 0) selected -= cols;
                else { // wrap to same column on last row
                    int lastRowStart = ((n - 1) / cols) * cols;
                    selected = Math.min(lastRowStart + selected % cols, n - 1);
                }
                return true;
            case Keys.DOWN:
                if (selected + cols < n) selected += cols;
                else if (selected / cols < (n - 1) / cols) selected = n - 1; // partial last row
                else selected = selected % cols;
                return true;
            case Keys.SELECT:
                open(apps.get(selected));
                return true;
            case Keys.LSK:
                showOptions(apps.get(selected));
                return true;
            case Keys.RSK:
            case Keys.END:
                host.pop();
                return true;
            case Keys.DIGIT: {
                // 1..9 jump to that cell of the visible page, like a numeric shortcut
                int d = keyCode - android.view.KeyEvent.KEYCODE_0;
                if (d >= 1 && d <= 9) {
                    int idx = firstRow * cols + (d - 1);
                    if (idx < n) selected = idx;
                }
                return true;
            }
            default:
                return false;
        }
    }

    private void open(AppEntry e) {
        if (AppRepo.ACTION_CANDYBAR_SETTINGS.equals(e.action)) {
            host.showSettings();
        } else {
            host.launch(e);
        }
    }

    private void showOptions(final AppEntry e) {
        final boolean isApp = e.component != null;
        String[] items = isApp
                ? new String[]{I18n.t("open"), I18n.t("app_info"), I18n.t("settings")}
                : new String[]{I18n.t("open")};
        host.showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                if (i == 0) open(e);
                else if (i == 1) host.startSafe(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + e.packageName())));
                else host.showSettings();
            }
        }));
    }
}

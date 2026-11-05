package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Rect;

import java.util.List;

/** A category's apps as a Sony Ericsson list (icon + name rows, highlight bar). */
public final class SeListScreen extends Screen {
    private final String cat;
    private int selected = 0, first = 0, visible = 6;

    public SeListScreen(ScreenView host, String cat) {
        super(host);
        this.cat = cat;
    }

    static void open(ScreenView host, AppEntry e) {
        if (AppRepo.ACTION_CANDYBAR_SETTINGS.equals(e.action)) host.showSettings();
        else host.launch(e);
    }

    private List<AppEntry> items() { return SeCategories.appsIn(cat, host.repo().apps()); }

    @Override public String title() { return SeCategories.name(cat); }
    @Override public String leftSoftkey() { return I18n.t("select"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override
    public void draw(Canvas c, Rect content) {
        SeShell sh = (SeShell) host.shell();
        List<AppEntry> items = items();
        if (selected >= items.size()) selected = Math.max(0, items.size() - 1);
        visible = sh.listRows(content);
        if (selected < first) first = selected;
        if (selected >= first + visible) first = selected - visible + 1;
        sh.drawList(c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, items, selected, first);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        List<AppEntry> items = items();
        int n = items.size();
        if (n == 0) { host.pop(); return true; }
        switch (key) {
            case Keys.UP: selected = (selected + n - 1) % n; return true;
            case Keys.DOWN: selected = (selected + 1) % n; return true;
            case Keys.SELECT:
            case Keys.LSK:
                open(host, items.get(selected));
                return true;
            case Keys.RSK:
            case Keys.LEFT:
                host.pop();
                return true;
            default:
                return false;
        }
    }
}

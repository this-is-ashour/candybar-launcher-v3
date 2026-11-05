package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.KeyEvent;

import java.util.List;

/** Sony Ericsson main menu: 3x4 category desktop; the title shows the highlighted category. */
public final class SeDesktopScreen extends Screen {
    /** The phone remembers the last highlighted category. */
    private static int selected = 4;

    public SeDesktopScreen(ScreenView host) { super(host); }

    @Override public String title() { return SeCategories.name(SeCategories.IDS[selected]); }
    @Override public String leftSoftkey() { return I18n.t("select"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override
    public void draw(Canvas c, Rect content) {
        ((SeShell) host.shell()).drawDesktop(c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, selected);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        int n = SeCategories.IDS.length;
        switch (key) {
            case Keys.LEFT: selected = (selected + n - 1) % n; return true;
            case Keys.RIGHT: selected = (selected + 1) % n; return true;
            case Keys.UP: selected = (selected + n - 3) % n; return true;
            case Keys.DOWN: selected = (selected + 3) % n; return true;
            case Keys.SELECT:
            case Keys.LSK:
                open(SeCategories.IDS[selected]);
                return true;
            case Keys.RSK:
                host.pop();
                return true;
            case Keys.DIGIT:
            case Keys.STAR:
            case Keys.POUND: {
                // keypad layout: 1-9 = first three rows, * 0 # = last row
                int d = keyCode - KeyEvent.KEYCODE_0;
                int idx = key == Keys.STAR ? 9 : key == Keys.POUND ? 11 : d == 0 ? 10 : d - 1;
                selected = idx;
                open(SeCategories.IDS[idx]);
                return true;
            }
            default:
                return false;
        }
    }

    private void open(String cat) {
        List<AppEntry> apps = SeCategories.appsIn(cat, host.repo().apps());
        if (apps.isEmpty()) host.toast(I18n.t("se_empty"));
        else if (apps.size() == 1) SeListScreen.open(host, apps.get(0));
        else host.push(new SeListScreen(host, cat));
    }
}

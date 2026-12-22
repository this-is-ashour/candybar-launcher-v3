package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.SystemClock;

import java.util.List;

/**
 * The menu behind the N95's multimedia key: media applications on a curve over the wallpaper, the selected one large
 * in a frame with its name. Up/left and down/right turn the curve.
 */
public final class N95MultimediaScreen extends Screen {
    private static final long TURN_MS = 180;

    private int selected;
    /** Turning animation: direction and start time. */
    private int turn;
    private long turnedAt;

    public N95MultimediaScreen(ScreenView host) { super(host); }

    @Override public String title() { return I18n.t("n95_multimedia"); }
    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String rightSoftkey() { return I18n.t("exit"); }

    private List<AppEntry> items() { return N95Menu.multimediaItems(host.repo()); }

    @Override
    public void draw(Canvas c, Rect content) {
        List<AppEntry> items = items();
        if (selected >= items.size()) selected = 0;
        float left = Math.max(0, 1f - (SystemClock.uptimeMillis() - turnedAt) / (float) TURN_MS);
        if (left > 0) host.postInvalidateDelayed(16);
        ((N95Shell) host.shell()).drawMultimedia(c, content, items, selected, turn * left * left);
    }

    private void turn(int d, int n) {
        selected = (selected + d + n) % n;
        turn = d;
        turnedAt = SystemClock.uptimeMillis();
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        final List<AppEntry> items = items();
        if (key == Keys.RSK || key == Keys.END) { host.pop(); return true; }
        if (items.isEmpty()) return false;
        switch (key) {
            case Keys.UP:
            case Keys.LEFT:
                turn(-1, items.size());
                return true;
            case Keys.DOWN:
            case Keys.RIGHT:
                turn(1, items.size());
                return true;
            case Keys.SELECT:
                host.launch(items.get(selected));
                return true;
            case Keys.LSK:
                host.showPopup(new Popup(new String[]{I18n.t("open"), I18n.t("n95_main_menu"), I18n.t("exit")}, new Popup.OnPick() {
                    @Override public void onPick(int i) {
                        if (i == 0) host.launch(items.get(selected));
                        else host.pop();
                        if (i == 1) host.push(new N95MenuScreen(host));
                    }
                }));
                return true;
            default:
                return false;
        }
    }
}

package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Rect;

/** A full-screen state (standby, menu, ...). Draws its content area and handles logical keys. */
public abstract class Screen {
    protected final ScreenView host;

    protected Screen(ScreenView host) { this.host = host; }

    /** Status-pane title; null means "operator name". */
    public String title() { return null; }

    public abstract String leftSoftkey();

    public String centerSoftkey() { return null; }

    public abstract String rightSoftkey();

    public abstract void draw(Canvas c, Rect content);

    /** @param key logical key from {@link Keys}; @param keyCode raw Android key code (for digits). */
    public abstract boolean onKey(int key, int keyCode);

    public void onShow() { }

    /** True: the screen draws the whole display itself (status line and softkeys too), e.g. the Walkman player. */
    public boolean fullScreen() { return false; }

    /** False: Arabic doesn't mirror this screen (nor swaps its left and right keys). */
    public boolean mirrors() { return true; }

    /** True: the content area starts at the top of the display and the screen draws its own status indicators. */
    public boolean ownStatus() { return false; }

    /** Back on top after the screen above it was closed (refresh data it may have changed). */
    public void onResume() { }

    /** Removed from the stack (back, home, interface change). */
    public void onHide() { }
}

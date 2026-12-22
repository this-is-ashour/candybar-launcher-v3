package com.candybar.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.KeyEvent;
import android.view.View;

import java.util.HashSet;
import java.util.Set;

/**
 * A launcher-style options list as a standalone view, for windows outside the launcher canvas: the current
 * interface's {@link Shell#drawPopup} plus its softkeys (Select / Cancel). Used by {@link PopupDialog} (browser)
 * and the power menu overlay. Picks and cancels happen on key-up, and only for keys pressed while the popup was
 * up: the key that opened it (the held power / End key) must not close it when it's let go.
 */
public final class PopupView extends View {
    /** Called once when the popup is done: picked (the pick callback has already run) or cancelled. */
    public interface OnClose { void onClose(); }

    private final Shell shell;
    private final Popup popup;
    private final OnClose onClose;
    private final Set<Integer> down = new HashSet<>();
    private final Rect soft = new Rect();
    private final RtlCanvas rtl = new RtlCanvas();
    private int dim;

    public PopupView(Context c, Shell shell, Popup popup, OnClose onClose) {
        super(c);
        this.shell = shell;
        this.popup = popup;
        this.onClose = onClose;
        setFocusable(true);
        setFocusableInTouchMode(true);
    }

    /** Darken what's underneath (ARGB, e.g. 0x80000000); 0 = transparent. */
    public PopupView dim(int argb) { dim = argb; return this; }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (dim != 0) c.drawColor(dim);
        Rect content = shell.content(w, h, false);
        popup.visible = shell.popupRows(content);
        popup.clamp();
        if (I18n.rtl()) {
            shell.drawPopup(rtl.begin(c, w / 2f), content, popup.items, popup.selected, popup.first);
            rtl.end();
        } else {
            shell.drawPopup(c, content, popup.items, popup.selected, popup.first);
        }
        // cover what's under the softkeys first (some interfaces draw softkey text without a bar)
        soft.set(0, content.bottom, w, h);
        shell.drawListBackground(c, soft, soft);
        shell.drawSoftkeys(c, w, h, I18n.t("select"), null, I18n.t("cancel"));
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) { return handle(e.getKeyCode(), e); }

    /** @return true when the key was used (every mapped key is, so it never reaches what's underneath). */
    boolean handle(int keyCode, KeyEvent e) {
        int key = Keys.map(keyCode);
        if (key == Keys.NONE) return false;
        boolean act = key == Keys.SELECT || key == Keys.LSK || key == Keys.RSK || key == Keys.END || key == Keys.CLEAR;
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() == 0) down.add(keyCode);
            if (!act) {
                popup.onKey(key);   // up / down move
                invalidate();
            }
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_UP && act && down.remove(keyCode)) {
            if (popup.onKey(key)) onClose.onClose();   // a pick runs its callback inside onKey first
        }
        return true;
    }
}

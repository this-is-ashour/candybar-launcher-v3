package com.candybar.launcher;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

/**
 * Options list for activities outside the launcher canvas (the browser), drawn exactly like the launcher's
 * popups: the current interface's {@link Shell#drawPopup} over the page, with its own softkeys.
 * Picks and cancels happen on key-up so the released key doesn't reach the page underneath.
 */
public final class PopupDialog {
    private PopupDialog() { }

    public static void show(Activity a, Shell shell, String[] items, Popup.OnPick cb) { show(a, shell, items, cb, 0); }

    public static void show(Activity a, final Shell shell, String[] items, final Popup.OnPick cb, int selected) {
        final Dialog d = new Dialog(a, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final Popup popup = new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                d.dismiss();
                cb.onPick(i);
            }
        }).select(Math.max(0, selected));
        final View v = new View(a) {
            @Override protected void onDraw(Canvas c) {
                int w = getWidth(), h = getHeight();
                Rect content = shell.content(w, h, false);
                popup.visible = shell.popupRows(content);
                popup.clamp();
                shell.drawPopup(c, content, popup.items, popup.selected, popup.first);
                // cover the page's own softkeys first (some interfaces draw softkey text without a bar)
                Rect soft = new Rect(0, content.bottom, w, h);
                shell.drawListBackground(c, soft, soft);
                shell.drawSoftkeys(c, w, h, I18n.t("select"), null, I18n.t("cancel"));
            }
        };
        d.setContentView(v);
        d.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        d.setOnKeyListener(new android.content.DialogInterface.OnKeyListener() {
            @Override public boolean onKey(android.content.DialogInterface di, int keyCode, KeyEvent e) {
                int key = Keys.map(keyCode);
                if (key == Keys.NONE) return false;
                boolean act = key == Keys.SELECT || key == Keys.LSK || key == Keys.RSK || key == Keys.END || key == Keys.CLEAR;
                if (e.getAction() == KeyEvent.ACTION_DOWN && !act) {
                    popup.onKey(key);   // up/down move
                    v.invalidate();
                    return true;
                }
                if (e.getAction() == KeyEvent.ACTION_UP && act) {
                    if (popup.onKey(key) && d.isShowing()) d.dismiss();   // cancel keys close; picks dismiss in onPick
                    return true;
                }
                return true;
            }
        });
        d.show();
    }
}

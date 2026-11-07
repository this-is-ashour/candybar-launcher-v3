package com.candybar.launcher;

import android.app.Activity;
import android.app.Dialog;
import android.view.Window;
import android.view.WindowManager;

/**
 * Options list for activities outside the launcher canvas (the browser), drawn exactly like the launcher's
 * popups ({@link PopupView}: the current interface's popup and softkeys) in a full-screen dialog over the page.
 */
public final class PopupDialog {
    private PopupDialog() { }

    public static Dialog show(Activity a, Shell shell, String[] items, Popup.OnPick cb) { return show(a, shell, items, cb, 0); }

    public static Dialog show(Activity a, final Shell shell, String[] items, final Popup.OnPick cb, int selected) {
        final Dialog d = new Dialog(a, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Popup popup = new Popup(items, cb).select(Math.max(0, selected));
        final PopupView v = new PopupView(a, shell, popup, new PopupView.OnClose() {
            @Override public void onClose() { if (d.isShowing()) d.dismiss(); }
        });
        d.setContentView(v);
        d.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        // the dialog gets the keys first; hand them to the view (which keeps them from the page underneath)
        d.setOnKeyListener(new android.content.DialogInterface.OnKeyListener() {
            @Override public boolean onKey(android.content.DialogInterface di, int keyCode, android.view.KeyEvent e) {
                return v.handle(keyCode, e);
            }
        });
        d.show();
        return d;
    }
}

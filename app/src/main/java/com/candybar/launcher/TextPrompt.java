package com.candybar.launcher;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/**
 * Text entry: a full-width sheet at the bottom of the screen in the current interface's look (list background,
 * accent colours, its own softkeys), over the dimmed screen. The field is a normal EditText so TT9 types into it.
 * Left softkey: OK / Send. Right softkey: TT9's backspace; on an empty field it cancels (the phone has no C key).
 * SMS shows how many characters are left and how many messages it takes.
 */
public final class TextPrompt {
    public interface OnText { void onText(String text); }

    private TextPrompt() { }

    /** TIME: digits like PHONE, but the given value starts selected so the first key replaces it (alarm time). */
    public static final int TEXT = 0, PASSWORD = 1, MESSAGE = 2, PHONE = 3, SMS = 4, TIME = 5;

    /** The interface currently shown (set by ScreenView): the sheet borrows its colours and softkeys. */
    static Shell shell;

    public static void show(Context ctx, String title, String initial, boolean password, final OnText cb) {
        show(ctx, title, initial, password ? PASSWORD : TEXT, I18n.t("ok"), cb);
    }

    /** @param kind TEXT, PASSWORD, MESSAGE (multi-line), SMS (multi-line with counter) or PHONE (digits). */
    public static void show(Context ctx, final String title, String initial, final int kind, final String okLabel, final OnText cb) {
        final Shell sh = shell != null ? shell : Shells.create(ctx, Shells.S60);
        final Shell.BubbleStyle st = sh.bubbleStyle();
        final Dialog d = new Dialog(ctx, android.R.style.Theme_Translucent_NoTitleBar);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        // the field
        final EditText edit = new EditText(ctx);
        boolean multi = kind == MESSAGE || kind == SMS;
        if (multi) {
            edit.setSingleLine(false);
            edit.setMinLines(2);
            edit.setMaxLines(6);
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        } else if (kind == PHONE || kind == TIME) {
            edit.setSingleLine(true);
            edit.setInputType(InputType.TYPE_CLASS_PHONE);
        } else {
            edit.setSingleLine(true);
            edit.setInputType(InputType.TYPE_CLASS_TEXT | (kind == PASSWORD ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : 0));
        }
        int text = sh.listText(false);
        edit.setTextColor(text);
        edit.setHintTextColor(sh.listSubText(false));
        edit.setTextSize(TypedValue.COMPLEX_UNIT_PX, 15);
        edit.setTypeface(Fonts.NORMAL);
        edit.setGravity(Gravity.TOP | (I18n.rtl() ? Gravity.RIGHT : Gravity.LEFT));
        edit.setPadding(9, 7, 9, 7);
        GradientDrawable field = new GradientDrawable();
        field.setCornerRadius(9);
        // a field a bit lighter / darker than the list background, with the accent colour as its frame
        field.setColor(luminance(text) > 0.5 ? 0x33000000 : 0xCCFFFFFF);
        field.setStroke(2, st.focus);
        edit.setHighlightColor((st.focus & 0x00FFFFFF) | 0x66000000);   // selection in the accent colour, not Android's green
        edit.setBackgroundDrawable(field);
        if (initial != null) {
            edit.setText(initial);
            if (kind == TIME) edit.setSelection(0, initial.length());   // typing replaces "0700" instead of appending
            else edit.setSelection(initial.length());
        }

        // header: title + (SMS) counter, painted in the interface's colours
        final View header = new View(ctx) {
            private final TextPaint tp = new TextPaint(Fonts.TEXT);
            @Override protected void onDraw(Canvas c) {
                int w = getWidth(), h = getHeight();
                String right = kind == SMS ? smsCounter(edit.getText().toString()) : null;
                tp.setTypeface(Fonts.NORMAL);
                tp.setTextSize(10);
                float rw = right == null ? 0 : tp.measureText(right) + 8;
                if (right != null) {
                    tp.setColor(sh.listSubText(false));
                    c.drawText(right, w - 6 - tp.measureText(right), h - 6, tp);
                }
                tp.setTypeface(Fonts.BOLD);
                tp.setTextSize(12);
                tp.setColor(sh.listText(false));
                c.drawText(TextUtils.ellipsize(title == null ? "" : title, tp, w - 12 - rw, TextUtils.TruncateAt.END).toString(), 6, h - 6, tp);
            }
        };

        // the interface's softkeys: OK on the left; right = TT9's backspace, or cancel when empty
        final View soft = new View(ctx) {
            @Override protected void onDraw(Canvas c) {
                boolean empty = edit.getText().length() == 0;
                sh.drawSoftkeys(c, getWidth(), getHeight(), okLabel, null, empty ? I18n.t("cancel") : I18n.t("clear"));
            }
        };

        LinearLayout sheet = new LinearLayout(ctx) {
            private final Rect r = new Rect();
            private final Paint p = new Paint();
            @Override protected void dispatchDraw(Canvas c) {
                r.set(0, 0, getWidth(), getHeight());
                sh.drawListBackground(c, r, r);
                p.setColor(st.focus);
                c.drawRect(0, 0, getWidth(), 2, p);   // accent edge on top of the sheet
                super.dispatchDraw(c);
            }
        };
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setWillNotDraw(false);
        sheet.addView(header, new LinearLayout.LayoutParams(-1, 22));
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(-1, -2);
        ep.setMargins(6, 0, 6, 6);
        sheet.addView(edit, ep);
        Rect content = sh.content(240, 320, false);
        sheet.addView(soft, new LinearLayout.LayoutParams(-1, Math.max(20, 320 - content.bottom)));

        final FrameLayout root = new FrameLayout(ctx);
        root.addView(sheet, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        d.setContentView(root);
        // full-screen windows aren't resized for the keyboard (adjustResize is ignored): measure what the
        // keyboard (TT9's status line) covers and lift the sheet above it
        root.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            private final Rect vis = new Rect();
            @Override public void onGlobalLayout() {
                root.getWindowVisibleDisplayFrame(vis);
                int covered = Math.max(0, root.getRootView().getHeight() - vis.bottom);
                if (root.getPaddingBottom() != covered) root.setPadding(0, 0, 0, covered);
            }
        });

        Window win = d.getWindow();
        win.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        win.setDimAmount(0.45f);
        win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        edit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { header.invalidate(); soft.invalidate(); }
        });
        d.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override public boolean onKey(DialogInterface di, int keyCode, KeyEvent e) {
                // keys TT9 didn't take: left softkey confirms, right softkey (empty field) cancels; on key-up so the
                // released key doesn't reach the screen underneath
                if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_SOFT_LEFT) {
                    if (e.getAction() == KeyEvent.ACTION_UP) {
                        d.dismiss();
                        cb.onText(edit.getText().toString());
                    }
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_SOFT_RIGHT) {
                    if (e.getAction() == KeyEvent.ACTION_UP) d.dismiss();
                    return true;
                }
                return false;
            }
        });
        d.show();
        edit.requestFocus();
        // a field that took no keys once (alarm time, couldn't be reproduced): log the keyboard in charge
        android.util.Log.i("CANDYBAR", "text prompt \"" + title + "\" kind=" + kind + " ime="
                + android.provider.Settings.Secure.getString(ctx.getContentResolver(), android.provider.Settings.Secure.DEFAULT_INPUT_METHOD));
    }

    /** "142 · 1 SMS": characters left in the current message and how many messages the text takes. */
    static String smsCounter(String s) {
        try {
            int[] l = android.telephony.SmsMessage.calculateLength(s, false);   // count, used, remaining, unit size
            return l[2] + " · " + l[0] + " SMS";
        } catch (Exception e) {
            return String.valueOf(s.length());
        }
    }

    private static double luminance(int c) {
        return (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0;
    }
}

package com.candybar.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextPaint;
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

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Full-screen note editor: a plain text field typed with TT9, between a title bar and the softkeys drawn by the
 * current interface. The right softkey is TT9's backspace (the phone has no C key); the note is saved whenever the
 * editor is left. Left softkey: save and close, insert date/time, discard changes, delete.
 * An emptied note is deleted.
 */
public final class NoteEditActivity extends Activity {
    public static final String EXTRA_FILE = "file";
    private Shell shell;
    private File file;
    private EditText edit;
    private String original;
    private Bar top, bottom;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        SharedPreferences prefs = getSharedPreferences("candybar", Context.MODE_PRIVATE);
        I18n.setLang(prefs.getString("lang", I18n.TR));
        shell = Shells.create(this, prefs.getString("shell", Shells.S60));
        shell.setSkin(prefs.getString("skin_" + shell.id(), shell.skinIds()[0]));

        file = new File(getIntent().getStringExtra(EXTRA_FILE));
        original = file.exists() ? Notes.read(file) : "";

        Rect content = shell.content(240, 320, false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        top = new Bar(this, true);
        bottom = new Bar(this, false);
        FrameLayout mid = new FrameLayout(this);
        mid.addView(new Back(this), new FrameLayout.LayoutParams(-1, -1));
        edit = new EditText(this);
        edit.setBackgroundColor(0);
        edit.setGravity(Gravity.TOP | Gravity.START);
        edit.setTextColor(shell.listText(false));
        edit.setTextSize(TypedValue.COMPLEX_UNIT_PX, 15);
        edit.setTypeface(Fonts.NORMAL);
        edit.setPadding(8, 6, 8, 6);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        edit.setSingleLine(false);
        edit.setHorizontallyScrolling(false);
        edit.setText(original);
        edit.setSelection(original.length());
        edit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { top.invalidate(); }
        });
        mid.addView(edit, new FrameLayout.LayoutParams(-1, -1));
        root.addView(top, new LinearLayout.LayoutParams(-1, 20));
        root.addView(mid, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(bottom, new LinearLayout.LayoutParams(-1, 320 - content.bottom));
        setContentView(root);
        // full-screen windows aren't resized for the keyboard (adjustResize is ignored): measure what TT9's bar
        // covers and lift the softkeys above it, otherwise they sit hidden behind it
        final LinearLayout lifted = root;
        root.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            private final Rect vis = new Rect();
            @Override public void onGlobalLayout() {
                lifted.getWindowVisibleDisplayFrame(vis);
                int covered = Math.max(0, lifted.getRootView().getHeight() - vis.bottom);
                if (lifted.getPaddingBottom() != covered) lifted.setPadding(0, 0, 0, covered);
            }
        });
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        edit.requestFocus();
    }

    private String text() { return edit.getText().toString(); }

    /** Leaving any way (Home, End, a call) keeps what was typed. */
    @Override
    protected void onPause() {
        super.onPause();
        if (!closing) save();
    }

    private boolean closing;

    private boolean save() {
        String t = text();
        if (t.equals(original) && !t.trim().isEmpty()) return true;
        if (!Notes.save(file, t)) return false;
        original = t;
        return true;
    }

    private void saveAndClose() {
        if (!save()) {
            android.widget.Toast.makeText(this, I18n.t("save_failed"), android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        closing = true;
        finish();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_SOFT_RIGHT) {
            if (e.getAction() == KeyEvent.ACTION_UP) saveAndClose();
            return true;
        }
        if (k == KeyEvent.KEYCODE_MENU || k == KeyEvent.KEYCODE_SOFT_LEFT) {
            if (e.getAction() == KeyEvent.ACTION_UP) options();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    private void options() {
        String[] items = {I18n.t("notes_save_close"), I18n.t("notes_insert_time"), I18n.t("notes_discard"), I18n.t("files_delete")};
        PopupDialog.show(this, shell, items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                switch (i) {
                    case 0: saveAndClose(); break;
                    case 1: {
                        String now = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US).format(new Date());
                        int s = Math.max(0, edit.getSelectionStart());
                        Editable t = edit.getText();
                        if (s > 0 && !Character.isWhitespace(t.charAt(s - 1))) now = " " + now;
                        t.insert(s, now);
                        break;
                    }
                    case 2: closing = true; finish(); break;
                    default:
                        closing = true;
                        Notes.delete(file);
                        finish();
                        break;
                }
            }
        });
    }

    /** List background of the interface behind the text. */
    private final class Back extends View {
        private final Rect r = new Rect();

        Back(Context c) { super(c); }

        @Override protected void onDraw(Canvas c) {
            r.set(0, 0, getWidth(), getHeight());
            shell.drawListBackground(c, r, r);
        }
    }

    /** Title bar (note title, character count) or the softkeys, drawn by the interface. */
    private final class Bar extends View {
        private final boolean isTop;
        private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint p = new Paint();
        private final Rect r = new Rect();

        Bar(Context c, boolean isTop) {
            super(c);
            this.isTop = isTop;
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (!isTop) {
                // interfaces without a softkey bar (Sony Ericsson) draw just the labels: give them their background
                r.set(0, 0, w, h);
                shell.drawListBackground(c, r, r);
                // centre key = new line; the right softkey is TT9's backspace (no C key on this phone)
                shell.drawSoftkeys(c, w, h, I18n.t("options"), Shell.ENTER, I18n.t("clear"));
                return;
            }
            r.set(0, 0, w, h);
            shell.drawListBackground(c, r, r);
            p.setColor(shell.bubbleStyle().focus);
            c.drawRect(0, h - 2, w, h, p);
            String t = edit == null ? "" : text();
            String title = new Notes.Note(file, t).title();
            if (title.isEmpty()) title = I18n.t("notes_new_short");
            String count = t.length() + "";
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(10);
            tp.setColor(shell.listSubText(false));
            float cw = tp.measureText(count);
            c.drawText(count, w - 4 - cw, h - 6, tp);
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(12);
            tp.setColor(shell.listText(false));
            c.drawText(android.text.TextUtils.ellipsize(title, tp, w - cw - 14, android.text.TextUtils.TruncateAt.END).toString(), 4, h - 6, tp);
        }
    }
}

package com.candybar.launcher;

import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Notes list: "+ New note" on top, then notes (title, preview, date), newest change first. */
public final class NotesScreen extends Screen {
    private static final int ROW = 40;
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private List<Notes.Note> notes = new ArrayList<>();
    /** 0 = new note, 1.. = notes. */
    private int selected = 0, first = 0;

    public NotesScreen(ScreenView host) { super(host); }

    @Override public String title() { return I18n.t("notes_title"); }
    @Override public String leftSoftkey() { return selected > 0 ? I18n.t("options") : null; }
    @Override public String centerSoftkey() { return selected == 0 ? I18n.t("notes_new_short") : I18n.t("open"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onShow() { reload(); selected = notes.isEmpty() ? 0 : 1; }
    @Override public void onResume() { reload(); }

    private void reload() {
        notes = Notes.all();
        if (selected > notes.size()) selected = notes.size();
        host.invalidate();
    }

    /** Opens the full-screen editor (TT9) for a note file (new when it doesn't exist yet). */
    static void edit(ScreenView host, File f) {
        host.startSafe(new Intent(host.getContext(), NoteEditActivity.class).putExtra(NoteEditActivity.EXTRA_FILE, f.getPath()));
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        int n = notes.size() + 1;
        switch (key) {
            case Keys.UP: selected = (selected - 1 + n) % n; return true;
            case Keys.DOWN: selected = (selected + 1) % n; return true;
            case Keys.SELECT:
                if (selected == 0) edit(host, Notes.newFile());
                else host.push(new NoteViewScreen(host, notes.get(selected - 1)));
                return true;
            case Keys.LSK:
                if (selected > 0) NoteViewScreen.options(host, notes.get(selected - 1), null);
                return true;
            case Keys.CLEAR:
                if (selected > 0) NoteViewScreen.confirmDelete(host, notes.get(selected - 1), null);
                return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }

    @Override
    public void draw(Canvas c, Rect a) {
        Shell sh = host.shell();
        sh.drawListBackground(c, new Rect(0, 0, c.getWidth(), c.getHeight()), a);
        Shell.BubbleStyle st = sh.bubbleStyle();
        int rows = Math.max(1, a.height() / ROW);
        if (selected < first) first = selected;
        if (selected >= first + rows) first = selected - rows + 1;
        for (int k = 0; k < rows && first + k <= notes.size(); k++) {
            int i = first + k;
            float t = a.top + k * ROW;
            boolean s = i == selected;
            if (s) {
                rf.set(a.left + 2, t + 1, a.right - 2, t + ROW - 1);
                sh.drawListHighlight(c, rf);
            } else if (k > 0) {
                p.setColor(sh.listSubText(false) & 0x30FFFFFF);
                c.drawRect(a.left + 8, t, a.right - 8, t + 1, p);
            }
            if (i == 0) {   // "+ New note"
                int col = s ? sh.listText(true) : st.focus;
                p.setColor(col);
                p.setStrokeWidth(2.4f);
                float cx = a.left + 16, cy = t + ROW / 2f;
                c.drawLine(cx - 6, cy, cx + 6, cy, p);
                c.drawLine(cx, cy - 6, cx, cy + 6, p);
                tp.setTypeface(Fonts.BOLD);
                tp.setTextSize(13);
                tp.setColor(col);
                c.drawText(I18n.t("notes_new"), a.left + 32, t + 25, tp);
                continue;
            }
            Notes.Note nt = notes.get(i - 1);
            String when = when(nt.modified());
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(10);
            tp.setColor(sh.listSubText(s));
            float ww = tp.measureText(when);
            c.drawText(when, a.right - 8 - ww, t + 16, tp);
            note(c, a.left + 16, t + ROW / 2f, s ? sh.listText(true) : sh.listSubText(false));
            float x = a.left + 32;
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(13);
            tp.setColor(sh.listText(s));
            c.drawText(TextUtils.ellipsize(nt.title(), tp, a.right - 14 - ww - x, TextUtils.TruncateAt.END).toString(), x, t + 17, tp);
            String pv = nt.preview();
            if (!pv.isEmpty()) {
                tp.setTypeface(Fonts.NORMAL);
                tp.setTextSize(11);
                tp.setColor(sh.listSubText(s));
                c.drawText(TextUtils.ellipsize(pv, tp, a.right - 8 - x, TextUtils.TruncateAt.END).toString(), x, t + 33, tp);
            }
        }
    }

    /** A page with folded corner and lines. */
    private void note(Canvas c, float cx, float cy, int col) {
        p.setColor(col);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.4f);
        rf.set(cx - 6, cy - 8, cx + 6, cy + 8);
        c.drawRect(rf, p);
        p.setStyle(Paint.Style.FILL);
        c.drawRect(cx - 3, cy - 3, cx + 3, cy - 2, p);
        c.drawRect(cx - 3, cy, cx + 3, cy + 1, p);
        c.drawRect(cx - 3, cy + 3, cx + 1, cy + 4, p);
    }

    /** "13:05" today, "04.11" this year, "04.11.25" before. */
    static String when(long ms) {
        Calendar now = Calendar.getInstance(), c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        if (now.get(Calendar.YEAR) != c.get(Calendar.YEAR))
            return String.format(java.util.Locale.US, "%02d.%02d.%02d", c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR) % 100);
        if (now.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR)) return MsgDraw.clock(ms);
        return String.format(java.util.Locale.US, "%02d.%02d", c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1);
    }
}

package com.candybar.launcher;

import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

/** Reading a note: wrapped text, up/down scroll; centre edits. Options: edit, send via Bluetooth, delete. */
public final class NoteViewScreen extends Screen {
    private Notes.Note note;
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint p = new Paint();
    private int scroll;
    private StaticLayout layout;
    private int layoutWidth;

    public NoteViewScreen(ScreenView host, Notes.Note note) {
        super(host);
        this.note = note;
    }

    @Override public String title() { return note.title(); }
    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String centerSoftkey() { return I18n.t("notes_edit"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    /** Back from the editor: re-read (or leave if the note was emptied / deleted). */
    @Override public void onResume() {
        if (!note.file.exists()) { host.pop(); return; }
        note = new Notes.Note(note.file, Notes.read(note.file));
        layout = null;
        host.invalidate();
    }

    @Override
    public void draw(Canvas c, Rect a) {
        Shell sh = host.shell();
        sh.drawListBackground(c, new Rect(0, 0, c.getWidth(), c.getHeight()), a);
        int w = a.width() - 16;
        if (layout == null || layoutWidth != w) {
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(14);
            layout = new StaticLayout(note.text, tp, w, Layout.Alignment.ALIGN_NORMAL, 1.1f, 0, false);
            layoutWidth = w;
        }
        tp.setColor(sh.listText(false));
        int max = Math.max(0, layout.getHeight() - (a.height() - 20));
        scroll = Math.max(0, Math.min(max, scroll));
        c.save();
        c.clipRect(a.left, a.top + 4, a.right, a.bottom - 14);
        c.translate(a.left + 8, a.top + 6 - scroll);
        layout.draw(c);
        c.restore();
        // date of the last change, and a scroll bar when it doesn't fit
        tp.setTextSize(10);
        tp.setColor(sh.listSubText(false));
        String d = PhotoScreen.date(note.modified());
        c.drawText(d, a.right - 6 - tp.measureText(d), a.bottom - 3, tp);
        tp.setTextSize(14);
        if (max > 0) {
            float vh = a.height() - 20, h = vh * vh / layout.getHeight(), y = a.top + 4 + (vh - h) * scroll / max;
            p.setColor(sh.listSubText(false) & 0x90FFFFFF);
            c.drawRect(a.right - 3, y, a.right - 1, y + h, p);
        }
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        int page = 120;
        switch (key) {
            case Keys.UP: scroll -= 40; return true;
            case Keys.DOWN: scroll += 40; return true;
            case Keys.LEFT: scroll -= page; return true;
            case Keys.RIGHT: scroll += page; return true;
            case Keys.SELECT: NotesScreen.edit(host, note.file); return true;
            case Keys.LSK: options(host, note, this); return true;
            case Keys.CLEAR: confirmDelete(host, note, this); return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }

    static void options(final ScreenView host, final Notes.Note n, final NoteViewScreen view) {
        String[] items = {I18n.t("notes_edit"), I18n.t("gallery_send_bt"), I18n.t("files_delete")};
        host.showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                if (i == 0) NotesScreen.edit(host, n.file);
                else if (i == 1) host.startSafe(new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_STREAM, Uri.fromFile(n.file)).setPackage("com.android.bluetooth"));
                else confirmDelete(host, n, view);
            }
        }));
    }

    static void confirmDelete(final ScreenView host, final Notes.Note n, final NoteViewScreen view) {
        host.showPopup(new Popup(new String[]{I18n.t("notes_delete_q"), I18n.t("cancel")}, new Popup.OnPick() {
            @Override public void onPick(int i) {
                if (i != 0) return;
                if (!Notes.delete(n.file)) { host.toast(I18n.t("save_failed")); return; }
                host.toast(I18n.t("notes_deleted"));
                if (view != null) host.pop();
                else if (host.topScreen() != null) host.topScreen().onResume();
            }
        }));
    }
}

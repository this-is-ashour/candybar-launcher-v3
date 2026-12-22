package com.candybar.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;

import java.util.List;

/** Thumbnail grid of one album (3 columns); centre opens the photo viewer (videos: the stock player). */
public final class GalleryGridScreen extends Screen {
    static final int COLS = 3;
    private final String name, folder;   // folder null = "All"
    private final List<Gallery.Item> items;
    private Watcher watcher;
    private final TextPaint tp = new TextPaint(Fonts.TEXT);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rf = new RectF();
    private final Rect src = new Rect();
    private int selected = 0, firstRow = 0;

    public GalleryGridScreen(ScreenView host, String name, String folder, List<Gallery.Item> items) {
        super(host);
        this.name = name;
        this.folder = folder;
        this.items = items;
    }

    @Override public void onShow() {
        watcher = new Watcher(host.getContext(), new Runnable() { @Override public void run() { reload(); } });
        watcher.start(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI);
    }

    @Override public void onHide() { if (watcher != null) watcher.stop(); }

    /** Re-reads the album, keeping the selected item selected (the list object stays: the viewer shares it). */
    private void reload() {
        final String keep = selected < items.size() ? items.get(selected).path : null;
        new Thread(new Runnable() {
            @Override public void run() {
                final List<Gallery.Item> fresh = new java.util.ArrayList<>();
                for (Gallery.Item it : Gallery.all(host.getContext())) {
                    if (folder == null || folder.equals(new java.io.File(it.path).getParent())) fresh.add(it);
                }
                host.post(new Runnable() {
                    @Override public void run() {
                        items.clear();
                        items.addAll(fresh);
                        selected = 0;
                        for (int i = 0; i < items.size(); i++) if (items.get(i).path.equals(keep)) selected = i;
                        host.invalidate();
                    }
                });
            }
        }).start();
    }

    @Override public String title() { return name + (items.isEmpty() ? "" : "  " + (selected + 1) + "/" + items.size()); }
    @Override public String leftSoftkey() { return items.isEmpty() ? null : I18n.t("options"); }
    @Override public String centerSoftkey() { return items.isEmpty() ? null : I18n.t("open"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onResume() { reload(); }   // back from the viewer or the camera

    void select(int i) { selected = Math.max(0, Math.min(items.size() - 1, i)); }

    @Override
    public void draw(Canvas c, Rect a) {
        Shell sh = host.shell();
        sh.drawListBackground(c, new Rect(0, 0, c.getWidth(), c.getHeight()), a);
        if (items.isEmpty()) {
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(12);
            tp.setColor(sh.listSubText(false));
            String t = I18n.t("gallery_empty");
            c.drawText(t, a.left + (a.width() - tp.measureText(t)) / 2f, a.top + a.height() / 2f, tp);
            return;
        }
        float cell = (a.width() - 4) / (float) COLS;
        int rows = Math.max(1, (int) (a.height() / cell));
        int row = selected / COLS;
        if (row < firstRow) firstRow = row;
        if (row >= firstRow + rows) firstRow = row - rows + 1;
        float top0 = a.top + (a.height() - rows * cell) / 2f;
        Runnable redraw = new Runnable() { @Override public void run() { host.postInvalidate(); } };
        Shell.BubbleStyle st = sh.bubbleStyle();
        for (int r = 0; r < rows; r++) {
            for (int col = 0; col < COLS; col++) {
                int i = (firstRow + r) * COLS + col;
                if (i >= items.size()) break;
                Gallery.Item it = items.get(i);
                float l = a.left + 2 + col * cell, t = top0 + r * cell;
                rf.set(l + 2, t + 2, l + cell - 2, t + cell - 2);
                Bitmap b = Gallery.thumb(host.getContext(), it, redraw);
                if (b != null) {
                    crop(b, rf);
                p.setColor(0xFFFFFFFF);   // full alpha (separator colours leave it translucent)
                    c.drawBitmap(b, src, rf, p);
                } else {
                    p.setColor(sh.listSubText(false) & 0x30FFFFFF);
                    c.drawRect(rf, p);
                }
                if (it.video) playBadge(c, rf.centerX(), rf.centerY());
                if (i == selected) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(3);
                    p.setColor(st.focus);
                    rf.set(l + 1.5f, t + 1.5f, l + cell - 1.5f, t + cell - 1.5f);
                    c.drawRect(rf, p);
                    p.setStyle(Paint.Style.FILL);
                }
            }
        }
        // scroll position on the right edge
        int total = (items.size() + COLS - 1) / COLS;
        if (total > rows) {
            float h = a.height() * rows / (float) total, y = a.top + a.height() * firstRow / (float) total;
            p.setColor(sh.listSubText(false) & 0x80FFFFFF);
            c.drawRect(a.right - 2, y, a.right, y + h, p);
        }
    }

    private void playBadge(Canvas c, float cx, float cy) {
        p.setColor(0x90000000);
        c.drawCircle(cx, cy, 12, p);
        Path tri = new Path();
        tri.moveTo(cx - 4, cy - 6);
        tri.lineTo(cx + 7, cy);
        tri.lineTo(cx - 4, cy + 6);
        tri.close();
        p.setColor(0xFFFFFFFF);
        RtlCanvas.keep(c, cx);
        c.drawPath(tri, p);
        c.restore();
    }

    private void crop(Bitmap b, RectF dst) {
        float da = dst.width() / dst.height(), ba = b.getWidth() / (float) b.getHeight();
        if (ba > da) {
            int w = Math.round(b.getHeight() * da);
            src.set((b.getWidth() - w) / 2, 0, (b.getWidth() + w) / 2, b.getHeight());
        } else {
            int h = Math.round(b.getWidth() / da);
            src.set(0, (b.getHeight() - h) / 2, b.getWidth(), (b.getHeight() + h) / 2);
        }
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        int n = items.size();
        if (n == 0) { if (key == Keys.RSK) host.pop(); return true; }
        switch (key) {
            case Keys.LEFT: selected = (selected - 1 + n) % n; return true;
            case Keys.RIGHT: selected = (selected + 1) % n; return true;
            case Keys.UP: if (selected >= COLS) selected -= COLS; else selected = Math.min(n - 1, ((n - 1) / COLS) * COLS + selected); return true;
            case Keys.DOWN: if (selected + COLS < n) selected += COLS; else if (selected / COLS < (n - 1) / COLS) selected = n - 1; else selected %= COLS; return true;
            case Keys.SELECT: PhotoScreen.open(host, items, selected, this); return true;
            case Keys.LSK: PhotoScreen.options(host, items, selected, null, this); return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }
}

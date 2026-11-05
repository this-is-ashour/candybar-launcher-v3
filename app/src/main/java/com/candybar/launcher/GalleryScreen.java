package com.candybar.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

/** Gallery: albums (cover, name, count), "All" first. Centre opens the album's thumbnail grid. */
public final class GalleryScreen extends Screen {
    private static final int ROW = 46;
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rf = new RectF();
    private final Rect src = new Rect();
    private List<Gallery.Album> albums = new ArrayList<>();
    private boolean loading = true;
    private int selected = 0, first = 0;

    public GalleryScreen(ScreenView host) { super(host); }

    @Override public String title() { return I18n.t("gallery_title"); }
    @Override public String leftSoftkey() { return null; }
    @Override public String centerSoftkey() { return albums.isEmpty() ? null : I18n.t("open"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    private Watcher watcher;

    /** New photos (camera, downloads) arrive through the media scanner a moment after the file is written. */
    @Override public void onShow() {
        watcher = new Watcher(host.getContext(), new Runnable() { @Override public void run() { reload(); } });
        watcher.start(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI);
        reload();
    }
    @Override public void onResume() { reload(); }
    @Override public void onHide() { if (watcher != null) watcher.stop(); }

    private void reload() {
        new Thread(new Runnable() {
            @Override public void run() {
                List<Gallery.Item> all = Gallery.all(host.getContext());
                final List<Gallery.Album> l = new ArrayList<>();
                List<Gallery.Album> folders = Gallery.albums(all);
                if (folders.size() > 1) l.add(new Gallery.Album(I18n.t("gallery_all"), null, all));
                l.addAll(folders);
                host.post(new Runnable() {
                    @Override public void run() {
                        albums = l;
                        loading = false;
                        if (selected >= albums.size()) selected = Math.max(0, albums.size() - 1);
                        host.invalidate();
                    }
                });
            }
        }).start();
    }

    @Override
    public void draw(Canvas c, Rect a) {
        Shell sh = host.shell();
        sh.drawListBackground(c, new Rect(0, 0, c.getWidth(), c.getHeight()), a);
        if (albums.isEmpty()) {
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(12);
            tp.setColor(sh.listSubText(false));
            String t = loading ? I18n.t("gallery_loading") : I18n.t("gallery_empty");
            c.drawText(t, a.left + (a.width() - tp.measureText(t)) / 2f, a.top + a.height() / 2f, tp);
            return;
        }
        int rows = Math.max(1, a.height() / ROW);
        if (selected < first) first = selected;
        if (selected >= first + rows) first = selected - rows + 1;
        Runnable redraw = new Runnable() { @Override public void run() { host.postInvalidate(); } };
        for (int k = 0; k < rows && first + k < albums.size(); k++) {
            int i = first + k;
            Gallery.Album al = albums.get(i);
            float t = a.top + k * ROW;
            boolean s = i == selected;
            if (s) {
                rf.set(a.left + 2, t + 1, a.right - 2, t + ROW - 1);
                sh.drawListHighlight(c, rf);
            } else if (k > 0) {
                p.setColor(sh.listSubText(false) & 0x30FFFFFF);
                c.drawRect(a.left + 8, t, a.right - 8, t + 1, p);
            }
            rf.set(a.left + 6, t + 4, a.left + 44, t + ROW - 4);
            Bitmap b = al.items.isEmpty() ? null : Gallery.thumb(host.getContext(), al.items.get(0), redraw);
            if (b != null) {
                crop(b, rf);
                p.setColor(0xFFFFFFFF);   // full alpha (separator colours leave it translucent)
                c.drawBitmap(b, src, rf, p);
            } else {
                p.setColor(sh.listSubText(s) & 0x40FFFFFF);
                c.drawRect(rf, p);
            }
            float x = a.left + 52, right = a.right - 8;
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(13);
            tp.setColor(sh.listText(s));
            c.drawText(TextUtils.ellipsize(al.name, tp, right - x, TextUtils.TruncateAt.END).toString(), x, t + 20, tp);
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(11);
            tp.setColor(sh.listSubText(s));
            c.drawText(count(al.items), x, t + 36, tp);
        }
    }

    static String count(List<Gallery.Item> items) {
        int v = 0;
        for (Gallery.Item it : items) if (it.video) v++;
        int ph = items.size() - v;
        String s = ph + " " + I18n.t(ph == 1 ? "gallery_photo" : "gallery_photos");
        if (v > 0) s += ", " + v + " " + I18n.t(v == 1 ? "gallery_video" : "gallery_videos");
        return s;
    }

    /** Centre-crops the bitmap into the destination's aspect (sets {@link #src}). */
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
        int n = albums.size();
        switch (key) {
            case Keys.UP: if (n > 0) selected = (selected - 1 + n) % n; return true;
            case Keys.DOWN: if (n > 0) selected = (selected + 1) % n; return true;
            case Keys.SELECT:
                if (n > 0) {
                    Gallery.Album al = albums.get(selected);
                    host.push(new GalleryGridScreen(host, al.name, al.folder, al.items));
                }
                return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }
}

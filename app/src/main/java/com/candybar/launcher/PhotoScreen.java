package com.candybar.launcher;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.net.Uri;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Full-screen photo viewer. Left/right previous/next; # / * zoom in/out (arrows pan while zoomed, 5 resets);
 * 1 / 3 rotate; centre shows / hides the info bar and softkeys (they also fade out after a few seconds);
 * Options: slideshow, rotate, details, send via Bluetooth, delete.
 */
public final class PhotoScreen extends Screen {
    private static final long OVERLAY_MS = 3000, SLIDE_MS = 3500;
    private final List<Gallery.Item> items;
    private final GalleryGridScreen grid;
    private int index, rot;
    private float zoom = 1, panX, panY;
    private long overlayUntil;
    private boolean slideshow;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint tp = new TextPaint(Fonts.TEXT);
    private final Matrix m = new Matrix();
    private final PhotoDetail detail = new PhotoDetail();   // full-resolution tile when zoomed in

    private PhotoScreen(ScreenView host, List<Gallery.Item> items, int index, GalleryGridScreen grid) {
        super(host);
        this.items = items;
        this.index = index;
        this.grid = grid;
        overlayUntil = System.currentTimeMillis() + OVERLAY_MS;
    }

    /** Opens the item: photos in our viewer, videos in the stock player. */
    static void open(ScreenView host, List<Gallery.Item> items, int index, GalleryGridScreen grid) {
        Gallery.Item it = items.get(index);
        if (it.video) {
            host.startSafe(VideoPlayerActivity.intent(host.getContext(), it.path));
            return;
        }
        host.push(new PhotoScreen(host, items, index, grid));
    }

    @Override public boolean fullScreen() { return true; }
    @Override public String title() { return items.isEmpty() ? "" : items.get(index).name(); }
    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onHide() { stopSlideshow(); detail.reset(); }

    private Gallery.Item cur() { return items.get(Math.min(index, items.size() - 1)); }

    // ---------------------------------------------------------------- drawing

    @Override
    public void draw(Canvas c, Rect full) {
        c.drawColor(0xFF000000);
        if (items.isEmpty()) return;
        if (index >= items.size()) index = items.size() - 1;   // the album was re-read underneath
        final Gallery.Item it = cur();
        Runnable redraw = new Runnable() { @Override public void run() { host.postInvalidate(); } };
        Bitmap b = Gallery.screen(host.getContext(), it, redraw);
        boolean loading = b == null;
        if (b == null) b = Gallery.thumb(host.getContext(), it, redraw);   // blurry stand-in while decoding
        if (b != null) {
            boolean side = rot % 180 != 0;
            float bw = side ? b.getHeight() : b.getWidth(), bh = side ? b.getWidth() : b.getHeight();
            float fit = Math.min(full.width() / bw, full.height() / bh);
            float s = fit * zoom;
            clampPan(bw * s, bh * s, full);
            m.reset();
            m.postTranslate(-b.getWidth() / 2f, -b.getHeight() / 2f);
            m.postRotate(rot);
            m.postScale(s, s);
            m.postTranslate(full.centerX() + panX, full.centerY() + panY);
            p.setColor(0xFFFFFFFF);
            c.drawBitmap(b, m, p);
            if (!loading) detail.draw(c, full, it, b, m, s, redraw);
        }
        // prefetch the neighbours
        if (items.size() > 1) {
            Gallery.screen(host.getContext(), items.get((index + 1) % items.size()), null);
            Gallery.screen(host.getContext(), items.get((index - 1 + items.size()) % items.size()), null);
        }
        boolean overlay = System.currentTimeMillis() < overlayUntil || host.popupOpen();
        Shell sh = host.shell();
        if (overlay) {
            // top: position and name over a dark fade
            p.setShader(new LinearGradient(0, 0, 0, 34, 0xC0000000, 0x00000000, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, full.width(), 34, p);
            p.setShader(null);
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(12);
            tp.setColor(0xFFFFFFFF);
            String pos = (index + 1) + "/" + items.size();
            c.drawText(pos, full.width() - 6 - tp.measureText(pos), 16, tp);
            tp.setTypeface(Fonts.NORMAL);
            String name = TextUtils.ellipsize(date(it.date), tp, full.width() - 60, TextUtils.TruncateAt.END).toString();
            c.drawText(name, 6, 16, tp);
            if (zoom > 1) {
                String z = "×" + (int) zoom;
                c.drawText(z, full.width() - 6 - tp.measureText(z), 32, tp);
            }
            if (host.popupOpen()) sh.drawSoftkeys(c, full.width(), full.height(), I18n.t("select"), null, I18n.t("cancel"));
            else sh.drawSoftkeys(c, full.width(), full.height(), I18n.t("options"),
                    slideshow ? I18n.t("gallery_stop") : null, I18n.t("back"));
            if (!host.popupOpen()) host.postInvalidateDelayed(Math.max(50, overlayUntil - System.currentTimeMillis()));
        }
        if (loading && b == null) {
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(12);
            tp.setColor(0xFFAAAAAA);
            String t = I18n.t("gallery_loading");
            c.drawText(t, (full.width() - tp.measureText(t)) / 2f, full.centerY(), tp);
        }
    }

    private void clampPan(float w, float h, Rect full) {
        float mx = Math.max(0, (w - full.width()) / 2f), my = Math.max(0, (h - full.height()) / 2f);
        panX = Math.max(-mx, Math.min(mx, panX));
        panY = Math.max(-my, Math.min(my, panY));
    }

    static String date(long ms) {
        return new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US).format(new Date(ms));
    }

    // ---------------------------------------------------------------- keys

    private void showOverlay() { overlayUntil = System.currentTimeMillis() + OVERLAY_MS; }

    private void go(int d) {
        detail.reset();
        if (items.isEmpty()) return;
        index = (index + d + items.size()) % items.size();
        zoom = 1;
        panX = panY = 0;
        rot = 0;
        if (grid != null) grid.select(index);
    }

    private void setZoom(float z) {
        zoom = Math.max(1, Math.min(8, z));
        if (zoom == 1) panX = panY = 0;
        showOverlay();
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        if (items.isEmpty()) { host.pop(); return true; }
        if (slideshow && key != Keys.LSK) { stopSlideshow(); showOverlay(); return true; }
        float step = 60;
        switch (key) {
            case Keys.LEFT: if (zoom > 1) panX += step; else go(-1); return true;
            case Keys.RIGHT: if (zoom > 1) panX -= step; else go(1); return true;
            case Keys.UP: if (zoom > 1) panY += step; else showOverlay(); return true;
            case Keys.DOWN: if (zoom > 1) panY -= step; else showOverlay(); return true;
            case Keys.POUND: setZoom(zoom * 2); return true;
            case Keys.STAR: setZoom(zoom / 2); return true;
            case Keys.DIGIT:
                if (keyCode == KeyEvent.KEYCODE_1) rot = (rot + 270) % 360;
                else if (keyCode == KeyEvent.KEYCODE_3) rot = (rot + 90) % 360;
                else if (keyCode == KeyEvent.KEYCODE_5) setZoom(1);
                else if (keyCode == KeyEvent.KEYCODE_2) setZoom(zoom * 2);
                else if (keyCode == KeyEvent.KEYCODE_8) setZoom(zoom / 2);
                return true;
            case Keys.SELECT:
                if (System.currentTimeMillis() < overlayUntil) overlayUntil = 0;
                else showOverlay();
                return true;
            case Keys.LSK: showOverlay(); options(host, items, index, this, grid); return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }

    // ---------------------------------------------------------------- slideshow

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!slideshow) return;
            go(1);
            host.invalidate();
            host.postDelayed(this, SLIDE_MS);
        }
    };

    private void startSlideshow() {
        slideshow = true;
        overlayUntil = 0;
        host.removeCallbacks(tick);
        host.postDelayed(tick, SLIDE_MS);
    }

    private void stopSlideshow() {
        slideshow = false;
        host.removeCallbacks(tick);
    }

    // ---------------------------------------------------------------- options (viewer and grid)

    /** Options for item {@code i}: from the viewer ({@code viewer} set) or the grid. */
    static void options(final ScreenView host, final List<Gallery.Item> items, final int i, final PhotoScreen viewer,
                        final GalleryGridScreen grid) {
        if (items.isEmpty()) return;
        final Gallery.Item it = items.get(i);
        final java.util.List<String> names = new java.util.ArrayList<>();
        final java.util.List<Runnable> acts = new java.util.ArrayList<>();
        if (viewer == null) {
            names.add(I18n.t("open"));
            acts.add(new Runnable() { @Override public void run() { open(host, items, i, grid); } });
        }
        if (!it.video) {
            names.add(I18n.t("gallery_slideshow"));
            acts.add(new Runnable() {
                @Override public void run() {
                    if (viewer != null) viewer.startSlideshow();
                    else {
                        PhotoScreen ps = new PhotoScreen(host, items, i, grid);
                        host.push(ps);
                        ps.startSlideshow();
                    }
                }
            });
        }
        if (viewer != null) {
            names.add(I18n.t("gallery_rotate"));
            acts.add(new Runnable() { @Override public void run() { viewer.rot = (viewer.rot + 90) % 360; } });
            names.add(viewer.zoom > 1 ? I18n.t("gallery_zoom_reset") : I18n.t("gallery_zoom"));
            acts.add(new Runnable() { @Override public void run() { viewer.setZoom(viewer.zoom > 1 ? 1 : 2); } });
        }
        if (!it.video) {
            names.add(I18n.t("wall_use"));
            acts.add(new Runnable() {
                @Override public void run() {
                    boolean ok = Wallpaper.setPhoto(host.getContext(), Gallery.picture(it), host.getWidth(), host.getHeight());
                    host.toast(I18n.t(ok ? "wall_set" : "save_failed"));
                }
            });
        }
        names.add(I18n.t("gallery_details"));
        acts.add(new Runnable() { @Override public void run() { details(host, it); } });
        names.add(I18n.t("gallery_send_bt"));
        acts.add(new Runnable() {
            @Override public void run() {
                host.startSafe(new Intent(Intent.ACTION_SEND).setType(it.video ? "video/*" : "image/*")
                        .putExtra(Intent.EXTRA_STREAM, Uri.fromFile(new File(it.path))).setPackage("com.android.bluetooth"));
            }
        });
        names.add(I18n.t("files_delete"));
        acts.add(new Runnable() {
            @Override public void run() {
                host.showPopup(new Popup(new String[]{I18n.t("gallery_delete_q"), I18n.t("cancel")}, new Popup.OnPick() {
                    @Override public void onPick(int k) {
                        if (k != 0) return;
                        if (!Gallery.delete(host.getContext(), it)) { host.toast(I18n.t("save_failed")); return; }
                        items.remove(it);
                        host.toast(I18n.t("gallery_deleted"));
                        if (items.isEmpty()) { if (viewer != null) host.pop(); return; }
                        if (viewer != null) {
                            viewer.index = Math.min(viewer.index, items.size() - 1);
                            viewer.zoom = 1;
                            viewer.rot = 0;
                        }
                        if (grid != null) grid.select(Math.min(i, items.size() - 1));
                    }
                }));
            }
        });
        host.showPopup(new Popup(names.toArray(new String[0]), new Popup.OnPick() {
            @Override public void onPick(int k) { acts.get(k).run(); }
        }));
    }

    private static void details(ScreenView host, Gallery.Item it) {
        String res = it.width > 0 ? it.width + "×" + it.height : "";
        if (res.isEmpty()) {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(it.path, o);
            if (o.outWidth > 0) res = o.outWidth + "×" + o.outHeight;
        }
        File f = new File(it.path);
        String[] lines = {it.name(), date(it.date), res + (res.isEmpty() ? "" : " · ") + Gallery.size(f.length()),
                f.getParent()};
        host.showPopup(new Popup(lines, new Popup.OnPick() { @Override public void onPick(int k) { } }));
    }
}

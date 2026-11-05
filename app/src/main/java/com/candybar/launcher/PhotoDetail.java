package com.candybar.launcher;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.Log;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Full-resolution detail for the photo viewer. The viewer draws a screen-sized copy (~640 px); once a zoom makes
 * that copy's pixels bigger than the screen's, the visible part of the original file is decoded at the resolution
 * it needs (BitmapRegionDecoder, JPEG/PNG) and drawn over it. Decoding runs in the background; a tile covers a
 * margin around the screen so short pans don't need a new one.
 */
final class PhotoDetail {
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Matrix orig = new Matrix(), inv = new Matrix(), tm = new Matrix();
    private final RectF rf = new RectF();

    // the decoder for the current file (opened in the background)
    private String decPath;
    private BitmapRegionDecoder decoder;
    private int origW, origH;

    // the last decoded tile: region of the original, its sample size, the file it belongs to
    private Bitmap tile;
    private final Rect tileRegion = new Rect();
    private int tileSample;
    private String tilePath;
    private boolean busy;

    /**
     * Draws the detail for {@code it} if the zoom needs it.
     * @param base    the screen copy the viewer drew (already turned to the photo's orientation)
     * @param toScreen the viewer's matrix from {@code base} pixels to the screen
     * @param scale   how many screen pixels one base pixel covers
     */
    void draw(Canvas c, Rect screen, Gallery.Item it, Bitmap base, Matrix toScreen, float scale, final Runnable redraw) {
        if (scale <= 1.15f || it.video) return;   // the screen copy is sharp enough
        if (!it.path.equals(decPath)) { open(it.path, redraw); return; }
        if (decoder == null || origW <= 0) return;

        // original pixels -> photo orientation -> base pixels -> screen
        int deg = ((it.orientation % 360) + 360) % 360;
        orig.reset();
        orig.postRotate(deg);
        if (deg == 90) orig.postTranslate(origH, 0);
        else if (deg == 180) orig.postTranslate(origW, origH);
        else if (deg == 270) orig.postTranslate(0, origW);
        float rotW = deg % 180 == 0 ? origW : origH;
        float f = base.getWidth() / rotW;
        orig.postScale(f, f);
        orig.postConcat(toScreen);

        // the visible part of the original, and the detail it needs
        if (!orig.invert(inv)) return;
        rf.set(screen);
        inv.mapRect(rf);
        Rect need = new Rect((int) Math.floor(rf.left), (int) Math.floor(rf.top), (int) Math.ceil(rf.right), (int) Math.ceil(rf.bottom));
        if (!need.intersect(0, 0, origW, origH)) return;
        float origToScreen = scale * f;
        int sample = 1;
        while (origToScreen * sample * 2 <= 1.0f) sample *= 2;

        boolean fits = tile != null && it.path.equals(tilePath) && tileSample == sample && tileRegion.contains(need);
        if (tile != null && it.path.equals(tilePath) && tileSample >= sample) {
            tm.setScale(tileSample, tileSample);
            tm.postTranslate(tileRegion.left, tileRegion.top);
            tm.postConcat(orig);
            c.drawBitmap(tile, tm, p);
        }
        if (!fits && !busy) request(it.path, need, sample, redraw);
    }

    /** Forget the file (another photo, viewer closed). */
    void reset() {
        decPath = null;
        tilePath = null;
        tile = null;
        final BitmapRegionDecoder d = decoder;
        decoder = null;
        if (d != null) worker.execute(new Runnable() { @Override public void run() { d.recycle(); } });
    }

    private void open(final String path, final Runnable redraw) {
        reset();
        decPath = path;
        busy = true;
        worker.execute(new Runnable() {
            @Override public void run() {
                BitmapRegionDecoder d = null;
                try {
                    d = BitmapRegionDecoder.newInstance(path, false);   // JPEG and PNG only
                } catch (Exception e) {
                    Log.i("CANDYBAR", "no region decoder for " + path + ": " + e);
                }
                final BitmapRegionDecoder dd = d;
                UI.post(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        if (!path.equals(decPath)) { if (dd != null) dd.recycle(); return; }
                        decoder = dd;
                        origW = dd == null ? 0 : dd.getWidth();
                        origH = dd == null ? 0 : dd.getHeight();
                        redraw.run();
                    }
                });
            }
        });
    }

    private void request(final String path, Rect need, final int sample, final Runnable redraw) {
        // a margin of half a screen on every side, so short pans stay inside the tile
        final Rect r = new Rect(need);
        r.inset(-need.width() / 2, -need.height() / 2);
        r.intersect(0, 0, origW, origH);
        final BitmapRegionDecoder d = decoder;
        busy = true;
        worker.execute(new Runnable() {
            @Override public void run() {
                Bitmap b = null;
                try {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inSampleSize = sample;
                    o.inPreferredConfig = Bitmap.Config.RGB_565;
                    if (!d.isRecycled()) b = d.decodeRegion(r, o);
                    if (b != null) Log.i("CANDYBAR", "detail tile " + r.toShortString() + " /" + sample + " -> " + b.getWidth() + "x" + b.getHeight());
                } catch (Throwable t) {
                    Log.w("CANDYBAR", "region decode", t);
                }
                final Bitmap bb = b;
                UI.post(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        if (bb == null || !path.equals(decPath)) return;
                        tile = bb;
                        tileRegion.set(r);
                        tileSample = sample;
                        tilePath = path;
                        redraw.run();
                    }
                });
            }
        });
    }

    private static final android.os.Handler UI = new android.os.Handler(android.os.Looper.getMainLooper());
}

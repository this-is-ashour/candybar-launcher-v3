package com.candybar.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;

/** Theme effects: a picture of the old screen moves or fades away over the new one (S60 3rd Edition FP2 did this). */
final class Motion {
    static final String OFF = "off", SLIDE = "slide", FADE = "fade", ZOOM = "zoom";
    static final String[] ALL = {SLIDE, FADE, ZOOM, OFF};
    private static final long MS = 220;

    interface Scene { void draw(Canvas c); }

    private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF r = new RectF();
    private Bitmap old;
    private String effect;
    private int dir;
    /** 0: nothing to show; -1: waits for the first frame. */
    private long start;

    static String current(Context c) { return Ui.get(c, Ui.PREF_EFFECT, SLIDE); }

    static boolean on(Context c) { return !OFF.equals(current(c)); }

    /** 0..1, eased, for an animation that began at {@code since} (uptime) and lasts {@code ms}. */
    static float at(long since, long ms) {
        float t = (SystemClock.uptimeMillis() - since) / (float) ms;
        float left = 1 - Math.max(0, Math.min(1, t));
        return 1 - left * left * left;   // fast at first, then easing in
    }

    /**
     * Call before the screen changes: keeps a picture of it. Several changes in one key press (a list and the item on
     * top of it) count as one.
     *
     * @param dir 1 = a screen opens, -1 = it closes
     */
    void begin(Context ctx, int w, int h, int dir, Scene scene) {
        effect = current(ctx);
        if (OFF.equals(effect) || w <= 0 || h <= 0 || start == -1) return;
        if (old == null || old.getWidth() != w || old.getHeight() != h) old = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        scene.draw(new Canvas(old));
        this.dir = dir;
        start = -1;
    }

    void cancel() { start = 0; }

    /** Draws the new screen, with what is left of the old one. @return true while another frame is needed */
    boolean draw(Canvas c, int w, int h, Scene scene) {
        if (start == 0) { scene.draw(c); return false; }
        if (start == -1) start = SystemClock.uptimeMillis();
        float t = at(start, MS);
        if (t >= 1) {
            start = 0;
            scene.draw(c);
            return false;
        }
        p.setAlpha(255);
        if (SLIDE.equals(effect)) {
            int way = I18n.rtl() ? -dir : dir;
            float x = way * w * (1 - t);
            c.save();
            c.translate(x, 0);
            scene.draw(c);
            c.restore();
            c.drawBitmap(old, x - way * w, 0, p);
            return true;
        }
        scene.draw(c);
        p.setAlpha(Math.round(255 * (1 - t)));
        float k = !ZOOM.equals(effect) ? 0 : dir > 0 ? 0.25f * t : -0.35f * t;   // the old screen comes closer, or sinks back
        r.set(-w * k, -h * k, w + w * k, h + h * k);
        c.drawBitmap(old, null, r, p);
        return true;
    }
}

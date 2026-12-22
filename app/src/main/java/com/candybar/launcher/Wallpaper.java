package com.candybar.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;

import java.io.File;
import java.io.FileOutputStream;

/**
 * The standby wallpaper: the theme's own, one of the patterns below (drawn in the theme's colours, so they change
 * with it), or a photo from the gallery (Options > Use as wallpaper), kept as a copy cropped to the screen.
 */
public final class Wallpaper {
    static final String PREF = "wallpaper", THEME = "theme", PHOTO = "photo";
    /** Choices of the settings page; {@link #PHOTO} is listed after them. */
    static final String[] ALL = {THEME, "waves", "rays", "bubbles", "horizon", "plain"};

    private static Bitmap photo;
    private static boolean photoTried;
    private static final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), bp = new Paint(Paint.FILTER_BITMAP_FLAG);
    private static final Path path = new Path();

    private Wallpaper() { }

    static String current(Context c) {
        String w = Ui.get(c, PREF, THEME);
        return PHOTO.equals(w) && photo(c) == null ? THEME : w;
    }

    static boolean isPhoto(Context c) { return PHOTO.equals(current(c)); }

    static void set(Context c, String id) { Ui.set(c, PREF, id); }

    static String name(String id) { return I18n.t("wall_" + id); }

    private static File file(Context c) { return new File(c.getFilesDir(), "wallpaper.jpg"); }

    private static Bitmap photo(Context c) {
        if (photo == null && !photoTried) {
            photoTried = true;
            File f = file(c);
            if (f.exists()) photo = BitmapFactory.decodeFile(f.getPath());
        }
        return photo;
    }

    /** Crops the picture to w x h, saves it and makes it the wallpaper. */
    static boolean setPhoto(Context c, Bitmap src, int w, int h) {
        if (src == null || w <= 0 || h <= 0) return false;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        cover(new Canvas(b), src, new Rect(0, 0, w, h));
        try (FileOutputStream out = new FileOutputStream(file(c))) {
            if (!b.compress(Bitmap.CompressFormat.JPEG, 92, out)) return false;
        } catch (java.io.IOException e) {
            return false;
        }
        photo = b;
        photoTried = true;
        set(c, PHOTO);
        return true;
    }

    /** The part of a centred, screen-filling picture that falls in r (r keeps its place on the display). */
    private static void cover(Canvas c, Bitmap b, Rect r) {
        float s = Math.max(r.width() / (float) b.getWidth(), r.height() / (float) b.getHeight());
        int sw = Math.round(r.width() / s), sh = Math.round(r.height() / s);
        int sx = (b.getWidth() - sw) / 2, sy = (b.getHeight() - sh) / 2;
        c.drawBitmap(b, new Rect(sx, sy, sx + sw, sy + sh), r, bp);
    }

    /**
     * Draws the user's choice into r; false when it's the theme's own wallpaper, which the shell then draws.
     *
     * @param g gradient of the theme's wallpaper, top to bottom (at least two colours)
     */
    static boolean draw(Context ctx, Canvas c, Rect r, int[] g) {
        String id = current(ctx);
        if (THEME.equals(id)) return false;
        if (PHOTO.equals(id)) {
            cover(c, photo(ctx), r);
            return true;
        }
        c.save();
        c.clipRect(r);
        int top = g[0], mid = g[g.length / 2], low = g[g.length - 1];
        boolean dark = Colors.luma(mid) < 0.62f;
        int ink = dark ? 0xFFFFFF : 0x000000;
        float w = r.width(), h = r.height(), l = r.left, t = r.top;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, t, 0, r.bottom, top, mid, Shader.TileMode.CLAMP));
        c.drawRect(r, p);
        p.setShader(null);
        if ("waves".equals(id)) {
            for (int i = 0; i < 4; i++) {
                float y = t + h * (0.42f + i * 0.14f), a = h * (0.13f - i * 0.015f);
                path.reset();
                path.moveTo(l, y);
                path.cubicTo(l + w * 0.3f, y - a, l + w * 0.6f, y + a, r.right, y - a * 0.4f);
                path.lineTo(r.right, r.bottom);
                path.lineTo(l, r.bottom);
                path.close();
                p.setColor(Colors.alpha(i == 3 ? low : ink, i == 3 ? 0x70 : 0x1C));
                c.drawPath(path, p);
            }
        } else if ("rays".equals(id)) {
            float cx = l + w * 0.5f, cy = r.bottom + h * 0.08f, len = h * 1.4f;
            for (int i = 0; i < 9; i++) {
                double a0 = Math.PI + i * Math.PI / 9 + 0.06, a1 = a0 + Math.PI / 18;
                path.reset();
                path.moveTo(cx, cy);
                path.lineTo(cx + (float) Math.cos(a0) * len, cy + (float) Math.sin(a0) * len);
                path.lineTo(cx + (float) Math.cos(a1) * len, cy + (float) Math.sin(a1) * len);
                path.close();
                p.setColor(Colors.alpha(ink, 0x18));
                c.drawPath(path, p);
            }
            p.setColor(0xFF000000);
            p.setShader(new RadialGradient(cx, cy, h * 0.6f, Colors.alpha(low, 0xB0), Colors.alpha(low, 0), Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, h * 0.6f, p);
            p.setShader(null);
        } else if ("bubbles".equals(id)) {
            float[][] b = {{.15f, .3f, .16f}, {.82f, .2f, .22f}, {.5f, .55f, .1f}, {.25f, .8f, .26f}, {.75f, .78f, .15f}, {.95f, .5f, .08f}, {.42f, .15f, .06f}};
            for (float[] q : b) {
                float x = l + w * q[0], y = t + h * q[1], rad = w * q[2];
                p.setColor(Colors.alpha(ink, 0x16));
                c.drawCircle(x, y, rad, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.2f);
                p.setColor(Colors.alpha(ink, 0x38));
                c.drawCircle(x, y, rad, p);
                p.setStyle(Paint.Style.FILL);
            }
        } else if ("horizon".equals(id)) {
            float y = t + h * 0.66f;
            p.setColor(0xFF000000);
            p.setShader(new RadialGradient(l + w / 2, y, w * 0.6f, Colors.alpha(dark ? 0xFFFFFF : low, 0x90), Colors.alpha(dark ? 0xFFFFFF : low, 0),
                    Shader.TileMode.CLAMP));
            c.drawRect(l, t, r.right, y, p);
            p.setShader(new LinearGradient(0, y, 0, r.bottom, Colors.mix(top, 0xFF000000, dark ? 0.35f : 0.05f), top, Shader.TileMode.CLAMP));
            c.drawRect(l, y, r.right, r.bottom, p);
            p.setShader(null);
            p.setColor(Colors.alpha(ink, 0x70));
            c.drawRect(l, y, r.right, y + 1, p);
            p.setStrokeWidth(1);
            p.setColor(Colors.alpha(ink, 0x20));
            for (int i = -6; i <= 6; i++) c.drawLine(l + w / 2 + i * 14, y, l + w / 2 + i * 60, r.bottom, p);
            for (float d = 6; d < r.bottom - y; d *= 1.7f) c.drawLine(l, y + d, r.right, y + d, p);
        }
        c.restore();
        return true;
    }
}

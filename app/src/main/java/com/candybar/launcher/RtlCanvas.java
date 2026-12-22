package com.candybar.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.Layout;

/**
 * Right-to-left layout for Arabic. Screens draw as if the display were left-to-right; this canvas mirrors the layout
 * around a vertical axis and turns text and bitmaps back the right way round inside their mirrored boxes. So the icon
 * column moves to the right, labels become right-aligned and grids start at the top right, which is how Symbian
 * mirrors its status and main panes. The softkey row is not drawn through it: Nokia kept Options left, Back right.
 */
public final class RtlCanvas extends Canvas {
    private Canvas c;

    /** Start mirroring around x = axis; call {@link #end} afterwards. */
    public RtlCanvas begin(Canvas real, float axis) {
        c = real;
        c.save();
        c.scale(-1, 1, axis, 0);
        return this;
    }

    public void end() { c.restore(); }

    /** For drawings that must keep their direction (play triangles, clock faces): turn back around their centre x. */
    public static void keep(Canvas c, float cx) {
        c.save();
        if (!(c instanceof RtlCanvas)) return;
        c.translate(cx, 0);   // scale(sx, sy, px, py) is final in Canvas and can't be passed on
        c.scale(-1, 1);
        c.translate(-cx, 0);
    }

    /** Draws a text layout with its top left corner at x, y. */
    public static void layout(Canvas c, Layout l, float x, float y) {
        Canvas to = c instanceof RtlCanvas ? ((RtlCanvas) c).c : c;
        keep(c, x + l.getWidth() / 2f);
        to.translate(x, y);
        l.draw(to);
        c.restore();
    }

    private void flip(float cx) {
        c.save();
        c.scale(-1, 1, cx, 0);
    }

    // ---------------------------------------------------------------- turned back

    @Override public void drawText(String s, float x, float y, Paint p) {
        float w = p.measureText(s);
        Paint.Align a = p.getTextAlign();
        flip(a == Paint.Align.CENTER ? x : a == Paint.Align.RIGHT ? x - w / 2f : x + w / 2f);
        c.drawText(s, x, y, p);
        c.restore();
    }

    @Override public void drawText(CharSequence s, int start, int end, float x, float y, Paint p) {
        drawText(s.subSequence(start, end).toString(), x, y, p);
    }

    @Override public void drawBitmap(Bitmap b, float x, float y, Paint p) {
        flip(x + b.getWidth() / 2f);
        c.drawBitmap(b, x, y, p);
        c.restore();
    }

    @Override public void drawBitmap(Bitmap b, Rect src, RectF dst, Paint p) {
        flip(dst.centerX());
        c.drawBitmap(b, src, dst, p);
        c.restore();
    }

    @Override public void drawBitmap(Bitmap b, Rect src, Rect dst, Paint p) {
        flip(dst.exactCenterX());
        c.drawBitmap(b, src, dst, p);
        c.restore();
    }

    // ---------------------------------------------------------------- passed on

    @Override public void drawBitmap(Bitmap b, Matrix m, Paint p) { c.drawBitmap(b, m, p); }
    @Override public boolean isHardwareAccelerated() { return c != null && c.isHardwareAccelerated(); }
    @Override public int getWidth() { return c.getWidth(); }
    @Override public int getHeight() { return c.getHeight(); }
    @Override public int save() { return c.save(); }
    @Override public void restore() { c.restore(); }
    @Override public int getSaveCount() { return c.getSaveCount(); }
    @Override public void restoreToCount(int n) { c.restoreToCount(n); }
    @Override public void translate(float x, float y) { c.translate(x, y); }
    @Override public void scale(float x, float y) { c.scale(x, y); }
    @Override public void rotate(float d) { c.rotate(d); }
    @Override public void concat(Matrix m) { c.concat(m); }
    @Override public boolean clipRect(RectF r) { return c.clipRect(r); }
    @Override public boolean clipRect(Rect r) { return c.clipRect(r); }
    @Override public boolean clipRect(float l, float t, float r, float b) { return c.clipRect(l, t, r, b); }
    @Override public boolean clipRect(int l, int t, int r, int b) { return c.clipRect(l, t, r, b); }
    @Override public boolean clipPath(Path p) { return c.clipPath(p); }
    @Override public boolean getClipBounds(Rect r) { return c.getClipBounds(r); }
    @Override public void drawColor(int color) { c.drawColor(color); }
    @Override public void drawPaint(Paint p) { c.drawPaint(p); }
    @Override public void drawPoint(float x, float y, Paint p) { c.drawPoint(x, y, p); }
    @Override public void drawLine(float x0, float y0, float x1, float y1, Paint p) { c.drawLine(x0, y0, x1, y1, p); }
    @Override public void drawRect(float l, float t, float r, float b, Paint p) { c.drawRect(l, t, r, b, p); }
    @Override public void drawRect(Rect r, Paint p) { c.drawRect(r, p); }
    @Override public void drawRect(RectF r, Paint p) { c.drawRect(r, p); }
    @Override public void drawRoundRect(RectF r, float rx, float ry, Paint p) { c.drawRoundRect(r, rx, ry, p); }
    @Override public void drawCircle(float x, float y, float r, Paint p) { c.drawCircle(x, y, r, p); }
    @Override public void drawOval(RectF r, Paint p) { c.drawOval(r, p); }
    @Override public void drawArc(RectF r, float s, float w, boolean center, Paint p) { c.drawArc(r, s, w, center, p); }
    @Override public void drawPath(Path path, Paint p) { c.drawPath(path, p); }
}

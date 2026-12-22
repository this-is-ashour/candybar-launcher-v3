package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.List;
import java.util.Locale;

/** Music library rows (shell colours): note icon / playing marker, title, artist, duration. */
final class MusicDraw {
    static final int ROW = 34;
    private final TextPaint tp = new TextPaint(Fonts.TEXT);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();

    static int rows(Rect a) { return Math.max(1, a.height() / ROW); }

    static String time(long ms) {
        long s = Math.max(0, ms) / 1000;
        return s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
                : String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    void drawList(Shell sh, Canvas c, Rect full, Rect a, List<MusicScreen.Row> rows, int selected, int first) {
        sh.drawListBackground(c, full, a);
        Shell.BubbleStyle st = sh.bubbleStyle();
        int n = Math.min(rows.size() - first, rows(a));
        for (int k = 0; k < n; k++) {
            int i = first + k;
            MusicScreen.Row r = rows.get(i);
            float t = a.top + k * ROW;
            boolean sel = i == selected;
            if (sel) {
                rf.set(a.left + 2, t + 1, a.right - 2, t + ROW - 1);
                sh.drawListHighlight(c, rf);
            } else if (k > 0) {
                p.setColor(sh.listSubText(false) & 0x30FFFFFF);
                c.drawRect(a.left + 8, t, a.right - 8, t + 1, p);
            }
            int ic = r.playing ? (sel ? sh.listText(true) : st.focus) : (sh.listSubText(sel) & 0xB0FFFFFF);
            if (r.playing) playIcon(c, a.left + 13, t + ROW / 2f, ic);
            else note(c, a.left + 13, t + ROW / 2f, ic);
            float x = a.left + 26, right = a.right - 6;
            float rw = 0;
            if (r.right != null) {
                tp.setTypeface(Fonts.NORMAL);
                tp.setTextSize(10);
                tp.setColor(sh.listSubText(sel));
                rw = tp.measureText(r.right) + 6;
                c.drawText(r.right, right - rw + 6, t + 15, tp);
            }
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(13);
            tp.setColor(r.playing && !sel ? st.focus : sh.listText(sel));
            boolean two = r.sub != null && !r.sub.isEmpty();
            c.drawText(TextUtils.ellipsize(r.title, tp, right - x - rw, TextUtils.TruncateAt.END).toString(), x, two ? t + 15 : t + 22, tp);
            if (two) {
                tp.setTypeface(Fonts.NORMAL);
                tp.setTextSize(11);
                tp.setColor(sh.listSubText(sel));
                c.drawText(TextUtils.ellipsize(r.sub, tp, right - x, TextUtils.TruncateAt.END).toString(), x, t + 29, tp);
            }
        }
    }

    private void note(Canvas c, float cx, float cy, int col) {
        p.setColor(col);
        c.drawCircle(cx - 2, cy + 4, 3, p);
        c.drawRect(cx, cy - 7, cx + 1.4f, cy + 4, p);
        c.drawRect(cx, cy - 7, cx + 5, cy - 5, p);
    }

    private void playIcon(Canvas c, float cx, float cy, int col) {
        p.setColor(col);
        Path path = new Path();
        path.moveTo(cx - 4, cy - 6);
        path.lineTo(cx + 6, cy);
        path.lineTo(cx - 4, cy + 6);
        path.close();
        RtlCanvas.keep(c, cx);
        c.drawPath(path, p);
        c.restore();
    }
}

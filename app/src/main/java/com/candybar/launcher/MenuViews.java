package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.List;

/**
 * Menu views of the Nokia interfaces: S60 3rd Edition FP2 had Grid, List, Horseshoe and V-shaped; the two extra grids
 * are the 3 x 3 of Series 40 and a dense 4 x 4. Colours, highlight and icons come from the shell.
 */
final class MenuViews {
    static final String GRID = "grid", BIG = "big", SMALL = "small", LIST = "list", HORSESHOE = "horseshoe", V = "vshape";
    static final String[] ALL = {GRID, LIST, HORSESHOE, V, BIG, SMALL};

    private static final TextPaint tp = new TextPaint(Fonts.TEXT);
    private static final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF rf = new RectF();
    private static final int LIST_ROW = 35;
    /** Neighbours drawn on each side of the selected icon in the two wheel views. */
    private static final int SIDE = 4;

    private MenuViews() { }

    /** Each interface remembers its own view: they start from different menus. */
    static String current(Shell sh) { return Ui.get(sh.ctx, Ui.PREF_MENU + "_" + sh.id(), GRID); }

    static void set(Shell sh, String view) { Ui.set(sh.ctx, Ui.PREF_MENU + "_" + sh.id(), view); }

    static boolean wheel(String view) { return HORSESHOE.equals(view) || V.equals(view); }

    static int columns(Shell sh, String view) {
        return BIG.equals(view) ? 3 : SMALL.equals(view) ? 4 : GRID.equals(view) ? sh.gridColumns() : 1;
    }

    static int rows(Shell sh, String view, Rect a) {
        return BIG.equals(view) ? 3 : SMALL.equals(view) ? 4 : LIST.equals(view) ? a.height() / LIST_ROW : sh.gridRows(a);
    }

    /** @param pos selected index of the wheel views, fractional while it turns */
    static void draw(Shell sh, Canvas c, Rect a, List<AppEntry> apps, int selected, int firstRow, String view, float pos, String folder) {
        if (GRID.equals(view)) { sh.drawMenu(c, a, apps, selected, firstRow, folder); return; }
        if (LIST.equals(view)) list(sh, c, a, apps, selected, firstRow);
        else if (wheel(view)) wheel(sh, c, a, apps, selected, pos, V.equals(view));
        else grid(sh, c, a, apps, selected, firstRow, columns(sh, view), rows(sh, view, a));
    }

    static void grid(Shell sh, Canvas c, Rect a, List<AppEntry> apps, int selected, int firstRow, int cols, int rows) {
        sh.drawListBackground(c, a, a);
        int total = (apps.size() + cols - 1) / cols;
        boolean scroll = total > rows;
        float cw = (a.width() - (scroll ? 6 : 0)) / (float) cols, ch = a.height() / (float) rows;
        float icon = Math.min(cw - 14, ch - 22);
        for (int i = firstRow * cols; i < Math.min(apps.size(), (firstRow + rows) * cols); i++) {
            float l = a.left + (i % cols) * cw, t = a.top + (i / cols - firstRow) * ch;
            boolean sel = i == selected;
            if (sel) {
                rf.set(l + 2, t + 2, l + cw - 2, t + ch - 2);
                sh.drawListHighlight(c, rf);
            }
            sh.drawMenuIcon(c, apps.get(i), l + (cw - icon) / 2f, t + (ch - 17 - icon) / 2f + 2, icon);
            tp.setTypeface(sel ? Fonts.BOLD : Fonts.NORMAL);
            tp.setTextSize(cols > 3 ? 10 : 11);
            tp.setColor(sh.listText(sel));
            centered(c, apps.get(i).label, l + cw / 2f, t + ch - 7, cw - 5);
        }
        if (scroll) scrollbar(c, a.right - 5, a.top + 3, a.bottom - 3, rows, total, firstRow, sh.scrollColor());
    }

    private static void list(Shell sh, Canvas c, Rect a, List<AppEntry> apps, int selected, int first) {
        sh.drawListBackground(c, a, a);
        int rows = a.height() / LIST_ROW;
        boolean scroll = apps.size() > rows;
        float right = a.right - (scroll ? 8 : 0), h = a.height() / (float) rows;
        for (int i = first; i < Math.min(apps.size(), first + rows); i++) {
            float t = a.top + (i - first) * h;
            boolean sel = i == selected;
            if (sel) {
                rf.set(a.left + 2, t + 1, right - 2, t + h - 1);
                sh.drawListHighlight(c, rf);
            }
            sh.drawMenuIcon(c, apps.get(i), a.left + 8, t + (h - 28) / 2f, 28);
            tp.setTypeface(sel ? Fonts.BOLD : Fonts.NORMAL);
            tp.setTextSize(15);
            tp.setColor(sh.listText(sel));
            c.drawText(fit(apps.get(i).label, right - a.left - 54), a.left + 46, t + h / 2f + 5, tp);
        }
        if (scroll) scrollbar(c, a.right - 5, a.top + 3, a.bottom - 3, rows, apps.size(), first, sh.scrollColor());
    }

    /** Horseshoe (a ring open at the top) or V: the selected icon is the big one at the bottom, the others turn past it. */
    private static void wheel(Shell sh, Canvas c, Rect a, List<AppEntry> apps, int selected, float pos, boolean v) {
        sh.drawListBackground(c, a, a);
        int n = apps.size(), near = Math.round(pos);
        if (n == 0) return;
        int side = Math.min(SIDE, (n - 1) / 2);
        // the far ones first, so that nearer ones cover them
        for (int d = side + 1; d >= 0; d--) {
            for (int s = d == 0 ? 1 : -1; s <= 1; s += 2) {
                float k = near + d * s - pos, ak = Math.abs(k);
                if (ak > side + 0.5f && d > 0) continue;
                float x, y, size = Math.max(24, 52 - Math.min(ak, 1) * 16 - Math.max(0, ak - 1) * 4);
                if (v) {
                    float up = Math.min(ak, 1) * 1.3f + Math.max(0, ak - 1);   // room for the big one
                    x = a.centerX() + k * 24;
                    y = a.top + a.height() * 0.72f - up * a.height() * 0.142f;
                } else {
                    double ang = Math.toRadians(90 - k * 35);
                    x = a.centerX() + (float) Math.cos(ang) * a.width() * 0.385f;
                    y = a.top + a.height() * 0.47f + (float) Math.sin(ang) * a.height() * 0.345f;
                }
                if (d == 0) {
                    rf.set(x - 31, y - 31, x + 31, y + 31);
                    sh.drawListHighlight(c, rf);
                }
                sh.drawMenuIcon(c, apps.get(((near + d * s) % n + n) % n), x - size / 2f, y - size / 2f, size);
            }
        }
        float ty = v ? a.bottom - 13 : a.top + a.height() * 0.45f;
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(15);
        tp.setColor(sh.listText(false));
        centered(c, apps.get(selected).label, a.centerX(), ty, v ? a.width() - 60 : a.width() * 0.52f);
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(11);
        tp.setColor(sh.listSubText(false));
        String count = (selected + 1) + "/" + n;
        if (v) c.drawText(count, a.right - 6 - tp.measureText(count), ty, tp);
        else centered(c, count, a.centerX(), ty + 16, 80);
    }

    private static String fit(String s, float w) { return TextUtils.ellipsize(s, tp, w, TextUtils.TruncateAt.END).toString(); }

    private static void centered(Canvas c, String s, float cx, float y, float w) {
        String t = fit(s, w);
        c.drawText(t, cx - tp.measureText(t) / 2f, y, tp);
    }

    static void scrollbar(Canvas c, float x, float top, float bottom, int visible, int total, int first, int color) {
        p.setColor(Colors.alpha(color, 0x40));
        rf.set(x, top, x + 4, bottom);
        c.drawRoundRect(rf, 2, 2, p);
        float th = (bottom - top) * visible / total, ty = top + (bottom - top - th) * first / Math.max(1, total - visible);
        p.setColor(color);
        rf.set(x, ty, x + 4, ty + th);
        c.drawRoundRect(rf, 2, 2, p);
    }
}

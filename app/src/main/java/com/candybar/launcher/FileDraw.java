package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;

import java.io.File;
import java.util.List;
import java.util.Locale;

/** File manager drawing (shell colours): type icons, name, size/date or item count, path line. */
final class FileDraw {
    static final int ROW = 34, TAB_H = 19, PATH_H = 33;
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Path path = new Path();

    static int rows(Rect a) { return Math.max(1, (a.height() - PATH_H) / ROW); }

    void drawList(Shell sh, Canvas c, Rect full, Rect a, File volume, boolean onSd, boolean hasSd, File dir, List<File> files,
                  int selected, int first, boolean clip) {
        sh.drawListBackground(c, full, a);
        // volume tabs: "Telefon | SD kart"; the inactive one carries a small arrow toward its key (left / right)
        Shell.BubbleStyle st = sh.bubbleStyle();
        float tabT = a.top + 2, tabB = a.top + TAB_H, mid = a.left + a.width() / 2f;
        for (int t = 0; t < (hasSd ? 2 : 1); t++) {
            boolean sdTab = t == 1, active = sdTab == onSd;
            float l = hasSd ? (sdTab ? mid + 1 : a.left + 4) : a.left + 4, r = hasSd ? (sdTab ? a.right - 4 : mid - 1) : a.right - 4;
            rf.set(l, tabT, r, tabB);
            if (active) {
                p.setColor(st.focus);
                c.drawRoundRect(rf, 5, 5, p);
            } else {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1f);
                p.setColor(sh.listSubText(false) & 0x70FFFFFF);
                c.drawRoundRect(rf, 5, 5, p);
                p.setStyle(Paint.Style.FILL);
            }
            String label = I18n.t(sdTab ? "files_sd" : "files_phone");
            tp.setTypeface(active ? Fonts.BOLD : Fonts.NORMAL);
            tp.setTextSize(11);
            tp.setColor(active ? Shell.onColor(st.focus) : sh.listSubText(false));
            c.drawText(label, (l + r) / 2f - tp.measureText(label) / 2f, tabB - 5, tp);
            if (!active) {   // arrow on the outer edge: press that direction to get here
                float cy = (tabT + tabB) / 2f, x = sdTab ? r - 8 : l + 8, d = sdTab ? 1 : -1;
                path.reset();
                path.moveTo(x + 3 * d, cy);
                path.lineTo(x - 2 * d, cy - 4);
                path.lineTo(x - 2 * d, cy + 4);
                path.close();
                p.setColor(sh.listSubText(false));
                c.drawPath(path, p);
            }
        }
        // path within the volume, item count
        String root = volume.getAbsolutePath();
        String rel = dir.getAbsolutePath().startsWith(root) ? "/" + dir.getAbsolutePath().substring(root.length()) : dir.getAbsolutePath();
        rel = rel.replace("//", "/");
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(10);
        tp.setColor(sh.listSubText(false));
        String right = files.size() + " " + I18n.t("files_items") + (clip ? " · " + I18n.t("files_clip") : "");
        float rw = tp.measureText(right);
        c.drawText(TextUtils.ellipsize(rel, tp, a.width() - rw - 20, TextUtils.TruncateAt.START).toString(), a.left + 6, a.top + PATH_H - 4, tp);
        c.drawText(right, a.right - 6 - rw, a.top + PATH_H - 4, tp);
        p.setColor(sh.listSubText(false) & 0x40FFFFFF);
        c.drawRect(a.left + 4, a.top + PATH_H - 1, a.right - 4, a.top + PATH_H, p);
        Rect r = new Rect(a.left, a.top + PATH_H, a.right, a.bottom);
        if (files.isEmpty()) {
            tp.setTextSize(13);
            String t = I18n.t("files_empty");
            c.drawText(t, r.left + (r.width() - tp.measureText(t)) / 2f, r.top + r.height() / 2f, tp);
            return;
        }
        int n = Math.min(files.size() - first, rows(a));
        for (int k = 0; k < n; k++) {
            int i = first + k;
            File f = files.get(i);
            float t = r.top + k * ROW;
            boolean sel = i == selected;
            if (sel) {
                rf.set(r.left + 2, t + 1, r.right - 2, t + ROW - 1);
                sh.drawListHighlight(c, rf);
            }
            icon(c, f, r.left + 6, t + 6);
            float x = r.left + 34, w = r.right - 6 - x;
            tp.setTypeface(f.isDirectory() ? Fonts.BOLD : Fonts.NORMAL);
            tp.setTextSize(13);
            tp.setColor(sh.listText(sel));
            c.drawText(TextUtils.ellipsize(f.getName(), tp, w, TextUtils.TruncateAt.MIDDLE).toString(), x, t + 15, tp);
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(10);
            tp.setColor(sh.listSubText(sel));
            String sub = f.isDirectory() ? FilesScreen.count(f) + " " + I18n.t("files_items")
                    : size(f.length()) + "  ·  " + MsgDraw.shortTime(f.lastModified());
            c.drawText(sub, x, t + 28, tp);
        }
    }

    /** 22x22 icon: yellow folder, or a coloured page with the extension. */
    private void icon(Canvas c, File f, float l, float t) {
        if (f.isDirectory()) {
            p.setColor(0xFFE0A82E);
            path.reset();
            path.moveTo(l, t + 4);
            path.lineTo(l + 8, t + 4);
            path.lineTo(l + 10, t + 6);
            path.lineTo(l + 22, t + 6);
            path.lineTo(l + 22, t + 20);
            path.lineTo(l, t + 20);
            path.close();
            c.drawPath(path, p);
            p.setColor(0xFFF5C451);
            rf.set(l, t + 8, l + 22, t + 20);
            c.drawRoundRect(rf, 1.5f, 1.5f, p);
            return;
        }
        String ext = FilesScreen.ext(f);
        String mime = FilesScreen.mime(f);
        int col = 0xFF8A8F98;
        if (mime != null) {
            if (mime.startsWith("image/")) col = 0xFF3FA34D;
            else if (mime.startsWith("audio/")) col = 0xFFE0632B;
            else if (mime.startsWith("video/")) col = 0xFF8E44AD;
            else if (mime.startsWith("text/") || mime.contains("pdf") || mime.contains("document")) col = 0xFF3D72C2;
        }
        if (ext.equals("apk")) col = 0xFF16A085;
        if (ext.equals("vcf") || ext.equals("csv")) col = 0xFFC0392B;
        if (ext.equals("zip") || ext.equals("rar") || ext.equals("7z")) col = 0xFF6D4C41;
        p.setColor(col);
        rf.set(l + 3, t, l + 19, t + 22);
        c.drawRoundRect(rf, 2, 2, p);
        p.setColor(0x50FFFFFF);   // folded corner
        path.reset();
        path.moveTo(l + 14, t);
        path.lineTo(l + 19, t + 5);
        path.lineTo(l + 14, t + 5);
        path.close();
        c.drawPath(path, p);
        String e = ext.length() > 4 ? ext.substring(0, 4) : ext;
        tp.setTypeface(Fonts.CONDENSED_BOLD);
        tp.setTextSize(7);
        tp.setColor(0xFFFFFFFF);
        c.drawText(e.toUpperCase(Locale.US), l + 11 - tp.measureText(e.toUpperCase(Locale.US)) / 2f, t + 17, tp);
    }

    static String size(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return String.format(Locale.US, "%.1f KB", b / 1024f);
        if (b < 1024L * 1024 * 1024) return String.format(Locale.US, "%.1f MB", b / 1048576f);
        return String.format(Locale.US, "%.2f GB", b / 1073741824f);
    }
}

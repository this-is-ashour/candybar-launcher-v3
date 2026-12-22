package com.candybar.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Native Nokia N95 (Symbian OS v9.2 / S60 3rd Edition FP1) AVKON Engine.
 * Fully renders native Status/Navi panes, Active Standby, Grid Menu,
 * and S60 dialogs/popups.
 */
public final class N95Shell extends Shell {

    private static final int STATUS_H = 46;
    private static final int SOFTKEY_H = 24;
    private static final String[] SKINS = {"n95_deep_plum", "n95_sand", "n95_8gb"};

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Path path = new Path();

    private String skin = "n95_deep_plum";

    public N95Shell(Context ctx) {
        super(ctx);
    }

    @Override public String id() { return Shells.N95; }
    @Override public String name() { return Shells.name(Shells.N95); }
    @Override public String[] skinIds() { return SKINS; }
    @Override public String skinName(String skinId) {
        if ("n95_sand".equals(skinId)) return "N95 Sand";
        if ("n95_8gb".equals(skinId)) return "N95 8GB Black";
        return "N95 Deep Plum (Nseries)";
    }
    @Override public String skin() { return skin; }
    @Override public void setSkin(String skinId) { this.skin = skinId; }

    @Override public Screen createHome(ScreenView host) {
        return new N95StandbyScreen(host);
    }

    @Override public java.util.Map<String, String> appLabels() {
        return java.util.Collections.singletonMap(BROWSER, "Web");
    }

    @Override protected String iconDir() { return "s60/icons"; }
    @Override public int iconSize() { return 42; }

    @Override
    public Rect content(int w, int h, boolean titled) {
        return new Rect(0, STATUS_H, w, h - SOFTKEY_H);
    }

    private Bitmap appIcon(AppEntry e) {
        if (e.component == null) return icon(e);
        Bitmap custom = CustomIcons.load(ctx, e.packageName());
        return custom != null ? custom : icon(e);
    }

    // =========================================================================
    // S60 3rd FP1 Status & Navi Pane (Left Signal, Middle Context, Right Battery)
    // =========================================================================
    @Override
    public void drawStatus(Canvas c, int w, StatusInfo s, String title) {
        p.setShader(new LinearGradient(0, 0, 0, STATUS_H, 0xFF2A3D52, 0xFF0D1824, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, STATUS_H, p);
        p.setShader(null);

        p.setColor(0x6676A0C8);
        c.drawRect(0, 0, w, 1, p);
        p.setColor(0xFF040A10);
        c.drawRect(0, STATUS_H - 1, w, STATUS_H, p);

        // 1. Left: 7-bar signal meter + 3G badge
        int sigBars = s.inService ? Math.round(s.signalLevel * 7f / 4f) : 0;
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(9);
        tp.setColor(0xFF8AD2FF);
        c.drawText("3G", 4, 11, tp);
        for (int i = 0; i < 7; i++) {
            float barH = 3 + i * 2.2f;
            p.setColor(i < sigBars ? 0xFF8AD2FF : 0x402C4863);
            c.drawRect(4 + i * 3.2f, STATUS_H - 4 - barH, 4 + i * 3.2f + 2.2f, STATUS_H - 4, p);
        }

        // 2. Right: 7-bar battery meter + digital clock
        Calendar cal = Calendar.getInstance();
        String time = String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(11);
        tp.setColor(0xFFFFFFFF);
        c.drawText(time, w - 28 - tp.measureText(time), 13, tp);

        int batBars = Shell.batteryLevel(s, 7);
        drawN95Battery(c, w - 18, 4, batBars, s.charging);

        // 3. Middle: Navi / Context Pane
        String operator = title != null ? title : (s.inService && s.operator.length() > 0 ? s.operator : I18n.t("no_service"));
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(14);
        tp.setColor(0xFFFFFFFF);
        String head = TextUtils.ellipsize(operator, tp, w - 74, TextUtils.TruncateAt.END).toString();
        c.drawText(head, 32, 19, tp);

        String date = String.format(Locale.US, "%s %02d.%02d.%04d",
                I18n.day(cal.get(Calendar.DAY_OF_WEEK)),
                cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.YEAR));
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(10);
        tp.setColor(0xFFCADAEB);
        c.drawText(date, 32, 38, tp);
    }

    private void drawN95Battery(Canvas c, int x, int y, int bars, boolean charging) {
        p.setColor(0xFFFFFFFF);
        c.drawRect(x + 3, y, x + 7, y + 2, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f);
        c.drawRect(x + 1, y + 2, x + 9, y + 17, p);
        p.setStyle(Paint.Style.FILL);

        for (int i = 0; i < 7; i++) {
            p.setColor(i < bars ? 0xFF8AD2FF : 0x402C4863);
            c.drawRect(x + 2.5f, y + 15 - i * 1.8f, x + 7.5f, y + 16.2f - i * 1.8f, p);
        }

        if (charging) {
            p.setColor(0xFFFFE054);
            path.reset();
            path.moveTo(x + 5, y + 3);
            path.lineTo(x + 2, y + 9);
            path.lineTo(x + 5, y + 9);
            path.lineTo(x + 4, y + 14);
            path.lineTo(x + 8, y + 7);
            path.lineTo(x + 5, y + 7);
            path.close();
            c.drawPath(path, p);
        }
    }

    // =========================================================================
    // S60 3rd FP1 Softkey Bar
    // =========================================================================
    @Override
    public void drawSoftkeys(Canvas c, int w, int h, String left, String center, String right) {
        int top = h - SOFTKEY_H;
        p.setShader(new LinearGradient(0, top, 0, h, 0xFF2A3D52, 0xFF0D1824, Shader.TileMode.CLAMP));
        c.drawRect(0, top, w, h, p);
        p.setShader(null);

        p.setColor(0x6676A0C8);
        c.drawRect(0, top, w, top + 1, p);

        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(13);
        tp.setColor(0xFFFFFFFF);
        float base = h - 7;
        if (left != null) c.drawText(left, 6, base, tp);
        if (right != null) c.drawText(right, w - 6 - tp.measureText(right), base, tp);
        if (center != null) drawCenterLabel(c, center, w / 2f, base, tp);
    }

    // =========================================================================
    // S60 3rd FP1 Active Standby UI
    // =========================================================================
    public void drawN95Standby(Canvas c, Rect a, StatusInfo s, List<AppEntry> sc, int selSc, int[] rows, int rowFocus) {
        drawN95Wallpaper(c, a);

        // Header: Operator Banner + Profile Tag
        int y = a.top + 14;
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(12);
        tp.setColor(0xFFFFFFFF);
        String op = (s.inService && s.operator.length() > 0 ? s.operator : I18n.t("no_service")) + "   [General]";
        c.drawText(op, a.left + 10, y, tp);

        // 6-Icon Active Standby Ribbon
        int ribbonTop = a.top + 22;
        int n = Math.min(6, sc.size());
        int cellW = 36;
        int x0 = a.left + 8;

        rf.set(x0 - 2, ribbonTop - 2, x0 + n * cellW + 2, ribbonTop + 38);
        p.setColor(0x4010263C);
        c.drawRoundRect(rf, 6, 6, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1);
        p.setColor(0x5560A8D8);
        c.drawRoundRect(rf, 6, 6, p);
        p.setStyle(Paint.Style.FILL);

        for (int i = 0; i < n; i++) {
            int cx = x0 + i * cellW;
            if (i == selSc && rowFocus == N95StandbyScreen.ROW_TOOLBAR) {
                rf.set(cx + 1, ribbonTop, cx + cellW - 1, ribbonTop + 36);
                drawN95Highlight(c, rf);
            }
            Bitmap b = appIcon(sc.get(i));
            if (b != null) {
                rf.set(cx + 3, ribbonTop + 2, cx + 33, ribbonTop + 32);
                c.drawBitmap(b, null, rf, bp);
            }
        }

        // Active Standby Rows
        int rowY = ribbonTop + 46;
        for (int r = 0; r < rows.length; r++, rowY += 21) {
            boolean f = r == rowFocus;
            if (f) {
                rf.set(a.left + 6, rowY - 1, a.right - 6, rowY + 18);
                drawN95Highlight(c, rf);
            } else {
                p.setColor(0x25FFFFFF);
                c.drawRect(a.left + 10, rowY + 17, a.right - 10, rowY + 18, p);
            }

            int type = rows[r];
            String text = "";
            String iconKey = null;
            String pkg = null;

            if (type == N95StandbyScreen.ROW_WLAN) {
                iconKey = s.wifiOn ? "candybar.wlan" : "candybar.wlan_off";
                text = s.wifiOn ? (s.wifiSsid != null ? s.wifiSsid : "WLAN connected") : "WLAN scanning off";
            } else if (type == N95StandbyScreen.ROW_CALENDAR) {
                pkg = "com.android.deskclock";
                text = "No calendar entries for today";
            } else if (type == N95StandbyScreen.ROW_MUSIC) {
                pkg = "com.android.music";
                String st = MusicService.standbyText();
                text = st != null ? st : "Music player";
            } else if (type == N95StandbyScreen.ROW_NOTIF) {
                List<CandybarNotifications.Item> it = CandybarNotifications.items();
                text = I18n.notifCount(it.size()) + (it.isEmpty() ? "" : ": " + it.get(0).title);
                if (!it.isEmpty()) pkg = it.get(0).pkg;
            }

            Bitmap b = null;
            if (pkg != null) {
                Drawable d = null;
                try { d = ctx.getPackageManager().getApplicationIcon(pkg); } catch (Exception ignored) {}
                b = icon(new AppEntry("", null, pkg, d, null));
            } else if (iconKey != null) {
                b = icon(new AppEntry("", null, iconKey, null, null));
            }
            if (b != null) {
                rf.set(a.left + 10, rowY + 1, a.left + 24, rowY + 15);
                c.drawBitmap(b, null, rf, bp);
            }

            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(11);
            tp.setColor(f ? 0xFFFFFFFF : 0xFFD8EAF8);
            c.drawText(TextUtils.ellipsize(text, tp, a.width() - 44, TextUtils.TruncateAt.END).toString(),
                    a.left + 28, rowY + 12, tp);
        }

        // Digital clock in bottom center
        Calendar cal = Calendar.getInstance();
        String clk = String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));
        tp.setTypeface(Fonts.LIGHT);
        tp.setTextSize(36);
        float tx = (a.width() - tp.measureText(clk)) / 2f;
        tp.setColor(0x80000000);
        c.drawText(clk, tx + 2, a.bottom - 10, tp);
        tp.setColor(0xFFFFFFFF);
        c.drawText(clk, tx, a.bottom - 12, tp);
    }

    private void drawN95Wallpaper(Canvas c, Rect a) {
        int[] grad = "n95_sand".equals(skin)
                ? new int[]{0xFF47331D, 0xFF82623B, 0xFF1E1408}
                : "n95_8gb".equals(skin)
                ? new int[]{0xFF050A10, 0xFF142232, 0xFF000306}
                : new int[]{0xFF122438, 0xFF2A5078, 0xFF08121C};

        p.setShader(new LinearGradient(a.left, a.top, a.right, a.bottom, grad, null, Shader.TileMode.CLAMP));
        c.drawRect(a, p);
        p.setShader(null);

        // Nseries S60 Ambient Curve / Sheen
        path.reset();
        path.moveTo(a.left, a.top + a.height() * 0.45f);
        path.cubicTo(a.width() * 0.35f, a.top + a.height() * 0.20f,
                a.width() * 0.65f, a.top + a.height() * 0.85f,
                a.right, a.top + a.height() * 0.50f);
        path.lineTo(a.right, a.bottom);
        path.lineTo(a.left, a.bottom);
        path.close();

        p.setShader(new LinearGradient(0, a.top, 0, a.bottom, 0x446CC2F0, 0x002B6D96, Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        p.setShader(null);
    }

    private void drawN95Highlight(Canvas c, RectF r) {
        p.setShader(new LinearGradient(0, r.top, 0, r.bottom, 0xFF479DD8, 0xFF1B5A8C, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, 4, 4, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f);
        p.setColor(0xFF90DCFF);
        c.drawRoundRect(r, 4, 4, p);
        p.setStyle(Paint.Style.FILL);
    }

    // =========================================================================
    // S60 3rd FP1 Grid Menu (3x4 Grid, Folders & Breadcrumbs)
    // =========================================================================
    public int gridColumns() { return 3; }
    public int gridRows(Rect a) { return Math.max(1, (a.height() - 20) / 60); }

    public void drawN95Menu(Canvas c, Rect a, List<AppEntry> apps, int selected, int firstRow, String folder) {
        drawN95Wallpaper(c, a);

        // Subheader bar for Folder / Menu path
        rf.set(a.left + 4, a.top + 2, a.right - 4, a.top + 18);
        p.setColor(0x40000000);
        c.drawRoundRect(rf, 3, 3, p);
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(11);
        tp.setColor(0xFF8AD2FF);
        String breadcrumb = "Menu" + (folder != null ? " > " + folder : "");
        c.drawText(breadcrumb, a.left + 8, a.top + 14, tp);

        int cols = gridColumns();
        int rows = gridRows(a);
        int totalRows = (apps.size() + cols - 1) / cols;
        boolean scroll = totalRows > rows;
        int gw = a.width() - (scroll ? 6 : 0);
        float cw = gw / (float) cols;
        float ch = (a.height() - 22) / (float) rows;

        for (int r = 0; r < rows; r++) {
            for (int col = 0; col < cols; col++) {
                int idx = (firstRow + r) * cols + col;
                if (idx >= apps.size()) break;

                AppEntry e = apps.get(idx);
                float l = a.left + col * cw;
                float t = a.top + 20 + r * ch;

                if (idx == selected) {
                    rf.set(l + 2, t + 1, l + cw - 2, t + ch - 1);
                    drawN95Highlight(c, rf);
                }

                float ix = l + (cw - 42) / 2f;
                float iy = t + 3;

                if (e.action != null && e.action.startsWith(AppRepo.FOLDER_PREFIX)) {
                    String fname = e.action.substring(AppRepo.FOLDER_PREFIX.length());
                    drawN95FolderIcon(c, ix, iy, !LockedFolders.pin(ctx, fname).isEmpty());
                } else {
                    Bitmap b = appIcon(e);
                    if (b != null) {
                        rf.set(ix, iy, ix + 42, iy + 42);
                        c.drawBitmap(b, null, rf, bp);
                    }
                }

                tp.setTypeface(idx == selected ? Fonts.BOLD : Fonts.NORMAL);
                tp.setTextSize(11);
                tp.setColor(0xFFFFFFFF);
                String label = TextUtils.ellipsize(e.label, tp, cw - 6, TextUtils.TruncateAt.END).toString();
                c.drawText(label, l + (cw - tp.measureText(label)) / 2f, t + ch - 4, tp);
            }
        }
    }

    private void drawN95FolderIcon(Canvas c, float x, float y, boolean locked) {
        p.setColor(0xFF1B4E7A);
        rf.set(x + 4, y + 6, x + 20, y + 14);
        c.drawRoundRect(rf, 3, 3, p);

        p.setShader(new LinearGradient(0, y + 12, 0, y + 36, 0xFF47A5E0, 0xFF145585, Shader.TileMode.CLAMP));
        rf.set(x + 3, y + 12, x + 39, y + 36);
        c.drawRoundRect(rf, 4, 4, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f);
        p.setColor(0xFF88D8FF);
        c.drawRoundRect(rf, 4, 4, p);
        p.setStyle(Paint.Style.FILL);

        p.setColor(0x88FFFFFF);
        c.drawRect(x + 6, y + 14, x + 36, y + 16, p);

        if (locked) {
            float lx = x + 30, ly = y + 28;
            p.setColor(0xDD000000);
            c.drawCircle(lx, ly, 8, p);
            p.setColor(0xFFFFDE59);
            c.drawCircle(lx, ly, 6.5f, p);
            p.setColor(0xFF222222);
            c.drawCircle(lx, ly, 2f, p);
        }
    }

    // =========================================================================
    // S60 AVKON Popup Menus, Dialogs, and Toasts
    // =========================================================================
    @Override public int popupRows(Rect a) { return Math.max(1, (a.height() - 12) / 22); }

    @Override
    public void drawPopup(Canvas c, Rect a, String[] items, int selected, int first) {
        int rows = Math.min(items.length, popupRows(a));
        int rowH = 22;
        int w = 176;
        int h = rows * rowH + 6;
        float l = a.left + 4;
        float b = a.bottom - 2;
        float t = b - h;

        rf.set(l, t, l + w, b);
        p.setShader(new LinearGradient(0, t, 0, b, 0xFF1D2F42, 0xFF0D1824, Shader.TileMode.CLAMP));
        c.drawRoundRect(rf, 4, 4, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setColor(0xFF5CB8E8);
        c.drawRoundRect(rf, 4, 4, p);
        p.setStyle(Paint.Style.FILL);

        tp.setTextSize(13);
        for (int r = 0; r < rows; r++) {
            int i = first + r;
            if (i >= items.length) break;
            float rt = t + 3 + r * rowH;
            if (i == selected) {
                rf.set(l + 3, rt, l + w - 3, rt + rowH);
                drawN95Highlight(c, rf);
            }
            tp.setTypeface(i == selected ? Fonts.BOLD : Fonts.NORMAL);
            tp.setColor(0xFFFFFFFF);
            String str = TextUtils.ellipsize(items[i], tp, w - 16, TextUtils.TruncateAt.END).toString();
            c.drawText(str, l + 8, rt + 16, tp);
        }
    }

    @Override
    public void drawToast(Canvas c, Rect a, String text) {
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(13);
        float tw = Math.min(a.width() - 20, tp.measureText(text));
        float cx = a.centerX(), cy = a.centerY();
        rf.set(cx - tw / 2 - 10, cy - 16, cx + tw / 2 + 10, cy + 16);

        p.setColor(0xF0102234);
        c.drawRoundRect(rf, 5, 5, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setColor(0xFF5CB8E8);
        c.drawRoundRect(rf, 5, 5, p);
        p.setStyle(Paint.Style.FILL);

        tp.setColor(0xFFFFFFFF);
        c.drawText(text, cx - tp.measureText(text) / 2, cy + 5, tp);
    }

    @Override
    public void drawDebug(Canvas c, Rect a, String text) {
        tp.setTypeface(Typeface.MONOSPACE);
        tp.setTextSize(11);
        p.setColor(0xC0000000);
        c.drawRect(a.left, a.bottom - 16, a.right, a.bottom, p);
        tp.setColor(0xFF7CFC00);
        c.drawText(text, a.left + 3, a.bottom - 4, tp);
    }

    @Override protected void drawListBackground(Canvas c, Rect full, Rect a) { drawN95Wallpaper(c, a); }
    @Override protected void drawListHighlight(Canvas c, RectF r) { drawN95Highlight(c, r); }
    @Override protected int listText(boolean sel) { return 0xFFFFFFFF; }
    @Override protected int listSubText(boolean sel) { return 0xFFB2CCE6; }
}

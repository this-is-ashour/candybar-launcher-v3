package com.candybar.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.Calendar;
import java.util.List;

/**
 * Native Nokia N95 (Symbian OS v9.2 / S60 3rd Edition FP1) AVKON Engine.
 * Fully renders native Status/Navi panes, Active Standby, Grid Menu,
 * and S60 dialogs/popups.
 */
public final class N95Shell extends Shell implements ActiveStandbyScreen.Look {

    private static final int STATUS_H = 46;
    private static final int SOFTKEY_H = 24;
    /** Colours of a theme; the layout is shared. */
    private static final class Skin {
        final String id;
        final int accent, bar, barDark, hiTop, hiBottom, hiBorder;
        final int[] wall;

        /** @param accent meters, headings and borders; @param bar panes; the highlight and dark ends follow from them */
        Skin(String id, int accent, int bar, int... wall) {
            this.id = id;
            this.accent = accent;
            this.bar = bar;
            barDark = Colors.mix(bar, 0xFF000000, 0.62f);
            hiTop = Colors.mix(accent, bar, 0.35f);
            hiBottom = Colors.mix(hiTop, 0xFF000000, 0.42f);
            hiBorder = Colors.mix(accent, 0xFFFFFFFF, 0.1f);
            this.wall = wall;
        }
    }

    private static final Skin[] SKINS = {
            new Skin("n95_blue", 0xFF8AD2FF, 0xFF2A3D52, 0xFF122438, 0xFF2A5078, 0xFF08121C),
            new Skin("n95_deep_plum", 0xFFE0A8F4, 0xFF4A2B58, 0xFF2A1038, 0xFF6A3885, 0xFF14061C),
            new Skin("n95_sand", 0xFFFFDDA0, 0xFF55422C, 0xFF47331D, 0xFF82623B, 0xFF1E1408),
            new Skin("n95_8gb", 0xFF9CC4EA, 0xFF23282E, 0xFF050A10, 0xFF142232, 0xFF000306),
            new Skin("n95_ruby", 0xFFFF9AA2, 0xFF501C24, 0xFF2C060C, 0xFF8A1B2B, 0xFF120204),
            new Skin("n95_copper", 0xFFFFB680, 0xFF4E3020, 0xFF2C1508, 0xFF9A5024, 0xFF140803),
            new Skin("n95_green", 0xFFB4E88A, 0xFF2C4426, 0xFF10240C, 0xFF3F7A30, 0xFF060F04),
    };

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint tp = new TextPaint(Fonts.TEXT);
    private final RectF rf = new RectF();
    private final Path path = new Path();

    private Skin k = SKINS[0];

    public N95Shell(Context ctx) {
        super(ctx);
    }

    @Override public String id() { return Shells.N95; }
    @Override public String name() { return Shells.name(Shells.N95); }
    @Override public String[] skinIds() {
        String[] ids = new String[SKINS.length];
        for (int i = 0; i < ids.length; i++) ids[i] = SKINS[i].id;
        return ids;
    }
    @Override public String skinName(String skinId) { return I18n.t("skin_" + skinId); }
    @Override public String skin() { return k.id; }
    @Override public void setSkin(String skinId) {
        k = SKINS[0];
        for (Skin s : SKINS) if (s.id.equals(skinId)) k = s;
    }

    @Override public Screen createHome(ScreenView host) {
        return new ActiveStandbyScreen(host);
    }

    @Override public java.util.Map<String, String> appLabels() {
        return java.util.Collections.singletonMap(BROWSER, I18n.t("app_web"));
    }

    @Override protected String iconDir() { return "s60/icons"; }
    @Override public int iconSize() { return 42; }

    @Override
    public Rect content(int w, int h, boolean titled) {
        return new Rect(0, STATUS_H, w, h - SOFTKEY_H);
    }

    // =========================================================================
    // S60 3rd FP1 Status & Navi Pane (Left Signal, Middle Context, Right Battery)
    // =========================================================================
    @Override
    public void drawStatus(Canvas c, int w, StatusInfo s, String title) {
        p.setColor(0xFF000000);   // the shader takes the colour's alpha
        p.setShader(new LinearGradient(0, 0, 0, STATUS_H, k.bar, k.barDark, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, STATUS_H, p);
        p.setShader(null);

        p.setColor(Colors.alpha(k.accent, 0x60));
        c.drawRect(0, 0, w, 1, p);
        p.setColor(Colors.mix(k.barDark, 0xFF000000, 0.6f));
        c.drawRect(0, STATUS_H - 1, w, STATUS_H, p);

        // 1. Left: 7-bar signal meter + 3G badge
        int sigBars = s.inService ? Math.round(s.signalLevel * 7f / 4f) : 0;
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(9);
        tp.setColor(k.accent);
        c.drawText("3G", 4, 11, tp);
        for (int i = 0; i < 7; i++) {
            float barH = 3 + i * 2.2f;
            p.setColor(i < sigBars ? k.accent : Colors.alpha(k.accent, 0x30));
            c.drawRect(4 + i * 3.2f, STATUS_H - 4 - barH, 4 + i * 3.2f + 2.2f, STATUS_H - 4, p);
        }

        // 2. Right: 7-bar battery meter + digital clock
        Calendar cal = Calendar.getInstance();
        String time = TimeFmt.hm(cal);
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

        String date = TimeFmt.date(cal);
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(10);
        tp.setColor(0xD8FFFFFF);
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
            p.setColor(i < bars ? k.accent : Colors.alpha(k.accent, 0x30));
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
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, top, 0, h, k.bar, k.barDark, Shader.TileMode.CLAMP));
        c.drawRect(0, top, w, h, p);
        p.setShader(null);

        p.setColor(Colors.alpha(k.accent, 0x60));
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
    @Override
    public void drawStandby(Canvas c, Rect a, StatusInfo s, List<AppEntry> sc, int selSc, int[] rows, int rowFocus) {
        drawStandbyBackground(c, a);

        // Header: Operator Banner + Profile Tag
        int y = a.top + 14;
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(12);
        tp.setColor(0xFFFFFFFF);
        String op = (s.inService && s.operator.length() > 0 ? s.operator : I18n.t("no_service"));
        String own = Standby.ownText(ctx);
        if (own.isEmpty()) op += "   [" + profile() + "]";
        c.drawText(TextUtils.ellipsize(op, tp, a.width() - 20, TextUtils.TruncateAt.END).toString(), a.left + 10, y, tp);

        // 6-Icon Active Standby Ribbon
        int ribbonTop = a.top + 22;
        int n = Math.min(6, sc.size());
        int cellW = 36;
        int x0 = a.left + 8;

        rf.set(x0 - 2, ribbonTop - 2, x0 + n * cellW + 2, ribbonTop + 38);
        p.setColor(0x40000000);
        c.drawRoundRect(rf, 6, 6, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1);
        p.setColor(Colors.alpha(k.accent, 0x55));
        c.drawRoundRect(rf, 6, 6, p);
        p.setStyle(Paint.Style.FILL);

        for (int i = 0; i < n; i++) {
            int cx = x0 + i * cellW;
            if (i == selSc && rowFocus < 0) {
                rf.set(cx + 1, ribbonTop, cx + cellW - 1, ribbonTop + 36);
                drawN95Highlight(c, rf);
            }
            drawMenuIcon(c, sc.get(i), cx + 3, ribbonTop + 2, 30);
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

            String text = Standby.rowText(ctx, s, rows[r]);
            Bitmap b = Standby.rowIcon(this, s, rows[r]);
            if (b != null) {
                rf.set(a.left + 10, rowY + 1, a.left + 24, rowY + 15);
                c.drawBitmap(b, null, rf, bp);
            }

            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(11);
            tp.setColor(f ? 0xFFFFFFFF : 0xFFEDF3F8);
            c.drawText(TextUtils.ellipsize(text, tp, a.width() - 44, TextUtils.TruncateAt.END).toString(),
                    a.left + 28, rowY + 12, tp);
        }

        Standby.clock(this, c, a.centerX(), rowY + 1, a.bottom - 3, a.width() - 16, 36);
    }

    @Override public int[] rowOrder() {
        return new int[]{Standby.NET, Standby.MOBILE, Standby.CALENDAR, Standby.ALARM, Standby.MUSIC, Standby.NOTIF};
    }

    /** The active profile, named in brackets after the operator as on the phone. */
    private String profile() {
        int m = ((android.media.AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE)).getRingerMode();
        return I18n.t(m == android.media.AudioManager.RINGER_MODE_NORMAL ? "set_normal"
                : m == android.media.AudioManager.RINGER_MODE_VIBRATE ? "set_vibrate" : "set_silent");
    }

    @Override protected int[] wallpaperColors() { return k.wall; }
    @Override protected void drawThemeWallpaper(Canvas c, Rect r) { drawN95Wallpaper(c, r); }

    private void drawN95Wallpaper(Canvas c, Rect a) {
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(a.left, a.top, a.right, a.bottom, k.wall, null, Shader.TileMode.CLAMP));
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

        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, a.top, 0, a.bottom, Colors.alpha(k.accent, 0x44), Colors.alpha(k.accent, 0), Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        p.setShader(null);
    }

    private void drawN95Highlight(Canvas c, RectF r) {
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, r.top, 0, r.bottom, k.hiTop, k.hiBottom, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, 4, 4, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f);
        p.setColor(k.hiBorder);
        c.drawRoundRect(r, 4, 4, p);
        p.setStyle(Paint.Style.FILL);
    }

    // =========================================================================
    // S60 3rd FP1 Grid Menu (3x4 Grid, Folders & Breadcrumbs)
    // =========================================================================
    @Override public int gridRows(Rect a) { return Math.max(1, (a.height() - 20) / 60); }

    @Override
    public void drawMenu(Canvas c, Rect a, List<AppEntry> apps, int selected, int firstRow, String folder) {
        drawN95Wallpaper(c, a);

        // Subheader bar for Folder / Menu path
        rf.set(a.left + 4, a.top + 2, a.right - 4, a.top + 18);
        p.setColor(0x40000000);
        c.drawRoundRect(rf, 3, 3, p);
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(11);
        tp.setColor(k.accent);
        String breadcrumb = I18n.t("menu") + (folder != null ? " > " + folder : "");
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

                drawMenuIcon(c, e, ix, iy, 42);

                tp.setTypeface(idx == selected ? Fonts.BOLD : Fonts.NORMAL);
                tp.setTextSize(11);
                tp.setColor(0xFFFFFFFF);
                String label = TextUtils.ellipsize(e.label, tp, cw - 6, TextUtils.TruncateAt.END).toString();
                c.drawText(label, l + (cw - tp.measureText(label)) / 2f, t + ch - 4, tp);
            }
        }
        if (scroll) MenuViews.scrollbar(c, a.right - 5, a.top + 22, a.bottom - 3, rows, totalRows, firstRow, k.accent);
    }

    @Override protected void drawFolder(Canvas c, boolean locked) {
        final float x = 0, y = 0;
        p.setColor(Colors.mix(k.accent, k.barDark, 0.65f));
        rf.set(x + 4, y + 6, x + 20, y + 14);
        c.drawRoundRect(rf, 3, 3, p);

        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, y + 12, 0, y + 36, k.hiTop, Colors.mix(k.hiBottom, k.barDark, 0.2f), Shader.TileMode.CLAMP));
        rf.set(x + 3, y + 12, x + 39, y + 36);
        c.drawRoundRect(rf, 4, 4, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f);
        p.setColor(k.accent);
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
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, t, 0, b, Colors.mix(k.bar, 0xFF000000, 0.2f), k.barDark, Shader.TileMode.CLAMP));
        c.drawRoundRect(rf, 4, 4, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setColor(k.accent);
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
            String str = TextUtils.ellipsize(items[i], tp, w - (items.length > rows ? 22 : 16), TextUtils.TruncateAt.END).toString();
            c.drawText(str, l + 8, rt + 16, tp);
        }
        if (items.length > rows) MenuViews.scrollbar(c, l + w - 7, t + 4, b - 4, rows, items.length, first, k.accent);
    }

    @Override
    public void drawToast(Canvas c, Rect a, String text) {
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(13);
        text = TextUtils.ellipsize(text, tp, a.width() - 24, TextUtils.TruncateAt.END).toString();
        float tw = tp.measureText(text);
        float cx = a.centerX(), cy = a.centerY();
        rf.set(cx - tw / 2 - 10, cy - 16, cx + tw / 2 + 10, cy + 16);

        p.setColor(Colors.alpha(k.barDark, 0xF0));
        c.drawRoundRect(rf, 5, 5, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setColor(k.accent);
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
    @Override public BubbleStyle bubbleStyle() {
        return new BubbleStyle(Colors.mix(k.bar, 0xFF000000, 0.35f), 0xFFFFFFFF, k.hiBottom, 0xFFFFFFFF, k.accent, 0xB0FFFFFF);
    }

    @Override protected int listText(boolean sel) { return 0xFFFFFFFF; }
    @Override protected int listSubText(boolean sel) { return 0xC8FFFFFF; }
}

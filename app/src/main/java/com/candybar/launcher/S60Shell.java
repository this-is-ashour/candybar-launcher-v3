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
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Nokia S60 interface (3rd Edition layout), laid out for the ZMI Z1's 240x320 screen. */
public final class S60Shell extends Shell {
    private static final int STATUS_H = 50, SOFTKEY_H = 22, SIDE = 16;

    /** A skin ("Tema") of the S60 interface: just colours, the layout is shared. */
    static final class Palette {
        int statusTop, statusBottom, statusLine, statusShade, statusText;
        int softTop, softBottom, softLine, softText;
        int[] wallpaper; float[] wallpaperStops; int lens, lens2;
        int menuTop, menuBottom, menuText;
        int hiTop, hiBottom, hiBorder;
        int popupBg, popupText, popupHiTop, popupHiBottom, popupHiText;
        int scrollTrack, scrollThumb, infoText, infoLine, clockText;
        int barOn, barOff;
    }

    /** S60 3rd Edition default theme (blue). */
    private static final Palette BLUE = new Palette();
    /** S60 5th Edition / Symbian^1 style black theme. */
    private static final Palette NIGHT = new Palette();

    static {
        Palette b = BLUE;
        b.statusTop = 0xFF3A78D0; b.statusBottom = 0xFF0D3680; b.statusLine = 0x55FFFFFF; b.statusShade = 0xFF06204F;
        b.statusText = 0xFFFFFFFF;
        b.softTop = 0xFFF2F6FC; b.softBottom = 0xFFB9CBE6; b.softLine = 0x00000000; b.softText = 0xFF0B2A66;
        b.wallpaper = new int[]{0xFF1C55B5, 0xFF3D8AD8, 0xFF8CC8EE, 0xFFD9F0F7};
        b.wallpaperStops = new float[]{0f, 0.45f, 0.8f, 1f};
        b.lens = 0x55FFFFFF; b.lens2 = 0x33FFFFFF;
        b.menuTop = 0xFFF6F9FE; b.menuBottom = 0xFFD3E2F4; b.menuText = 0xFF0B2A66;
        b.hiTop = 0xFFFFFFFF; b.hiBottom = 0xFF9FC4EE; b.hiBorder = 0xFF3D72C2;
        b.popupBg = 0xFFF7FAFE; b.popupText = 0xFF0B2A66; b.popupHiTop = 0xFF4F8BDA; b.popupHiBottom = 0xFF1F55A8;
        b.popupHiText = 0xFFFFFFFF;
        b.scrollTrack = 0x403D72C2; b.scrollThumb = 0xFF3D72C2;
        b.infoText = 0xFFFFFFFF; b.infoLine = 0x50FFFFFF; b.clockText = 0xFFFFFFFF;
        b.barOn = 0xFFFFFFFF; b.barOff = 0x40FFFFFF;

        Palette n = NIGHT;
        n.statusTop = 0xFF2A2A2A; n.statusBottom = 0xFF000000; n.statusLine = 0x33FFFFFF; n.statusShade = 0xFF3A3A3A;
        n.statusText = 0xFFFFFFFF;
        n.softTop = 0xFF3C3C3C; n.softBottom = 0xFF121212; n.softLine = 0xFF555555; n.softText = 0xFFFFFFFF;
        n.wallpaper = new int[]{0xFF000000, 0xFF0B0F18, 0xFF15233A, 0xFF060606};
        n.wallpaperStops = new float[]{0f, 0.5f, 0.82f, 1f};
        n.lens = 0x2A4F8BDA; n.lens2 = 0x18FFFFFF;
        n.menuTop = 0xFF000000; n.menuBottom = 0xFF101010; n.menuText = 0xFFFFFFFF;
        n.hiTop = 0xFF4A4A4A; n.hiBottom = 0xFF1C1C1C; n.hiBorder = 0xFF8A8A8A;
        n.popupBg = 0xFF1E1E1E; n.popupText = 0xFFFFFFFF; n.popupHiTop = 0xFF5A9BD5; n.popupHiBottom = 0xFF1F55A8;
        n.popupHiText = 0xFFFFFFFF;
        n.scrollTrack = 0x40FFFFFF; n.scrollThumb = 0xFFBBBBBB;
        n.infoText = 0xFFE8E8E8; n.infoLine = 0x30FFFFFF; n.clockText = 0xFFFFFFFF;
        n.barOn = 0xFFFFFFFF; n.barOff = 0x40FFFFFF;
    }

    private static final String[] SKINS = {"blue", "night"};

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    /** Bitmaps get their own paint: {@code p}'s colour alpha would otherwise fade them. */
    private final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rf = new RectF();
    private final Path path = new Path();
    private String skin = "blue";
    private Palette pal = BLUE;

    public S60Shell(Context ctx) { super(ctx); }

    @Override public String id() { return Shells.S60; }
    @Override public String name() { return Shells.name(Shells.S60); }
    @Override public String[] skinIds() { return SKINS; }
    @Override public String skinName(String id) { return I18n.t("skin_s60_" + id); }
    @Override public String skin() { return skin; }

    @Override
    public void setSkin(String id) {
        skin = "night".equals(id) ? "night" : "blue";
        pal = "night".equals(skin) ? NIGHT : BLUE;
    }

    @Override public Screen createHome(ScreenView host) { return new S60StandbyScreen(host); }

    @Override public java.util.Map<String, String> appLabels() {
        return java.util.Collections.singletonMap(BROWSER, "Web");
    }

    @Override protected String iconDir() { return "s60/icons"; }
    @Override public int iconSize() { return 40; }

    @Override public Rect content(int w, int h, boolean titled) { return new Rect(0, STATUS_H, w, h - SOFTKEY_H); }

    // ---------------------------------------------------------------- status pane

    @Override
    public void drawStatus(Canvas c, int w, StatusInfo s, String title) {
        p.setColor(0xFF000000); p.setShader(new LinearGradient(0, 0, 0, STATUS_H, pal.statusTop, pal.statusBottom, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, STATUS_H, p);
        p.setShader(null);
        p.setColor(pal.statusLine);
        c.drawRect(0, 0, w, 1, p);
        p.setColor(pal.statusShade);
        c.drawRect(0, STATUS_H - 1, w, STATUS_H, p);

        // left: antenna + 7 signal bars growing upwards
        int sigBars = s.inService ? Math.round(s.signalLevel * 7f / 4f) : 0;
        drawAntenna(c, 3, 3);
        drawBars(c, 2, sigBars, false);
        // right: battery glyph + 7 bars
        int batBars = batteryLevel(s, 7);   // fills up step by step while charging
        drawBatteryGlyph(c, w - 13, 3, s.charging);
        drawBars(c, w - 2, batBars, true);

        // title pane
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(16);
        tp.setColor(pal.statusText);
        String t = title != null ? title : (s.inService && s.operator.length() > 0 ? s.operator : I18n.t("no_service"));
        float speedW = 0;
        if (s.showSpeed) {   // ↓ / ↑ speed at the right of the title line (Settings > Appearance)
            String sp = "\u2193" + StatusInfo.rate(s.rxRate) + " \u2191" + StatusInfo.rate(s.txRate);
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(10);
            speedW = tp.measureText(sp) + 6;
            c.drawText(sp, w - SIDE - 2 - tp.measureText(sp), 19, tp);
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(16);
        }
        t = TextUtils.ellipsize(t, tp, w - 2 * SIDE - 8 - speedW, TextUtils.TruncateAt.END).toString();
        c.drawText(t, SIDE + 4, 20, tp);

        // navi pane: date left, clock right
        rf.set(SIDE + 2, 26, w - SIDE - 2, 45);
        p.setColor(0x33000000);
        c.drawRoundRect(rf, 3, 3, p);
        Calendar cal = Calendar.getInstance();
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(12);
        String date = String.format(Locale.US, "%s %02d.%02d.%04d", I18n.day(cal.get(Calendar.DAY_OF_WEEK)),
                cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.YEAR));
        c.drawText(date, rf.left + 5, 40, tp);
        String time = String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));
        tp.setTypeface(Fonts.BOLD);
        float tx = rf.right - 5 - tp.measureText(time);
        c.drawText(time, tx, 40, tp);
        if (s.hdVoice()) {   // 4G calling (VoLTE) available
            tp.setTextSize(9);
            float hw = tp.measureText("HD") + 6, hl = tx - 6 - hw;
            RectF hr = new RectF(hl, 30, hl + hw, 41);
            p.setColor(0x40FFFFFF & pal.statusText | 0x30000000);
            c.drawRoundRect(hr, 2, 2, p);
            c.drawText("HD", hl + 3, 39, tp);
        }
    }

    private void drawAntenna(Canvas c, int x, int y) {
        p.setColor(pal.barOn);
        path.reset();
        path.moveTo(x, y);
        path.lineTo(x + 10, y);
        path.lineTo(x + 5, y + 6);
        path.close();
        c.drawPath(path, p);
        c.drawRect(x + 4, y + 5, x + 6, y + 13, p);
    }

    private void drawBatteryGlyph(Canvas c, int x, int y, boolean charging) {
        p.setColor(pal.barOn);
        c.drawRect(x + 3, y, x + 7, y + 2, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f);
        c.drawRect(x + 1, y + 2, x + 9, y + 13, p);
        p.setStyle(Paint.Style.FILL);
        if (charging) {
            p.setColor(0xFFFFE14A);
            path.reset();
            path.moveTo(x + 6, y + 3);
            path.lineTo(x + 2.5f, y + 8.5f);
            path.lineTo(x + 5, y + 8.5f);
            path.lineTo(x + 4, y + 12);
            path.lineTo(x + 7.5f, y + 6.5f);
            path.lineTo(x + 5, y + 6.5f);
            path.close();
            c.drawPath(path, p);
        }
    }

    /** 7 stacked bars, bottom bar narrowest. anchorX is left edge (or right edge when rightAligned). */
    private void drawBars(Canvas c, int anchorX, int filled, boolean rightAligned) {
        for (int i = 0; i < 7; i++) {
            // bars live below the 16px glyphs: bottom bar at y=47, top bar ends at y=19
            float bw = 3 + i * 1.4f;
            float bottom = STATUS_H - 3 - i * 4f;
            float top = bottom - 3;
            float l = rightAligned ? anchorX - bw : anchorX;
            p.setColor(i < filled ? pal.barOn : pal.barOff);
            c.drawRect(l, top, l + bw, bottom, p);
        }
    }

    // ---------------------------------------------------------------- softkeys

    @Override
    public void drawSoftkeys(Canvas c, int w, int h, String left, String center, String right) {
        int top = h - SOFTKEY_H;
        p.setColor(0xFF000000); p.setShader(new LinearGradient(0, top, 0, h, pal.softTop, pal.softBottom, Shader.TileMode.CLAMP));
        c.drawRect(0, top, w, h, p);
        p.setShader(null);
        p.setColor(pal.softLine);
        c.drawRect(0, top, w, top + 1, p);
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(14);
        tp.setColor(pal.softText);
        float base = h - 6;
        if (left != null) c.drawText(left, 4, base, tp);
        if (right != null) c.drawText(right, w - 4 - tp.measureText(right), base, tp);
        if (center != null) drawCenterLabel(c, center, w / 2f, base, tp);
    }

    // ---------------------------------------------------------------- standby

    public void drawStandby(Canvas c, Rect a, StatusInfo s, List<AppEntry> shortcuts, int selected, int[] rows, int rowFocus) {
        drawWallpaper(c, a);
        // active-standby shortcut bar
        int n = shortcuts.size();
        int cell = 37, barTop = a.top + 8;
        int x0 = (a.width() - cell * n) / 2;
        rf.set(x0 - 4, barTop - 3, x0 + cell * n + 4, barTop + 37);
        p.setColor(0x40FFFFFF);
        c.drawRoundRect(rf, 6, 6, p);
        for (int i = 0; i < n; i++) {
            int cx = x0 + i * cell;
            if (i == selected && rowFocus < 0) {
                rf.set(cx + 1, barTop - 1, cx + cell - 1, barTop + 35);
                drawHighlight(c, rf);
            }
            Bitmap b = icon(shortcuts.get(i));
            if (b != null) {
                Rect dst = new Rect(cx + 3, barTop + 1, cx + 35, barTop + 33);
                c.drawBitmap(b, null, dst, bp);
            }
        }
        // selected shortcut name
        if (selected >= 0 && selected < n && rowFocus < 0) {
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(13);
            String label = TextUtils.ellipsize(shortcuts.get(selected).label, tp, a.width() - 16, TextUtils.TruncateAt.END).toString();
            shadowText(c, label, (a.width() - tp.measureText(label)) / 2f, barTop + 54, pal.infoText);
        }
        // notification rows (S60 active standby plugins): notifications, connectivity
        int y = barTop + 66;
        for (int r = 0; r < rows.length; r++, y += 22) {
            boolean f = r == rowFocus;
            switch (rows[r]) {
                case S60StandbyScreen.ROW_NOTIF: {
                    List<CandybarNotifications.Item> it = CandybarNotifications.items();
                    String t = I18n.notifCount(it.size()) + (it.isEmpty() ? "" : ": " + it.get(0).title);
                    drawInfoRow(c, a, y, it.isEmpty() ? "candybar.default" : null, it.isEmpty() ? null : it.get(0).pkg, t, f);
                    break;
                }
                case S60StandbyScreen.ROW_ALARM: {
                    Object[] up = Alarms.upcoming(ctx);
                    String t = up == null ? "" : I18n.t("alarm_next") + " " + I18n.day(dowOf((Long) up[1])) + " "
                            + MsgDraw.clock((Long) up[1]);
                    drawInfoRow(c, a, y, null, "com.android.deskclock", t, f);
                    break;
                }
                case S60StandbyScreen.ROW_MUSIC: {
                    String t = MusicService.standbyText();
                    drawInfoRow(c, a, y, null, "com.android.music", t == null ? "" : t, f);
                    break;
                }
                case S60StandbyScreen.ROW_NET:
                    if (s.apOn) {
                        drawInfoRow(c, a, y, "candybar.hotspot", null, s.hotspotLine(), f);   // name · devices · session MB
                    } else {
                        drawInfoRow(c, a, y, s.wifiOn ? "candybar.wlan" : "candybar.wlan_off", null,
                                !s.wifiOn ? I18n.t("wifi_off") : s.wifiSsid != null ? s.wifiSsid : I18n.t("wifi_none"), f);
                    }
                    break;
                default:
                    drawInfoRow(c, a, y, "candybar.mobile", null,
                            s.mobileLine(), f);
            }
        }

        // clock
        tp.setTypeface(Fonts.LIGHT);
        tp.setTextSize(44);
        String time = clock();
        float tx = (a.width() - tp.measureText(time)) / 2f;
        tp.setColor(0x60000000);
        c.drawText(time, tx + 2, a.bottom - 18, tp);
        tp.setColor(pal.clockText);
        c.drawText(time, tx, a.bottom - 20, tp);
    }

    private static int dowOf(long t) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(t);
        return c.get(java.util.Calendar.DAY_OF_WEEK);
    }

    private static String clock() {
        Calendar cal = Calendar.getInstance();
        return String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));
    }

    private void shadowText(Canvas c, String t, float x, float y, int color) {
        tp.setColor(0x80000000);
        c.drawText(t, x + 1, y + 1, tp);
        tp.setColor(color);
        c.drawText(t, x, y, tp);
    }

    /** One S60 active-standby line: separator above, 16px icon, text with shadow; highlighted when focused. */
    private void drawInfoRow(Canvas c, Rect a, int top, String iconKey, String pkg, String text, boolean focused) {
        if (focused) {
            rf.set(a.left + 4, top + 1, a.right - 4, top + 21);
            drawHighlight(c, rf);
        } else {
            p.setColor(pal.infoLine);
            c.drawRect(a.left + 6, top, a.right - 6, top + 1, p);
        }
        Bitmap b;
        if (pkg != null) {
            android.graphics.drawable.Drawable d = null;
            try { d = ctx.getPackageManager().getApplicationIcon(pkg); } catch (Exception ignored) { }
            b = icon(new AppEntry("", null, pkg, d, null));
        } else {
            b = icon(new AppEntry("", null, iconKey, null, null));
        }
        if (b != null) {
            rf.set(a.left + 8, top + 3, a.left + 24, top + 19);
            c.drawBitmap(b, null, rf, bp);
        }
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(13);
        String t = TextUtils.ellipsize(text, tp, a.width() - 40, TextUtils.TruncateAt.END).toString();
        if (focused) {
            tp.setColor(pal.menuText);
            c.drawText(t, a.left + 30, top + 16, tp);
        } else {
            shadowText(c, t, a.left + 30, top + 16, pal.infoText);
        }
    }

    // ---------------------------------------------------------------- lists (notification centre)

    @Override protected void drawListBackground(Canvas c, Rect full, Rect a) {
        p.setColor(0xFF000000); p.setShader(new LinearGradient(0, a.top, 0, a.bottom, pal.menuTop, pal.menuBottom, Shader.TileMode.CLAMP));
        c.drawRect(a, p);
        p.setShader(null);
    }

    @Override protected void drawListHighlight(Canvas c, RectF r) { drawHighlight(c, r); }

    @Override public BubbleStyle bubbleStyle() {
        BubbleStyle b = new BubbleStyle(pal == NIGHT ? 0xFF262626 : 0xFFFFFFFF, pal.popupText, pal.popupHiBottom,
                pal.popupHiText, pal.hiBorder, (pal.menuText & 0x00FFFFFF) | 0xA0000000);
        if (pal != NIGHT) b.inBorder = 0xFFB5C8E4;
        return b;
    }
    @Override protected int listText(boolean sel) { return pal.menuText; }
    @Override protected int listSubText(boolean sel) { return (pal.menuText & 0x00FFFFFF) | 0xB0000000; }

    private void drawWallpaper(Canvas c, Rect a) {
        p.setColor(0xFF000000); p.setShader(new LinearGradient(0, a.top, 0, a.bottom, pal.wallpaper, pal.wallpaperStops, Shader.TileMode.CLAMP));
        c.drawRect(a, p);
        // the soft light "lenses" of the S60 default wallpaper
        float cx = a.width() * 0.55f, cy = a.top + a.height() * 0.78f;
        p.setColor(0xFF000000); p.setShader(new RadialGradient(cx, cy, a.width() * 0.7f, pal.lens, pal.lens & 0x00FFFFFF, Shader.TileMode.CLAMP));
        rf.set(cx - a.width() * 0.75f, cy - 40, cx + a.width() * 0.75f, cy + 40);
        c.drawOval(rf, p);
        float cx2 = a.width() * 0.2f, cy2 = a.top + a.height() * 0.6f;
        p.setColor(0xFF000000); p.setShader(new RadialGradient(cx2, cy2, 90, pal.lens2, pal.lens2 & 0x00FFFFFF, Shader.TileMode.CLAMP));
        rf.set(cx2 - 110, cy2 - 30, cx2 + 110, cy2 + 30);
        c.drawOval(rf, p);
        p.setShader(null);
    }

    private void drawHighlight(Canvas c, RectF r) {
        p.setColor(0xFF000000); p.setShader(new LinearGradient(0, r.top, 0, r.bottom, pal.hiTop, pal.hiBottom, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, 5, 5, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setColor(pal.hiBorder);
        c.drawRoundRect(r, 5, 5, p);
        p.setStyle(Paint.Style.FILL);
    }

    // ---------------------------------------------------------------- menu grid

    public int gridColumns() { return 3; }

    public int gridRows(Rect a) { return Math.max(1, a.height() / 62); }

    public void drawMenu(Canvas c, Rect a, List<AppEntry> apps, int selected, int firstRow) {
        p.setColor(0xFF000000); p.setShader(new LinearGradient(0, a.top, 0, a.bottom, pal.menuTop, pal.menuBottom, Shader.TileMode.CLAMP));
        c.drawRect(a, p);
        p.setShader(null);

        int cols = gridColumns(), rows = gridRows(a);
        int totalRows = (apps.size() + cols - 1) / cols;
        boolean scroll = totalRows > rows;
        int gw = a.width() - (scroll ? 6 : 0);
        float cw = gw / (float) cols;
        float ch = a.height() / (float) rows;
        for (int r = 0; r < rows; r++) {
            for (int col = 0; col < cols; col++) {
                int idx = (firstRow + r) * cols + col;
                if (idx >= apps.size()) break;
                AppEntry e = apps.get(idx);
                float l = a.left + col * cw, t = a.top + r * ch;
                if (idx == selected) {
                    rf.set(l + 2, t + 2, l + cw - 2, t + ch - 2);
                    drawHighlight(c, rf);
                }
                Bitmap b = icon(e);
                if (b != null) {
                    float ix = l + (cw - 40) / 2f, iy = t + 5;
                    rf.set(ix, iy, ix + 40, iy + 40);
                    c.drawBitmap(b, null, rf, bp);
                }
                tp.setTypeface(idx == selected ? Fonts.BOLD : Fonts.NORMAL);
                tp.setTextSize(11);
                tp.setColor(idx == selected && pal == NIGHT ? 0xFFFFFFFF : pal.menuText);
                String label = TextUtils.ellipsize(e.label, tp, cw - 6, TextUtils.TruncateAt.END).toString();
                c.drawText(label, l + (cw - tp.measureText(label)) / 2f, t + ch - 7, tp);
            }
        }
        if (scroll) drawScrollbar(c, a.right - 5, a.top + 3, a.bottom - 3, rows, totalRows, firstRow);
    }

    private void drawScrollbar(Canvas c, float x, float trackT, float trackB, int visible, int total, int first) {
        rf.set(x, trackT, x + 4, trackB);
        p.setColor(pal.scrollTrack);
        c.drawRoundRect(rf, 2, 2, p);
        float th = (trackB - trackT) * visible / total;
        float ty = trackT + (trackB - trackT - th) * first / Math.max(1, total - visible);
        rf.set(x, ty, x + 4, ty + th);
        p.setColor(pal.scrollThumb);
        c.drawRoundRect(rf, 2, 2, p);
    }

    // ---------------------------------------------------------------- popup / toast

    private static final int POPUP_ROW = 22;

    @Override public int popupRows(Rect a) { return Math.max(1, (a.height() - 14) / POPUP_ROW); }

    @Override
    public void drawPopup(Canvas c, Rect a, String[] items, int selected, int first) {
        int rows = Math.min(items.length, popupRows(a));
        boolean scroll = items.length > rows;
        int rowH = POPUP_ROW, w = scroll ? 176 : 170;
        int h = rows * rowH + 6;
        float l = a.left + 3, b = a.bottom - 2, t = b - h;
        rf.set(l, t, l + w, b);
        p.setColor(0x55000000);
        rf.offset(2, 2);
        c.drawRoundRect(rf, 4, 4, p);
        rf.offset(-2, -2);
        p.setColor(pal.popupBg);
        c.drawRoundRect(rf, 4, 4, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setColor(pal.hiBorder);
        c.drawRoundRect(rf, 4, 4, p);
        p.setStyle(Paint.Style.FILL);
        tp.setTextSize(13);
        float textW = w - 16 - (scroll ? 6 : 0);
        for (int r = 0; r < rows; r++) {
            int i = first + r;
            if (i >= items.length) break;
            float rt = t + 3 + r * rowH;
            if (i == selected) {
                rf.set(l + 3, rt, l + w - 3 - (scroll ? 6 : 0), rt + rowH);
                p.setColor(0xFF000000); p.setShader(new LinearGradient(0, rf.top, 0, rf.bottom, pal.popupHiTop, pal.popupHiBottom, Shader.TileMode.CLAMP));
                c.drawRoundRect(rf, 3, 3, p);
                p.setShader(null);
            }
            tp.setTypeface(i == selected ? Fonts.BOLD : Fonts.NORMAL);
            tp.setColor(i == selected ? pal.popupHiText : pal.popupText);
            String s = TextUtils.ellipsize(items[i], tp, textW, TextUtils.TruncateAt.END).toString();
            c.drawText(s, l + 9, rt + 16, tp);
        }
        if (scroll) drawScrollbar(c, l + w - 7, t + 4, b - 4, rows, items.length, first);
    }

    @Override
    public void drawToast(Canvas c, Rect a, String text) {
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(13);
        float tw = Math.min(a.width() - 20, tp.measureText(text));
        String s = TextUtils.ellipsize(text, tp, tw, TextUtils.TruncateAt.END).toString();
        float cx = a.centerX(), cy = a.centerY();
        rf.set(cx - tw / 2 - 10, cy - 16, cx + tw / 2 + 10, cy + 16);
        p.setColor(pal.popupBg | 0xF0000000);
        c.drawRoundRect(rf, 5, 5, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setColor(pal.hiBorder);
        c.drawRoundRect(rf, 5, 5, p);
        p.setStyle(Paint.Style.FILL);
        tp.setColor(pal.popupText);
        c.drawText(s, cx - tp.measureText(s) / 2, cy + 5, tp);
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
}

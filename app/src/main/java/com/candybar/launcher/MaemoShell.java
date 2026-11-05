package com.candybar.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Nokia N900 / Maemo 5 interface, adapted to portrait 240x320 and keys: dark status bar with the
 * task-switcher button, desktop of translucent shortcut tiles on a wallpaper, black application grid.
 */
public final class MaemoShell extends Shell {
    static final int STATUS_H = 34, SOFT_H = 22;
    private static final String[] SKINS = {"blue", "graphite"};

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    /** Bitmaps get their own paint: {@code p}'s colour alpha would otherwise fade them. */
    private final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rf = new RectF();
    private final Rect src = new Rect();
    private String skin = "blue";
    private int accent = 0xFF2E8BEA;

    public MaemoShell(Context ctx) { super(ctx); }

    @Override public String id() { return Shells.MAEMO; }
    @Override public String name() { return Shells.name(Shells.MAEMO); }
    @Override public String[] skinIds() { return SKINS; }
    @Override public String skinName(String id) { return I18n.t("skin_maemo_" + id); }
    @Override public String skin() { return skin; }

    @Override
    public void setSkin(String id) {
        skin = "graphite".equals(id) ? "graphite" : "blue";
        accent = "graphite".equals(skin) ? 0xFFF0A030 : 0xFF2E8BEA;
    }

    @Override public Screen createHome(ScreenView host) { return new MaemoHomeScreen(host); }

    /** Maemo shares Nokia's icon language: reuse the Ovi icon set. */
    @Override public java.util.Map<String, String> appLabels() {
        return java.util.Collections.singletonMap(BROWSER, "Web");
    }

    @Override protected String iconDir() { return "s60/icons"; }
    @Override public int iconSize() { return 48; }

    @Override public Rect content(int w, int h, boolean titled) { return new Rect(0, STATUS_H, w, h - SOFT_H); }

    int accent() { return accent; }

    // ---------------------------------------------------------------- status bar

    @Override
    public void drawStatus(Canvas c, int w, StatusInfo s, String title) {
        p.setColor(0xFF000000); p.setShader(new LinearGradient(0, 0, 0, STATUS_H, 0xF0303030, 0xF0080808, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, STATUS_H, p);
        p.setShader(null);
        p.setColor(0x30FFFFFF);
        c.drawRect(0, STATUS_H - 1, w, STATUS_H, p);

        float x = 8;
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(15);
        tp.setColor(0xFFFFFFFF);
        String time = clock();
        c.drawText(time, x, 23, tp);
        x += tp.measureText(time) + 7;

        // battery: vertical cell with 4 segments, like the N900
        float bx = x, by = 7;
        p.setColor(0xFFE0E0E0);
        c.drawRect(bx + 3, by, bx + 7, by + 2, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f);
        c.drawRect(bx, by + 2, bx + 10, by + 21, p);
        p.setStyle(Paint.Style.FILL);
        int seg = batteryLevel(s, 4);   // fills up segment by segment while charging
        p.setColor(s.batteryPercent <= 15 ? 0xFFE53935 : 0xFF7CD13A);
        for (int i = 0; i < seg; i++) c.drawRect(bx + 2, by + 17 - i * 4.4f, bx + 8, by + 20 - i * 4.4f, p);
        if (s.charging) {
            p.setColor(0xFFFFE14A);
            c.drawRect(bx + 4, by + 6, bx + 6, by + 16, p);
        }
        x += 15;

        // signal: 4 ascending bars + network generation
        int bars = s.inService ? Math.max(0, Math.min(4, s.signalLevel)) : 0;
        for (int i = 0; i < 4; i++) {
            float bh = 4 + i * 3.5f;
            p.setColor(i < bars ? 0xFFFFFFFF : 0x40FFFFFF);
            c.drawRect(x + i * 4, 26 - bh, x + i * 4 + 3, 26, p);
        }
        tp.setTextSize(9);
        tp.setTypeface(Fonts.BOLD);
        tp.setColor(0xFFFFFFFF);
        if (s.mobileType != null) c.drawText(s.mobileType, x, 9, tp);
        x += 20;
        if (s.hdVoice()) {   // 4G calling (VoLTE) available
            c.drawText("HD", x, 26, tp);
            x += tp.measureText("HD") + 6;
        }
        if (s.showSpeed) {   // ↓ / ↑ speed (Settings > Appearance)
            tp.setTextSize(8);
            String d = "\u2193" + StatusInfo.rate(s.rxRate), u = "\u2191" + StatusInfo.rate(s.txRate);
            c.drawText(d, x, 14, tp);
            c.drawText(u, x, 25, tp);
            x += Math.max(tp.measureText(d), tp.measureText(u)) + 6;
            tp.setTextSize(9);
        }

        // wifi arcs or hotspot
        if (s.apOn || s.wifiSsid != null) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.6f);
            p.setColor(s.apOn ? accent : 0xFFFFFFFF);
            for (int i = 1; i <= 3; i++) {
                float r = i * 3.6f;
                rf.set(x + 7 - r, 24 - r, x + 7 + r, 24 + r);
                c.drawArc(rf, 225, 90, false, p);
            }
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(x + 7, 24, 1.6f, p);
            x += 18;
        }

        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(13);
        tp.setColor(0xFFDDDDDD);
        String op = title != null ? title : (s.inService && s.operator.length() > 0 ? s.operator : I18n.t("no_service"));
        op = TextUtils.ellipsize(op, tp, w - x - 4, TextUtils.TruncateAt.END).toString();
        c.drawText(op, x + 2, 22, tp);
    }

    static String clock() {
        Calendar cal = Calendar.getInstance();
        return String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));
    }

    // ---------------------------------------------------------------- softkeys (the N900 had none; our phone needs labels)

    @Override
    public void drawSoftkeys(Canvas c, int w, int h, String left, String center, String right) {
        int top = h - SOFT_H;
        p.setColor(0xFF000000); p.setShader(new LinearGradient(0, top, 0, h, 0xF0262626, 0xF0000000, Shader.TileMode.CLAMP));
        c.drawRect(0, top, w, h, p);
        p.setShader(null);
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(14);
        tp.setColor(0xFFFFFFFF);
        float base = h - 6;
        if (left != null) c.drawText(left, 6, base, tp);
        if (right != null) c.drawText(right, w - 6 - tp.measureText(right), base, tp);
        if (center != null) drawCenterLabel(c, center, w / 2f, base, tp);
    }

    // ---------------------------------------------------------------- home: wallpaper + shortcut tiles

    private void drawWallpaper(Canvas c, Rect r) {
        Bitmap b = asset("maemo/" + skin + "/wallpaper.png");
        if (b == null) {
            p.setColor(0xFF000000);
            c.drawRect(r, p);
            return;
        }
        float s = Math.max(r.width() / (float) b.getWidth(), r.height() / (float) b.getHeight());
        int sw = Math.round(r.width() / s), sh = Math.round(r.height() / s);
        src.set((b.getWidth() - sw) / 2, (b.getHeight() - sh) / 2, (b.getWidth() + sw) / 2, (b.getHeight() + sh) / 2);
        c.drawBitmap(b, src, r, bp);
    }

    /** Desktop shortcuts: small icon with its label underneath, as on Maemo 5. */
    private static final int SC_ICON = 32, SC_CELL = 50;

    public void drawHome(Canvas c, Rect full, Rect a, List<AppEntry> shortcuts, int focus, StatusInfo s) {
        drawWallpaper(c, full);
        // --- shortcuts, top-left
        float top = a.top + 8;
        for (int i = 0; i < shortcuts.size(); i++) {
            float l = a.left + 6 + i * SC_CELL;
            if (i == focus) focusFrame(c, l + 2, top - 3, l + SC_CELL - 2, top + SC_ICON + 17);
            Bitmap b = icon(shortcuts.get(i));
            if (b != null) {
                float il = l + (SC_CELL - SC_ICON) / 2f;
                rf.set(il, top, il + SC_ICON, top + SC_ICON);
                c.drawBitmap(b, null, rf, bp);
            }
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(10);
            String label = TextUtils.ellipsize(shortcuts.get(i).label, tp, SC_CELL - 6, TextUtils.TruncateAt.END).toString();
            shadow(c, label, l + (SC_CELL - tp.measureText(label)) / 2f, top + SC_ICON + 11);
        }
        // --- clock widget, right side
        Calendar cal = Calendar.getInstance();
        String time = String.format(Locale.US, "%d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));
        String date = I18n.day(cal.get(Calendar.DAY_OF_WEEK)) + " " + String.format(Locale.US, "%02d.%02d.%d",
                cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.YEAR));
        float cw = 132, ch = 64, cl = a.right - cw - 8, ct = top + SC_ICON + 30;
        widget(c, cl, ct, cl + cw, ct + ch, focus == MaemoHomeScreen.CLOCK);
        tp.setTypeface(Fonts.LIGHT);
        tp.setTextSize(36);
        tp.setColor(0xFFFFFFFF);
        c.drawText(time, cl + (cw - tp.measureText(time)) / 2f, ct + 38, tp);
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(11);
        tp.setColor(0xFFCCCCCC);
        c.drawText(date, cl + (cw - tp.measureText(date)) / 2f, ct + 55, tp);
        // --- media widget (while a song is loaded), left of the clock: cover, title, artist (N900 media widget)
        MusicLib.Track song = MusicService.current();
        if (song != null) {
            float ml = a.left + 8, mr = cl - 8, mt = ct, mb = ct + ch + 16;
            widget(c, ml, mt, mr, mb, focus == MaemoHomeScreen.MUSIC);
            float side = 40, il = (ml + mr - side) / 2f, it = mt + 6;
            Bitmap art = MusicLib.albumArt(ctx, song.albumId);
            rf.set(il, it, il + side, it + side);
            if (art != null) c.drawBitmap(art, null, rf, bp);
            else {
                p.setColor(0x30FFFFFF);
                c.drawRoundRect(rf, 4, 4, p);
                p.setColor(accent);
                c.drawCircle(il + 16, it + 28, 5, p);
                c.drawRect(il + 20, it + 10, il + 22.5f, it + 28, p);
                c.drawRect(il + 20, it + 10, il + 29, it + 13, p);
            }
            if (MusicService.playing) {   // small play badge on the cover
                p.setColor(accent);
                c.drawCircle(il + side - 2, it + side - 2, 7, p);
                android.graphics.Path tri = new android.graphics.Path();
                tri.moveTo(il + side - 4.5f, it + side - 6);
                tri.lineTo(il + side + 2.5f, it + side - 2);
                tri.lineTo(il + side - 4.5f, it + side + 2);
                tri.close();
                p.setColor(0xFFFFFFFF);
                c.drawPath(tri, p);
            }
            float mw = mr - ml - 8;
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(11);
            tp.setColor(0xFFFFFFFF);
            String t1 = TextUtils.ellipsize(song.title, tp, mw, TextUtils.TruncateAt.END).toString();
            c.drawText(t1, (ml + mr - tp.measureText(t1)) / 2f, it + side + 15, tp);
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(10);
            tp.setColor(0xFFBBBBBB);
            String t2 = TextUtils.ellipsize(song.artist, tp, mw, TextUtils.TruncateAt.END).toString();
            c.drawText(t2, (ml + mr - tp.measureText(t2)) / 2f, it + side + 28, tp);
        }
        // --- notifications widget (only when there are some), above the connection widget
        float nw = 150, nh = 46, nl = a.left + 8, nt = a.bottom - nh - 10;
        List<CandybarNotifications.Item> notes = CandybarNotifications.items();
        if (!notes.isEmpty()) {
            float mt = nt - nh - 8;
            widget(c, nl, mt, nl + nw, mt + nh, focus == MaemoHomeScreen.NOTIF);
            CandybarNotifications.Item top0 = notes.get(0);
            android.graphics.drawable.Drawable d = null;
            try { d = ctx.getPackageManager().getApplicationIcon(top0.pkg); } catch (Exception ignored) { }
            Bitmap ib = icon(new AppEntry("", null, top0.pkg, d, null));
            if (ib != null) {
                rf.set(nl + 7, mt + 9, nl + 35, mt + 37);
                c.drawBitmap(ib, null, rf, bp);
            }
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(12);
            tp.setColor(0xFFFFFFFF);
            c.drawText(TextUtils.ellipsize(I18n.notifCount(notes.size()), tp, nw - 50, TextUtils.TruncateAt.END).toString(), nl + 42, mt + 19, tp);
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(11);
            tp.setColor(0xFFBBBBBB);
            c.drawText(TextUtils.ellipsize(top0.title, tp, nw - 50, TextUtils.TruncateAt.END).toString(), nl + 42, mt + 36, tp);
        }
        // --- connection widget, bottom-left
        widget(c, nl, nt, nl + nw, nt + nh, focus == MaemoHomeScreen.NET);
        String l1, l2;
        if (s.apOn) {
            l1 = I18n.t("hotspot") + ": " + (s.apSsid == null ? "" : s.apSsid);
            long[] b = HotspotInfo.sessionBytes(ctx);
            l2 = s.apClients + " " + I18n.t("devices") + " \u00B7 " + HotspotInfo.size(b[0] + b[1]);
        } else {
            l1 = !s.wifiOn ? I18n.t("wifi_off") : s.wifiSsid != null ? "Wi-Fi: " + s.wifiSsid : I18n.t("wifi_none");
            l2 = s.inService ? s.operator + (s.mobileType != null ? " · " + s.mobileType : "") : I18n.t("no_service");
        }
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(12);
        tp.setColor(0xFFFFFFFF);
        c.drawText(TextUtils.ellipsize(l1, tp, nw - 16, TextUtils.TruncateAt.END).toString(), nl + 8, nt + 19, tp);
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(11);
        tp.setColor(0xFFBBBBBB);
        c.drawText(TextUtils.ellipsize(l2, tp, nw - 16, TextUtils.TruncateAt.END).toString(), nl + 8, nt + 36, tp);
    }

    /** Maemo 5 desktop widget: translucent dark rounded box with a faint rim (accent rim when focused). */
    private void widget(Canvas c, float l, float t, float r, float b, boolean focused) {
        rf.set(l, t, r, b);
        p.setColor(0xA0101010);
        c.drawRoundRect(rf, 8, 8, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(focused ? 2.5f : 1f);
        p.setColor(focused ? accent : 0x40FFFFFF);
        c.drawRoundRect(rf, 8, 8, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void focusFrame(Canvas c, float l, float t, float r, float b) {
        rf.set(l, t, r, b);
        p.setColor((accent & 0x00FFFFFF) | 0x50000000);
        c.drawRoundRect(rf, 6, 6, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setColor(accent);
        c.drawRoundRect(rf, 6, 6, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void shadow(Canvas c, String text, float x, float y) {
        tp.setColor(0xC0000000);
        c.drawText(text, x + 1, y + 1, tp);
        tp.setColor(0xFFFFFFFF);
        c.drawText(text, x, y, tp);
    }

    // ---------------------------------------------------------------- lists (notification centre)

    @Override protected void drawListBackground(Canvas c, Rect full, Rect a) {
        p.setColor(0xFF000000);
        c.drawRect(a, p);
    }

    @Override protected void drawListHighlight(Canvas c, RectF r) {
        p.setColor((accent & 0x00FFFFFF) | 0x60000000);
        c.drawRoundRect(r, 6, 6, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setColor(accent);
        c.drawRoundRect(r, 6, 6, p);
        p.setStyle(Paint.Style.FILL);
    }

    @Override protected int listText(boolean sel) { return 0xFFFFFFFF; }

    @Override public BubbleStyle bubbleStyle() {
        return new BubbleStyle(0xFF2B2B2B, 0xFFFFFFFF, darker(accent), 0xFFFFFFFF, accent, 0xFF9A9A9A);
    }
    @Override protected int listSubText(boolean sel) { return 0xFFAAAAAA; }

    // ---------------------------------------------------------------- application menu (black grid)

    public static final int MENU_COLS = 3;

    public int menuRows(Rect a) { return Math.max(1, a.height() / 82); }

    public void drawMenu(Canvas c, Rect a, List<AppEntry> apps, int selected, int firstRow) {
        p.setColor(0xFF000000);
        c.drawRect(a, p);
        int rows = menuRows(a);
        int totalRows = (apps.size() + MENU_COLS - 1) / MENU_COLS;
        boolean scroll = totalRows > rows;
        float cw = (a.width() - (scroll ? 6 : 0)) / (float) MENU_COLS, ch = a.height() / (float) rows;
        for (int r = 0; r < rows; r++) {
            for (int col = 0; col < MENU_COLS; col++) {
                int idx = (firstRow + r) * MENU_COLS + col;
                if (idx >= apps.size()) break;
                float l = a.left + col * cw, t = a.top + r * ch;
                if (idx == selected) {
                    rf.set(l + 3, t + 3, l + cw - 3, t + ch - 3);
                    p.setColor(0xFF000000); p.setShader(new LinearGradient(0, rf.top, 0, rf.bottom, 0xFF4A4A4A, 0xFF1C1C1C, Shader.TileMode.CLAMP));
                    c.drawRoundRect(rf, 8, 8, p);
                    p.setShader(null);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(1.5f);
                    p.setColor(accent);
                    c.drawRoundRect(rf, 8, 8, p);
                    p.setStyle(Paint.Style.FILL);
                }
                Bitmap b = icon(apps.get(idx));
                if (b != null) {
                    rf.set(l + (cw - 46) / 2, t + 8, l + (cw + 46) / 2, t + 54);
                    c.drawBitmap(b, null, rf, bp);
                }
                tp.setTypeface(Fonts.NORMAL);
                tp.setTextSize(12);
                tp.setColor(0xFFFFFFFF);
                String label = TextUtils.ellipsize(apps.get(idx).label, tp, cw - 6, TextUtils.TruncateAt.END).toString();
                c.drawText(label, l + (cw - tp.measureText(label)) / 2, t + ch - 10, tp);
            }
        }
        if (scroll) {
            float x = a.right - 5, tt = a.top + 4, bb = a.bottom - 4;
            rf.set(x, tt, x + 3, bb);
            p.setColor(0x40FFFFFF);
            c.drawRoundRect(rf, 2, 2, p);
            float th = (bb - tt) * rows / totalRows;
            float ty = tt + (bb - tt - th) * firstRow / Math.max(1, totalRows - rows);
            rf.set(x, ty, x + 3, ty + th);
            p.setColor(accent);
            c.drawRoundRect(rf, 2, 2, p);
        }
    }

    // ---------------------------------------------------------------- popup / banner

    private static final int POPUP_ROW = 26;

    @Override public int popupRows(Rect a) { return Math.max(1, (a.height() - 16) / POPUP_ROW); }

    @Override
    public void drawPopup(Canvas c, Rect a, String[] items, int selected, int first) {
        // dim the screen like Maemo dialogs
        p.setColor(0x99000000);
        c.drawRect(a, p);
        int rows = Math.min(items.length, popupRows(a));
        float l = a.left + 6, r = a.right - 6, b = a.bottom - 4, t = b - rows * POPUP_ROW - 10;
        rf.set(l, t, r, b);
        p.setColor(0xFF000000); p.setShader(new LinearGradient(0, t, 0, b, 0xFF3A3A3A, 0xFF1A1A1A, Shader.TileMode.CLAMP));
        c.drawRoundRect(rf, 8, 8, p);
        p.setShader(null);
        for (int i = 0; i < rows; i++) {
            int idx = first + i;
            float rt = t + 5 + i * POPUP_ROW;
            boolean sel = idx == selected;
            if (sel) {
                rf.set(l + 4, rt, r - 4, rt + POPUP_ROW);
                p.setColor(0xFF000000); p.setShader(new LinearGradient(0, rf.top, 0, rf.bottom, accent, darker(accent), Shader.TileMode.CLAMP));
                c.drawRoundRect(rf, 6, 6, p);
                p.setShader(null);
            }
            tp.setTypeface(sel ? Fonts.BOLD : Fonts.NORMAL);
            tp.setTextSize(14);
            tp.setColor(0xFFFFFFFF);
            String s = TextUtils.ellipsize(items[idx], tp, r - l - 24, TextUtils.TruncateAt.END).toString();
            c.drawText(s, l + 12, rt + 18, tp);
        }
    }

    private static int darker(int c) {
        return 0xFF000000 | ((((c >> 16) & 0xFF) * 6 / 10) << 16) | ((((c >> 8) & 0xFF) * 6 / 10) << 8) | ((c & 0xFF) * 6 / 10);
    }

    /** Maemo "information banner": a dark strip across the top of the content. */
    @Override
    public void drawToast(Canvas c, Rect a, String text) {
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(14);
        String s = TextUtils.ellipsize(text, tp, a.width() - 20, TextUtils.TruncateAt.END).toString();
        rf.set(a.left, a.top, a.right, a.top + 34);
        p.setColor(0xE0101010);
        c.drawRect(rf, p);
        p.setColor(accent);
        c.drawRect(a.left, a.top + 33, a.right, a.top + 34, p);
        tp.setColor(0xFFFFFFFF);
        c.drawText(s, a.left + 10, a.top + 22, tp);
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

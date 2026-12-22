package com.candybar.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.Calendar;
import java.util.List;

/**
 * Sony Ericsson interface (2005-2006 feature phones, W810i / K750 layout): status row with the real
 * SE signal/battery icons, title bar, 3x4 desktop of categories, list screens. Colours and images come
 * from a {@link SeSkin} (Theme.xml).
 */
public final class SeShell extends Shell {
    static final int STATUS_H = 22, TITLE_H = 26, SOFT_H = 24, LIST_ROW = 30;
    static final int WALL_STANDBY = 0, WALL_DESKTOP = 1, WALL_LIST = 2;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint tp = new TextPaint(Fonts.TEXT);
    /** Bitmaps get their own paint: {@code p}'s colour alpha would otherwise fade them. */
    private final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rf = new RectF();
    private final Rect src = new Rect();
    private SeSkin skin;

    public SeShell(Context ctx) {
        super(ctx);
        skin = new SeSkin(ctx, SeSkin.IDS[0]);
    }

    @Override public String id() { return Shells.SE; }
    @Override public String name() { return Shells.name(Shells.SE); }
    @Override public String[] skinIds() { return SeSkin.available(ctx); }
    @Override public String skinName(String id) { return SeSkin.name(id); }
    @Override public String skin() { return skin.id; }

    @Override
    public void setSkin(String id) {
        for (String s : SeSkin.available(ctx)) {
            if (s.equals(id)) { skin = new SeSkin(ctx, id); return; }
        }
        skin = new SeSkin(ctx, SeSkin.IDS[0]);
    }

    @Override public Screen createMenu(ScreenView host) { return new SeDesktopScreen(host); }
    @Override public Screen createHome(ScreenView host) { return new SeStandbyScreen(host); }

    /** No SE per-app icons: list rows use the apps' own icons. */
    @Override public java.util.Map<String, String> appLabels() {
        return java.util.Collections.singletonMap(BROWSER, I18n.t("se_internet"));
    }

    @Override protected String iconDir() { return "se/icons"; }
    @Override public int iconSize() { return 24; }

    @Override
    public Rect content(int w, int h, boolean titled) {
        return new Rect(0, STATUS_H + (titled ? TITLE_H : 0), w, h - SOFT_H);
    }

    // ---------------------------------------------------------------- skin colours

    int bg() { return skin.color(0xFF404040, "Background", "Desktop"); }
    int text() { return skin.color(0xFFFFFFFF, "Text", "Title_text"); }
    int titleText() { return skin.color(0xFFFFFFFF, "Title_text", "Desktop_title_text"); }
    int highlight() { return skin.color(0xFFFF8000, "Highlight"); }
    int highlightText() { return skin.color(0xFFFFFFFF, "Highlight_text"); }

    private static boolean light(int c) {
        return (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000 > 140;
    }

    // ---------------------------------------------------------------- bitmaps

    /** Scale to cover {@code dst}, cropping the overflow (wallpapers were drawn for 176x220). */
    private void cover(Canvas c, Bitmap b, Rect dst) {
        float s = Math.max(dst.width() / (float) b.getWidth(), dst.height() / (float) b.getHeight());
        int sw = Math.round(dst.width() / s), sh = Math.round(dst.height() / s);
        int sx = (b.getWidth() - sw) / 2, sy = (b.getHeight() - sh) / 2;
        src.set(sx, sy, sx + sw, sy + sh);
        c.drawBitmap(b, src, dst, bp);
    }

    private void stretch(Canvas c, Bitmap b, float l, float t, float r, float bo) {
        rf.set(l, t, r, bo);
        c.drawBitmap(b, null, rf, bp);
    }

    /** Fit inside a box keeping aspect, centred at (cx, cy). */
    private void fit(Canvas c, Bitmap b, float cx, float cy, float maxW, float maxH) {
        float s = Math.min(maxW / b.getWidth(), maxH / b.getHeight());
        float w = b.getWidth() * s, h = b.getHeight() * s;
        rf.set(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2);
        c.drawBitmap(b, null, rf, bp);
    }

    @Override protected void drawThemeWallpaper(Canvas c, Rect r) { drawWallpaper(c, r, WALL_STANDBY); }

    @Override protected int[] wallpaperColors() {
        int base = bg();
        return new int[]{darken(base, 0.35f), base, lighten(base, 0.35f)};
    }

    public void drawWallpaper(Canvas c, Rect r, int kind) {
        Bitmap b;
        if (kind == WALL_STANDBY) b = skin.image("Standby_image", "Desktop_image", "Background_image");
        else if (kind == WALL_DESKTOP) b = skin.image("Desktop_image", "Background_image");
        else b = skin.image("Background_image", "Desktop_image");
        if (b != null) {
            int shift = kind == WALL_STANDBY ? skin.standbyShift() : 0;
            if (shift > 0) {
                p.setColor(b.getPixel(0, 0) | 0xFF000000); // gap above takes the image's own edge colour
                c.drawRect(r, p);
                c.save();
                c.clipRect(r);
                cover(c, b, new Rect(r.left, r.top + shift, r.right, r.bottom + shift));
                c.restore();
            } else {
                cover(c, b, r);
            }
            return;
        }
        int base = bg();
        p.setColor(0xFF000000); p.setShader(new RadialGradient(r.centerX(), r.top + r.height() * 0.35f, r.height() * 0.8f,
                lighten(base, 0.25f), darken(base, 0.3f), Shader.TileMode.CLAMP));
        c.drawRect(r, p);
        p.setShader(null);
    }

    private static int lighten(int c, float f) {
        return Color.rgb(Color.red(c) + Math.round((255 - Color.red(c)) * f),
                Color.green(c) + Math.round((255 - Color.green(c)) * f), Color.blue(c) + Math.round((255 - Color.blue(c)) * f));
    }

    private static int darken(int c, float f) {
        return Color.rgb(Math.round(Color.red(c) * (1 - f)), Math.round(Color.green(c) * (1 - f)), Math.round(Color.blue(c) * (1 - f)));
    }

    // ---------------------------------------------------------------- status + title

    @Override
    public void drawStatus(Canvas c, int w, StatusInfo s, String title) {
        Bitmap bar = skin.image("Statusbar_image");
        if (bar != null) stretch(c, bar, 0, 0, w, STATUS_H);
        int rssi = s.inService ? Math.max(0, Math.min(5, Math.round(s.signalLevel * 5f / 4f))) : 0;
        Bitmap sig = asset("se/icons/rssi" + rssi + ".png");
        if (sig != null) fit(c, sig, 15, STATUS_H / 2f, 28, 20);
        if (s.hdVoice()) {   // 4G calling (VoLTE) available
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(9);
            int col = skin.color(titleText(), "Statusbar_clock");
            outlined(c, "HD", 31, 15, col, bar != null ? 0 : outlineFor(col));
        }
        // charging: the SE battery icons fill up one by one (bat0 → bat10) and start over; full: the charging icon
        Bitmap bat = asset(s.charging && s.full ? "se/icons/bat_charging.png" : "se/icons/bat" + batteryLevel(s, 10) + ".png");
        if (bat != null) fit(c, bat, w - 19, STATUS_H / 2f, 34, 20);
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(12);
        String time = TimeFmt.now();
        outlined(c, time, (w - tp.measureText(time)) / 2f, 16,
                skin.color(titleText(), "Statusbar_clock"), bar != null ? 0 : outlineFor(skin.color(titleText(), "Statusbar_clock")));
        if (s.showSpeed) {   // ↓ / ↑ speed between the clock and the battery (Settings > Appearance)
            int col = skin.color(titleText(), "Statusbar_clock");
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(8);
            String d = "\u2193" + StatusInfo.rate(s.rxRate), u = "\u2191" + StatusInfo.rate(s.txRate);
            float x = w - 40 - Math.max(tp.measureText(d), tp.measureText(u));
            outlined(c, d, x, 10, col, bar != null ? 0 : outlineFor(col));
            outlined(c, u, x, 19, col, bar != null ? 0 : outlineFor(col));
            tp.setTextSize(12);
        }

        if (title != null) {
            int t = STATUS_H, b = STATUS_H + TITLE_H;
            Bitmap tb = skin.image("Title_image", "Title_small_image");
            if (tb != null) stretch(c, tb, 0, t, w, b);
            else {
                int col = skin.color(darken(highlight(), 0.15f), "Title", "Highlight");
                p.setColor(0xFF000000); p.setShader(new LinearGradient(0, t, 0, b, lighten(col, 0.2f), darken(col, 0.15f), Shader.TileMode.CLAMP));
                c.drawRect(0, t, w, b, p);
                p.setShader(null);
            }
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(16);
            String tt = TextUtils.ellipsize(title, tp, w - 16, TextUtils.TruncateAt.END).toString();
            int col = skin.color(titleText(), "Title_text", "Desktop_title_text");
            tp.setColor(col);
            c.drawText(tt, (w - tp.measureText(tt)) / 2f, b - 7, tp);
        }
    }

    private static int outlineFor(int textColor) { return light(textColor) ? 0x90000000 : 0x90FFFFFF; }

    /** Text with a 1px outline (SE standby style). outline 0 = none. */
    private void outlined(Canvas c, String s, float x, float y, int color, int outline) {
        if (outline != 0) {
            tp.setStyle(Paint.Style.STROKE);
            tp.setStrokeWidth(2.5f);
            tp.setColor(outline);
            c.drawText(s, x, y, tp);
            tp.setStyle(Paint.Style.FILL);
        }
        tp.setColor(color);
        c.drawText(s, x, y, tp);
    }

    /** The standby clock, with a small AM / PM behind it in 12-hour format. */
    private void bigClock(Canvas c, Calendar now, float cx, float y, int color, int outline) {
        int h = now.get(Calendar.HOUR_OF_DAY);
        String d = TimeFmt.digits(h, now.get(Calendar.MINUTE)), s = TimeFmt.suffix(h);
        float dw = tp.measureText(d);
        tp.setTextSize(16);
        float sw = s.isEmpty() ? 0 : tp.measureText(s) + 5;
        tp.setTextSize(54);
        outlined(c, d, cx - (dw + sw) / 2f, y, color, outline);
        tp.setTextSize(16);
        if (sw > 0) outlined(c, s, cx - (dw + sw) / 2f + dw + 5, y, color, outline);
    }

    // ---------------------------------------------------------------- softkeys

    @Override
    public void drawSoftkeys(Canvas c, int w, int h, String left, String center, String right) {
        int top = h - SOFT_H;
        int col = skin.color(0xFFFFFFFF, "Softkey_text_left", "Softkeys_text", "Title_text");
        Bitmap b = skin.image("Softkeys_image", "Softkey_image");
        if (b != null) stretch(c, b, 0, top, w, h);
        else {
            int shade = light(col) ? 0x70000000 : 0x80FFFFFF;
            p.setColor(0xFF000000); p.setShader(new LinearGradient(0, top, 0, h, shade & 0x00FFFFFF, shade, Shader.TileMode.CLAMP));
            c.drawRect(0, top, w, h, p);
            p.setShader(null);
        }
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(14);
        tp.setColor(col);
        float base = h - 7;
        if (left != null) c.drawText(left, 6, base, tp);
        if (right != null) c.drawText(right, w - 6 - tp.measureText(right), base, tp);
        if (center != null) drawCenterLabel(c, center, w / 2f, base, tp);
    }

    // ---------------------------------------------------------------- standby

    public void drawStandby(Canvas c, Rect full, StatusInfo s) {
        drawStandbyBackground(c, full);
        int w = full.width();
        int opCol = skin.color(0xFFFFFFFF, "Standby_operatorname_text", "Home_screen_text", "Title_text");
        int opOut = skin.color(outlineFor(opCol), "Standby_operatorname_outline");
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(17);
        String op = s.inService && s.operator.length() > 0 ? s.operator : I18n.t("no_service");
        op = TextUtils.ellipsize(op, tp, w - 20, TextUtils.TruncateAt.END).toString();
        outlined(c, op, (w - tp.measureText(op)) / 2f, STATUS_H + 26, opCol, opOut);

        int tCol = skin.color(0xFFFFFFFF, "Standby_time");
        int tOut = skin.color(outlineFor(tCol), "Standby_time_outline");
        if (tOut == tCol) tOut = outlineFor(tCol); // Walkman draws orange-on-orange; keep it legible
        tp.setTypeface(Fonts.CONDENSED_BOLD);
        tp.setTextSize(54);
        Calendar now = Calendar.getInstance();
        bigClock(c, now, w / 2f, STATUS_H + 100, tCol, tOut);

        Calendar cal = Calendar.getInstance();
        String date = TimeFmt.date(cal);
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(14);
        outlined(c, date, (w - tp.measureText(date)) / 2f, STATUS_H + 124, opCol, opOut);

        String net = s.apOn ? s.hotspotLine()
                : !s.wifiOn ? I18n.t("wifi_off") : s.wifiSsid != null ? "Wi-Fi: " + s.wifiSsid : I18n.t("wifi_none");
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(12);
        net = TextUtils.ellipsize(net, tp, w - 20, TextUtils.TruncateAt.END).toString();
        outlined(c, net, (w - tp.measureText(net)) / 2f, full.bottom - SOFT_H - 10, opCol, opOut);

        // Walkman track line while a song is loaded (W810i shows the track on standby); joystick up opens the player
        int n = CandybarNotifications.items().size();
        String song = MusicService.standbyText();
        if (song != null) {
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(13);
            String t = TextUtils.ellipsize("\u25B2 " + song, tp, w - 20, TextUtils.TruncateAt.END).toString();
            outlined(c, t, (w - tp.measureText(t)) / 2f, full.bottom - SOFT_H - (n > 0 ? 50 : 30), opCol, opOut);
        }
        // pending notifications, like the SE "new events" line; joystick down opens them
        if (n > 0) {
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(13);
            String t = TextUtils.ellipsize(I18n.notifCount(n) + "  \u25BC", tp, w - 20, TextUtils.TruncateAt.END).toString();
            outlined(c, t, (w - tp.measureText(t)) / 2f, full.bottom - SOFT_H - 30, opCol, opOut);
        }
    }

    // ---------------------------------------------------------------- Walkman player (now playing)

    private static final int WM_ORANGE = 0xFFFF7A00, WM_GREY = 0xFF9A9A9A;

    /**
     * The Sony Ericsson Walkman player look (W800/W810 era), whatever the SE theme: black, orange accents,
     * WALKMAN header, cover with reflection, title / artist / album, orange progress and transport.
     */
    @Override public boolean nowPlayingFullScreen() { return true; }

    @Override
    public void drawNowPlaying(Canvas c, Rect full, Rect a, NowPlaying np) {
        npP.setShader(new LinearGradient(0, full.top, 0, full.bottom, 0xFF1C1C1C, 0xFF000000, Shader.TileMode.CLAMP));
        c.drawRect(full, npP);
        npP.setShader(null);
        // header: clock, WALKMAN wordmark, battery; thin orange rule
        npT.setTypeface(Fonts.CONDENSED_BOLD);
        npT.setTextSize(15);
        npT.setColor(WM_ORANGE);
        String wm = "W A L K M A N";
        c.drawText(wm, a.left + (a.width() - npT.measureText(wm)) / 2f, a.top + 16, npT);
        npT.setTypeface(Fonts.NORMAL);
        npT.setTextSize(11);
        npT.setColor(WM_GREY);
        c.drawText(TimeFmt.now(), a.left + 8, a.top + 15, npT);
        if (np.status != null) {
            String bat = np.status.batteryPercent + "%";
            c.drawText(bat, a.right - 8 - npT.measureText(bat), a.top + 15, npT);
        }
        npP.setColor(WM_ORANGE);
        c.drawRect(a.left + 10, a.top + 22, a.right - 10, a.top + 23, npP);
        // softkeys: orange on black above a thin rule
        npP.setColor(0x60FF7A00);
        c.drawRect(a.left, a.bottom - 22, a.right, a.bottom - 21, npP);
        npT.setTypeface(Fonts.BOLD);
        npT.setTextSize(13);
        npT.setColor(WM_ORANGE);
        if (np.left != null) c.drawText(np.left, a.left + 6, a.bottom - 6, npT);
        if (np.center != null) c.drawText(np.center, a.centerX() - npT.measureText(np.center) / 2f, a.bottom - 6, npT);
        if (np.right != null) c.drawText(np.right, a.right - 6 - npT.measureText(np.right), a.bottom - 6, npT);
        // cover on the left with a fading reflection
        float cs = 84, cl = a.left + 10, ct = a.top + 32;
        nrf.set(cl, ct, cl + cs, ct + cs);
        drawCover(c, np.art, WM_ORANGE, WM_GREY);
        npP.setStyle(Paint.Style.STROKE);
        npP.setStrokeWidth(1f);
        npP.setColor(0x80FF7A00);
        c.drawRect(nrf, npP);
        npP.setStyle(Paint.Style.FILL);
        if (np.art != null) {
            c.save();
            c.clipRect(cl, ct + cs + 2, cl + cs, ct + cs + 22);
            c.scale(1, -1, 0, ct + cs + 1);
            nrf.set(cl, ct, cl + cs, ct + cs);
            npP.setAlpha(70);
            c.drawBitmap(np.art, null, nrf, npP);
            npP.setAlpha(255);
            c.restore();
        }
        npP.setShader(new LinearGradient(0, ct + cs + 2, 0, ct + cs + 22, 0x00000000, 0xFF0A0A0A, Shader.TileMode.CLAMP));
        c.drawRect(cl, ct + cs + 2, cl + cs, ct + cs + 22, npP);
        npP.setShader(null);
        // text block right of the cover
        float tx = cl + cs + 10, tw = a.right - 8 - tx;
        npT.setTypeface(Fonts.BOLD);
        npT.setTextSize(14);
        npT.setColor(0xFFFFFFFF);
        lines(c, np.title, tx, ct + 14, tw, 2, 16);
        npT.setTypeface(Fonts.NORMAL);
        npT.setTextSize(12);
        npT.setColor(WM_ORANGE);
        c.drawText(TextUtils.ellipsize(np.artist, npT, tw, TextUtils.TruncateAt.END).toString(), tx, ct + 52, npT);
        npT.setTextSize(11);
        npT.setColor(WM_GREY);
        c.drawText(TextUtils.ellipsize(np.album == null ? "" : np.album, npT, tw, TextUtils.TruncateAt.END).toString(), tx, ct + 68, npT);
        if (np.count > 0) {
            npT.setTextSize(10);
            c.drawText(np.index + " / " + np.count, tx, ct + 84, npT);
        }
        // progress + times
        float py = ct + cs + 34;
        progress(c, a.left + 12, a.right - 12, py, np, WM_ORANGE, WM_GREY);
        npT.setTypeface(Fonts.NORMAL);
        npT.setTextSize(10);
        npT.setColor(WM_GREY);
        c.drawText(MusicDraw.time(np.position), a.left + 12, py + 15, npT);
        String d = MusicDraw.time(np.duration);
        c.drawText(d, a.right - 12 - npT.measureText(d), py + 15, npT);
        // transport in orange, modes on the left
        transport(c, a.centerX(), py + 38, np.playing, WM_ORANGE, WM_ORANGE);
        modes(c, a.left + 16, py + 38, np, WM_ORANGE, WM_GREY);
        if (np.volume >= 0) volumeBar(c, a, np, WM_ORANGE, WM_GREY);
    }

    /** Wraps text over up to maxLines lines (word wrap, last line ellipsized). */
    private void lines(Canvas c, String s, float x, float y, float w, int maxLines, float lh) {
        String rest = s == null ? "" : s;
        for (int i = 0; i < maxLines && !rest.isEmpty(); i++) {
            int n = npT.breakText(rest, true, w, null);
            if (i == maxLines - 1 || n >= rest.length()) {
                c.drawText(TextUtils.ellipsize(rest, npT, w, TextUtils.TruncateAt.END).toString(), x, y + i * lh, npT);
                return;
            }
            int sp = rest.lastIndexOf(' ', n);
            if (sp <= 0) sp = n;
            c.drawText(rest.substring(0, sp), x, y + i * lh, npT);
            rest = rest.substring(sp).trim();
        }
    }

    // ---------------------------------------------------------------- lists (notification centre)

    @Override protected void drawListBackground(Canvas c, Rect full, Rect a) { drawWallpaper(c, full, WALL_LIST); }

    @Override protected void drawListHighlight(Canvas c, RectF r) {
        Bitmap hl = skin.image("Highlight_image", "Highlight_small_image");
        if (hl != null) stretch(c, hl, r.left, r.top, r.right, r.bottom);
        else {
            p.setColor(highlight());
            c.drawRoundRect(r, 4, 4, p);
        }
    }

    @Override protected int listText(boolean sel) { return sel ? highlightText() : text(); }

    @Override public BubbleStyle bubbleStyle() {
        int t = text(), b = bg();
        boolean lightBg = (0.299 * Color.red(b) + 0.587 * Color.green(b) + 0.114 * Color.blue(b)) > 128;
        // light themes: white incoming bubbles with dark text and a faint outline; dark themes: translucent black
        BubbleStyle st = new BubbleStyle(lightBg ? 0xFFFFFFFF : 0xC0000000, lightBg ? 0xFF222222 : 0xFFFFFFFF,
                highlight(), highlightText(), highlight(), (t & 0x00FFFFFF) | 0xB0000000);
        if (lightBg) st.inBorder = (highlight() & 0x00FFFFFF) | 0x70000000;
        return st;
    }
    @Override protected int listSubText(boolean sel) { return ((sel ? highlightText() : text()) & 0x00FFFFFF) | 0xB0000000; }

    // ---------------------------------------------------------------- desktop (3x4 categories)

    public void drawDesktop(Canvas c, Rect full, Rect a, int selected) {
        drawWallpaper(c, full, WALL_DESKTOP);
        float cw = a.width() / 3f, ch = a.height() / 4f;
        for (int i = 0; i < SeCategories.IDS.length; i++) {
            float cx = a.left + (i % 3) * cw + cw / 2, cy = a.top + (i / 3) * ch + ch / 2;
            String id = SeCategories.IDS[i];
            if (i == selected) continue;
            Bitmap b = asset("se/icons/" + id + ".png");
            if (b != null) fit(c, b, cx, cy, cw - 18, ch - 18);
            else label(c, id, cx, cy, cw, false);
        }
        // selected last so its enlarged icon may overlap neighbours, like the phone
        float cx = a.left + (selected % 3) * cw + cw / 2, cy = a.top + (selected / 3) * ch + ch / 2;
        Bitmap hl = skin.image("Desktop_higlight_image", "Desktop_highlight_image");
        if (hl != null) stretch(c, hl, cx - cw / 2 + 1, cy - ch / 2 + 1, cx + cw / 2 - 1, cy + ch / 2 - 1);
        else {
            int h = highlight();
            p.setColor(0xFF000000); p.setShader(new RadialGradient(cx, cy, cw * 0.55f, (h & 0x00FFFFFF) | 0x90000000, h & 0x00FFFFFF, Shader.TileMode.CLAMP));
            rf.set(cx - cw / 2, cy - ch / 2, cx + cw / 2, cy + ch / 2);
            c.drawOval(rf, p);
            p.setShader(null);
        }
        String id = SeCategories.IDS[selected];
        Bitmap sel = asset("se/icons/" + id + "_sel.png");
        if (sel != null) fit(c, sel, cx, cy, cw + 6, ch + 4);
        else {
            Bitmap b = asset("se/icons/" + id + ".png");
            if (b != null) fit(c, b, cx, cy, cw - 2, ch - 2);
            else label(c, id, cx, cy, cw, true);
        }
    }

    /** Built without the icon pack: the category's name in its cell instead of an icon. */
    private void label(Canvas c, String id, float cx, float cy, float cw, boolean sel) {
        tp.setTypeface(sel ? Fonts.BOLD : Fonts.NORMAL);
        tp.setTextSize(sel ? 12 : 10);
        tp.setColor(sel ? highlightText() : text());
        String t = android.text.TextUtils.ellipsize(SeCategories.name(id), tp, cw - 6, android.text.TextUtils.TruncateAt.END).toString();
        c.drawText(t, cx - tp.measureText(t) / 2f, cy + 4, tp);
    }

    // ---------------------------------------------------------------- list

    public int listRows(Rect a) { return Math.max(1, a.height() / LIST_ROW); }

    public void drawList(Canvas c, Rect full, Rect a, List<AppEntry> items, int selected, int first) {
        drawWallpaper(c, full, WALL_LIST);
        int rows = Math.min(items.size() - first, listRows(a));
        boolean scroll = items.size() > listRows(a);
        float right = a.right - (scroll ? 8 : 0);
        Bitmap hl = skin.image("Highlight_image", "Highlight_small_image");
        for (int r = 0; r < rows; r++) {
            int i = first + r;
            AppEntry e = items.get(i);
            float t = a.top + r * LIST_ROW;
            boolean sel = i == selected;
            if (sel) {
                if (hl != null) stretch(c, hl, a.left + 2, t + 1, right - 2, t + LIST_ROW - 1);
                else {
                    p.setColor(highlight());
                    rf.set(a.left + 2, t + 1, right - 2, t + LIST_ROW - 1);
                    c.drawRoundRect(rf, 4, 4, p);
                }
            }
            Bitmap b = icon(e);
            if (b != null) fit(c, b, a.left + 18, t + LIST_ROW / 2f, 24, 24);
            tp.setTypeface(sel ? Fonts.BOLD : Fonts.NORMAL);
            tp.setTextSize(15);
            tp.setColor(sel ? highlightText() : text());
            String s = TextUtils.ellipsize(e.label, tp, right - a.left - 42, TextUtils.TruncateAt.END).toString();
            c.drawText(s, a.left + 36, t + LIST_ROW / 2f + 5, tp);
        }
        if (scroll) drawScrollbar(c, a.right - 6, a.top + 3, a.bottom - 3, listRows(a), items.size(), first,
                skin.color(0xFF808080, "Scrollbar_background"), skin.color(highlight(), "Scrollbar_slider"));
    }

    private void drawScrollbar(Canvas c, float x, float t, float b, int visible, int total, int first, int track, int thumb) {
        rf.set(x, t, x + 4, b);
        p.setColor((track & 0x00FFFFFF) | 0xA0000000);
        c.drawRoundRect(rf, 2, 2, p);
        float th = Math.max(8, (b - t) * visible / total);
        float ty = t + (b - t - th) * first / Math.max(1, total - visible);
        rf.set(x, ty, x + 4, ty + th);
        p.setColor(thumb);
        c.drawRoundRect(rf, 2, 2, p);
    }

    // ---------------------------------------------------------------- popup / toast

    private static final int POPUP_ROW = 24;

    @Override public int popupRows(Rect a) { return Math.max(1, (a.height() - 16) / POPUP_ROW); }

    private void popupBox(Canvas c, RectF box) {
        p.setColor(0x60000000);
        rf.set(box.left + 2, box.top + 2, box.right + 2, box.bottom + 2);
        c.drawRoundRect(rf, 5, 5, p);
        Bitmap bg = skin.image("Popup_image");
        if (bg != null) stretch(c, bg, box.left, box.top, box.right, box.bottom);
        else {
            p.setColor(skin.color(0xFFFFFFFF, "Popup"));
            c.drawRoundRect(box, 5, 5, p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setColor(skin.color(highlight(), "Popup_frame"));
        c.drawRoundRect(box, 5, 5, p);
        p.setStyle(Paint.Style.FILL);
    }

    @Override
    public void drawPopup(Canvas c, Rect a, String[] items, int selected, int first) {
        int rows = Math.min(items.length, popupRows(a));
        boolean scroll = items.length > rows;
        float l = a.left + 10, r = a.right - 10, b = a.bottom - 4, t = b - rows * POPUP_ROW - 8;
        RectF box = new RectF(l, t, r, b);
        popupBox(c, box);
        Bitmap hl = skin.image("Popup_highlight_image");
        float right = r - (scroll ? 10 : 4);
        for (int i = 0; i < rows; i++) {
            int idx = first + i;
            float rt = t + 4 + i * POPUP_ROW;
            boolean sel = idx == selected;
            if (sel) {
                if (hl != null) stretch(c, hl, l + 4, rt, right, rt + POPUP_ROW);
                else {
                    p.setColor(skin.color(highlight(), "Popup_highlight"));
                    rf.set(l + 4, rt, right, rt + POPUP_ROW);
                    c.drawRoundRect(rf, 3, 3, p);
                }
            }
            tp.setTypeface(sel ? Fonts.BOLD : Fonts.NORMAL);
            tp.setTextSize(14);
            tp.setColor(sel ? skin.color(0xFFFFFFFF, "Popup_highlight_text") : skin.color(0xFF333333, "Popup_text"));
            String s = TextUtils.ellipsize(items[idx], tp, right - l - 16, TextUtils.TruncateAt.END).toString();
            c.drawText(s, l + 12, rt + 17, tp);
        }
        if (scroll) drawScrollbar(c, r - 8, t + 5, b - 5, rows, items.length, first,
                skin.color(0xFF808080, "Popup_scrollbar_background"), skin.color(highlight(), "Popup_scrollbar_slider"));
    }

    @Override
    public void drawToast(Canvas c, Rect a, String text) {
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(14);
        float tw = Math.min(a.width() - 30, tp.measureText(text));
        String s = TextUtils.ellipsize(text, tp, tw, TextUtils.TruncateAt.END).toString();
        float cx = a.centerX(), cy = a.centerY();
        popupBox(c, new RectF(cx - tw / 2 - 12, cy - 18, cx + tw / 2 + 12, cy + 18));
        tp.setColor(skin.color(0xFF333333, "Popup_text"));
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

package com.candybar.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;

import java.io.InputStream;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * An "Arayüz" (interface family): Nokia S60, Sony Ericsson, … It owns every pixel and decides the
 * navigation model by creating its own home screen. Each shell has one or more skins ("Tema").
 */
public abstract class Shell {
    protected final Context ctx;
    private final Map<String, Bitmap> iconCache = new HashMap<>();
    private final Map<String, Bitmap> assetCache = new HashMap<>();

    protected Shell(Context ctx) { this.ctx = ctx; }

    public abstract String id();

    /** Display name of the interface. */
    public abstract String name();

    public abstract String[] skinIds();

    public abstract String skinName(String skinId);

    public abstract String skin();

    /** Switch skin; unknown ids fall back to the default skin. */
    public abstract void setSkin(String skinId);

    /** The root screen of this interface (standby). */
    public abstract Screen createHome(ScreenView host);

    /** The main menu, opened from standby. */
    public Screen createMenu(ScreenView host) { return new MenuScreen(host); }

    /** Key of our browser entry; each interface shows it under the name its own phones used. */
    public static final String BROWSER = AppRepo.ACTION_BROWSER;

    /** Display-name overrides by package for this interface (e.g. the browser as "Web"). */
    public java.util.Map<String, String> appLabels() { return java.util.Collections.emptyMap(); }

    /** Asset folder holding this shell's per-app icons, e.g. "s60/icons". */
    protected abstract String iconDir();

    public abstract int iconSize();

    /** Area screens draw into. {@code titled}: the screen shows a title (some shells reserve a title bar). */
    public abstract Rect content(int w, int h, boolean titled);

    // ---------------------------------------------------------------- standby wallpaper

    /** Standby background: the user's wallpaper, or the theme's. {@code r} is the area to fill. */
    public final void drawStandbyBackground(Canvas c, Rect r) {
        if (!Wallpaper.draw(ctx, c, r, wallpaperColors())) drawThemeWallpaper(c, r);
    }

    protected abstract void drawThemeWallpaper(Canvas c, Rect r);

    /** Gradient (top to bottom) that the built-in patterns are drawn in. */
    protected abstract int[] wallpaperColors();

    /** Text on the standby background, and its shadow (0 = none). */
    public int standbyText() { return 0xFFFFFFFF; }
    public int standbyShadow() { return 0x90000000; }

    // ---------------------------------------------------------------- menu

    private final Paint mbp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF mrf = new RectF();

    public int gridColumns() { return 3; }
    public int gridRows(Rect a) { return Math.max(1, a.height() / 62); }

    /** The interface's own menu; {@link MenuViews} draws the other views. */
    public void drawMenu(Canvas c, Rect a, List<AppEntry> apps, int selected, int firstRow, String folder) {
        MenuViews.grid(this, c, a, apps, selected, firstRow, gridColumns(), gridRows(a));
    }

    /** An entry's picture in a square: the user's own, the folder drawing or the app's icon. */
    public void drawMenuIcon(Canvas c, AppEntry e, float x, float y, float size) {
        if (e.action != null && e.action.startsWith(AppRepo.FOLDER_PREFIX)) {
            c.save();
            c.translate(x, y);
            c.scale(size / 40f, size / 40f);
            drawFolder(c, !LockedFolders.pin(ctx, e.action.substring(AppRepo.FOLDER_PREFIX.length())).isEmpty());
            c.restore();
            return;
        }
        Bitmap b = e.component == null ? null : CustomIcons.load(ctx, e.packageName());
        if (b == null) b = icon(e);
        if (b == null) return;
        mrf.set(x, y, x + size, y + size);
        c.drawBitmap(b, null, mrf, mbp);
    }

    /** Folder picture in a 40 x 40 box at 0, 0. */
    protected void drawFolder(Canvas c, boolean locked) { }

    public abstract void drawStatus(Canvas c, int w, StatusInfo s, String title);

    /** Half a second per step of the charging animation. */
    public static final long CHARGE_STEP_MS = 500;

    /**
     * Battery level in {@code max} steps for the indicator. While charging it fills step by step from empty to full
     * and starts over, like the old phones; when full (or unplugged) it shows the real level.
     */
    public static int batteryLevel(StatusInfo s, int max) {
        if (s.charging && !s.full) return (int) ((android.os.SystemClock.uptimeMillis() / CHARGE_STEP_MS) % (max + 1));
        return Math.max(0, Math.min(max, Math.round(s.batteryPercent * max / 100f)));
    }

    /** True while the status bar animates (ScreenView keeps redrawing). */
    public static boolean animating(StatusInfo s) { return s.charging && !s.full; }

    public abstract void drawSoftkeys(Canvas c, int w, int h, String left, String center, String right);

    /** Text colour on a filled accent pill: white on dark accents, dark grey on light ones (SE highlights in white). */
    public static int onColor(int bg) {
        int r = (bg >> 16) & 0xFF, g = (bg >> 8) & 0xFF, b = bg & 0xFF;
        return 0.299 * r + 0.587 * g + 0.114 * b > 170 ? 0xFF333333 : 0xFFFFFFFF;
    }

    /** Centre softkey label meaning "new line": drawn as a return arrow (the Roboto files have no ⏎ glyph). */
    public static final String ENTER = "⏎";

    /** A centre softkey label centred on x; {@link #ENTER} becomes a drawn return arrow in the paint's colour. */
    protected static void drawCenterLabel(Canvas c, String label, float x, float base, TextPaint tp) {
        if (!ENTER.equals(label)) { c.drawText(label, x - tp.measureText(label) / 2f, base, tp); return; }
        float s = tp.getTextSize(), top = base - s * 0.72f, mid = base - s * 0.2f;
        float l = x - s * 0.5f, r = x + s * 0.5f, head = s * 0.28f;
        Paint.Style st = tp.getStyle();
        float sw = tp.getStrokeWidth();
        tp.setStyle(Paint.Style.STROKE);
        tp.setStrokeWidth(Math.max(1.5f, s * 0.13f));
        tp.setStrokeCap(Paint.Cap.ROUND);
        tp.setStrokeJoin(Paint.Join.ROUND);
        android.graphics.Path p = new android.graphics.Path();
        p.moveTo(r, top);                 // down from the top right ...
        p.lineTo(r, mid);
        p.lineTo(l, mid);                 // ... and left
        p.moveTo(l + head, mid - head);   // arrow head
        p.lineTo(l, mid);
        p.lineTo(l + head, mid + head);
        c.drawPath(p, tp);
        tp.setStyle(st);
        tp.setStrokeWidth(sw);
    }

    /** Popup rows that fit in the content area. */
    public abstract int popupRows(Rect area);

    public abstract void drawPopup(Canvas c, Rect area, String[] items, int selected, int first);

    public abstract void drawToast(Canvas c, Rect area, String text);

    public abstract void drawDebug(Canvas c, Rect area, String text);

    // ---------------------------------------------------------------- notification centre (shared layout)

    protected static final int NOTIF_ROW = 44;
    private final TextPaint ntp = new TextPaint(Fonts.TEXT);
    private final Paint nbp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint np = new Paint(Paint.ANTI_ALIAS_FLAG);
    protected final RectF nrf = new RectF();

    /** Chat bubble colours: incoming, outgoing, their text, focus ring, meta text (day separators). */
    public static final class BubbleStyle {
        public int in, inText, out, outText, focus, meta;
        /** Outline of incoming bubbles on light backgrounds; 0 = none. */
        public int inBorder;

        public BubbleStyle(int in, int inText, int out, int outText, int focus, int meta) {
            this.in = in;
            this.inText = inText;
            this.out = out;
            this.outText = outText;
            this.focus = focus;
            this.meta = meta;
        }
    }

    public BubbleStyle bubbleStyle() {
        return new BubbleStyle(0xFFEFEFEF, 0xFF111111, 0xFF3D72C2, 0xFFFFFFFF, 0xFFFF8000, listSubText(false));
    }

    // ---------------------------------------------------------------- now playing (music)

    /** What the now-playing screen shows. volume >= 0 shows the volume bar. */
    public static final class NowPlaying {
        public String title, artist, album;
        public Bitmap art;
        public int position, duration, repeat, index, count, volume = -1, volumeMax = 15;
        public boolean playing, shuffle;
        /** Softkey labels and status, for shells that draw the whole screen (see nowPlayingFullScreen). */
        public String left, center, right;
        public StatusInfo status;
    }

    /** True when drawNowPlaying draws the whole display (status line and softkeys included). */
    public boolean nowPlayingFullScreen() { return false; }

    protected final Paint npP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    protected final TextPaint npT = new TextPaint(Fonts.TEXT);

    /** Shared layout (S60, Maemo): cover, title/artist/album, progress, time, transport, shuffle/repeat. */
    public void drawNowPlaying(Canvas c, Rect full, Rect a, NowPlaying np) {
        drawListBackground(c, full, a);
        BubbleStyle st = bubbleStyle();
        int text = listText(false), sub = listSubText(false), accent = st.focus;
        float cover = Math.min(96, a.height() * 0.42f), cx = a.centerX(), top = a.top + 8;
        nrfSet(cx - cover / 2, top, cx + cover / 2, top + cover);
        drawCover(c, np.art, accent, sub);
        float y = top + cover + 18;
        npT.setTypeface(Fonts.BOLD);
        npT.setTextSize(14);
        npT.setColor(text);
        centered(c, np.title, cx, y, a.width() - 12);
        npT.setTypeface(Fonts.NORMAL);
        npT.setTextSize(11);
        npT.setColor(sub);
        centered(c, np.artist + (np.album == null || np.album.isEmpty() ? "" : " · " + np.album), cx, y + 15, a.width() - 12);
        y += 30;
        progress(c, a.left + 12, a.right - 12, y, np, accent, sub);
        npT.setTextSize(10);
        npT.setColor(sub);
        c.drawText(MusicDraw.time(np.position), a.left + 12, y + 15, npT);
        String d = MusicDraw.time(np.duration);
        c.drawText(d, a.right - 12 - npT.measureText(d), y + 15, npT);
        if (np.count > 0) {
            String q = np.index + "/" + np.count;
            c.drawText(q, cx - npT.measureText(q) / 2, y + 15, npT);
        }
        transport(c, cx, y + 36, np.playing, text, accent);
        modes(c, a.left + 16, y + 36, np, accent, sub);
        if (np.volume >= 0) volumeBar(c, a, np, accent, sub);
    }

    private void nrfSet(float l, float t, float r, float b) { nrf.set(l, t, r, b); }

    /** Album art or a placeholder note in a rounded box (uses nrf). */
    protected void drawCover(Canvas c, Bitmap art, int accent, int sub) {
        if (art != null) {
            c.drawBitmap(art, null, nrf, npP);
            return;
        }
        npP.setColor((accent & 0x00FFFFFF) | 0x30000000);
        c.drawRoundRect(nrf, 8, 8, npP);
        npP.setColor(accent);
        float cx = nrf.centerX(), cy = nrf.centerY(), s = nrf.width() / 96f;
        c.drawCircle(cx - 10 * s, cy + 16 * s, 9 * s, npP);
        c.drawCircle(cx + 18 * s, cy + 10 * s, 9 * s, npP);
        c.drawRect(cx - 3 * s, cy - 22 * s, cx + 1 * s, cy + 16 * s, npP);
        c.drawRect(cx + 23 * s, cy - 28 * s, cx + 27 * s, cy + 10 * s, npP);
        android.graphics.Path beam = new android.graphics.Path();
        beam.moveTo(cx - 3 * s, cy - 22 * s);
        beam.lineTo(cx + 27 * s, cy - 28 * s);
        beam.lineTo(cx + 27 * s, cy - 20 * s);
        beam.lineTo(cx - 3 * s, cy - 14 * s);
        beam.close();
        c.drawPath(beam, npP);
    }

    private void centered(Canvas c, String s, float cx, float y, float w) {
        String t = TextUtils.ellipsize(s == null ? "" : s, npT, w, TextUtils.TruncateAt.END).toString();
        c.drawText(t, cx - npT.measureText(t) / 2, y, npT);
    }

    protected void progress(Canvas c, float l, float r, float y, NowPlaying np, int accent, int sub) {
        npP.setColor(sub & 0x50FFFFFF);
        nrf.set(l, y - 2, r, y + 2);
        c.drawRoundRect(nrf, 2, 2, npP);
        float f = np.duration > 0 ? Math.min(1f, np.position / (float) np.duration) : 0;
        npP.setColor(accent);
        nrf.set(l, y - 2, l + (r - l) * f, y + 2);
        c.drawRoundRect(nrf, 2, 2, npP);
        c.drawCircle(l + (r - l) * f, y, 5, npP);
    }

    /** ◀◀  ▶ / ❚❚  ▶▶ drawn with paths. */
    protected void transport(Canvas c, float cx, float cy, boolean playing, int col, int accent) {
        npP.setColor(col);
        tri(c, cx - 44, cy, -1, 7);
        tri(c, cx - 36, cy, -1, 7);
        tri(c, cx + 36, cy, 1, 7);
        tri(c, cx + 44, cy, 1, 7);
        npP.setColor(accent);
        c.drawCircle(cx, cy, 15, npP);
        npP.setColor(0xFFFFFFFF);
        if (playing) {
            c.drawRect(cx - 6, cy - 7, cx - 2, cy + 7, npP);
            c.drawRect(cx + 2, cy - 7, cx + 6, cy + 7, npP);
        } else {
            tri(c, cx + 2, cy, 1, 8);
        }
    }

    /** Triangle pointing left (dir -1) or right (dir 1) centred at x. */
    protected void tri(Canvas c, float x, float cy, int dir, float s) {
        android.graphics.Path path = new android.graphics.Path();
        path.moveTo(x + dir * s, cy);
        path.lineTo(x - dir * s, cy - s);
        path.lineTo(x - dir * s, cy + s);
        path.close();
        c.drawPath(path, npP);
    }

    /** Small shuffle / repeat indicators (lit when on). */
    protected void modes(Canvas c, float x, float cy, NowPlaying np, int accent, int sub) {
        npT.setTypeface(Fonts.BOLD);
        npT.setTextSize(9);
        npT.setColor(np.shuffle ? accent : sub & 0x70FFFFFF);
        c.drawText("SHUF", x - 8, cy - 2, npT);
        npT.setColor(np.repeat != MusicService.REPEAT_OFF ? accent : sub & 0x70FFFFFF);
        c.drawText(np.repeat == MusicService.REPEAT_ONE ? "RPT1" : "RPT", x - 8, cy + 9, npT);
    }

    protected void volumeBar(Canvas c, Rect a, NowPlaying np, int accent, int sub) {
        float w = a.width() - 40, l = a.left + 20, t = a.top + a.height() / 2f - 14;
        nrf.set(l - 6, t - 6, l + w + 6, t + 28);
        npP.setColor(0xE0202020);
        c.drawRoundRect(nrf, 6, 6, npP);
        npT.setTypeface(Fonts.BOLD);
        npT.setTextSize(10);
        npT.setColor(0xFFFFFFFF);
        c.drawText(I18n.t("set_vol_media") + "  " + np.volume + "/" + np.volumeMax, l, t + 7, npT);
        npP.setColor(0x60FFFFFF);
        nrf.set(l, t + 13, l + w, t + 19);
        c.drawRoundRect(nrf, 3, 3, npP);
        npP.setColor(accent);
        nrf.set(l, t + 13, l + w * np.volume / Math.max(1f, np.volumeMax), t + 19);
        c.drawRoundRect(nrf, 3, 3, npP);
    }

    public int notificationRows(Rect a) { return Math.max(1, a.height() / NOTIF_ROW); }

    /** Background behind the list; shells paint their menu/list background. */
    protected abstract void drawListBackground(Canvas c, Rect full, Rect a);

    /** Scroll bar thumb of popups and menus. */
    protected int scrollColor() { return bubbleStyle().focus; }

    /** Selection bar of a list row, in the shell's style. */
    protected abstract void drawListHighlight(Canvas c, RectF r);

    protected abstract int listText(boolean selected);

    protected abstract int listSubText(boolean selected);

    /** Two-line rows: app icon, title (bold) with time, text below. Same layout everywhere, shell colours. */
    public void drawNotifications(Canvas c, Rect full, Rect a, List<CandybarNotifications.Item> items, int selected, int first) {
        drawListBackground(c, full, a);
        if (items.isEmpty()) {
            ntp.setTypeface(Fonts.NORMAL);
            ntp.setTextSize(14);
            ntp.setColor(listSubText(false));
            String t = I18n.t(CandybarNotifications.connected() ? "notif_none" : "notif_off");
            c.drawText(t, a.left + (a.width() - ntp.measureText(t)) / 2f, a.top + a.height() / 2f, ntp);
            return;
        }
        int rows = Math.min(items.size() - first, notificationRows(a));
        for (int r = 0; r < rows; r++) {
            int i = first + r;
            CandybarNotifications.Item it = items.get(i);
            float t = a.top + r * NOTIF_ROW;
            boolean sel = i == selected;
            if (sel) {
                nrf.set(a.left + 2, t + 1, a.right - 2, t + NOTIF_ROW - 1);
                drawListHighlight(c, nrf);
            } else if (r > 0) {
                np.setColor(listSubText(false) & 0x30FFFFFF);
                c.drawRect(a.left + 8, t, a.right - 8, t + 1, np);
            }
            Bitmap b = icon(new AppEntry(it.app, null, it.pkg, appIcon(it.pkg), null));
            if (b != null) {
                nrf.set(a.left + 6, t + 8, a.left + 34, t + 36);
                c.drawBitmap(b, null, nrf, nbp);
            }
            float x = a.left + 40, right = a.right - 6;
            ntp.setTypeface(Fonts.NORMAL);
            ntp.setTextSize(10);
            ntp.setColor(listSubText(sel));
            String time = when(it.when);
            float tw = ntp.measureText(time);
            c.drawText(time, right - tw, t + 17, ntp);
            ntp.setTypeface(Fonts.BOLD);
            ntp.setTextSize(13);
            ntp.setColor(listText(sel));
            c.drawText(TextUtils.ellipsize(it.title, ntp, right - x - tw - 6, TextUtils.TruncateAt.END).toString(), x, t + 18, ntp);
            ntp.setTypeface(Fonts.NORMAL);
            ntp.setTextSize(12);
            ntp.setColor(listSubText(sel));
            String body = it.text.isEmpty() ? it.app : it.text.replace('\n', ' ');
            c.drawText(TextUtils.ellipsize(body, ntp, right - x, TextUtils.TruncateAt.END).toString(), x, t + 35, ntp);
        }
    }

    private Drawable appIcon(String pkg) {
        try { return ctx.getPackageManager().getApplicationIcon(pkg); } catch (Exception e) { return null; }
    }

    /** "13:05" today, "04.11" otherwise. */
    private static String when(long ms) {
        Calendar now = Calendar.getInstance(), c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        if (now.get(Calendar.YEAR) == c.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR))
            return TimeFmt.hm(c);
        return String.format(Locale.US, "%02d.%02d", c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1);
    }

    public Bitmap icon(AppEntry e) {
        String cacheKey = e.component != null ? e.component.getClassName() : e.iconKey;
        Bitmap b = iconCache.get(cacheKey);
        if (b != null) return b;
        // per-activity icon first (several launchers can share one package), then per-package
        if (e.component != null) b = asset(iconDir() + "/" + e.component.getClassName() + ".png");
        if (b == null) b = asset(iconDir() + "/" + e.iconKey + ".png");
        if (b == null && e.fallbackIcon != null) b = fromDrawable(e.fallbackIcon);
        if (b == null) b = asset("s60/icons/candybar.default.png");
        if (b != null) iconCache.put(cacheKey, b);
        return b;
    }

    public void clearIconCache() { iconCache.clear(); }

    /** Decoded asset bitmap, cached; null if missing. */
    protected Bitmap asset(String path) {
        if (assetCache.containsKey(path)) return assetCache.get(path);
        Bitmap b = null;
        try (InputStream in = ctx.getAssets().open(path)) {
            b = BitmapFactory.decodeStream(in);
        } catch (Exception ignored) { }
        assetCache.put(path, b);
        return b;
    }

    private Bitmap fromDrawable(Drawable d) {
        int sz = iconSize();
        Bitmap b = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        d.setBounds(0, 0, sz, sz);
        d.draw(c);
        return b;
    }
}

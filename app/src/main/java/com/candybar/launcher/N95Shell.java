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
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Nokia N95 interface (Symbian OS v9.2, S60 3rd Edition Feature Pack 1). The wallpaper covers the whole display; the
 * status pane (signal column, title with the application's icon, battery column) and the softkeys lie straight on it.
 */
public final class N95Shell extends Shell {
    private static final int STATUS_H = 46, SOFTKEY_H = 22, POPUP_ROW = 24;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Bitmaps get their own paint: {@code p}'s colour alpha would otherwise fade them. */
    private final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Rect src = new Rect();
    private final Path path = new Path();

    private N95Theme th = N95Theme.create(null);
    /** Which wallpaper the current screen painted; the status pane and softkeys continue it. */
    private int wall = N95Theme.LIST;
    private String titleIcon;

    public N95Shell(Context ctx) { super(ctx); }

    @Override public String id() { return Shells.N95; }
    @Override public String name() { return Shells.name(Shells.N95); }
    @Override public String[] skinIds() { return N95Theme.IDS; }
    @Override public String skinName(String skinId) { return I18n.t("skin_" + skinId); }
    @Override public String skin() { return th.id; }
    @Override public void setSkin(String skinId) { if (!th.id.equals(skinId)) th = N95Theme.create(skinId); }

    @Override public Screen createHome(ScreenView host) { return new N95StandbyScreen(host); }

    /** The phone's own application names. */
    @Override public Map<String, String> appLabels() {
        Map<String, String> m = new HashMap<>();
        m.put(BROWSER, "Web");
        m.put(AppRepo.ACTION_MESSAGES, I18n.t("n95_app_messaging"));
        String[] keys = {"com.android.dialer", "com.android.music", "com.android.music.VideoBrowserActivity",
                "com.android.gallery3d", "com.android.contacts", "com.android.calendar", "com.android.deskclock",
                "com.android.calculator2", "com.example.android.notepad", "com.android.soundrecorder",
                "com.android.recorder", "com.codeaurora.fmrecording", "com.android.qrdfileexplorer", "com.borqs.camera"};
        String[] names = {"log", "music", "video", "gallery", "contacts", "calendar", "clock", "calculator", "notes",
                "recorder", "recorder", "radio", "files", "camera"};
        for (int i = 0; i < keys.length; i++) m.put(keys[i], I18n.t("n95_app_" + names[i]));
        return m;
    }

    @Override protected String iconDir() { return "n95/icons"; }
    @Override public int iconSize() { return 44; }

    @Override
    public Bitmap icon(AppEntry e) {
        Bitmap b = super.icon(e);
        return b != null ? b : asset("n95/icons/candybar.default.png");
    }

    /** App icon: the user's own picture if one was set, otherwise the normal icon. */
    private Bitmap appIcon(AppEntry e) {
        if (e.component != null) {
            Bitmap custom = CustomIcons.load(ctx, e.packageName());
            if (custom != null) return custom;
        }
        return icon(e);
    }

    private Bitmap keyIcon(String key) { return asset("n95/icons/" + key + ".png"); }

    @Override
    public Rect content(int w, int h, boolean titled) { return new Rect(0, STATUS_H, w, h - SOFTKEY_H); }

    // ---------------------------------------------------------------- wallpaper

    /** Paints an area with the part of the wallpaper that belongs there (display {@code r} wide). */
    private void blitWall(Canvas c, int l, int t, int r, int b) {
        float s = Math.max(1, r) / (float) N95Theme.W;
        int st = Math.max(0, Math.min(N95Theme.H - 1, Math.round(t / s)));
        int sb = Math.max(st + 1, Math.min(N95Theme.H, Math.round(b / s)));
        src.set(Math.round(l / s), st, N95Theme.W, sb);
        rf.set(l, t, r, b);
        c.drawBitmap(th.wall(wall), src, rf, bp);
    }

    private boolean onStandby() { return wall == N95Theme.STANDBY; }

    private static int alpha(int color, int a) { return (color & 0x00FFFFFF) | a << 24; }

    private String fit(String s, float w) { return TextUtils.ellipsize(s, tp, w, TextUtils.TruncateAt.END).toString(); }

    private void text(Typeface f, float size, int color) {
        tp.setTypeface(f);
        tp.setTextSize(size);
        tp.setColor(color);
    }

    /** Text over the busy standby picture gets a soft shadow; on lists it is drawn plain. */
    private void drawText(Canvas c, String s, float x, float y) {
        if (onStandby()) {
            int col = tp.getColor();
            tp.setColor(0x90000000);
            c.drawText(s, x + 1, y + 1, tp);
            tp.setColor(col);
        }
        c.drawText(s, x, y, tp);
    }

    // ---------------------------------------------------------------- status pane

    @Override
    public void onScreen(Screen s) {
        titleIcon = titleIconOf(s);
        wall = s instanceof N95StandbyScreen || s instanceof N95MultimediaScreen ? N95Theme.STANDBY : N95Theme.LIST;
    }

    /** The icon S60 applications show beside their title. */
    private static String titleIconOf(Screen s) {
        if (s instanceof ThreadsScreen || s instanceof ConversationScreen) return "com.android.mms";
        if (s instanceof ContactsScreen || s instanceof ContactCardScreen || s instanceof ContactPickerScreen) return "com.android.contacts";
        if (s instanceof CallLogScreen || s instanceof DialScreen) return "com.android.dialer";
        if (s instanceof MusicScreen || s instanceof NowPlayingScreen) return "com.android.music";
        if (s instanceof GalleryScreen || s instanceof GalleryGridScreen) return "com.android.gallery3d";
        if (s instanceof VideosScreen) return "com.android.music.VideoBrowserActivity";
        if (s instanceof CalendarScreen || s instanceof CalDayScreen || s instanceof CalEventScreen) return "com.android.calendar";
        if (s instanceof CalcScreen) return "com.android.calculator2";
        if (s instanceof ClockScreen) return "com.android.deskclock";
        if (s instanceof NotesScreen || s instanceof NoteViewScreen) return "com.example.android.notepad";
        if (s instanceof RecorderScreen || s instanceof RecordingsScreen) return "com.android.soundrecorder";
        if (s instanceof FilesScreen) return "com.android.qrdfileexplorer";
        if (s instanceof SetScreen || s instanceof TaskScreen) return "candybar.settings";
        if (s instanceof WifiScreen) return "candybar.wlan";
        if (s instanceof HotspotScreen) return "candybar.hotspot";
        if (s instanceof NotificationsScreen) return "n95.info";
        return null;
    }

    private static String clock() {
        Calendar cal = Calendar.getInstance();
        return String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));
    }

    @Override
    public void drawStatus(Canvas c, int w, StatusInfo s, String title) {
        blitWall(c, 0, 0, w, STATUS_H);
        int col = onStandby() ? th.standbyText : th.statusText;
        drawLevel(c, 3, s.inService ? Math.round(s.signalLevel * 7f / 4f) : 0, false, col);
        drawLevel(c, w - 3, batteryLevel(s, 7), true, col);
        drawNetwork(c, 2, s, col);
        drawBattery(c, w - 11, s.charging, col);

        String speed = s.showSpeed ? "\u2193" + StatusInfo.rate(s.rxRate) + " \u2191" + StatusInfo.rate(s.txRate) : null;
        float right = w - 17;
        if (title == null) {
            drawIdleTitle(c, s, speed, right, col);
            return;
        }
        Bitmap icon = titleIcon == null ? null : keyIcon(titleIcon);
        float x = 18;
        if (icon != null) {
            rf.set(16, 4, 54, 42);
            c.drawBitmap(icon, null, rf, bp);
            x = 60;
        }
        text(Fonts.BOLD, 18, col);
        drawText(c, fit(title, right - x), x, 21);
        // navi pane: time, and what the phone is doing
        text(Fonts.BOLD, 12, alpha(col, 0xD8));
        String time = clock();
        float tx = right - tp.measureText(time);
        drawText(c, time, tx, 39);
        if (s.hdVoice()) tx = drawHd(c, tx - 6, 39, col);
        if (speed != null) {
            text(Fonts.NORMAL, 11, alpha(col, 0xC0));
            drawText(c, speed, Math.max(x, tx - 8 - tp.measureText(speed)), 39);
        }
    }

    /** Standby: big clock on the left, operator beside it, the date under that. */
    private void drawIdleTitle(Canvas c, StatusInfo s, String speed, float right, int col) {
        text(Fonts.BOLD, 33, col);
        String time = clock();
        drawText(c, time, 17, 36);
        float x = 27 + Math.max(74, tp.measureText(time));
        text(Fonts.BOLD, 15, col);
        String op = s.inService && s.operator.length() > 0 ? s.operator : I18n.t("no_service");
        drawText(c, fit(op, right - x - (s.hdVoice() ? 24 : 0)), x, 20);
        if (s.hdVoice()) drawHd(c, right, 20, col);
        Calendar cal = Calendar.getInstance();
        String day = I18n.day(cal.get(Calendar.DAY_OF_WEEK)) + String.format(Locale.US, " %02d/%02d",
                cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1);
        text(Fonts.NORMAL, 13, col);
        drawText(c, speed == null ? day + "/" + cal.get(Calendar.YEAR) : day, x, 37);
        if (speed != null) {
            float dx = x + tp.measureText(day) + 6;
            tp.setTextSize(10);
            drawText(c, fit(speed, right - dx), Math.max(dx, right - tp.measureText(speed)), 37);
        }
    }

    /** "HD" (VoLTE) tag ending at {@code right}; returns its left edge. */
    private float drawHd(Canvas c, float right, float base, int col) {
        text(Fonts.BOLD, 9, col);
        float l = right - tp.measureText("HD") - 6;
        rf.set(l, base - 9, right, base + 2);
        p.setColor(alpha(col, 0x38));
        c.drawRoundRect(rf, 2, 2, p);
        c.drawText("HD", l + 3, base - 0.5f, tp);
        return l;
    }

    /** Seven bars stacked at the display's edge, longer towards the top. */
    private void drawLevel(Canvas c, int x, int filled, boolean rightAligned, int col) {
        for (int i = 0; i < 7; i++) {
            float bw = 4 + i * 0.9f, b = 31 - i * 4f;
            p.setColor(i < filled ? col : alpha(col, 0x38));
            c.drawRect(rightAligned ? x - bw : x, b - 2.6f, rightAligned ? x : x + bw, b, p);
        }
    }

    /** Under the signal bars: the packet data network, or an aerial. */
    private void drawNetwork(Canvas c, int x, StatusInfo s, int col) {
        if (s.mobileType != null) {
            text(Fonts.BOLD, 9.5f, col);
            c.drawText(s.mobileType, x, 43, tp);
            return;
        }
        p.setColor(col);
        path.reset();
        path.moveTo(x, 34);
        path.lineTo(x + 9, 34);
        path.lineTo(x + 4.5f, 39);
        path.close();
        c.drawPath(path, p);
        c.drawRect(x + 3.7f, 36, x + 5.3f, 44, p);
    }

    private void drawBattery(Canvas c, int x, boolean charging, int col) {
        p.setColor(col);
        c.drawRect(x + 2.5f, 33.5f, x + 5.5f, 35, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f);
        c.drawRect(x + 0.6f, 35, x + 7.4f, 44, p);
        p.setStyle(Paint.Style.FILL);
        if (!charging) return;
        p.setColor(onStandby() ? 0xFFFFE14A : th.accent);
        path.reset();
        path.moveTo(x + 5, 35.8f);
        path.lineTo(x + 2, 40);
        path.lineTo(x + 3.8f, 40);
        path.lineTo(x + 3, 43.6f);
        path.lineTo(x + 6, 39);
        path.lineTo(x + 4.2f, 39);
        path.close();
        c.drawPath(path, p);
    }

    // ---------------------------------------------------------------- softkeys

    @Override
    public void drawSoftkeys(Canvas c, int w, int h, String left, String center, String right) {
        int top = h - SOFTKEY_H;
        // always the wallpaper's bottom strip, also in windows that are only a softkey bar
        src.set(0, N95Theme.H - Math.round(SOFTKEY_H * N95Theme.W / (float) Math.max(N95Theme.W, w)), N95Theme.W, N95Theme.H);
        rf.set(0, top, w, h);
        c.drawBitmap(th.wall(wall), src, rf, bp);
        text(Fonts.BOLD, 15, onStandby() ? th.standbyText : th.softText);
        float base = h - 6;
        if (left != null) drawText(c, left, 5, base);
        if (right != null) drawText(c, right, w - 5 - tp.measureText(right), base);
        if (center != null) drawCenterLabel(c, center, w / 2f, base, tp);
    }

    // ---------------------------------------------------------------- selection

    /** Filled box with a thin outline (menu cells, list rows). */
    private void drawHighlight(Canvas c, RectF r) { box(c, r, th.hiTop, th.hiBottom, th.hiBorder, 3); }

    private void drawStandbyBar(Canvas c, RectF r, float radius) { box(c, r, th.barTop, th.barBottom, th.barBorder, radius); }

    private void box(Canvas c, RectF r, int top, int bottom, int border, float radius) {
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, r.top, 0, r.bottom, top, bottom, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, radius, radius, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1f);
        p.setColor(border);
        rf.set(r.left + 0.5f, r.top + 0.5f, r.right - 0.5f, r.bottom - 0.5f);
        c.drawRoundRect(rf, radius, radius, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** Thin line with a thicker thumb, as in S60 3rd Edition lists. */
    private void drawScrollbar(Canvas c, float x, float top, float bottom, int visible, int total, int first, int col) {
        p.setColor(alpha(col, 0x50));
        c.drawRect(x + 1, top, x + 2, bottom, p);
        float h = Math.max(12, (bottom - top) * visible / total);
        float y = top + (bottom - top - h) * first / Math.max(1, total - visible);
        p.setColor(col);
        rf.set(x, y, x + 3, y + h);
        c.drawRoundRect(rf, 1.5f, 1.5f, p);
    }

    // ---------------------------------------------------------------- standby

    private static final int RIBBON_H = 36, INFO_ROW = 24;

    /** Standby without active standby: only the wallpaper; the four directions are shortcuts. */
    public void drawBasicStandby(Canvas c, Rect a) {
        wall = N95Theme.STANDBY;
        blitWall(c, a.left, a.top, a.right, a.bottom);
    }

    /** Active standby: a row of application shortcuts, then one row per plug-in. */
    public void drawActiveStandby(Canvas c, Rect a, List<AppEntry> sc, int selSc, List<N95StandbyScreen.Row> rows, int focus) {
        drawBasicStandby(c, a);
        int n = sc.size();
        float cell = (a.width() - 12) / (float) StandbyShortcuts.COUNT, top = a.top + 5;
        RectF bar = new RectF();
        for (int i = 0; i < n; i++) {
            float l = a.left + 6 + i * cell;
            if (focus < 0 && i == selSc) {
                bar.set(l + 0.5f, top, l + cell - 0.5f, top + RIBBON_H);
                drawStandbyBar(c, bar, 3);
            }
            Bitmap b = appIcon(sc.get(i));
            if (b != null) {
                rf.set(l + (cell - 31) / 2f, top + 2.5f, l + (cell + 31) / 2f, top + 33.5f);
                c.drawBitmap(b, null, rf, bp);
            }
        }
        float y = top + RIBBON_H + 4;
        if (focus < 0 && selSc < n) {
            text(Fonts.BOLD, 13, th.standbyText);
            String label = fit(sc.get(selSc).label, a.width() - 16);
            drawText(c, label, (a.width() - tp.measureText(label)) / 2f, y + 11);
        }
        y += 17;
        for (int r = 0; r < rows.size(); r++, y += INFO_ROW) {
            N95StandbyScreen.Row row = rows.get(r);
            boolean f = r == focus;
            p.setColor(alpha(th.standbyText, 0x38));
            c.drawRect(a.left + 6, y, a.right - 6, y + 1, p);
            if (f) {
                bar.set(a.left + 3, y + 1, a.right - 3, y + INFO_ROW);
                drawStandbyBar(c, bar, 2);
            }
            Bitmap b = row.icon != null ? keyIcon(row.icon) : null;
            if (b == null && row.pkg != null) b = icon(new AppEntry("", null, row.pkg, drawable(row.pkg), null));
            if (b != null) {
                rf.set(a.left + 8, y + 3, a.left + 27, y + 22);
                c.drawBitmap(b, null, rf, bp);
            }
            text(f ? Fonts.BOLD : Fonts.NORMAL, 14, th.standbyText);
            drawText(c, fit(row.text, a.width() - 44), a.left + 34, y + 17);
        }
    }

    private Drawable drawable(String pkg) {
        try { return ctx.getPackageManager().getApplicationIcon(pkg); } catch (Exception e) { return null; }
    }

    // ---------------------------------------------------------------- menu

    static final int COLS = 3, LIST_ROW = 42;

    public int gridRows(Rect a) { return Math.max(1, a.height() / 62); }
    public int listRows(Rect a) { return Math.max(1, a.height() / LIST_ROW); }

    private void drawMenuIcon(Canvas c, AppEntry e, float x, float y, float s, Set<String> running) {
        String folder = N95Menu.userFolder(e);
        Bitmap b = folder != null ? keyIcon("n95.folder") : appIcon(e);
        if (b != null) {
            rf.set(x, y, x + s, y + s);
            c.drawBitmap(b, null, rf, bp);
        }
        if (folder != null && !LockedFolders.pin(ctx, folder).isEmpty()) {
            Bitmap lock = keyIcon("eu.chainfire.supersu");
            if (lock != null) {
                rf.set(x + s * 0.52f, y + s * 0.48f, x + s, y + s * 0.96f);
                c.drawBitmap(lock, null, rf, bp);
            }
        }
        if (e.component != null && running.contains(e.packageName())) drawOpenMark(c, x + s - 2, y + 5);
    }

    /** Small round marker of an application left open in the background. */
    private void drawOpenMark(Canvas c, float cx, float cy) {
        p.setColor(0xFFFFFFFF);
        c.drawCircle(cx, cy, 5, p);
        p.setColor(0xFF1560B4);
        c.drawCircle(cx, cy, 4, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.4f);
        p.setColor(0xFFFFFFFF);
        rf.set(cx - 2, cy - 2, cx + 2, cy + 2);
        c.drawArc(rf, 200, 270, false, p);
        p.setStyle(Paint.Style.FILL);
    }

    /**
     * @param grow icon animation of the selected item, 0..1
     * @param moving index of the item picked up with Options > Move, or -1
     */
    public void drawMenuGrid(Canvas c, Rect full, Rect a, List<AppEntry> items, int selected, int firstRow, float grow,
                             int moving, Set<String> running) {
        drawListBackground(c, full, a);
        if (items.isEmpty()) { drawEmpty(c, a); return; }
        int rows = gridRows(a), total = (items.size() + COLS - 1) / COLS;
        boolean scroll = total > rows;
        float cw = (a.width() - (scroll ? 6 : 0)) / (float) COLS, ch = a.height() / (float) rows;
        RectF cell = new RectF();
        for (int i = firstRow * COLS; i < Math.min(items.size(), (firstRow + rows) * COLS); i++) {
            float l = a.left + (i % COLS) * cw, t = a.top + (i / COLS - firstRow) * ch;
            boolean sel = i == selected;
            if (sel) {
                cell.set(l + 2, t + 1, l + cw - 2, t + ch - 1);
                drawHighlight(c, cell);
            }
            float s = 42 + (sel ? 4 * grow : 0);
            drawMenuIcon(c, items.get(i), l + (cw - s) / 2f, t + 3 - (sel ? 2 * grow : 0), s, running);
            if (i == moving) drawTick(c, l + cw - 14, t + 13);
            text(sel ? Fonts.BOLD : Fonts.NORMAL, 13, sel ? th.hiText : th.listText);
            if (tp.measureText(items.get(i).label) > cw - 5) tp.setTextSize(11.5f);
            String label = fit(items.get(i).label, cw - 5);
            c.drawText(label, l + (cw - tp.measureText(label)) / 2f, t + ch - 5, tp);
        }
        if (scroll) drawScrollbar(c, a.right - 5, a.top + 3, a.bottom - 3, rows, total, firstRow, th.listText);
    }

    /** The same menu as a list: icon and name, six rows. */
    public void drawMenuList(Canvas c, Rect full, Rect a, List<AppEntry> items, int selected, int first, float grow,
                             int moving, Set<String> running) {
        drawListBackground(c, full, a);
        if (items.isEmpty()) { drawEmpty(c, a); return; }
        int rows = listRows(a);
        boolean scroll = items.size() > rows;
        RectF cell = new RectF();
        for (int i = first; i < Math.min(items.size(), first + rows); i++) {
            float t = a.top + (i - first) * LIST_ROW;
            boolean sel = i == selected;
            if (sel) {
                cell.set(a.left + 3, t + 1, a.right - (scroll ? 8 : 3), t + LIST_ROW - 1);
                drawHighlight(c, cell);
            }
            float s = 34 + (sel ? 3 * grow : 0);
            drawMenuIcon(c, items.get(i), a.left + 29 - s / 2f, t + (LIST_ROW - s) / 2f, s, running);
            text(sel ? Fonts.BOLD : Fonts.NORMAL, 17, sel ? th.hiText : th.listText);
            c.drawText(fit(items.get(i).label, a.width() - (i == moving ? 88 : 68)), a.left + 56, t + 27, tp);
            if (i == moving) drawTick(c, a.right - 22, t + LIST_ROW / 2f);
        }
        if (scroll) drawScrollbar(c, a.right - 5, a.top + 3, a.bottom - 3, rows, items.size(), first, th.listText);
    }

    private void drawEmpty(Canvas c, Rect a) {
        text(Fonts.NORMAL, 15, alpha(th.listText, 0xB0));
        String t = I18n.t("n95_empty");
        c.drawText(t, a.left + (a.width() - tp.measureText(t)) / 2f, a.centerY(), tp);
    }

    /** Check mark on the item being moved. */
    private void drawTick(Canvas c, float cx, float cy) {
        p.setColor(0xFFFFFFFF);
        rf.set(cx - 8, cy - 8, cx + 8, cy + 8);
        c.drawRoundRect(rf, 2, 2, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1);
        p.setColor(0xFF303030);
        c.drawRoundRect(rf, 2, 2, p);
        p.setStrokeWidth(3);
        p.setColor(0xFF2F9A1C);
        path.reset();
        path.moveTo(cx - 5, cy);
        path.lineTo(cx - 1, cy + 4.5f);
        path.lineTo(cx + 5, cy - 5);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
    }

    // ---------------------------------------------------------------- multimedia menu

    /** Icon centre and size by distance above the selected item (mirrored below it); the content is 240x252. */
    private static final float[][] CURVE = {{182, 126, 58}, {196, 52, 40}, {136, 26, 34}, {80, 20, 30}, {28, 22, 26}, {-24, 30, 24}};

    /** @param offset how far the curve still has to turn, in items (animation) */
    public void drawMultimedia(Canvas c, Rect a, List<AppEntry> items, int selected, float offset) {
        drawBasicStandby(c, a);
        int n = items.size();
        if (n == 0) return;
        float cx = CURVE[0][0], cy = CURVE[0][1];
        RectF frame = new RectF(a.left + cx - 36, a.top + cy - 36, a.left + cx + 36, a.top + cy + 36);
        drawStandbyBar(c, frame, 10);
        // the others lie half above, half below; an odd one goes on top
        int above = Math.min(4, n / 2), below = Math.min(4, (n - 1) / 2);
        for (int d = -above; d <= below; d++) {
            float at = d + offset, abs = Math.min(CURVE.length - 1.001f, Math.abs(at));
            int k = (int) abs;
            float f = abs - k;
            float[] u = CURVE[k], v = CURVE[k + 1];
            float x = u[0] + (v[0] - u[0]) * f, y = u[1] + (v[1] - u[1]) * f, s = u[2] + (v[2] - u[2]) * f;
            if (at > 0) y = 2 * cy - y;
            Bitmap b = appIcon(items.get(((selected + d) % n + n) % n));
            if (b == null) continue;
            rf.set(a.left + x - s / 2, a.top + y - s / 2, a.left + x + s / 2, a.top + y + s / 2);
            c.drawBitmap(b, null, rf, bp);
        }
        text(Fonts.BOLD, 21, th.standbyText);
        String label = fit(items.get(selected).label, 130);
        drawText(c, label, frame.left - 8 - tp.measureText(label), a.top + cy + 7);
    }

    // ---------------------------------------------------------------- options list, notes

    @Override public int popupRows(Rect a) { return Math.max(1, (a.height() - 14) / POPUP_ROW); }

    @Override
    public void drawPopup(Canvas c, Rect a, String[] items, int selected, int first) {
        int rows = Math.min(items.length, popupRows(a));
        boolean scroll = items.length > rows;
        text(Fonts.BOLD, 15, th.popupText);
        float widest = 0;
        for (String s : items) widest = Math.max(widest, tp.measureText(s));
        float w = Math.min(a.width() - 10, Math.max(150, widest + 30 + (scroll ? 6 : 0)));
        float l = a.left + 3, b = a.bottom, t = b - rows * POPUP_ROW - 6;
        RectF r = new RectF(l, t, l + w, b);
        drawPane(c, r);
        for (int i = first; i < Math.min(items.length, first + rows); i++) {
            String s = items[i];
            boolean sel = i == selected, sub = Popup.isSub(s);
            if (sub) s = s.substring(0, s.length() - Popup.SUB.length());
            float rt = t + 3 + (i - first) * POPUP_ROW, right = l + w - 3 - (scroll ? 6 : 0);
            if (sel) {
                r.set(l + 3, rt, right, rt + POPUP_ROW);
                box(c, r, th.popupHiTop, th.popupHiBottom, th.popupHiBottom, 2);
            }
            int col = sel ? 0xFFFFFFFF : th.popupText;
            text(sel ? Fonts.BOLD : Fonts.NORMAL, 15, col);
            c.drawText(fit(s, right - l - 14 - (sub ? 12 : 0)), l + 10, rt + 17, tp);
            if (!sub) continue;
            p.setColor(col);
            path.reset();
            path.moveTo(right - 11, rt + 7);
            path.lineTo(right - 5, rt + 12);
            path.lineTo(right - 11, rt + 17);
            path.close();
            c.drawPath(path, p);
        }
        if (scroll) drawScrollbar(c, l + w - 6, t + 4, b - 4, rows, items.length, first, th.popupText);
    }

    /** Background of options lists and notes, with a drop shadow. */
    private void drawPane(Canvas c, RectF r) {
        rf.set(r.left + 2, r.top + 2, r.right + 3, r.bottom + 2);
        p.setColor(0x50000000);
        c.drawRoundRect(rf, 3, 3, p);
        box(c, r, th.popupTop, th.popupBottom, th.popupBorder, 3);
    }

    /** S60 information note: a box over the softkeys, text on the left and the symbol on the right. */
    @Override
    public void drawToast(Canvas c, Rect a, String text) {
        text(Fonts.BOLD, 15, th.popupText);
        List<String> lines = wrap(text, a.width() - 76, 3);
        float h = Math.max(54, lines.size() * 18 + 20), b = a.bottom - 2, t = b - h;
        drawPane(c, new RectF(a.left + 5, t, a.right - 5, b));
        float y = t + (h - lines.size() * 18) / 2f + 14;
        for (String s : lines) {
            c.drawText(s, a.left + 15, y, tp);
            y += 18;
        }
        Bitmap i = keyIcon("n95.info");
        if (i != null) {
            rf.set(a.right - 51, t + h / 2 - 19, a.right - 13, t + h / 2 + 19);
            c.drawBitmap(i, null, rf, bp);
        }
    }

    private List<String> wrap(String text, float w, int max) {
        List<String> out = new ArrayList<>();
        String line = "";
        for (String word : text.split("\\s+")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && out.size() < max - 1 && tp.measureText(next) > w) {
                out.add(fit(line, w));
                line = word;
            } else {
                line = next;
            }
        }
        out.add(fit(line, w));
        return out;
    }

    @Override
    public void drawDebug(Canvas c, Rect a, String text) {
        text(Typeface.MONOSPACE, 11, 0xFF7CFC00);
        p.setColor(0xC0000000);
        c.drawRect(a.left, a.bottom - 16, a.right, a.bottom, p);
        c.drawText(text, a.left + 3, a.bottom - 4, tp);
    }

    // ---------------------------------------------------------------- lists of the applications

    @Override protected void drawListBackground(Canvas c, Rect full, Rect a) {
        wall = N95Theme.LIST;
        blitWall(c, full.left, full.top, full.right, full.bottom);
    }

    @Override protected void drawListHighlight(Canvas c, RectF r) { drawHighlight(c, r); }
    @Override protected int listText(boolean sel) { return sel ? th.hiText : th.listText; }
    @Override protected int listSubText(boolean sel) { return alpha(sel ? th.hiText : th.listText, 0xC0); }

    @Override public BubbleStyle bubbleStyle() {
        BubbleStyle b = new BubbleStyle(th.bubbleIn, th.bubbleInText, th.bubbleOut, 0xFFFFFFFF,
                onStandby() ? th.standbyText : th.accent, alpha(th.listText, 0xA0));
        b.inBorder = th.bubbleBorder;
        return b;
    }
}

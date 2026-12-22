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
 * Separate Nokia N95 / S60 3rd Edition FP1 launcher interface.
 *
 * It reuses the existing S60 screen navigation and folder behavior, but draws
 * its own standby, menu, status pane, softkeys, lists, and popups.
 */
public final class N95Shell extends S60Shell {

    private static final int STATUS_H = 44;
    private static final int SOFTKEY_H = 23;
    private static final int SIDE = 16;

    private static final String[] N95_SKINS = {"n95_original"};

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Path path = new Path();

    public N95Shell(Context ctx) {
        super(ctx);
    }

    @Override public String id() { return Shells.N95; }
    @Override public String name() { return Shells.name(Shells.N95); }

    @Override public String[] skinIds() { return N95_SKINS; }
    @Override public String skinName(String id) { return "N95 Original"; }
    @Override public String skin() { return N95_SKINS[0]; }
    @Override public void setSkin(String id) { /* This interface has one original N95 look. */ }

    @Override
    public Rect content(int w, int h, boolean titled) {
        return new Rect(0, STATUS_H, w, h - SOFTKEY_H);
    }

    @Override
    public void drawStatus(Canvas c, int w, StatusInfo s, String title) {
        p.setShader(new LinearGradient(0, 0, 0, STATUS_H,
                0xFF424D5A, 0xFF111821, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, STATUS_H, p);
        p.setShader(null);

        p.setColor(0xFF6E8EAC);
        c.drawRect(0, 0, w, 1, p);
        p.setColor(0xFF080D12);
        c.drawRect(0, STATUS_H - 1, w, STATUS_H, p);

        int signal = s.inService ? Math.round(s.signalLevel * 5f / 4f) : 0;
        drawSignal(c, 4, STATUS_H - 4, signal);
        drawBattery(c, w - 13, 4, Shell.batteryLevel(s, 5), s.charging);

        String heading = title;
        if (heading == null) {
            heading = s.inService && s.operator != null && !s.operator.isEmpty()
                    ? s.operator : I18n.t("no_service");
        }

        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(14);
        tp.setColor(0xFFFFFFFF);
        String head = TextUtils.ellipsize(heading, tp, w - 54, TextUtils.TruncateAt.END).toString();
        c.drawText(head, 27, 18, tp);

        Calendar cal = Calendar.getInstance();
        String date = String.format(Locale.US, "%02d.%02d.%04d",
                cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.YEAR));
        if (s.showSpeed) {
            date += "  \u2193" + StatusInfo.rate(s.rxRate) + " \u2191" + StatusInfo.rate(s.txRate);
        }

        String time = String.format(Locale.US, "%02d:%02d",
                cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));

        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(9);
        tp.setColor(0xFFD3DCE6);
        date = TextUtils.ellipsize(date, tp, w - 65, TextUtils.TruncateAt.END).toString();
        c.drawText(date, 27, 37, tp);
        c.drawText(time, w - SIDE - tp.measureText(time), 37, tp);
    }

    private void drawSignal(Canvas c, int x, int bottom, int filled) {
        for (int i = 0; i < 5; i++) {
            float h = 4 + i * 2.2f;
            p.setColor(i < filled ? 0xFFB9E7FF : 0x554F6578);
            c.drawRect(x + i * 4, bottom - h, x + i * 4 + 3, bottom, p);
        }
    }

    private void drawBattery(Canvas c, int x, int y, int filled, boolean charging) {
        p.setColor(0xFFE5EDF5);
        c.drawRect(x + 3, y, x + 7, y + 2, p);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f);
        c.drawRect(x + 1, y + 2, x + 9, y + 15, p);
        p.setStyle(Paint.Style.FILL);

        int steps = Math.max(0, Math.min(5, filled));
        for (int i = 0; i < steps; i++) {
            p.setColor(0xFF91D7F8);
            c.drawRect(x + 3, y + 12 - i * 2, x + 7, y + 14 - i * 2, p);
        }

        if (charging) {
            p.setColor(0xFFFFDE62);
            path.reset();
            path.moveTo(x + 6, y + 3);
            path.lineTo(x + 3, y + 8);
            path.lineTo(x + 5, y + 8);
            path.lineTo(x + 4, y + 12);
            path.lineTo(x + 8, y + 6);
            path.lineTo(x + 6, y + 6);
            path.close();
            c.drawPath(path, p);
        }
    }

    @Override
    public void drawSoftkeys(Canvas c, int w, int h, String left, String center, String right) {
        int top = h - SOFTKEY_H;
        p.setShader(new LinearGradient(0, top, 0, h,
                0xFF394654, 0xFF151C24, Shader.TileMode.CLAMP));
        c.drawRect(0, top, w, h, p);
        p.setShader(null);

        p.setColor(0xFF6E8EAC);
        c.drawRect(0, top, w, top + 1, p);
        p.setColor(0xFF090D12);
        c.drawRect(0, h - 1, w, h, p);

        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(13);
        tp.setColor(0xFFF5F8FB);
        float base = h - 6;

        if (left != null) c.drawText(left, 5, base, tp);
        if (right != null) c.drawText(right, w - 5 - tp.measureText(right), base, tp);
        if (center != null) drawCenterLabel(c, center, w / 2f, base, tp);
    }

    /** N95-style active-standby screen, including the existing shortcut and info rows. */
    public void drawStandby(Canvas c, Rect a, StatusInfo s, List<AppEntry> shortcuts,
                            int selected, int[] rows, int rowFocus) {
        drawWallpaper(c, a);

        int count = shortcuts.size();
        int cell = 37;
        int barTop = a.top + 8;
        int totalW = cell * count;
        int x0 = (a.width() - totalW) / 2;

        if (count > 0) {
            rf.set(x0 - 5, barTop - 3, x0 + totalW + 5, barTop + 38);
            p.setColor(0x55334559);
            c.drawRoundRect(rf, 7, 7, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1);
            p.setColor(0x508ED9FF);
            c.drawRoundRect(rf, 7, 7, p);
            p.setStyle(Paint.Style.FILL);

            for (int i = 0; i < count; i++) {
                int x = x0 + i * cell;
                if (i == selected && rowFocus < 0) {
                    rf.set(x + 1, barTop - 1, x + cell - 1, barTop + 35);
                    drawStandbyHighlight(c, rf);
                }

                Bitmap b = icon(shortcuts.get(i));
                if (b != null) {
                    rf.set(x + 3, barTop + 1, x + 34, barTop + 32);
                    c.drawBitmap(b, null, rf, bp);
                }
            }

            if (selected >= 0 && selected < count && rowFocus < 0) {
                tp.setTypeface(Fonts.BOLD);
                tp.setTextSize(12);
                String label = TextUtils.ellipsize(shortcuts.get(selected).label, tp,
                        a.width() - 16, TextUtils.TruncateAt.END).toString();
                shadowText(c, label, (a.width() - tp.measureText(label)) / 2f,
                        barTop + 51, 0xFFFFFFFF);
            }
        }

        int y = barTop + 61;
        for (int i = 0; i < rows.length; i++, y += 22) {
            boolean focused = i == rowFocus;
            switch (rows[i]) {
                case S60StandbyScreen.ROW_NOTIF: {
                    List<CandybarNotifications.Item> items = CandybarNotifications.items();
                    String text = I18n.notifCount(items.size());
                    if (!items.isEmpty()) text += ": " + items.get(0).title;
                    drawInfoRow(c, a, y, items.isEmpty() ? "candybar.default" : null,
                            items.isEmpty() ? null : items.get(0).pkg, text, focused);
                    break;
                }
                case S60StandbyScreen.ROW_ALARM: {
                    Object[] upcoming = Alarms.upcoming(ctx);
                    String text = upcoming == null ? "" : I18n.t("alarm_next") + " "
                            + I18n.day(dowOf((Long) upcoming[1])) + " "
                            + MsgDraw.clock((Long) upcoming[1]);
                    drawInfoRow(c, a, y, null, "com.android.deskclock", text, focused);
                    break;
                }
                case S60StandbyScreen.ROW_MUSIC: {
                    String text = MusicService.standbyText();
                    drawInfoRow(c, a, y, null, "com.android.music",
                            text == null ? "" : text, focused);
                    break;
                }
                case S60StandbyScreen.ROW_NET:
                    if (s.apOn) {
                        drawInfoRow(c, a, y, "candybar.hotspot", null, s.hotspotLine(), focused);
                    } else {
                        drawInfoRow(c, a, y, s.wifiOn ? "candybar.wlan" : "candybar.wlan_off",
                                null, !s.wifiOn ? I18n.t("wifi_off")
                                        : s.wifiSsid != null ? s.wifiSsid : I18n.t("wifi_none"), focused);
                    }
                    break;
                default:
                    drawInfoRow(c, a, y, "candybar.mobile", null, s.mobileLine(), focused);
            }
        }

        Calendar cal = Calendar.getInstance();
        String time = String.format(Locale.US, "%02d:%02d",
                cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));
        tp.setTypeface(Fonts.LIGHT);
        tp.setTextSize(38);
        float tx = (a.width() - tp.measureText(time)) / 2f;
        tp.setColor(0x99030A12);
        c.drawText(time, tx + 2, a.bottom - 10, tp);
        tp.setColor(0xFFF1F8FF);
        c.drawText(time, tx, a.bottom - 12, tp);
    }

    private static int dowOf(long time) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(time);
        return cal.get(Calendar.DAY_OF_WEEK);
    }

    private void drawWallpaper(Canvas c, Rect a) {
        p.setShader(new LinearGradient(a.left, a.top, a.right, a.bottom,
                new int[]{0xFF071522, 0xFF123B5D, 0xFF06101A}, null, Shader.TileMode.CLAMP));
        c.drawRect(a, p);
        p.setShader(null);

        float cx = a.width() * 0.76f;
        float cy = a.top + a.height() * 0.46f;
        p.setShader(new RadialGradient(cx, cy, a.width() * 0.78f,
                0x664FC5F5, 0x004FC5F5, Shader.TileMode.CLAMP));
        rf.set(cx - a.width(), cy - 60, cx + a.width(), cy + 60);
        c.drawOval(rf, p);
        p.setShader(null);

        path.reset();
        path.moveTo(a.left, a.top + a.height() * 0.55f);
        path.cubicTo(a.width() * 0.28f, a.top + a.height() * 0.30f,
                a.width() * 0.58f, a.top + a.height() * 0.86f,
                a.right, a.top + a.height() * 0.54f);
        path.lineTo(a.right, a.bottom);
        path.lineTo(a.left, a.bottom);
        path.close();

        p.setShader(new LinearGradient(0, a.top, 0, a.bottom,
                0x305ACBF3, 0x003C86C5, Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        p.setShader(null);
    }

    private void drawStandbyHighlight(Canvas c, RectF r) {
        p.setShader(new LinearGradient(0, r.top, 0, r.bottom,
                0xB0449BC8, 0xA0164D7E, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, 5, 5, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1);
        p.setColor(0xFF87D8FF);
        c.drawRoundRect(r, 5, 5, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void drawInfoRow(Canvas c, Rect a, int top, String iconKey, String pkg,
                             String text, boolean focused) {
        if (focused) {
            rf.set(a.left + 4, top + 1, a.right - 4, top + 21);
            drawStandbyHighlight(c, rf);
        } else {
            p.setColor(0x38D9F2FF);
            c.drawRect(a.left + 7, top, a.right - 7, top + 1, p);
        }

        Bitmap b;
        if (pkg != null) {
            Drawable drawable = null;
            try {
                drawable = ctx.getPackageManager().getApplicationIcon(pkg);
            } catch (Exception ignored) { }
            b = icon(new AppEntry("", null, pkg, drawable, null));
        } else {
            b = icon(new AppEntry("", null, iconKey, null, null));
        }

        if (b != null) {
            rf.set(a.left + 8, top + 3, a.left + 24, top + 19);
            c.drawBitmap(b, null, rf, bp);
        }

        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(12);
        String label = TextUtils.ellipsize(text == null ? "" : text, tp,
                a.width() - 42, TextUtils.TruncateAt.END).toString();
        shadowText(c, label, a.left + 30, top + 16,
                focused ? 0xFFFFFFFF : 0xFFE7F3FC);
    }

    private void shadowText(Canvas c, String text, float x, float y, int color) {
        tp.setColor(0xAA000000);
        c.drawText(text, x + 1, y + 1, tp);
        tp.setColor(color);
        c.drawText(text, x, y, tp);
    }

    @Override
    public int gridColumns() {
        return 3;
    }

    @Override
    public int gridRows(Rect a) {
        return Math.max(1, a.height() / 62);
    }

    /** N95-style three-column main menu. */
    @Override
    public void drawMenu(Canvas c, Rect a, List<AppEntry> apps, int selected, int firstRow) {
        p.setShader(new LinearGradient(a.left, a.top, a.right, a.bottom,
                new int[]{0xFF07131F, 0xFF173C59, 0xFF08121D}, null, Shader.TileMode.CLAMP));
        c.drawRect(a, p);
        p.setShader(null);

        p.setColor(0x183FA8D9);
        for (int y = a.top + 12; y < a.bottom; y += 34) {
            c.drawRect(a.left, y, a.right, y + 1, p);
        }

        int cols = gridColumns();
        int rows = gridRows(a);
        int totalRows = (apps.size() + cols - 1) / cols;
        boolean scroll = totalRows > rows;
        int gw = a.width() - (scroll ? 6 : 0);
        float cw = gw / (float) cols;
        float ch = a.height() / (float) rows;

        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                int index = (firstRow + row) * cols + col;
                if (index >= apps.size()) break;

                AppEntry entry = apps.get(index);
                float left = a.left + col * cw;
                float top = a.top + row * ch;

                if (index == selected) {
                    rf.set(left + 3, top + 2, left + cw - 3, top + ch - 2);
                    drawMenuHighlight(c, rf);
                }

                float iconX = left + (cw - 40) / 2f;
                float iconY = top + 5;

                if (entry.action != null && entry.action.startsWith(AppRepo.FOLDER_PREFIX)) {
                    String folderName = entry.action.substring(AppRepo.FOLDER_PREFIX.length());
                    drawFolderIcon(c, iconX, iconY,
                            !LockedFolders.pin(ctx, folderName).isEmpty());
                } else {
                    Bitmap b = icon(entry);
                    if (b != null) {
                        rf.set(iconX, iconY, iconX + 40, iconY + 40);
                        c.drawBitmap(b, null, rf, bp);
                    }
                }

                tp.setTypeface(index == selected ? Fonts.BOLD : Fonts.NORMAL);
                tp.setTextSize(11);
                tp.setColor(0xFFFFFFFF);
                String label = TextUtils.ellipsize(entry.label, tp,
                        cw - 6, TextUtils.TruncateAt.END).toString();
                c.drawText(label, left + (cw - tp.measureText(label)) / 2f, top + ch - 7, tp);
            }
        }

        if (scroll) drawScrollbar(c, a.right - 5, a.top + 3, a.bottom - 3,
                rows, totalRows, firstRow);
    }

    private void drawMenuHighlight(Canvas c, RectF r) {
        p.setShader(new LinearGradient(0, r.top, 0, r.bottom,
                0xFF287FB0, 0xFF10456D, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, 5, 5, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.3f);
        p.setColor(0xFF7EDBFF);
        c.drawRoundRect(r, 5, 5, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void drawFolderIcon(Canvas c, float x, float y, boolean locked) {
        p.setColor(0xFF275274);
        rf.set(x + 4, y + 6, x + 19, y + 15);
        c.drawRoundRect(rf, 3, 3, p);

        p.setShader(new LinearGradient(0, y + 13, 0, y + 34,
                0xFF72C8EA, 0xFF176291, Shader.TileMode.CLAMP));
        rf.set(x + 3, y + 13, x + 37, y + 34);
        c.drawRoundRect(rf, 4, 4, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1);
        p.setColor(0xFFB9EEFF);
        c.drawRoundRect(rf, 4, 4, p);
        p.setStyle(Paint.Style.FILL);

        p.setColor(0x77FFFFFF);
        c.drawRect(x + 6, y + 15, x + 33, y + 17, p);

        if (locked) {
            float lx = x + 29, ly = y + 27;
            p.setColor(0xCC07131F);
            c.drawCircle(lx, ly, 8, p);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(lx, ly, 6.5f, p);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f);
            p.setColor(0xFF31404B);
            rf.set(lx - 2.5f, ly - 5, lx + 2.5f, ly + 1);
            c.drawArc(rf, 180, 180, false, p);
            p.setStyle(Paint.Style.FILL);

            p.setColor(0xFFEFBE48);
            rf.set(lx - 4, ly - 1, lx + 4, ly + 5);
            c.drawRoundRect(rf, 1, 1, p);
            p.setColor(0xFF222222);
            c.drawCircle(lx, ly + 1, 1, p);
        }
    }

    private void drawScrollbar(Canvas c, float x, float top, float bottom,
                               int visible, int total, int first) {
        rf.set(x, top, x + 4, bottom);
        p.setColor(0x554E7A9A);
        c.drawRoundRect(rf, 2, 2, p);

        float thumbH = (bottom - top) * visible / (float) total;
        float thumbY = top + (bottom - top - thumbH) * first
                / (float) Math.max(1, total - visible);
        rf.set(x, thumbY, x + 4, thumbY + thumbH);
        p.setColor(0xFF68C8EF);
        c.drawRoundRect(rf, 2, 2, p);
    }

    @Override
    protected void drawListBackground(Canvas c, Rect full, Rect a) {
        p.setShader(new LinearGradient(0, a.top, 0, a.bottom,
                0xFFEAF0F6, 0xFFC8D4E1, Shader.TileMode.CLAMP));
        c.drawRect(a, p);
        p.setShader(null);
        p.setColor(0x40839BB2);
        c.drawRect(a.left, a.top, a.right, a.top + 1, p);
    }

    @Override
    protected void drawListHighlight(Canvas c, RectF r) {
        p.setShader(new LinearGradient(0, r.top, 0, r.bottom,
                0xFF55B8E4, 0xFF1672AA, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, 4, 4, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1);
        p.setColor(0xFF1B5E89);
        c.drawRoundRect(r, 4, 4, p);
        p.setStyle(Paint.Style.FILL);
    }

    @Override protected int listText(boolean selected) {
        return selected ? 0xFFFFFFFF : 0xFF172B3D;
    }

    @Override protected int listSubText(boolean selected) {
        return selected ? 0xFFE4F5FF : 0xFF65798D;
    }

    @Override
    public BubbleStyle bubbleStyle() {
        BubbleStyle style = new BubbleStyle(
                0xFFF0F4F8, 0xFF172B3D,
                0xFF1680B9, 0xFFFFFFFF,
                0xFF35B7EA, 0xFF708194);
        style.inBorder = 0xFFB1C2D2;
        return style;
    }

    @Override public int popupRows(Rect area) {
        return Math.max(1, (area.height() - 12) / 22);
    }

    @Override
    public void drawPopup(Canvas c, Rect a, String[] items, int selected, int first) {
        if (items == null || items.length == 0) return;

        int rows = Math.min(items.length, popupRows(a));
        boolean scroll = items.length > rows;
        int rowH = 22;
        int width = Math.min(180, a.width() - 6);
        int height = rows * rowH + 8;
        float left = a.left + 3;
        float bottom = a.bottom - 2;
        float top = bottom - height;

        rf.set(left + 2, top + 2, left + width + 2, bottom + 2);
        p.setColor(0x88000000);
        c.drawRoundRect(rf, 5, 5, p);

        rf.set(left, top, left + width, bottom);
        p.setShader(new LinearGradient(0, top, 0, bottom,
                0xFF263B4F, 0xFF101B27, Shader.TileMode.CLAMP));
        c.drawRoundRect(rf, 5, 5, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.4f);
        p.setColor(0xFF55BCE8);
        c.drawRoundRect(rf, 5, 5, p);
        p.setStyle(Paint.Style.FILL);

        tp.setTextSize(13);
        float textW = width - 18 - (scroll ? 7 : 0);

        for (int row = 0; row < rows; row++) {
            int i = first + row;
            if (i >= items.length) break;

            float rowTop = top + 4 + row * rowH;
            if (i == selected) {
                rf.set(left + 4, rowTop, left + width - 4 - (scroll ? 6 : 0),
                        rowTop + rowH);
                p.setShader(new LinearGradient(0, rf.top, 0, rf.bottom,
                        0xFF328FBE, 0xFF14577F, Shader.TileMode.CLAMP));
                c.drawRoundRect(rf, 3, 3, p);
                p.setShader(null);
            }

            tp.setTypeface(i == selected ? Fonts.BOLD : Fonts.NORMAL);
            tp.setColor(0xFFFFFFFF);
            String label = TextUtils.ellipsize(items[i], tp, textW,
                    TextUtils.TruncateAt.END).toString();
            c.drawText(label, left + 10, rowTop + 16, tp);
        }

        if (scroll) {
            drawScrollbar(c, left + width - 7, top + 4, bottom - 4,
                    rows, items.length, first);
        }
    }

    @Override
    public void drawToast(Canvas c, Rect a, String text) {
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(13);
        String label = TextUtils.ellipsize(text, tp, a.width() - 24,
                TextUtils.TruncateAt.END).toString();

        float cx = a.centerX();
        float cy = a.centerY();
        rf.set(cx - tp.measureText(label) / 2 - 12, cy - 17,
                cx + tp.measureText(label) / 2 + 12, cy + 17);

        p.setColor(0xF01A2A39);
        c.drawRoundRect(rf, 5, 5, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.4f);
        p.setColor(0xFF55BCE8);
        c.drawRoundRect(rf, 5, 5, p);
        p.setStyle(Paint.Style.FILL);

        tp.setColor(0xFFFFFFFF);
        c.drawText(label, cx - tp.measureText(label) / 2, cy + 5, tp);
    }

    @Override
    public void drawDebug(Canvas c, Rect a, String text) {
        p.setColor(0xD0000000);
        c.drawRect(a.left, a.bottom - 17, a.right, a.bottom, p);
        tp.setTypeface(Typeface.MONOSPACE);
        tp.setTextSize(10);
        tp.setColor(0xFF7CFC00);
        c.drawText(text, a.left + 3, a.bottom - 4, tp);
    }
}

package com.candybar.launcher;

import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.text.TextUtils;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** One engine, three eras. A new look is a new Era row. Standby, popups and folders come from S60Shell. */
public final class RetroShell extends S60Shell {

    static final class Era {
        final String id, name;
        final int cols, rowH, bgTop, bgBottom, bar, text, focus, focusText;
        final float radius;
        Era(String id, String name, int cols, int rowH, int bgTop, int bgBottom, int bar,
            int text, int focus, int focusText, float radius) {
            this.id = id; this.name = name; this.cols = cols; this.rowH = rowH;
            this.bgTop = bgTop; this.bgBottom = bgBottom; this.bar = bar; this.text = text;
            this.focus = focus; this.focusText = focusText; this.radius = radius;
        }
    }

    static final Era[] ERAS = {
        new Era("era_mono", "Classic Mono", 1, 34, 0xFFB7C77A, 0xFFA8BA68, 0xFFA8BA68,
                0xFF1E2A0E, 0xFF1E2A0E, 0xFFB7C77A, 0),
        new Era("era_mid", "Colour Grid", 3, 72, 0xFF5B8FD6, 0xFFDDEBFA, 0xFF1F4F93,
                0xFF0C1B33, 0xFFFFB238, 0xFF111111, 6),
        new Era("era_prime", "Prime Dark", 4, 68, 0xFF1B2130, 0xFF05070B, 0xCC000000,
                0xFFFFFFFF, 0xFF1AA7E8, 0xFFFFFFFF, 12),
        // Symbian Anna (2011): the bright blue rounded-icon look of the Symbian^3 update.
        new Era("era_anna", "Symbian Anna", 3, 76, 0xFF0B5FBF, 0xFF3E97E6, 0xFF0A4E9E,
                0xFFFFFFFF, 0xFFFFFFFF, 0xFF0A4E9E, 10),
    };

    private static final int TOP = 28, BOTTOM = 24;
    private final Era era;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    RetroShell(Context ctx, Era era) { super(ctx); this.era = era; }

    static Era find(String id) {
        for (Era e : ERAS) if (e.id.equals(id)) return e;
        return null;
    }

    @Override public String id() { return era.id; }
    @Override public String name() { return era.name; }
    @Override public String[] skinIds() { return new String[] {era.id}; }
    @Override public String skinName(String s) { return era.name; }
    @Override public String skin() { return era.id; }
    @Override public void setSkin(String s) { }
    @Override public Rect content(int w, int h, boolean titled) { return new Rect(0, TOP, w, h - BOTTOM); }

    private void text(Canvas c, String s, float x, float y, float max, int color, int size, Paint.Align align) {
        if (s == null) return;
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(size);
        tp.setColor(color);
        tp.setTextAlign(align);
        c.drawText(TextUtils.ellipsize(s, tp, max, TextUtils.TruncateAt.END).toString(), x, y, tp);
    }

    private void fill(Canvas c, float l, float t, float right, float b, int color, float radius) {
        p.setShader(null);
        p.setColor(color);
        r.set(l, t, right, b);
        c.drawRoundRect(r, radius, radius, p);
    }

    @Override protected void drawListBackground(Canvas c, Rect full, Rect a) {
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, full.top, 0, full.bottom, era.bgTop, era.bgBottom, Shader.TileMode.CLAMP));
        c.drawRect(full, p);
        p.setShader(null);
    }

    private int barText() { return era.cols == 1 ? era.text : Color.WHITE; }

    @Override public void drawStatus(Canvas c, int w, StatusInfo s, String title) {
        fill(c, 0, 0, w, TOP, era.bar, 0);
        for (int i = 0; i < 4; i++)
            fill(c, 4 + i * 5, 19 - i * 4, 7 + i * 5, 22,
                 s.inService && i < s.signalLevel ? barText() : 0x55808080, 0);
        Calendar now = Calendar.getInstance();
        String time = TimeFmt.hhmm(now);
        text(c, title != null ? title : time, w / 2f, 19, w - 100, barText(), 13, Paint.Align.CENTER);
        text(c, (s.charging ? "+" : "") + s.batteryPercent + "%", w - 4, 19, 45, barText(), 11, Paint.Align.RIGHT);
    }

    @Override public void drawSoftkeys(Canvas c, int w, int h, String left, String center, String right) {
        fill(c, 0, h - BOTTOM, w, h, era.bar, 0);
        float y = h - 7;
        text(c, left, 6, y, w / 3f, barText(), 13, Paint.Align.LEFT);
        text(c, center, w / 2f, y, w / 3f, barText(), 12, Paint.Align.CENTER);
        text(c, right, w - 6, y, w / 3f, barText(), 13, Paint.Align.RIGHT);
    }

    @Override public int gridColumns() { return era.cols; }
    @Override public int gridRows(Rect a) { return Math.max(1, a.height() / era.rowH); }

    @Override public void drawMenu(Canvas c, Rect a, List<AppEntry> apps, int selected, int firstRow) {
        drawListBackground(c, a, a);
        float cw = a.width() / (float) era.cols;
        int first = firstRow * era.cols;
        int end = Math.min(apps.size(), first + gridRows(a) * era.cols);
        for (int i = first; i < end; i++) {
            AppEntry e = apps.get(i);
            float x = a.left + (i % era.cols) * cw;
            float y = a.top + (i / era.cols - firstRow) * era.rowH;
            boolean sel = i == selected;
            if (sel) fill(c, x + 2, y + 2, x + cw - 2, y + era.rowH - 2, era.focus, era.radius);
            int color = sel ? era.focusText : era.text;
            if (era.cols == 1) {   // mono: numbered text list, no icons
                text(c, (i - first + 1) + "  " + e.label, x + 10, y + 22, cw - 20, color, 15, Paint.Align.LEFT);
            } else {
                int size = era.cols == 3 ? 42 : 36;
                Bitmap b = e.component == null ? null : CustomIcons.load(ctx, e.packageName());
                if (b == null) b = icon(e);
                float l = x + (cw - size) / 2;
                if (b != null) {
                    r.set(l, y + 7, l + size, y + 7 + size);
                    c.drawBitmap(b, null, r, p);
                }
                text(c, e.label, x + cw / 2, y + era.rowH - 8, cw - 4, color, 10, Paint.Align.CENTER);
            }
        }
    }
}

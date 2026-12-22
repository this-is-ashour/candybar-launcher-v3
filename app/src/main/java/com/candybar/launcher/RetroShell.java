package com.candybar.launcher;

import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.text.TextUtils;
import java.util.Calendar;
import java.util.List;

/** One engine, three eras, each with its own colour themes. Standby, popups and folders come from S60Shell. */
public final class RetroShell extends S60Shell {

    static final class Era {
        final String id;
        final int cols, rowH;
        final float radius;
        final Look[] looks;
        Era(String id, int cols, int rowH, float radius, Look... looks) {
            this.id = id; this.cols = cols; this.rowH = rowH; this.radius = radius; this.looks = looks;
        }
    }

    /** Colours of an era. */
    static final class Look {
        final String id;
        final int bgTop, bgBottom, bar, text, focus, focusText;
        Look(String id, int bgTop, int bgBottom, int bar, int text, int focus, int focusText) {
            this.id = id; this.bgTop = bgTop; this.bgBottom = bgBottom; this.bar = bar; this.text = text;
            this.focus = focus; this.focusText = focusText;
        }
    }

    /** One-colour display: paper and ink only. */
    private static Look mono(String id, int paper, int ink) {
        int dark = Colors.mix(paper, 0xFF000000, 0.08f);
        return new Look(id, paper, dark, dark, ink, ink, paper);
    }

    /** The first look of an era is its default; an era's id was its only look before, so those ids stay. */
    static final Era[] ERAS = {
        new Era("era_mono", 1, 34, 0,
            mono("era_mono", 0xFFB7C77A, 0xFF1E2A0E),       // green backlight (3310)
            mono("mono_grey", 0xFFC3CABB, 0xFF20241C),      // backlight off
            mono("mono_blue", 0xFF9CC4EC, 0xFF0C2140),      // blue backlight (3410)
            mono("mono_amber", 0xFFF0A93C, 0xFF331C00),
            mono("mono_night", 0xFF10203C, 0xFFCFE4FF)),    // inverted
        new Era("era_mid", 3, 72, 6,
            new Look("era_mid", 0xFF5B8FD6, 0xFFDDEBFA, 0xFF1F4F93, 0xFF0C1B33, 0xFFFFB238, 0xFF111111),
            new Look("mid_silver", 0xFFB4BDC8, 0xFFF4F6F8, 0xFF56616E, 0xFF1C2329, 0xFF2F7FD0, 0xFFFFFFFF),
            new Look("mid_green", 0xFF7DB66A, 0xFFE8F5DD, 0xFF2D6424, 0xFF122A0C, 0xFFFFE169, 0xFF111111),
            new Look("mid_rose", 0xFFE08FB0, 0xFFFCEAF1, 0xFF8E2E58, 0xFF3A0E22, 0xFFFFFFFF, 0xFF8E2E58),
            new Look("mid_sunset", 0xFFF08A4A, 0xFFFFE9C2, 0xFF8A2F3C, 0xFF3A1410, 0xFF8A2F3C, 0xFFFFFFFF)),
        new Era("era_prime", 4, 68, 12,
            new Look("era_prime", 0xFF1B2130, 0xFF05070B, 0xFF05070B, 0xFFFFFFFF, 0xFF1AA7E8, 0xFFFFFFFF),
            new Look("prime_red", 0xFF2A1416, 0xFF080304, 0xFF080304, 0xFFFFFFFF, 0xFFE03A48, 0xFFFFFFFF),
            new Look("prime_green", 0xFF14261C, 0xFF030805, 0xFF030805, 0xFFFFFFFF, 0xFF34B46A, 0xFFFFFFFF),
            new Look("prime_gold", 0xFF2A2314, 0xFF080602, 0xFF080602, 0xFFFFF5DB, 0xFFD9A93A, 0xFF1C1404),
            new Look("prime_light", 0xFFFFFFFF, 0xFFE4E9EE, 0xFF2B3540, 0xFF1B232B, 0xFF1A8FD0, 0xFFFFFFFF)),
    };

    /** S60's parts of the interface (standby, lists, popups) in this era's colours. */
    private static Palette palette(Era era, Look k) {
        boolean mono = era.cols == 1, dark = Colors.luma(k.bgBottom) < 0.5f;
        Palette q = S60Shell.make(dark, k.focus, dark ? k.bgTop : k.bar, k.text);
        q.wallpaper = mono ? new int[]{k.bgTop, k.bgTop, k.bgBottom, k.bgBottom}
                : new int[]{k.bgTop, Colors.mix(k.bgTop, k.bgBottom, 0.4f), Colors.mix(k.bgTop, k.bgBottom, 0.75f), k.bgBottom};
        q.menuTop = k.bgTop;
        q.menuBottom = k.bgBottom;
        q.menuText = q.popupText = k.text;
        q.infoText = q.clockText = k.text;
        q.shadow = dark && !mono ? 0x80000000 : 0;
        q.infoLine = Colors.alpha(k.text, 0x38);
        q.popupBg = dark ? Colors.mix(k.bgTop, 0xFF000000, 0.2f) : mono ? k.bgTop : 0xFFFFFFFF;
        q.popupHiTop = k.focus;
        q.popupHiBottom = mono ? k.focus : Colors.mix(k.focus, 0xFF000000, 0.12f);
        q.popupHiText = k.focusText;
        if (mono) { q.lens = q.lens2 = 0; }
        q.scrollThumb = q.hiBorder = mono ? k.text : k.focus;
        return q;
    }

    private static final int TOP = 28, BOTTOM = 24;
    private final Era era;
    private Look look;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Fonts.TEXT);
    private final RectF r = new RectF();

    RetroShell(Context ctx, Era era) { super(ctx); this.era = era; setSkin(null); }

    static Era find(String id) {
        for (Era e : ERAS) if (e.id.equals(id)) return e;
        return null;
    }

    @Override public String id() { return era.id; }
    @Override public String name() { return Shells.name(era.id); }
    @Override public String[] skinIds() {
        String[] ids = new String[era.looks.length];
        for (int i = 0; i < ids.length; i++) ids[i] = era.looks[i].id;
        return ids;
    }
    @Override public String skinName(String s) { return I18n.t("skin_" + s); }
    @Override public String skin() { return look.id; }
    @Override public void setSkin(String s) {
        look = era.looks[0];
        for (Look k : era.looks) if (k.id.equals(s)) look = k;
        pal = palette(era, look);
    }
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
        p.setShader(new LinearGradient(0, full.top, 0, full.bottom, look.bgTop, look.bgBottom, Shader.TileMode.CLAMP));
        c.drawRect(full, p);
        p.setShader(null);
    }

    private int barText() { return era.cols == 1 ? look.text : Color.WHITE; }

    @Override protected void drawListHighlight(Canvas c, RectF b) { fill(c, b.left, b.top, b.right, b.bottom, look.focus, Math.min(era.radius, 8)); }
    @Override protected int listText(boolean sel) { return sel ? look.focusText : look.text; }
    @Override protected int listSubText(boolean sel) { return Colors.alpha(listText(sel), 0xB8); }
    @Override public BubbleStyle bubbleStyle() {
        BubbleStyle b = super.bubbleStyle();
        b.in = pal.dark ? 0xFF262C36 : era.cols == 1 ? look.bgTop : 0xFFFFFFFF;
        b.inText = look.text;
        b.out = b.focus = look.focus;
        b.outText = look.focusText;
        if (!pal.dark) b.inBorder = Colors.alpha(look.text, 0x60);
        return b;
    }

    @Override public void drawStatus(Canvas c, int w, StatusInfo s, String title) {
        fill(c, 0, 0, w, TOP, look.bar, 0);
        for (int i = 0; i < 4; i++)
            fill(c, 4 + i * 5, 19 - i * 4, 7 + i * 5, 22,
                 s.inService && i < s.signalLevel ? barText() : 0x55808080, 0);
        Calendar now = Calendar.getInstance();
        String time = TimeFmt.hm(now);
        text(c, title != null ? title : time, w / 2f, 19, w - 100, barText(), 13, Paint.Align.CENTER);
        text(c, (s.charging ? "+" : "") + s.batteryPercent + "%", w - 4, 19, 45, barText(), 11, Paint.Align.RIGHT);
    }

    @Override public void drawSoftkeys(Canvas c, int w, int h, String left, String center, String right) {
        fill(c, 0, h - BOTTOM, w, h, look.bar, 0);
        float y = h - 7;
        text(c, left, 6, y, w / 3f, barText(), 13, Paint.Align.LEFT);
        text(c, center, w / 2f, y, w / 3f, barText(), 12, Paint.Align.CENTER);
        text(c, right, w - 6, y, w / 3f, barText(), 13, Paint.Align.RIGHT);
    }

    @Override public int gridColumns() { return era.cols; }
    @Override public int gridRows(Rect a) { return Math.max(1, a.height() / era.rowH); }

    @Override public void drawMenu(Canvas c, Rect a, List<AppEntry> apps, int selected, int firstRow, String folder) {
        drawListBackground(c, a, a);
        float cw = a.width() / (float) era.cols;
        int first = firstRow * era.cols;
        int end = Math.min(apps.size(), first + gridRows(a) * era.cols);
        for (int i = first; i < end; i++) {
            AppEntry e = apps.get(i);
            float x = a.left + (i % era.cols) * cw;
            float y = a.top + (i / era.cols - firstRow) * era.rowH;
            boolean sel = i == selected;
            if (sel) fill(c, x + 2, y + 2, x + cw - 2, y + era.rowH - 2, look.focus, era.radius);
            int color = sel ? look.focusText : look.text;
            if (era.cols == 1) {   // mono: numbered text list, no icons
                text(c, (I18n.rtl() ? "\u200F" : "") + (i - first + 1) + "  " + e.label, x + 10, y + 22, cw - 20, color, 15, Paint.Align.LEFT);
            } else {
                int size = era.cols == 3 ? 42 : 36;
                drawMenuIcon(c, e, x + (cw - size) / 2, y + 7, size);
                text(c, e.label, x + cw / 2, y + era.rowH - 8, cw - 4, color, 10, Paint.Align.CENTER);
            }
        }
    }
}

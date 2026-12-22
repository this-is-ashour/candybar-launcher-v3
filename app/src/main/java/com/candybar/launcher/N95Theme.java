package com.candybar.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * A theme of the N95 interface: colours plus two wallpapers. As in S60 3rd Edition themes, the wallpaper runs behind
 * the whole display (status pane, content, softkeys): one picture for standby, a calmer one for menus and lists.
 */
final class N95Theme {
    /** Wallpaper size; blits scale from here. */
    static final int W = 240, H = 320;
    static final int STANDBY = 0, LIST = 1;

    static final String[] IDS = {"n95_deep_plum", "n95_sand", "n95_8gb", "n95_blue"};

    final String id;
    /** Text and indicators on the standby wallpaper. */
    int standbyText;
    /** On the list wallpaper the status pane, the softkeys and the lists can each need their own colour. */
    int statusText, softText, listText;
    int hiTop, hiBottom, hiBorder, hiText;
    /** Selection bar over the (dark) standby wallpaper. */
    int barTop, barBottom, barBorder;
    int popupTop, popupBottom, popupText, popupBorder, popupHiTop, popupHiBottom;
    int accent;
    int bubbleIn, bubbleInText, bubbleOut, bubbleBorder;
    private int[] standby, list;
    private float[] standbyStops, listStops;
    private int glowA, glowB, shard, arc;

    private final Bitmap[] walls = new Bitmap[2];

    private N95Theme(String id) { this.id = id; }

    /** Unknown ids give the default theme. */
    static N95Theme create(String id) {
        if ("n95_sand".equals(id)) return sand();
        if ("n95_8gb".equals(id)) return black();
        if ("n95_blue".equals(id)) return blue();
        return plum();
    }

    /** Deep Plum: purple and blue light on dark for standby, pale mauve paper folds for the menu. */
    private static N95Theme plum() {
        N95Theme t = new N95Theme(IDS[0]);
        t.standbyText = 0xFFFFFFFF;
        t.statusText = 0xFF1E1220; t.softText = 0xFF1E1220; t.listText = 0xFF24162A;
        t.hiTop = 0xE8FFFFFF; t.hiBottom = 0xB8FBEFF8; t.hiBorder = 0xFF6A4468; t.hiText = 0xFF24162A;
        t.barTop = 0xB0D79AD0; t.barBottom = 0xB06A2F86; t.barBorder = 0xFFF0C8EC;
        t.popupTop = 0xFFFCF7FB; t.popupBottom = 0xFFE3D5DF; t.popupText = 0xFF24162A; t.popupBorder = 0xFF6A4468;
        t.popupHiTop = 0xFFA2649C; t.popupHiBottom = 0xFF602F5E;
        t.accent = 0xFF7A3F78;
        t.bubbleIn = 0xFFFFFFFF; t.bubbleInText = 0xFF24162A; t.bubbleOut = 0xFF7A3F78; t.bubbleBorder = 0xFFBFA6BA;
        t.standby = new int[]{0xFF120A2A, 0xFF35124F, 0xFF241048, 0xFF0B1238};
        t.standbyStops = new float[]{0f, 0.35f, 0.7f, 1f};
        t.glowA = 0xC8C23C9E; t.glowB = 0xB02F6FDC; t.arc = 0x30FFFFFF;
        t.list = new int[]{0xFFF1E8EE, 0xFFE2D5DD, 0xFFCFBDC8, 0xFFAE92A5};
        t.listStops = new float[]{0f, 0.45f, 0.82f, 1f};
        t.shard = 0xFF6E5265;
        return t;
    }

    /** Sand: warm brown fading into gold. */
    private static N95Theme sand() {
        N95Theme t = new N95Theme(IDS[1]);
        t.standbyText = 0xFFFFF9E8;
        t.statusText = 0xFFFFF9E8; t.softText = 0xFF2C210C; t.listText = 0xFF2C210C;
        t.hiTop = 0xF0FFFBEA; t.hiBottom = 0xD0E9D49A; t.hiBorder = 0xFF7A5C24; t.hiText = 0xFF2C210C;
        t.barTop = 0xB0F2D48C; t.barBottom = 0xB08A6424; t.barBorder = 0xFFFFE9B0;
        t.popupTop = 0xFFFFFCF2; t.popupBottom = 0xFFEBDDB8; t.popupText = 0xFF2C210C; t.popupBorder = 0xFF7A5C24;
        t.popupHiTop = 0xFFB58C40; t.popupHiBottom = 0xFF6F4E18;
        t.accent = 0xFF80591C;
        t.bubbleIn = 0xFFFFFDF5; t.bubbleInText = 0xFF2C210C; t.bubbleOut = 0xFF80591C; t.bubbleBorder = 0xFFBFA467;
        t.standby = new int[]{0xFF1B1206, 0xFF4B3514, 0xFF6E5122, 0xFF20150A};
        t.standbyStops = new float[]{0f, 0.4f, 0.72f, 1f};
        t.glowA = 0xA0F0B848; t.glowB = 0x70FFE2A0; t.arc = 0x30FFF0C8;
        t.list = new int[]{0xFF2B2010, 0xFF594524, 0xFFD2BC82, 0xFFE3D3A0, 0xFFC9B272};
        t.listStops = new float[]{0f, 0.125f, 0.2f, 0.6f, 1f};
        t.shard = 0xFF7A5C24;
        return t;
    }

    /** The N95 8GB's black theme with its blue highlight. */
    private static N95Theme black() {
        N95Theme t = new N95Theme(IDS[2]);
        t.standbyText = t.statusText = t.softText = t.listText = t.hiText = t.popupText = 0xFFFFFFFF;
        t.hiTop = 0xFF4C95DC; t.hiBottom = 0xFF133F70; t.hiBorder = 0xFF9CD0FA;
        t.barTop = 0xD04C95DC; t.barBottom = 0xD0133F70; t.barBorder = 0xFF9CD0FA;
        t.popupTop = 0xFF2E343B; t.popupBottom = 0xFF12151A; t.popupBorder = 0xFF8D99A6;
        t.popupHiTop = 0xFF4C95DC; t.popupHiBottom = 0xFF133F70;
        t.accent = 0xFF6BB4F5;
        t.bubbleIn = 0xFF2B3037; t.bubbleInText = 0xFFFFFFFF; t.bubbleOut = 0xFF1C5796;
        t.standby = new int[]{0xFF020305, 0xFF11161D, 0xFF0A1626, 0xFF000000};
        t.standbyStops = new float[]{0f, 0.4f, 0.75f, 1f};
        t.glowA = 0x902A6FC0; t.glowB = 0x505C6C80; t.arc = 0x2078B8F0;
        t.list = new int[]{0xFF050607, 0xFF1D2126, 0xFF262A30, 0xFF08090B};
        t.listStops = new float[]{0f, 0.35f, 0.7f, 1f};
        t.shard = 0xFFB4C4D4;
        return t;
    }

    /** The built-in S60 3rd Edition theme: white running into teal, green highlight. */
    private static N95Theme blue() {
        N95Theme t = new N95Theme(IDS[3]);
        t.standbyText = 0xFFFFFFFF;
        t.statusText = t.softText = t.listText = t.hiText = t.popupText = 0xFF052830;
        t.hiTop = 0xFFCDF08E; t.hiBottom = 0xFF7CC63A; t.hiBorder = 0xFF3F8412;
        t.barTop = 0xD0A6DE5C; t.barBottom = 0xD04E9A20; t.barBorder = 0xFFE2FFB8;
        t.popupTop = 0xFFFFFFFF; t.popupBottom = 0xFFD8EEF2; t.popupBorder = 0xFF1B7D93;
        t.popupHiTop = 0xFF3AA6BC; t.popupHiBottom = 0xFF0E6276;
        t.accent = 0xFF0F6F86;
        t.bubbleIn = 0xFFFFFFFF; t.bubbleInText = 0xFF052830; t.bubbleOut = 0xFF0F6F86; t.bubbleBorder = 0xFF8CC4CF;
        t.standby = new int[]{0xFF053A52, 0xFF0A6480, 0xFF1C8CA4, 0xFF0A566C};
        t.standbyStops = new float[]{0f, 0.4f, 0.8f, 1f};
        t.glowA = 0x9058D8E8; t.glowB = 0x50FFFFFF; t.arc = 0x60FFFFFF;
        t.list = new int[]{0xFFFFFFFF, 0xFFEAF6F8, 0xFFBFE2E8, 0xFF62B4C4};
        t.listStops = new float[]{0f, 0.3f, 0.72f, 1f};
        t.shard = 0;   // rings instead
        return t;
    }

    /** The wallpaper, drawn once and kept (large gradients on every key press are slow on this phone). */
    Bitmap wall(int kind) {
        if (walls[kind] == null) {
            Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            if (kind == STANDBY) paintStandby(c);
            else paintList(c);
            walls[kind] = b;
        }
        return walls[kind];
    }

    private static void fill(Canvas c, Paint p, int[] colors, float[] stops) {
        p.setShader(new LinearGradient(0, 0, 0, H, colors, stops, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);
    }

    private static void glow(Canvas c, Paint p, float x, float y, float r, int color) {
        p.setShader(new RadialGradient(x, y, r, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
        p.setShader(null);
    }

    private void paintStandby(Canvas c) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        fill(c, p, standby, standbyStops);
        glow(c, p, 190, 190, 150, glowA);
        glow(c, p, 40, 262, 140, glowB);
        // light trails sweeping up to the right
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        Path path = new Path();
        for (int i = 0; i < 9; i++) {
            int alpha = (arc >>> 24) * (9 - i) / 9;
            p.setColor((arc & 0x00FFFFFF) | alpha << 24);
            p.setStrokeWidth(i % 3 == 0 ? 1.6f : 0.8f);
            path.reset();
            path.moveTo(-20, 300 - i * 9);
            path.cubicTo(70, 318 - i * 16, 130, 210 - i * 5, 262, 176 + i * 11);
            c.drawPath(path, p);
        }
    }

    private void paintList(Canvas c) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        fill(c, p, list, listStops);
        if (shard == 0) paintRings(c, p);
        else paintFolds(c, p);
    }

    private static void paintRings(Canvas c, Paint p) {
        p.setStyle(Paint.Style.STROKE);
        p.setColor(0x90FFFFFF);
        p.setStrokeWidth(2f);
        c.drawOval(new RectF(-60, 120, 170, 350), p);
        p.setStrokeWidth(1.2f);
        c.drawOval(new RectF(60, 60, 330, 330), p);
        p.setStrokeWidth(5f);
        p.setColor(0x38FFFFFF);
        c.drawOval(new RectF(-140, 200, 260, 560), p);
    }

    /** Folded paper: overlapping translucent facets. */
    private void paintFolds(Canvas c, Paint p) {
        float[][] facets = {
                {150, 0, 240, 0, 240, 120, 196, 86},
                {118, 118, 214, 92, 240, 168, 176, 214},
                {176, 214, 240, 168, 240, 320, 150, 320},
                {96, 236, 176, 214, 150, 320, 62, 320},
                {0, 250, 96, 236, 62, 320, 0, 320},
                {118, 118, 176, 214, 96, 236, 74, 168}};
        int[] alpha = {0x16, 0x26, 0x34, 0x1E, 0x12, 0x12};
        int rgb = shard & 0x00FFFFFF;
        Path path = new Path();
        for (int i = 0; i < facets.length; i++) {
            float[] f = facets[i];
            path.reset();
            path.moveTo(f[0], f[1]);
            for (int k = 2; k < f.length; k += 2) path.lineTo(f[k], f[k + 1]);
            path.close();
            p.setShader(new LinearGradient(f[0], f[1], f[4], f[5], rgb | alpha[i] << 24, rgb | (alpha[i] / 3) << 24,
                    Shader.TileMode.CLAMP));
            c.drawPath(path, p);
        }
        p.setShader(null);
    }
}

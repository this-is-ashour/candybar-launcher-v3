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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Nokia S60 interface (3rd Edition layout), laid out for the ZMI Z1's 240x320 screen. */
public class S60Shell extends Shell {
    private static final int STATUS_H = 50, SOFTKEY_H = 22, SIDE = 16;

    /** A skin ("Tema") of the S60 interface: just colours, the layout is shared. */
    static final class Palette {
        boolean dark;
        int statusTop, statusBottom, statusLine, statusShade, statusText;
        int softTop, softBottom, softLine, softText;
        int[] wallpaper; float[] wallpaperStops; int lens, lens2;
        int menuTop, menuBottom, menuText;
        int hiTop, hiBottom, hiBorder;
        int popupBg, popupText, popupHiTop, popupHiBottom, popupHiText;
        int scrollTrack, scrollThumb, infoText, infoLine, clockText;
        int barOn, barOff;
        int folderBack, folderFrontTop, folderFrontBottom, folderEdge;
    }

    private static final Palette BLUE = new Palette();
    private static final Palette NIGHT = new Palette();
    private static final Palette SILVER = new Palette();
    private static final Palette XPRESS = new Palette();
    private static final Palette OLIVE = new Palette();
    private static final Palette BELLE = new Palette();
    private static final Palette GOLD = new Palette();
    private static final Palette N95_PLUM = new Palette();
    private static final Palette N95_SAND = new Palette();
    private static final Palette N95_8GB = new Palette();
    private static final Map<String, Palette> PALETTES = new HashMap<>();

    static {
        // S60 3rd Edition default theme (Blue)
        Palette b = BLUE;
        b.dark = false;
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
        b.folderBack = 0xFF285EB0;
        bFolder(b, 0xFFFFDF73, 0xFFE29D18, 0xFF996200);

        // S60 5th Edition / Symbian^1 black theme (Night)
        Palette n = NIGHT;
        n.dark = true;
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
        n.folderBack = 0xFF3A64A0;
        bFolder(n, 0xFF6BA6E8, 0xFF2D5D9B, 0xFF1A3A66);

        // Classic Nokia 6600 / N70 Silver
        Palette s = SILVER;
        s.dark = false;
        s.statusTop = 0xFF8E9DB0; s.statusBottom = 0xFF48576B; s.statusLine = 0x66FFFFFF; s.statusShade = 0xFF2C3747;
        s.statusText = 0xFFFFFFFF;
        s.softTop = 0xFFF7F8FA; s.softBottom = 0xFFC5CCD6; s.softLine = 0xFF9AA4B2; s.softText = 0xFF1F2A38;
        s.wallpaper = new int[]{0xFF5B6D82, 0xFF90A2B5, 0xFFD5DEE8, 0xFFF2F5F8};
        s.wallpaperStops = new float[]{0f, 0.45f, 0.8f, 1f};
        s.lens = 0x55FFFFFF; s.lens2 = 0x33FFFFFF;
        s.menuTop = 0xFFFAFAFC; s.menuBottom = 0xFFDEE4EC; s.menuText = 0xFF1E2836;
        s.hiTop = 0xFFFFFFFF; s.hiBottom = 0xFFB8C7DB; s.hiBorder = 0xFF4F6C94;
        s.popupBg = 0xFFF7F8FA; s.popupText = 0xFF1E2836; s.popupHiTop = 0xFF6B84A6; s.popupHiBottom = 0xFF3C5373;
        s.popupHiText = 0xFFFFFFFF;
        s.scrollTrack = 0x404F6C94; s.scrollThumb = 0xFF4F6C94;
        s.infoText = 0xFFFFFFFF; s.infoLine = 0x50FFFFFF; s.clockText = 0xFFFFFFFF;
        s.barOn = 0xFFFFFFFF; s.barOff = 0x40FFFFFF;
        s.folderBack = 0xFF5B718F;
        bFolder(s, 0xFFFFE27A, 0xFFDBA021, 0xFF8F630A);

        // Nokia XpressMusic Red (5310 / 5800)
        Palette x = XPRESS;
        x.dark = true;
        x.statusTop = 0xFF9E0B22; x.statusBottom = 0xFF2B0309; x.statusLine = 0x44FF8899; x.statusShade = 0xFF550814;
        x.statusText = 0xFFFFFFFF;
        x.softTop = 0xFF2C2C2C; x.softBottom = 0xFF0D0D0D; x.softLine = 0xFF881122; x.softText = 0xFFFFFFFF;
        x.wallpaper = new int[]{0xFF0C0406, 0xFF300810, 0xFF7A0D20, 0xFF100406};
        x.wallpaperStops = new float[]{0f, 0.48f, 0.82f, 1f};
        x.lens = 0x38FF2244; x.lens2 = 0x1AFFFFFF;
        x.menuTop = 0xFF0B0B0C; x.menuBottom = 0xFF1A0D10; x.menuText = 0xFFFFFFFF;
        x.hiTop = 0xFF7A1424; x.hiBottom = 0xFF3A060E; x.hiBorder = 0xFFE32440;
        x.popupBg = 0xFF1A1415; x.popupText = 0xFFFFFFFF; x.popupHiTop = 0xFFD9233E; x.popupHiBottom = 0xFF850C1F;
        x.popupHiText = 0xFFFFFFFF;
        x.scrollTrack = 0x40E32440; x.scrollThumb = 0xFFE32440;
        x.infoText = 0xFFF5EAEA; x.infoLine = 0x38FF6677; x.clockText = 0xFFFFFFFF;
        x.barOn = 0xFFFFFFFF; x.barOff = 0x40FFFFFF;
        x.folderBack = 0xFF8A1022;
        bFolder(x, 0xFFEB425B, 0xFF9C1429, 0xFF570713);

        // Nokia E-Series Business Olive (E71 / E72)
        Palette o = OLIVE;
        o.dark = true;
        o.statusTop = 0xFF5E6642; o.statusBottom = 0xFF242916; o.statusLine = 0x44D8E0B0; o.statusShade = 0xFF3E452A;
        o.statusText = 0xFFF7F7EE;
        o.softTop = 0xFF333629; o.softBottom = 0xFF161810; o.softLine = 0xFF6B734E; o.softText = 0xFFF2F2E6;
        o.wallpaper = new int[]{0xFF161A0E, 0xFF2F3820, 0xFF5A663C, 0xFF181C11};
        o.wallpaperStops = new float[]{0f, 0.45f, 0.8f, 1f};
        o.lens = 0x30C8D98A; o.lens2 = 0x18FFFFFF;
        o.menuTop = 0xFF14170F; o.menuBottom = 0xFF22261A; o.menuText = 0xFFF2F2E6;
        o.hiTop = 0xFF5D693E; o.hiBottom = 0xFF32391F; o.hiBorder = 0xFF9EAD6B;
        o.popupBg = 0xFF202419; o.popupText = 0xFFF2F2E6; o.popupHiTop = 0xFF7B8A4E; o.popupHiBottom = 0xFF4A542B;
        o.popupHiText = 0xFFFFFFFF;
        o.scrollTrack = 0x409EAD6B; o.scrollThumb = 0xFF9EAD6B;
        o.infoText = 0xFFF2F2E6; o.infoLine = 0x38D5DFB0; o.clockText = 0xFFF7F7EE;
        o.barOn = 0xFFF7F7EE; o.barOff = 0x40FFFFFF;
        o.folderBack = 0xFF5A633C;
        bFolder(o, 0xFFAEB87D, 0xFF6E7843, 0xFF3D4221);

        // Symbian Belle Cyan (N8 / 808)
        Palette be = BELLE;
        be.dark = true;
        be.statusTop = 0xFF18364A; be.statusBottom = 0xFF07131C; be.statusLine = 0x4400B8F0; be.statusShade = 0xFF0E293B;
        be.statusText = 0xFFFFFFFF;
        be.softTop = 0xFF1F272E; be.softBottom = 0xFF0B0F12; be.softLine = 0xFF00A3E0; be.softText = 0xFFFFFFFF;
        be.wallpaper = new int[]{0xFF060E14, 0xFF0B273A, 0xFF0076A8, 0xFF08141D};
        be.wallpaperStops = new float[]{0f, 0.45f, 0.82f, 1f};
        be.lens = 0x3500C4FF; be.lens2 = 0x1AFFFFFF;
        be.menuTop = 0xFF090D11; be.menuBottom = 0xFF121C24; be.menuText = 0xFFFFFFFF;
        be.hiTop = 0xFF0088C2; be.hiBottom = 0xFF004F75; be.hiBorder = 0xFF33C5FF;
        be.popupBg = 0xFF121A21; be.popupText = 0xFFFFFFFF; be.popupHiTop = 0xFF00A8E8; be.popupHiBottom = 0xFF006699;
        be.popupHiText = 0xFFFFFFFF;
        be.scrollTrack = 0x4033C5FF; be.scrollThumb = 0xFF33C5FF;
        be.infoText = 0xFFEAF6FC; be.infoLine = 0x3533C5FF; be.clockText = 0xFFFFFFFF;
        be.barOn = 0xFFFFFFFF; be.barOff = 0x40FFFFFF;
        be.folderBack = 0xFF006A99;
        bFolder(be, 0xFF3DC2FF, 0xFF007AB8, 0xFF00476B);

        // Sirocco Gold (8800 / N95)
        Palette g = GOLD;
        g.dark = true;
        g.statusTop = 0xFF5C461B; g.statusBottom = 0xFF1C1507; g.statusLine = 0x44FFD97D; g.statusShade = 0xFF3D2E10;
        g.statusText = 0xFFFFF5DB;
        g.softTop = 0xFF2B261C; g.softBottom = 0xFF100E0A; g.softLine = 0xFFB88D32; g.softText = 0xFFFFF5DB;
        g.wallpaper = new int[]{0xFF0D0A05, 0xFF261D0D, 0xFF6B501B, 0xFF120E07};
        g.wallpaperStops = new float[]{0f, 0.45f, 0.8f, 1f};
        g.lens = 0x38FFCC55; g.lens2 = 0x1AFFFFFF;
        g.menuTop = 0xFF0E0C08; g.menuBottom = 0xFF1C170F; g.menuText = 0xFFFFF5DB;
        g.hiTop = 0xFF8A6824; g.hiBottom = 0xFF47330E; g.hiBorder = 0xFFE0B44C;
        g.popupBg = 0xFF1C1810; g.popupText = 0xFFFFF5DB; g.popupHiTop = 0xFFC79B38; g.popupHiBottom = 0xFF7D5D18;
        g.popupHiText = 0xFFFFFFFF;
        g.scrollTrack = 0x40E0B44C; g.scrollThumb = 0xFFE0B44C;
        g.infoText = 0xFFFFF5DB; g.infoLine = 0x38E0B44C; g.clockText = 0xFFFFF5DB;
        g.barOn = 0xFFFFF5DB; g.barOff = 0x40FFFFFF;
        g.folderBack = 0xFF7A5B1A;
        bFolder(g, 0xFFFFD86E, 0xFFB88725, 0xFF694B0E);

        // Nokia N95 Deep Plum (Symbian OS v9.2 / S60 3rd Edition FP1)
        Palette np = N95_PLUM;
        np.dark = false;
        np.statusTop = 0xFF6B3A7A; np.statusBottom = 0xFF2B1038; np.statusLine = 0x55E5C7F2; np.statusShade = 0xFF1A0822;
        np.statusText = 0xFFFFFFFF;
        np.softTop = 0xFFF7F2FA; np.softBottom = 0xFFCDB9D9; np.softLine = 0xFF8E6BA1; np.softText = 0xFF2B1038;
        np.wallpaper = new int[]{0xFF331445, 0xFF6A3885, 0xFFA87CC2, 0xFFE9DCF0};
        np.wallpaperStops = new float[]{0f, 0.45f, 0.8f, 1f};
        np.lens = 0x50FFFFFF; np.lens2 = 0x2EFFFFFF;
        np.menuTop = 0xFFFAF7FC; np.menuBottom = 0xFFE3D6EB; np.menuText = 0xFF2B1038;
        np.hiTop = 0xFFFFFFFF; np.hiBottom = 0xFFC5A3D9; np.hiBorder = 0xFF6D3B8A;
        np.popupBg = 0xFFF9F5FC; np.popupText = 0xFF2B1038; np.popupHiTop = 0xFF7D489C; np.popupHiBottom = 0xFF471E61;
        np.popupHiText = 0xFFFFFFFF;
        np.scrollTrack = 0x406D3B8A; np.scrollThumb = 0xFF6D3B8A;
        np.infoText = 0xFFFFFFFF; np.infoLine = 0x50FFFFFF; np.clockText = 0xFFFFFFFF;
        np.barOn = 0xFFFFFFFF; np.barOff = 0x40FFFFFF;
        np.folderBack = 0xFF5D3275;
        bFolder(np, 0xFFFFE278, 0xFFDF9B1D, 0xFF8F5E06);

        // Nokia N95 Sand (Symbian OS v9.2 / S60 3rd Edition FP1)
        Palette ns = N95_SAND;
        ns.dark = false;
        ns.statusTop = 0xFF9C8468; ns.statusBottom = 0xFF4F3E2B; ns.statusLine = 0x55FFF2E0; ns.statusShade = 0xFF33271A;
        ns.statusText = 0xFFFFFFFF;
        ns.softTop = 0xFFFAF6F0; ns.softBottom = 0xFFD9CBB8; ns.softLine = 0xFFA6937C; ns.softText = 0xFF382B1D;
        ns.wallpaper = new int[]{0xFF5C4934, 0xFF9E876C, 0xFFD4C1A9, 0xFFF5ECE1};
        ns.wallpaperStops = new float[]{0f, 0.45f, 0.8f, 1f};
        ns.lens = 0x50FFFFFF; ns.lens2 = 0x2EFFFFFF;
        ns.menuTop = 0xFFFCF9F5; ns.menuBottom = 0xFFEBE0D1; ns.menuText = 0xFF382B1D;
        ns.hiTop = 0xFFFFFFFF; ns.hiBottom = 0xFFD6BE9E; ns.hiBorder = 0xFF8C6E4A;
        ns.popupBg = 0xFFFAF6F0; ns.popupText = 0xFF382B1D; ns.popupHiTop = 0xFF9E7E58; ns.popupHiBottom = 0xFF634B30;
        ns.popupHiText = 0xFFFFFFFF;
        ns.scrollTrack = 0x408C6E4A; ns.scrollThumb = 0xFF8C6E4A;
        ns.infoText = 0xFFFFFFFF; ns.infoLine = 0x50FFFFFF; ns.clockText = 0xFFFFFFFF;
        ns.barOn = 0xFFFFFFFF; ns.barOff = 0x40FFFFFF;
        ns.folderBack = 0xFF7D6345;
        bFolder(ns, 0xFFFFDF73, 0xFFDB9B1E, 0xFF8C5D08);

        // Nokia N95 8GB Black (Symbian OS v9.2 / Nseries)
        Palette n8 = N95_8GB;
        n8.dark = true;
        n8.statusTop = 0xFF222933; n8.statusBottom = 0xFF06080A; n8.statusLine = 0x4466B8FF; n8.statusShade = 0xFF1A2838;
        n8.statusText = 0xFFFFFFFF;
        n8.softTop = 0xFF2B2E33; n8.softBottom = 0xFF0C0D0F; n8.softLine = 0xFF3D6B99; n8.softText = 0xFFFFFFFF;
        n8.wallpaper = new int[]{0xFF05070A, 0xFF0D1D30, 0xFF1B4573, 0xFF06090D};
        n8.wallpaperStops = new float[]{0f, 0.45f, 0.8f, 1f};
        n8.lens = 0x353D99FF; n8.lens2 = 0x1AFFFFFF;
        n8.menuTop = 0xFF080A0D; n8.menuBottom = 0xFF121821; n8.menuText = 0xFFFFFFFF;
        n8.hiTop = 0xFF2A5E99; n8.hiBottom = 0xFF122C4A; n8.hiBorder = 0xFF5CA8FF;
        n8.popupBg = 0xFF141921; n8.popupText = 0xFFFFFFFF; n8.popupHiTop = 0xFF3B82D6; n8.popupHiBottom = 0xFF194B8A;
        n8.popupHiText = 0xFFFFFFFF;
        n8.scrollTrack = 0x405CA8FF; n8.scrollThumb = 0xFF5CA8FF;
        n8.infoText = 0xFFEEF5FC; n8.infoLine = 0x355CA8FF; n8.clockText = 0xFFFFFFFF;
        n8.barOn = 0xFFFFFFFF; n8.barOff = 0x40FFFFFF;
        n8.folderBack = 0xFF295280;
        bFolder(n8, 0xFF5AA8FF, 0xFF2460A8, 0xFF123663);

        PALETTES.put("blue", BLUE);
        PALETTES.put("night", NIGHT);
        PALETTES.put("silver", SILVER);
        PALETTES.put("xpress", XPRESS);
        PALETTES.put("olive", OLIVE);
        PALETTES.put("belle", BELLE);
        PALETTES.put("gold", GOLD);
        PALETTES.put("n95_plum", N95_PLUM);
        PALETTES.put("n95_sand", N95_SAND);
        PALETTES.put("n95_8gb", N95_8GB);
    }

    private static void bFolder(Palette p, int top, int bottom, int edge) {
        p.folderFrontTop = top;
        p.folderFrontBottom = bottom;
        p.folderEdge = edge;
    }

    private static final String[] SKINS = {"blue", "night", "silver", "xpress", "olive", "belle", "gold",
            "n95_plum", "n95_sand", "n95_8gb"};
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
        Palette found = PALETTES.get(id);
        if (found == null) {
            skin = "blue";
            pal = BLUE;
        } else {
            skin = id;
            pal = found;
        }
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

        int sigBars = s.inService ? Math.round(s.signalLevel * 7f / 4f) : 0;
        drawAntenna(c, 3, 3);
        drawBars(c, 2, sigBars, false);

        int batBars = batteryLevel(s, 7);
        drawBatteryGlyph(c, w - 13, 3, s.charging);
        drawBars(c, w - 2, batBars, true);

        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(16);
        tp.setColor(pal.statusText);
        String t = title != null ? title : (s.inService && s.operator.length() > 0 ? s.operator : I18n.t("no_service"));
        float speedW = 0;
        if (s.showSpeed) {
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

        rf.set(SIDE + 2, 26, w - SIDE - 2, 45);
        p.setColor(0x33000000);
        c.drawRoundRect(rf, 3, 3, p);
        Calendar cal = Calendar.getInstance();
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(12);
        String date = String.format(Locale.US, "%s %02d.%02d.%04d", I18n.day(cal.get(Calendar.DAY_OF_WEEK)),
                cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.YEAR));
        c.drawText(date, rf.left + 5, 40, tp);
        String time = TimeFmt.hhmm(cal);
        tp.setTypeface(Fonts.BOLD);
        float tx = rf.right - 5 - tp.measureText(time);
        c.drawText(time, tx, 40, tp);
        if (s.hdVoice()) {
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

    private void drawBars(Canvas c, int anchorX, int filled, boolean rightAligned) {
        for (int i = 0; i < 7; i++) {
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
            Bitmap b = appIcon(shortcuts.get(i));
            if (b != null) {
                Rect dst = new Rect(cx + 3, barTop + 1, cx + 35, barTop + 33);
                c.drawBitmap(b, null, dst, bp);
            }
        }
        if (selected >= 0 && selected < n && rowFocus < 0) {
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(13);
            String label = TextUtils.ellipsize(shortcuts.get(selected).label, tp, a.width() - 16, TextUtils.TruncateAt.END).toString();
            shadowText(c, label, (a.width() - tp.measureText(label)) / 2f, barTop + 54, pal.infoText);
        }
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
                        drawInfoRow(c, a, y, "candybar.hotspot", null, s.hotspotLine(), f);
                    } else {
                        drawInfoRow(c, a, y, s.wifiOn ? "candybar.wlan" : "candybar.wlan_off", null,
                                !s.wifiOn ? I18n.t("wifi_off") : s.wifiSsid != null ? s.wifiSsid : I18n.t("wifi_none"), f);
                    }
                    break;
                default:
                    drawInfoRow(c, a, y, "candybar.mobile", null, s.mobileLine(), f);
            }
        }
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
        return TimeFmt.hhmm(Calendar.getInstance());
    }

    private void shadowText(Canvas c, String t, float x, float y, int color) {
        tp.setColor(0x80000000);
        c.drawText(t, x + 1, y + 1, tp);
        tp.setColor(color);
        c.drawText(t, x, y, tp);
    }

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

    // ---------------------------------------------------------------- lists
    @Override protected void drawListBackground(Canvas c, Rect full, Rect a) {
        p.setColor(0xFF000000); p.setShader(new LinearGradient(0, a.top, 0, a.bottom, pal.menuTop, pal.menuBottom, Shader.TileMode.CLAMP));
        c.drawRect(a, p);
        p.setShader(null);
    }

    @Override protected void drawListHighlight(Canvas c, RectF r) { drawHighlight(c, r); }

    @Override public BubbleStyle bubbleStyle() {
        BubbleStyle b = new BubbleStyle(pal.dark ? 0xFF262626 : 0xFFFFFFFF, pal.popupText, pal.popupHiBottom,
                pal.popupHiText, pal.hiBorder, (pal.menuText & 0x00FFFFFF) | 0xA0000000);
        if (!pal.dark) b.inBorder = 0xFFB5C8E4;
        return b;
    }

    @Override protected int listText(boolean sel) { return pal.menuText; }
    @Override protected int listSubText(boolean sel) { return (pal.menuText & 0x00FFFFFF) | 0xB0000000; }

    private void drawWallpaper(Canvas c, Rect a) {
        p.setColor(0xFF000000); p.setShader(new LinearGradient(0, a.top, 0, a.bottom, pal.wallpaper, pal.wallpaperStops, Shader.TileMode.CLAMP));
        c.drawRect(a, p);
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
        /** App icon: the user's own picture if one was set, otherwise the normal icon. */
    private Bitmap appIcon(AppEntry e) {
        if (e.component == null) return icon(e);
        Bitmap custom = CustomIcons.load(ctx, e.packageName());
        return custom != null ? custom : icon(e);
    }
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
                float ix = l + (cw - 40) / 2f, iy = t + 5;
                if (e.action != null && e.action.startsWith(AppRepo.FOLDER_PREFIX)) {
                    String fname = e.action.substring(AppRepo.FOLDER_PREFIX.length());
                    drawFolderIcon(c, ix, iy, !LockedFolders.pin(ctx, fname).isEmpty());
                } else {
                    Bitmap b = appIcon(e);
                    if (b != null) {
                        rf.set(ix, iy, ix + 40, iy + 40);
                        c.drawBitmap(b, null, rf, bp);
                    }
                }
                tp.setTypeface(idx == selected ? Fonts.BOLD : Fonts.NORMAL);
                tp.setTextSize(11);
                tp.setColor(idx == selected && pal.dark ? 0xFFFFFFFF : pal.menuText);
                String label = TextUtils.ellipsize(e.label, tp, cw - 6, TextUtils.TruncateAt.END).toString();
                c.drawText(label, l + (cw - tp.measureText(label)) / 2f, t + ch - 7, tp);
            }
        }
        if (scroll) drawScrollbar(c, a.right - 5, a.top + 3, a.bottom - 3, rows, totalRows, firstRow);
    }

    public int listRows(Rect a) { return Math.max(1, a.height() / 46); }

    /** Single-column list view of the menu (Options > Change view): icon left, label right. */
    public void drawMenuList(Canvas c, Rect a, List<AppEntry> apps, int selected, int firstRow) {
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, a.top, 0, a.bottom, pal.menuTop, pal.menuBottom, Shader.TileMode.CLAMP));
        c.drawRect(a, p);
        p.setShader(null);
        int rows = listRows(a), totalRows = apps.size();
        boolean scroll = totalRows > rows;
        float rowH = a.height() / (float) rows;
        for (int r = 0; r < rows; r++) {
            int idx = firstRow + r;
            if (idx >= apps.size()) break;
            AppEntry e = apps.get(idx);
            float l = a.left, t = a.top + r * rowH;
            if (idx == selected) {
                rf.set(l + 2, t + 1, a.right - 2, t + rowH - 1);
                drawHighlight(c, rf);
            }
            float isz = Math.min(34, rowH - 8), ix = l + 6, iy = t + (rowH - isz) / 2f;
            if (e.action != null && e.action.startsWith(AppRepo.FOLDER_PREFIX)) {
                String fname = e.action.substring(AppRepo.FOLDER_PREFIX.length());
                drawFolderIcon(c, ix, iy, !LockedFolders.pin(ctx, fname).isEmpty());
            } else {
                Bitmap b = appIcon(e);
                if (b != null) {
                    rf.set(ix, iy, ix + isz, iy + isz);
                    c.drawBitmap(b, null, rf, bp);
                }
            }
            tp.setTypeface(idx == selected ? Fonts.BOLD : Fonts.NORMAL);
            tp.setTextSize(13);
            tp.setColor(idx == selected && pal.dark ? 0xFFFFFFFF : pal.menuText);
            String label = TextUtils.ellipsize(e.label, tp, a.width() - isz - 20, TextUtils.TruncateAt.END).toString();
            c.drawText(label, ix + isz + 8, t + rowH / 2f + 5, tp);
        }
        if (scroll) drawScrollbar(c, a.right - 5, a.top + 3, a.bottom - 3, rows, totalRows, firstRow);
    }

    /** Symbian S60-style 3D folder icon (40x40), with a small padlock badge when PIN-locked. */
    private void drawFolderIcon(Canvas c, float x, float y, boolean locked) {
        p.setColor(0x40000000);
        rf.set(x + 4, y + 32, x + 37, y + 37);
        c.drawRoundRect(rf, 3, 3, p);
        p.setColor(pal.folderBack);
        rf.set(x + 4, y + 6, x + 19, y + 14);
        c.drawRoundRect(rf, 3, 3, p);
        rf.set(x + 4, y + 9, x + 36, y + 33);
        c.drawRoundRect(rf, 3, 3, p);
        p.setColor(0xEEFFFFFF);
        c.drawRect(x + 7, y + 11, x + 33, y + 14, p);
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, y + 13, 0, y + 34, pal.folderFrontTop, pal.folderFrontBottom, Shader.TileMode.CLAMP));
        rf.set(x + 3, y + 13, x + 37, y + 34);
        c.drawRoundRect(rf, 3.5f, 3.5f, p);
        p.setShader(null);
        p.setColor(0x55FFFFFF);
        c.drawRect(x + 5, y + 14, x + 35, y + 16, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f);
        p.setColor(pal.folderEdge);
        c.drawRoundRect(rf, 3.5f, 3.5f, p);
        p.setStyle(Paint.Style.FILL);

        if (locked) {
            float lx = x + 29, ly = y + 27;
            p.setColor(0xAA000000);
            c.drawCircle(lx + 0.5f, ly + 0.5f, 8.5f, p);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(lx, ly, 8f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.8f);
            p.setColor(0xFF444444);
            rf.set(lx - 3f, ly - 5.5f, lx + 3f, ly);
            c.drawArc(rf, 180, 180, false, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFD99A1E);
            rf.set(lx - 4.5f, ly - 1.5f, lx + 4.5f, ly + 5f);
            c.drawRoundRect(rf, 1.5f, 1.5f, p);
            p.setColor(0xFF222222);
            c.drawCircle(lx, ly + 1.5f, 1f, p);
        }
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

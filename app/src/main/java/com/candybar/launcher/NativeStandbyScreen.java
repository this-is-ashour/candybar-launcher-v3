package com.candybar.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.Calendar;
import java.util.List;

/**
 * The plain standby screens of Nokia phones, for every interface: S60 "basic" (softkeys and wallpaper only), S60's
 * vertical icon bar, and Series 40 (signal and battery columns, centred operator, Go to / Menu / Names).
 */
public final class NativeStandbyScreen extends Screen implements MusicService.Listener {
    private static final int[] ORDER = {Standby.NOTIF, Standby.MUSIC, Standby.ALARM, Standby.CALENDAR, Standby.NET, Standby.MOBILE};
    private final String style;
    private final TextPaint tp = new TextPaint(Fonts.TEXT);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rf = new RectF();
    private int selected;

    NativeStandbyScreen(ScreenView host, String style) {
        super(host);
        this.style = style;
    }

    private boolean s40() { return Standby.S40.equals(style); }
    private boolean bar() { return Standby.VERTICAL.equals(style); }

    @Override public boolean ownStatus() { return s40(); }
    @Override public String leftSoftkey() { return I18n.t(s40() ? "act_goto" : "menu"); }
    @Override public String centerSoftkey() { return bar() ? I18n.t("open") : s40() ? I18n.t("menu") : null; }
    @Override public String rightSoftkey() { return Standby.label(host, Standby.RIGHT_SOFTKEY); }

    @Override public void onShow() { MusicService.addListener(this); }
    @Override public void onResume() { MusicService.addListener(this); }
    @Override public void onHide() { MusicService.removeListener(this); }
    @Override public void onMusicChanged() { host.invalidate(); }

    private List<AppEntry> shortcuts() { return StandbyShortcuts.resolve(host.getContext(), host.repo()); }

    // ---------------------------------------------------------------- drawing

    @Override
    public void draw(Canvas c, Rect a) {
        host.shell().drawStandbyBackground(c, a);
        if (s40()) drawS40(c, a);
        else if (bar()) drawBar(c, a);
        else drawBasic(c, a);
    }

    private static String date() {
        Calendar now = Calendar.getInstance();
        return I18n.dayLong(now.get(Calendar.DAY_OF_WEEK)) + " " + TimeFmt.date(now).split(" ", 2)[1];
    }

    private void drawBasic(Canvas c, Rect a) {
        Shell sh = host.shell();
        boolean date = Ui.on(sh.ctx, Ui.PREF_DATE);
        Standby.clock(sh, c, a.centerX(), a.top + 14, a.top + a.height() * 0.56f, a.width() - 24, 56);
        if (date) Standby.line(sh, c, date(), a.centerX(), a.top + a.height() * 0.56f + 18, a.width() - 24, 14, false);
        info(c, a.left + 14, a.right - 14, a.bottom - 6, 3, true);
    }

    /** Info rows stacked upwards from {@code bottom}, small: this screen can't focus them. */
    private void info(Canvas c, float left, float right, float bottom, int max, boolean centre) {
        Shell sh = host.shell();
        int[] rows = Standby.rows(sh.ctx, ORDER);
        int n = Math.min(max, rows.length);
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(12);
        for (int i = 0; i < n; i++) {
            float base = bottom - (n - 1 - i) * 18 - 4;
            String t = TextUtils.ellipsize(Standby.rowText(sh.ctx, host.status(), rows[i]), tp, right - left - 19, TextUtils.TruncateAt.END).toString();
            float x = centre ? (left + right - tp.measureText(t) - 19) / 2f : left;
            Bitmap b = Standby.rowIcon(sh, host.status(), rows[i]);
            if (b != null) {
                rf.set(x, base - 12, x + 15, base + 3);
                c.drawBitmap(b, null, rf, bp);
            }
            if (sh.standbyShadow() != 0) {
                tp.setColor(sh.standbyShadow());
                c.drawText(t, x + 20, base + 1, tp);
            }
            tp.setColor(sh.standbyText());
            c.drawText(t, x + 19, base, tp);
        }
    }

    private void drawBar(Canvas c, Rect a) {
        Shell sh = host.shell();
        List<AppEntry> sc = shortcuts();
        int n = sc.size();
        if (selected >= n) selected = Math.max(0, n - 1);
        float cell = Math.min(40, (a.height() - 8) / (float) Math.max(1, n)), top = a.top + 4, l = a.left + 4, icon = cell - 6;
        rf.set(l, top, l + 42, top + cell * n);
        p.setColor(Colors.luma(sh.standbyText()) > 0.5f ? 0x48000000 : 0x48FFFFFF);
        c.drawRoundRect(rf, 6, 6, p);
        for (int i = 0; i < n; i++) {
            float t = top + i * cell;
            if (i == selected) {
                rf.set(l + 1, t + 1, l + 41, t + cell - 1);
                sh.drawListHighlight(c, rf);
            }
            sh.drawMenuIcon(c, sc.get(i), l + 21 - icon / 2f, t + 3, icon);
        }
        // the space next to the bar belongs to the selected application
        float x = l + 50, right = a.right - 6, cx = (x + right) / 2f;
        if (n > 0) Standby.line(sh, c, sc.get(selected).label, cx, a.top + 22, right - x, 16, true);
        int rows = Math.min(4, Standby.rows(sh.ctx, ORDER).length);
        float bottom = a.bottom - 6 - rows * 18;
        boolean date = Ui.on(sh.ctx, Ui.PREF_DATE);
        Standby.clock(sh, c, cx, a.top + 34, bottom - (date ? 26 : 6), right - x, 46);
        if (date) Standby.line(sh, c, date(), cx, bottom - 12, right - x, 12, false);
        info(c, x, right, a.bottom - 6, 4, false);
    }

    private void drawS40(Canvas c, Rect a) {
        Shell sh = host.shell();
        StatusInfo s = host.status();
        int ink = sh.standbyText();
        columns(c, a.left + 5, a.top + 6, s.inService ? s.signalLevel : 0, 4, ink, false);
        columns(c, a.right - 5, a.top + 6, Shell.batteryLevel(s, 4), 4, ink, true);
        Context ctx = sh.ctx;
        String op = s.inService && s.operator.length() > 0 ? s.operator : I18n.t("no_service");
        Standby.line(sh, c, op, a.centerX(), a.top + 40, a.width() - 60, 18, true);
        boolean date = Ui.on(ctx, Ui.PREF_DATE);
        Standby.clock(sh, c, a.centerX(), a.top + 56, a.top + a.height() * 0.62f, a.width() - 64, 48);
        if (date) Standby.line(sh, c, date(), a.centerX(), a.top + a.height() * 0.62f + 20, a.width() - 50, 14, false);
        info(c, a.left + 24, a.right - 24, a.bottom - 8, 3, true);
    }

    /** Series 40 meter: bars stacked from the bottom up, wider towards the top, with the glyph underneath. */
    private void columns(Canvas c, float x, float top, int level, int max, int ink, boolean battery) {
        int dir = battery ? -1 : 1;
        float shade = Colors.luma(ink) > 0.5f ? 1 : 0;
        for (int i = 0; i < max; i++) {
            float w = 6 + i * 2.5f, t = top + (max - 1 - i) * 17;
            rf.set(Math.min(x, x + dir * w), t, Math.max(x, x + dir * w), t + 13);
            if (i < level && shade == 1) {
                p.setColor(0x60000000);
                c.drawRect(rf.left + 1, rf.top + 1, rf.right + 1, rf.bottom + 1, p);
            }
            p.setColor(i < level ? ink : Colors.alpha(ink, 0x38));
            c.drawRect(rf, p);
        }
        float gy = top + max * 17 + 3;
        p.setColor(ink);
        if (battery) {
            c.drawRect(x - 7, gy, x - 3, gy + 2, p);
            c.drawRect(x - 9, gy + 2, x - 1, gy + 13, p);
        } else {
            c.drawRect(x + 4, gy, x + 6, gy + 13, p);
            for (int i = 0; i < 4; i++) c.drawRect(x + i, gy + i * 1.6f, x + 10 - i, gy + i * 1.6f + 1.6f, p);
        }
    }

    // ---------------------------------------------------------------- keys

    @Override
    public boolean onKey(int key, int keyCode) {
        int n = shortcuts().size();
        switch (key) {
            case Keys.UP:
            case Keys.DOWN:
                if (!bar()) Standby.run(host, key == Keys.UP ? Standby.UP : Standby.DOWN);
                else if (n > 0) selected = (selected + (key == Keys.UP ? n - 1 : 1)) % n;
                return true;
            case Keys.LEFT:
                Standby.run(host, Standby.LEFT);
                return true;
            case Keys.RIGHT:
                Standby.run(host, Standby.RIGHT);
                return true;
            case Keys.SELECT:
                if (bar() && n > 0) host.launch(shortcuts().get(Math.min(selected, n - 1)));
                else host.push(host.shell().createMenu(host));
                return true;
            case Keys.LSK:
                if (s40()) Standby.showGoTo(host);
                else host.push(host.shell().createMenu(host));
                return true;
            default:
                return Standby.key(host, key, keyCode);
        }
    }
}

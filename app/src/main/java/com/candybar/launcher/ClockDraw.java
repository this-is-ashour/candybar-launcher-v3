package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.List;
import java.util.Locale;

/** Clock app drawing in the shell's colours: tab strip, alarm rows, stopwatch, timer. */
final class ClockDraw {
    static final int TAB_H = 22, ALARM_ROW = 42;
    private final TextPaint tp = new TextPaint(Fonts.TEXT);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();

    /** Draws background + tabs; returns the area below them. */
    Rect drawTabs(Shell sh, Canvas c, Rect full, Rect a, int tab) {
        sh.drawListBackground(c, full, a);
        Shell.BubbleStyle st = sh.bubbleStyle();
        String[] names = {I18n.t("clock_alarms"), I18n.t("clock_stopwatch"), I18n.t("clock_timer")};
        float w = (a.width() - 8) / 3f;
        for (int i = 0; i < 3; i++) {
            float l = a.left + 4 + i * w + 1, r = l + w - 2;
            rf.set(l, a.top + 3, r, a.top + TAB_H);
            boolean active = i == tab;
            if (active) {
                p.setColor(st.focus);
                c.drawRoundRect(rf, 5, 5, p);
            } else {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1f);
                p.setColor(sh.listSubText(false) & 0x70FFFFFF);
                c.drawRoundRect(rf, 5, 5, p);
                p.setStyle(Paint.Style.FILL);
            }
            tp.setTypeface(active ? Fonts.BOLD : Fonts.NORMAL);
            tp.setTextSize(11);
            tp.setColor(active ? Shell.onColor(st.focus) : sh.listSubText(false));
            String n = TextUtils.ellipsize(names[i], tp, w - 6, TextUtils.TruncateAt.END).toString();
            c.drawText(n, (l + r) / 2f - tp.measureText(n) / 2f, a.top + TAB_H - 5, tp);
        }
        return new Rect(a.left, a.top + TAB_H + 3, a.right, a.bottom);
    }

    static int alarmRows(Rect body) { return Math.max(1, body.height() / ALARM_ROW); }

    void drawAlarms(Shell sh, Canvas c, Rect a, List<Alarms.Alarm> alarms, int selected, int first) {
        Shell.BubbleStyle st = sh.bubbleStyle();
        if (alarms.isEmpty()) {
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(12);
            tp.setColor(sh.listSubText(false));
            String t = I18n.t("alarm_none");
            c.drawText(t, a.left + (a.width() - tp.measureText(t)) / 2f, a.top + a.height() / 2f, tp);
            return;
        }
        int n = Math.min(alarms.size() - first, alarmRows(a));
        for (int k = 0; k < n; k++) {
            int i = first + k;
            Alarms.Alarm al = alarms.get(i);
            float t = a.top + k * ALARM_ROW;
            boolean sel = i == selected;
            if (sel) {
                rf.set(a.left + 2, t + 1, a.right - 2, t + ALARM_ROW - 1);
                sh.drawListHighlight(c, rf);
            } else if (k > 0) {
                p.setColor(sh.listSubText(false) & 0x30FFFFFF);
                c.drawRect(a.left + 8, t, a.right - 8, t + 1, p);
            }
            int textCol = al.enabled ? sh.listText(sel) : (sh.listText(sel) & 0x00FFFFFF) | 0x80000000;
            tp.setTypeface(Fonts.LIGHT);
            tp.setTextSize(26);
            tp.setColor(textCol);
            c.drawText(al.time(), a.left + 8, t + 28, tp);
            float x = a.left + 8 + tp.measureText(al.time()) + 8, right = a.right - 40;
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(11);
            tp.setColor(textCol);
            if (!al.label.isEmpty()) c.drawText(TextUtils.ellipsize(al.label, tp, right - x, TextUtils.TruncateAt.END).toString(), x, t + 17, tp);
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(10);
            tp.setColor(sh.listSubText(sel));
            c.drawText(TextUtils.ellipsize(Alarms.daysText(al.days), tp, right - x, TextUtils.TruncateAt.END).toString(), x,
                    al.label.isEmpty() ? t + 25 : t + 31, tp);
            // on/off pill
            float pw = 28, ph = 14, pl = a.right - 8 - pw, pt = t + (ALARM_ROW - ph) / 2f;
            rf.set(pl, pt, pl + pw, pt + ph);
            p.setColor(al.enabled ? (sel ? sh.listText(true) : st.focus) : (sh.listSubText(sel) & 0x60FFFFFF));
            c.drawRoundRect(rf, ph / 2, ph / 2, p);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(al.enabled ? pl + pw - ph / 2 : pl + ph / 2, pt + ph / 2, ph / 2 - 2, p);
        }
    }

    static String hms(long ms, boolean tenths) {
        long s = ms / 1000;
        String base = s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
                : String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
        return tenths ? base + "." + (ms / 100) % 10 : base;
    }

    void drawStopwatch(Shell sh, Canvas c, Rect a, long elapsed, List<Long> laps) {
        String t = hms(elapsed, true);
        tp.setTypeface(Fonts.LIGHT);
        tp.setTextSize(44);
        tp.setColor(sh.listText(false));
        c.drawText(t, a.left + (a.width() - tp.measureText(t)) / 2f, a.top + 52, tp);
        float y = a.top + 70;
        p.setColor(sh.listSubText(false) & 0x40FFFFFF);
        c.drawRect(a.left + 8, y, a.right - 8, y + 1, p);
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(12);
        for (int i = 0; i < laps.size() && y + 34 < a.bottom; i++) {
            y += 18;
            long lap = laps.get(i), prev = i + 1 < laps.size() ? laps.get(i + 1) : 0;
            tp.setColor(sh.listSubText(false));
            c.drawText(I18n.t("sw_lap") + " " + (laps.size() - i), a.left + 12, y, tp);
            tp.setColor(sh.listText(false));
            String d = "+" + hms(lap - prev, true), tot = hms(lap, true);
            c.drawText(d, a.left + a.width() / 2f - tp.measureText(d) / 2f, y, tp);
            c.drawText(tot, a.right - 12 - tp.measureText(tot), y, tp);
        }
    }

    void drawTimer(Shell sh, Canvas c, Rect a, long remaining, long duration, boolean running) {
        Shell.BubbleStyle st = sh.bubbleStyle();
        float cx = a.centerX(), cy = a.top + a.height() * 0.45f, r = Math.min(a.width(), a.height()) * 0.36f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(6);
        p.setColor(sh.listSubText(false) & 0x30FFFFFF);
        c.drawCircle(cx, cy, r, p);
        p.setColor(st.focus);
        p.setStrokeCap(Paint.Cap.ROUND);
        rf.set(cx - r, cy - r, cx + r, cy + r);
        float frac = duration <= 0 ? 0 : Math.max(0, Math.min(1, remaining / (float) duration));
        RtlCanvas.keep(c, cx);   // clockwise in Arabic too
        c.drawArc(rf, -90, 360 * frac, false, p);
        c.restore();
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        String t = hms(remaining + (running ? 999 : 0), false);
        tp.setTypeface(Fonts.LIGHT);
        tp.setTextSize(r > 60 ? 34 : 28);
        tp.setColor(sh.listText(false));
        c.drawText(t, cx - tp.measureText(t) / 2f, cy + 11, tp);
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(11);
        tp.setColor(sh.listSubText(false));
        String s = running ? I18n.t("timer_running") : remaining < duration ? I18n.t("timer_paused") : I18n.t("timer_ready");
        c.drawText(s, cx - tp.measureText(s) / 2f, cy + r + 22, tp);
    }
}

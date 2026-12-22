package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.Calendar;
import java.util.List;
import java.util.Set;

/** Calendar drawing shared by every interface (shell colours): month grid, day agenda, detail lines. */
final class CalDraw {
    private final TextPaint tp = new TextPaint(Fonts.TEXT);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();

    static final String[] MONTHS_TR = {"Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül",
            "Ekim", "Kasım", "Aralık"};
    /** Egypt and the Gulf use these names, the Levant others; Nokia's Arabic calendar had these. */
    static final String[] MONTHS_AR = {"يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر",
            "أكتوبر", "نوفمبر", "ديسمبر"};
    static final String[] MONTHS_EN = {"January", "February", "March", "April", "May", "June", "July", "August", "September",
            "October", "November", "December"};

    static String monthName(int m) { return (I18n.rtl() ? MONTHS_AR : I18n.EN.equals(I18n.lang()) ? MONTHS_EN : MONTHS_TR)[m]; }

    static String dayTitle(long day) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(day);
        return I18n.day(c.get(Calendar.DAY_OF_WEEK)) + " " + c.get(Calendar.DAY_OF_MONTH) + " " + monthName(c.get(Calendar.MONTH))
                + " " + c.get(Calendar.YEAR);
    }

    static String time(Cal.Ev e) {
        if (e.allDay) return e.birthday ? "★" : I18n.t("cal_all_day");
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(e.begin);
        return TimeFmt.hm(c);
    }

    // ---------------------------------------------------------------- month

    static final int WEEK_HEAD = 15;

    /** first = local midnight of the grid's first cell (a Monday); selected/today are day starts. */
    void drawMonth(Shell sh, Canvas c, Rect full, Rect a, long first, int month, long selected, long today,
                   Set<Long> busy, List<Cal.Ev> dayEvents) {
        sh.drawListBackground(c, full, a);
        Shell.BubbleStyle st = sh.bubbleStyle();
        float cw = a.width() / 7f;
        int cellH = Math.min(24, (a.height() - WEEK_HEAD - 40) / 6);
        // weekday header, Monday first
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(10);
        for (int i = 0; i < 7; i++) {
            String d = I18n.day((i + 1) % 7 + 1);
            tp.setColor(i >= 5 ? st.focus : sh.listSubText(false));
            c.drawText(d, a.left + i * cw + (cw - tp.measureText(d)) / 2f, a.top + 11, tp);
        }
        float top = a.top + WEEK_HEAD;
        Calendar cal = Calendar.getInstance();
        long day = first;
        for (int i = 0; i < 42; i++) {
            cal.setTimeInMillis(day);
            float l = a.left + (i % 7) * cw, t = top + (i / 7) * cellH;
            boolean inMonth = cal.get(Calendar.MONTH) == month;
            if (day == selected) {
                rf.set(l + 1, t + 1, l + cw - 1, t + cellH - 1);
                sh.drawListHighlight(c, rf);
            }
            if (day == today) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.5f);
                p.setColor(st.focus);
                rf.set(l + 2, t + 2, l + cw - 2, t + cellH - 2);
                c.drawRoundRect(rf, 4, 4, p);
                p.setStyle(Paint.Style.FILL);
            }
            String n = String.valueOf(cal.get(Calendar.DAY_OF_MONTH));
            tp.setTypeface(day == today ? Fonts.BOLD : Fonts.NORMAL);
            tp.setTextSize(12);
            int col = sh.listText(day == selected);
            tp.setColor(inMonth ? col : (col & 0x00FFFFFF) | 0x50000000);
            c.drawText(n, l + (cw - tp.measureText(n)) / 2f, t + cellH / 2f + 3, tp);
            if (busy.contains(day)) {
                p.setColor(day == selected ? sh.listText(true) : st.out);
                c.drawCircle(l + cw / 2f, t + cellH - 4, 1.8f, p);
            }
            day = Cal.addDays(day, 1);
        }
        // selected day's events under the grid
        float y = top + 6 * cellH + 3;
        p.setColor(sh.listSubText(false) & 0x40FFFFFF);
        c.drawRect(a.left + 6, y, a.right - 6, y + 1, p);
        y += 3;
        int lines = (int) ((a.bottom - y) / 15);
        if (dayEvents.isEmpty()) {
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(11);
            tp.setColor(sh.listSubText(false));
            c.drawText(I18n.t("cal_no_events"), a.left + 8, y + 12, tp);
            return;
        }
        for (int i = 0; i < Math.min(lines, dayEvents.size()); i++) {
            Cal.Ev e = dayEvents.get(i);
            float by = y + 12 + i * 15;
            if (i == lines - 1 && dayEvents.size() > lines) {
                tp.setTypeface(Fonts.NORMAL);
                tp.setTextSize(11);
                tp.setColor(sh.listSubText(false));
                c.drawText("+" + (dayEvents.size() - i) + " " + I18n.t("cal_more"), a.left + 8, by, tp);
                break;
            }
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(11);
            tp.setColor(st.focus);
            String tm = time(e);
            c.drawText(tm, a.left + 8, by, tp);
            tp.setTypeface(Fonts.NORMAL);
            tp.setColor(sh.listText(false));
            float x = a.left + 50;
            c.drawText(TextUtils.ellipsize(e.title, tp, a.right - 6 - x, TextUtils.TruncateAt.END).toString(), x, by, tp);
        }
    }

    // ---------------------------------------------------------------- day agenda

    static final int ROW = 36;

    static int dayRows(Rect a) { return Math.max(1, a.height() / ROW); }

    void drawDay(Shell sh, Canvas c, Rect full, Rect a, List<Cal.Ev> events, int selected, int first) {
        sh.drawListBackground(c, full, a);
        if (events.isEmpty()) {
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(13);
            tp.setColor(sh.listSubText(false));
            String t = I18n.t("cal_no_events");
            c.drawText(t, a.left + (a.width() - tp.measureText(t)) / 2f, a.top + a.height() / 2f, tp);
            return;
        }
        Shell.BubbleStyle st = sh.bubbleStyle();
        int n = Math.min(events.size() - first, dayRows(a));
        for (int k = 0; k < n; k++) {
            int i = first + k;
            Cal.Ev e = events.get(i);
            float t = a.top + k * ROW;
            boolean sel = i == selected;
            if (sel) {
                rf.set(a.left + 2, t + 1, a.right - 2, t + ROW - 1);
                sh.drawListHighlight(c, rf);
            } else if (k > 0) {
                p.setColor(sh.listSubText(false) & 0x30FFFFFF);
                c.drawRect(a.left + 8, t, a.right - 8, t + 1, p);
            }
            p.setColor(e.birthday ? 0xFFE0632B : st.out);   // colour bar like modern calendars
            c.drawRect(a.left + 5, t + 5, a.left + 8, t + ROW - 5, p);
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(11);
            tp.setColor(sel ? sh.listText(true) : st.focus);
            c.drawText(time(e), a.left + 13, t + 15, tp);
            float x = a.left + 56, w = a.right - 6 - x;
            tp.setTextSize(13);
            tp.setColor(sh.listText(sel));
            c.drawText(TextUtils.ellipsize(e.title, tp, w, TextUtils.TruncateAt.END).toString(), x, t + 15, tp);
            String sub = e.location != null && !e.location.isEmpty() ? e.location : e.allDay ? "" : range(e);
            if (!sub.isEmpty()) {
                tp.setTypeface(Fonts.NORMAL);
                tp.setTextSize(10);
                tp.setColor(sh.listSubText(sel));
                c.drawText(TextUtils.ellipsize(sub, tp, w, TextUtils.TruncateAt.END).toString(), x, t + 29, tp);
            }
        }
    }

    static String range(Cal.Ev e) {
        Calendar b = Calendar.getInstance(), x = Calendar.getInstance();
        b.setTimeInMillis(e.begin);
        x.setTimeInMillis(e.end);
        return TimeFmt.hm(b) + " – " + TimeFmt.hm(x);
    }

    // ---------------------------------------------------------------- detail (label / value lines)

    void drawDetails(Shell sh, Canvas c, Rect full, Rect a, List<String[]> rows) {
        sh.drawListBackground(c, full, a);
        float y = a.top + 4;
        for (String[] r : rows) {
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(10);
            tp.setColor(sh.listSubText(false));
            c.drawText(r[0], a.left + 10, y + 11, tp);
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(13);
            tp.setColor(sh.listText(false));
            c.drawText(TextUtils.ellipsize(r[1], tp, a.width() - 20, TextUtils.TruncateAt.END).toString(), a.left + 10, y + 27, tp);
            y += 34;
            if (y > a.bottom - 30) break;
        }
    }
}

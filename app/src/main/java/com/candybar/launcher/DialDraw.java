package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;

import com.candybar.launcher.contacts.PhoneBook;

import java.util.List;
import java.util.Locale;

/** Dialer drawing (shell colours): number pad display with contact suggestions, and the call log. */
final class DialDraw {
    static final int ROW = 38, NUMBER_H = 48;
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Path path = new Path();
    private final MsgDraw msg = new MsgDraw();

    static final int GREEN = 0xFF2E9E44, RED = 0xFFD32F2F;

    static int suggestionRows(Rect a) { return Math.max(1, (a.height() - NUMBER_H) / ROW); }

    static int logRows(Rect a) { return Math.max(1, a.height() / ROW); }

    // ---------------------------------------------------------------- dial pad display

    void drawDial(Shell sh, Canvas c, Rect full, Rect a, String number, List<ContactPickerScreen.Entry> matches,
                  int selected, int first) {
        sh.drawListBackground(c, full, a);
        // the typed number, as large as fits; very long numbers keep their end visible
        tp.setTypeface(Fonts.LIGHT);
        float size = 30;
        tp.setTextSize(size);
        while (size > 16 && tp.measureText(number) > a.width() - 16) tp.setTextSize(size -= 1);
        String shown = number;
        while (tp.measureText(shown) > a.width() - 16 && shown.length() > 1) shown = "…" + shown.substring(2);
        tp.setColor(sh.listText(false));
        c.drawText(shown, a.right - 8 - tp.measureText(shown), a.top + 36, tp);
        p.setColor(sh.listSubText(false) & 0x40FFFFFF);
        c.drawRect(a.left + 6, a.top + NUMBER_H - 2, a.right - 6, a.top + NUMBER_H - 1, p);
        Rect r = new Rect(a.left, a.top + NUMBER_H, a.right, a.bottom);
        if (matches.isEmpty()) {
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(11);
            tp.setColor(sh.listSubText(false));
            String hint = number.isEmpty() ? I18n.t("dial_hint") : I18n.t("dial_call_hint");
            c.drawText(hint, r.left + (r.width() - tp.measureText(hint)) / 2f, r.top + 22, tp);
            return;
        }
        int n = Math.min(matches.size() - first, suggestionRows(a));
        for (int k = 0; k < n; k++) {
            int i = first + k;
            ContactPickerScreen.Entry e = matches.get(i);
            float t = r.top + k * ROW;
            boolean sel = i == selected;
            if (sel) {
                rf.set(r.left + 2, t + 1, r.right - 2, t + ROW - 1);
                sh.drawListHighlight(c, rf);
            }
            msg.avatar(c, e.name, PhoneBook.photo(sh.ctx, e.contactId), r.left + 18, t + ROW / 2f, 13);
            float x = r.left + 37, w = r.right - 6 - x;
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(13);
            tp.setColor(sh.listText(sel));
            c.drawText(TextUtils.ellipsize(e.name, tp, w, TextUtils.TruncateAt.END).toString(), x, t + 16, tp);
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(11);
            tp.setColor(sh.listSubText(sel));
            String sub = e.number + (e.label.isEmpty() ? "" : "  ·  " + e.label);
            c.drawText(TextUtils.ellipsize(sub, tp, w, TextUtils.TruncateAt.END).toString(), x, t + 31, tp);
        }
    }

    // ---------------------------------------------------------------- call log

    void drawLog(Shell sh, Canvas c, Rect full, Rect a, List<Calls.Entry> log, int selected, int first) {
        sh.drawListBackground(c, full, a);
        if (log.isEmpty()) {
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(13);
            tp.setColor(sh.listSubText(false));
            String t = I18n.t("call_none");
            c.drawText(t, a.left + (a.width() - tp.measureText(t)) / 2f, a.top + a.height() / 2f, tp);
            return;
        }
        Shell.BubbleStyle st = sh.bubbleStyle();
        int n = Math.min(log.size() - first, logRows(a));
        for (int k = 0; k < n; k++) {
            int i = first + k;
            Calls.Entry e = log.get(i);
            float t = a.top + k * ROW;
            boolean sel = i == selected;
            if (sel) {
                rf.set(a.left + 2, t + 1, a.right - 2, t + ROW - 1);
                sh.drawListHighlight(c, rf);
            } else if (k > 0) {
                p.setColor(sh.listSubText(false) & 0x30FFFFFF);
                c.drawRect(a.left + 8, t, a.right - 8, t + 1, p);
            }
            long cid = PhoneBook.idForNumber(sh.ctx, e.number);
            msg.avatar(c, e.title(), PhoneBook.photo(sh.ctx, cid), a.left + 18, t + ROW / 2f, 13);
            float x = a.left + 37, right = a.right - 6;
            // right column: time, duration
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(10);
            tp.setColor(sh.listSubText(sel));
            String when = MsgDraw.shortTime(e.date);
            float ww = tp.measureText(when);
            c.drawText(when, right - ww, t + 15, tp);
            String dur = e.type == Calls.MISSED ? "" : duration(e.duration);
            if (!dur.isEmpty()) c.drawText(dur, right - tp.measureText(dur), t + 30, tp);
            // name (red when missed), count
            tp.setTypeface(e.unseenMissed ? Fonts.BOLD : Fonts.BOLD);
            tp.setTextSize(13);
            tp.setColor(e.type == Calls.MISSED && !sel ? RED : sh.listText(sel));
            String title = e.title() + (e.count > 1 ? " (" + e.count + ")" : "");
            c.drawText(TextUtils.ellipsize(title, tp, right - x - ww - 6, TextUtils.TruncateAt.END).toString(), x, t + 16, tp);
            // direction arrow + number/label
            arrow(c, x + 5, t + 27, e.type, sel ? sh.listText(true) : e.type == Calls.IN ? GREEN : e.type == Calls.OUT ? st.out : RED);
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(11);
            tp.setColor(sh.listSubText(sel));
            String sub = e.name != null ? e.number : typeName(e.type);
            c.drawText(TextUtils.ellipsize(sub, tp, right - x - 20 - tp.measureText(dur), TextUtils.TruncateAt.END).toString(),
                    x + 14, t + 31, tp);
        }
    }

    /** Small diagonal arrow: incoming/missed point down-left, outgoing up-right (missed gets a bar). */
    private void arrow(Canvas c, float cx, float cy, int type, int color) {
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.6f);
        p.setStrokeCap(Paint.Cap.ROUND);
        float s = 4;
        path.reset();
        if (type == Calls.OUT) {
            path.moveTo(cx - s, cy + s);
            path.lineTo(cx + s, cy - s);
            path.moveTo(cx, cy - s);
            path.lineTo(cx + s, cy - s);
            path.lineTo(cx + s, cy);
        } else {
            path.moveTo(cx + s, cy - s);
            path.lineTo(cx - s, cy + s);
            path.moveTo(cx - s, cy);
            path.lineTo(cx - s, cy + s);
            path.lineTo(cx, cy + s);
        }
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
    }

    static String typeName(int type) {
        return I18n.t(type == Calls.IN ? "call_in" : type == Calls.OUT ? "call_out" : "call_missed");
    }

    static String duration(long s) {
        if (s <= 0) return "";
        if (s < 3600) return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
        return String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
    }
}

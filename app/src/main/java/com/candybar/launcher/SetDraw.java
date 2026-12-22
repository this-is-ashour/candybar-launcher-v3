package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.List;

/** Settings rows in the shell's list colours: title, value line, toggle pill, slider bar, sub-page chevron. */
final class SetDraw {
    static final int ROW = 36;
    private final TextPaint tp = new TextPaint(Fonts.TEXT);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();

    static int rows(Rect a) { return Math.max(1, a.height() / ROW); }

    void drawList(Shell sh, Canvas c, Rect full, Rect a, List<SetScreen.Item> items, int selected, int first) {
        sh.drawListBackground(c, full, a);
        Shell.BubbleStyle st = sh.bubbleStyle();
        int n = Math.min(items.size() - first, rows(a));
        for (int k = 0; k < n; k++) {
            int i = first + k;
            SetScreen.Item it = items.get(i);
            float t = a.top + k * ROW;
            boolean sel = i == selected;
            if (sel) {
                rf.set(a.left + 2, t + 1, a.right - 2, t + ROW - 1);
                sh.drawListHighlight(c, rf);
            } else if (k > 0) {
                p.setColor(sh.listSubText(false) & 0x30FFFFFF);
                c.drawRect(a.left + 8, t, a.right - 8, t + 1, p);
            }
            float x = a.left + 8, right = a.right - 8;
            float reserve = it.kind == SetScreen.TOGGLE ? 34 : it.kind == SetScreen.PAGE ? 12 : 0;
            String value = it.kind == SetScreen.SLIDER ? it.level + " / " + it.max : it.value;
            boolean twoLines = it.kind == SetScreen.SLIDER || (value != null && !value.isEmpty());
            tp.setTypeface(it.kind == SetScreen.INFO ? Fonts.NORMAL : Fonts.BOLD);
            tp.setTextSize(it.kind == SetScreen.INFO ? 11 : 13);
            tp.setColor(it.kind == SetScreen.INFO ? sh.listSubText(sel) : sh.listText(sel));
            c.drawText(TextUtils.ellipsize(it.title, tp, right - x - reserve, TextUtils.TruncateAt.END).toString(),
                    x, twoLines ? t + 15 : t + ROW / 2f + 5, tp);
            if (it.kind == SetScreen.SLIDER) {
                float bt = t + 24, bl = x, br = right - 40;
                p.setColor(sh.listSubText(sel) & 0x50FFFFFF);
                rf.set(bl, bt, br, bt + 5);
                c.drawRoundRect(rf, 2.5f, 2.5f, p);
                p.setColor(sel ? sh.listText(true) : st.focus);
                rf.set(bl, bt, bl + (br - bl) * (it.max == 0 ? 0 : it.level / (float) it.max), bt + 5);
                c.drawRoundRect(rf, 2.5f, 2.5f, p);
                tp.setTypeface(Fonts.NORMAL);
                tp.setTextSize(10);
                tp.setColor(sh.listSubText(sel));
                c.drawText(value, right - tp.measureText(value), bt + 6, tp);
            } else if (twoLines) {
                tp.setTypeface(Fonts.NORMAL);
                tp.setTextSize(it.kind == SetScreen.INFO ? 13 : 11);
                tp.setColor(it.kind == SetScreen.INFO ? sh.listText(sel) : sh.listSubText(sel));
                c.drawText(TextUtils.ellipsize(value, tp, right - x - reserve, TextUtils.TruncateAt.END).toString(), x, t + 30, tp);
            }
            if (it.kind == SetScreen.TOGGLE) {   // pill switch
                float pw = 28, ph = 14, pl = right - pw, pt = t + (ROW - ph) / 2f;
                rf.set(pl, pt, pl + pw, pt + ph);
                p.setColor(it.on ? (sel ? sh.listText(true) : st.focus) : (sh.listSubText(sel) & 0x60FFFFFF));
                c.drawRoundRect(rf, ph / 2, ph / 2, p);
                p.setColor(it.on && sel && Shell.onColor(sh.listText(true)) != 0xFFFFFFFF ? st.focus : 0xFFFFFFFF);
                c.drawCircle(it.on ? pl + pw - ph / 2 : pl + ph / 2, pt + ph / 2, ph / 2 - 2, p);
            } else if (it.kind == SetScreen.PAGE) {   // chevron
                p.setColor(sh.listSubText(sel));
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.6f);
                float cx = right - 3, cy = t + ROW / 2f;
                c.drawLine(cx - 4, cy - 5, cx, cy, p);
                c.drawLine(cx, cy, cx - 4, cy + 5, p);
                p.setStyle(Paint.Style.FILL);
            }
        }
    }
}

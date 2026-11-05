package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.List;

/** Wi-Fi list rows: signal arcs, SSID, state (connected / saved / secured), lock. */
final class WifiDraw {
    static final int ROW = 34;
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();

    static int rows(Rect a) { return Math.max(1, a.height() / ROW); }

    void drawList(Shell sh, Canvas c, Rect full, Rect a, List<WifiScreen.Net> nets, int selected, int first, String status) {
        sh.drawListBackground(c, full, a);
        if (nets.isEmpty()) {
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(13);
            tp.setColor(sh.listSubText(false));
            c.drawText(status, a.left + (a.width() - tp.measureText(status)) / 2f, a.top + a.height() / 2f, tp);
            return;
        }
        Shell.BubbleStyle st = sh.bubbleStyle();
        int n = Math.min(nets.size() - first, rows(a));
        for (int k = 0; k < n; k++) {
            int i = first + k;
            WifiScreen.Net w = nets.get(i);
            float t = a.top + k * ROW;
            boolean sel = i == selected;
            if (sel) {
                rf.set(a.left + 2, t + 1, a.right - 2, t + ROW - 1);
                sh.drawListHighlight(c, rf);
            }
            // signal: 4 arcs, lit up to the level
            float cx = a.left + 16, cy = t + 25;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.8f);
            for (int s = 1; s <= 4; s++) {
                float r = s * 3.6f;
                p.setColor(s <= w.level ? (sel ? sh.listText(true) : st.focus) : (sh.listSubText(sel) & 0x50FFFFFF));
                rf.set(cx - r, cy - r, cx + r, cy + r);
                c.drawArc(rf, 225, 90, false, p);
            }
            p.setStyle(Paint.Style.FILL);
            if (w.secured()) {   // lock
                p.setColor(sh.listSubText(sel));
                c.drawRect(cx + 7, cy - 4, cx + 13, cy + 1, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.2f);
                rf.set(cx + 8, cy - 8, cx + 12, cy - 2);
                c.drawArc(rf, 180, 180, false, p);
                p.setStyle(Paint.Style.FILL);
            }
            float x = a.left + 36, right = a.right - 6;
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(13);
            tp.setColor(sh.listText(sel));
            c.drawText(TextUtils.ellipsize(w.ssid, tp, right - x, TextUtils.TruncateAt.END).toString(), x, t + 15, tp);
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(10);
            tp.setColor(w.connected && !sel ? st.focus : sh.listSubText(sel));
            String sub = w.connected ? I18n.t("set_connected") : w.savedId >= 0 ? I18n.t("set_saved")
                    : w.secured() ? I18n.t("set_secured") : I18n.t("set_open_net");
            c.drawText(sub, x, t + 29, tp);
        }
    }
}

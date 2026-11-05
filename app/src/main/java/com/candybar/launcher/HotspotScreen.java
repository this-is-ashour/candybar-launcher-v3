package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Hotspot: on/off, name and password (centre changes them), the phone's address, this session's length and
 * mobile data, then every device that got an address: name, IP, MAC and its own data down / up.
 * Refreshes every 3 s while open (the device list needs root, read in the background).
 */
public final class HotspotScreen extends Screen {
    private static final int ROW = 34, DEV = 46;
    private static final int R_POWER = 0, R_NAME = 1, R_PASS = 2;   // selectable rows; devices follow
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private List<HotspotInfo.Client> clients = new ArrayList<>();
    private int selected = 0, scroll = 0;
    private boolean visible, loading;

    public HotspotScreen(ScreenView host) { super(host); }

    @Override public String title() { return I18n.t("hotspot"); }
    @Override public String leftSoftkey() { return null; }
    @Override public String centerSoftkey() { return selected <= R_PASS ? I18n.t("change") : null; }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onShow() { visible = true; reload(); }
    @Override public void onResume() { visible = true; reload(); }
    @Override public void onHide() { visible = false; }

    private final Runnable again = new Runnable() { @Override public void run() { if (visible) reload(); } };

    private void reload() {
        host.removeCallbacks(again);
        if (!host.status().apOn) { clients = new ArrayList<>(); host.invalidate(); host.postDelayed(again, 3000); return; }
        if (loading) return;
        loading = true;
        new Thread(new Runnable() {
            @Override public void run() {
                final List<HotspotInfo.Client> l = HotspotInfo.clients();
                host.post(new Runnable() {
                    @Override public void run() {
                        loading = false;
                        clients = l;
                        if (selected > R_PASS + clients.size()) selected = R_PASS + clients.size();
                        host.invalidate();
                        if (visible) host.postDelayed(again, 3000);
                    }
                });
            }
        }).start();
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        int n = R_PASS + 1 + clients.size();
        switch (key) {
            case Keys.UP: selected = (selected - 1 + n) % n; return true;
            case Keys.DOWN: selected = (selected + 1) % n; return true;
            case Keys.SELECT:
                if (selected == R_POWER) { host.hotspotToggle(); host.postDelayed(again, 2500); }
                else if (selected == R_NAME) host.hotspotRename();
                else if (selected == R_PASS) host.hotspotPassword();
                return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void draw(Canvas c, Rect a) {
        Shell sh = host.shell();
        sh.drawListBackground(c, new Rect(0, 0, c.getWidth(), c.getHeight()), a);
        Shell.BubbleStyle st = sh.bubbleStyle();
        StatusInfo s = host.status();
        String[] cfg = host.hotspotConfigText();

        // the selected row's position, to scroll it into view (rows above the device list are fixed height)
        int infoH = s.apOn ? 40 : 0, headH = 20;
        int selTop = selected <= R_PASS ? selected * ROW : 3 * ROW + infoH + headH + (selected - R_PASS - 1) * DEV;
        int selH = selected <= R_PASS ? ROW : DEV;
        if (selTop - scroll < 0) scroll = selTop;
        if (selTop + selH - scroll > a.height()) scroll = selTop + selH - a.height();
        c.save();
        c.clipRect(a);
        float y = a.top - scroll;

        row(c, sh, a, y, R_POWER, I18n.t("hotspot"), s.apOn ? I18n.t("on") : I18n.t("off"), s.apOn);
        y += ROW;
        row(c, sh, a, y, R_NAME, I18n.t("hotspot_name"), cfg[0], false);
        y += ROW;
        row(c, sh, a, y, R_PASS, I18n.t("hotspot_password"), cfg[1], false);
        y += ROW;

        if (s.apOn) {   // phone's address, session length and mobile data
            long[] b = HotspotInfo.sessionBytes(host.getContext());
            long start = HotspotInfo.sessionStartMs(host.getContext());
            String ip = HotspotInfo.hostIp();
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(11);
            tp.setColor(sh.listSubText(false));
            c.drawText(I18n.t("hotspot_phone_ip") + ": " + (ip != null ? ip : "\u2013"), a.left + 10, y + 15, tp);
            String sess = I18n.t("hotspot_session") + ": " + (start > 0 ? HotspotInfo.duration(System.currentTimeMillis() - start) + " \u00B7 " : "")
                    + "\u2193" + HotspotInfo.size(b[0]) + "  \u2191" + HotspotInfo.size(b[1]);
            c.drawText(TextUtils.ellipsize(sess, tp, a.width() - 20, TextUtils.TruncateAt.END).toString(), a.left + 10, y + 31, tp);
            y += infoH;
        }

        // devices
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(11);
        tp.setColor(st.focus);
        c.drawText(I18n.t("hotspot_devices") + " (" + clients.size() + ")", a.left + 8, y + 14, tp);
        p.setColor(st.focus);
        c.drawRect(a.left + 8, y + headH - 3, a.right - 8, y + headH - 2, p);
        y += headH;
        if (clients.isEmpty()) {
            tp.setTypeface(Fonts.NORMAL);
            tp.setColor(sh.listSubText(false));
            c.drawText(s.apOn ? (loading ? I18n.t("gallery_loading") : I18n.t("hotspot_no_devices")) : I18n.t("hotspot_is_off"),
                    a.left + 10, y + 18, tp);
        }
        for (int i = 0; i < clients.size(); i++, y += DEV) {
            HotspotInfo.Client cl = clients.get(i);
            boolean sel = selected == R_PASS + 1 + i;
            if (sel) {
                rf.set(a.left + 2, y + 1, a.right - 2, y + DEV - 1);
                sh.drawListHighlight(c, rf);
            } else if (i > 0) {
                p.setColor(sh.listSubText(false) & 0x30FFFFFF);
                c.drawRect(a.left + 8, y, a.right - 8, y + 1, p);
            }
            // online dot
            p.setColor(cl.online ? 0xFF4CAF50 : sh.listSubText(sel) & 0x60FFFFFF);
            c.drawCircle(a.left + 11, y + 11, 3.5f, p);
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(12);
            tp.setColor(sh.listText(sel));
            String data = "\u2193" + HotspotInfo.size(cl.down) + " \u2191" + HotspotInfo.size(cl.up);
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(10);
            float dw = tp.measureText(data);
            tp.setColor(sh.listSubText(sel));
            c.drawText(data, a.right - 8 - dw, y + 15, tp);
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(12);
            tp.setColor(sh.listText(sel));
            String name = cl.name != null ? cl.name : I18n.t("hotspot_unknown_device");
            c.drawText(TextUtils.ellipsize(name, tp, a.width() - 34 - dw, TextUtils.TruncateAt.END).toString(), a.left + 20, y + 15, tp);
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(10);
            tp.setColor(sh.listSubText(sel));
            c.drawText(cl.ip, a.left + 20, y + 29, tp);
            c.drawText(cl.mac != null ? cl.mac.toUpperCase(java.util.Locale.US) : "", a.left + 20, y + 41, tp);
        }
        c.restore();
    }

    /** A setting row: title left, value right; highlighted when selected. */
    private void row(Canvas c, Shell sh, Rect a, float y, int index, String title, String value, boolean on) {
        boolean sel = selected == index;
        if (sel) {
            rf.set(a.left + 2, y + 1, a.right - 2, y + ROW - 1);
            sh.drawListHighlight(c, rf);
        } else if (index > 0) {
            p.setColor(sh.listSubText(false) & 0x30FFFFFF);
            c.drawRect(a.left + 8, y, a.right - 8, y + 1, p);
        }
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(13);
        tp.setColor(sh.listText(sel));
        c.drawText(title, a.left + 10, y + 22, tp);
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(12);
        tp.setColor(on && !sel ? sh.bubbleStyle().focus : sh.listSubText(sel));
        String v = TextUtils.ellipsize(value, tp, a.width() / 2f, TextUtils.TruncateAt.END).toString();
        c.drawText(v, a.right - 10 - tp.measureText(v), y + 22, tp);
    }
}

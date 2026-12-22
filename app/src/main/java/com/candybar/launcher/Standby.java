package com.candybar.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** What the standby screens share: layout choice, info rows, clock, and the keys the user can assign. */
final class Standby {
    /**
     * "default" is the interface's own standby. The others are {@link NativeStandbyScreen}: S60's standby without
     * active standby, its vertical icon bar, and Series 40.
     */
    static final String DEFAULT = "default", BASIC = "basic", VERTICAL = "vertical", S40 = "s40";
    static final String[] STYLES = {DEFAULT, BASIC, VERTICAL, S40};

    private Standby() { }

    static String style(Context c) { return Ui.get(c, Ui.PREF_STANDBY, DEFAULT); }

    static Screen create(ScreenView host) {
        String s = style(host.getContext());
        return DEFAULT.equals(s) ? host.shell().createHome(host) : new NativeStandbyScreen(host, s);
    }

    // ---------------------------------------------------------------- info rows

    static final int NOTIF = 0, NET = 1, MOBILE = 2, ALARM = 3, MUSIC = 4, CALENDAR = 5;
    /** Preference suffix by row type. */
    static final String[] ROWS = {"notif", "net", "mobile", "alarm", "music", "calendar"};

    /** The rows that are switched on and have something to show. */
    static int[] rows(Context c, int[] order) {
        int[] out = new int[order.length];
        int n = 0;
        for (int r : order) if (Ui.on(c, Ui.PREF_ROW + ROWS[r]) && rowText(c, null, r) != null) out[n++] = r;
        return java.util.Arrays.copyOf(out, n);
    }

    /** The row's text; null when there is nothing to show. Without {@code s}, network rows just return "". */
    static String rowText(Context c, StatusInfo s, int row) {
        switch (row) {
            case NOTIF: {
                List<CandybarNotifications.Item> it = CandybarNotifications.items();
                return it.isEmpty() ? null : I18n.notifCount(it.size()) + ": " + it.get(0).title;
            }
            case ALARM: {
                Object[] up = Alarms.upcoming(c);
                if (up == null || (Long) up[1] - System.currentTimeMillis() >= 24 * 3600000L) return null;
                Calendar cal = Calendar.getInstance();
                cal.setTimeInMillis((Long) up[1]);
                return I18n.t("alarm_next") + " " + I18n.day(cal.get(Calendar.DAY_OF_WEEK)) + " " + TimeFmt.hm(cal);
            }
            case MUSIC: return MusicService.standbyText();
            case CALENDAR: return today(c);
            case NET:
                if (s == null) return "";
                return s.apOn ? s.hotspotLine() : !s.wifiOn ? I18n.t("wifi_off") : s.wifiSsid != null ? s.wifiSsid : I18n.t("wifi_none");
            default: return s == null ? "" : s.mobileLine();
        }
    }

    private static volatile String today;
    private static long todayAt;
    /** Redraws the standby once the calendar has answered; set while the launcher is alive. */
    static volatile Runnable onToday;

    /** Next event of today. The calendar is read in the background, at most once a minute: this runs on every redraw. */
    private static String today(Context c) {
        final long now = System.currentTimeMillis();
        if (Math.abs(now - todayAt) > 60000) {
            todayAt = now;
            final Context app = c.getApplicationContext();
            new Thread(new Runnable() {
                @Override public void run() {
                    String found = null;
                    long day = Cal.dayStart(now);
                    for (Cal.Ev e : Cal.between(app, day, Cal.addDays(day, 1))) {
                        if (!e.allDay && e.end < now) continue;
                        found = (e.allDay ? "" : TimeFmt.hm(e.begin) + " ") + e.title;
                        break;
                    }
                    boolean changed = found == null ? today != null : !found.equals(today);
                    today = found;
                    Runnable r = onToday;
                    if (changed && r != null) r.run();
                }
            }).start();
        }
        return today;
    }

    /** The launcher came back, maybe from the calendar: look again at the next redraw. */
    static void forgetToday() { todayAt = 0; }

    static Bitmap rowIcon(Shell sh, StatusInfo s, int row) {
        String pkg = null, key = null;
        if (row == NOTIF) pkg = CandybarNotifications.items().isEmpty() ? "candybar.default" : CandybarNotifications.items().get(0).pkg;
        else if (row == ALARM) pkg = "com.android.deskclock";
        else if (row == MUSIC) pkg = "com.android.music";
        else if (row == CALENDAR) pkg = "com.android.calendar";
        else if (row == NET) key = s.apOn ? "candybar.hotspot" : s.wifiOn ? "candybar.wlan" : "candybar.wlan_off";
        else key = "candybar.mobile";
        Drawable d = null;
        if (pkg != null) try { d = sh.ctx.getPackageManager().getApplicationIcon(pkg); } catch (Exception ignored) { }
        return sh.icon(new AppEntry("", null, pkg != null ? pkg : key, d, null));
    }

    static void openRow(ScreenView host, int row) {
        if (row == NOTIF) host.showNotifications();
        else if (row == ALARM) host.push(new ClockScreen(host));
        else if (row == MUSIC) host.openMusic();
        else if (row == CALENDAR) host.push(new CalendarScreen(host));
        else if (row == NET) host.openWifiSettings();
        else host.openMobileSettings();
    }

    // ---------------------------------------------------------------- keys

    /** Preferences holding an action: "@..." (built in) or a {@link StandbyShortcuts} key. */
    static final String RIGHT_SOFTKEY = "standby_rsk", UP = "standby_up", DOWN = "standby_down", LEFT = "standby_left", RIGHT = "standby_right";
    /** Built-in actions, in the order the settings list them ("act_menu", ...). */
    static final String[] ACTIONS = {"@none", "@menu", "@goto", "@contacts", "@notifications", "@quick"};

    static String action(Context c, String pref) {
        String def = pref.equals(RIGHT_SOFTKEY) || pref.equals(DOWN) ? "@contacts" : pref.equals(UP) ? "@goto"
                : pref.equals(LEFT) ? AppRepo.ACTION_MESSAGES : "com.android.calendar";
        return Ui.get(c, pref, def);
    }

    /** Name of the key's action; empty for none. */
    static String label(ScreenView host, String pref) {
        String a = action(host.getContext(), pref);
        if ("@none".equals(a)) return "";
        if (a.startsWith("@")) return I18n.t("act_" + a.substring(1));
        AppEntry e = StandbyShortcuts.find(host.repo().all(), a);
        return e != null ? e.label : "";
    }

    static void run(ScreenView host, String pref) {
        String a = action(host.getContext(), pref);
        if ("@menu".equals(a)) host.push(host.shell().createMenu(host));
        else if ("@goto".equals(a)) showGoTo(host);
        else if ("@contacts".equals(a)) host.openContacts();
        else if ("@notifications".equals(a)) host.showNotifications();
        else if ("@quick".equals(a)) host.push(new TaskScreen(host));
        else {
            AppEntry e = StandbyShortcuts.find(host.repo().all(), a);
            if (e != null) host.launch(e);
        }
    }

    /** Series 40's "Go to": the shortcuts as a list, with a way to change them. */
    static void showGoTo(final ScreenView host) {
        final List<AppEntry> sc = StandbyShortcuts.resolve(host.getContext(), host.repo());
        List<String> names = new ArrayList<>();
        for (AppEntry e : sc) names.add(e.label);
        names.add(I18n.t("goto_edit"));
        host.showPopup(new Popup(names.toArray(new String[0]), new Popup.OnPick() {
            @Override public void onPick(int i) {
                if (i < sc.size()) host.launch(sc.get(i));
                else host.push(new SetScreen(host, I18n.t("set_shortcuts"), SetPages.SHORTCUTS));
            }
        }));
    }

    /** Keys every standby handles alike: right softkey, call, digits. */
    static boolean key(ScreenView host, int key, int keyCode) {
        switch (key) {
            case Keys.RSK:
                run(host, RIGHT_SOFTKEY);
                return true;
            case Keys.CALL:
                host.openCallLog();
                return true;
            case Keys.DIGIT:
            case Keys.STAR:
            case Keys.POUND:
                host.openDialer(key == Keys.STAR ? "*" : key == Keys.POUND ? "#" : String.valueOf(keyCode - KeyEvent.KEYCODE_0));
                return true;
            default:
                return false;
        }
    }

    // ---------------------------------------------------------------- clock

    static final String[] CLOCKS = {"digital", "analogue", "none"}, SIZES = {"small", "normal", "large"};
    private static final TextPaint tp = new TextPaint(Fonts.TEXT);
    private static final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF rf = new RectF();

    static String ownText(Context c) { return Ui.get(c, Ui.PREF_TEXT, ""); }

    /**
     * The user's text and the clock, centred between top and bottom. {@code size} is the digits' normal text size;
     * the clock shrinks when the space is lower than that.
     */
    static void clock(Shell sh, Canvas c, float cx, float top, float bottom, float maxW, float size) {
        String type = Ui.get(sh.ctx, Ui.PREF_CLOCK, CLOCKS[0]), scale = Ui.get(sh.ctx, Ui.PREF_CLOCK_SIZE, SIZES[1]), own = ownText(sh.ctx);
        size *= scale.equals(SIZES[0]) ? 0.7f : scale.equals(SIZES[2]) ? 1.35f : 1f;
        boolean text = !own.isEmpty() && bottom - top >= 34, none = CLOCKS[2].equals(type), round = CLOCKS[1].equals(type);
        float textH = text ? 20 : 0, room = bottom - top - textH;
        float h = none ? 0 : Math.min(room, round ? size * 1.7f : size * 0.74f);
        float y = top + (room - h) / 2f;
        if (text) {
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(14);
            shadowed(sh, c, own, cx, y + 13, maxW);
            y += textH;
        }
        if (none || h < 10) return;
        if (round) face(sh, c, cx, y + h / 2f, h / 2f);
        else {
            tp.setTypeface(Fonts.LIGHT);
            tp.setTextSize(h / 0.74f);
            TimeFmt.big(c, tp, Calendar.getInstance(), cx, y + h, maxW, sh.standbyText(), sh.standbyShadow());
        }
    }

    /** One line in the standby text colour, centred, in the size and face set on {@link #tp}. */
    private static void shadowed(Shell sh, Canvas c, String s, float cx, float y, float maxW) {
        String t = TextUtils.ellipsize(s, tp, maxW, TextUtils.TruncateAt.END).toString();
        float x = cx - tp.measureText(t) / 2f;
        if (sh.standbyShadow() != 0) {
            tp.setColor(sh.standbyShadow());
            c.drawText(t, x + 1, y + 1, tp);
        }
        tp.setColor(sh.standbyText());
        c.drawText(t, x, y, tp);
    }

    static void line(Shell sh, Canvas c, String s, float cx, float y, float maxW, float size, boolean bold) {
        tp.setTypeface(bold ? Fonts.BOLD : Fonts.NORMAL);
        tp.setTextSize(size);
        shadowed(sh, c, s, cx, y, maxW);
    }

    private static void face(Shell sh, Canvas c, float cx, float cy, float r) {
        Calendar now = Calendar.getInstance();
        int ink = sh.standbyText(), back = Colors.luma(ink) > 0.5f ? 0x50000000 : 0x50FFFFFF;
        RtlCanvas.keep(c, cx);
        p.setStyle(Paint.Style.FILL);
        p.setColor(back);
        c.drawCircle(cx, cy, r, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(1.5f, r / 18));
        p.setColor(ink);
        c.drawCircle(cx, cy, r - p.getStrokeWidth() / 2, p);
        for (int i = 0; i < 12; i++) hand(c, cx, cy, i * 30, r * (i % 3 == 0 ? 0.74f : 0.82f), r * 0.88f, i % 3 == 0 ? 2f : 1f);
        float m = now.get(Calendar.MINUTE);
        hand(c, cx, cy, (now.get(Calendar.HOUR) + m / 60f) * 30, 0, r * 0.5f, Math.max(2.5f, r / 10));
        hand(c, cx, cy, m * 6, 0, r * 0.74f, Math.max(1.8f, r / 15));
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(cx, cy, Math.max(2, r / 14), p);
        c.restore();
    }

    private static void hand(Canvas c, float cx, float cy, float deg, float from, float to, float width) {
        double a = Math.toRadians(deg - 90);
        float x = (float) Math.cos(a), y = (float) Math.sin(a);
        p.setStrokeWidth(width);
        c.drawLine(cx + x * from, cy + y * from, cx + x * to, cy + y * to, p);
    }
}

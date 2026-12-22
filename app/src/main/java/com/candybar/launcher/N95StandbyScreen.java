package com.candybar.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.media.AudioManager;
import android.os.SystemClock;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * The N95's standby. Active standby: shortcut row, then plug-in rows (profile, notifications, music, calendar, alarm,
 * networks). With active standby off (Settings) the display stays empty and the directions are shortcuts:
 * right = calendar, left = messaging, down = contacts, centre = menu. Up opens the multimedia menu in both.
 */
public final class N95StandbyScreen extends Screen implements MusicService.Listener {
    static final int PROFILE = 0, NOTIF = 1, MUSIC = 2, CALENDAR = 3, ALARM = 4, NET = 5, MOBILE = 6;

    /** One plug-in row: the icon is an N95 icon name, or a package whose icon is used. */
    static final class Row {
        final int type;
        final String icon, pkg, text;

        Row(int type, String icon, String pkg, String text) {
            this.type = type;
            this.icon = icon;
            this.pkg = pkg;
            this.text = text;
        }
    }

    /** The calendar is asked at most this often while standby redraws. */
    private static final long AGENDA_MS = 15000;

    private int shortcut;
    /** -1: shortcut row focused; otherwise the plug-in row. */
    private int row = -1;
    private String agenda;
    private long agendaAt;

    public N95StandbyScreen(ScreenView host) { super(host); }

    private Context ctx() { return host.getContext(); }
    private boolean active() { return N95Menu.flag(ctx(), N95Menu.PREF_ACTIVE, true); }

    /** The user's shortcuts (Settings > Interface & keys > Standby shortcuts). */
    private List<AppEntry> shortcuts() { return StandbyShortcuts.resolve(ctx(), host.repo()); }

    @Override public String leftSoftkey() { return I18n.t("menu"); }
    @Override public String rightSoftkey() { return I18n.t("contacts"); }

    @Override public void onShow() { row = -1; MusicService.addListener(this); }
    @Override public void onResume() { agenda = null; MusicService.addListener(this); }
    @Override public void onHide() { MusicService.removeListener(this); }
    @Override public void onMusicChanged() { host.invalidate(); }

    // ---------------------------------------------------------------- plug-ins

    private List<Row> rows() {
        List<Row> r = new ArrayList<>();
        AudioManager am = (AudioManager) ctx().getSystemService(Context.AUDIO_SERVICE);
        if (am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) {
            r.add(new Row(PROFILE, "com.android.music.fx", null, SetPages.ringerName(ctx())));
        }
        List<CandybarNotifications.Item> n = CandybarNotifications.items();
        if (!n.isEmpty()) r.add(new Row(NOTIF, null, n.get(0).pkg, I18n.notifCount(n.size()) + ": " + n.get(0).title));
        if (MusicService.current() != null) {
            String t = MusicService.standbyText();
            r.add(new Row(MUSIC, "com.android.music", null, t == null ? "" : t));
        }
        r.add(new Row(CALENDAR, "com.android.calendar", null, agenda()));
        Object[] up = Alarms.upcoming(ctx());
        if (up != null && (Long) up[1] - System.currentTimeMillis() < 24 * 3600000L) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis((Long) up[1]);
            r.add(new Row(ALARM, "n95.alarm", null, I18n.t("alarm_next") + " " + I18n.day(c.get(Calendar.DAY_OF_WEEK)) + " "
                    + MsgDraw.clock((Long) up[1])));
        }
        StatusInfo s = host.status();
        if (s.apOn) r.add(new Row(NET, "candybar.hotspot", null, s.hotspotLine()));
        else r.add(new Row(NET, s.wifiOn ? "candybar.wlan" : "candybar.wlan_off", null, !s.wifiOn ? I18n.t("n95_wlan_off")
                : s.wifiSsid != null ? "WLAN: " + s.wifiSsid : I18n.t("n95_wlan_none")));
        r.add(new Row(MOBILE, "candybar.mobile", null, s.mobileLine()));
        return r;
    }

    /** What is left of today: "14:30 Dentist (+2)". */
    private String agenda() {
        long up = SystemClock.uptimeMillis();
        if (agenda != null && up - agendaAt < AGENDA_MS) return agenda;
        long now = System.currentTimeMillis(), day = Cal.dayStart(now);
        List<Cal.Ev> left = new ArrayList<>();
        for (Cal.Ev e : Cal.between(ctx(), day, Cal.addDays(day, 1))) if (e.allDay || e.end > now) left.add(e);
        if (left.isEmpty()) {
            agenda = I18n.t("n95_no_events");
        } else {
            Cal.Ev next = left.get(0);
            for (Cal.Ev e : left) if (!e.allDay) { next = e; break; }   // an appointment before all-day events
            agenda = (next.allDay ? "" : MsgDraw.clock(next.begin) + " ") + next.title
                    + (left.size() > 1 ? " (+" + (left.size() - 1) + ")" : "");
        }
        agendaAt = up;
        return agenda;
    }

    @Override
    public void draw(Canvas c, Rect content) {
        N95Shell sh = (N95Shell) host.shell();
        if (!active()) {
            sh.drawBasicStandby(c, content);
            return;
        }
        List<AppEntry> sc = shortcuts();
        if (shortcut >= sc.size()) shortcut = Math.max(0, sc.size() - 1);
        List<Row> rows = rows();
        if (row >= rows.size()) row = rows.size() - 1;
        sh.drawActiveStandby(c, content, sc, shortcut, rows, row);
    }

    // ---------------------------------------------------------------- keys

    @Override
    public boolean onKey(int key, int keyCode) {
        switch (key) {
            case Keys.LSK:
                host.push(new N95MenuScreen(host));
                return true;
            case Keys.RSK:
                host.openContacts();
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
                return active() ? onActiveKey(key) : onBasicKey(key);
        }
    }

    private boolean onBasicKey(int key) {
        switch (key) {
            case Keys.RIGHT: host.push(new CalendarScreen(host)); return true;
            case Keys.LEFT: host.openMessages(); return true;
            case Keys.DOWN: host.openContacts(); return true;
            case Keys.UP: host.push(new N95MultimediaScreen(host)); return true;
            case Keys.SELECT: host.push(new N95MenuScreen(host)); return true;
            default: return false;
        }
    }

    private boolean onActiveKey(int key) {
        List<AppEntry> sc = shortcuts();
        List<Row> rows = rows();
        if (row >= rows.size()) row = rows.size() - 1;
        switch (key) {
            case Keys.LEFT:
            case Keys.RIGHT: {
                boolean left = key == Keys.LEFT;
                if (row >= 0 && rows.get(row).type == MUSIC) {
                    if (left) MusicService.prev(ctx());
                    else MusicService.next(ctx());
                } else if (row >= 0) {
                    row = -1;   // back to the shortcuts, where they were left
                } else if (!sc.isEmpty()) {
                    shortcut = (shortcut + (left ? sc.size() - 1 : 1)) % sc.size();
                }
                return true;
            }
            case Keys.UP:
                if (row >= 0) row--;
                else host.push(new N95MultimediaScreen(host));
                return true;
            case Keys.DOWN:
                if (row < rows.size() - 1) row++;
                return true;
            case Keys.SELECT:
                if (row >= 0) openRow(rows.get(row).type);
                else if (shortcut < sc.size()) host.launch(sc.get(shortcut));
                return true;
            default:
                return false;
        }
    }

    private void openRow(int type) {
        switch (type) {
            case PROFILE: host.push(SetPages.sound(host)); break;
            case NOTIF: host.showNotifications(); break;
            case MUSIC: host.openMusic(); break;
            case CALENDAR: host.push(new CalendarScreen(host)); break;
            case ALARM: host.push(new ClockScreen(host)); break;
            case NET: host.openWifiSettings(); break;
            default: host.openMobileSettings();
        }
    }
}

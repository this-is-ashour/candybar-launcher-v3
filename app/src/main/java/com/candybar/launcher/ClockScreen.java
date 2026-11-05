package com.candybar.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;

/**
 * Clock: tabs Alarms | Stopwatch | Timer, switched with left/right.
 * Alarms: centre edits, Options new / on-off / delete. Stopwatch: centre start/stop, left softkey lap/reset.
 * Timer: centre start/pause, Options set duration / reset; when it ends the ringing screen opens.
 */
public final class ClockScreen extends Screen {
    static final int ALARMS = 0, STOPWATCH = 1, TIMER = 2;

    // stopwatch state survives leaving the screen
    static long swStart, swAccum;
    static boolean swRunning;
    static final List<Long> laps = new ArrayList<>();
    // timer: duration and paused remainder (running state lives in Alarms.timerEnd for the wake-up)
    static long timerPaused = -1;

    private final ClockDraw draw = new ClockDraw();
    private int tab;
    private List<Alarms.Alarm> alarms = new ArrayList<>();
    private int selected = 0, first = 0;

    public ClockScreen(ScreenView host) { this(host, ALARMS); }

    public ClockScreen(ScreenView host, int tab) {
        super(host);
        this.tab = tab;
    }

    private Context ctx() { return host.getContext(); }

    @Override public String title() { return I18n.t("clock_title"); }

    @Override public String leftSoftkey() {
        switch (tab) {
            case STOPWATCH: return swRunning ? I18n.t("sw_lap") : swAccum > 0 ? I18n.t("sw_reset") : null;
            default: return I18n.t("options");
        }
    }

    @Override public String centerSoftkey() {
        switch (tab) {
            case ALARMS: return alarms.isEmpty() ? null : I18n.t("alarm_edit");
            case STOPWATCH: return swRunning ? I18n.t("sw_stop") : I18n.t("sw_start");
            default: return Alarms.timerEnd(ctx()) > 0 ? I18n.t("timer_pause") : I18n.t("sw_start");
        }
    }

    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onShow() { reload(); }
    @Override public void onResume() { reload(); }

    private void reload() {
        alarms = Alarms.all(ctx());
        if (selected >= alarms.size()) selected = Math.max(0, alarms.size() - 1);
        host.invalidate();
    }

    static long swElapsed() { return swAccum + (swRunning ? SystemClock.elapsedRealtime() - swStart : 0); }

    static long timerDuration(Context c) { return c.getSharedPreferences("candybar", Context.MODE_PRIVATE).getLong("timer_dur", 5 * 60000); }

    /** Remaining timer time (ms): running, paused, or the full duration when idle. */
    long timerRemaining() {
        long end = Alarms.timerEnd(ctx());
        if (end > 0) return Math.max(0, end - System.currentTimeMillis());
        return timerPaused >= 0 ? timerPaused : timerDuration(ctx());
    }

    @Override
    public void draw(Canvas c, Rect content) {
        Rect full = new Rect(0, 0, c.getWidth(), c.getHeight());
        Rect body = draw.drawTabs(host.shell(), c, full, content, tab);
        switch (tab) {
            case ALARMS: {
                int rows = ClockDraw.alarmRows(body);
                if (selected < first) first = selected;
                if (selected >= first + rows) first = selected - rows + 1;
                draw.drawAlarms(host.shell(), c, body, alarms, selected, first);
                break;
            }
            case STOPWATCH:
                draw.drawStopwatch(host.shell(), c, body, swElapsed(), laps);
                if (swRunning) host.postInvalidateDelayed(100);
                break;
            default:
                long end = Alarms.timerEnd(ctx());
                draw.drawTimer(host.shell(), c, body, timerRemaining(), timerDuration(ctx()), end > 0);
                if (end > 0) host.postInvalidateDelayed(250);
        }
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        if (key == Keys.LEFT) { tab = (tab + 2) % 3; return true; }
        if (key == Keys.RIGHT) { tab = (tab + 1) % 3; return true; }
        if (key == Keys.RSK) { host.pop(); return true; }
        switch (tab) {
            case ALARMS: return alarmKey(key);
            case STOPWATCH: return stopwatchKey(key);
            default: return timerKey(key);
        }
    }

    // ---------------------------------------------------------------- alarms

    private boolean alarmKey(int key) {
        int n = alarms.size();
        final Alarms.Alarm cur = n > 0 ? alarms.get(selected) : null;
        switch (key) {
            case Keys.UP: if (n > 0) selected = (selected - 1 + n) % n; return true;
            case Keys.DOWN: if (n > 0) selected = (selected + 1) % n; return true;
            case Keys.SELECT: if (cur != null) host.push(AlarmEditor.page(host, cur.id)); return true;
            case Keys.CLEAR: if (cur != null) confirmDelete(cur); return true;
            case Keys.LSK: {
                List<String> l = new ArrayList<>();
                l.add(I18n.t("alarm_new"));
                if (cur != null) {
                    l.add(cur.enabled ? I18n.t("alarm_turn_off") : I18n.t("alarm_turn_on"));
                    l.add(I18n.t("alarm_edit"));
                    l.add(I18n.t("alarm_delete"));
                }
                final String[] items = l.toArray(new String[0]);
                host.showPopup(new Popup(items, new Popup.OnPick() {
                    @Override public void onPick(int i) {
                        String it = items[i];
                        if (it.equals(I18n.t("alarm_new"))) newAlarm();
                        else if (it.equals(I18n.t("alarm_edit"))) host.push(AlarmEditor.page(host, cur.id));
                        else if (it.equals(I18n.t("alarm_delete"))) confirmDelete(cur);
                        else {
                            cur.enabled = !cur.enabled;
                            Alarms.save(ctx(), cur);
                            if (cur.enabled) host.toast(AlarmEditor.inText(ctx(), cur), 2500);
                            reload();
                        }
                    }
                }));
                return true;
            }
            default: return false;
        }
    }

    private void newAlarm() {
        AlarmEditor.askTime(host, 7, 0, new AlarmEditor.OnTime() {
            @Override public void onTime(int h, int m) {
                Alarms.Alarm a = new Alarms.Alarm();
                a.hour = h;
                a.minute = m;
                a = Alarms.save(ctx(), a);
                host.toast(AlarmEditor.inText(ctx(), a), 2500);
                reload();
                for (int i = 0; i < alarms.size(); i++) if (alarms.get(i).id == a.id) selected = i;
            }
        });
    }

    private void confirmDelete(final Alarms.Alarm a) {
        host.showPopup(new Popup(new String[]{I18n.t("alarm_delete") + ": " + a.time(), I18n.t("cancel")}, new Popup.OnPick() {
            @Override public void onPick(int i) {
                if (i == 0) { Alarms.delete(ctx(), a.id); reload(); }
            }
        }));
    }

    // ---------------------------------------------------------------- stopwatch

    private boolean stopwatchKey(int key) {
        switch (key) {
            case Keys.SELECT:
                if (swRunning) { swAccum = swElapsed(); swRunning = false; }
                else { swStart = SystemClock.elapsedRealtime(); swRunning = true; }
                return true;
            case Keys.LSK:
                if (swRunning) laps.add(0, swElapsed());
                else { swAccum = 0; laps.clear(); }
                return true;
            default: return false;
        }
    }

    // ---------------------------------------------------------------- timer

    private boolean timerKey(int key) {
        final Context c = ctx();
        switch (key) {
            case Keys.SELECT: {
                long end = Alarms.timerEnd(c);
                if (end > 0) {   // pause
                    timerPaused = Math.max(0, end - System.currentTimeMillis());
                    Alarms.setTimerEnd(c, 0);
                } else {
                    long rem = timerPaused >= 0 ? timerPaused : timerDuration(c);
                    timerPaused = -1;
                    Alarms.setTimerEnd(c, System.currentTimeMillis() + rem);
                }
                return true;
            }
            case Keys.LSK:
                host.showPopup(new Popup(new String[]{I18n.t("timer_set"), I18n.t("sw_reset")}, new Popup.OnPick() {
                    @Override public void onPick(int i) {
                        if (i == 1) { Alarms.setTimerEnd(c, 0); timerPaused = -1; host.invalidate(); return; }
                        TextPrompt.show(c, I18n.t("timer_set_hint"), "", TextPrompt.PHONE, I18n.t("ok"), new TextPrompt.OnText() {
                            @Override public void onText(String t) {
                                String d = t.replaceAll("[^0-9]", "");
                                if (d.isEmpty()) return;
                                // "5" = 5 min, "130" = 1:30, "10000" = 1:00:00 (digits read as [h]mmss)
                                long ms;
                                if (d.length() <= 2) ms = Long.parseLong(d) * 60000;
                                else {
                                    long s = Long.parseLong(d.substring(d.length() - 2));
                                    long rest = Long.parseLong(d.substring(0, d.length() - 2));
                                    long m = rest % 100, h = rest / 100;
                                    ms = (h * 3600 + m * 60 + s) * 1000;
                                }
                                if (ms <= 0) return;
                                c.getSharedPreferences("candybar", Context.MODE_PRIVATE).edit().putLong("timer_dur", ms).apply();
                                Alarms.setTimerEnd(c, 0);
                                timerPaused = -1;
                                host.invalidate();
                            }
                        });
                    }
                }));
                return true;
            default: return false;
        }
    }
}

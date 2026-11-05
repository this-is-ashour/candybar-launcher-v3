package com.candybar.launcher;

import android.database.ContentObserver;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;

import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Calendar: month grid (Monday first) with the selected day's events below. Left/right = day, up/down =
 * week, * / # = previous / next month, centre = day agenda, Options = new event / today.
 */
public final class CalendarScreen extends Screen {
    private final CalDraw draw = new CalDraw();
    private long selected = Cal.dayStart(System.currentTimeMillis());
    private long cachedFirst = -1;
    private final Set<Long> busy = new HashSet<>();
    private List<Cal.Ev> monthEvents;
    private ContentObserver observer;

    public CalendarScreen(ScreenView host) { super(host); }

    @Override public String title() {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(selected);
        return CalDraw.monthName(c.get(Calendar.MONTH)) + " " + c.get(Calendar.YEAR);
    }

    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String centerSoftkey() { return I18n.t("open"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onShow() {
        observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override public void onChange(boolean self) {
                cachedFirst = -1;
                host.invalidate();
            }
        };
        host.getContext().getContentResolver().registerContentObserver(CalendarContract.CONTENT_URI, true, observer);
    }

    @Override public void onHide() {
        if (observer != null) host.getContext().getContentResolver().unregisterContentObserver(observer);
    }

    /** Monday on or before the 1st of the selected month. */
    private long gridFirst() {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(selected);
        c.set(Calendar.DAY_OF_MONTH, 1);
        int back = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;   // Mon=0 … Sun=6
        c.add(Calendar.DAY_OF_MONTH, -back);
        return c.getTimeInMillis();
    }

    private void loadMonth(long first) {
        if (first == cachedFirst) return;
        cachedFirst = first;
        long end = Cal.addDays(first, 42);
        monthEvents = Cal.between(host.getContext(), first, end);
        busy.clear();
        for (Cal.Ev e : monthEvents) {
            for (long d = Cal.dayStart(e.begin); d < e.end && d < end; d = Cal.addDays(d, 1)) busy.add(d);
        }
    }

    private List<Cal.Ev> eventsOf(long day) {
        List<Cal.Ev> out = new java.util.ArrayList<>();
        long next = Cal.addDays(day, 1);
        for (Cal.Ev e : monthEvents) if (e.begin < next && e.end > day) out.add(e);
        return out;
    }

    @Override
    public void draw(Canvas c, Rect content) {
        long first = gridFirst();
        loadMonth(first);
        Calendar m = Calendar.getInstance();
        m.setTimeInMillis(selected);
        draw.drawMonth(host.shell(), c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, first, m.get(Calendar.MONTH),
                selected, Cal.dayStart(System.currentTimeMillis()), busy, eventsOf(selected));
    }

    private void moveMonth(int n) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(selected);
        c.add(Calendar.MONTH, n);
        selected = Cal.dayStart(c.getTimeInMillis());
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        switch (key) {
            case Keys.LEFT: selected = Cal.addDays(selected, -1); return true;
            case Keys.RIGHT: selected = Cal.addDays(selected, 1); return true;
            case Keys.UP: selected = Cal.addDays(selected, -7); return true;
            case Keys.DOWN: selected = Cal.addDays(selected, 7); return true;
            case Keys.STAR: moveMonth(-1); return true;
            case Keys.POUND: moveMonth(1); return true;
            case Keys.SELECT: host.push(new CalDayScreen(host, selected)); return true;
            case Keys.LSK:
                host.showPopup(new Popup(new String[]{I18n.t("cal_new"), I18n.t("cal_today")}, new Popup.OnPick() {
                    @Override public void onPick(int i) {
                        if (i == 0) newEvent(host, selected);
                        else selected = Cal.dayStart(System.currentTimeMillis());
                    }
                }));
                return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }

    private static final int[] REMINDERS = {-1, 0, 5, 15, 30, 60, 1440};

    /** Title, then time ("HH:MM" or empty = all day), then reminder; saves to the local calendar. */
    static void newEvent(final ScreenView host, final long day) {
        TextPrompt.show(host.getContext(), I18n.t("cal_new") + " · " + CalDraw.dayTitle(day), "", TextPrompt.MESSAGE, I18n.t("ok"),
                new TextPrompt.OnText() {
                    @Override public void onText(final String title) {
                        if (title.trim().isEmpty()) return;
                        TextPrompt.show(host.getContext(), I18n.t("cal_time_hint"), "", TextPrompt.PHONE, I18n.t("ok"), new TextPrompt.OnText() {
                            @Override public void onText(String t) {
                                final long start;
                                final boolean allDay;
                                String digits = t.replaceAll("[^0-9]", "");
                                if (digits.isEmpty()) {
                                    start = day;
                                    allDay = true;
                                } else {
                                    if (digits.length() <= 2) digits = digits + "00";   // "9" -> 9:00
                                    int hh = Integer.parseInt(digits.substring(0, digits.length() - 2));
                                    int mm = Integer.parseInt(digits.substring(digits.length() - 2));
                                    if (hh > 23 || mm > 59) { host.toast(I18n.t("cal_bad_time")); return; }
                                    start = day + hh * 3600000L + mm * 60000L;
                                    allDay = false;
                                }
                                String[] names = new String[REMINDERS.length];
                                for (int i = 0; i < REMINDERS.length; i++) names[i] = reminderName(REMINDERS[i]);
                                host.showPopup(new Popup(names, new Popup.OnPick() {
                                    @Override public void onPick(int i) {
                                        boolean ok = Cal.add(host.getContext(), title.trim(), start, allDay, REMINDERS[i]);
                                        host.toast(ok ? I18n.t("saved") : I18n.t("save_failed"));
                                    }
                                }).select(allDay ? 0 : 3));
                            }
                        });
                    }
                });
    }

    static String reminderName(int min) {
        if (min < 0) return I18n.t("cal_rem_none");
        if (min == 0) return I18n.t("cal_rem_at");
        if (min < 60) return min + " " + I18n.t("cal_rem_min");
        if (min < 1440) return (min / 60) + " " + I18n.t("cal_rem_hour");
        return (min / 1440) + " " + I18n.t("cal_rem_day");
    }
}

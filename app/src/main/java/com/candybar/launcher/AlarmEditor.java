package com.candybar.launcher;

import android.content.Context;
import android.database.Cursor;
import android.media.RingtoneManager;
import android.net.Uri;

import java.util.ArrayList;
import java.util.List;

/** Alarm edit page (time, repeat, label, sound, vibration, snooze, on/off, delete) on the settings list. */
final class AlarmEditor {
    interface OnTime { void onTime(int h, int m); }

    private AlarmEditor() { }

    /**
     * "HHMM" on the keypad ("730" = 07:30, "7" = 07:00). The current time is pre-filled and selected, so typing
     * replaces it. Longer input counts by its last four digits: typing after the pre-filled value ("0700" + "0730")
     * used to give hour 70007 and was rejected, which looked like the keys weren't taken.
     */
    static void askTime(final ScreenView host, int h, int m, final OnTime cb) {
        TextPrompt.show(host.getContext(), I18n.t("alarm_time_hint"), String.format(java.util.Locale.US, "%02d%02d", h, m),
                TextPrompt.TIME, I18n.t("ok"), new TextPrompt.OnText() {
                    @Override public void onText(String t) {
                        String d = t.replaceAll("[^0-9]", "");
                        if (d.isEmpty()) return;
                        if (d.length() > 4) d = d.substring(d.length() - 4);
                        if (d.length() <= 2) d = d + "00";
                        int hh = Integer.parseInt(d.substring(0, d.length() - 2)), mm = Integer.parseInt(d.substring(d.length() - 2));
                        if (hh > 23 || mm > 59) { host.toast(I18n.t("cal_bad_time")); return; }
                        cb.onTime(hh, mm);
                    }
                });
    }

    /** "Alarm in 7 h 30 min" for the toast after saving. */
    static String inText(Context c, Alarms.Alarm a) {
        long t = Alarms.next(a, System.currentTimeMillis());
        if (t < 0) return I18n.t("alarm_off");
        long min = (t - System.currentTimeMillis() + 59999) / 60000;
        return String.format(I18n.t("alarm_in"), min / 60, min % 60);
    }

    private static final int[] PRESETS = {0, 0x7F, 0x1F, 0x60};

    static SetScreen page(final ScreenView host, final int id) {
        return new SetScreen(host, I18n.t("alarm_title"), new SetScreen.Builder() {
            @Override public List<SetScreen.Item> build(final SetScreen p) {
                final Context c = host.getContext();
                List<SetScreen.Item> l = new ArrayList<>();
                final Alarms.Alarm a = Alarms.get(c, id);
                if (a == null) { host.pop(); return l; }
                l.add(SetScreen.toggle(I18n.t("alarm_enabled"), a.enabled ? inText(c, a) : I18n.t("off"), a.enabled, new SetScreen.Toggle() {
                    @Override public void set(boolean on) { a.enabled = on; Alarms.save(c, a); }
                }));
                l.add(SetScreen.action(I18n.t("alarm_time"), a.time(), new Runnable() {
                    @Override public void run() {
                        askTime(host, a.hour, a.minute, new OnTime() {
                            @Override public void onTime(int h, int m) {
                                a.hour = h;
                                a.minute = m;
                                a.enabled = true;
                                Alarms.save(c, a);
                                host.toast(inText(c, a), 2500);
                                p.refresh();
                            }
                        });
                    }
                }));
                String[] presets = {I18n.t("alarm_once"), I18n.t("alarm_daily"), I18n.t("alarm_weekdays"), I18n.t("alarm_weekend"),
                        I18n.t("alarm_custom")};
                int cur = 4;
                for (int i = 0; i < PRESETS.length; i++) if (PRESETS[i] == a.days) cur = i;
                SetScreen.Item rep = SetScreen.choice(I18n.t("alarm_repeat"), presets, cur, new SetScreen.Choice() {
                    @Override public void pick(int i) {
                        if (i < PRESETS.length) { a.days = PRESETS[i]; Alarms.save(c, a); }
                        else host.push(daysPage(host, id));
                    }
                });
                rep.value = Alarms.daysText(a.days);
                l.add(rep);
                l.add(SetScreen.action(I18n.t("alarm_label"), a.label.isEmpty() ? I18n.t("set_none") : a.label, new Runnable() {
                    @Override public void run() {
                        TextPrompt.show(c, I18n.t("alarm_label"), a.label, TextPrompt.TEXT, I18n.t("ok"), new TextPrompt.OnText() {
                            @Override public void onText(String t) { a.label = t.trim(); Alarms.save(c, a); p.refresh(); }
                        });
                    }
                }));
                l.add(SetScreen.action(I18n.t("alarm_sound"), toneName(c, a.tone), new Runnable() {
                    @Override public void run() { pickTone(host, p, a); }
                }));
                l.add(SetScreen.toggle(I18n.t("set_vibrate"), null, a.vibrate, new SetScreen.Toggle() {
                    @Override public void set(boolean on) { a.vibrate = on; Alarms.save(c, a); }
                }));
                final int[] sn = {5, 10, 15, 20, 30};
                String[] snNames = new String[sn.length];
                int snCur = 0;
                for (int i = 0; i < sn.length; i++) {
                    snNames[i] = sn[i] + " " + I18n.t("set_min");
                    if (sn[i] == a.snooze) snCur = i;
                }
                l.add(SetScreen.choice(I18n.t("alarm_snooze_len"), snNames, snCur, new SetScreen.Choice() {
                    @Override public void pick(int i) { a.snooze = sn[i]; Alarms.save(c, a); }
                }));
                l.add(SetScreen.action(I18n.t("alarm_delete"), null, new Runnable() {
                    @Override public void run() { Alarms.delete(c, a.id); host.pop(); }
                }));
                return l;
            }
        });
    }

    /** Custom repeat: one toggle per weekday (Monday first). */
    private static SetScreen daysPage(final ScreenView host, final int id) {
        return new SetScreen(host, I18n.t("alarm_repeat"), new SetScreen.Builder() {
            @Override public List<SetScreen.Item> build(SetScreen p) {
                final Context c = host.getContext();
                List<SetScreen.Item> l = new ArrayList<>();
                final Alarms.Alarm a = Alarms.get(c, id);
                if (a == null) return l;
                for (int i = 0; i < 7; i++) {
                    final int bit = 1 << i;
                    l.add(SetScreen.toggle(I18n.dayLong((i + 1) % 7 + 1), null, (a.days & bit) != 0, new SetScreen.Toggle() {
                        @Override public void set(boolean on) {
                            a.days = on ? a.days | bit : a.days & ~bit;
                            Alarms.save(c, a);
                        }
                    }));
                }
                return l;
            }
        });
    }

    static String toneName(Context c, String tone) {
        Uri u = tone != null ? Uri.parse(tone) : RingtoneManager.getActualDefaultRingtoneUri(c, RingtoneManager.TYPE_ALARM);
        if (u == null) return I18n.t("set_none");
        android.media.Ringtone r = RingtoneManager.getRingtone(c, u);
        return (tone == null ? I18n.t("alarm_default") + ": " : "") + (r == null ? "?" : r.getTitle(c));
    }

    private static void pickTone(final ScreenView host, final SetScreen p, final Alarms.Alarm a) {
        final Context c = host.getContext();
        RingtoneManager rm = new RingtoneManager(c);
        rm.setType(RingtoneManager.TYPE_ALARM);
        Cursor cur = rm.getCursor();
        final List<String> names = new ArrayList<>();
        final List<String> uris = new ArrayList<>();
        names.add(I18n.t("alarm_default"));
        uris.add(null);
        while (cur != null && cur.moveToNext()) {
            names.add(cur.getString(RingtoneManager.TITLE_COLUMN_INDEX));
            uris.add(rm.getRingtoneUri(cur.getPosition()).toString());
        }
        host.showPopup(new Popup(names.toArray(new String[0]), new Popup.OnPick() {
            @Override public void onPick(int i) {
                a.tone = uris.get(i);
                Alarms.save(c, a);
                Uri u = a.tone != null ? Uri.parse(a.tone) : RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
                final android.media.Ringtone r = u == null ? null : RingtoneManager.getRingtone(c, u);
                if (r != null) {
                    r.setStreamType(android.media.AudioManager.STREAM_ALARM);
                    r.play();
                    host.postDelayed(new Runnable() { @Override public void run() { r.stop(); } }, 2500);
                }
                p.refresh();
            }
        }));
    }
}

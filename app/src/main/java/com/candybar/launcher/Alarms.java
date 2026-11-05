package com.candybar.launcher;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Our own alarm clock: alarms (JSON in prefs), snooze and the countdown timer, all driven by one exact
 * AlarmManager wake-up for whichever comes first. Rescheduled on boot / time change / package update.
 */
public final class Alarms {
    public static final class Alarm {
        public int id, hour, minute;
        /** bit 0 = Monday … bit 6 = Sunday; 0 = once. */
        public int days;
        public boolean enabled = true, vibrate = true;
        public String label = "", tone;   // tone: ringtone URI, null = default alarm sound
        public int snooze = 5;

        JSONObject json() throws Exception {
            return new JSONObject().put("id", id).put("h", hour).put("m", minute).put("d", days).put("on", enabled)
                    .put("vib", vibrate).put("label", label).put("tone", tone == null ? "" : tone).put("snooze", snooze);
        }

        static Alarm from(JSONObject o) {
            Alarm a = new Alarm();
            a.id = o.optInt("id");
            a.hour = o.optInt("h");
            a.minute = o.optInt("m");
            a.days = o.optInt("d");
            a.enabled = o.optBoolean("on", true);
            a.vibrate = o.optBoolean("vib", true);
            a.label = o.optString("label", "");
            String t = o.optString("tone", "");
            a.tone = t.isEmpty() ? null : t;
            a.snooze = o.optInt("snooze", 5);
            return a;
        }

        public String time() { return String.format(Locale.US, "%02d:%02d", hour, minute); }
    }

    static final String KIND_ALARM = "alarm", KIND_TIMER = "timer";
    private static final String ACTION_FIRE = "com.candybar.launcher.ALARM_FIRE";

    private Alarms() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("candybar", Context.MODE_PRIVATE); }

    // ---------------------------------------------------------------- storage

    public static List<Alarm> all(Context c) {
        List<Alarm> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("alarms_json", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(Alarm.from(a.getJSONObject(i)));
        } catch (Exception ignored) { }
        java.util.Collections.sort(out, new java.util.Comparator<Alarm>() {
            @Override public int compare(Alarm x, Alarm y) { return (x.hour * 60 + x.minute) - (y.hour * 60 + y.minute); }
        });
        return out;
    }

    public static Alarm get(Context c, int id) {
        for (Alarm a : all(c)) if (a.id == id) return a;
        return null;
    }

    private static void saveAll(Context c, List<Alarm> list) {
        JSONArray a = new JSONArray();
        try {
            for (Alarm x : list) a.put(x.json());
        } catch (Exception ignored) { }
        prefs(c).edit().putString("alarms_json", a.toString()).commit();
        schedule(c);
    }

    /** Insert or replace by id (id 0 = new). */
    public static Alarm save(Context c, Alarm alarm) {
        List<Alarm> l = all(c);
        if (alarm.id == 0) {
            int max = 0;
            for (Alarm x : l) max = Math.max(max, x.id);
            alarm.id = max + 1;
        }
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id == alarm.id) l.remove(i);
        l.add(alarm);
        if (prefs(c).getInt("snooze_id", 0) == alarm.id && !alarm.enabled) clearSnooze(c);
        saveAll(c, l);
        return alarm;
    }

    public static void delete(Context c, int id) {
        List<Alarm> l = all(c);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id == id) l.remove(i);
        if (prefs(c).getInt("snooze_id", 0) == id) clearSnooze(c);
        saveAll(c, l);
    }

    // ---------------------------------------------------------------- next fire time

    /** Next time (RTC ms) this alarm rings after {@code now}, or -1 when disabled. */
    public static long next(Alarm a, long now) {
        if (!a.enabled) return -1;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, a.hour);
        c.set(Calendar.MINUTE, a.minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        for (int i = 0; i < 8; i++) {
            if (c.getTimeInMillis() > now) {
                int dow = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;   // Monday = 0
                if (a.days == 0 || (a.days & (1 << dow)) != 0) return c.getTimeInMillis();
            }
            c.add(Calendar.DAY_OF_MONTH, 1);
        }
        return -1;
    }

    /** The earliest upcoming alarm (not timer/snooze) and its time, or null. */
    public static Object[] upcoming(Context c) {
        long now = System.currentTimeMillis(), best = Long.MAX_VALUE;
        Alarm ba = null;
        for (Alarm a : all(c)) {
            long t = next(a, now);
            if (t > 0 && t < best) { best = t; ba = a; }
        }
        long snooze = prefs(c).getLong("snooze_at", 0);
        if (snooze > now && snooze < best) { best = snooze; ba = get(c, prefs(c).getInt("snooze_id", 0)); }
        return ba == null ? null : new Object[]{ba, best};
    }

    // ---------------------------------------------------------------- snooze & timer state

    static void snooze(Context c, Alarm a) {
        prefs(c).edit().putInt("snooze_id", a.id).putLong("snooze_at", System.currentTimeMillis() + a.snooze * 60000L).commit();
        schedule(c);
    }

    static void clearSnooze(Context c) {
        prefs(c).edit().remove("snooze_id").remove("snooze_at").commit();
    }

    /** Countdown timer end (RTC ms), 0 = not running. */
    static long timerEnd(Context c) { return prefs(c).getLong("timer_end", 0); }

    static void setTimerEnd(Context c, long end) {
        prefs(c).edit().putLong("timer_end", end).commit();
        schedule(c);
    }

    // ---------------------------------------------------------------- scheduling

    /** One exact wake-up for the first of: alarms, snooze, timer. Also publishes the next alarm for the system. */
    public static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent cancel = PendingIntent.getBroadcast(c, 0, new Intent(c, Receiver.class).setAction(ACTION_FIRE),
                PendingIntent.FLAG_UPDATE_CURRENT);
        am.cancel(cancel);
        long now = System.currentTimeMillis(), best = Long.MAX_VALUE;
        String kind = null;
        int id = 0;
        for (Alarm a : all(c)) {
            long t = next(a, now);
            if (t > 0 && t < best) { best = t; kind = KIND_ALARM; id = a.id; }
        }
        long snooze = prefs(c).getLong("snooze_at", 0);
        if (snooze > now && snooze < best) { best = snooze; kind = KIND_ALARM; id = prefs(c).getInt("snooze_id", 0); }
        long timer = timerEnd(c);
        if (timer > now && timer < best) { best = timer; kind = KIND_TIMER; id = 0; }
        Object[] up = upcoming(c);
        try {
            Settings.System.putString(c.getContentResolver(), Settings.System.NEXT_ALARM_FORMATTED,
                    up == null ? "" : I18n.day(dow((Long) up[1])) + " " + MsgDraw.clock((Long) up[1]));
        } catch (Exception ignored) { }
        if (kind == null) return;
        Intent fire = new Intent(c, Receiver.class).setAction(ACTION_FIRE).putExtra("kind", kind).putExtra("id", id)
                .putExtra("at", best);
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, fire, PendingIntent.FLAG_UPDATE_CURRENT);
        am.setExact(AlarmManager.RTC_WAKEUP, best, pi);
        Log.i("CANDYBAR", "next " + kind + " " + id + " at " + new java.util.Date(best));
    }

    private static int dow(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        return c.get(Calendar.DAY_OF_WEEK);
    }

    /** "Pzt-Cum" / "Her gün" / "Hafta sonu" / "Bir kez" / "Pzt, Çar". */
    public static String daysText(int days) {
        if (days == 0) return I18n.t("alarm_once");
        if (days == 0x7F) return I18n.t("alarm_daily");
        if (days == 0x1F) return I18n.t("alarm_weekdays");
        if (days == 0x60) return I18n.t("alarm_weekend");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if ((days & (1 << i)) == 0) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(I18n.day((i + 1) % 7 + 1));
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- firing

    private static PowerManager.WakeLock ringLock;

    /** Holds the CPU from the AlarmManager broadcast until the ringing screen is up. */
    static synchronized void releaseRingLock() {
        if (ringLock != null && ringLock.isHeld()) ringLock.release();
    }

    public static final class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            String action = i.getAction();
            if (!ACTION_FIRE.equals(action)) {   // boot, time / time zone change, update
                schedule(c);
                return;
            }
            synchronized (Alarms.class) {
                if (ringLock == null) {
                    ringLock = ((PowerManager) c.getSystemService(Context.POWER_SERVICE))
                            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "candybar_alarm");
                    ringLock.setReferenceCounted(false);
                }
                ringLock.acquire(30000);
            }
            String kind = i.getStringExtra("kind");
            int id = i.getIntExtra("id", 0);
            if (KIND_TIMER.equals(kind)) {
                prefs(c).edit().remove("timer_end").commit();
            } else {
                if (prefs(c).getInt("snooze_id", -1) == id) clearSnooze(c);
                Alarm a = get(c, id);
                if (a == null) { schedule(c); releaseRingLock(); return; }
                if (a.days == 0) {   // one-shot: switch off after ringing
                    a.enabled = false;
                    save(c, a);
                }
            }
            schedule(c);
            c.startActivity(new Intent(c, AlarmActivity.class).putExtra("kind", kind).putExtra("id", id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION));
        }
    }
}

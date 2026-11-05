package com.candybar.launcher;

import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.provider.ContactsContract;
import android.util.Log;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.TimeZone;

/**
 * Calendar data: event instances from the calendar provider (recurring events expanded by the provider)
 * plus contact birthdays. New events go to the phone's local calendar. Reminders are delivered by the
 * provider/stock Calendar's alarm receiver, which stays installed for that.
 */
public final class Cal {
    public static final class Ev {
        public final long id;          // event id, or -1 for a birthday
        public final String title, location;
        public final long begin, end;
        public final boolean allDay, birthday;

        Ev(long id, String title, String location, long begin, long end, boolean allDay, boolean birthday) {
            this.id = id;
            this.title = title == null || title.isEmpty() ? "?" : title;
            this.location = location;
            this.begin = begin;
            this.end = end;
            this.allDay = allDay;
            this.birthday = birthday;
        }
    }

    private Cal() { }

    /** Instances overlapping [from, to), sorted: all-day first, then by start time. Times in local ms. */
    public static List<Ev> between(Context ctx, long from, long to) {
        List<Ev> out = new ArrayList<>();
        Cursor c = null;
        try {
            Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
            ContentUris.appendId(b, from - 86400000L);   // all-day instances are stored in UTC
            ContentUris.appendId(b, to + 86400000L);
            c = ctx.getContentResolver().query(b.build(), new String[]{CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.TITLE, CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY}, null, null, null);
            while (c != null && c.moveToNext()) {
                boolean allDay = c.getInt(5) != 0;
                long begin = c.getLong(3), end = c.getLong(4);
                if (allDay) {   // UTC midnight -> local midnight of the same date
                    begin = utcToLocalDay(begin);
                    end = utcToLocalDay(end);
                }
                if (end <= from || begin >= to) continue;
                out.add(new Ev(c.getLong(0), c.getString(1), c.getString(2), begin, end, allDay, false));
            }
        } catch (Exception e) {
            Log.w("CANDYBAR", "calendar query failed", e);
        } finally {
            if (c != null) c.close();
        }
        out.addAll(birthdays(ctx, from, to));
        Collections.sort(out, new Comparator<Ev>() {
            @Override public int compare(Ev a, Ev b) {
                if (a.allDay != b.allDay) return a.allDay ? -1 : 1;
                return Long.compare(a.begin, b.begin);
            }
        });
        return out;
    }

    private static long utcToLocalDay(long utc) {
        Calendar u = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        u.setTimeInMillis(utc);
        Calendar l = Calendar.getInstance();
        l.clear();
        l.set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH));
        return l.getTimeInMillis();
    }

    /** Contact birthdays ("1990-03-15" or "--03-15") falling in [from, to), as all-day events. */
    static List<Ev> birthdays(Context ctx, long from, long to) {
        List<Ev> out = new ArrayList<>();
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(ContactsContract.Data.CONTENT_URI,
                    new String[]{ContactsContract.Data.DISPLAY_NAME, ContactsContract.CommonDataKinds.Event.START_DATE},
                    ContactsContract.Data.MIMETYPE + " = ? AND " + ContactsContract.CommonDataKinds.Event.TYPE + " = "
                            + ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY,
                    new String[]{ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE}, null);
            Calendar f = Calendar.getInstance();
            f.setTimeInMillis(from);
            Calendar t = Calendar.getInstance();
            t.setTimeInMillis(to);
            while (c != null && c.moveToNext()) {
                String d = c.getString(1);
                if (d == null) continue;
                int month, day, year = -1;
                if (d.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
                    year = Integer.parseInt(d.substring(0, 4));
                    month = Integer.parseInt(d.substring(5, 7));
                    day = Integer.parseInt(d.substring(8, 10));
                } else if (d.matches("--\\d{2}-\\d{2}")) {
                    month = Integer.parseInt(d.substring(2, 4));
                    day = Integer.parseInt(d.substring(5, 7));
                } else continue;
                for (int y = f.get(Calendar.YEAR); y <= t.get(Calendar.YEAR); y++) {
                    Calendar b = Calendar.getInstance();
                    b.clear();
                    b.set(y, month - 1, day);
                    long s = b.getTimeInMillis();
                    if (s >= from && s < to) {
                        String title = c.getString(0) + (year > 0 && y > year ? " (" + (y - year) + ")" : "");
                        out.add(new Ev(-1, title, null, s, s + 86400000L, true, true));
                    }
                }
            }
        } catch (Exception e) {
            Log.w("CANDYBAR", "birthdays failed", e);
        } finally {
            if (c != null) c.close();
        }
        return out;
    }

    /** The phone's local calendar (first writable calendar). */
    private static long calendarId(Context ctx) {
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(CalendarContract.Calendars.CONTENT_URI, new String[]{CalendarContract.Calendars._ID},
                    CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL + " >= " + CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR,
                    null, CalendarContract.Calendars._ID + " ASC");
            if (c != null && c.moveToFirst()) return c.getLong(0);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return -1;
    }

    /**
     * New event. allDay: dayStart is local midnight; otherwise start is the exact time and it lasts an hour.
     * reminderMin < 0 = no reminder.
     */
    public static boolean add(Context ctx, String title, long start, boolean allDay, int reminderMin) {
        long cal = calendarId(ctx);
        if (cal < 0) return false;
        try {
            ContentValues v = new ContentValues();
            v.put(CalendarContract.Events.CALENDAR_ID, cal);
            v.put(CalendarContract.Events.TITLE, title);
            if (allDay) {
                Calendar l = Calendar.getInstance();
                l.setTimeInMillis(start);
                Calendar u = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
                u.clear();
                u.set(l.get(Calendar.YEAR), l.get(Calendar.MONTH), l.get(Calendar.DAY_OF_MONTH));
                v.put(CalendarContract.Events.DTSTART, u.getTimeInMillis());
                v.put(CalendarContract.Events.DTEND, u.getTimeInMillis() + 86400000L);
                v.put(CalendarContract.Events.EVENT_TIMEZONE, "UTC");
                v.put(CalendarContract.Events.ALL_DAY, 1);
            } else {
                v.put(CalendarContract.Events.DTSTART, start);
                v.put(CalendarContract.Events.DTEND, start + 3600000L);
                v.put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().getID());
            }
            v.put(CalendarContract.Events.HAS_ALARM, reminderMin >= 0 ? 1 : 0);
            Uri u = ctx.getContentResolver().insert(CalendarContract.Events.CONTENT_URI, v);
            if (u == null) return false;
            if (reminderMin >= 0) {
                ContentValues r = new ContentValues();
                r.put(CalendarContract.Reminders.EVENT_ID, ContentUris.parseId(u));
                r.put(CalendarContract.Reminders.MINUTES, reminderMin);
                r.put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT);
                ctx.getContentResolver().insert(CalendarContract.Reminders.CONTENT_URI, r);
            }
            return true;
        } catch (Exception e) {
            Log.w("CANDYBAR", "add event failed", e);
            return false;
        }
    }

    public static boolean delete(Context ctx, long eventId) {
        try {
            return ctx.getContentResolver().delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId), null, null) > 0;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean rename(Context ctx, long eventId, String title) {
        try {
            ContentValues v = new ContentValues();
            v.put(CalendarContract.Events.TITLE, title);
            return ctx.getContentResolver().update(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId), v, null, null) > 0;
        } catch (Exception e) {
            return false;
        }
    }

    /** Minutes of the event's reminders (empty when none). */
    public static List<Integer> reminders(Context ctx, long eventId) {
        List<Integer> out = new ArrayList<>();
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(CalendarContract.Reminders.CONTENT_URI, new String[]{CalendarContract.Reminders.MINUTES},
                    CalendarContract.Reminders.EVENT_ID + " = ?", new String[]{String.valueOf(eventId)}, null);
            while (c != null && c.moveToNext()) out.add(c.getInt(0));
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return out;
    }

    // ---------------------------------------------------------------- day helpers

    public static long dayStart(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static long addDays(long dayStart, int n) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(dayStart);
        c.add(Calendar.DAY_OF_MONTH, n);
        return c.getTimeInMillis();
    }
}

package com.candybar.launcher;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.provider.CallLog;
import android.util.Log;

import com.candybar.launcher.contacts.PhoneBook;

import java.util.ArrayList;
import java.util.List;

/** Call log access. This ROM also writes vendor types 21/22/23 (= incoming/outgoing/missed + 20). */
public final class Calls {
    public static final int IN = 1, OUT = 2, MISSED = 3;

    /** One row of the log: consecutive calls with the same number and direction are grouped. */
    public static final class Entry {
        public final String number;
        public String name;
        public final int type;
        public final long date;
        public final long duration;
        public int count = 1;
        public final List<Long> ids = new ArrayList<>();
        public boolean unseenMissed;

        Entry(String number, String name, int type, long date, long duration) {
            this.number = number == null ? "" : number;
            this.name = name;
            this.type = type;
            this.date = date;
            this.duration = duration;
        }

        public String title() { return name != null && !name.isEmpty() ? name : number.isEmpty() ? I18n.t("call_unknown") : number; }
    }

    private Calls() { }

    public static int normType(int t) {
        if (t > 20) t -= 20;
        return t == 1 || t == 2 || t == 3 ? t : t == 5 ? MISSED : IN;   // 5 = rejected on later Androids
    }

    public static List<Entry> log(Context ctx, int limit) {
        if (Demo.on) return Demo.calls();
        List<Entry> out = new ArrayList<>();
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(CallLog.Calls.CONTENT_URI, new String[]{CallLog.Calls._ID, CallLog.Calls.NUMBER,
                    CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION, CallLog.Calls.NEW},
                    null, null, CallLog.Calls.DATE + " DESC");
            Entry last = null;
            while (c != null && c.moveToNext() && out.size() < limit) {
                int type = normType(c.getInt(3));
                String number = c.getString(1);
                if (last != null && last.type == type && PhoneBook.sameNumber(last.number, number)
                        && sameDay(last.date, c.getLong(4))) {
                    last.count++;
                    last.ids.add(c.getLong(0));
                    if (type == MISSED && c.getInt(6) == 1) last.unseenMissed = true;
                    continue;
                }
                last = new Entry(number, c.getString(2), type, c.getLong(4), c.getLong(5));
                last.ids.add(c.getLong(0));
                last.unseenMissed = type == MISSED && c.getInt(6) == 1;
                out.add(last);
            }
        } catch (Exception e) {
            Log.w("CANDYBAR", "call log failed", e);
        } finally {
            if (c != null) c.close();
        }
        for (Entry e : out) {
            String n = Sms.contactName(ctx, e.number);   // fresher than the cached name
            if (n != null) e.name = n;
        }
        return out;
    }

    private static boolean sameDay(long a, long b) { return Cal.dayStart(a) == Cal.dayStart(b); }

    /** Missed calls have been looked at: clear the "new" flag (also clears the missed-call notification). */
    public static void markSeen(Context ctx) {
        try {
            ContentValues v = new ContentValues();
            v.put(CallLog.Calls.NEW, 0);
            ctx.getContentResolver().update(CallLog.Calls.CONTENT_URI, v, CallLog.Calls.NEW + " = 1", null);
        } catch (Exception e) {
            Log.w("CANDYBAR", "mark calls seen failed", e);
        }
    }

    public static int unseenMissed(Context ctx) {
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(CallLog.Calls.CONTENT_URI, new String[]{CallLog.Calls.TYPE},
                    CallLog.Calls.NEW + " = 1", null, null);
            int n = 0;
            while (c != null && c.moveToNext()) if (normType(c.getInt(0)) == MISSED) n++;
            return n;
        } catch (Exception e) {
            return 0;
        } finally {
            if (c != null) c.close();
        }
    }

    public static void delete(Context ctx, Entry e) {
        try {
            StringBuilder in = new StringBuilder();
            for (long id : e.ids) in.append(in.length() > 0 ? "," : "").append(id);
            ctx.getContentResolver().delete(CallLog.Calls.CONTENT_URI, CallLog.Calls._ID + " IN (" + in + ")", null);
        } catch (Exception ex) {
            Log.w("CANDYBAR", "delete call failed", ex);
        }
    }

    public static void clear(Context ctx) {
        try {
            ctx.getContentResolver().delete(CallLog.Calls.CONTENT_URI, null, null);
        } catch (Exception e) {
            Log.w("CANDYBAR", "clear log failed", e);
        }
    }
}

package com.candybar.launcher;

import android.app.PendingIntent;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;
import android.telephony.PhoneNumberUtils;
import android.telephony.SmsManager;
import android.util.Log;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SMS data straight from the telephony provider. The stock Messaging app stays the default SMS app
 * (it stores incoming messages); we read, send (KitKat stores messages sent by non-default apps itself)
 * and, with the WRITE_SMS app-op granted, mark read / delete.
 */
public final class Sms {
    public static final Uri SMS = Uri.parse("content://sms");
    public static final int TYPE_INBOX = 1, TYPE_SENT = 2, TYPE_DRAFT = 3, TYPE_OUTBOX = 4, TYPE_FAILED = 5, TYPE_QUEUED = 6;

    public static final class Thread {
        public final long id;
        public final String address;
        public String name;
        public String snippet;
        public long date;
        public int unread, count;
        public boolean lastOutgoing;

        Thread(long id, String address) { this.id = id; this.address = address; }

        public String title() { return name != null ? name : address; }
    }

    public static final class Message {
        public final long id;
        public final String body;
        public final long date;
        public final int type;
        public final boolean read;
        /** MMS: {@link #id} is the pdu id; images are part ids (content://mms/part/ID). */
        public final boolean mms;
        public final List<Long> images = new ArrayList<>();

        Message(long id, String body, long date, int type, boolean read) {
            this(id, body, date, type, read, false);
        }

        Message(long id, String body, long date, int type, boolean read, boolean mms) {
            this.id = id;
            this.body = body == null ? "" : body;
            this.date = date;
            this.type = type;
            this.read = read;
            this.mms = mms;
        }

        /** Unique across SMS and MMS (their _id spaces overlap). */
        public long key() { return mms ? -id : id; }

        public boolean outgoing() { return type != TYPE_INBOX; }
        public boolean pending() { return type == TYPE_OUTBOX || type == TYPE_QUEUED; }
        public boolean failed() { return type == TYPE_FAILED; }
    }

    private Sms() { }

    // ---------------------------------------------------------------- reading

    /** Conversations, newest first. One pass over the sms table; fine for a few thousand messages. */
    public static List<Thread> threads(Context ctx) {
        if (Demo.on) return Demo.threads();
        Map<Long, Thread> map = new LinkedHashMap<>();
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(SMS, new String[]{"thread_id", "address", "body", "date", "type", "read"},
                    "type != " + TYPE_DRAFT, null, "date DESC");
            while (c != null && c.moveToNext()) {
                long tid = c.getLong(0);
                Thread t = map.get(tid);
                if (t == null) {
                    t = new Thread(tid, c.getString(1) == null ? "" : c.getString(1));
                    t.snippet = c.getString(2);
                    t.date = c.getLong(3);
                    t.lastOutgoing = c.getInt(4) != TYPE_INBOX;
                    map.put(tid, t);
                }
                t.count++;
                if (c.getInt(4) == TYPE_INBOX && c.getInt(5) == 0) t.unread++;
            }
        } catch (Exception e) {
            Log.w("CANDYBAR", "sms threads failed", e);
        } finally {
            if (c != null) c.close();
        }
        addMmsToThreads(ctx, map);
        List<Thread> out = new ArrayList<>(map.values());
        java.util.Collections.sort(out, new java.util.Comparator<Thread>() {
            @Override public int compare(Thread a, Thread b) { return Long.compare(b.date, a.date); }
        });
        for (Thread t : out) t.name = contactName(ctx, t.address);
        return out;
    }

    // ---------------------------------------------------------------- MMS (read-only: text + images)

    public static final Uri MMS = Uri.parse("content://mms");
    private static final int MMS_INBOX = 1;

    private static void addMmsToThreads(Context ctx, Map<Long, Thread> map) {
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(MMS, new String[]{"_id", "thread_id", "date", "msg_box", "read"},
                    "msg_box != 3", null, "date DESC");
            while (c != null && c.moveToNext()) {
                long id = c.getLong(0), tid = c.getLong(1), date = c.getLong(2) * 1000L;
                boolean in = c.getInt(3) == MMS_INBOX;
                Thread t = map.get(tid);
                if (t == null) {
                    t = new Thread(tid, mmsAddress(ctx, id, in));
                    map.put(tid, t);
                }
                if (date > t.date) {
                    t.date = date;
                    String text = mmsText(ctx, id);
                    t.snippet = (text.isEmpty() ? "" : text + " ") + "[" + I18n.t("msg_mms") + "]";
                    t.lastOutgoing = !in;
                }
                t.count++;
                if (in && c.getInt(4) == 0) t.unread++;
            }
        } catch (Exception e) {
            Log.w("CANDYBAR", "mms threads failed", e);
        } finally {
            if (c != null) c.close();
        }
    }

    /** Sender (incoming) or recipient (sent) of an MMS. */
    private static String mmsAddress(Context ctx, long id, boolean incoming) {
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(Uri.parse("content://mms/" + id + "/addr"), new String[]{"address"},
                    "type = " + (incoming ? 137 : 151), null, null);
            while (c != null && c.moveToNext()) {
                String a = c.getString(0);
                if (a != null && !a.contains("insert-address-token")) return a;
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return "";
    }

    private static String mmsText(Context ctx, long id) {
        StringBuilder sb = new StringBuilder();
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(Uri.parse("content://mms/part"), new String[]{"text"},
                    "mid = ? AND ct = 'text/plain'", new String[]{String.valueOf(id)}, null);
            while (c != null && c.moveToNext()) {
                if (c.getString(0) == null) continue;
                if (sb.length() > 0) sb.append('\n');
                sb.append(c.getString(0));
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return sb.toString();
    }

    private static void addMmsMessages(Context ctx, long threadId, List<Message> out) {
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(MMS, new String[]{"_id", "date", "msg_box", "read"},
                    "thread_id = ? AND msg_box != 3", new String[]{String.valueOf(threadId)}, null);
            while (c != null && c.moveToNext()) {
                long id = c.getLong(0);
                int box = c.getInt(2);
                int type = box == MMS_INBOX ? TYPE_INBOX : box == 4 ? TYPE_OUTBOX : box == 5 ? TYPE_FAILED : TYPE_SENT;
                Message m = new Message(id, mmsText(ctx, id), c.getLong(1) * 1000L, type, c.getInt(3) != 0, true);
                Cursor p = null;
                try {
                    p = ctx.getContentResolver().query(Uri.parse("content://mms/part"), new String[]{"_id", "ct"},
                            "mid = ?", new String[]{String.valueOf(id)}, null);
                    while (p != null && p.moveToNext()) {
                        String ct = p.getString(1);
                        if (ct != null && ct.startsWith("image/")) m.images.add(p.getLong(0));
                    }
                } finally {
                    if (p != null) p.close();
                }
                out.add(m);
            }
        } catch (Exception e) {
            Log.w("CANDYBAR", "mms messages failed", e);
        } finally {
            if (c != null) c.close();
        }
    }

    /** MMS image part scaled down to at most maxW pixels wide; null on failure. */
    private static final int MMS_MAX_H = 150;

    public static android.graphics.Bitmap mmsImage(Context ctx, long partId, int maxW) {
        Uri u = Uri.parse("content://mms/part/" + partId);
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            java.io.InputStream in = ctx.getContentResolver().openInputStream(u);
            android.graphics.BitmapFactory.decodeStream(in, null, o);
            in.close();
            int sample = 1;
            while (o.outWidth / (sample * 2) >= maxW) sample *= 2;
            o = new android.graphics.BitmapFactory.Options();
            o.inSampleSize = sample;
            in = ctx.getContentResolver().openInputStream(u);
            android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeStream(in, null, o);
            in.close();
            // fit inside maxW x MMS_MAX_H (tall pictures would otherwise fill the whole screen)
            if (b != null && (b.getWidth() > maxW || b.getHeight() > MMS_MAX_H)) {
                float k = Math.min(maxW / (float) b.getWidth(), MMS_MAX_H / (float) b.getHeight());
                b = android.graphics.Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)),
                        Math.max(1, Math.round(b.getHeight() * k)), true);
            }
            return b;
        } catch (Exception e) {
            Log.w("CANDYBAR", "mms image failed", e);
            return null;
        }
    }

    /** Messages of one conversation, oldest first (the view shows the newest at the bottom). */
    public static List<Message> messages(Context ctx, long threadId) {
        List<Message> out = new ArrayList<>();
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(SMS, new String[]{"_id", "body", "date", "type", "read"},
                    "thread_id = ? AND type != " + TYPE_DRAFT, new String[]{String.valueOf(threadId)}, "date ASC");
            while (c != null && c.moveToNext()) {
                out.add(new Message(c.getLong(0), c.getString(1), c.getLong(2), c.getInt(3), c.getInt(4) != 0));
            }
        } catch (Exception e) {
            Log.w("CANDYBAR", "sms messages failed", e);
        } finally {
            if (c != null) c.close();
        }
        addMmsMessages(ctx, threadId, out);
        java.util.Collections.sort(out, new java.util.Comparator<Message>() {
            @Override public int compare(Message a, Message b) { return Long.compare(a.date, b.date); }
        });
        return out;
    }

    /** Thread id for a number (existing conversation), or -1. */
    public static long threadFor(Context ctx, String address) {
        for (Thread t : threads(ctx)) if (PhoneNumberUtils.compare(t.address, address)) return t.id;
        return -1;
    }

    private static final Map<String, String> names = new HashMap<>();

    /** Contact display name for a phone number, cached; null when unknown (or for alphanumeric senders). */
    public static String contactName(Context ctx, String address) {
        if (address == null || address.isEmpty()) return null;
        if (names.containsKey(address)) return names.get(address);
        String name = null;
        Cursor c = null;
        try {
            Uri u = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address));
            c = ctx.getContentResolver().query(u, new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst()) name = c.getString(0);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        names.put(address, name);
        return name;
    }

    public static void clearNameCache() { names.clear(); }

    // ---------------------------------------------------------------- writing (needs the WRITE_SMS app-op)

    public static void markRead(Context ctx, long threadId) {
        try {
            ContentValues v = new ContentValues();
            v.put("read", 1);
            v.put("seen", 1);
            ctx.getContentResolver().update(SMS, v, "thread_id = ? AND read = 0", new String[]{String.valueOf(threadId)});
            ContentValues m = new ContentValues();
            m.put("read", 1);
            ctx.getContentResolver().update(MMS, m, "thread_id = ? AND read = 0", new String[]{String.valueOf(threadId)});
        } catch (Exception e) {
            Log.w("CANDYBAR", "mark read failed", e);
        }
    }

    public static boolean deleteMessage(Context ctx, Message msg) {
        try {
            return ctx.getContentResolver().delete(Uri.withAppendedPath(msg.mms ? MMS : SMS, String.valueOf(msg.id)), null, null) > 0;
        } catch (Exception e) {
            Log.w("CANDYBAR", "delete failed", e);
            return false;
        }
    }

    public static boolean deleteThread(Context ctx, long threadId) {
        try {
            // the conversations URI removes the thread's SMS and MMS together
            return ctx.getContentResolver().delete(Uri.parse("content://mms-sms/conversations/" + threadId), null, null) > 0;
        } catch (Exception e) {
            Log.w("CANDYBAR", "delete thread failed", e);
            return false;
        }
    }

    // ---------------------------------------------------------------- sending

    public static final String ACTION_SENT = "com.candybar.launcher.SMS_SENT";

    /** True when we are the default SMS app (then the system no longer records our sent messages for us). */
    public static boolean isDefault(Context ctx) {
        return ctx.getPackageName().equals(android.provider.Telephony.Sms.getDefaultSmsPackage(ctx));
    }

    /**
     * Send (multipart when long). As default SMS app we record it ourselves: outbox now, then sent/failed
     * from {@link SentReceiver}. Otherwise KitKat writes it for us.
     */
    public static boolean send(Context ctx, String address, String text) {
        Uri row = null;
        try {
            if (isDefault(ctx)) {
                ContentValues v = new ContentValues();
                v.put("address", address);
                v.put("body", text);
                v.put("date", System.currentTimeMillis());
                v.put("read", 1);
                v.put("seen", 1);
                v.put("type", TYPE_OUTBOX);
                row = ctx.getContentResolver().insert(Uri.parse("content://sms/outbox"), v);
            }
            SmsManager sm = SmsManager.getDefault();
            ArrayList<String> parts = sm.divideMessage(text);
            ArrayList<PendingIntent> sent = new ArrayList<>();
            for (int i = 0; i < parts.size(); i++) {
                Intent si = new Intent(ACTION_SENT, row).setClass(ctx, SentReceiver.class)
                        .putExtra("last", i == parts.size() - 1);
                sent.add(PendingIntent.getBroadcast(ctx, (int) (System.currentTimeMillis() & 0xFFFF) * 8 + i, si, 0));
            }
            sm.sendMultipartTextMessage(address, null, parts, sent, null);
            return true;
        } catch (Exception e) {
            Log.w("CANDYBAR", "send failed", e);
            if (row != null) setType(ctx, row, TYPE_FAILED);
            return false;
        }
    }

    static void setType(Context ctx, Uri row, int type) {
        try {
            ContentValues v = new ContentValues();
            v.put("type", type);
            ctx.getContentResolver().update(row, v, null, null);
        } catch (Exception e) {
            Log.w("CANDYBAR", "sms status update failed", e);
        }
    }

    /** Per-part send result: any failure marks the message failed; the last part marks it sent. */
    public static final class SentReceiver extends android.content.BroadcastReceiver {
        @Override public void onReceive(Context ctx, Intent i) {
            Uri row = i.getData();
            if (row == null) return;
            if (getResultCode() != android.app.Activity.RESULT_OK) setType(ctx, row, TYPE_FAILED);
            else if (i.getBooleanExtra("last", true)) setType(ctx, row, TYPE_SENT);
        }
    }

    // ---------------------------------------------------------------- change notifications

    public interface Listener { void onSmsChanged(); }

    private static ContentObserver observer;
    private static final List<Listener> listeners = new ArrayList<>();

    public static void addListener(Context ctx, Listener l) {
        listeners.add(l);
        if (observer == null) {
            observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override public void onChange(boolean self) {
                    for (Listener x : new ArrayList<>(listeners)) x.onSmsChanged();
                }
            };
            ctx.getApplicationContext().getContentResolver().registerContentObserver(SMS, true, observer);
            ctx.getApplicationContext().getContentResolver().registerContentObserver(MMS, true, observer);
        }
    }

    public static void removeListener(Listener l) { listeners.remove(l); }
}

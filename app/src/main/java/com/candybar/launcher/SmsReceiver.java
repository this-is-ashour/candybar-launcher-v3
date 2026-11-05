package com.candybar.launcher;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.net.Uri;
import android.os.IBinder;
import android.os.PowerManager;
import android.provider.Telephony;
import android.telephony.SmsMessage;
import android.util.Log;

/**
 * Default-SMS-app duties (KitKat): only the default app gets SMS_DELIVER / WAP_PUSH_DELIVER and must store
 * incoming messages itself. We store them in the telephony provider and post one "new messages" notification.
 */
public final class SmsReceiver extends BroadcastReceiver {
    /** Debug-build only: inject a fake incoming SMS (`am broadcast` as root with address/body extras). */
    static final String ACTION_TEST = "com.candybar.launcher.TEST_SMS";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        try {
            String action = intent.getAction();
            if (Telephony.Sms.Intents.SMS_DELIVER_ACTION.equals(action)) {
                SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(intent);
                if (parts == null || parts.length == 0 || parts[0] == null) return;
                StringBuilder body = new StringBuilder();
                for (SmsMessage p : parts) if (p != null && p.getMessageBody() != null) body.append(p.getMessageBody());
                SmsMessage first = parts[0];
                store(ctx, first.getDisplayOriginatingAddress(), body.toString(), first.getTimestampMillis(),
                        first.getServiceCenterAddress(), first.getProtocolIdentifier(), first.isReplyPathPresent());
            } else if (ACTION_TEST.equals(action) && (ctx.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                store(ctx, intent.getStringExtra("address"), intent.getStringExtra("body"), System.currentTimeMillis(), null, 0, false);
            }
        } catch (Exception e) {
            Log.e("CANDYBAR", "incoming SMS failed", e);
        }
    }

    static void store(Context ctx, String address, String body, long sent, String sc, int protocol, boolean replyPath) {
        ContentValues v = new ContentValues();
        v.put("address", address);
        v.put("body", body);
        v.put("date", System.currentTimeMillis());
        v.put("date_sent", sent);
        v.put("read", 0);
        v.put("seen", 0);
        v.put("type", Sms.TYPE_INBOX);
        v.put("protocol", protocol);
        v.put("reply_path_present", replyPath ? 1 : 0);
        if (sc != null) v.put("service_center", sc);
        Uri u = ctx.getContentResolver().insert(Uri.parse("content://sms/inbox"), v);
        Log.i("CANDYBAR", "SMS from " + address + " stored as " + u);
        notifyNew(ctx);
    }

    // ---------------------------------------------------------------- notification

    static final String NOTIF_TAG = "candybar_sms";
    static final int NOTIF_ID = 1;

    /** One summary notification: latest sender + text, unread count; sound, vibration, screen on. */
    static void notifyNew(Context ctx) {
        int unread = 0;
        Sms.Thread latest = null;
        for (Sms.Thread t : Sms.threads(ctx)) {
            unread += t.unread;
            if (t.unread > 0 && latest == null) latest = t;
        }
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (unread == 0 || latest == null) {
            nm.cancel(NOTIF_TAG, NOTIF_ID);
            return;
        }
        Intent open = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .setComponent(new ComponentName(ctx, "com.simple.launcher.Launcher"))
                .putExtra(LauncherActivity.EXTRA_OPEN, LauncherActivity.OPEN_MESSAGES)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_UPDATE_CURRENT);
        String title = unread == 1 ? latest.title() : I18n.t("messages") + " (" + unread + ")";
        String text = unread == 1 ? latest.snippet : latest.title() + ": " + latest.snippet;
        Notification n = new Notification.Builder(ctx)
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle(title)
                .setContentText(text)
                .setTicker(latest.title() + ": " + latest.snippet)
                .setNumber(unread)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setDefaults(Notification.DEFAULT_ALL)
                .build();
        nm.notify(NOTIF_TAG, NOTIF_ID, n);
        // a keypad phone lights up for a new message
        PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
        @SuppressWarnings("deprecation")
        PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP
                | PowerManager.ON_AFTER_RELEASE, "candybar_sms");
        wl.acquire(4000);
    }

    static void cancelNotification(Context ctx) {
        ((NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(NOTIF_TAG, NOTIF_ID);
    }

    // ---------------------------------------------------------------- MMS push (download not supported)

    /**
     * WAP_PUSH_DELIVER: an MMS notification. Downloading needs the MMS APN and a PDU stack we don't have,
     * so store a placeholder SMS from the sender so the message isn't silently lost.
     */
    public static final class MmsPush extends BroadcastReceiver {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            try {
                byte[] pdu = intent.getByteArrayExtra("data");
                String from = pdu != null ? mmsFrom(pdu) : null;
                store(ctx, from != null ? from : "MMS", I18n.t("msg_mms_unsupported"), System.currentTimeMillis(), null, 0, false);
            } catch (Exception e) {
                Log.e("CANDYBAR", "MMS push failed", e);
            }
        }

        /** From header (0x89) of an M-Notification.ind: value-length, 0x80 address-present, "addr/TYPE=PLMN\0". */
        static String mmsFrom(byte[] b) {
            for (int i = 0; i + 3 < b.length; i++) {
                if ((b[i] & 0xFF) != 0x89) continue;
                int j = i + 2;
                if ((b[j] & 0xFF) != 0x80) continue;
                int k = ++j;
                while (k < b.length && b[k] != 0) k++;
                String s = new String(b, j, k - j);
                int slash = s.indexOf('/');
                return slash > 0 ? s.substring(0, slash) : s;
            }
            return null;
        }
    }

    // ---------------------------------------------------------------- "respond via message" (incoming call screen)

    public static final class Respond extends Service {
        @Override public IBinder onBind(Intent i) { return null; }

        @Override
        public int onStartCommand(Intent intent, int flags, int startId) {
            try {
                String text = intent.getStringExtra(Intent.EXTRA_TEXT);
                String to = recipient(intent.getData());
                if (to != null && text != null && !text.isEmpty()) Sms.send(this, to, text);
            } catch (Exception e) {
                Log.e("CANDYBAR", "respond via message failed", e);
            }
            stopSelf(startId);
            return START_NOT_STICKY;
        }
    }

    /** "smsto:+90555…" / "sms:…" → number (first recipient). */
    static String recipient(Uri u) {
        if (u == null) return null;
        String s = u.getSchemeSpecificPart();
        if (s == null) return null;
        int q = s.indexOf('?');
        if (q >= 0) s = s.substring(0, q);
        int c = s.indexOf(',');
        if (c >= 0) s = s.substring(0, c);
        s = s.trim();
        return s.isEmpty() ? null : s;
    }
}

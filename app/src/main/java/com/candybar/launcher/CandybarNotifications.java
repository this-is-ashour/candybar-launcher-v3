package com.candybar.launcher;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Notification listener (API 18+): keeps the active notifications so every interface can show and
 * manage them without the Android status bar. Enabled for us via Settings.Secure (we are a system app).
 */
public final class CandybarNotifications extends NotificationListenerService {
    public interface Listener { void onNotificationsChanged(); }

    /** One notification, flattened for drawing. */
    public static final class Item {
        public final String key, pkg, app, title, text, tag;
        public final int id;
        public final long when;
        public final boolean clearable;
        final StatusBarNotification sbn;

        Item(Context ctx, StatusBarNotification s) {
            sbn = s;
            pkg = s.getPackageName();
            tag = s.getTag();
            id = s.getId();
            key = pkg + "|" + tag + "|" + id;
            Notification n = s.getNotification();
            Bundle x = n.extras;
            CharSequence t = x != null ? x.getCharSequence(Notification.EXTRA_TITLE) : null;
            CharSequence b = x != null ? x.getCharSequence(Notification.EXTRA_TEXT) : null;
            if (b == null && x != null) b = x.getCharSequence(Notification.EXTRA_SUB_TEXT);
            if (t == null && n.tickerText != null) t = n.tickerText;
            String label = pkg;
            try {
                PackageManager pm = ctx.getPackageManager();
                label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
            } catch (Exception ignored) { }
            app = label;
            title = t != null ? t.toString() : label;
            text = b != null ? b.toString() : "";
            when = n.when != 0 ? n.when : s.getPostTime();
            clearable = s.isClearable();
        }
    }

    private static CandybarNotifications instance;
    private static volatile List<Item> items = Collections.emptyList();
    private static final List<Listener> listeners = new CopyOnWriteArrayList<>();

    public static void addListener(Listener l) { listeners.add(l); }
    public static void removeListener(Listener l) { listeners.remove(l); }
    public static List<Item> items() { return items; }

    /** 4G calling (VoLTE / "HD") is available: the phone app's permanent ims indicator is posted. */
    public static volatile boolean hdVoice;
    public static boolean connected() { return instance != null; }

    /** Turn ourselves on as a notification listener (needs WRITE_SECURE_SETTINGS, which system apps get). */
    public static void ensureEnabled(Context ctx) {
        String me = new ComponentName(ctx, CandybarNotifications.class).flattenToString();
        try {
            String cur = Settings.Secure.getString(ctx.getContentResolver(), "enabled_notification_listeners");
            if (cur != null && cur.contains(me)) return;
            String v = cur == null || cur.isEmpty() ? me : cur + ":" + me;
            Settings.Secure.putString(ctx.getContentResolver(), "enabled_notification_listeners", v);
        } catch (Exception e) {
            Log.w("CANDYBAR", "cannot enable notification listener", e);
        }
    }

    /**
     * KitKat doesn't rebind a listener after its package is updated. If we are enabled but not connected a few
     * seconds after start, write the setting without us and back to force the system to bind again.
     */
    public static void rebindIfNeeded(final Context ctx) {
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() {
                if (instance != null) return;
                String me = new ComponentName(ctx, CandybarNotifications.class).flattenToString();
                try {
                    String cur = Settings.Secure.getString(ctx.getContentResolver(), "enabled_notification_listeners");
                    String without = cur == null ? "" : cur.replace(me, "").replace("::", ":");
                    if (without.startsWith(":")) without = without.substring(1);
                    if (without.endsWith(":")) without = without.substring(0, without.length() - 1);
                    Settings.Secure.putString(ctx.getContentResolver(), "enabled_notification_listeners", without);
                    Settings.Secure.putString(ctx.getContentResolver(), "enabled_notification_listeners",
                            without.isEmpty() ? me : without + ":" + me);
                    Log.i("CANDYBAR", "notification listener rebound");
                } catch (Exception e) {
                    Log.w("CANDYBAR", "notification listener rebind failed", e);
                }
            }
        }, 5000);
    }

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
    }

    /** The system registers us right after binding; read the existing notifications once that is done. */
    @Override public android.os.IBinder onBind(android.content.Intent i) {
        android.os.IBinder b = super.onBind(i);
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() { refresh(); }
        }, 700);
        return b;
    }

    @Override public void onDestroy() {
        instance = null;
        items = Collections.emptyList();
        fire();
        super.onDestroy();
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn) { refresh(); }
    @Override public void onNotificationRemoved(StatusBarNotification sbn) { refresh(); }

    /**
     * Permanent system indicators that aren't news and can't be dismissed: the phone app's "4G Call / You can make
     * HD calls" (VoLTE available, icon {@code ims_state}) and the system's "Choose input method". Matched by icon
     * name / package, so missed calls and other phone notifications still show.
     */
    static boolean statusIndicator(Context c, StatusBarNotification n) {
        if (!n.isOngoing()) return false;
        String pkg = n.getPackageName();
        if ("android".equals(pkg)) return true;   // input method chooser
        if ("com.android.phone".equals(pkg)) {
            try {
                String icon = c.getPackageManager().getResourcesForApplication(pkg).getResourceEntryName(n.getNotification().icon);
                return icon.startsWith("ims_") || icon.contains("volte");
            } catch (Exception ignored) { }
        }
        return false;
    }

    /** Re-read the active list; also callable before the first post (the binding may not be ready yet). */
    public static void refresh() {
        CandybarNotifications s = instance;
        if (s == null) return;
        List<Item> out = new ArrayList<>();
        boolean hd = false;
        try {
            StatusBarNotification[] all = s.getActiveNotifications();
            if (all != null) for (StatusBarNotification n : all) {
                // our own notifications are internal, except "new messages" (we are the SMS app)
                if (n.getPackageName().equals(s.getPackageName()) && !SmsReceiver.NOTIF_TAG.equals(n.getTag())) continue;
                if (statusIndicator(s, n)) { if ("com.android.phone".equals(n.getPackageName())) hd = true; continue; }
                out.add(new Item(s, n));
            }
        } catch (Exception e) {
            Log.w("CANDYBAR", "getActiveNotifications failed", e);
            return;
        }
        Collections.sort(out, new Comparator<Item>() {
            @Override public int compare(Item a, Item b) { return Long.compare(b.when, a.when); }
        });
        items = out;
        hdVoice = hd;
        fire();
    }

    private static void fire() { for (Listener l : listeners) l.onNotificationsChanged(); }

    /** Fire the notification's own intent, then drop it if the app asked for auto-cancel. */
    public static boolean open(Item it) {
        Notification n = it.sbn.getNotification();
        boolean ok = false;
        if (n.contentIntent != null) {
            try { n.contentIntent.send(); ok = true; } catch (Exception ignored) { }
        }
        if ((n.flags & Notification.FLAG_AUTO_CANCEL) != 0) dismiss(it);
        return ok;
    }

    @SuppressWarnings("deprecation")
    public static void dismiss(Item it) {
        CandybarNotifications s = instance;
        if (s == null || !it.clearable) return;
        try { s.cancelNotification(it.pkg, it.tag, it.id); } catch (Exception ignored) { }
    }

    public static void dismissAll() {
        CandybarNotifications s = instance;
        if (s == null) return;
        try { s.cancelAllNotifications(); } catch (Exception ignored) { }
    }
}

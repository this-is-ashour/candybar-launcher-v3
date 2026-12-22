package com.candybar.launcher;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.Log;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Centre long press: two tabs, switched with left/right. "Quick settings" (default): torch, Wi-Fi, hotspot,
 * mobile data, Bluetooth, sound profile, brightness, airplane mode; centre toggles / cycles.
 * "Open apps": running tasks, newest first and selected, so C closes it at once; "Close all" is the top row
 * (one press up); the left softkey closes the selected app. Centre switches to the app. Closing = removing the task and killing its processes
 * (what KitKat's recents swipe does).
 */
public final class TaskScreen extends Screen {
    private static final int ROW = 34;
    /** Never listed: us, the system UI, the long-press stub. */
    private static final Set<String> HIDDEN = new HashSet<>();
    static {
        HIDDEN.add("com.simple.launcher");
        HIDDEN.add("com.android.systemui");
        HIDDEN.add("com.zmifi.phoneai");
    }

    private static final class Task {
        final int id;
        final String pkg, label;
        final Intent base;
        final Bitmap icon;

        Task(int id, String pkg, String label, Intent base, Bitmap icon) {
            this.id = id;
            this.pkg = pkg;
            this.label = label;
            this.base = base;
            this.icon = icon;
        }
    }

    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rf = new RectF();
    private List<Task> tasks = new ArrayList<>();
    private static final int TAB_H = 24;
    /** 0 = quick settings, 1 = open apps. */
    private int tab = 0, qSel = 0;
    /** 0 = "Close all", 1.. = tasks. */
    private int selected = 1, first = 0;

    public TaskScreen(ScreenView host) { super(host); }

    private ActivityManager am() { return (ActivityManager) host.getContext().getSystemService(Context.ACTIVITY_SERVICE); }

    @Override public String title() { return tab == 0 ? I18n.t("quick_title") : I18n.t("tasks_title"); }
    /** The phone has no C key: the left softkey closes the selected app (one press). */
    @Override public String leftSoftkey() { return tab == 1 && selected > 0 && !tasks.isEmpty() ? I18n.t("tasks_close") : null; }
    @Override public String centerSoftkey() {
        if (tab == 0) return I18n.t("quick_change");
        if (tasks.isEmpty()) return null;
        return selected == 0 ? I18n.t("tasks_close_all_short") : I18n.t("tasks_switch");
    }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onShow() { tab = 0; qSel = 0; reload(); selected = tasks.isEmpty() ? 0 : 1; }
    @Override public void onResume() { reload(); }

    private void reload() {
        tasks = load();
        if (selected > tasks.size()) selected = tasks.size();
        host.invalidate();
    }

    /** Running tasks (newest first) with their base intent from the recents list (J2ME games: which game). */
    @SuppressWarnings("deprecation")
    private List<Task> load() {
        Context ctx = host.getContext();
        ActivityManager am = am();
        Map<Integer, Intent> bases = new HashMap<>();
        try {
            for (ActivityManager.RecentTaskInfo r : am.getRecentTasks(40, ActivityManager.RECENT_IGNORE_UNAVAILABLE)) {
                bases.put(r.persistentId, r.baseIntent);
            }
        } catch (Exception e) {
            Log.w("CANDYBAR", "recents", e);
        }
        Map<String, J2me.Game> games = new HashMap<>();
        for (J2me.Game g : J2me.installed()) games.put(g.dir, g);
        PackageManager pm = ctx.getPackageManager();
        List<Task> out = new ArrayList<>();
        try {
            for (ActivityManager.RunningTaskInfo t : am.getRunningTasks(40)) {
                if (t.baseActivity == null || t.numRunning == 0) continue;
                String pkg = t.baseActivity.getPackageName();
                if (HIDDEN.contains(pkg)) continue;
                Intent base = bases.get(t.id);
                String label = null;
                Bitmap icon = null;
                if (J2me.PKG.equals(pkg) && base != null && base.getData() != null) {   // a Java game
                    J2me.Game g = games.get(new File(base.getData().getPath()).getName());
                    if (g != null) { label = g.label; icon = g.icon; }
                }
                if (label == null) {
                    ComponentName cn = base != null && base.getComponent() != null ? base.getComponent() : t.baseActivity;
                    AppEntry e = entryFor(cn);
                    if (e != null) {
                        label = e.label;
                        icon = host.shell().icon(e);
                    } else {
                        try {
                            label = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
                            Drawable d = pm.getApplicationIcon(pkg);
                            icon = host.shell().icon(new AppEntry(label, null, pkg, d, null));
                        } catch (Exception ex) {
                            label = pkg;
                        }
                    }
                }
                if (icon == null && label != null) {
                    try { icon = host.shell().icon(new AppEntry(label, null, pkg, pm.getApplicationIcon(pkg), null)); } catch (Exception ignored) { }
                }
                out.add(new Task(t.id, pkg, label, base, icon));
            }
        } catch (Exception e) {
            Log.w("CANDYBAR", "running tasks", e);
        }
        return out;
    }

    /** The menu entry for a component (themed icon and our label), by activity, then by package. */
    private AppEntry entryFor(ComponentName cn) {
        AppEntry byPkg = null;
        for (AppEntry e : host.repo().apps()) {
            if (e.component == null) continue;
            if (e.component.equals(cn)) return e;
            if (byPkg == null && e.component.getPackageName().equals(cn.getPackageName())) byPkg = e;
        }
        return byPkg;
    }

    // ---------------------------------------------------------------- actions

    /** Removes the task and kills its processes; falls back to force-stop as root. */
    private void close(Task t) {
        boolean ok = false;
        try {
            Method m = ActivityManager.class.getMethod("removeTask", int.class, int.class);
            ok = (Boolean) m.invoke(am(), t.id, 0x0001 /* REMOVE_TASK_KILL_PROCESS */);
        } catch (Exception e) {
            Log.w("CANDYBAR", "removeTask", e);
        }
        if (!ok) RootFs.run("am force-stop " + t.pkg);
    }

    private void closeOne(int i) {
        Task t = tasks.get(i);
        close(t);
        tasks.remove(i);
        host.toast(I18n.t("tasks_closed") + ": " + t.label);
        if (selected > tasks.size()) selected = tasks.size();
        if (tasks.isEmpty()) selected = 0;
        host.invalidate();
    }

    private void closeAll() {
        if (tasks.isEmpty()) return;
        int n = tasks.size();
        for (Task t : new ArrayList<>(tasks)) close(t);
        tasks.clear();
        host.toast(n + " " + I18n.t("tasks_closed_n"));
        host.pop();
    }

    @SuppressWarnings("deprecation")
    private void switchTo(Task t) {
        host.pop();
        try {
            am().moveTaskToFront(t.id, 0);
        } catch (Exception e) {
            if (t.base != null) host.startSafe(new Intent(t.base));
        }
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        if (key == Keys.LEFT || key == Keys.RIGHT) {
            tab = 1 - tab;
            if (tab == 1) { reload(); selected = tasks.isEmpty() ? 0 : 1; }
            return true;
        }
        if (key == Keys.RSK) { host.pop(); return true; }
        if (tab == 0) {
            int q = quick().size();
            switch (key) {
                case Keys.UP:   // on the first row (Torch): straight to Settings
                    if (qSel == 0) { host.pop(); host.showSettings(); return true; }
                    qSel--;
                    return true;
                case Keys.DOWN: qSel = (qSel + 1) % q; return true;
                case Keys.SELECT:
                    quick().get(qSel).act.run();
                    host.invalidate();
                    host.postInvalidateDelayed(800);    // radios report their new state a moment later
                    host.postInvalidateDelayed(2500);
                    return true;
                default: return false;
            }
        }
        int n = tasks.size() + 1;
        switch (key) {
            case Keys.UP: selected = (selected - 1 + n) % n; return true;
            case Keys.DOWN: selected = (selected + 1) % n; return true;
            case Keys.LSK:
            case Keys.CLEAR:
                if (selected > 0) closeOne(selected - 1);
                return true;
            case Keys.SELECT:
                if (selected == 0) closeAll();
                else switchTo(tasks.get(selected - 1));
                return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void draw(Canvas c, Rect full) {
        Shell sh = host.shell();
        sh.drawListBackground(c, new Rect(0, 0, c.getWidth(), c.getHeight()), full);
        drawTabs(c, sh, full);
        Rect a = new Rect(full.left, full.top + TAB_H + 2, full.right, full.bottom);
        if (tab == 0) drawQuick(c, sh, a);
        else drawApps(c, sh, a);
    }


    /** Two tabs; the active one is a filled pill in the focus colour, arrows hint left/right. */
    private void drawTabs(Canvas c, Shell sh, Rect a) {
        Shell.BubbleStyle st = sh.bubbleStyle();
        String[] names = {I18n.t("quick_title"), I18n.t("tasks_title") + (tasks.isEmpty() ? "" : " (" + tasks.size() + ")")};
        float w = (a.width() - 8) / 2f;
        for (int i = 0; i < 2; i++) {
            float l = a.left + 4 + i * w + 1, r = l + w - 2;
            rf.set(l, a.top + 3, r, a.top + TAB_H);
            boolean on = i == tab;
            if (on) {
                p.setColor(st.focus);
                c.drawRoundRect(rf, 5, 5, p);
            } else {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1f);
                p.setColor(sh.listSubText(false) & 0x70FFFFFF);
                c.drawRoundRect(rf, 5, 5, p);
                p.setStyle(Paint.Style.FILL);
            }
            tp.setTypeface(on ? Fonts.BOLD : Fonts.NORMAL);
            tp.setTextSize(11);
            tp.setColor(on ? Shell.onColor(st.focus) : sh.listSubText(false));
            String n = TextUtils.ellipsize((i == 0 ? "\u25C0 " : "") + names[i] + (i == 1 ? " \u25B6" : ""), tp, w - 6,
                    TextUtils.TruncateAt.END).toString();
            c.drawText(n, (l + r) / 2f - tp.measureText(n) / 2f, a.top + TAB_H - 6, tp);
        }
    }

    // ---------------------------------------------------------------- quick settings

    private static final class Quick {
        final String title, value;
        final boolean on;
        final int level;      // brightness bar 1..5, or -1
        final Runnable act;

        Quick(String title, String value, boolean on, int level, Runnable act) {
            this.title = title;
            this.value = value;
            this.on = on;
            this.level = level;
            this.act = act;
        }
    }

    private static final int[] BRIGHT = {20, 60, 110, 170, 255};

    /** Built fresh for every draw so values follow the radios. */
    private List<Quick> quick() {
        final Context ctx = host.getContext();
        final android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) ctx.getApplicationContext()
                .getSystemService(Context.WIFI_SERVICE);
        final android.content.ContentResolver cr = ctx.getContentResolver();
        final android.media.AudioManager am = (android.media.AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        List<Quick> l = new ArrayList<>();
        final boolean torch = CenterAction.torchOn();
        l.add(new Quick(I18n.t("center_torch"), torch ? I18n.t("on") : I18n.t("off"), torch, -1, new Runnable() {
            @Override public void run() { CenterAction.toggleTorch(ctx); }
        }));
        final boolean wifi = wm.isWifiEnabled(), ap = Hotspot.isEnabled(wm);
        String ws = SetPages.networkSummary(ctx);
        l.add(new Quick("Wi-Fi", wifi ? ws.replace("Wi-Fi: ", "") : I18n.t("off"), wifi, -1, new Runnable() {
            @Override public void run() {
                if (!wifi && Hotspot.isEnabled(wm)) Hotspot.switchTo(ctx, false);
                else wm.setWifiEnabled(!wifi);
            }
        }));
        // interface: Nokia (N95 or S60 Blue, whichever was used last) <-> Sony Ericsson (W810i); Quick settings
        // reopens in the new look
        final String from = host.shell().id();
        final boolean nokia = Shells.S60.equals(from) || Shells.N95.equals(from);
        final android.content.SharedPreferences sp = ctx.getSharedPreferences("candybar", Context.MODE_PRIVATE);
        l.add(new Quick(I18n.t("quick_shell"), Shells.name(host.shell().id()) + " \u00B7 " + host.shell().skinName(host.shell().skin()),
                true, -1, new Runnable() {
            @Override public void run() {
                if (nokia) {
                    sp.edit().putString("quick_nokia", from).apply();
                    host.setShell(Shells.SE);
                    host.setSkin("w810i");
                } else if (Shells.N95.equals(sp.getString("quick_nokia", Shells.S60))) host.setShell(Shells.N95);
                else { host.setShell(Shells.S60); host.setSkin("blue"); }
                TaskScreen t = new TaskScreen(host);
                host.push(t);
                t.qSel = 2;   // stay on this row
            }
        }));
        l.add(new Quick(I18n.t("hotspot"), ap ? I18n.t("on") : I18n.t("off"), ap, -1, new Runnable() {
            @Override public void run() { Hotspot.switchTo(ctx, !ap); }
        }));
        final boolean data = SetPages.mobileData(ctx);
        l.add(new Quick(I18n.t("mobile_data"), data ? I18n.t("on") : I18n.t("off"), data, -1, new Runnable() {
            @Override public void run() { if (!SetPages.setMobileData(ctx, !data)) host.toast(I18n.t("save_failed")); }
        }));
        final android.bluetooth.BluetoothAdapter bt = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
        if (bt != null) {
            final boolean b = bt.isEnabled();
            l.add(new Quick("Bluetooth", b ? I18n.t("on") : I18n.t("off"), b, -1, new Runnable() {
                @Override public void run() { if (b) bt.disable(); else bt.enable(); }
            }));
        }
        final int mode = am.getRingerMode();
        String ms = mode == android.media.AudioManager.RINGER_MODE_SILENT ? I18n.t("set_silent")
                : mode == android.media.AudioManager.RINGER_MODE_VIBRATE ? I18n.t("set_vibrate") : I18n.t("set_normal");
        l.add(new Quick(I18n.t("quick_sound_profile"), ms, mode == android.media.AudioManager.RINGER_MODE_NORMAL, -1, new Runnable() {
            @Override public void run() {   // normal -> vibrate -> silent -> normal
                am.setRingerMode(mode == android.media.AudioManager.RINGER_MODE_NORMAL ? android.media.AudioManager.RINGER_MODE_VIBRATE
                        : mode == android.media.AudioManager.RINGER_MODE_VIBRATE ? android.media.AudioManager.RINGER_MODE_SILENT
                        : android.media.AudioManager.RINGER_MODE_NORMAL);
            }
        }));
        int br = android.provider.Settings.System.getInt(cr, android.provider.Settings.System.SCREEN_BRIGHTNESS, 128);
        int lvl = 0;
        for (int i = 0; i < BRIGHT.length; i++) if (br >= BRIGHT[i] - 10) lvl = i;
        final int next = (lvl + 1) % BRIGHT.length;
        l.add(new Quick(I18n.t("set_brightness"), null, true, lvl + 1, new Runnable() {
            @Override public void run() {
                android.provider.Settings.System.putInt(cr, android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
                android.provider.Settings.System.putInt(cr, android.provider.Settings.System.SCREEN_BRIGHTNESS, BRIGHT[next]);
            }
        }));
        final boolean air = android.provider.Settings.Global.getInt(cr, android.provider.Settings.Global.AIRPLANE_MODE_ON, 0) == 1;
        l.add(new Quick(I18n.t("set_airplane"), air ? I18n.t("on") : I18n.t("off"), air, -1, new Runnable() {
            @Override public void run() {   // KitKat: only system/root may switch it
                final int v = air ? 0 : 1;
                new Thread(new Runnable() {
                    @Override public void run() {
                        RootFs.run("settings put global airplane_mode_on " + v
                                + "; am broadcast -a android.intent.action.AIRPLANE_MODE --ez state " + (v == 1));
                        host.postInvalidate();
                    }
                }).start();
            }
        }));
        return l;
    }

    private void drawQuick(Canvas c, Shell sh, Rect a) {
        Shell.BubbleStyle st = sh.bubbleStyle();
        List<Quick> l = quick();
        if (qSel >= l.size()) qSel = l.size() - 1;
        int row = Math.min(ROW, (a.height() - 14) / l.size());
        for (int i = 0; i < l.size(); i++) {
            Quick q = l.get(i);
            float top = a.top + i * row;
            boolean s = i == qSel;
            if (s) {
                rf.set(a.left + 2, top + 1, a.right - 2, top + row - 1);
                sh.drawListHighlight(c, rf);
            } else if (i > 0) {
                p.setColor(sh.listSubText(false) & 0x30FFFFFF);
                c.drawRect(a.left + 8, top, a.right - 8, top + 1, p);
            }
            float mid = top + row / 2f;
            // state dot
            p.setColor(q.on ? (s ? sh.listText(true) : st.focus) : sh.listSubText(s) & 0x60FFFFFF);
            c.drawCircle(a.left + 13, mid, 4, p);
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(13);
            tp.setColor(sh.listText(s));
            c.drawText(q.title, a.left + 24, mid + 5, tp);
            float titleEnd = a.left + 24 + tp.measureText(q.title);
            if (q.level > 0) {   // brightness bar: 5 segments
                float bw = 8, gap = 3, x0 = a.right - 10 - 5 * bw - 4 * gap;
                for (int k = 0; k < 5; k++) {
                    p.setColor(k < q.level ? (s ? sh.listText(true) : st.focus) : sh.listSubText(s) & 0x50FFFFFF);
                    c.drawRect(x0 + k * (bw + gap), mid - 5, x0 + k * (bw + gap) + bw, mid + 5, p);
                }
            } else if (q.value != null) {
                tp.setTypeface(Fonts.NORMAL);
                tp.setTextSize(12);
                tp.setColor(q.on ? (s ? sh.listText(true) : st.focus) : sh.listSubText(s));
                float tw = a.right - 10 - titleEnd - 12;   // whatever the title leaves
                String v = TextUtils.ellipsize(q.value, tp, tw, TextUtils.TruncateAt.END).toString();
                c.drawText(v, a.right - 10 - tp.measureText(v), mid + 5, tp);
            }
        }
        hint(c, sh, a, I18n.t("quick_hint"));
    }

    private void hint(Canvas c, Shell sh, Rect a, String h) {
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(10);
        tp.setColor(sh.listSubText(false));
        c.drawText(h, a.left + (a.width() - tp.measureText(h)) / 2f, a.bottom - 4, tp);
    }

    // ---------------------------------------------------------------- open apps

    private void drawApps(Canvas c, Shell sh, Rect a) {
        Shell.BubbleStyle st = sh.bubbleStyle();
        // "Close all" row
        boolean sel0 = selected == 0;
        rf.set(a.left + 2, a.top + 1, a.right - 2, a.top + ROW - 1);
        if (sel0) sh.drawListHighlight(c, rf);
        int col0 = tasks.isEmpty() ? sh.listSubText(sel0) : sel0 ? sh.listText(true) : st.focus;
        cross(c, a.left + 19, a.top + ROW / 2f, col0);
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(13);
        tp.setColor(col0);
        c.drawText(I18n.t("tasks_close_all") + (tasks.isEmpty() ? "" : " (" + tasks.size() + ")"), a.left + 38, a.top + 22, tp);
        p.setColor(sh.listSubText(false) & 0x50FFFFFF);
        c.drawRect(a.left + 6, a.top + ROW, a.right - 6, a.top + ROW + 1, p);

        Rect body = new Rect(a.left, a.top + ROW + 2, a.right, a.bottom - 14);
        if (tasks.isEmpty()) {
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(12);
            tp.setColor(sh.listSubText(false));
            String t = I18n.t("tasks_none");
            c.drawText(t, a.left + (a.width() - tp.measureText(t)) / 2f, body.top + body.height() / 2f, tp);
            hint(c, sh, a, I18n.t("tasks_hint"));
            return;
        }
        int rows = Math.max(1, body.height() / ROW);
        int sel = selected - 1;
        if (sel >= 0 && sel < first) first = sel;
        if (sel >= first + rows) first = sel - rows + 1;
        for (int k = 0; k < rows && first + k < tasks.size(); k++) {
            int i = first + k;
            Task t = tasks.get(i);
            float top = body.top + k * ROW;
            boolean s = i == sel;
            if (s) {
                rf.set(a.left + 2, top + 1, a.right - 2, top + ROW - 1);
                sh.drawListHighlight(c, rf);
            } else if (k > 0) {
                p.setColor(sh.listSubText(false) & 0x30FFFFFF);
                c.drawRect(a.left + 8, top, a.right - 8, top + 1, p);
            }
            if (t.icon != null) {
                rf.set(a.left + 7, top + 4, a.left + 33, top + 30);
                c.drawBitmap(t.icon, null, rf, p);
            }
            float x = a.left + 40, right = a.right - (s ? 26 : 8);
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(13);
            tp.setColor(sh.listText(s));
            c.drawText(TextUtils.ellipsize(t.label, tp, right - x, TextUtils.TruncateAt.END).toString(), x, top + 22, tp);
            if (s) cross(c, a.right - 14, top + ROW / 2f, sh.listText(true));   // C closes
        }
        hint(c, sh, a, I18n.t("tasks_hint"));
    }

    private void cross(Canvas c, float cx, float cy, int col) {
        p.setColor(col);
        p.setStrokeWidth(2.2f);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(cx - 5, cy - 5, cx + 5, cy + 5, p);
        c.drawLine(cx - 5, cy + 5, cx + 5, cy - 5, p);
        p.setStrokeCap(Paint.Cap.BUTT);
    }
}

package com.candybar.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Single canvas view that renders the current screen through the active shell (Arayüz). Keys only, no touch. */
public final class ScreenView extends View implements StatusInfo.Listener, CandybarNotifications.Listener {
    private final AppRepo repo;
    private final StatusInfo status;
    private final SharedPreferences prefs;
    private Shell shell;
    private final List<Screen> stack = new ArrayList<>();
    private Popup popup;
    private String toast;
    private boolean keyTest;
    private String lastKey = "";

    private final Runnable clearToast = new Runnable() {
        @Override public void run() { toast = null; invalidate(); }
    };

    public ScreenView(Context ctx) {
        super(ctx);
        setFocusable(true);
        setFocusableInTouchMode(true);
        prefs = ctx.getSharedPreferences("candybar", Context.MODE_PRIVATE);
        Ui.init(ctx);
        // save the first choice too: the camera, browser, note editor, alarm and video player read it from prefs
        if (!prefs.contains("lang")) prefs.edit().putString("lang", I18n.lang()).apply();
        repo = new AppRepo(ctx);
        repo.reload();
        status = new StatusInfo(ctx, this);
        keyLock = new KeyLock(ctx);
        applyShell(prefs.getString("shell", Shells.S60));
    }

    public Shell shell() { return shell; }

    /** Switch interface (Arayüz); restores that interface's last skin and returns to its standby. */
    private void applyShell(String id) {
        shell = Shells.create(getContext(), id);
        TextPrompt.shell = shell;
        shell.setSkin(prefs.getString("skin_" + shell.id(), shell.skinIds()[0]));
        repo.setShellLabels(shell.appLabels());
        repo.reload();
        for (Screen s : stack) s.onHide();
        stack.clear();
        stack.add(Standby.create(this));
        motion.cancel();
        popup = null;
        invalidate();
    }

    public void setShell(String id) {
        prefs.edit().putString("shell", id).apply();
        applyShell(id);
        Tt9Theme.match(id);   // TT9's bar: dark under Maemo, light otherwise
    }

    public void setSkin(String skinId) {
        shell.setSkin(skinId);
        prefs.edit().putString("skin_" + shell.id(), shell.skin()).apply();
        shell.clearIconCache();
        invalidate();
    }
    public AppRepo repo() { return repo; }
    public StatusInfo status() { return status; }

    public void start() {
        status.start();
        Standby.onToday = new Runnable() {
            @Override public void run() { postInvalidate(); }
        };
        CandybarNotifications.addListener(this);
        CandybarNotifications.refresh();
    }

    public void stop() {
        status.stop();
        Standby.onToday = null;
        CandybarNotifications.removeListener(this);
    }

    /** Also called on every minute and when the time or its format was set. */
    @Override public void onStatusChanged() {
        TimeFmt.refresh(getContext());
        postInvalidate();
    }
    @Override public void onNotificationsChanged() { postInvalidate(); }

    public void showNotifications() { push(new NotificationsScreen(this)); }

    /** Standby connection rows / widgets open the matching settings page. */
    public void openWifiSettings() {
        if (status.apOn) showHotspotSettings();
        else startSafe(new Intent(Settings.ACTION_WIFI_SETTINGS));
    }

    public void openMobileSettings() {
        Intent i = new Intent(Settings.ACTION_DATA_ROAMING_SETTINGS);
        try {
            getContext().startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            startSafe(new Intent(Settings.ACTION_WIRELESS_SETTINGS));
        }
    }

    // ---------------------------------------------------------------- navigation

    private Screen top() { return stack.get(stack.size() - 1); }

    /** Theme effects between screens, and since when the popup is up. */
    private final Motion motion = new Motion();
    private long popupAt;

    private final Motion.Scene scene = new Motion.Scene() {
        @Override public void draw(Canvas c) { drawScene(c); }
    };

    /** Keep a picture of the current screen (without popup and toast) for the change that follows. */
    private void effect(int dir) {
        if (keyLock.locked || !isShown()) return;
        Popup p = popup;
        String t = toast;
        popup = null;
        toast = null;
        motion.begin(getContext(), getWidth(), getHeight(), dir, scene);
        popup = p;
        toast = t;
    }

    /** The standby layout or its contents changed in the settings: build it again, under the open settings pages. */
    public void rebuildHome() {
        stack.get(0).onHide();
        stack.set(0, Standby.create(this));
        invalidate();
    }

    public void push(Screen s) {
        effect(1);
        stack.add(s);
        s.onShow();
        invalidate();
    }

    /** The launcher came back to the front (from the note editor, the camera, another app): refresh the top screen. */
    public void activityResumed() {
        TimeFmt.refresh(getContext());
        Standby.forgetToday();
        top().onResume();
        invalidate();
    }

    public void pop() {
        if (stack.size() > 1) {
            effect(-1);
            stack.remove(stack.size() - 1).onHide();
            top().onResume();
        }
        invalidate();
    }

    /** Home / End pressed: back to standby. */
    public void goHome() {
        if (stack.size() > 1) effect(-1);
        while (stack.size() > 1) stack.remove(stack.size() - 1).onHide();
        popup = null;
        invalidate();
    }

    // ---------------------------------------------------------------- keypad lock

    private final KeyLock keyLock;

    public KeyLock keyLock() { return keyLock; }

    /** The activity dims the backlight and shortens the screen timeout while locked. */
    public interface LockListener {
        void onLockChanged(boolean locked);

        /** A key was pressed while locked: the system has just switched the keypad light back on. */
        void onLockedKey();

        /** Standby shown (true) or a screen opened on top of it (false). */
        void onAtHomeChanged(boolean atHome);
    }

    private Boolean atHome;

    private LockListener lockListener;

    public void setLockListener(LockListener l) { lockListener = l; }

    private void lockChanged() { if (lockListener != null) lockListener.onLockChanged(keyLock.locked); }

    public boolean locked() { return keyLock.locked; }

    public void lock() {
        keyLock.locked = true;
        goHome();
        toast(I18n.t("lock_locked"));
        lockChanged();
    }

    public void unlock() {
        boolean was = keyLock.locked;
        keyLock.locked = false;
        toast(I18n.t("lock_unlocked"));
        invalidate();
        if (was) lockChanged();
    }

    /** Long press on * (stock ROM style): locks, or unlocks when locked. */
    public void starLong() {
        if (!keyLock.star()) return;
        if (keyLock.locked) unlock();
        else lock();
    }

    /** @return true when the keypad got locked (the activity then comes to the front). */
    public boolean onScreenOff() {
        boolean l = keyLock.onScreenOff();
        if (l) { popup = null; goHome(); lockChanged(); }
        return l;
    }

    public boolean onScreenOn() {
        boolean l = keyLock.onScreenOn();
        if (l) { popup = null; goHome(); }
        if (keyLock.locked) lockChanged();   // the system restored the backlight on wake: dim again
        return l;
    }

    public Screen topScreen() { return top(); }

    /** A full-screen app draws its own softkeys, so it labels them Select/Cancel while a popup is open. */
    public boolean popupOpen() { return popup != null; }

    public boolean atStandby() { return stack.size() == 1 && popup == null; }

    public void showPopup(Popup p) {
        popup = p;
        popupAt = Motion.on(getContext()) ? android.os.SystemClock.uptimeMillis() : 0;
        invalidate();
    }

    public void toast(String msg) { toast(msg, 1500); }

    public void toast(String msg, long ms) {
        toast = msg;
        removeCallbacks(clearToast);
        postDelayed(clearToast, ms);
        invalidate();
    }

    /** A Java game was installed or removed (J2ME Loader) since the menu was built. */
    public void reloadAppsIfGamesChanged() {
        if (J2me.available(getContext()) && J2me.stamp() != repo.gamesStamp) reloadApps();
    }

    public void reloadApps() {
        repo.reload();
        shell.clearIconCache();
        invalidate();
    }

    // ---------------------------------------------------------------- launching

    public static final String STOCK_SMS = "com.android.mms", STOCK_CONTACTS = "com.android.contacts",
            STOCK_CALENDAR = "com.android.calendar", STOCK_DIALER = "com.android.dialer",
            STOCK_FILES = "com.android.qrdfileexplorer", STOCK_SETTINGS = "com.android.settings";

    public void openCallLog() { push(new CallLogScreen(this)); }

    /** Music: straight to "now playing" when something is loaded, else the library. */
    public void openMusic() {
        push(MusicScreen.root(this));
        if (MusicService.current() != null) push(new NowPlayingScreen(this));
    }

    /** Closes all file-manager levels on top and opens another one (volume switch). */
    public void replaceFiles(FilesScreen s) {
        while (stack.size() > 1 && top() instanceof FilesScreen) stack.remove(stack.size() - 1).onHide();
        push(s);
    }

    public void openDialer(String initial) { push(new DialScreen(this, initial)); }

    public void openContacts() { push(new ContactsScreen(this)); }

    public void launch(AppEntry e) {
        if (STOCK_SMS.equals(e.packageName()) || AppRepo.ACTION_MESSAGES.equals(e.action)) { openMessages(); return; }
        if (STOCK_CONTACTS.equals(e.packageName())) { openContacts(); return; }   // our own Contacts
        if (AppRepo.ACTION_BROWSER.equals(e.action)) {
            startSafe(new Intent(getContext(), BrowserActivity.class));
            return;
        }
        if (STOCK_CALENDAR.equals(e.packageName())) { push(new CalendarScreen(this)); return; }
        if ("com.android.gallery3d".equals(e.packageName())) { push(new GalleryScreen(this)); return; }
        if ("com.android.calculator2".equals(e.packageName())) { push(new CalcScreen(this)); return; }
        if ("com.example.android.notepad".equals(e.packageName())) { push(new NotesScreen(this)); return; }
        if ("com.borqs.camera".equals(e.packageName())) { startSafe(new Intent(getContext(), CameraActivity.class)); return; }
        if ("com.android.soundrecorder".equals(e.packageName()) || "com.android.recorder".equals(e.packageName())) {
            push(new RecorderScreen(this));
            return;
        }
        if ("com.android.deskclock".equals(e.packageName())) { push(new ClockScreen(this)); return; }
        if (e.component != null && "com.android.music.VideoBrowserActivity".equals(e.component.getClassName())) {
            push(new VideosScreen(this));   // the stock Videos entry: our list and player
            return;
        }
        if ("com.android.music".equals(e.packageName())) { openMusic(); return; }
        if (e.action != null && e.action.startsWith(J2me.ACTION_PREFIX)) {
            startSafe(J2me.startIntent(e.action.substring(J2me.ACTION_PREFIX.length())));
            return;
        }
        if (STOCK_DIALER.equals(e.packageName())) { openCallLog(); return; }
        if (STOCK_FILES.equals(e.packageName())) { push(new FilesScreen(this, FilesScreen.root())); return; }
        if (STOCK_SETTINGS.equals(e.packageName()) && !"com.android.settings.Settings$WifiSettingsActivity".equals(
                e.component.getClassName())) { push(SetPages.root(this)); return; }
        if (!repo.launch(e)) toast(I18n.t("launch_failed"));
    }

    public void openMessages() { push(new ThreadsScreen(this)); }

    /** From an sms: link: open that conversation (or the contact picker without a number) and start writing. */
    public void composeTo(String number, String body) {
        openMessages();
        if (number == null || number.isEmpty()) return;
        String name = Sms.contactName(getContext(), number);
        ConversationScreen cs = new ConversationScreen(this, Sms.threadFor(getContext(), number), number, name != null ? name : number);
        push(cs);
        cs.compose(body);
    }

    /** Call a number straight away (call key / "Call" option). */
    public void call(String number) {
        if (number == null || number.isEmpty()) return;
        startSafe(new Intent(Intent.ACTION_CALL, android.net.Uri.parse("tel:" + android.net.Uri.encode(number))));
    }

    public void launchPackage(String pkg) {
        Intent i = getContext().getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) { toast(I18n.t("launch_failed")); return; }
        startSafe(i);
    }

    public void startSafe(Intent i) {
        try {
            getContext().startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ex) {
            toast(I18n.t("launch_failed"));
        }
    }


    /** Opens our Settings app (Candybar settings live inside it as "Interface & keys"). */
    public void showSettings() { push(SetPages.root(this)); }

    public boolean keyTest() { return keyTest; }

    public void setKeyTest(boolean on) {
        keyTest = on;
        lastKey = "";
        invalidate();
    }



    /** Hotspot on/off, name and password (also used by our Settings app). */
    public void showHotspotSettings() { push(new HotspotScreen(this)); }

    public void setLanguage(String lang) {
        I18n.setLang(lang);
        prefs.edit().putString("lang", I18n.lang()).apply();
        repo.setShellLabels(shell.appLabels());
        reloadApps();
    }

    // hotspot actions, used by HotspotScreen
    private android.net.wifi.WifiConfiguration apConfig() {
        android.net.wifi.WifiManager wm =
                (android.net.wifi.WifiManager) getContext().getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        return Hotspot.config(wm);
    }

    public void hotspotToggle() {
        Hotspot.switchTo(getContext(), !status.apOn);
        toast(I18n.t(status.apOn ? "hotspot_turning_off" : "hotspot_turning_on"));
    }

    public void hotspotRename() {
        final android.net.wifi.WifiConfiguration cfg = apConfig();
        TextPrompt.show(getContext(), I18n.t("hotspot_name"), cfg != null && cfg.SSID != null ? cfg.SSID : "", false, new TextPrompt.OnText() {
            @Override public void onText(String t) {
                t = t.trim();
                if (t.length() == 0 || t.length() > 32) { toast(I18n.t("hotspot_bad_name")); return; }
                toast(I18n.t(Hotspot.configure(getContext(), t, null) ? "saved" : "save_failed"));
                status.refreshNetwork();
            }
        });
    }

    public void hotspotPassword() {
        final android.net.wifi.WifiConfiguration cfg = apConfig();
        TextPrompt.show(getContext(), I18n.t("hotspot_password_hint"), cfg != null ? cfg.preSharedKey : "", true, new TextPrompt.OnText() {
            @Override public void onText(String t) {
                if (t.length() > 0 && (t.length() < 8 || t.length() > 63)) { toast(I18n.t("hotspot_bad_password")); return; }
                toast(I18n.t(Hotspot.configure(getContext(), null, t) ? "saved" : "save_failed"));
            }
        });
    }

    /** "Name: x", "Password: ••••" values for the hotspot screen. */
    public String[] hotspotConfigText() {
        android.net.wifi.WifiConfiguration cfg = apConfig();
        return new String[]{cfg != null && cfg.SSID != null ? cfg.SSID : "",
                Hotspot.secured(cfg) ? "\u2022\u2022\u2022\u2022\u2022\u2022" : I18n.t("hotspot_open")};
    }

    public void showShellPicker() {
        String[] items = new String[Shells.IDS.length];
        int sel = 0;
        for (int i = 0; i < items.length; i++) {
            items[i] = Shells.name(Shells.IDS[i]);
            if (Shells.IDS[i].equals(shell.id())) sel = i;
        }
        showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                if (Shells.IDS[i].equals(shell.id())) return;
                boolean fromSettings = stack.size() > 1 && stack.get(stack.size() - 1) instanceof SetScreen;
                setShell(Shells.IDS[i]);
                if (fromSettings) {   // reopen Settings > Interface & keys in the new interface
                    push(SetPages.root(ScreenView.this));
                    push(SetPages.appearance(ScreenView.this));
                }
            }
        }).select(sel));
    }

    public void showSkinPicker() {
        final String[] ids = shell.skinIds();
        String[] items = new String[ids.length];
        int sel = 0;
        for (int i = 0; i < ids.length; i++) {
            items[i] = shell.skinName(ids[i]);
            if (ids[i].equals(shell.skin())) sel = i;
        }
        showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) { setSkin(ids[i]); }
        }).select(sel));
    }

    public void showMenuViewPicker() {
        final String[] ids = MenuViews.ALL;
        String[] items = new String[ids.length];
        for (int i = 0; i < ids.length; i++) items[i] = I18n.t("view_" + ids[i]);
        showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                MenuViews.set(shell, ids[i]);
                invalidate();
            }
        }).select(java.util.Arrays.asList(ids).indexOf(MenuViews.current(shell))));
    }

    public void showCenterActions() {
        final Context ctx = getContext();
        String[] items = new String[CenterAction.ALL.length];
        int sel = 0;
        for (int i = 0; i < items.length; i++) {
            items[i] = I18n.t("center_" + CenterAction.ALL[i]);
            if (CenterAction.ALL[i].equals(CenterAction.current(ctx))) sel = i;
        }
        showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                String a = CenterAction.ALL[i];
                if (CenterAction.APP.equals(a)) showCenterAppPicker();
                else {
                    CenterAction.set(ctx, a, null);
                    toast(CenterAction.label(ctx, a, repo));
                }
            }
        }).select(sel));
    }

    public void showCenterAppPicker() {
        final Context ctx = getContext();
        final List<AppEntry> apps = new ArrayList<>();
        for (AppEntry e : repo.apps()) if (e.component != null) apps.add(e);
        String[] items = new String[apps.size()];
        int sel = 0;
        android.content.ComponentName cur = CenterAction.app(ctx);
        for (int i = 0; i < items.length; i++) {
            items[i] = apps.get(i).label;
            if (apps.get(i).component.equals(cur)) sel = i;
        }
        showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                CenterAction.set(ctx, CenterAction.APP, apps.get(i).component);
                toast(CenterAction.label(ctx, CenterAction.APP, repo));
            }
        }).select(sel));
    }

    // ---------------------------------------------------------------- input

    public boolean handleKey(int keyCode, KeyEvent ev) {
        android.util.Log.d("CANDYBAR", "key " + keyCode + " " + KeyEvent.keyCodeToString(keyCode));
        if (keyTest) {
            lastKey = "key " + keyCode + " " + KeyEvent.keyCodeToString(keyCode) + " scan " + ev.getScanCode();
            invalidate();
        }
        int key = Keys.map(keyCode);
        if (key == Keys.NONE) return false;
        if (ev.getRepeatCount() == 0 && !keyLock.locked) {
            KeySounds.play(getContext(), key == Keys.SELECT || key == Keys.LSK ? KeySounds.SELECT
                    : key == Keys.RSK || key == Keys.END || key == Keys.CLEAR ? KeySounds.BACK : KeySounds.KEY,
                    key == Keys.DIGIT ? keyCode - KeyEvent.KEYCODE_0 : -1);
        }
        // Arabic: the layout is mirrored, so "next" is to the left
        if ((key == Keys.LEFT || key == Keys.RIGHT) && popup == null && mirrored(top())) key = key == Keys.LEFT ? Keys.RIGHT : Keys.LEFT;
        if (keyLock.locked) {   // keypad lock: only the unlock sequence gets through
            if (lockListener != null) lockListener.onLockedKey();
            if (key == Keys.LSK && keyLock.s60()) {
                keyLock.leftSoftkey();
                toast(I18n.t("lock_now_star"), 2000);
            } else if (key == Keys.STAR && keyLock.sequenceComplete()) {
                unlock();
            } else {
                toast(keyLock.hint(), 3000);
            }
            return true;
        }
        if (key == Keys.STAR && keyLock.sequenceComplete()) {   // S60: left softkey then * locks
            lock();
            return true;
        }
        if (key == Keys.LSK) keyLock.leftSoftkey();
        boolean handled;
        if (popup != null) {
            Popup p = popup;
            if (p.onKey(key) && popup == p) popup = null; // keep a popup opened by onPick
            handled = true;
        } else if (key == Keys.END && stack.size() > 1) {
            goHome();
            handled = true;
        } else {
            handled = top().onKey(key, keyCode);
        }
        invalidate();
        return handled;
    }

    private final android.graphics.Paint lockPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

    /** Small padlock in the softkey bar while the keypad is locked. */
    private void drawPadlock(Canvas c, float cx, float cy) {
        int col = shell.bubbleStyle().focus;
        lockPaint.setStyle(android.graphics.Paint.Style.FILL);
        lockPaint.setColor(col);
        c.drawRoundRect(new android.graphics.RectF(cx - 6, cy - 2, cx + 6, cy + 7), 1.5f, 1.5f, lockPaint);
        lockPaint.setStyle(android.graphics.Paint.Style.STROKE);
        lockPaint.setStrokeWidth(2f);
        c.drawArc(new android.graphics.RectF(cx - 4, cy - 9, cx + 4, cy - 1), 180, 180, false, lockPaint);
        c.drawLine(cx - 4, cy - 5, cx - 4, cy - 2, lockPaint);
        c.drawLine(cx + 4, cy - 5, cx + 4, cy - 2, lockPaint);
    }

    @Override
    protected void onDraw(Canvas c) {
        // every stack change (push, pop, goHome, setShell) ends in a redraw: report standby vs. a screen on top
        boolean home = stack.size() <= 1;
        if (atHome == null || atHome != home) {
            atHome = home;
            if (lockListener != null) lockListener.onAtHomeChanged(home);
        }
        if (motion.draw(c, getWidth(), getHeight(), scene) || popupMoving()) postInvalidate();
    }

    private final RtlCanvas rtl = new RtlCanvas();

    private static boolean mirrored(Screen s) { return I18n.rtl() && s.mirrors() && !s.fullScreen(); }

    private boolean popupMoving() { return popup != null && popupAt != 0; }

    /** The popup, rising from behind the softkeys while it is new. */
    private void drawPopup(Canvas c, Rect content) {
        popup.visible = shell.popupRows(content);
        popup.clamp();
        float t = popupAt == 0 ? 1 : Motion.at(popupAt, 140);
        if (t >= 1) popupAt = 0;
        c.save();
        c.clipRect(0, 0, content.right, content.bottom);
        c.translate(0, content.height() * 0.4f * (1 - t));
        boolean flip = I18n.rtl() && !(c instanceof RtlCanvas);   // over a screen that isn't mirrored
        shell.drawPopup(flip ? rtl.begin(c, content.right / 2f) : c, content, popup.items, popup.selected, popup.first);
        if (flip) rtl.end();
        c.restore();
    }

    private void drawScene(Canvas real) {
        int w = getWidth(), h = getHeight();
        Screen s = top();
        Rect content = shell.content(w, h, s.title() != null);
        // Arabic: everything but the softkeys is mirrored; those keep their sides, as on Nokia phones
        boolean all = mirrored(s);
        Canvas c = all ? rtl.begin(real, w / 2f) : real;
        if (s.fullScreen() && !keyLock.locked) {
            s.draw(c, new Rect(0, 0, w, h));
            if (popup != null) {   // options over the full-screen app; only the softkeys switch
                drawPopup(c, content);
            }
            if (toast != null) shell.drawToast(c, content, toast);
            return;
        }
        if (s.ownStatus()) content.top = 0;
        s.draw(c, content);
        if (!s.ownStatus()) shell.drawStatus(c, w, status, s.title());
        if (popup != null && !keyLock.locked) drawPopup(c, content);
        if (all) rtl.end();
        c = real;
        if (Shell.animating(status)) postInvalidateDelayed(Shell.CHARGE_STEP_MS);   // charging animation
        if (keyLock.locked) {
            shell.drawSoftkeys(c, w, h, keyLock.s60() ? I18n.t("lock_unlock") : null, null, null);
            drawPadlock(c, w / 2f, h - 11);
        } else if (popup != null) {
            shell.drawSoftkeys(c, w, h, I18n.t("select"), null, I18n.t("cancel"));
        } else {
            shell.drawSoftkeys(c, w, h, s.leftSoftkey(), s.centerSoftkey(), s.rightSoftkey());
        }
        if (toast != null) shell.drawToast(c, content, toast);
        if (keyTest) shell.drawDebug(c, content, lastKey.length() > 0 ? lastKey : "key test: press a key");
    }
}

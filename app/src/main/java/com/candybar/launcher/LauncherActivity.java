package com.candybar.launcher;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.Window;
import android.view.WindowManager;

/** Home activity; registered in the manifest through its subclass com.simple.launcher.Launcher. */
public class LauncherActivity extends Activity {
    public static final String EXTRA_OPEN = "candybar.open", OPEN_TASKS = "tasks", OPEN_SETTINGS = "settings", OPEN_MESSAGES = "messages",
            OPEN_COMPOSE = "compose", EXTRA_NUMBER = "candybar.number", EXTRA_BODY = "candybar.body";
    private ScreenView view;
    /** Refresh the menu when apps are installed, removed, enabled or disabled. */
    private final BroadcastReceiver pkgReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { view.reloadApps(); }
    };

    /** The power key (bottom-right) sleeps while we're in front; S60 then wakes up on standby. */
    private final BroadcastReceiver screenOff = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_ON.equals(i.getAction())) {
                if (view.onScreenOn()) toFront();
                return;
            }
            view.goHome();
            if (view.onScreenOff()) toFront();   // auto keypad lock: show the locked standby, not the last app
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        // Fullscreen hides the Android status bar (themes draw their own).
        // The stock keyguard is dismissed while we're in front; a keypad lock of our own comes later.
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        TimeFmt.init(this);
        CandybarService.start(this);
        CandybarNotifications.ensureEnabled(this);
        CandybarNotifications.rebindIfNeeded(getApplicationContext());
        view = new ScreenView(this);
        view.setLockListener(new ScreenView.LockListener() {
            @Override public void onLockChanged(boolean locked) { applyLock(locked); }

            @Override public void onLockedKey() { keysOffSoon(); }

            @Override public void onAtHomeChanged(boolean atHome) { setWindowTitle(atHome); }
        });
        setContentView(view);
        view.requestFocus();
        view.start();
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(pkgReceiver, f);
        IntentFilter sf = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        sf.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(screenOff, sf);
    }

    @Override
    protected void onDestroy() {
        unregisterReceiver(pkgReceiver);
        unregisterReceiver(screenOff);
        view.stop();
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Home pressed while we're already in front: go back to standby like S60.
        if (Intent.ACTION_MAIN.equals(intent.getAction())) view.goHome();
        // the red (power) key outside standby: the framework starts us with a bare component intent (see setWindowTitle)
        if (intent.getAction() == null && intent.getExtras() == null) view.goHome();
        if (OPEN_SETTINGS.equals(intent.getStringExtra(EXTRA_OPEN))) view.showSettings();
        if (OPEN_MESSAGES.equals(intent.getStringExtra(EXTRA_OPEN))) view.openMessages();
        if ("contacts".equals(intent.getStringExtra(EXTRA_OPEN))) view.openContacts();
        if ("calendar".equals(intent.getStringExtra(EXTRA_OPEN))) view.push(new CalendarScreen(view));
        if ("calllog".equals(intent.getStringExtra(EXTRA_OPEN))) view.openCallLog();
        if ("clock".equals(intent.getStringExtra(EXTRA_OPEN))) view.push(new ClockScreen(view));
        if ("music".equals(intent.getStringExtra(EXTRA_OPEN))) view.openMusic();
        if ("gallery".equals(intent.getStringExtra(EXTRA_OPEN))) view.push(new GalleryScreen(view));
        if ("videos".equals(intent.getStringExtra(EXTRA_OPEN))) view.push(new VideosScreen(view));
        if ("calc".equals(intent.getStringExtra(EXTRA_OPEN))) view.push(new CalcScreen(view));
        if ("notes".equals(intent.getStringExtra(EXTRA_OPEN))) view.push(new NotesScreen(view));
        if ("rec".equals(intent.getStringExtra(EXTRA_OPEN))) view.push(new RecorderScreen(view));
        if (OPEN_TASKS.equals(intent.getStringExtra(EXTRA_OPEN)) && !(view.topScreen() instanceof TaskScreen)) {
            view.push(new TaskScreen(view));
        }
        if (intent.hasExtra("candybar.demo") && (getApplicationInfo().flags
                & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {   // screenshots: made-up data
            Demo.set(this, intent.getBooleanExtra("candybar.demo", false));
        }
        if (intent.getBooleanExtra("candybar.lock", false) && !view.locked()) view.lock();   // power menu "Lock keypad"
        if (intent.getBooleanExtra("candybar.unlock", false) && (getApplicationInfo().flags
                & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) view.unlock();   // test scripts
        if ("files".equals(intent.getStringExtra(EXTRA_OPEN))) view.push(new FilesScreen(view, FilesScreen.root()));
        if ("settings2".equals(intent.getStringExtra(EXTRA_OPEN))) view.push(SetPages.root(view));
        if (OPEN_COMPOSE.equals(intent.getStringExtra(EXTRA_OPEN)))
            view.composeTo(intent.getStringExtra(EXTRA_NUMBER), intent.getStringExtra(EXTRA_BODY));
        // Testing / scripting aid: am start -c android.intent.category.HOME --es candybar.shell se --es candybar.skin walkman
        if (intent.hasExtra("candybar.lang")) view.setLanguage(intent.getStringExtra("candybar.lang"));   // screenshots: tr / en
        String shellId = intent.getStringExtra("candybar.shell"), skinId = intent.getStringExtra("candybar.skin");
        if (shellId != null) view.setShell(shellId);
        if (skinId != null) view.setSkin(skinId);
    }

    @Override
    protected void onResume() {
        super.onResume();
        view.invalidate();
        resumed = true;
        if (view.locked()) applyLock(true);
        Alarms.schedule(this);
        view.reloadAppsIfGamesChanged();
        view.activityResumed();
    }

    @Override
    protected void onPause() {
        resumed = false;
        // another window (alarm, call) came on top: give it full light. Not when we're paused because the
        // screen is going off: restoring then would light the keypad (and backlight) of a sleeping phone.
        if (view.locked() && ((android.os.PowerManager) getSystemService(POWER_SERVICE)).isScreenOn()) applyLock(false, true);
        super.onPause();
    }

    /** Centre key held past the first repeat: it's a long press (handled by the framework/stub). */
    private boolean selectLong;

    // ---------------------------------------------------------------- locked: dim backlight, quick screen off

    private static final String LCD = "/sys/class/leds/lcd-backlight/brightness", KEYS = "/sys/class/leds/button-backlight/brightness";
    private static final int LOCKED_LCD = 3;            // below Android's minimum (20); written as root
    private static final long LOCKED_TIMEOUT_MS = 8000; // screen goes off this long after the last key while locked
    private String savedLcd, savedKeys;
    private boolean resumed;



    /**
     * Locked: backlight to LOCKED_LCD and keypad light off (root, sysfs: the framework won't go below its minimum),
     * window timeout 8 s. Unlocked: values restored and the normal timeout back.
     */
    private void applyLock(boolean locked) { applyLock(locked && resumed, false); }

    /** @param keepTimeout restore the backlight only (still locked, e.g. paused under the alarm screen). */
    private void applyLock(final boolean locked, boolean keepTimeout) {
        if (!keepTimeout) try {   // hidden WindowManager.LayoutParams.userActivityTimeout
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            WindowManager.LayoutParams.class.getField("userActivityTimeout").setLong(lp, locked ? LOCKED_TIMEOUT_MS : -1);
            getWindow().setAttributes(lp);
        } catch (Exception e) {
            android.util.Log.w("CANDYBAR", "userActivityTimeout", e);
        }
        new Thread(new Runnable() {
            @Override public void run() {
                if (locked) {
                    try { Thread.sleep(400); } catch (InterruptedException ignored) { }   // after the system's own wake-up write
                    // never touch the backlight while the screen is off (writing it would light a black panel);
                    // SCREEN_ON calls this again
                    if (!((android.os.PowerManager) getSystemService(POWER_SERVICE)).isScreenOn()) return;
                    if (savedLcd == null) {
                        savedLcd = read(LCD);
                        savedKeys = read(KEYS);
                    }
                    RootFs.run("echo " + LOCKED_LCD + " > " + LCD + "; echo 0 > " + KEYS);
                } else if (savedLcd != null) {
                    String lcd = savedLcd, keys = savedKeys;
                    savedLcd = savedKeys = null;
                    int setting = android.provider.Settings.System.getInt(getContentResolver(),
                            android.provider.Settings.System.SCREEN_BRIGHTNESS, 20);
                    RootFs.run("echo " + Math.max(setting, parse(lcd)) + " > " + LCD
                            + (keys != null ? "; echo " + keys + " > " + KEYS : ""));
                }
            }
        }).start();
    }

    /** The framework lights the keypad on every key press; switch it off again right after (while locked). */
    private void keysOffSoon() {
        if (!resumed) return;
        view.removeCallbacks(keysOff);
        view.postDelayed(keysOff, 150);
    }

    private final Runnable keysOff = new Runnable() {
        @Override public void run() {
            new Thread(new Runnable() {
                @Override public void run() { RootFs.run("echo 0 > " + KEYS); }
            }).start();
        }
    };

    private static String read(String path) {
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(path))) {
            return r.readLine().trim();
        } catch (Exception e) {
            return null;
        }
    }

    private static int parse(String s) {
        try { return Integer.parseInt(s); } catch (Exception e) { return 0; }
    }

    private void toFront() {
        startActivity(new Intent(this, com.simple.launcher.Launcher.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    }

    /** Long press on * toggles the keypad lock (stock ROM style); a short press still types * on key-up. */
    @Override
    public boolean onKeyLongPress(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_STAR) {
            view.starLong();
            return true;
        }
        return super.onKeyLongPress(keyCode, event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_STAR) {
            event.startTracking();
            return true;
        }
        // The red key is also the power key: held, it opens the power menu (PowerMenu). So its own job (back to
        // standby) happens on release and only for a short press; acting on the press threw the user to standby
        // before the power menu came up over it.
        if (keyCode == KeyEvent.KEYCODE_ENDCALL) return true;
        // Select fires on release so that a long press (centre-key action) doesn't also open the item.
        if (Keys.map(keyCode) == Keys.SELECT) {
            if (event.getRepeatCount() == 0) selectLong = false;
            else selectLong = true;
            return true;
        }
        if (view.handleKey(keyCode, event)) return true;
        // Never let BACK finish the home activity.
        if (keyCode == KeyEvent.KEYCODE_BACK) return true;
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_STAR) {
            if (event.isTracking() && !event.isCanceled()) view.handleKey(keyCode, event);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_ENDCALL) {
            boolean held = event.getEventTime() - event.getDownTime() >= android.view.ViewConfiguration.getLongPressTimeout();
            if (!held && !event.isCanceled()) view.handleKey(keyCode, event);
            return true;
        }
        if (Keys.map(keyCode) == Keys.SELECT) {
            if (!selectLong && !event.isCanceled()) view.handleKey(keyCode, event);
            selectLong = false;
            return true;
        }
        if (Keys.map(keyCode) != Keys.NONE || keyCode == KeyEvent.KEYCODE_BACK) return true;
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public void onBackPressed() { /* home screen: ignore */ }

    /**
     * The red (power) key's short press is handled by the stock framework and never reaches us: if the focused
     * window's title contains "com.simple.launcher.Launcher" it puts the phone to sleep, otherwise it starts the
     * launcher (the stock ZMI framework hard-codes this). Our screens (Messages, Calculator, ...) all live in this one window, so
     * a press there used to switch the screen off. With a screen open on top of standby the window gets another
     * title: the framework then starts the launcher, onNewIntent takes us to standby, and the next press sleeps.
     */
    private CharSequence homeTitle;

    private void setWindowTitle(boolean atHome) {
        android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
        if (homeTitle == null) homeTitle = getComponentName().flattenToString();   // the stock title (as in dumpsys)
        CharSequence want = atHome ? homeTitle : "CandybarLauncherScreen";
        if (want.equals(lp.getTitle())) return;
        lp.setTitle(want);
        getWindow().setAttributes(lp);
    }
}

package com.candybar.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

/**
 * Keypad lock settings and state. Methods: S60 style (left softkey, then * within 2 s), stock style (long
 * press *), or both. Auto-lock: off, when the screen turns off, or N seconds after it turned off.
 */
final class KeyLock {
    static final String METHOD_S60 = "s60", METHOD_STAR = "star", METHOD_BOTH = "both";
    static final String[] METHODS = {METHOD_BOTH, METHOD_S60, METHOD_STAR};
    static final int[] AUTO = {-1, 0, 15, 30, 60};   // seconds after screen off; -1 = never
    private static final String PREF_METHOD = "keylock_method", PREF_AUTO = "keylock_auto";
    static final long SEQUENCE_MS = 2000;

    private final SharedPreferences prefs;
    boolean locked;
    private long lskAt;          // last left softkey press (start of the S60 sequence)
    private long screenOffAt;    // elapsedRealtime of the last screen off, 0 when the screen is on

    KeyLock(Context c) { prefs = c.getSharedPreferences("candybar", Context.MODE_PRIVATE); }

    String method() { return prefs.getString(PREF_METHOD, METHOD_BOTH); }
    void setMethod(String m) { prefs.edit().putString(PREF_METHOD, m).apply(); }
    int autoSeconds() { return prefs.getInt(PREF_AUTO, 0); }
    void setAutoSeconds(int s) { prefs.edit().putInt(PREF_AUTO, s).apply(); }

    boolean s60() { return !METHOD_STAR.equals(method()); }
    boolean star() { return !METHOD_S60.equals(method()); }

    /** Left softkey pressed: remember it, the S60 sequence may follow with *. */
    void leftSoftkey() { lskAt = SystemClock.elapsedRealtime(); }

    /** Drop any half-finished left-softkey + * sequence. Called on every lock/unlock so a stale LSK can't
     *  make a later * press lock or unlock the keypad unexpectedly. */
    void resetSequence() { lskAt = 0; }

    /** * pressed shortly after the left softkey (S60 lock / unlock sequence). */
    boolean sequenceComplete() {
        boolean ok = s60() && SystemClock.elapsedRealtime() - lskAt < SEQUENCE_MS;
        lskAt = 0;
        return ok;
    }

    /** Screen went off: lock now if so configured; returns true when it locked. */
    boolean onScreenOff() {
        resetSequence();
        screenOffAt = SystemClock.elapsedRealtime();
        if (autoSeconds() == 0 && !locked) { locked = true; return true; }
        return false;
    }

    /** Screen came back: lock if it was off for at least the configured delay; returns true when it locked. */
    boolean onScreenOn() {
        int a = autoSeconds();
        boolean lock = !locked && a > 0 && screenOffAt > 0 && SystemClock.elapsedRealtime() - screenOffAt >= a * 1000L;
        screenOffAt = 0;
        if (lock) locked = true;
        return lock;
    }

    static String methodName(String m) {
        return I18n.t(METHOD_S60.equals(m) ? "lock_m_s60" : METHOD_STAR.equals(m) ? "lock_m_star" : "lock_m_both");
    }

    static String autoName(int s) {
        if (s < 0) return I18n.t("off");
        if (s == 0) return I18n.t("lock_auto_now");
        return s < 60 ? s + " " + I18n.t("set_sec") : s / 60 + " " + I18n.t("set_min");
    }

    String hint() {
        return I18n.t(METHOD_S60.equals(method()) ? "lock_hint_s60" : METHOD_STAR.equals(method()) ? "lock_hint_star" : "lock_hint_both");
    }
}

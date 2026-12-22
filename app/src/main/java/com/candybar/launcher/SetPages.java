package com.candybar.launcher;

import android.bluetooth.BluetoothAdapter;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.media.AudioManager;
import android.media.RingtoneManager;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.Settings;
import android.telephony.TelephonyManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pages of our Settings app (keypad replacement of the stock Settings). */
final class SetPages {
    private SetPages() { }

    static SetScreen root(ScreenView host) {
        return new SetScreen(host, I18n.t("set_title"), new SetScreen.Builder() {
            @Override public List<SetScreen.Item> build(SetScreen p) {
                Context ctx = p.host().getContext();
                List<SetScreen.Item> l = new ArrayList<>();
                l.add(SetScreen.page(I18n.t("set_network"), networkSummary(ctx), I18n.t("set_network"), NETWORK));
                l.add(SetScreen.page(I18n.t("set_sound"), ringerName(ctx), I18n.t("set_sound"), SOUND));
                l.add(SetScreen.page(I18n.t("set_display"), I18n.t("set_battery") + " %" + battery(ctx)[0], I18n.t("set_display"), DISPLAY));
                l.add(SetScreen.page(I18n.t("set_system"), I18n.t("set_system_sum"), I18n.t("set_system"), SYSTEM));
                final ScreenView h = p.host();
                l.add(3, SetScreen.page(I18n.t("set_appearance"), Shells.name(h.shell().id()) + " · " + h.shell().skinName(h.shell().skin()),
                        I18n.t("set_appearance"), APPEARANCE));
                l.add(SetScreen.action(I18n.t("set_stock"), I18n.t("set_stock_sum"), stock(h, Settings.ACTION_SETTINGS)));
                return l;
            }
        });
    }

    static SetScreen appearance(ScreenView host) { return new SetScreen(host, I18n.t("set_appearance"), APPEARANCE); }

    /** The former "Candybar Settings": interface, theme, centre key, key test, menu reload. */
    static final SetScreen.Builder APPEARANCE = new SetScreen.Builder() {
        @Override public List<SetScreen.Item> build(final SetScreen p) {
            final ScreenView h = p.host();
            final Context ctx = h.getContext();
            List<SetScreen.Item> l = new ArrayList<>();
            l.add(SetScreen.action(I18n.t("set_shell"), Shells.name(h.shell().id()), new Runnable() {
                @Override public void run() { h.showShellPicker(); }
            }));
            l.add(SetScreen.action(I18n.t("set_skin"), h.shell().skinName(h.shell().skin()), new Runnable() {
                @Override public void run() { h.showSkinPicker(); }
            }));
            l.add(SetScreen.page(I18n.t("set_home"), I18n.t("set_home_sum"), I18n.t("set_home"), HOME));
            l.add(wallpaper(h));
            if (h.shell().createMenu(h) instanceof MenuScreen) {   // Sony Ericsson and Maemo have fixed menus of their own
                l.add(SetScreen.action(I18n.t("set_menu_view"), I18n.t("view_" + MenuViews.current(h.shell())), new Runnable() {
                    @Override public void run() { h.showMenuViewPicker(); }
                }));
            }
            l.add(pref(ctx, "set_effect", "effect_", Ui.PREF_EFFECT, Motion.ALL, Motion.current(ctx), null));
            l.add(pref(ctx, "set_font", "font_", Ui.PREF_FONT, Fonts.ALL, Fonts.current(), new Runnable() {
                @Override public void run() { Ui.init(ctx); }
            }));
            final StatusInfo st = h.status();
            l.add(SetScreen.toggle(I18n.t("set_show_speed"), I18n.t("set_show_speed_sum"), st.showSpeed, new SetScreen.Toggle() {
                @Override public void set(boolean on) {
                    ctx.getSharedPreferences("candybar", Context.MODE_PRIVATE).edit().putBoolean(StatusInfo.PREF_SPEED, on).apply();
                    st.applyPrefs();
                }
            }));
            l.add(SetScreen.toggle(I18n.t("set_show_hd"), I18n.t("set_show_hd_sum"), st.showHd, new SetScreen.Toggle() {
                @Override public void set(boolean on) {
                    ctx.getSharedPreferences("candybar", Context.MODE_PRIVATE).edit().putBoolean(StatusInfo.PREF_HD, on).apply();
                    st.applyPrefs();
                }
            }));
            l.add(SetScreen.action(I18n.t("center_key"), CenterAction.label(ctx, CenterAction.current(ctx), h.repo()), new Runnable() {
                @Override public void run() { h.showCenterActions(); }
            }));
            final KeyLock kl = h.keyLock();
            String[] mNames = new String[KeyLock.METHODS.length];
            int mCur = 0;
            for (int i = 0; i < mNames.length; i++) {
                mNames[i] = KeyLock.methodName(KeyLock.METHODS[i]);
                if (KeyLock.METHODS[i].equals(kl.method())) mCur = i;
            }
            l.add(SetScreen.choice(I18n.t("lock_method"), mNames, mCur, new SetScreen.Choice() {
                @Override public void pick(int i) { kl.setMethod(KeyLock.METHODS[i]); }
            }));
            String[] aNames = new String[KeyLock.AUTO.length];
            int aCur = 1;
            for (int i = 0; i < aNames.length; i++) {
                aNames[i] = KeyLock.autoName(KeyLock.AUTO[i]);
                if (KeyLock.AUTO[i] == kl.autoSeconds()) aCur = i;
            }
            l.add(SetScreen.choice(I18n.t("lock_auto"), aNames, aCur, new SetScreen.Choice() {
                @Override public void pick(int i) { kl.setAutoSeconds(KeyLock.AUTO[i]); }
            }));
            l.add(SetScreen.toggle(I18n.t("key_test"), I18n.t("set_key_test_sum"), h.keyTest(), new SetScreen.Toggle() {
                @Override public void set(boolean on) { h.setKeyTest(on); }
            }));
            l.add(SetScreen.action(I18n.t("reload"), I18n.t("set_reload_sum"), new Runnable() {
                @Override public void run() { h.reloadApps(); h.toast(I18n.t("files_done")); }
            }));
            return l;
        }
    };

    /** A choice stored as a string preference; its names are the I18n keys {@code prefix + id}. */
    private static SetScreen.Item pref(final Context ctx, String title, String prefix, final String key, final String[] ids,
                                       String current, final Runnable then) {
        String[] names = new String[ids.length];
        for (int i = 0; i < ids.length; i++) names[i] = I18n.t(prefix + ids[i]);
        return SetScreen.choice(I18n.t(title), names, java.util.Arrays.asList(ids).indexOf(current), new SetScreen.Choice() {
            @Override public void pick(int i) {
                Ui.set(ctx, key, ids[i]);
                if (then != null) then.run();
            }
        });
    }

    private static SetScreen.Item wallpaper(final ScreenView h) {
        final Context ctx = h.getContext();
        final String[] ids = Wallpaper.ALL;
        String[] names = new String[ids.length + 1];
        for (int i = 0; i < ids.length; i++) names[i] = Wallpaper.name(ids[i]);
        names[ids.length] = I18n.t("wall_pick");
        int cur = java.util.Arrays.asList(ids).indexOf(Wallpaper.current(ctx));
        SetScreen.Item it = SetScreen.choice(I18n.t("set_wallpaper"), names, cur, new SetScreen.Choice() {
            @Override public void pick(int i) {
                if (i < ids.length) { Wallpaper.set(ctx, ids[i]); return; }
                h.push(new GalleryScreen(h));
                h.toast(I18n.t("wall_pick_hint"), 3500);
            }
        });
        if (cur < 0) it.value = Wallpaper.name(Wallpaper.PHOTO);
        return it;
    }

    /** Home screen: layout, clock, texts, shortcuts and keys. Shows only what the current layout uses. */
    static final SetScreen.Builder HOME = new SetScreen.Builder() {
        @Override public List<SetScreen.Item> build(final SetScreen p) {
            final ScreenView h = p.host();
            final Context ctx = h.getContext();
            List<SetScreen.Item> l = new ArrayList<>();
            String style = Standby.style(ctx);
            boolean own = Standby.DEFAULT.equals(style), nokia = !own || h.shell() instanceof ActiveStandbyScreen.Look;
            l.add(pref(ctx, "home_style", "home_", Ui.PREF_STANDBY, Standby.STYLES, style, new Runnable() {
                @Override public void run() { h.rebuildHome(); }
            }));
            l.add(wallpaper(h));
            if (nokia) {
                String clock = Ui.get(ctx, Ui.PREF_CLOCK, Standby.CLOCKS[0]);
                l.add(pref(ctx, "home_clock", "clock_", Ui.PREF_CLOCK, Standby.CLOCKS, clock, null));
                if (!clock.equals(Standby.CLOCKS[2]))
                    l.add(pref(ctx, "home_clock_size", "size_", Ui.PREF_CLOCK_SIZE, Standby.SIZES, Ui.get(ctx, Ui.PREF_CLOCK_SIZE, Standby.SIZES[1]), null));
                if (!own) {   // the active standby has the date in its status pane
                    l.add(SetScreen.toggle(I18n.t("home_date"), null, Ui.on(ctx, Ui.PREF_DATE), new SetScreen.Toggle() {
                        @Override public void set(boolean on) { Ui.setOn(ctx, Ui.PREF_DATE, on); }
                    }));
                }
                final String text = Standby.ownText(ctx);
                l.add(SetScreen.action(I18n.t("home_text"), text.isEmpty() ? I18n.t("home_text_none") : text, new Runnable() {
                    @Override public void run() {
                        TextPrompt.show(ctx, I18n.t("home_text"), text, false, new TextPrompt.OnText() {
                            @Override public void onText(String t) {
                                Ui.set(ctx, Ui.PREF_TEXT, t.trim());
                                p.refresh();
                            }
                        });
                    }
                }));
                l.add(SetScreen.page(I18n.t("home_rows"), I18n.t("home_rows_sum"), I18n.t("home_rows"), ROWS));
                if (!Standby.BASIC.equals(style) || "@goto".equals(Standby.action(ctx, Standby.UP)))
                    l.add(SetScreen.page(I18n.t("set_shortcuts"), I18n.t("set_shortcuts_sum"), I18n.t("set_shortcuts"), SHORTCUTS));
            }
            l.add(key(p, "home_rsk", Standby.RIGHT_SOFTKEY));
            if (!own) {
                if (!Standby.VERTICAL.equals(style)) {
                    l.add(key(p, "home_up", Standby.UP));
                    l.add(key(p, "home_down", Standby.DOWN));
                }
                l.add(key(p, "home_left", Standby.LEFT));
                l.add(key(p, "home_right", Standby.RIGHT));
            }
            return l;
        }
    };

    /** What a standby key opens: a built-in action or any application. */
    private static SetScreen.Item key(final SetScreen p, String title, final String pref) {
        final ScreenView h = p.host();
        final Context ctx = h.getContext();
        String label = Standby.label(h, pref);
        return SetScreen.action(I18n.t(title), label.isEmpty() ? I18n.t("act_none") : label, new Runnable() {
            @Override public void run() {
                final List<String> ids = new ArrayList<>();
                List<String> names = new ArrayList<>();
                for (String a : Standby.ACTIONS) { ids.add(a); names.add(I18n.t("act_" + a.substring(1))); }
                for (AppEntry e : h.repo().apps()) {
                    if (e.component == null && e.action == null) continue;
                    ids.add(StandbyShortcuts.key(e));
                    names.add(e.label);
                }
                h.showPopup(new Popup(names.toArray(new String[0]), new Popup.OnPick() {
                    @Override public void onPick(int i) { Ui.set(ctx, pref, ids.get(i)); p.refresh(); }
                }).select(Math.max(0, ids.indexOf(Standby.action(ctx, pref)))));
            }
        });
    }

    static final SetScreen.Builder ROWS = new SetScreen.Builder() {
        @Override public List<SetScreen.Item> build(SetScreen p) {
            final Context ctx = p.host().getContext();
            List<SetScreen.Item> l = new ArrayList<>();
            for (final String r : Standby.ROWS) {
                l.add(SetScreen.toggle(I18n.t("row_" + r), null, Ui.on(ctx, Ui.PREF_ROW + r), new SetScreen.Toggle() {
                    @Override public void set(boolean on) { Ui.setOn(ctx, Ui.PREF_ROW + r, on); }
                }));
            }
            return l;
        }
    };

    /** S60 standby shortcut bar: six slots, each set from the app list; and back to the default order. */
    static final SetScreen.Builder SHORTCUTS = new SetScreen.Builder() {
        @Override public List<SetScreen.Item> build(final SetScreen p) {
            final ScreenView h = p.host();
            final Context ctx = h.getContext();
            final List<AppEntry> apps = h.repo().apps();
            List<String> keys = StandbyShortcuts.keys(ctx);
            List<SetScreen.Item> l = new ArrayList<>();
            for (int i = 0; i < StandbyShortcuts.COUNT; i++) {
                final int slot = i;
                AppEntry e = StandbyShortcuts.find(apps, keys.get(i));
                l.add(SetScreen.action((i + 1) + ". " + I18n.t("set_shortcut"), e != null ? e.label : I18n.t("set_shortcut_empty"), new Runnable() {
                    @Override public void run() {
                        final List<AppEntry> pick = new ArrayList<>();
                        pick.add(null);   // "(empty)"
                        for (AppEntry a : apps) if (a.component != null || a.action != null) pick.add(a);
                        String[] names = new String[pick.size()];
                        names[0] = I18n.t("set_shortcut_empty");
                        for (int k = 1; k < names.length; k++) names[k] = pick.get(k).label;
                        h.showPopup(new Popup(names, new Popup.OnPick() {
                            @Override public void onPick(int k) {
                                StandbyShortcuts.set(ctx, slot, pick.get(k));
                                p.refresh();
                            }
                        }));
                    }
                }));
            }
            l.add(SetScreen.action(I18n.t("set_shortcuts_reset"), null, new Runnable() {
                @Override public void run() { StandbyShortcuts.reset(ctx); p.refresh(); h.toast(I18n.t("saved")); }
            }));
            return l;
        }
    };

    static Runnable stock(final ScreenView h, final String action) {
        return new Runnable() {
            @Override public void run() { h.startSafe(new Intent(action)); }
        };
    }

    // ---------------------------------------------------------------- network

    static String networkSummary(Context ctx) {
        WifiManager wm = (WifiManager) ctx.getSystemService(Context.WIFI_SERVICE);
        if (!wm.isWifiEnabled()) return I18n.t("wifi_off");
        WifiInfo wi = wm.getConnectionInfo();
        String ssid = wi == null ? null : wi.getSSID();
        if (ssid == null || ssid.equals("<unknown ssid>") || wi.getNetworkId() < 0) return I18n.t("wifi_none");
        return "Wi-Fi: " + ssid.replace("\"", "");
    }

    static final SetScreen.Builder NETWORK = new SetScreen.Builder() {
        @Override public List<SetScreen.Item> build(final SetScreen p) {
            final Context ctx = p.host().getContext();
            final ScreenView h = p.host();
            final WifiManager wm = (WifiManager) ctx.getSystemService(Context.WIFI_SERVICE);
            List<SetScreen.Item> l = new ArrayList<>();
            l.add(SetScreen.toggle("Wi-Fi", networkSummary(ctx), wm.isWifiEnabled(), new SetScreen.Toggle() {
                @Override public void set(boolean on) {
                    if (on && Hotspot.isEnabled(wm)) Hotspot.switchTo(ctx, false);   // restores station Wi-Fi
                    else wm.setWifiEnabled(on);
                }
            }));
            l.add(SetScreen.action(I18n.t("set_wifi_networks"), I18n.t("set_wifi_networks_sum"), new Runnable() {
                @Override public void run() { h.push(new WifiScreen(h)); }
            }));
            final boolean data = mobileData(ctx);
            l.add(SetScreen.toggle(I18n.t("mobile_data"), mobileSummary(ctx), data, new SetScreen.Toggle() {
                @Override public void set(boolean on) {
                    if (!setMobileData(ctx, on)) h.toast(I18n.t("save_failed"));
                }
            }));
            l.add(SetScreen.action(I18n.t("hotspot"), Hotspot.isEnabled(wm) ? I18n.t("on") : I18n.t("off"), new Runnable() {
                @Override public void run() { h.showHotspotSettings(); }
            }));
            final android.content.SharedPreferences prefs = ctx.getSharedPreferences("candybar", Context.MODE_PRIVATE);
            final int[] idle = {0, 5, 10, 15, 30};
            String[] idleNames = new String[idle.length];
            int idleCur = 2;
            for (int i = 0; i < idle.length; i++) {
                idleNames[i] = idle[i] == 0 ? I18n.t("off") : idle[i] + " " + I18n.t("set_min");
                if (idle[i] == CandybarService.apIdleMinutes(ctx)) idleCur = i;
            }
            l.add(SetScreen.choice(I18n.t("set_ap_idle"), idleNames, idleCur, new SetScreen.Choice() {
                @Override public void pick(int i) {
                    prefs.edit().putInt(CandybarService.PREF_AP_IDLE, idle[i]).commit();
                    CandybarService.start(ctx);
                }
            }));
            final BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
            if (bt != null) {
                l.add(SetScreen.toggle("Bluetooth", bt.isEnabled() ? (bt.getName() == null ? "" : bt.getName()) : I18n.t("off"),
                        bt.isEnabled(), new SetScreen.Toggle() {
                            @Override public void set(boolean on) { if (on) bt.enable(); else bt.disable(); }
                        }));
                l.add(SetScreen.action(I18n.t("set_bt_devices"), I18n.t("set_opens_stock"), stock(h, Settings.ACTION_BLUETOOTH_SETTINGS)));
            }
            boolean airplane = Settings.Global.getInt(ctx.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) == 1;
            l.add(SetScreen.action(I18n.t("set_airplane"), (airplane ? I18n.t("on") : I18n.t("off")) + " · " + I18n.t("set_opens_stock"),
                    stock(h, Settings.ACTION_AIRPLANE_MODE_SETTINGS)));
            l.add(SetScreen.action(I18n.t("set_apn"), I18n.t("set_opens_stock"), stock(h, Settings.ACTION_APN_SETTINGS)));
            return l;
        }
    };

    static String mobileSummary(Context ctx) {
        TelephonyManager tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
        String op = tm.getNetworkOperatorName();
        return op == null || op.isEmpty() ? I18n.t("no_service") : op;
    }

    static boolean mobileData(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            return (Boolean) ConnectivityManager.class.getMethod("getMobileDataEnabled").invoke(cm);
        } catch (Exception e) {
            return false;
        }
    }

    /** Hidden KitKat API (CHANGE_NETWORK_STATE). */
    static boolean setMobileData(Context ctx, boolean on) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            ConnectivityManager.class.getMethod("setMobileDataEnabled", boolean.class).invoke(cm, on);
            return true;
        } catch (Exception e) {
            android.util.Log.w("CANDYBAR", "mobile data toggle failed", e);
            return false;
        }
    }

    // ---------------------------------------------------------------- sound

    static String ringerName(Context ctx) {
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        switch (am.getRingerMode()) {
            case AudioManager.RINGER_MODE_SILENT: return I18n.t("set_silent");
            case AudioManager.RINGER_MODE_VIBRATE: return I18n.t("set_vibrate");
            default: return I18n.t("set_normal");
        }
    }

    static final SetScreen.Builder SOUND = new SetScreen.Builder() {
        @Override public List<SetScreen.Item> build(final SetScreen p) {
            final Context ctx = p.host().getContext();
            final AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            List<SetScreen.Item> l = new ArrayList<>();
            final int[] modes = {AudioManager.RINGER_MODE_NORMAL, AudioManager.RINGER_MODE_VIBRATE, AudioManager.RINGER_MODE_SILENT};
            int cur = am.getRingerMode() == AudioManager.RINGER_MODE_SILENT ? 2 : am.getRingerMode() == AudioManager.RINGER_MODE_VIBRATE ? 1 : 0;
            l.add(SetScreen.choice(I18n.t("set_profile"), new String[]{I18n.t("set_normal"), I18n.t("set_vibrate"), I18n.t("set_silent")},
                    cur, new SetScreen.Choice() {
                        @Override public void pick(int i) { am.setRingerMode(modes[i]); }
                    }));
            l.add(volume(am, I18n.t("set_vol_ring"), AudioManager.STREAM_RING));
            l.add(volume(am, I18n.t("set_vol_notif"), AudioManager.STREAM_NOTIFICATION));
            l.add(volume(am, I18n.t("set_vol_media"), AudioManager.STREAM_MUSIC));
            l.add(volume(am, I18n.t("set_vol_alarm"), AudioManager.STREAM_ALARM));
            l.add(volume(am, I18n.t("set_vol_call"), AudioManager.STREAM_VOICE_CALL));
            l.add(tone(p, I18n.t("set_ringtone"), RingtoneManager.TYPE_RINGTONE));
            l.add(tone(p, I18n.t("set_notif_tone"), RingtoneManager.TYPE_NOTIFICATION));
            l.add(tone(p, I18n.t("set_alarm_tone"), RingtoneManager.TYPE_ALARM));
            final ContentResolver cr = ctx.getContentResolver();
            boolean vib = Settings.System.getInt(cr, "vibrate_when_ringing", 0) == 1;
            l.add(SetScreen.toggle(I18n.t("set_vibrate_ring"), null, vib, new SetScreen.Toggle() {
                @Override public void set(boolean on) { Settings.System.putInt(cr, "vibrate_when_ringing", on ? 1 : 0); }
            }));
            final Runnable play = new Runnable() {
                @Override public void run() { KeySounds.play(ctx, KeySounds.KEY, 5); }
            };
            l.add(pref(ctx, "set_key_sound", "key_", KeySounds.PREF, KeySounds.ALL, KeySounds.current(ctx), play));
            if (!KeySounds.OFF.equals(KeySounds.current(ctx))) {
                l.add(SetScreen.slider(I18n.t("set_key_volume"), KeySounds.volume(ctx), 3, new SetScreen.Slider() {
                    @Override public void set(int level) { KeySounds.setVolume(ctx, level); play.run(); }
                }));
            }
            l.add(SetScreen.action(I18n.t("set_tones"), I18n.t("set_tones_sum"), new Runnable() {
                @Override public void run() { p.host().toast(I18n.t(KeySounds.install(ctx) ? "set_tones_done" : "save_failed")); }
            }));
            boolean keyTones = Settings.System.getInt(cr, Settings.System.DTMF_TONE_WHEN_DIALING, 1) == 1;
            l.add(SetScreen.toggle(I18n.t("set_key_tones"), null, keyTones, new SetScreen.Toggle() {
                @Override public void set(boolean on) { Settings.System.putInt(cr, Settings.System.DTMF_TONE_WHEN_DIALING, on ? 1 : 0); }
            }));
            return l;
        }
    };

    private static SetScreen.Item volume(final AudioManager am, String title, final int stream) {
        return SetScreen.slider(title, am.getStreamVolume(stream), am.getStreamMaxVolume(stream), new SetScreen.Slider() {
            @Override public void set(int level) { am.setStreamVolume(stream, level, AudioManager.FLAG_PLAY_SOUND); }
        });
    }

    /** Tone picker: the system's ringtones of that type; the chosen one becomes the default. */
    private static SetScreen.Item tone(final SetScreen p, String title, final int type) {
        final Context ctx = p.host().getContext();
        Uri cur = RingtoneManager.getActualDefaultRingtoneUri(ctx, type);
        String curName = cur == null ? I18n.t("set_none") : RingtoneManager.getRingtone(ctx, cur) == null ? "?"
                : RingtoneManager.getRingtone(ctx, cur).getTitle(ctx);
        SetScreen.Item it = SetScreen.action(title, curName, new Runnable() {
            @Override public void run() {
                RingtoneManager rm = new RingtoneManager(ctx);
                rm.setType(type);
                Cursor c = rm.getCursor();
                final List<String> names = new ArrayList<>();
                final List<Uri> uris = new ArrayList<>();
                names.add(I18n.t("set_none"));
                uris.add(null);
                while (c != null && c.moveToNext()) {
                    names.add(c.getString(RingtoneManager.TITLE_COLUMN_INDEX));
                    uris.add(rm.getRingtoneUri(c.getPosition()));
                }
                p.host().showPopup(new Popup(names.toArray(new String[0]), new Popup.OnPick() {
                    @Override public void onPick(int i) {
                        RingtoneManager.setActualDefaultRingtoneUri(ctx, type, uris.get(i));
                        if (uris.get(i) != null) {   // short preview
                            final android.media.Ringtone r = RingtoneManager.getRingtone(ctx, uris.get(i));
                            if (r != null) {
                                r.play();
                                p.host().postDelayed(new Runnable() {
                                    @Override public void run() { r.stop(); }
                                }, 2500);
                            }
                        }
                        p.refresh();
                    }
                }));
            }
        });
        return it;
    }

    // ---------------------------------------------------------------- display & power

    /** {level %, plugged, temperature x10, voltage mV, health} from the sticky battery broadcast. */
    static int[] battery(Context ctx) {
        Intent b = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b == null) return new int[]{0, 0, 0, 0, 0};
        int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0), scale = Math.max(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
        return new int[]{level * 100 / scale, b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0),
                b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0), b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0),
                b.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)};
    }

    static final int[] TIMEOUTS = {15000, 30000, 60000, 120000, 300000, 600000, 1800000};

    static final SetScreen.Builder DISPLAY = new SetScreen.Builder() {
        @Override public List<SetScreen.Item> build(final SetScreen p) {
            final Context ctx = p.host().getContext();
            final ContentResolver cr = ctx.getContentResolver();
            List<SetScreen.Item> l = new ArrayList<>();
            boolean auto = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == 1;
            l.add(SetScreen.toggle(I18n.t("set_auto_brightness"), null, auto, new SetScreen.Toggle() {
                @Override public void set(boolean on) { Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, on ? 1 : 0); }
            }));
            int br = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128);
            l.add(SetScreen.slider(I18n.t("set_brightness"), Math.round(br / 25.5f), 10, new SetScreen.Slider() {
                @Override public void set(int level) {
                    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
                    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, Math.max(8, Math.round(level * 25.5f)));
                }
            }));
            int to = Settings.System.getInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, 60000), cur = 2;
            String[] names = new String[TIMEOUTS.length];
            for (int i = 0; i < TIMEOUTS.length; i++) {
                names[i] = TIMEOUTS[i] < 60000 ? TIMEOUTS[i] / 1000 + " " + I18n.t("set_sec") : TIMEOUTS[i] / 60000 + " " + I18n.t("set_min");
                if (TIMEOUTS[i] == to) cur = i;
            }
            l.add(SetScreen.choice(I18n.t("set_timeout"), names, cur, new SetScreen.Choice() {
                @Override public void pick(int i) { Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, TIMEOUTS[i]); }
            }));
            int[] b = battery(ctx);
            l.add(SetScreen.info(I18n.t("set_battery"), "%" + b[0] + (b[1] != 0 ? " · " + I18n.t("set_charging") : "")
                    + String.format(Locale.US, " · %.1f°C · %.2f V", b[2] / 10f, b[3] / 1000f)));
            l.add(SetScreen.action(I18n.t("set_battery_use"), I18n.t("set_opens_stock"),
                    stock(p.host(), Intent.ACTION_POWER_USAGE_SUMMARY)));
            return l;
        }
    };

    // ---------------------------------------------------------------- system

    static final SetScreen.Builder SYSTEM = new SetScreen.Builder() {
        @Override public List<SetScreen.Item> build(final SetScreen p) {
            final Context ctx = p.host().getContext();
            final ScreenView h = p.host();
            final ContentResolver cr = ctx.getContentResolver();
            List<SetScreen.Item> l = new ArrayList<>();
            boolean autoTime = Settings.Global.getInt(cr, Settings.Global.AUTO_TIME, 1) == 1;
            l.add(SetScreen.toggle(I18n.t("set_auto_time"), MsgDraw.clock(System.currentTimeMillis()), autoTime, new SetScreen.Toggle() {
                @Override public void set(boolean on) {
                    try { Settings.Global.putInt(cr, Settings.Global.AUTO_TIME, on ? 1 : 0); }
                    catch (Exception e) { h.toast(I18n.t("save_failed")); }
                }
            }));
            l.add(SetScreen.toggle(I18n.t("set_24h"), TimeFmt.is24() ? "13:00" : TimeFmt.hm(13, 0), TimeFmt.is24(), new SetScreen.Toggle() {
                @Override public void set(boolean on) { TimeFmt.set24(ctx, on); }
            }));
            l.add(SetScreen.action(I18n.t("set_date_time"), I18n.t("set_opens_stock"), stock(h, Settings.ACTION_DATE_SETTINGS)));
            l.add(SetScreen.choice(I18n.t("set_language"), I18n.NAMES, java.util.Arrays.asList(I18n.LANGS).indexOf(I18n.lang()),
                    new SetScreen.Choice() {
                        @Override public void pick(int i) { h.setLanguage(I18n.LANGS[i]); }
                    }));
            l.add(SetScreen.action(I18n.t("set_sys_language"), I18n.t("set_opens_stock"), stock(h, Settings.ACTION_LOCALE_SETTINGS)));
            l.add(SetScreen.page(I18n.t("set_storage"), storageSummary(), I18n.t("set_storage"), STORAGE));
            l.add(SetScreen.page(I18n.t("set_about"), Build.MODEL + " · Android " + Build.VERSION.RELEASE, I18n.t("set_about"), ABOUT));
            l.add(SetScreen.action(I18n.t("set_apps"), I18n.t("set_opens_stock"), stock(h, Settings.ACTION_APPLICATION_SETTINGS)));
            return l;
        }
    };

    static String size(long b) { return FileDraw.size(b); }

    static String storageSummary() {
        StatFs s = new StatFs(Environment.getExternalStorageDirectory().getPath());
        return size(s.getAvailableBytes()) + " " + I18n.t("set_free") + " / " + size(s.getTotalBytes());
    }

    static final SetScreen.Builder STORAGE = new SetScreen.Builder() {
        @Override public List<SetScreen.Item> build(SetScreen p) {
            List<SetScreen.Item> l = new ArrayList<>();
            StatFs ext = new StatFs(Environment.getExternalStorageDirectory().getPath());
            StatFs data = new StatFs(Environment.getDataDirectory().getPath());
            StatFs sys = new StatFs(Environment.getRootDirectory().getPath());
            l.add(SetScreen.info(I18n.t("set_storage_internal"), size(ext.getAvailableBytes()) + " " + I18n.t("set_free")
                    + " / " + size(ext.getTotalBytes())));
            l.add(SetScreen.info(I18n.t("set_storage_apps"), size(data.getAvailableBytes()) + " " + I18n.t("set_free")
                    + " / " + size(data.getTotalBytes())));
            l.add(SetScreen.info(I18n.t("set_storage_system"), size(sys.getTotalBytes() - sys.getAvailableBytes()) + " / "
                    + size(sys.getTotalBytes())));
            java.io.File sd = FilesScreen.sdCard();
            if (sd != null) {
                StatFs sf = new StatFs(sd.getPath());
                l.add(SetScreen.info(I18n.t("files_sd"), size(sf.getAvailableBytes()) + " " + I18n.t("set_free") + " / "
                        + size(sf.getTotalBytes())));
            }
            android.app.ActivityManager am = (android.app.ActivityManager) p.host().getContext().getSystemService(Context.ACTIVITY_SERVICE);
            android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            l.add(SetScreen.info(I18n.t("set_ram"), size(mi.availMem) + " " + I18n.t("set_free")));
            final ScreenView h = p.host();
            l.add(SetScreen.action(I18n.t("files_root"), I18n.t("set_open_files"), new Runnable() {
                @Override public void run() { h.push(new FilesScreen(h, FilesScreen.root())); }
            }));
            return l;
        }
    };

    static final SetScreen.Builder ABOUT = new SetScreen.Builder() {
        @Override public List<SetScreen.Item> build(SetScreen p) {
            Context ctx = p.host().getContext();
            List<SetScreen.Item> l = new ArrayList<>();
            l.add(SetScreen.info(I18n.t("set_model"), Build.MANUFACTURER + " " + Build.MODEL));
            l.add(SetScreen.info("Android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"));
            l.add(SetScreen.info(I18n.t("set_build"), Build.DISPLAY));
            TelephonyManager tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
            String imei = tm.getDeviceId();
            l.add(SetScreen.info("IMEI", imei == null ? "-" : imei));
            String num = tm.getLine1Number();
            l.add(SetScreen.info(I18n.t("set_number"), num == null || num.isEmpty() ? "-" : num));
            WifiManager wm = (WifiManager) ctx.getSystemService(Context.WIFI_SERVICE);
            WifiInfo wi = wm.getConnectionInfo();
            if (wi != null) {
                int ip = wi.getIpAddress();
                l.add(SetScreen.info(I18n.t("set_ip"), ip == 0 ? "-" : String.format(Locale.US, "%d.%d.%d.%d",
                        ip & 0xFF, (ip >> 8) & 0xFF, (ip >> 16) & 0xFF, (ip >> 24) & 0xFF)));
                l.add(SetScreen.info("Wi-Fi MAC", wi.getMacAddress() == null ? "-" : wi.getMacAddress()));
            }
            long up = SystemClock.elapsedRealtime() / 1000;
            l.add(SetScreen.info(I18n.t("set_uptime"), String.format(Locale.US, "%d:%02d:%02d", up / 3600, (up / 60) % 60, up % 60)));
            String ver = "?";
            try { ver = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionCode + ""; } catch (Exception ignored) { }
            l.add(SetScreen.info(I18n.t("set_launcher_ver"), ver));
            return l;
        }
    };
}

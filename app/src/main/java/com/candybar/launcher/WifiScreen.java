package com.candybar.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Wi-Fi networks: scan results (strongest first, connected on top) with signal and lock; centre connects
 * (saved network, open network, or asks the password with TT9). Options: rescan, forget.
 */
public final class WifiScreen extends Screen {
    /** One visible network (deduplicated by SSID, strongest BSSID kept). */
    static final class Net {
        final String ssid, caps;
        final int level;            // 0..4
        boolean connected;
        int savedId = -1;

        Net(String ssid, String caps, int level) {
            this.ssid = ssid;
            this.caps = caps == null ? "" : caps;
            this.level = level;
        }

        boolean secured() { return caps.contains("WEP") || caps.contains("PSK") || caps.contains("EAP"); }
        boolean wep() { return caps.contains("WEP"); }
    }

    private final WifiDraw draw = new WifiDraw();
    private List<Net> nets = new ArrayList<>();
    private int selected = 0, first = 0;
    private String status = "";

    private final BroadcastReceiver rx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { reload(); }
    };

    public WifiScreen(ScreenView host) { super(host); }

    private WifiManager wm() { return (WifiManager) host.getContext().getSystemService(Context.WIFI_SERVICE); }

    @Override public String title() { return I18n.t("set_wifi_networks"); }
    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String centerSoftkey() { return nets.isEmpty() ? null : I18n.t("set_connect"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onShow() {
        IntentFilter f = new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
        f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        host.getContext().registerReceiver(rx, f);
        if (!wm().isWifiEnabled()) wm().setWifiEnabled(true);
        wm().startScan();
        reload();
    }

    @Override public void onHide() {
        try { host.getContext().unregisterReceiver(rx); } catch (Exception ignored) { }
    }

    private void reload() {
        WifiManager wm = wm();
        String keep = selected < nets.size() ? nets.get(selected).ssid : null;
        List<Net> out = new ArrayList<>();
        WifiInfo wi = wm.getConnectionInfo();
        String cur = wi != null && wi.getSSID() != null ? wi.getSSID().replace("\"", "") : null;
        List<WifiConfiguration> saved = wm.getConfiguredNetworks();
        List<ScanResult> scan = wm.getScanResults();
        if (scan != null) for (ScanResult r : scan) {
            if (r.SSID == null || r.SSID.isEmpty()) continue;
            Net existing = null;
            for (Net n : out) if (n.ssid.equals(r.SSID)) existing = n;
            int lvl = WifiManager.calculateSignalLevel(r.level, 5);
            if (existing != null && existing.level >= lvl) continue;
            if (existing != null) out.remove(existing);
            Net n = new Net(r.SSID, r.capabilities, lvl);
            n.connected = r.SSID.equals(cur) && wi.getNetworkId() >= 0;
            if (saved != null) for (WifiConfiguration c : saved) {
                if (c.SSID != null && c.SSID.replace("\"", "").equals(r.SSID)) n.savedId = c.networkId;
            }
            out.add(n);
        }
        Collections.sort(out, new Comparator<Net>() {
            @Override public int compare(Net a, Net b) {
                if (a.connected != b.connected) return a.connected ? -1 : 1;
                return b.level - a.level;
            }
        });
        nets = out;
        selected = 0;
        for (int i = 0; i < nets.size(); i++) if (nets.get(i).ssid.equals(keep)) selected = i;
        status = !wm.isWifiEnabled() ? I18n.t("wifi_off") : nets.isEmpty() ? I18n.t("set_scanning") : "";
        host.invalidate();
    }

    @Override
    public void draw(Canvas c, Rect content) {
        int rows = WifiDraw.rows(content);
        if (selected < first) first = selected;
        if (selected >= first + rows) first = selected - rows + 1;
        draw.drawList(host.shell(), c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, nets, selected, first, status);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        int n = nets.size();
        switch (key) {
            case Keys.UP: if (n > 0) selected = (selected - 1 + n) % n; return true;
            case Keys.DOWN: if (n > 0) selected = (selected + 1) % n; return true;
            case Keys.SELECT: if (n > 0) connect(nets.get(selected)); return true;
            case Keys.LSK: options(); return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }

    private void options() {
        final Net cur = selected < nets.size() ? nets.get(selected) : null;
        List<String> l = new ArrayList<>();
        l.add(I18n.t("set_rescan"));
        if (cur != null && cur.savedId >= 0) l.add(I18n.t("set_forget"));
        if (cur != null) l.add(I18n.t("set_connect_pw"));
        final String[] items = l.toArray(new String[0]);
        host.showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                String it = items[i];
                if (it.equals(I18n.t("set_rescan"))) { wm().startScan(); host.toast(I18n.t("set_scanning")); }
                else if (it.equals(I18n.t("set_forget"))) { wm().removeNetwork(cur.savedId); wm().saveConfiguration(); reload(); }
                else askPassword(cur);
            }
        }));
    }

    private void connect(Net n) {
        if (n.connected) { host.toast(I18n.t("set_connected")); return; }
        if (n.savedId >= 0) {
            wm().enableNetwork(n.savedId, true);
            wm().reconnect();
            host.toast(I18n.t("set_connecting") + ": " + n.ssid);
            return;
        }
        if (!n.secured()) { add(n, null); return; }
        askPassword(n);
    }

    private void askPassword(final Net n) {
        TextPrompt.show(host.getContext(), n.ssid, "", TextPrompt.PASSWORD, I18n.t("set_connect"), new TextPrompt.OnText() {
            @Override public void onText(String pw) { if (!pw.isEmpty()) add(n, pw); }
        });
    }

    /** Saves a new network configuration and connects to it. */
    private void add(Net n, String pw) {
        WifiConfiguration c = new WifiConfiguration();
        c.SSID = "\"" + n.ssid + "\"";
        if (pw == null) {
            c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
        } else if (n.wep()) {
            c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
            c.allowedAuthAlgorithms.set(WifiConfiguration.AuthAlgorithm.OPEN);
            c.allowedAuthAlgorithms.set(WifiConfiguration.AuthAlgorithm.SHARED);
            c.wepKeys[0] = pw.matches("[0-9A-Fa-f]{10}|[0-9A-Fa-f]{26}") ? pw : "\"" + pw + "\"";
            c.wepTxKeyIndex = 0;
        } else {
            c.preSharedKey = "\"" + pw + "\"";
        }
        if (n.savedId >= 0) wm().removeNetwork(n.savedId);
        int id = wm().addNetwork(c);
        if (id < 0) { host.toast(I18n.t("save_failed")); return; }
        wm().saveConfiguration();
        wm().enableNetwork(id, true);
        wm().reconnect();
        host.toast(I18n.t("set_connecting") + ": " + n.ssid);
    }
}

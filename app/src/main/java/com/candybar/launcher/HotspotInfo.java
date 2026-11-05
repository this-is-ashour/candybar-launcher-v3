package com.candybar.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.FileReader;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Hotspot session details: connected devices (name, IP, MAC from dnsmasq's leases + the ARP table), each device's
 * traffic (an iptables accounting chain "candybar_ap" in FORWARD with one counter per direction and IP), the phone's
 * address on the hotspot, and the session's mobile data (mobile byte counters since the hotspot came on).
 */
public final class HotspotInfo {
    public static final class Client {
        public final String ip, mac, name;
        public final boolean online;     // in the ARP table as reachable
        public final long down, up;      // bytes to / from the device this session

        Client(String ip, String mac, String name, boolean online, long down, long up) {
            this.ip = ip;
            this.mac = mac;
            this.name = name;
            this.online = online;
            this.down = down;
            this.up = up;
        }
    }

    private static final String CHAIN = "candybar_ap";
    private static final String PREF_RX = "ap_session_rx", PREF_TX = "ap_session_tx", PREF_START = "ap_session_start";

    private HotspotInfo() { }

    // ---------------------------------------------------------------- session

    /** Hotspot came on: remember the mobile counters and the time, zero the per-device counters. */
    static void sessionStart(Context c) {
        long[] m = mobileBytes();
        prefs(c).edit().putLong(PREF_RX, m[0]).putLong(PREF_TX, m[1])
                .putLong(PREF_START, System.currentTimeMillis()).apply();
        new Thread(new Runnable() {
            @Override public void run() { RootFs.run("iptables -F " + CHAIN + " 2>/dev/null; true"); }
        }).start();
    }

    /** Mobile bytes {down, up} since the hotspot came on (the phone's own traffic included). */
    public static long[] sessionBytes(Context c) {
        SharedPreferences p = prefs(c);
        long[] m = mobileBytes();
        long rx = Math.max(0, m[0] - p.getLong(PREF_RX, m[0]));
        long tx = Math.max(0, m[1] - p.getLong(PREF_TX, m[1]));
        return new long[]{rx, tx};
    }

    /**
     * Mobile interface byte counters {rx, tx} from /proc/net/dev (the rmnet_data* interfaces). TrafficStats can't
     * be used: its per-socket accounting (xt_qtaguid) leaves out forwarded hotspot traffic going up (~1% of it).
     */
    static long[] mobileBytes() {
        long rx = 0, tx = 0;
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/net/dev"))) {
            for (String l; (l = r.readLine()) != null; ) {
                int colon = l.indexOf(':');
                if (colon < 0) continue;
                String name = l.substring(0, colon).trim();
                if (!name.matches("rmnet_data\\d+")) continue;
                String[] f = l.substring(colon + 1).trim().split("\\s+");
                rx += Long.parseLong(f[0]);
                tx += Long.parseLong(f[8]);
            }
        } catch (Exception ignored) { }
        return new long[]{rx, tx};
    }

    public static long sessionStartMs(Context c) { return prefs(c).getLong(PREF_START, 0); }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("candybar", Context.MODE_PRIVATE); }

    // ---------------------------------------------------------------- devices

    /** Devices that got an address this session (root: leases file, iptables). Background thread. */
    static List<Client> clients() {
        // one root call: leases, accounting chain (created and hooked on first use), its counters
        String out = RootFs.out("cat /data/misc/dhcp/dnsmasq.leases 2>/dev/null; echo '--'; "
                + "iptables -N " + CHAIN + " 2>/dev/null; iptables -C FORWARD -j " + CHAIN + " 2>/dev/null || iptables -I FORWARD -j " + CHAIN + "; "
                + "iptables -nvx -L " + CHAIN + " 2>/dev/null");
        String[] parts = out.split("\n--\n", 2);
        Map<String, String[]> leases = new HashMap<>();   // ip -> {mac, name}
        for (String l : parts[0].split("\n")) {
            String[] f = l.trim().split("\\s+");   // expiry mac ip name clientid
            if (f.length >= 4) leases.put(f[2], new String[]{f[1], "*".equals(f[3]) ? null : f[3]});
        }
        Map<String, long[]> bytes = new HashMap<>();   // ip -> {down, up}
        List<String> counted = new ArrayList<>();
        if (parts.length > 1) for (String l : parts[1].split("\n")) {
            String[] f = l.trim().split("\\s+");   // pkts bytes target prot opt in out source destination
            if (f.length < 9 || !f[0].matches("\\d+")) continue;
            long b = Long.parseLong(f[1]);
            String src = f[f.length - 2], dst = f[f.length - 1];
            if (!"0.0.0.0/0".equals(src)) { get(bytes, src)[1] += b; counted.add("s" + src); }
            if (!"0.0.0.0/0".equals(dst)) { get(bytes, dst)[0] += b; counted.add("d" + dst); }
        }
        Map<String, String> arpMac = new HashMap<>();
        List<String> online = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/net/arp"))) {
            r.readLine();
            for (String l; (l = r.readLine()) != null; ) {
                String[] f = l.trim().split("\\s+");   // IP HWtype Flags HWaddress Mask Device
                if (f.length < 6 || f[5].startsWith("rmnet")) continue;
                arpMac.put(f[0], f[3]);
                if ("0x2".equals(f[2])) online.add(f[0]);
            }
        } catch (Exception ignored) { }

        List<String> ips = new ArrayList<>(leases.keySet());
        for (String ip : online) if (!ips.contains(ip)) ips.add(ip);
        // counters for devices not yet counted (added once; the chain is zeroed when the hotspot comes on)
        StringBuilder add = new StringBuilder();
        for (String ip : ips) {
            if (!counted.contains("s" + ip)) add.append("iptables -A ").append(CHAIN).append(" -s ").append(ip).append(" -j RETURN; ");
            if (!counted.contains("d" + ip)) add.append("iptables -A ").append(CHAIN).append(" -d ").append(ip).append(" -j RETURN; ");
        }
        if (add.length() > 0) RootFs.run(add.toString());

        List<Client> list = new ArrayList<>();
        for (String ip : ips) {
            String[] le = leases.get(ip);
            String mac = le != null ? le[0] : arpMac.get(ip);
            long[] b = bytes.containsKey(ip) ? bytes.get(ip) : new long[2];
            list.add(new Client(ip, mac, le != null ? le[1] : null, online.contains(ip), b[0], b[1]));
        }
        Collections.sort(list, new java.util.Comparator<Client>() {
            @Override public int compare(Client a, Client b) {
                if (a.online != b.online) return a.online ? -1 : 1;
                return a.ip.compareTo(b.ip);
            }
        });
        return list;
    }

    private static long[] get(Map<String, long[]> m, String k) {
        long[] v = m.get(k);
        if (v == null) m.put(k, v = new long[2]);
        return v;
    }

    /** The phone's own address on the hotspot (the access point interface), or null. */
    public static String hostIp() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                String n = ni.getName();
                if (!(n.startsWith("wlan") || n.startsWith("ap") || n.startsWith("softap"))) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) return a.getHostAddress();
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    // ---------------------------------------------------------------- formatting

    /** "850 B", "12 KB", "1.2 MB", "2.31 GB". */
    public static String size(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return (b / 1024) + " KB";
        if (b < 1024L * 1024 * 1024) return String.format(Locale.US, "%.1f MB", b / 1048576f);
        return String.format(Locale.US, "%.2f GB", b / 1073741824f);
    }

    /** Session length "1:05" (h:mm) or "12 dk / min". */
    public static String duration(long ms) {
        long m = ms / 60000;
        return m >= 60 ? String.format(Locale.US, "%d:%02d", m / 60, m % 60) : m + " " + I18n.t("set_min");
    }

    static long now() { return SystemClock.elapsedRealtime(); }
}

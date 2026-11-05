package com.candybar.launcher.contacts;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Tolerant vCard 2.1 / 3.0 / 4.0 reader (pure Java). Written because KitKat's importer chokes on current
 * contacts.google.com exports (PHOTO given as an https URL, "\:" escapes, item groups with X-ABLabel).
 * Photos are skipped.
 */
public final class VCard {
    private VCard() { }

    public static List<Card> parse(String text) {
        List<Card> out = new ArrayList<>();
        List<String> lines = unfold(text);
        Card card = null;
        Map<String, String> groupLabels = new HashMap<>();   // item1 -> X-ABLabel
        List<Object[]> grouped = new ArrayList<>();            // {group, Item or Address} waiting for labels
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.trim().isEmpty()) continue;
            int colon = valueColon(line);
            if (colon < 0) continue;
            String head = line.substring(0, colon), value = line.substring(colon + 1);
            String[] hp = splitUnquoted(head, ';');
            String name = hp[0], group = null;
            int dot = name.lastIndexOf('.');
            if (dot >= 0) { group = name.substring(0, dot).toLowerCase(Locale.US); name = name.substring(dot + 1); }
            name = name.toUpperCase(Locale.US);
            Map<String, List<String>> params = params(hp);

            // quoted-printable (vCard 2.1) can continue with "=" at line end
            if (has(params, "ENCODING", "QUOTED-PRINTABLE") || params.containsKey("QUOTED-PRINTABLE")) {
                while (value.endsWith("=") && i + 1 < lines.size()) value = value.substring(0, value.length() - 1) + lines.get(++i);
                value = decodeQp(value, charset(params));
            }

            if (name.equals("BEGIN") && value.trim().equalsIgnoreCase("VCARD")) {
                card = new Card();
                groupLabels.clear();
                grouped.clear();
                continue;
            }
            if (card == null) continue;
            if (name.equals("END") && value.trim().equalsIgnoreCase("VCARD")) {
                for (Object[] g : grouped) applyGroupLabel(card, (String) g[0], g[1], groupLabels);
                if (!card.isEmpty()) out.add(card);
                card = null;
                continue;
            }
            switch (name) {
                case "FN": card.formattedName = unescape(value); break;
                case "N": {
                    String[] p = splitUnquoted(value, ';');
                    card.family = part(p, 0);
                    card.given = part(p, 1);
                    card.middle = part(p, 2);
                    card.prefix = part(p, 3);
                    card.suffix = part(p, 4);
                    break;
                }
                case "NICKNAME": card.nickname = unescape(value); break;
                case "ORG": {
                    String[] p = splitUnquoted(value, ';');
                    StringBuilder sb = new StringBuilder();
                    for (String s : p) {
                        String u = unescape(s).trim();
                        if (u.isEmpty()) continue;
                        if (sb.length() > 0) sb.append(", ");
                        sb.append(u);
                    }
                    card.org = sb.length() > 0 ? sb.toString() : null;
                    break;
                }
                case "TITLE": card.title = unescape(value); break;
                case "NOTE": card.note = unescape(value); break;
                case "BDAY": card.birthday = value.trim(); break;
                case "TEL": {
                    String v = unescape(value).trim();
                    if (v.toLowerCase(Locale.US).startsWith("tel:")) v = v.substring(4);
                    if (v.isEmpty()) break;
                    Card.Item it = new Card.Item(phoneKind(params), null, v);
                    card.phones.add(it);
                    if (group != null) grouped.add(new Object[]{group, it});
                    break;
                }
                case "EMAIL": {
                    String v = unescape(value).trim();
                    if (v.isEmpty()) break;
                    Card.Item it = new Card.Item(kind(params), null, v);
                    card.emails.add(it);
                    if (group != null) grouped.add(new Object[]{group, it});
                    break;
                }
                case "URL": {
                    String v = unescape(value).trim();
                    if (v.isEmpty()) break;
                    Card.Item it = new Card.Item(kind(params), null, v);
                    card.urls.add(it);
                    if (group != null) grouped.add(new Object[]{group, it});
                    break;
                }
                case "ADR": {
                    String[] p = splitUnquoted(value, ';');
                    Card.Address a = new Card.Address();
                    a.kind = kind(params);
                    a.poBox = part(p, 0);
                    a.extended = part(p, 1);
                    a.street = part(p, 2);
                    a.city = part(p, 3);
                    a.region = part(p, 4);
                    a.postcode = part(p, 5);
                    a.country = part(p, 6);
                    List<String> lbl = params.get("LABEL");
                    if (lbl != null && !lbl.isEmpty()) a.formatted = unescape(lbl.get(0));
                    card.addresses.add(a);
                    if (group != null) grouped.add(new Object[]{group, a});
                    break;
                }
                case "PHOTO": {
                    String v = value.trim();
                    if (v.toLowerCase(Locale.US).startsWith("http")) {
                        card.photoUrl = unescape(v);
                    } else if (has(params, "ENCODING", "b") || has(params, "ENCODING", "BASE64") || v.startsWith("data:")) {
                        if (v.startsWith("data:") && v.contains(",")) v = v.substring(v.indexOf(',') + 1);
                        try {
                            card.photo = base64(v);
                        } catch (Exception ignored) { }
                    }
                    break;
                }
                case "X-ABLABEL":
                    if (group != null) groupLabels.put(group, cleanLabel(unescape(value)));
                    break;
                default:
                    break;   // PHOTO (URL or base64), CATEGORIES, PRODID, REV, UID, X-…: ignored
            }
        }
        return out;
    }

    private static void applyGroupLabel(Card c, String group, Object target, Map<String, String> labels) {
        String l = labels.get(group);
        if (l == null) return;
        if (target instanceof Card.Item) {
            Card.Item it = (Card.Item) target;
            Card.Item relabelled = new Card.Item(it.kind, l, it.value);
            for (List<Card.Item> list : new List[]{c.phones, c.emails, c.urls}) {
                int idx = list.indexOf(it);
                if (idx >= 0) list.set(idx, relabelled);
            }
        } else if (target instanceof Card.Address) {
            ((Card.Address) target).label = l;
        }
    }

    /** Apple/Google wrap standard labels as "_$!<Mobile>!$_". */
    static String cleanLabel(String l) {
        if (l == null) return null;
        String s = l.trim();
        if (s.startsWith("_$!<") && s.endsWith(">!$_")) s = s.substring(4, s.length() - 4);
        return s.isEmpty() ? null : s;
    }

    // ---------------------------------------------------------------- lexing

    /** Joins folded lines (CRLF/LF followed by space or tab). */
    static List<String> unfold(String text) {
        String t = text.replace("\r\n", "\n").replace('\r', '\n');
        if (t.startsWith("﻿")) t = t.substring(1);
        List<String> out = new ArrayList<>();
        for (String l : t.split("\n", -1)) {
            if ((l.startsWith(" ") || l.startsWith("\t")) && !out.isEmpty()) {
                out.set(out.size() - 1, out.get(out.size() - 1) + l.substring(1));
            } else {
                out.add(l);
            }
        }
        return out;
    }

    /** First ':' outside a quoted parameter value. */
    private static int valueColon(String line) {
        boolean q = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') q = !q;
            else if (c == ':' && !q) return i;
        }
        return -1;
    }

    /** Splits on sep, ignoring backslash-escaped separators and quoted text. */
    static String[] splitUnquoted(String s, char sep) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean q = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) { cur.append(c).append(s.charAt(++i)); continue; }
            if (c == '"') q = !q;
            if (c == sep && !q) { out.add(cur.toString()); cur.setLength(0); continue; }
            cur.append(c);
        }
        out.add(cur.toString());
        return out.toArray(new String[0]);
    }

    /** Parameters: TYPE=a,b ; type=a ; bare 2.1 types (HOME, CELL, PREF, QUOTED-PRINTABLE…). Keys upper-cased. */
    private static Map<String, List<String>> params(String[] hp) {
        Map<String, List<String>> m = new HashMap<>();
        for (int i = 1; i < hp.length; i++) {
            String p = hp[i];
            int eq = p.indexOf('=');
            String k = eq < 0 ? "TYPE" : p.substring(0, eq).trim().toUpperCase(Locale.US);
            String v = eq < 0 ? p : p.substring(eq + 1);
            if (eq < 0 && p.equalsIgnoreCase("QUOTED-PRINTABLE")) k = "ENCODING";
            List<String> l = m.get(k);
            if (l == null) m.put(k, l = new ArrayList<>());
            for (String x : v.split(",")) l.add(x.replace("\"", "").trim());
        }
        return m;
    }

    private static boolean has(Map<String, List<String>> p, String key, String val) {
        List<String> l = p.get(key);
        if (l == null) return false;
        for (String s : l) if (s.equalsIgnoreCase(val)) return true;
        return false;
    }

    private static String charset(Map<String, List<String>> p) {
        List<String> l = p.get("CHARSET");
        return l == null || l.isEmpty() ? "UTF-8" : l.get(0);
    }

    private static String phoneKind(Map<String, List<String>> p) {
        if (has(p, "TYPE", "FAX")) return has(p, "TYPE", "WORK") ? "workfax" : has(p, "TYPE", "HOME") ? "homefax" : "fax";
        if (has(p, "TYPE", "CELL") || has(p, "TYPE", "MOBILE")) return "cell";
        if (has(p, "TYPE", "PAGER")) return "pager";
        if (has(p, "TYPE", "MAIN")) return "main";
        if (has(p, "TYPE", "WORK")) return "work";
        if (has(p, "TYPE", "HOME")) return "home";
        return "other";
    }

    private static String kind(Map<String, List<String>> p) {
        if (has(p, "TYPE", "HOME")) return "home";
        if (has(p, "TYPE", "WORK")) return "work";
        return "other";
    }

    private static String part(String[] p, int i) {
        if (i >= p.length) return null;
        String s = unescape(p[i]).trim();
        return s.isEmpty() ? null : s;
    }

    /** vCard escapes: \n \N \, \; \\ and the non-standard \: that Google writes. */
    static String unescape(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                if (n == 'n' || n == 'N') sb.append('\n');
                else sb.append(n);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** Minimal base64 decoder (java.util.Base64 is not on Android 4.4; this class must stay pure Java). */
    static byte[] base64(String s) {
        String a = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        int buf = 0, bits = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '=') break;
            int v = a.indexOf(c);
            if (v < 0) continue;   // whitespace from folding
            buf = (buf << 6) | v;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                bo.write((buf >> bits) & 0xFF);
            }
        }
        return bo.toByteArray();
    }

    static String decodeQp(String s, String charset) {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '=' && i + 2 < s.length()) {
                try {
                    bo.write(Integer.parseInt(s.substring(i + 1, i + 3), 16));
                    i += 2;
                    continue;
                } catch (NumberFormatException ignored) { }
            }
            bo.write((byte) c);
        }
        try {
            return new String(bo.toByteArray(), Charset.forName(charset));
        } catch (Exception e) {
            return new String(bo.toByteArray(), Charset.forName("UTF-8"));
        }
    }
}

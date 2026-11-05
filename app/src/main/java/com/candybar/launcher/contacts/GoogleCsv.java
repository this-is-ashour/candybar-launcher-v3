package com.candybar.launcher.contacts;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Google Contacts CSV ("Google CSV" export, 2024+ column names: "First Name", "Phone 1 - Label",
 * "Phone 1 - Value", …; older exports used "Given Name", "Phone 1 - Type"). Several values in one cell
 * are separated by " ::: ". Pure Java.
 */
public final class GoogleCsv {
    private GoogleCsv() { }

    public static List<Card> parse(String text) {
        if (text.startsWith("﻿")) text = text.substring(1);
        List<List<String>> rows = rows(text);
        List<Card> out = new ArrayList<>();
        if (rows.isEmpty()) return out;
        Map<String, Integer> col = new HashMap<>();
        List<String> h = rows.get(0);
        for (int i = 0; i < h.size(); i++) col.put(h.get(i).trim().toLowerCase(Locale.US), i);
        for (int r = 1; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            Card c = new Card();
            c.given = get(row, col, "first name", "given name");
            c.middle = get(row, col, "middle name", "additional name");
            c.family = get(row, col, "last name", "family name");
            c.prefix = get(row, col, "name prefix");
            c.suffix = get(row, col, "name suffix");
            c.formattedName = get(row, col, "name", "file as");
            c.nickname = get(row, col, "nickname");
            c.org = get(row, col, "organization name", "organization 1 - name");
            c.title = get(row, col, "organization title", "organization 1 - title");
            c.birthday = get(row, col, "birthday");
            c.note = get(row, col, "notes");
            String photo = get(row, col, "photo");
            if (photo != null && photo.startsWith("http")) c.photoUrl = photo;
            for (int n = 1; n <= 9; n++) {
                addItems(c.phones, row, col, "phone " + n, true);
                addItems(c.emails, row, col, "e-mail " + n, false);
                addItems(c.urls, row, col, "website " + n, false);
                String formatted = get(row, col, "address " + n + " - formatted");
                String street = get(row, col, "address " + n + " - street");
                String city = get(row, col, "address " + n + " - city");
                if (formatted == null && street == null && city == null) continue;
                Card.Address a = new Card.Address();
                String lbl = label(row, col, "address " + n);
                a.kind = kindOf(lbl);
                a.label = a.kind == null ? lbl : null;
                if (a.kind == null) a.kind = "other";
                a.formatted = formatted;
                a.street = street;
                a.city = city;
                a.poBox = get(row, col, "address " + n + " - po box");
                a.extended = get(row, col, "address " + n + " - extended address");
                a.region = get(row, col, "address " + n + " - region");
                a.postcode = get(row, col, "address " + n + " - postal code");
                a.country = get(row, col, "address " + n + " - country");
                c.addresses.add(a);
            }
            if (!c.isEmpty()) out.add(c);
        }
        return out;
    }

    private static void addItems(List<Card.Item> list, List<String> row, Map<String, Integer> col, String prefix, boolean phone) {
        String v = get(row, col, prefix + " - value");
        if (v == null) return;
        String lbl = label(row, col, prefix);
        String kind = phone ? phoneKind(lbl) : kindOf(lbl);
        String custom = kind == null ? lbl : null;
        if (kind == null) kind = "other";
        for (String one : v.split(" ::: ")) {
            if (!one.trim().isEmpty()) list.add(new Card.Item(kind, custom, one.trim()));
        }
    }

    /** "Phone 1 - Label" (new) or "Phone 1 - Type" (old); the "* " marks the primary value. */
    private static String label(List<String> row, Map<String, Integer> col, String prefix) {
        String l = get(row, col, prefix + " - label", prefix + " - type");
        if (l == null) return null;
        l = l.replace("* ", "").trim();
        int sep = l.indexOf(" ::: ");
        if (sep >= 0) l = l.substring(0, sep);
        return VCard.cleanLabel(l);
    }

    private static String phoneKind(String l) {
        if (l == null) return "other";
        switch (l.toLowerCase(Locale.US)) {
            case "mobile": case "cell": case "cep": return "cell";
            case "home": case "ev": return "home";
            case "work": case "iş": return "work";
            case "main": return "main";
            case "home fax": return "homefax";
            case "work fax": return "workfax";
            case "pager": return "pager";
            case "other": return "other";
            default: return null;
        }
    }

    private static String kindOf(String l) {
        if (l == null) return "other";
        switch (l.toLowerCase(Locale.US)) {
            case "home": case "ev": return "home";
            case "work": case "iş": return "work";
            case "other": return "other";
            default: return null;
        }
    }

    private static String get(List<String> row, Map<String, Integer> col, String... names) {
        for (String n : names) {
            Integer i = col.get(n);
            if (i != null && i < row.size()) {
                String v = row.get(i).trim();
                if (!v.isEmpty()) return v;
            }
        }
        return null;
    }

    /** RFC 4180 rows: quoted fields may contain commas, quotes ("") and newlines. */
    static List<List<String>> rows(String t) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder f = new StringBuilder();
        boolean q = false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (q) {
                if (c == '"') {
                    if (i + 1 < t.length() && t.charAt(i + 1) == '"') { f.append('"'); i++; }
                    else q = false;
                } else {
                    f.append(c);
                }
            } else if (c == '"') {
                q = true;
            } else if (c == ',') {
                row.add(f.toString());
                f.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < t.length() && t.charAt(i + 1) == '\n') i++;
                row.add(f.toString());
                f.setLength(0);
                if (!(row.size() == 1 && row.get(0).isEmpty())) rows.add(row);
                row = new ArrayList<>();
            } else {
                f.append(c);
            }
        }
        if (f.length() > 0 || !row.isEmpty()) {
            row.add(f.toString());
            rows.add(row);
        }
        return rows;
    }
}

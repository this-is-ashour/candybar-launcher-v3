package com.candybar.launcher.contacts;

import java.util.ArrayList;
import java.util.List;

/** One imported contact, format-neutral (filled by {@link VCard} or {@link GoogleCsv}). Pure Java. */
public final class Card {
    /** A typed value: kind is a vCard-ish type ("cell", "home", "work", "main", "fax", "other") or null; label is a custom label. */
    public static final class Item {
        public final String kind, label, value;

        public Item(String kind, String label, String value) {
            this.kind = kind;
            this.label = label;
            this.value = value;
        }

        @Override public String toString() { return (label != null ? label : kind) + "=" + value; }
    }

    /** Postal address parts (vCard ADR order) plus a formatted fallback. */
    public static final class Address {
        public String kind, label, poBox, extended, street, city, region, postcode, country, formatted;
    }

    public String formattedName, given, middle, family, prefix, suffix, nickname;
    public String org, title, note;
    /** Photo: a URL (current Google exports) and/or embedded image bytes (base64 PHOTO in older vCards). */
    public String photoUrl;
    public byte[] photo;
    /** Birthday as written in the source: yyyy-mm-dd, yyyymmdd, --mm-dd or --mmdd. */
    public String birthday;
    public final List<Item> phones = new ArrayList<>();
    public final List<Item> emails = new ArrayList<>();
    public final List<Item> urls = new ArrayList<>();
    public final List<Address> addresses = new ArrayList<>();

    /** Display name: FN, else assembled from the name parts, else org, else first phone/email. */
    public String displayName() {
        if (formattedName != null && !formattedName.trim().isEmpty()) return formattedName.trim();
        StringBuilder sb = new StringBuilder();
        for (String p : new String[]{prefix, given, middle, family, suffix}) {
            if (p != null && !p.trim().isEmpty()) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(p.trim());
            }
        }
        if (sb.length() > 0) return sb.toString();
        if (org != null && !org.trim().isEmpty()) return org.trim();
        if (!phones.isEmpty()) return phones.get(0).value;
        if (!emails.isEmpty()) return emails.get(0).value;
        return "";
    }

    public boolean isEmpty() { return displayName().isEmpty(); }

    /** Birthday normalised to yyyy-mm-dd or --mm-dd (what the Contacts provider expects), or null. */
    public String birthdayIso() {
        if (birthday == null) return null;
        String b = birthday.trim();
        if (b.contains("T")) b = b.substring(0, b.indexOf('T'));
        if (b.matches("\\d{8}")) return b.substring(0, 4) + "-" + b.substring(4, 6) + "-" + b.substring(6);
        if (b.matches("\\d{4}-\\d{2}-\\d{2}")) return b;
        if (b.matches("--\\d{4}")) return "--" + b.substring(2, 4) + "-" + b.substring(4);
        if (b.matches("--\\d{2}-\\d{2}")) return b;
        return b.isEmpty() ? null : b;
    }

    @Override public String toString() {
        return displayName() + " tel" + phones + " mail" + emails + " adr" + addresses.size() + " bday=" + birthdayIso()
                + (note != null ? " note" : "") + (org != null ? " org=" + org : "");
    }
}

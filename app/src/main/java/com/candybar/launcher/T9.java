package com.candybar.launcher;

import java.util.Locale;

/** Keypad search: names as digit strings (Turkish and Arabic letters included), matched by word prefix or number. */
public final class T9 {
    private T9() { }

    /** "Kaan Özcan" -> "5226 69226" (one digit word per name word). */
    public static String encode(String name) {
        StringBuilder sb = new StringBuilder();
        for (char ch : name.toLowerCase(new Locale("tr")).toCharArray()) {
            if (ch == ' ' || ch == '-' || ch == '.' || ch == ',') { sb.append(' '); continue; }
            if (Character.isDigit(ch)) { sb.append(ch); continue; }
            int d = digitOf(ch);
            if (d > 0) sb.append((char) ('0' + d));
        }
        return sb.toString();
    }

    /** A name word starts with the digits, or one of the numbers (digits only) contains them. */
    public static boolean matches(String encodedName, String numberDigits, String typed) {
        for (String w : encodedName.split(" ")) if (w.startsWith(typed)) return true;
        return numberDigits != null && numberDigits.contains(typed);
    }

    public static String digits(String number) { return number == null ? "" : number.replaceAll("[^0-9]", ""); }

    /** Arabic letters on keys 2 to 9, as printed on Arabic keypads. */
    private static final String[] ARABIC = {"بتةث", "اأإآءؤئىٱ", "سشصض", "دذرز", "جحخ", "نهوي", "فقكلم", "طظعغ"};

    private static int digitOf(char ch) {
        for (int i = 0; i < ARABIC.length; i++) if (ARABIC[i].indexOf(ch) >= 0) return i + 2;
        if ("abcç".indexOf(ch) >= 0) return 2;
        if ("def".indexOf(ch) >= 0) return 3;
        if ("ghıiğ".indexOf(ch) >= 0) return 4;
        if ("jkl".indexOf(ch) >= 0) return 5;
        if ("mnoö".indexOf(ch) >= 0) return 6;
        if ("pqrsş".indexOf(ch) >= 0) return 7;
        if ("tuvü".indexOf(ch) >= 0) return 8;
        if ("wxyz".indexOf(ch) >= 0) return 9;
        return 0;
    }
}

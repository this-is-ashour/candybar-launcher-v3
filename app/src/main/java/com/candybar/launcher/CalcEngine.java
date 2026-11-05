package com.candybar.launcher;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Calculator state (pure Java, no Android): the expression typed so far, the number being entered, the result,
 * memory. Evaluates with precedence (× ÷ before + −) in exact decimals; 12 significant digits are shown.
 */
public final class CalcEngine {
    public static final char ADD = '+', SUB = '−', MUL = '×', DIV = '÷';
    static final MathContext MC = new MathContext(20, RoundingMode.HALF_EVEN);
    private static final int SHOWN = 12;

    /** Numbers (BigDecimal) and operators (Character), alternating, number first; the entry is not in it yet. */
    private final List<Object> tokens = new ArrayList<>();
    /** Digits being typed ("" = nothing yet; may hold "-" and "."). */
    private String entry = "";
    /** Last result: shown after "=", used as the first number when an operator follows. */
    private BigDecimal result;
    private BigDecimal memory = BigDecimal.ZERO;
    private String error;
    /** "2 + 3 × 4 =" of the last evaluation, for the line above the result. */
    private String lastExpr = "";
    private char decimal = ',';

    public void setDecimalSeparator(char c) { decimal = c; }

    /** Nothing typed, no result, no error: the right softkey goes back instead of deleting. */
    public boolean isBlank() { return entry.isEmpty() && tokens.isEmpty() && result == null && error == null; }

    public boolean hasMemory() { return memory.signum() != 0; }
    public String error() { return error; }

    // ---------------------------------------------------------------- input

    public void digit(int d) {
        if (error != null) clearAll();
        if (result != null && tokens.isEmpty()) { result = null; lastExpr = ""; }
        String digits = entry.replace("-", "").replace(".", "");
        if (digits.length() >= 15) return;
        if (entry.equals("0")) entry = "";
        else if (entry.equals("-0")) entry = "-";
        entry += d;
    }

    public void point() {
        if (error != null) clearAll();
        if (result != null && tokens.isEmpty()) { result = null; lastExpr = ""; }
        if (entry.contains(".")) return;
        entry += entry.isEmpty() || entry.equals("-") ? "0." : ".";
    }

    /** ± on the entry (or the result). */
    public void negate() {
        if (error != null) return;
        if (entry.isEmpty() && result != null && tokens.isEmpty()) {
            result = result.negate();
            return;
        }
        entry = entry.startsWith("-") ? entry.substring(1) : "-" + entry;
    }

    public void operator(char op) {
        if (error != null) return;
        BigDecimal n = entryValue();
        if (n == null) {
            if (tokens.isEmpty()) {
                tokens.add(result != null ? result : BigDecimal.ZERO);
                lastExpr = "";
            } else if (tokens.get(tokens.size() - 1) instanceof Character) {
                tokens.set(tokens.size() - 1, op);   // change of mind: replace the operator
                return;
            }
        } else {
            tokens.add(n);
        }
        entry = "";
        tokens.add(op);
        result = null;
    }

    /** "=": evaluates; the result stays on screen and can be used further. */
    public void equals() {
        if (error != null) return;
        BigDecimal n = entryValue();
        if (tokens.isEmpty()) {
            if (n != null) { result = n; entry = ""; }
            return;
        }
        List<Object> t = new ArrayList<>(tokens);
        if (n != null) t.add(n);
        else t.remove(t.size() - 1);   // "2 + =" -> "2"
        lastExpr = expression(t) + " =";
        try {
            result = eval(t);
        } catch (ArithmeticException e) {
            error = "div0";
            result = null;
        }
        tokens.clear();
        entry = "";
    }

    /** C: deletes the last character; with nothing typed, drops the last operator; then clears everything. */
    public void backspace() {
        if (error != null) { clearAll(); return; }
        if (!entry.isEmpty()) {
            entry = entry.substring(0, entry.length() - 1);
            if (entry.equals("-")) entry = "";
            return;
        }
        if (!tokens.isEmpty()) {
            tokens.remove(tokens.size() - 1);                  // the operator
            Object last = tokens.remove(tokens.size() - 1);    // the number goes back into the entry
            entry = plain((BigDecimal) last);
            return;
        }
        clearAll();
    }

    public void clearAll() {
        tokens.clear();
        entry = "";
        result = null;
        error = null;
        lastExpr = "";
    }

    // ---------------------------------------------------------------- functions on the current value

    /** The number on screen: the entry, else the result, else 0. */
    private BigDecimal current() {
        BigDecimal n = entryValue();
        return n != null ? n : result != null && tokens.isEmpty() ? result : BigDecimal.ZERO;
    }

    private void replaceCurrent(BigDecimal v, String label) {
        if (!entry.isEmpty() || !tokens.isEmpty()) {
            entry = plain(v);
        } else {
            lastExpr = label;
            result = v;
        }
    }

    /** %: "a + b %" -> b percent of a; alone -> /100. */
    public void percent() {
        if (error != null) return;
        BigDecimal b = current();
        BigDecimal v = b.divide(BigDecimal.valueOf(100), MC);
        if (tokens.size() >= 2) {
            char op = (Character) tokens.get(tokens.size() - 1);
            if (op == ADD || op == SUB) v = ((BigDecimal) tokens.get(tokens.size() - 2)).multiply(v, MC);
        }
        replaceCurrent(v, format(b) + "% =");
    }

    public void sqrt() {
        if (error != null) return;
        BigDecimal b = current();
        if (b.signum() < 0) { error = "domain"; return; }
        replaceCurrent(new BigDecimal(Math.sqrt(b.doubleValue()), MC), "√" + format(b) + " =");
    }

    public void square() {
        if (error != null) return;
        BigDecimal b = current();
        replaceCurrent(b.multiply(b, MC), format(b) + "² =");
    }

    public void reciprocal() {
        if (error != null) return;
        BigDecimal b = current();
        if (b.signum() == 0) { error = "div0"; return; }
        replaceCurrent(BigDecimal.ONE.divide(b, MC), "1/" + format(b) + " =");
    }

    public void memoryAdd(boolean minus) {
        if (error != null) return;
        memory = minus ? memory.subtract(current(), MC) : memory.add(current(), MC);
    }

    public void memoryRecall() {
        if (error != null) clearAll();
        if (result != null && tokens.isEmpty()) { result = null; lastExpr = ""; }
        entry = plain(memory);
    }

    public void memoryClear() { memory = BigDecimal.ZERO; }

    // ---------------------------------------------------------------- display

    /** The upper line: the expression being built, or the last "… =". */
    public String expressionLine() {
        if (!tokens.isEmpty()) return expression(tokens);
        return lastExpr;
    }

    /** The big number: the entry as typed, the result, or 0. */
    public String displayLine() {
        if (error != null) return null;
        if (!entry.isEmpty()) return typed(entry);
        if (result != null && tokens.isEmpty()) return format(result);
        return "0";
    }

    private BigDecimal entryValue() {
        if (entry.isEmpty() || entry.equals("-")) return null;
        String e = entry.endsWith(".") ? entry.substring(0, entry.length() - 1) : entry;
        return new BigDecimal(e);
    }

    private String expression(List<Object> t) {
        StringBuilder b = new StringBuilder();
        for (Object o : t) {
            if (b.length() > 0) b.append(' ');
            b.append(o instanceof BigDecimal ? format((BigDecimal) o) : String.valueOf(o));
        }
        return b.toString();
    }

    /** Precedence: first × and ÷, then + and − (left to right). */
    static BigDecimal eval(List<Object> t) {
        List<Object> s = new ArrayList<>();
        s.add(t.get(0));
        for (int i = 1; i + 1 < t.size(); i += 2) {
            char op = (Character) t.get(i);
            BigDecimal n = (BigDecimal) t.get(i + 1);
            if (op == MUL || op == DIV) {
                BigDecimal a = (BigDecimal) s.remove(s.size() - 1);
                s.add(op == MUL ? a.multiply(n, MC) : a.divide(n, MC));
            } else {
                s.add(op);
                s.add(n);
            }
        }
        BigDecimal r = (BigDecimal) s.get(0);
        for (int i = 1; i + 1 < s.size(); i += 2) {
            BigDecimal n = (BigDecimal) s.get(i + 1);
            r = (Character) s.get(i) == ADD ? r.add(n, MC) : r.subtract(n, MC);
        }
        return r;
    }

    // ---------------------------------------------------------------- number formatting

    private static String plain(BigDecimal v) {
        BigDecimal r = v.round(new MathContext(SHOWN, RoundingMode.HALF_EVEN)).stripTrailingZeros();
        String s = r.toPlainString();
        return s.equals("-0") ? "0" : s;
    }

    /** Grouped with the locale's separators ("1.234,5" in Turkish); scientific beyond 12 digits. */
    public String format(BigDecimal v) {
        BigDecimal r = v.round(new MathContext(SHOWN, RoundingMode.HALF_EVEN)).stripTrailingZeros();
        if (r.signum() == 0) return "0";
        int intDigits = r.precision() - r.scale();
        if (intDigits > SHOWN || intDigits < -5) {   // too big / too small: 1,23456789E+15
            String m = r.unscaledValue().abs().toString();
            int exp = intDigits - 1;
            String mant = m.substring(0, 1) + (m.length() > 1 ? decimal + m.substring(1, Math.min(m.length(), 9)) : "");
            return (r.signum() < 0 ? "-" : "") + mant + "E" + (exp >= 0 ? "+" : "") + exp;
        }
        return typed(r.toPlainString());
    }

    /** Puts thousands separators into a plain number string as typed ("-1234.5" -> "-1.234,5"). */
    private String typed(String s) {
        boolean neg = s.startsWith("-");
        if (neg) s = s.substring(1);
        int dot = s.indexOf('.');
        String ip = dot < 0 ? s : s.substring(0, dot), fp = dot < 0 ? null : s.substring(dot + 1);
        char group = decimal == ',' ? '.' : ',';
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < ip.length(); i++) {
            if (i > 0 && (ip.length() - i) % 3 == 0) b.append(group);
            b.append(ip.charAt(i));
        }
        if (fp != null) b.append(decimal).append(fp);
        return (neg ? "-" : "") + b;
    }
}

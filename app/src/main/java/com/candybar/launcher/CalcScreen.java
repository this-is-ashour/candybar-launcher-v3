package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;

/**
 * Calculator (keypad phone style): digits on the number keys, operators on the joystick (up +, down −, left ×,
 * right ÷), centre =, # decimal point, * ±, right softkey deletes (nothing left: back). Options: %, √, x², 1/x, memory, clear.
 * The joystick cross is drawn under the display, the operator just chosen lights up.
 */
public final class CalcScreen extends Screen {
    private final CalcEngine e = new CalcEngine();
    private final TextPaint tp = new TextPaint(Fonts.TEXT);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private char lit;          // operator highlighted on the cross (until a digit is typed)
    private long litUntil;     // "=" flash

    public CalcScreen(ScreenView host) {
        super(host);
        e.setDecimalSeparator(I18n.TR.equals(I18n.lang()) ? ',' : '.');
    }

    @Override public String title() { return I18n.t("calc_title"); }
    /** Sums are written left to right in Arabic too. */
    @Override public boolean mirrors() { return false; }
    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String centerSoftkey() { return "="; }
    /** No C key on this phone: like the dialer, the right softkey deletes while there is something to delete. */
    @Override public String rightSoftkey() { return e.isBlank() ? I18n.t("back") : I18n.t("clear"); }

    @Override
    public boolean onKey(int key, int keyCode) {
        switch (key) {
            case Keys.DIGIT: e.digit(keyCode - KeyEvent.KEYCODE_0); lit = 0; return true;
            case Keys.POUND: e.point(); lit = 0; return true;
            case Keys.STAR: e.negate(); return true;
            case Keys.UP: op(CalcEngine.ADD); return true;
            case Keys.DOWN: op(CalcEngine.SUB); return true;
            case Keys.LEFT: op(CalcEngine.MUL); return true;
            case Keys.RIGHT: op(CalcEngine.DIV); return true;
            case Keys.SELECT:
                e.equals();
                lit = '=';
                litUntil = System.currentTimeMillis() + 400;
                host.postInvalidateDelayed(420);
                return true;
            case Keys.CLEAR: e.backspace(); lit = 0; return true;
            case Keys.LSK: options(); return true;
            case Keys.RSK:
                if (e.isBlank()) host.pop();
                else { e.backspace(); lit = 0; }
                return true;
            default: return false;
        }
    }

    private void op(char o) {
        e.operator(o);
        if (e.error() == null) lit = o;
    }

    private void options() {
        final String[] items = {"%", "√x", "x²", "1/x", "M+", "M−", "MR", "MC", I18n.t("calc_clear")};
        host.showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                switch (i) {
                    case 0: e.percent(); break;
                    case 1: e.sqrt(); break;
                    case 2: e.square(); break;
                    case 3: e.reciprocal(); break;
                    case 4: e.memoryAdd(false); host.toast("M+"); break;
                    case 5: e.memoryAdd(true); host.toast("M−"); break;
                    case 6: e.memoryRecall(); break;
                    case 7: e.memoryClear(); host.toast(I18n.t("calc_mem_cleared")); break;
                    default: e.clearAll(); lit = 0; break;
                }
                host.invalidate();
            }
        }));
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void draw(Canvas c, Rect a) {
        Shell sh = host.shell();
        sh.drawListBackground(c, new Rect(0, 0, c.getWidth(), c.getHeight()), a);
        Shell.BubbleStyle st = sh.bubbleStyle();

        // display panel
        float l = a.left + 6, r = a.right - 6, t = a.top + 6, b = t + 78;
        rf.set(l, t, r, b);
        p.setColor(0x26000000 | (sh.listText(false) & 0x00FFFFFF));
        c.drawRoundRect(rf, 8, 8, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1);
        p.setColor(sh.listSubText(false) & 0x60FFFFFF);
        c.drawRoundRect(rf, 8, 8, p);
        p.setStyle(Paint.Style.FILL);

        // expression line (keeps its end visible)
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(13);
        tp.setColor(sh.listSubText(false));
        String ex = e.expressionLine();
        String exS = TextUtils.ellipsize(ex, tp, r - l - 16, TextUtils.TruncateAt.START).toString();
        c.drawText(exS, r - 8 - tp.measureText(exS), t + 20, tp);
        if (e.hasMemory()) {
            tp.setTypeface(Fonts.BOLD);
            tp.setColor(st.focus);
            c.drawText("M", l + 8, t + 20, tp);
        }

        // the number, shrunk to fit
        String num = e.displayLine();
        if (num == null) num = I18n.t("calc_error");
        tp.setTypeface(Fonts.LIGHT);
        float size = 40;
        tp.setTextSize(size);
        while (tp.measureText(num) > r - l - 16 && size > 16) tp.setTextSize(size -= 2);
        tp.setColor(e.error() != null ? 0xFFD03030 : sh.listText(false));
        c.drawText(num, r - 8 - tp.measureText(num), b - 14, tp);

        // joystick cross: + up, − down, × left, ÷ right, = centre
        float cx = a.centerX(), cy = b + (a.bottom - b) / 2f - 8, d = 40, k = 17;
        boolean eqLit = lit == '=' && System.currentTimeMillis() < litUntil;
        key(c, sh, st, cx, cy - d, k, "+", lit == CalcEngine.ADD);
        key(c, sh, st, cx, cy + d, k, "−", lit == CalcEngine.SUB);
        key(c, sh, st, cx - d * 1.25f, cy, k, "×", lit == CalcEngine.MUL);
        key(c, sh, st, cx + d * 1.25f, cy, k, "÷", lit == CalcEngine.DIV);
        key(c, sh, st, cx, cy, k + 3, "=", eqLit);

        // the other keys
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(10);
        tp.setColor(sh.listSubText(false));
        String hint = "#  " + (I18n.TR.equals(I18n.lang()) ? "," : ".") + "      *  ±";
        c.drawText(hint, a.left + (a.width() - tp.measureText(hint)) / 2f, a.bottom - 6, tp);
    }

    private void key(Canvas c, Shell sh, Shell.BubbleStyle st, float x, float y, float rad, String label, boolean on) {
        p.setColor(on ? st.focus : 0x1A000000 | (sh.listText(false) & 0x00FFFFFF));
        c.drawCircle(x, y, rad, p);
        if (!on) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1);
            p.setColor(sh.listSubText(false) & 0x70FFFFFF);
            c.drawCircle(x, y, rad, p);
            p.setStyle(Paint.Style.FILL);
        }
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(rad + 3);
        tp.setColor(on ? Shell.onColor(st.focus) : sh.listText(false));
        c.drawText(label, x - tp.measureText(label) / 2f, y + (rad + 3) * 0.36f, tp);
    }
}

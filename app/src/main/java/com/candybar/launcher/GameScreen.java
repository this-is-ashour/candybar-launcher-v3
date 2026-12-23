package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.os.SystemClock;

/**
 * Base for the built-in classic games. Owns the READY / RUNNING / PAUSED / OVER state machine, the timer loop
 * (postInvalidateDelayed), the softkeys and the overlay text; a concrete game implements
 * {@link #reset()}, {@link #step()}, {@link #render()} and {@link #gameKey(int)}.
 */
abstract class GameScreen extends Screen {
    enum State { READY, RUNNING, PAUSED, OVER }

    State state = State.READY;
    int score = 0;
    long nextStep;
    int interval = 150;                 // ms per game tick
    final Rect area = new Rect();       // the content rect of the last draw (for step() to use)

    final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG);
    final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    final RectF rf = new RectF();

    GameScreen(ScreenView host) { super(host); }

    abstract String gameName();
    abstract void reset();
    abstract void step();
    abstract void render(Canvas c, Rect a);
    /** A direction/action key while running; return true if the game used it. */
    abstract boolean gameKey(int key);

    @Override public String title() { return gameName(); }

    @Override public String leftSoftkey() {
        return state == State.RUNNING ? I18n.t("game_pause") : state == State.PAUSED ? I18n.t("game_resume") : null;
    }

    @Override public String centerSoftkey() {
        switch (state) {
            case RUNNING: return I18n.t("game_pause");
            case PAUSED: return I18n.t("game_resume");
            default: return I18n.t("game_start");
        }
    }

    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onShow() { if (state == State.READY) reset(); }

    @Override
    public boolean onKey(int key, int keyCode) {
        if (key == Keys.RSK || key == Keys.END) { host.pop(); return true; }
        if (key == Keys.LSK) {
            if (state == State.RUNNING) state = State.PAUSED;
            else if (state == State.PAUSED) run();
            host.invalidate();
            return true;
        }
        if (key == Keys.SELECT || key == Keys.CALL) {
            if (state == State.READY) { reset(); run(); }
            else if (state == State.OVER) { score = 0; reset(); run(); }
            else if (state == State.PAUSED) run();
            else if (state == State.RUNNING) state = State.PAUSED;
            host.invalidate();
            return true;
        }
        if (state == State.RUNNING) return gameKey(key);
        return true;   // swallow the rest while not playing
    }

    void run() { state = State.RUNNING; nextStep = SystemClock.uptimeMillis() + interval; host.invalidate(); }
    void gameOver() { state = State.OVER; host.invalidate(); }

    @Override
    public void draw(Canvas c, Rect content) {
        area.set(content);
        if (state == State.RUNNING) {
            long now = SystemClock.uptimeMillis();
            if (now >= nextStep) { step(); nextStep = now + interval; }
        }
        render(c, area);
        if (state != State.RUNNING) overlay(c, area);
        if (state == State.RUNNING) host.postInvalidateDelayed(Math.max(16, nextStep - SystemClock.uptimeMillis()));
    }

    private void overlay(Canvas c, Rect a) {
        bg.setColor(0xCC000000);
        c.drawRect(a, bg);
        String big, small;
        if (state == State.READY) { big = gameName(); small = I18n.t("game_ready"); }
        else if (state == State.PAUSED) { big = I18n.t("game_paused"); small = I18n.t("game_resume_hint"); }
        else { big = I18n.t("game_over"); small = I18n.t("game_score") + " " + score + "  ·  " + I18n.t("game_retry"); }
        float cx = a.centerX();
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(Math.min(28, a.width() / 8f));
        tp.setColor(0xFFFFFFFF);
        c.drawText(big, cx - tp.measureText(big) / 2f, a.centerY() - 4, tp);
        tp.setTypeface(Typeface.NORMAL);
        tp.setTextSize(Math.min(15, a.width() / 14f));
        tp.setColor(0xFFCCCCCC);
        c.drawText(small, cx - tp.measureText(small) / 2f, a.centerY() + 18, tp);
    }
}

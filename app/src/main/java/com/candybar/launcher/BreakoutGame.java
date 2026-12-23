package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Rect;

import java.util.Random;

/** Breakout: left/right move the paddle, bounce the ball to clear every brick. Three lives. */
final class BreakoutGame extends GameScreen {
    static final int ROWS = 5, COLS = 8;
    static final int[] ROWCOL = {0xFFE74C3C, 0xFFE67E22, 0xFFF1C40F, 0xFF2ECC71, 0xFF3498DB};
    final boolean[] bricks = new boolean[ROWS * COLS];
    final Random rnd = new Random();

    int bricksLeft, lives, holdSteps;
    boolean needLaunch;
    float bx, by, bdx, bdy, ballR;
    float paddleX, paddleW, paddleH;
    float bw, bh, cell, brickH, brickTop, brickBottom;

    BreakoutGame(ScreenView host) { super(host); interval = 28; }

    @Override String gameName() { return I18n.t("game_breakout"); }

    @Override
    void reset() {
        for (int i = 0; i < bricks.length; i++) bricks[i] = true;
        bricksLeft = ROWS * COLS;
        lives = 3;
        paddleX = 0;
        needLaunch = true;
        holdSteps = 0;
        interval = 28;
    }

    private void geom() {
        bw = area.width();
        bh = area.height();
        cell = bw / COLS;
        brickTop = 16;
        brickH = (bh * 0.42f) / ROWS;
        brickBottom = brickTop + brickH * ROWS;
        paddleW = bw * 0.24f;
        paddleH = Math.max(6, bh * 0.028f);
        ballR = Math.max(3, cell * 0.32f);
    }

    private void launch() {
        paddleX = (bw - paddleW) / 2f;
        bx = paddleX + paddleW / 2f;
        by = bh - paddleH - 3 - ballR;
        float s = Math.max(2.4f, bh * 0.02f);
        bdx = s * (rnd.nextBoolean() ? 1 : -1);
        bdy = -s;
        holdSteps = 16;
    }

    @Override
    boolean gameKey(int key) {
        geom();
        float step = bw * 0.06f;
        if (key == Keys.LEFT) { paddleX -= step; }
        else if (key == Keys.RIGHT) { paddleX += step; }
        else return false;
        paddleX = Math.max(0, Math.min(bw - paddleW, paddleX));
        return true;
    }

    @Override
    void step() {
        geom();
        if (needLaunch) { launch(); needLaunch = false; }
        float paddleY = bh - paddleH - 3;
        if (holdSteps > 0) {
            holdSteps--;
            bx = paddleX + paddleW / 2f;
            by = paddleY - ballR;
            return;
        }
        bx += bdx;
        by += bdy;
        if (bx - ballR < 0) { bx = ballR; bdx = -bdx; }
        if (bx + ballR > bw) { bx = bw - ballR; bdx = -bdx; }
        if (by - ballR < 0) { by = ballR; bdy = -bdy; }
        if (by - ballR < brickBottom && by > brickTop) {
            int col = (int) (bx / cell), row = (int) ((by - brickTop) / brickH);
            if (col >= 0 && col < COLS && row >= 0 && row < ROWS && bricks[row * COLS + col]) {
                bricks[row * COLS + col] = false;
                bricksLeft--;
                score += 10;
                bdy = -bdy;
                if (bricksLeft == 0) {   // next level: rebuild, a little faster
                    for (int i = 0; i < bricks.length; i++) bricks[i] = true;
                    bricksLeft = ROWS * COLS;
                    interval = Math.max(18, interval - 2);
                    needLaunch = true;
                    return;
                }
            }
        }
        if (bdy > 0 && by + ballR >= paddleY && by + ballR <= paddleY + paddleH + Math.abs(bdy) + 2
                && bx >= paddleX && bx <= paddleX + paddleW) {
            by = paddleY - ballR;
            float hit = (bx - (paddleX + paddleW / 2f)) / (paddleW / 2f);   // -1 .. 1
            float s = (float) Math.hypot(bdx, bdy);
            bdx = hit * s * 0.75f;
            bdy = -Math.abs(bdy);
            float ns = (float) Math.hypot(bdx, bdy);
            if (ns > 0) { bdx = bdx / ns * s; bdy = bdy / ns * s; }
        }
        if (by - ballR > bh) {
            lives--;
            if (lives <= 0) gameOver();
            else needLaunch = true;
        }
    }

    @Override
    void render(Canvas c, Rect a) {
        geom();
        c.save();
        c.translate(a.left, a.top);   // draw in local 0..bw / 0..bh coordinates
        bg.setColor(0xFF0D1B2A);
        c.drawRect(0, 0, bw, bh, bg);
        for (int r = 0; r < ROWS; r++)
            for (int col = 0; col < COLS; col++)
                if (bricks[r * COLS + col]) {
                    fg.setColor(ROWCOL[r]);
                    rf.set(col * cell + 1, brickTop + r * brickH + 1,
                            (col + 1) * cell - 1, brickTop + (r + 1) * brickH - 1);
                    c.drawRoundRect(rf, 3, 3, fg);
                }
        float paddleY = bh - paddleH - 3;
        fg.setColor(0xFFE0E0E0);
        rf.set(paddleX, paddleY, paddleX + paddleW, paddleY + paddleH);
        c.drawRoundRect(rf, paddleH / 2f, paddleH / 2f, fg);
        fg.setColor(0xFFFFFFFF);
        c.drawCircle(bx, by, ballR, fg);
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(12);
        tp.setColor(0xFFFFFFFF);
        c.drawText(I18n.t("game_score") + " " + score, 4, 12, tp);
        String lv = I18n.t("game_lives") + " " + lives;
        c.drawText(lv, bw - 4 - tp.measureText(lv), 12, tp);
        c.restore();
    }
}

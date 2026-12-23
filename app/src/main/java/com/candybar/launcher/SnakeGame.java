package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;

/** Snake II: eat the dots, grow, and don't bite the wall or yourself. Arrows steer, centre pauses. */
final class SnakeGame extends GameScreen {
    static final int COLS = 16, ROWS = 16;
    final Deque<int[]> body = new ArrayDeque<>();
    int dirX = 1, dirY = 0, nextX = 1, nextY = 0;
    int foodX, foodY, cell;
    final Random rnd = new Random();

    SnakeGame(ScreenView host) { super(host); interval = 140; }

    @Override String gameName() { return I18n.t("game_snake"); }

    @Override
    void reset() {
        body.clear();
        body.addLast(new int[]{COLS / 2, ROWS / 2});
        body.addLast(new int[]{COLS / 2 - 1, ROWS / 2});
        body.addLast(new int[]{COLS / 2 - 2, ROWS / 2});
        dirX = 1; dirY = 0; nextX = 1; nextY = 0;
        interval = 140;
        placeFood();
    }

    private void placeFood() {
        while (true) {
            int x = rnd.nextInt(COLS), y = rnd.nextInt(ROWS);
            boolean on = false;
            for (int[] p : body) if (p[0] == x && p[1] == y) { on = true; break; }
            if (!on) { foodX = x; foodY = y; return; }
        }
    }

    @Override
    boolean gameKey(int key) {
        switch (key) {
            case Keys.UP: if (dirY != 1) { nextX = 0; nextY = -1; } return true;
            case Keys.DOWN: if (dirY != -1) { nextX = 0; nextY = 1; } return true;
            case Keys.LEFT: if (dirX != 1) { nextX = -1; nextY = 0; } return true;
            case Keys.RIGHT: if (dirX != -1) { nextX = 1; nextY = 0; } return true;
            default: return false;
        }
    }

    @Override
    void step() {
        dirX = nextX; dirY = nextY;
        int[] h = body.peekFirst();
        int nx = h[0] + dirX, ny = h[1] + dirY;
        if (nx < 0 || ny < 0 || nx >= COLS || ny >= ROWS) { gameOver(); return; }
        for (int[] p : body) if (p[0] == nx && p[1] == ny) { gameOver(); return; }
        body.addFirst(new int[]{nx, ny});
        if (nx == foodX && ny == foodY) {
            score += 10;
            interval = Math.max(70, interval - 2);
            placeFood();
        } else {
            body.removeLast();
        }
    }

    @Override
    void render(Canvas c, Rect a) {
        int hudH = 16;
        cell = Math.max(6, Math.min(a.width() / COLS, (a.height() - hudH) / ROWS));
        int w = cell * COLS, h = cell * ROWS;
        int ox = a.left + (a.width() - w) / 2, oy = a.top + hudH + (a.height() - hudH - h) / 2;
        bg.setColor(0xFF0B2E13);
        c.drawRect(ox, oy, ox + w, oy + h, bg);
        fg.setColor(0xFF16401F);
        for (int i = 0; i <= COLS; i++) c.drawLine(ox + i * cell, oy, ox + i * cell, oy + h, fg);
        for (int j = 0; j <= ROWS; j++) c.drawLine(ox, oy + j * cell, ox + w, oy + j * cell, fg);
        fg.setColor(0xFFE23B3B);
        c.drawRect(ox + foodX * cell + 1, oy + foodY * cell + 1,
                ox + (foodX + 1) * cell - 1, oy + (foodY + 1) * cell - 1, fg);
        int i = 0;
        for (int[] p : body) {
            fg.setColor(i == 0 ? 0xFF9BE86A : 0xFF4CAF50);
            c.drawRect(ox + p[0] * cell + 1, oy + p[1] * cell + 1,
                    ox + (p[0] + 1) * cell - 1, oy + (p[1] + 1) * cell - 1, fg);
            i++;
        }
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(13);
        tp.setColor(Color.WHITE);
        c.drawText(I18n.t("game_score") + " " + score, a.left + 4, a.top + 14, tp);
    }
}

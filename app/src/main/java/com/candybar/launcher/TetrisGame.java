package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;

import java.util.Random;

/** Tetris: arrows move/rotate, down soft-drops, # hard-drops, centre pauses. Fill a row to clear it. */
final class TetrisGame extends GameScreen {
    static final int COLS = 10, ROWS = 20;
    static final int[] COLORS = {0, 0xFF00BCD4, 0xFFFFC107, 0xFF9C27B0, 0xFF4CAF50, 0xFFF44336, 0xFF2196F3, 0xFFFF9800};
    /** The seven tetrominoes as square matrices (1 = filled), indexed 1..7 in COLORS. */
    static final int[][][] SHAPES = {
            {{0, 0, 0, 0}, {1, 1, 1, 1}, {0, 0, 0, 0}, {0, 0, 0, 0}},   // I
            {{1, 1}, {1, 1}},                                            // O
            {{0, 1, 0}, {1, 1, 1}, {0, 0, 0}},                          // T
            {{0, 1, 1}, {1, 1, 0}, {0, 0, 0}},                          // S
            {{1, 1, 0}, {0, 1, 1}, {0, 0, 0}},                          // Z
            {{1, 0, 0}, {1, 1, 1}, {0, 0, 0}},                          // J
            {{0, 0, 1}, {1, 1, 1}, {0, 0, 0}},                          // L
    };

    final int[][] board = new int[ROWS][COLS];
    int[][] shape;
    int px, py, colorIdx, cell;
    final Random rnd = new Random();

    TetrisGame(ScreenView host) { super(host); interval = 550; }

    @Override String gameName() { return I18n.t("game_tetris"); }

    @Override
    void reset() {
        for (int r = 0; r < ROWS; r++) board[r] = new int[COLS];
        interval = 550;
        spawn();
    }

    private void spawn() {
        int n = rnd.nextInt(SHAPES.length);
        int[][] s = SHAPES[n];
        shape = new int[s.length][];
        for (int i = 0; i < s.length; i++) shape[i] = s[i].clone();
        colorIdx = n + 1;
        px = (COLS - shape[0].length) / 2;
        py = 0;
        if (!fits(shape, px, py)) gameOver();
    }

    private boolean fits(int[][] s, int x, int y) {
        for (int i = 0; i < s.length; i++)
            for (int j = 0; j < s[i].length; j++) {
                if (s[i][j] == 0) continue;
                int bx = x + j, by = y + i;
                if (bx < 0 || bx >= COLS || by >= ROWS) return false;
                if (by >= 0 && board[by][bx] != 0) return false;
            }
        return true;
    }

    private static int[][] rotate(int[][] m) {
        int n = m.length;
        int[][] r = new int[n][n];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++) r[i][j] = m[n - 1 - j][i];
        return r;
    }

    private void lockAndSpawn() {
        for (int i = 0; i < shape.length; i++)
            for (int j = 0; j < shape[i].length; j++) {
                if (shape[i][j] == 0) continue;
                int r = py + i, c = px + j;
                if (r < 0) { gameOver(); return; }
                board[r][c] = colorIdx;
            }
        clearLines();
        spawn();
    }

    private void clearLines() {
        int cleared = 0;
        for (int r = ROWS - 1; r >= 0; r--) {
            boolean full = true;
            for (int c = 0; c < COLS; c++) if (board[r][c] == 0) { full = false; break; }
            if (full) {
                for (int rr = r; rr > 0; rr--) System.arraycopy(board[rr - 1], 0, board[rr], 0, COLS);
                board[0] = new int[COLS];
                cleared++;
                r++;   // re-check this row (it now holds the one that was above)
            }
        }
        if (cleared > 0) {
            score += cleared * cleared * 100;
            interval = Math.max(120, interval - cleared * 12);
        }
    }

    @Override
    boolean gameKey(int key) {
        switch (key) {
            case Keys.LEFT: if (fits(shape, px - 1, py)) px--; return true;
            case Keys.RIGHT: if (fits(shape, px + 1, py)) px++; return true;
            case Keys.DOWN:
                if (fits(shape, px, py + 1)) { py++; score += 1; } else lockAndSpawn();
                return true;
            case Keys.UP:
                int[][] rot = rotate(shape);
                if (fits(rot, px, py)) shape = rot;
                else if (fits(rot, px - 1, py)) { shape = rot; px--; }
                else if (fits(rot, px + 1, py)) { shape = rot; px++; }
                return true;
            case Keys.POUND:   // hard drop
                while (fits(shape, px, py + 1)) { py++; score += 2; }
                lockAndSpawn();
                return true;
            default: return false;
        }
    }

    @Override
    void step() {
        if (fits(shape, px, py + 1)) py++;
        else lockAndSpawn();
    }

    @Override
    void render(Canvas c, Rect a) {
        int hudH = 16;
        cell = Math.max(6, Math.min(a.width() / COLS, (a.height() - hudH) / ROWS));
        int w = cell * COLS, h = cell * ROWS;
        int ox = a.left + (a.width() - w) / 2, oy = a.top + hudH + (a.height() - hudH - h) / 2;
        bg.setColor(0xFF101018);
        c.drawRect(ox, oy, ox + w, oy + h, bg);
        fg.setColor(0xFF26263a);
        for (int i = 0; i <= COLS; i++) c.drawLine(ox + i * cell, oy, ox + i * cell, oy + h, fg);
        for (int j = 0; j <= ROWS; j++) c.drawLine(ox, oy + j * cell, ox + w, oy + j * cell, fg);
        for (int r = 0; r < ROWS; r++)
            for (int col = 0; col < COLS; col++)
                if (board[r][col] != 0) drawBlock(c, ox, oy, col, r, COLORS[board[r][col]]);
        if (shape != null)
            for (int i = 0; i < shape.length; i++)
                for (int j = 0; j < shape[i].length; j++)
                    if (shape[i][j] != 0) drawBlock(c, ox, oy, px + j, py + i, COLORS[colorIdx]);
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(13);
        tp.setColor(Color.WHITE);
        c.drawText(I18n.t("game_score") + " " + score, a.left + 4, a.top + 12, tp);
    }

    private void drawBlock(Canvas c, int ox, int oy, int col, int row, int color) {
        fg.setColor(color);
        c.drawRect(ox + col * cell + 1, oy + row * cell + 1,
                ox + (col + 1) * cell - 1, oy + (row + 1) * cell - 1, fg);
    }
}

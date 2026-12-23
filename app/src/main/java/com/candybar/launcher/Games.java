package com.candybar.launcher;

/** Registry of the built-in classic games (native, fully playable screens). */
public final class Games {
    public static final String ACTION = "candybar.game:";
    public static final String[] IDS = {"snake", "tetris", "breakout"};

    private Games() { }

    public static String label(String id) { return I18n.t("game_" + id); }

    public static Screen screen(ScreenView host, String id) {
        switch (id) {
            case "tetris": return new TetrisGame(host);
            case "breakout": return new BreakoutGame(host);
            default: return new SnakeGame(host);
        }
    }
}

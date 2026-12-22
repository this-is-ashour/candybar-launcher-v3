package com.candybar.launcher;

/** S60 "Options" list. Up/down moves, select/LSK picks, RSK cancels. */
public final class Popup {
    public interface OnPick { void onPick(int index); }

    /** Ending of an item that opens a submenu (S60 shows an arrow); Right opens it too. */
    static final String SUB = " \u25B8";

    static boolean isSub(String item) { return item.endsWith(SUB); }

    final String[] items;
    final OnPick onPick;
    private Runnable onCancel;
    int selected = 0;
    int first = 0;      // first visible row (long lists scroll)
    int visible = 99;   // rows that fit, set by the view from the theme

    public Popup(String[] items, OnPick onPick) {
        this.items = items;
        this.onPick = onPick;
    }

    public Popup select(int index) {
        selected = Math.max(0, Math.min(items.length - 1, index));
        return this;
    }

    /** Runs when the list is closed without a choice (a submenu goes back to its parent). */
    public Popup onCancel(Runnable r) {
        onCancel = r;
        return this;
    }

    /** Keep the selection inside the visible window. */
    void clamp() {
        if (selected < first) first = selected;
        if (selected >= first + visible) first = selected - visible + 1;
    }

    /** @return true when the popup should close. */
    boolean onKey(int key) {
        switch (key) {
            case Keys.UP:
                selected = (selected - 1 + items.length) % items.length;
                clamp();
                return false;
            case Keys.DOWN:
                selected = (selected + 1) % items.length;
                clamp();
                return false;
            case Keys.SELECT:
            case Keys.LSK:
                onPick.onPick(selected);
                return true;
            case Keys.RIGHT:
                if (!isSub(items[selected])) return false;
                onPick.onPick(selected);
                return true;
            case Keys.LEFT:
                if (onCancel == null) return false;
                onCancel.run();
                return true;
            case Keys.RSK:
            case Keys.CLEAR:
                if (onCancel != null) onCancel.run();
                return true;
            case Keys.END:
                return true;
            default:
                return false;
        }
    }
}

package com.candybar.launcher;

/** S60 "Options" list. Up/down moves, select/LSK picks, RSK cancels. */
public final class Popup {
    public interface OnPick { void onPick(int index); }

    final String[] items;
    final OnPick onPick;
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
            case Keys.RSK:
            case Keys.END:
            case Keys.CLEAR:
                return true;
            default:
                return false;
        }
    }
}

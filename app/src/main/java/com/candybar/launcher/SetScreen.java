package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Rect;

import java.util.ArrayList;
import java.util.List;

/**
 * Generic settings page: a list of {@link Item}s (toggle, slider, choice, sub-page, action, info) built by
 * a {@link Builder} each time the page is shown or changed. Up/down move, left/right adjust sliders and flip
 * toggles, centre activates, right softkey goes back.
 */
public final class SetScreen extends Screen {
    public interface Builder { List<Item> build(SetScreen page); }

    public static final int ACTION = 0, TOGGLE = 1, SLIDER = 2, CHOICE = 3, PAGE = 4, INFO = 5;

    public static class Item {
        public final int kind;
        public final String title;
        public String value;          // shown under the title (choice value, info text, sub-page summary)
        public boolean on;            // toggles
        public int level, max;        // sliders
        Item(int kind, String title) { this.kind = kind; this.title = title; }

        /** Centre / toggle flip / choice picked. */
        public void run(SetScreen page) { }

        /** Slider moved by delta steps (or toggle via left/right). */
        public void adjust(SetScreen page, int delta) { }
    }

    // ---------------------------------------------------------------- item factories

    public static Item action(String title, String value, final Runnable r) {
        Item it = new Item(ACTION, title) {
            @Override public void run(SetScreen p) { r.run(); }
        };
        it.value = value;
        return it;
    }

    public static Item page(String title, String value, final String pageTitle, final Builder b) {
        Item it = new Item(PAGE, title) {
            @Override public void run(SetScreen p) { p.host.push(new SetScreen(p.host, pageTitle, b)); }
        };
        it.value = value;
        return it;
    }

    public static Item info(String title, String value) {
        Item it = new Item(INFO, title);
        it.value = value;
        return it;
    }

    public interface Toggle { void set(boolean on); }

    public static Item toggle(String title, String value, boolean on, final Toggle t) {
        Item it = new Item(TOGGLE, title) {
            @Override public void run(SetScreen p) { t.set(!this.on); p.refreshSoon(); }
            @Override public void adjust(SetScreen p, int d) {
                if ((d > 0) != this.on) { t.set(d > 0); p.refreshSoon(); }
            }
        };
        it.on = on;
        it.value = value;
        return it;
    }

    public interface Slider { void set(int level); }

    public static Item slider(String title, int level, int max, final Slider s) {
        Item it = new Item(SLIDER, title) {
            @Override public void adjust(SetScreen p, int d) {
                int v = Math.max(0, Math.min(this.max, this.level + d));
                if (v == this.level) return;
                this.level = v;
                s.set(v);
                p.host.invalidate();
            }
        };
        it.level = level;
        it.max = max;
        it.value = level + " / " + max;
        return it;
    }

    public interface Choice { void pick(int index); }

    public static Item choice(String title, final String[] names, final int current, final Choice c) {
        Item it = new Item(CHOICE, title) {
            @Override public void run(final SetScreen p) {
                p.host.showPopup(new Popup(names, new Popup.OnPick() {
                    @Override public void onPick(int i) { c.pick(i); p.refreshSoon(); }
                }).select(Math.max(0, current)));
            }
        };
        it.value = current >= 0 && current < names.length ? names[current] : "";
        return it;
    }

    // ---------------------------------------------------------------- screen

    private final String title;
    private final Builder builder;
    private final SetDraw draw = new SetDraw();
    private List<Item> items = new ArrayList<>();
    private int selected = 0, first = 0;

    public SetScreen(ScreenView host, String title, Builder builder) {
        super(host);
        this.title = title;
        this.builder = builder;
    }

    @Override public String title() { return title; }
    @Override public String leftSoftkey() { return null; }
    @Override public String centerSoftkey() {
        Item it = current();
        if (it == null) return null;
        return it.kind == TOGGLE ? I18n.t("set_change") : it.kind == INFO || it.kind == SLIDER ? null : I18n.t("select");
    }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onShow() { refresh(); }
    @Override public void onResume() { refresh(); }

    public void refresh() {
        items = builder.build(this);
        if (selected >= items.size()) selected = Math.max(0, items.size() - 1);
        host.invalidate();
    }

    /** System state (Wi-Fi, Bluetooth…) changes asynchronously: rebuild now and once more shortly after. */
    public void refreshSoon() {
        refresh();
        host.postDelayed(new Runnable() {
            @Override public void run() { refresh(); }
        }, 1200);
    }

    public ScreenView host() { return host; }

    private Item current() { return selected < items.size() ? items.get(selected) : null; }

    @Override
    public void draw(Canvas c, Rect content) {
        int rows = SetDraw.rows(content);
        if (selected < first) first = selected;
        if (selected >= first + rows) first = selected - rows + 1;
        draw.drawList(host.shell(), c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, items, selected, first);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        int n = items.size();
        Item it = current();
        switch (key) {
            case Keys.UP: if (n > 0) selected = (selected - 1 + n) % n; return true;
            case Keys.DOWN: if (n > 0) selected = (selected + 1) % n; return true;
            case Keys.LEFT: if (it != null) it.adjust(this, -1); return true;
            case Keys.RIGHT: if (it != null) it.adjust(this, 1); return true;
            case Keys.SELECT: if (it != null && it.kind != INFO) it.run(this); return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }
}

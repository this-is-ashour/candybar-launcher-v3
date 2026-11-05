package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Rect;

import java.util.ArrayList;
import java.util.List;

/** One day's events. Up/down pick, left/right change day, centre = details, Options = new / delete. */
public final class CalDayScreen extends Screen {
    private final CalDraw draw = new CalDraw();
    private long day;
    private List<Cal.Ev> events = new ArrayList<>();
    private int selected = 0, first = 0;

    public CalDayScreen(ScreenView host, long day) {
        super(host);
        this.day = day;
    }

    @Override public String title() { return CalDraw.dayTitle(day); }
    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String centerSoftkey() { return events.isEmpty() ? null : I18n.t("open"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onShow() { reload(); }

    private void reload() {
        events = Cal.between(host.getContext(), day, Cal.addDays(day, 1));
        if (selected >= events.size()) selected = Math.max(0, events.size() - 1);
        host.invalidate();
    }

    @Override
    public void draw(Canvas c, Rect content) {
        int rows = CalDraw.dayRows(content);
        if (selected < first) first = selected;
        if (selected >= first + rows) first = selected - rows + 1;
        draw.drawDay(host.shell(), c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, events, selected, first);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        int n = events.size();
        switch (key) {
            case Keys.UP: if (n > 0) selected = (selected - 1 + n) % n; return true;
            case Keys.DOWN: if (n > 0) selected = (selected + 1) % n; return true;
            case Keys.LEFT: day = Cal.addDays(day, -1); selected = first = 0; reload(); return true;
            case Keys.RIGHT: day = Cal.addDays(day, 1); selected = first = 0; reload(); return true;
            case Keys.SELECT:
                if (n > 0) host.push(new CalEventScreen(host, events.get(selected)));
                return true;
            case Keys.CLEAR:
                if (n > 0) deleteEvent(events.get(selected));
                return true;
            case Keys.LSK: {
                final Cal.Ev cur = n > 0 ? events.get(selected) : null;
                boolean deletable = cur != null && !cur.birthday;
                String[] items = deletable ? new String[]{I18n.t("cal_new"), I18n.t("cal_delete")} : new String[]{I18n.t("cal_new")};
                host.showPopup(new Popup(items, new Popup.OnPick() {
                    @Override public void onPick(int i) {
                        if (i == 0) CalendarScreen.newEvent(host, day);
                        else deleteEvent(cur);
                    }
                }));
                return true;
            }
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }

    @Override public void onResume() { reload(); }

    private void deleteEvent(final Cal.Ev e) {
        if (e.birthday) return;
        host.showPopup(new Popup(new String[]{I18n.t("cal_delete") + ": " + e.title, I18n.t("cancel")}, new Popup.OnPick() {
            @Override public void onPick(int i) {
                if (i == 0 && !Cal.delete(host.getContext(), e.id)) host.toast(I18n.t("save_failed"));
                reload();
            }
        }));
    }
}

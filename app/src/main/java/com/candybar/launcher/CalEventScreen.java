package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Rect;

import java.util.ArrayList;
import java.util.List;

/** Event details: title, date, time, place, reminders. Options: rename / delete (not for birthdays). */
public final class CalEventScreen extends Screen {
    private final CalDraw draw = new CalDraw();
    private final Cal.Ev ev;
    private String title;

    public CalEventScreen(ScreenView host, Cal.Ev ev) {
        super(host);
        this.ev = ev;
        this.title = ev.title;
    }

    @Override public String title() { return title; }
    @Override public String leftSoftkey() { return ev.birthday ? null : I18n.t("options"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override
    public void draw(Canvas c, Rect content) {
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{I18n.t("cal_title"), title});
        rows.add(new String[]{I18n.t("cal_date"), CalDraw.dayTitle(Cal.dayStart(ev.begin))});
        rows.add(new String[]{I18n.t("cal_time"), ev.allDay ? I18n.t("cal_all_day") : CalDraw.range(ev)});
        if (ev.location != null && !ev.location.isEmpty()) rows.add(new String[]{I18n.t("cal_place"), ev.location});
        if (ev.birthday) {
            rows.add(new String[]{I18n.t("cal_source"), I18n.t("cal_bday_source")});
        } else {
            List<Integer> rem = Cal.reminders(host.getContext(), ev.id);
            StringBuilder sb = new StringBuilder();
            for (int m : rem) sb.append(sb.length() > 0 ? ", " : "").append(CalendarScreen.reminderName(m));
            rows.add(new String[]{I18n.t("cal_reminder"), sb.length() > 0 ? sb.toString() : I18n.t("cal_rem_none")});
        }
        draw.drawDetails(host.shell(), c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, rows);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        switch (key) {
            case Keys.LSK:
                if (ev.birthday) return true;
                host.showPopup(new Popup(new String[]{I18n.t("contact_rename"), I18n.t("cal_delete")}, new Popup.OnPick() {
                    @Override public void onPick(int i) {
                        if (i == 0) {
                            TextPrompt.show(host.getContext(), I18n.t("cal_title"), title, TextPrompt.TEXT, I18n.t("ok"), new TextPrompt.OnText() {
                                @Override public void onText(String t) {
                                    if (t.trim().isEmpty()) return;
                                    if (Cal.rename(host.getContext(), ev.id, t.trim())) title = t.trim();
                                    else host.toast(I18n.t("save_failed"));
                                    host.invalidate();
                                }
                            });
                        } else {
                            if (Cal.delete(host.getContext(), ev.id)) host.pop();
                            else host.toast(I18n.t("save_failed"));
                        }
                    }
                }));
                return true;
            case Keys.RSK:
            case Keys.SELECT:
                host.pop();
                return true;
            default:
                return false;
        }
    }
}

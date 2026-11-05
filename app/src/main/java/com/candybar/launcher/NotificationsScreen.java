package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Rect;

import java.util.List;

/** Notification centre, shared by every interface; each shell draws it in its own style. */
public final class NotificationsScreen extends Screen {
    private int selected = 0, first = 0;
    private String selectedKey;

    public NotificationsScreen(ScreenView host) { super(host); }

    @Override public String title() { return I18n.t("notifications"); }
    @Override public String leftSoftkey() { return CandybarNotifications.items().isEmpty() ? null : I18n.t("options"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onShow() { CandybarNotifications.refresh(); }

    private List<CandybarNotifications.Item> items() {
        List<CandybarNotifications.Item> it = CandybarNotifications.items();
        // keep the cursor on the same notification when the list changes underneath
        if (selectedKey != null) {
            for (int i = 0; i < it.size(); i++) if (it.get(i).key.equals(selectedKey)) { selected = i; break; }
        }
        if (selected >= it.size()) selected = Math.max(0, it.size() - 1);
        return it;
    }

    @Override
    public void draw(Canvas c, Rect content) {
        List<CandybarNotifications.Item> it = items();
        int rows = host.shell().notificationRows(content);
        if (selected < first) first = selected;
        if (selected >= first + rows) first = selected - rows + 1;
        host.shell().drawNotifications(c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, it, selected, first);
    }

    private void select(int i, List<CandybarNotifications.Item> it) {
        selected = i;
        selectedKey = it.isEmpty() ? null : it.get(i).key;
        host.invalidate();
    }

    /** SMS notifications open our Messaging instead of the stock app. */
    private void open(CandybarNotifications.Item item) {
        if (ScreenView.STOCK_SMS.equals(item.pkg) || SmsReceiver.NOTIF_TAG.equals(item.tag)) {
            host.pop();
            host.openMessages();
            return;
        }
        if (!CandybarNotifications.open(item)) host.toast(I18n.t("launch_failed"));
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        final List<CandybarNotifications.Item> it = items();
        int n = it.size();
        switch (key) {
            case Keys.UP: if (n > 0) select((selected - 1 + n) % n, it); return true;
            case Keys.DOWN: if (n > 0) select((selected + 1) % n, it); return true;
            case Keys.SELECT:
                if (n > 0) open(it.get(selected));
                return true;
            case Keys.CLEAR:
                if (n > 0) CandybarNotifications.dismiss(it.get(selected));
                return true;
            case Keys.LSK: {
                if (n == 0) return true;
                final CandybarNotifications.Item cur = it.get(selected);
                host.showPopup(new Popup(new String[]{I18n.t("open"), I18n.t("notif_dismiss"), I18n.t("notif_dismiss_all")},
                        new Popup.OnPick() {
                            @Override public void onPick(int i) {
                                if (i == 0) open(cur);
                                else if (i == 1) CandybarNotifications.dismiss(cur);
                                else CandybarNotifications.dismissAll();
                            }
                        }));
                return true;
            }
            case Keys.RSK:
                host.pop();
                return true;
            default:
                return false;
        }
    }
}

package com.candybar.launcher;

import android.database.ContentObserver;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.provider.CallLog;
import android.view.KeyEvent;

import com.candybar.launcher.contacts.PhoneBook;

import java.util.ArrayList;
import java.util.List;

/**
 * Recent calls (green key from standby, like Nokia). Call/centre: call back; keypad digits start dialling;
 * Options: message, save/open contact, delete entry, clear log.
 */
public final class CallLogScreen extends Screen {
    private final DialDraw draw = new DialDraw();
    private List<Calls.Entry> log = new ArrayList<>();
    private int selected = 0, first = 0;
    private ContentObserver observer;

    public CallLogScreen(ScreenView host) { super(host); }

    @Override public String title() { return I18n.t("call_log"); }
    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String centerSoftkey() { return log.isEmpty() ? null : I18n.t("msg_call"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onShow() {
        observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override public void onChange(boolean self) { reload(); }
        };
        host.getContext().getContentResolver().registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer);
        reload();
        Calls.markSeen(host.getContext());
    }

    @Override public void onHide() {
        if (observer != null) host.getContext().getContentResolver().unregisterContentObserver(observer);
    }

    @Override public void onResume() { reload(); }

    private void reload() {
        log = Calls.log(host.getContext(), 300);
        if (selected >= log.size()) selected = Math.max(0, log.size() - 1);
        host.invalidate();
    }

    @Override
    public void draw(Canvas c, Rect content) {
        int rows = DialDraw.logRows(content);
        if (selected < first) first = selected;
        if (selected >= first + rows) first = selected - rows + 1;
        draw.drawLog(host.shell(), c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, log, selected, first);
    }

    private Calls.Entry current() { return selected < log.size() ? log.get(selected) : null; }

    @Override
    public boolean onKey(int key, int keyCode) {
        int n = log.size();
        switch (key) {
            case Keys.UP: if (n > 0) selected = (selected - 1 + n) % n; return true;
            case Keys.DOWN: if (n > 0) selected = (selected + 1) % n; return true;
            case Keys.CALL:
            case Keys.SELECT:
                if (current() != null && !current().number.isEmpty()) host.call(current().number);
                return true;
            case Keys.DIGIT:
                host.push(new DialScreen(host, String.valueOf((char) ('0' + (keyCode - KeyEvent.KEYCODE_0)))));
                return true;
            case Keys.STAR: host.push(new DialScreen(host, "*")); return true;
            case Keys.POUND: host.push(new DialScreen(host, "#")); return true;
            case Keys.CLEAR:
                if (current() != null) { Calls.delete(host.getContext(), current()); reload(); }
                return true;
            case Keys.LSK: options(); return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }

    private void options() {
        final Calls.Entry e = current();
        List<String> l = new ArrayList<>();
        l.add(I18n.t("dial_title"));
        if (e != null && !e.number.isEmpty()) {
            l.add(I18n.t("msg_write"));
            l.add(e.name != null ? I18n.t("dial_open_contact") : I18n.t("dial_save"));
            l.add(I18n.t("call_delete"));
        }
        if (!log.isEmpty()) l.add(I18n.t("call_clear"));
        final String[] items = l.toArray(new String[0]);
        host.showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                String it = items[i];
                if (it.equals(I18n.t("dial_title"))) host.push(new DialScreen(host, ""));
                else if (it.equals(I18n.t("msg_write"))) host.composeTo(e.number, null);
                else if (it.equals(I18n.t("dial_open_contact"))) {
                    long id = PhoneBook.idForNumber(host.getContext(), e.number);
                    if (id >= 0) host.push(new ContactCardScreen(host, id, e.name));
                } else if (it.equals(I18n.t("dial_save"))) DialScreen.saveContact(host, e.number);
                else if (it.equals(I18n.t("call_delete"))) { Calls.delete(host.getContext(), e); reload(); }
                else {
                    host.showPopup(new Popup(new String[]{I18n.t("call_clear") + "?", I18n.t("cancel")}, new Popup.OnPick() {
                        @Override public void onPick(int j) {
                            if (j == 0) { Calls.clear(host.getContext()); reload(); }
                        }
                    }));
                }
            }
        }));
    }
}

package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.KeyEvent;

import com.candybar.launcher.contacts.PhoneBook;

import java.util.ArrayList;
import java.util.List;

/**
 * Number entry with contact suggestions (T9 name or number match). Call/centre: call the selected
 * suggestion or the typed number; down/up pick a suggestion; right softkey / C delete; Options: save /
 * message / open contact.
 */
public final class DialScreen extends Screen {
    private final DialDraw draw = new DialDraw();
    private String number;
    private List<ContactPickerScreen.Entry> entries;
    private List<ContactPickerScreen.Entry> matches = new ArrayList<>();
    private int selected = -1, first = 0;

    public DialScreen(ScreenView host, String initial) {
        super(host);
        this.number = initial == null ? "" : initial;
    }

    @Override public String title() { return I18n.t("dial_title"); }
    @Override public String leftSoftkey() { return number.isEmpty() && selected < 0 ? null : I18n.t("options"); }
    @Override public String centerSoftkey() { return number.isEmpty() ? null : I18n.t("msg_call"); }
    @Override public String rightSoftkey() { return number.isEmpty() ? I18n.t("back") : I18n.t("clear"); }

    @Override public void onShow() {
        entries = ContactPickerScreen.loadEntries(host.getContext());
        update();
    }

    private void update() {
        matches = new ArrayList<>();
        String d = number.replaceAll("[^0-9]", "");
        if (!d.isEmpty() && entries != null) {
            for (ContactPickerScreen.Entry e : entries) {
                if (!T9.matches(e.t9, e.digits, d)) continue;
                boolean dup = false;
                for (ContactPickerScreen.Entry m : matches) if (PhoneBook.sameNumber(m.number, e.number)) dup = true;
                if (!dup) matches.add(e);
                if (matches.size() >= 30) break;
            }
        }
        selected = -1;
        first = 0;
        host.invalidate();
    }

    @Override
    public void draw(Canvas c, Rect content) {
        int rows = DialDraw.suggestionRows(content);
        int s = Math.max(0, selected);
        if (s < first) first = s;
        if (s >= first + rows) first = s - rows + 1;
        draw.drawDial(host.shell(), c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, number, matches, selected, first);
    }

    private String target() { return selected >= 0 ? matches.get(selected).number : number; }

    @Override
    public boolean onKey(int key, int keyCode) {
        switch (key) {
            case Keys.DIGIT: number += (char) ('0' + (keyCode - KeyEvent.KEYCODE_0)); update(); return true;
            case Keys.STAR:
                // "**" -> "+" for international numbers, like keypad phones
                if (number.endsWith("*")) number = number.substring(0, number.length() - 1) + "+";
                else number += "*";
                update();
                return true;
            case Keys.POUND: number += "#"; update(); return true;
            case Keys.CLEAR:
            case Keys.RSK:
                if (number.isEmpty()) { if (key == Keys.RSK) host.pop(); return true; }
                number = number.substring(0, number.length() - 1);
                update();
                return true;
            case Keys.DOWN: if (selected < matches.size() - 1) selected++; return true;
            case Keys.UP: if (selected >= 0) selected--; return true;
            case Keys.CALL:
            case Keys.SELECT:
                if (!target().isEmpty()) host.call(target());
                return true;
            case Keys.LSK: options(); return true;
            default: return false;
        }
    }

    private void options() {
        final String num = target();
        if (num.isEmpty()) return;
        final ContactPickerScreen.Entry m = selected >= 0 ? matches.get(selected) : null;
        final String[] items = m != null
                ? new String[]{I18n.t("msg_call"), I18n.t("msg_write"), I18n.t("dial_open_contact")}
                : new String[]{I18n.t("msg_call"), I18n.t("msg_write"), I18n.t("dial_save")};
        host.showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                if (i == 0) host.call(num);
                else if (i == 1) host.composeTo(num, null);
                else if (m != null) host.push(new ContactCardScreen(host, m.contactId, m.name));
                else saveContact(host, num);
            }
        }));
    }

    static void saveContact(final ScreenView host, final String num) {
        TextPrompt.show(host.getContext(), I18n.t("contact_name"), "", TextPrompt.TEXT, I18n.t("ok"), new TextPrompt.OnText() {
            @Override public void onText(String name) {
                if (name.trim().isEmpty()) return;
                host.toast(PhoneBook.create(host.getContext(), name.trim(), num) ? I18n.t("saved") : I18n.t("save_failed"));
                Sms.clearNameCache();
                PhoneBook.clearCaches();
            }
        });
    }
}

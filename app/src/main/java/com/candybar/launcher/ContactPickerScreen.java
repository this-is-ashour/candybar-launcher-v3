package com.candybar.launcher;

import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.provider.ContactsContract;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Pick a phone number from the contacts. Keypad digits filter T9-style (name words, Turkish letters
 * included) or by number; C deletes a digit. Options: type a number by hand.
 */
public final class ContactPickerScreen extends Screen {
    public interface OnPick { void onPick(String number, String name); }

    /** A list row: name, a number with its label; contactId when the row stands for a whole contact. */
    public static final class Entry {
        public final String name, number, label, t9, digits;
        public final long contactId;

        Entry(String name, String number, String label) { this(-1, name, number, label, T9.digits(number)); }

        Entry(long contactId, String name, String number, String label, String searchDigits) {
            this.contactId = contactId;
            this.name = name == null || name.isEmpty() ? (number == null ? "?" : number) : name;
            this.number = number == null ? "" : number;
            this.label = label == null ? "" : label;
            this.t9 = T9.encode(this.name);
            this.digits = searchDigits;
        }
    }

    private final OnPick cb;
    private final List<Entry> all = new ArrayList<>();
    private List<Entry> shown = new ArrayList<>();
    private final MsgDraw draw = new MsgDraw();
    private String filter = "";
    private int selected = 0, first = 0;

    public ContactPickerScreen(ScreenView host, OnPick cb) {
        super(host);
        this.cb = cb;
        load();
        apply();
    }

    @Override public String title() { return I18n.t("contacts_title"); }
    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String centerSoftkey() { return shown.isEmpty() ? null : I18n.t("select"); }
    @Override public String rightSoftkey() { return filter.isEmpty() ? I18n.t("back") : I18n.t("clear"); }

    private void load() { all.addAll(loadEntries(host.getContext())); }

    /** Every phone number in the contacts as a row (name, number, label, contact id), alphabetical. */
    static List<Entry> loadEntries(android.content.Context ctx) {
        if (Demo.on) return Demo.entries();
        List<Entry> out = new ArrayList<>();
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER,
                            ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.LABEL,
                            ContactsContract.CommonDataKinds.Phone.CONTACT_ID},
                    null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC");
            while (c != null && c.moveToNext()) {
                String num = c.getString(1);
                if (num == null || num.trim().isEmpty()) continue;
                CharSequence lbl = ContactsContract.CommonDataKinds.Phone.getTypeLabel(ctx.getResources(), c.getInt(2), c.getString(3));
                out.add(new Entry(c.getLong(4), c.getString(0), num, lbl == null ? "" : lbl.toString(), T9.digits(num)));
            }
        } catch (Exception e) {
            android.util.Log.w("CANDYBAR", "contacts failed", e);
        } finally {
            if (c != null) c.close();
        }
        return out;
    }

    private void apply() {
        if (filter.isEmpty()) {
            shown = all;
        } else {
            shown = new ArrayList<>();
            for (Entry e : all) if (matches(e, filter)) shown.add(e);
        }
        selected = 0;
        first = 0;
    }

    private static boolean matches(Entry e, String digits) { return T9.matches(e.t9, e.digits, digits); }

    @Override
    public void draw(Canvas c, Rect content) {
        int rows = MsgDraw.contactRows(content);
        if (selected < first) first = selected;
        if (selected >= first + rows) first = selected - rows + 1;
        draw.drawContacts(host.shell(), c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, shown, selected, first, filter);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        int n = shown.size();
        switch (key) {
            case Keys.UP: if (n > 0) selected = (selected - 1 + n) % n; return true;
            case Keys.DOWN: if (n > 0) selected = (selected + 1) % n; return true;
            case Keys.DIGIT:
                filter += (char) ('0' + (keyCode - KeyEvent.KEYCODE_0));
                apply();
                return true;
            case Keys.CLEAR:
                if (!filter.isEmpty()) { filter = filter.substring(0, filter.length() - 1); apply(); }
                return true;
            case Keys.SELECT:
                if (n > 0) pick(shown.get(selected).number, shown.get(selected).name);
                return true;
            case Keys.LSK:
                host.showPopup(new Popup(new String[]{I18n.t("msg_type_number")}, new Popup.OnPick() {
                    @Override public void onPick(int i) {
                        TextPrompt.show(host.getContext(), I18n.t("msg_to"), filter, TextPrompt.PHONE, I18n.t("ok"),
                                new TextPrompt.OnText() {
                                    @Override public void onText(String number) {
                                        number = number.trim();
                                        if (!number.isEmpty()) pick(number, null);
                                    }
                                });
                    }
                }));
                return true;
            case Keys.RSK:
                // no C key on this phone: like the dialer, one digit per press, then back
                if (!filter.isEmpty()) { filter = filter.substring(0, filter.length() - 1); apply(); return true; }
                host.pop();
                return true;
            default:
                return false;
        }
    }

    private void pick(String number, String name) {
        host.pop();
        cb.onPick(number, name);
    }
}

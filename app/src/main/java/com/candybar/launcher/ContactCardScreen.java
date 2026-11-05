package com.candybar.launcher;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.net.Uri;
import android.provider.ContactsContract;

import com.candybar.launcher.contacts.PhoneBook;

import java.util.ArrayList;
import java.util.List;

/**
 * One contact: numbers first, then e-mail, address, birthday, note… Up/down pick a line; centre acts on it
 * (call a number, write an e-mail), Call key calls the selected (or first) number. Options: call, message,
 * add number, rename, copy, delete line, edit in the stock app, delete contact.
 */
public final class ContactCardScreen extends Screen {
    private final MsgDraw draw = new MsgDraw();
    private final long contactId;
    private String name;
    private List<PhoneBook.Row> rows = new ArrayList<>();
    private int selected = 0, first = 0;

    public ContactCardScreen(ScreenView host, long contactId, String name) {
        super(host);
        this.contactId = contactId;
        this.name = name;
    }

    @Override public String title() { return name; }
    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String centerSoftkey() {
        PhoneBook.Row r = current();
        return r == null ? null : r.kind == PhoneBook.Row.PHONE ? I18n.t("msg_call") : null;
    }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onShow() { reload(); }

    @Override public void onResume() { reload(); }

    private void reload() {
        rows = PhoneBook.details(host.getContext(), contactId);
        if (selected >= rows.size()) selected = Math.max(0, rows.size() - 1);
        host.invalidate();
    }

    private PhoneBook.Row current() { return selected < rows.size() ? rows.get(selected) : null; }

    private String firstNumber() {
        for (PhoneBook.Row r : rows) if (r.kind == PhoneBook.Row.PHONE) return r.value;
        return null;
    }

    @Override
    public void draw(Canvas c, Rect content) {
        int visible = MsgDraw.cardRows(content);
        if (selected < first) first = selected;
        if (selected >= first + visible) first = selected - visible + 1;
        draw.drawCard(host.shell(), c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, contactId, name, rows, selected, first);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        int n = rows.size();
        PhoneBook.Row r = current();
        switch (key) {
            case Keys.UP: if (n > 0) selected = (selected - 1 + n) % n; return true;
            case Keys.DOWN: if (n > 0) selected = (selected + 1) % n; return true;
            case Keys.SELECT:
                if (r == null) return true;
                if (r.kind == PhoneBook.Row.PHONE) host.call(r.value);
                else if (r.kind == PhoneBook.Row.EMAIL) host.startSafe(new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + r.value)));
                else if (r.kind == PhoneBook.Row.WEBSITE) host.startSafe(new Intent(Intent.ACTION_VIEW, Uri.parse(
                        r.value.contains("://") ? r.value : "http://" + r.value)));
                else options();
                return true;
            case Keys.CALL: {
                String num = r != null && r.kind == PhoneBook.Row.PHONE ? r.value : firstNumber();
                if (num != null) host.call(num);
                return true;
            }
            case Keys.LSK: options(); return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }

    private void options() {
        final PhoneBook.Row r = current();
        final String num = r != null && r.kind == PhoneBook.Row.PHONE ? r.value : firstNumber();
        List<String> l = new ArrayList<>();
        if (num != null) { l.add(I18n.t("msg_call")); l.add(I18n.t("msg_write")); }
        l.add(I18n.t("contact_add_number"));
        l.add(I18n.t("contact_rename"));
        if (r != null) { l.add(I18n.t("msg_copy")); l.add(I18n.t("contact_delete_line")); }
        l.add(I18n.t("contact_edit_stock"));
        l.add(I18n.t("contact_delete"));
        final String[] items = l.toArray(new String[0]);
        host.showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                final Context ctx = host.getContext();
                String it = items[i];
                if (it.equals(I18n.t("msg_call"))) host.call(num);
                else if (it.equals(I18n.t("msg_write"))) host.composeTo(num, null);
                else if (it.equals(I18n.t("contact_add_number"))) {
                    TextPrompt.show(ctx, I18n.t("contact_number"), "", TextPrompt.PHONE, I18n.t("ok"), new TextPrompt.OnText() {
                        @Override public void onText(String t) {
                            if (!t.trim().isEmpty() && !PhoneBook.addPhone(ctx, contactId, t.trim())) host.toast(I18n.t("save_failed"));
                            reload();
                        }
                    });
                } else if (it.equals(I18n.t("contact_rename"))) {
                    TextPrompt.show(ctx, I18n.t("contact_name"), name, TextPrompt.TEXT, I18n.t("ok"), new TextPrompt.OnText() {
                        @Override public void onText(String t) {
                            if (t.trim().isEmpty()) return;
                            if (PhoneBook.rename(ctx, contactId, t.trim())) name = t.trim();
                            else host.toast(I18n.t("save_failed"));
                            Sms.clearNameCache();
                            host.invalidate();
                        }
                    });
                } else if (it.equals(I18n.t("msg_copy"))) {
                    ((ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("contact", r.value));
                    host.toast(I18n.t("msg_copied"));
                } else if (it.equals(I18n.t("contact_delete_line"))) {
                    if (!PhoneBook.deleteData(ctx, r.dataId)) host.toast(I18n.t("save_failed"));
                    reload();
                } else if (it.equals(I18n.t("contact_edit_stock"))) {
                    host.startSafe(new Intent(Intent.ACTION_EDIT,
                            Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, String.valueOf(contactId))));
                } else {
                    host.showPopup(new Popup(new String[]{I18n.t("contact_delete_yes") + ": " + name, I18n.t("cancel")}, new Popup.OnPick() {
                        @Override public void onPick(int j) {
                            if (j != 0) return;
                            if (PhoneBook.delete(ctx, contactId)) host.pop();
                            else host.toast(I18n.t("save_failed"));
                        }
                    }));
                }
            }
        }));
    }
}

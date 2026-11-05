package com.candybar.launcher;

import android.database.ContentObserver;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;
import android.view.KeyEvent;

import com.candybar.launcher.contacts.Card;
import com.candybar.launcher.contacts.GoogleCsv;
import com.candybar.launcher.contacts.PhoneBook;
import com.candybar.launcher.contacts.VCard;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Contacts: alphabetical list with keypad (T9) search. Centre opens the card, Call key calls, Options:
 * new contact / message / delete / import (vCard or Google CSV from the phone storage).
 */
public final class ContactsScreen extends Screen {
    private final MsgDraw draw = new MsgDraw();
    private List<PhoneBook.Person> people = new ArrayList<>();
    private List<ContactPickerScreen.Entry> all = new ArrayList<>(), shown = new ArrayList<>();
    private String filter = "";
    private int selected = 0, first = 0;
    private ContentObserver observer;

    public ContactsScreen(ScreenView host) { super(host); }

    @Override public String title() { return I18n.t("contacts_app"); }
    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String centerSoftkey() { return shown.isEmpty() ? null : I18n.t("open"); }
    @Override public String rightSoftkey() { return filter.isEmpty() ? I18n.t("back") : I18n.t("clear"); }

    @Override public void onShow() {
        observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override public void onChange(boolean self) {
                PhoneBook.clearCaches();
                reload();
            }
        };
        // the provider announces changes on the authority root, which observers of /contacts don't receive
        host.getContext().getContentResolver().registerContentObserver(ContactsContract.AUTHORITY_URI, true, observer);
        reload();
    }

    @Override public void onResume() { PhoneBook.clearCaches(); reload(); }

    @Override public void onHide() {
        if (observer != null) host.getContext().getContentResolver().unregisterContentObserver(observer);
    }

    private void reload() {
        long keep = selected < shown.size() ? shown.get(selected).contactId : -1;
        people = PhoneBook.all(host.getContext());
        all = new ArrayList<>();
        for (PhoneBook.Person p : people) {
            StringBuilder digits = new StringBuilder();
            for (String n : p.numbers) digits.append(T9.digits(n)).append(' ');
            String label = p.numbers.isEmpty() ? "" : p.numberLabels.get(0);
            if (p.numbers.size() > 1) label += (label.isEmpty() ? "" : "  ") + "+" + (p.numbers.size() - 1);
            all.add(new ContactPickerScreen.Entry(p.id, p.name, p.primary(), label, digits.toString()));
        }
        apply();
        for (int i = 0; i < shown.size(); i++) if (shown.get(i).contactId == keep) selected = i;
        host.invalidate();
    }

    private void apply() {
        if (filter.isEmpty()) shown = all;
        else {
            shown = new ArrayList<>();
            for (ContactPickerScreen.Entry e : all) if (T9.matches(e.t9, e.digits, filter)) shown.add(e);
        }
        selected = 0;
        first = 0;
    }

    @Override
    public void draw(Canvas c, Rect content) {
        int rows = MsgDraw.contactRows(content);
        if (selected < first) first = selected;
        if (selected >= first + rows) first = selected - rows + 1;
        draw.drawContacts(host.shell(), c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, shown, selected, first, filter);
    }

    private ContactPickerScreen.Entry current() { return selected < shown.size() ? shown.get(selected) : null; }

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
                if (current() != null) host.push(new ContactCardScreen(host, current().contactId, current().name));
                return true;
            case Keys.CALL:
                if (current() != null && !current().number.isEmpty()) host.call(current().number);
                return true;
            case Keys.LSK: options(); return true;
            case Keys.RSK:
                // no C key on this phone: like the dialer, one digit per press, then back
                if (!filter.isEmpty()) { filter = filter.substring(0, filter.length() - 1); apply(); return true; }
                host.pop();
                return true;
            default:
                return false;
        }
    }

    private void options() {
        final ContactPickerScreen.Entry cur = current();
        List<String> l = new ArrayList<>();
        l.add(I18n.t("contact_new"));
        if (cur != null && !cur.number.isEmpty()) l.add(I18n.t("msg_write"));
        if (cur != null) l.add(I18n.t("contact_delete"));
        l.add(I18n.t("contact_import"));
        final String[] items = l.toArray(new String[0]);
        host.showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                String it = items[i];
                if (it.equals(I18n.t("contact_new"))) newContact();
                else if (it.equals(I18n.t("msg_write"))) host.composeTo(cur.number, null);
                else if (it.equals(I18n.t("contact_delete"))) confirmDelete(cur);
                else chooseImportFile();
            }
        }));
    }

    private void newContact() {
        TextPrompt.show(host.getContext(), I18n.t("contact_name"), "", TextPrompt.TEXT, I18n.t("ok"), new TextPrompt.OnText() {
            @Override public void onText(final String name) {
                if (name.trim().isEmpty()) return;
                TextPrompt.show(host.getContext(), I18n.t("contact_number"), "", TextPrompt.PHONE, I18n.t("ok"), new TextPrompt.OnText() {
                    @Override public void onText(String number) {
                        host.toast(PhoneBook.create(host.getContext(), name.trim(), number) ? I18n.t("saved") : I18n.t("save_failed"));
                    }
                });
            }
        });
    }

    private void confirmDelete(final ContactPickerScreen.Entry cur) {
        host.showPopup(new Popup(new String[]{I18n.t("contact_delete_yes") + ": " + cur.name, I18n.t("cancel")}, new Popup.OnPick() {
            @Override public void onPick(int i) {
                if (i == 0 && !PhoneBook.delete(host.getContext(), cur.contactId)) host.toast(I18n.t("save_failed"));
            }
        }));
    }

    // ---------------------------------------------------------------- import

    /** .vcf / .csv files in the usual places (storage root, Download, bluetooth). */
    private static List<File> importFiles() {
        List<File> out = new ArrayList<>();
        File root = Environment.getExternalStorageDirectory();
        for (File dir : new File[]{root, new File(root, "Download"), new File(root, "bluetooth"), new File(root, "Documents")}) {
            File[] fs = dir.listFiles();
            if (fs == null) continue;
            for (File f : fs) {
                String n = f.getName().toLowerCase(Locale.US);
                if (f.isFile() && (n.endsWith(".vcf") || n.endsWith(".csv"))) out.add(f);
            }
        }
        Collections.sort(out, new java.util.Comparator<File>() {
            @Override public int compare(File a, File b) { return Long.compare(b.lastModified(), a.lastModified()); }
        });
        return out;
    }

    private void chooseImportFile() {
        final List<File> files = importFiles();
        if (files.isEmpty()) {
            host.toast(I18n.t("import_no_files"));
            return;
        }
        String[] names = new String[files.size()];
        File root = Environment.getExternalStorageDirectory();
        for (int i = 0; i < names.length; i++) names[i] = files.get(i).getAbsolutePath().replace(root.getAbsolutePath() + "/", "");
        host.showPopup(new Popup(names, new Popup.OnPick() {
            @Override public void onPick(int i) {
                importFile(host, files.get(i), new Runnable() {
                    @Override public void run() { reload(); }
                });
            }
        }));
    }

    /** Reads a .vcf / .csv, asks for confirmation, imports in the background, shows the summary. */
    public static void importFile(final ScreenView host, final File f, final Runnable onDone) {
        host.toast(I18n.t("import_reading"));
        new Thread(new Runnable() {
            @Override public void run() {
                List<Card> cards;
                try {
                    String text = read(f);
                    cards = f.getName().toLowerCase(Locale.US).endsWith(".csv") ? GoogleCsv.parse(text) : VCard.parse(text);
                } catch (Exception e) {
                    android.util.Log.w("CANDYBAR", "import read failed", e);
                    cards = null;
                }
                final List<Card> result = cards;
                host.post(new Runnable() {
                    @Override public void run() {
                        if (result == null || result.isEmpty()) { host.toast(I18n.t("import_nothing")); return; }
                        host.showPopup(new Popup(new String[]{String.format(I18n.t("import_confirm"), result.size()), I18n.t("cancel")},
                                new Popup.OnPick() {
                                    @Override public void onPick(int i) { if (i == 0) runImport(host, result, onDone); }
                                }));
                    }
                });
            }
        }).start();
    }

    private static void runImport(final ScreenView host, final List<Card> cards, final Runnable onDone) {
        host.toast(I18n.t("import_running"));
        new Thread(new Runnable() {
            @Override public void run() {
                final PhoneBook.ImportResult r = PhoneBook.importCards(host.getContext(), cards, null);
                host.post(new Runnable() {
                    @Override public void run() {
                        host.showPopup(new Popup(new String[]{
                                I18n.t("import_added") + ": " + r.added,
                                I18n.t("import_merged") + ": " + r.merged,
                                I18n.t("import_unchanged") + ": " + r.unchanged,
                                I18n.t("import_failed") + ": " + r.failed,
                                I18n.t("import_photos") + ": " + r.photos + (r.photoFailed > 0 ? " (" + I18n.t("import_failed")
                                        + " " + r.photoFailed + ")" : "")}, new Popup.OnPick() {
                            @Override public void onPick(int i) { }
                        }));
                        Sms.clearNameCache();
                        PhoneBook.clearCaches();
                        if (onDone != null) onDone.run();
                    }
                });
            }
        }).start();
    }

    private static String read(File f) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) bo.write(buf, 0, n);
        }
        return new String(bo.toByteArray(), "UTF-8");
    }
}

package com.candybar.launcher.contacts;

import android.content.ContentProviderOperation;
import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.provider.ContactsContract.CommonDataKinds.Email;
import android.provider.ContactsContract.CommonDataKinds.Event;
import android.provider.ContactsContract.CommonDataKinds.Nickname;
import android.provider.ContactsContract.CommonDataKinds.Note;
import android.provider.ContactsContract.CommonDataKinds.Organization;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.CommonDataKinds.Photo;
import android.provider.ContactsContract.CommonDataKinds.StructuredName;
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal;
import android.provider.ContactsContract.CommonDataKinds.Website;
import android.provider.ContactsContract.Data;
import android.provider.ContactsContract.RawContacts;
import android.util.Log;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Contacts provider access for our Contacts app: list, details, create, delete, import. */
public final class PhoneBook {
    /** This phone keeps its own contacts in a local account. */
    static final String LOCAL_TYPE = "com.android.localphone", LOCAL_NAME = "PHONE";

    public static final class Person {
        public final long id;
        public final String name;
        public boolean hasPhoto;
        public final List<String> numbers = new ArrayList<>();
        public final List<String> numberLabels = new ArrayList<>();

        public Person(long id, String name) {
            this.id = id;
            this.name = name == null ? "" : name;
        }

        public String primary() { return numbers.isEmpty() ? null : numbers.get(0); }
    }

    /** One line of the contact card. */
    public static final class Row {
        public static final int PHONE = 1, EMAIL = 2, ADDRESS = 3, BIRTHDAY = 4, NOTE = 5, ORG = 6, WEBSITE = 7, NICKNAME = 8;
        public final int kind;
        public final String label, value;
        public final long dataId;

        Row(int kind, String label, String value, long dataId) {
            this.kind = kind;
            this.label = label;
            this.value = value;
            this.dataId = dataId;
        }
    }

    private PhoneBook() { }

    // ---------------------------------------------------------------- reading

    /** All contacts (visible ones), alphabetical, with their phone numbers. */
    public static List<Person> all(Context ctx) {
        if (com.candybar.launcher.Demo.on) return com.candybar.launcher.Demo.persons();
        Map<Long, Person> map = new LinkedHashMap<>();
        ContentResolver cr = ctx.getContentResolver();
        Cursor c = null;
        try {
            c = cr.query(ContactsContract.Contacts.CONTENT_URI,
                    new String[]{ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME, ContactsContract.Contacts.PHOTO_ID},
                    null, null, ContactsContract.Contacts.DISPLAY_NAME + " COLLATE LOCALIZED ASC");
            while (c != null && c.moveToNext()) {
                Person p = new Person(c.getLong(0), c.getString(1));
                p.hasPhoto = !c.isNull(2) && c.getLong(2) > 0;
                map.put(p.id, p);
            }
            if (c != null) c.close();
            c = cr.query(Phone.CONTENT_URI, new String[]{Phone.CONTACT_ID, Phone.NUMBER, Phone.TYPE, Phone.LABEL},
                    null, null, Phone.IS_SUPER_PRIMARY + " DESC, " + Phone._ID + " ASC");
            while (c != null && c.moveToNext()) {
                Person p = map.get(c.getLong(0));
                if (p == null || c.getString(1) == null) continue;
                p.numbers.add(c.getString(1));
                CharSequence l = Phone.getTypeLabel(ctx.getResources(), c.getInt(2), c.getString(3));
                p.numberLabels.add(l == null ? "" : l.toString());
            }
        } catch (Exception e) {
            Log.w("CANDYBAR", "contacts list failed", e);
        } finally {
            if (c != null) c.close();
        }
        return new ArrayList<>(map.values());
    }

    public static List<Row> details(Context ctx, long contactId) {
        List<Row> rows = new ArrayList<>();
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(Data.CONTENT_URI,
                    new String[]{Data._ID, Data.MIMETYPE, Data.DATA1, Data.DATA2, Data.DATA3, Data.DATA4},
                    Data.CONTACT_ID + " = ?", new String[]{String.valueOf(contactId)}, Data._ID + " ASC");
            List<Row> phones = new ArrayList<>(), rest = new ArrayList<>();
            while (c != null && c.moveToNext()) {
                long id = c.getLong(0);
                String mt = c.getString(1), d1 = c.getString(2), d3 = c.getString(4);
                int type = c.isNull(3) ? 0 : c.getInt(3);
                if (d1 == null || d1.trim().isEmpty()) continue;
                android.content.res.Resources res = ctx.getResources();
                if (Phone.CONTENT_ITEM_TYPE.equals(mt)) {
                    phones.add(new Row(Row.PHONE, str(Phone.getTypeLabel(res, type, d3)), d1, id));
                } else if (Email.CONTENT_ITEM_TYPE.equals(mt)) {
                    rest.add(new Row(Row.EMAIL, str(Email.getTypeLabel(res, type, d3)), d1, id));
                } else if (StructuredPostal.CONTENT_ITEM_TYPE.equals(mt)) {
                    rest.add(new Row(Row.ADDRESS, str(StructuredPostal.getTypeLabel(res, type, d3)), d1, id));
                } else if (Event.CONTENT_ITEM_TYPE.equals(mt)) {
                    rest.add(new Row(Row.BIRTHDAY, type == Event.TYPE_BIRTHDAY ? null : d3, d1, id));
                } else if (Note.CONTENT_ITEM_TYPE.equals(mt)) {
                    rest.add(new Row(Row.NOTE, null, d1, id));
                } else if (Organization.CONTENT_ITEM_TYPE.equals(mt)) {
                    String title = c.getString(5);   // data4 = title
                    rest.add(new Row(Row.ORG, title, d1, id));
                } else if (Website.CONTENT_ITEM_TYPE.equals(mt)) {
                    rest.add(new Row(Row.WEBSITE, type == Website.TYPE_CUSTOM ? d3 : null, d1, id));
                } else if (Nickname.CONTENT_ITEM_TYPE.equals(mt)) {
                    rest.add(new Row(Row.NICKNAME, null, d1, id));
                }
            }
            rows.addAll(phones);
            rows.addAll(rest);
        } catch (Exception e) {
            Log.w("CANDYBAR", "contact details failed", e);
        } finally {
            if (c != null) c.close();
        }
        return rows;
    }

    private static final Map<Long, android.graphics.Bitmap> photoCache = new java.util.HashMap<>();

    /** Contact thumbnail (cached; null when the contact has none). */
    public static android.graphics.Bitmap photo(Context ctx, long contactId) {
        if (contactId < 0) return null;
        if (photoCache.containsKey(contactId)) return photoCache.get(contactId);
        android.graphics.Bitmap b = null;
        try {
            Uri u = android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId);
            java.io.InputStream in = ContactsContract.Contacts.openContactPhotoInputStream(ctx.getContentResolver(), u);
            if (in != null) {
                b = android.graphics.BitmapFactory.decodeStream(in);
                in.close();
            }
        } catch (Exception ignored) { }
        photoCache.put(contactId, b);
        return b;
    }

    /** Contact id for a phone number, cached; -1 if unknown. */
    private static final Map<String, Long> idByNumber = new java.util.HashMap<>();

    public static long idForNumber(Context ctx, String number) {
        if (number == null || number.isEmpty()) return -1;
        Long v = idByNumber.get(number);
        if (v != null) return v;
        long id = -1;
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                    new String[]{ContactsContract.PhoneLookup._ID}, null, null, null);
            if (c != null && c.moveToFirst()) id = c.getLong(0);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        idByNumber.put(number, id);
        return id;
    }

    public static void clearCaches() {
        photoCache.clear();
        idByNumber.clear();
    }

    private static String str(CharSequence s) { return s == null ? null : s.toString(); }

    // ---------------------------------------------------------------- writing

    /** Account new contacts go to: the account the existing local contacts use (null = phone-only). */
    private static String[] account(Context ctx) {
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(RawContacts.CONTENT_URI, new String[]{RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME},
                    RawContacts.DELETED + " = 0 AND " + RawContacts.ACCOUNT_TYPE + " = ?", new String[]{LOCAL_TYPE}, null);
            if (c != null && c.moveToFirst()) return new String[]{c.getString(0), c.getString(1)};
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return new String[]{LOCAL_TYPE, LOCAL_NAME};
    }

    public static boolean create(Context ctx, String name, String number) {
        Card c = new Card();
        c.formattedName = name;
        if (number != null && !number.trim().isEmpty()) c.phones.add(new Card.Item("cell", null, number.trim()));
        return insert(ctx, c, account(ctx));
    }

    public static boolean delete(Context ctx, long contactId) {
        try {
            return ctx.getContentResolver().delete(RawContacts.CONTENT_URI, RawContacts.CONTACT_ID + " = ?",
                    new String[]{String.valueOf(contactId)}) > 0;
        } catch (Exception e) {
            Log.w("CANDYBAR", "delete contact failed", e);
            return false;
        }
    }

    /** Adds a phone number to an existing contact (its first raw contact). */
    public static boolean addPhone(Context ctx, long contactId, String number) {
        long raw = firstRaw(ctx, contactId);
        if (raw < 0) return false;
        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI).withValue(Data.RAW_CONTACT_ID, raw)
                .withValue(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER, number)
                .withValue(Phone.TYPE, Phone.TYPE_MOBILE).build());
        return apply(ctx, ops);
    }

    /** Replaces the display name (structured name rows of all raw contacts). */
    public static boolean rename(Context ctx, long contactId, String name) {
        try {
            ArrayList<ContentProviderOperation> ops = new ArrayList<>();
            ops.add(ContentProviderOperation.newDelete(Data.CONTENT_URI)
                    .withSelection(Data.CONTACT_ID + " = ? AND " + Data.MIMETYPE + " = ?",
                            new String[]{String.valueOf(contactId), StructuredName.CONTENT_ITEM_TYPE}).build());
            ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI).withValue(Data.RAW_CONTACT_ID, firstRaw(ctx, contactId))
                    .withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                    .withValue(StructuredName.DISPLAY_NAME, name).build());
            return apply(ctx, ops);
        } catch (Exception e) {
            Log.w("CANDYBAR", "rename failed", e);
            return false;
        }
    }

    public static boolean deleteData(Context ctx, long dataId) {
        try {
            return ctx.getContentResolver().delete(Uri.withAppendedPath(Data.CONTENT_URI, String.valueOf(dataId)), null, null) > 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static long firstRaw(Context ctx, long contactId) {
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(RawContacts.CONTENT_URI, new String[]{RawContacts._ID},
                    RawContacts.CONTACT_ID + " = ? AND " + RawContacts.DELETED + " = 0", new String[]{String.valueOf(contactId)}, null);
            if (c != null && c.moveToFirst()) return c.getLong(0);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return -1;
    }

    private static boolean apply(Context ctx, ArrayList<ContentProviderOperation> ops) {
        try {
            ctx.getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops);
            return true;
        } catch (Exception e) {
            Log.w("CANDYBAR", "contacts batch failed", e);
            return false;
        }
    }

    // ---------------------------------------------------------------- import

    public static final class ImportResult {
        public int added, merged, unchanged, failed, photos, photoFailed;
    }

    public interface Progress { void onProgress(int done, int total); }

    /**
     * Imports cards. A card whose name matches an existing contact (case-insensitive) is merged: only phone
     * numbers and e-mails the contact doesn't have yet are added. Everything else becomes a new contact.
     */
    public static ImportResult importCards(Context ctx, List<Card> cards, Progress progress) {
        ImportResult r = new ImportResult();
        String[] acc = account(ctx);
        Map<String, Person> byName = new LinkedHashMap<>();
        for (Person p : all(ctx)) byName.put(p.name.trim().toLowerCase(new Locale("tr")), p);
        int done = 0;
        for (Card c : cards) {
            Person existing = byName.get(c.displayName().trim().toLowerCase(new Locale("tr")));
            boolean wantPhoto = existing == null || !existing.hasPhoto;
            if (wantPhoto && c.photo != null) c.photo = PhotoFetch.shrink(c.photo);
            if (wantPhoto && c.photo == null && c.photoUrl != null) {
                c.photo = PhotoFetch.fetch(c.photoUrl);
                if (c.photo != null) r.photos++;
                else r.photoFailed++;
            }
            if (existing == null) {
                if (insert(ctx, c, acc)) r.added++;
                else r.failed++;
            } else {
                int m = merge(ctx, existing, c);
                if (m < 0) r.failed++;
                else if (m == 0) r.unchanged++;
                else r.merged++;
            }
            if (progress != null) progress.onProgress(++done, cards.size());
        }
        return r;
    }

    /** @return number of values added, or -1 on failure. */
    private static int merge(Context ctx, Person p, Card c) {
        long raw = firstRaw(ctx, p.id);
        if (raw < 0) return -1;
        List<String> emails = new ArrayList<>();
        for (Row row : details(ctx, p.id)) if (row.kind == Row.EMAIL) emails.add(row.value.toLowerCase(Locale.US));
        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        List<String> have = new ArrayList<>(p.numbers);
        for (Card.Item ph : c.phones) {
            if (containsNumber(have, ph.value)) continue;
            have.add(ph.value);
            ops.add(phoneOp(raw, -1, ph));
        }
        for (Card.Item em : c.emails) {
            if (!emails.contains(em.value.toLowerCase(Locale.US))) ops.add(emailOp(raw, -1, em));
        }
        if (!p.hasPhoto && c.photo != null) ops.add(photoOp(raw, -1, c.photo));
        if (ops.isEmpty()) return 0;
        return apply(ctx, ops) ? ops.size() : -1;
    }

    /** One contact per batch (a failure only loses that contact). */
    static boolean insert(Context ctx, Card c, String[] acc) {
        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        ops.add(ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                .withValue(RawContacts.ACCOUNT_TYPE, acc[0]).withValue(RawContacts.ACCOUNT_NAME, acc[1]).build());
        ContentProviderOperation.Builder n = ContentProviderOperation.newInsert(Data.CONTENT_URI)
                .withValueBackReference(Data.RAW_CONTACT_ID, 0)
                .withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                .withValue(StructuredName.DISPLAY_NAME, c.displayName());
        if (c.given != null) n.withValue(StructuredName.GIVEN_NAME, c.given);
        if (c.family != null) n.withValue(StructuredName.FAMILY_NAME, c.family);
        if (c.middle != null) n.withValue(StructuredName.MIDDLE_NAME, c.middle);
        if (c.prefix != null) n.withValue(StructuredName.PREFIX, c.prefix);
        if (c.suffix != null) n.withValue(StructuredName.SUFFIX, c.suffix);
        ops.add(n.build());
        List<String> seen = new ArrayList<>();
        for (Card.Item ph : c.phones) {
            if (containsNumber(seen, ph.value)) continue;   // same number twice in one card
            seen.add(ph.value);
            ops.add(phoneOp(-1, 0, ph));
        }
        for (Card.Item em : c.emails) ops.add(emailOp(-1, 0, em));
        for (Card.Item u : c.urls) {
            ContentProviderOperation.Builder b = data(-1, 0, Website.CONTENT_ITEM_TYPE).withValue(Website.URL, u.value);
            if (u.label != null) b.withValue(Website.TYPE, Website.TYPE_CUSTOM).withValue(Website.LABEL, u.label);
            else b.withValue(Website.TYPE, Website.TYPE_OTHER);
            ops.add(b.build());
        }
        for (Card.Address a : c.addresses) {
            ContentProviderOperation.Builder b = data(-1, 0, StructuredPostal.CONTENT_ITEM_TYPE);
            String formatted = a.formatted != null ? a.formatted : join(a.street, a.extended, a.poBox, a.postcode, a.city, a.region, a.country);
            b.withValue(StructuredPostal.FORMATTED_ADDRESS, formatted);
            if (a.street != null) b.withValue(StructuredPostal.STREET, a.street);
            if (a.city != null) b.withValue(StructuredPostal.CITY, a.city);
            if (a.region != null) b.withValue(StructuredPostal.REGION, a.region);
            if (a.postcode != null) b.withValue(StructuredPostal.POSTCODE, a.postcode);
            if (a.country != null) b.withValue(StructuredPostal.COUNTRY, a.country);
            if (a.poBox != null) b.withValue(StructuredPostal.POBOX, a.poBox);
            if (a.label != null) b.withValue(StructuredPostal.TYPE, StructuredPostal.TYPE_CUSTOM).withValue(StructuredPostal.LABEL, a.label);
            else b.withValue(StructuredPostal.TYPE, "home".equals(a.kind) ? StructuredPostal.TYPE_HOME
                    : "work".equals(a.kind) ? StructuredPostal.TYPE_WORK : StructuredPostal.TYPE_OTHER);
            ops.add(b.build());
        }
        if (c.photo != null) ops.add(photoOp(-1, 0, c.photo));
        String bday = c.birthdayIso();
        if (bday != null) ops.add(data(-1, 0, Event.CONTENT_ITEM_TYPE).withValue(Event.START_DATE, bday)
                .withValue(Event.TYPE, Event.TYPE_BIRTHDAY).build());
        if (c.note != null) ops.add(data(-1, 0, Note.CONTENT_ITEM_TYPE).withValue(Note.NOTE, c.note).build());
        if (c.nickname != null) ops.add(data(-1, 0, Nickname.CONTENT_ITEM_TYPE).withValue(Nickname.NAME, c.nickname).build());
        if (c.org != null || c.title != null) {
            ContentProviderOperation.Builder b = data(-1, 0, Organization.CONTENT_ITEM_TYPE);
            if (c.org != null) b.withValue(Organization.COMPANY, c.org);
            if (c.title != null) b.withValue(Organization.TITLE, c.title);
            ops.add(b.build());
        }
        return apply(ctx, ops);
    }

    /** Data row for a raw contact id, or back-referencing op #backRef when raw < 0. */
    private static ContentProviderOperation.Builder data(long raw, int backRef, String mime) {
        ContentProviderOperation.Builder b = ContentProviderOperation.newInsert(Data.CONTENT_URI);
        if (raw >= 0) b.withValue(Data.RAW_CONTACT_ID, raw);
        else b.withValueBackReference(Data.RAW_CONTACT_ID, backRef);
        return b.withValue(Data.MIMETYPE, mime);
    }

    private static ContentProviderOperation phoneOp(long raw, int backRef, Card.Item ph) {
        ContentProviderOperation.Builder b = data(raw, backRef, Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER, ph.value);
        if (ph.label != null) return b.withValue(Phone.TYPE, Phone.TYPE_CUSTOM).withValue(Phone.LABEL, ph.label).build();
        int t;
        switch (ph.kind == null ? "other" : ph.kind) {
            case "cell": t = Phone.TYPE_MOBILE; break;
            case "home": t = Phone.TYPE_HOME; break;
            case "work": t = Phone.TYPE_WORK; break;
            case "main": t = Phone.TYPE_MAIN; break;
            case "fax": case "homefax": t = Phone.TYPE_FAX_HOME; break;
            case "workfax": t = Phone.TYPE_FAX_WORK; break;
            case "pager": t = Phone.TYPE_PAGER; break;
            default: t = Phone.TYPE_OTHER;
        }
        return b.withValue(Phone.TYPE, t).build();
    }

    private static ContentProviderOperation photoOp(long raw, int backRef, byte[] jpeg) {
        return data(raw, backRef, Photo.CONTENT_ITEM_TYPE).withValue(Photo.PHOTO, jpeg).withValue(Data.IS_SUPER_PRIMARY, 1).build();
    }

    private static ContentProviderOperation emailOp(long raw, int backRef, Card.Item em) {
        ContentProviderOperation.Builder b = data(raw, backRef, Email.CONTENT_ITEM_TYPE).withValue(Email.ADDRESS, em.value);
        if (em.label != null) return b.withValue(Email.TYPE, Email.TYPE_CUSTOM).withValue(Email.LABEL, em.label).build();
        return b.withValue(Email.TYPE, "home".equals(em.kind) ? Email.TYPE_HOME : "work".equals(em.kind) ? Email.TYPE_WORK
                : Email.TYPE_OTHER).build();
    }

    /**
     * Same number regardless of formatting: "0555 123 45 67" = "055-512-34567" = "+90 555 123 4567".
     * Compares the last 10 digits (Turkish national number); short numbers must match exactly.
     * (PhoneNumberUtils.compare missed spaced vs dashed forms on this phone.)
     */
    public static boolean sameNumber(String a, String b) {
        String x = a == null ? "" : a.replaceAll("[^0-9]", ""), y = b == null ? "" : b.replaceAll("[^0-9]", "");
        if (x.isEmpty() || y.isEmpty()) return false;
        if (x.length() < 7 || y.length() < 7) return x.equals(y);
        int n = Math.min(10, Math.min(x.length(), y.length()));
        return x.substring(x.length() - n).equals(y.substring(y.length() - n));
    }

    private static boolean containsNumber(List<String> list, String number) {
        for (String n : list) if (sameNumber(n, number)) return true;
        return false;
    }

    private static String join(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.trim().isEmpty()) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(p.trim());
        }
        return sb.toString();
    }
}

package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Messaging layout shared by every interface: conversation list (avatar, name, snippet, time) and
 * chat bubbles (incoming left, outgoing right, newest at the bottom). Colours come from the shell.
 */
final class MsgDraw {
    static final int THREAD_ROW = 40;
    private static final int TEXT = 12, META = 9, PAD_X = 7, PAD_Y = 5, GAP = 4, DAY_H = 18;
    private static final int[] AVATAR = {0xFF3D72C2, 0xFFE0632B, 0xFF3FA34D, 0xFF8E44AD, 0xFFC0392B, 0xFF16A085, 0xFFD4A017};

    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();

    // ---------------------------------------------------------------- conversation list

    static int threadRows(Rect a) { return Math.max(1, a.height() / THREAD_ROW); }

    void drawThreads(Shell sh, Canvas c, Rect full, Rect a, List<Sms.Thread> threads, int selected, int first) {
        sh.drawListBackground(c, full, a);
        if (threads.isEmpty()) {
            empty(sh, c, a, I18n.t("msg_none"));
            return;
        }
        int rows = Math.min(threads.size() - first, threadRows(a));
        for (int r = 0; r < rows; r++) {
            int i = first + r;
            Sms.Thread t = threads.get(i);
            float top = a.top + r * THREAD_ROW;
            boolean sel = i == selected;
            if (sel) {
                rf.set(a.left + 2, top + 1, a.right - 2, top + THREAD_ROW - 1);
                sh.drawListHighlight(c, rf);
            } else if (r > 0) {
                p.setColor(sh.listSubText(false) & 0x30FFFFFF);
                c.drawRect(a.left + 8, top, a.right - 8, top + 1, p);
            }
            avatar(c, t.title(), com.candybar.launcher.contacts.PhoneBook.photo(sh.ctx,
                    com.candybar.launcher.contacts.PhoneBook.idForNumber(sh.ctx, t.address)), a.left + 18, top + THREAD_ROW / 2f, 13);

            float x = a.left + 37, right = a.right - 6;
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(META + 1);
            tp.setColor(sh.listSubText(sel));
            String when = shortTime(t.date);
            float ww = tp.measureText(when);
            c.drawText(when, right - ww, top + 15, tp);

            boolean unread = t.unread > 0;
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(13);
            tp.setColor(sh.listText(sel));
            c.drawText(ellipsize(t.title(), right - x - ww - 6), x, top + 16, tp);

            float sx = x;
            if (unread) {   // unread badge before the snippet
                String n = String.valueOf(t.unread);
                tp.setTextSize(9);
                float bw = Math.max(13, tp.measureText(n) + 7);
                rf.set(x, top + 22, x + bw, top + 34);
                p.setColor(sh.bubbleStyle().focus);
                c.drawRoundRect(rf, 6, 6, p);
                tp.setColor(0xFFFFFFFF);
                c.drawText(n, x + (bw - tp.measureText(n)) / 2f, top + 31, tp);
                sx += bw + 4;
            }
            tp.setTypeface(unread ? Fonts.BOLD : Fonts.NORMAL);
            tp.setTextSize(11);
            tp.setColor(unread ? sh.listText(sel) : sh.listSubText(sel));
            String snip = (t.lastOutgoing ? I18n.t("msg_you") + ": " : "") + (t.snippet == null ? "" : t.snippet.replace('\n', ' '));
            c.drawText(ellipsize(snip, right - sx), sx, top + 32, tp);
        }
    }

    // ---------------------------------------------------------------- contact picker

    static final int FILTER_H = 22;

    static int contactRows(Rect a) { return Math.max(1, (a.height() - FILTER_H) / THREAD_ROW); }

    void drawContacts(Shell sh, Canvas c, Rect full, Rect a, List<ContactPickerScreen.Entry> list, int selected,
                      int first, String filter) {
        sh.drawListBackground(c, full, a);
        // search field: the typed keypad digits
        rf.set(a.left + 4, a.top + 3, a.right - 4, a.top + FILTER_H - 2);
        p.setColor(sh.listSubText(false) & 0x30FFFFFF);
        c.drawRoundRect(rf, 4, 4, p);
        tp.setTypeface(filter.isEmpty() ? Fonts.NORMAL : Fonts.BOLD);
        tp.setTextSize(12);
        tp.setColor(filter.isEmpty() ? sh.listSubText(false) : sh.listText(false));
        c.drawText(filter.isEmpty() ? I18n.t("contacts_filter") + "…  (2-9)" : filter, a.left + 10, a.top + 16, tp);

        Rect r = new Rect(a.left, a.top + FILTER_H, a.right, a.bottom);
        if (list.isEmpty()) {
            empty(sh, c, r, I18n.t("contacts_none"));
            return;
        }
        int rows = Math.min(list.size() - first, contactRows(a));
        for (int k = 0; k < rows; k++) {
            int i = first + k;
            ContactPickerScreen.Entry e = list.get(i);
            float top = r.top + k * THREAD_ROW;
            boolean sel = i == selected;
            if (sel) {
                rf.set(r.left + 2, top + 1, r.right - 2, top + THREAD_ROW - 1);
                sh.drawListHighlight(c, rf);
            } else if (k > 0) {
                p.setColor(sh.listSubText(false) & 0x30FFFFFF);
                c.drawRect(r.left + 8, top, r.right - 8, top + 1, p);
            }
            avatar(c, e.name, com.candybar.launcher.contacts.PhoneBook.photo(sh.ctx, e.contactId), r.left + 18, top + THREAD_ROW / 2f, 13);
            float x = r.left + 37, right = r.right - 6;
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(13);
            tp.setColor(sh.listText(sel));
            c.drawText(ellipsize(e.name, right - x), x, top + 16, tp);
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(11);
            tp.setColor(sh.listSubText(sel));
            c.drawText(ellipsize(e.number + (e.label.isEmpty() ? "" : "  ·  " + e.label), right - x), x, top + 32, tp);
        }
    }

    // ---------------------------------------------------------------- contact card

    static final int CARD_HEAD = 44, CARD_ROW = 34;

    static int cardRows(Rect a) { return Math.max(1, (a.height() - CARD_HEAD) / CARD_ROW); }

    void drawCard(Shell sh, Canvas c, Rect full, Rect a, long contactId, String name,
                  List<com.candybar.launcher.contacts.PhoneBook.Row> rows, int selected, int first) {
        sh.drawListBackground(c, full, a);
        avatar(c, name, com.candybar.launcher.contacts.PhoneBook.photo(sh.ctx, contactId), a.left + 24, a.top + CARD_HEAD / 2f, 18);
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(15);
        tp.setColor(sh.listText(false));
        c.drawText(ellipsize(name, a.width() - 56), a.left + 48, a.top + CARD_HEAD / 2f + 5, tp);
        p.setColor(sh.listSubText(false) & 0x40FFFFFF);
        c.drawRect(a.left + 6, a.top + CARD_HEAD - 1, a.right - 6, a.top + CARD_HEAD, p);
        Rect r = new Rect(a.left, a.top + CARD_HEAD, a.right, a.bottom);
        if (rows.isEmpty()) {
            empty(sh, c, r, I18n.t("contact_empty"));
            return;
        }
        int n = Math.min(rows.size() - first, cardRows(a));
        for (int k = 0; k < n; k++) {
            int i = first + k;
            com.candybar.launcher.contacts.PhoneBook.Row row = rows.get(i);
            float top = r.top + k * CARD_ROW;
            boolean sel = i == selected;
            if (sel) {
                rf.set(r.left + 2, top + 1, r.right - 2, top + CARD_ROW - 1);
                sh.drawListHighlight(c, rf);
            }
            float x = r.left + 10, w = r.width() - 20;
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(10);
            tp.setColor(sh.listSubText(sel));
            c.drawText(ellipsize(rowLabel(row), w), x, top + 12, tp);
            tp.setTypeface(row.kind == com.candybar.launcher.contacts.PhoneBook.Row.PHONE ? Fonts.BOLD : Fonts.NORMAL);
            tp.setTextSize(13);
            tp.setColor(sh.listText(sel));
            c.drawText(ellipsize(rowValue(row).replace('\n', ' '), w), x, top + 28, tp);
        }
    }

    private static String rowLabel(com.candybar.launcher.contacts.PhoneBook.Row r) {
        String kind;
        switch (r.kind) {
            case com.candybar.launcher.contacts.PhoneBook.Row.PHONE: kind = I18n.t("contact_phone"); break;
            case com.candybar.launcher.contacts.PhoneBook.Row.EMAIL: kind = I18n.t("contact_email"); break;
            case com.candybar.launcher.contacts.PhoneBook.Row.ADDRESS: kind = I18n.t("contact_address"); break;
            case com.candybar.launcher.contacts.PhoneBook.Row.BIRTHDAY: kind = I18n.t("contact_birthday"); break;
            case com.candybar.launcher.contacts.PhoneBook.Row.NOTE: kind = I18n.t("contact_note"); break;
            case com.candybar.launcher.contacts.PhoneBook.Row.ORG: kind = I18n.t("contact_org"); break;
            case com.candybar.launcher.contacts.PhoneBook.Row.WEBSITE: kind = I18n.t("contact_web"); break;
            default: kind = I18n.t("contact_nickname");
        }
        return r.label == null || r.label.isEmpty() ? kind : kind + " · " + r.label;
    }

    /** Birthdays "1990-03-15" / "--03-15" shown as 15.03.1990 / 15.03. */
    private static String rowValue(com.candybar.launcher.contacts.PhoneBook.Row r) {
        if (r.kind == com.candybar.launcher.contacts.PhoneBook.Row.BIRTHDAY) {
            String v = r.value;
            if (v.matches("\\d{4}-\\d{2}-\\d{2}.*")) return v.substring(8, 10) + "." + v.substring(5, 7) + "." + v.substring(0, 4);
            if (v.matches("--\\d{2}-\\d{2}")) return v.substring(5, 7) + "." + v.substring(2, 4);
        }
        return r.value;
    }

    /** Round contact photo when there is one, else the coloured initial. */
    void avatar(Canvas c, String name, android.graphics.Bitmap photo, float cx, float cy, float r) {
        if (photo == null) {
            avatar(c, name, cx, cy, r);
            return;
        }
        android.graphics.BitmapShader sh = new android.graphics.BitmapShader(photo,
                android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP);
        float side = Math.min(photo.getWidth(), photo.getHeight()), k = 2 * r / side;
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale(k, k);
        m.postTranslate(cx - photo.getWidth() * k / 2f, cy - photo.getHeight() * k / 2f);
        sh.setLocalMatrix(m);
        Paint pp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        pp.setShader(sh);
        c.drawCircle(cx, cy, r, pp);
    }

    private void avatar(Canvas c, String name, float cx, float cy, float r) {
        int h = name == null ? 0 : Math.abs(name.hashCode());
        p.setColor(AVATAR[h % AVATAR.length]);
        c.drawCircle(cx, cy, r, p);
        String ch = initial(name);
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(13);
        tp.setColor(0xFFFFFFFF);
        c.drawText(ch, cx - tp.measureText(ch) / 2f, cy + 5, tp);
    }

    private static String initial(String name) {
        if (name == null) return "?";
        for (int i = 0; i < name.length(); i++) {
            char ch = name.charAt(i);
            if (Character.isLetter(ch)) return String.valueOf(ch).toUpperCase(new Locale("tr"));
            if (Character.isDigit(ch)) return "#";
        }
        return "?";
    }

    // ---------------------------------------------------------------- conversation (bubbles)

    /** One laid-out row: a bubble, or a day separator (msg == null). */
    static final class Item {
        final Sms.Message msg;
        final String day;
        final StaticLayout text;   // null when the message has no text (picture-only MMS)
        final List<android.graphics.Bitmap> images;
        final float w, h;
        float top;

        Item(Sms.Message msg, String day, StaticLayout text, List<android.graphics.Bitmap> images, float w, float h) {
            this.msg = msg;
            this.day = day;
            this.text = text;
            this.images = images;
            this.w = w;
            this.h = h;
        }
    }

    /** Supplies MMS pictures scaled to a maximum width (cached by the caller). */
    interface Images { android.graphics.Bitmap get(long partId, int maxW); }

    /** Lays out messages for a content width; returns items with {@code top} set, separators between days. */
    List<Item> layout(List<Sms.Message> msgs, int width, Images images) {
        List<Item> out = new ArrayList<>();
        TextPaint btp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        btp.setTypeface(Fonts.NORMAL);
        btp.setTextSize(TEXT);
        int maxText = (int) (width * 0.78f) - 2 * PAD_X;
        float y = GAP;
        String lastDay = null;
        for (Sms.Message m : msgs) {
            String day = dayLabel(m.date);
            if (!day.equals(lastDay)) {
                Item sep = new Item(null, day, null, null, width, DAY_H);
                sep.top = y;
                out.add(sep);
                y += DAY_H;
                lastDay = day;
            }
            String meta = metaText(m);
            tp.setTextSize(META);
            float metaW = tp.measureText(meta);
            List<android.graphics.Bitmap> imgs = new ArrayList<>();
            float imgsW = 0, imgsH = 0;
            for (long part : m.images) {
                android.graphics.Bitmap b = images.get(part, maxText);
                if (b == null) continue;
                imgs.add(b);
                imgsW = Math.max(imgsW, b.getWidth());
                imgsH += b.getHeight() + 4;
            }
            StaticLayout sl = null;
            float textW = 0, textH = 0;
            if (!m.body.isEmpty() || imgs.isEmpty()) {
                float natural = 0;
                for (String line : m.body.split("\n")) natural = Math.max(natural, btp.measureText(line));
                int lw = (int) Math.max(1, Math.min(maxText, Math.ceil(natural)));
                sl = new StaticLayout(m.body, btp, lw, Layout.Alignment.ALIGN_NORMAL, 1.0f, 0f, false);
                textW = sl.getWidth();
                textH = sl.getHeight();
            }
            float bw = Math.max(Math.max(textW, imgsW), metaW) + 2 * PAD_X;
            float bh = imgsH + textH + META + 3 + 2 * PAD_Y;
            Item it = new Item(m, null, sl, imgs, bw, bh);
            it.top = y;
            out.add(it);
            y += bh + GAP;
        }
        return out;
    }

    static float totalHeight(List<Item> items) {
        if (items.isEmpty()) return 0;
        Item last = items.get(items.size() - 1);
        return last.top + last.h + GAP;
    }

    void drawConversation(Shell sh, Canvas c, Rect full, Rect a, List<Item> items, int selected, float scroll) {
        sh.drawListBackground(c, full, a);
        Shell.BubbleStyle st = sh.bubbleStyle();
        if (items.isEmpty()) {
            empty(sh, c, a, I18n.t("msg_write_first"));
            return;
        }
        c.save();
        c.clipRect(a);
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            float top = a.top + it.top - scroll;
            if (top > a.bottom || top + it.h < a.top) continue;
            if (it.msg == null) {   // day separator
                tp.setTypeface(Fonts.BOLD);
                tp.setTextSize(META + 1);
                tp.setColor(st.meta);
                c.drawText(it.day, a.left + (a.width() - tp.measureText(it.day)) / 2f, top + 12, tp);
                continue;
            }
            boolean out = it.msg.outgoing();
            float l = out ? a.right - 6 - it.w : a.left + 6;
            rf.set(l, top, l + it.w, top + it.h);
            p.setStyle(Paint.Style.FILL);
            p.setColor(it.msg.failed() ? 0xFFC0392B : out ? st.out : st.in);
            c.drawRoundRect(rf, 8, 8, p);
            if (!out && st.inBorder != 0 && !it.msg.failed()) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1f);
                p.setColor(st.inBorder);
                c.drawRoundRect(rf, 8, 8, p);
                p.setStyle(Paint.Style.FILL);
            }
            if (i == selected) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2f);
                p.setColor(st.focus);
                rf.inset(-1.5f, -1.5f);
                c.drawRoundRect(rf, 9, 9, p);
                p.setStyle(Paint.Style.FILL);
            }
            int tc = it.msg.failed() ? 0xFFFFFFFF : out ? st.outText : st.inText;
            float y = top + PAD_Y;
            for (android.graphics.Bitmap b : it.images) {
                c.drawBitmap(b, l + PAD_X, y, null);
                y += b.getHeight() + 4;
            }
            if (it.text != null) {
                c.save();
                c.translate(l + PAD_X, y);
                it.text.getPaint().setColor(tc);
                it.text.draw(c);
                c.restore();
            }
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(META);
            tp.setColor((tc & 0x00FFFFFF) | 0xA0000000);
            String meta = metaText(it.msg);
            c.drawText(meta, l + it.w - PAD_X - tp.measureText(meta), top + it.h - PAD_Y, tp);
        }
        c.restore();
        float total = totalHeight(items);
        if (total > a.height()) {   // thin scroll indicator
            float th = Math.max(12, a.height() * a.height() / total);
            float ty = a.top + (a.height() - th) * (scroll / (total - a.height()));
            p.setColor(st.meta & 0x80FFFFFF);
            rf.set(a.right - 3, ty, a.right - 1, ty + th);
            c.drawRoundRect(rf, 1, 1, p);
        }
    }

    private static String metaText(Sms.Message m) {
        String t = clock(m.date);
        if (m.failed()) return I18n.t("msg_failed") + " · " + t;
        if (m.pending()) return I18n.t("msg_sending") + " · " + t;
        return t;
    }

    // ---------------------------------------------------------------- helpers

    private void empty(Shell sh, Canvas c, Rect a, String text) {
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(13);
        tp.setColor(sh.listSubText(false));
        c.drawText(text, a.left + (a.width() - tp.measureText(text)) / 2f, a.top + a.height() / 2f, tp);
    }

    private String ellipsize(String s, float w) {
        return TextUtils.ellipsize(s == null ? "" : s, tp, Math.max(0, w), TextUtils.TruncateAt.END).toString();
    }

    static String clock(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    /** Today: time; this year: dd.mm; else dd.mm.yy. */
    static String shortTime(long ms) {
        Calendar now = Calendar.getInstance(), c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        if (sameDay(now, c)) return clock(ms);
        if (now.get(Calendar.YEAR) == c.get(Calendar.YEAR))
            return String.format(Locale.US, "%02d.%02d", c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1);
        return String.format(Locale.US, "%02d.%02d.%02d", c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR) % 100);
    }

    static String dayLabel(long ms) {
        Calendar now = Calendar.getInstance(), c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        if (sameDay(now, c)) return I18n.t("today");
        now.add(Calendar.DAY_OF_YEAR, -1);
        if (sameDay(now, c)) return I18n.t("yesterday");
        return I18n.day(c.get(Calendar.DAY_OF_WEEK)) + " " + String.format(Locale.US, "%02d.%02d.%d",
                c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR));
    }

    private static boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }
}

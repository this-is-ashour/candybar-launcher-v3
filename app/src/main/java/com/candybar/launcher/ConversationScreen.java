package com.candybar.launcher;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;

import java.util.ArrayList;
import java.util.List;

/**
 * Messaging: one conversation as chat bubbles, newest at the bottom. Up/down walk the bubbles (long
 * bubbles scroll first), centre = reply, call key = call, Options = reply / call / copy / delete.
 */
public final class ConversationScreen extends Screen implements Sms.Listener {
    private final MsgDraw draw = new MsgDraw();
    /** Decoded MMS pictures by part id (decoding is slow on this phone; do it once). */
    private final java.util.Map<Long, android.graphics.Bitmap> pictures = new java.util.HashMap<>();
    private final MsgDraw.Images images = new MsgDraw.Images() {
        @Override public android.graphics.Bitmap get(long partId, int maxW) {
            if (!pictures.containsKey(partId)) pictures.put(partId, Sms.mmsImage(host.getContext(), partId, maxW));
            return pictures.get(partId);
        }
    };
    private long threadId;
    private final String address, name;
    private List<Sms.Message> msgs = new ArrayList<>();
    private List<MsgDraw.Item> items = new ArrayList<>();
    private int layoutWidth = -1, viewH = 200;
    private int selected = -1;      // index into items (always a bubble, never a day separator)
    private float scroll = 0;
    private boolean stickToBottom = true;

    public ConversationScreen(ScreenView host, long threadId, String address, String name) {
        super(host);
        this.threadId = threadId;
        this.address = address;
        this.name = name;
    }

    @Override public String title() { return name; }
    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String centerSoftkey() { return I18n.t("msg_reply"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onShow() {
        Sms.addListener(host.getContext(), this);
        reload();
    }

    @Override public void onHide() { Sms.removeListener(this); }

    @Override public void onSmsChanged() { reload(); }

    private void reload() {
        Context ctx = host.getContext();
        if (threadId < 0) threadId = Sms.threadFor(ctx, address);   // first message of a new conversation
        int oldCount = msgs.size();
        msgs = threadId >= 0 ? Sms.messages(ctx, threadId) : new ArrayList<Sms.Message>();
        boolean unread = false;
        for (Sms.Message m : msgs) if (!m.read && !m.outgoing()) unread = true;
        if (unread) {
            Sms.markRead(ctx, threadId);
            dismissStockNotification();
        }
        layoutWidth = -1;                       // re-layout on next draw
        if (msgs.size() != oldCount) stickToBottom = true;
        host.invalidate();
    }

    /** The "new message" notification (ours, or the stock app's) is stale once we've shown the messages. */
    private void dismissStockNotification() {
        SmsReceiver.notifyNew(host.getContext());   // re-evaluates: cancels when nothing is unread
        for (CandybarNotifications.Item it : CandybarNotifications.items()) {
            if ("com.android.mms".equals(it.pkg)) CandybarNotifications.dismiss(it);
        }
    }

    private void relayout(Rect a) {
        long keepId = selected >= 0 && selected < items.size() && items.get(selected).msg != null ? items.get(selected).msg.key() : Long.MIN_VALUE;
        items = draw.layout(msgs, a.width() - 4, images);
        layoutWidth = a.width();
        selected = -1;
        for (int i = 0; i < items.size(); i++) if (items.get(i).msg != null && items.get(i).msg.key() == keepId) selected = i;
        if (selected < 0 || stickToBottom) selected = lastBubble();
        if (stickToBottom) scroll = maxScroll();
        stickToBottom = false;
        clampScroll();
    }

    private int lastBubble() {
        for (int i = items.size() - 1; i >= 0; i--) if (items.get(i).msg != null) return i;
        return -1;
    }

    private float maxScroll() { return Math.max(0, MsgDraw.totalHeight(items) - viewH); }

    private void clampScroll() { scroll = Math.max(0, Math.min(maxScroll(), scroll)); }

    @Override
    public void draw(Canvas c, Rect content) {
        viewH = content.height();
        if (layoutWidth != content.width()) relayout(content);
        draw.drawConversation(host.shell(), c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, items, selected, scroll);
    }

    // ---------------------------------------------------------------- keys

    private float top(int i) { return items.get(i).top; }
    private float bottom(int i) { return items.get(i).top + items.get(i).h; }

    /** Show item i: whole if it fits, else its start (or end when coming from below). */
    private void reveal(int i, boolean fromBelow) {
        MsgDraw.Item it = items.get(i);
        if (it.h + 8 <= viewH) {
            if (top(i) - 4 < scroll) scroll = top(i) - (i > 0 && items.get(i - 1).msg == null ? 22 : 4);
            if (bottom(i) + 4 > scroll + viewH) scroll = bottom(i) + 4 - viewH;
        } else {
            scroll = fromBelow ? bottom(i) + 4 - viewH : top(i) - 4;
        }
        clampScroll();
    }

    private void move(int dir) {
        if (selected < 0) return;
        float step = viewH * 2f / 3f;
        if (dir < 0 && top(selected) < scroll + 1) {           // long bubble: scroll up inside it first
            scroll = Math.max(top(selected) - 4, scroll - step);
            clampScroll();
            return;
        }
        if (dir > 0 && bottom(selected) > scroll + viewH - 1) {  // ... or down
            scroll = Math.min(bottom(selected) + 4 - viewH, scroll + step);
            clampScroll();
            return;
        }
        int i = selected + dir;
        while (i >= 0 && i < items.size() && items.get(i).msg == null) i += dir;
        if (i < 0 || i >= items.size()) {
            if (dir < 0) { scroll = 0; }                         // show the first day separator
            return;
        }
        selected = i;
        reveal(i, dir < 0);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        switch (key) {
            case Keys.UP: move(-1); return true;
            case Keys.DOWN: move(1); return true;
            case Keys.SELECT: compose(); return true;
            case Keys.CALL: host.call(address); return true;
            case Keys.LSK: options(); return true;
            case Keys.CLEAR: deleteSelected(); return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }

    private Sms.Message current() {
        return selected >= 0 && selected < items.size() ? items.get(selected).msg : null;
    }

    private void options() {
        final Sms.Message m = current();
        String[] opts = m != null
                ? new String[]{I18n.t("msg_reply"), I18n.t("msg_call"), I18n.t("msg_copy"), I18n.t("msg_delete")}
                : new String[]{I18n.t("msg_reply"), I18n.t("msg_call")};
        host.showPopup(new Popup(opts, new Popup.OnPick() {
            @Override public void onPick(int i) {
                switch (i) {
                    case 0: compose(); break;
                    case 1: host.call(address); break;
                    case 2: {
                        ClipboardManager cm = (ClipboardManager) host.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(ClipData.newPlainText("sms", m.body));
                        host.toast(I18n.t("msg_copied"));
                        break;
                    }
                    default: deleteSelected();
                }
            }
        }));
    }

    private void deleteSelected() {
        Sms.Message m = current();
        if (m == null) return;
        if (!Sms.deleteMessage(host.getContext(), m)) host.toast(I18n.t("msg_cannot_write"));
    }

    /** Write a message with TT9 in a dialog, then send. */
    public void compose() { compose(null); }

    public void compose(String initial) {
        TextPrompt.show(host.getContext(), name, initial == null ? "" : initial, TextPrompt.SMS, I18n.t("msg_send"), new TextPrompt.OnText() {
            @Override public void onText(String text) {
                if (text.trim().isEmpty()) return;
                if (Sms.send(host.getContext(), address, text)) {
                    stickToBottom = true;
                    host.toast(I18n.t("msg_sending"));
                } else {
                    host.toast(I18n.t("msg_send_failed"));
                }
            }
        });
    }
}

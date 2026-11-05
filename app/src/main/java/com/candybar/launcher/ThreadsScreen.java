package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Rect;

import java.util.ArrayList;
import java.util.List;

/** Messaging: conversation list. Centre opens, Options: new message / delete / stock app. */
public final class ThreadsScreen extends Screen implements Sms.Listener {
    private final MsgDraw draw = new MsgDraw();
    private List<Sms.Thread> threads = new ArrayList<>();
    private int selected = 0, first = 0;

    public ThreadsScreen(ScreenView host) { super(host); }

    @Override public String title() { return I18n.t("messages"); }
    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String centerSoftkey() { return threads.isEmpty() ? null : I18n.t("open"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onShow() {
        Sms.addListener(host.getContext(), this);
        reload();
    }

    @Override public void onHide() { Sms.removeListener(this); }

    @Override public void onSmsChanged() { reload(); }

    private void reload() {
        long keep = selected < threads.size() ? threads.get(selected).id : -1;
        threads = Sms.threads(host.getContext());
        for (int i = 0; i < threads.size(); i++) if (threads.get(i).id == keep) selected = i;
        if (selected >= threads.size()) selected = Math.max(0, threads.size() - 1);
        host.invalidate();
    }

    @Override
    public void draw(Canvas c, Rect content) {
        int rows = MsgDraw.threadRows(content);
        if (selected < first) first = selected;
        if (selected >= first + rows) first = selected - rows + 1;
        draw.drawThreads(host.shell(), c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, threads, selected, first);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        int n = threads.size();
        switch (key) {
            case Keys.UP: if (n > 0) selected = (selected - 1 + n) % n; return true;
            case Keys.DOWN: if (n > 0) selected = (selected + 1) % n; return true;
            case Keys.SELECT:
                if (n > 0) open(threads.get(selected));
                return true;
            case Keys.CALL:
                if (n > 0) host.call(threads.get(selected).address);
                return true;
            case Keys.LSK: {
                final Sms.Thread cur = n > 0 ? threads.get(selected) : null;
                // the stock app is offered only while it still exists (it's disabled once we are the SMS app)
                boolean stock = host.getContext().getPackageManager().getLaunchIntentForPackage(ScreenView.STOCK_SMS) != null;
                java.util.List<String> l = new java.util.ArrayList<>();
                l.add(I18n.t("msg_new"));
                if (cur != null) { l.add(I18n.t("msg_call")); l.add(I18n.t("msg_delete_thread")); }
                if (stock) l.add(I18n.t("msg_stock"));
                String[] items = l.toArray(new String[0]);
                host.showPopup(new Popup(items, new Popup.OnPick() {
                    @Override public void onPick(int i) {
                        if (cur == null && i == 1) i = 3;   // without a conversation only "new" and "stock" exist
                        switch (i) {
                            case 0: newMessage(); break;
                            case 1: host.call(cur.address); break;
                            case 2:
                                if (!Sms.deleteThread(host.getContext(), cur.id)) host.toast(I18n.t("msg_cannot_write"));
                                break;
                            default: host.launchPackage("com.android.mms");
                        }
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

    private void open(Sms.Thread t) {
        host.push(new ConversationScreen(host, t.id, t.address, t.title()));
    }

    private void newMessage() {
        host.push(new ContactPickerScreen(host, new ContactPickerScreen.OnPick() {
            @Override public void onPick(String number, String name) {
                long tid = Sms.threadFor(host.getContext(), number);
                if (name == null) name = Sms.contactName(host.getContext(), number);
                ConversationScreen cs = new ConversationScreen(host, tid, number, name != null ? name : number);
                host.push(cs);
                cs.compose();
            }
        }));
    }
}

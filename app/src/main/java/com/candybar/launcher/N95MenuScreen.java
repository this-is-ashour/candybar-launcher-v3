package com.candybar.launcher;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The N95 menu and its folders, as a 3x4 grid or a list (Options > Change view). The number keys open the item at the
 * same place: 1-9 and then *, 0, # for the fourth row. Options > Move picks an item up, Select puts it down.
 */
public final class N95MenuScreen extends Screen {
    private static final long GROW_MS = 160;

    /** {@link N95Menu#ROOT}, a built-in folder, or a user folder's name when {@link #user} is set. */
    private final String folder;
    private final boolean user;
    private int selected, first;
    private long selectedAt;
    /** The item being moved (Options > Move), or null; {@link #order} is the order while it moves. */
    private AppEntry moving;
    private List<AppEntry> order;
    private Set<String> running = new HashSet<>();

    public N95MenuScreen(ScreenView host) { this(host, N95Menu.ROOT, false); }

    private N95MenuScreen(ScreenView host, String folder, boolean user) {
        super(host);
        this.folder = folder;
        this.user = user;
    }

    private Context ctx() { return host.getContext(); }
    private boolean root() { return !user && N95Menu.ROOT.equals(folder); }
    private boolean list() { return N95Menu.flag(ctx(), N95Menu.PREF_LIST, false); }

    @Override public String title() { return user ? folder : N95Menu.folderName(folder); }
    @Override public String leftSoftkey() { return moving != null ? "OK" : I18n.t("options"); }
    @Override public String rightSoftkey() { return I18n.t(moving != null ? "cancel" : root() ? "exit" : "back"); }

    @Override public void onShow() { loadRunning(); }
    @Override public void onResume() { loadRunning(); }

    /** Packages with an open task, marked on their icons. */
    @SuppressWarnings("deprecation")
    private void loadRunning() {
        running = new HashSet<>();
        try {
            ActivityManager am = (ActivityManager) ctx().getSystemService(Context.ACTIVITY_SERVICE);
            for (ActivityManager.RunningTaskInfo t : am.getRunningTasks(40)) {
                if (t.baseActivity != null && t.numRunning > 0) running.add(t.baseActivity.getPackageName());
            }
        } catch (Exception e) {
            android.util.Log.w("CANDYBAR", "running tasks", e);   // no marks then
        }
    }

    private List<AppEntry> items() {
        if (moving != null) return order;
        return user ? LockedFolders.apps(ctx(), host.repo(), folder) : N95Menu.items(ctx(), host.repo(), folder);
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void draw(Canvas c, Rect content) {
        N95Shell sh = (N95Shell) host.shell();
        List<AppEntry> items = items();
        if (selected >= items.size()) selected = Math.max(0, items.size() - 1);
        boolean list = list();
        int cols = list ? 1 : N95Shell.COLS, rows = list ? sh.listRows(content) : sh.gridRows(content);
        int row = selected / cols, total = (items.size() + cols - 1) / cols;
        if (row < first) first = row;
        if (row >= first + rows) first = row - rows + 1;
        first = Math.max(0, Math.min(first, total - rows));
        float grow = 0;
        if (N95Menu.flag(ctx(), N95Menu.PREF_ANIM, true)) {
            grow = Math.min(1f, (SystemClock.uptimeMillis() - selectedAt) / (float) GROW_MS);
            if (grow < 1) host.postInvalidateDelayed(16);
        }
        Rect full = new Rect(0, 0, c.getWidth(), c.getHeight());
        int mv = moving == null ? -1 : selected;
        if (list) sh.drawMenuList(c, full, content, items, selected, first, grow, mv, running);
        else sh.drawMenuGrid(c, full, content, items, selected, first, grow, mv, running);
    }

    // ---------------------------------------------------------------- keys

    @Override
    public boolean onKey(int key, int keyCode) {
        List<AppEntry> items = items();
        int n = items.size();
        if (moving != null) return onMoveKey(key, n);
        if (key == Keys.RSK || key == Keys.END) { host.pop(); return true; }
        if (key == Keys.LSK) { showOptions(n == 0 ? null : items.get(selected)); return true; }
        if (n == 0) return false;
        switch (key) {
            case Keys.LEFT:
            case Keys.RIGHT:
            case Keys.UP:
            case Keys.DOWN:
                select(next(key, n));
                return true;
            case Keys.SELECT:
                open(items.get(selected));
                return true;
            case Keys.STAR:
                return openAt(9, items);
            case Keys.POUND:
                return openAt(11, items);
            case Keys.DIGIT:
                return openAt(keyCode == KeyEvent.KEYCODE_0 ? 10 : keyCode - KeyEvent.KEYCODE_1, items);
            default:
                return false;
        }
    }

    private void select(int i) {
        if (i == selected) return;
        selected = i;
        selectedAt = SystemClock.uptimeMillis();
    }

    /** Where a direction key leads. The ends are joined; left and right go through the grid row by row. */
    private int next(int key, int n) {
        int i = selected;
        if (list()) {
            if (key == Keys.LEFT || key == Keys.RIGHT) return i;
            return (i + (key == Keys.UP ? n - 1 : 1)) % n;
        }
        int cols = N95Shell.COLS;
        switch (key) {
            case Keys.LEFT: return (i + n - 1) % n;
            case Keys.RIGHT: return (i + 1) % n;
            case Keys.UP: return i >= cols ? i - cols : Math.min(n - 1, (n - 1) / cols * cols + i);
            default:
                if (i + cols < n) return i + cols;
                return i / cols < (n - 1) / cols ? n - 1 : i % cols;   // onto a short last row, or round to the top
        }
    }

    /** Number key: opens the item at that place of the visible page (the list has only as many places as rows). */
    private boolean openAt(int place, List<AppEntry> items) {
        boolean list = list();
        if (list && place >= 6) return true;
        int i = first * (list ? 1 : N95Shell.COLS) + place;
        if (i < items.size()) {
            select(i);
            open(items.get(i));
        }
        return true;
    }

    // ---------------------------------------------------------------- opening

    private void open(AppEntry e) {
        String own = N95Menu.userFolder(e), builtIn = N95Menu.builtInFolder(e);
        if (own != null) openUserFolder(own);
        else if (builtIn != null) host.push(new N95MenuScreen(host, builtIn, false));
        else if (N95Menu.MULTIMEDIA.equals(e.action)) host.push(new N95MultimediaScreen(host));
        else if (AppRepo.ACTION_CANDYBAR_SETTINGS.equals(e.action)) host.showSettings();
        else host.launch(e);
    }

    private void openUserFolder(final String name) {
        final String pin = LockedFolders.pin(ctx(), name);
        if (pin.isEmpty()) {
            host.push(new N95MenuScreen(host, name, true));
            return;
        }
        TextPrompt.show(ctx(), "PIN: " + name, "", TextPrompt.PHONE, "OK", new TextPrompt.OnText() {
            @Override public void onText(String t) {
                if (pin.equals(t.trim())) host.push(new N95MenuScreen(host, name, true));
                else host.toast(I18n.t("n95_wrong_pin"));
            }
        });
    }

    // ---------------------------------------------------------------- moving

    private boolean onMoveKey(int key, int n) {
        switch (key) {
            case Keys.LEFT:
            case Keys.RIGHT:
            case Keys.UP:
            case Keys.DOWN: {
                int to = next(key, n);
                order.add(to, order.remove(selected));
                select(to);
                return true;
            }
            case Keys.SELECT:
            case Keys.LSK:
                N95Menu.saveOrder(ctx(), folder, order);
                moving = null;
                return true;
            case Keys.RSK:
            case Keys.CLEAR: {
                String key0 = N95Menu.key(moving);
                moving = null;
                List<AppEntry> items = items();
                for (int i = 0; i < items.size(); i++) if (key0.equals(N95Menu.key(items.get(i)))) select(i);
                return true;
            }
            default:
                return true;
        }
    }

    // ---------------------------------------------------------------- options

    /** An options list with the action next to each label. */
    private static final class Options {
        private final List<String> labels = new ArrayList<>();
        private final List<Runnable> actions = new ArrayList<>();

        void add(String label, Runnable run) {
            labels.add(label);
            actions.add(run);
        }

        Popup popup() {
            return new Popup(labels.toArray(new String[0]), new Popup.OnPick() {
                @Override public void onPick(int i) { actions.get(i).run(); }
            });
        }
    }

    private void showOptions(final AppEntry e) {
        final Options o = new Options();
        final Popup[] self = new Popup[1];
        final String own = e == null ? null : N95Menu.userFolder(e);
        boolean app = e != null && own == null && N95Menu.builtInFolder(e) == null;
        if (e != null) o.add(I18n.t("open"), new Runnable() { @Override public void run() { open(e); } });
        o.add(I18n.t("n95_change_view") + Popup.SUB, new Runnable() { @Override public void run() { showViews(self[0]); } });
        o.add(I18n.t("n95_icon_anim") + Popup.SUB, new Runnable() { @Override public void run() { showAnimation(self[0]); } });
        if (e != null && !user) {
            o.add(I18n.t("n95_move"), new Runnable() {
                @Override public void run() {
                    order = new ArrayList<>(items());
                    moving = e;
                }
            });
        }
        if (app) o.add(I18n.t("n95_move_to") + Popup.SUB, new Runnable() { @Override public void run() { pickFolder(e, self[0]); } });
        if (root()) o.add(I18n.t("n95_new_folder"), new Runnable() { @Override public void run() { askFolderName(null, null); } });
        if (own != null) addFolderOptions(o, own);
        if (e != null && e.component != null) addAppOptions(o, e.packageName());
        o.add(I18n.t("exit"), new Runnable() { @Override public void run() { host.goHome(); } });
        self[0] = o.popup();
        host.showPopup(self[0]);
    }

    private void addFolderOptions(Options o, final String name) {
        final Context ctx = ctx();
        o.add(I18n.t("n95_rename"), new Runnable() { @Override public void run() { askFolderName(name, null); } });
        o.add(I18n.t(LockedFolders.pin(ctx, name).isEmpty() ? "n95_set_pin" : "n95_change_pin"), new Runnable() {
            @Override public void run() { askPin(name); }
        });
        o.add(I18n.t("n95_delete_folder"), new Runnable() {
            @Override public void run() {
                LockedFolders.delete(ctx, name);
                host.reloadApps();
                host.toast(I18n.t("n95_folder_deleted"));
            }
        });
    }

    private void addAppOptions(Options o, final String pkg) {
        final Context ctx = ctx();
        o.add(I18n.t("n95_change_icon"), new Runnable() { @Override public void run() { IconPickActivity.launch(ctx, pkg); } });
        if (CustomIcons.has(ctx, pkg)) {
            o.add(I18n.t("n95_reset_icon"), new Runnable() {
                @Override public void run() {
                    CustomIcons.reset(ctx, pkg);
                    host.toast(I18n.t("n95_icon_reset"));
                }
            });
        }
        o.add(I18n.t("app_info"), new Runnable() {
            @Override public void run() {
                host.startSafe(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)));
            }
        });
    }

    /** Shows a submenu; cancelling it goes back to the options list. */
    private void showSub(Options o, int select, final Popup parent) {
        host.showPopup(o.popup().select(select).onCancel(new Runnable() {
            @Override public void run() { host.showPopup(parent); }
        }));
    }

    private void showViews(Popup parent) {
        Options o = new Options();
        for (final boolean list : new boolean[]{false, true}) {
            o.add(I18n.t(list ? "n95_list_view" : "n95_grid_view"), new Runnable() {
                @Override public void run() {
                    N95Menu.setFlag(ctx(), N95Menu.PREF_LIST, list);
                    first = 0;
                }
            });
        }
        showSub(o, list() ? 1 : 0, parent);
    }

    private void showAnimation(Popup parent) {
        Options o = new Options();
        for (final boolean on : new boolean[]{true, false}) {
            o.add(I18n.t(on ? "on" : "off"), new Runnable() {
                @Override public void run() { N95Menu.setFlag(ctx(), N95Menu.PREF_ANIM, on); }
            });
        }
        showSub(o, N95Menu.flag(ctx(), N95Menu.PREF_ANIM, true) ? 0 : 1, parent);
    }

    private void pickFolder(final AppEntry e, Popup parent) {
        final Context ctx = ctx();
        Options o = new Options();
        List<String> places = new ArrayList<>();
        places.add(N95Menu.ROOT);
        for (String f : N95Menu.FOLDERS) places.add(f);
        for (final String f : places) {
            if (!user && f.equals(folder)) continue;
            o.add(N95Menu.folderName(f), new Runnable() {
                @Override public void run() {
                    if (user) LockedFolders.removeApp(ctx, folder, e.packageName());
                    N95Menu.place(ctx, e, f);
                    moved(N95Menu.folderName(f));
                }
            });
        }
        if (e.component != null) {   // the user's folders hold installed apps only
            for (final String f : LockedFolders.names(ctx)) {
                if (user && f.equals(folder)) continue;
                o.add(f, new Runnable() {
                    @Override public void run() {
                        LockedFolders.addApp(ctx, f, e.packageName());
                        moved(f);
                    }
                });
            }
            o.add(I18n.t("n95_new_folder"), new Runnable() {
                @Override public void run() { askFolderName(null, e.packageName()); }
            });
        }
        showSub(o, 0, parent);
    }

    private void moved(String to) {
        host.reloadApps();
        host.toast(I18n.t("n95_moved") + ": " + to);
    }

    private void askFolderName(final String oldName, final String pkg) {
        final Context ctx = ctx();
        TextPrompt.show(ctx, I18n.t("n95_folder_name"), oldName == null ? "" : oldName, TextPrompt.TEXT, "OK", new TextPrompt.OnText() {
            @Override public void onText(String t) {
                String name = t.trim();
                if (name.isEmpty() || name.equals(oldName)) return;
                if (LockedFolders.exists(ctx, name)) {
                    host.toast(I18n.t("n95_name_used"));
                    return;
                }
                if (oldName == null) LockedFolders.create(ctx, name);
                else LockedFolders.rename(ctx, oldName, name);
                if (pkg != null) LockedFolders.addApp(ctx, name, pkg);
                host.reloadApps();
            }
        });
    }

    private void askPin(final String name) {
        final Context ctx = ctx();
        TextPrompt.show(ctx, I18n.t("n95_pin_for") + ": " + name, "", TextPrompt.PHONE, "OK", new TextPrompt.OnText() {
            @Override public void onText(String t) {
                String pin = t.trim();
                LockedFolders.setPin(ctx, name, pin);
                host.toast(I18n.t(pin.isEmpty() ? "n95_lock_removed" : "n95_pin_saved"));
            }
        });
    }
}

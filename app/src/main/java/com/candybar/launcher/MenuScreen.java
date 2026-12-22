package com.candybar.launcher;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.net.Uri;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/**
 * Main menu of the Nokia interfaces (S60, N95 and the classic ones): every app, in the view chosen in
 * Settings > Interface > Menu view. Also used for the inside of a folder.
 */
public final class MenuScreen extends Screen {

    private final String folder;   // null = main menu, otherwise the folder shown
    private int selected = 0;
    private int firstRow = 0;
    /** Wheel views: where the turn started and when. */
    private float turnFrom;
    private long turnAt;

    public MenuScreen(ScreenView host) { this(host, null); }

    public MenuScreen(ScreenView host, String folder) {
        super(host);
        this.folder = folder;
    }

    @Override public String title() { return folder != null ? folder : I18n.t("menu"); }
    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String rightSoftkey() { return I18n.t(folder != null ? "back" : "exit"); }

    private List<AppEntry> apps() {
        return folder == null ? host.repo().apps()
                : LockedFolders.apps(host.getContext(), host.repo(), folder);
    }

    @Override
    public void draw(Canvas c, Rect content) {
        Shell sh = host.shell();
        List<AppEntry> apps = apps();
        if (selected >= apps.size()) selected = Math.max(0, apps.size() - 1);
        String view = MenuViews.current(sh);
        int visible = MenuViews.rows(sh, view, content), row = selected / MenuViews.columns(sh, view);
        if (row < firstRow) firstRow = row;
        if (row >= firstRow + visible) firstRow = row - visible + 1;
        MenuViews.draw(sh, c, content, apps, selected, firstRow, view, position(), folder);
        if (turnAt != 0) host.postInvalidate();
    }

    /** The wheel's position: on its way to the selected entry, or there. */
    private float position() {
        if (turnAt == 0) return selected;
        float t = Motion.at(turnAt, 160);
        if (t >= 1) {
            turnAt = 0;
            return selected;
        }
        return turnFrom + (selected - turnFrom) * t;
    }

    /** One step round the wheel; past the end it goes on with the first entry. */
    private void turn(int step, int n) {
        float from = position();
        int to = selected + step;
        selected = (to + n) % n;
        turnFrom = from + selected - to;
        turnAt = Motion.on(host.getContext()) ? android.os.SystemClock.uptimeMillis() : 0;
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        List<AppEntry> apps = apps();
        int n = apps.size();
        if (n == 0) {
            if (key == Keys.RSK || key == Keys.END) { host.pop(); return true; }
            return false;
        }
        String view = MenuViews.current(host.shell());
        int cols = MenuViews.columns(host.shell(), view);
        if (MenuViews.wheel(view) && (key == Keys.LEFT || key == Keys.UP || key == Keys.RIGHT || key == Keys.DOWN)) {
            turn(key == Keys.LEFT || key == Keys.UP ? -1 : 1, n);
            return true;
        }
        switch (key) {
            case Keys.LEFT:
                selected = (selected - 1 + n) % n;
                return true;
            case Keys.RIGHT:
                selected = (selected + 1) % n;
                return true;
            case Keys.UP:
                if (selected - cols >= 0) selected -= cols;
                else {
                    int lastRowStart = ((n - 1) / cols) * cols;
                    selected = Math.min(lastRowStart + selected % cols, n - 1);
                }
                return true;
            case Keys.DOWN:
                if (selected + cols < n) selected += cols;
                else if (selected / cols < (n - 1) / cols) selected = n - 1;
                else selected = selected % cols;
                return true;
            case Keys.SELECT:
                open(apps.get(selected));
                return true;
            case Keys.LSK:
                showOptions(apps.get(selected));
                return true;
            case Keys.RSK:
            case Keys.END:
                host.pop();
                return true;
            case Keys.DIGIT: {
                int d = keyCode - android.view.KeyEvent.KEYCODE_0;
                if (d >= 1 && d <= 9) {
                    int idx = (MenuViews.wheel(view) ? 0 : firstRow * cols) + d - 1;
                    if (idx < n) selected = idx;
                }
                return true;
            }
            default:
                return false;
        }
    }

    private void open(AppEntry e) {
        if (e.action != null && e.action.startsWith(AppRepo.FOLDER_PREFIX)) {
            openFolder(e.action.substring(AppRepo.FOLDER_PREFIX.length()));
        } else if (AppRepo.ACTION_CANDYBAR_SETTINGS.equals(e.action)) {
            host.showSettings();
        } else {
            host.launch(e);
        }
    }

    /** Opens a folder; if it has a PIN, asks for it first. */
    private void openFolder(final String name) {
        final Context ctx = host.getContext();
        final String pin = LockedFolders.pin(ctx, name);
        if (pin.isEmpty()) {
            host.push(new MenuScreen(host, name));
            return;
        }
        TextPrompt.show(ctx, I18n.t("menu_pin") + ": " + name, "", TextPrompt.PHONE, I18n.t("ok"), new TextPrompt.OnText() {
            @Override public void onText(String t) {
                if (pin.equals(t.trim())) host.push(new MenuScreen(host, name));
                else host.toast(I18n.t("menu_pin_wrong"));
            }
        });
    }

    private static void add(List<String> labels, List<Runnable> actions, String label, Runnable run) {
        labels.add(label);
        actions.add(run);
    }

    private void showOptions(final AppEntry e) {
        final Context ctx = host.getContext();
        final List<String> labels = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();

        if (e.action != null && e.action.startsWith(AppRepo.FOLDER_PREFIX)) {
            final String name = e.action.substring(AppRepo.FOLDER_PREFIX.length());
            add(labels, actions, I18n.t("open"), new Runnable() { @Override public void run() { open(e); } });
            add(labels, actions, I18n.t("files_rename"), new Runnable() { @Override public void run() { askFolderName(name, null); } });
            boolean locked = !LockedFolders.pin(ctx, name).isEmpty();
            add(labels, actions, I18n.t(locked ? "menu_pin_change" : "menu_pin_set"), new Runnable() {
                @Override public void run() { askPin(name); }
            });
            add(labels, actions, I18n.t("menu_folder_delete"), new Runnable() {
                @Override public void run() {
                    LockedFolders.delete(ctx, name);
                    host.reloadApps();
                    host.toast(I18n.t("menu_folder_deleted"));
                }
            });
        } else if (e.component != null) {
            final String pkg = e.packageName();
            add(labels, actions, I18n.t("open"), new Runnable() { @Override public void run() { open(e); } });
            add(labels, actions, I18n.t("menu_icon_change"), new Runnable() {
                @Override public void run() { IconPickActivity.launch(ctx, pkg); }
            });
            if (CustomIcons.has(ctx, pkg)) {
                add(labels, actions, I18n.t("menu_icon_reset"), new Runnable() {
                    @Override public void run() {
                        CustomIcons.reset(ctx, pkg);
                        host.toast(I18n.t("menu_icon_was_reset"));
                    }
                });
            }
            add(labels, actions, I18n.t("app_info"), new Runnable() {
                @Override public void run() {
                    host.startSafe(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + pkg)));
                }
            });
            add(labels, actions, I18n.t("set_title"), new Runnable() { @Override public void run() { host.showSettings(); } });
            if (folder != null) {
                add(labels, actions, I18n.t("menu_folder_remove"), new Runnable() {
                    @Override public void run() {
                        LockedFolders.removeApp(ctx, folder, pkg);
                        host.reloadApps();
                        host.toast(I18n.t("menu_folder_removed"));
                    }
                });
            } else {
                add(labels, actions, I18n.t("menu_folder_move"), new Runnable() {
                    @Override public void run() { pickFolder(e); }
                });
                add(labels, actions, I18n.t("files_new_folder"), new Runnable() {
                    @Override public void run() { askFolderName(null, pkg); }
                });
            }
        } else {
            add(labels, actions, I18n.t("open"), new Runnable() { @Override public void run() { open(e); } });
        }

        add(labels, actions, I18n.t("set_menu_view"), new Runnable() {
            @Override public void run() { host.showMenuViewPicker(); }
        });

        host.showPopup(new Popup(labels.toArray(new String[0]), new Popup.OnPick() {
            @Override public void onPick(int i) { actions.get(i).run(); }
        }));
    }

    /** Lists existing folders plus "New folder…"; picking one moves the app there. */
    private void pickFolder(final AppEntry e) {
        final Context ctx = host.getContext();
        final List<String> names = LockedFolders.names(ctx);
        String[] items = new String[names.size() + 1];
        items[0] = I18n.t("files_new_folder") + "…";
        for (int i = 0; i < names.size(); i++) items[i + 1] = names.get(i);

        host.showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                if (i == 0) {
                    askFolderName(null, e.packageName());
                } else {
                    LockedFolders.addApp(ctx, names.get(i - 1), e.packageName());
                    host.reloadApps();
                    host.toast(I18n.t("menu_folder_moved") + ": " + names.get(i - 1));
                }
            }
        }));
    }

    /** New folder (oldName == null) or rename. If pkg is set, that app is moved into the new folder. */
    private void askFolderName(final String oldName, final String pkg) {
        final Context ctx = host.getContext();
        TextPrompt.show(ctx, I18n.t("menu_folder_name"), oldName == null ? "" : oldName, TextPrompt.TEXT, I18n.t("ok"),
                new TextPrompt.OnText() {
                    @Override public void onText(String t) {
                        final String name = t.trim();
                        if (name.isEmpty()) return;
                        if (!name.equals(oldName) && LockedFolders.exists(ctx, name)) {
                            host.toast(I18n.t("menu_folder_exists"));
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
        final Context ctx = host.getContext();
        TextPrompt.show(ctx, I18n.t("menu_pin") + ": " + name + " " + I18n.t("menu_pin_hint"), "", TextPrompt.PHONE, I18n.t("ok"),
                new TextPrompt.OnText() {
                    @Override public void onText(String t) {
                        String pin = t.trim();
                        LockedFolders.setPin(ctx, name, pin);
                        host.toast(I18n.t(pin.isEmpty() ? "menu_pin_removed" : "saved"));
                    }
                });
    }
}

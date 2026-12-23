package com.candybar.launcher;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.net.Uri;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/** S60 main menu: 3-column icon grid of every app. Also used for the inside of a folder. */
public final class S60MenuScreen extends Screen {

    private final String folder;   // null = main menu, otherwise the folder shown
    private int selected = 0;
    private int firstRow = 0;
    private int visibleRows = 4;

    public S60MenuScreen(ScreenView host) { this(host, null); }

    public S60MenuScreen(ScreenView host, String folder) {
        super(host);
        this.folder = folder;
    }

    @Override public String title() { return folder != null ? folder : I18n.t("menu"); }
    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String rightSoftkey() { return I18n.t("exit"); }

    private List<AppEntry> apps() {
        return folder == null ? host.repo().apps()
                : LockedFolders.apps(host.getContext(), host.repo(), folder);
    }

    /** Grid (default) or single-column list, chosen with Options > Change view. */
    private boolean list() {
        return host.getContext().getSharedPreferences("candybar", 0).getBoolean("menu_list_s60", false);
    }

    @Override
    public void draw(Canvas c, Rect content) {
        S60Shell th = (S60Shell) host.shell();
        List<AppEntry> apps = apps();
        if (selected >= apps.size()) selected = Math.max(0, apps.size() - 1);
        boolean list = list();
        int cols = list ? 1 : th.gridColumns();
        visibleRows = list ? th.listRows(content) : th.gridRows(content);
        int row = selected / cols;
        if (row < firstRow) firstRow = row;
        if (row >= firstRow + visibleRows) firstRow = row - visibleRows + 1;
        if (list) th.drawMenuList(c, content, apps, selected, firstRow);
        else th.drawMenu(c, content, apps, selected, firstRow);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        List<AppEntry> apps = apps();
        int n = apps.size();
        if (n == 0) {
            if (key == Keys.RSK || key == Keys.END) { host.pop(); return true; }
            return false;
        }
        int cols = list() ? 1 : ((S60Shell) host.shell()).gridColumns();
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
                    int idx = firstRow * cols + (d - 1);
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
            host.push(new S60MenuScreen(host, name));
            return;
        }
        TextPrompt.show(ctx, "PIN: " + name, "", TextPrompt.PHONE, "OK", new TextPrompt.OnText() {
            @Override public void onText(String t) {
                if (pin.equals(t.trim())) host.push(new S60MenuScreen(host, name));
                else host.toast("Wrong PIN");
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

        if (folder == null && !(host.shell() instanceof RetroShell)) {   // the era shells draw their own grid
            add(labels, actions, "Change view", new Runnable() {
                @Override public void run() {
                    android.content.SharedPreferences p = ctx.getSharedPreferences("candybar", 0);
                    p.edit().putBoolean("menu_list_s60", !p.getBoolean("menu_list_s60", false)).apply();
                    firstRow = 0;
                    host.invalidate();
                }
            });
        }

        if (e.action != null && e.action.startsWith(AppRepo.FOLDER_PREFIX)) {
            final String name = e.action.substring(AppRepo.FOLDER_PREFIX.length());
            add(labels, actions, "Open", new Runnable() { @Override public void run() { open(e); } });
            add(labels, actions, "Rename", new Runnable() { @Override public void run() { askFolderName(name, null); } });
            boolean locked = !LockedFolders.pin(ctx, name).isEmpty();
            add(labels, actions, locked ? "Change PIN" : "Set PIN", new Runnable() {
                @Override public void run() { askPin(name); }
            });
            add(labels, actions, "Delete folder", new Runnable() {
                @Override public void run() {
                    LockedFolders.delete(ctx, name);
                    host.reloadApps();
                    host.toast("Folder deleted");
                }
            });
        } else if (e.component != null) {
            final String pkg = e.packageName();
            add(labels, actions, "Open", new Runnable() { @Override public void run() { open(e); } });
            add(labels, actions, "Change icon", new Runnable() {
                @Override public void run() { IconPickActivity.launch(ctx, pkg); }
            });
            if (CustomIcons.has(ctx, pkg)) {
                add(labels, actions, "Reset icon", new Runnable() {
                    @Override public void run() {
                        CustomIcons.reset(ctx, pkg);
                        host.toast("Icon reset");
                    }
                });
            }
            add(labels, actions, "App info", new Runnable() {
                @Override public void run() {
                    host.startSafe(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + pkg)));
                }
            });
            add(labels, actions, "Settings", new Runnable() { @Override public void run() { host.showSettings(); } });
            if (folder != null) {
                add(labels, actions, "Remove from folder", new Runnable() {
                    @Override public void run() {
                        LockedFolders.removeApp(ctx, folder, pkg);
                        host.reloadApps();
                        host.toast("Removed from folder");
                    }
                });
            } else {
                add(labels, actions, "Move to folder", new Runnable() {
                    @Override public void run() { pickFolder(e); }
                });
                add(labels, actions, "New folder", new Runnable() {
                    @Override public void run() { askFolderName(null, pkg); }
                });
            }
        } else {
            add(labels, actions, "Open", new Runnable() { @Override public void run() { open(e); } });
        }

        host.showPopup(new Popup(labels.toArray(new String[0]), new Popup.OnPick() {
            @Override public void onPick(int i) { actions.get(i).run(); }
        }));
    }

    /** Lists existing folders plus "New folder..."; picking one moves the app there. */
    private void pickFolder(final AppEntry e) {
        final Context ctx = host.getContext();
        final List<String> names = LockedFolders.names(ctx);
        String[] items = new String[names.size() + 1];
        items[0] = "New folder...";
        for (int i = 0; i < names.size(); i++) items[i + 1] = names.get(i);

        host.showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                if (i == 0) {
                    askFolderName(null, e.packageName());
                } else {
                    LockedFolders.addApp(ctx, names.get(i - 1), e.packageName());
                    host.reloadApps();
                    host.toast("Moved to " + names.get(i - 1));
                }
            }
        }));
    }

    /** New folder (oldName == null) or rename. If pkg is set, that app is moved into the new folder. */
    private void askFolderName(final String oldName, final String pkg) {
        final Context ctx = host.getContext();
        TextPrompt.show(ctx, "Folder name", oldName == null ? "" : oldName, TextPrompt.TEXT, "OK",
                new TextPrompt.OnText() {
                    @Override public void onText(String t) {
                        final String name = t.trim();
                        if (name.isEmpty()) return;
                        if (!name.equals(oldName) && LockedFolders.exists(ctx, name)) {
                            host.toast("Name already used");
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
        TextPrompt.show(ctx, "PIN for " + name + " (empty = none)", "", TextPrompt.PHONE, "OK",
                new TextPrompt.OnText() {
                    @Override public void onText(String t) {
                        String pin = t.trim();
                        LockedFolders.setPin(ctx, name, pin);
                        host.toast(pin.isEmpty() ? "Lock removed" : "PIN saved");
                    }
                });
    }
}

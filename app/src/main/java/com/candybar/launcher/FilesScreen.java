package com.candybar.launcher;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Environment;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * File manager on the phone storage. Centre opens (folder / file with its app; .vcf/.csv go to our contact
 * import), right softkey goes up, Options: open, rename, copy, cut, paste, delete, new folder, info,
 * show hidden. Each folder level is the same screen with a different directory.
 */
public final class FilesScreen extends Screen {
    /** Copy/cut clipboard shared by all folder screens. */
    private static File clip;
    private static boolean clipMove;
    private static boolean showHidden;

    private final FileDraw draw = new FileDraw();
    private final File dir;
    private List<File> files = new ArrayList<>();
    private int selected = 0, first = 0;

    public FilesScreen(ScreenView host, File dir) {
        super(host);
        this.dir = dir;
    }

    public static File root() { return Environment.getExternalStorageDirectory(); }

    /** The removable SD card if one is mounted (KitKat: SECONDARY_STORAGE, usually /storage/sdcard1), else null. */
    public static File sdCard() {
        String env = System.getenv("SECONDARY_STORAGE");
        String[] cands = env != null ? env.split(":") : new String[]{"/storage/sdcard1"};
        for (String c : cands) {
            File f = new File(c);
            try {
                if (f.isDirectory() && new android.os.StatFs(f.getPath()).getBlockCount() > 0) return f;
            } catch (Exception ignored) { }
        }
        return null;
    }

    /** Volume this folder belongs to (the SD card, or the phone's own storage). */
    File volume() {
        File sd = sdCard();
        if (sd != null && (dir.getAbsolutePath() + "/").startsWith(sd.getAbsolutePath() + "/")) return sd;
        return root();
    }

    boolean onSd() { return !volume().equals(root()); }

    static boolean isOnSd(File f) {
        File sd = sdCard();
        return sd != null && (f.getAbsolutePath() + "/").startsWith(sd.getAbsolutePath() + "/");
    }

    @Override public String title() {
        if (dir.equals(volume())) return I18n.t(onSd() ? "files_sd" : "files_phone");
        return dir.getName();
    }

    /** Left / right: jump to the phone storage / SD card root (closing the folder levels of the other volume). */
    private void switchVolume(boolean toSd) {
        File target = toSd ? sdCard() : root();
        if (target == null) { host.toast(I18n.t("files_no_sd")); return; }
        if (target.equals(volume())) return;
        host.replaceFiles(new FilesScreen(host, target));
    }

    @Override public String leftSoftkey() { return I18n.t("options"); }
    @Override public String centerSoftkey() { return files.isEmpty() ? null : I18n.t("open"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override public void onShow() { reload(); }
    @Override public void onResume() { reload(); }

    private void reload() {
        File keep = current();
        File[] list = dir.listFiles();
        files = new ArrayList<>();
        if (list != null) for (File f : list) if (showHidden || !f.getName().startsWith(".")) files.add(f);
        final Collator coll = Collator.getInstance(new Locale("tr"));
        java.util.Collections.sort(files, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
                return coll.compare(a.getName(), b.getName());
            }
        });
        selected = Math.max(0, keep == null ? 0 : files.indexOf(keep));
        if (selected >= files.size()) selected = Math.max(0, files.size() - 1);
        host.invalidate();
    }

    private File current() { return selected < files.size() ? files.get(selected) : null; }

    @Override
    public void draw(Canvas c, Rect content) {
        int rows = FileDraw.rows(content);
        if (selected < first) first = selected;
        if (selected >= first + rows) first = selected - rows + 1;
        draw.drawList(host.shell(), c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, volume(), onSd(), sdCard() != null,
                dir, files, selected, first, clip != null);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        int n = files.size();
        switch (key) {
            case Keys.UP: if (n > 0) selected = (selected - 1 + n) % n; return true;
            case Keys.DOWN: if (n > 0) selected = (selected + 1) % n; return true;
            case Keys.SELECT: if (current() != null) open(current()); return true;
            case Keys.CLEAR: if (current() != null) confirmDelete(current()); return true;
            case Keys.LEFT: switchVolume(false); return true;
            case Keys.RIGHT: switchVolume(true); return true;
            case Keys.LSK: options(); return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }

    // ---------------------------------------------------------------- open

    private void open(File f) {
        if (f.isDirectory()) {
            host.push(new FilesScreen(host, f));
            return;
        }
        String ext = ext(f);
        if (Gallery.isImage(f)) {   // our viewer, with the folder's other pictures on left/right
            List<Gallery.Item> l = Gallery.folder(f.getParentFile());
            int at = 0;
            for (int k = 0; k < l.size(); k++) if (l.get(k).path.equals(f.getPath())) at = k;
            if (!l.isEmpty()) { PhotoScreen.open(host, l, at, null); return; }
        }
        String m = mime(f);
        if (m != null && m.startsWith("video/")) {   // our player (the stock one is made for touch)
            host.startSafe(VideoPlayerActivity.intent(host.getContext(), f.getPath()));
            return;
        }
        if (ext.equals("vcf") || ext.equals("csv")) {
            ContactsScreen.importFile(host, f, null);
            return;
        }
        Intent i = new Intent(Intent.ACTION_VIEW);
        String mime = mime(f);
        if (ext.equals("apk")) mime = "application/vnd.android.package-archive";
        i.setDataAndType(Uri.fromFile(f), mime != null ? mime : "*/*");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            host.getContext().startActivity(i);
        } catch (ActivityNotFoundException e) {
            host.toast(I18n.t("files_no_app"));
        }
    }

    static String ext(File f) {
        String n = f.getName();
        int dot = n.lastIndexOf('.');
        return dot < 0 ? "" : n.substring(dot + 1).toLowerCase(Locale.US);
    }

    static String mime(File f) { return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext(f)); }

    // ---------------------------------------------------------------- options

    private void options() {
        final File f = current();
        List<String> l = new ArrayList<>();
        if (f != null) {
            l.add(I18n.t("open"));
            l.add(I18n.t("files_rename"));
            l.add(I18n.t("files_copy"));
            l.add(I18n.t("files_cut"));
        }
        if (clip != null) l.add(I18n.t("files_paste") + ": " + clip.getName());
        if (f != null) l.add(I18n.t("files_delete"));
        l.add(I18n.t("files_new_folder"));
        if (f != null) l.add(I18n.t("files_info"));
        l.add(I18n.t(showHidden ? "files_hide_hidden" : "files_show_hidden"));
        final String[] items = l.toArray(new String[0]);
        host.showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                String it = items[i];
                if (it.equals(I18n.t("open"))) open(f);
                else if (it.equals(I18n.t("files_rename"))) rename(f);
                else if (it.equals(I18n.t("files_copy"))) { clip = f; clipMove = false; host.toast(I18n.t("files_copied")); }
                else if (it.equals(I18n.t("files_cut"))) { clip = f; clipMove = true; host.toast(I18n.t("files_cut_done")); }
                else if (it.startsWith(I18n.t("files_paste"))) paste();
                else if (it.equals(I18n.t("files_delete"))) confirmDelete(f);
                else if (it.equals(I18n.t("files_new_folder"))) newFolder();
                else if (it.equals(I18n.t("files_info"))) info(f);
                else { showHidden = !showHidden; reload(); }
            }
        }));
    }

    private void rename(final File f) {
        TextPrompt.show(host.getContext(), I18n.t("files_rename"), f.getName(), TextPrompt.TEXT, I18n.t("ok"), new TextPrompt.OnText() {
            @Override public void onText(String name) {
                name = name.trim();
                if (name.isEmpty() || name.contains("/") || name.equals(f.getName())) return;
                File to = new File(f.getParentFile(), name);
                if (to.exists()) { host.toast(I18n.t("files_exists")); return; }
                if (f.renameTo(to) || (isOnSd(f) && RootFs.move(f, to))) { scan(host.getContext(), f); scan(host.getContext(), to); }
                else host.toast(I18n.t("save_failed"));
                reload();
            }
        });
    }

    private void newFolder() {
        TextPrompt.show(host.getContext(), I18n.t("files_new_folder"), "", TextPrompt.TEXT, I18n.t("ok"), new TextPrompt.OnText() {
            @Override public void onText(String name) {
                name = name.trim();
                if (name.isEmpty() || name.contains("/")) return;
                File d = new File(dir, name);
                if (d.exists()) host.toast(I18n.t("files_exists"));
                else if (!d.mkdir() && !(isOnSd(d) && RootFs.mkdir(d))) host.toast(I18n.t("save_failed"));
                reload();
            }
        });
    }

    private void confirmDelete(final File f) {
        host.showPopup(new Popup(new String[]{I18n.t("files_delete") + ": " + f.getName(), I18n.t("cancel")}, new Popup.OnPick() {
            @Override public void onPick(int i) {
                if (i != 0) return;
                final Context ctx = host.getContext();
                host.toast(I18n.t("files_working"));
                new Thread(new Runnable() {
                    @Override public void run() {
                        final boolean ok = deleteTree(f) || (isOnSd(f) && RootFs.delete(f));
                        scan(ctx, f);
                        host.post(new Runnable() {
                            @Override public void run() {
                                if (!ok) host.toast(I18n.t("save_failed"));
                                reload();
                            }
                        });
                    }
                }).start();
            }
        }));
    }

    private void paste() {
        final File src = clip;
        final boolean move = clipMove;
        if (src == null) return;
        final File dst = uniqueTarget(new File(dir, src.getName()));
        if (src.isDirectory() && (dir.getAbsolutePath() + "/").startsWith(src.getAbsolutePath() + "/")) {
            host.toast(I18n.t("files_into_itself"));
            return;
        }
        final Context ctx = host.getContext();
        host.toast(I18n.t("files_working"));
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok;
                boolean sd = isOnSd(src) || isOnSd(dst);
                if (move && src.renameTo(dst)) ok = true;              // same storage: instant
                else {
                    ok = copyTree(src, dst);
                    if (!ok && sd) {                                   // SD card needs root on KitKat
                        if (dst.exists()) RootFs.delete(dst);
                        ok = move ? RootFs.move(src, dst) : RootFs.copy(src, dst);
                    } else if (ok && move) {
                        ok = deleteTree(src) || (isOnSd(src) && RootFs.delete(src));
                    }
                }
                scan(ctx, dst);
                if (move) scan(ctx, src);
                final boolean done = ok;
                host.post(new Runnable() {
                    @Override public void run() {
                        if (move && done) clip = null;
                        host.toast(done ? I18n.t("files_done") : I18n.t("save_failed"));
                        reload();
                    }
                });
            }
        }).start();
    }

    private void info(File f) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(f.lastModified());
        String date = String.format(Locale.US, "%02d.%02d.%d %02d:%02d", c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1,
                c.get(Calendar.YEAR), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        String size = f.isDirectory() ? FileDraw.size(treeSize(f)) + " · " + count(f) + " " + I18n.t("files_items") : FileDraw.size(f.length());
        host.showPopup(new Popup(new String[]{f.getName(), size, date, f.getParent()}, new Popup.OnPick() {
            @Override public void onPick(int i) { }
        }));
    }

    // ---------------------------------------------------------------- file ops (background thread)

    private static File uniqueTarget(File f) {
        if (!f.exists()) return f;
        String n = f.getName(), base = n, ext = "";
        int dot = n.lastIndexOf('.');
        if (dot > 0 && !f.isDirectory()) { base = n.substring(0, dot); ext = n.substring(dot); }
        for (int i = 2; ; i++) {
            File t = new File(f.getParentFile(), base + " (" + i + ")" + ext);
            if (!t.exists()) return t;
        }
    }

    static boolean copyTree(File src, File dst) {
        if (src.isDirectory()) {
            if (!dst.mkdirs() && !dst.isDirectory()) return false;
            File[] list = src.listFiles();
            if (list == null) return true;
            for (File f : list) if (!copyTree(f, new File(dst, f.getName()))) return false;
            return true;
        }
        try (InputStream in = new FileInputStream(src); OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            dst.setLastModified(src.lastModified());
            return true;
        } catch (Exception e) {
            android.util.Log.w("CANDYBAR", "copy failed " + src, e);
            return false;
        }
    }

    static boolean deleteTree(File f) {
        if (f.isDirectory()) {
            File[] list = f.listFiles();
            if (list != null) for (File x : list) if (!deleteTree(x)) return false;
        }
        return f.delete();
    }

    static long treeSize(File f) {
        if (!f.isDirectory()) return f.length();
        long s = 0;
        File[] list = f.listFiles();
        if (list != null) for (File x : list) s += treeSize(x);
        return s;
    }

    static int count(File dir) {
        String[] l = dir.list();
        return l == null ? 0 : l.length;
    }

    /** Tell the media scanner (Gallery, Music) about a changed file or folder. */
    static void scan(Context ctx, File f) {
        MediaScan.file(ctx, f);
        if (f.isDirectory()) {
            File[] list = f.listFiles();
            if (list != null) for (File x : Arrays.asList(list)) scan(ctx, x);
        }
    }
}

package com.candybar.launcher;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.net.Uri;
import android.text.TextPaint;
import android.text.TextUtils;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Videos: every video on the phone and the SD card (media store), newest first, with a thumbnail, name, date,
 * length and size. Centre plays it full screen ({@link VideoPlayerActivity}); Options: play, send, delete.
 * Replaces the stock "Videos" entry (com.android.music's VideoBrowserActivity, a touch screen list).
 */
public final class VideosScreen extends Screen {
    private static final int ROW = 46, THUMB_W = 52, THUMB_H = 40;
    private final TextPaint tp = new TextPaint(Fonts.TEXT);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rf = new RectF();
    private final Rect src = new Rect();
    private List<Gallery.Item> videos = new ArrayList<>();
    private int selected = 0, first = 0;
    private boolean loading = true;
    private Watcher watcher;
    private final Runnable redraw = new Runnable() { @Override public void run() { host.postInvalidate(); } };

    public VideosScreen(ScreenView host) { super(host); }

    @Override public String title() { return I18n.t("videos"); }
    @Override public String leftSoftkey() { return videos.isEmpty() ? null : I18n.t("options"); }
    @Override public String centerSoftkey() { return videos.isEmpty() ? null : I18n.t("music_play"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    @Override
    public void onShow() {
        reload();
        watcher = new Watcher(host.getContext(), new Runnable() { @Override public void run() { reload(); } });
        watcher.start(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI);
    }

    @Override public void onResume() { reload(); }
    @Override public void onHide() { if (watcher != null) watcher.stop(); }

    private void reload() {
        new Thread(new Runnable() {
            @Override public void run() {
                final List<Gallery.Item> l = new ArrayList<>();
                for (Gallery.Item it : Gallery.all(host.getContext())) if (it.video) l.add(it);
                host.post(new Runnable() {
                    @Override public void run() {
                        videos = l;
                        loading = false;
                        if (selected >= videos.size()) selected = Math.max(0, videos.size() - 1);
                        host.invalidate();
                    }
                });
            }
        }).start();
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        int n = videos.size();
        switch (key) {
            case Keys.UP: if (n > 0) selected = (selected - 1 + n) % n; return true;
            case Keys.DOWN: if (n > 0) selected = (selected + 1) % n; return true;
            case Keys.SELECT: if (n > 0) play(videos.get(selected)); return true;
            case Keys.LSK: if (n > 0) options(videos.get(selected)); return true;
            case Keys.CLEAR: if (n > 0) confirmDelete(videos.get(selected)); return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }

    private void play(Gallery.Item it) { host.startSafe(VideoPlayerActivity.intent(host.getContext(), it.path)); }

    private void options(final Gallery.Item it) {
        String[] items = {I18n.t("music_play"), I18n.t("gallery_send_bt"), I18n.t("files_delete")};
        host.showPopup(new Popup(items, new Popup.OnPick() {
            @Override public void onPick(int i) {
                if (i == 0) play(it);
                else if (i == 1) host.startSafe(new Intent(Intent.ACTION_SEND).setType("video/*")
                        .putExtra(Intent.EXTRA_STREAM, Uri.fromFile(new File(it.path))).setPackage("com.android.bluetooth"));
                else confirmDelete(it);
            }
        }));
    }

    private void confirmDelete(final Gallery.Item it) {
        host.showPopup(new Popup(new String[]{I18n.t("video_delete_q"), I18n.t("cancel")}, new Popup.OnPick() {
            @Override public void onPick(int i) {
                if (i != 0) return;
                if (!Gallery.delete(host.getContext(), it)) { host.toast(I18n.t("save_failed")); return; }
                host.toast(I18n.t("gallery_deleted"));
                reload();
            }
        }));
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void draw(Canvas c, Rect a) {
        Shell sh = host.shell();
        sh.drawListBackground(c, new Rect(0, 0, c.getWidth(), c.getHeight()), a);
        if (videos.isEmpty()) {
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(12);
            tp.setColor(sh.listSubText(false));
            String t = I18n.t(loading ? "gallery_loading" : "videos_none");
            c.drawText(t, a.left + (a.width() - tp.measureText(t)) / 2f, a.top + a.height() / 2f, tp);
            return;
        }
        int rows = Math.max(1, a.height() / ROW);
        if (selected < first) first = selected;
        if (selected >= first + rows) first = selected - rows + 1;
        for (int k = 0; k < rows && first + k < videos.size(); k++) {
            int i = first + k;
            Gallery.Item it = videos.get(i);
            float top = a.top + k * ROW;
            boolean s = i == selected;
            if (s) {
                rf.set(a.left + 2, top + 1, a.right - 2, top + ROW - 1);
                sh.drawListHighlight(c, rf);
            } else if (k > 0) {
                p.setColor(sh.listSubText(false) & 0x30FFFFFF);
                c.drawRect(a.left + 8, top, a.right - 8, top + 1, p);
            }
            // thumbnail (centre-cropped) with a play mark
            float tx = a.left + 6, ty = top + (ROW - THUMB_H) / 2f;
            rf.set(tx, ty, tx + THUMB_W, ty + THUMB_H);
            Bitmap b = Gallery.thumb(host.getContext(), it, redraw);
            if (b != null) {
                float want = THUMB_W / (float) THUMB_H, have = b.getWidth() / (float) b.getHeight();
                if (have > want) { int w = (int) (b.getHeight() * want); src.set((b.getWidth() - w) / 2, 0, (b.getWidth() + w) / 2, b.getHeight()); }
                else { int h = (int) (b.getWidth() / want); src.set(0, (b.getHeight() - h) / 2, b.getWidth(), (b.getHeight() + h) / 2); }
                c.drawBitmap(b, src, rf, p);
            } else {
                p.setColor(0xFF303030);
                c.drawRect(rf, p);
            }
            playMark(c, rf.centerX(), rf.centerY());
            // name, then date · length · size
            float x = tx + THUMB_W + 8, w = a.right - 8 - x;
            tp.setTypeface(Fonts.BOLD);
            tp.setTextSize(12);
            tp.setColor(sh.listText(s));
            c.drawText(TextUtils.ellipsize(title(it), tp, w, TextUtils.TruncateAt.END).toString(), x, top + 19, tp);
            tp.setTypeface(Fonts.NORMAL);
            tp.setTextSize(10);
            tp.setColor(sh.listSubText(s));
            String sub = new SimpleDateFormat("dd.MM.yyyy", Locale.US).format(new Date(it.date))
                    + (it.duration > 0 ? " · " + MusicDraw.time(it.duration) : "") + " · " + HotspotInfo.size(it.size);
            c.drawText(TextUtils.ellipsize(sub, tp, w, TextUtils.TruncateAt.END).toString(), x, top + 34, tp);
        }
    }

    /** The file name without its extension. */
    static String title(Gallery.Item it) {
        String n = it.name();
        int dot = n.lastIndexOf('.');
        return dot > 0 ? n.substring(0, dot) : n;
    }

    private final Path tri = new Path();

    private void playMark(Canvas c, float cx, float cy) {
        p.setColor(0x90000000);
        c.drawCircle(cx, cy, 9, p);
        tri.reset();
        tri.moveTo(cx - 3, cy - 5);
        tri.lineTo(cx + 5, cy);
        tri.lineTo(cx - 3, cy + 5);
        tri.close();
        p.setColor(0xFFFFFFFF);
        RtlCanvas.keep(c, cx);
        c.drawPath(tri, p);
        c.restore();
    }
}

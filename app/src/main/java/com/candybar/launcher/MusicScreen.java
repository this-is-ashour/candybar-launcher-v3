package com.candybar.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Music library lists: the root menu (Now playing, All songs, Artists, Albums, Folders, Shuffle all, Rescan),
 * group lists (artists / albums / folders) and track lists. Centre opens / plays; the play state shows
 * on the root's "Now playing" row.
 */
public final class MusicScreen extends Screen implements MusicService.Listener {
    /** A row: title, subtitle, right-hand text; tracks carry their list for playback. */
    static final class Row {
        final String title, sub, right;
        final Runnable action;
        final boolean playing;

        Row(String title, String sub, String right, boolean playing, Runnable action) {
            this.title = title;
            this.sub = sub;
            this.right = right;
            this.playing = playing;
            this.action = action;
        }
    }

    interface Rows { List<Row> build(MusicScreen s); }

    private final String title;
    private final Rows rows;
    private final MusicDraw draw = new MusicDraw();
    private List<Row> list = new ArrayList<>();
    private int selected = 0, first = 0;

    MusicScreen(ScreenView host, String title, Rows rows) {
        super(host);
        this.title = title;
        this.rows = rows;
    }

    /** Library root. */
    static MusicScreen root(final ScreenView host) {
        return new MusicScreen(host, I18n.t("music_title"), new Rows() {
            @Override public List<Row> build(final MusicScreen s) {
                final Context c = host.getContext();
                final List<MusicLib.Track> all = MusicLib.tracks(c);
                List<Row> l = new ArrayList<>();
                MusicLib.Track cur = MusicService.current();
                if (cur != null) l.add(new Row(I18n.t("music_now_playing"), cur.title + " — " + cur.artist, null, MusicService.playing,
                        new Runnable() { @Override public void run() { host.push(new NowPlayingScreen(host)); } }));
                l.add(new Row(I18n.t("music_all"), songs(all.size()), null, false, new Runnable() {
                    @Override public void run() { host.push(tracks(host, I18n.t("music_all"), all)); }
                }));
                l.add(group(host, I18n.t("music_artists"), all, 0));
                l.add(group(host, I18n.t("music_albums"), all, 1));
                l.add(group(host, I18n.t("music_folders"), all, 2));
                if (!all.isEmpty()) l.add(new Row(I18n.t("music_shuffle_all"), null, null, false, new Runnable() {
                    @Override public void run() {
                        MusicService.shuffle = true;
                        MusicService.play(c, all, (int) (Math.random() * all.size()));
                        host.push(new NowPlayingScreen(host));
                    }
                }));
                l.add(new Row(I18n.t("music_rescan"), I18n.t("music_rescan_sum"), null, false, new Runnable() {
                    @Override public void run() {
                        host.toast(I18n.t("music_scanning"), 4000);
                        MusicLib.rescan(c, new Runnable() {
                            @Override public void run() { host.post(new Runnable() { @Override public void run() { s.reload(); } }); }
                        });
                    }
                }));
                return l;
            }
        });
    }

    private static Row group(final ScreenView host, final String title, final List<MusicLib.Track> all, final int by) {
        final Map<String, List<MusicLib.Track>> g = MusicLib.group(all, by);
        return new Row(title, g.size() + "", null, false, new Runnable() {
            @Override public void run() {
                host.push(new MusicScreen(host, title, new Rows() {
                    @Override public List<Row> build(MusicScreen s) {
                        List<Row> l = new ArrayList<>();
                        for (final Map.Entry<String, List<MusicLib.Track>> e : g.entrySet()) {
                            String name = by == 2 ? new java.io.File(e.getKey()).getName() : e.getKey();
                            final String shown = name;
                            l.add(new Row(name, songs(e.getValue().size())
                                    + (by == 1 ? " · " + e.getValue().get(0).artist : ""), null, false, new Runnable() {
                                @Override public void run() { host.push(tracks(host, shown, e.getValue())); }
                            }));
                        }
                        return l;
                    }
                }));
            }
        });
    }

    private static String songs(int n) { return n + " " + I18n.t(n == 1 ? "music_song" : "music_songs"); }

    static MusicScreen tracks(final ScreenView host, String title, final List<MusicLib.Track> tracks) {
        return new MusicScreen(host, title, new Rows() {
            @Override public List<Row> build(MusicScreen s) {
                List<Row> l = new ArrayList<>();
                MusicLib.Track cur = MusicService.current();
                for (int i = 0; i < tracks.size(); i++) {
                    final int idx = i;
                    MusicLib.Track t = tracks.get(i);
                    l.add(new Row(t.title, t.artist, MusicDraw.time(t.duration), cur != null && cur.id == t.id, new Runnable() {
                        @Override public void run() {
                            MusicService.play(host.getContext(), tracks, idx);
                            host.push(new NowPlayingScreen(host));
                        }
                    }));
                }
                if (l.isEmpty()) l.add(new Row(I18n.t("music_empty"), I18n.t("music_rescan_sum"), null, false, null));
                return l;
            }
        });
    }

    @Override public String title() { return title; }
    @Override public String leftSoftkey() { return MusicService.current() != null ? I18n.t("music_now_playing_short") : null; }
    @Override public String centerSoftkey() { return list.isEmpty() || list.get(selected).action == null ? null : I18n.t("open"); }
    @Override public String rightSoftkey() { return I18n.t("back"); }

    private Watcher watcher;

    /** Songs copied in and scanned show up without leaving the screen. */
    @Override public void onShow() {
        MusicService.addListener(this);
        watcher = new Watcher(host.getContext(), new Runnable() { @Override public void run() { reload(); } });
        watcher.start(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI);
        reload();
    }
    @Override public void onResume() { MusicService.addListener(this); reload(); }
    @Override public void onHide() { MusicService.removeListener(this); if (watcher != null) watcher.stop(); }
    @Override public void onMusicChanged() { reload(); }

    void reload() {
        list = rows.build(this);
        if (selected >= list.size()) selected = Math.max(0, list.size() - 1);
        host.invalidate();
    }

    @Override
    public void draw(Canvas c, Rect content) {
        int n = MusicDraw.rows(content);
        if (selected < first) first = selected;
        if (selected >= first + n) first = selected - n + 1;
        draw.drawList(host.shell(), c, new Rect(0, 0, c.getWidth(), c.getHeight()), content, list, selected, first);
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        int n = list.size();
        switch (key) {
            case Keys.UP: if (n > 0) selected = (selected - 1 + n) % n; return true;
            case Keys.DOWN: if (n > 0) selected = (selected + 1) % n; return true;
            case Keys.SELECT: if (n > 0 && list.get(selected).action != null) list.get(selected).action.run(); return true;
            case Keys.LSK: if (MusicService.current() != null) host.push(new NowPlayingScreen(host)); return true;
            case Keys.RSK: host.pop(); return true;
            default: return false;
        }
    }
}

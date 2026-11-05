package com.candybar.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;

import java.io.File;

/**
 * Sound recorder: big timer, live level meter, a red record button. Centre starts / stops; after a recording the
 * centre plays it back. Options: recordings, quality (high AAC / voice AMR).
 */
public final class RecorderScreen extends Screen {
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final float[] levels = new float[24];
    private File last;
    private final RecordingsScreen.Player player;

    public RecorderScreen(ScreenView host) {
        super(host);
        player = new RecordingsScreen.Player(host);
    }

    @Override public String title() { return I18n.t("rec_title"); }
    @Override public String leftSoftkey() { return Recorder.recording() ? null : I18n.t("options"); }
    @Override public String centerSoftkey() {
        if (Recorder.recording()) return I18n.t("rec_stop");
        if (player.playing()) return I18n.t("rec_stop");
        return I18n.t("rec_record");
    }
    @Override public String rightSoftkey() { return Recorder.recording() ? I18n.t("rec_save") : I18n.t("back"); }

    @Override public void onHide() { player.stop(); }

    private void toggle() {
        if (Recorder.recording()) {
            last = Recorder.stop(host.getContext());
            host.toast(last != null ? I18n.t("rec_saved") : I18n.t("rec_too_short"));
            return;
        }
        player.stop();
        if (!Recorder.start(host.getContext())) host.toast(I18n.t("rec_failed"));
    }

    @Override
    public boolean onKey(int key, int keyCode) {
        switch (key) {
            case Keys.SELECT:
                if (player.playing()) player.stop();   // centre stops the playback, it doesn't start a recording
                else toggle();
                return true;
            case Keys.LSK:
                if (!Recorder.recording()) options();
                return true;
            case Keys.RSK:
                if (Recorder.recording()) toggle();
                else host.pop();
                return true;
            default:
                return false;
        }
    }

    private void options() {
        final boolean hq = Recorder.highQuality(host.getContext());
        final java.util.List<String> names = new java.util.ArrayList<>();
        names.add(I18n.t("rec_list"));
        if (last != null && last.exists()) names.add(player.playing() ? I18n.t("rec_stop_play") : I18n.t("rec_play_last"));
        names.add(I18n.t("rec_quality") + ": " + (hq ? I18n.t("rec_hq") : I18n.t("rec_voice")));
        host.showPopup(new Popup(names.toArray(new String[0]), new Popup.OnPick() {
            @Override public void onPick(int i) {
                String n = names.get(i);
                if (n.equals(I18n.t("rec_list"))) host.push(new RecordingsScreen(host));
                else if (n.startsWith(I18n.t("rec_quality"))) {
                    Recorder.setHighQuality(host.getContext(), !hq);
                    host.toast(I18n.t("rec_quality") + ": " + (!hq ? I18n.t("rec_hq") : I18n.t("rec_voice")));
                } else if (player.playing()) player.stop();
                else player.play(last);
            }
        }));
    }

    @Override
    public void draw(Canvas c, Rect a) {
        Shell sh = host.shell();
        sh.drawListBackground(c, new Rect(0, 0, c.getWidth(), c.getHeight()), a);
        Shell.BubbleStyle st = sh.bubbleStyle();
        boolean rec = Recorder.recording();
        boolean play = player.playing();

        // state line
        String state = rec ? I18n.t("rec_recording") : play ? I18n.t("rec_playing") : I18n.t("rec_ready");
        tp.setTypeface(Fonts.BOLD);
        tp.setTextSize(12);
        tp.setColor(rec ? 0xFFE03030 : sh.listSubText(false));
        c.drawText(state, a.centerX() - tp.measureText(state) / 2f, a.top + 22, tp);

        // timer
        long ms = rec ? Recorder.elapsedMs() : play ? player.position() : 0;
        String t = ClockDraw.hms(ms, false);
        tp.setTypeface(Fonts.LIGHT);
        tp.setTextSize(44);
        tp.setColor(sh.listText(false));
        c.drawText(t, a.centerX() - tp.measureText(t) / 2f, a.top + 70, tp);

        // level meter (rolling) or playback progress
        float ml = a.left + 14, mr = a.right - 14, my = a.top + 104;
        if (rec) {
            System.arraycopy(levels, 1, levels, 0, levels.length - 1);
            levels[levels.length - 1] = Recorder.level();
        }
        float bw = (mr - ml) / levels.length;
        for (int i = 0; i < levels.length; i++) {
            float lv = rec ? levels[i] : 0.04f;
            float h = 4 + lv * 30;
            p.setColor(rec ? (lv > 0.85f ? 0xFFE03030 : st.focus) : sh.listSubText(false) & 0x50FFFFFF);
            rf.set(ml + i * bw + 1, my - h / 2, ml + (i + 1) * bw - 1, my + h / 2);
            c.drawRoundRect(rf, 1.5f, 1.5f, p);
        }
        if (play && player.duration() > 0) {
            float f = player.position() / (float) player.duration();
            p.setColor(sh.listSubText(false) & 0x40FFFFFF);
            c.drawRect(ml, my + 24, mr, my + 27, p);
            p.setColor(st.focus);
            c.drawRect(ml, my + 24, ml + (mr - ml) * f, my + 27, p);
        }

        // record button
        float cx = a.centerX(), cy = a.top + 170, r = 24;
        p.setColor(sh.listSubText(false) & 0x30FFFFFF);
        c.drawCircle(cx, cy, r + 5, p);
        p.setColor(0xFFE03030);
        if (rec) {
            rf.set(cx - 11, cy - 11, cx + 11, cy + 11);   // stop square inside a red ring
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(4);
            c.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.FILL);
            c.drawRoundRect(rf, 3, 3, p);
        } else {
            c.drawCircle(cx, cy, r, p);
        }

        // last recording / quality
        tp.setTypeface(Fonts.NORMAL);
        tp.setTextSize(11);
        tp.setColor(sh.listSubText(false));
        String info = rec && Recorder.current() != null ? Recorder.current().getName()
                : last != null ? last.getName()
                : I18n.t("rec_quality") + ": " + (Recorder.highQuality(host.getContext()) ? I18n.t("rec_hq") : I18n.t("rec_voice"));
        info = TextUtils.ellipsize(info, tp, a.width() - 16, TextUtils.TruncateAt.MIDDLE).toString();
        c.drawText(info, cx - tp.measureText(info) / 2f, a.bottom - 8, tp);

        if (rec || play) host.postInvalidateDelayed(100);
    }
}

package com.candybar.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.hardware.Camera;
import android.media.CamcorderProfile;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.text.TextPaint;
import android.util.Log;
import android.view.KeyEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Keypad camera: full-screen preview with the interface's softkeys over it.
 * Centre: photo / start-stop video. Up/down: zoom. Left/right: photo <-> video. Options: flash, self-timer,
 * photo size, gallery. Photos go where the stock camera put them (SD card ZMI_Photo), so the Gallery's
 * "Camera" album keeps working. Also answers IMAGE_CAPTURE requests from other apps.
 */
public final class CameraActivity extends Activity implements SurfaceHolder.Callback {
    private static final int TIMERS[] = {0, 3, 10};
    private Shell shell;
    private SharedPreferences prefs;
    private SurfaceView surface;
    private Overlay overlay;
    private Camera camera;
    private Camera.Parameters params;
    private boolean surfaceReady, video, busy, capture;
    private MediaRecorder recorder;
    private File videoFile;
    private long recStart, timerEnd;
    private Bitmap lastThumb;
    private long thumbUntil;
    private String message;
    private long messageUntil;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("candybar", Context.MODE_PRIVATE);
        I18n.setLang(prefs.getString("lang", I18n.TR));
        shell = Shells.create(this, prefs.getString("shell", Shells.S60));
        shell.setSkin(prefs.getString("skin_" + shell.id(), shell.skinIds()[0]));
        capture = MediaStore.ACTION_IMAGE_CAPTURE.equals(getIntent().getAction());
        video = !capture && prefs.getBoolean("cam_video", false);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        surface = new SurfaceView(this);
        surface.getHolder().addCallback(this);
        surface.getHolder().setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS);
        overlay = new Overlay(this);
        root.addView(surface, new FrameLayout.LayoutParams(-1, -1));
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        openCamera();
    }

    @Override
    protected void onPause() {
        if (recorder != null) stopVideo();
        timerEnd = 0;
        closeCamera();
        super.onPause();
    }

    // ---------------------------------------------------------------- camera

    private void openCamera() {
        if (camera != null) return;
        try {
            camera = Camera.open(0);
        } catch (Exception e) {
            Log.w("CANDYBAR", "camera open", e);
            say(I18n.t("cam_busy"));
            return;
        }
        camera.setDisplayOrientation(90);
        params = camera.getParameters();
        Log.i("CANDYBAR", "camera params: " + params.flatten());
        Camera.Size pic = pictureSize();
        params.setPictureSize(pic.width, pic.height);
        Camera.Size pv = previewSize(pic);
        params.setPreviewSize(pv.width, pv.height);
        params.setRotation(90);
        params.setJpegQuality(92);
        List<String> fm = params.getSupportedFocusModes();
        if (fm != null) {
            if (video && fm.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO)) params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
            else if (fm.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            else if (fm.contains(Camera.Parameters.FOCUS_MODE_AUTO)) params.setFocusMode(Camera.Parameters.FOCUS_MODE_AUTO);
        }
        String flash = prefs.getString("cam_flash", Camera.Parameters.FLASH_MODE_OFF);
        if (params.getSupportedFlashModes() != null && params.getSupportedFlashModes().contains(flash)) params.setFlashMode(flash);
        try {
            camera.setParameters(params);
        } catch (Exception e) {
            Log.w("CANDYBAR", "camera params rejected", e);
            params = camera.getParameters();
        }
        if (surfaceReady) startPreview();
    }

    private void closeCamera() {
        if (camera == null) return;
        try { camera.stopPreview(); } catch (Exception ignored) { }
        camera.release();
        camera = null;
        busy = false;
    }

    private long previewSince;

    private void startPreview() {
        try {
            camera.setPreviewDisplay(surface.getHolder());
            camera.startPreview();
            previewSince = SystemClock.uptimeMillis();
        } catch (Exception e) {
            Log.w("CANDYBAR", "preview", e);
        }
    }

    /** The chosen size (pref "cam_size" = index into the sizes, largest first), default the largest. */
    private Camera.Size pictureSize() {
        List<Camera.Size> l = sortedSizes();
        int i = prefs.getInt("cam_size", 0);
        return l.get(Math.max(0, Math.min(l.size() - 1, i)));
    }

    private List<Camera.Size> sortedSizes() {
        List<Camera.Size> l = new ArrayList<>(params.getSupportedPictureSizes());
        java.util.Collections.sort(l, new java.util.Comparator<Camera.Size>() {
            @Override public int compare(Camera.Size a, Camera.Size b) { return b.width * b.height - a.width * a.height; }
        });
        return l;
    }

    /** Preview with the picture's aspect, closest to the screen (320 wide in sensor orientation). */
    private Camera.Size previewSize(Camera.Size pic) {
        float aspect = pic.width / (float) pic.height;
        Camera.Size best = null;
        int bestScore = Integer.MAX_VALUE;
        for (Camera.Size s : params.getSupportedPreviewSizes()) {
            int score = Math.abs(s.width - 640) + (Math.abs(s.width / (float) s.height - aspect) > 0.05f ? 10000 : 0);
            if (score < bestScore) { bestScore = score; best = s; }
        }
        return best;
    }

    @Override public void surfaceCreated(SurfaceHolder h) { surfaceReady = true; if (camera != null) startPreview(); }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) { }
    @Override public void surfaceDestroyed(SurfaceHolder h) { surfaceReady = false; }

    // ---------------------------------------------------------------- photo

    private void shutter() {
        if (camera == null || busy) return;
        if (recorder != null) { stopVideo(); return; }   // stopping never waits for the self-timer
        int timer = prefs.getInt("cam_timer", 0);
        if (timer > 0 && timerEnd == 0) {
            timerEnd = SystemClock.uptimeMillis() + timer * 1000L;
            overlay.postDelayed(timerTick, 100);
            return;
        }
        timerEnd = 0;
        if (video) { if (recorder == null) startVideo(); else stopVideo(); return; }
        busy = true;
        // right after opening, exposure hasn't settled yet (dark shots in a dim room): wait for it
        long wait = previewSince + 1500 - SystemClock.uptimeMillis();
        if (wait > 0) {
            overlay.postDelayed(new Runnable() { @Override public void run() { busy = false; shutter(); } }, wait);
            return;
        }
        String fm = params.getFocusMode();
        if (Camera.Parameters.FOCUS_MODE_AUTO.equals(fm) || Camera.Parameters.FOCUS_MODE_MACRO.equals(fm)) {
            try {
                camera.autoFocus(new Camera.AutoFocusCallback() {
                    @Override public void onAutoFocus(boolean ok, Camera c) { take(); }
                });
                return;
            } catch (Exception e) { /* fall through */ }
        }
        take();
    }

    private final Runnable timerTick = new Runnable() {
        @Override public void run() {
            if (timerEnd == 0) return;
            if (SystemClock.uptimeMillis() >= timerEnd) { shutter(); return; }
            overlay.invalidate();
            overlay.postDelayed(this, 100);
        }
    };

    private void take() {
        try {
            camera.takePicture(new Camera.ShutterCallback() {
                @Override public void onShutter() { }
            }, null, new Camera.PictureCallback() {
                @Override public void onPictureTaken(byte[] data, Camera c) { saved(data); }
            });
        } catch (Exception e) {
            Log.w("CANDYBAR", "takePicture", e);
            busy = false;
        }
    }

    private void saved(final byte[] jpeg) {
        busy = false;
        if (capture) { returnCapture(jpeg); return; }
        File f = target("IMG", ".jpeg");
        if (!write(f, jpeg)) {
            say(I18n.t("save_failed"));
        } else {
            scan(f);
            thumb(jpeg);
            say(I18n.t("cam_saved"));
        }
        try { camera.startPreview(); } catch (Exception ignored) { }
    }

    /** Another app asked for a photo: write it to EXTRA_OUTPUT or return a small bitmap. */
    private void returnCapture(byte[] jpeg) {
        Uri out = getIntent().getParcelableExtra(MediaStore.EXTRA_OUTPUT);
        Intent res = new Intent();
        if (out != null) {
            try (OutputStream os = getContentResolver().openOutputStream(out)) {
                os.write(jpeg);
            } catch (Exception e) {
                setResult(RESULT_CANCELED);
                finish();
                return;
            }
        } else {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 8;
            res.putExtra("data", rotated(BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, o)));
        }
        setResult(RESULT_OK, res);
        finish();
    }

    /** Small preview of the last shot, bottom-left. */
    private void thumb(byte[] jpeg) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 16;
        Bitmap b = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, o);
        lastThumb = rotated(b);
        thumbUntil = SystemClock.uptimeMillis() + 2500;
        overlay.invalidate();
        overlay.postInvalidateDelayed(2600);
    }

    /** This camera turns the pixels itself (1200×1600, no EXIF tag); turn only a landscape decode. */
    private static Bitmap rotated(Bitmap b) {
        if (b == null || b.getWidth() <= b.getHeight()) return b;
        Matrix m = new Matrix();
        m.postRotate(90);
        return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
    }

    // ---------------------------------------------------------------- video

    private File videoTmp;

    /** Records into the phone's storage (the SD card isn't writable for us); moved to the SD card on stop. */
    private void startVideo() {
        File f = target("VID", ".mp4");
        videoTmp = new File(getExternalCacheDir(), f.getName());
        recorder = new MediaRecorder();
        try {
            camera.unlock();
            recorder.setCamera(camera);
            recorder.setAudioSource(MediaRecorder.AudioSource.CAMCORDER);
            recorder.setVideoSource(MediaRecorder.VideoSource.CAMERA);
            int q = CamcorderProfile.hasProfile(0, CamcorderProfile.QUALITY_480P) ? CamcorderProfile.QUALITY_480P : CamcorderProfile.QUALITY_HIGH;
            recorder.setProfile(CamcorderProfile.get(0, q));
            recorder.setOrientationHint(90);
            recorder.setOutputFile(videoTmp.getPath());
            recorder.setPreviewDisplay(surface.getHolder().getSurface());
            recorder.prepare();
            recorder.start();
            videoFile = f;
            recStart = SystemClock.uptimeMillis();
            overlay.invalidate();
        } catch (Exception e) {
            Log.w("CANDYBAR", "video start", e);
            recorder.release();
            recorder = null;
            try { camera.lock(); } catch (Exception ignored) { }
            videoTmp.delete();
            say(I18n.t("cam_video_failed"));
        }
    }

    private void stopVideo() {
        boolean ok = true;
        try { recorder.stop(); } catch (Exception e) { ok = false; }
        recorder.release();
        recorder = null;
        try { camera.lock(); } catch (Exception ignored) { }
        if (ok && moveInto(videoTmp, videoFile)) { scan(videoFile); say(I18n.t("cam_saved")); }
        else { videoTmp.delete(); say(ok ? I18n.t("save_failed") : I18n.t("rec_too_short")); }
        try { camera.startPreview(); } catch (Exception ignored) { }
        overlay.invalidate();
    }

    // ---------------------------------------------------------------- files

    /** SD card ZMI_Photo (like the stock camera), else DCIM/Camera on the phone. */
    private File target(String prefix, String ext) {
        File sd = FilesScreen.sdCard();
        File dir = sd != null ? new File(sd, "ZMI_Photo") : new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Camera");
        if (!dir.exists() && !dir.mkdirs() && sd != null) RootFs.mkdir(dir);
        String name = prefix + "_" + new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date());
        return new File(dir, name + ext);
    }

    /** Writes directly; on the SD card without permission, writes to the phone and moves it as root. */
    private boolean write(File f, byte[] data) {
        try (OutputStream o = new FileOutputStream(f)) {
            o.write(data);
            return true;
        } catch (Exception e) {
            Log.w("CANDYBAR", "direct write failed, using root", e);
        }
        File tmp = new File(getExternalCacheDir(), f.getName());
        try (OutputStream o = new FileOutputStream(tmp)) {
            o.write(data);
        } catch (Exception e) {
            return false;
        }
        return moveInto(tmp, f);
    }

    /** Moves a finished file to its place: a plain rename when allowed, else as root (SD card). */
    private boolean moveInto(File tmp, File f) {
        if (tmp.renameTo(f)) return true;
        boolean ok = RootFs.move(tmp, f);
        if (ok) RootFs.run("/system/xbin/busybox chown 1023:1023 " + RootFs.q(f) + "; chmod 664 " + RootFs.q(f));
        return ok;
    }

    private void scan(File f) {
        MediaScan.file(this, f);
    }

    // ---------------------------------------------------------------- keys

    private void say(String m) {
        message = m;
        messageUntil = SystemClock.uptimeMillis() + 1800;
        overlay.invalidate();
        overlay.postInvalidateDelayed(1900);
    }

    private void zoom(int d) {
        if (camera == null || !params.isZoomSupported()) return;
        int z = Math.max(0, Math.min(params.getMaxZoom(), params.getZoom() + d * Math.max(1, params.getMaxZoom() / 8)));
        params.setZoom(z);
        try { camera.setParameters(params); } catch (Exception ignored) { }
        overlay.invalidate();
    }

    private void setMode(boolean v) {
        if (recorder != null || capture || v == video) return;
        video = v;
        prefs.edit().putBoolean("cam_video", v).apply();
        closeCamera();
        openCamera();
        overlay.invalidate();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean up = e.getAction() == KeyEvent.ACTION_UP, down = e.getAction() == KeyEvent.ACTION_DOWN;
        switch (k) {
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_CAMERA:
                if (up && e.getRepeatCount() == 0) {
                    if (timerEnd != 0) { timerEnd = 0; overlay.invalidate(); }
                    else shutter();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_UP: if (down) zoom(1); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (down) zoom(-1); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: if (up) setMode(false); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (up) setMode(true); return true;
            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_SOFT_LEFT:
                if (up && recorder == null) options();
                return true;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_SOFT_RIGHT:
                if (up) {
                    if (recorder != null) stopVideo();
                    else if (timerEnd != 0) { timerEnd = 0; overlay.invalidate(); }
                    else { if (capture) setResult(RESULT_CANCELED); finish(); }
                }
                return true;
            default:
                return super.dispatchKeyEvent(e);
        }
    }

    private void options() {
        if (camera == null) return;
        final List<String> names = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        final List<String> flashes = params.getSupportedFlashModes();
        if (flashes != null && flashes.size() > 1) {
            names.add(I18n.t("cam_flash") + ": " + flashName(params.getFlashMode()));
            acts.add(new Runnable() {
                @Override public void run() {
                    String[] order = {Camera.Parameters.FLASH_MODE_OFF, Camera.Parameters.FLASH_MODE_AUTO,
                            Camera.Parameters.FLASH_MODE_ON, Camera.Parameters.FLASH_MODE_TORCH};
                    List<String> avail = new ArrayList<>();
                    for (String o : order) if (flashes.contains(o)) avail.add(o);
                    String next = avail.get((avail.indexOf(params.getFlashMode()) + 1) % avail.size());
                    params.setFlashMode(next);
                    try { camera.setParameters(params); } catch (Exception ignored) { }
                    prefs.edit().putString("cam_flash", next).apply();
                    say(I18n.t("cam_flash") + ": " + flashName(next));
                }
            });
        }
        final int timer = prefs.getInt("cam_timer", 0);
        names.add(I18n.t("cam_timer") + ": " + (timer == 0 ? I18n.t("off") : timer + " " + I18n.t("set_sec")));
        acts.add(new Runnable() {
            @Override public void run() {
                int i = 0;
                for (int k = 0; k < TIMERS.length; k++) if (TIMERS[k] == timer) i = k;
                int next = TIMERS[(i + 1) % TIMERS.length];
                prefs.edit().putInt("cam_timer", next).apply();
                say(I18n.t("cam_timer") + ": " + (next == 0 ? I18n.t("off") : next + " " + I18n.t("set_sec")));
            }
        });
        if (!video) {
            Camera.Size s = params.getPictureSize();
            names.add(I18n.t("cam_size") + ": " + mp(s));
            acts.add(new Runnable() { @Override public void run() { pickSize(); } });
        }
        names.add(video ? I18n.t("cam_photo_mode") : I18n.t("cam_video_mode"));
        acts.add(new Runnable() { @Override public void run() { setMode(!video); } });
        if (!capture) {
            names.add(I18n.t("gallery_title"));
            acts.add(new Runnable() {
                @Override public void run() {
                    startActivity(new Intent(Intent.ACTION_MAIN).setClassName(CameraActivity.this, "com.simple.launcher.Launcher")
                            .putExtra(LauncherActivity.EXTRA_OPEN, "gallery").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                }
            });
        }
        PopupDialog.show(this, shell, names.toArray(new String[0]), new Popup.OnPick() {
            @Override public void onPick(int i) { acts.get(i).run(); }
        });
    }

    private void pickSize() {
        final List<Camera.Size> l = sortedSizes();
        String[] n = new String[l.size()];
        for (int i = 0; i < n.length; i++) n[i] = mp(l.get(i)) + "  (" + l.get(i).width + "×" + l.get(i).height + ")";
        PopupDialog.show(this, shell, n, new Popup.OnPick() {
            @Override public void onPick(int i) {
                prefs.edit().putInt("cam_size", i).apply();
                closeCamera();
                openCamera();
                say(I18n.t("cam_size") + ": " + mp(l.get(i)));
            }
        }, prefs.getInt("cam_size", 0));
    }

    private static String mp(Camera.Size s) {
        float m = s.width * s.height / 1e6f;
        return m >= 1 ? String.format(Locale.US, "%.1f MP", m) : String.format(Locale.US, "%.2f MP", m);
    }

    private static String flashName(String m) {
        if (Camera.Parameters.FLASH_MODE_AUTO.equals(m)) return I18n.t("cam_auto");
        if (Camera.Parameters.FLASH_MODE_ON.equals(m)) return I18n.t("on");
        if (Camera.Parameters.FLASH_MODE_TORCH.equals(m)) return I18n.t("center_torch");
        return I18n.t("off");
    }

    // ---------------------------------------------------------------- overlay

    private final class Overlay extends View {
        private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF rf = new RectF();

        Overlay(Context c) { super(c); }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            long now = SystemClock.uptimeMillis();
            // top strip: mode tabs, flash, zoom
            p.setColor(0x80000000);
            c.drawRect(0, 0, w, 22, p);
            tp.setTextSize(12);
            String ph = I18n.t("cam_photo"), vi = I18n.t("cam_video");
            tp.setTypeface(video ? Fonts.NORMAL : Fonts.BOLD);
            tp.setColor(video ? 0xFFAAAAAA : 0xFFFFFFFF);
            c.drawText("◀ " + ph, 6, 15, tp);
            float pw = tp.measureText("◀ " + ph);
            tp.setTypeface(video ? Fonts.BOLD : Fonts.NORMAL);
            tp.setColor(video ? 0xFFFFFFFF : 0xFFAAAAAA);
            c.drawText(vi + " ▶", 14 + pw, 15, tp);
            tp.setTypeface(Fonts.NORMAL);
            tp.setColor(0xFFFFFFFF);
            String right = "";
            if (params != null) {
                if (params.isZoomSupported() && params.getZoom() > 0) {
                    List<Integer> r = params.getZoomRatios();
                    right = String.format(Locale.US, "%.1f×", r.get(params.getZoom()) / 100f);
                }
                String fm = params.getFlashMode();
                if (fm != null && !Camera.Parameters.FLASH_MODE_OFF.equals(fm)) right = "⚡" + flashName(fm) + "  " + right;
            }
            c.drawText(right, w - 6 - tp.measureText(right), 15, tp);
            // recording: red dot + time
            if (recorder != null) {
                String t = ClockDraw.hms(now - recStart, false);
                tp.setTypeface(Fonts.BOLD);
                tp.setTextSize(14);
                float tw = tp.measureText(t);
                rf.set(w / 2f - tw / 2 - 16, 28, w / 2f + tw / 2 + 8, 48);
                p.setColor(0x90000000);
                c.drawRoundRect(rf, 10, 10, p);
                p.setColor((now / 500) % 2 == 0 ? 0xFFFF3030 : 0x60FF3030);
                c.drawCircle(rf.left + 10, 38, 4, p);
                tp.setColor(0xFFFFFFFF);
                c.drawText(t, rf.left + 18, 43, tp);
                postInvalidateDelayed(250);
            }
            // self-timer countdown
            if (timerEnd != 0) {
                String n = String.valueOf((timerEnd - now + 999) / 1000);
                tp.setTypeface(Fonts.LIGHT);
                tp.setTextSize(72);
                tp.setColor(0xD0FFFFFF);
                c.drawText(n, w / 2f - tp.measureText(n) / 2, h / 2f + 24, tp);
            }
            // focus frame
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f);
            p.setColor(0x90FFFFFF);
            float s = 22, cx = w / 2f, cy = (h - 22) / 2f + 11;
            c.drawLine(cx - s, cy - s, cx - s + 8, cy - s, p); c.drawLine(cx - s, cy - s, cx - s, cy - s + 8, p);
            c.drawLine(cx + s, cy - s, cx + s - 8, cy - s, p); c.drawLine(cx + s, cy - s, cx + s, cy - s + 8, p);
            c.drawLine(cx - s, cy + s, cx - s + 8, cy + s, p); c.drawLine(cx - s, cy + s, cx - s, cy + s - 8, p);
            c.drawLine(cx + s, cy + s, cx + s - 8, cy + s, p); c.drawLine(cx + s, cy + s, cx + s, cy + s - 8, p);
            p.setStyle(Paint.Style.FILL);
            // last shot thumbnail
            Rect content = shell.content(240, 320, false);
            int softH = 320 - content.bottom;
            if (lastThumb != null && now < thumbUntil) {
                float tw = 54, th = tw * lastThumb.getHeight() / lastThumb.getWidth();
                rf.set(6, h - softH - 6 - th, 6 + tw, h - softH - 6);
                p.setColor(0xFFFFFFFF);
                c.drawRect(rf.left - 2, rf.top - 2, rf.right + 2, rf.bottom + 2, p);
                c.drawBitmap(lastThumb, null, rf, p);
            }
            // message
            if (message != null && now < messageUntil) {
                tp.setTypeface(Fonts.BOLD);
                tp.setTextSize(12);
                float tw = tp.measureText(message);
                rf.set(w / 2f - tw / 2 - 10, h - softH - 34, w / 2f + tw / 2 + 10, h - softH - 12);
                p.setColor(0xA0000000);
                c.drawRoundRect(rf, 8, 8, p);
                tp.setColor(0xFFFFFFFF);
                c.drawText(message, w / 2f - tw / 2, rf.bottom - 7, tp);
            }
            // softkeys of the interface
            c.save();
            c.translate(0, h - softH);
            String centre = recorder != null ? I18n.t("rec_stop") : video ? I18n.t("rec_record") : I18n.t("cam_shoot");
            shell.drawSoftkeys(c, w, softH, recorder != null ? null : I18n.t("options"), centre,
                    recorder != null ? I18n.t("rec_stop") : I18n.t("back"));
            c.restore();
        }
    }
}

package com.candybar.launcher;

import android.content.Context;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

/**
 * Re-runs a screen's reload when a content provider reports a change (another app or the media scanner wrote
 * something), coalescing bursts. Start in onShow, stop in onHide.
 * Providers notify on their own URIs; watch the authority root (e.g. content://com.android.contacts), since a
 * change announced on a parent isn't delivered to observers of its children.
 */
final class Watcher {
    private final Context ctx;
    private final Runnable reload;
    private final Handler h = new Handler(Looper.getMainLooper());
    private ContentObserver observer;

    Watcher(Context ctx, Runnable reload) {
        this.ctx = ctx;
        this.reload = reload;
    }

    private final Runnable fire = new Runnable() { @Override public void run() { reload.run(); } };

    void start(Uri... uris) {
        stop();
        observer = new ContentObserver(h) {
            @Override public void onChange(boolean self) {
                h.removeCallbacks(fire);
                h.postDelayed(fire, 400);
            }
        };
        for (Uri u : uris) ctx.getContentResolver().registerContentObserver(u, true, observer);
    }

    void stop() {
        if (observer != null) ctx.getContentResolver().unregisterContentObserver(observer);
        observer = null;
        h.removeCallbacks(fire);
    }
}

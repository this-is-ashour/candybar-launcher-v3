package com.candybar.launcher;

import android.content.Context;
import android.media.MediaScannerConnection;

import java.io.File;

/**
 * Adds files to the media store (Gallery, Music). On KitKat the ACTION_MEDIA_SCANNER_SCAN_FILE broadcast only
 * accepts paths on the internal storage and silently drops SD card paths (/storage/sdcard1), so talk to the
 * scanner service directly; that works for both.
 */
final class MediaScan {
    private MediaScan() { }

    static void file(Context c, File... files) {
        String[] paths = new String[files.length];
        for (int i = 0; i < files.length; i++) paths[i] = files[i].getPath();
        MediaScannerConnection.scanFile(c.getApplicationContext(), paths, null, null);
    }
}

package com.zmifi.phoneai;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Invisible: forwards the centre-key long press to the launcher and closes. */
public final class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sendBroadcast(new Intent("com.candybar.launcher.CENTER_LONG").setPackage("com.simple.launcher"));
        finish();
    }
}

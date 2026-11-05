package com.candybar.launcher;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;

/**
 * Required for the default SMS app: handles sms:/smsto:/mms:/mmsto: SENDTO (and SEND) from other apps
 * (contacts, dialer, links) by opening our conversation for that number in the launcher.
 */
public final class ComposeActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent in = getIntent();
        String number = SmsReceiver.recipient(in.getData());
        String body = in.getStringExtra("sms_body");
        if (body == null) body = in.getStringExtra(Intent.EXTRA_TEXT);
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .setComponent(new ComponentName(this, "com.simple.launcher.Launcher"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(LauncherActivity.EXTRA_OPEN, LauncherActivity.OPEN_COMPOSE)
                .putExtra(LauncherActivity.EXTRA_NUMBER, number)
                .putExtra(LauncherActivity.EXTRA_BODY, body));
        finish();
    }
}

package com.candybar.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Invisible helper: opens the system image picker, saves the chosen picture as
 * the custom icon for one app, then closes. Started from the launcher.
 */
public final class IconPickActivity extends Activity {

    static final String EXTRA_KEY = "key";
    private static final int REQ = 4722;

    private String key;

    /** Starts the picker for the app whose package name is {@code key}. */
    public static void launch(Context ctx, String key) {
        Intent i = new Intent(ctx, IconPickActivity.class);
        i.putExtra(EXTRA_KEY, key);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(i);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        key = getIntent().getStringExtra(EXTRA_KEY);
        if (saved == null) {
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("image/*");
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            try {
                startActivityForResult(pick, REQ);
            } catch (Exception e) {
                Toast.makeText(this, "No image picker found", Toast.LENGTH_SHORT).show();
                finish();
            }
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ && res == RESULT_OK && data != null && data.getData() != null && key != null) {
            boolean ok = CustomIcons.set(this, key, data.getData());
            Toast.makeText(this, ok ? "Icon changed" : "Could not read image", Toast.LENGTH_SHORT).show();
        }
        finish();
    }
}

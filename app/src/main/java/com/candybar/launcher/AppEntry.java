package com.candybar.launcher;

import android.content.ComponentName;
import android.graphics.drawable.Drawable;

/** One item in the menu grid: either a real launchable activity or an internal launcher action. */
public final class AppEntry {
    public final String label;
    public final ComponentName component; // null for internal actions
    public final String iconKey;          // key into theme icon set (package name or candybar.*)
    public final Drawable fallbackIcon;   // app's own icon if theme has none
    public final String action;           // internal action id, or null

    public AppEntry(String label, ComponentName component, String iconKey, Drawable fallbackIcon, String action) {
        this.label = label;
        this.component = component;
        this.iconKey = iconKey;
        this.fallbackIcon = fallbackIcon;
        this.action = action;
    }

    public String packageName() { return component != null ? component.getPackageName() : null; }
}

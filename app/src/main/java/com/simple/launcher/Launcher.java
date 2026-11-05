package com.simple.launcher;

import com.candybar.launcher.LauncherActivity;

/**
 * The stock framework (android.policy) hard-codes "com.simple.launcher/.Launcher": the power key
 * only sleeps when this window is focused and otherwise starts it as home, and the hotspot slider
 * restores it as default launcher. So our home activity lives under that name.
 */
public final class Launcher extends LauncherActivity { }

#!/bin/sh
# Updates the launcher on an already installed phone over adb (USB debugging on, root via SuperSU).
# Usage: ./deploy.sh [APK]   (default: dist/CandybarLauncher.apk from ./build.sh)
#
# The launcher is a system app (/system/priv-app/CandybarLauncher.apk); this installs a /data update on top.
# KitKat keeps it across reboots because every build has a higher versionCode (see app/build.gradle).
set -e
cd "$(dirname "$0")"
APK=${1:-dist/CandybarLauncher.apk}
[ -f "$APK" ] || { echo "no APK, run ./build.sh first"; exit 1; }
adb push "$APK" /data/local/tmp/candybar.apk >/dev/null
# Installing the running home app sometimes races with the system restarting it (ClassNotFoundException,
# "DexPathList[[]]"); a second install fixes it, so check and retry once.
adb shell 'su -c "logcat -c; pm install -r /data/local/tmp/candybar.apk; sleep 4; am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null; sleep 3; if logcat -d | busybox grep -q \"DexPathList\[\[\]\"; then echo \"home crash-loop after install, reinstalling\"; pm install -r /data/local/tmp/candybar.apk; fi; rm /data/local/tmp/candybar.apk"'

#!/usr/bin/env bash
# Installs Candybar Launcher on a Xiaomi ZMI Z1 (Android 4.4) over USB.
#
#   install/install.sh            phone in factory state: roots it (fastboot + recovery image), then installs
#   install/install.sh adb        phone already rooted with SuperSU and USB debugging on
#   install/install.sh verify     read-only check of an installed phone (adb)
#
# Needs adb and fastboot (Android platform tools), curl, unzip and shasum on the computer.
# The launcher APKs come from dist/ when you built them yourself (./build.sh), otherwise from the latest release.
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$HERE/.." && pwd)"
CACHE="$HERE/cache"
BUNDLE="$CACHE/bundle"
STAGE=/data/local/tmp/candybar-setup

RELEASES="https://github.com/yemrearslan/candybar-launcher/releases/latest/download"
TT9_URL="https://github.com/sspanak/tt9/releases/download/v44.0/tt9-v44.0-full.apk"
TT9_SHA1="291edf1f0ea53877a9959b7650c276e0562e50d8"

MODE="${1:-factory}"
case "$MODE" in factory|adb|verify) ;; *) sed -n '2,10p' "$0"; exit 2 ;; esac

say()  { printf '\n\033[1m== %s\033[0m\n' "$*"; }
info() { printf '   %s\n' "$*"; }
need() { command -v "$1" >/dev/null || { echo "missing tool: $1"; exit 1; }; }

fetch() {   # fetch URL FILE [SHA1]
    if [ -f "$2" ] && { [ -z "${3:-}" ] || [ "$(shasum "$2" | cut -d' ' -f1)" = "$3" ]; }; then return 0; fi
    info "downloading $(basename "$2") ..."
    curl -fsSL --retry 3 -o "$2.part" "$1"
    if [ -n "${3:-}" ] && [ "$(shasum "$2.part" | cut -d' ' -f1)" != "$3" ]; then echo "checksum mismatch for $1"; exit 1; fi
    mv "$2.part" "$2"
}

# ---------------------------------------------------------------------------------------- bundle
make_bundle() {
    say "Preparing files"
    need curl; need shasum; need unzip
    mkdir -p "$CACHE"
    rm -rf "$BUNDLE"; mkdir -p "$BUNDLE"/{apk,bin,cacerts,config}
    for a in CandybarLauncher CandybarStub; do
        if [ -f "$REPO/dist/$a.apk" ]; then
            info "$a.apk: your own build (dist/)"
            cp "$REPO/dist/$a.apk" "$BUNDLE/apk/"
        else
            fetch "$RELEASES/$a.apk" "$CACHE/$a.apk"
            cp "$CACHE/$a.apk" "$BUNDLE/apk/"
        fi
    done
    fetch "$TT9_URL" "$CACHE/TT9.apk" "$TT9_SHA1"
    cp "$CACHE/TT9.apk" "$BUNDLE/apk/"
    cp "$HERE/root/busybox-armv7l" "$BUNDLE/bin/busybox"
    cp "$HERE/cacerts/"* "$BUNDLE/cacerts/"
    cp "$HERE/config/"* "$BUNDLE/config/"
    cp "$HERE/device.sh" "$BUNDLE/device.sh"
    (cd "$BUNDLE" && find ./apk ./bin ./cacerts -type f | sort | xargs shasum > SHA1SUMS)
}

push_bundle() {
    say "Copying files to the phone"
    adb shell "rm -rf $STAGE; mkdir -p $STAGE" >/dev/null
    (cd "$BUNDLE" && for w in apk bin cacerts config device.sh SHA1SUMS; do adb push "$w" "$STAGE/" >/dev/null; done)
}

root_run() {   # root_run PHASE: device.sh as root (directly in recovery, through su otherwise)
    if [ "${IN_RECOVERY:-0}" = 1 ]; then adb shell "sh $STAGE/device.sh $1 $STAGE"
    else adb shell "su -c 'sh $STAGE/device.sh $1 $STAGE'"; fi
}

reboot_and_wait() {
    say "Rebooting the phone"
    adb reboot
    sleep 25
    adb wait-for-device
    for _ in $(seq 1 90); do
        [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && { info "phone is up"; sleep 10; return 0; }
        sleep 5
    done
    echo "the phone didn't come back within 8 minutes"; exit 1
}

# ---------------------------------------------------------------------------------------- root
root_factory() {
    need fastboot
    say "Rooting"
    cat <<'EOF'
   1. Turn the phone off.
   2. Hold # and the power key together; let go when the ZMI logo appears (it stays on the logo).
   3. Connect it to this computer with a USB cable.
EOF
    info "waiting for the phone in fastboot mode ..."
    until fastboot devices | grep -q .; do sleep 2; done
    fastboot boot "$HERE/root/recovery_V407.img"
    info "booting the recovery image (the screen stays white) ..."
    until [ "$(adb get-state 2>/dev/null)" = recovery ]; do sleep 2; done
    sleep 5
    IN_RECOVERY=1
    adb shell mount /system >/dev/null 2>&1 || adb shell mount system >/dev/null 2>&1 || true
    adb shell mount /data >/dev/null 2>&1 || true

    info "SuperSU (su daemon, Superuser.apk)"
    adb shell "mkdir -p /system/bin/.ext /system/etc/init.d"
    adb push "$HERE/root/su" /system/xbin/daemonsu >/dev/null
    adb push "$HERE/root/su" /system/xbin/su >/dev/null
    adb push "$HERE/root/su" /system/bin/.ext/.su >/dev/null
    adb push "$HERE/root/Superuser.apk" /system/app/Superuser.apk >/dev/null
    adb push "$HERE/root/install-recovery.sh" /system/etc/install-recovery.sh >/dev/null
    adb push "$HERE/root/99SuperSUDaemon" /system/etc/init.d/99SuperSUDaemon >/dev/null
    adb shell "echo 1 > /system/etc/.has_su_daemon; echo 1 > /system/etc/.installed_su_daemon"
    adb shell "chmod 0777 /system/bin/.ext; chmod 06755 /system/bin/.ext/.su /system/xbin/su /system/xbin/daemonsu;
               chmod 0755 /system/etc/install-recovery.sh /system/etc/init.d/99SuperSUDaemon;
               chmod 0644 /system/etc/.has_su_daemon /system/etc/.installed_su_daemon /system/app/Superuser.apk;
               chown 0:0 /system/bin/.ext /system/bin/.ext/.su /system/xbin/su /system/xbin/daemonsu /system/etc/install-recovery.sh
                        /system/etc/init.d/99SuperSUDaemon /system/etc/.has_su_daemon /system/etc/.installed_su_daemon /system/app/Superuser.apk"

    info "USB debugging on after boot, this computer's adb key trusted (no prompt on the phone)"
    adb shell "mkdir -p /data/property /data/misc/adb; echo -n mtp,adb > /data/property/persist.sys.usb.config; chmod 600 /data/property/persist.sys.usb.config"
    if [ -f "$HOME/.android/adbkey.pub" ]; then
        adb push "$HOME/.android/adbkey.pub" /data/misc/adb/adb_keys >/dev/null
        adb shell "chown 1000:2000 /data/misc/adb/adb_keys; chmod 640 /data/misc/adb/adb_keys"
    fi

    push_bundle
    say "Installing system files (in recovery)"
    root_run system
    IN_RECOVERY=0
    reboot_and_wait
    say "Root permission for adb"
    cat <<'EOF'
   SuperSU now asks on the phone whether "ADB shell" may have root.
   Choose "Remember" and "Grant" (arrow keys, centre key). This is the only time it asks.
EOF
    until [ "$(adb shell su -c id 2>/dev/null | grep -o 'uid=0')" = uid=0 ]; do sleep 3; done
    info "root over adb works"
}

# ---------------------------------------------------------------------------------------- main
need adb

if [ "$MODE" = verify ]; then
    make_bundle; push_bundle
    say "Checking the phone"
    root_run verify && rc=0 || rc=$?
    adb shell "rm -rf $STAGE"
    exit $rc
fi

echo "This changes /system on the phone (the stock launcher and Mi AI are backed up to /sdcard/stock-backup),"
echo "disables some stock apps, installs Candybar Launcher and TT9 and reboots the phone two or three times."
read -r -p "Continue? [y/N] " a; [ "$a" = y ] || [ "$a" = Y ] || exit 1

make_bundle
if [ "$MODE" = factory ]; then
    root_factory
else
    push_bundle
    say "Installing system files"
    root_run system
    reboot_and_wait
fi

say "Packages and settings"
root_run config
reboot_and_wait

say "Checking"
root_run verify || true
adb shell "rm -rf $STAGE"

say "Done"
cat <<'EOF'
   Candybar Launcher is running. On the phone:
   - Wi-Fi: Menu > Settings > Wi-Fi & networks
   - Language: Settings > Phone & system > Launcher language
   - How everything works: docs/USER_GUIDE.md
EOF

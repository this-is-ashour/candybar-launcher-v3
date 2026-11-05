#!/system/bin/sh
# Runs ON THE PHONE as root (pushed and started by install.sh). Every step is idempotent: running it again on a
# phone that already has the change does nothing harmful.
#
#   sh device.sh system STAGE   /system changes: launcher, stub, TT9, busybox, root certificates
#                               (works in recovery too, where adb is root and /system is mounted by install.sh)
#   sh device.sh config STAGE   after a reboot: packages, settings, SuperSU grant, TT9
#   sh device.sh verify STAGE   read-only check of the end state, prints OK / MISSING per item
#
# STAGE is the folder install.sh copied the bundle into: apk/ bin/ cacerts/ config/ device.sh SHA1SUMS

PHASE=$1
STAGE=$2
[ -n "$STAGE" ] && [ -d "$STAGE" ] || { echo "usage: device.sh system|config|verify STAGE"; exit 2; }

BB=/system/xbin/busybox
[ -x $BB ] || BB=$STAGE/bin/busybox          # first run: our busybox isn't installed yet
chmod 755 $STAGE/bin/busybox 2>/dev/null

FAILED=0
log()  { echo "  $*"; }
ok()   { echo "  OK      $*"; }
miss() { echo "  MISSING $*"; FAILED=1; }
die()  { echo "  ERROR   $*"; exit 1; }

# install_file SRC DST MODE: copy when missing or different, root:root
install_file() {
    if [ -f "$2" ] && $BB cmp -s "$1" "$2"; then return 0; fi
    $BB cp "$1" "$2" || die "copy $1 -> $2"
    $BB chmod "$3" "$2"
    $BB chown 0:0 "$2"
    log "installed $2"
}

uid_of()   { dumpsys package "$1" | $BB grep -m1 -o 'userId=[0-9]*' | $BB cut -d= -f2; }
pkgs()     { pm list packages "$@" 2>/dev/null | $BB tr -d '\015'; }   # strip CRs (busybox tr has no \r)
appid_of() { u=$(uid_of "$1"); [ -n "$u" ] && echo $((u - 10000)); }

# stock apps the launcher replaces (MiFi app, stock SMS and browser, stock keyboard) and update / test tools
DISABLE="com.zmifi.mifi com.miui.virtualsim com.zmifi.feedback com.zmifi.ota com.adups.fota.sysoper com.hipad
 com.spreadst.validationtools com.qualcomm.location.qvtester org.codeaurora.bluetooth.bttestapp
 org.codeaurora.bluetooth.hiddtestapp com.iqqijni.dv12key com.android.mms com.android.browser"
TT9_IME=io.github.sspanak.tt9/.ime.TraditionalT9
LISTENER=com.simple.launcher/com.candybar.launcher.CandybarNotifications
BACKUP=/data/media/0/stock-backup

# ------------------------------------------------------------------------------------------------ system
phase_system() {
    echo "[system] /system files"
    $BB mount -o remount,rw /system 2>/dev/null || mount -o remount,rw /system

    # stock launcher and Mi AI: backed up once to /sdcard/stock-backup, then replaced (same package names)
    $BB mkdir -p $BACKUP
    for f in /system/priv-app/SimpleHome.apk /system/priv-app/SimpleHome.odex /system/app/PhoneAi.apk /system/app/PhoneAi.odex; do
        [ -f "$f" ] || continue
        b=$BACKUP/$($BB basename $f)
        [ -f "$b" ] || $BB cp "$f" "$b"
        $BB rm -f "$f" && log "removed $f (backup in /sdcard/stock-backup)"
    done
    $BB chown -R 1023:1023 $BACKUP

    # Never overwrite the APK of the running launcher (stale dalvik cache -> ClassNotFoundException).
    # If the active copy (e.g. a /data update from deploy.sh) is already this build, leave /system alone.
    active=$(pm path com.simple.launcher 2>/dev/null | $BB sed -n 's/^package://p')
    if [ -n "$active" ] && $BB cmp -s "$active" $STAGE/apk/CandybarLauncher.apk; then
        log "launcher already active ($active)"
    else
        install_file $STAGE/apk/CandybarLauncher.apk /system/priv-app/CandybarLauncher.apk 644
    fi
    install_file $STAGE/apk/CandybarStub.apk /system/app/CandybarStub.apk 644
    install_file $STAGE/apk/TT9.apk          /system/app/TT9.apk          644
    install_file $STAGE/bin/busybox          /system/xbin/busybox         755

    # root certificates missing from KitKat (Let's Encrypt, Amazon, Google Trust Services, ...)
    for c in $STAGE/cacerts/*; do install_file "$c" /system/etc/security/cacerts/$($BB basename "$c") 644; done

    sync
    $BB mount -o remount,ro /system 2>/dev/null
    echo "[system] done"
}

# ------------------------------------------------------------------------------------------------ config
write_owned() {   # write_owned SRC DST UID: copy an app's private file and give it to the app
    $BB mkdir -p "$($BB dirname "$2")"
    $BB cp "$1" "$2" || die "copy $1 -> $2"
    $BB chown "$3:$3" "$($BB dirname "$2")" "$2"
    $BB chmod 660 "$2"
    $BB chmod 771 "$($BB dirname "$2")"
}

phase_config() {
    echo "[config] packages and settings"
    pm enable com.simple.launcher >/dev/null 2>&1   # the stock package's "disabled" flag can carry over
    for p in $DISABLE; do
        pkgs -d | $BB grep -qxF "package:$p" && continue
        pkgs | $BB grep -qxF "package:$p" || continue
        pm disable $p >/dev/null && log "disabled $p"
    done

    settings put global wifi_sleep_policy 2
    # MousePointer crashes on packages it doesn't know in this list: never keep it
    content delete --uri content://settings/system --where "name='enabled_3rd_preloaded_apps'" >/dev/null 2>&1

    settings put secure sms_default_application com.simple.launcher
    pm grant com.simple.launcher android.permission.WRITE_SECURE_SETTINGS 2>/dev/null
    settings put secure enabled_notification_listeners $LISTENER

    echo "[config] SuperSU: permanent root for the launcher and adb, no re-asking after updates"
    su_uid=$(uid_of eu.chainfire.supersu)
    a_l=$(appid_of com.simple.launcher)
    # no `am force-stop eu.chainfire.supersu` here: it also kills the root session running this script
    write_owned $STAGE/config/supersu_preferences.xml \
        /data/data/eu.chainfire.supersu/shared_prefs/eu.chainfire.supersu_preferences.xml $su_uid
    $BB sed -e "s/@APPID_LAUNCHER@/$a_l/" $STAGE/config/supersu.cfg.in > /data/local/tmp/supersu.cfg
    $BB mkdir -p /data/data/eu.chainfire.supersu/files
    $BB cp /data/local/tmp/supersu.cfg /data/data/eu.chainfire.supersu/files/supersu.cfg
    $BB chown 0:0 /data/data/eu.chainfire.supersu/files/supersu.cfg
    $BB chmod 600 /data/data/eu.chainfire.supersu/files/supersu.cfg
    $BB rm -f /data/local/tmp/supersu.cfg

    echo "[config] TT9 keypad: English, tray layout, hotkeys for a keypad phone"
    tt9_uid=$(uid_of io.github.sspanak.tt9)
    if [ -n "$tt9_uid" ]; then
        am force-stop io.github.sspanak.tt9
        write_owned $STAGE/config/tt9_preferences.xml \
            /data/data/io.github.sspanak.tt9/shared_prefs/io.github.sspanak.tt9_preferences.xml $tt9_uid
    fi
    # stopping the active keyboard makes Android fall back to another one: select TT9 (again)
    ime enable $TT9_IME >/dev/null 2>&1
    ime set $TT9_IME >/dev/null 2>&1
    for id in $(ime list -a -s | $BB grep iqqijni); do ime disable $id >/dev/null 2>&1; done
    echo "[config] done"
}

# ------------------------------------------------------------------------------------------------ verify
# The bundle's SHA1SUMS ("sha1  ./apk/TT9.apk") is what the installed files are compared against.
want() { $BB grep " \./$1\$" $STAGE/SHA1SUMS | $BB cut -c1-40; }
have() { [ -f "$1" ] && $BB sha1sum "$1" | $BB cut -c1-40; }
check_file() { if [ "$(have "$2")" = "$(want "$1")" ]; then ok "$2"; else miss "$2"; fi; }

phase_verify() {
    echo "[verify] /system"
    active=$(pm path com.simple.launcher 2>/dev/null | $BB sed -n 's/^package://p')
    if [ "$(have "$active")" = "$(want apk/CandybarLauncher.apk)" ]; then ok "launcher active: $active"
    elif [ -n "$active" ] && [ "$active" != /system/priv-app/SimpleHome.apk ]; then ok "launcher active: $active (another build)"
    else miss "launcher"; fi
    check_file apk/CandybarStub.apk /system/app/CandybarStub.apk
    check_file apk/TT9.apk /system/app/TT9.apk
    for f in /system/priv-app/SimpleHome.apk /system/app/PhoneAi.apk; do
        [ -f $f ] && miss "$f should be removed" || ok "$f removed"
    done
    n=0; m=0
    for f in $($BB grep -o ' \./cacerts/[^ ]*$' $STAGE/SHA1SUMS | $BB sed 's# \./cacerts/##'); do
        n=$((n+1)); [ "$(have /system/etc/security/cacerts/$f)" = "$(want cacerts/$f)" ] && m=$((m+1))
    done
    [ $n = $m ] && ok "root certificates $m/$n" || miss "root certificates $m/$n"

    echo "[verify] packages and settings"
    for p in $DISABLE; do
        pkgs | $BB grep -qxF "package:$p" || { ok "$p (not on this phone)"; continue; }
        pkgs -d | $BB grep -qxF "package:$p" && ok "disabled $p" || miss "disabled $p"
    done
    for p in com.simple.launcher com.zmifi.phoneai io.github.sspanak.tt9 eu.chainfire.supersu; do
        pkgs -e | $BB grep -qxF "package:$p" && ok "package $p" || miss "package $p"
    done
    dumpsys package com.simple.launcher | $BB grep -q 'flags=.*PRIVILEGED' && ok "launcher is a privileged system app" || miss "launcher privileged"
    [ "$(settings get secure default_input_method)" = "$TT9_IME" ] && ok "TT9 default keyboard" || miss "TT9 default keyboard"
    [ "$(settings get secure sms_default_application)" = com.simple.launcher ] && ok "default SMS app" || miss "default SMS app"
    [ "$(settings get secure enabled_notification_listeners)" = $LISTENER ] && ok "notification listener" || miss "notification listener"
    $BB grep -q "\[com.simple.launcher\]" /data/data/eu.chainfire.supersu/files/supersu.cfg && ok "SuperSU grant: launcher" || miss "SuperSU grant: launcher"
    [ $FAILED = 0 ] && echo "[verify] all good" || echo "[verify] some items are MISSING"
    return $FAILED
}

case $PHASE in
    system) phase_system ;;
    config) phase_config ;;
    verify) phase_verify ;;
    *) echo "unknown phase $PHASE"; exit 2 ;;
esac

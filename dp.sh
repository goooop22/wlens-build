PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/hm.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
sleep 40
adb root; adb wait-for-device; sleep 4; adb shell "setprop persist.sys.locale ar-EG; stop; start"; adb wait-for-device; for i in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done; sleep 15
adb shell cmd uimode night yes; sleep 2
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml $1 >/dev/null 2>&1; }
cap() { adb exec-out screencap -p > shots/real-$1.png; }
scan() { adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$1 >/dev/null 2>&1; }
tapt() { dump shots/cur.xml; XY=$(python3 ui.py find shots/cur.xml "$1" "$2"); if [ -z "$XY" ]; then say "NOT FOUND: $2 :: $(python3 ui.py texts shots/cur.xml | cut -c1-300)"; return 1; fi; adb shell input tap $XY; return 0; }
pulldb() { rm -rf dbc2; mkdir dbc2; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > dbc2/$f 2>/dev/null; done; }
adb shell mkdir -p /sdcard/Pictures/Screenshots
for f in v/*.png; do adb push $f /sdcard/Pictures/Screenshots/$(basename $f) >/dev/null; scan /sdcard/Pictures/Screenshots/$(basename $f); done
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 150
dumpapp() { say "PID: $(adb shell pidof $PKG)"; }
# make real duplicates: byte-identical copies under other names
adb shell "cd /sdcard/Pictures/Screenshots && ls | head -30" | tee -a $L
for n in app_wa app_tg app_ms; do adb shell "cp /sdcard/Pictures/Screenshots/Screenshot_$n.png /sdcard/Pictures/Screenshots/Screenshot_${n}_copy.png"; scan /sdcard/Pictures/Screenshots/Screenshot_${n}_copy.png; done
adb shell am force-stop $PKG; sleep 2
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 60
adb shell am start -a android.intent.action.VIEW -d "wlens://go?to=dups" $PKG >/dev/null 2>&1; sleep 8
dump shots/p1.xml; cap p1; say "DUPS: $(python3 ui.py texts shots/p1.xml | cut -c1-400)"
adb logcat -c
say "BTN texts: $(python3 ui.py texts shots/p1.xml | tr ',' '\n' | grep -i 'حذف\|نقل' | head -5 | tr '\n' ' ')"
tapt has "حذف" ; sleep 1; cap p2; dump shots/p2.xml; say "AFTER_TAP: $(python3 ui.py texts shots/p2.xml | cut -c1-400)"
sleep 4; cap p3; dump shots/p3.xml; say "AFTER4s: $(python3 ui.py texts shots/p3.xml | cut -c1-400)"
say "PID_AFTER: $(adb shell pidof $PKG)"
say "TOP: $(adb shell dumpsys activity activities | grep -m2 'mResumedActivity\|topResumedActivity')"
adb logcat -d -b crash > shots/crash.txt; adb logcat -d -v brief *:E AndroidRuntime:E > shots/err.txt
say "CRASHLINES: $(wc -l < shots/crash.txt)"

cat $L

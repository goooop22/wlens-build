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
mkcopies() { for n in "$@"; do adb shell "cp /sdcard/Pictures/Screenshots/Screenshot_$n.png /sdcard/Pictures/Screenshots/Screenshot_${n}_$SUF.png"; scan /sdcard/Pictures/Screenshots/Screenshot_${n}_$SUF.png; done; }
go() { adb shell am force-stop $PKG; sleep 2; adb shell am start -a android.intent.action.VIEW -d "wlens://go?to=$1" -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep ${2:-8}; }
SUF=c1; mkcopies app_wa app_tg app_ms
adb shell am force-stop $PKG; adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 90
dupround() { tag=$1
 go dups 10; dump shots/$tag-1.xml; cap $tag-1; say "$tag DUPS: $(python3 ui.py texts shots/$tag-1.xml | cut -c1-120)"
 say "$tag PID_BEFORE: $(adb shell pidof $PKG)"
 adb logcat -c
 tapt has "نهائيًا" ; sleep 2; cap $tag-2; dump shots/$tag-2.xml; say "$tag AFTER_TAP: $(python3 ui.py texts shots/$tag-2.xml | cut -c1-300)"
 if grep -q "المتابعة بدون" shots/$tag-2.xml; then tapt has "المتابعة بدون"; sleep 3; cap $tag-3; dump shots/$tag-3.xml; say "$tag SYSTEM_DLG: $(python3 ui.py texts shots/$tag-3.xml | cut -c1-300)"
   tapt exact "سماح" && say "$tag TAPPED allow"; sleep 4; fi
 cap $tag-4; dump shots/$tag-4.xml; say "$tag AFTER: $(python3 ui.py texts shots/$tag-4.xml | cut -c1-300)"
 sleep 4; cap $tag-5; dump shots/$tag-5.xml; say "$tag AFTER4s: $(python3 ui.py texts shots/$tag-5.xml | cut -c1-200)"
 say "$tag PID_AFTER: $(adb shell pidof $PKG)"
 say "$tag TOP: $(adb shell dumpsys activity activities | grep -m1 topResumedActivity)"
 adb logcat -d -b crash > shots/$tag-crash.txt; adb logcat -d | grep -E "AndroidRuntime|FATAL|Process .*died|am_crash|am_proc_died|wlens" | head -40 > shots/$tag-err.txt
 say "$tag CRASHLINES: $(wc -l < shots/$tag-crash.txt) ERRLINES: $(wc -l < shots/$tag-err.txt)"; }
dupround A
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow
SUF=c3; mkcopies app_fl app_other; sleep 50
go dups 10; cap C-1; dump shots/C-1.xml; say "C SIMILAR: $(python3 ui.py texts shots/C-1.xml | cut -c1-500)"
adb logcat -c
tapt has "chat_dark"; sleep 1; cap C-2; tapt has "حذف ("; sleep 2; cap C-3; dump shots/C-3.xml; say "C CONFIRM: $(python3 ui.py texts shots/C-3.xml | cut -c1-300)"
tapt exact "حذف"; sleep 4; cap C-4; dump shots/C-4.xml; say "C AFTER: $(python3 ui.py texts shots/C-4.xml | cut -c1-300)"; say "C PID: $(adb shell pidof $PKG) TOP: $(adb shell dumpsys activity activities | grep -m1 topResumedActivity)"
adb logcat -d -b crash > shots/C-crash.txt; say "C CRASHLINES: $(wc -l < shots/C-crash.txt)"
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE deny
SUF=c2; mkcopies app_fl app_other app_ms_kbd; sleep 60
dupround B
cat $L

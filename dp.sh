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
# three folders with images so the "specific folders" scope can be exercised
adb shell mkdir -p /sdcard/Pictures/Screenshots /sdcard/DCIM/Camera /sdcard/Pictures/OtherPics
for f in v/*.png; do adb push $f /sdcard/Pictures/Screenshots/$(basename $f) >/dev/null; scan /sdcard/Pictures/Screenshots/$(basename $f); done
for n in app_wa app_fl chat_dark; do adb shell "cp /sdcard/Pictures/Screenshots/Screenshot_$n.png /sdcard/DCIM/Camera/DCIM_$n.png"; scan /sdcard/DCIM/Camera/DCIM_$n.png; done
for n in links phones receipt; do adb shell "cp /sdcard/Pictures/Screenshots/Screenshot_$n.png /sdcard/Pictures/OtherPics/Other_$n.png"; scan /sdcard/Pictures/OtherPics/Other_$n.png; done
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 150
go() { adb shell am force-stop $PKG; sleep 2; adb shell am start -a android.intent.action.VIEW -d "wlens://go?to=$1" -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep ${2:-8}; }
home() { adb shell am force-stop $PKG; sleep 2; adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep ${1:-8}; }
# 1) scope: switch to specific folders (select all), confirm no per-folder list under the card
go settings 6; cap s-top
tapt exact "تغيير"; sleep 3; dump shots/f.xml; say "SHEET: $(python3 ui.py texts shots/f.xml | cut -c1-300)"
tapt exact "تحديد الكل"; sleep 2
tapt exact "تم"; sleep 6; cap s-scope; dump shots/scope.xml; say "SCOPE: $(python3 ui.py texts shots/scope.xml | cut -c1-400)"
# 2) down the list: backup card with القراءة, then about with no version row
adb shell input swipe 540 1500 540 700 300; sleep 1; cap s-1
adb shell input swipe 540 1500 540 700 300; sleep 1; cap s-2
adb shell input swipe 540 1500 540 700 300; sleep 1; cap s-3; dump shots/s3.xml; say "S3: $(python3 ui.py texts shots/s3.xml | cut -c1-400)"
adb shell input swipe 540 1500 540 700 300; sleep 1; cap s-4; dump shots/s4.xml; say "S4: $(python3 ui.py texts shots/s4.xml | cut -c1-400)"
adb shell input swipe 540 1500 540 700 300; sleep 1; cap s-5; dump shots/s5.xml; say "S5: $(python3 ui.py texts shots/s5.xml | cut -c1-300)"
# 3) home: the gear sheet lists the section chips too
home 10; cap h-top
for i in 1 2 3 4; do adb shell input swipe 650 430 80 430 300; sleep 1; done
tapt exact "إدارة أنواع البيانات"; sleep 4; cap h-sheet; dump shots/sheet.xml; say "GEAR: $(python3 ui.py texts shots/sheet.xml | cut -c1-500)"
adb shell input swipe 540 1200 540 600 300; sleep 1; cap h-sheet2; dump shots/sheet2.xml; say "GEAR2: $(python3 ui.py texts shots/sheet2.xml | cut -c1-500)"
cat $L

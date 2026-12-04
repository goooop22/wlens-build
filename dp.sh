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
adb shell mkdir -p /sdcard/Pictures/Screenshots /sdcard/DCIM/Camera /sdcard/Pictures/OtherPics
for f in v/*.png; do adb push $f /sdcard/Pictures/Screenshots/$(basename $f) >/dev/null; scan /sdcard/Pictures/Screenshots/$(basename $f); done
for n in app_wa app_fl chat_dark; do adb shell "cp /sdcard/Pictures/Screenshots/Screenshot_$n.png /sdcard/DCIM/Camera/DCIM_$n.png"; scan /sdcard/DCIM/Camera/DCIM_$n.png; done
for n in links phones receipt; do adb shell "cp /sdcard/Pictures/Screenshots/Screenshot_$n.png /sdcard/Pictures/OtherPics/Other_$n.png"; scan /sdcard/Pictures/OtherPics/Other_$n.png; done
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 150
go() { adb shell am force-stop $PKG; sleep 2; adb shell am start -a android.intent.action.VIEW -d "wlens://go?to=$1" -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep ${2:-8}; }
home() { adb shell am force-stop $PKG; sleep 2; adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep ${1:-8}; }

go groups 6
dump shots/d0.xml; say "DRAG-BEFORE: $(python3 ui.py texts shots/d0.xml | cut -c1-160)"; cap d-before
A=$(python3 ui.py find shots/d0.xml exact "WhatsApp"); B=$(python3 ui.py find shots/d0.xml exact "Telegram")
say "DRAG A=$A B=$B"
AX=${A% *}; AY=${A#* }; BX=${B% *}; BY=${B#* }
adb shell input motionevent DOWN $AX $AY; sleep 1.5
adb shell input motionevent MOVE $((AX-60)) $AY; sleep 0.3
adb shell input motionevent MOVE $((AX-200)) $AY; sleep 0.3
adb shell input motionevent MOVE $((AX-350)) $AY; sleep 0.3
cap d-mid1
adb shell input motionevent MOVE $BX $BY; sleep 0.8; cap d-mid2
dump shots/dm.xml; say "DRAG-MID: $(python3 ui.py texts shots/dm.xml | cut -c1-160)"
adb shell input motionevent UP $BX $BY; sleep 1.5
cap d-after; sleep 4; cap d-after2; dump shots/da2.xml; say "DRAG-AFTER2: $(python3 ui.py texts shots/da2.xml | cut -c1-160)"; sleep 5; cap d-after3; dump shots/d1.xml; say "DRAG-AFTER: $(python3 ui.py texts shots/d1.xml | cut -c1-160)"
adb shell input swipe 540 1500 540 700 400; sleep 1
dump shots/d2.xml; say "DRAG-AFTER-SCROLL: $(python3 ui.py texts shots/d2.xml | cut -c1-160)"
go groups 6
dump shots/d3.xml; say "DRAG-AFTER-RESTART: $(python3 ui.py texts shots/d3.xml | cut -c1-160)"; cap d-persist
adb logcat -d -s WLDRAG:D | tail -40 > shots/drag-log.txt; say "LOG: $(tail -12 shots/drag-log.txt | cut -c1-300)"
cat $L

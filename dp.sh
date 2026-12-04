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
# 1) settings top (appearance first), then backup and clean rows + screens
go settings 6
cap set-top; dump shots/top.xml; say "TOP: $(python3 ui.py texts shots/top.xml | cut -c1-500)"
adb shell input swipe 540 1500 540 500 400; sleep 1
adb shell input swipe 540 1500 540 500 400; sleep 1
adb shell input swipe 540 1500 540 500 400; sleep 1
cap set-bottom; dump shots/bkrow.xml; say "BOTTOM: $(python3 ui.py texts shots/bkrow.xml | cut -c1-500)"
go backup 6; cap bk-screen; dump shots/bk.xml; say "BK: $(python3 ui.py texts shots/bk.xml | cut -c1-400)"
go clean 6; cap cl-screen; dump shots/cl.xml; say "CL: $(python3 ui.py texts shots/cl.xml | cut -c1-400)"
# 2) home gear sheet retry: RTL strip reveals more items with a left-to-right drag
home 10; cap h0
GEAR=""
for i in 1 2 3 4 5 6; do
  dump shots/h.xml
  if python3 ui.py texts shots/h.xml | grep -q "البحث في:كل المجلدات"; then say "LEFT-HOME GUARD"; adb shell input keyevent 4; sleep 2; dump shots/h.xml; fi
  XY=$(python3 ui.py find shots/h.xml exact "إدارة أنواع البيانات")
  if [ -n "$XY" ]; then GEAR=found; break; fi
  CY=$(python3 ui.py find shots/h.xml exact "الكل" | awk '{print $2}')
  [ -z "$CY" ] && CY=405
  adb shell input swipe 150 $CY 650 $CY 400; sleep 2
done
say "GEAR STATE: $GEAR"
cap h-strip
if [ -n "$GEAR" ]; then
  adb shell input tap $XY; sleep 4; cap h-sheet; dump shots/sheet.xml; say "SHEET: $(python3 ui.py texts shots/sheet.xml | cut -c1-500)"
fi
cat $L

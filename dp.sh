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
# 1) settings page: top and bottom, then the language dialog
go settings 6
cap set-top; dump shots/top.xml; say "TOP: $(python3 ui.py texts shots/top.xml | cut -c1-500)"
adb shell input swipe 540 1500 540 500 400; sleep 1
adb shell input swipe 540 1500 540 500 400; sleep 1
cap set-bottom; dump shots/bottom.xml; say "BOTTOM: $(python3 ui.py texts shots/bottom.xml | cut -c1-500)"
go settings 6
tapt exact "اللغة"; sleep 3; cap lang-dialog; dump shots/lang.xml; say "LANG: $(python3 ui.py texts shots/lang.xml | cut -c1-300)"
adb shell input keyevent 4; sleep 1
# 2) each section screen, reached by tapping its row on the settings page
go settings 6
tapt exact "القراءة"; sleep 4; cap rd-top; dump shots/rd.xml; say "READ: $(python3 ui.py texts shots/rd.xml | cut -c1-600)"
adb shell input swipe 540 1500 540 600 400; sleep 1
tapt exact "تغيير"; sleep 3
tapt exact "تحديد الكل"; sleep 2
tapt exact "تم"; sleep 6
adb shell input swipe 540 1500 540 700 400; sleep 1
cap rd-scope; dump shots/rds.xml; say "READSCOPE: $(python3 ui.py texts shots/rds.xml | cut -c1-600)"
tapt exact "قائمة مختصرة"; sleep 4; cap rd-short
go settings 6
tapt exact "القفل"; sleep 4; cap lk-screen; dump shots/lk.xml; say "LOCK: $(python3 ui.py texts shots/lk.xml | cut -c1-400)"
go settings 6
adb shell input swipe 540 1500 540 500 400; sleep 1
tapt exact "تنظيف"; sleep 4; cap cl-screen; dump shots/cl.xml; say "CLEAN: $(python3 ui.py texts shots/cl.xml | cut -c1-400)"
go settings 6
adb shell input swipe 540 1500 540 500 400; sleep 1
tapt exact "النسخ الاحتياطي"; sleep 4; cap bk-screen; dump shots/bk.xml; say "BACKUP: $(python3 ui.py texts shots/bk.xml | cut -c1-400)"
go settings 6
adb shell input swipe 540 1500 540 500 400; sleep 1
tapt exact "عن المطور"; sleep 4; cap dev-screen; dump shots/dev.xml; say "DEV: $(python3 ui.py texts shots/dev.xml | cut -c1-300)"
go settings 6
tapt exact "التحديثات"; sleep 3; cap upd-screen
# 3) home gear sheet: swipe the chip strip (RTL: finger moves left to right reveals later chips)
home 10; cap h0
SZ=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); W=${SZ%x*}; Hh=${SZ#*x}
GEAR=""
for i in 1 2 3 4 5 6 7 8; do
  dump shots/h.xml
  if python3 ui.py texts shots/h.xml | grep -q "البحث في:كل المجلدات"; then say "LEFT-HOME GUARD"; adb shell input keyevent 4; sleep 2; dump shots/h.xml; fi
  XY=$(python3 ui.py find shots/h.xml exact "إدارة أنواع البيانات")
  if [ -n "$XY" ]; then GEAR=found; break; fi
  CY=$(python3 ui.py find shots/h.xml exact "WhatsApp" | awk '{print $2}')
  [ -z "$CY" ] && CY=$((Hh*25/100))
  say "SWIPE y=$CY w=$W"
  adb shell input swipe $((W/8)) $CY $((W*7/8)) $CY 500; sleep 2
done
say "GEAR STATE: $GEAR"
cap h-strip
if [ -n "$GEAR" ]; then
  adb shell input tap $XY; sleep 4; cap h-sheet; dump shots/sheet.xml; say "SHEET: $(python3 ui.py texts shots/sheet.xml | cut -c1-600)"
  adb shell input swipe 540 1700 540 800 400; sleep 1; cap h-sheet2
fi
cat $L

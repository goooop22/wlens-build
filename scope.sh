PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/scope.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
sleep 40
adb root; adb wait-for-device; sleep 4; adb shell "setprop persist.sys.locale ar-EG; stop; start"; adb wait-for-device; for i in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done; sleep 15
say "system locale: $(adb shell getprop persist.sys.locale)"
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml $1 >/dev/null 2>&1; }
cap() { adb exec-out screencap -p > shots/real-$1.png; }
scan() { adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$1 >/dev/null 2>&1; }
tapt() { dump shots/cur.xml; XY=$(python3 ui.py find shots/cur.xml "$1" "$2"); if [ -z "$XY" ]; then say "NOT FOUND: $2 :: $(python3 ui.py texts shots/cur.xml | cut -c1-400)"; return 1; fi; adb shell input tap $XY; return 0; }
python3 - <<'PY'
from PIL import Image, ImageDraw
for i in range(8):
    im=Image.new('RGB',(1080,2400),(255,255,255)); ImageDraw.Draw(im).rectangle([100,300+i*60,900,500+i*60],fill=(20+i*25,80,160)); im.save('f%d.png'%i)
PY
n=0
for d in Pictures/Screenshots Pictures/WhatsApp DCIM/Camera Download Pictures/Telegram Pictures/Messenger Pictures/Instagram Documents/Scans; do
  adb shell mkdir -p /sdcard/$d; adb push f$n.png /sdcard/$d/img_$n.png >/dev/null; scan /sdcard/$d/img_$n.png; n=$((n+1)); done
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 45
dump shots/h.xml; say "HOME: $(python3 ui.py texts shots/h.xml | cut -c1-500)"
tapt has "الإعدادات" || tapt has "Settings"; sleep 3
cap scope-1-default; dump shots/s.xml; say "SETTINGS1: $(python3 ui.py texts shots/s.xml | cut -c1-600)"
tapt exact "تغيير"; sleep 4; cap scope-2-sheet
tapt has "تحديد الكل"; sleep 1; cap scope-3-sheet-all
tapt exact "تم"; sleep 6; cap scope-4-card-many
dump shots/s.xml; say "SETTINGS2: $(python3 ui.py texts shots/s.xml | cut -c1-900)"
tapt exact "تغيير"; sleep 4
tapt has "تحديد الكل"; sleep 1
tapt has "WhatsApp"; sleep 1; cap scope-5-sheet-one
tapt exact "تم"; sleep 6; cap scope-6-card-one
dump shots/s.xml; say "SETTINGS3: $(python3 ui.py texts shots/s.xml | cut -c1-900)"
say "$(adb logcat -d | grep -E 'FATAL' -A5 | head -8)"
